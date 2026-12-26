package com.example.data.database

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.Locale

@Serializable
enum class TranscriptSource {
    AUTHOR_RSS,
    AI_STREAMING,
    AI_GENERATED,
    CACHED
}

@Serializable
enum class ChapterSource {
    FEED,
    SHOW_NOTES_REGEX,
    AI_GENERATED
}

@Serializable
enum class AiLoadStatus {
    IDLE,
    LOADING,
    PARTIAL,
    READY,
    NO_KEY,
    FAILED
}

@Immutable
@Serializable
data class TranscriptCue(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val speaker: String? = null,
    val text: String
) {
    val timestampLabel: String
        get() {
            val totalSeconds = (startMs / 1000L).coerceAtLeast(0L)
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0L) {
                String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
            }
        }
}

@Immutable
@Serializable
data class EpisodeTranscript(
    val episodeId: String,
    val source: TranscriptSource = TranscriptSource.AUTHOR_RSS,
    val status: AiLoadStatus = AiLoadStatus.READY,
    val language: String = "pt",
    val hasExactTimestamps: Boolean = true,
    val segments: List<TranscriptCue> = emptyList()
) {
    val cues: List<TranscriptCue>
        get() = segments

    val isPartialStreaming: Boolean
        get() = status == AiLoadStatus.PARTIAL || source == TranscriptSource.AI_STREAMING

    /**
     * Binary search lookup for the active cue at [positionMs] — O(log n) for long (> 60 min) episodes.
     */
    fun findActiveCueIndex(positionMs: Long): Int {
        if (segments.isEmpty() || positionMs < 0L) return -1
        var low = 0
        var high = segments.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (segments[mid].startMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    fun toDisplayText(): String {
        if (segments.isEmpty()) return ""
        return segments.joinToString("\n\n") { cue ->
            val speakerPrefix = cue.speaker?.takeIf { it.isNotBlank() }?.let { "($it): " }.orEmpty()
            if (hasExactTimestamps || cue.startMs > 0L) {
                "[${cue.timestampLabel}] $speakerPrefix${cue.text}"
            } else {
                "$speakerPrefix${cue.text}"
            }
        }
    }

    fun toCompactTextForAi(maxChars: Int = 6500): String {
        if (segments.isEmpty()) return ""
        val sb = StringBuilder()
        for (cue in segments) {
            val speakerPrefix = cue.speaker?.takeIf { it.isNotBlank() }?.let { "($it): " }.orEmpty()
            val line = "[${cue.timestampLabel}] $speakerPrefix${cue.text}\n"
            if (sb.length + line.length > maxChars) break
            sb.append(line)
        }
        return sb.toString().trim()
    }
}

@Immutable
@Serializable
data class ChapterRef(
    val chapterId: String,
    val title: String,
    val startMs: Long
)

@Immutable
@Serializable
data class EpisodeSmartSummary(
    val executiveSummary: String = "",
    val keyTakeaways: List<String> = emptyList(),
    val chapterRefs: List<ChapterRef> = emptyList(),
    val source: String = "LOCAL",
    val language: String = "pt",
    val updatedAtMs: Long = 0L
) {
    fun isMeaningful(): Boolean = executiveSummary.isNotBlank() || keyTakeaways.isNotEmpty()

    fun toClipboardText(): String = buildString {
        if (executiveSummary.isNotBlank()) {
            append(executiveSummary.trim())
        }
        if (keyTakeaways.isNotEmpty()) {
            if (isNotEmpty()) append("\n\n")
            keyTakeaways.forEach { append("• ").append(it.trim()).append('\n') }
        }
        if (chapterRefs.isNotEmpty()) {
            if (isNotEmpty()) append('\n')
            chapterRefs.forEach { ref ->
                val sec = (ref.startMs / 1000L).coerceAtLeast(0L)
                val ts = if (sec >= 3600L) {
                    String.format(Locale.US, "%d:%02d:%02d", sec / 3600L, (sec % 3600L) / 60L, sec % 60L)
                } else {
                    String.format(Locale.US, "%02d:%02d", sec / 60L, sec % 60L)
                }
                append("[$ts] ").append(ref.title).append('\n')
            }
        }
    }.trim()
}

@Immutable
data class EpisodeAiUiState(
    val status: AiLoadStatus = AiLoadStatus.IDLE,
    val errorMessage: String? = null
)

object EpisodeAiCacheContract {
    const val RSS_TTL_MS: Long = 14L * 24L * 60L * 60L * 1000L
    const val AI_TTL_MS: Long = 30L * 24L * 60L * 60L * 1000L

    private val jsonCodec = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    fun computeAudioFingerprint(audioUrl: String): String {
        val clean = audioUrl.trim().substringBefore('?').lowercase(Locale.ROOT)
        if (clean.isBlank()) return ""
        return sha256Prefix(clean, length = 16)
    }

    fun computeFeedHash(
        feedUrl: String,
        transcriptUrl: String,
        chaptersUrl: String,
        description: String
    ): String {
        val payload = listOf(
            feedUrl.trim().lowercase(Locale.ROOT),
            transcriptUrl.trim(),
            chaptersUrl.trim(),
            description.trim().take(2000)
        ).joinToString("|")
        return sha256Prefix(payload, length = 16)
    }

    fun resolveTtlMs(source: TranscriptSource): Long = when (source) {
        TranscriptSource.AUTHOR_RSS -> RSS_TTL_MS
        TranscriptSource.AI_STREAMING, TranscriptSource.AI_GENERATED, TranscriptSource.CACHED -> AI_TTL_MS
    }

    fun isExpired(
        updatedAtMs: Long,
        expiresAtMs: Long,
        source: TranscriptSource,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (expiresAtMs > 0L) return nowMs >= expiresAtMs
        if (updatedAtMs <= 0L) return true
        return (nowMs - updatedAtMs) >= resolveTtlMs(source)
    }

    fun isCacheValid(
        entity: EpisodeAiCacheEntity,
        expectedAudioFingerprint: String,
        expectedFeedHash: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val hasPayload = entity.transcriptJson.isNotBlank() ||
            entity.transcriptText.isNotBlank() ||
            entity.summaryJson.isNotBlank()
        if (!hasPayload) return false
        if (entity.status == AiLoadStatus.FAILED.name ||
            entity.status == AiLoadStatus.NO_KEY.name ||
            entity.status == AiLoadStatus.PARTIAL.name ||
            entity.status == AiLoadStatus.LOADING.name
        ) return false

        val audioMatches = entity.audioUrlFingerprint.isBlank() ||
            expectedAudioFingerprint.isBlank() ||
            entity.audioUrlFingerprint == expectedAudioFingerprint
        val hashMatches = entity.feedHash.isBlank() ||
            expectedFeedHash.isBlank() ||
            entity.feedHash == expectedFeedHash
        if (!audioMatches || !hashMatches) return false

        val source = parseTranscriptSource(entity.transcriptSource)
        return !isExpired(entity.updatedAtMs, entity.expiresAtMs, source, nowMs)
    }

    fun parseTranscriptSource(raw: String?): TranscriptSource {
        val normalized = raw?.trim().orEmpty()
        if (normalized == "ASR_GENERATED") return TranscriptSource.AI_GENERATED
        return runCatching { TranscriptSource.valueOf(normalized) }
            .getOrDefault(TranscriptSource.CACHED)
    }

    fun normalizeIsoLanguage(raw: String?): String {
        val clean = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when {
            clean.isBlank() -> "pt"
            clean.startsWith("pt") || clean.contains("portug") -> "pt"
            clean.startsWith("en") || clean.contains("ingl") || clean.contains("engl") -> "en"
            clean.startsWith("fr") || clean.contains("fran") || clean.contains("fren") -> "fr"
            clean.startsWith("es") || clean.contains("espan") || clean.contains("span") -> "es"
            clean.length >= 2 && clean.take(2).all { it in 'a'..'z' } -> clean.take(2)
            else -> "pt"
        }
    }

    fun encodeTranscript(transcript: EpisodeTranscript): String =
        runCatching { jsonCodec.encodeToString(transcript) }.getOrDefault("")

    fun decodeTranscript(rawJson: String): EpisodeTranscript? {
        if (rawJson.isBlank()) return null
        return runCatching { jsonCodec.decodeFromString<EpisodeTranscript>(rawJson) }.getOrNull()
    }

    fun encodeSummary(summary: EpisodeSmartSummary): String =
        runCatching { jsonCodec.encodeToString(summary) }.getOrDefault("")

    fun decodeSummary(rawJson: String): EpisodeSmartSummary? {
        if (rawJson.isBlank()) return null
        return runCatching { jsonCodec.decodeFromString<EpisodeSmartSummary>(rawJson) }.getOrNull()
    }

    fun parseStatus(raw: String?): AiLoadStatus =
        runCatching { AiLoadStatus.valueOf(raw?.trim().orEmpty()) }.getOrDefault(AiLoadStatus.IDLE)

    fun parseChapterSource(raw: String?): ChapterSource =
        runCatching { ChapterSource.valueOf(raw?.trim().orEmpty()) }.getOrDefault(ChapterSource.FEED)

    private fun sha256Prefix(input: String, length: Int): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val hex = CharArray(length)
        val hexChars = "0123456789abcdef"
        var i = 0
        var out = 0
        while (i < digest.size && out < length) {
            val v = digest[i].toInt() and 0xFF
            hex[out++] = hexChars[v ushr 4]
            if (out < length) hex[out++] = hexChars[v and 0x0F]
            i++
        }
        return String(hex, 0, out)
    }
}
