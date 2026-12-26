package com.example.data.rss

import com.example.core.ai.UserAiCredentialStore
import com.example.data.network.NetworkClient
import com.example.data.api.GeminiClient
import com.example.data.database.AiLoadStatus
import com.example.data.database.EpisodeAiCacheContract
import com.example.data.database.EpisodeTranscript
import com.example.data.database.PodcastEpisode
import com.example.data.database.TranscriptCue
import com.example.data.database.TranscriptSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.Locale

data class TranscriptProgress(
    val currentChunk: Int,
    val totalChunks: Int,
    val coveredSeconds: Long,
    val totalSeconds: Long
) {
    val fraction: Float
        get() = if (totalChunks > 0) (currentChunk.toFloat() / totalChunks.toFloat()).coerceIn(0f, 1f) else 0f

    val statusLabel: String
        get() {
            val safeTotal = totalChunks.coerceAtLeast(currentChunk).coerceAtLeast(1)
            val coveredLabel = formatShortTime(coveredSeconds)
            val totalLabel = if (totalSeconds > 0L) formatShortTime(totalSeconds) else null
            return if (totalLabel != null) {
                "Parte $currentChunk de $safeTotal · $coveredLabel / $totalLabel"
            } else {
                "Parte $currentChunk de $safeTotal · $coveredLabel"
            }
        }

    private fun formatShortTime(totalSec: Long): String {
        val s = totalSec.coerceAtLeast(0L)
        val h = s / 3600L
        val m = (s % 3600L) / 60L
        val sec = s % 60L
        return if (h > 0L) String.format(Locale.US, "%d:%02d:%02d", h, m, sec)
        else String.format(Locale.US, "%02d:%02d", m, sec)
    }
}

/**
 * Orchestrates full-episode chunked BYOK ASR transcription across local downloaded audio
 * or remote HTTP streams (supporting both HTTP 206 Range requests and HTTP 200 sequential streams).
 *
 * Guarantees:
 * - Zero shared/developer credentials: aborts immediately if [hasUserCredential] returns false.
 * - Transcribes ALL chunks across the episode (no idx == 0 truncation).
 * - Normalizes relative LLM timestamps using each chunk's byte-estimated [offsetSeconds].
 * - Emits live incremental [TranscriptProgress] and partial [EpisodeTranscript] snapshots.
 */
object FullEpisodeTranscriber {
    internal const val DEFAULT_CHUNK_BYTES = 2_400_000
    internal const val MIN_VALID_CHUNK_BYTES = 8_192
    internal const val MAX_FULL_EPISODE_CHUNKS = 80

    data class StreamChunk(
        val index: Int,
        val bytes: ByteArray,
        val mimeType: String,
        val offsetSeconds: Long,
        val estimatedTotalChunks: Int
    )

