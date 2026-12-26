package com.example.data.api

import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.network.NetworkClient
import com.example.data.rss.UrlSanitizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object NavigationStagingCache {
    private const val MAX_ENTRIES = 160
    private val episodeMap = ConcurrentHashMap<String, PodcastEpisode>()
    private val channelMap = ConcurrentHashMap<String, PodcastChannel>()

    fun stageEpisode(episode: PodcastEpisode) {
        if (episode.id.isBlank()) return
        if (episodeMap.size >= MAX_ENTRIES) {
            val iterator = episodeMap.keys.iterator()
            var removed = 0
            while (iterator.hasNext() && removed < 40) {
                iterator.next()
                iterator.remove()
                removed++
            }
        }
        episodeMap[episode.id] = episode
    }

    fun stageEpisodes(episodes: List<PodcastEpisode>) {
        episodes.forEach { stageEpisode(it) }
    }

    fun getEpisode(episodeId: String): PodcastEpisode? {
        if (episodeId.isBlank()) return null
        return episodeMap[episodeId]
    }

    fun stageChannel(channel: PodcastChannel) {
        if (channelMap.size >= MAX_ENTRIES) {
            val iterator = channelMap.keys.iterator()
            var removed = 0
            while (iterator.hasNext() && removed < 40) {
                iterator.next()
                iterator.remove()
                removed++
            }
        }
        if (channel.feedUrl.isNotBlank()) {
            channelMap[channel.feedUrl] = channel
            val norm = UrlSanitizer.normalizeFeedUrlKey(channel.feedUrl)
            if (norm.isNotBlank()) channelMap[norm] = channel
        }
        if (channel.channelId.isNotBlank()) {
            channelMap[channel.channelId] = channel
            AppleIdAndUrlHelper.extractAppleCollectionId(channel.channelId)?.let { colId ->
                channelMap["apple_show_$colId"] = channel
                channelMap["apple_$colId"] = channel
            }
        }
    }

    fun getChannel(key: String): PodcastChannel? {
        if (key.isBlank()) return null
        channelMap[key]?.let { return it }
        val norm = UrlSanitizer.normalizeFeedUrlKey(key)
        if (norm.isNotBlank()) {
            channelMap[norm]?.let { return it }
        }
        AppleIdAndUrlHelper.extractAppleCollectionId(key)?.let { colId ->
            channelMap["apple_show_$colId"]?.let { return it }
            channelMap["apple_$colId"]?.let { return it }
        }
        return null
    }

    fun clear() {
        episodeMap.clear()
        channelMap.clear()
    }
}

object AppleIdAndUrlHelper {
    private const val USER_AGENT = "LydraCast/1.0 (Android; Apple Podcasts Resolver)"
    private val APPLE_WEB_SHOW_ID_REGEX = Regex("""podcasts\.apple\.com/.*/id(\d+)""", RegexOption.IGNORE_CASE)
    private val APPLE_WEB_EPISODE_ID_REGEX = Regex("""[?&]i=(\d+)""", RegexOption.IGNORE_CASE)
    private val DIGITS_ONLY_REGEX = Regex("""^\d+$""")
    private val PURE_TRACK_ID_REGEX = Regex("""^\d{5,}$""")
    const val APPLE_SHOW_PREFIX = "apple_show_"
    const val APPLE_SEARCH_PREFIX = "apple_search:"

