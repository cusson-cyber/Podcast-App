package com.example.feature.discover

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.UserPreferencesRepository
import com.example.data.api.AppleDirectorySearchDataSource
import com.example.data.database.PodcastChannel
import com.example.data.repository.CastRepository
import com.example.data.repository.CloudSyncRepository
import com.example.data.repository.CuratedFeedsFirestoreRepository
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

    private val curatedFirestoreRepo = CuratedFeedsFirestoreRepository.getInstance(application)
    private val selectedDiscoveryRegion: StateFlow<DiscoveryRegion> = DiscoveryRegionPrefs.regionFlow
    private val selectedCategoryMode: StateFlow<DiscoveryCategoryMode> = DiscoveryCategoryPrefsStore.modeFlow
    private val selectedCategoryKeys: StateFlow<Set<String>> = DiscoveryCategoryPrefsStore.selectedKeysFlow
    private val _firestoreRegionChannels = MutableStateFlow<List<PodcastChannel>>(emptyList())
    private val _firestoreRegionItems = MutableStateFlow<List<com.example.data.model.CuratedFeedItem>>(emptyList())

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("DiscoverViewModel", "Coroutine exception caught: ${throwable.localizedMessage}", throwable)
        _errorMessage.value = "Erro inesperado: ${throwable.localizedMessage ?: "Falha na operação"}"
        _isRefreshing.value = false
    }

    init {
        com.example.core.worker.CuratedFeedSyncWorker.enqueue(application)
        val initialRegion = DiscoveryRegionPrefs.get(application)
        DiscoveryCategoryPrefsStore.getMode(application)
        val cachedItems = curatedFirestoreRepo.getCached(initialRegion)
        _firestoreRegionItems.value = cachedItems
        _firestoreRegionChannels.value = cachedItems.map { CuratedFeedsFirestoreRepository.toPodcastChannel(it) }
        refreshFirestoreRegionFeeds(initialRegion, forceRefresh = false)
        refreshData(forceRefresh = false)
    }

    private fun refreshFirestoreRegionFeeds(region: DiscoveryRegion, forceRefresh: Boolean) {
        viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
            val items = curatedFirestoreRepo.fetchByRegion(region, forceRefresh = forceRefresh)
            if (DiscoveryRegionPrefs.get(getApplication()) == region) {
                _firestoreRegionItems.value = items
                _firestoreRegionChannels.value = items.map { CuratedFeedsFirestoreRepository.toPodcastChannel(it) }
            }
        }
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
        combine(_topCharts, _trendingNow, _newAndNotable, _destaquesLocais) { a, b, c, d -> listOf(a, b, c, d) },
        _firestoreRegionChannels
    ) { part1, part2, fsRegion ->
        val mergedCurated = if (fsRegion.isNotEmpty()) {
            (fsRegion + part1[3]).distinctBy { AppleDirectorySearchDataSource.normalizeFeedUrlKey(it.feedUrl).ifBlank { it.feedUrl } }
        } else {
            part1[3]
        }
        val mergedAll = if (fsRegion.isNotEmpty()) {
            (fsRegion + part1[0]).distinctBy { AppleDirectorySearchDataSource.normalizeFeedUrlKey(it.feedUrl).ifBlank { it.feedUrl } }
        } else {
            part1[0]
        }
        listOf(mergedAll, part1[1], part1[2], mergedCurated, part1[4]) + part2
    }

    private val _categoryMeta = combine(lydraSheetRepository.sheetItems, _firestoreRegionItems) { sheet, fsItems ->
        val allItems = fsItems + sheet
        val feedMap = mutableMapOf<String, String>()
        val optionsMap = linkedMapOf<String, String>()
        allItems.forEach { item ->
            val feedKey = AppleDirectorySearchDataSource.normalizeFeedUrlKey(item.rssUrl)
            val catName = item.categoryName.trim()
            val catKey = DiscoveryCategoryHelper.toCategoryKey(item.categoryKey.ifBlank { catName })
            if (feedKey.isNotBlank() && catKey.isNotBlank()) feedMap.putIfAbsent(feedKey, catKey)
            if (catName.isNotBlank() && !catName.equals("Todos", ignoreCase = true) && catKey.isNotBlank()) {
                optionsMap.putIfAbsent(catKey, catName)
            }
        }
        optionsMap.entries.map { it.key to it.value }.sortedBy { it.second.lowercase() } to feedMap
    }

    private data class DiscoverFilterBundle(
        val filters: DiscoverFilters,
        val region: DiscoveryRegion,
        val mode: DiscoveryCategoryMode,
        val keys: Set<String>,
        val meta: Pair<List<Pair<String, String>>, Map<String, String>>
    )

    private val _filterAndRegion = combine(
        _filters,
        selectedDiscoveryRegion,
        selectedCategoryMode,
        selectedCategoryKeys,
        _categoryMeta
    ) { filters, region, mode, keys, meta ->
        DiscoverFilterBundle(filters, region, mode, keys, meta)
    }

    val uiState: StateFlow<DiscoverUiState> = combine(
        _contentFlow,
        _uiStatus,
        _filterAndRegion,
        _categories,
        _subscribedIds
    ) { content, status, bundle, categories, subscribedIds ->
        buildDiscoverUiState(
            content = content,
            status = status,
            filters = bundle.filters,
            categories = categories,
            subscribedIds = subscribedIds,
            selectedDiscoveryRegion = bundle.region,
            categoryMode = bundle.mode,
            selectedCategoryKeys = bundle.keys,
            categoryOptions = bundle.meta.first,
            feedCategoryKeyMap = bundle.meta.second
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
                if (selectedCategoryMode.value == DiscoveryCategoryMode.MULTI) {
                    DiscoveryCategoryPrefsStore.set(getApplication(), DiscoveryCategoryMode.MIXED, emptySet())
                    viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
                        CloudSyncRepository.getInstance(getApplication()).updateDiscoveryCategoryPrefs(DiscoveryCategoryMode.MIXED.value, emptySet())
                    }
                }
            }
            is DiscoverUiIntent.SetCategoryMode -> {
                val keysToKeep = if (intent.mode == DiscoveryCategoryMode.MIXED) emptySet() else selectedCategoryKeys.value
                _filters.value = _filters.value.copy(category = "Todos")
                DiscoveryCategoryPrefsStore.set(getApplication(), intent.mode, keysToKeep)
                viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
                    CloudSyncRepository.getInstance(getApplication()).updateDiscoveryCategoryPrefs(intent.mode.value, keysToKeep)
                }
            }
            is DiscoverUiIntent.ApplySelectedCategoryKeys -> {
                val cleanKeys = DiscoveryCategoryHelper.normalizeKeys(intent.keys)
                val nextMode = if (cleanKeys.isNotEmpty()) DiscoveryCategoryMode.MULTI else DiscoveryCategoryMode.MIXED
                _filters.value = _filters.value.copy(category = "Todos")
                DiscoveryCategoryPrefsStore.set(getApplication(), nextMode, cleanKeys)
                viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
                    CloudSyncRepository.getInstance(getApplication()).updateDiscoveryCategoryPrefs(nextMode.value, cleanKeys)
                }
            }
            is DiscoverUiIntent.SelectDiscoveryRegion -> {
                DiscoveryRegionPrefs.set(getApplication(), intent.region)
                val cached = curatedFirestoreRepo.getCached(intent.region)
                _firestoreRegionItems.value = cached
                _firestoreRegionChannels.value = cached.map { CuratedFeedsFirestoreRepository.toPodcastChannel(it) }
                refreshFirestoreRegionFeeds(intent.region, forceRefresh = false)
                viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
                    CloudSyncRepository.getInstance(getApplication()).updateDiscoveryRegion(intent.region.code)
                }
            }
            is DiscoverUiIntent.FilterBy -> {
                _filters.value = _filters.value.copy(
                    region = intent.region,
                    language = intent.language,
                    duration = intent.duration
                )
            }
            is DiscoverUiIntent.Refresh -> {
                refreshFirestoreRegionFeeds(DiscoveryRegionPrefs.get(getApplication()), forceRefresh = true)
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
