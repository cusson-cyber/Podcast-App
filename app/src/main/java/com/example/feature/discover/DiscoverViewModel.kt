package com.example.feature.discover

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.UserPreferencesRepository
import com.example.data.api.AppleDirectorySearchDataSource
import com.example.data.database.PodcastChannel
import com.example.data.repository.CastRepository
import com.example.data.repository.LydraSheetRepository
import com.example.feature.discover.state.DiscoverUiIntent
import com.example.feature.discover.state.DiscoverUiState
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class DiscoverViewModel(application: Application) : AndroidViewModel(application) {
    private val lydraSheetRepository = LydraSheetRepository.getInstance(application)
    private val remoteConfigRepository = com.example.data.repository.RemoteConfigRepository(application)
    private val repository = CastRepository(
        application,
        remoteConfigRepository,
        com.example.data.rss.RssParser()
    )
    private val userPrefs = UserPreferencesRepository(application)
    private val appleSearchDataSource = AppleDirectorySearchDataSource()

    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _isRefreshing = MutableStateFlow(false)

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("DiscoverViewModel", "Coroutine exception caught: ${throwable.localizedMessage}", throwable)
        _errorMessage.value = "Erro inesperado: ${throwable.localizedMessage ?: "Falha na operação"}"
        _isRefreshing.value = false
    }

    init {
        com.example.core.worker.CuratedFeedSyncWorker.enqueue(application)
        refreshData(forceRefresh = false)
    }

    fun refreshData(forceRefresh: Boolean) {
        viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
            _isRefreshing.value = true
            _errorMessage.value = null
            try {
                Log.d("DiscoverViewModel", "Sincronizando com Google Sheets (CMS LydraSheet, force=$forceRefresh)...")
                val result = lydraSheetRepository.fetchAndSyncSheet(forceRefresh = forceRefresh)
                if (result.isFailure) {
                    val ex = result.exceptionOrNull()
                    Log.e("DiscoverViewModel", "Erro ao obter planilha", ex)
                    if (_featuredChannels.value.isEmpty()) {
                        _errorMessage.value = "Falha ao sincronizar planilha: ${ex?.localizedMessage ?: "Erro de rede"}"
                    }
                } else {
                    Log.d("DiscoverViewModel", "Planilha LydraSheet sincronizada com sucesso.")
                }
            } catch (e: UnknownHostException) {
                Log.e("DiscoverViewModel", "Sem conexão", e)
                if (_featuredChannels.value.isEmpty()) {
                    _errorMessage.value = "Sem ligação à internet. Verifique a sua rede."
                }
            } catch (e: SSLHandshakeException) {
                Log.e("DiscoverViewModel", "SSL error", e)
                if (_featuredChannels.value.isEmpty()) {
                    _errorMessage.value = "Erro de segurança na ligação (SSL). Verifique a data do dispositivo."
                }
            } catch (e: Exception) {
                Log.e("DiscoverViewModel", "Erro inesperado na sincronização", e)
                if (_featuredChannels.value.isEmpty()) {
                    _errorMessage.value = "Falha ao carregar catálogo: ${e.localizedMessage ?: "Erro de rede"}"
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    // Categorias dinâmicas obtidas da coluna 'categoryName' da planilha do Google Sheets
    private val _categories = lydraSheetRepository.categories

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()
    
    private val _isSearching = MutableStateFlow(false)
    private val _isRssLoading = MutableStateFlow(false)
    
    data class DiscoverFilters(
        val category: String = "Todos",
        val region: String = "Todos",
        val language: String = "Todas",
        val duration: String = "Qualquer"
    )
    private val _filters = MutableStateFlow(DiscoverFilters())

    // 1. Destaques principais (sectionPlacement == 'destaques')
    private val _featuredChannels = lydraSheetRepository.getFeedsBySection("destaques")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // 2. Top Charts (sectionPlacement == 'top_charts')
    private val _topCharts = lydraSheetRepository.getFeedsBySection("top_charts")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // 3. Trending agora (mapeado para canais de alta popularidade da planilha)
    private val _trendingNow = lydraSheetRepository.getFeedsBySection("top_charts")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // 4. Novos e Notáveis (sectionPlacement == 'novos_notaveis')
    private val _newAndNotable = lydraSheetRepository.getFeedsBySection("novos_notaveis")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // 5. Destaques Locais (sectionPlacement == 'destaques_locais')
    private val _destaquesLocais = lydraSheetRepository.getFeedsBySection("destaques_locais")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // 6. Curadoria editorial (sectionPlacement == 'curadoria' ou filtrada pela categoria selecionada)
    private val _curatedRss = _filters.map { it.category }
        .distinctUntilChanged()
        .flatMapLatest { category ->
            if (category == "Todos" || category.isBlank()) {
                lydraSheetRepository.getFeedsBySection("curadoria")
            } else {
                lydraSheetRepository.getFeedsByCategory(category)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _rssSearchResults = MutableStateFlow<List<PodcastChannel>>(emptyList())
    private val _directRssChannel = MutableStateFlow<PodcastChannel?>(null)
    private val _rssError = MutableStateFlow<String?>(null)
    private val _appleSearchResults = MutableStateFlow<List<PodcastChannel>>(emptyList())
    private val _isAppleSearching = MutableStateFlow(false)
    private val _appleSearchError = MutableStateFlow<String?>(null)

    private val lookupCoordinator = DiscoverLookupCoordinator(
        scope = viewModelScope,
        repository = repository,
        appleSearchDataSource = appleSearchDataSource,
        searchQuery = _searchQuery,
        rssSearchResults = _rssSearchResults,
        directRssChannel = _directRssChannel,
        rssError = _rssError,
        isRssLoading = _isRssLoading,
        appleSearchResults = _appleSearchResults,
        isAppleSearching = _isAppleSearching,
        appleSearchError = _appleSearchError
    )

    private val _subscribedIds = repository.allSubscribedChannels
        .map { it.map { ch -> ch.feedUrl }.toSet() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private val _allFilteredChannels = combine(
        repository.allChannels,
        _subscribedIds,
        _filters
    ) { allChannels, subscribedIds, filters ->
        allChannels.filter { channel ->
            val matchCategory = filters.category == "Todos" ||
                channel.category.contains(filters.category, ignoreCase = true) ||
                filters.category.contains(channel.category, ignoreCase = true)

            val matchRegion = filters.region == "Todos" || filters.region == "Todas" ||
                channel.region.contains(filters.region, ignoreCase = true) ||
                filters.region.contains(channel.region, ignoreCase = true)

            val matchLanguage = filters.language == "Todas" || filters.language == "Todos" ||
                channel.language.contains(filters.language, ignoreCase = true) ||
                filters.language.contains(channel.language, ignoreCase = true)
            
            val matchDuration = filters.duration == "Qualquer" || channel.duration == filters.duration
            
            val notSubscribed = !subscribedIds.contains(channel.feedUrl)

            matchCategory && matchRegion && matchLanguage && matchDuration && notSubscribed
        }.sortedByDescending { it.authorityScore }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _recommendedChannels = combine(
        _allFilteredChannels,
        userPrefs.userBehaviorProfileFlow.conflate()
    ) { filteredChannels, profile ->
        filteredChannels.filter { channel ->
            val catWeight = profile.categoryWeights[channel.category] ?: 0.5f
            catWeight > 0.6f
        }.sortedByDescending { channel -> (profile.categoryWeights[channel.category] ?: 0.5f) * channel.authorityScore }
         .distinctBy { it.feedUrl }
         .take(10)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _searchResults = combine(
        _searchQuery.debounce(150).distinctUntilChanged(),
        repository.allChannels.conflate(),
        _rssSearchResults
    ) { query, allChannels, rssResults ->
        if (query.isBlank()) return@combine emptyList<PodcastChannel>()
        
        val queryLower = query.trim().lowercase()
        val list = allChannels.filter { channel ->
            channel.title.lowercase().contains(queryLower) ||
            channel.description.lowercase().contains(queryLower) ||
            channel.category.lowercase().contains(queryLower)
        }.toMutableList()
        
        rssResults.forEach { rss ->
            val rssKey = AppleDirectorySearchDataSource.normalizeFeedUrlKey(rss.feedUrl)
            if (list.none { AppleDirectorySearchDataSource.normalizeFeedUrlKey(it.feedUrl) == rssKey }) {
                list.add(rss)
            }
        }
        list.sortedByDescending { it.authorityScore }
            .distinctBy { AppleDirectorySearchDataSource.normalizeFeedUrlKey(it.feedUrl).ifBlank { it.feedUrl } }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- Grouped Flows to simplify combination and prevent index errors ---

    private val _rssStatus = combine(
        _directRssChannel,
        _rssError,
        _isRssLoading
    ) { channel, rssError, rssLoading ->
        Triple(channel, rssError, rssLoading)
    }

    private val _appleStatus = combine(
        _appleSearchResults,
        _isAppleSearching,
        _appleSearchError
    ) { results, loading, error ->
        DiscoverAppleSearchStatus(results, loading, error)
    }

    private val _uiStatus = combine(
        _isSearching,
        _errorMessage,
        _isRefreshing,
        _rssStatus,
        _appleStatus
    ) { searching, error, refreshing, rssStatus, appleStatus ->
        DiscoverUiStatusBundle(
            isSearching = searching,
            errorMessage = error,
            isRefreshing = refreshing,
            directRssChannel = rssStatus.first,
            rssError = rssStatus.second,
            isRssLoading = rssStatus.third,
            appleStatus = appleStatus
        )
    }

    private val _contentFlow = combine(
        combine(_allFilteredChannels, _recommendedChannels, _searchResults, _curatedRss, _featuredChannels) { a, b, c, d, e -> listOf(a, b, c, d, e) },
        combine(_topCharts, _trendingNow, _newAndNotable, _destaquesLocais) { a, b, c, d -> listOf(a, b, c, d) }
    ) { part1, part2 ->
        part1 + part2
    }

    val uiState: StateFlow<DiscoverUiState> = combine(
        _contentFlow,
        _uiStatus,
        _filters,
        _categories,
        _subscribedIds
    ) { content, status, filters, categories, subscribedIds ->
        buildDiscoverUiState(
            content = content,
            status = status,
            filters = filters,
            categories = categories,
            subscribedIds = subscribedIds
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DiscoverUiState.Loading)

    private val _isSubscribing = MutableStateFlow<Set<String>>(emptySet())
    
    private val _uiEvents = Channel<String>()
    val uiEvents = _uiEvents.receiveAsFlow()

    fun handleIntent(intent: DiscoverUiIntent) {
        when (intent) {
            is DiscoverUiIntent.Search -> {
                _searchQuery.value = intent.query
                _isSearching.value = intent.query.isNotBlank()
                val trimmed = intent.query.trim()
                if (com.example.data.rss.OpmlManager.looksLikeFeedOrUrl(trimmed)) {
                    lookupCoordinator.cancelAppleDirectorySearch()
                    lookupCoordinator.lookupDirectRssUrl(trimmed, debounceMs = 400L)
                } else {
                    lookupCoordinator.clearRssState(clearSearchResults = true)
                    lookupCoordinator.scheduleAppleDirectorySearch(trimmed)
                }
            }
            is DiscoverUiIntent.SubmitRssUrl -> {
                val trimmed = intent.url.trim()
                if (trimmed.isNotBlank()) {
                    lookupCoordinator.cancelAppleDirectorySearch()
                    _searchQuery.value = trimmed
                    _isSearching.value = true
                    lookupCoordinator.lookupDirectRssUrl(trimmed, debounceMs = 0L)
                }
            }
            is DiscoverUiIntent.ClearRssState -> lookupCoordinator.clearRssState(clearSearchResults = false)
            is DiscoverUiIntent.RetryAppleSearch -> {
                val trimmed = _searchQuery.value.trim()
                if (trimmed.length >= AppleDirectorySearchDataSource.MIN_QUERY_LENGTH &&
                    !com.example.data.rss.OpmlManager.looksLikeFeedOrUrl(trimmed)
                ) {
                    lookupCoordinator.scheduleAppleDirectorySearch(trimmed, debounceMs = 0L, bypassCache = true)
                }
            }
            is DiscoverUiIntent.FilterByCategory -> {
                _filters.value = _filters.value.copy(category = intent.category)
            }
            is DiscoverUiIntent.FilterBy -> {
                _filters.value = _filters.value.copy(
                    region = intent.region,
                    language = intent.language,
                    duration = intent.duration
                )
            }
            is DiscoverUiIntent.Refresh -> {
                refreshData(forceRefresh = true)
            }
            is DiscoverUiIntent.ToggleSubscription -> {
                val subId = intent.podcast.feedUrl
                if (_isSubscribing.value.contains(subId)) return

                viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
                    _isSubscribing.value += subId
                    val subscribedIds = (uiState.value as? DiscoverUiState.Success)?.subscribedChannelIds.orEmpty()
                    try {
                        executeToggleDiscoverSubscription(
                            application = getApplication(),
                            repository = repository,
                            podcast = intent.podcast,
                            subscribedIds = subscribedIds,
                            uiEvents = _uiEvents
                        )
                    } finally {
                        _isSubscribing.value -= subId
                    }
                }
            }
        }
    }

    fun openPodcastChannel(channel: PodcastChannel, onNavigate: (String) -> Unit) {
        com.example.data.api.NavigationStagingCache.stageChannel(channel)
        val navTarget = com.example.data.api.AppleIdAndUrlHelper.resolveChannelNavTarget(
            feedUrl = channel.feedUrl,
            channelId = channel.channelId,
            creatorName = channel.title
        )
        viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
            try {
                if (channel.feedUrl.isNotBlank()) {
                    repository.upsertChannel(channel)
                }
            } catch (e: Exception) {
                Log.e("DiscoverViewModel", "Erro ao persistir canal Apple: ${e.message}")
            }
            withContext(Dispatchers.Main) {
                if (navTarget.isNotBlank()) {
                    onNavigate(navTarget)
                }
            }
        }
    }
}
