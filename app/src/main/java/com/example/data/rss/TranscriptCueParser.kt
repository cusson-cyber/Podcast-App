package com.example.data.rss

import com.example.data.database.AiLoadStatus
import com.example.data.database.EpisodeAiCacheContract
import com.example.data.database.EpisodeTranscript
import com.example.data.database.TranscriptCue
import com.example.data.database.TranscriptSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Pure JVM parser that normalizes VTT, SRT, Podcasting 2.0 JSON, HTML, plain TXT,
 * and bracket/timestamped text into structured [EpisodeTranscript] cues.
 */
object TranscriptCueParser {
    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }
    private val arrowRegex = Regex(
        """((?:\d{1,2}:)?\d{1,2}:\d{2}[.,]\d{1,3})\s*-->\s*((?:\d{1,2}:)?\d{1,2}:\d{2}[.,]\d{1,3})"""
    )
    private val voiceTagRegex = Regex("""<v(?:\.[^>\s]+)?\s+([^>]+)>""")
    private val bracketLineRegex = Regex("""^\[((?:\d{1,2}:)?\d{1,2}:\d{2})]\s*(?:\(([^)]+)\):\s*)?(.*)$""")
    private val plainTimestampLineRegex = Regex("""^(?:\[)?((?:\d{1,2}:)?\d{1,2}:\d{2})(?:\])?\s*(?:[-–—|]\s*)?(.*)$""")
    private val inlineSpeakerRegex = Regex("""^\(([^)]{1,40})\):\s*(.+)$""")

    fun parseToTranscript(
        episodeId: String,
        rawText: String,
        sourceUrl: String = "",
        contentType: String = "",
        source: TranscriptSource = TranscriptSource.AUTHOR_RSS,
        status: AiLoadStatus = AiLoadStatus.READY,
        fallbackLanguage: String = "pt",
        episodeDurationMs: Long = 0L
    ): EpisodeTranscript? {
        val trimmed = rawText.trim().trim('\uFEFF')
        if (trimmed.isBlank()) return null

        val lowerUrl = sourceUrl.lowercase()
        val lowerType = contentType.lowercase()
        val defaultLang = EpisodeAiCacheContract.normalizeIsoLanguage(fallbackLanguage)

        val parsed = when {
            lowerType.contains("json") || lowerUrl.endsWith(".json") || trimmed.startsWith("{") -> {
                parsePodcasting20Json(episodeId, trimmed, source, defaultLang)
            }
            lowerType.contains("vtt") || lowerUrl.endsWith(".vtt") ||
                trimmed.startsWith("WEBVTT", ignoreCase = true) ||
                arrowRegex.containsMatchIn(trimmed) -> {
                parseSrtOrVtt(episodeId, trimmed, source, defaultLang)
            }
            lowerType.contains("html") ||
                trimmed.startsWith("<html", ignoreCase = true) ||
                trimmed.startsWith("<!DOCTYPE", ignoreCase = true) -> {
                val stripped = stripHtml(trimmed)
                if (stripped.length <= 40) null
                else buildApproximateTranscript(episodeId, stripped, source, defaultLang, episodeDurationMs)
            }
            hasBracketTimestamps(trimmed) -> {
                parseLegacyBracketText(episodeId, trimmed, source, defaultLang)
            }
            hasMultipleTimestampedLines(trimmed) -> {
                parseLegacyBracketText(episodeId, trimmed, source, defaultLang)
            }
            else -> {
                val stripped = stripHtml(trimmed)
                if (stripped.isBlank()) null
                else buildApproximateTranscript(episodeId, stripped, source, defaultLang, episodeDurationMs)
            }
        }
        return parsed?.copy(status = status)
    }

    private fun hasBracketTimestamps(text: String): Boolean {
        val firstLines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(8)
        return firstLines.any { bracketLineRegex.matches(it) }
    }

    private fun hasMultipleTimestampedLines(text: String): Boolean {
        val matches = text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(20)
            .count { plainTimestampLineRegex.matches(it) }
        return matches >= 2
    }

    fun parseLegacyBracketText(
        episodeId: String,
        rawText: String,
        source: TranscriptSource = TranscriptSource.CACHED,
        fallbackLanguage: String = "pt"
    ): EpisodeTranscript? {
        val rawCues = mutableListOf<TranscriptCue>()
        for (rawLine in rawText.replace("\r\n", "\n").replace("\r", "\n").lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val match = bracketLineRegex.matchEntire(line)
            val plainMatch = if (match == null) plainTimestampLineRegex.matchEntire(line) else null
            if (match != null || plainMatch != null) {
                val tsToken = match?.groupValues?.get(1) ?: plainMatch!!.groupValues[1]
                val startMs = ChapterHelper.parseTimestampToMs(tsToken) ?: continue
                var speaker = match?.groupValues?.get(2)?.trim()?.takeIf { it.isNotBlank() }
                var body = (match?.groupValues?.get(3) ?: plainMatch!!.groupValues[2]).trim()
                if (speaker == null) {
                    inlineSpeakerRegex.matchEntire(body)?.let { spMatch ->
                        speaker = spMatch.groupValues[1].trim().takeIf { it.isNotBlank() }
                        body = spMatch.groupValues[2].trim()
                    }
                }
                if (body.isNotBlank()) {
                    rawCues += TranscriptCue(
                        index = rawCues.size,
                        startMs = startMs,
                        endMs = startMs,
                        speaker = speaker,
                        text = body
                    )
                }
            } else if (rawCues.isNotEmpty()) {
                val prev = rawCues.removeAt(rawCues.lastIndex)
                rawCues += prev.copy(text = "${prev.text} $line".trim())
            }
        }
        val normalized = normalizeCues(rawCues)
        if (normalized.isEmpty()) return null
        return EpisodeTranscript(
            episodeId = episodeId,
            source = source,
            status = AiLoadStatus.READY,
            language = EpisodeAiCacheContract.normalizeIsoLanguage(fallbackLanguage),
            hasExactTimestamps = true,
            segments = normalized
        )
    }

    fun parseSrtOrVtt(
        episodeId: String,
        raw: String,
        source: TranscriptSource = TranscriptSource.AUTHOR_RSS,
        fallbackLanguage: String = "pt"
    ): EpisodeTranscript? {
        val lines = raw.replace("\r\n", "\n").replace("\r", "\n").lines()
        var detectedLanguage = fallbackLanguage
        val cues = mutableListOf<TranscriptCue>()

        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            when {
                line.startsWith("Language:", ignoreCase = true) -> {
                    detectedLanguage = line.substringAfter(':').trim().ifBlank { detectedLanguage }
                    i++
                }
                line.equals("WEBVTT", ignoreCase = true) ||
                    line.startsWith("Kind:", ignoreCase = true) ||
                    line.startsWith("STYLE", ignoreCase = true) ||
                    line.startsWith("NOTE", ignoreCase = true) -> {
                    while (i < lines.size && lines[i].isNotBlank()) {
                        val headerLine = lines[i].trim()
                        if (headerLine.startsWith("Language:", ignoreCase = true)) {
                            detectedLanguage = headerLine.substringAfter(':').trim().ifBlank { detectedLanguage }
                        }
                        i++
                    }
                    i++
                }
                line.isEmpty() -> i++
                else -> break
            }
        }

        var currentStartMs: Long? = null
        var currentEndMs: Long? = null
        var currentSpeaker: String? = null
        val buffer = mutableListOf<String>()

        fun flushCue() {
            val start = currentStartMs
            if (start != null && buffer.isNotEmpty()) {
                val joined = buffer.joinToString(" ").replace(Regex("\\s+"), " ").trim()
                val text = stripHtml(joined)
                if (text.isNotBlank()) {
                    val end = currentEndMs?.takeIf { it > start } ?: start
                    cues += TranscriptCue(
                        index = cues.size,
                        startMs = start,
                        endMs = end,
                        speaker = currentSpeaker?.takeIf { it.isNotBlank() },
                        text = text
                    )
                }
            }
            buffer.clear()
            currentStartMs = null
            currentEndMs = null
            currentSpeaker = null
        }

        while (i < lines.size) {
            val line = lines[i].trim()
            val arrowMatch = arrowRegex.find(line)
            when {
                line.isEmpty() -> flushCue()
                line.all { it.isDigit() } && i + 1 < lines.size && arrowRegex.containsMatchIn(lines[i + 1]) -> {
                    // Numeric SRT cue index
                }
                arrowMatch != null -> {
                    flushCue()
                    currentStartMs = ChapterHelper.parseTimestampToMs(arrowMatch.groupValues[1])
                    currentEndMs = ChapterHelper.parseTimestampToMs(arrowMatch.groupValues[2])
                }
                currentStartMs != null -> {
                    val voiceMatch = voiceTagRegex.find(line)
                    if (voiceMatch != null && currentSpeaker == null) {
                        currentSpeaker = voiceMatch.groupValues[1].trim()
                    }
                    val cleaned = line.replace(voiceTagRegex, "").replace("</v>", "").trim()
                    if (cleaned.isNotBlank()) buffer += cleaned
                }
            }
            i++
        }
        flushCue()

        val normalized = normalizeCues(cues)
        if (normalized.isEmpty()) return null
        return EpisodeTranscript(
            episodeId = episodeId,
            source = source,
            language = EpisodeAiCacheContract.normalizeIsoLanguage(detectedLanguage),
            hasExactTimestamps = true,
            segments = normalized
        )
    }

    fun parsePodcasting20Json(
        episodeId: String,
        rawJson: String,
        source: TranscriptSource = TranscriptSource.AUTHOR_RSS,
        fallbackLanguage: String = "pt"
    ): EpisodeTranscript? {
        return runCatching {
            val root = jsonParser.parseToJsonElement(rawJson).jsonObject
            val lang = root["language"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: fallbackLanguage
            val segments = root["segments"]?.jsonArray ?: return null
            val cues = segments.mapNotNull { element ->
                val seg = element.jsonObject
                val body = stripHtml(seg["body"]?.jsonPrimitive?.content.orEmpty()).trim()
                if (body.isBlank()) return@mapNotNull null
                val startSec = seg["startTime"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                val startMs = (startSec * 1000.0).toLong().coerceAtLeast(0L)
                val endSec = seg["endTime"]?.jsonPrimitive?.doubleOrNull
                val endMs = if (endSec != null && endSec > startSec) (endSec * 1000.0).toLong() else startMs
                val speaker = seg["speaker"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotBlank() }
                TranscriptCue(
                    index = 0,
                    startMs = startMs,
                    endMs = endMs,
                    speaker = speaker,
                    text = body
                )
            }
            val normalized = normalizeCues(cues)
            if (normalized.isEmpty()) return null
            EpisodeTranscript(
                episodeId = episodeId,
                source = source,
                language = EpisodeAiCacheContract.normalizeIsoLanguage(lang),
                hasExactTimestamps = true,
                segments = normalized
            )
        }.getOrNull()
    }

    /**
     * Converts untimed plain text into evenly/proportionally timed segments and marks
     * [EpisodeTranscript.hasExactTimestamps] = false so UI keeps strict auto-scroll paused.
     */
    fun buildApproximateTranscript(
        episodeId: String,
        plainText: String,
        source: TranscriptSource,
        language: String,
        episodeDurationMs: Long
    ): EpisodeTranscript? {
        val rawBlocks = plainText.replace("\r\n", "\n")
            .split(Regex("""\n{2,}"""))
            .flatMap { block ->
                val clean = block.replace(Regex("\\s+"), " ").trim()
                if (clean.length <= 240) listOf(clean)
                else clean.split(Regex("""(?<=[.!?])\s+"""))
            }
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (rawBlocks.isEmpty()) return null

        val wordCounts = rawBlocks.map { block -> block.split(Regex("\\s+")).size.coerceAtLeast(1) }
        val totalWords = wordCounts.sum().coerceAtLeast(1)
        val estimatedTotalMs = if (episodeDurationMs > 10_000L) {
            episodeDurationMs
        } else {
            // ~150 words per minute speaking rate fallback
            (totalWords.toLong() * 400L).coerceAtLeast(rawBlocks.size * 4_000L)
        }

        var cursorMs = 0L
        val cues = rawBlocks.mapIndexed { idx, text ->
            val sliceMs = ((wordCounts[idx].toDouble() / totalWords.toDouble()) * estimatedTotalMs)
                .toLong()
                .coerceAtLeast(1_500L)
            val start = cursorMs
            val end = if (idx == rawBlocks.lastIndex) maxOf(start + sliceMs, estimatedTotalMs) else start + sliceMs
            cursorMs = end
            TranscriptCue(index = idx, startMs = start, endMs = end, speaker = null, text = text)
        }

        return EpisodeTranscript(
            episodeId = episodeId,
            source = source,
            language = EpisodeAiCacheContract.normalizeIsoLanguage(language),
            hasExactTimestamps = false,
            segments = cues
        )
    }

    internal fun normalizeCues(cues: List<TranscriptCue>): List<TranscriptCue> {
        if (cues.isEmpty()) return emptyList()
        val sorted = cues
            .filter { it.text.isNotBlank() && it.startMs >= 0L }
            .sortedBy { it.startMs }
        return sorted.mapIndexed { idx, cue ->
            val nextStart = sorted.getOrNull(idx + 1)?.startMs ?: cue.startMs
            val effectiveEnd = when {
                cue.endMs > cue.startMs -> cue.endMs
                nextStart > cue.startMs -> nextStart
                else -> cue.startMs + 3_000L
            }
            cue.copy(index = idx, endMs = effectiveEnd)
        }
    }

    internal fun stripHtml(text: String): String {
        return text
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n\n")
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
}
