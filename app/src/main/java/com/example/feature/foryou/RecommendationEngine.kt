package com.example.feature.foryou

import com.example.data.api.ApplePodcastResult
import com.example.data.database.PodcastEpisode
import com.example.data.repository.AlgorithmConfigManager
import com.example.data.repository.SheetAlgorithmWeights
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

object RecommendationEngine {

    fun cleanHtmlAndTruncate(rawText: String?, maxLength: Int = 120): String {
        if (rawText.isNullOrBlank()) return ""
        return rawText
            .replace(Regex("<!\\[CDATA\\[|]]>"), "")
            .replace(Regex("<[^>]*>"), "")
            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&apos;", "'").replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ").trim()
            .let { if (it.length > maxLength) it.take(maxLength).trimEnd() + "…" else it }
    }

    fun isValidBaseContent(imageUrl: String?, description: String?): Boolean {
        if (imageUrl.isNullOrBlank()) return false
        return cleanHtmlAndTruncate(description, 1000).length >= 5
    }

    private fun episodeToRec(
        ep: PodcastEpisode,
        input: FeedInput,
        profile: UserBehaviorProfile,
        isSubscribed: Boolean,
        isLibraryEpisode: Boolean,
        recentCategories: List<String>,
        weights: SheetAlgorithmWeights,
        channelRegions: Map<String, String> = emptyMap()
    ): PodcastRecommendation {
        val cat = CategoryMapper.map(ep.topic.ifBlank { "${ep.title} ${ep.description}" })
        val (score, breakdown) = ScoringEngine.computeScore(
            feedUrl = ep.feedUrl,
            authorName = ep.creatorName,
            category = cat,
            episodeId = ep.id,
            pubDateMs = ep.pubDateMs,
            profile = profile,
            recentCategories = recentCategories,
            isSubscribed = isSubscribed,
            weights = weights
        )
        val sourceType = if (isSubscribed || isLibraryEpisode) {
            RecommendationSourceType.LIBRARY
        } else {
            RecommendationSourceType.LYDRACAST_DISCOVER
        }
        val inferredRegion = ForYouAiHookHelper.inferRegionFromEpisode(ep, channelRegions).ifBlank { input.region.orEmpty() }
        val base = PodcastRecommendation(
            id = ep.id,
            title = ep.title,
            author = ep.creatorName,
            category = cat,
            theme = input.theme ?: ep.topic.ifBlank { cat },
            lang = ep.language.ifBlank { input.language ?: "Português" },
            region = inferredRegion,
            audio = ep.audioUrl,
            imageUrl = ep.creatorAvatar,
            youtubeUrl = ep.youtubeUrl,
            description = ep.description ?: "",
            feedUrl = ep.feedUrl,
            score = score,
            scoreBreakdown = breakdown,
            summaryText = ep.summaryText,
            fullDurationMs = ep.fullDurationMs,
            transcriptUrl = ep.transcriptUrl,
            chaptersUrl = ep.chaptersUrl,
            chaptersJson = ep.chaptersJson,
            recommendationReason = buildEpisodeReason(cat, isSubscribed, breakdown),
            sourceType = sourceType,
            isExternalSource = false
        )
        return base.copy(keyMomentMs = ForYouAiHookHelper.computeKeyMomentMs(base))
    }

    private fun buildEpisodeReason(category: String, isSubscribed: Boolean, breakdown: ScoreBreakdown): String = when {
        isSubscribed -> "Da tua Biblioteca"
        breakdown.freshness >= 0.7f -> "Novo em $category"
        breakdown.affinity >= 0.6f -> "Combina com $category"
        else -> "Descobrir · $category"
    }

    private fun appleToRec(
        res: ApplePodcastResult,
        input: FeedInput,
        profile: UserBehaviorProfile,
        recentCategories: List<String>,
        weights: SheetAlgorithmWeights
    ): PodcastRecommendation {
        val cat = CategoryMapper.map(res.primaryGenreName)

        val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val pubDateMs = try {
            res.releaseDate?.let { isoFormat.parse(it)?.time } ?: 0L
        } catch (_: Exception) {
            0L
        }

        val safeAuthor = res.artistName.orEmpty()
        val safeTitle = res.trackName.orEmpty().ifBlank { res.collectionName.orEmpty() }
        val (score, breakdown) = ScoringEngine.computeScore(
            feedUrl = res.feedUrl,
            authorName = safeAuthor,
            category = cat,
            episodeId = res.trackId.toString(),
            pubDateMs = pubDateMs,
            profile = profile,
            recentCategories = recentCategories,
            isSubscribed = false,
            weights = weights
        )
        return PodcastRecommendation(
            id = res.trackId.toString(),
            title = safeTitle,
            author = safeAuthor,
            category = cat,
            theme = input.theme ?: cat,
            lang = input.language ?: "Português",
            region = res.country ?: "AO",
            audio = res.previewUrl ?: "",
            imageUrl = res.artworkUrl ?: "",
            description = res.collectionName.orEmpty(),
            feedUrl = res.feedUrl ?: "",
            score = score,
            scoreBreakdown = breakdown,
            fullDurationMs = 900000L,
            recommendationReason = "Fora do LydraCast · $cat",
            sourceType = RecommendationSourceType.EXTERNAL_REPOSITORY,
            isExternalSource = true
        )
    }

