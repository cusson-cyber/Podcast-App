package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.example.data.api.ApplePodcastClient
import com.example.data.api.ApplePodcastResult
import com.example.data.database.RssChannel
import com.example.data.repository.CastRepository
import com.example.data.repository.RemoteConfigRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

internal class CastFeedSearchDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: CastRepository,
    private val remoteConfigRepository: RemoteConfigRepository,
    private val setRssError: (String?) -> Unit
) {
    private val _curatedRssFeeds = MutableStateFlow<List<RssChannel>>(emptyList())
    val curatedRssFeeds: StateFlow<List<RssChannel>> = _curatedRssFeeds.asStateFlow()

    private val _trendingPodcasts = MutableStateFlow<List<ApplePodcastResult>>(emptyList())
    val trendingPodcasts: StateFlow<List<ApplePodcastResult>> = _trendingPodcasts.asStateFlow()

    private val _categorySpecificPodcasts = MutableStateFlow<List<ApplePodcastResult>>(emptyList())
    val categorySpecificPodcasts: StateFlow<List<ApplePodcastResult>> = _categorySpecificPodcasts.asStateFlow()

    private val _searchResults = MutableStateFlow<List<RssChannel>>(emptyList())
    val searchResults: StateFlow<List<RssChannel>> = _searchResults.asStateFlow()

    private val _isSearchingNetwork = MutableStateFlow(false)
    val isSearchingNetwork: StateFlow<Boolean> = _isSearchingNetwork.asStateFlow()

    fun setCuratedChannels(channels: List<RssChannel>) {
        _curatedRssFeeds.value = channels
    }

    fun addCuratedChannel(channel: RssChannel) {
        _curatedRssFeeds.update { list ->
            if (list.none { it.feedUrl == channel.feedUrl }) list + channel else list
        }
    }

    fun clearCategoryPodcasts() {
        _categorySpecificPodcasts.value = emptyList()
    }

    fun fetchCategoryPodcasts(category: String) {
        if (category == "Todos") return
        scope.launch(Dispatchers.IO) {
            try {
                val termPt = if (category.contains("&")) category.split("&")[0].trim() else category
                val termEn = when (termPt) {
                    "Notícias" -> "News"
                    "Tecnologia" -> "Technology"
                    "Negócios" -> "Business"
                    "Finanças" -> "Finance"
                    "Sociedade" -> "Society"
                    "Família" -> "Family"
                    "Religião" -> "Religion"
                    "Comédia" -> "Comedy"
                    "Educação" -> "Education"
                    "Desporto" -> "Sports"
                    "Saúde" -> "Health"
                    "Música" -> "Music"
                    else -> termPt
                }
                _categorySpecificPodcasts.value = ApplePodcastClient.searchMultiRegion("$termPt $termEn", limitPerRegion = 50)
            } catch (e: Exception) {
                Log.e("CastFlow", "Error fetching category results: ${e.message}")
            }
        }
    }

    fun fetchTrending() {
        scope.launch(Dispatchers.IO) {
            try {
                val response = ApplePodcastClient.apiService.searchPodcasts(term = "popular")
                _trendingPodcasts.value = response.results
            } catch (e: Exception) {
                Log.e("CastFlow", "Error fetching trending: ${e.message}")
            }
        }
    }

    fun fetchInitialCuratedFeeds() {
        scope.launch(Dispatchers.IO) {
            val curatedCategories = remoteConfigRepository.getCuratedCategories().first()
            val categoriesToLoad = if (curatedCategories.isNotEmpty()) {
                curatedCategories.map { it.categoryName }
            } else {
                listOf("Notícias", "Tecnologia", "Geopolítica", "Ciência")
            }

            val results = mutableListOf<RssChannel>()
            coroutineScope {
                val jobs = categoriesToLoad.map { category ->
                    async {
                        withTimeoutOrNull(10000L) {
                            try {
                                val encodedQuery = URLEncoder.encode("$category em português", "UTF-8")
                                val urlStr = "${ApplePodcastClient.currentBaseUrl}search?media=podcast&limit=5&term=$encodedQuery"
                                val connection = URL(urlStr).openConnection() as HttpURLConnection
                                connection.connectTimeout = 10000
                                connection.readTimeout = 15000
                                connection.instanceFollowRedirects = true
                                connection.setRequestProperty(
                                    "User-Agent",
                                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/91.0.4472.124 Safari/537.36"
                                )
                                if (connection.responseCode == 200) {
                                    val contentType = connection.contentType ?: ""
                                    if (contentType.contains("text/html", ignoreCase = true)) {
                                        return@withTimeoutOrNull emptyList<RssChannel>()
                                    }
                                    val jsonText = connection.inputStream.bufferedReader().use { it.readText() }
                                    parseiTunesSearchJson(jsonText)
                                } else {
                                    emptyList()
                                }
                            } catch (e: Exception) {
                                Log.e("CastFlowRSS", "Erro ao carregar feeds da categoria $category: ${e.message}")
                                emptyList()
                            }
                        } ?: emptyList()
                    }
                }
                jobs.forEach { results.addAll(it.await()) }
            }

            _curatedRssFeeds.value = results.distinctBy { it.feedUrl }
            val rssFeedItems = _curatedRssFeeds.value.take(5).map {
                CastRepository.RssFeedItem(it.feedUrl, it.category, it.title, "Português")
            }
            try {
                repository.syncEpisodesFromFeeds(rssFeedItems)
            } catch (e: Exception) {
                Log.e("CastFlowRSS", "Erro na sincronização de episódios: ${e.message}")
            }
        }
    }

    fun searchPodcastsOnNetwork(query: String) {
        if (query.isBlank()) {
            _searchResults.value = emptyList()
            return
        }
        _isSearchingNetwork.value = true
        setRssError(null)
        scope.launch(Dispatchers.IO) {
            try {
                val encodedQuery = URLEncoder.encode(query, "UTF-8")
                val urlStr = "${ApplePodcastClient.currentBaseUrl}search?media=podcast&limit=24&term=$encodedQuery"
                val connection = URL(urlStr).openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 12000
                connection.readTimeout = 15000
                connection.instanceFollowRedirects = true
                connection.setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/91.0.4472.124 Safari/537.36"
                )
                val responseCode = connection.responseCode
                if (responseCode == 200) {
                    val contentType = connection.contentType ?: ""
                    if (contentType.contains("text/html", ignoreCase = true)) {
                        setRssError("A busca retornou um formato inesperado.")
                        _searchResults.value = emptyList()
                    } else {
                        val jsonText = connection.inputStream.bufferedReader().use { it.readText() }
                        _searchResults.value = try {
                            parseiTunesSearchJson(jsonText)
                        } catch (_: Exception) {
                            emptyList()
                        }
                    }
                } else {
                    setRssError("Erro no catálogo global ($responseCode)")
                    _searchResults.value = emptyList()
                }
            } catch (_: UnknownHostException) {
                setRssError("Sem ligação à internet.")
                _searchResults.value = emptyList()
            } catch (_: SocketTimeoutException) {
                setRssError("Tempo de resposta excedido.")
                _searchResults.value = emptyList()
            } catch (e: Exception) {
                Log.e("CastFlowRSS", "Erro em searchPodcastsOnNetwork: ${e.message}")
                setRssError("Ocorreu um erro na pesquisa.")
                _searchResults.value = emptyList()
            } finally {
                _isSearchingNetwork.value = false
            }
        }
    }

    fun isWifi(): Boolean = try {
        val cm = application.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = cm.activeNetwork
        val capabilities = cm.getNetworkCapabilities(activeNetwork)
        capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    } catch (_: Exception) {
        true
    }

    private fun parseiTunesSearchJson(jsonText: String): List<RssChannel> {
        val channels = mutableListOf<RssChannel>()
        try {
            val resultsArray = JSONObject(jsonText).getJSONArray("results")
            for (i in 0 until resultsArray.length()) {
                val item = resultsArray.getJSONObject(i)
                val collectionName = item.optString("collectionName") ?: ""
                val artistName = item.optString("artistName") ?: ""
                val feedUrl = item.optString("feedUrl") ?: ""
                val artworkUrl = item.optString("artworkUrl600")?.ifEmpty { item.optString("artworkUrl100") } ?: ""
                val category = item.optString("primaryGenreName") ?: "Podcast"

                if (feedUrl.isNotEmpty() && collectionName.isNotEmpty()) {
                    if (collectionName.contains("Español", ignoreCase = true) ||
                        collectionName.contains("Noticias", ignoreCase = true) ||
                        category.contains("Spanish", ignoreCase = true)
                    ) {
                        continue
                    }
                    channels.add(
                        RssChannel(
                            title = collectionName,
                            description = "Por $artistName. Categoria: $category.",
                            feedUrl = feedUrl,
                            imageUrl = artworkUrl,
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
}
