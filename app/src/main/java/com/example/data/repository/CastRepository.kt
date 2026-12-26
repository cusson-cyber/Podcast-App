package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.UserPreferencesRepository
import com.example.data.api.ApplePodcastClient
import com.example.data.api.GeminiClient
import com.example.data.api.GeminiEpisodeInsightsHelper
import com.example.data.database.AppDatabase
import com.example.data.database.CreatorPerformance
import com.example.data.database.EpisodeDao
import com.example.data.database.EpisodeEntity
import com.example.data.database.Playlist
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEntity
import com.example.data.database.PodcastEpisode
import com.example.data.database.RadioStationEntity
import com.example.data.database.ScheduledRecordingEntity
import com.example.data.database.UserStats
import com.example.data.rss.RssParser
import com.example.data.rss.UrlSanitizer
import com.example.feature.foryou.FeedInput
import com.example.feature.foryou.RecommendationEngine
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

class CastRepository(
    private val context: Context,
    private val remoteConfigRepository: RemoteConfigRepository = RemoteConfigRepository(context),
    private val rssParser: RssParser = RssParser()
) {
    private val db = AppDatabase.getDatabase(context)
    private val episodeDao = db.episodeDao()
    private val episodeEntityDao = db.episodeEntityDao()
    private val playlistDao = db.playlistDao()
    private val userStatsDao = db.userStatsDao()
    private val creatorPerformanceDao = db.creatorPerformanceDao()
    private val podcastChannelDao = db.podcastChannelDao()
    private val radioDao = db.radioDao()
    private val curatedRssRepository = CuratedRssRepository(context)

    fun getSubscribedRadios() = radioDao.getSubscribedRadios()
    fun getAllRadios() = radioDao.getAllRadios()
    suspend fun insertRadio(radio: RadioStationEntity) = radioDao.insertRadio(radio)
    suspend fun updateRadioSubscription(id: String, subscribed: Boolean) = radioDao.updateSubscription(id, subscribed)
    suspend fun deleteRadio(radio: RadioStationEntity) = radioDao.deleteRadio(radio)
    suspend fun getRadioCount() = radioDao.getRadioCount()

    fun getPendingRecordings() = radioDao.getPendingRecordings()
    suspend fun insertScheduledRecording(recording: ScheduledRecordingEntity) = radioDao.insertScheduledRecording(recording)
    suspend fun markRecordingAsCompleted(id: String) = radioDao.markRecordingAsCompleted(id)
    suspend fun deleteScheduledRecording(recording: ScheduledRecordingEntity) = radioDao.deleteScheduledRecording(recording)

    private val syncMutex = Mutex()
    private val repositoryScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, t -> Log.e("CastRepository", "Uncaught coroutine error", t) }
    )
    private val prefs = context.getSharedPreferences("castflow_discover_cache", Context.MODE_PRIVATE)

    val allEpisodes: Flow<List<PodcastEpisode>> = episodeDao.getAllEpisodes()
    val favoriteEpisodes: Flow<List<PodcastEpisode>> = episodeDao.getLikedEpisodes()
    val offlineEpisodes: Flow<List<PodcastEpisode>> = episodeDao.getOfflineEpisodes()
    val downloadedEpisodes: Flow<List<PodcastEpisode>> = episodeDao.getDownloadedEpisodes()
    val historyEpisodes: Flow<List<PodcastEpisode>> = episodeDao.getHistoryEpisodes()
    val allPlaylists: Flow<List<Playlist>> = playlistDao.getAllPlaylists()
    val userStats: Flow<UserStats?> = userStatsDao.getUserStats()
    val allCreatorMetrics: Flow<List<CreatorPerformance>> = creatorPerformanceDao.getAllCreatorMetrics()
    val allSubscribedChannels: Flow<List<PodcastChannel>> = podcastChannelDao.getSubscribedChannels()
    val allChannels: Flow<List<PodcastChannel>> = podcastChannelDao.getAllChannels()

    private val _recommendations = MutableStateFlow<List<PodcastEpisode>>(emptyList())
    val recommendations: Flow<List<PodcastEpisode>> = _recommendations

    init {
        remoteConfigRepository.getEndpoints()
            .onEach { endpoints ->
                ApplePodcastClient.setBaseUrl(endpoints.apple_itunes_base_url)
            }
            .launchIn(repositoryScope)
    }

    suspend fun syncDiscoverData(forceRefresh: Boolean = false) =
        CastDiscoverSyncHelper.syncDiscoverData(
            forceRefresh = forceRefresh,
            syncMutex = syncMutex,
            prefs = prefs,
            podcastChannelDao = podcastChannelDao,
            onSeedFallback = ::seedInitialPodcastData
        )

    suspend fun fetchPodcastsByCategory(category: String) =
        CastDiscoverSyncHelper.fetchPodcastsByCategory(
            category = category,
            remoteConfigRepository = remoteConfigRepository,
            rssParser = rssParser,
            episodeDao = episodeDao
        )

    suspend fun seedInitialPodcastData() = coroutineScope {
        try {
            Log.d("CastRepository", "Starting seeding exclusively from Google Sheets CMS (LydraSheetRepository)...")
            LydraSheetRepository.getInstance(context).fetchAndSyncSheet(forceRefresh = true)
        } catch (e: Exception) {
            Log.e("CastRepository", "Error syncing data from LydraSheetRepository", e)
        }
    }

    suspend fun checkAndSeedDatabase() = withContext(Dispatchers.IO) {
        try {
            LydraSheetRepository.getInstance(context).fetchAndSyncSheet(forceRefresh = false)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun getPodcastRecommendations(
        userHistory: String,
        language: String,
        category: String? = null
    ): List<PodcastEpisode> {
        if (!category.isNullOrBlank() && category != "Todos") {
            fetchPodcastsByCategory(category)
        }

        val allEpisodesList = episodeDao.getAllEpisodes().firstOrNull() ?: emptyList()
        val subbedChannels = podcastChannelDao.getSubscribedChannels().firstOrNull() ?: emptyList()
        val subbedEpisodes = allEpisodesList.filter { ep -> subbedChannels.any { it.feedUrl == ep.feedUrl } }

        val multiRegionTrending = try {
            ApplePodcastClient.searchMultiRegion(category ?: "podcast", limitPerRegion = 100)
        } catch (_: Exception) {
            emptyList()
        }

        val feedInput = FeedInput(category = category, language = language)
        val (recommendations, _) = RecommendationEngine.getRecommendations(
            input = feedInput,
            allEpisodes = allEpisodesList,
            subscribedEpisodes = subbedEpisodes,
            trendingPodcasts = multiRegionTrending
        )

        return recommendations.map { rec ->
            PodcastEpisode(
                id = rec.id,
                title = rec.title,
                description = RecommendationEngine.cleanHtmlAndTruncate(rec.title, 120),
                creatorName = rec.author,
                creatorAvatar = rec.imageUrl,
                topic = rec.category,
                audioUrl = rec.audio,
                cutStartMs = 0L,
                cutEndMs = 600000L,
                fullDuration = "15:00",
                fullDurationMs = 900000L,
                cutDuration = "15:00",
                youtubeUrl = "",
                likesCount = 100,
                sharesCount = 30,
                tipsCount = 5,
                summaryText = null
            )
        }
    }

    suspend fun fetchChannelFromRss(feedUrl: String): PodcastChannel? =
        CastRssSyncHelper.fetchChannelFromRss(feedUrl, rssParser, podcastChannelDao, episodeDao)

    suspend fun syncChannel(channel: PodcastChannel) {
        val episodes = fetchAndParseRssFeed(
            feedUrl = channel.feedUrl,
            topic = channel.category,
            defaultCreator = channel.title,
            fallbackImage = channel.imageUrl
        )
        insertEpisodes(episodes)
    }

    suspend fun upsertChannel(channel: PodcastChannel) {
        podcastChannelDao.upsertChannel(channel)
    }

    suspend fun fetchAndParseRssFeed(
        feedUrl: String,
        topic: String,
        defaultCreator: String,
        fallbackImage: String,
        language: String = "Português"
    ): List<PodcastEpisode> = CastRssSyncHelper.fetchAndParseRssFeed(
        rssParser = rssParser,
        feedUrl = feedUrl,
        topic = topic,
        defaultCreator = defaultCreator,
        fallbackImage = fallbackImage,
        language = language
    )

    suspend fun toggleLikeEpisode(id: String) {
        val episode = episodeDao.getEpisodeById(id) ?: return
        val newLiked = !episode.isLiked
        val newLikesCount = if (newLiked) episode.likesCount + 1 else episode.likesCount - 1
        episodeDao.insertEpisode(episode.copy(isLiked = newLiked, likesCount = newLikesCount))
    }

    suspend fun toggleDownloadEpisode(id: String) {
        val episode = episodeDao.getEpisodeById(id) ?: return
        val dm = DownloadManager(context.applicationContext)
        val syncRepo = CloudSyncRepository.getInstance(context.applicationContext)
        val userPrefs = UserPreferencesRepository(context.applicationContext)
        if (dm.isDownloaded(episode)) {
            dm.deleteDownload(episode)
            syncRepo.syncDownloadedEpisode(id, false)
        } else {
            val wifiOnly = userPrefs.downloadWifiOnlyFlow.first()
            val ok = dm.downloadEpisode(episode, wifiOnly = wifiOnly)
            if (ok) syncRepo.syncDownloadedEpisode(id, true)
        }
    }

    suspend fun generateAndSaveAISummary(
        episode: PodcastEpisode,
        forceRefresh: Boolean = false,
        transcriptSnippet: String? = null
    ): String {
        val existing = episodeDao.getEpisodeById(episode.id)
        val existingSummary = existing?.summaryText
        val canReuseExisting = !forceRefresh &&
            !existingSummary.isNullOrBlank() &&
            (!GeminiClient.isAiReady() || !GeminiEpisodeInsightsHelper.isLocalOrPlaceholderSummary(existingSummary))
        if (canReuseExisting && existingSummary != null) {
            return existingSummary
        }
        if (existing == null) episodeDao.insertEpisode(episode)

        val summary = GeminiEpisodeInsightsHelper.generateRichEpisodeSummary(
            episode = existing ?: episode,
            transcriptSnippet = transcriptSnippet
        )
        episodeDao.updateSummary(episode.id, summary)
        return summary
    }

    suspend fun createPlaylist(name: String, theme: String, episodeIds: List<String>) {
        playlistDao.insertPlaylist(Playlist(name = name, theme = theme, episodeIds = episodeIds.joinToString(",")))
    }

    suspend fun deletePlaylist(playlist: Playlist) = playlistDao.deletePlaylist(playlist)

    suspend fun tipCreator(creatorName: String, coinAmount: Int): Boolean {
        val currentUserStats = userStatsDao.getUserStats().firstOrNull() ?: return false
        if (currentUserStats.balanceTips < coinAmount) return false

        userStatsDao.insertOrUpdateUserStats(
            currentUserStats.copy(
                balanceTips = currentUserStats.balanceTips - coinAmount,
                totalPoints = currentUserStats.totalPoints + (coinAmount * 2)
            )
        )

        val matchCreator = creatorPerformanceDao.getAllCreatorMetrics().firstOrNull()?.find { it.creatorName == creatorName }
        if (matchCreator != null) {
            creatorPerformanceDao.insertCreatorMetrics(
                matchCreator.copy(totalEarnedTips = matchCreator.totalEarnedTips + coinAmount)
            )
        }
        return true
    }

    suspend fun incrementListeningTime(seconds: Float) {
        val stats = userStatsDao.getUserStats().firstOrNull() ?: return
        val incrementedMinutes = seconds / 60f
        val newTodayMinutes = stats.todayMinutesListened + incrementedMinutes

        var newPoints = stats.totalPoints + (seconds * 0.1f).toInt()
        var newLevel = stats.level
        val pointsNeededForNextLevel = newLevel * 500
        if (newPoints >= pointsNeededForNextLevel) {
            newLevel += 1
            newPoints -= pointsNeededForNextLevel
        }

        userStatsDao.insertOrUpdateUserStats(
            stats.copy(todayMinutesListened = newTodayMinutes, totalPoints = newPoints, level = newLevel)
        )
    }

    suspend fun getEpisodeById(id: String): PodcastEpisode? = episodeDao.getEpisodeById(id)
    fun getEpisodesByFeedUrl(feedUrl: String): Flow<List<PodcastEpisode>> = episodeDao.getEpisodesByFeedUrl(feedUrl)

    suspend fun getEpisodesByFeedUrlSync(feedUrl: String): List<PodcastEpisode> {
        for (variant in com.example.data.api.AppleIdAndUrlHelper.normalizeFeedUrlVariants(feedUrl)) {
            val list = episodeDao.getEpisodesByFeedUrl(variant).firstOrNull().orEmpty()
            if (list.isNotEmpty()) return list
        }
        return emptyList()
    }

    fun getEpisodesForPodcast(podcastId: String): Flow<List<EpisodeEntity>> = episodeEntityDao.getEpisodesForPodcast(podcastId)
    suspend fun insertEpisode(episode: PodcastEpisode) = upsertEpisodesPreservingUserState(episodeDao, listOf(episode))
    suspend fun deleteEpisode(episode: PodcastEpisode) = episodeDao.deleteEpisode(episode)
    suspend fun clearAllOfflineEpisodes() = episodeDao.clearAllOfflineEpisodes()

    suspend fun recordEpisodePlaybackStarted(
        episode: PodcastEpisode,
        positionMs: Long = episode.playbackPositionMs,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        if (episode.id.isBlank()) return
        val existing = episodeDao.getEpisodeById(episode.id)
        if (existing == null) {
            episodeDao.insertEpisode(
                episode.copy(
                    playbackPositionMs = positionMs.coerceAtLeast(episode.playbackPositionMs),
                    lastPlayedTimestamp = timestampMs
                )
            )
        } else {
            val mergedPos = if (positionMs > 0L) positionMs else existing.playbackPositionMs
            episodeDao.updatePlaybackProgress(episode.id, mergedPos, timestampMs)
        }
    }

    suspend fun updateEpisodeProgress(id: String, position: Long) =
        episodeDao.updatePlaybackProgress(id, position, System.currentTimeMillis())

    suspend fun recordEpisodeProgress(
        episode: PodcastEpisode,
        position: Long,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        if (episode.id.isBlank()) return
        val existing = episodeDao.getEpisodeById(episode.id)
        if (existing == null) {
            episodeDao.insertEpisode(
                episode.copy(
                    playbackPositionMs = position.coerceAtLeast(0L),
                    lastPlayedTimestamp = timestampMs
                )
            )
        } else {
            episodeDao.updatePlaybackProgress(episode.id, position.coerceAtLeast(0L), timestampMs)
        }
    }

    suspend fun updateEpisodeDuration(id: String, durationMs: Long) = episodeDao.updateFullDuration(id, durationMs)
    suspend fun markEpisodeListened(id: String) = episodeDao.markEpisodeListened(id)
    suspend fun getEpisodeProgress(id: String): Long = episodeDao.getPlaybackPosition(id) ?: 0L

    suspend fun claimDailyChallenge(challengeId: String, rewardPoints: Int) {
        val stats = userStatsDao.getUserStats().firstOrNull() ?: return
        val currentChallenges = stats.completedChallengeIds.split(",").filter { it.isNotEmpty() }.toMutableList()
        if (!currentChallenges.contains(challengeId)) {
            currentChallenges.add(challengeId)
            userStatsDao.insertOrUpdateUserStats(
                stats.copy(completedChallengeIds = currentChallenges.joinToString(","), totalPoints = stats.totalPoints + rewardPoints)
            )
        }
    }

    suspend fun getChannelByUrl(feedUrl: String): PodcastChannel? {
        for (variant in com.example.data.api.AppleIdAndUrlHelper.normalizeFeedUrlVariants(feedUrl)) {
            podcastChannelDao.getChannelByUrl(variant)?.let { return it }
        }
        val normalizedTarget = UrlSanitizer.normalizeFeedUrlKey(feedUrl)
        val targetCollectionId = com.example.data.api.AppleIdAndUrlHelper.extractAppleCollectionId(feedUrl)
        val all = podcastChannelDao.getAllChannels().firstOrNull().orEmpty()
        return all.firstOrNull { ch ->
            (normalizedTarget.isNotBlank() && UrlSanitizer.normalizeFeedUrlKey(ch.feedUrl) == normalizedTarget) ||
                (targetCollectionId != null &&
                    com.example.data.api.AppleIdAndUrlHelper.extractAppleCollectionId(ch.channelId) == targetCollectionId)
        }
    }

    suspend fun subscribeChannel(channel: PodcastChannel): PodcastChannel {
        val existing = podcastChannelDao.getChannelByUrl(channel.feedUrl)
        val merged = PodcastChannel(
            feedUrl = channel.feedUrl,
            channelId = channel.channelId.ifBlank { existing?.channelId ?: channel.feedUrl },
            title = channel.title.takeIf { it.isNotBlank() && it != "Podcast" && it != "Podcast RSS" }
                ?: existing?.title?.takeIf { it.isNotBlank() }
                ?: "Podcast",
            description = channel.description.takeIf { it.isNotBlank() && !it.startsWith("Canal de podcast") }
                ?: existing?.description?.takeIf { it.isNotBlank() }
                ?: channel.description,
            imageUrl = UrlSanitizer.sanitizeUrl(channel.imageUrl).ifBlank { UrlSanitizer.sanitizeUrl(existing?.imageUrl) },
            rssImageUrl = UrlSanitizer.sanitizeUrl(channel.rssImageUrl).ifBlank { UrlSanitizer.sanitizeUrl(existing?.rssImageUrl) },
            category = channel.category.takeIf { it.isNotBlank() && it != "Podcast" && it != "Inscrito" }
                ?: existing?.category?.takeIf { it.isNotBlank() }
                ?: channel.category.ifBlank { "Podcast" },
            isSubscribed = true,
            region = channel.region.takeIf { it.isNotBlank() && it != "Internacional" }
                ?: existing?.region
                ?: channel.region,
            language = channel.language.ifBlank { existing?.language ?: "Português" },
            duration = channel.duration.ifBlank { existing?.duration ?: "Longa" },
            authorityScore = maxOf(channel.authorityScore, existing?.authorityScore ?: 0),
            lastUpdatedTimestamp = System.currentTimeMillis(),
            ratingAverage = if (channel.ratingAverage > 0f) channel.ratingAverage else (existing?.ratingAverage ?: 0f),
            ratingCount = maxOf(channel.ratingCount, existing?.ratingCount ?: 0),
            lastEpisodePubDateMs = maxOf(channel.lastEpisodePubDateMs, existing?.lastEpisodePubDateMs ?: 0L)
        )
        podcastChannelDao.upsertChannel(merged)
        return merged
    }

    suspend fun enrichChannelMetadataIfNeeded(feedUrl: String): PodcastChannel? =
        CastDiscoverSyncHelper.enrichChannelMetadataIfNeeded(
            feedUrl = feedUrl,
            podcastChannelDao = podcastChannelDao,
            fetchFromRss = ::fetchChannelFromRss
        )

    suspend fun updateSubscriptionStatus(feedUrl: String, isSubscribed: Boolean) {
        val existing = getChannelByUrl(feedUrl)
        if (existing != null) podcastChannelDao.upsertChannel(existing.copy(isSubscribed = isSubscribed))
        else podcastChannelDao.updateSubscriptionStatus(feedUrl, isSubscribed)
    }

    suspend fun unsubscribeChannel(feedUrl: String) = updateSubscriptionStatus(feedUrl, false)

    suspend fun insertEpisodes(episodes: List<PodcastEpisode>) {
        if (episodes.isNotEmpty()) upsertEpisodesPreservingUserState(episodeDao, episodes)
    }

    companion object {
        suspend fun upsertEpisodesPreservingUserState(
            episodeDao: EpisodeDao,
            episodes: List<PodcastEpisode>
        ) = CastRssSyncHelper.upsertEpisodesPreservingUserState(episodeDao, episodes)
    }

    suspend fun updateEpisodeChaptersJson(episodeId: String, chaptersJson: String) =
        episodeDao.updateChaptersJson(episodeId, chaptersJson)

    suspend fun updateEpisodeSummaryText(episodeId: String, summary: String) =
        episodeDao.updateSummary(episodeId, summary)

    fun getSubscribedPodcastIds(): Flow<List<String>> = podcastChannelDao.getSubscribedChannels().map { it.map { ch -> ch.feedUrl } }
    fun searchPodcasts(query: String): Flow<List<PodcastEntity>> = db.podcastDao().searchPodcasts(query)
    fun searchEpisodes(query: String): Flow<List<PodcastEpisode>> = episodeDao.searchEpisodes(query)

    suspend fun subscribeChannelById(podcast: PodcastEpisode) {
        subscribeChannel(
            PodcastChannel(
                feedUrl = podcast.feedUrl,
                channelId = podcast.channelId,
                title = podcast.creatorName,
                description = "Podcast subscrito",
                imageUrl = podcast.creatorAvatar,
                category = podcast.topic,
                isSubscribed = true
            )
        )
    }

    suspend fun unsubscribeChannelById(channelId: String) = podcastChannelDao.updateSubscriptionStatus(channelId, false)
    fun getCuratedFeedsByCategory(category: String): Flow<List<PodcastChannel>> = curatedRssRepository.getFeedsByCategory(category)
    fun getCuratedFeedsByZone(zone: String): Flow<List<PodcastChannel>> = curatedRssRepository.getFeedsByZone(zone)

    data class RssFeedItem(
        val url: String,
        val category: String,
        val title: String,
        val language: String
    )

    suspend fun syncEpisodesFromFeeds(feeds: List<RssFeedItem>) =
        CastRssSyncHelper.syncEpisodesFromFeeds(feeds, rssParser, podcastChannelDao, episodeDao)

    suspend fun refreshLibraryData(
        onAutoRoutedEpisodes: (playNext: List<PodcastEpisode>, playLast: List<PodcastEpisode>) -> Unit = { _, _ -> }
    ) = CastRssSyncHelper.refreshLibraryData(
        rssParser = rssParser,
        podcastChannelDao = podcastChannelDao,
        episodeDao = episodeDao,
        profileDao = db.podcastPlaybackProfileDao(),
        onAutoRoutedEpisodes = onAutoRoutedEpisodes
    )
}
