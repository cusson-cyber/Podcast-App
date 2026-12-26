package com.example.data.api

import com.example.data.database.PodcastChannel
import com.example.data.network.NetworkClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

data class AppleDirectoryPodcast(
    val title: String,
    val author: String,
    val feedUrl: String,
    val artworkUrl: String,
    val category: String,
    val episodeCount: Int,
    val collectionId: Long = 0L
) {
    fun toPodcastChannel(): PodcastChannel {
        val subtitle = buildString {
            if (author.isNotBlank()) {
                append("Por ")
                append(author)
            }
            if (episodeCount > 0) {
                if (isNotEmpty()) append(" · ")
                append("$episodeCount episódios")
            }
        }
        val resolvedChannelId = if (collectionId > 0L) {
            "apple_$collectionId"
        } else {
            "apple_${AppleDirectorySearchDataSource.normalizeFeedUrlKey(feedUrl).hashCode().toUInt()}"
        }
        return PodcastChannel(
            feedUrl = feedUrl,
            channelId = resolvedChannelId,
            title = title,
            description = subtitle,
            imageUrl = artworkUrl,
            rssImageUrl = artworkUrl,
            category = category.ifBlank { "Podcast" },
            isSubscribed = false,
            region = "Internacional",
            language = "Todas",
            authorityScore = 40
        )
    }
}

sealed interface AppleSearchOutcome {
    data class Success(
        val results: List<AppleDirectoryPodcast>,
        val fromCache: Boolean = false
    ) : AppleSearchOutcome

    data class Error(
        val message: String,
        val isRateLimited: Boolean = false
    ) : AppleSearchOutcome
}

