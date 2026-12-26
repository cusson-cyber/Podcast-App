package com.example.data.rss

import android.util.Log
import com.example.data.database.AiLoadStatus
import com.example.data.database.EpisodeTranscript
import com.example.data.database.PodcastEpisode
import com.example.data.database.TranscriptSource
import com.example.data.network.NetworkClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.Locale

object TranscriptHelper {
    private const val TAG = "TranscriptHelper"
    private const val MAX_TRANSCRIPT_BYTES = 2 * 1024 * 1024 // 2 MB
    private const val MAX_AUDIO_SAMPLE_BYTES = 3_500_000     // ~3.5 MB (~3-5 mins of podcast MP3)
    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun logW(msg: String) {
        try {
            Log.w(TAG, msg)
        } catch (_: Throwable) {
            // Plain JVM unit test environment
        }
    }

    private fun logE(msg: String, tr: Throwable? = null) {
        try {
            Log.e(TAG, msg, tr)
        } catch (_: Throwable) {
            // Plain JVM unit test environment
        }
    }

    suspend fun fetchCreatorTranscript(
        episodeId: String,
        transcriptUrl: String,
        description: String = "",
        fallbackLanguage: String = "pt",
        episodeDurationMs: Long = 0L,
        fetcher: suspend (candidateUrl: String) -> EpisodeTranscript? = { candidate ->
            fetchAndParseStructuredTranscript(
                episodeId = episodeId,
                transcriptUrl = candidate,
                fallbackLanguage = fallbackLanguage,
                episodeDurationMs = episodeDurationMs
            )
        }
    ): EpisodeTranscript? {
        val candidates = CreatorTranscriptLinkExtractor.extractCandidateUrls(transcriptUrl, description)
        for (candidate in candidates) {
            val parsed = fetcher(candidate)
            if (parsed != null && parsed.cues.isNotEmpty()) {
                return parsed.copy(source = TranscriptSource.AUTHOR_RSS, status = AiLoadStatus.READY)
            }
        }
        return null
    }