    suspend fun getRecommendations(
        input: FeedInput,
        allEpisodes: List<PodcastEpisode>,
        subscribedEpisodes: List<PodcastEpisode>,
        trendingPodcasts: List<ApplePodcastResult>,
        weights: SheetAlgorithmWeights = AlgorithmConfigManager.currentWeights,
        channelRegions: Map<String, String> = emptyMap()
    ): Pair<List<PodcastRecommendation>, List<String>> {
        val now = System.currentTimeMillis()
        val maxHistoryMs = weights.maxHistoryDays.coerceAtLeast(1) * 86_400_000L
        val rawProfile = input.userProfile
        val profile = if (rawProfile.lastActiveMs > 0L && (now - rawProfile.lastActiveMs) > maxHistoryMs) {
            rawProfile.copy(
                categoryWeights = emptyMap(),
                authorWeights = emptyMap(),
                playCount = emptyMap()
            )
        } else {
            rawProfile
        }

        val categoryFilter = input.category
        val isNewUser = profile.sessionCount < 5
        val subscribedUrls = subscribedEpisodes.map { it.feedUrl }.toSet()

        val alreadySeen = profile.completedEpisodeIds + profile.skippedEpisodeIds

        val validEpisodes = allEpisodes.filter { ep ->
            isValidBaseContent(ep.creatorAvatar, ep.description) &&
                ep.id !in input.excludedIds &&
                ep.feedUrl !in input.blacklistedShowIds &&
                (ep.id !in alreadySeen || ep.feedUrl in subscribedUrls)
        }

        val recentEpisodes = validEpisodes.filter { ep ->
            ep.pubDateMs <= 0L || (now - ep.pubDateMs) <= maxHistoryMs
        }
        val windowedEpisodes = if (recentEpisodes.size >= 5) recentEpisodes else validEpisodes

        val filtered = if (!categoryFilter.isNullOrBlank() && categoryFilter != "Todos") {
            windowedEpisodes.filter { ep ->
                CategoryMapper.matches(ep.topic, categoryFilter, "${ep.title} ${ep.description}")
            }
        } else windowedEpisodes

        val divState = DiversityController.DiversityState().apply {
            input.channelHistory.takeLast(20).forEach { recentCategories.addLast(it) }
            input.recentShows.takeLast(DiversityController.SHOW_COOLDOWN_WINDOW)
                .filter { it.isNotBlank() }
                .forEach { recentShows.addLast(it) }
            input.recentAuthors.takeLast(DiversityController.SHOW_COOLDOWN_WINDOW)
                .map { DiversityController.normalizeAuthorKey(it) }
                .filter { it.isNotBlank() }
                .forEach { recentAuthors.addLast(it) }
        }

        val affinityPool = filtered
            .filter { it.feedUrl in subscribedUrls || it.isSavedForOffline || it.isDownloaded }
            .map { episodeToRec(it, input, profile, it.feedUrl in subscribedUrls, true, divState.recentCategories.toList(), weights, channelRegions) }
            .sortedByDescending { it.score }
            .toMutableList()

        val discoveryPool = filtered
            .filter { it.feedUrl !in subscribedUrls && !it.isSavedForOffline && !it.isDownloaded }
            .map { episodeToRec(it, input, profile, false, false, divState.recentCategories.toList(), weights, channelRegions) }
            .sortedByDescending { it.score }
            .toMutableList()

        val validTrending = trendingPodcasts.filter { res ->
            res.trackId.toString() !in input.excludedIds &&
                !res.previewUrl.isNullOrBlank() &&
                isValidBaseContent(res.artworkUrl, res.collectionName) &&
                (categoryFilter.isNullOrBlank() || categoryFilter == "Todos" ||
                    CategoryMapper.matches(res.primaryGenreName, categoryFilter, "${res.trackName} ${res.collectionName}"))
        }.map { appleToRec(it, input, profile, divState.recentCategories.toList(), weights) }
            .sortedByDescending { it.score }
            .toMutableList()

        val (affinitySlots, discoverySlots, trendingSlots) = when {
            isNewUser -> Triple(1, 2, 4)
            profile.sessionCount < 20 -> Triple(2, 3, 3)
            else -> Triple(3, 3, 2)
        }

        val finalFeed = mutableListOf<PodcastRecommendation>()

        fun tryAdd(
            rec: PodcastRecommendation,
            enforceCooldown: Boolean = true,
            enforceCategoryCap: Boolean = true
        ): Boolean {
            if (!DiversityController.canAdd(rec, divState, enforceCooldown = enforceCooldown, enforceCategoryCap = enforceCategoryCap)) {
                return false
            }
            DiversityController.register(rec, divState)
            finalFeed.add(rec)
            return true
        }

        fun pickFromPool(pool: MutableList<PodcastRecommendation>, slots: Int): Int {
            var picked = 0
            val iter = pool.iterator()
            while (iter.hasNext() && picked < slots) {
                val item = iter.next()
                if (tryAdd(item, enforceCooldown = true, enforceCategoryCap = true)) {
                    iter.remove()
                    picked++
                }
            }
            return picked
        }

        while (finalFeed.size < 10 &&
            (affinityPool.isNotEmpty() || discoveryPool.isNotEmpty() || validTrending.isNotEmpty())
        ) {
            val aGot = pickFromPool(affinityPool, affinitySlots)
            val dGot = pickFromPool(discoveryPool, discoverySlots)
            val tGot = pickFromPool(validTrending, trendingSlots)
            if (aGot + dGot + tGot == 0) break
        }

        if (finalFeed.size < 10) {
            val remaining = (affinityPool + discoveryPool + validTrending)
                .filter { it.id !in divState.addedIds }
                .sortedByDescending { it.score }
                .toMutableList()

            var progress = true
            while (finalFeed.size < 10 && remaining.isNotEmpty() && progress) {
                progress = false
                val iter = remaining.iterator()
                while (iter.hasNext() && finalFeed.size < 10) {
                    val rec = iter.next()
                    if (tryAdd(rec, enforceCooldown = true, enforceCategoryCap = false)) {
                        iter.remove()
                        progress = true
                    }
                }
            }

            progress = true
            while (finalFeed.size < 10 && remaining.isNotEmpty() && progress) {
                progress = false
                val iter = remaining.iterator()
                while (iter.hasNext() && finalFeed.size < 10) {
                    val rec = iter.next()
                    if (tryAdd(rec, enforceCooldown = false, enforceCategoryCap = false)) {
                        iter.remove()
                        progress = true
                    }
                }
            }
        }

        return finalFeed to divState.recentCategories.toList()
    }

