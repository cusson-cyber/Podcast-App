package com.example.data.repository

import android.content.SharedPreferences
import android.util.Log
import com.example.data.api.ApplePodcastClient
import com.example.data.api.ApplePodcastResult
import com.example.data.database.EpisodeDao
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastChannelDao
import com.example.data.rss.RssParser
import com.example.data.rss.UrlSanitizer
import com.example.feature.foryou.RecommendationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal object CastDiscoverSyncHelper {
    private const val CACHE_TTL_MS = 24 * 60 * 60 * 1000L

    suspend fun syncDiscoverData(
        forceRefresh: Boolean,
        syncMutex: Mutex,
        prefs: SharedPreferences,
        podcastChannelDao: PodcastChannelDao,
        onSeedFallback: suspend () -> Unit
    ) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val lastSyncTime = prefs.getLong("last_discover_sync_timestamp", 0L)
            val now = System.currentTimeMillis()
            val existingChannels = podcastChannelDao.getAllChannels().firstOrNull() ?: emptyList()

            if (!forceRefresh && existingChannels.isNotEmpty() && (now - lastSyncTime < CACHE_TTL_MS)) {
                Log.d("CastRepository", "Using cached discover data (${existingChannels.size} channels)")
                return@withContext
            }

            try {
                Log.d("CastRepository", "Syncing discover data from Apple Podcasts API...")
                val searchTerms = listOf(
                    "podcast", "noticias", "tecnologia", "geopolitica", "ciencia",
                    "historia", "filosofia", "negocios", "saude", "direito",
                    "sustentabilidade", "educacao", "futurismo", "urbanismo", "arte"
                )

                val rawResults = mutableListOf<ApplePodcastResult>()
                searchTerms.chunked(3).forEach { batch ->
                    coroutineScope {
                        val batchResults = batch.map { term ->
                            async {
                                try {
                                    ApplePodcastClient.searchMultiRegion(term, limitPerRegion = 40)
                                } catch (e: Exception) {
                                    Log.w("CastRepository", "Failed to search for term: $batch", e)
                                    emptyList<ApplePodcastResult>()
                                }
                            }
                        }.awaitAll().flatten()
                        rawResults.addAll(batchResults)
                    }
                }

                val distinctResults = rawResults.distinctBy {
                    if (it.feedUrl.isNullOrBlank()) it.trackId.toString() else it.feedUrl
                }
                Log.d("CastRepository", "Found ${distinctResults.size} distinct results from API")

                val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }

                val channelsToUpsert = distinctResults.mapNotNull { result ->
                    if (result.feedUrl.isNullOrBlank()) return@mapNotNull null
                    val safeCollectionName = result.collectionName.orEmpty()
                    val safeTrackName = result.trackName.orEmpty()
                    val safeArtistName = result.artistName.orEmpty()
                    if (!RecommendationEngine.isValidBaseContent(result.artworkUrl, safeCollectionName) &&
                        distinctResults.size > 20
                    ) {
                        return@mapNotNull null
                    }

                    val score = RecommendationEngine.calculateAuthorityScore(
                        result.feedUrl,
                        safeArtistName,
                        safeCollectionName
                    )
                    val cleanDesc = RecommendationEngine.cleanHtmlAndTruncate(safeCollectionName, 200)
                    val pubDateMs = runCatching {
                        result.releaseDate?.let { isoFormat.parse(it)?.time } ?: 0L
                    }.getOrDefault(0L)
                    val existingChannel = existingChannels.find { it.feedUrl == result.feedUrl }

                    PodcastChannel(
                        feedUrl = result.feedUrl,
                        channelId = result.trackId.toString(),
                        title = safeTrackName.ifBlank { safeCollectionName },
                        description = cleanDesc,
                        imageUrl = result.artworkUrl ?: "",
                        rssImageUrl = result.artworkUrl ?: "",
                        category = mapGenre(result.primaryGenreName),
                        isSubscribed = existingChannel?.isSubscribed ?: false,
                        region = mapRegion(result.country, safeArtistName),
                        language = mapLanguage(result.country),
                        duration = "Média",
                        authorityScore = score,
                        lastUpdatedTimestamp = now,
                        lastEpisodePubDateMs = pubDateMs
                    )
                }

                Log.d("CastRepository", "Upserting ${channelsToUpsert.size} channels to database")
                if (channelsToUpsert.isNotEmpty()) {
                    podcastChannelDao.upsertChannels(channelsToUpsert)
                    prefs.edit().putLong("last_discover_sync_timestamp", now).apply()
                } else if (existingChannels.isEmpty()) {
                    Log.w("CastRepository", "No channels found from API and DB is empty. Seeding fallback.")
                    onSeedFallback()
                }
            } catch (e: Exception) {
                Log.e("CastRepository", "Critical failure during discover sync", e)
            }
        }
    }

    suspend fun fetchPodcastsByCategory(
        category: String,
        remoteConfigRepository: RemoteConfigRepository,
        rssParser: RssParser,
        episodeDao: EpisodeDao
    ) {
        if (category == "Todos" || category.isBlank()) return

        withContext(Dispatchers.IO) {
            try {
                val categoryId = category.lowercase().replace(" ", "").replace("&", "e")
                val curatedUrls = remoteConfigRepository.getRssUrlsForCategory(categoryId).first()

                if (curatedUrls.isNotEmpty()) {
                    coroutineScope {
                        curatedUrls.map { url ->
                            async {
                                val episodes = CastRssSyncHelper.fetchAndParseRssFeed(
                                    rssParser = rssParser,
                                    feedUrl = url,
                                    topic = category,
                                    defaultCreator = "Curadoria",
                                    fallbackImage = ""
                                )
                                if (episodes.isNotEmpty()) {
                                    episodeDao.insertEpisodes(episodes)
                                }
                            }
                        }.awaitAll()
                    }
                }

                val results = ApplePodcastClient.searchMultiRegion(category, limitPerRegion = 50)
                val feedUrls = results.mapNotNull { it.feedUrl }.distinct().take(10)

                coroutineScope {
                    feedUrls.map { feedUrl ->
                        async {
                            val match = results.find { it.feedUrl == feedUrl }
                            val episodes = CastRssSyncHelper.fetchAndParseRssFeed(
                                rssParser = rssParser,
                                feedUrl = feedUrl,
                                topic = category,
                                defaultCreator = match?.artistName ?: "Emissora",
                                fallbackImage = match?.artworkUrl ?: ""
                            )
                            if (episodes.isNotEmpty()) {
                                val validEpisodes = episodes.filter {
                                    RecommendationEngine.isValidBaseContent(it.creatorAvatar, it.description)
                                }
                                episodeDao.insertEpisodes(validEpisodes)
                            }
                        }
                    }.awaitAll()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    suspend fun enrichChannelMetadataIfNeeded(
        feedUrl: String,
        podcastChannelDao: PodcastChannelDao,
        fetchFromRss: suspend (String) -> PodcastChannel?
    ): PodcastChannel? = withContext(Dispatchers.IO) {
        val current = podcastChannelDao.getChannelByUrl(feedUrl) ?: return@withContext null
        if (current.displayImageUrl.isNotBlank()) return@withContext current

        val fetched = fetchFromRss(feedUrl)
        if (fetched != null && fetched.displayImageUrl.isNotBlank()) {
            val updated = current.copy(
                title = if (current.title.isBlank() || current.title == "Podcast" || current.title == "Podcast RSS") fetched.title else current.title,
                description = if (current.description.isBlank()) fetched.description else current.description,
                rssImageUrl = fetched.displayImageUrl,
                isSubscribed = current.isSubscribed,
                lastUpdatedTimestamp = System.currentTimeMillis()
            )
            podcastChannelDao.upsertChannel(updated)
            return@withContext updated
        }

        if (current.title.isNotBlank() && current.title != "Podcast") {
            val appleArtwork = runCatching {
                val results = ApplePodcastClient.searchMultiRegion(current.title, limitPerRegion = 3)
                val exactFeedMatch = results.firstOrNull {
                    UrlSanitizer.sanitizeUrl(it.feedUrl).equals(feedUrl, ignoreCase = true)
                }
                val nameMatch = exactFeedMatch ?: results.firstOrNull {
                    val col = it.collectionName.orEmpty()
                    col.isNotBlank() && (col.contains(current.title, ignoreCase = true) ||
                        current.title.contains(col, ignoreCase = true))
                }
                UrlSanitizer.sanitizeUrl(nameMatch?.artworkUrl)
            }.getOrNull().orEmpty()

            if (appleArtwork.isNotBlank()) {
                val updated = current.copy(
                    rssImageUrl = appleArtwork,
                    lastUpdatedTimestamp = System.currentTimeMillis()
                )
                podcastChannelDao.upsertChannel(updated)
                return@withContext updated
            }
        }
        current
    }

    private fun mapRegion(country: String?, artistName: String): String = when (country?.uppercase()) {
        "PT" -> "Portugal"
        "BR" -> "Brasil"
        "AO" -> "África/PALOP"
        "US", "GB" -> "Internacional"
        else -> if (artistName.contains("RTP", true) || artistName.contains("SIC", true) || artistName.contains("Renascença", true)) {
            "Portugal"
        } else {
            "Brasil"
        }
    }

    private fun mapLanguage(country: String?): String = when (country?.uppercase()) {
        "US", "GB" -> "Inglês"
        "FR" -> "Francês"
        else -> "Português"
    }

    private fun mapGenre(primaryGenreName: String?): String = when (primaryGenreName) {
        "News" -> "Notícias"
        "Technology" -> "Tecnologia"
        "Business" -> "Negócios"
        "Education" -> "Educação"
        "Comedy" -> "Comédia"
        "Science" -> "Ciência"
        "Health & Fitness" -> "Saúde & Bem-Estar"
        "Society & Culture" -> "Sociedade & Cultura"
        "Music" -> "Música"
        "Sports" -> "Desporto"
        "True Crime" -> "True Crime"
        "TV & Film" -> "Cinema & Séries"
        "History" -> "História"
        "Religion & Spirituality" -> "Religião & Espiritualidade"
        "Kids & Family" -> "Família & Crianças"
        "Arts" -> "Artes"
        "Fiction" -> "Ficção"
        "Government" -> "Geopolítica"
        "Leisure" -> "Lazer"
        "Books" -> "Livros"
        else -> primaryGenreName ?: "Geral"
    }
}
