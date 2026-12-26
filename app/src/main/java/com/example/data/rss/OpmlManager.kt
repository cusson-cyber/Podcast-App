package com.example.data.rss

import com.example.data.database.PodcastChannel
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

data class OpmlFeedEntry(
    val title: String,
    val feedUrl: String,
    val htmlUrl: String = "",
    val category: String = "Podcast"
)

object OpmlManager {

    private val DOMAIN_OR_PATH_REGEX = Regex(
        """^[a-z0-9][a-z0-9.-]*\.[a-z]{2,}(:\d+)?(/.*)?$""",
        RegexOption.IGNORE_CASE
    )

    private val OUTLINE_TAG_REGEX = Regex(
        """<outline\b([^>]*)/?>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    private val ATTR_REGEX = Regex(
        """([a-zA-Z0-9_:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)')"""
    )

    fun sanitizeFeedUrl(rawUrl: String?): String {
        if (rawUrl.isNullOrBlank()) return ""
        var clean = rawUrl.trim()
            .replace("\r", "")
            .replace("\n", "")
            .replace("\t", "")
            .replace("\uFEFF", "")
            .replace("\u200B", "")
            .replace(" ", "%20")

        if (clean.startsWith("feed://", ignoreCase = true)) {
            clean = "https://" + clean.substring(7)
        } else if (clean.startsWith("pcast://", ignoreCase = true)) {
            clean = "https://" + clean.substring(8)
        }

        return if (clean.startsWith("http://", ignoreCase = true) ||
            clean.startsWith("https://", ignoreCase = true)
        ) {
            clean
        } else {
            ""
        }
    }

    fun normalizeManualRssUrl(rawInput: String?): String {
        if (rawInput.isNullOrBlank()) return ""
        val trimmed = rawInput.trim()
        val withScheme = sanitizeFeedUrl(trimmed)
        if (withScheme.isNotBlank()) return withScheme

        if (!trimmed.contains(' ') && DOMAIN_OR_PATH_REGEX.matches(trimmed)) {
            return sanitizeFeedUrl("https://$trimmed")
        }
        return ""
    }

    fun looksLikeFeedOrUrl(rawInput: String?): Boolean {
        if (rawInput.isNullOrBlank()) return false
        val trimmed = rawInput.trim()
        if (trimmed.contains(' ')) return false
        val lower = trimmed.lowercase(Locale.US)
        if (lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("feed://") ||
            lower.startsWith("pcast://")
        ) {
            return lower.length > 10
        }
        if (!DOMAIN_OR_PATH_REGEX.matches(trimmed)) return false
        return lower.endsWith(".xml") ||
            lower.endsWith(".rss") ||
            lower.contains("/rss") ||
            lower.contains("/feed") ||
            lower.contains("feeds.") ||
            lower.contains("rss.") ||
            lower.contains("anchor.fm") ||
            lower.contains("podcasts.apple.com") ||
            lower.contains("open.spotify.com") ||
            lower.contains("pca.st") ||
            lower.contains("megaphone.fm") ||
            lower.contains("simplecast.com") ||
            lower.contains("omny.fm") ||
            lower.contains("libsyn.com") ||
            lower.contains("buzzsprout.com") ||
            lower.contains("podbean.com")
    }

    fun parseOpml(xmlContent: String): List<OpmlFeedEntry> {
        val cleaned = xmlContent.trim().trimStart('\uFEFF')
        if (cleaned.isBlank()) return emptyList()

        val domEntries = parseViaDom(cleaned)
        val candidates = if (domEntries.isNotEmpty()) domEntries else parseViaRegex(cleaned)

        val seenUrls = linkedSetOf<String>()
        val result = mutableListOf<OpmlFeedEntry>()
        for (entry in candidates) {
            val normalizedUrl = sanitizeFeedUrl(entry.feedUrl)
            if (normalizedUrl.isBlank()) continue
            val dedupeKey = normalizedUrl.lowercase(Locale.US)
            if (seenUrls.add(dedupeKey)) {
                result.add(
                    entry.copy(
                        title = entry.title.trim().ifBlank { "Podcast RSS" },
                        feedUrl = normalizedUrl,
                        htmlUrl = sanitizeFeedUrl(entry.htmlUrl),
                        category = entry.category.trim().ifBlank { "Podcast" }
                    )
                )
            }
        }
        return result
    }

    private fun parseViaDom(xmlContent: String): List<OpmlFeedEntry> {
        return try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                try {
                    setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                } catch (_: Throwable) {
                }
                try {
                    setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                } catch (_: Throwable) {
                }
                try {
                    setFeature("http://xml.org/sax/features/external-general-entities", false)
                    setFeature("http://xml.org/sax/features/external-parameter-entities", false)
                } catch (_: Throwable) {
                }
            }
            val builder = factory.newDocumentBuilder()
            val document = builder.parse(InputSource(StringReader(xmlContent)))
            document.documentElement?.normalize()

            val entries = mutableListOf<OpmlFeedEntry>()
            val bodyElements = document.getElementsByTagName("body")
            if (bodyElements.length > 0) {
                val body = bodyElements.item(0)
                walkOutlineChildren(body, parentCategory = null, out = entries)
            } else {
                walkOutlineChildren(document.documentElement, parentCategory = null, out = entries)
            }
            entries
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun walkOutlineChildren(
        parent: Node?,
        parentCategory: String?,
        out: MutableList<OpmlFeedEntry>
    ) {
        if (parent == null) return
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val element = node as Element
            if (!element.tagName.equals("outline", ignoreCase = true)) {
                walkOutlineChildren(element, parentCategory, out)
                continue
            }

            val xmlUrl = attrIgnoreCase(element, "xmlUrl")
                ?: attrIgnoreCase(element, "url")
                ?: attrIgnoreCase(element, "feedUrl")
            val text = attrIgnoreCase(element, "text").orEmpty()
            val titleAttr = attrIgnoreCase(element, "title").orEmpty()
            val displayTitle = titleAttr.ifBlank { text }
            val htmlUrl = attrIgnoreCase(element, "htmlUrl").orEmpty()
            val ownCategory = attrIgnoreCase(element, "category")
                ?.split(',')
                ?.firstOrNull()
                ?.trim()
                ?.takeIf { it.isNotBlank() }

            if (!xmlUrl.isNullOrBlank()) {
                out.add(
                    OpmlFeedEntry(
                        title = displayTitle.ifBlank { "Podcast RSS" },
                        feedUrl = xmlUrl,
                        htmlUrl = htmlUrl,
                        category = ownCategory ?: parentCategory ?: "Podcast"
                    )
                )
            }

            val nextCategory = if (xmlUrl.isNullOrBlank() && displayTitle.isNotBlank()) {
                displayTitle
            } else {
                parentCategory
            }
            walkOutlineChildren(element, nextCategory, out)
        }
    }

