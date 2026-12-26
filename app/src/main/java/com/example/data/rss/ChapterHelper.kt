package com.example.data.rss

import android.util.Log
import com.example.data.database.EpisodeChapter
import com.example.data.network.NetworkClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.util.Locale

object ChapterHelper {
    private const val TAG = "ChapterHelper"
    private const val MAX_CHAPTERS_BYTES = 1024 * 1024 // 1 MB
    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun logW(msg: String) {
        try {
            Log.w(TAG, msg)
        } catch (_: Throwable) {
            // Plain JVM unit test environment
        }
    }

    fun encodeChapters(chapters: List<EpisodeChapter>): String {
        val normalized = normalizeChapters(chapters)
        if (normalized.isEmpty()) return ""
        return runCatching { jsonParser.encodeToString(normalized) }.getOrDefault("")
    }

    fun decodeStoredChapters(rawJson: String): List<EpisodeChapter> {
        val trimmed = rawJson.trim()
        if (trimmed.isBlank()) return emptyList()
        return if (trimmed.startsWith("[")) {
            runCatching {
                normalizeChapters(jsonParser.decodeFromString<List<EpisodeChapter>>(trimmed))
            }.getOrElse { emptyList() }
        } else {
            parsePodcasting20JsonChapters(trimmed)
        }
    }

    fun parsePodcasting20JsonChapters(rawJson: String): List<EpisodeChapter> {
        val trimmed = rawJson.trim().trim('\uFEFF')
        if (trimmed.isBlank()) return emptyList()
        if (trimmed.startsWith("[")) {
            return decodeStoredChapters(trimmed)
        }
        return try {
            val root = jsonParser.parseToJsonElement(trimmed).jsonObject
            val array = root["chapters"]?.jsonArray ?: return emptyList()
            val parsed = array.mapIndexedNotNull { index, el ->
                val obj = el.jsonObject
                val tocIncluded = obj["toc"]?.jsonPrimitive?.booleanOrNull ?: true
                if (!tocIncluded) return@mapIndexedNotNull null
                val startSec = obj["startTime"]?.jsonPrimitive?.doubleOrNull ?: return@mapIndexedNotNull null
                val startMs = (startSec * 1000.0).toLong().coerceAtLeast(0L)
                val endSec = obj["endTime"]?.jsonPrimitive?.doubleOrNull
                val endMs = if (endSec != null && endSec > startSec) (endSec * 1000.0).toLong() else 0L
                val rawTitle = obj["title"]?.jsonPrimitive?.content?.trim().orEmpty()
                val title = rawTitle.ifBlank { "Capítulo ${index + 1}" }
                val img = UrlSanitizer.sanitizeUrl(obj["img"]?.jsonPrimitive?.content)
                val url = UrlSanitizer.sanitizeUrl(obj["url"]?.jsonPrimitive?.content)
                val summary = obj["summary"]?.jsonPrimitive?.content?.trim().orEmpty()
                val chapterId = obj["id"]?.jsonPrimitive?.content?.trim().orEmpty()
                    .ifBlank { "feed_${startMs}_${index}" }
                EpisodeChapter(
                    title = title,
                    startTimeMs = startMs,
                    endTimeMs = endMs,
                    imageUrl = img,
                    url = url,
                    id = chapterId,
                    shortSummary = summary,
                    source = "FEED"
                )
            }
            normalizeChapters(parsed)
        } catch (e: Exception) {
            logW("Erro ao interpretar capítulos JSON: ${e.message}")
            emptyList()
        }
    }

    suspend fun fetchChaptersFromUrl(chaptersUrl: String): List<EpisodeChapter> = withContext(Dispatchers.IO) {
        val cleanUrl = UrlSanitizer.sanitizeUrl(chaptersUrl)
        if (cleanUrl.isBlank()) return@withContext emptyList()
        return@withContext try {
            val request = Request.Builder()
                .url(cleanUrl)
                .header("Accept", "application/json+chapters, application/json, */*")
                .build()
            NetworkClient.executeWithRetry(request).use { response ->
                if (!response.isSuccessful) {
                    logW("HTTP ${response.code} ao transferir capítulos de $cleanUrl")
                    return@withContext emptyList()
                }
                val bytes = response.body?.byteStream()?.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var remaining = MAX_CHAPTERS_BYTES
                    while (remaining > 0) {
                        val read = input.read(buf, 0, minOf(buf.size, remaining))
                        if (read == -1) break
                        out.write(buf, 0, read)
                        remaining -= read
                    }
                    out.toByteArray()
                } ?: return@withContext emptyList()

                parsePodcasting20JsonChapters(bytes.toString(Charsets.UTF_8))
            }
        } catch (e: Exception) {
            logW("Erro ao transferir capítulos RSS: ${e.message}")
            emptyList()
        }
    }

    /**
     * Parses Podlove Simple Chapters / NPT timestamps:
     * supports `HH:MM:SS.sss`, `HH:MM:SS`, `MM:SS.sss`, `MM:SS`, or decimal seconds `"125.5"`.
     */
    fun parseTimestampToMs(raw: String?): Long? {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank()) return null

        if (!clean.contains(':')) {
            val sec = clean.replace(',', '.').toDoubleOrNull() ?: return null
            return (sec * 1000.0).toLong().coerceAtLeast(0L)
        }

        val colonParts = clean.split(':')
        if (colonParts.size !in 2..3) return null

        return try {
            val lastParts = colonParts.last().replace(',', '.').split('.')
            val wholeSeconds = lastParts[0].toLongOrNull() ?: return null
            val millis = if (lastParts.size > 1) {
                val frac = lastParts[1].padEnd(3, '0').take(3)
                frac.toLongOrNull() ?: 0L
            } else 0L

            when (colonParts.size) {
                3 -> {
                    val h = colonParts[0].toLongOrNull() ?: return null
                    val m = colonParts[1].toLongOrNull() ?: return null
                    ((h * 3600L + m * 60L + wholeSeconds) * 1000L + millis).coerceAtLeast(0L)
                }
                2 -> {
                    val m = colonParts[0].toLongOrNull() ?: return null
                    ((m * 60L + wholeSeconds) * 1000L + millis).coerceAtLeast(0L)
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun normalizeChapters(chapters: List<EpisodeChapter>): List<EpisodeChapter> {
        if (chapters.isEmpty()) return emptyList()
        val sorted = chapters
            .filter { it.title.isNotBlank() && it.startTimeMs >= 0L }
            .sortedBy { it.startTimeMs }
            .distinctBy { it.startTimeMs / 1000L to it.title.trim().lowercase() }

        return sorted.mapIndexed { idx, ch ->
            val nextStart = sorted.getOrNull(idx + 1)?.startTimeMs ?: 0L
            val effectiveEnd = when {
                ch.endTimeMs > ch.startTimeMs -> ch.endTimeMs
                nextStart > ch.startTimeMs -> nextStart
                else -> 0L
            }
            val effectiveId = ch.id.ifBlank { "${ch.source.lowercase()}_${ch.startTimeMs}_$idx" }
            ch.copy(id = effectiveId, endTimeMs = effectiveEnd)
        }
    }

    fun findCurrentChapterIndex(chapters: List<EpisodeChapter>, positionMs: Long): Int {
        if (chapters.isEmpty() || positionMs < 0L) return -1
        var low = 0
        var high = chapters.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (chapters[mid].startTimeMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    fun formatChapterTime(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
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
