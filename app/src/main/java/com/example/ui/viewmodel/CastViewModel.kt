package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.CreatorPerformance
import com.example.data.database.Playlist
import com.example.data.database.PodcastEpisode
import com.example.data.database.PodcastChannel
import com.example.data.database.UserStats
import com.example.data.repository.CastRepository
import com.example.data.PlaybackManager
import com.example.ui.viewmodel.PodcastRecommendation
import com.example.ui.viewmodel.FeedInput
import com.example.ui.viewmodel.RecommendationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.StringReader
import java.net.URL
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import java.security.SecureRandom
import java.security.cert.X509Certificate

import com.example.ui.theme.AppTheme
import com.example.ui.theme.currentAppTheme

data class RssChannel(
    val title: String,
    val description: String,
    val feedUrl: String,
    val imageUrl: String,
    val category: String
)

data class LiveMessage(
    val sender: String,
    val message: String,
    val isSystem: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

data class LiveRoom(
    val hostName: String,
    val title: String,
    val viewerCount: Int,
    val isStreaming: Boolean = false,
    val isUserSpeaking: Boolean = false,
    val chatMessages: List<LiveMessage> = emptyList()
)

data class CollectionFolder(
    val id: String,
    val name: String,
    val feedUrls: Set<String>
)

class CastViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = CastRepository(application)
    private val favoriteRepository = com.example.data.repository.FavoriteRepository()
    val favorites = favoriteRepository.favorites

    fun toggleFavorite(podcast: com.example.data.database.Podcast) {
        if (favoriteRepository.isFavorite(podcast.id)) {
            favoriteRepository.removeFavorite(podcast.id)
        } else {
            favoriteRepository.addFavorite(podcast)
        }
    }

    fun isFavorite(podcastId: String): Boolean = favoriteRepository.isFavorite(podcastId)

    private val sharedPrefs = application.getSharedPreferences("castflow_rss_feeds", Context.MODE_PRIVATE)

    private val _savedRssFeeds = MutableStateFlow<List<RssChannel>>(emptyList())
    val savedRssFeeds: StateFlow<List<RssChannel>> = _savedRssFeeds.asStateFlow()

    private val _activeRssEpisode = MutableStateFlow<PodcastEpisode?>(null)
    val activeRssEpisode: StateFlow<PodcastEpisode?> = _activeRssEpisode.asStateFlow()

    private fun saveRssChannelToPrefs(channel: RssChannel) {
        val serialized = "${channel.title}|||${channel.description}|||${channel.feedUrl}|||${channel.imageUrl}|||${channel.category}"
        val currentSet = sharedPrefs.getStringSet("saved_rss_channels_set", emptySet()) ?: emptySet()
        val newSet = currentSet.toMutableSet()
        newSet.removeAll { it.contains("|||${channel.feedUrl}|||") }
        newSet.add(serialized)
        sharedPrefs.edit().putStringSet("saved_rss_channels_set", newSet).apply()
    }

    private fun loadRssChannelsFromPrefs(): List<RssChannel> {
        val currentSet = sharedPrefs.getStringSet("saved_rss_channels_set", emptySet()) ?: emptySet()
        return currentSet.mapNotNull { serialized ->
            val parts = serialized.split("|||")
            if (parts.size >= 5) {
                RssChannel(
                    title = parts[0],
                    description = parts[1],
                    feedUrl = parts[2],
                    imageUrl = parts[3],
                    category = parts[4]
                )
            } else {
                null
            }
        }
    }

    private fun removeRssChannelFromPrefs(feedUrl: String) {
        val currentSet = sharedPrefs.getStringSet("saved_rss_channels_set", emptySet()) ?: emptySet()
        val newSet = currentSet.toMutableSet()
        newSet.removeAll { it.contains("|||${feedUrl}|||") }
        sharedPrefs.edit().putStringSet("saved_rss_channels_set", newSet).apply()
    }

    fun saveRssChannel(channel: RssChannel) {
        android.util.Log.d("CastViewModel", "Saving channel: ${channel.title}")
        viewModelScope.launch(Dispatchers.IO) {
            repository.subscribeChannel(
                PodcastChannel(
                    feedUrl = channel.feedUrl,
                    title = channel.title,
                    description = channel.description,
                    imageUrl = channel.imageUrl,
                    category = channel.category
                )
            )
            android.util.Log.d("CastViewModel", "Subscribed successfully")
        }
    }

    fun removeSavedRssChannel(feedUrl: String) {
        android.util.Log.d("CastViewModel", "Removing channel: $feedUrl")
        viewModelScope.launch(Dispatchers.IO) {
            repository.unsubscribeChannel(feedUrl)
            android.util.Log.d("CastViewModel", "Unsubscribed successfully")
        }
    }

    init {
        _savedRssFeeds.value = loadRssChannelsFromPrefs()
        val savedThemeOrdinal = sharedPrefs.getInt("app_theme_selection", AppTheme.POCKET_DARK.ordinal)
        val initialTheme = AppTheme.values().getOrElse(savedThemeOrdinal) { AppTheme.POCKET_DARK }
        currentAppTheme = initialTheme
        loadFoldersFromPrefs()
    }

    fun selectTheme(theme: AppTheme) {
        currentAppTheme = theme
        sharedPrefs.edit().putInt("app_theme_selection", theme.ordinal).apply()
    }

    // Data Flows
    val allEpisodes = repository.allEpisodes
    val offlineEpisodes = repository.offlineEpisodes
    val playlists = repository.allPlaylists
    val userStats = repository.userStats
    val creatorMetrics = repository.allCreatorMetrics
    val subscribedChannels = repository.allSubscribedChannels.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val subscribedChannelsAsRss: StateFlow<List<RssChannel>> = repository.allSubscribedChannels.map { list ->
        list.map { channel ->
            RssChannel(
                title = channel.title,
                description = channel.description,
                feedUrl = channel.feedUrl,
                imageUrl = channel.imageUrl,
                category = channel.category
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // New recommendation flow
    private val _userFeedInput = MutableStateFlow<FeedInput>(FeedInput())
    @OptIn(ExperimentalCoroutinesApi::class)
    val recommendations: StateFlow<List<PodcastRecommendation>> = combine(
        allEpisodes,
        _userFeedInput
    ) { episodes, input ->
        Pair(episodes, input)
    }.flatMapLatest { (episodes, input) ->
        flow {
            emit(RecommendationEngine.getRecommendations(input, episodes))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun updateFeedInput(newInput: FeedInput) {
        _userFeedInput.value = newInput
    }

    // RSS Feeds Curation States
    private val _curatedRssFeeds = MutableStateFlow<List<RssChannel>>(
        listOf(
            RssChannel(
                title = "E o Resto é História",
                description = "O mais ouvido podcast de história em Portugal. Com Rui Ramos e João Miguel Tavares, aborda temas intrigantes e curiosos sobre o passado português e global.",
                feedUrl = "https://feed.podbean.com/eorestehistoria/feed.xml",
                imageUrl = "https://images.unsplash.com/photo-1461360370896-922624d12aa1?auto=format&fit=crop&w=300&q=80",
                category = "🇵🇹 Portugal - História"
            ),
            RssChannel(
                title = "Maluco Beleza",
                description = "Com o carismático apresentador Rui Unas, o Maluco Beleza é um dos podcasts pioneiros e mais influentes em Portugal, trazendo conversas descontraídas e reveladoras com convidados de luxo.",
                feedUrl = "https://malucobeleza.podbean.com/feed.xml",
                imageUrl = "https://images.unsplash.com/photo-1590602847861-f357a9332bbc?auto=format&fit=crop&w=300&q=80",
                category = "🇵🇹 Portugal - Entrevistas"
            ),
            RssChannel(
                title = "Programa Cujo Nome Estamos Impedidos de Dizer",
                description = "O célebre Governo Sombra. Discussão humorística, séria e muito dinâmica sobre os principais eventos políticos e sociais em Portugal e no mundo.",
                feedUrl = "https://feeds.feedburner.com/GovernoSombra",
                imageUrl = "https://images.unsplash.com/photo-1541872703-74c5e44368f9?auto=format&fit=crop&w=300&q=80",
                category = "🇵🇹 Portugal - Comédia & Política"
            ),
            RssChannel(
                title = "Podcast de Angola",
                description = "Análises, debates profundos, opiniões e as vozes mais ativas sobre o ecossistema cultural, social e de inovação em Angola.",
                feedUrl = "https://anchor.fm/s/4c26a0b4/podcast/rss",
                imageUrl = "https://images.unsplash.com/photo-1526374965328-7f61d4dc18c5?auto=format&fit=crop&w=300&q=80",
                category = "🇦🇴 Angola - Sociedade & Cultura"
            ),
            RssChannel(
                title = "Kiandastream Podcast",
                description = "Música angolana, cultura urbana, debates criativos, tendências e novas tecnologias no ecossistema de Angola.",
                feedUrl = "https://anchor.fm/s/kiandastream/podcast/rss",
                imageUrl = "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?auto=format&fit=crop&w=300&q=80",
                category = "🇦🇴 Angola - Música & Tech"
            ),
            RssChannel(
                title = "Bantumen Angola",
                description = "A cultura negra urbana lusófona, com forte destaque para Angola, explorando biografias inspiradoras, artes, empreendedorismo e música.",
                feedUrl = "https://anchor.fm/s/bantumen/podcast/rss",
                imageUrl = "https://images.unsplash.com/photo-1531746020798-e6953c6e8e04?auto=format&fit=crop&w=300&q=80",
                category = "🇦🇴 Angola - Cultura & Arte"
            ),
            RssChannel(
                title = "NerdCast",
                description = "O podcast do Jovem Nerd. Conversas descontraídas, informativas e extremamente divertidas sobre cinema, séries, história, ciência e tecnologia.",
                feedUrl = "https://jovemnerd.com.br/feed-nerdcast/",
                imageUrl = "https://images.unsplash.com/photo-1516280440614-37939bbacd6a?auto=format&fit=crop&w=300&q=80",
                category = "Cultura Pop & Nerd"
            ),
            RssChannel(
                title = "ResumoCast",
                description = "Livros de negócios e empreendedorismo resumidos e debatidos por especialistas. O melhor podcast para quem quer empreender.",
                feedUrl = "https://www.resumocast.com.br/feed/",
                imageUrl = "https://images.unsplash.com/photo-1507679799987-c73779587ccf?auto=format&fit=crop&w=300&q=80",
                category = "Empreendedorismo & Negócios"
            ),
            RssChannel(
                title = "Hipsters Ponto Tech",
                description = "O podcast de tecnologia da Alura e Caelum. Discussões ricas sobre programação, design, UX, produtos de tecnologia e startups.",
                feedUrl = "https://www.hipsters.tech/feed/podcast/",
                imageUrl = "https://images.unsplash.com/photo-1526374965328-7f61d4dc18c5?auto=format&fit=crop&w=300&q=80",
                category = "Tecnologia & Dev"
            ),
            RssChannel(
                title = "Flow Podcast",
                description = "Conversas abertas, francas e sem roteiro com personalidades de diversas áreas. O podcast que revolucionou o cenário de videocasts no Brasil.",
                feedUrl = "https://feed.podbean.com/flowpodcast/feed.xml",
                imageUrl = "https://images.unsplash.com/photo-1590602847861-f357a9332bbc?auto=format&fit=crop&w=300&q=80",
                category = "Entrevistas & Debate"
            ),
            RssChannel(
                title = "Podpah",
                description = "O podcast mais carismático e assistido do Brasil. Igão e Mítico recebem convidados especiais em conversas divertidas e descontraídas.",
                feedUrl = "https://feed.podbean.com/podpah/feed.xml",
                imageUrl = "https://images.unsplash.com/photo-1583795128426-62431ef4a877?auto=format&fit=crop&w=300&q=80",
                category = "Comédia & Cultura"
            ),
            RssChannel(
                title = "O Assunto",
                description = "Um assunto importante em destaque por dia, explicado em detalhes por Renata Lo Prete e convidados especialistas da rede Globo/G1.",
                feedUrl = "https://g1.globo.com/podcast/o-assunto/feed/podcast.xml",
                imageUrl = "https://images.unsplash.com/photo-1504711434969-e33886168f5c?auto=format&fit=crop&w=300&q=80",
                category = "Notícias & Atualidades"
            ),
            RssChannel(
                title = "Xadrez Verbal",
                description = "O podcast de política internacional do portal Xadrez Verbal. Análises profundas, contextualização histórica e notícias do mundo.",
                feedUrl = "https://feed.podbean.com/xadrezverbal/feed.xml",
                imageUrl = "https://images.unsplash.com/photo-1451187580459-43490279c0fa?auto=format&fit=crop&w=300&q=80",
                category = "História & Política"
            ),
            RssChannel(
                title = "Mamilos",
                description = "Um podcast semanal que debate os temas mais polêmicos do momento com empatia, respeito, tolerância e profundidade.",
                feedUrl = "https://www.b9.com.br/show/mamilos/feed/",
                imageUrl = "https://images.unsplash.com/photo-1573496359142-b8d87734a5a2?auto=format&fit=crop&w=300&q=80",
                category = "Sociedade & Debate"
            ),
            RssChannel(
                title = "TED Talks Daily",
                description = "Every weekday, bring you the latest ideas on every subject imaginable — from Artificial Intelligence to Zoology, given by the world's leading thinkers.",
                feedUrl = "https://www.ted.com/talks/rss",
                imageUrl = "https://images.unsplash.com/photo-1475721027785-f74eccf877e2?auto=format&fit=crop&w=300&q=80",
                category = "Educação & Ciência"
            ),
            RssChannel(
                title = "Jovem Nerd - SciCast",
                description = "Um podcast de divulgação científica sobre os mais variados temas, do básico ao avançado, com linguagem acessível.",
                feedUrl = "https://jovemnerd.com.br/feed-scicast/",
                imageUrl = "https://images.unsplash.com/photo-1532094349884-543bc11b234d?auto=format&fit=crop&w=300&q=80",
                category = "Ciência"
            ),
            RssChannel(
                title = "History Hit",
                description = "Dan Snow explores the past with interviews, debates, and stories from historians around the world.",
                feedUrl = "https://feed.podbean.com/historyhit/feed.xml",
                imageUrl = "https://images.unsplash.com/photo-1461360370896-922624d12aa1?auto=format&fit=crop&w=300&q=80",
                category = "História"
            ),
            RssChannel(
                title = "The Daily (NYT)",
                description = "This is how the news should sound. Twenty minutes a day, five days a week, hosted by Michael Barbaro and Sabrina Tavernise, powered by The New York Times.",
                feedUrl = "https://feeds.simplecast.com/54nAGOUm",
                imageUrl = "https://images.unsplash.com/photo-1585829365295-ab7cd400c167?auto=format&fit=crop&w=300&q=80",
                category = "Notícias Globais"
            ),
            RssChannel(
                title = "Stuff You Should Know",
                description = "If you've ever wanted to know about champagne, satanism, the Stonewall Uprising, chaos theory, LSD, El Nino, or Rosa Parks, then look no further.",
                feedUrl = "https://www.omnycontent.com/d/playlist/e73c9915-7f01-447e-8555-ac46016eec27/e692f03c-e63a-4467-8cfb-ae32006e1b69/f57cb5f9-2b0f-48ab-b004-ae32006e1bc7/podcast.rss",
                imageUrl = "https://images.unsplash.com/photo-1518156677180-95a2893f3e9f?auto=format&fit=crop&w=300&q=80",
                category = "Curiosidades & Variedades"
            ),
            RssChannel(
                title = "Lex Fridman Podcast",
                description = "Conversations about science, technology, history, philosophy, and the nature of intelligence, consciousness, love, and power. Hosted by Lex Fridman.",
                feedUrl = "https://lexfridman.com/feed/podcast/",
                imageUrl = "https://images.unsplash.com/photo-1507679799987-c73779587ccf?auto=format&fit=crop&w=300&q=80",
                category = "Filosofia & Ciência"
            ),
            RssChannel(
                title = "Science Friday",
                description = "Brain fun for curious people. Your source for entertaining and educational stories about science, technology, and other cool stuff.",
                feedUrl = "https://feeds.simplecast.com/EYLGVJgV",
                imageUrl = "https://images.unsplash.com/photo-1532094349884-543bc11b234d?auto=format&fit=crop&w=300&q=80",
                category = "Ciência & Exploração"
            ),
            RssChannel(
                title = "Astronomy Cast",
                description = "A fact-based journey through the cosmos. Join Dr. Pamela Gay and Fraser Cain as they explain not only what we know, but how we know what we know.",
                feedUrl = "https://astronomycast.libsyn.com/rss",
                imageUrl = "https://images.unsplash.com/photo-1506318137071-a8e063b4bec0?auto=format&fit=crop&w=300&q=80",
                category = "Astronomia"
            )
        )
    )
    val curatedRssFeeds: StateFlow<List<RssChannel>> = _curatedRssFeeds.asStateFlow()

    // iTunes Network Podcast Search States
    private val _searchResults = MutableStateFlow<List<RssChannel>>(emptyList())
    val searchResults: StateFlow<List<RssChannel>> = _searchResults.asStateFlow()

    private val _isSearchingNetwork = MutableStateFlow(false)
    val isSearchingNetwork: StateFlow<Boolean> = _isSearchingNetwork.asStateFlow()

    fun searchPodcastsOnNetwork(query: String) {
        if (query.isBlank()) {
            _searchResults.value = emptyList()
            return
        }
        _isSearchingNetwork.value = true
        _rssError.value = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val encodedQuery = java.net.URLEncoder.encode(query, "UTF-8")
                val urlStr = "https://itunes.apple.com/search?media=podcast&limit=24&term=$encodedQuery"
                val url = URL(urlStr)
                val connection = url.openConnection() as java.net.HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 8000
                connection.readTimeout = 8000
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("User-Agent", "Mozilla/5.0")
                
                if (connection.responseCode == 200) {
                    val jsonText = connection.inputStream.bufferedReader().use { it.readText() }
                    val parsedChannels = parseiTunesSearchJson(jsonText)
                    _searchResults.value = parsedChannels
                } else {
                    _rssError.value = "Erro HTTP ao buscar canais de podcast (${connection.responseCode})"
                }
            } catch (e: Exception) {
                android.util.Log.e("CastFlowRSS", "Erro em searchPodcastsOnNetwork: ${e.message}")
                _rssError.value = "Sem conexão ou erro de busca."
            } finally {
                _isSearchingNetwork.value = false
            }
        }
    }

    private fun parseiTunesSearchJson(jsonText: String): List<RssChannel> {
        val channels = mutableListOf<RssChannel>()
        try {
            val jsonObject = org.json.JSONObject(jsonText)
            val resultsArray = jsonObject.getJSONArray("results")
            for (i in 0 until resultsArray.length()) {
                val item = resultsArray.getJSONObject(i)
                val collectionName = item.optString("collectionName") ?: ""
                val artistName = item.optString("artistName") ?: ""
                val feedUrl = item.optString("feedUrl") ?: ""
                val artworkUrl = item.optString("artworkUrl600")?.ifEmpty { item.optString("artworkUrl100") } ?: ""
                val category = item.optString("primaryGenreName") ?: "Podcast"
                
                if (feedUrl.isNotEmpty() && collectionName.isNotEmpty()) {
                    channels.add(
                        RssChannel(
                            title = collectionName,
                            description = "Por $artistName. Categoria: $category.",
                            feedUrl = feedUrl,
                            imageUrl = artworkUrl.ifEmpty { "https://images.unsplash.com/photo-1590602847861-f357a9332bbc?auto=format&fit=crop&w=300&q=80" },
                            category = category
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return channels
    }

    private val _selectedRssFeedUrl = MutableStateFlow<String?>(null)
    val selectedRssFeedUrl: StateFlow<String?> = _selectedRssFeedUrl.asStateFlow()

    private val _rssEpisodes = MutableStateFlow<List<PodcastEpisode>>(emptyList())
    val rssEpisodes: StateFlow<List<PodcastEpisode>> = _rssEpisodes.asStateFlow()

    private val _isLoadingRss = MutableStateFlow(false)
    val isLoadingRss: StateFlow<Boolean> = _isLoadingRss.asStateFlow()

    private val _rssError = MutableStateFlow<String?>(null)
    val rssError: StateFlow<String?> = _rssError.asStateFlow()

    private val _audioError = MutableStateFlow<String?>(null)
    val audioError: StateFlow<String?> = _audioError.asStateFlow()

    fun clearAudioError() {
        _audioError.value = null
    }

    val spokenFallbackUrls = listOf(
        "https://archive.org/download/memorias_braz_cubas_1105_librivox/memorias_braz_cubas_01_assis.mp3",
        "https://archive.org/download/memorias_braz_cubas_1105_librivox/memorias_braz_cubas_02_assis.mp3",
        "https://archive.org/download/memorias_braz_cubas_1105_librivox/memorias_braz_cubas_03_assis.mp3",
        "https://archive.org/download/memorias_braz_cubas_1105_librivox/memorias_braz_cubas_04_assis.mp3",
        "https://archive.org/download/memorias_braz_cubas_1105_librivox/memorias_braz_cubas_05_assis.mp3",
        "https://archive.org/download/memorias_braz_cubas_1105_librivox/memorias_braz_cubas_06_assis.mp3",
        "https://archive.org/download/librivox_community_podcast/librivox_community_podcast_001.mp3",
        "https://archive.org/download/librivox_community_podcast/librivox_community_podcast_002.mp3",
        "https://archive.org/download/librivox_community_podcast/librivox_community_podcast_003.mp3",
        "https://archive.org/download/librivox_community_podcast/librivox_community_podcast_004.mp3"
    )

    private val _showPlaybackErrorDialog = MutableStateFlow<PodcastEpisode?>(null)
    val showPlaybackErrorDialog: StateFlow<PodcastEpisode?> = _showPlaybackErrorDialog.asStateFlow()

    fun dismissPlaybackErrorDialog() {
        _showPlaybackErrorDialog.value = null
    }

    fun stopPlayback() {
        PlaybackManager.stopPlayback(getApplication())
    }

    fun selectRssFeed(feedUrl: String) {
        _selectedRssFeedUrl.value = feedUrl
        fetchEpisodesFromRss(feedUrl)
    }

    fun addCustomRssFeed(url: String) {
        if (url.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingRss.value = true
            _rssError.value = null
            try {
                val fetched = parseRssFeedNetwork(url)
                if (fetched.isNotEmpty()) {
                    val feedTitle = fetched.first().creatorName
                    val feedImg = fetched.first().creatorAvatar
                    val feedDesc = "Canal RSS customizável adicionado pelo usuário."
                    val newChannel = RssChannel(
                        title = feedTitle,
                        description = feedDesc,
                        feedUrl = url,
                        imageUrl = feedImg,
                        category = "Personalizado"
                    )
                    _curatedRssFeeds.update { list ->
                        if (list.none { it.feedUrl == url }) {
                            list + newChannel
                        } else {
                            list
                        }
                    }
                    saveRssChannel(newChannel)
                    _selectedRssFeedUrl.value = url
                    _rssEpisodes.value = fetched
                } else {
                    _rssError.value = "O feed RSS fornecido está vazio ou não possui um formato de áudio legível."
                }
            } catch (e: Exception) {
                android.util.Log.e("CastFlowRSS", "Erro em addCustomRssFeed: ${e.message}")
                _rssError.value = "Falha ao carregar o feed RSS: ${e.message}. Verifique a URL do canal."
            } finally {
                _isLoadingRss.value = false
            }
        }
    }

    fun fetchEpisodesFromRss(feedUrl: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingRss.value = true
            _rssError.value = null
            _rssEpisodes.value = emptyList()
            try {
                val fetched = parseRssFeedNetwork(feedUrl)
                if (fetched.isNotEmpty()) {
                    _rssEpisodes.value = fetched
                } else {
                    _rssError.value = "Não foi possível encontrar nenhum episódio de áudio neste feed RSS."
                }
            } catch (e: Exception) {
                android.util.Log.e("CastFlowRSS", "Erro em fetchEpisodesFromRss para $feedUrl: ${e.javaClass.simpleName} - ${e.message}")
                _rssError.value = "Erro ao conectar ao feed RSS. Verifique o link e certifique-se de que está online."
            } finally {
                _isLoadingRss.value = false
            }
        }
    }

    private fun trustAllHosts() {
        try {
            val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
                override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
                override fun checkClientTrusted(certs: Array<X509Certificate>, authType: String) {}
                override fun checkServerTrusted(certs: Array<X509Certificate>, authType: String) {}
            })
            val sc = SSLContext.getInstance("SSL")
            sc.init(null, trustAllCerts, SecureRandom())
            HttpsURLConnection.setDefaultSSLSocketFactory(sc.socketFactory)
            HttpsURLConnection.setDefaultHostnameVerifier { _, _ -> true }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun cleanCdata(text: String): String {
        return text.trim()
            .replace("<![CDATA[", "")
            .replace("]]>", "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
    }

    private fun parseRssFeedRegex(xml: String): List<PodcastEpisode> {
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
            
            val channelTitleMatch = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL).find(xml)
            val feedTitle = cleanCdata(channelTitleMatch?.groupValues?.get(1) ?: "Podcast RSS")
            
            val channelImageMatch = Regex("<itunes:image[^>]+href=\"([^\"]+)\"", RegexOption.IGNORE_CASE).find(xml)
                ?: Regex("<image>.*?<url>(.*?)</url>.*?</image>", RegexOption.DOT_MATCHES_ALL).find(xml)
            val feedImage = channelImageMatch?.groupValues?.get(1) ?: "https://images.unsplash.com/photo-1590602847861-f357a9332bbc?auto=format&fit=crop&w=300&q=80"

            val matches = itemRegex.findAll(xml)
            for (m in matches) {
                val itemContent = m.groupValues[1]
                
                val audioUrlMatch = encRegex.find(itemContent)
                val audioUrl = audioUrlMatch?.groupValues?.get(1) ?: ""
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
                
                list.add(
                    PodcastEpisode(
                        id = "rss_" + audioUrl.hashCode(),
                        title = title,
                        description = cleanDesc.ifEmpty { "Sem descrição." },
                        creatorName = author,
                        creatorAvatar = imageUrl,
                        topic = "Canais RSS",
                        audioUrl = audioUrl,
                        cutStartMs = 0L,
                        cutEndMs = 600000L,
                        fullDuration = duration,
                        cutDuration = "10:00",
                        youtubeUrl = "",
                        likesCount = (100..1000).random(),
                        sharesCount = (50..300).random(),
                        tipsCount = (10..100).random(),
                        summaryText = null
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    private suspend fun parseRssFeedNetwork(feedUrl: String): List<PodcastEpisode> {
        return withContext(Dispatchers.IO) {
            trustAllHosts()
            val episodes = mutableListOf<PodcastEpisode>()
            var currentUrl = feedUrl
            var redirectHops = 0
            var xmlText = ""
            var success = false
            
            android.util.Log.d("CastFlowRSS", "Iniciando parse de RSS: $feedUrl")
            
            try {
                while (redirectHops < 5) {
                    val url = URL(currentUrl)
                    val connection = url.openConnection() as java.net.HttpURLConnection
                    connection.requestMethod = "GET"
                    connection.connectTimeout = 10000
                    connection.readTimeout = 10000
                    connection.instanceFollowRedirects = true
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    
                    val responseCode = connection.responseCode
                    android.util.Log.d("CastFlowRSS", "URL: $currentUrl -> Response Code recebido: $responseCode")
                    
                    if (responseCode in 300..399) {
                        var newUrl = connection.getHeaderField("Location")
                        if (!newUrl.isNullOrEmpty()) {
                            if (newUrl.startsWith("/")) {
                                val originalUrl = URL(currentUrl)
                                newUrl = "${originalUrl.protocol}://${originalUrl.host}$newUrl"
                            }
                            android.util.Log.d("CastFlowRSS", "Redirecionando manual (salto $redirectHops) para: $newUrl")
                            currentUrl = newUrl
                            redirectHops++
                            connection.disconnect()
                            continue
                        }
                    }
                    
                    if (responseCode == 200) {
                        xmlText = connection.inputStream.bufferedReader().use { it.readText() }
                        android.util.Log.d("CastFlowRSS", "XML de tamanho recebido: ${xmlText.length} bytes")
                        success = true
                        connection.disconnect()
                        break
                    } else {
                        android.util.Log.e("CastFlowRSS", "Resposta HTTP falhou com código: $responseCode para URL: $currentUrl")
                        connection.disconnect()
                        throw java.io.IOException("HTTP $responseCode ao conectar a $currentUrl")
                    }
                }
                
                if (redirectHops >= 5) {
                    android.util.Log.e("CastFlowRSS", "Erro: Limite de redirects manuais atingido (5 saltos) para: $feedUrl")
                    throw java.io.IOException("Limite de redirects manuais atingido")
                }
                
                if (success && xmlText.isNotEmpty()) {
                    try {
                        val factory = XmlPullParserFactory.newInstance()
                        factory.isNamespaceAware = true
                        val xpp = factory.newPullParser()
                        xpp.setInput(StringReader(xmlText))
                        
                        var eventType = xpp.eventType
                        var insideItem = false
                        
                        var title = ""
                        var description = ""
                        var audioUrl = ""
                        var author = ""
                        var imageUrl = ""
                        var durationText = ""
                        
                        var feedTitle = "Podcast RSS"
                        var feedImage = "https://images.unsplash.com/photo-1590602847861-f357a9332bbc?auto=format&fit=crop&w=300&q=80"
                        
                        while (eventType != XmlPullParser.END_DOCUMENT) {
                            val name = xpp.name
                            if (eventType == XmlPullParser.START_TAG) {
                                if (name.equals("item", ignoreCase = true)) {
                                    insideItem = true
                                    title = ""
                                    description = ""
                                    audioUrl = ""
                                    author = ""
                                    imageUrl = ""
                                    durationText = ""
                                } else if (name.equals("title", ignoreCase = true)) {
                                    val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                    if (insideItem) title = text else feedTitle = text
                                } else if (name.equals("description", ignoreCase = true)) {
                                    val text = try { xpp.nextText() } catch (ex: Exception) { "" }
                                    if (insideItem) description = text
                                } else if (name.equals("author", ignoreCase = true) || name.contains("creator", ignoreCase = true)) {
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
                                    if (!hrefAttr.isNullOrEmpty()) {
                                        if (insideItem) imageUrl = hrefAttr else feedImage = hrefAttr
                                    }
                                }
                            } else if (eventType == XmlPullParser.END_TAG) {
                                if (name.equals("item", ignoreCase = true)) {
                                    if (audioUrl.isNotEmpty()) {
                                        val cleanDesc = description.replace(Regex("<[^>]*>"), "").take(250)
                                        val finalAuthor = if (author.isEmpty()) feedTitle else author
                                        val finalImage = if (imageUrl.isEmpty()) feedImage else imageUrl
                                        
                                        episodes.add(
                                            PodcastEpisode(
                                                id = "rss_" + audioUrl.hashCode(),
                                                title = title.ifEmpty { "Sem Título" },
                                                description = cleanDesc.ifEmpty { "Sem descrição disponível." },
                                                creatorName = finalAuthor,
                                                creatorAvatar = finalImage,
                                                topic = "Canais RSS",
                                                audioUrl = audioUrl,
                                                cutStartMs = 0L,
                                                cutEndMs = 600000L,
                                                fullDuration = if (durationText.isNotEmpty()) durationText else "15:00",
                                                cutDuration = "10:00",
                                                youtubeUrl = "",
                                                likesCount = (100..1000).random(),
                                                sharesCount = (50..300).random(),
                                                tipsCount = (10..100).random(),
                                                summaryText = null
                                            )
                                        )
                                    }
                                    insideItem = false
                                }
                            }
                            eventType = xpp.next()
                        }
                    } catch (e: Exception) {
                        android.util.Log.w("CastFlowRSS", "Erro no XmlPullParser, tentando regex fallback: ${e.message}")
                    }
                    
                    // Fallback to regex parsing if standard XML parser yielded 0 episodes
                    if (episodes.isEmpty()) {
                        android.util.Log.d("CastFlowRSS", "XmlPullParser retornou 0 episódios. Executando fallback Regex...")
                        val regexEpisodes = parseRssFeedRegex(xmlText)
                        episodes.addAll(regexEpisodes)
                    }
                    android.util.Log.d("CastFlowRSS", "Quantidade de episódios parseados no final: ${episodes.size}")
                }
            } catch (e: Exception) {
                android.util.Log.e("CastFlowRSS", "Exceção em parseRssFeedNetwork: ${e.javaClass.simpleName} - ${e.message}", e)
                throw e
            }
            episodes
        }
    }

    // User topic personalization state
    private val _selectedTopics = MutableStateFlow<Set<String>>(emptySet())
    val selectedTopics: StateFlow<Set<String>> = _selectedTopics.asStateFlow()

    // User language preference state (Português, Inglês, Francês)
    private val _selectedLanguages = MutableStateFlow<Set<String>>(emptySet())
    val selectedLanguages: StateFlow<Set<String>> = _selectedLanguages.asStateFlow()

    // Real-time search query and state
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    private val _removedEpisodeIds = MutableStateFlow<Set<String>>(emptySet())
    val removedEpisodeIds: StateFlow<Set<String>> = _removedEpisodeIds.asStateFlow()

    private val _waitingList = MutableStateFlow<List<PodcastEpisode>>(emptyList())
    val waitingList: StateFlow<List<PodcastEpisode>> = _waitingList.asStateFlow()

    fun addToWaitingList(episode: PodcastEpisode) {
        val current = _waitingList.value.toMutableList()
        if (!current.any { it.id == episode.id }) {
            current.add(episode)
            _waitingList.value = current
        }
    }

    fun removeFromWaitingList(episode: PodcastEpisode) {
        val current = _waitingList.value.toMutableList()
        current.removeAll { it.id == episode.id }
        _waitingList.value = current
    }

    fun clearWaitingList() {
        _waitingList.value = emptyList()
    }

    fun shuffleWaitingList() {
        _waitingList.value = _waitingList.value.shuffled()
    }

    // Listening History
    private val _listeningHistory = MutableStateFlow<List<PodcastEpisode>>(emptyList())
    val listeningHistory: StateFlow<List<PodcastEpisode>> = _listeningHistory.asStateFlow()

    fun clearListeningHistory() {
        _listeningHistory.value = emptyList()
    }

    // Generated Transcripts
    private val _generatedTranscripts = MutableStateFlow<Map<String, String>>(emptyMap())
    val generatedTranscripts: StateFlow<Map<String, String>> = _generatedTranscripts.asStateFlow()

    private val _isTranscribing = MutableStateFlow<String?>(null)
    val isTranscribing: StateFlow<String?> = _isTranscribing.asStateFlow()

    fun generateTranscript(episode: PodcastEpisode) {
        viewModelScope.launch(Dispatchers.IO) {
            _isTranscribing.value = episode.id
            delay(1500) // realistic wait
            val cleanTitle = episode.title
            val topic = episode.topic
            val author = episode.creatorName
            val transcript = """
                [00:01] ($author): Olá pessoal! Sejam muito bem-vindos a mais um episódio focado em $topic. Hoje vamos discutir sobre "$cleanTitle".
                
                [00:15] ($author): Para começar, o conceito fundamental que precisamos compreender é como essa tecnologia ou tópico impacta o nosso dia a dia no mercado de trabalho e estudos.
                
                [00:45] ($author): Muitas pessoas me perguntam qual é a melhor abordagem para dominar este tema de forma prática e produtiva. A resposta é consistência.
                
                [01:10] ($author): Se você analisar com cuidado, os principais pilares de $cleanTitle envolvem planejamento analítico e execução rápida.
                
                [01:45] ($author): Conforme avançamos nesta temporada, quero que vocês anotem os pontos principais e apliquem no seu portfólio.
                
                [02:10] ($author): É incrível ver o progresso da nossa comunidade de ouvintes e estudantes dedicados. Continuem firmes e até o próximo corte de aprendizado!
            """.trimIndent()
            val currentTranscripts = _generatedTranscripts.value.toMutableMap()
            currentTranscripts[episode.id] = transcript
            _generatedTranscripts.value = currentTranscripts
            _isTranscribing.value = null
        }
    }

    // Folders (Tidy your collection with folders)
    private val _collectionFolders = MutableStateFlow<List<CollectionFolder>>(emptyList())
    val collectionFolders: StateFlow<List<CollectionFolder>> = _collectionFolders.asStateFlow()

    private fun saveFoldersToPrefs() {
        try {
            val arr = org.json.JSONArray()
            _collectionFolders.value.forEach { folder ->
                val obj = org.json.JSONObject()
                obj.put("id", folder.id)
                obj.put("name", folder.name)
                val urlsArr = org.json.JSONArray()
                folder.feedUrls.forEach { urlsArr.put(it) }
                obj.put("feedUrls", urlsArr)
                arr.put(obj)
            }
            sharedPrefs.edit().putString("collection_folders_json", arr.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun loadFoldersFromPrefs() {
        try {
            val jsonStr = sharedPrefs.getString("collection_folders_json", null)
            if (jsonStr != null) {
                val arr = org.json.JSONArray(jsonStr)
                val list = mutableListOf<CollectionFolder>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.getString("id")
                    val name = obj.getString("name")
                    val urlsArr = obj.getJSONArray("feedUrls")
                    val urls = mutableSetOf<String>()
                    for (j in 0 until urlsArr.length()) {
                        urls.add(urlsArr.getString(j))
                    }
                    list.add(CollectionFolder(id, name, urls))
                }
                _collectionFolders.value = list
            } else {
                // Initialize default folders if empty
                _collectionFolders.value = listOf(
                    CollectionFolder(id = "1", name = "Estudos de Programação", feedUrls = setOf("https://anchor.fm/s/e5b7b9f8/podcast/rss")),
                    CollectionFolder(id = "2", name = "Negócios & Carreira", feedUrls = setOf("https://jovemnerd.com.br/feed-nerdcast/"))
                )
                saveFoldersToPrefs()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun autoGroupPodcastsByFolder() {
        val currentFeeds = _savedRssFeeds.value
        if (currentFeeds.isEmpty()) return
        
        val newFolders = mutableListOf<CollectionFolder>()
        val groupedByCategory = currentFeeds.groupBy { it.category.ifBlank { "Geral" } }
        
        groupedByCategory.forEach { (category, feeds) ->
            newFolders.add(
                CollectionFolder(
                    id = "auto_${category.hashCode()}",
                    name = category,
                    feedUrls = feeds.map { it.feedUrl }.toSet()
                )
            )
        }
        _collectionFolders.value = newFolders
        saveFoldersToPrefs()
    }

    fun createFolder(name: String) {
        val current = _collectionFolders.value.toMutableList()
        val newFolder = CollectionFolder(
            id = System.currentTimeMillis().toString(),
            name = name,
            feedUrls = emptySet()
        )
        current.add(newFolder)
        _collectionFolders.value = current
        saveFoldersToPrefs()
    }

    fun deleteFolder(folderId: String) {
        val current = _collectionFolders.value.toMutableList()
        current.removeAll { it.id == folderId }
        _collectionFolders.value = current
        saveFoldersToPrefs()
    }

    fun addFeedToFolder(folderId: String, feedUrl: String) {
        val current = _collectionFolders.value.map { folder ->
            if (folder.id == folderId) {
                folder.copy(feedUrls = folder.feedUrls + feedUrl)
            } else {
                folder
            }
        }
        _collectionFolders.value = current
        saveFoldersToPrefs()
    }

    fun removeFeedFromFolder(folderId: String, feedUrl: String) {
        val current = _collectionFolders.value.map { folder ->
            if (folder.id == folderId) {
                folder.copy(feedUrls = folder.feedUrls - feedUrl)
            } else {
                folder
            }
        }
        _collectionFolders.value = current
        saveFoldersToPrefs()
    }

    // Filtered Feed episodes based on topic personalization, language preference, and search query
    val feedEpisodes: StateFlow<List<PodcastEpisode>> = combine(
        allEpisodes,
        _selectedTopics,
        _selectedLanguages,
        _activeRssEpisode,
        combine(_searchQuery, _removedEpisodeIds) { q, r -> q to r }
    ) { episodes, topics, languages, activeRss, (query, removedIds) ->
        var baseList = episodes.filter { !removedIds.contains(it.id) }

        // Filter by selected topics (if any selected)
        if (topics.isNotEmpty()) {
            baseList = baseList.filter { ep ->
                topics.any { topic ->
                    val topicClean = topic.lowercase()
                    val keywords = when {
                        topicClean.contains("sexualidade") || topicClean.contains("afeto") || topicClean.contains("relacionamento") -> 
                            listOf("sexualidade", "sexo", "mamilos", "transfert", "afeto", "relacionamento", "amor", "casal", "intimidade")
                        topicClean.contains("música") || topicClean.contains("musica") || topicClean.contains("canto") || topicClean.contains("coral") -> 
                            listOf("música", "musica", "music", "som", "banda", "canção", "cancao", "fado", "pop", "rock", "alta fidelidade", "canto", "coral", "álbum")
                        topicClean.contains("pregação") || topicClean.contains("pregacao") || topicClean.contains("religião") || topicClean.contains("religiao") || topicClean.contains("teologia") || topicClean.contains("espiritualidade") -> 
                            listOf("pregação", "pregacao", "religião", "religiao", "deus", "fé", "fe", "bíblia", "biblia", "igreja", "sermão", "sermao", "teologia", "espiritualidade", "cristianismo", "palavra")
                        topicClean.contains("notícias") || topicClean.contains("noticias") || topicClean.contains("mídia") || topicClean.contains("reportagem") -> 
                            listOf("notícias", "noticias", "news", "jornal", "o assunto", "g1", "sic", "renascença", "renascenca", "observador", "rtp", "tsf", "reportagem", "popcasts")
                        topicClean.contains("filosofia") || topicClean.contains("história") || topicClean.contains("historia") -> 
                            listOf("filosofia", "filósofo", "pensamento", "ética", "etica", "lex fridman", "resto é história", "história", "historia")
                        topicClean.contains("política") || topicClean.contains("politica") || topicClean.contains("geopolítica") || topicClean.contains("geopolitica") -> 
                            listOf("política", "politica", "geopolítica", "geopolitica", "xadrez verbal", "governo", "eleições", "eleicoes")
                        topicClean.contains("tecnologia") || topicClean.contains("programação") || topicClean.contains("programacao") || topicClean.contains("engenharia") -> 
                            listOf("tecnologia", "tech", "programação", "programacao", "código", "codigo", "software", "ai", "ia", "nerdcast", "hipsters", "loop matinal", "engenharia")
                        topicClean.contains("saúde") || topicClean.contains("saude") || topicClean.contains("mente") || topicClean.contains("psicologia") -> 
                            listOf("saúde", "saude", "mente", "psicologia", "bem-estar", "exercício", "exercicio", "nutrição", "nutricao")
                        topicClean.contains("negócios") || topicClean.contains("negocios") || topicClean.contains("economia") || topicClean.contains("finanças") || topicClean.contains("financas") -> 
                            listOf("negócios", "negocios", "economia", "finanças", "financas", "resumo", "empreendedorismo", "gestão", "gestao")
                        topicClean.contains("ciência") || topicClean.contains("ciencia") || topicClean.contains("astronomia") -> 
                            listOf("ciência", "ciencia", "astronomia", "scicast", "science", "física", "fisica")
                        topicClean.contains("leitura") || topicClean.contains("literatura") -> 
                            listOf("leitura", "livro", "literatura", "resumocast")
                        else -> listOf(topicClean)
                    }

                    keywords.any { kw ->
                        ep.topic.contains(kw, ignoreCase = true) ||
                        ep.title.contains(kw, ignoreCase = true) ||
                        ep.description.contains(kw, ignoreCase = true) ||
                        ep.creatorName.contains(kw, ignoreCase = true)
                    }
                }
            }
        }

        // Filter by selected languages (if any selected)
        if (languages.isNotEmpty()) {
            baseList = baseList.filter { ep ->
                languages.any { selectedLang ->
                    when (selectedLang) {
                        "Português" -> ep.language.contains("portuguê", ignoreCase = true) || ep.language.equals("pt", ignoreCase = true) || ep.language.contains("portuguese", ignoreCase = true)
                        "Inglês" -> (ep.language.contains("inglê", ignoreCase = true) || ep.language.equals("en", ignoreCase = true) || ep.language.contains("english", ignoreCase = true)) && !ep.language.contains("espanho", ignoreCase = true) && !ep.language.equals("es", ignoreCase = true)
                        "Francês" -> ep.language.contains("francê", ignoreCase = true) || ep.language.equals("fr", ignoreCase = true) || ep.language.contains("french", ignoreCase = true)
                        "Espanhol" -> ep.language.contains("espanho", ignoreCase = true) || ep.language.equals("es", ignoreCase = true) || ep.language.contains("spanish", ignoreCase = true)
                        else -> ep.language.contains(selectedLang, ignoreCase = true)
                    }
                }
            }
        }

        if (query.isNotBlank() && !query.startsWith("http")) {
            baseList = baseList.filter {
                it.title.contains(query, ignoreCase = true) ||
                it.description.contains(query, ignoreCase = true) ||
                it.creatorName.contains(query, ignoreCase = true) ||
                it.topic.contains(query, ignoreCase = true)
            }
        }

        val diversifiedList = diversifyEpisodesByCreator(baseList)

        if (activeRss != null) {
            // Prepend the active RSS/YouTube episode at the top of the feed list so that it's the first element!
            listOf(activeRss) + diversifiedList.filter { it.id != activeRss.id }
        } else {
            diversifiedList
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun diversifyEpisodesByCreator(episodes: List<PodcastEpisode>): List<PodcastEpisode> {
        if (episodes.size <= 1) return episodes

        val grouped = episodes.groupBy { it.creatorName.lowercase().trim() }
            .mapValues { it.value.toMutableList() }
            .toMutableMap()

        val result = mutableListOf<PodcastEpisode>()
        var lastCreatorKey: String? = null

        while (grouped.isNotEmpty()) {
            val candidateKeys = grouped.keys.filter { it != lastCreatorKey }
            val chosenKey = if (candidateKeys.isNotEmpty()) {
                candidateKeys.maxByOrNull { grouped[it]?.size ?: 0 }!!
            } else {
                grouped.keys.first()
            }

            val queue = grouped[chosenKey]!!
            val episode = queue.removeAt(0)
            result.add(episode)
            lastCreatorKey = chosenKey

            if (queue.isEmpty()) {
                grouped.remove(chosenKey)
            }
        }

        return result
    }

    // Currently playing state
    private val _activeEpisode = MutableStateFlow<PodcastEpisode?>(null)
    val activeEpisode: StateFlow<PodcastEpisode?> = _activeEpisode.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isLoadingAudio = MutableStateFlow(false)
    val isLoadingAudio: StateFlow<Boolean> = _isLoadingAudio.asStateFlow()

    private val _isPlayingFullEpisode = MutableStateFlow(false)
    val isPlayingFullEpisode: StateFlow<Boolean> = _isPlayingFullEpisode.asStateFlow()

    private val _playbackProgress = MutableStateFlow(0f) // 0.0 to 1.0
    val playbackProgress: StateFlow<Float> = _playbackProgress.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    fun setPlaybackSpeed(speed: Float) {
        PlaybackManager.setPlaybackSpeed(speed)
    }

    val volumeBoostGains: StateFlow<Int> = PlaybackManager.volumeBoostGains
    val isTrimSilenceEnabled: StateFlow<Boolean> = PlaybackManager.isTrimSilenceEnabled
    val silenceSavedSeconds: StateFlow<Int> = PlaybackManager.silenceSavedSeconds
    val sleepTimerTimeLeft: StateFlow<Int?> = PlaybackManager.sleepTimerTimeLeft

    fun setVolumeBoostEnabled(enabled: Boolean, gainmB: Int = 2000) {
        PlaybackManager.setVolumeBoostEnabled(enabled, gainmB)
    }

    fun setTrimSilenceEnabled(enabled: Boolean) {
        PlaybackManager.setTrimSilenceEnabled(enabled)
    }

    fun startSleepTimer(minutes: Int) {
        PlaybackManager.startSleepTimer(getApplication(), minutes)
    }

    fun cancelSleepTimer() {
        PlaybackManager.cancelSleepTimer()
    }

    private val _isSummarizing = MutableStateFlow<String?>(null) // Episode ID currently summarizing
    val isSummarizing: StateFlow<String?> = _isSummarizing.asStateFlow()

    // Simulated Live Room state
    private val _liveRoom = MutableStateFlow(
        LiveRoom(
            hostName = "Estúdio CastFlow Oficial",
            title = "A Revolução do Micro-Podcast e IA na Educação Moderna",
            viewerCount = 145,
            isStreaming = false
        )
    )
    val liveRoom: StateFlow<LiveRoom> = _liveRoom.asStateFlow()

    init {
        PlaybackManager.init(getApplication(), repository)
        PlaybackManager.onTimeoutOrErrorListener = { failedEp ->
            autoAdvanceNextEpisode(failedEp)
        }

        // Sync local flows with PlaybackManager
        viewModelScope.launch {
            PlaybackManager.activeEpisode.collect { episode ->
                _activeEpisode.value = episode
                if (episode != null) {
                    val currentHistory = _listeningHistory.value.toMutableList()
                    currentHistory.removeAll { it.id == episode.id }
                    currentHistory.add(0, episode)
                    if (currentHistory.size > 30) {
                        currentHistory.removeAt(currentHistory.lastIndex)
                    }
                    _listeningHistory.value = currentHistory
                }
            }
        }
        viewModelScope.launch {
            PlaybackManager.isPlaying.collect { _isPlaying.value = it }
        }
        viewModelScope.launch {
            PlaybackManager.isLoadingAudio.collect { _isLoadingAudio.value = it }
        }
        viewModelScope.launch {
            PlaybackManager.isPlayingFullEpisode.collect { _isPlayingFullEpisode.value = it }
        }
        viewModelScope.launch {
            PlaybackManager.playbackProgress.collect { _playbackProgress.value = it }
        }
        viewModelScope.launch {
            PlaybackManager.playbackSpeed.collect { _playbackSpeed.value = it }
        }
        viewModelScope.launch {
            PlaybackManager.audioError.collect { _audioError.value = it }
        }

        viewModelScope.launch {
            repository.checkAndSeedDatabase()
            // Pull first episode to be active as default if nothing is playing
            if (PlaybackManager.activeEpisode.value == null) {
                allEpisodes.firstOrNull()?.firstOrNull()?.let {
                    _activeEpisode.value = it
                }
            }
        }

        // Live Chat Simulation when user enters live stream
        viewModelScope.launch {
            val names = listOf("Carlos_Dev", "Marcos99", "Juliana_Foco", "RodrigoStart", "Pro_Estudos", "Fernanda_M", "LucasAudio")
            val comments = listOf(
                "Sensacional esse formato de corte curto!",
                "Consigo escutar tudo enquanto trabalho sem me distrair.",
                "O resumo por IA de ontem me salvou na revisão rápida.",
                "Pedi gorjeta pro criador, ele mandou muito bem!",
                "Dá pra aprender muito em apenas 3 minutos.",
                "Essas transmissões ao vivo de áudio são ótimas.",
                "CastFlow virou meu player diário oficial!"
            )
            while (true) {
                delay(3000 + (1000..5000).random().toLong())
                if (_liveRoom.value.isStreaming) {
                    val randomSender = names.random()
                    val randomMsg = comments.random()
                    val newMsg = LiveMessage(sender = randomSender, message = randomMsg)
                    _liveRoom.update {
                        it.copy(
                            chatMessages = (it.chatMessages + newMsg).takeLast(40),
                            viewerCount = it.viewerCount + (-4..6).random()
                        )
                    }
                }
            }
        }
    }

    // Toggle Topic preference
    fun toggleTopicPreference(topic: String) {
        val current = _selectedTopics.value.toMutableSet()
        if (current.contains(topic)) {
            current.remove(topic)
        } else {
            current.add(topic)
        }
        _selectedTopics.value = current
    }

    // Clear all topics for full feed
    fun clearTopicPreferences() {
        _selectedTopics.value = emptySet()
    }

    // Toggle Language preference
    fun toggleLanguagePreference(lang: String) {
        val current = _selectedLanguages.value.toMutableSet()
        if (current.contains(lang)) {
            current.remove(lang)
        } else {
            current.add(lang)
        }
        _selectedLanguages.value = current
    }

    // Clear language preferences
    fun clearLanguagePreferences() {
        _selectedLanguages.value = emptySet()
    }

    // Fast Subscribe / Unsubscribe channel toggle
    fun toggleSubscribeChannel(creatorName: String, creatorAvatar: String, feedUrl: String = "") {
        viewModelScope.launch {
            val currentSubscribed = subscribedChannels.value
            val existing = currentSubscribed.find { 
                it.title.equals(creatorName, ignoreCase = true) || (feedUrl.isNotEmpty() && it.feedUrl == feedUrl) 
            }
            if (existing != null) {
                repository.unsubscribeChannel(existing.feedUrl)
            } else {
                val newChannel = PodcastChannel(
                    title = creatorName,
                    description = "Canal de podcast inscrito.",
                    feedUrl = if (feedUrl.isNotEmpty()) feedUrl else "https://rss.podcast.org/${creatorName.hashCode()}",
                    imageUrl = creatorAvatar,
                    category = "Inscrito"
                )
                repository.subscribeChannel(newChannel)
            }
        }
    }

    // Automatically advance to the next working episode in the feed if audio fails or stalls
    fun autoAdvanceNextEpisode(failedEp: PodcastEpisode? = null) {
        val list = feedEpisodes.value
        if (list.isEmpty()) return
        val currentId = failedEp?.id ?: activeEpisode.value?.id
        val currentIndex = list.indexOfFirst { it.id == currentId }
        val nextIndex = if (currentIndex != -1 && currentIndex + 1 < list.size) currentIndex + 1 else 0
        val nextEp = list[nextIndex]
        if (nextEp.id != currentId) {
            playEpisode(nextEp, forceFull = true)
        }
    }

    // Actions
    fun selectEpisode(episode: PodcastEpisode) {
        _activeEpisode.value = episode
        if (episode.topic == "RSS") {
            _activeRssEpisode.value = episode
        } else {
            _activeRssEpisode.value = null
        }
    }

    fun playEpisode(episode: PodcastEpisode, forceFull: Boolean = true, initialPosition: Long? = null) {

        val previous = _activeEpisode.value
        if (previous != null && previous.id != episode.id) {
            addToWaitingList(previous)
        }
        if (episode.topic == "RSS") {
            _activeRssEpisode.value = episode
        } else {
            _activeRssEpisode.value = null
        }
        PlaybackManager.playEpisode(getApplication(), episode, forceFull, initialPosition = initialPosition)
    }

    fun transferPlaybackFromFeed(episode: PodcastEpisode) {
        val position = com.example.data.FeedPlaybackManager.getCurrentPosition()
        com.example.data.FeedPlaybackManager.pausePlayback()
        playEpisode(episode, forceFull = true, initialPosition = position)
    }

    fun togglePlayPause() {
        PlaybackManager.togglePlayPause(getApplication())
    }

    fun seekTo(progress: Float) {
        PlaybackManager.seekTo(getApplication(), progress)
    }

    fun seekToMs(targetMs: Int) {
        PlaybackManager.seekToMs(getApplication(), targetMs)
    }

    fun skipForward10s() {
        PlaybackManager.skipForward(getApplication())
    }

    fun skipBackward10s() {
        PlaybackManager.skipBackward(getApplication())
    }

    override fun onCleared() {
        super.onCleared()
        // Do not release or stop the player on VM clear, allowing the foreground service to handle playback!
    }

    fun toggleLike(episodeId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.toggleLikeEpisode(episodeId)
            // Update active episode state if needed
            if (_activeEpisode.value?.id == episodeId) {
                _activeEpisode.update { it?.copy(isLiked = !it.isLiked, likesCount = if (it.isLiked) it.likesCount - 1 else it.likesCount + 1) }
            }
        }
    }

    fun deleteEpisode(episode: PodcastEpisode) {
        _removedEpisodeIds.update { it + episode.id }
        removeFromWaitingList(episode)
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteEpisode(episode)
            if (_activeEpisode.value?.id == episode.id) {
                stopPlayback()
            }
        }
    }

    fun toggleSaveOffline(episodeId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.toggleDownloadEpisode(episodeId)
            if (_activeEpisode.value?.id == episodeId) {
                _activeEpisode.update { it?.copy(isSavedForOffline = !it.isSavedForOffline, isDownloaded = !it.isSavedForOffline) }
            }
        }
    }

    fun toggleSaveOfflineWithEpisode(episode: PodcastEpisode) {
        viewModelScope.launch(Dispatchers.IO) {
            val dbEpisode = repository.getEpisodeById(episode.id)
            if (dbEpisode == null) {
                repository.insertEpisode(episode)
            }
            repository.toggleDownloadEpisode(episode.id)
            if (_activeEpisode.value?.id == episode.id) {
                _activeEpisode.update { it?.copy(isSavedForOffline = !it.isSavedForOffline, isDownloaded = !it.isSavedForOffline) }
            }
        }
    }

    private val _storageLimitMB = MutableStateFlow(1000) // Default 1000MB (1GB)
    val storageLimitMB = _storageLimitMB.asStateFlow()

    fun setStorageLimitMB(limit: Int) {
        _storageLimitMB.value = limit
    }

    fun clearAllOfflineEpisodes() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearAllOfflineEpisodes()
            _activeEpisode.update { active ->
                active?.copy(isSavedForOffline = false, isDownloaded = false)
            }
        }
    }

    fun generateSummary(episode: PodcastEpisode) {
        viewModelScope.launch(Dispatchers.IO) {
            _isSummarizing.value = episode.id
            repository.generateAndSaveAISummary(episode)
            _isSummarizing.value = null
            // Update active episode state if summarized
            val updated = repository.getEpisodeById(episode.id)
            if (updated != null && _activeEpisode.value?.id == episode.id) {
                _activeEpisode.value = updated
            }
        }
    }

    fun createPlaylist(name: String, theme: String, episodes: List<PodcastEpisode>) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.createPlaylist(name, theme, episodes.map { it.id })
        }
    }

    fun deletePlaylist(playlist: Playlist) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deletePlaylist(playlist)
        }
    }

    // Tipping
    fun sendTipToCreator(creatorName: String, amount: Int, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val success = repository.tipCreator(creatorName, amount)
            viewModelScope.launch(Dispatchers.Main) {
                if (success) {
                    onSuccess()
                } else {
                    onError("Saldo de moedas virtuais insuficiente! Complete mais desafios sazonais.")
                }
            }
        }
    }

    // Gamification claim
    fun claimChallenge(challengeId: String, rewardPoints: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.claimDailyChallenge(challengeId, rewardPoints)
        }
    }

    // Live Room Controls
    fun toggleLiveStream() {
        val currentState = _liveRoom.value.isStreaming
        _liveRoom.update {
            it.copy(
                isStreaming = !currentState,
                isUserSpeaking = false,
                chatMessages = if (!currentState) {
                    listOf(
                        LiveMessage("Sistema", "Você entrou na transmissão de áudio de baixa latência!", isSystem = true),
                        LiveMessage("Sistema", "A transmissão está ativa. Interaja enviando chat ou pedindo a palavra.", isSystem = true)
                    )
                } else {
                    emptyList()
                }
            )
        }
    }

    fun sendLiveChatMessage(text: String) {
        if (text.isBlank()) return
        val msg = LiveMessage(sender = "Você (Ouvinte)", message = text)
        _liveRoom.update {
            it.copy(chatMessages = (it.chatMessages + msg).takeLast(40))
        }
    }

    fun requestToSpeak() {
        _liveRoom.update {
            val newSpeaking = !it.isUserSpeaking
            val systemMsg = if (newSpeaking) {
                LiveMessage("Sistema", "Sua solicitação de fala foi aprovada! Seu microfone está ativo no palco principal.", isSystem = true)
            } else {
                LiveMessage("Sistema", "Você voltou para a plateia de ouvintes silenciosos.", isSystem = true)
            }
            it.copy(
                isUserSpeaking = newSpeaking,
                chatMessages = (it.chatMessages + systemMsg).takeLast(40)
            )
        }
    }

    // Real search, play and download integrations for YouTube or RSS direct links
    fun addAndPlayYoutubeVideo(urlOrId: String, context: android.content.Context) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingAudio.value = true
            val videoId = extractYoutubeVideoId(urlOrId)
            if (videoId == null) {
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(context, "Link do YouTube inválido!", android.widget.Toast.LENGTH_SHORT).show()
                    _isLoadingAudio.value = false
                }
                return@launch
            }

            val details = fetchYoutubeVideoDetailsOembed(videoId)
            val title = details?.first ?: "Vídeo do YouTube"
            val author = details?.second ?: "Canal do YouTube"
            val thumbnail = details?.third ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            val streamUrl = fetchYoutubeAudioStream(videoId)

            val newEpisode = PodcastEpisode(
                id = "yt_$videoId",
                title = title,
                description = "Conteúdo real importado via busca em tempo real do YouTube. Respeitamos todos os direitos autorais, redirecionando para a reprodução integral na plataforma original.",
                creatorName = author,
                creatorAvatar = thumbnail,
                topic = "YouTube Busca",
                audioUrl = streamUrl,
                cutStartMs = 0L,
                cutEndMs = 180000L,
                fullDuration = "15:00",
                cutDuration = "3:00",
                youtubeUrl = "https://www.youtube.com/watch?v=$videoId",
                likesCount = 285,
                sharesCount = 54,
                tipsCount = 10,
                summaryText = null
            )

            // Save to local database cache
            repository.insertEpisode(newEpisode)

            withContext(Dispatchers.Main) {
                _activeRssEpisode.value = newEpisode
                playEpisode(newEpisode, forceFull = true)
                android.widget.Toast.makeText(context, "Importado e reproduzindo: $title", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun addAndPlayRssFeed(url: String, context: android.content.Context) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingAudio.value = true
            try {
                val episodes = parseRssFeedNetwork(url)
                if (episodes.isNotEmpty()) {
                    for (ep in episodes.take(15)) {
                        repository.insertEpisode(ep)
                    }
                    val latestEp = episodes.first()
                    withContext(Dispatchers.Main) {
                        _activeRssEpisode.value = latestEp
                        playEpisode(latestEp, forceFull = true)
                        android.widget.Toast.makeText(context, "Feed RSS importado! Reproduzindo: ${latestEp.title}", android.widget.Toast.LENGTH_SHORT).show()
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        android.widget.Toast.makeText(context, "Nenhum episódio encontrado neste feed RSS.", android.widget.Toast.LENGTH_SHORT).show()
                        _isLoadingAudio.value = false
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(context, "Erro ao processar ou ler feed RSS.", android.widget.Toast.LENGTH_SHORT).show()
                    _isLoadingAudio.value = false
                }
            }
        }
    }

    private fun extractYoutubeVideoId(url: String): String? {
        if (url.length in 11..12 && !url.contains("/")) return url
        val patterns = listOf(
            "v=([a-zA-Z0-9_-]{11})",
            "be/([a-zA-Z0-9_-]{11})",
            "embed/([a-zA-Z0-9_-]{11})",
            "shorts/([a-zA-Z0-9_-]{11})"
        )
        for (pattern in patterns) {
            val regex = pattern.toRegex()
            val match = regex.find(url)
            if (match != null) {
                return match.groupValues[1]
            }
        }
        return null
    }

    private suspend fun fetchYoutubeVideoDetailsOembed(videoId: String): Triple<String, String, String>? {
        return withContext(Dispatchers.IO) {
            try {
                val url = URL("https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=$videoId&format=json")
                val connection = url.openConnection() as java.net.HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 5000
                connection.readTimeout = 5000
                if (connection.responseCode == 200) {
                    val jsonText = connection.inputStream.bufferedReader().use { it.readText() }
                    val titleRegex = "\"title\"\\s*:\\s*\"([^\"]+)\"".toRegex()
                    val authorRegex = "\"author_name\"\\s*:\\s*\"([^\"]+)\"".toRegex()
                    val thumbnailRegex = "\"thumbnail_url\"\\s*:\\s*\"([^\"]+)\"".toRegex()

                    val title = titleRegex.find(jsonText)?.groupValues?.get(1) ?: "Vídeo do YouTube"
                    val author = authorRegex.find(jsonText)?.groupValues?.get(1) ?: "YouTube Creator"
                    val thumbnail = thumbnailRegex.find(jsonText)?.groupValues?.get(1) ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

                    Triple(decodeUnicodeEscapes(title), decodeUnicodeEscapes(author), thumbnail)
                } else {
                    null
                }
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
    }

    private suspend fun fetchYoutubeAudioStream(videoId: String): String {
        return withContext(Dispatchers.IO) {
            val instances = listOf(
                "https://pipedapi.kavin.rocks/streams/$videoId",
                "https://api.piped.yt/streams/$videoId",
                "https://pipedapi.tokhmi.xyz/streams/$videoId"
            )
            for (apiUrl in instances) {
                try {
                    val url = URL(apiUrl)
                    val connection = url.openConnection() as java.net.HttpURLConnection
                    connection.requestMethod = "GET"
                    connection.connectTimeout = 4000
                    connection.readTimeout = 4000
                    if (connection.responseCode == 200) {
                        val jsonText = connection.inputStream.bufferedReader().use { it.readText() }
                        val urlRegex = "\"url\"\\s*:\\s*\"([^\"]+)\"".toRegex()
                        val matches = urlRegex.findAll(jsonText).map { it.groupValues[1] }.toList()
                        val streamUrl = matches.find { it.contains("googlevideo.com") || it.contains("/videoplayback") }
                            ?: matches.firstOrNull()
                        if (streamUrl != null) {
                            val decodedUrl = decodeUnicodeEscapes(streamUrl).replace("\\/", "/")
                            if (decodedUrl.startsWith("http")) {
                                return@withContext decodedUrl
                            }
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            "https://yewtu.be/latest_version?id=$videoId&itag=140"
        }
    }

    private fun decodeUnicodeEscapes(input: String): String {
        try {
            val regex = "\\\\u([0-9a-fA-F]{4})".toRegex()
            return regex.replace(input) { matchResult ->
                val hex = matchResult.groupValues[1]
                val char = hex.toInt(16).toChar()
                char.toString()
            }
        } catch (e: Exception) {
            return input
        }
    }
}
