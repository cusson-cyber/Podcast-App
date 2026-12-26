package com.example.data.rss

import android.util.Log
import com.example.data.network.NetworkClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.jsoup.Jsoup
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolvedor e extrator automático de links RSS a partir de URLs do Anchor.fm/Spotify, Castnews,
 * diretórios de podcasts e páginas HTML comuns.
 */
object LydraRssResolver {
    private const val TAG = "LydraRssResolver"

    // Cache em memória para evitar re-scraping no mesmo ciclo de vida do app
    private val resolvedCache = ConcurrentHashMap<String, String>()

    private val ANCHOR_REGEX = Regex("""anchor\.fm/s/([a-zA-Z0-9]+)""", RegexOption.IGNORE_CASE)

    /**
     * Resolve uma URL (seja XML direto, link do Anchor/Spotify, ou página do Castnews/diretórios)
     * para uma URL direta e funcional de feed RSS XML.
     */
    suspend fun resolveRssUrl(originalUrl: String): String = withContext(Dispatchers.IO) {
        val trimmedOriginal = originalUrl.trim()
        if (trimmedOriginal.isBlank()) return@withContext ""

        val appleCollectionId = com.example.data.api.AppleIdAndUrlHelper.extractAppleCollectionId(trimmedOriginal)
        if (appleCollectionId != null) {
            val appleCacheKey = "apple_col_$appleCollectionId"
            resolvedCache[appleCacheKey]?.let { cached ->
                if (cached.isNotBlank()) return@withContext cached
            }
            val lookedUp = runCatching {
                com.example.data.api.AppleIdAndUrlHelper.lookupShowByCollectionId(appleCollectionId)
            }.getOrNull()
            val resolvedFeed = com.example.data.api.AppleDirectorySearchDataSource
                .sanitizeHttpUrl(lookedUp?.feedUrl)
            if (resolvedFeed.isNotBlank()) {
                resolvedCache[appleCacheKey] = resolvedFeed
                return@withContext resolvedFeed
            }
        }

        val cleanUrl = UrlSanitizer.sanitizeUrl(trimmedOriginal)
        if (cleanUrl.isBlank()) return@withContext ""

        // 1. Verifica cache em memória
        resolvedCache[cleanUrl]?.let { cachedUrl ->
            Log.d(TAG, "URL resolvida obtida da cache para $cleanUrl: $cachedUrl")
            return@withContext cachedUrl
        }

        // 2. Resolução Direta para Feeds Anchor.fm / Spotify for Podcasters
        val anchorMatch = ANCHOR_REGEX.find(cleanUrl)
        if (anchorMatch != null) {
            val anchorId = anchorMatch.groupValues[1]
            val directAnchorApiUrl = "https://anchor.fm/api/v3/podcasts/$anchorId/rss"
            Log.d(TAG, "Link Anchor.fm detectado e convertido: $cleanUrl -> $directAnchorApiUrl")
            resolvedCache[cleanUrl] = directAnchorApiUrl
            return@withContext directAnchorApiUrl
        }

        // 3. Se for um link direto óbvio de XML/RSS
        if (isDirectXmlUrl(cleanUrl)) {
            resolvedCache[cleanUrl] = cleanUrl
            return@withContext cleanUrl
        }

        runCatching {
            val request = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36")
                .header("Accept", "text/html, application/xhtml+xml, application/xml, application/rss+xml, */*")
                .build()

            NetworkClient.executeWithRetry(request).use { response ->
                val finalResponseUrl = response.request.url.toString()
                val contentType = response.body?.contentType()?.toString()?.lowercase().orEmpty()
                val bodyText = response.body?.string().orEmpty()

                // Se a resposta redirecionou para um link do Anchor
                val finalAnchorMatch = ANCHOR_REGEX.find(finalResponseUrl)
                if (finalAnchorMatch != null) {
                    val anchorId = finalAnchorMatch.groupValues[1]
                    val directAnchorApiUrl = "https://anchor.fm/api/v3/podcasts/$anchorId/rss"
                    resolvedCache[cleanUrl] = directAnchorApiUrl
                    return@use directAnchorApiUrl
                }

                // Se o cabeçalho indica XML direto ou o corpo começa com tags XML
                if (contentType.contains("xml") || contentType.contains("rss") || isXmlContent(bodyText)) {
                    val resolved = UrlSanitizer.sanitizeUrl(finalResponseUrl)
                    resolvedCache[cleanUrl] = resolved
                    return@use resolved
                }

                // Se for página HTML (como Castnews Index, Spotify Web ou agregador)
                if (contentType.contains("html") || bodyText.contains("<html", ignoreCase = true)) {
                    val extractedRss = extractRssFromHtml(bodyText, finalResponseUrl)
                    if (extractedRss.isNotBlank()) {
                        Log.d(TAG, "RSS extraído com sucesso de HTML ($cleanUrl) -> $extractedRss")
                        resolvedCache[cleanUrl] = extractedRss
                        return@use extractedRss
                    }
                }

                // Fallback: se não encontrou em HTML, assume a própria URL
                resolvedCache[cleanUrl] = cleanUrl
                cleanUrl
            }
        }.getOrElse { e ->
            Log.w(TAG, "Não foi possível extrair o RSS de: $cleanUrl (${e.message})")
            cleanUrl
        }
    }

