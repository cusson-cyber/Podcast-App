package com.example.feature.discover

import android.app.Application
import android.util.Log
import com.example.data.api.AppleDirectorySearchDataSource
import com.example.data.api.AppleSearchOutcome
import com.example.data.database.PodcastChannel
import com.example.data.repository.CastRepository
import com.example.data.repository.CloudSyncRepository
import com.example.data.rss.OpmlManager
import com.example.data.rss.PodcastUrlResolver
import com.example.feature.discover.state.DiscoverUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal data class DiscoverAppleSearchStatus(
    val results: List<PodcastChannel>,
    val isLoading: Boolean,
    val error: String?
)

internal data class DiscoverUiStatusBundle(
    val isSearching: Boolean,
    val errorMessage: String?,
    val isRefreshing: Boolean,
    val directRssChannel: PodcastChannel?,
    val rssError: String?,
    val isRssLoading: Boolean,
    val appleStatus: DiscoverAppleSearchStatus
)

internal class DiscoverLookupCoordinator(
    private val scope: CoroutineScope,
    private val repository: CastRepository,
    private val appleSearchDataSource: AppleDirectorySearchDataSource,
    private val searchQuery: MutableStateFlow<String>,
    val rssSearchResults: MutableStateFlow<List<PodcastChannel>>,
    val directRssChannel: MutableStateFlow<PodcastChannel?>,
    val rssError: MutableStateFlow<String?>,
    val isRssLoading: MutableStateFlow<Boolean>,
    val appleSearchResults: MutableStateFlow<List<PodcastChannel>>,
    val isAppleSearching: MutableStateFlow<Boolean>,
    val appleSearchError: MutableStateFlow<String?>
) {
    private var rssLookupJob: Job? = null
    private var appleSearchJob: Job? = null

    fun clearRssState(clearSearchResults: Boolean = false) {
        rssLookupJob?.cancel()
        directRssChannel.value = null
        if (clearSearchResults) {
            rssSearchResults.value = emptyList()
        }
        rssError.value = null
        isRssLoading.value = false
    }

    fun lookupDirectRssUrl(rawUrl: String, debounceMs: Long) {
        rssLookupJob?.cancel()
        rssError.value = null
        directRssChannel.value = null
        val normalized = OpmlManager.normalizeManualRssUrl(rawUrl)
        if (normalized.isBlank()) {
            isRssLoading.value = false
            rssError.value = "Link RSS inválido. Use um endereço como https://exemplo.com/feed.xml"
            return
        }
        isRssLoading.value = true
        rssLookupJob = scope.launch(Dispatchers.IO) {
            try {
                if (debounceMs > 0L) delay(debounceMs)
                val resolvedUrl = withTimeoutOrNull(12_000L) {
                    PodcastUrlResolver.resolvePodcastUrl(normalized)
                }?.takeIf { it.isNotBlank() } ?: normalized

                val channel = withTimeoutOrNull(15_000L) {
                    repository.fetchChannelFromRss(resolvedUrl)
                }
                if (channel != null) {
                    directRssChannel.value = channel
                    rssSearchResults.value = listOf(channel)
                    rssError.value = null
                } else {
                    rssSearchResults.value = emptyList()
                    rssError.value = "Não foi possível ler o feed RSS deste link. Verifique se o endereço está correto."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                rssSearchResults.value = emptyList()
                rssError.value = "Erro ao carregar o feed RSS: ${e.localizedMessage ?: "Falha de rede"}"
            } finally {
                isRssLoading.value = false
            }
        }
    }

    fun cancelAppleDirectorySearch() {
        appleSearchJob?.cancel()
        appleSearchJob = null
        appleSearchResults.value = emptyList()
        isAppleSearching.value = false
        appleSearchError.value = null
    }

    fun scheduleAppleDirectorySearch(
        trimmedQuery: String,
        debounceMs: Long = 480L,
        bypassCache: Boolean = false
    ) {
        appleSearchJob?.cancel()
        appleSearchJob = null
        appleSearchError.value = null

        if (trimmedQuery.length < AppleDirectorySearchDataSource.MIN_QUERY_LENGTH) {
            appleSearchResults.value = emptyList()
            isAppleSearching.value = false
            return
        }

        if (!bypassCache) {
            val cached = appleSearchDataSource.getCached(trimmedQuery)
            if (cached != null) {
                appleSearchResults.value = cached.map { it.toPodcastChannel() }
                isAppleSearching.value = false
                appleSearchError.value = null
                return
            }
        }

        appleSearchResults.value = emptyList()
        var currentJob: Job? = null
        currentJob = scope.launch {
            try {
                if (debounceMs > 0L) {
                    delay(debounceMs)
                }
                if (!AppleDirectorySearchDataSource.normalizeQueryKey(searchQuery.value)
                        .equals(AppleDirectorySearchDataSource.normalizeQueryKey(trimmedQuery), ignoreCase = true)
                ) {
                    return@launch
                }

                isAppleSearching.value = true
                when (val outcome = appleSearchDataSource.search(trimmedQuery, bypassCache = bypassCache)) {
                    is AppleSearchOutcome.Success -> {
                        if (AppleDirectorySearchDataSource.normalizeQueryKey(searchQuery.value) ==
                            AppleDirectorySearchDataSource.normalizeQueryKey(trimmedQuery)
                        ) {
                            appleSearchResults.value = outcome.results.map { it.toPodcastChannel() }
                            appleSearchError.value = null
                        }
                    }
                    is AppleSearchOutcome.Error -> {
                        if (AppleDirectorySearchDataSource.normalizeQueryKey(searchQuery.value) ==
                            AppleDirectorySearchDataSource.normalizeQueryKey(trimmedQuery)
                        ) {
                            appleSearchResults.value = emptyList()
                            appleSearchError.value = outcome.message
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("DiscoverViewModel", "Erro na pesquisa Apple: ${e.message}")
                appleSearchResults.value = emptyList()
                appleSearchError.value = "Não foi possível consultar o diretório Apple."
            } finally {
                if (appleSearchJob === currentJob) {
                    isAppleSearching.value = false
                }
            }
        }
        appleSearchJob = currentJob
    }
}

internal fun buildDiscoverUiState(
    content: List<List<PodcastChannel>>,
    status: DiscoverUiStatusBundle,
    filters: DiscoverViewModel.DiscoverFilters,
    categories: List<String>,
    subscribedIds: Set<String>,
    selectedDiscoveryRegion: DiscoveryRegion = DiscoveryRegion.ALL,
    categoryMode: DiscoveryCategoryMode = DiscoveryCategoryMode.MIXED,
    selectedCategoryKeys: Set<String> = emptySet(),
    categoryOptions: List<Pair<String, String>> = emptyList(),
    feedCategoryKeyMap: Map<String, String> = emptyMap()
): DiscoverUiState {
    return try {
        if (status.errorMessage != null) {
            return DiscoverUiState.Error(status.errorMessage)
        }

        if (content.size < 9) {
            Log.e("DiscoverViewModel", "Content flow array size mismatch: expected 9, got ${content.size}")
            return DiscoverUiState.Loading
        }

        fun resolveCatKey(ch: PodcastChannel): String {
            val feedKey = AppleDirectorySearchDataSource.normalizeFeedUrlKey(ch.feedUrl)
            return feedCategoryKeyMap[feedKey] ?: DiscoveryCategoryHelper.toCategoryKey(ch.category)
        }

        fun applyRegionAndCategory(list: List<PodcastChannel>): List<PodcastChannel> {
            val byRegion = if (selectedDiscoveryRegion == DiscoveryRegion.ALL) {
                DiscoveryRegion.interleaveByRegion(
                    items = list,
                    regionSelector = { it.region },
                    keySelector = { AppleDirectorySearchDataSource.normalizeFeedUrlKey(it.feedUrl).ifBlank { it.feedUrl } }
                )
            } else {
                list.filter { ch ->
                    DiscoveryRegion.fromRaw(ch.region) == selectedDiscoveryRegion
                }
            }
            val byCat = when {
                categoryMode == DiscoveryCategoryMode.MULTI && selectedCategoryKeys.isNotEmpty() -> {
                    byRegion.filter { selectedCategoryKeys.contains(resolveCatKey(it)) }
                }
                filters.category != "Todos" && filters.category.isNotBlank() -> {
                    val targetKey = DiscoveryCategoryHelper.toCategoryKey(filters.category)
                    byRegion.filter {
                        resolveCatKey(it) == targetKey ||
                            it.category.contains(filters.category, ignoreCase = true)
                    }
                }
                else -> byRegion
            }
            return if (categoryMode == DiscoveryCategoryMode.MIXED && filters.category == "Todos") {
                DiscoveryCategoryHelper.interleaveByCategory(
                    items = byCat,
                    categoryKeySelector = ::resolveCatKey,
                    uniqueKeySelector = { AppleDirectorySearchDataSource.normalizeFeedUrlKey(it.feedUrl).ifBlank { it.feedUrl } }
                )
            } else {
                byCat
            }
        }

        val filteredChannels = applyRegionAndCategory(content[0])
        val recommended = applyRegionAndCategory(content[1])
        val searchResults = content[2]
        val curatedRss = applyRegionAndCategory(content[3])
        val featured = applyRegionAndCategory(content[4])
        val topCharts = applyRegionAndCategory(content[5])
        val trending = applyRegionAndCategory(content[6])
        val notable = applyRegionAndCategory(content[7])
        val destaquesLocais = applyRegionAndCategory(content[8])

        val existingKeys = HashSet<String>(searchResults.size + 2)
        searchResults.forEach { ch ->
            val key = AppleDirectorySearchDataSource.normalizeFeedUrlKey(ch.feedUrl)
            if (key.isNotBlank()) existingKeys.add(key)
        }
        status.directRssChannel?.feedUrl?.let { url ->
            val key = AppleDirectorySearchDataSource.normalizeFeedUrlKey(url)
            if (key.isNotBlank()) existingKeys.add(key)
        }

        val dedupedAppleResults = status.appleStatus.results.filter { appleChannel ->
            val key = AppleDirectorySearchDataSource.normalizeFeedUrlKey(appleChannel.feedUrl)
            key.isNotBlank() && existingKeys.add(key)
        }

        val curated = if (destaquesLocais.isNotEmpty()) {
            destaquesLocais
        } else {
            curatedRss.ifEmpty { filteredChannels.distinctBy { it.feedUrl }.take(10) }
        }

        val expandedPool = DiscoveryCategoryHelper.interleaveByCategory(
            items = (curatedRss + featured + notable + topCharts + destaquesLocais + filteredChannels)
                .filter { it.feedUrl.isNotBlank() }
                .distinctBy { AppleDirectorySearchDataSource.normalizeFeedUrlKey(it.feedUrl).ifBlank { it.feedUrl } },
            categoryKeySelector = ::resolveCatKey,
            uniqueKeySelector = { AppleDirectorySearchDataSource.normalizeFeedUrlKey(it.feedUrl).ifBlank { it.feedUrl } }
        )

        val resolvedCategoryOptions = if (categoryOptions.isNotEmpty()) {
            categoryOptions
        } else {
            categories
                .filter { it.isNotBlank() && !it.equals("Todos", ignoreCase = true) }
                .map { DiscoveryCategoryHelper.toCategoryKey(it) to it.trim() }
                .distinctBy { it.first }
                .sortedBy { it.second.lowercase() }
        }

        DiscoverUiState.Success(
            curatedChannels = curated,
            curatedFromRss = curatedRss,
            recommendedChannels = recommended,
            featuredChannels = if (featured.isNotEmpty()) featured else filteredChannels.take(8),
            newAndNotable = if (notable.isNotEmpty()) notable else filteredChannels.drop(3).take(12),
            topCharts = if (topCharts.isNotEmpty()) topCharts else filteredChannels.drop(5).take(10),
            trendingNow = if (trending.isNotEmpty()) trending else topCharts,
            searchResults = searchResults,
            appleSearchResults = dedupedAppleResults,
            directRssChannel = status.directRssChannel,
            rssError = status.rssError,
            isSearching = status.isSearching,
            isRssLoading = status.isRssLoading,
            isAppleSearching = status.appleStatus.isLoading,
            appleSearchError = status.appleStatus.error,
            subscribedChannelIds = subscribedIds,
            categories = categories,
            categoryOptions = resolvedCategoryOptions,
            selectedCategory = filters.category,
            categoryMode = categoryMode,
            selectedCategoryKeys = selectedCategoryKeys,
            expandedChannels = expandedPool,
            selectedDiscoveryRegion = selectedDiscoveryRegion,
            region = filters.region,
            language = filters.language,
            duration = filters.duration
        )
    } catch (e: Exception) {
        Log.e("DiscoverViewModel", "Error combining UI state", e)
        DiscoverUiState.Error("Erro ao processar dados do ecrã: ${e.message}")
    }
}

internal suspend fun executeToggleDiscoverSubscription(
    application: Application,
    repository: CastRepository,
    podcast: PodcastChannel,
    subscribedIds: Set<String>,
    uiEvents: Channel<String>
) {
    val subId = podcast.feedUrl
    val subKey = AppleDirectorySearchDataSource.normalizeFeedUrlKey(subId)
    val matchingSubscribedUrl = subscribedIds.firstOrNull {
        it == subId || (subKey.isNotBlank() && AppleDirectorySearchDataSource.normalizeFeedUrlKey(it) == subKey)
    }
    val isSubscribed = matchingSubscribedUrl != null
    val cloudSync = CloudSyncRepository.getInstance(application)
    try {
        if (isSubscribed) {
            val targetUrl = matchingSubscribedUrl ?: subId
            val existing = repository.getChannelByUrl(targetUrl) ?: podcast
            repository.unsubscribeChannelById(targetUrl)
            cloudSync.unsubscribePodcast(existing)
            uiEvents.send("Inscrição removida!")
        } else {
            val savedChannel = repository.subscribeChannel(podcast)
            val finalChannel = if (savedChannel.displayImageUrl.isBlank()) {
                repository.enrichChannelMetadataIfNeeded(savedChannel.feedUrl) ?: savedChannel
            } else {
                savedChannel
            }
            cloudSync.subscribePodcast(finalChannel)
            uiEvents.send("Inscrito na biblioteca com sucesso!")
        }
    } catch (e: Exception) {
        e.printStackTrace()
        uiEvents.send("Erro ao processar inscrição: ${e.message}")
    }
}
