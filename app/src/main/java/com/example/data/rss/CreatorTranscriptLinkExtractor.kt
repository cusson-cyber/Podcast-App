package com.example.data.rss

import java.util.Locale

/**
 * Extracts creator-provided transcript links from RSS `<podcast:transcript>` tags
 * as well as HTML anchors (`<a href="...">`) and plain URLs embedded inside show notes
 * (`content:encoded` or `<description>`), before falling back to paid/BYOK AI transcription.
 */
object CreatorTranscriptLinkExtractor {
    private val anchorRegex = Regex(
        """<a\b[^>]*\bhref\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val bareUrlRegex = Regex(
        """https?://[^\s"'<>()]+""",
        RegexOption.IGNORE_CASE
    )
    private val transcriptHints = listOf(
        "transcript", "transcri", "subtitles", "captions", "webvtt", "srt"
    )
    private val mediaOrNonTranscriptExtensions = listOf(
        ".mp3", ".m4a", ".aac", ".ogg", ".opus", ".wav", ".mp4", ".mov",
        ".jpg", ".jpeg", ".png", ".webp", ".gif", ".svg", ".pdf", ".rss", ".xml"
    )

    data class CandidateUrl(
        val url: String,
        val priority: Int
    )

    fun extractBestUrlFromShowNotes(rawNotes: String?): String =
        extractFromShowNotes(rawNotes).firstOrNull()?.url.orEmpty()

    fun extractCandidateUrls(
        primaryTranscriptUrl: String?,
        rawNotes: String?
    ): List<String> {
        val ordered = LinkedHashMap<String, Int>()
        val cleanPrimary = UrlSanitizer.sanitizeUrl(primaryTranscriptUrl)
        if (cleanPrimary.isNotBlank()) {
            ordered[cleanPrimary] = 100 + scoreTranscriptExtension(cleanPrimary)
        }
        for (candidate in extractFromShowNotes(rawNotes)) {
            val prev = ordered[candidate.url]
            if (prev == null || candidate.priority > prev) {
                ordered[candidate.url] = candidate.priority
            }
        }
        return ordered.entries
            .sortedByDescending { it.value }
            .map { it.key }
    }

    internal fun extractFromShowNotes(rawNotes: String?): List<CandidateUrl> {
        if (rawNotes.isNullOrBlank()) return emptyList()
        val found = LinkedHashMap<String, Int>()

        anchorRegex.findAll(rawNotes).forEach { match ->
            val rawHref = match.groupValues[1].trim()
            val label = match.groupValues[2]
                .replace(Regex("<[^>]*>"), " ")
                .trim()
            val cleanUrl = UrlSanitizer.sanitizeUrl(rawHref)
            if (cleanUrl.isNotBlank()) {
                val score = scoreCandidate(cleanUrl, label)
                if (score > 0) {
                    val prev = found[cleanUrl]
                    if (prev == null || score > prev) found[cleanUrl] = score
                }
            }
        }

        bareUrlRegex.findAll(rawNotes).forEach { match ->
            val trimmedRaw = match.value.trimEnd('.', ',', ';', ')', ']')
            val cleanUrl = UrlSanitizer.sanitizeUrl(trimmedRaw)
            if (cleanUrl.isNotBlank()) {
                val score = scoreCandidate(cleanUrl, "")
                if (score > 0) {
                    val prev = found[cleanUrl]
                    if (prev == null || score > prev) found[cleanUrl] = score
                }
            }
        }

        return found.entries
            .sortedByDescending { it.value }
            .map { CandidateUrl(it.key, it.value) }
    }

    private fun scoreCandidate(url: String, anchorText: String): Int {
        val lowerPath = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        if (mediaOrNonTranscriptExtensions.any { lowerPath.endsWith(it) }) return 0

        val extScore = scoreTranscriptExtension(lowerPath)
        if (extScore > 0) return 50 + extScore

        val lowerFull = url.lowercase(Locale.ROOT)
        val lowerLabel = anchorText.lowercase(Locale.ROOT)
        val hasHintInUrl = transcriptHints.any { lowerFull.contains(it) }
        val hasHintInLabel = transcriptHints.any { lowerLabel.contains(it) }
        return when {
            hasHintInUrl && hasHintInLabel -> 40
            hasHintInLabel -> 30
            hasHintInUrl -> 20
            else -> 0
        }
    }

    private fun scoreTranscriptExtension(lowerPathOrUrl: String): Int {
        val path = lowerPathOrUrl.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        return when {
            path.endsWith(".vtt") -> 4
            path.endsWith(".srt") -> 3
            path.endsWith(".json") -> 2
            path.endsWith(".txt") -> 1
            else -> 0
        }
    }
}