    suspend fun fetchAndParseStructuredTranscript(
        episodeId: String,
        transcriptUrl: String,
        fallbackLanguage: String = "pt",
        episodeDurationMs: Long = 0L
    ): EpisodeTranscript? = withContext(Dispatchers.IO) {
        val cleanUrl = UrlSanitizer.sanitizeUrl(transcriptUrl)
        if (cleanUrl.isBlank()) return@withContext null

        return@withContext try {
            val request = Request.Builder()
                .url(cleanUrl)
                .header("Accept", "text/vtt, application/srt, application/x-subrip, application/json, text/plain, */*")
                .build()

            NetworkClient.executeWithRetry(request).use { response ->
                if (!response.isSuccessful) {
                    logW("Falha ao obter transcrição RSS ($cleanUrl): HTTP ${response.code}")
                    return@withContext null
                }
                val contentType = response.header("Content-Type")?.lowercase() ?: ""
                val bodyBytes = response.body?.byteStream()?.use { input ->
                    readUpTo(input, MAX_TRANSCRIPT_BYTES)
                } ?: return@withContext null

                val rawText = bodyBytes.toString(Charsets.UTF_8).trim()
                if (rawText.isBlank()) return@withContext null

                TranscriptCueParser.parseToTranscript(
                    episodeId = episodeId,
                    rawText = rawText,
                    sourceUrl = cleanUrl,
                    contentType = contentType,
                    source = TranscriptSource.AUTHOR_RSS,
                    status = AiLoadStatus.READY,
                    fallbackLanguage = fallbackLanguage,
                    episodeDurationMs = episodeDurationMs
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logE("Erro ao transferir transcrição RSS: ${e.message}", e)
            null
        }
    }

    suspend fun fetchAndParseRssTranscript(transcriptUrl: String): String? =
        fetchAndParseStructuredTranscript(
            episodeId = "",
            transcriptUrl = transcriptUrl
        )?.toDisplayText()?.takeIf { it.isNotBlank() }

    fun parseTranscriptContent(
        rawText: String,
        sourceUrl: String = "",
        contentType: String = ""
    ): String? {
        val trimmed = rawText.trim().trim('\uFEFF')
        if (trimmed.isBlank()) return null

        val lowerUrl = sourceUrl.lowercase()
        val lowerType = contentType.lowercase()

        return when {
            lowerType.contains("json") || lowerUrl.endsWith(".json") || trimmed.startsWith("{") -> {
                parsePodcasting20Json(trimmed) ?: trimmed.takeIf { !it.startsWith("{") }
            }
            lowerType.contains("vtt") || lowerUrl.endsWith(".vtt") || trimmed.startsWith("WEBVTT", ignoreCase = true) ||
                trimmed.contains("-->") -> {
                parseSrtOrVtt(trimmed)
            }
            lowerType.contains("html") || trimmed.startsWith("<html", ignoreCase = true) || trimmed.startsWith("<!DOCTYPE", ignoreCase = true) -> {
                val stripped = stripHtml(trimmed)
                if (stripped.length > 40) stripped else null
            }
            else -> {
                stripHtml(trimmed).takeIf { it.isNotBlank() }
            }
        }
    }

    internal fun parseSrtOrVtt(raw: String): String? {
        val lines = raw.replace("\r\n", "\n").replace("\r", "\n").lines()
        val sb = StringBuilder()

        var i = 0
        // Skip WEBVTT header/metadata blocks if present
        while (i < lines.size) {
            val line = lines[i].trim()
            if (line.equals("WEBVTT", ignoreCase = true) ||
                line.startsWith("Kind:", ignoreCase = true) ||
                line.startsWith("Language:", ignoreCase = true) ||
                line.startsWith("STYLE", ignoreCase = true) ||
                line.startsWith("NOTE", ignoreCase = true)
            ) {
                while (i < lines.size && lines[i].isNotBlank()) {
                    i++
                }
                i++
            } else {
                break
            }
        }

        val arrowRegex = Regex("""(\d{1,2}:)?\d{1,2}:\d{2}[.,]\d{1,3}\s*-->\s*(\d{1,2}:)?\d{1,2}:\d{2}[.,]\d{1,3}""")
        var currentTimestamp: String? = null
        val cueBuffer = mutableListOf<String>()

        fun flushCue() {
            if (cueBuffer.isNotEmpty()) {
                val text = stripHtml(cueBuffer.joinToString(" ")).replace(Regex("\\s+"), " ").trim()
                if (text.isNotBlank()) {
                    if (currentTimestamp != null) {
                        sb.append('[').append(currentTimestamp).append("] ").append(text).append("\n\n")
                    } else {
                        sb.append(text).append("\n\n")
                    }
                }
                cueBuffer.clear()
            }
            currentTimestamp = null
        }

        while (i < lines.size) {
            val line = lines[i].trim()
            when {
                line.isEmpty() -> flushCue()
                line.all { it.isDigit() } && i + 1 < lines.size && arrowRegex.containsMatchIn(lines[i + 1]) -> {
                    // Numeric SRT cue index — skip
                }
                arrowRegex.containsMatchIn(line) -> {
                    flushCue()
                    val startPart = line.substringBefore("-->").trim().substringBefore(" ")
                    currentTimestamp = normalizeTimestampToBracketFormat(startPart)
                }
                else -> {
                    // Convert WebVTT <v Speaker>Tag</v> into "(Speaker): Tag"
                    val formattedLine = line.replace(Regex("""<v\s+([^>]+)>""")) { match ->
                        "(${match.groupValues[1].trim()}): "
                    }
                    cueBuffer.add(formattedLine)
                }
            }
            i++
        }
        flushCue()

        val result = sb.toString().trim()
        return result.takeIf { it.isNotBlank() }
    }

    internal fun parsePodcasting20Json(rawJson: String): String? {
        return try {
            val root = jsonParser.parseToJsonElement(rawJson).jsonObject
            val segments = root["segments"]?.jsonArray ?: return null
            val sb = StringBuilder()
            for (element in segments) {
                val seg = element.jsonObject
                val bodyRaw = seg["body"]?.jsonPrimitive?.content.orEmpty()
                val body = stripHtml(bodyRaw).trim()
                if (body.isBlank()) continue
                val startSec = (seg["startTime"]?.jsonPrimitive?.doubleOrNull ?: 0.0).toLong().coerceAtLeast(0L)
                val speaker = seg["speaker"]?.jsonPrimitive?.content?.trim().orEmpty()
                val timestamp = formatSecondsAsTimestamp(startSec)
                sb.append('[').append(timestamp).append(']')
                if (speaker.isNotBlank()) {
                    sb.append(" (").append(speaker).append("):")
                }
                sb.append(' ').append(body).append("\n\n")
            }
            sb.toString().trim().takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            logW("JSON de transcrição inválido: ${e.message}")
            null
        }
    }

    data class AudioSegmentChunk(
        val bytes: ByteArray,
        val mimeType: String,
        val offsetSeconds: Long
    )

    suspend fun fetchBoundedAudioSample(episode: PodcastEpisode): Pair<ByteArray, String>? =
        fetchAudioSegments(episode, maxSegments = 1, chunkBytes = MAX_AUDIO_SAMPLE_BYTES)
            .firstOrNull()
            ?.let { it.bytes to it.mimeType }

    suspend fun fetchAudioSegments(
        episode: PodcastEpisode,
        maxSegments: Int = 3,
        chunkBytes: Int = 2_600_000
    ): List<AudioSegmentChunk> = withContext(Dispatchers.IO) {
        val segments = mutableListOf<AudioSegmentChunk>()
        val safeMax = maxSegments.coerceIn(1, 5)
        val estDurationSec = (episode.fullDurationMs / 1000L).coerceAtLeast(0L)

        // 1. Prefer already downloaded local file
        val localPath = episode.localFilePath
        if (!localPath.isNullOrBlank()) {
            val file = File(localPath)
            if (file.exists() && file.length() > 8192) {
                val totalBytes = file.length().coerceAtLeast(1L)
                val mime = detectAudioMimeType(localPath, null)
                val bytesPerSec = if (estDurationSec > 30L) {
                    (totalBytes.toDouble() / estDurationSec.toDouble()).coerceAtLeast(6_000.0)
                } else 16_000.0
                return@withContext try {
                    java.io.RandomAccessFile(file, "r").use { raf ->
                        var offset = 0L
                        var count = 0
                        while (offset < totalBytes && count < safeMax) {
                            raf.seek(offset)
                            val toRead = minOf(chunkBytes.toLong(), totalBytes - offset).toInt()
                            val buf = ByteArray(toRead)
                            var totalRead = 0
                            while (totalRead < toRead) {
                                val r = raf.read(buf, totalRead, toRead - totalRead)
                                if (r <= 0) break
                                totalRead += r
                            }
                            if (totalRead > 8192) {
                                val slice = if (totalRead == buf.size) buf else buf.copyOf(totalRead)
                                val offsetSec = (offset.toDouble() / bytesPerSec).toLong().coerceAtLeast(0L)
                                segments += AudioSegmentChunk(slice, mime, offsetSec)
                            }
                            offset += chunkBytes
                            count++
                        }
                    }
                    segments
                } catch (e: Exception) {
                    logW("Erro ao ler segmentos locais de áudio: ${e.message}")
                    emptyList()
                }
            }
        }

        // 2. Fetch bounded HTTP range chunks from audioUrl
        val cleanAudioUrl = UrlSanitizer.sanitizeUrl(episode.audioUrl)
        if (cleanAudioUrl.isBlank()) return@withContext emptyList()

        for (index in 0 until safeMax) {
            val startByte = index.toLong() * chunkBytes.toLong()
            val endByte = startByte + chunkBytes.toLong() - 1L
            try {
                val request = Request.Builder()
                    .url(cleanAudioUrl)
                    .header("Range", "bytes=$startByte-$endByte")
                    .header("Accept", "audio/*, */*;q=0.8")
                    .build()

                var hitEnd = false
                NetworkClient.executeWithRetry(request).use { response ->
                    if (!response.isSuccessful && response.code != 206) {
                        logW("Falha ao obter segmento $index ($cleanAudioUrl): HTTP ${response.code}")
                        return@withContext segments
                    }
                    val contentType = response.header("Content-Type")?.lowercase() ?: ""
                    if (contentType.contains("text/html")) return@withContext segments
                    val contentRange = response.header("Content-Range").orEmpty()
                    val totalSize = contentRange.substringAfter('/', "").toLongOrNull() ?: -1L
                    val bytes = response.body?.byteStream()?.use { input ->
                        readUpTo(input, chunkBytes)
                    } ?: return@withContext segments
                    if (bytes.size <= 8192) {
                        hitEnd = true
                    } else {
                        val bytesPerSec = if (totalSize > 0L && estDurationSec > 30L) {
                            (totalSize.toDouble() / estDurationSec.toDouble()).coerceAtLeast(6_000.0)
                        } else 16_000.0
                        val offsetSec = (startByte.toDouble() / bytesPerSec).toLong().coerceAtLeast(0L)
                        segments += AudioSegmentChunk(
                            bytes = bytes,
                            mimeType = detectAudioMimeType(cleanAudioUrl, contentType),
                            offsetSeconds = offsetSec
                        )
                        if (response.code != 206 || bytes.size < chunkBytes || (totalSize > 0L && startByte + bytes.size >= totalSize)) {
                            hitEnd = true
                        }
                    }
                }
                if (hitEnd) break
            } catch (e: Exception) {
                logW("Erro ao transferir segmento de áudio $index: ${e.message}")
                break
            }
        }
        segments
    }

    private fun detectAudioMimeType(urlOrPath: String, headerType: String?): String {
        val header = headerType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        if (header.startsWith("audio/")) return header
        val lower = urlOrPath.lowercase()
        return when {
            lower.contains(".m4a") || lower.contains(".mp4") -> "audio/mp4"
            lower.contains(".ogg") || lower.contains(".opus") -> "audio/ogg"
            lower.contains(".wav") -> "audio/wav"
            lower.contains(".aac") -> "audio/aac"
            else -> "audio/mpeg"
        }
    }

    private fun normalizeTimestampToBracketFormat(rawTimestamp: String): String {
        val clean = rawTimestamp.substringBefore(',').substringBefore('.').trim()
        val parts = clean.split(':').mapNotNull { it.toLongOrNull() }
        val totalSeconds = when (parts.size) {
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            2 -> parts[0] * 60 + parts[1]
            1 -> parts[0]
            else -> 0L
        }
        return formatSecondsAsTimestamp(totalSeconds)
    }

    private fun formatSecondsAsTimestamp(totalSeconds: Long): String {
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    private fun stripHtml(text: String): String {
        return text
            .replace(Regex("<[^>]*>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("[ \\t]+"), " ")
            .trim()
    }

    private fun readUpTo(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var remaining = maxBytes
        while (remaining > 0) {
            val read = input.read(buffer, 0, minOf(buffer.size, remaining))
            if (read == -1) break
            out.write(buffer, 0, read)
            remaining -= read
        }
        return out.toByteArray()
    }
}
