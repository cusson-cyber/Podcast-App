package com.example.data.rss

import android.util.Log
import com.example.data.network.NetworkClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.jsoup.Jsoup
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object PodcastUrlResolver {
    private const val TAG = "PodcastUrlResolver"
    private const val USER_AGENT = "Mozilla/5.0 (Android; LydraCast/1.0)"
    private const val MAX_CACHE_ENTRIES = 256
    private const val MAX_HTML_BYTES = 262_144

    private val DIRECT_AUDIO_EXTENSIONS = listOf(".mp3", ".m4a", ".aac", ".wav", ".ogg", ".opus", ".flac", ".m4b")
    private val resolvedAudioCache = ConcurrentHashMap<String, String>()

    private val fastHeadClient by lazy {
        NetworkClient.okHttpClient.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    fun hasDirectAudioExtension(url: String): Boolean {
        val pathPart = url.trim()
            .substringBefore('#')
            .substringBefore('?')
            .trimEnd('/')
            .lowercase()
        return DIRECT_AUDIO_EXTENSIONS.any { pathPart.endsWith(it) }
    }

    private fun isAudioContentType(contentType: String): Boolean {
        return contentType.contains("audio", ignoreCase = true) ||
            contentType.contains("mpeg", ignoreCase = true) ||
            contentType.contains("ogg", ignoreCase = true) ||
            contentType.contains("aac", ignoreCase = true) ||
            contentType.contains("mp4", ignoreCase = true) ||
            contentType.contains("octet-stream", ignoreCase = true)
    }

    private fun cacheAudioResolution(original: String, resolved: String) {
        if (resolvedAudioCache.size >= MAX_CACHE_ENTRIES) {
            resolvedAudioCache.clear()
        }
        resolvedAudioCache[original] = resolved
    }

    /**
     * Resolves a potentially generic web URL to a direct audio file URL without downloading binary audio bodies.
     */
    suspend fun resolveAudioUrl(url: String): String = withContext(Dispatchers.IO) {
        val trimmedUrl = url.trim()
        if (trimmedUrl.isBlank()) return@withContext trimmedUrl

        if (hasDirectAudioExtension(trimmedUrl)) {
            return@withContext trimmedUrl
        }
        resolvedAudioCache[trimmedUrl]?.let { return@withContext it }

        try {
            ensureActive()
            val headRequest = Request.Builder()
                .url(trimmedUrl)
                .head()
                .header("User-Agent", USER_AGENT)
                .build()

            fastHeadClient.newCall(headRequest).execute().use { headResp ->
                val finalUrl = headResp.request.url.toString().ifBlank { trimmedUrl }
                val contentType = headResp.header("Content-Type").orEmpty()
                if (headResp.isSuccessful && (hasDirectAudioExtension(finalUrl) || isAudioContentType(contentType))) {
                    cacheAudioResolution(trimmedUrl, finalUrl)
                    return@withContext finalUrl
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "HEAD fallback to GET for $trimmedUrl: ${e.message}")
        }

        try {
            ensureActive()
            val getRequest = Request.Builder()
                .url(trimmedUrl)
                .get()
                .header("User-Agent", USER_AGENT)
                .header("Range", "bytes=0-65535")
                .build()

            fastHeadClient.newCall(getRequest).execute().use { resp ->
                val finalUrl = resp.request.url.toString().ifBlank { trimmedUrl }
                val contentType = resp.header("Content-Type")
                    ?: resp.body?.contentType()?.toString().orEmpty()

                if (hasDirectAudioExtension(finalUrl) || isAudioContentType(contentType)) {
                    cacheAudioResolution(trimmedUrl, finalUrl)
                    return@withContext finalUrl
                }

                if (contentType.contains("text/html", ignoreCase = true) ||
                    contentType.contains("xhtml", ignoreCase = true)
                ) {
                    val bodyBytes = resp.body?.source()?.let { source ->
                        source.request(MAX_HTML_BYTES.toLong())
                        val size = minOf(source.buffer.size, MAX_HTML_BYTES.toLong()).toInt()
                        if (size > 0) source.buffer.readByteArray(size.toLong()) else ByteArray(0)
                    } ?: ByteArray(0)
                    if (bodyBytes.isNotEmpty()) {
                        val doc = Jsoup.parse(String(bodyBytes, Charsets.UTF_8), finalUrl)
                        val extracted = doc.select("audio source[src]").firstOrNull()?.attr("abs:src")
                            ?.takeIf { it.isNotBlank() }
                            ?: doc.select("audio[src]").firstOrNull()?.attr("abs:src")
                                ?.takeIf { it.isNotBlank() }
                            ?: doc.select("a[href$=.mp3], a[href$=.m4a]").firstOrNull()?.attr("abs:href")
                                ?.takeIf { it.isNotBlank() }
                            ?: doc.select("a[href*=audio], a[href*=.mp3], a[href*=.m4a]").firstOrNull()?.attr("abs:href")
                                ?.takeIf { it.isNotBlank() }
                        if (!extracted.isNullOrBlank()) {
                            cacheAudioResolution(trimmedUrl, extracted)
                            return@withContext extracted
                        }
                    }
                }
                cacheAudioResolution(trimmedUrl, finalUrl)
                return@withContext finalUrl
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao resolver áudio para $trimmedUrl: ${e.message}")
        }

        return@withContext trimmedUrl
    }

    /**
     * Resolves a potentially generic web URL or aggregator link to a direct RSS feed URL
     * using LydraRssResolver.
     */
    suspend fun resolvePodcastUrl(inputUrl: String): String = withContext(Dispatchers.IO) {
        val trimmedUrl = inputUrl.trim()
        if (trimmedUrl.isBlank()) return@withContext ""
        return@withContext LydraRssResolver.resolveRssUrl(trimmedUrl)
    }
}
