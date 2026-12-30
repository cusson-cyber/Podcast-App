package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.core.player.ActiveEpisodeSnapshotDto
import com.example.core.player.PlaybackHandoffCandidate
import com.example.core.player.PlaybackHandoffPlanner
import com.example.core.player.PlaybackManager
import com.example.data.UserPreferencesRepository
import com.example.data.database.AppDatabase
import com.example.data.database.BookmarkHelper
import com.example.data.database.ListeningStats
import com.example.data.database.PodcastChannel
import com.example.data.rss.PodcastUrlResolver
import com.example.data.rss.RssParser
import com.example.feature.discover.DiscoveryCategoryMode
import com.example.feature.discover.DiscoveryCategoryPrefsStore
import com.example.feature.discover.DiscoveryRegion
import com.example.feature.discover.DiscoveryRegionPrefs
import com.example.ui.theme.AppTheme
import com.example.ui.theme.currentAppTheme
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

internal object CloudBackupSyncCoordinator {
    private const val TAG = "CloudSync"
    private val backgroundScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, t -> Log.e(TAG, "Uncaught backup coroutine error", t) }
    )

    suspend fun buildBackupPayload(context: Context, db: AppDatabase): PodcastBackup {
        val now = System.currentTimeMillis()
        val channels = db.podcastChannelDao().getSubscribedChannels().first()
        val subscribedIds = channels.map { it.getCanonicalId() }
        val channelSummaries = channels.map {
            SubscribedChannelSummary(
                feedUrl = it.feedUrl,
                title = it.title,
                imageUrl = it.displayImageUrl,
                description = it.description,
                category = it.category,
                language = it.language
            )
        }
        val playlists = db.playlistDao().getAllPlaylists().first().map { it.id.toString() }
        val episodes = db.episodeDao().getAllEpisodes().first()

        val progressMap = episodes.associate { it.id to it.playbackPositionMs }
        val prefs = UserPreferencesRepository(context)
        val likedIds = episodes.filter { it.isLiked }.map { it.id }
        val savedIds = prefs.savedEpisodeIdsFlow.first().toList()
        val historyIds = prefs.historyEpisodeIdsFlow.first().distinct().take(com.example.core.player.UpNextQueueStateHelper.MAX_PREVIOUS_SIZE)

        val lastTab = prefs.getLastTab()
        val playbackState = prefs.getLastPlaybackState()
        val theme = prefs.getTheme() ?: currentAppTheme

        val queue = prefs.queueFlow.first()
        val selectedTopic = prefs.selectedTopicFlow.first()
        val speed = prefs.playbackSpeedFlow.first()
        val skipIntro = prefs.skipIntroMsFlow.first()
        val skipOutro = prefs.skipOutroMsFlow.first()
        val autoPlay = prefs.autoPlayNextFlow.first()
        val completed = prefs.completedEpisodeIdsFlow.first().toList()
        val dm = DownloadManager(context)
        val roomDownloadedIds = episodes
            .filter { it.isDownloaded && dm.isDownloaded(it) }
            .map { it.id }
        val prefsDownloadedIds = prefs.downloadedEpisodeIdsFlow.first()
        val downloaded = (prefsDownloadedIds + roomDownloadedIds).distinct().take(5000)
        val followed = prefs.followedCreatorIdsFlow.first().toList()
        val shared = prefs.sharedEpisodeIdsFlow.first().toList()
        val blacklisted = prefs.blacklistedShowIdsFlow.first().toList()
        val likedShows = prefs.likedShowIdsFlow.first().toList()
        val totalMinutes = prefs.totalMinutesListenedFlow.first()
        val dailyMinutes = prefs.dailyListeningMinutesFlow.first()
        val bookmarks = prefs.bookmarksFlow.first()
        val userProfile = prefs.userBehaviorProfileFlow.first()
        val streakDays = prefs.streakDaysFlow.first()
        val lastStreakDate = prefs.lastStreakDateMsFlow.first()
        val collectionFolders = prefs.collectionFoldersFlow.first()

        val smartFolders = db.smartFolderDao().getAllFolders().first()
        val smartFolderRefs = db.smartFolderDao().getAllCrossRefs().first()

        val liveActiveEp = PlaybackManager.activeEpisodeState.value
        val livePosMs = PlaybackManager.currentPositionMs.value
        val localDeviceId = prefs.getOrCreateDeviceId()
        val localDeviceName = prefs.getDeviceName()
        val storedPlaybackUpdatedAt = prefs.getLastPlaybackUpdatedAt()
        val storedPlaybackDeviceId = prefs.getLastPlaybackDeviceId()
        val storedPlaybackDeviceName = prefs.getLastPlaybackDeviceName()
        val storedSnapshot = prefs.getLastActiveEpisodeSnapshot()

        val effectiveEpisodeId = liveActiveEp?.id ?: playbackState?.first
        val effectivePositionMs = if (liveActiveEp != null) livePosMs else playbackState?.second
        val effectiveDeviceId = if (liveActiveEp != null) localDeviceId else (storedPlaybackDeviceId ?: localDeviceId)
        val effectiveDeviceName = if (liveActiveEp != null) localDeviceName else (storedPlaybackDeviceName ?: localDeviceName)
        val effectivePlaybackUpdatedAt = if (liveActiveEp != null) now else (storedPlaybackUpdatedAt ?: now)
        val effectiveSnapshot = liveActiveEp?.let { ActiveEpisodeSnapshotDto.fromEpisode(it) }
            ?: effectiveEpisodeId?.let { id ->
                db.episodeDao().getEpisodeById(id)?.let { ActiveEpisodeSnapshotDto.fromEpisode(it) }
            }
            ?: storedSnapshot

        return PodcastBackup(
            subscribedPodcastIds = subscribedIds,
            subscribedChannels = channelSummaries,
            playlistIds = playlists,
            episodeProgress = progressMap,
            likedEpisodeIds = likedIds,
            savedEpisodeIds = savedIds,
            historyEpisodeIds = historyIds,
            lastUpdated = now,
            themePreference = theme.name,
            lastTabRoute = lastTab,
            activeEpisodeId = effectiveEpisodeId,
            lastPlaybackPositionMs = effectivePositionMs,
            queue = queue,
            selectedTopic = selectedTopic,
            playbackSpeed = speed,
            skipIntroMs = skipIntro,
            skipOutroMs = skipOutro,
            autoPlayNext = autoPlay,
            completedEpisodeIds = completed,
            downloadedEpisodeIds = downloaded,
            bookmarks = bookmarks,
            listeningStats = ListeningStats(
                totalMinutesListened = totalMinutes,
                dailyListeningMinutes = dailyMinutes
            ),
            likedShowIds = likedShows,
            blacklistedShowIds = blacklisted,
            followedCreatorIds = followed,
            sharedEpisodeIds = shared,
            userBehaviorProfile = userProfile,
            creationDate = now,
            smartFolders = smartFolders,
            smartFolderCrossRefs = smartFolderRefs,
            collectionFolders = collectionFolders,
            streakDays = streakDays,
            lastStreakDateMs = lastStreakDate,
            lastDeviceId = effectiveDeviceId,
            lastDeviceName = effectiveDeviceName,
            activePlaybackUpdatedAt = effectivePlaybackUpdatedAt,
            activeEpisodeSnapshot = effectiveSnapshot,
            autoFollowTranscript = TranscriptSyncPreferences.isAutoFollowEnabled(context),
            savedSmartSummaries = TranscriptSyncPreferences.collectCompactSummariesForSync(db),
            archivedEpisodeIds = TriageBackupSyncHelper.collectArchivedIds(db),
            channelRoutingRules = TriageBackupSyncHelper.collectChannelRoutingRules(db),
            discoveryRegion = DiscoveryRegionPrefs.get(context).code,
            discoveryCategoryMode = DiscoveryCategoryPrefsStore.getMode(context).value,
            discoveryCategoryKeys = DiscoveryCategoryPrefsStore.getSelectedKeys(context).toList()
        )
    }

    suspend fun evaluateHandoffCandidate(
        context: Context,
        db: AppDatabase,
        backup: PodcastBackup
    ): PlaybackHandoffCandidate? {
        val prefs = UserPreferencesRepository(context)
        val localDeviceId = prefs.getOrCreateDeviceId()
        val completedIds = prefs.completedEpisodeIdsFlow.first()
        val localPlayback = prefs.getLastPlaybackState()
        val localPlaybackUpdatedAt = prefs.getLastPlaybackUpdatedAt()
        val localPlaybackDeviceId = prefs.getLastPlaybackDeviceId()
        val dismissedSig = prefs.getDismissedHandoffSignature()
        val liveActive = PlaybackManager.activeEpisodeState.value
        val isPlayingLocally = PlaybackManager.isPlaying.value

        val resolvedEp = backup.activeEpisodeId
            ?.takeIf { it.isNotBlank() }
            ?.let { id -> db.episodeDao().getEpisodeById(id) }
        val snapshotEp = backup.activeEpisodeSnapshot
            ?.takeIf { it.id.isNotBlank() || it.title.isNotBlank() }
            ?.toPodcastEpisode(backup.lastPlaybackPositionMs ?: 0L)

        val effectiveLocalUpdatedAt = if (localPlaybackDeviceId == null || localPlaybackDeviceId == localDeviceId) {
            localPlaybackUpdatedAt
        } else {
            0L
        }

        return PlaybackHandoffPlanner.evaluateCandidate(
            remoteEpisodeId = backup.activeEpisodeId,
            remotePositionMs = backup.lastPlaybackPositionMs,
            remoteDeviceId = backup.lastDeviceId,
            remoteDeviceName = backup.lastDeviceName,
            remotePlaybackUpdatedAtMs = backup.activePlaybackUpdatedAt,
            remoteBackupUpdatedAtMs = backup.lastUpdated,
            remoteEpisodeSnapshot = snapshotEp,
            resolvedEpisode = resolvedEp,
            completedEpisodeIds = completedIds,
            localDeviceId = localDeviceId,
            localLastPlaybackEpisodeId = localPlayback?.first,
            localLastPlaybackPositionMs = localPlayback?.second,
            localLastPlaybackUpdatedAtMs = effectiveLocalUpdatedAt,
            currentlyPlayingEpisodeId = liveActive?.id,
            isCurrentlyPlayingLocally = isPlayingLocally,
            dismissedSignature = dismissedSig
        )
    }

    suspend fun restoreBackupPayload(
        context: Context,
        db: AppDatabase,
        backup: PodcastBackup,
        onUploadMissingLocalDownloads: suspend () -> Unit
    ) {
        withContext(Dispatchers.IO) {
            Log.d(TAG, "Restoring backup state to local DB")
            val prefs = UserPreferencesRepository(context)
            val localLastUpdated = prefs.getLastUpdated()
            val localSubscribedCount = db.podcastChannelDao().getSubscribedChannels().first().size

            if (localLastUpdated != null && localLastUpdated >= backup.lastUpdated && localSubscribedCount > 0) {
                Log.d(TAG, "Local data is newer and has channels ($localLastUpdated >= ${backup.lastUpdated}, count=$localSubscribedCount). Skipping cloud restore.")
                return@withContext
            }

            val currentLocalTheme = prefs.getTheme()
            if (!backup.themePreference.isNullOrEmpty() && currentLocalTheme == null) {
                try {
                    val restoredTheme = AppTheme.valueOf(backup.themePreference)
                    prefs.saveTheme(restoredTheme)
                    currentAppTheme = restoredTheme
                } catch (_: Exception) {
                    Log.e(TAG, "Invalid theme from cloud: ${backup.themePreference}")
                }
            }

            if (!backup.lastTabRoute.isNullOrEmpty()) {
                prefs.saveLastActiveTab(backup.lastTabRoute)
            }
            if (!backup.discoveryRegion.isNullOrBlank()) {
                DiscoveryRegionPrefs.set(context, DiscoveryRegion.fromRaw(backup.discoveryRegion))
            }
            if (!backup.discoveryCategoryMode.isNullOrBlank() || backup.discoveryCategoryKeys.isNotEmpty()) {
                DiscoveryCategoryPrefsStore.set(context, DiscoveryCategoryMode.fromRaw(backup.discoveryCategoryMode), backup.discoveryCategoryKeys)
            }

            if (!backup.activeEpisodeId.isNullOrEmpty()) {
                val remotePlaybackUpdatedAt = (backup.activePlaybackUpdatedAt ?: 0L)
                    .takeIf { it > 0L } ?: backup.lastUpdated
                val localPlaybackUpdatedAt = prefs.getLastPlaybackUpdatedAt() ?: 0L
                val localDeviceId = prefs.getOrCreateDeviceId()
                val localPlaybackDeviceId = prefs.getLastPlaybackDeviceId()
                val localDevicePlayedMoreRecently =
                    localPlaybackDeviceId == localDeviceId && localPlaybackUpdatedAt > remotePlaybackUpdatedAt
                if (!localDevicePlayedMoreRecently) {
                    prefs.saveRestoredPlaybackState(
                        episodeId = backup.activeEpisodeId,
                        positionMs = backup.lastPlaybackPositionMs ?: 0L,
                        updatedAtMs = remotePlaybackUpdatedAt,
                        sourceDeviceId = backup.lastDeviceId,
                        sourceDeviceName = backup.lastDeviceName,
                        snapshot = backup.activeEpisodeSnapshot
                    )
                }
            }

            prefs.saveLastUpdated(backup.lastUpdated)

            val allSubscribedUrls = restoreSubscribedChannels(db, backup)
            hydrateSubscribedFeeds(db, backup, allSubscribedUrls)
            mergeUserProgressAndCollections(db, prefs, backup, remoteIsNewer = backup.lastUpdated > (localLastUpdated ?: 0L))
            TranscriptSyncPreferences.setAutoFollowEnabled(context, backup.autoFollowTranscript)
            TranscriptSyncPreferences.restoreCompactSummariesFromSync(db, backup.savedSmartSummaries)
            TriageBackupSyncHelper.restoreTriageAndRouting(db, backup)
            syncRestoredDownloads(context, db, prefs, backup, localLastUpdated, onUploadMissingLocalDownloads)

            Log.d(TAG, "Backup merged successfully with local data. Persistence guaranteed.")
        }
    }

    private suspend fun restoreSubscribedChannels(db: AppDatabase, backup: PodcastBackup): Set<String> {
        val currentChannels = db.podcastChannelDao().getSubscribedChannels().first()
        val currentFeedUrls = currentChannels.map { it.feedUrl }.toSet()
        val remoteSummaries = backup.subscribedChannels
        val remoteFeedUrls = remoteSummaries.map { it.feedUrl }.toSet()

        remoteSummaries.forEach { summary ->
            if (summary.feedUrl.isNotBlank()) {
                val localMatch = db.podcastChannelDao().getChannelByUrl(summary.feedUrl)
                if (localMatch == null) {
                    db.podcastChannelDao().upsertChannel(
                        PodcastChannel(
                            feedUrl = summary.feedUrl,
                            channelId = summary.feedUrl,
                            title = summary.title.ifBlank { "Podcast" },
                            description = summary.description.ifBlank { "Canal de Podcast" },
                            imageUrl = summary.imageUrl.ifBlank { "" },
                            category = summary.category,
                            isSubscribed = true,
                            language = summary.language,
                            lastUpdatedTimestamp = backup.lastUpdated
                        )
                    )
                } else {
                    db.podcastChannelDao().upsertChannel(
                        localMatch.copy(
                            isSubscribed = true,
                            imageUrl = localMatch.imageUrl.ifBlank { summary.imageUrl },
                            title = if (localMatch.title.isBlank() || localMatch.title == "Podcast") {
                                summary.title.ifBlank { localMatch.title }
                            } else {
                                localMatch.title
                            }
                        )
                    )
                }
            }
        }
        return currentFeedUrls + remoteFeedUrls
    }

    private suspend fun hydrateSubscribedFeeds(
        db: AppDatabase,
        backup: PodcastBackup,
        allSubscribedUrls: Set<String>
    ) {
        val allFeedUrlsToHydrate = allSubscribedUrls
            .filter { it.startsWith("http://") || it.startsWith("https://") }
            .distinct()

        allFeedUrlsToHydrate.forEach { feedUrl ->
            try {
                val existingEpisodes = db.episodeDao().getEpisodesByFeedUrl(feedUrl).first()
                if (existingEpisodes.isEmpty()) {
                    Log.d(TAG, "Hydrating missing episodes for $feedUrl...")
                    val resolvedUrl = runCatching { PodcastUrlResolver.resolvePodcastUrl(feedUrl) }.getOrDefault(feedUrl)
                    val connection = URL(resolvedUrl).openConnection() as HttpURLConnection
                    connection.connectTimeout = 15000
                    connection.readTimeout = 20000
                    connection.setRequestProperty("User-Agent", "LydraCast-Android-App/1.0")
                    val xmlText = connection.inputStream.bufferedReader().use { it.readText() }
                    val parseResult = RssParser().parseResult(xmlText, feedUrl)
                    if (parseResult.episodes.isNotEmpty()) {
                        val existing = db.podcastChannelDao().getChannelByUrl(feedUrl)
                        val updatedChannel = parseResult.channel.copy(
                            feedUrl = feedUrl,
                            channelId = existing?.channelId?.takeIf { it.isNotBlank() } ?: parseResult.channel.channelId,
                            title = existing?.title?.takeIf { it.isNotBlank() && it != "Podcast" } ?: parseResult.channel.title,
                            imageUrl = existing?.imageUrl?.takeIf { it.isNotBlank() } ?: parseResult.channel.imageUrl,
                            rssImageUrl = parseResult.channel.rssImageUrl.ifBlank { existing?.rssImageUrl ?: "" },
                            category = existing?.category?.takeIf { it.isNotBlank() } ?: parseResult.channel.category,
                            isSubscribed = true
                        )
                        db.podcastChannelDao().upsertChannel(updatedChannel)
                        val bestImage = updatedChannel.displayImageUrl
                        db.episodeDao().insertEpisodes(parseResult.episodes.map { ep ->
                            ep.copy(feedUrl = feedUrl, creatorAvatar = ep.creatorAvatar.ifBlank { bestImage })
                        })
                        Log.d(TAG, "Podcast hydrated: $resolvedUrl")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to hydrate $feedUrl", e)
                val chInfo = backup.subscribedChannels.find { it.feedUrl == feedUrl }
                val current = db.podcastChannelDao().getChannelByUrl(feedUrl)
                if (current == null && chInfo != null) {
                    db.podcastChannelDao().upsertChannel(
                        PodcastChannel(
                            feedUrl = feedUrl,
                            channelId = feedUrl,
                            title = chInfo.title.ifBlank { "Podcast" },
                            description = chInfo.description.ifBlank { "Canal de podcast inscrito." },
                            imageUrl = chInfo.imageUrl,
                            category = chInfo.category,
                            isSubscribed = true
                        )
                    )
                } else {
                    db.podcastChannelDao().updateSubscriptionStatus(feedUrl, true)
                }
            }
        }
    }

    private suspend fun mergeUserProgressAndCollections(
        db: AppDatabase,
        prefs: UserPreferencesRepository,
        backup: PodcastBackup,
        remoteIsNewer: Boolean
    ) {
        val localLikedIds = db.episodeDao().getLikedEpisodes().first().map { it.id }.toSet()
        val mergedLikedIds = localLikedIds + backup.likedEpisodeIds.toSet()

        backup.episodeProgress.forEach { (id, position) ->
            val localPos = db.episodeDao().getPlaybackPosition(id) ?: 0L
            if (position > localPos) {
                db.episodeDao().updatePlaybackPosition(id, position)
            }
        }
        mergedLikedIds.forEach { id -> db.episodeDao().updateLikedState(id, true) }

        val localQueue = prefs.queueFlow.first().toSet()
        prefs.updateQueue((localQueue + backup.queue.toSet()).toList())

        val localCompleted = prefs.completedEpisodeIdsFlow.first()
        (localCompleted + backup.completedEpisodeIds.toSet()).forEach { prefs.markEpisodeCompleted(it) }

        val localHistory = prefs.historyEpisodeIdsFlow.first()
        val orderedHistory = (if (remoteIsNewer) backup.historyEpisodeIds + localHistory else localHistory + backup.historyEpisodeIds).distinct().take(com.example.core.player.UpNextQueueStateHelper.MAX_PREVIOUS_SIZE)
        prefs.updateHistory(orderedHistory)

        prefs.updateFollowedCreators(prefs.followedCreatorIdsFlow.first() + backup.followedCreatorIds.toSet())
        prefs.updateLikedShows(prefs.likedShowIdsFlow.first() + backup.likedShowIds.toSet())
        backup.blacklistedShowIds.forEach { prefs.registerDislike(it) }

        prefs.updateSkipIntroMs(backup.skipIntroMs, updateTimestamp = false)
        prefs.updateSkipOutroMs(backup.skipOutroMs, updateTimestamp = false)
        prefs.mergeListeningStats(
            remoteTotalMinutes = backup.listeningStats.totalMinutesListened,
            remoteDailyMinutes = backup.listeningStats.dailyListeningMinutes
        )
        val mergedBookmarks = BookmarkHelper.mergeBookmarks(
            local = prefs.bookmarksFlow.first(),
            remote = backup.bookmarks
        )
        prefs.updateBookmarks(mergedBookmarks, updateTimestamp = false)
        prefs.updateUserBehaviorProfile(backup.userBehaviorProfile)

        if (backup.streakDays > 0) prefs.updateStreak(backup.streakDays, backup.lastStreakDateMs)
        if (backup.collectionFolders.isNotEmpty()) prefs.updateCollectionFolders(backup.collectionFolders)

        backup.smartFolders.forEach { db.smartFolderDao().insertFolder(it) }
        backup.smartFolderCrossRefs.forEach { db.smartFolderDao().insertCrossRef(it) }
    }

    private suspend fun syncRestoredDownloads(
        context: Context,
        db: AppDatabase,
        prefs: UserPreferencesRepository,
        backup: PodcastBackup,
        localLastUpdated: Long?,
        onUploadMissingLocalDownloads: suspend () -> Unit
    ) {
        val dm = DownloadManager(context)
        val localPrefsDownloads = prefs.downloadedEpisodeIdsFlow.first()
        val roomDownloads = db.episodeDao().getDownloadedEpisodes().first()
        val validRoomDownloadIds = roomDownloads.filter { dm.isDownloaded(it) }.map { it.id }.toSet()
        val remoteDownloadIds = backup.downloadedEpisodeIds.toSet()

        val targetDownloadIds = if (localLastUpdated == null) {
            localPrefsDownloads + validRoomDownloadIds + remoteDownloadIds
        } else {
            remoteDownloadIds
        }

        prefs.updateDownloadedEpisodeIds(targetDownloadIds, updateTimestamp = false)

        if (localLastUpdated != null) {
            roomDownloads
                .filter { it.id !in targetDownloadIds }
                .forEach { dm.deleteDownload(it) }
        }

        val missingLocallyIds = targetDownloadIds.filter { id ->
            val ep = db.episodeDao().getEpisodeById(id)
            ep != null && !dm.isDownloaded(ep)
        }
        if (missingLocallyIds.isNotEmpty()) {
            val wifiOnly = prefs.downloadWifiOnlyFlow.first()
            if (!wifiOnly || dm.isWifiConnected()) {
                backgroundScope.launch {
                    missingLocallyIds.forEach { id ->
                        try {
                            val ep = db.episodeDao().getEpisodeById(id)
                            if (ep != null && !dm.isDownloaded(ep)) {
                                dm.downloadEpisode(ep, wifiOnly = wifiOnly)
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Falha ao baixar episódio sincronizado $id: ${e.message}")
                        }
                    }
                }
            }
        }

        if (localLastUpdated == null && (targetDownloadIds - remoteDownloadIds).isNotEmpty()) {
            backgroundScope.launch { onUploadMissingLocalDownloads() }
        }
    }
}
