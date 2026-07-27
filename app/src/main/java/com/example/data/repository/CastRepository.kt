package com.example.data.repository

import android.content.Context
import com.example.data.api.GeminiClient
import com.example.data.database.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

class CastRepository(context: Context) {
    private val db = AppDatabase.getDatabase(context)
    private val episodeDao = db.episodeDao()
    private val playlistDao = db.playlistDao()
    private val userStatsDao = db.userStatsDao()
    private val creatorPerformanceDao = db.creatorPerformanceDao()
    private val podcastChannelDao = db.podcastChannelDao()

    val allEpisodes: Flow<List<PodcastEpisode>> = episodeDao.getAllEpisodes()
    val offlineEpisodes: Flow<List<PodcastEpisode>> = episodeDao.getOfflineEpisodes()
    val allPlaylists: Flow<List<Playlist>> = playlistDao.getAllPlaylists()
    val userStats: Flow<UserStats?> = userStatsDao.getUserStats()
    val allCreatorMetrics: Flow<List<CreatorPerformance>> = creatorPerformanceDao.getAllCreatorMetrics()
    val allSubscribedChannels: Flow<List<PodcastChannel>> = podcastChannelDao.getAllSubscribedChannels()

    suspend fun checkAndSeedDatabase() {
        episodeDao.deleteOldMockEpisodes()
        // Delete any existing static/pre-defined episodes to start fresh and purely dynamic
        val allEp = episodeDao.getAllEpisodes().firstOrNull() ?: emptyList()
        val staticEpisodes = allEp.filter { it.id.startsWith("seed_") || it.id.startsWith("real_br_") || it.id.startsWith("ai_gen_") }
        if (staticEpisodes.isNotEmpty()) {
            for (st in staticEpisodes) {
                episodeDao.deleteEpisode(st)
            }
        }

        // Seeding exactly 7 fantastic and renowned episodes in Portuguese automatically
        val freshEpisodes = episodeDao.getAllEpisodes().firstOrNull() ?: emptyList()
        if (freshEpisodes.size < 7) {
            val dynamicSeedEpisodes = GeminiClient.generateInitialEpisodes()
            episodeDao.insertEpisodes(dynamicSeedEpisodes)
        }

        val userStatsExist = userStatsDao.getUserStats().firstOrNull()
        if (userStatsExist == null) {
            userStatsDao.insertOrUpdateUserStats(UserStats())
        }

        val creatorMetrics = creatorPerformanceDao.getAllCreatorMetrics().firstOrNull()
        if (creatorMetrics.isNullOrEmpty()) {
            val seedCreators = listOf(
                CreatorPerformance("Jovem Nerd", "Jovem Nerd", 2500000, 0.94f, 550, 4500, 125000),
                CreatorPerformance("Alura", "Alura", 3200000, 0.96f, 850, 6200, 210000),
                CreatorPerformance("Os Sócios", "Os Sócios", 1800000, 0.91f, 420, 3800, 95000),
                CreatorPerformance("Mamilos", "Mamilos", 1400000, 0.89f, 310, 2800, 75000)
            )
            for (creator in seedCreators) {
                creatorPerformanceDao.insertCreatorMetrics(creator)
            }
        }

        // Asynchronously synchronize database with the live public RSS feeds and Apple Podcasts repository
        CoroutineScope(Dispatchers.IO).launch {
            try {
                syncEpisodesFromPublicRss()
                syncEpisodesFromApplePodcasts()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    suspend fun syncEpisodesFromPublicRss() {
        data class RssFeedItem(val url: String, val topic: String, val creator: String, val language: String)

        val rssFeeds = listOf(
            // FONTES DE PORTUGAL (SIC, Rádio Renascença / Popcasts, Observador, RTP, TSF)
            RssFeedItem("https://rr.pt/rss/podcasts/tag/4150.xml", "Notícias", "Rádio Renascença - Popcasts (PT)", "Português"),
            RssFeedItem("https://rr.sapo.pt/rss/podcasts", "Notícias", "Rádio Renascença (PT)", "Português"),
            RssFeedItem("https://observador.pt/podcasts/feed/", "Notícias", "Observador (PT)", "Português"),
            RssFeedItem("https://feed.podbean.com/sicpodcasts/feed.xml", "Notícias", "SIC Podcasts (PT)", "Português"),
            RssFeedItem("https://www.rtp.pt/play/podcasts/feed", "Cultura", "RTP Play (PT)", "Português"),
            RssFeedItem("https://www.tsf.pt/rss/podcasts.xml", "Notícias", "TSF Rádio Notícias (PT)", "Português"),
            RssFeedItem("https://feed.podbean.com/eorestehistoria/feed.xml", "História", "E o Resto é História - Observador (PT)", "Português"),

            // PREGAÇÃO & ESPIRITUALIDADE & RELIGIÃO
            RssFeedItem("https://feed.podbean.com/pregacoes/feed.xml", "Pregação", "Pregações & Palavra Viva", "Português"),
            RssFeedItem("https://feeds.feedburner.com/ipb-pregacoes", "Pregação", "Sermões & Teologia", "Português"),

            // MÚSICA & EXPRESSÃO ARTÍSTICA
            RssFeedItem("https://feed.podbean.com/altafidelidade/feed.xml", "Música", "Alta Fidelidade - Música", "Português"),

            // SEXUALIDADE & RELAÇÕES & BEM-ESTAR
            RssFeedItem("https://www.b9.com.br/show/mamilos/feed/", "Sexualidade", "Mamilos", "Português"),
            RssFeedItem("https://feeds.acast.com/public/shows/transfert", "Sexualidade", "Transfert", "Francês"),

            // PROGRAMAÇÃO, ENGENHARIA E TECNOLOGIA
            RssFeedItem("https://www.hipsters.tech/feed/podcast/", "Programação", "Hipsters Ponto Tech", "Português"),
            RssFeedItem("https://feeds.feedburner.com/loopmatinal", "Tecnologia", "Loop Matinal", "Português"),
            
            // FILOSOFIA E HUMANIDADES
            RssFeedItem("https://lexfridman.com/feed/podcast/", "Filosofia", "Lex Fridman Podcast", "Inglês"),
            RssFeedItem("https://feeds.acast.com/public/shows/chosesasavoir", "Filosofia", "Choses à Savoir", "Francês"),

            // LEITURA, CULTURA E LITERATURA
            RssFeedItem("https://www.resumocast.com.br/feed/", "Leitura", "ResumoCast", "Português"),
            RssFeedItem("https://jovemnerd.com.br/feed-nerdcast/", "Cultura", "NerdCast", "Português"),

            // POLÍTICA E GEOPOLÍTICA
            RssFeedItem("https://feed.podbean.com/xadrezverbal/feed.xml", "Política", "Xadrez Verbal", "Português"),
            RssFeedItem("https://feeds.simplecast.com/54nAGOUm", "Política", "The Daily NYT", "Inglês"),
            RssFeedItem("https://www.rfi.fr/fr/podcasts/grand-reportage/podcast", "Geopolítica", "Grand Reportage RFI", "Francês"),

            // NOTÍCIAS E ATUALIDADES
            RssFeedItem("https://g1.globo.com/podcast/o-assunto/feed/podcast.xml", "Notícias", "O Assunto", "Português"),

            // CIÊNCIA E EDUCAÇÃO
            RssFeedItem("https://feeds.simplecast.com/EYLGVJgV", "Ciência", "Science Friday", "Inglês"),
            RssFeedItem("https://astronomycast.libsyn.com/rss", "Astronomia", "Astronomy Cast", "Inglês"),
            RssFeedItem("https://www.ted.com/talks/rss", "Educação", "TED Talks Daily", "Inglês")
        )
        
        for (item in rssFeeds) {
            val rssEpisodes = fetchAndParseRssFeed(
                feedUrl = item.url,
                topic = item.topic,
                defaultCreator = item.creator,
                fallbackImage = "https://images.unsplash.com/photo-1475721027785-f74eccf877e2?auto=format&fit=crop&w=300&q=80",
                language = item.language
            )
            if (rssEpisodes.isNotEmpty()) {
                episodeDao.insertEpisodes(rssEpisodes)
            }
        }
    }

    private suspend fun fetchAndParseRssFeed(
        feedUrl: String,
        topic: String,
        defaultCreator: String,
        fallbackImage: String,
        language: String = "Português"
    ): List<PodcastEpisode> {
        return withContext(Dispatchers.IO) {
            val episodes = mutableListOf<PodcastEpisode>()
            try {
                val url = URL(feedUrl)
                val connection = url.openConnection() as java.net.HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 8000
                connection.readTimeout = 8000
                connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                
                if (connection.responseCode == 200) {
                    val xmlText = connection.inputStream.bufferedReader().use { it.readText() }
                    
                    val factory = XmlPullParserFactory.newInstance()
                    factory.isNamespaceAware = false
                    val xpp = factory.newPullParser()
                    xpp.setInput(StringReader(xmlText))
                    
                    var eventType = xpp.eventType
                    var insideItem = false
                    
                    var title = ""
                    var description = ""
                    var audioUrl = ""
                    var imageUrl = ""
                    var durationText = ""
                    var author = ""
                    
                    var feedTitle = defaultCreator
                    var feedImage = fallbackImage
                    
                    while (eventType != XmlPullParser.END_DOCUMENT) {
                        val name = xpp.name
                        if (eventType == XmlPullParser.START_TAG) {
                            if (name.equals("item", ignoreCase = true)) {
                                insideItem = true
                                title = ""
                                description = ""
                                audioUrl = ""
                                imageUrl = ""
                                durationText = ""
                                author = ""
                            } else if (name.equals("title", ignoreCase = true)) {
                                val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                if (insideItem) title = text else {
                                    if (feedTitle == defaultCreator && text.isNotEmpty()) feedTitle = text
                                }
                            } else if (name.equals("description", ignoreCase = true) || name.equals("summary", ignoreCase = true)) {
                                val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                if (insideItem) description = text
                            } else if (name.equals("author", ignoreCase = true)) {
                                val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                if (insideItem) author = text
                            } else if (name.equals("enclosure", ignoreCase = true)) {
                                val urlAttr = xpp.getAttributeValue(null, "url")
                                if (!urlAttr.isNullOrEmpty()) {
                                    audioUrl = urlAttr
                                }
                            } else if (name.equals("duration", ignoreCase = true)) {
                                val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                if (insideItem) durationText = text
                            } else if (name.equals("image", ignoreCase = true)) {
                                val hrefAttr = xpp.getAttributeValue(null, "href")
                                val urlAttr = xpp.getAttributeValue(null, "url")
                                val finalImg = hrefAttr ?: urlAttr
                                if (!finalImg.isNullOrEmpty()) {
                                    if (insideItem) imageUrl = finalImg else feedImage = finalImg
                                }
                            }
                        } else if (eventType == XmlPullParser.END_TAG) {
                            if (name.equals("item", ignoreCase = true)) {
                                if (audioUrl.isNotEmpty()) {
                                    val cleanDesc = description.replace(Regex("<[^>]*>"), "").take(300)
                                    val finalAuthor = author.ifEmpty { feedTitle }
                                    val finalImage = imageUrl.ifEmpty { feedImage }
                                    
                                    episodes.add(
                                        PodcastEpisode(
                                            id = "rss_seed_" + audioUrl.hashCode(),
                                            title = title.ifEmpty { "Sem Título" },
                                            description = cleanDesc.ifEmpty { "Sem descrição." },
                                            creatorName = finalAuthor,
                                            creatorAvatar = finalImage,
                                            topic = topic,
                                            audioUrl = audioUrl,
                                            cutStartMs = 0L,
                                            cutEndMs = 14400000L,
                                            fullDuration = durationText.ifEmpty { "20:00" },
                                            cutDuration = "Completo",
                                            youtubeUrl = "",
                                            likesCount = (1000..50000).random(),
                                            sharesCount = (100..10000).random(),
                                            tipsCount = (10..500).random(),
                                            summaryText = null,
                                            language = language
                                        )
                                    )
                                }
                                insideItem = false
                            }
                        }
                        eventType = xpp.next()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            episodes.take(15)
        }
    }

    suspend fun syncEpisodesFromApplePodcasts() {
        withContext(Dispatchers.IO) {
            val queries = listOf(
                Pair("https://itunes.apple.com/search?term=philosophy+filosofia&media=podcast&limit=10", "Inglês"),
                Pair("https://itunes.apple.com/search?term=engineering+programacao+tecnologia&media=podcast&limit=10", "Português"),
                Pair("https://itunes.apple.com/search?term=sic+renascenca+observador&country=pt&media=podcast&limit=10", "Português"),
                Pair("https://itunes.apple.com/search?term=pregacao+religiao+musica&country=br&media=podcast&limit=10", "Português"),
                Pair("https://itunes.apple.com/search?term=sexualidade+mamilos&country=br&media=podcast&limit=10", "Português"),
                Pair("https://itunes.apple.com/search?term=science+ciencia&media=podcast&limit=10", "Inglês"),
                Pair("https://itunes.apple.com/search?term=podcast&country=pt&media=podcast&limit=15", "Português")
            )

            for ((queryUrl, lang) in queries) {
                try {
                    val url = URL(queryUrl)
                    val connection = url.openConnection() as java.net.HttpURLConnection
                    connection.requestMethod = "GET"
                    connection.connectTimeout = 8000
                    connection.readTimeout = 8000
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0")
                    
                    if (connection.responseCode == 200) {
                        val jsonText = connection.inputStream.bufferedReader().use { it.readText() }
                        val jsonObject = org.json.JSONObject(jsonText)
                        val results = jsonObject.optJSONArray("results") ?: continue
                        
                        for (i in 0 until results.length()) {
                            val result = results.getJSONObject(i)
                            val feedUrl = result.optString("feedUrl")
                            val collectionName = result.optString("collectionName")
                            val primaryGenreName = result.optString("primaryGenreName")
                            val artworkUrl100 = result.optString("artworkUrl100")
                            
                            if (feedUrl.isNotEmpty()) {
                                val topic = when {
                                    primaryGenreName.contains("Religion", true) || collectionName.contains("Pregação", true) || collectionName.contains("Sermão", true) -> "Pregação"
                                    primaryGenreName.contains("Music", true) || collectionName.contains("Música", true) -> "Música"
                                    collectionName.contains("Sex", true) || collectionName.contains("Mamilos", true) || primaryGenreName.contains("Sexuality", true) -> "Sexualidade"
                                    primaryGenreName.contains("News", true) || primaryGenreName.contains("Politics", true) -> "Notícias"
                                    primaryGenreName.contains("Technology", true) || primaryGenreName.contains("Tech", true) -> "Tecnologia"
                                    primaryGenreName.contains("Business", true) -> "Negócios"
                                    primaryGenreName.contains("Science", true) -> "Ciência"
                                    primaryGenreName.contains("Education", true) -> "Educação"
                                    primaryGenreName.contains("Society", true) || primaryGenreName.contains("Culture", true) -> "Cultura"
                                    else -> "Geral"
                                }
                                
                                val rssEpisodes = fetchAndParseRssFeed(
                                    feedUrl = feedUrl,
                                    topic = topic,
                                    defaultCreator = collectionName,
                                    fallbackImage = artworkUrl100.ifEmpty { "https://images.unsplash.com/photo-1475721027785-f74eccf877e2?auto=format&fit=crop&w=300&q=80" },
                                    language = lang
                                )
                                if (rssEpisodes.isNotEmpty()) {
                                    episodeDao.insertEpisodes(rssEpisodes)
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    suspend fun toggleLikeEpisode(id: String) {
        val episode = episodeDao.getEpisodeById(id) ?: return
        val newLiked = !episode.isLiked
        val newLikesCount = if (newLiked) episode.likesCount + 1 else episode.likesCount - 1
        episodeDao.insertEpisode(episode.copy(isLiked = newLiked, likesCount = newLikesCount))
    }

    suspend fun toggleDownloadEpisode(id: String) {
        val episode = episodeDao.getEpisodeById(id) ?: return
        val newSaved = !episode.isSavedForOffline
        episodeDao.insertEpisode(episode.copy(isSavedForOffline = newSaved, isDownloaded = newSaved))
    }

    suspend fun generateAndSaveAISummary(episode: PodcastEpisode) {
        val existing = episodeDao.getEpisodeById(episode.id)
        if (existing == null) {
            episodeDao.insertEpisode(episode)
        } else if (existing.summaryText != null) {
            return // Already summarized
        }
        
        val summary = GeminiClient.generatePodcastSummary(
            title = episode.title,
            description = episode.description,
            topic = episode.topic
        )
        episodeDao.updateSummary(episode.id, summary)
    }

    suspend fun createPlaylist(name: String, theme: String, episodeIds: List<String>) {
        val playlist = Playlist(
            name = name,
            theme = theme,
            episodeIds = episodeIds.joinToString(",")
        )
        playlistDao.insertPlaylist(playlist)
    }

    suspend fun deletePlaylist(playlist: Playlist) {
        playlistDao.deletePlaylist(playlist)
    }

    suspend fun tipCreator(creatorName: String, coinAmount: Int): Boolean {
        val currentUserStats = userStatsDao.getUserStats().firstOrNull() ?: return false
        if (currentUserStats.balanceTips < coinAmount) return false // Insufficient funds

        // Deduct from User stats
        userStatsDao.insertOrUpdateUserStats(
            currentUserStats.copy(
                balanceTips = currentUserStats.balanceTips - coinAmount,
                totalPoints = currentUserStats.totalPoints + (coinAmount * 2) // earn points for tipping!
            )
        )

        // Add to Creator's metrics
        val creatorMetrics = creatorPerformanceDao.getAllCreatorMetrics().firstOrNull()
        val matchCreator = creatorMetrics?.find { it.creatorName == creatorName }
        if (matchCreator != null) {
            creatorPerformanceDao.insertCreatorMetrics(
                matchCreator.copy(
                    totalEarnedTips = matchCreator.totalEarnedTips + coinAmount
                )
            )
        }

        return true
    }

    suspend fun incrementListeningTime(seconds: Float) {
        val stats = userStatsDao.getUserStats().firstOrNull() ?: return
        val incrementedMinutes = seconds / 60f
        val newTodayMinutes = stats.todayMinutesListened + incrementedMinutes

        // Check if level up or milestones reached
        var newPoints = stats.totalPoints + (seconds * 0.1f).toInt()
        var newLevel = stats.level
        val pointsNeededForNextLevel = newLevel * 500
        if (newPoints >= pointsNeededForNextLevel) {
            newLevel += 1
            newPoints -= pointsNeededForNextLevel
        }

        userStatsDao.insertOrUpdateUserStats(
            stats.copy(
                todayMinutesListened = newTodayMinutes,
                totalPoints = newPoints,
                level = newLevel
            )
        )
    }

    suspend fun getEpisodeById(id: String): PodcastEpisode? {
        return episodeDao.getEpisodeById(id)
    }

    suspend fun insertEpisode(episode: PodcastEpisode) {
        episodeDao.insertEpisode(episode)
    }

    suspend fun deleteEpisode(episode: PodcastEpisode) {
        episodeDao.deleteEpisode(episode)
    }

    suspend fun clearAllOfflineEpisodes() {
        episodeDao.clearAllOfflineEpisodes()
    }

    suspend fun updateEpisodeProgress(id: String, position: Long) {
        episodeDao.updatePlaybackPosition(id, position)
    }

    suspend fun getEpisodeProgress(id: String): Long {
        return episodeDao.getPlaybackPosition(id) ?: 0L
    }

    suspend fun claimDailyChallenge(challengeId: String, rewardPoints: Int) {
        val stats = userStatsDao.getUserStats().firstOrNull() ?: return
        val currentChallenges = stats.completedChallengeIds.split(",").filter { it.isNotEmpty() }.toMutableList()
        if (!currentChallenges.contains(challengeId)) {
            currentChallenges.add(challengeId)
            userStatsDao.insertOrUpdateUserStats(
                stats.copy(
                    completedChallengeIds = currentChallenges.joinToString(","),
                    totalPoints = stats.totalPoints + rewardPoints
                )
            )
        }
    }

    suspend fun subscribeChannel(channel: PodcastChannel) {
        podcastChannelDao.subscribeChannel(channel)
    }

    suspend fun unsubscribeChannel(feedUrl: String) {
        podcastChannelDao.unsubscribeChannel(feedUrl)
    }
}
