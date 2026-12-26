package com.example.ui.viewmodel

import com.example.data.api.NavigationStagingCache
import com.example.data.api.ApplePodcastResult
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.model.CuratedFeedItem
import com.example.data.repository.SheetAlgorithmWeights
import com.example.feature.foryou.FeedInput
import com.example.feature.foryou.ForYouCountryFilter
import com.example.feature.foryou.ForYouDurationFilter
import com.example.feature.foryou.ForYouLanguageFilter
import com.example.feature.foryou.PodcastRecommendation
import com.example.feature.foryou.RecommendationEngine
import com.example.feature.foryou.toPodcastEpisode

internal data class FeedDiscoveryInputs(
    val episodes: List<PodcastEpisode>,
    val subbedChannels: List<PodcastChannel>,
    val trending: List<ApplePodcastResult>,
    val activeCategory: String,
    val likedIds: Set<String>,
    val blacklistedIds: Set<String>,
    val input: FeedInput,
    val sheetItems: List<CuratedFeedItem>,
    val duration: ForYouDurationFilter,
    val language: ForYouLanguageFilter,
    val country: ForYouCountryFilter = ForYouCountryFilter.ALL,
    val channelRegions: Map<String, String> = emptyMap(),
    val weights: SheetAlgorithmWeights
)

internal data class FeedDiscoveryResolution(
    val activeCategory: String,
    val distinctInternal: List<PodcastRecommendation>,
    val newHistory: List<String>,
    val effectiveExcludedIds: Set<String>,
    val blacklistedIds: Set<String>
)

internal object CastFeedDiscoveryHelper {

    /**
     * Ignores volatile playback position / timestamp ticks so saving playback progress every 5s
     * does not trigger a full For You feed recomputation or disturb active swiping.
     */
    fun sameFeedEpisodeCatalog(old: List<PodcastEpisode>, new: List<PodcastEpisode>): Boolean {
        if (old === new) return true
        if (old.size != new.size) return false
        for (i in old.indices) {
            val a = old[i]
            val b = new[i]
            if (a.id != b.id ||
                a.isListened != b.isListened ||
                a.isSavedForOffline != b.isSavedForOffline ||
                a.isDownloaded != b.isDownloaded ||
                a.topic != b.topic ||
                a.audioUrl != b.audioUrl ||
                (a.summaryText != null) != (b.summaryText != null)
            ) {
                return false
            }
        }
        return true
    }

    /**
     * Preserves already-loaded items in their exact order (anchoring active episode & artwork)
     * and silently appends newly discovered unique episodes to the end of the feed/queue.
     */
    fun mergeFeedPreservingExisting(
        existing: List<PodcastRecommendation>,
        incoming: List<PodcastRecommendation>,
        blacklistedShowIds: Set<String> = emptySet(),
        activeCategory: String = "Todos",
        filterFn: ((List<PodcastRecommendation>) -> List<PodcastRecommendation>)? = null
    ): List<PodcastRecommendation> {
        val cleanIncoming = incoming
            .filter { it.id.isNotBlank() && it.feedUrl !in blacklistedShowIds }
            .distinctBy { it.id }
        if (existing.isEmpty()) return cleanIncoming

        val nonBlacklistedExisting = existing.filter { it.feedUrl !in blacklistedShowIds }
        val categoryScopedExisting = if (filterFn != null && activeCategory != "Todos") {
            filterFn(nonBlacklistedExisting)
        } else {
            nonBlacklistedExisting
        }
        if (categoryScopedExisting.isEmpty()) return cleanIncoming

        val incomingById = cleanIncoming.associateBy { it.id }
        val preserved = categoryScopedExisting.map { old ->
            val fresh = incomingById[old.id]
            if (fresh == null) {
                old
            } else {
                // Keep visual & identity fields immutable so artwork/colors never flicker on background syncs.
                old.copy(
                    category = fresh.category,
                    theme = fresh.theme,
                    summaryText = fresh.summaryText ?: old.summaryText,
                    chaptersJson = old.chaptersJson.ifBlank { fresh.chaptersJson },
                    transcriptUrl = old.transcriptUrl.ifBlank { fresh.transcriptUrl },
                    chaptersUrl = old.chaptersUrl.ifBlank { fresh.chaptersUrl },
                    fullDurationMs = if (old.fullDurationMs > 0L) old.fullDurationMs else fresh.fullDurationMs
                )
            }
        }
        val existingIds = preserved.mapTo(HashSet(preserved.size)) { it.id }
        val appended = cleanIncoming.filter { it.id !in existingIds }
        return (preserved + appended).distinctBy { it.id }
    }

