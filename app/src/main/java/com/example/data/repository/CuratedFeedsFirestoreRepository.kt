package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.database.PodcastChannel
import com.example.data.model.CuratedFeedItem
import com.example.data.rss.UrlSanitizer
import com.example.feature.discover.DiscoveryRegion
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class CachedRegionFeeds(
    val items: List<CuratedFeedItem> = emptyList(),
    val fetchedAtMs: Long = 0L
)

/**
 * Loads curated podcasts from Cloud Firestore `curated_rss_feeds` filtered by `region`
 * (`BR`, `PT`, `EN`, `FR`), with deterministic round-robin mixing for `ALL` ("Todas")
 * and per-region local caching (memory + SharedPreferences) to reduce Firestore reads.
 */
class CuratedFeedsFirestoreRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val memoryCache = mutableMapOf<String, CachedRegionFeeds>()

    private val firestore: FirebaseFirestore? by lazy {
        try {
            val dbId = appContext.getString(R.string.firestore_database_id)
            if (dbId.isNotBlank()) FirebaseFirestore.getInstance(dbId) else FirebaseFirestore.getInstance()
        } catch (e: Exception) {
            Log.w(TAG, "Firestore instance unavailable: ${e.message}")
            runCatching { FirebaseFirestore.getInstance() }.getOrNull()
        }
    }

    fun getCached(region: DiscoveryRegion): List<CuratedFeedItem> {
        val cached = readCacheEntry(region) ?: return emptyList()
        return if (region == DiscoveryRegion.ALL) {
            DiscoveryRegion.interleaveByRegion(cached.items, { it.region }, { it.rssUrl })
        } else {
            cached.items
        }
    }

    suspend fun fetchByRegion(
        region: DiscoveryRegion,
        forceRefresh: Boolean = false
    ): List<CuratedFeedItem> = withContext(Dispatchers.IO) {
        val cached = readCacheEntry(region)
        if (!forceRefresh && cached != null && cached.items.isNotEmpty() &&
            (System.currentTimeMillis() - cached.fetchedAtMs) < CACHE_TTL_MS
        ) {
            return@withContext if (region == DiscoveryRegion.ALL) {
                DiscoveryRegion.interleaveByRegion(cached.items, { it.region }, { it.rssUrl })
            } else {
                cached.items
            }
        }

        val db = firestore ?: return@withContext cached?.items.orEmpty()
        try {
            val col = db.collection(COLLECTION_NAME)
            val snapshot = if (region == DiscoveryRegion.ALL) {
                col.get().await()
            } else {
                col.whereEqualTo("region", region.code).get().await()
            }

            val parsed = snapshot.documents.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                parseDocumentToItem(
                    data,
                    fallbackRegion = if (region == DiscoveryRegion.ALL) "" else region.code
                )
            }

            if (parsed.isNotEmpty()) {
                val prepared = if (region == DiscoveryRegion.ALL) {
                    DiscoveryRegion.interleaveByRegion(parsed, { it.region }, { it.rssUrl })
                } else {
                    parsed
                }
                writeCacheEntry(region, prepared)
                return@withContext prepared
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query curated_rss_feeds for region=${region.code}: ${e.message}")
        }

        return@withContext cached?.items.orEmpty()
    }

    private fun parseDocumentToItem(
        data: Map<String, Any>,
        fallbackRegion: String
    ): CuratedFeedItem? {
        val rawUrl = (data["feedUrl"] ?: data["rssUrl"] ?: "").toString().trim()
        val rssUrl = UrlSanitizer.sanitizeUrl(rawUrl)
        if (rssUrl.isBlank()) return null

        val title = (data["title"] ?: data["podcastName"] ?: "").toString().trim()
        if (title.isBlank()) return null

        val categoryName = (data["categoryName"] ?: data["category"] ?: "Geral")
            .toString().trim().ifBlank { "Geral" }
        val categoryKey = (data["categoryKey"] ?: "").toString().trim().ifBlank {
            categoryName.lowercase().replace(Regex("[^a-z0-9]+"), "_")
        }
        val sectionPlacement = (data["sectionPlacement"] ?: data["zones"] ?: "curadoria")
            .toString().trim().ifBlank { "curadoria" }
        val author = (data["author"] ?: title).toString().trim().ifBlank { title }
        val rawImg = (data["imageUrl"] ?: data["image"] ?: "").toString().trim()
        val imageUrl = UrlSanitizer.sanitizeUrl(rawImg)
        val regionRaw = (data["region"] ?: data["country"] ?: data["language"] ?: fallbackRegion).toString()
        val normalizedRegion = DiscoveryRegion.toSpecificCode(regionRaw).ifBlank { fallbackRegion }

        return CuratedFeedItem(
            categoryKey = categoryKey,
            categoryName = categoryName,
            podcastName = title,
            author = author,
            sectionPlacement = sectionPlacement,
            rssUrl = rssUrl,
            imageUrl = imageUrl,
            region = normalizedRegion
        )
    }

    private fun readCacheEntry(region: DiscoveryRegion): CachedRegionFeeds? {
        synchronized(memoryCache) {
            memoryCache[region.code]?.let { return it }
        }
        val raw = prefs.getString(cacheKey(region), null) ?: return null
        return runCatching {
            json.decodeFromString<CachedRegionFeeds>(raw).also {
                synchronized(memoryCache) { memoryCache[region.code] = it }
            }
        }.getOrNull()
    }

    private fun writeCacheEntry(region: DiscoveryRegion, items: List<CuratedFeedItem>) {
        val entry = CachedRegionFeeds(items = items, fetchedAtMs = System.currentTimeMillis())
        synchronized(memoryCache) { memoryCache[region.code] = entry }
        runCatching {
            prefs.edit().putString(cacheKey(region), json.encodeToString(entry)).apply()
        }
    }

    private fun cacheKey(region: DiscoveryRegion): String = "region_${region.code}"

    companion object {
        private const val TAG = "CuratedFeedsFirestore"
        private const val COLLECTION_NAME = "curated_rss_feeds"
        private const val CACHE_PREFS = "lydra_curated_region_cache_v1"
        private const val CACHE_TTL_MS = 30 * 60 * 1000L

        fun toPodcastChannel(item: CuratedFeedItem): PodcastChannel {
            val cleanUrl = UrlSanitizer.sanitizeUrl(item.rssUrl)
            val regionCode = DiscoveryRegion.toSpecificCode(item.region)
            return PodcastChannel(
                feedUrl = cleanUrl,
                channelId = "lydra_${cleanUrl.hashCode()}",
                title = item.podcastName.ifBlank { "Podcast" },
                description = "Por ${item.author}",
                imageUrl = UrlSanitizer.sanitizeUrl(item.imageUrl),
                category = item.categoryName.ifBlank { "Geral" },
                isSubscribed = false,
                region = regionCode.ifBlank { DiscoveryRegion.toDisplayCountry(item.region) },
                language = DiscoveryRegion.toDefaultLanguage(regionCode),
                duration = "Longa",
                authorityScore = 170
            )
        }

        @Volatile
        private var INSTANCE: CuratedFeedsFirestoreRepository? = null

        fun getInstance(context: Context): CuratedFeedsFirestoreRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: CuratedFeedsFirestoreRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
