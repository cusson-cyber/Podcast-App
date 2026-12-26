package com.example.data.repository

import android.content.Context
import com.example.data.api.AppleDirectorySearchDataSource
import com.example.data.api.AppleEpisodeCandidate
import com.example.data.api.AppleMagicMixCatalogClient
import com.example.data.api.AppleMagicMixDiscoveryResult
import com.example.data.api.AppleMagicMixQueryPlanner
import com.example.data.api.AppleShowCandidate
import com.example.data.database.AppDatabase
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class MaterializedAppleCatalog(
    val shows: List<PodcastChannel>,
    val episodes: List<PodcastEpisode>,
    val showByFeedUrl: Map<String, PodcastChannel>,
    val episodeById: Map<String, PodcastEpisode>,
    val plan: AppleMagicMixQueryPlanner.QueryPlan? = null
)

object AppleCatalogMaterializer {

    suspend fun discoverAndMaterialize(
        context: Context,
        rawPrompt: String,
        userTopics: Set<String> = emptySet(),
        userLanguages: Set<String> = emptySet(),
        aiQueries: List<String> = emptyList(),
        aiCountries: List<String> = emptyList(),
        catalogClient: AppleMagicMixCatalogClient = AppleMagicMixCatalogClient()
    ): MaterializedAppleCatalog = withContext(Dispatchers.IO) {
        val plan = AppleMagicMixQueryPlanner.plan(
            rawPrompt = rawPrompt,
            userTopics = userTopics,
            userLanguages = userLanguages,
            aiQueries = aiQueries,
            aiCountries = aiCountries
        )
        val discovery = catalogClient.discoverForPlan(plan = plan)
        materialize(
            context = context,
            discovery = discovery,
            targetLanguageFallback = plan.targetLanguageLabel
        ).copy(plan = plan)
    }

    fun mergeEpisodesWithLocal(
        rawPrompt: String,
        appleEpisodes: List<PodcastEpisode>,
        localEpisodes: List<PodcastEpisode>,
        limit: Int = 32
    ): List<PodcastEpisode> {
        val cleanPrompt = rawPrompt.trim()
        val tokens = cleanPrompt.split(Regex("\\s+")).filter { it.length >= 3 }
        val scoredLocal = if (cleanPrompt.isBlank()) {
            localEpisodes
        } else {
            localEpisodes.mapNotNull { ep ->
                var score = 0
                if (ep.title.contains(cleanPrompt, ignoreCase = true)) score += 10
                if (ep.topic.contains(cleanPrompt, ignoreCase = true)) score += 8
                if (ep.creatorName.contains(cleanPrompt, ignoreCase = true)) score += 6
                if (ep.description.contains(cleanPrompt, ignoreCase = true)) score += 4
                tokens.forEach { t ->
                    if (ep.title.contains(t, ignoreCase = true)) score += 4
                    if (ep.topic.contains(t, ignoreCase = true)) score += 3
                    if (ep.description.contains(t, ignoreCase = true)) score += 2
                }
                if (score > 0) ep to score else null
            }.sortedByDescending { it.second }.map { it.first }
        }
        val combined = (appleEpisodes + scoredLocal).distinctBy { it.id }
        return if (combined.isNotEmpty()) combined.take(limit) else localEpisodes.distinctBy { it.id }.take(limit)
    }

    suspend fun materialize(
        context: Context,
        discovery: AppleMagicMixDiscoveryResult,
        targetLanguageFallback: String = "Português"
    ): MaterializedAppleCatalog = withContext(Dispatchers.IO) {
        val db = AppDatabase.getDatabase(context.applicationContext)
        materializeIntoDatabase(db, discovery, targetLanguageFallback)
    }