class AppleDirectorySearchDataSource(
    private val baseUrl: String = DEFAULT_BASE_URL,
    client: OkHttpClient? = null
) {
    private val httpClient: OkHttpClient by lazy {
        (client ?: NetworkClient.okHttpClient)
            .newBuilder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private val cacheLock = Any()
    private val queryCache = object : LinkedHashMap<String, List<AppleDirectoryPodcast>>(
        MAX_CACHE_ENTRIES + 1,
        0.75f,
        true
    ) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<AppleDirectoryPodcast>>?): Boolean {
            return size > MAX_CACHE_ENTRIES
        }
    }

    fun getCached(query: String): List<AppleDirectoryPodcast>? {
        val key = normalizeQueryKey(query)
        if (key.length < MIN_QUERY_LENGTH) return null
        synchronized(cacheLock) {
            return queryCache[key]
        }
    }

    fun clearCache() {
        synchronized(cacheLock) {
            queryCache.clear()
        }
    }

    suspend fun search(
        query: String,
        bypassCache: Boolean = false
    ): AppleSearchOutcome {
        val trimmed = query.trim()
        if (trimmed.length < MIN_QUERY_LENGTH) {
            return AppleSearchOutcome.Success(emptyList(), fromCache = false)
        }

        val cacheKey = normalizeQueryKey(trimmed)
        if (!bypassCache) {
            synchronized(cacheLock) {
                queryCache[cacheKey]
            }?.let { cached ->
                return AppleSearchOutcome.Success(cached, fromCache = true)
            }
        }

        return withContext(Dispatchers.IO) {
            try {
                val encodedQuery = URLEncoder.encode(trimmed, "UTF-8")
                val cleanBase = baseUrl.trimEnd('/')
                val url = "$cleanBase/search?media=podcast&entity=podcast&term=$encodedQuery&limit=$SEARCH_LIMIT"

                val request = Request.Builder()
                    .url(url)
                    .get()
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    when {
                        response.code == 403 || response.code == 429 -> {
                            AppleSearchOutcome.Error(
                                message = "Limite de pesquisas temporário atingido. Tente novamente em instantes.",
                                isRateLimited = true
                            )
                        }
                        !response.isSuccessful -> {
                            AppleSearchOutcome.Error(
                                message = "Não foi possível consultar o diretório Apple (erro ${response.code})."
                            )
                        }
                        else -> {
                            val body = response.body?.string().orEmpty()
                            val parsed = parseSearchResponse(body)
                            synchronized(cacheLock) {
                                queryCache[cacheKey] = parsed
                            }
                            AppleSearchOutcome.Success(parsed, fromCache = false)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: SocketTimeoutException) {
                AppleSearchOutcome.Error("A pesquisa no diretório Apple excedeu o tempo limite.")
            } catch (_: UnknownHostException) {
                AppleSearchOutcome.Error("Sem ligação à internet para pesquisar no diretório Apple.")
            } catch (_: IOException) {
                AppleSearchOutcome.Error("Falha de rede ao consultar o diretório Apple.")
            } catch (_: Exception) {
                AppleSearchOutcome.Error("Erro ao processar resultados do diretório Apple.")
            }
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://itunes.apple.com"
        const val SEARCH_LIMIT = 25
        const val MIN_QUERY_LENGTH = 3
        private const val MAX_CACHE_ENTRIES = 30
        private const val USER_AGENT = "LydraCast/1.0 (Android; Podcast Directory Search)"

        fun normalizeQueryKey(query: String): String =
            query.trim().replace(Regex("\\s+"), " ").lowercase()

        fun normalizeFeedUrlKey(url: String?): String {
            if (url.isNullOrBlank()) return ""
            var normalized = url.trim().lowercase()
            if (normalized.startsWith("http://")) {
                normalized = "https://" + normalized.removePrefix("http://")
            }
            return normalized.trimEnd('/')
        }

        fun sanitizeHttpUrl(rawUrl: String?): String {
            if (rawUrl.isNullOrBlank()) return ""
            val trimmed = rawUrl.trim()
                .replace("\r", "")
                .replace("\n", "")
                .replace("\t", "")
            val parsed = trimmed.toHttpUrlOrNull() ?: return ""
            if (parsed.scheme != "http" && parsed.scheme != "https") return ""
            if (parsed.host.isBlank()) return ""
            return trimmed
        }

        fun parseSearchResponse(rawJson: String): List<AppleDirectoryPodcast> {
            if (rawJson.isBlank()) return emptyList()
            return try {
                val root = JSONObject(rawJson)
                val resultsArray = root.optJSONArray("results") ?: return emptyList()
                val seenKeys = HashSet<String>(resultsArray.length())
                val items = ArrayList<AppleDirectoryPodcast>(resultsArray.length())

                for (i in 0 until resultsArray.length()) {
                    val obj = resultsArray.optJSONObject(i) ?: continue
                    val rawFeedUrl = obj.optString("feedUrl", "").trim()
                    val sanitizedFeedUrl = sanitizeHttpUrl(rawFeedUrl)
                    if (rawFeedUrl.isNotBlank() && sanitizedFeedUrl.isBlank()) continue

                    val collectionId = obj.optLong("collectionId", obj.optLong("trackId", 0L))
                    val feedUrl = sanitizedFeedUrl.ifBlank {
                        if (collectionId > 0L) "${AppleIdAndUrlHelper.APPLE_SHOW_PREFIX}$collectionId" else ""
                    }
                    if (feedUrl.isBlank()) continue

                    val title = obj.optString("collectionName", "").trim()
                        .ifBlank { obj.optString("trackName", "").trim() }
                    if (title.isBlank()) continue

                    val dedupKey = normalizeFeedUrlKey(feedUrl).ifBlank { "id_$collectionId" }
                    if (!seenKeys.add(dedupKey)) continue

                    val author = obj.optString("artistName", "").trim()
                    val artwork600 = sanitizeHttpUrl(obj.optString("artworkUrl600", ""))
                    val artwork160 = sanitizeHttpUrl(obj.optString("artworkUrl160", ""))
                    val artwork100 = sanitizeHttpUrl(obj.optString("artworkUrl100", ""))
                    val artworkUrl = artwork600.ifBlank { artwork160 }.ifBlank { artwork100 }
                    val category = obj.optString("primaryGenreName", "").trim()
                        .ifBlank { "Podcast" }
                    val episodeCount = obj.optInt("trackCount", 0).coerceAtLeast(0)

                    items.add(
                        AppleDirectoryPodcast(
                            title = title,
                            author = author,
                            feedUrl = feedUrl,
                            artworkUrl = artworkUrl,
                            category = category,
                            episodeCount = episodeCount,
                            collectionId = collectionId
                        )
                    )
                }
                items
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
