package com.example.data.repository

import android.util.Log
import com.example.data.api.ApplePodcastClient
import com.example.data.model.CuratedFeedItem
import com.example.data.network.NetworkClient
import com.example.data.rss.LydraRssResolver
import com.example.data.rss.UrlSanitizer
import com.example.feature.discover.DiscoveryRegion
import okhttp3.Request
import java.net.URLEncoder

internal object LydraSheetRemoteAndCsvHelper {
    private const val TAG = "LydraSheetRepository"

    fun buildTabCsvUrl(sheetId: String, tabName: String): String =
        "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=${URLEncoder.encode(tabName, "UTF-8")}"

    fun downloadCsv(urlString: String): String {
        val request = Request.Builder()
            .url(urlString)
            .header("Accept", "text/csv, text/plain, */*")
            .build()

        NetworkClient.executeWithRetry(request).use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Servidor do Google Sheets respondeu com HTTP ${response.code}")
            }
            return response.body?.string().orEmpty()
        }
    }

    fun fetchRssXml(feedUrl: String, depth: Int = 0): String {
        val sanitizedFeedUrl = UrlSanitizer.sanitizeUrl(feedUrl)
        if (sanitizedFeedUrl.isBlank() || depth > 1) return ""

        try {
            val request = Request.Builder()
                .url(sanitizedFeedUrl)
                .header("Accept", "application/rss+xml, application/xml, text/xml;q=0.9, */*;q=0.5")
                .build()

            NetworkClient.executeWithRetry(request).use { response ->
                val finalUrl = response.request.url.toString()
                val contentType = response.body?.contentType()?.toString()?.lowercase().orEmpty()
                val body = response.body?.string().orEmpty()

                if (!response.isSuccessful) {
                    Log.w("LydraCast_RSS", "HTTP ${response.code} ao obter XML de $sanitizedFeedUrl")
                    return ""
                }

                val looksLikeHtml = contentType.contains("text/html") ||
                    body.trimStart().startsWith("<!DOCTYPE html", ignoreCase = true) ||
                    body.trimStart().startsWith("<html", ignoreCase = true)

                if (looksLikeHtml && !body.contains("<rss", ignoreCase = true) && !body.contains("<feed", ignoreCase = true)) {
                    val alternateUrl = LydraRssResolver.extractRssFromHtml(body, finalUrl)
                    if (alternateUrl.isNotBlank() && alternateUrl != sanitizedFeedUrl) {
                        Log.d("LydraCast_RSS", "Feed HTML redirecionado para RSS extraído: $alternateUrl")
                        LydraRssResolver.cacheResolvedUrl(sanitizedFeedUrl, alternateUrl)
                        return fetchRssXml(alternateUrl, depth + 1)
                    }
                    Log.w("LydraCast_RSS", "Documento HTML não-XML retornado para $sanitizedFeedUrl")
                    return ""
                }

                return body
            }
        } catch (e: Exception) {
            Log.w("LydraCast_RSS", "Erro de rede ao descarregar XML de $sanitizedFeedUrl: ${e.message}")
        }
        return ""
    }

    suspend fun findAlternateFeedViaApple(
        podcastName: String,
        author: String,
        excludedUrl: String
    ): String {
        return try {
            val candidates = ApplePodcastClient.searchMultiRegion(podcastName, limitPerRegion = 5)
            val normalizedTarget = podcastName.lowercase().replace(Regex("[^a-z0-9]"), "")
            val normalizedAuthor = author.lowercase().replace(Regex("[^a-z0-9]"), "")

            val match = candidates.firstOrNull { candidate ->
                val feed = UrlSanitizer.sanitizeUrl(candidate.feedUrl)
                if (feed.isBlank() || feed == excludedUrl) return@firstOrNull false
                val colNorm = candidate.collectionName.orEmpty().lowercase().replace(Regex("[^a-z0-9]"), "")
                val artNorm = candidate.artistName.orEmpty().lowercase().replace(Regex("[^a-z0-9]"), "")
                (normalizedTarget.isNotBlank() && (colNorm.contains(normalizedTarget) || normalizedTarget.contains(colNorm))) ||
                    (normalizedAuthor.isNotBlank() && (artNorm.contains(normalizedAuthor) || normalizedAuthor.contains(artNorm)))
            }
            UrlSanitizer.sanitizeUrl(match?.feedUrl)
        } catch (_: Exception) {
            ""
        }
    }

    fun parseCsvToItems(csvText: String, defaultRegion: String = ""): List<CuratedFeedItem> {
        val rows = parseCsvRows(csvText)
        if (rows.isEmpty()) return emptyList()

        val headerRow = rows.first()
        val headerMap = headerRow.mapIndexed { index, name ->
            name.trim().lowercase().replace("_", "") to index
        }.toMap()

        val categoryKeyIdx = headerMap["categorykey"] ?: 1
        val categoryNameIdx = headerMap["categoryname"] ?: 2
        val podcastNameIdx = headerMap["podcastname"] ?: 3
        val authorIdx = headerMap["author"] ?: 4
        val sectionPlacementIdx = headerMap["sectionplacement"] ?: 5
        val rssUrlIdx = headerMap["rssurl"] ?: 6
        val imageUrlIdx = headerMap["imageurl"] ?: headerMap["image"] ?: 7
        val regionIdx = headerMap["region"] ?: headerMap["regiao"]

        val result = mutableListOf<CuratedFeedItem>()

        for (i in 1 until rows.size) {
            runCatching {
                val row = rows[i]
                if (row.isEmpty() || row.all { it.isBlank() }) return@runCatching

                val rawRssUrl = row.getOrNull(rssUrlIdx)?.trim().orEmpty()
                val rssUrl = UrlSanitizer.sanitizeUrl(rawRssUrl)
                if (rssUrl.isBlank()) return@runCatching

                val rawImageUrl = row.getOrNull(imageUrlIdx)?.trim().orEmpty()
                val imageUrl = UrlSanitizer.sanitizeUrl(rawImageUrl)

                val categoryKey = row.getOrNull(categoryKeyIdx)?.trim().orEmpty().ifBlank { "geral" }
                val categoryName = row.getOrNull(categoryNameIdx)?.trim().orEmpty().ifBlank { "Geral" }
                val podcastName = row.getOrNull(podcastNameIdx)?.trim().orEmpty().ifBlank { "Podcast" }
                val author = row.getOrNull(authorIdx)?.trim().orEmpty().ifBlank { "Autor" }
                val sectionPlacement = row.getOrNull(sectionPlacementIdx)?.trim().orEmpty().ifBlank { "curadoria" }
                val rawRegion = regionIdx?.let { row.getOrNull(it) }.orEmpty()
                val normalizedRegion = DiscoveryRegion.toSpecificCode(rawRegion)
                    .ifBlank { DiscoveryRegion.toSpecificCode(defaultRegion) }

                result.add(
                    CuratedFeedItem(
                        categoryKey = categoryKey,
                        categoryName = categoryName,
                        podcastName = podcastName,
                        author = author,
                        sectionPlacement = sectionPlacement,
                        rssUrl = rssUrl,
                        imageUrl = imageUrl,
                        region = normalizedRegion
                    )
                )
            }.onFailure { e ->
                Log.w(TAG, "Linha $i inválida no CSV ignorada: ${e.message}")
            }
        }

        return result
    }

    private fun parseCsvRows(csvText: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = csvText.length

        while (i < len) {
            val c = csvText[i]

            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < len && csvText[i + 1] == '"') {
                        currentField.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    currentRow.add(currentField.toString())
                    currentField.setLength(0)
                }
                (c == '\r' || c == '\n') && !inQuotes -> {
                    if (c == '\r' && i + 1 < len && csvText[i + 1] == '\n') {
                        i++
                    }
                    currentRow.add(currentField.toString())
                    currentField.setLength(0)
                    if (currentRow.isNotEmpty() && currentRow.any { it.isNotBlank() }) {
                        rows.add(ArrayList(currentRow))
                    }
                    currentRow.clear()
                }
                else -> {
                    currentField.append(c)
                }
            }
            i++
        }

        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            if (currentRow.any { it.isNotBlank() }) {
                rows.add(currentRow)
            }
        }

        return rows
    }
}
