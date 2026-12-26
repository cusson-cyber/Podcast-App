package com.example.data.rss

import android.util.Log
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
}

class RssParser {
    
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
            Log.e("LydraCast_RSS", "Conteúdo do feed RSS vazio para $feedUrl")
            return createEmptyResult(feedUrl)
        }

        if (!cleanXml.startsWith("<") || 
            cleanXml.contains("<html", ignoreCase = true) || 
            cleanXml.contains("<body", ignoreCase = true) ||
            cleanXml.startsWith("<!DOCTYPE html", ignoreCase = true)) {
            
            if (cleanXml.startsWith("{")) {
                Log.e("LydraCast_RSS", "JSON retornado em vez de XML RSS para $feedUrl")
                return createEmptyResult(feedUrl)
            }

            if ((cleanXml.contains("<rss", ignoreCase = true) || cleanXml.contains("<channel", ignoreCase = true)) && !cleanXml.contains("<html", ignoreCase = true)) {
                Log.w("LydraCast_RSS", "HTML misturado com tags RSS para $feedUrl")
            } else {
                Log.e("LydraCast_RSS", "Documento não-XML retornado para $feedUrl")
                
                // Regex Fallback Parser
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
                        Log.e("LydraCast_RSS", "Erro no item do parser regex para $feedUrl", e)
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
                return createEmptyResult(feedUrl)
            }
        }
        
        try {
            val factory = XmlPullParserFactory.newInstance()
            factory.isNamespaceAware = true
            val xpp = factory.newPullParser()
            xpp.setInput(StringReader(cleanXml))
            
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
            
            val dateFormat = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", java.util.Locale.US)
            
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
                            }
                            name.equals("pubDate", ignoreCase = true) -> {
                                val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                if (insideItem) pubDate = text
                            }
                            name.equals("image", ignoreCase = true) -> {
                                val hrefAttr = xpp.getAttributeValue(null, "href")
                                if (!hrefAttr.isNullOrEmpty()) {
                                    val cleanHref = UrlSanitizer.sanitizeUrl(hrefAttr)
                                    if (insideItem) imageUrl = cleanHref else feedImage = cleanHref
                                } else if (!insideItem) {
                                    insideImageTag = true
                                }
                            }
                            name.equals("url", ignoreCase = true) -> {
                                val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                if (insideImageTag && text.isNotBlank() && feedImage.isBlank()) {
                                    feedImage = UrlSanitizer.sanitizeUrl(text)
                                }
                            }
                            name.equals("itunes:image", ignoreCase = true) || name.endsWith("image", ignoreCase = true) -> {
                                val hrefAttr = xpp.getAttributeValue(null, "href")
                                if (!hrefAttr.isNullOrEmpty()) {
                                    val cleanHref = UrlSanitizer.sanitizeUrl(hrefAttr)
                                    if (insideItem) imageUrl = cleanHref else if (feedImage.isBlank()) feedImage = cleanHref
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
                            name.equals("description", ignoreCase = true) || name.equals("summary", ignoreCase = true) || name.contains("encoded", ignoreCase = true) -> {
                                val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                if (insideItem) {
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
                        }
                    } else if (eventType == XmlPullParser.END_TAG) {
                        if (name.equals("image", ignoreCase = true)) {
                            insideImageTag = false
                        } else if (name.equals("item", ignoreCase = true)) {
                            try {
                                // Audio URL Fallback Strategy: enclosure -> media:content -> link -> guid
                                val finalAudioUrl = listOf(enclosureUrl, mediaContentUrl, itemLink, itemGuid)
                                    .firstOrNull { it.isNotBlank() && it.startsWith("http", ignoreCase = true) }
                                    .orEmpty()

                                if (finalAudioUrl.isNotBlank()) {
                                    val cleanDesc = description.replace(Regex("<[^>]*>"), "").take(300)
                                    val finalAuthor = if (author.isNotBlank()) author else if (feedTitle.isNotBlank()) feedTitle else "Autor Desconhecido"
                                    val finalImage = if (imageUrl.isNotBlank()) imageUrl else if (feedImage.isNotBlank()) feedImage else ""
                                    val durationMs = durationText.toMs()
                                    
                                    episodes.add(
                                        PodcastEpisode(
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
                                            pubDateMs = try { dateFormat.parse(pubDate)?.time ?: 0L } catch(e: Exception) { 0L }
                                        )
                                    )
                                }
                            } catch (e: Exception) {
                                Log.e("LydraCast_RSS", "Erro ao processar item do feed $feedUrl: ${e.message}", e)
                            }
                            insideItem = false
                        }
                    }
                } catch (e: Exception) {
                    Log.w("LydraCast_RSS", "Erro na tag $name para $feedUrl: ${e.message}")
                }
                
                try {
                    eventType = xpp.next()
                } catch (e: Exception) {
                    Log.e("LydraCast_RSS", "Erro fatal ao avançar para a próxima tag em $feedUrl: ${e.message}", e)
                    break
                }
            }
        } catch (e: Exception) {
            Log.e("LydraCast_RSS", "Erro ao efetuar parse do XML RSS em $feedUrl", e)
        }

        val lastEpDate = episodes.maxOfOrNull { it.pubDateMs } ?: 0L
        val avgDurationSec = episodes.mapNotNull { it.fullDuration.toSeconds() }.let { list ->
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

    private fun String.toMs(): Long {
        val seconds = this.toSeconds() ?: return 0L
        return seconds * 1000L
    }

    private fun String.toSeconds(): Int? {
        val parts = this.split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            2 -> parts[0] * 60 + parts[1]
            1 -> parts[0]
            else -> null
        }
    }

    private fun createEmptyResult(feedUrl: String): RssParseResult {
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
