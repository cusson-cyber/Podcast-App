package com.example.ui.viewmodel

import android.util.Log
import com.example.data.database.PodcastEpisode
import com.example.data.rss.RssParser
import com.example.data.rss.UrlSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

internal fun String.toDurationSeconds(): Int {
    val parts = this.split(":").mapNotNull { it.toIntOrNull() }
    return when (parts.size) {
        3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
        2 -> parts[0] * 60 + parts[1]
        1 -> parts[0]
        else -> 1200
    }
}

internal object CastRssFeedParserDelegate {
    suspend fun parseRssFeedNetwork(feedUrl: String): List<PodcastEpisode> = withContext(Dispatchers.IO) {
        val episodes = mutableListOf<PodcastEpisode>()
        var currentUrl = feedUrl
        var redirectHops = 0
        var xmlText = ""
        var success = false

        Log.d("CastFlowRSS", "Iniciando parse de RSS: $feedUrl")
        try {
            while (redirectHops < 5) {
                val connection = URL(currentUrl).openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 10000
                connection.readTimeout = 15000
                connection.instanceFollowRedirects = true
                connection.setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/91.0.4472.124 Safari/537.36"
                )
                connection.setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml, */*")

                val responseCode = connection.responseCode
                val contentType = connection.contentType ?: ""
                Log.d("CastFlowRSS", "URL: $currentUrl -> Response Code recebido: $responseCode | Type: $contentType")

                if (responseCode in 300..399) {
                    var newUrl = connection.getHeaderField("Location")
                    if (!newUrl.isNullOrEmpty()) {
                        if (newUrl.startsWith("/")) {
                            val originalUrl = URL(currentUrl)
                            newUrl = "${originalUrl.protocol}://${originalUrl.host}$newUrl"
                        }
                        currentUrl = newUrl
                        redirectHops++
                        connection.disconnect()
                        continue
                    }
                }

                if ((responseCode == 200 || responseCode == 402) && !contentType.contains("text/html", ignoreCase = true)) {
                    val stream = if (responseCode == 200) connection.inputStream else connection.errorStream
                    xmlText = stream?.bufferedReader()?.use { it.readText() } ?: ""
                    success = xmlText.isNotEmpty()
                    connection.disconnect()
                    break
                } else {
                    val errorMsg = if (contentType.contains("text/html", ignoreCase = true)) "URL retornou HTML em vez de RSS" else "HTTP $responseCode"
                    connection.disconnect()
                    throw IOException(errorMsg)
                }
            }

            if (redirectHops >= 5) throw IOException("Limite de redirects manuais atingido")

            if (success && xmlText.isNotEmpty()) {
                episodes.addAll(RssParser().parse(xmlText, feedUrl))
                if (episodes.isEmpty()) {
                    episodes.addAll(parseRssFeedRegex(xmlText, feedUrl))
                }
            }
        } catch (e: Exception) {
            Log.e("CastFlowRSS", "Exceção em parseRssFeedNetwork: ${e.javaClass.simpleName} - ${e.message}", e)
        }
        episodes
    }

    private fun parseRssFeedRegex(xml: String, feedUrl: String): List<PodcastEpisode> {
        val list = mutableListOf<PodcastEpisode>()
        try {
            val itemRegex = Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL)
            val titleRegex = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL)
            val descRegex = Regex("<description>(.*?)</description>", RegexOption.DOT_MATCHES_ALL)
            val encRegex = Regex("<enclosure[^>]+url=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
            val authorRegex = Regex("<author>(.*?)</author>", RegexOption.DOT_MATCHES_ALL)
            val creatorRegex = Regex("<dc:creator>(.*?)</dc:creator>", RegexOption.DOT_MATCHES_ALL)
            val durationRegex = Regex("<itunes:duration>(.*?)</itunes:duration>", RegexOption.DOT_MATCHES_ALL)
            val imageRegex = Regex("<itunes:image[^>]+href=\"([^\"]+)\"", RegexOption.IGNORE_CASE)

            val feedTitle = cleanCdata(titleRegex.find(xml)?.groupValues?.get(1) ?: "Podcast RSS")
            val feedImage = (imageRegex.find(xml)
                ?: Regex("<image>.*?<url>(.*?)</url>.*?</image>", RegexOption.DOT_MATCHES_ALL).find(xml))
                ?.groupValues?.get(1) ?: ""

            for (m in itemRegex.findAll(xml)) {
                val itemContent = m.groupValues[1]
                val audioUrl = encRegex.find(itemContent)?.groupValues?.get(1) ?: ""
                if (audioUrl.isEmpty()) continue

                val title = cleanCdata(titleRegex.find(itemContent)?.groupValues?.get(1) ?: "Sem Título")
                val rawDesc = descRegex.find(itemContent)?.groupValues?.get(1) ?: "Sem descrição."
                val cleanDesc = cleanCdata(rawDesc).replace(Regex("<[^>]*>"), "").take(250)
                val author = cleanCdata(
                    creatorRegex.find(itemContent)?.groupValues?.get(1)
                        ?: authorRegex.find(itemContent)?.groupValues?.get(1)
                        ?: feedTitle
                )
                val imageUrl = imageRegex.find(itemContent)?.groupValues?.get(1) ?: feedImage
                val duration = durationRegex.find(itemContent)?.groupValues?.get(1) ?: "15:00"
                val transcriptUrl = UrlSanitizer.sanitizeUrl(
                    Regex("<podcast:transcript[^>]+url=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
                        .find(itemContent)?.groupValues?.get(1)
                )
                val chaptersUrl = UrlSanitizer.sanitizeUrl(
                    Regex("<podcast:chapters[^>]+url=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
                        .find(itemContent)?.groupValues?.get(1)
                )

                list.add(
                    PodcastEpisode(
                        id = "rss_" + UUID.nameUUIDFromBytes(audioUrl.toByteArray()).toString(),
                        title = title,
                        description = cleanDesc.ifEmpty { "Sem descrição." },
                        creatorName = author,
                        creatorAvatar = imageUrl,
                        topic = "Canais RSS",
                        audioUrl = audioUrl,
                        cutStartMs = 0L,
                        cutEndMs = 600000L,
                        fullDuration = duration,
                        fullDurationMs = duration.toDurationSeconds().toLong() * 1000L,
                        cutDuration = "10:00",
                        youtubeUrl = "",
                        likesCount = (100..1000).random(),
                        sharesCount = (50..300).random(),
                        tipsCount = (10..100).random(),
                        summaryText = null,
                        feedUrl = feedUrl,
                        transcriptUrl = transcriptUrl,
                        chaptersUrl = chaptersUrl
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    private fun cleanCdata(text: String): String = text.trim()
        .replace("<![CDATA[", "")
        .replace("]]>", "")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
}