    fun extractAppleCollectionId(raw: String?): Long? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith(APPLE_SHOW_PREFIX, ignoreCase = true)) {
            val digits = trimmed.substring(APPLE_SHOW_PREFIX.length).trim()
            if (DIGITS_ONLY_REGEX.matches(digits)) return digits.toLongOrNull()?.takeIf { it > 0L }
        }
        if (trimmed.startsWith("apple_", ignoreCase = true) &&
            !trimmed.startsWith("apple_ep_", ignoreCase = true) &&
            !trimmed.startsWith("apple_url_", ignoreCase = true)
        ) {
            val suffix = trimmed.substring("apple_".length).trim()
            if (DIGITS_ONLY_REGEX.matches(suffix)) return suffix.toLongOrNull()?.takeIf { it > 0L }
        }
        APPLE_WEB_SHOW_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { idStr ->
            return idStr.toLongOrNull()?.takeIf { it > 0L }
        }
        return null
    }

    fun extractAppleEpisodeTrackId(rawId: String?): Long? {
        val trimmed = rawId?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith("apple_ep_", ignoreCase = true)) {
            val digits = trimmed.substring("apple_ep_".length).trim()
            if (DIGITS_ONLY_REGEX.matches(digits)) return digits.toLongOrNull()?.takeIf { it > 0L }
        }
        if (trimmed.contains("podcasts.apple.com", ignoreCase = true)) {
            APPLE_WEB_EPISODE_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { idStr ->
                return idStr.toLongOrNull()?.takeIf { it > 0L }
            }
        }
        if (PURE_TRACK_ID_REGEX.matches(trimmed)) {
            return trimmed.toLongOrNull()?.takeIf { it > 0L }
        }
        return null
    }

    fun extractAppleSearchQuery(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (!trimmed.startsWith(APPLE_SEARCH_PREFIX, ignoreCase = true)) return null
        return trimmed.substring(APPLE_SEARCH_PREFIX.length).trim().takeIf { it.isNotBlank() }
    }

    fun isAppleSyntheticOrDirectoryTarget(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        return extractAppleCollectionId(raw) != null || extractAppleSearchQuery(raw) != null
    }

    fun resolveChannelNavTarget(
        feedUrl: String?,
        channelId: String? = null,
        creatorName: String? = null
    ): String {
        val cleanFeed = feedUrl?.trim().orEmpty()
        if (cleanFeed.isNotBlank()) {
            if (cleanFeed.startsWith("http://", ignoreCase = true) ||
                cleanFeed.startsWith("https://", ignoreCase = true) ||
                isAppleSyntheticOrDirectoryTarget(cleanFeed)
            ) {
                return cleanFeed
            }
        }
        extractAppleCollectionId(channelId)?.let { colId ->
            return "$APPLE_SHOW_PREFIX$colId"
        }
        val cleanCreator = creatorName?.trim().orEmpty()
        if (cleanCreator.isNotBlank() &&
            !cleanCreator.equals("Apple Podcasts", ignoreCase = true) &&
            !cleanCreator.equals("Autor Desconhecido", ignoreCase = true) &&
            !cleanCreator.equals("Podcast", ignoreCase = true) &&
            !cleanCreator.equals("Canal de Podcast", ignoreCase = true)
        ) {
            return "$APPLE_SEARCH_PREFIX$cleanCreator"
        }
        return ""
    }

    fun normalizeFeedUrlVariants(rawUrl: String): List<String> {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return emptyList()
        val variants = LinkedHashSet<String>()
        fun addHttpForms(candidate: String) {
            if (candidate.isBlank()) return
            variants.add(candidate)
            if (candidate.startsWith("http://", ignoreCase = true) ||
                candidate.startsWith("https://", ignoreCase = true)
            ) {
                val noSlash = candidate.trimEnd('/')
                variants.add(noSlash)
                variants.add("$noSlash/")
                if (candidate.startsWith("http://", ignoreCase = true)) {
                    val httpsForm = "https://" + candidate.substring(7)
                    variants.add(httpsForm)
                    variants.add(httpsForm.trimEnd('/'))
                    variants.add("${httpsForm.trimEnd('/')}/")
                } else if (candidate.startsWith("https://", ignoreCase = true)) {
                    val httpForm = "http://" + candidate.substring(8)
                    variants.add(httpForm)
                    variants.add(httpForm.trimEnd('/'))
                    variants.add("${httpForm.trimEnd('/')}/")
                }
            }
        }
        addHttpForms(trimmed)
        val sanitized = UrlSanitizer.sanitizeUrl(trimmed)
        if (sanitized.isNotBlank()) addHttpForms(sanitized)
        return variants.toList()
    }

    suspend fun lookupShowByCollectionId(
        collectionId: Long,
        baseUrl: String = ApplePodcastClient.currentBaseUrl,
        client: OkHttpClient = NetworkClient.okHttpClient
    ): AppleShowCandidate? = withContext(Dispatchers.IO) {
        if (collectionId <= 0L) return@withContext null
        val cleanBase = baseUrl.trimEnd('/')
        val url = "$cleanBase/lookup?id=$collectionId&entity=podcast"
        val rawJson = executeGet(url, client) ?: return@withContext null
        parseShowLookupOrSearch(rawJson).firstOrNull { it.collectionId == collectionId }
            ?: parseShowLookupOrSearch(rawJson).firstOrNull()
    }

    suspend fun lookupEpisodeByTrackId(
        trackId: Long,
        baseUrl: String = ApplePodcastClient.currentBaseUrl,
        client: OkHttpClient = NetworkClient.okHttpClient
    ): AppleEpisodeCandidate? = withContext(Dispatchers.IO) {
        if (trackId <= 0L) return@withContext null
        val cleanBase = baseUrl.trimEnd('/')
        val firstJson = executeGet("$cleanBase/lookup?id=$trackId&entity=podcastEpisode", client)
        val firstParsed = firstJson?.let { AppleMagicMixCatalogClient.parseEpisodeResponse(it) }.orEmpty()
        if (firstParsed.isNotEmpty()) {
            return@withContext firstParsed.firstOrNull { it.trackId == trackId } ?: firstParsed.first()
        }
        val secondJson = executeGet("$cleanBase/lookup?id=$trackId", client)
        val secondParsed = secondJson?.let { AppleMagicMixCatalogClient.parseEpisodeResponse(it) }.orEmpty()
        secondParsed.firstOrNull { it.trackId == trackId } ?: secondParsed.firstOrNull()
    }

    suspend fun searchShowByName(
        query: String,
        baseUrl: String = ApplePodcastClient.currentBaseUrl,
        client: OkHttpClient = NetworkClient.okHttpClient
    ): AppleShowCandidate? = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.length < 2) return@withContext null
        val cleanBase = baseUrl.trimEnd('/')
        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        val url = "$cleanBase/search?media=podcast&entity=podcast&term=$encoded&limit=5"
        val rawJson = executeGet(url, client) ?: return@withContext null
        val candidates = parseShowLookupOrSearch(rawJson)
        val exact = candidates.firstOrNull {
            it.title.equals(cleanQuery, ignoreCase = true) && it.feedUrl.isNotBlank()
        } ?: candidates.firstOrNull {
            it.feedUrl.isNotBlank() && (
                it.title.contains(cleanQuery, ignoreCase = true) ||
                    cleanQuery.contains(it.title, ignoreCase = true)
                )
        }
        exact ?: candidates.firstOrNull { it.feedUrl.isNotBlank() } ?: candidates.firstOrNull()
    }

    suspend fun resolveEpisodeAudioFallback(
        episode: PodcastEpisode,
        baseUrl: String = ApplePodcastClient.currentBaseUrl,
        client: OkHttpClient = NetworkClient.okHttpClient
    ): String? {
        val trackId = extractAppleEpisodeTrackId(episode.id)
            ?: extractAppleEpisodeTrackId(episode.feedUrl)
            ?: return null
        val candidate = lookupEpisodeByTrackId(trackId, baseUrl = baseUrl, client = client) ?: return null
        return AppleDirectorySearchDataSource.sanitizeHttpUrl(candidate.audioUrl).takeIf { it.isNotBlank() }
    }

    internal fun parseShowLookupOrSearch(rawJson: String, defaultCountry: String = "PT"): List<AppleShowCandidate> {
        if (rawJson.isBlank()) return emptyList()
        return try {
            val results = JSONObject(rawJson).optJSONArray("results") ?: return emptyList()
            val items = ArrayList<AppleShowCandidate>(results.length())
            for (i in 0 until results.length()) {
                val obj = results.optJSONObject(i) ?: continue
                val wrapperType = obj.optString("wrapperType", "")
                val kind = obj.optString("kind", "")
                if (wrapperType == "podcastEpisode" || kind == "podcast-episode") continue

                val collectionId = obj.optLong("collectionId", obj.optLong("trackId", 0L))
                val rawFeed = obj.optString("feedUrl", "").trim()
                val feedUrl = AppleDirectorySearchDataSource.sanitizeHttpUrl(rawFeed)
                if (rawFeed.isNotBlank() && feedUrl.isBlank()) continue
                if (feedUrl.isBlank() && collectionId <= 0L) continue

                val title = obj.optString("collectionName", "").trim()
                    .ifBlank { obj.optString("trackName", "").trim() }
                if (title.isBlank()) continue

                val author = obj.optString("artistName", "").trim()
                val artwork = AppleDirectorySearchDataSource.sanitizeHttpUrl(obj.optString("artworkUrl600", ""))
                    .ifBlank { AppleDirectorySearchDataSource.sanitizeHttpUrl(obj.optString("artworkUrl160", "")) }
                    .ifBlank { AppleDirectorySearchDataSource.sanitizeHttpUrl(obj.optString("artworkUrl100", "")) }
                val primaryGenre = obj.optString("primaryGenreName", "").trim().ifBlank { "Podcast" }
                val genres = extractGenres(obj.optJSONArray("genres"))
                val trackCount = obj.optInt("trackCount", 0).coerceAtLeast(0)
                val country = obj.optString("country", defaultCountry).trim().ifBlank { defaultCountry }
                val releaseMs = AppleMagicMixCatalogClient.parseIsoDateMs(obj.optString("releaseDate", ""))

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

    private fun extractGenres(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val out = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i)
            val name = obj?.optString("name", "")?.trim() ?: array.optString(i, "").trim()
            if (name.isNotBlank()) out.add(name)
        }
        return out
    }

    private fun executeGet(url: String, baseClient: OkHttpClient): String? {
        return try {
            val client = baseClient.newBuilder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .build()
            val request = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                response.body?.string()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}
