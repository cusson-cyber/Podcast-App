package com.example.data.rss

import com.example.data.database.EpisodeChapter
import com.example.data.database.PodcastEpisode
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

internal fun parseRssWithDom(
    cleanXml: String,
    feedUrl: String,
    logW: (String) -> Unit
): RssParseResult {
    val episodes = mutableListOf<PodcastEpisode>()
    var feedTitle = ""
    var feedDescription = ""
    var feedImage = ""
    var feedCategory = "Podcast"
    var feedLanguage = "Português"

    try {
        val dbf = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            isExpandEntityReferences = false
        }
        val doc = dbf.newDocumentBuilder().parse(InputSource(StringReader(cleanXml)))
        val channelNodes = doc.getElementsByTagName("channel")
        val channelEl = if (channelNodes.length > 0) channelNodes.item(0) as? Element else doc.documentElement

        if (channelEl != null) {
            val children = channelEl.childNodes
            for (i in 0 until children.length) {
                val node = children.item(i)
                if (node.nodeType != Node.ELEMENT_NODE) continue
                val el = node as Element
                val localName = (el.localName ?: el.tagName).lowercase()
                when {
                    localName == "title" && feedTitle.isBlank() -> {
                        feedTitle = el.textContent?.trim().orEmpty()
                    }
                    (localName == "description" || localName == "summary") && feedDescription.isBlank() -> {
                        feedDescription = el.textContent.orEmpty().replace(Regex("<[^>]*>"), "").take(300)
                    }
                    localName == "language" -> {
                        el.textContent?.trim()?.takeIf { it.isNotBlank() }?.let { feedLanguage = it }
                    }
                    localName == "category" -> {
                        val textAttr = el.getAttribute("text").takeIf { it.isNotBlank() }
                            ?: el.textContent?.trim().orEmpty()
                        if (textAttr.isNotBlank()) feedCategory = textAttr
                    }
                    localName == "image" -> {
                        val attrUrl = UrlSanitizer.sanitizeUrl(el.getAttribute("href").ifBlank { el.getAttribute("url") })
                        if (attrUrl.isNotBlank() && feedImage.isBlank()) {
                            feedImage = attrUrl
                        } else if (feedImage.isBlank()) {
                            val urlNodes = el.getElementsByTagName("url")
                            if (urlNodes.length > 0) {
                                val nestedUrl = UrlSanitizer.sanitizeUrl(urlNodes.item(0)?.textContent)
                                if (nestedUrl.isNotBlank()) feedImage = nestedUrl
                            }
                        }
                    }
                    localName == "item" -> {
                        parseDomItem(el, feedLanguage)?.let { item ->
                            val finalAudioUrl = listOf(
                                item.enclosureUrl,
                                item.mediaContentUrl,
                                item.itemLink,
                                item.itemGuid
                            ).firstOrNull { it.isNotBlank() && it.startsWith("http", ignoreCase = true) }.orEmpty()

                            if (finalAudioUrl.isNotBlank()) {
                                episodes.add(
                                    RssParsingHelpers.buildParsedEpisode(
                                        feedUrl = feedUrl,
                                        feedTitle = feedTitle,
                                        feedImage = feedImage,
                                        feedCategory = feedCategory,
                                        feedLanguage = feedLanguage,
                                        title = item.title,
                                        description = item.description,
                                        author = item.author,
                                        imageUrl = item.imageUrl,
                                        durationText = item.durationText,
                                        pubDate = item.pubDate,
                                        finalAudioUrl = finalAudioUrl,
                                        transcriptUrl = item.transcriptUrl,
                                        chaptersUrl = item.chaptersUrl,
                                        inlineChapters = item.inlineChapters
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    } catch (e: Exception) {
        logW("Erro no parser DOM XML em $feedUrl: ${e.message}")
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

private data class DomParsedItem(
    val title: String,
    val description: String,
    val enclosureUrl: String,
    val mediaContentUrl: String,
    val itemLink: String,
    val itemGuid: String,
    val author: String,
    val imageUrl: String,
    val durationText: String,
    val pubDate: String,
    val transcriptUrl: String,
    val chaptersUrl: String,
    val inlineChapters: List<EpisodeChapter>
)

private fun parseDomItem(el: Element, feedLanguage: String): DomParsedItem? {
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

    val itemChildren = el.childNodes
    for (j in 0 until itemChildren.length) {
        val childNode = itemChildren.item(j)
        if (childNode.nodeType != Node.ELEMENT_NODE) continue
        val childEl = childNode as Element
        val tag = (childEl.localName ?: childEl.tagName).lowercase()
        when {
            tag == "title" -> title = childEl.textContent?.trim().orEmpty()
            tag == "description" || tag == "summary" || tag.contains("encoded") -> {
                val rawNote = childEl.textContent.orEmpty()
                if (rawNote.isNotBlank()) {
                    rawNotesForTranscript = if (rawNotesForTranscript.isBlank()) rawNote else "$rawNotesForTranscript\n$rawNote"
                }
                if (description.isBlank() || tag.contains("encoded")) {
                    description = rawNote
                }
            }
            tag == "pubdate" -> pubDate = childEl.textContent?.trim().orEmpty()
            tag == "author" || tag.contains("creator") -> {
                author = childEl.textContent?.trim().orEmpty()
            }
            tag == "image" || tag.endsWith("image") || tag == "thumbnail" -> {
                val cleanHref = UrlSanitizer.sanitizeUrl(
                    childEl.getAttribute("href").ifBlank { childEl.getAttribute("url") }
                )
                if (cleanHref.isNotBlank()) imageUrl = cleanHref
            }
            tag == "enclosure" -> {
                val raw = childEl.getAttribute("url")
                if (raw.isNotBlank()) enclosureUrl = UrlSanitizer.sanitizeUrl(raw)
            }
            tag.contains("content") -> {
                val raw = childEl.getAttribute("url")
                val typeAttr = childEl.getAttribute("type")
                if (raw.isNotBlank() && (typeAttr.contains("audio", ignoreCase = true) || typeAttr.isBlank())) {
                    mediaContentUrl = UrlSanitizer.sanitizeUrl(raw)
                }
            }
            tag == "link" -> {
                val text = childEl.textContent?.trim().orEmpty()
                if (text.isNotBlank()) itemLink = UrlSanitizer.sanitizeUrl(text)
            }
            tag == "guid" -> {
                val text = childEl.textContent?.trim().orEmpty()
                if (text.isNotBlank()) itemGuid = UrlSanitizer.sanitizeUrl(text)
            }
            tag == "duration" || tag.endsWith("duration") -> {
                durationText = childEl.textContent?.trim().orEmpty()
            }
            tag == "transcript" || tag.endsWith(":transcript") -> {
                val cleanUrl = UrlSanitizer.sanitizeUrl(childEl.getAttribute("url"))
                val typeAttr = childEl.getAttribute("type").lowercase()
                val langAttr = childEl.getAttribute("language")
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
            tag == "chapters" || tag.endsWith(":chapters") -> {
                val cleanUrl = UrlSanitizer.sanitizeUrl(childEl.getAttribute("url"))
                val typeAttr = childEl.getAttribute("type").lowercase()
                val priority = if (typeAttr.contains("json")) 2 else 1
                if (cleanUrl.isNotBlank() && priority >= chaptersPriority) {
                    chaptersUrl = cleanUrl
                    chaptersPriority = priority
                }
                val pscNodes = childEl.childNodes
                for (k in 0 until pscNodes.length) {
                    val pscNode = pscNodes.item(k)
                    if (pscNode.nodeType != Node.ELEMENT_NODE) continue
                    val pscEl = pscNode as Element
                    val pscTag = (pscEl.localName ?: pscEl.tagName).lowercase()
                    if (pscTag == "chapter" || pscTag.endsWith(":chapter")) {
                        val startMs = ChapterHelper.parseTimestampToMs(pscEl.getAttribute("start"))
                        val chapTitle = pscEl.getAttribute("title").trim()
                        if (startMs != null && chapTitle.isNotBlank()) {
                            inlineChapters.add(
                                EpisodeChapter(
                                    title = chapTitle,
                                    startTimeMs = startMs,
                                    imageUrl = UrlSanitizer.sanitizeUrl(pscEl.getAttribute("image")),
                                    url = UrlSanitizer.sanitizeUrl(pscEl.getAttribute("href"))
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    return DomParsedItem(
        title = title,
        description = description,
        enclosureUrl = enclosureUrl,
        mediaContentUrl = mediaContentUrl,
        itemLink = itemLink,
        itemGuid = itemGuid,
        author = author,
        imageUrl = imageUrl,
        durationText = durationText,
        pubDate = pubDate,
        transcriptUrl = transcriptUrl.ifBlank {
            CreatorTranscriptLinkExtractor.extractBestUrlFromShowNotes(rawNotesForTranscript)
        },
        chaptersUrl = chaptersUrl,
        inlineChapters = inlineChapters
    )
}