    fun stageRecommendationsForImmediatePlayback(items: List<PodcastRecommendation>) {
        if (items.isEmpty()) return
        for (rec in items) {
            if (rec.id.isBlank() || rec.audio.isBlank()) continue
            if (NavigationStagingCache.getEpisode(rec.id) == null) {
                NavigationStagingCache.stageEpisode(rec.toPodcastEpisode())
            }
        }
    }

    suspend fun resolveFeedCandidates(
        params: FeedDiscoveryInputs,
        externalCoordinator: CastForYouExternalCoordinator,
        latestChannelHistory: List<String>,
        viewedEpisodeIdsSnapshot: Set<String>,
        currentVisibleIdsSnapshot: Set<String>
    ): FeedDiscoveryResolution {
        val candidateEpisodes = externalCoordinator.collectLibraryAndDiscoverEpisodes(
            allEpisodes = params.episodes,
            subbedChannels = params.subbedChannels,
            sheetItems = params.sheetItems,
            category = params.activeCategory,
            duration = params.duration,
            language = params.language,
            country = params.country,
            channelRegions = params.channelRegions
        )

        val unlistenedPool = candidateEpisodes.filter { !it.isListened }.ifEmpty {
            if (params.activeCategory != "Todos" || params.country != ForYouCountryFilter.ALL) candidateEpisodes else emptyList()
        }
        val subUrls = params.subbedChannels.mapTo(HashSet()) { it.feedUrl }
        val subbedEpisodes = unlistenedPool.filter { it.feedUrl in subUrls }

        val nonPinnedViewed = viewedEpisodeIdsSnapshot.filterNot { it in currentVisibleIdsSnapshot }
        val effectiveExcluded = (params.input.excludedIds + nonPinnedViewed).distinct()

        val currentInput = params.input.copy(
            category = if (params.activeCategory == "Todos") null else params.activeCategory,
            channelHistory = latestChannelHistory.ifEmpty { params.input.channelHistory },
            userProfile = params.input.userProfile.copy(likedEpisodeIds = params.likedIds),
            blacklistedShowIds = params.blacklistedIds,
            excludedIds = effectiveExcluded
        )

        val trendingForEngine = if (params.activeCategory == "Todos") params.trending else emptyList()
        val (engineRecs, newHistory) = RecommendationEngine.getRecommendations(
            input = currentInput,
            allEpisodes = unlistenedPool,
            subscribedEpisodes = subbedEpisodes,
            trendingPodcasts = trendingForEngine,
            weights = params.weights,
            channelRegions = params.channelRegions
        )

        val strictInternalRecs = externalCoordinator.filterRecommendations(
            items = if (engineRecs.isNotEmpty()) {
                engineRecs
            } else {
                externalCoordinator.mapLibraryFallbackEpisodes(candidateEpisodes, params.subbedChannels, params.channelRegions)
            },
            category = params.activeCategory,
            duration = params.duration,
            language = params.language,
            country = params.country
        )

        return FeedDiscoveryResolution(
            activeCategory = params.activeCategory,
            distinctInternal = strictInternalRecs.distinctBy { it.id },
            newHistory = newHistory,
            effectiveExcludedIds = (effectiveExcluded + viewedEpisodeIdsSnapshot).toSet(),
            blacklistedIds = params.blacklistedIds
        )
    }