    private fun isDirectXmlUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.endsWith(".xml") ||
                lower.endsWith(".rss") ||
                lower.contains("/feed/") ||
                lower.contains("/podcast/rss") ||
                lower.contains("feeds.simplecast.com") ||
                lower.contains("rss.com") ||
                lower.contains("megaphone.fm") ||
                lower.contains("omny.fm")
    }

    internal fun isXmlContent(content: String): Boolean {
        val trimmed = content.trim().trim('\uFEFF').replace("\u200B", "")
        return (trimmed.startsWith("<?xml") || trimmed.startsWith("<rss") || trimmed.startsWith("<feed"))
    }

    internal fun extractRssFromHtml(html: String, baseUrl: String): String {
        return runCatching {
            val doc = Jsoup.parse(html, baseUrl)

            // 1. Tag <link rel="alternate" type="application/rss+xml" href="...">
            val alternateRss = doc.select("link[rel=alternate][type=application/rss+xml]").firstOrNull()?.attr("abs:href")
                ?: doc.select("link[rel=alternate][type=application/atom+xml]").firstOrNull()?.attr("abs:href")
                ?: doc.select("link[rel=alternate][href$=.xml]").firstOrNull()?.attr("abs:href")
                ?: doc.select("link[rel=alternate][href$=.rss]").firstOrNull()?.attr("abs:href")

            if (!alternateRss.isNullOrBlank()) {
                return UrlSanitizer.sanitizeUrl(alternateRss)
            }

            // 2. Elementos específicos de diretórios/Castnews Index ou botões de RSS
            val castnewsOrDirectoryLink = doc.select("a[href*=rss], a[href*=/feed], a[href*=.xml], a[href*=anchor.fm], a[href*=simplecast.com], a[href*=spotify.com/podcasters], a[href*=megaphone.fm], a[href*=omny.fm], a[href*=libsyn.com], a[href*=buzzsprout.com], a[href*=podbean.com]").firstOrNull()?.attr("abs:href")

            if (!castnewsOrDirectoryLink.isNullOrBlank()) {
                val clean = UrlSanitizer.sanitizeUrl(castnewsOrDirectoryLink)
                val anchorMatch = ANCHOR_REGEX.find(clean)
                if (anchorMatch != null) {
                    val anchorId = anchorMatch.groupValues[1]
                    return "https://anchor.fm/api/v3/podcasts/$anchorId/rss"
                }
                return clean
            }

            // 3. Fallback generic anchor tag with "rss" or "xml"
            val anyRssAnchor = doc.select("a[href]").map { it.attr("abs:href") }.firstOrNull {
                (it.contains("rss", ignoreCase = true) || it.contains("feed", ignoreCase = true) || it.endsWith(".xml", ignoreCase = true)) &&
                        !it.contains("facebook.com") && !it.contains("twitter.com") && !it.contains("instagram.com")
            }

            if (!anyRssAnchor.isNullOrBlank()) {
                return UrlSanitizer.sanitizeUrl(anyRssAnchor)
            }

            ""
        }.getOrDefault("")
    }

    fun cacheResolvedUrl(originalUrl: String, resolvedUrl: String) {
        val cleanOrig = UrlSanitizer.sanitizeUrl(originalUrl)
        val cleanResolved = UrlSanitizer.sanitizeUrl(resolvedUrl)
        if (cleanOrig.isNotBlank() && cleanResolved.isNotBlank()) {
            resolvedCache[cleanOrig] = cleanResolved
        }
    }

    fun clearCache() {
        resolvedCache.clear()
    }
}
