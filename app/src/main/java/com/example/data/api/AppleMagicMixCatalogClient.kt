package com.example.data.api

import com.example.data.network.NetworkClient
import com.example.data.rss.RssParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class AppleShowCandidate(
    val collectionId: Long,
    val title: String,
    val author: String,
    val feedUrl: String,
    val artworkUrl: String,
    val primaryGenre: String,
    val genres: List<String>,
    val trackCount: Int,
    val country: String,
    val releaseDateMs: Long,
    val relevanceScore: Double = 0.0
)

data class AppleEpisodeCandidate(
    val trackId: Long,
    val collectionId: Long,
    val title: String,
    val showTitle: String,
    val author: String,
    val description: String,
    val audioUrl: String,
    val feedUrl: String,
    val artworkUrl: String,
    val genre: String,
    val durationMs: Long,
    val releaseDateMs: Long,
    val country: String,
    val relevanceScore: Double = 0.0
)

data class AppleMagicMixDiscoveryResult(
    val shows: List<AppleShowCandidate>,
    val episodes: List<AppleEpisodeCandidate>,
    val executedQueries: List<String>
)

class AppleMagicMixCatalogClient(
    private val baseUrlProvider: () -> String = { ApplePodcastClient.currentBaseUrl },
    client: OkHttpClient? = null,
    private val rssParser: RssParser = RssParser()
) {
    private val httpClient: OkHttpClient by lazy {
        (client ?: NetworkClient.okHttpClient)
            .newBuilder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    suspend fun discoverForPlan(
        plan: AppleMagicMixQueryPlanner.QueryPlan,
        maxEpisodes: Int = 36,
        maxShows: Int = 12
    ): AppleMagicMixDiscoveryResult = withContext(Dispatchers.IO) {
        val queriesToRun = plan.queries.take(4)
        val countriesToQuery = plan.countries.take(2).ifEmpty { listOf("PT", "US") }
        val collectedShows = ArrayList<AppleShowCandidate>()
        val collectedEpisodes = ArrayList<AppleEpisodeCandidate>()

        coroutineScope {
            val showJobs = queriesToRun.flatMapIndexed { qIdx, query ->
                val targetCountries = if (qIdx == 0) countriesToQuery else listOf(countriesToQuery.first())
                targetCountries.map { country ->
                    async {
                        withTimeoutOrNull(8_000L) {
                            searchShows(term = query, country = country, limit = SHOW_SEARCH_LIMIT)
                        }.orEmpty()
                    }
                }
            }
            val episodeJobs = queriesToRun.take(3).flatMapIndexed { qIdx, query ->
                val targetCountries = if (qIdx == 0) countriesToQuery else listOf(countriesToQuery.first())
                targetCountries.map { country ->
                    async {
                        withTimeoutOrNull(8_000L) {
                            searchEpisodes(term = query, country = country, limit = EPISODE_SEARCH_LIMIT)
                        }.orEmpty()
                    }
                }
            }
            showJobs.forEach { collectedShows.addAll(it.await()) }
            episodeJobs.forEach { collectedEpisodes.addAll(it.await()) }
        }

        val rankedShows = collectedShows
            .distinctBy {
                val normFeed = AppleDirectorySearchDataSource.normalizeFeedUrlKey(it.feedUrl)
                normFeed.ifBlank { "id_${it.collectionId}" }
            }
            .mapIndexed { idx, show ->
                show.copy(
                    relevanceScore = AppleMagicMixQueryPlanner.scoreShow(
                        title = show.title,
                        author = show.author,
                        genre = (listOf(show.primaryGenre) + show.genres).joinToString(" "),
                        country = show.country,
                        artworkUrl = show.artworkUrl,
                        feedUrl = show.feedUrl,
                        trackCount = show.trackCount,
                        releaseDateMs = show.releaseDateMs,
                        resultRankIndex = idx,
                        plan = plan
                    )
                )
            }
            .sortedByDescending { it.relevanceScore }
            .take(maxShows)

        // Lookup recent episodes for the top-ranked Apple shows so show matches always bring real episodes
        val showsNeedingLookup = rankedShows.filter { it.collectionId > 0L }.take(4)
        if (showsNeedingLookup.isNotEmpty()) {
            val lookupResults = coroutineScope {
                showsNeedingLookup.map { show ->
                    async {
                        withTimeoutOrNull(7_000L) {
                            val viaLookup = lookupShowEpisodes(show.collectionId, showFallback = show, limit = LOOKUP_EPISODES_LIMIT)
                            if (viaLookup.isNotEmpty() || show.feedUrl.isBlank()) {
                                viaLookup
                            } else {
                                fetchEpisodesFromShowRssFallback(show, limit = 5)
                            }
                        }.orEmpty()
                    }
                }.awaitAll().flatten()
            }
            collectedEpisodes.addAll(lookupResults)
        }

        val dedupedEpisodes = collectedEpisodes
            .filter { it.audioUrl.isNotBlank() && it.title.isNotBlank() }
            .distinctBy {
                val normAudio = AppleDirectorySearchDataSource.normalizeFeedUrlKey(it.audioUrl)
                normAudio.ifBlank { "ep_${it.trackId}" }
            }
            .mapIndexed { idx, ep ->
                ep.copy(
                    relevanceScore = AppleMagicMixQueryPlanner.scoreEpisode(
                        title = ep.title,
                        showTitle = ep.showTitle,
                        description = ep.description,
                        genre = ep.genre,
                        country = ep.country,
                        artworkUrl = ep.artworkUrl,
                        durationMs = ep.durationMs,
                        releaseDateMs = ep.releaseDateMs,
                        resultRankIndex = idx,
                        plan = plan
                    )
                )
            }
            .sortedByDescending { it.relevanceScore }

        val diverseEpisodes = AppleMagicMixQueryPlanner.selectDiverse(
            ranked = dedupedEpisodes,
            limit = maxEpisodes,
            maxPerShow = 3
        ) { ep ->
            ep.feedUrl.ifBlank { ep.showTitle }
        }

        // Surface shows referenced by top episodes if not already in rankedShows
        val finalShows = rankedShows.take(maxShows)

        AppleMagicMixDiscoveryResult(
            shows = finalShows,
            episodes = diverseEpisodes,
            executedQueries = queriesToRun
        )
    }

    suspend fun searchShows(
        term: String,
        country: String = "PT",
        limit: Int = SHOW_SEARCH_LIMIT
    ): List<AppleShowCandidate> = withContext(Dispatchers.IO) {
        val cleanTerm = term.trim()
        if (cleanTerm.length < 2) return@withContext emptyList()
        val encoded = URLEncoder.encode(cleanTerm, "UTF-8")
        val base = baseUrlProvider().trimEnd('/')
        val url = "$base/search?media=podcast&entity=podcast&term=$encoded&limit=$limit&country=${country.uppercase(Locale.ROOT)}"
        val rawJson = executeGet(url) ?: return@withContext emptyList()
        parseShowSearchResponse(rawJson, country)
    }

    suspend fun searchEpisodes(
        term: String,
        country: String = "PT",
        limit: Int = EPISODE_SEARCH_LIMIT
    ): List<AppleEpisodeCandidate> = withContext(Dispatchers.IO) {
        val cleanTerm = term.trim()
        if (cleanTerm.length < 2) return@withContext emptyList()
        val encoded = URLEncoder.encode(cleanTerm, "UTF-8")
        val base = baseUrlProvider().trimEnd('/')
        val url = "$base/search?media=podcast&entity=podcastEpisode&term=$encoded&limit=$limit&country=${country.uppercase(Locale.ROOT)}"
        val rawJson = executeGet(url) ?: return@withContext emptyList()
        parseEpisodeResponse(rawJson, country)
    }

    suspend fun lookupShowEpisodes(
        collectionId: Long,
        showFallback: AppleShowCandidate? = null,
        limit: Int = LOOKUP_EPISODES_LIMIT
    ): List<AppleEpisodeCandidate> = withContext(Dispatchers.IO) {
        if (collectionId <= 0L) return@withContext emptyList()
        val base = baseUrlProvider().trimEnd('/')
        val url = "$base/lookup?id=$collectionId&entity=podcastEpisode&limit=$limit"
        val rawJson = executeGet(url) ?: return@withContext emptyList()
        parseEpisodeResponse(rawJson, showFallback?.country ?: "PT", showFallback)
    }

    private fun fetchEpisodesFromShowRssFallback(
        show: AppleShowCandidate,
        limit: Int
    ): List<AppleEpisodeCandidate> {
        val feedUrl = AppleDirectorySearchDataSource.sanitizeHttpUrl(show.feedUrl)
        if (feedUrl.isBlank()) return emptyList()
        val xml = executeGet(feedUrl) ?: return emptyList()
        val parsed = runCatching { rssParser.parseResult(xml, feedUrl) }.getOrNull() ?: return emptyList()
        return parsed.episodes.take(limit).mapNotNull { ep ->
            val audio = AppleDirectorySearchDataSource.sanitizeHttpUrl(ep.audioUrl)
            if (audio.isBlank()) return@mapNotNull null
            AppleEpisodeCandidate(
                trackId = kotlin.math.abs(ep.id.hashCode().toLong()),
                collectionId = show.collectionId,
                title = ep.title,
                showTitle = show.title,
                author = ep.creatorName.ifBlank { show.author },
                description = ep.description,
                audioUrl = audio,
                feedUrl = feedUrl,
                artworkUrl = AppleDirectorySearchDataSource.sanitizeHttpUrl(ep.creatorAvatar).ifBlank { show.artworkUrl },
                genre = ep.topic.ifBlank { show.primaryGenre },
                durationMs = ep.fullDurationMs,
                releaseDateMs = ep.pubDateMs,
                country = show.country
            )
        }
    }

    private fun executeGet(url: String): String? {
        return try {
            val request = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json, application/rss+xml, text/xml;q=0.8")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                response.body?.string()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val SHOW_SEARCH_LIMIT = 15
        const val EPISODE_SEARCH_LIMIT = 20
        const val LOOKUP_EPISODES_LIMIT = 6
        private const val USER_AGENT = "LydraCast/1.0 (Android; Apple Podcasts Discovery)"

        fun parseShowSearchResponse(rawJson: String, defaultCountry: String = "PT"): List<AppleShowCandidate> {
            if (rawJson.isBlank()) return emptyList()
            return try {
                val results = JSONObject(rawJson).optJSONArray("results") ?: return emptyList()
                val items = ArrayList<AppleShowCandidate>(results.length())
                for (i in 0 until results.length()) {
                    val obj = results.optJSONObject(i) ?: continue
                    val rawFeedUrl = obj.optString("feedUrl", "").trim()
                    val sanitizedFeedUrl = AppleDirectorySearchDataSource.sanitizeHttpUrl(rawFeedUrl)
                    if (rawFeedUrl.isNotBlank() && sanitizedFeedUrl.isBlank()) continue

                    val collectionId = obj.optLong("collectionId", obj.optLong("trackId", 0L))
                    val feedUrl = sanitizedFeedUrl.ifBlank {
                        if (collectionId > 0L) "${AppleIdAndUrlHelper.APPLE_SHOW_PREFIX}$collectionId" else ""
                    }
                    if (feedUrl.isBlank()) continue
                    val title = obj.optString("collectionName", "").trim()
                        .ifBlank { obj.optString("trackName", "").trim() }
                    if (title.isBlank()) continue

                    val author = obj.optString("artistName", "").trim()
                    val artwork = AppleDirectorySearchDataSource.sanitizeHttpUrl(obj.optString("artworkUrl600", ""))
                        .ifBlank { AppleDirectorySearchDataSource.sanitizeHttpUrl(obj.optString("artworkUrl160", "")) }
                        .ifBlank { AppleDirectorySearchDataSource.sanitizeHttpUrl(obj.optString("artworkUrl100", "")) }
                    val primaryGenre = obj.optString("primaryGenreName", "").trim().ifBlank { "Podcast" }
                    val genres = extractGenreNames(obj.optJSONArray("genres"))
                    val trackCount = obj.optInt("trackCount", 0).coerceAtLeast(0)
                    val country = obj.optString("country", defaultCountry).trim().ifBlank { defaultCountry }
                    val releaseMs = parseIsoDateMs(obj.optString("releaseDate", ""))

                    items.add(
                        AppleShowCandidate(
                            collectionId = collectionId,
                            title = title,
                            author = author,
                            feedUrl = feedUrl,
                            artworkUrl = artwork,
                            primaryGenre = primaryGenre,
                            genres = genres,
                            trackCount = trackCount,
                            country = country,
                            releaseDateMs = releaseMs
                        )
                    )
                }
                items
            } catch (_: Exception) {
                emptyList()
            }
        }

        fun parseEpisodeResponse(
            rawJson: String,
            defaultCountry: String = "PT",
            showFallback: AppleShowCandidate? = null
        ): List<AppleEpisodeCandidate> {
            if (rawJson.isBlank()) return emptyList()
            return try {
                val results = JSONObject(rawJson).optJSONArray("results") ?: return emptyList()
                val items = ArrayList<AppleEpisodeCandidate>(results.length())
                for (i in 0 until results.length()) {
                    val obj = results.optJSONObject(i) ?: continue
                    val wrapperType = obj.optString("wrapperType", "")
                    val kind = obj.optString("kind", "")
                    val audioUrl = AppleDirectorySearchDataSource.sanitizeHttpUrl(obj.optString("episodeUrl", ""))
                        .ifBlank { AppleDirectorySearchDataSource.sanitizeHttpUrl(obj.optString("previewUrl", "")) }
                    if (audioUrl.isBlank()) continue
                    if (wrapperType == "collection" && kind != "podcast-episode") continue

                    val title = obj.optString("trackName", "").trim()
                    if (title.isBlank()) continue
                    val trackId = obj.optLong("trackId", 0L)
                    val collectionId = obj.optLong("collectionId", showFallback?.collectionId ?: 0L)
                    val showTitle = obj.optString("collectionName", "").trim()
                        .ifBlank { showFallback?.title.orEmpty() }
                    val author = obj.optString("artistName", "").trim()
                        .ifBlank { showFallback?.author.orEmpty() }
                        .ifBlank { showTitle }
                    val feedUrl = AppleDirectorySearchDataSource.sanitizeHttpUrl(obj.optString("feedUrl", ""))
                        .ifBlank { showFallback?.feedUrl.orEmpty() }
                    val description = obj.optString("description", "").trim()
                        .ifBlank { obj.optString("shortDescription", "").trim() }
                    val artwork = AppleDirectorySearchDataSource.sanitizeHttpUrl(obj.optString("artworkUrl600", ""))
                        .ifBlank { AppleDirectorySearchDataSource.sanitizeHttpUrl(obj.optString("artworkUrl160", "")) }
                        .ifBlank { AppleDirectorySearchDataSource.sanitizeHttpUrl(obj.optString("artworkUrl100", "")) }
                        .ifBlank { showFallback?.artworkUrl.orEmpty() }
                    val genres = extractGenreNames(obj.optJSONArray("genres"))
                    val genre = genres.firstOrNull { !it.equals("Podcasts", ignoreCase = true) }
                        ?: obj.optString("primaryGenreName", "").trim()
                        .ifBlank { showFallback?.primaryGenre ?: "Podcast" }
                    val durationMs = obj.optLong("trackTimeMillis", 0L).coerceAtLeast(0L)
                    val releaseMs = parseIsoDateMs(obj.optString("releaseDate", ""))
                    val country = obj.optString("country", defaultCountry).trim().ifBlank { defaultCountry }

                    items.add(
                        AppleEpisodeCandidate(
                            trackId = trackId,
                            collectionId = collectionId,
                            title = title,
                            showTitle = showTitle.ifBlank { author },
                            author = author.ifBlank { "Apple Podcasts" },
                            description = description.replace(Regex("<[^>]*>"), "").trim(),
                            audioUrl = audioUrl,
                            feedUrl = feedUrl,
                            artworkUrl = artwork,
                            genre = genre,
                            durationMs = durationMs,
                            releaseDateMs = releaseMs,
                            country = country
                        )
                    )
                }
                items
            } catch (_: Exception) {
                emptyList()
            }
        }

        private fun extractGenreNames(array: JSONArray?): List<String> {
            if (array == null) return emptyList()
            val out = ArrayList<String>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i)
                val name = obj?.optString("name", "")?.trim() ?: array.optString(i, "").trim()
                if (name.isNotBlank()) out.add(name)
            }
            return out
        }

        fun parseIsoDateMs(raw: String?): Long {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isBlank()) return 0L
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd HH:mm:ss"
            )
            for (pattern in patterns) {
                val parsed = runCatching {
                    SimpleDateFormat(pattern, Locale.US).apply {
                        isLenient = true
                        timeZone = TimeZone.getTimeZone("UTC")
                    }.parse(trimmed)?.time
                }.getOrNull()
                if (parsed != null && parsed > 0L) return parsed
            }
            return 0L
        }

        fun formatDurationLabel(durationMs: Long): String {
            if (durationMs <= 0L) return "20:00"
            val totalSeconds = (durationMs / 1000L).coerceAtLeast(1L)
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
            }
        }
    }
}