    suspend fun transcribeFullEpisode(
        episode: PodcastEpisode,
        chunkBytes: Int = DEFAULT_CHUNK_BYTES,
        maxChunks: Int = MAX_FULL_EPISODE_CHUNKS,
        hasUserCredential: () -> Boolean = { GeminiClient.hasActiveUserCredential() },
        chunkTranscriber: suspend (
            audioBytes: ByteArray,
            mimeType: String,
            title: String,
            creatorName: String,
            language: String,
            offsetSeconds: Long
        ) -> String? = { bytes, mime, title, creator, lang, offset ->
            GeminiClient.transcribeAudio(bytes, mime, title, creator, lang, offset)
        },
        chunkProvider: (suspend (onChunk: suspend (StreamChunk) -> Unit) -> Unit)? = null,
        onProgress: (TranscriptProgress) -> Unit = {},
        onPartialTranscript: suspend (EpisodeTranscript) -> Unit = {}
    ): EpisodeTranscript? = withContext(Dispatchers.IO) {
        if (!hasUserCredential()) return@withContext null

        val accumulatedCues = mutableListOf<TranscriptCue>()
        val languageIso = EpisodeAiCacheContract.normalizeIsoLanguage(episode.language)
        val totalDurationSec = (episode.fullDurationMs / 1000L).coerceAtLeast(0L)
        var detectedMaxChunks = 1
        var processedChunks = 0
        var lastCoveredSec = 0L

        suspend fun handleChunk(chunk: StreamChunk) {
            currentCoroutineContext().ensureActive()
            val safeTotalChunks = maxOf(detectedMaxChunks, chunk.estimatedTotalChunks, chunk.index + 1)
            detectedMaxChunks = safeTotalChunks

            onProgress(
                TranscriptProgress(
                    currentChunk = chunk.index + 1,
                    totalChunks = safeTotalChunks,
                    coveredSeconds = chunk.offsetSeconds.coerceAtLeast(lastCoveredSec),
                    totalSeconds = totalDurationSec
                )
            )

            val rawChunkText = try {
                chunkTranscriber(
                    chunk.bytes,
                    chunk.mimeType,
                    episode.title,
                    episode.creatorName,
                    episode.language,
                    chunk.offsetSeconds
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val safe = UserAiCredentialStore.redactSecrets(t.message)
                runCatching { android.util.Log.w("FullEpisodeTranscriber", "Falha no segmento ${chunk.index + 1}: $safe") }
                null
            }

            processedChunks++
            if (!rawChunkText.isNullOrBlank()) {
                val parsedChunk = TranscriptCueParser.parseToTranscript(
                    episodeId = episode.id,
                    rawText = rawChunkText,
                    source = TranscriptSource.AI_STREAMING,
                    status = AiLoadStatus.PARTIAL,
                    fallbackLanguage = languageIso,
                    episodeDurationMs = 0L
                )
                if (parsedChunk != null && parsedChunk.segments.isNotEmpty()) {
                    val aligned = alignChunkTimestamps(
                        cues = parsedChunk.segments,
                        offsetSeconds = chunk.offsetSeconds,
                        lastPreviousCueEndMs = accumulatedCues.lastOrNull()?.endMs ?: 0L
                    )
                    mergeCues(accumulatedCues, aligned)
                    val normalized = TranscriptCueParser.normalizeCues(accumulatedCues)
                    lastCoveredSec = maxOf(lastCoveredSec, (normalized.lastOrNull()?.endMs ?: 0L) / 1000L)
                    val partial = EpisodeTranscript(
                        episodeId = episode.id,
                        source = TranscriptSource.AI_STREAMING,
                        status = AiLoadStatus.PARTIAL,
                        language = languageIso,
                        hasExactTimestamps = true,
                        segments = normalized
                    )
                    onPartialTranscript(partial)
                }
            }

            onProgress(
                TranscriptProgress(
                    currentChunk = processedChunks,
                    totalChunks = maxOf(safeTotalChunks, processedChunks),
                    coveredSeconds = maxOf(lastCoveredSec, chunk.offsetSeconds),
                    totalSeconds = totalDurationSec
                )
            )
        }

        if (chunkProvider != null) {
            chunkProvider(::handleChunk)
        } else {
            val localHandled = streamLocalFileChunks(episode, chunkBytes, maxChunks, ::handleChunk)
            if (!localHandled) {
                streamRemoteAudioChunks(episode, chunkBytes, maxChunks, ::handleChunk)
            }
        }

        if (accumulatedCues.isEmpty()) return@withContext null
        EpisodeTranscript(
            episodeId = episode.id,
            source = TranscriptSource.AI_GENERATED,
            status = AiLoadStatus.READY,
            language = languageIso,
            hasExactTimestamps = true,
            segments = TranscriptCueParser.normalizeCues(accumulatedCues)
        )
    }

    /**
     * Ensures timestamps for chunk N are anchored to the episode timeline even if the LLM
     * reset its clock to [00:00] while transcribing an offset audio segment.
     */
    internal fun alignChunkTimestamps(
        cues: List<TranscriptCue>,
        offsetSeconds: Long,
        lastPreviousCueEndMs: Long
    ): List<TranscriptCue> {
        if (cues.isEmpty()) return emptyList()
        val offsetMs = offsetSeconds.coerceAtLeast(0L) * 1000L
        if (offsetMs < 30_000L) return cues

        val firstStart = cues.first().startMs
        val looksRelative = firstStart < (offsetMs * 0.65).toLong() ||
            (lastPreviousCueEndMs > 60_000L && firstStart < lastPreviousCueEndMs - 15_000L)
        if (!looksRelative) return cues

        val baseShift = maxOf(offsetMs, lastPreviousCueEndMs)
        return cues.map { cue ->
            cue.copy(
                startMs = cue.startMs + baseShift,
                endMs = (cue.endMs + baseShift).coerceAtLeast(cue.startMs + baseShift)
            )
        }
    }

    internal fun mergeCues(target: MutableList<TranscriptCue>, incoming: List<TranscriptCue>) {
        for (cue in incoming) {
            val trimmed = cue.text.trim()
            if (trimmed.isEmpty()) continue
            val isDuplicate = target.takeLast(6).any { prev ->
                kotlin.math.abs(prev.startMs - cue.startMs) <= 1_500L &&
                    prev.text.equals(trimmed, ignoreCase = true)
            }
            if (!isDuplicate) {
                target += cue.copy(index = target.size, text = trimmed)
            }
        }
    }

    private suspend fun streamLocalFileChunks(
        episode: PodcastEpisode,
        chunkBytes: Int,
        maxChunks: Int,
        onChunk: suspend (StreamChunk) -> Unit
    ): Boolean {
        val localPath = episode.localFilePath ?: return false
        val file = File(localPath)
        if (!file.exists() || file.length() <= MIN_VALID_CHUNK_BYTES) return false

        val totalBytes = file.length().coerceAtLeast(1L)
        val mime = detectAudioMimeType(localPath, null)
        val estDurationSec = (episode.fullDurationMs / 1000L).coerceAtLeast(0L)
        val bytesPerSec = estimateBytesPerSec(totalBytes, estDurationSec)
        val totalChunks = ((totalBytes + chunkBytes - 1L) / chunkBytes).toInt().coerceIn(1, maxChunks)

        RandomAccessFile(file, "r").use { raf ->
            var offset = 0L
            var idx = 0
            while (offset < totalBytes && idx < maxChunks) {
                currentCoroutineContext().ensureActive()
                raf.seek(offset)
                val toRead = minOf(chunkBytes.toLong(), totalBytes - offset).toInt()
                val buf = ByteArray(toRead)
                var readTotal = 0
                while (readTotal < toRead) {
                    val r = raf.read(buf, readTotal, toRead - readTotal)
                    if (r <= 0) break
                    readTotal += r
                }
                if (readTotal > MIN_VALID_CHUNK_BYTES) {
                    val slice = if (readTotal == buf.size) buf else buf.copyOf(readTotal)
                    val offsetSec = (offset.toDouble() / bytesPerSec).toLong().coerceAtLeast(0L)
                    onChunk(StreamChunk(idx, slice, mime, offsetSec, totalChunks))
                }
                offset += toRead
                idx++
            }
        }
        return true
    }

    private suspend fun streamRemoteAudioChunks(
        episode: PodcastEpisode,
        chunkBytes: Int,
        maxChunks: Int,
        onChunk: suspend (StreamChunk) -> Unit
    ) {
        val cleanAudioUrl = UrlSanitizer.sanitizeUrl(episode.audioUrl)
        if (cleanAudioUrl.isBlank()) return
        val estDurationSec = (episode.fullDurationMs / 1000L).coerceAtLeast(0L)

        var startByte = 0L
        var totalSize = -1L
        var idx = 0

        while (idx < maxChunks) {
            currentCoroutineContext().ensureActive()
            val endByte = startByte + chunkBytes.toLong() - 1L
            val request = Request.Builder()
                .url(cleanAudioUrl)
                .header("Range", "bytes=$startByte-$endByte")
                .header("Accept", "audio/*, */*;q=0.8")
                .build()

            var shouldContinueRange = false
            var streamedFull200 = false

            try {
                NetworkClient.executeWithRetry(request).use { response ->
                    if (!response.isSuccessful && response.code != 206) return
                    val contentType = response.header("Content-Type")?.lowercase().orEmpty()
                    if (contentType.contains("text/html")) return
                    val mime = detectAudioMimeType(cleanAudioUrl, contentType)

                    if (response.code == 206) {
                        val contentRange = response.header("Content-Range").orEmpty()
                        val parsedTotal = contentRange.substringAfter('/', "").toLongOrNull() ?: -1L
                        if (parsedTotal > 0L) totalSize = parsedTotal
                        val bytes = response.body?.byteStream()?.use { readUpTo(it, chunkBytes) } ?: return
                        if (bytes.size <= MIN_VALID_CHUNK_BYTES) return
                        val bytesPerSec = estimateBytesPerSec(totalSize, estDurationSec)
                        val offsetSec = (startByte.toDouble() / bytesPerSec).toLong().coerceAtLeast(0L)
                        val estChunks = if (totalSize > 0L) {
                            ((totalSize + chunkBytes - 1L) / chunkBytes).toInt().coerceIn(idx + 1, maxChunks)
                        } else {
                            (idx + 2).coerceAtMost(maxChunks)
                        }
                        onChunk(StreamChunk(idx, bytes, mime, offsetSec, estChunks))
                        startByte += bytes.size
                        idx++
                        shouldContinueRange = bytes.size >= chunkBytes && (totalSize <= 0L || startByte < totalSize)
                    } else {
                        // Server ignored Range and replied 200 OK: consume sequentially in bounded chunks
                        streamedFull200 = true
                        val contentLen = response.header("Content-Length")?.toLongOrNull() ?: -1L
                        if (contentLen > 0L) totalSize = contentLen
                        val bytesPerSec = estimateBytesPerSec(totalSize, estDurationSec)
                        val estChunks = if (totalSize > 0L) {
                            ((totalSize + chunkBytes - 1L) / chunkBytes).toInt().coerceIn(1, maxChunks)
                        } else 1
                        response.body?.byteStream()?.use { input ->
                            var localOffset = 0L
                            while (idx < maxChunks) {
                                currentCoroutineContext().ensureActive()
                                val bytes = readUpTo(input, chunkBytes)
                                if (bytes.size <= MIN_VALID_CHUNK_BYTES) break
                                val offsetSec = (localOffset.toDouble() / bytesPerSec).toLong().coerceAtLeast(0L)
                                onChunk(
                                    StreamChunk(
                                        index = idx,
                                        bytes = bytes,
                                        mimeType = mime,
                                        offsetSeconds = offsetSec,
                                        estimatedTotalChunks = maxOf(estChunks, idx + 1)
                                    )
                                )
                                localOffset += bytes.size
                                idx++
                                if (bytes.size < chunkBytes) break
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val safe = UserAiCredentialStore.redactSecrets(t.message)
                runCatching { android.util.Log.w("FullEpisodeTranscriber", "Erro ao ler áudio remoto (parte $idx): $safe") }
                return
            }

            if (streamedFull200 || !shouldContinueRange) break
        }
    }

    private fun estimateBytesPerSec(totalBytes: Long, estDurationSec: Long): Double {
        return if (totalBytes > 0L && estDurationSec > 30L) {
            (totalBytes.toDouble() / estDurationSec.toDouble()).coerceAtLeast(6_000.0)
        } else {
            16_000.0
        }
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

    private fun readUpTo(input: InputStream, maxBytes: Int): ByteArray {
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
