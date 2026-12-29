package com.example.data.rss

import android.util.Log
import com.example.data.database.EpisodeChapter
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.util.UUID

data class RssParseResult(
    val channel: PodcastChannel,
    val episodes: List<PodcastEpisode>
)

class RssParser {

    private fun logW(msg: String) {
        try {
            Log.w("LydraCast_RSS", msg)
        } catch (_: Throwable) {
            // Plain JVM unit test environment
        }
    }

    private fun logE(msg: String, tr: Throwable? = null) {
        try {
            Log.e("LydraCast_RSS", msg, tr)
        } catch (_: Throwable) {
            // Plain JVM unit test environment
        }
    }

    fun parse(xml: String, feedUrl: String): List<PodcastEpisode> {
        return parseResult(xml, feedUrl).episodes
    }

    fun parseResult(xml: String, feedUrl: String): RssParseResult {
        val episodes = mutableListOf<PodcastEpisode>()

        var feedTitle = ""
        var feedDescription = ""
        var feedImage = ""
        var feedCategory = "Podcast"
        var feedLanguage = "Português"

        val cleanXml = xml.trim().trim('\uFEFF').replace("\u200B", "")

        if (cleanXml.isBlank() || cleanXml == "[]") {
            logW("Conteúdo do feed RSS vazio para $feedUrl")
            return RssParsingHelpers.createEmptyResult(feedUrl)
        }

        if (!cleanXml.startsWith("<") ||
            cleanXml.contains("<html", ignoreCase = true) ||
            cleanXml.contains("<body", ignoreCase = true) ||
            cleanXml.startsWith("<!DOCTYPE html", ignoreCase = true)
        ) {
            if (cleanXml.startsWith("{")) {
                logW("JSON retornado em vez de XML RSS para $feedUrl")
                return RssParsingHelpers.createEmptyResult(feedUrl)
            }

            if ((cleanXml.contains("<rss", ignoreCase = true) || cleanXml.contains("<channel", ignoreCase = true)) &&
                !cleanXml.contains("<html", ignoreCase = true)
            ) {
                logW("HTML misturado com tags RSS para $feedUrl")
            } else {
                logW("Documento não-XML retornado para $feedUrl")
                return parseRegexFallback(cleanXml, feedUrl)
            }
        }

        val xpp = try {
            val factory = XmlPullParserFactory.newInstance()
            factory.isNamespaceAware = true
            factory.newPullParser().apply { setInput(StringReader(cleanXml)) }
        } catch (t: Throwable) {
            logW("XmlPullParser indisponível ($feedUrl), usando parser DOM: ${t.message}")
            null
        }

        if (xpp == null) {
            return parseRssWithDom(cleanXml, feedUrl, ::logW)
        }

        try {
            var eventType = xpp.eventType
            var insideItem = false
            var insideImageTag = false

            var title = ""
            var description = ""
            var enclosureUrl = ""
            var mediaContentUrl = ""
            var itemLink = ""
            var itemGuid = ""
            var author = ""
            var imageUrl = ""
            var durationText = ""
            var pubDate = ""
            var rawNotesForTranscript = ""
            var transcriptUrl = ""
            var transcriptTypePriority = -1
            var transcriptLang = ""
            var chaptersUrl = ""
            var chaptersPriority = -1
            val inlineChapters = mutableListOf<EpisodeChapter>()

            while (eventType != XmlPullParser.END_DOCUMENT) {
                val name = xpp.name ?: ""
                try {
                    if (eventType == XmlPullParser.START_TAG) {
                        when {
                            name.equals("item", ignoreCase = true) -> {
                                insideItem = true
                                title = ""
                                description = ""
                                enclosureUrl = ""
                                mediaContentUrl = ""
                                itemLink = ""
                                itemGuid = ""
                                author = ""
                                imageUrl = ""
                                durationText = ""
                                pubDate = ""
                                rawNotesForTranscript = ""
                                transcriptUrl = ""
                                transcriptTypePriority = -1
                                transcriptLang = ""
                                chaptersUrl = ""
                                chaptersPriority = -1
                                inlineChapters.clear()
                            }
                            name.equals("pubDate", ignoreCase = true) -> {
                                val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                if (insideItem) pubDate = text
                            }
                            name.equals("image", ignoreCase = true) -> {
                                val hrefAttr = xpp.getAttributeValue(null, "href")
                                    ?: xpp.getAttributeValue(null, "url")
                                if (!hrefAttr.isNullOrEmpty()) {
                                    val cleanHref = UrlSanitizer.sanitizeUrl(hrefAttr)
                                    if (cleanHref.isNotBlank()) {
                                        if (insideItem) imageUrl = cleanHref else feedImage = cleanHref
                                    }
                                } else if (!insideItem) {
                                    insideImageTag = true
                                }
                            }
                            name.equals("url", ignoreCase = true) -> {
                                val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                if (insideImageTag && text.isNotBlank() && feedImage.isBlank()) {
                                    val clean = UrlSanitizer.sanitizeUrl(text)
                                    if (clean.isNotBlank()) feedImage = clean
                                }
                            }
                            name.equals("itunes:image", ignoreCase = true) ||
                                name.endsWith("image", ignoreCase = true) ||
                                name.equals("thumbnail", ignoreCase = true) -> {
                                val hrefAttr = xpp.getAttributeValue(null, "href")
                                    ?: xpp.getAttributeValue(null, "url")
                                if (!hrefAttr.isNullOrEmpty()) {
                                    val cleanHref = UrlSanitizer.sanitizeUrl(hrefAttr)
                                    if (cleanHref.isNotBlank()) {
                                        if (insideItem) imageUrl = cleanHref else if (feedImage.isBlank()) feedImage = cleanHref
                                    }
                                }
                            }
                            name.equals("title", ignoreCase = true) -> {
                                val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                if (insideItem) {
                                    title = text
                                } else if (feedTitle.isBlank()) {
                                    feedTitle = text
                                }
                            }
                            name.equals("description", ignoreCase = true) ||
                                name.equals("summary", ignoreCase = true) ||
                                name.contains("encoded", ignoreCase = true) -> {
                                val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                if (insideItem) {
                                    if (text.isNotBlank()) {
                                        rawNotesForTranscript = if (rawNotesForTranscript.isBlank()) text else "$rawNotesForTranscript\n$text"
                                    }
                                    if (description.isBlank() || name.contains("encoded", ignoreCase = true)) {
                                        description = text
                                    }
                                } else if (feedDescription.isBlank()) {
                                    feedDescription = text.replace(Regex("<[^>]*>"), "").take(300)
                                }
                            }
                            name.equals("author", ignoreCase = true) || name.contains("creator", ignoreCase = true) -> {
                                val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                if (insideItem) author = text
                            }
                            name.equals("category", ignoreCase = true) || name.endsWith("category", ignoreCase = true) -> {
                                val textAttr = xpp.getAttributeValue(null, "text")
                                val text = if (!textAttr.isNullOrEmpty()) textAttr else try { xpp.nextText() } catch (ex: Exception) { "" }
                                if (!insideItem && text.isNotBlank()) {
                                    feedCategory = text
                                }
                            }
                            name.equals("language", ignoreCase = true) -> {
                                val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                if (!insideItem && text.isNotBlank()) {
                                    feedLanguage = text
                                }
                            }
                            name.equals("enclosure", ignoreCase = true) -> {
                                val urlAttr = xpp.getAttributeValue(null, "url")
                                if (!urlAttr.isNullOrEmpty()) enclosureUrl = UrlSanitizer.sanitizeUrl(urlAttr)
                            }
                            name.contains("content", ignoreCase = true) -> {
                                val urlAttr = xpp.getAttributeValue(null, "url")
                                val typeAttr = xpp.getAttributeValue(null, "type") ?: ""
                                if (!urlAttr.isNullOrEmpty() && (typeAttr.contains("audio", ignoreCase = true) || typeAttr.isBlank())) {
                                    mediaContentUrl = UrlSanitizer.sanitizeUrl(urlAttr)
                                }
                            }
                            name.equals("link", ignoreCase = true) -> {
                                val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                if (insideItem && text.isNotBlank()) {
                                    itemLink = UrlSanitizer.sanitizeUrl(text)
                                }
                            }
                            name.equals("guid", ignoreCase = true) -> {
                                val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                if (insideItem && text.isNotBlank()) {
                                    itemGuid = UrlSanitizer.sanitizeUrl(text)
                                }
                            }
                            name.equals("duration", ignoreCase = true) || name.endsWith("duration", ignoreCase = true) -> {
                                val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                if (insideItem) durationText = text
                            }
                            name.equals("transcript", ignoreCase = true) || name.endsWith(":transcript", ignoreCase = true) -> {
                                if (insideItem) {
                                    val cleanUrl = UrlSanitizer.sanitizeUrl(xpp.getAttributeValue(null, "url"))
                                    val typeAttr = (xpp.getAttributeValue(null, "type") ?: "").lowercase()
                                    val langAttr = xpp.getAttributeValue(null, "language") ?: ""
                                    val priority = RssParsingHelpers.transcriptPriority(typeAttr, cleanUrl)
                                    if (cleanUrl.isNotBlank() && RssParsingHelpers.shouldReplaceTranscript(
                                            priority, langAttr, transcriptTypePriority, transcriptLang, feedLanguage
                                        )
                                    ) {
                                        transcriptUrl = cleanUrl
                                        transcriptTypePriority = priority
                                        transcriptLang = langAttr
                                    }
                                }
                            }
                            name.equals("chapters", ignoreCase = true) || name.endsWith(":chapters", ignoreCase = true) -> {
                                if (insideItem) {
                                    val cleanUrl = UrlSanitizer.sanitizeUrl(xpp.getAttributeValue(null, "url"))
                                    val typeAttr = (xpp.getAttributeValue(null, "type") ?: "").lowercase()
                                    val priority = if (typeAttr.contains("json")) 2 else 1
                                    if (cleanUrl.isNotBlank() && priority >= chaptersPriority) {
                                        chaptersUrl = cleanUrl
                                        chaptersPriority = priority
                                    }
                                }
                            }
                            name.equals("chapter", ignoreCase = true) || name.endsWith(":chapter", ignoreCase = true) -> {
                                if (insideItem) {
                                    val startMs = ChapterHelper.parseTimestampToMs(xpp.getAttributeValue(null, "start"))
                                    val chapTitle = xpp.getAttributeValue(null, "title")?.trim().orEmpty()
                                    if (startMs != null && chapTitle.isNotBlank()) {
                                        inlineChapters.add(
                                            EpisodeChapter(
                                                title = chapTitle,
                                                startTimeMs = startMs,
                                                imageUrl = UrlSanitizer.sanitizeUrl(xpp.getAttributeValue(null, "image")),
                                                url = UrlSanitizer.sanitizeUrl(xpp.getAttributeValue(null, "href"))
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    } else if (eventType == XmlPullParser.END_TAG) {
                        if (name.equals("image", ignoreCase = true)) {
                            insideImageTag = false
                        } else if (name.equals("item", ignoreCase = true)) {
                            try {
                                val finalAudioUrl = listOf(enclosureUrl, mediaContentUrl, itemLink, itemGuid)
                                    .firstOrNull { it.isNotBlank() && it.startsWith("http", ignoreCase = true) }
                                    .orEmpty()

                                if (finalAudioUrl.isNotBlank()) {
                                    episodes.add(
                                        RssParsingHelpers.buildParsedEpisode(
                                            feedUrl = feedUrl,
                                            feedTitle = feedTitle,
                                            feedImage = feedImage,
                                            feedCategory = feedCategory,
                                            feedLanguage = feedLanguage,
                                            title = title,
                                            description = description,
                                            author = author,
                                            imageUrl = imageUrl,
                                            durationText = durationText,
                                            pubDate = pubDate,
                                            finalAudioUrl = finalAudioUrl,
                                            transcriptUrl = transcriptUrl.ifBlank {
                                                CreatorTranscriptLinkExtractor.extractBestUrlFromShowNotes(rawNotesForTranscript)
                                            },
                                            chaptersUrl = chaptersUrl,
                                            inlineChapters = inlineChapters
                                        )
                                    )
                                }
                            } catch (e: Exception) {
                                logE("Erro ao processar item do feed $feedUrl: ${e.message}", e)
                            }
                            insideItem = false
                        }
                    }
                } catch (e: Exception) {
                    logW("Erro na tag $name para $feedUrl: ${e.message}")
                }

                try {
                    eventType = xpp.next()
                } catch (e: Exception) {
                    logW("Parsing interrompido no XML de $feedUrl: ${e.message}")
                    break
                }
            }
        } catch (e: Exception) {
            logW("Erro ao efetuar parse do XML RSS em $feedUrl: ${e.message}")
        }

        return RssParsingHelpers.buildParsedChannelResult(
            feedUrl = feedUrl,
            feedTitle = feedTitle,
            feedDescription = feedDescription,
            feedImage = feedImage,
            feedCategory = feedCategory,
            feedLanguage = feedLanguage,
            episodes = episodes
        )
    }

    private fun parseRegexFallback(cleanXml: String, feedUrl: String): RssParseResult {
        val titleRegex = Regex("<title>(.*?)</title>", RegexOption.IGNORE_CASE)
        val enclosureRegex = Regex("enclosure.*?url=\"(.*?)\"", RegexOption.IGNORE_CASE)
        val fallbackEpisodes = mutableListOf<PodcastEpisode>()
        val itemRegex = Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL)

        itemRegex.findAll(cleanXml).forEach { match ->
            try {
                val itemContent = match.groupValues[1]
                val title = titleRegex.find(itemContent)?.groupValues?.get(1) ?: "Sem Título"
                val rawAudioUrl = enclosureRegex.find(itemContent)?.groupValues?.get(1)
                val audioUrl = UrlSanitizer.sanitizeUrl(rawAudioUrl)

                if (audioUrl.isNotBlank()) {
                    fallbackEpisodes.add(
                        PodcastEpisode(
                            id = "rss_" + UUID.nameUUIDFromBytes(audioUrl.toByteArray()).toString(),
                            title = title,
                            description = "Conteúdo processado via fallback.",
                            creatorName = "Autor Desconhecido",
                            creatorAvatar = "",
                            topic = "Podcast",
                            audioUrl = audioUrl,
                            cutStartMs = 0L,
                            cutEndMs = 600000L,
                            fullDuration = "15:00",
                            fullDurationMs = 900000L,
                            cutDuration = "10:00",
                            youtubeUrl = "",
                            likesCount = 0,
                            sharesCount = 0,
                            tipsCount = 0,
                            summaryText = null,
                            feedUrl = feedUrl,
                            language = "Português"
                        )
                    )
                }
            } catch (e: Exception) {
                logE("Erro no item do parser regex para $feedUrl", e)
            }
        }

        if (fallbackEpisodes.isNotEmpty()) {
            return RssParseResult(
                channel = PodcastChannel(
                    feedUrl = feedUrl,
                    channelId = feedUrl,
                    title = "Feed Recuperado",
                    description = "Conteúdo recuperado via fallback",
                    imageUrl = "",
                    rssImageUrl = "",
                    category = "Podcast",
                    isSubscribed = false,
                    language = "Português"
                ),
                episodes = fallbackEpisodes
            )
        }
        return RssParsingHelpers.createEmptyResult(feedUrl)
    }
}
