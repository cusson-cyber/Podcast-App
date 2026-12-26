package com.example.data.rss

import com.example.data.database.ChapterSource
import com.example.data.database.EpisodeChapter

/**
 * Extracts zero-cost chapter markers directly from podcast show notes (description HTML/plain text).
 */
object ShowNotesChapterExtractor {
    private val leadingTimestampRegex = Regex(
        """^\s*(?:[-*•]\s*)?[\[(]?((?:\d{1,2}:)?\d{1,2}:\d{2})[\])]?\s*(?:[-–—:|.]\s*|\s+)(.+?)\s*$"""
    )
    private val trailingTimestampRegex = Regex(
        """^\s*(?:[-*•]\s*)?(.+?)\s*[\[(]((?:\d{1,2}:)?\d{1,2}:\d{2})[\])]\s*$"""
    )
    private val dashTrailingTimestampRegex = Regex(
        """^\s*(?:[-*•]\s*)?(.+?)\s+[-–—]\s+((?:\d{1,2}:)?\d{1,2}:\d{2})\s*$"""
    )
    private val ignoreLabelKeywords = listOf(
        "duração", "duracao", "duration", "durée", "duree", "total", "length"
    )

    fun extractChapters(
        description: String,
        episodeDurationMs: Long = 0L,
        minChapters: Int = 2
    ): List<EpisodeChapter> {
        if (description.isBlank()) return emptyList()
        val plainLines = normalizeHtmlToLines(description)
        val candidates = mutableListOf<EpisodeChapter>()

        for (line in plainLines) {
            if (line.length > 220 || line.contains("http://") || line.contains("https://")) continue
            val parsed = parseLine(line) ?: continue
            val (rawTime, rawTitle) = parsed
            val startMs = ChapterHelper.parseTimestampToMs(rawTime) ?: continue
            if (episodeDurationMs > 30_000L && startMs >= episodeDurationMs) continue

            val cleanTitle = rawTitle
                .replace(Regex("""^[-–—:|.]+\s*"""), "")
                .replace(Regex("""\s+[-–—:|.]+$"""), "")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .take(96)
            if (cleanTitle.length < 2) continue
            val lower = cleanTitle.lowercase()
            if (ignoreLabelKeywords.any { lower == it || lower.startsWith("$it:") }) continue

            candidates += EpisodeChapter(
                id = "sn_${startMs}_${cleanTitle.hashCode().toUInt()}",
                title = cleanTitle,
                startTimeMs = startMs,
                endTimeMs = 0L,
                shortSummary = "",
                source = ChapterSource.SHOW_NOTES_REGEX.name
            )
        }

        val normalized = ChapterHelper.normalizeChapters(candidates)
        if (normalized.size < minChapters) return emptyList()
        return if (episodeDurationMs > 30_000L) {
            normalized.mapIndexed { idx, ch ->
                if (idx == normalized.lastIndex && ch.endTimeMs <= ch.startTimeMs) {
                    ch.copy(endTimeMs = episodeDurationMs)
                } else ch
            }
        } else {
            normalized
        }
    }

    private fun parseLine(line: String): Pair<String, String>? {
        leadingTimestampRegex.matchEntire(line)?.let { m ->
            return m.groupValues[1] to m.groupValues[2]
        }
        trailingTimestampRegex.matchEntire(line)?.let { m ->
            return m.groupValues[2] to m.groupValues[1]
        }
        dashTrailingTimestampRegex.matchEntire(line)?.let { m ->
            return m.groupValues[2] to m.groupValues[1]
        }
        return null
    }

    private fun normalizeHtmlToLines(raw: String): List<String> {
        return raw
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</(?:p|div|li|h[1-6])>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""<[^>]*>"""), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&ndash;", "–")
            .replace("&mdash;", "—")
            .replace("&#39;", "'")
            .replace("&quot;", "\"")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }
}