    suspend fun materializeIntoDatabase(
        db: AppDatabase,
        discovery: AppleMagicMixDiscoveryResult,
        targetLanguageFallback: String = "Português"
    ): MaterializedAppleCatalog = withContext(Dispatchers.IO) {
        val channelDao = db.podcastChannelDao()
        val episodeDao = db.episodeDao()

        val materializedShows = ArrayList<PodcastChannel>(discovery.shows.size)
        val showByCollectionId = HashMap<Long, PodcastChannel>()
        val showByNormFeed = HashMap<String, PodcastChannel>()

        for (show in discovery.shows) {
            val mapped = toPodcastChannel(show, targetLanguageFallback) ?: continue
            val existing = channelDao.getChannelByUrl(mapped.feedUrl)
            val merged = mergeChannelPreservingState(mapped, existing)
            channelDao.upsertChannel(merged)
            materializedShows.add(merged)
            if (show.collectionId > 0L) showByCollectionId[show.collectionId] = merged
            showByNormFeed[AppleDirectorySearchDataSource.normalizeFeedUrlKey(merged.feedUrl)] = merged
        }

        val rawEpisodes = ArrayList<PodcastEpisode>(discovery.episodes.size)
        for (ep in discovery.episodes) {
            val linkedShow = showByCollectionId[ep.collectionId]
                ?: showByNormFeed[AppleDirectorySearchDataSource.normalizeFeedUrlKey(ep.feedUrl)]
            val mapped = toPodcastEpisode(ep, linkedShow, targetLanguageFallback) ?: continue
            rawEpisodes.add(mapped)

            if (linkedShow == null && mapped.feedUrl.isNotBlank()) {
                val normKey = AppleDirectorySearchDataSource.normalizeFeedUrlKey(mapped.feedUrl)
                if (!showByNormFeed.containsKey(normKey)) {
                    val synthetic = PodcastChannel(
                        feedUrl = mapped.feedUrl,
                        channelId = mapped.channelId.ifBlank { "apple_${normKey.hashCode().toUInt()}" },
                        title = mapped.creatorName.ifBlank { "Podcast" },
                        description = if (ep.author.isNotBlank()) "Por ${ep.author}" else "Podcast Apple",
                        imageUrl = mapped.creatorAvatar,
                        rssImageUrl = mapped.creatorAvatar,
                        category = mapped.topic.ifBlank { "Podcast" },
                        isSubscribed = false,
                        region = mapCountryToRegion(ep.country),
                        language = mapped.language,
                        authorityScore = 40,
                        lastUpdatedTimestamp = System.currentTimeMillis(),
                        lastEpisodePubDateMs = ep.releaseDateMs
                    )
                    val existing = channelDao.getChannelByUrl(synthetic.feedUrl)
                    val merged = mergeChannelPreservingState(synthetic, existing)
                    channelDao.upsertChannel(merged)
                    showByNormFeed[normKey] = merged
                    materializedShows.add(merged)
                }
            }
        }

        val distinctEpisodes = rawEpisodes.distinctBy { it.id }
        if (distinctEpisodes.isNotEmpty()) {
            CastRepository.upsertEpisodesPreservingUserState(episodeDao, distinctEpisodes)
        }

        val persistedById = HashMap<String, PodcastEpisode>(distinctEpisodes.size)
        distinctEpisodes.map { it.id }.chunked(300).forEach { chunk ->
            episodeDao.getEpisodesByIds(chunk).forEach { saved ->
                persistedById[saved.id] = saved
            }
        }
        val finalEpisodes = distinctEpisodes.map { persistedById[it.id] ?: it }
        val dedupedShows = materializedShows.distinctBy { it.feedUrl }

        MaterializedAppleCatalog(
            shows = dedupedShows,
            episodes = finalEpisodes,
            showByFeedUrl = dedupedShows.associateBy { it.feedUrl },
            episodeById = finalEpisodes.associateBy { it.id }
        )
    }

    fun toPodcastChannel(
        show: AppleShowCandidate,
        targetLanguageFallback: String = "Português"
    ): PodcastChannel? {
        val cleanFeedUrl = AppleDirectorySearchDataSource.sanitizeHttpUrl(show.feedUrl)
            .ifBlank {
                if (show.collectionId > 0L) {
                    "${com.example.data.api.AppleIdAndUrlHelper.APPLE_SHOW_PREFIX}${show.collectionId}"
                } else ""
            }
        if (cleanFeedUrl.isBlank() || show.title.isBlank()) return null
        val normKey = AppleDirectorySearchDataSource.normalizeFeedUrlKey(cleanFeedUrl)
        val artwork = AppleDirectorySearchDataSource.sanitizeHttpUrl(show.artworkUrl)
        val subtitle = buildString {
            if (show.author.isNotBlank()) {
                append("Por ")
                append(show.author)
            }
            if (show.trackCount > 0) {
                if (isNotEmpty()) append(" · ")
                append("${show.trackCount} episódios")
            }
        }.ifBlank { "Podcast disponível no diretório Apple" }

        return PodcastChannel(
            feedUrl = cleanFeedUrl,
            channelId = if (show.collectionId > 0L) "apple_${show.collectionId}" else "apple_${normKey.hashCode().toUInt()}",
            title = show.title.trim(),
            description = subtitle,
            imageUrl = artwork,
            rssImageUrl = artwork,
            category = show.primaryGenre.ifBlank { "Podcast" },
            isSubscribed = false,
            region = mapCountryToRegion(show.country),
            language = mapCountryToLanguage(show.country, targetLanguageFallback),
            authorityScore = 45,
            lastUpdatedTimestamp = System.currentTimeMillis(),
            lastEpisodePubDateMs = show.releaseDateMs
        )
    }