    private fun parseViaRegex(xmlContent: String): List<OpmlFeedEntry> {
        val entries = mutableListOf<OpmlFeedEntry>()
        OUTLINE_TAG_REGEX.findAll(xmlContent).forEach { match ->
            val attrsRaw = match.groupValues[1]
            val attrs = mutableMapOf<String, String>()
            ATTR_REGEX.findAll(attrsRaw).forEach { attrMatch ->
                val name = attrMatch.groupValues[1].lowercase(Locale.US)
                val value = attrMatch.groupValues[2].ifEmpty { attrMatch.groupValues[3] }
                attrs[name] = decodeXmlEntities(value)
            }
            val xmlUrl = attrs["xmlurl"] ?: attrs["feedurl"] ?: attrs["url"] ?: ""
            if (xmlUrl.isNotBlank()) {
                val title = attrs["title"].orEmpty().ifBlank { attrs["text"].orEmpty() }
                val category = attrs["category"].orEmpty()
                    .split(',')
                    .firstOrNull()
                    ?.trim()
                    .orEmpty()
                    .ifBlank { "Podcast" }
                entries.add(
                    OpmlFeedEntry(
                        title = title.ifBlank { "Podcast RSS" },
                        feedUrl = xmlUrl,
                        htmlUrl = attrs["htmlurl"].orEmpty(),
                        category = category
                    )
                )
            }
        }
        return entries
    }

    private fun attrIgnoreCase(element: Element, name: String): String? {
        val direct = element.getAttribute(name)
        if (direct.isNotBlank()) return direct
        val attrs = element.attributes
        for (i in 0 until attrs.length) {
            val attr = attrs.item(i)
            if (attr.nodeName.equals(name, ignoreCase = true) && attr.nodeValue.isNotBlank()) {
                return attr.nodeValue
            }
        }
        return null
    }

    fun generateOpml(
        channels: List<PodcastChannel>,
        documentTitle: String = "LydraCast Assinaturas"
    ): String {
        val dateFormat = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val validChannels = channels
            .mapNotNull { ch ->
                val sanitized = sanitizeFeedUrl(ch.feedUrl)
                if (sanitized.isBlank()) null else ch.copy(feedUrl = sanitized)
            }
            .distinctBy { it.feedUrl.lowercase(Locale.US) }

        val grouped = validChannels.groupBy { it.category.trim().ifBlank { "Podcast" } }

        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<opml version="2.0">""")
            appendLine("  <head>")
            appendLine("    <title>${escapeXml(documentTitle)}</title>")
            appendLine("    <dateCreated>${escapeXml(dateFormat.format(Date()))}</dateCreated>")
            appendLine("  </head>")
            appendLine("  <body>")

            if (grouped.size == 1 && grouped.containsKey("Podcast")) {
                grouped["Podcast"].orEmpty().forEach { channel ->
                    appendOutlineLine(this, channel, indent = "    ")
                }
            } else {
                grouped.forEach { (category, groupChannels) ->
                    val escapedCat = escapeXml(category)
                    appendLine("""    <outline text="$escapedCat" title="$escapedCat">""")
                    groupChannels.forEach { channel ->
                        appendOutlineLine(this, channel, indent = "      ")
                    }
                    appendLine("    </outline>")
                }
            }

            appendLine("  </body>")
            append("</opml>")
        }
    }

    private fun appendOutlineLine(sb: StringBuilder, channel: PodcastChannel, indent: String) {
        val title = escapeXml(channel.title.trim().ifBlank { "Podcast" })
        val feedUrl = escapeXml(channel.feedUrl)
        val category = escapeXml(channel.category.trim().ifBlank { "Podcast" })
        sb.appendLine("""$indent<outline type="rss" text="$title" title="$title" xmlUrl="$feedUrl" category="$category" />""")
    }

    private fun escapeXml(input: String): String {
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }

    private fun decodeXmlEntities(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
    }
}
