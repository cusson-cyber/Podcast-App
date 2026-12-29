package com.example.data.rss

import com.example.data.database.EpisodeChapter
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

object UrlSanitizer {
    fun sanitizeUrl(url: String?): String {
        if (url.isNullOrBlank()) return ""
        var clean = url.trim()
            .replace("\r", "")
            .replace("\n", "")
            .replace("\t", "")
            .replace(" ", "%20")
            .replace("\uFEFF", "")
            .replace("\u200B", "")

        if (clean.startsWith("http://", ignoreCase = true)) {
            clean = "https://" + clean.substring(7)
        }
        return if (clean.startsWith("https://", ignoreCase = true)) clean else ""
    }

    fun normalizeFeedUrlKey(url: String?): String {
        if (url.isNullOrBlank()) return ""
        var normalized = url.trim().lowercase()
        if (normalized.startsWith("http://")) {
            normalized = "https://" + normalized.removePrefix("http://")
        }
        return normalized.trimEnd('/')
    }
}

internal object RssParsingHelpers {
    private val pubDatePatterns = listOf(
        "EEE, dd MMM yyyy HH:mm:ss Z",
        "EEE, dd MMM yyyy HH:mm:ss z",
        "EEE, d MMM yyyy HH:mm:ss Z",
        "EEE, d MMM yyyy HH:mm:ss z",
        "dd MMM yyyy HH:mm:ss Z",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd HH:mm:ss"
    )

    fun parsePubDateMs(raw: String): Long {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return 0L
        for (pattern in pubDatePatterns) {
            val parsed = try {
                SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = true
                    if (pattern.endsWith("'Z'")) timeZone = TimeZone.getTimeZone("UTC")
                }.parse(trimmed)?.time
            } catch (_: Exception) {
                null
            }
            if (parsed != null && parsed > 0L) return parsed
        }
        return 0L
    }

    fun durationToMs(raw: String): Long {
        val seconds = durationToSeconds(raw) ?: return 0L
        return seconds * 1000L
    }

    fun durationToSeconds(raw: String): Int? {
        val parts = raw.split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            2 -> parts[0] * 60 + parts[1]
            1 -> parts[0]
            else -> null
        }
    }

    fun transcriptPriority(typeAttr: String, url: String = ""): Int {
        val t = typeAttr.trim().lowercase()
        val u = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            t.contains("vtt") || u.endsWith(".vtt") -> 4
            t.contains("srt") || t.contains("subrip") || u.endsWith(".srt") -> 3
            t.contains("json") || u.endsWith(".json") -> 2
            t.contains("plain") || t.contains("html") || u.endsWith(".txt") || u.endsWith(".html") -> 1
            else -> 0
        }
    }

    fun shouldReplaceTranscript(
        candidatePriority: Int,
        candidateLang: String,
        currentPriority: Int,
        currentLang: String,
        feedLang: String
    ): Boolean {
        if (candidatePriority > currentPriority) return true
        if (candidatePriority < currentPriority) return false
        val target = feedLang.trim().lowercase().take(2).ifBlank { "pt" }
        fun langScore(raw: String): Int {
            val l = raw.trim().lowercase().take(2)
            return when {
                l.isNotBlank() && l == target -> 2
                l == "pt" -> 1
                else -> 0
            }
        }
        return langScore(candidateLang) > langScore(currentLang)
    }

    fun buildParsedEpisode(
        feedUrl: String,
        feedTitle: String,
        feedImage: String,
        feedCategory: String,
        feedLanguage: String,
        title: String,
        description: String,
        author: String,
        imageUrl: String,
        durationText: String,
        pubDate: String,
        finalAudioUrl: String,
        transcriptUrl: String,
        chaptersUrl: String,
        inlineChapters: List<EpisodeChapter>
    ): PodcastEpisode {
        val resolvedTranscriptUrl = transcriptUrl.ifBlank {
            CreatorTranscriptLinkExtractor.extractBestUrlFromShowNotes(description)
        }
        val cleanDesc = description.replace(Regex("<[^>]*>"), "").take(300)
        val finalAuthor = if (author.isNotBlank()) author else if (feedTitle.isNotBlank()) feedTitle else "Autor Desconhecido"
        val finalImage = if (imageUrl.isNotBlank()) imageUrl else if (feedImage.isNotBlank()) feedImage else ""
        val durationMs = durationToMs(durationText)

        return PodcastEpisode(
            id = "rss_" + UUID.nameUUIDFromBytes(finalAudioUrl.toByteArray()).toString(),
            title = title.ifEmpty { "Sem Título" },
            description = cleanDesc.ifEmpty { "Sem descrição disponível." },
            creatorName = finalAuthor,
            creatorAvatar = finalImage,
            topic = feedCategory,
            audioUrl = finalAudioUrl,
            cutStartMs = 0L,
            cutEndMs = 600000L,
            fullDuration = if (durationText.isNotEmpty()) durationText else "15:00",
            fullDurationMs = if (durationMs > 0) durationMs else 900000L,
            cutDuration = "10:00",
            youtubeUrl = "",
            likesCount = (100..1000).random(),
            sharesCount = (50..300).random(),
            tipsCount = (10..100).random(),
            summaryText = null,
            feedUrl = feedUrl,
            language = feedLanguage,
            pubDateMs = parsePubDateMs(pubDate),
            transcriptUrl = resolvedTranscriptUrl,
            chaptersUrl = chaptersUrl,
            chaptersJson = ChapterHelper.encodeChapters(inlineChapters)
        )
    }

    fun buildParsedChannelResult(
        feedUrl: String,
        feedTitle: String,
        feedDescription: String,
        feedImage: String,
        feedCategory: String,
        feedLanguage: String,
        episodes: List<PodcastEpisode>
    ): RssParseResult {
        val lastEpDate = episodes.maxOfOrNull { it.pubDateMs } ?: 0L
        val avgDurationSec = episodes.mapNotNull { durationToSeconds(it.fullDuration) }.let { list ->
            if (list.isEmpty()) 1200 else list.average().toInt()
        }
        val mappedDuration = when {
            avgDurationSec < 600 -> "< 10 min"
            avgDurationSec < 1800 -> "10–30 min"
            else -> "> 30 min"
        }

        val channel = PodcastChannel(
            feedUrl = feedUrl,
            channelId = feedUrl,
            title = if (feedTitle.isNotBlank()) feedTitle else "Podcast RSS",
            description = if (feedDescription.isNotBlank()) feedDescription else "Canal de Podcast",
            imageUrl = "",
            rssImageUrl = feedImage,
            category = feedCategory,
            isSubscribed = false,
            language = feedLanguage,
            duration = mappedDuration,
            lastEpisodePubDateMs = lastEpDate,
            lastUpdatedTimestamp = System.currentTimeMillis()
        )
        return RssParseResult(channel = channel, episodes = episodes)
    }

    fun createEmptyResult(feedUrl: String): RssParseResult {
        return RssParseResult(
            channel = PodcastChannel(
                feedUrl = feedUrl,
                channelId = feedUrl,
                title = "Erro no Feed",
                description = "Não foi possível processar o conteúdo deste feed.",
                imageUrl = "",
                rssImageUrl = "",
                category = "Erro",
                isSubscribed = false,
                language = "Desconhecido"
            ),
            episodes = emptyList()
        )
    }
}