    fun toPodcastEpisode(
        ep: AppleEpisodeCandidate,
        linkedShow: PodcastChannel? = null,
        targetLanguageFallback: String = "Português"
    ): PodcastEpisode? {
        val cleanAudio = AppleDirectorySearchDataSource.sanitizeHttpUrl(ep.audioUrl)
        if (cleanAudio.isBlank() || ep.title.isBlank()) return null
        val cleanFeed = AppleDirectorySearchDataSource.sanitizeHttpUrl(ep.feedUrl)
            .ifBlank { linkedShow?.feedUrl.orEmpty() }
            .ifBlank {
                if (ep.collectionId > 0L) {
                    "${com.example.data.api.AppleIdAndUrlHelper.APPLE_SHOW_PREFIX}${ep.collectionId}"
                } else ""
            }
        val artwork = AppleDirectorySearchDataSource.sanitizeHttpUrl(ep.artworkUrl)
            .ifBlank { linkedShow?.displayImageUrl.orEmpty() }
        val epId = if (ep.trackId > 0L) {
            "apple_ep_${ep.trackId}"
        } else {
            "apple_url_${cleanAudio.hashCode().toUInt()}"
        }
        val creator = ep.showTitle.ifBlank { linkedShow?.title.orEmpty() }.ifBlank { ep.author }.ifBlank { "Apple Podcasts" }
        val durationMs = ep.durationMs.coerceAtLeast(0L)

        return PodcastEpisode(
            id = epId,
            title = ep.title.trim(),
            description = ep.description.ifBlank { "Episódio de $creator" }.take(500),
            creatorName = creator,
            creatorAvatar = artwork,
            topic = ep.genre.ifBlank { linkedShow?.category.orEmpty() }.ifBlank { "Podcast" },
            audioUrl = cleanAudio,
            cutStartMs = 0L,
            cutEndMs = if (durationMs > 0L) minOf(durationMs, 600_000L) else 600_000L,
            fullDuration = AppleMagicMixCatalogClient.formatDurationLabel(durationMs),
            fullDurationMs = durationMs,
            cutDuration = "10:00",
            youtubeUrl = "",
            likesCount = 0,
            sharesCount = 0,
            tipsCount = 0,
            summaryText = null,
            language = mapCountryToLanguage(ep.country, targetLanguageFallback),
            channelId = if (ep.collectionId > 0L) "apple_${ep.collectionId}" else linkedShow?.channelId.orEmpty(),
            feedUrl = cleanFeed,
            pubDateMs = ep.releaseDateMs
        )
    }

    private fun mergeChannelPreservingState(incoming: PodcastChannel, existing: PodcastChannel?): PodcastChannel {
        if (existing == null) return incoming
        return existing.copy(
            channelId = existing.channelId.ifBlank { incoming.channelId },
            title = existing.title.takeIf { it.isNotBlank() && it != "Podcast" && it != "Podcast RSS" } ?: incoming.title,
            description = existing.description.takeIf { it.isNotBlank() && !it.startsWith("Por ") } ?: incoming.description,
            imageUrl = existing.imageUrl.ifBlank { incoming.imageUrl },
            rssImageUrl = existing.rssImageUrl.ifBlank { incoming.rssImageUrl },
            category = existing.category.takeIf { it.isNotBlank() && it != "Podcast" && it != "Inscrito" } ?: incoming.category,
            isSubscribed = existing.isSubscribed || incoming.isSubscribed,
            authorityScore = maxOf(existing.authorityScore, incoming.authorityScore),
            lastEpisodePubDateMs = maxOf(existing.lastEpisodePubDateMs, incoming.lastEpisodePubDateMs),
            lastUpdatedTimestamp = System.currentTimeMillis()
        )
    }

    internal fun mapCountryToLanguage(country: String, fallback: String): String {
        return when (country.trim().uppercase(Locale.ROOT)) {
            "FR", "BE", "CH" -> "Francês"
            "PT", "BR", "AO", "MZ", "CV" -> "Português"
            "US", "GB", "AU", "NZ", "IE" -> "Inglês"
            "ES", "MX", "AR", "CO", "CL" -> "Espanhol"
            "DE", "AT" -> "Alemão"
            "IT" -> "Italiano"
            else -> fallback.ifBlank { "Todas" }
        }
    }

    internal fun mapCountryToRegion(country: String): String {
        return when (country.trim().uppercase(Locale.ROOT)) {
            "PT" -> "Portugal"
            "BR" -> "Brasil"
            "FR", "ES", "DE", "IT", "GB", "IE", "BE", "CH", "AT" -> "Europa"
            "US", "CA", "MX", "AR", "CO", "CL" -> "Américas"
            "AO", "MZ", "CV" -> "África"
            else -> "Internacional"
        }
    }
}