    fun rankRecommendationsForYou(
        profile: com.example.feature.foryou.UserBehaviorProfile,
        allEpisodes: List<PodcastEpisode>,
        weights: SheetAlgorithmWeights
    ): List<PodcastEpisode> {
        val now = System.currentTimeMillis()
        val maxHistoryMs = weights.maxHistoryDays.coerceAtLeast(1) * 86_400_000L
        val effectiveProfile = if (profile.lastActiveMs > 0L && (now - profile.lastActiveMs) > maxHistoryMs) {
            profile.copy(categoryWeights = emptyMap(), authorWeights = emptyMap(), playCount = emptyMap())
        } else profile
        val topCategories = effectiveProfile.categoryWeights.toList()
            .sortedByDescending { it.second }.take(3).map { it.first }.toSet()
        val ranked = allEpisodes
            .filter { ep ->
                !ep.isListened && ep.id !in effectiveProfile.completedEpisodeIds && ep.id !in effectiveProfile.skippedEpisodeIds
            }
            .sortedByDescending { ep ->
                val topicBoost = if (ep.topic in topCategories) 0.35f else 0f
                val (score, _) = com.example.feature.foryou.ScoringEngine.computeScore(
                    feedUrl = ep.feedUrl,
                    authorName = ep.creatorName,
                    category = com.example.feature.foryou.CategoryMapper.map(ep.topic),
                    episodeId = ep.id,
                    pubDateMs = ep.pubDateMs,
                    profile = effectiveProfile,
                    recentCategories = emptyList(),
                    isSubscribed = false,
                    weights = weights
                )
                topicBoost + score
            }
            .distinctBy { it.id }
        return RecommendationEngine.diversifyEpisodeList(ranked, limit = 20)
    }

    suspend fun computeNextViewedBatch(
        activeCategory: String,
        episodes: List<PodcastEpisode>,
        subbedChannels: List<PodcastChannel>,
        trending: List<ApplePodcastResult>,
        currentFeed: List<PodcastRecommendation>,
        baseInput: FeedInput,
        viewedIdsSnapshot: Set<String>,
        externalCoordinator: CastForYouExternalCoordinator,
        weights: SheetAlgorithmWeights
    ): Triple<List<PodcastRecommendation>, List<String>, List<String>> {
        val subUrls = subbedChannels.mapTo(HashSet()) { it.feedUrl }
        val tail = currentFeed.takeLast(com.example.feature.foryou.DiversityController.SHOW_COOLDOWN_WINDOW)
        val excludedIds = (baseInput.excludedIds + viewedIdsSnapshot + currentFeed.map { it.id }).distinct()
        val (newRecs, newHistory) = RecommendationEngine.getRecommendations(
            input = baseInput.copy(
                category = if (activeCategory == "Todos") null else activeCategory,
                excludedIds = excludedIds,
                recentShows = tail.map { com.example.feature.foryou.DiversityController.normalizeShowKey(it.feedUrl, it.author) },
                recentAuthors = tail.map { it.author }
            ),
            allEpisodes = episodes,
            subscribedEpisodes = episodes.filter { it.feedUrl in subUrls },
            trendingPodcasts = if (activeCategory == "Todos") trending else emptyList(),
            weights = weights
        )
        val filteredNew = externalCoordinator.filterRecommendations(
            items = newRecs,
            category = activeCategory,
            duration = externalCoordinator.durationFilter.value,
            language = externalCoordinator.languageFilter.value,
            country = externalCoordinator.countryFilter.value
        ).distinctBy { it.id }
        return Triple(filteredNew, newHistory, excludedIds)
    }

    fun buildDiscoveryInputs(
        episodes: List<PodcastEpisode>,
        subbedChannels: List<PodcastChannel>,
        allChannels: List<PodcastChannel>,
        trending: List<ApplePodcastResult>,
        activeCategory: String,
        likedIds: Set<String>,
        blacklistedIds: Set<String>,
        input: FeedInput,
        sheetItems: List<CuratedFeedItem>,
        duration: ForYouDurationFilter,
        language: ForYouLanguageFilter,
        country: ForYouCountryFilter,
        weights: SheetAlgorithmWeights,
        channelCategoryOverrides: Map<String, com.example.data.ChannelCategoryOverride> = emptyMap()
    ): FeedDiscoveryInputs = FeedDiscoveryInputs(
        episodes = com.example.data.ChannelCategoryOverrideHelper.applyOverridesToEpisodes(episodes, channelCategoryOverrides),
        subbedChannels = subbedChannels,
        trending = trending,
        activeCategory = activeCategory,
        likedIds = likedIds,
        blacklistedIds = blacklistedIds,
        input = input,
        sheetItems = sheetItems,
        duration = duration,
        language = language,
        country = country,
        channelRegions = allChannels.associate { it.feedUrl to it.region },
        weights = weights
    )
}
