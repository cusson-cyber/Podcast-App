package com.example.ui.viewmodel

import android.app.Application
import android.widget.Toast
import com.example.data.UserPreferencesRepository
import com.example.data.UserStatsAndLibraryPrefsHelper
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.model.CuratedFeedItem
import com.example.feature.foryou.CategoryMapper
import com.example.feature.foryou.ExternalForYouCategoryResolver
import com.example.feature.foryou.ForYouAiHook
import com.example.feature.foryou.ForYouAiHookHelper
import com.example.feature.foryou.ForYouCountryFilter
import com.example.feature.foryou.ForYouDurationFilter
import com.example.feature.foryou.ForYouFeedOriginState
import com.example.feature.foryou.ForYouLanguageFilter
import com.example.feature.foryou.PodcastRecommendation
import com.example.feature.foryou.RecommendationEngine
import com.example.feature.foryou.RecommendationSourceType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

internal class CastForYouExternalCoordinator(
    private val application: Application,
    private val scope: CoroutineScope,
    private val userPrefs: UserPreferencesRepository,
    private val resolver: ExternalForYouCategoryResolver = ExternalForYouCategoryResolver(),
    private val onFilterChanged: () -> Unit = {}
) {
    private val _durationFilter = MutableStateFlow(ForYouDurationFilter.ALL)
    val durationFilter: StateFlow<ForYouDurationFilter> = _durationFilter.asStateFlow()

    private val _languageFilter = MutableStateFlow(ForYouLanguageFilter.ALL)
    val languageFilter: StateFlow<ForYouLanguageFilter> = _languageFilter.asStateFlow()

    private val _countryFilter = MutableStateFlow(ForYouCountryFilter.ALL)
    val countryFilter: StateFlow<ForYouCountryFilter> = _countryFilter.asStateFlow()

    private val _feedOriginState = MutableStateFlow(ForYouFeedOriginState())
    val feedOriginState: StateFlow<ForYouFeedOriginState> = _feedOriginState.asStateFlow()

    private val _aiHooks = MutableStateFlow<Map<String, ForYouAiHook>>(emptyMap())
    val aiHooks: StateFlow<Map<String, ForYouAiHook>> = _aiHooks.asStateFlow()

    private val _loadingHookId = MutableStateFlow<String?>(null)
    val loadingHookId: StateFlow<String?> = _loadingHookId.asStateFlow()

    private val _categoryOrderOverride = MutableStateFlow<List<String>?>(null)
    val categoryOrder: StateFlow<List<String>> = combine(
        UserStatsAndLibraryPrefsHelper.forYouCategoryOrderFlow(application),
        _categoryOrderOverride
    ) { persisted, override ->
        override ?: persisted
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private var fallbackJob: Job? = null
    private val activeFallbackRequestId = AtomicLong(0L)
    @Volatile
    private var cachedExternalKey: String? = null
    @Volatile
    private var cachedExternalItems: List<PodcastRecommendation> = emptyList()

    private fun buildCacheKey(
        category: String,
        duration: ForYouDurationFilter = _durationFilter.value,
        language: ForYouLanguageFilter = _languageFilter.value,
        country: ForYouCountryFilter = _countryFilter.value
    ): String = "${category.trim().lowercase()}|${duration.name}|${language.name}|${country.name}"

    fun hasActiveCachedExternalFor(category: String): Boolean {
        val key = buildCacheKey(category)
        return _feedOriginState.value.isUsingExternalCatalog &&
            cachedExternalKey == key &&
            cachedExternalItems.isNotEmpty()
    }

    fun clearExternalCache() {
        cachedExternalKey = null
        cachedExternalItems = emptyList()
    }

    fun updateDurationFilter(filter: ForYouDurationFilter) {
        if (_durationFilter.value == filter) return
        _durationFilter.value = filter
        onFilterChanged()
    }

    fun updateLanguageFilter(filter: ForYouLanguageFilter) {
        if (_languageFilter.value == filter) return
        _languageFilter.value = filter
        onFilterChanged()
    }

    fun updateCountryFilter(filter: ForYouCountryFilter) {
        if (_countryFilter.value == filter) return
        _countryFilter.value = filter
        onFilterChanged()
    }

    fun cancelFallbackSearch() {
        activeFallbackRequestId.incrementAndGet()
        fallbackJob?.cancel()
        fallbackJob = null
    }

    fun resetOriginForCategory(category: String) {
        clearExternalCache()
        _feedOriginState.value = ForYouFeedOriginState(activeCategory = category)
    }

    fun collectLibraryAndDiscoverEpisodes(
        allEpisodes: List<PodcastEpisode>,
        subbedChannels: List<PodcastChannel>,
        sheetItems: List<CuratedFeedItem>,
        category: String,
        duration: ForYouDurationFilter,
        language: ForYouLanguageFilter,
        country: ForYouCountryFilter = ForYouCountryFilter.ALL,
        channelRegions: Map<String, String> = emptyMap()
    ): List<PodcastEpisode> {
        val subUrls = subbedChannels.map { it.feedUrl }.toSet()
        val sheetUrls = sheetItems.map { it.rssUrl.trim() }.filter { it.isNotBlank() }.toSet()

        val libraryEpisodes = allEpisodes.filter { ep ->
            ep.feedUrl in subUrls || ep.isSavedForOffline || ep.isDownloaded
        }
        val discoverEpisodes = allEpisodes.filter { ep ->
            ep.feedUrl !in subUrls && !ep.isSavedForOffline && !ep.isDownloaded &&
                (sheetUrls.isEmpty() || ep.feedUrl in sheetUrls || ep.feedUrl.isNotBlank())
        }

        val merged = (libraryEpisodes + discoverEpisodes).distinctBy { it.id }
        return merged.filter { ep ->
            val catOk = CategoryMapper.matches(ep.topic, category, "${ep.title} ${ep.description}")
            val durOk = ForYouAiHookHelper.matchDuration(ep.fullDurationMs, duration)
            val region = ForYouAiHookHelper.inferRegionFromEpisode(ep, channelRegions)
            val effectiveLang = ep.language.ifBlank { ForYouAiHookHelper.inferLanguageLabelFromRegion(region) }
            val langOk = ForYouAiHookHelper.matchLanguage(effectiveLang, language)
            val countryOk = country.matches(region)
            catOk && durOk && langOk && countryOk
        }
    }

    fun filterRecommendations(
        items: List<PodcastRecommendation>,
        category: String,
        duration: ForYouDurationFilter,
        language: ForYouLanguageFilter,
        country: ForYouCountryFilter
    ): List<PodcastRecommendation> {
        val exactMatch = { rec: PodcastRecommendation ->
            category == "Todos" ||
                CategoryMapper.matches(rec.category, category, "") ||
                CategoryMapper.matches(rec.theme, category, "")
        }
        return items.asSequence()
            .filter { rec ->
                val catOk = exactMatch(rec) ||
                    CategoryMapper.matches(rec.category, category, "${rec.title} ${rec.description}") ||
                    CategoryMapper.matches(rec.theme, category, "${rec.title} ${rec.description}")
                catOk &&
                    ForYouAiHookHelper.matchDuration(rec.fullDurationMs, duration) &&
                    ForYouAiHookHelper.matchLanguage(rec.lang, language) &&
                    country.matches(rec.region)
            }
            .distinctBy { it.audio.substringBefore('?').trim().lowercase().ifBlank { it.id } }
            .distinctBy { "${it.title.trim().lowercase()}|${it.author.trim().lowercase()}" }
            .sortedByDescending { if (exactMatch(it)) 1 else 0 }
            .toList()
    }

    fun markInternalCatalogActive(category: String) {
        clearExternalCache()
        _feedOriginState.value = ForYouFeedOriginState(
            activeCategory = category,
            isSearchingExternal = false,
            isUsingExternalCatalog = false,
            externalNoticeMessage = null,
            externalError = null,
            externalResultCount = 0
        )
    }

    fun triggerExternalFallbackIfNeeded(
        category: String,
        excludedIds: Set<String>,
        blacklistedShowIds: Set<String>,
        forceRefresh: Boolean = false,
        onExternalResolved: (List<PodcastRecommendation>) -> Unit
    ) {
        val dur = _durationFilter.value
        val lang = _languageFilter.value
        val country = _countryFilter.value
        val hasRegionOrLangFilter = country != ForYouCountryFilter.ALL || lang != ForYouLanguageFilter.ALL
        if (category.equals("Todos", ignoreCase = true) && !hasRegionOrLangFilter && !forceRefresh) {
            markInternalCatalogActive(category)
            return
        }
        val queryKey = buildCacheKey(category, dur, lang, country)
        if (!forceRefresh && cachedExternalKey == queryKey && cachedExternalItems.isNotEmpty()) {
            val filteredCached = cachedExternalItems.filter {
                it.id !in excludedIds && it.feedUrl !in blacklistedShowIds
            }
            if (filteredCached.isNotEmpty()) {
                onExternalResolved(filteredCached)
                _feedOriginState.value = ForYouFeedOriginState(
                    activeCategory = category,
                    isSearchingExternal = false,
                    isUsingExternalCatalog = true,
                    externalNoticeMessage = "A mostrar conteúdo encontrado fora do repositório LydraCast para \"$category\"",
                    externalError = null,
                    externalResultCount = filteredCached.size
                )
                return
            }
        }

        if (forceRefresh) clearExternalCache()
        fallbackJob?.cancel()
        val requestId = activeFallbackRequestId.incrementAndGet()
        _feedOriginState.value = ForYouFeedOriginState(
            activeCategory = category,
            isSearchingExternal = true,
            isUsingExternalCatalog = false,
            externalNoticeMessage = null,
            externalError = null
        )

        fallbackJob = scope.launch(Dispatchers.IO) {
            try {
                val result = resolver.resolveForCategory(
                    category = category,
                    languageFilter = lang,
                    countryFilter = country,
                    durationFilter = dur,
                    excludedIds = excludedIds,
                    blacklistedShowIds = blacklistedShowIds
                )
                ensureActive()
                if (requestId != activeFallbackRequestId.get()) return@launch
                result.onSuccess { items ->
                    val distinctItems = items.distinctBy { it.id }
                    withContext(Dispatchers.Main.immediate) {
                        if (requestId != activeFallbackRequestId.get()) return@withContext
                        if (distinctItems.isNotEmpty()) {
                            cachedExternalKey = queryKey
                            cachedExternalItems = distinctItems
                            onExternalResolved(distinctItems)
                            _feedOriginState.value = ForYouFeedOriginState(
                                activeCategory = category,
                                isSearchingExternal = false,
                                isUsingExternalCatalog = true,
                                externalNoticeMessage = "A mostrar conteúdo encontrado fora do repositório LydraCast para \"$category\"",
                                externalError = null,
                                externalResultCount = distinctItems.size
                            )
                        } else {
                            clearExternalCache()
                            _feedOriginState.value = ForYouFeedOriginState(
                                activeCategory = category,
                                isSearchingExternal = false,
                                isUsingExternalCatalog = false,
                                externalNoticeMessage = null,
                                externalError = "Nenhum episódio reproduzível encontrado no repositório externo para \"$category\"."
                            )
                        }
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    withContext(Dispatchers.Main.immediate) {
                        if (requestId != activeFallbackRequestId.get()) return@withContext
                        clearExternalCache()
                        _feedOriginState.value = ForYouFeedOriginState(
                            activeCategory = category,
                            isSearchingExternal = false,
                            isUsingExternalCatalog = false,
                            externalError = err.message ?: "Falha ao consultar o repositório externo."
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                withContext(Dispatchers.Main.immediate) {
                    if (requestId != activeFallbackRequestId.get()) return@withContext
                    clearExternalCache()
                    _feedOriginState.value = ForYouFeedOriginState(
                        activeCategory = category,
                        isSearchingExternal = false,
                        isUsingExternalCatalog = false,
                        externalError = e.message ?: "Falha ao consultar o repositório externo."
                    )
                }
            }
        }
    }

    fun loadMoreExternalSilently(
        category: String,
        excludedIds: Set<String>,
        blacklistedShowIds: Set<String>,
        onMoreResolved: (List<PodcastRecommendation>) -> Unit
    ) {
        val dur = _durationFilter.value
        val lang = _languageFilter.value
        val country = _countryFilter.value
        val hasRegionOrLangFilter = country != ForYouCountryFilter.ALL || lang != ForYouLanguageFilter.ALL
        if ((category.equals("Todos", ignoreCase = true) && !hasRegionOrLangFilter && !_feedOriginState.value.isUsingExternalCatalog) ||
            _feedOriginState.value.isSearchingExternal
        ) return
        val queryKey = buildCacheKey(category, dur, lang, country)
        val requestId = activeFallbackRequestId.get()
        scope.launch(Dispatchers.IO) {
            try {
                val result = resolver.resolveForCategory(
                    category = category,
                    languageFilter = lang,
                    countryFilter = country,
                    durationFilter = dur,
                    excludedIds = excludedIds,
                    blacklistedShowIds = blacklistedShowIds
                )
                ensureActive()
                if (requestId != activeFallbackRequestId.get()) return@launch
                result.onSuccess { items ->
                    val fresh = items.filter { it.id !in excludedIds }.distinctBy { it.id }
                    if (fresh.isNotEmpty()) {
                        withContext(Dispatchers.Main.immediate) {
                            if (requestId != activeFallbackRequestId.get()) return@withContext
                            if (cachedExternalKey == queryKey) {
                                cachedExternalItems = (cachedExternalItems + fresh).distinctBy { it.id }
                            }
                            onMoreResolved(fresh)
                            _feedOriginState.update { state ->
                                if (state.activeCategory == category && state.isUsingExternalCatalog) {
                                    state.copy(externalResultCount = (cachedExternalItems.size).coerceAtLeast(state.externalResultCount))
                                } else state
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
            }
        }
    }

    fun generateAiHook(rec: PodcastRecommendation) {
        if (rec.id.isBlank() || _aiHooks.value.containsKey(rec.id) || _loadingHookId.value == rec.id) return
        _loadingHookId.value = rec.id
        scope.launch {
            try {
                val hook = ForYouAiHookHelper.generateHook(rec)
                _aiHooks.update { it + (rec.id to hook) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                _aiHooks.update { it + (rec.id to ForYouAiHookHelper.buildLocalHook(rec)) }
            } finally {
                if (_loadingHookId.value == rec.id) {
                    _loadingHookId.value = null
                }
            }
        }
    }

    fun boostSimilar(rec: PodcastRecommendation, onBoosted: () -> Unit) {
        scope.launch {
            try {
                val profile = userPrefs.userBehaviorProfileFlow.firstOrNull()
                    ?: com.example.feature.foryou.UserBehaviorProfile()
                val nextCatWeight = (profile.categoryWeights[rec.category] ?: 0f) + 0.6f
                val nextAuthorWeight = (profile.authorWeights[rec.author] ?: 0f) + 0.5f
                userPrefs.updateUserBehaviorProfile(
                    profile.copy(
                        categoryWeights = profile.categoryWeights + (rec.category to nextCatWeight),
                        authorWeights = profile.authorWeights + (rec.author to nextAuthorWeight),
                        lastActiveMs = System.currentTimeMillis()
                    )
                )
                withContext(Dispatchers.Main) {
                    onBoosted()
                    Toast.makeText(application, "Vamos priorizar mais episódios de ${rec.category}", Toast.LENGTH_SHORT).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
            }
        }
    }

    fun mapLibraryFallbackEpisodes(
        episodes: List<PodcastEpisode>,
        subbedChannels: List<PodcastChannel>,
        channelRegions: Map<String, String> = emptyMap()
    ): List<PodcastRecommendation> {
        val subUrls = subbedChannels.map { it.feedUrl }.toSet()
        return RecommendationEngine.diversifyEpisodeList(episodes, limit = 20).map { ep ->
            val isLib = ep.feedUrl in subUrls || ep.isSavedForOffline || ep.isDownloaded
            val cat = CategoryMapper.map(ep.topic.ifBlank { "${ep.title} ${ep.description}" })
            val region = ForYouAiHookHelper.inferRegionFromEpisode(ep, channelRegions)
            val rec = PodcastRecommendation(
                id = ep.id,
                title = ep.title,
                author = ep.creatorName,
                category = cat,
                theme = ep.topic.ifBlank { cat },
                lang = ep.language.ifBlank { ForYouAiHookHelper.inferLanguageLabelFromRegion(region) },
                region = region,
                audio = ep.audioUrl,
                imageUrl = ep.creatorAvatar,
                youtubeUrl = ep.youtubeUrl,
                description = ep.description,
                feedUrl = ep.feedUrl,
                fullDurationMs = ep.fullDurationMs,
                summaryText = ep.summaryText,
                chaptersJson = ep.chaptersJson,
                recommendationReason = if (isLib) "Da tua Biblioteca" else "Descobrir · $cat",
                sourceType = if (isLib) RecommendationSourceType.LIBRARY else RecommendationSourceType.LYDRACAST_DISCOVER,
                isExternalSource = false
            )
            rec.copy(keyMomentMs = ForYouAiHookHelper.computeKeyMomentMs(rec))
        }
    }

    internal fun setExternalOriginStateForTest(state: ForYouFeedOriginState) {
        _feedOriginState.value = state
    }

    fun forceExternalSearch(currentCategory: String, updateCategory: (String) -> Unit) {
        if (currentCategory.isBlank()) {
            updateCategory("Todos")
        }
        clearExternalCache()
    }

    fun updateCategoryOrder(orderedCategories: List<String>) {
        val clean = orderedCategories.map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("Todos", ignoreCase = true) }
            .distinct()
        _categoryOrderOverride.value = clean
        scope.launch(Dispatchers.IO) {
            runCatching { UserStatsAndLibraryPrefsHelper.saveForYouCategoryOrder(application, clean) }
        }
    }

    fun mergeCategoriesWithOrder(
        baseCategories: List<String>,
        customOrder: List<String>
    ): List<String> {
        val uniqueBase = baseCategories.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val topicItems = uniqueBase.filterNot { it.equals("Todos", ignoreCase = true) }
        if (customOrder.isEmpty()) {
            return listOf("Todos") + topicItems
        }
        val indexByNormalized = HashMap<String, Int>(customOrder.size)
        customOrder.forEachIndexed { idx, name ->
            val key = name.trim().lowercase()
            if (key.isNotBlank() && !indexByNormalized.containsKey(key)) {
                indexByNormalized[key] = idx
            }
        }
        val sortedTopics = topicItems.sortedWith(
            compareBy<String> { indexByNormalized[it.lowercase()] ?: Int.MAX_VALUE }
        )
        return listOf("Todos") + sortedTopics
    }
}