    fun diversifyEpisodeList(
        rankedEpisodes: List<PodcastEpisode>,
        limit: Int = 20,
        cooldownWindow: Int = DiversityController.SHOW_COOLDOWN_WINDOW
    ): List<PodcastEpisode> {
        if (rankedEpisodes.isEmpty() || limit <= 0) return emptyList()

        val result = mutableListOf<PodcastEpisode>()
        val remaining = rankedEpisodes.distinctBy { it.id }.toMutableList()
        val recentShows = ArrayDeque<String>(cooldownWindow + 2)
        val recentAuthors = ArrayDeque<String>(cooldownWindow + 2)

        fun record(ep: PodcastEpisode) {
            val showKey = DiversityController.normalizeShowKey(ep.feedUrl, ep.creatorName)
            val authorKey = DiversityController.normalizeAuthorKey(ep.creatorName)
            if (showKey.isNotBlank()) {
                recentShows.addLast(showKey)
                if (recentShows.size > 16) recentShows.removeFirst()
            }
            if (authorKey.isNotBlank()) {
                recentAuthors.addLast(authorKey)
                if (recentAuthors.size > 16) recentAuthors.removeFirst()
            }
        }

        var madeProgress = true
        while (result.size < limit && remaining.isNotEmpty() && madeProgress) {
            madeProgress = false
            val iter = remaining.iterator()
            while (iter.hasNext() && result.size < limit) {
                val ep = iter.next()
                val showKey = DiversityController.normalizeShowKey(ep.feedUrl, ep.creatorName)
                val authorKey = DiversityController.normalizeAuthorKey(ep.creatorName)
                val blockedByShow = showKey.isNotBlank() && showKey in recentShows.takeLast(cooldownWindow)
                val blockedByAuthor = authorKey.isNotBlank() && authorKey in recentAuthors.takeLast(cooldownWindow)
                if (!blockedByShow && !blockedByAuthor) {
                    result.add(ep)
                    record(ep)
                    iter.remove()
                    madeProgress = true
                    break
                }
            }
        }

        madeProgress = true
        while (result.size < limit && remaining.isNotEmpty() && madeProgress) {
            madeProgress = false
            val iter = remaining.iterator()
            while (iter.hasNext() && result.size < limit) {
                val ep = iter.next()
                val showKey = DiversityController.normalizeShowKey(ep.feedUrl, ep.creatorName)
                val authorKey = DiversityController.normalizeAuthorKey(ep.creatorName)
                val sameAsLastShow = showKey.isNotBlank() && showKey == recentShows.lastOrNull()
                val sameAsLastAuthor = authorKey.isNotBlank() && authorKey == recentAuthors.lastOrNull()
                if (!sameAsLastShow && !sameAsLastAuthor) {
                    result.add(ep)
                    record(ep)
                    iter.remove()
                    madeProgress = true
                    break
                }
            }
        }

        return result
    }

    fun calculateAuthorityScore(feedUrl: String?, authorName: String?, collectionName: String? = null): Int {
        return (ScoringEngine.authorityScore(feedUrl, authorName) * 100).toInt()
    }
}
