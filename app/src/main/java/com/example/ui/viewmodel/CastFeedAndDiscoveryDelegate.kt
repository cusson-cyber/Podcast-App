package com.example.ui.viewmodel

import android.app.Application
import com.example.core.player.PlaybackManager
import com.example.data.UserPreferencesRepository
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.database.RssChannel
import com.example.data.repository.AlgorithmConfigManager
import com.example.data.repository.CastRepository
import com.example.data.repository.LydraSheetRepository
import com.example.feature.foryou.DiversityController
import com.example.feature.foryou.FeedInput
import com.example.feature.foryou.ForYouCountryFilter
import com.example.feature.foryou.ForYouLanguageFilter
import com.example.feature.foryou.LearningEngine
import com.example.feature.foryou.PodcastRecommendation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

internal class CastFeedAndDiscoveryDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: CastRepository,
    private val lydraSheetRepository: LydraSheetRepository,
    private val userPrefs: UserPreferencesRepository,
    private val feedSearchDelegate: CastFeedSearchDelegate,
    private val likedEpisodeIds: StateFlow<Set<String>>,
    private val savedEpisodeIds: StateFlow<Set<String>>,
    private val blacklistedShowIds: StateFlow<Set<String>>,
    private val subscribedChannels: StateFlow<List<PodcastChannel>>,
    private val channelCategoryOverrides: StateFlow<Map<String, com.example.data.ChannelCategoryOverride>>,
    private val searchQuery: StateFlow<String>,
    private val syncStateToCloud: () -> Unit
) {
    private val _selectedCategory = MutableStateFlow("Todos")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _userFeedInput = MutableStateFlow(FeedInput())
    val userFeedInput: StateFlow<FeedInput> = _userFeedInput.asStateFlow()

    private val _feedState = MutableStateFlow<List<PodcastRecommendation>>(emptyList())
    val feedState: StateFlow<List<PodcastRecommendation>> = _feedState.asStateFlow()

    private val _recommendations = MutableStateFlow<List<PodcastRecommendation>>(emptyList())
    val recommendations: StateFlow<List<PodcastRecommendation>> = _recommendations.asStateFlow()

    private val _activeRecommendationIndex = MutableStateFlow(0)
    val activeRecommendationIndex: StateFlow<Int> = _activeRecommendationIndex.asStateFlow()

    private val _selectedTopics = MutableStateFlow<Set<String>>(emptySet())
    val selectedTopics: StateFlow<Set<String>> = _selectedTopics.asStateFlow()

    private val _selectedLanguages = MutableStateFlow<Set<String>>(emptySet())
    val selectedLanguages: StateFlow<Set<String>> = _selectedLanguages.asStateFlow()

    private val _removedEpisodeIds = MutableStateFlow<Set<String>>(emptySet())
    val removedEpisodeIds: StateFlow<Set<String>> = _removedEpisodeIds.asStateFlow()

    private val _pagerResetNonce = MutableStateFlow(0L)
    val pagerResetNonce: StateFlow<Long> = _pagerResetNonce.asStateFlow()

    private val _loadedEpisodesCount = MutableStateFlow(5)
    private val viewedEpisodeIds: MutableSet<String> = ConcurrentHashMap.newKeySet()
    @Volatile
    private var inMemoryViewedCount = 0
    @Volatile
    private var latestChannelHistory: List<String> = emptyList()
    private val isTestFeedOverride = MutableStateFlow(false)
    @Volatile
    private var hasUserChangedCategory = false
    @Volatile
    private var lastMergedCategory = ""
    @Volatile
    private var pendingHardReset = false

    internal val externalCoordinator = CastForYouExternalCoordinator(
        application = application,
        scope = scope,
        userPrefs = userPrefs,
        onFilterChanged = { triggerExplicitFeedReset(clearExternalCache = true) }
    )

    val recommendationsForYou = combine(
        userPrefs.userBehaviorProfileFlow,
        repository.allEpisodes,
        AlgorithmConfigManager.currentWeightsState,
        channelCategoryOverrides
    ) { profile, allEpisodes, weights, overrides ->
        val effective = com.example.data.ChannelCategoryOverrideHelper.applyOverridesToEpisodes(allEpisodes, overrides)
        CastFeedDiscoveryHelper.rankRecommendationsForYou(profile, effective, weights)
    }.flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val feedEpisodes: StateFlow<List<PodcastEpisode>> = combine(
        repository.allEpisodes.distinctUntilChanged(CastFeedDiscoveryHelper::sameFeedEpisodeCatalog),
        _selectedTopics,
        _selectedLanguages,
        channelCategoryOverrides,
        combine(searchQuery, _removedEpisodeIds, _loadedEpisodesCount) { q, r, c -> Triple(q, r, c) }
    ) { episodes, topics, languages, overrides, triple ->
        val effective = com.example.data.ChannelCategoryOverrideHelper.applyOverridesToEpisodes(episodes, overrides)
        CastRecommendationPersistenceHelper.filterFeedEpisodes(
            episodes = effective,
            topics = topics,
            languages = languages,
            query = triple.first,
            removedIds = triple.second,
            loadedCount = triple.third
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun initFeedDiscovery() {
        if (feedSearchDelegate.isWifi() || true) {
            feedSearchDelegate.fetchInitialCuratedFeeds()
            feedSearchDelegate.fetchTrending()
            scope.launch(Dispatchers.IO) {
                repository.seedInitialPodcastData()
            }
        }

        scope.launch(Dispatchers.IO) {
            AlgorithmConfigManager.fetchWeightsFromSheet(application)
            lydraSheetRepository.fetchAndSyncSheet(forceRefresh = false)
        }

        scope.launch {
            lydraSheetRepository.sheetItems
                .collect { items ->
                    val channels = items.map { item ->
                        RssChannel(
                            feedUrl = item.rssUrl,
                            title = item.podcastName,
                            description = "Por ${item.author}",
                            imageUrl = "",
                            category = item.categoryName
                        )
                    }
                    if (channels.isNotEmpty()) {
                        feedSearchDelegate.setCuratedChannels(channels)
                    }
                }
        }

        scope.launch {
            val savedCategory = runCatching { userPrefs.forYouSelectedCategoryFlow.firstOrNull() }
                .getOrNull()?.trim()?.takeIf { it.isNotBlank() }
            if (savedCategory != null && !hasUserChangedCategory && !isTestFeedOverride.value) {
                _selectedCategory.value = savedCategory
                _userFeedInput.update {
                    it.copy(category = if (savedCategory == "Todos") null else savedCategory)
                }
                externalCoordinator.resetOriginForCategory(savedCategory)
            }
            val feedEpisodesFlow = repository.allEpisodes.distinctUntilChanged(
                areEquivalent = CastFeedDiscoveryHelper::sameFeedEpisodeCatalog
            )
            val filterBundleFlow = combine(
                externalCoordinator.durationFilter,
                externalCoordinator.languageFilter,
                externalCoordinator.countryFilter,
                AlgorithmConfigManager.currentWeightsState,
                channelCategoryOverrides
            ) { dur, lang, country, w, overrides -> arrayOf<Any>(dur, lang, country, w, overrides) }
            combine(
                combine(feedEpisodesFlow, subscribedChannels, repository.allChannels) { ep, sub, ch -> Triple(ep, sub, ch) },
                combine(feedSearchDelegate.trendingPodcasts, _selectedCategory) { t, cat -> t to cat },
                combine(likedEpisodeIds, blacklistedShowIds) { liked, black -> liked to black },
                combine(_userFeedInput, lydraSheetRepository.sheetItems) { input, items -> input to items },
                filterBundleFlow
            ) { (episodes, subbedChannels, allChannels), (trending, activeCat), (likedIds, blacklistedIds), (input, sheetItems), bundle ->
                @Suppress("UNCHECKED_CAST")
                CastFeedDiscoveryHelper.buildDiscoveryInputs(
                    episodes, subbedChannels, allChannels, trending, activeCat, likedIds, blacklistedIds, input, sheetItems,
                    bundle[0] as com.example.feature.foryou.ForYouDurationFilter,
                    bundle[1] as ForYouLanguageFilter,
                    bundle[2] as ForYouCountryFilter,
                    bundle[3] as com.example.data.repository.SheetAlgorithmWeights,
                    bundle[4] as Map<String, com.example.data.ChannelCategoryOverride>
                )
            }
                .catch { e -> android.util.Log.e("CastFeedDelegate", "Feed discovery combine error", e) }
                .collectLatest { params ->
                    if (isTestFeedOverride.value) return@collectLatest
                    val currentVisibleSnapshot = _feedState.value.mapTo(HashSet()) { it.id }
                    val viewedSnapshot = viewedEpisodeIds.toSet()
                    val resolution = withContext(Dispatchers.Default) {
                        CastFeedDiscoveryHelper.resolveFeedCandidates(params, externalCoordinator, latestChannelHistory, viewedSnapshot, currentVisibleSnapshot)
                    }
                    if (isTestFeedOverride.value || _selectedCategory.value != resolution.activeCategory) return@collectLatest
                    val distinctInternal = resolution.distinctInternal
                    val hasExistingSameCat = !pendingHardReset && lastMergedCategory == resolution.activeCategory && _feedState.value.isNotEmpty()
                    val allowExternal = resolution.activeCategory != "Todos" || params.country != ForYouCountryFilter.ALL || params.language != ForYouLanguageFilter.ALL
                    if (distinctInternal.isNotEmpty()) {
                        if (!hasExistingSameCat || !externalCoordinator.feedOriginState.value.isUsingExternalCatalog) {
                            externalCoordinator.cancelFallbackSearch()
                            externalCoordinator.markInternalCatalogActive(resolution.activeCategory)
                        }
                        mergeAndPublishFeed(resolution.activeCategory, distinctInternal, resolution.blacklistedIds)
                        if (resolution.newHistory.isNotEmpty()) {
                            latestChannelHistory = resolution.newHistory
                        }
                    } else if (allowExternal) {
                        if (!hasExistingSameCat) {
                            val preservingCachedExternal = externalCoordinator.hasActiveCachedExternalFor(resolution.activeCategory)
                            if (!preservingCachedExternal) {
                                _feedState.value = emptyList()
                                _recommendations.value = emptyList()
                            }
                            externalCoordinator.triggerExternalFallbackIfNeeded(
                                category = resolution.activeCategory,
                                excludedIds = resolution.effectiveExcludedIds,
                                blacklistedShowIds = resolution.blacklistedIds,
                                forceRefresh = false,
                                onExternalResolved = { externalItems ->
                                    if (_selectedCategory.value == resolution.activeCategory) {
                                        mergeAndPublishFeed(resolution.activeCategory, externalItems, resolution.blacklistedIds)
                                    }
                                }
                            )
                        }
                    } else if (!hasExistingSameCat) {
                        externalCoordinator.markInternalCatalogActive(resolution.activeCategory)
                        _feedState.value = emptyList()
                        _recommendations.value = emptyList()
                    }
                }
        }
    }

    private fun triggerExplicitFeedReset(clearExternalCache: Boolean) {
        if (isTestFeedOverride.value) return
        _activeRecommendationIndex.value = 0
        _pagerResetNonce.update { it + 1L }
        lastMergedCategory = ""
        pendingHardReset = true
        _feedState.value = emptyList()
        _recommendations.value = emptyList()
        externalCoordinator.cancelFallbackSearch()
        if (clearExternalCache) externalCoordinator.clearExternalCache()
    }

    private fun mergeAndPublishFeed(
        activeCategory: String,
        incoming: List<PodcastRecommendation>,
        blacklistedIds: Set<String>
    ) {
        val current = com.example.data.ChannelCategoryOverrideHelper.applyOverridesToRecommendations(
            _feedState.value,
            channelCategoryOverrides.value
        )
        val result = if (!pendingHardReset && lastMergedCategory == activeCategory && current.isNotEmpty()) {
            CastFeedDiscoveryHelper.mergeFeedPreservingExisting(
                existing = current,
                incoming = incoming,
                blacklistedShowIds = blacklistedIds,
                activeCategory = activeCategory,
                filterFn = { list ->
                    externalCoordinator.filterRecommendations(
                        items = list,
                        category = activeCategory,
                        duration = externalCoordinator.durationFilter.value,
                        language = externalCoordinator.languageFilter.value,
                        country = externalCoordinator.countryFilter.value
                    )
                }
            )
        } else {
            pendingHardReset = false
            lastMergedCategory = activeCategory
            incoming.filter { it.id.isNotBlank() && it.feedUrl !in blacklistedIds }.distinctBy { it.id }
        }
        _feedState.value = result
        _recommendations.value = result
        CastFeedDiscoveryHelper.stageRecommendationsForImmediatePlayback(result)
    }

    fun updateSelectedCategory(category: String) {
        val normalized = category.trim().ifBlank { "Todos" }
        hasUserChangedCategory = true
        scope.launch(Dispatchers.IO) { runCatching { userPrefs.saveForYouSelectedCategory(normalized) } }
        if (_selectedCategory.value == normalized) return
        _selectedCategory.value = normalized
        _activeRecommendationIndex.value = 0
        _pagerResetNonce.update { it + 1L }
        if (!isTestFeedOverride.value) {
            lastMergedCategory = ""
            pendingHardReset = true
            _feedState.value = emptyList()
            _recommendations.value = emptyList()
        }
        feedSearchDelegate.clearCategoryPodcasts()
        externalCoordinator.cancelFallbackSearch()
        externalCoordinator.resetOriginForCategory(normalized)
        _userFeedInput.value = _userFeedInput.value.copy(
            category = if (normalized == "Todos") null else normalized,
            refreshKey = System.currentTimeMillis()
        )
    }

    fun retryExternalFallback() {
        val activeCat = _selectedCategory.value
        triggerExplicitFeedReset(clearExternalCache = true)
        externalCoordinator.triggerExternalFallbackIfNeeded(
            category = activeCat,
            excludedIds = (_userFeedInput.value.excludedIds + viewedEpisodeIds).toSet(),
            blacklistedShowIds = blacklistedShowIds.value,
            forceRefresh = true,
            onExternalResolved = { externalItems ->
                if (_selectedCategory.value == activeCat) {
                    mergeAndPublishFeed(activeCat, externalItems, blacklistedShowIds.value)
                }
            }
        )
    }

    fun refreshRecommendations() {
        if (isTestFeedOverride.value) return
        val currentExclusions = _userFeedInput.value.excludedIds + viewedEpisodeIds
        triggerExplicitFeedReset(clearExternalCache = true)
        _userFeedInput.value = _userFeedInput.value.copy(
            refreshKey = System.currentTimeMillis(),
            excludedIds = currentExclusions
        )
        scope.launch(Dispatchers.IO) {
            runCatching { lydraSheetRepository.fetchAndSyncSheet(forceRefresh = true) }
        }
    }

    fun loadMoreSilently() {
        if (isTestFeedOverride.value) return
        val activeCat = _selectedCategory.value
        val currentFeed = _feedState.value
        val excluded = (_userFeedInput.value.excludedIds + viewedEpisodeIds + currentFeed.map { it.id }).distinct()
        if (externalCoordinator.feedOriginState.value.isUsingExternalCatalog) {
            externalCoordinator.loadMoreExternalSilently(
                category = activeCat,
                excludedIds = excluded.toSet(),
                blacklistedShowIds = blacklistedShowIds.value,
                onMoreResolved = { fresh ->
                    if (_selectedCategory.value == activeCat && !isTestFeedOverride.value) {
                        mergeAndPublishFeed(activeCat, fresh, blacklistedShowIds.value)
                    }
                }
            )
            return
        }
        val tail = currentFeed.takeLast(DiversityController.SHOW_COOLDOWN_WINDOW)
        _userFeedInput.update { current ->
            current.copy(
                refreshKey = System.currentTimeMillis(),
                excludedIds = excluded,
                recentShows = tail.map { DiversityController.normalizeShowKey(it.feedUrl, it.author) },
                recentAuthors = tail.map { it.author }
            )
        }
    }

    fun refreshLydraSheetData(forceRefresh: Boolean = true) {
        scope.launch(Dispatchers.IO) {
            runCatching { lydraSheetRepository.fetchAndSyncSheet(forceRefresh = forceRefresh) }
            withContext(Dispatchers.Main.immediate) { loadMoreSilently() }
        }
    }

    fun setActiveRecommendationIndex(index: Int) { _activeRecommendationIndex.value = index }
    fun updateFeedInput(newInput: FeedInput) { _userFeedInput.value = newInput }

    fun onEpisodeViewed(episodeId: String) {
        if (episodeId.isBlank() || !viewedEpisodeIds.add(episodeId)) return
        inMemoryViewedCount++
        if (inMemoryViewedCount % 5 != 0 || isTestFeedOverride.value) return
        if (externalCoordinator.feedOriginState.value.isSearchingExternal) return
        if (externalCoordinator.feedOriginState.value.isUsingExternalCatalog) {
            loadMoreSilently()
            return
        }
        scope.launch(Dispatchers.Default) {
            try {
                val activeCat = _selectedCategory.value
                val effectiveEpisodes = com.example.data.ChannelCategoryOverrideHelper.applyOverridesToEpisodes(
                    repository.allEpisodes.firstOrNull() ?: emptyList(),
                    channelCategoryOverrides.value
                )
                val (filteredNew, newHistory, excludedIds) = CastFeedDiscoveryHelper.computeNextViewedBatch(
                    activeCategory = activeCat,
                    episodes = effectiveEpisodes,
                    subbedChannels = subscribedChannels.value,
                    trending = feedSearchDelegate.trendingPodcasts.value,
                    currentFeed = _feedState.value,
                    baseInput = _userFeedInput.value,
                    viewedIdsSnapshot = viewedEpisodeIds.toSet(),
                    externalCoordinator = externalCoordinator,
                    weights = AlgorithmConfigManager.currentWeights
                )
                if (filteredNew.isNotEmpty() && _selectedCategory.value == activeCat && !isTestFeedOverride.value) {
                    withContext(Dispatchers.Main.immediate) {
                        if (_selectedCategory.value == activeCat && !isTestFeedOverride.value) {
                            mergeAndPublishFeed(activeCat, filteredNew, blacklistedShowIds.value)
                        }
                    }
                    _userFeedInput.update { it.copy(channelHistory = newHistory, excludedIds = excludedIds) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("CastFeedDelegate", "onEpisodeViewed pagination error", e)
            }
        }
    }

    fun toggleLikeRecommendation(rec: PodcastRecommendation) {
        scope.launch {
            try {
                CastRecommendationPersistenceHelper.toggleLike(repository, userPrefs, rec, likedEpisodeIds.value.contains(rec.id))
                syncStateToCloud()
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                android.util.Log.w("CastFeedDelegate", "toggleLikeRecommendation failed", e)
            }
        }
    }

    fun toggleSaveRecommendation(rec: PodcastRecommendation) {
        scope.launch {
            try {
                CastRecommendationPersistenceHelper.toggleSave(application, repository, userPrefs, rec, savedEpisodeIds.value.contains(rec.id))
                syncStateToCloud()
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                android.util.Log.w("CastFeedDelegate", "toggleSaveRecommendation failed", e)
            }
        }
    }

    fun toggleLikeShow(showId: String) {
        scope.launch { runCatching { userPrefs.toggleLikedShow(showId); syncStateToCloud() } }
    }

    fun dislikeShow(showId: String, category: String = "Geral") {
        scope.launch {
            try {
                userPrefs.registerDislike(showId)
                val currentProfile = userPrefs.userBehaviorProfileFlow.firstOrNull() ?: com.example.feature.foryou.UserBehaviorProfile()
                userPrefs.updateUserBehaviorProfile(LearningEngine.onDislike(currentProfile, showId, category))
                _userFeedInput.value = _userFeedInput.value.copy(refreshKey = System.currentTimeMillis())
                syncStateToCloud()
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                android.util.Log.w("CastFeedDelegate", "dislikeShow failed", e)
            }
        }
    }

    fun toggleTopicPreference(topic: String) {
        _selectedTopics.update { current -> if (topic in current) current - topic else current + topic }
    }

    fun clearTopicPreferences() { _selectedTopics.value = emptySet() }

    fun toggleLanguagePreference(lang: String) {
        _selectedLanguages.update { current -> if (lang in current) current - lang else current + lang }
    }

    fun clearLanguagePreferences() { _selectedLanguages.value = emptySet() }
    fun loadMoreEpisodes() { _loadedEpisodesCount.value += 5 }
    fun markEpisodeRemoved(episodeId: String) { _removedEpisodeIds.update { it + episodeId } }

    fun updateSummaryInFeeds(episodeId: String, summary: String) {
        _feedState.update { list -> list.map { if (it.id == episodeId) it.copy(summaryText = summary) else it } }
        _recommendations.update { list -> list.map { if (it.id == episodeId) it.copy(summaryText = summary) else it } }
    }

    fun findRecommendationById(episodeId: String): PodcastRecommendation? =
        (_feedState.value + _recommendations.value).firstOrNull { it.id == episodeId }

    internal fun setFeedRecommendationsForTest(items: List<PodcastRecommendation>) {
        isTestFeedOverride.value = true
        lastMergedCategory = _selectedCategory.value
        _feedState.value = items
        _recommendations.value = items
        CastFeedDiscoveryHelper.stageRecommendationsForImmediatePlayback(items)
    }

    internal fun diversifyEpisodesByCreator(episodes: List<PodcastEpisode>): List<PodcastEpisode> =
        Companion.diversifyEpisodesByCreator(episodes)

    companion object {
        internal fun diversifyEpisodesByCreator(episodes: List<PodcastEpisode>): List<PodcastEpisode> =
            CastRecommendationPersistenceHelper.diversifyEpisodesByCreator(episodes)
    }
}
