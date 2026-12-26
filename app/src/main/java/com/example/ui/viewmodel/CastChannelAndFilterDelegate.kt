package com.example.ui.viewmodel

import android.app.Application
import com.example.core.player.PlaybackManager
import com.example.data.UserPreferencesRepository
import com.example.data.database.CollectionFolder
import com.example.data.database.EpisodeEntity
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.database.RssChannel
import com.example.data.repository.CastRepository
import com.example.data.repository.CloudSyncRepository
import com.example.data.repository.RemoteConfigRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

internal class CastChannelAndFilterDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: CastRepository,
    private val remoteConfigRepository: RemoteConfigRepository,
    private val userPrefs: UserPreferencesRepository,
    collectionFolders: StateFlow<List<CollectionFolder>>,
    private val smartFolderFeedUrls: StateFlow<Map<String, Set<String>>> = MutableStateFlow(emptyMap()),
    private val autoDownloadSubscribed: () -> Boolean,
    private val runAutoDownloadIfEnabled: suspend () -> Unit,
    private val onAddCuratedChannel: (RssChannel) -> Unit,
    private val onMarkEpisodeRemoved: (String) -> Unit,
    private val onRemoveFromWaitingList: (PodcastEpisode) -> Unit,
    private val onStopPlaybackIfEpisodeId: (String) -> Unit,
    private val onAutoRoutedEpisodes: (playNext: List<PodcastEpisode>, playLast: List<PodcastEpisode>) -> Unit = { _, _ -> }
) {
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOrder = MutableStateFlow(userPrefs.getPodcastsSortOrderSync())
    val sortOrder: StateFlow<String> = _sortOrder.asStateFlow()

    private val _podcastsCustomOrderOverride = MutableStateFlow<List<String>?>(null)

    val podcastsCustomOrder: StateFlow<List<String>> = combine(
        userPrefs.podcastsCustomOrderFlow,
        _podcastsCustomOrderOverride
    ) { persisted, override ->
        override ?: persisted
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    init {
        scope.launch(Dispatchers.IO) {
            val savedSort = runCatching { userPrefs.podcastsSortOrderFlow.first() }.getOrDefault("custom")
            if (savedSort.isNotBlank()) {
                _sortOrder.value = savedSort
            }
        }
        scope.launch(Dispatchers.IO) {
            repository.allSubscribedChannels.collect { channels ->
                if (_sortOrder.value != "custom" || channels.isEmpty()) return@collect
                val subscribedSet = channels.mapNotNull { ch -> ch.feedUrl.takeIf { it.isNotBlank() } }.toSet()
                val rawStored = _podcastsCustomOrderOverride.value ?: userPrefs.podcastsCustomOrderFlow.first()
                val current = rawStored.filter { it in subscribedSet }.distinct()
                val missing = channels
                    .filter { it.feedUrl.isNotBlank() && it.feedUrl !in current }
                    .distinctBy { it.feedUrl }
                    .sortedWith(
                        compareByDescending<PodcastChannel> { it.lastUpdatedTimestamp }
                            .thenBy { it.title.lowercase() }
                            .thenBy { it.feedUrl }
                    )
                    .map { it.feedUrl }
                val merged = current + missing
                if (merged != rawStored) {
                    _podcastsCustomOrderOverride.value = merged
                    userPrefs.updatePodcastsCustomOrder(merged)
                }
            }
        }
    }

    private val _selectedFolderId = MutableStateFlow<String?>(null)
    val selectedFolderId: StateFlow<String?> = _selectedFolderId.asStateFlow()

    private val _podcastsSelectedCategory = MutableStateFlow("Todos")
    val podcastsSelectedCategory: StateFlow<String> = _podcastsSelectedCategory.asStateFlow()

    private val _selectedRssFeedUrl = MutableStateFlow<String?>(null)
    val selectedRssFeedUrl: StateFlow<String?> = _selectedRssFeedUrl.asStateFlow()

    private val _selectedChannel = MutableStateFlow<PodcastChannel?>(null)
    private val _rssEpisodes = MutableStateFlow<List<PodcastEpisode>>(emptyList())

    private val _channelCategoryOverridesOverride =
        MutableStateFlow<Map<String, com.example.data.ChannelCategoryOverride>?>(null)

    val channelCategoryOverrides: StateFlow<Map<String, com.example.data.ChannelCategoryOverride>> = combine(
        com.example.data.ChannelCategoryOverrideHelper.overridesFlow(application),
        _channelCategoryOverridesOverride
    ) { persisted, override ->
        override ?: persisted
    }.stateIn(
        scope,
        SharingStarted.Eagerly,
        com.example.data.ChannelCategoryOverrideHelper.getOverridesSync(application)
    )

    val selectedChannel: StateFlow<PodcastChannel?> = combine(
        _selectedChannel,
        channelCategoryOverrides
    ) { ch, overrides ->
        ch?.let { com.example.data.ChannelCategoryOverrideHelper.applyOverridesToChannel(it, overrides) }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    val rssEpisodes: StateFlow<List<PodcastEpisode>> = combine(
        _rssEpisodes,
        channelCategoryOverrides
    ) { eps, overrides ->
        com.example.data.ChannelCategoryOverrideHelper.applyOverridesToEpisodes(eps, overrides)
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _isLoadingRss = MutableStateFlow(false)
    val isLoadingRss: StateFlow<Boolean> = _isLoadingRss.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _rssError = MutableStateFlow<String?>(null)
    val rssError: StateFlow<String?> = _rssError.asStateFlow()

    private val effectiveSubscribedChannelsFlow: Flow<List<PodcastChannel>> = combine(
        repository.allSubscribedChannels,
        channelCategoryOverrides
    ) { channels, overrides ->
        com.example.data.ChannelCategoryOverrideHelper.applyOverridesToChannels(channels, overrides)
    }

    val allSubscribedChannels: StateFlow<List<PodcastChannel>> = effectiveSubscribedChannelsFlow
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val subscribedChannels: StateFlow<List<PodcastChannel>> = effectiveSubscribedChannelsFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val subscribedChannelsAsRss: StateFlow<List<RssChannel>> = effectiveSubscribedChannelsFlow.map { list ->
        list.map { channel ->
            RssChannel(
                title = channel.title,
                description = channel.description,
                feedUrl = channel.feedUrl,
                imageUrl = channel.displayImageUrl,
                category = channel.category
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val savedRssFeeds: StateFlow<List<RssChannel>> = subscribedChannelsAsRss

    val channelStats: StateFlow<Map<String, CastViewModel.ChannelStats>> = repository.allEpisodes.map { episodes ->
        val now = System.currentTimeMillis()
        episodes.groupBy { it.feedUrl }.mapValues { (_, channelEpisodes) ->
            val unplayedCount = channelEpisodes.count { !it.isListened }
            val progress = if (channelEpisodes.isEmpty()) 0f else channelEpisodes.count { it.isListened }.toFloat() / channelEpisodes.size
            val hasNew = channelEpisodes.any { (now - it.pubDateMs) < 86_400_000L }
            val lastPlayed = channelEpisodes.filter { it.playbackPositionMs > 0 }.maxByOrNull { it.lastPlayedTimestamp }
                ?: channelEpisodes.maxByOrNull { it.pubDateMs }

            CastViewModel.ChannelStats(
                unplayedCount = unplayedCount,
                progress = progress,
                hasNew = hasNew,
                lastEpisodePosition = lastPlayed?.playbackPositionMs ?: 0L,
                lastEpisodeDuration = lastPlayed?.fullDurationMs ?: 0L
            )
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val filteredFeeds: StateFlow<List<RssChannel>> = combine(
        combine(effectiveSubscribedChannelsFlow, searchQuery, sortOrder) { channels, query, sort ->
            Triple(channels, query, sort)
        },
        combine(podcastsSelectedCategory, selectedFolderId, collectionFolders) { category, folderId, folders ->
            Triple(category, folderId, folders)
        },
        combine(podcastsCustomOrder, smartFolderFeedUrls) { customOrder, folderFeeds ->
            customOrder to folderFeeds
        }
    ) { (channels, query, sort), (category, folderId, folders), (customOrder, smartFolderFeeds) ->
        var result = channels.filter {
            query.isBlank() ||
                it.title.contains(query, ignoreCase = true) ||
                it.category.contains(query, ignoreCase = true)
        }

        if (category != "Todos") {
            result = result.filter { it.category.equals(category, ignoreCase = true) }
        }

        if (folderId != null) {
            val smartFeeds = smartFolderFeeds[folderId]
            val legacyFolder = folders.find { it.id == folderId }
            val allowedFeeds = smartFeeds ?: legacyFolder?.feedUrls
            if (allowedFeeds != null) {
                result = result.filter { it.feedUrl in allowedFeeds }
            }
        }

        val sorted = when (sort) {
            "az" -> result.sortedBy { it.title.lowercase() }
            "za" -> result.sortedByDescending { it.title.lowercase() }
            "custom" -> {
                val indexMap = customOrder.withIndex().associate { it.value to it.index }
                result.sortedWith(
                    compareBy<PodcastChannel> { indexMap[it.feedUrl] ?: Int.MAX_VALUE }
                        .thenBy { it.title.lowercase() }
                        .thenBy { it.feedUrl }
                )
            }
            "recent" -> result.sortedByDescending { it.lastUpdatedTimestamp }
            else -> {
                val indexMap = customOrder.withIndex().associate { it.value to it.index }
                result.sortedWith(
                    compareBy<PodcastChannel> { indexMap[it.feedUrl] ?: Int.MAX_VALUE }
                        .thenBy { it.title.lowercase() }
                        .thenBy { it.feedUrl }
                )
            }
        }

        sorted.map { channel ->
            RssChannel(
                title = channel.title,
                description = channel.description,
                feedUrl = channel.feedUrl,
                imageUrl = channel.displayImageUrl,
                category = channel.category
            )
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val rssOperations = CastChannelRssOperations(
        application = application,
        scope = scope,
        repository = repository,
        remoteConfigRepository = remoteConfigRepository,
        userPrefs = userPrefs,
        selectedRssFeedUrl = _selectedRssFeedUrl,
        selectedChannel = _selectedChannel,
        rssEpisodes = _rssEpisodes,
        isLoadingRss = _isLoadingRss,
        rssError = _rssError,
        onAddCuratedChannel = onAddCuratedChannel
    )

    fun initChannelMigrationFixV3() = rssOperations.initChannelMigrationFixV3()

    fun setChannelCategoryOverride(
        channel: PodcastChannel,
        newCategory: String,
        originalCategory: String
    ) {
        val cleanNew = newCategory.trim()
        if (cleanNew.isBlank()) return
        val key = com.example.data.ChannelCategoryOverrideHelper.canonicalKey(channel.feedUrl, channel.channelId)
        val currentMap = (_channelCategoryOverridesOverride.value ?: channelCategoryOverrides.value).toMutableMap()
        val existing = com.example.data.ChannelCategoryOverrideHelper.findOverride(currentMap, channel.feedUrl, channel.channelId)
        val preservedOriginal = existing?.originalCategory?.takeIf { it.isNotBlank() } ?: originalCategory.trim()
        com.example.data.ChannelCategoryOverrideHelper.candidateKeys(channel.feedUrl, channel.channelId).forEach {
            currentMap.remove(it)
        }
        currentMap[key] = com.example.data.ChannelCategoryOverride(
            feedUrlKey = key,
            customCategory = cleanNew,
            originalCategory = preservedOriginal,
            updatedAtMs = System.currentTimeMillis()
        )
        _channelCategoryOverridesOverride.value = currentMap
        _selectedChannel.value = _selectedChannel.value?.let { cur ->
            if (cur.feedUrl == channel.feedUrl) cur.copy(category = cleanNew) else cur
        }
        com.example.data.api.NavigationStagingCache.stageChannel(channel.copy(category = cleanNew))
        scope.launch(Dispatchers.IO) {
            val persisted = com.example.data.ChannelCategoryOverrideHelper.setCategoryOverride(
                context = application,
                feedUrl = channel.feedUrl,
                channelId = channel.channelId,
                customCategory = cleanNew,
                originalCategory = preservedOriginal
            )
            _channelCategoryOverridesOverride.value = persisted
            val dbChannel = repository.getChannelByUrl(channel.feedUrl)
            if (dbChannel != null && dbChannel.category != cleanNew) {
                repository.upsertChannel(dbChannel.copy(category = cleanNew))
            }
        }
    }

    fun clearChannelCategoryOverride(channel: PodcastChannel) {
        val currentMap = (_channelCategoryOverridesOverride.value ?: channelCategoryOverrides.value).toMutableMap()
        val existing = com.example.data.ChannelCategoryOverrideHelper.findOverride(currentMap, channel.feedUrl, channel.channelId)
        val restored = existing?.originalCategory?.takeIf { it.isNotBlank() }
        com.example.data.ChannelCategoryOverrideHelper.candidateKeys(channel.feedUrl, channel.channelId).forEach {
            currentMap.remove(it)
        }
        _channelCategoryOverridesOverride.value = currentMap
        if (restored != null) {
            _selectedChannel.value = _selectedChannel.value?.let { cur ->
                if (cur.feedUrl == channel.feedUrl) cur.copy(category = restored) else cur
            }
            com.example.data.api.NavigationStagingCache.stageChannel(channel.copy(category = restored))
        }
        scope.launch(Dispatchers.IO) {
            val (persisted, restoredOrig) = com.example.data.ChannelCategoryOverrideHelper.clearCategoryOverride(
                context = application,
                feedUrl = channel.feedUrl,
                channelId = channel.channelId
            )
            _channelCategoryOverridesOverride.value = persisted
            val targetCategory = restoredOrig ?: restored
            if (!targetCategory.isNullOrBlank()) {
                val dbChannel = repository.getChannelByUrl(channel.feedUrl)
                if (dbChannel != null && dbChannel.category != targetCategory) {
                    repository.upsertChannel(dbChannel.copy(category = targetCategory))
                }
            }
        }
    }

    fun setRssError(message: String?) { _rssError.value = message }
    fun updateSearchQuery(query: String) { _searchQuery.value = query }
    fun updateSortOrder(order: String) {
        _sortOrder.value = order
        scope.launch(Dispatchers.IO) {
            userPrefs.updatePodcastsSortOrder(order)
        }
    }

    fun reorderSubscribedChannels(fromFeedUrl: String, toFeedUrl: String) {
        val visible = filteredFeeds.value.map { it.feedUrl }
        val allSub = subscribedChannels.value.map { it.feedUrl }
        val updatedOrder = PodcastChannelOrderHelper.computeReorderedFeedUrls(
            visibleFeedUrls = visible,
            allSubscribedFeedUrls = allSub,
            existingCustomOrder = podcastsCustomOrder.value,
            fromFeedUrl = fromFeedUrl,
            toFeedUrl = toFeedUrl
        )
        if (updatedOrder == podcastsCustomOrder.value && _sortOrder.value == "custom") return
        _podcastsCustomOrderOverride.value = updatedOrder
        _sortOrder.value = "custom"
        scope.launch(Dispatchers.IO) {
            userPrefs.updatePodcastsSortOrder("custom")
            userPrefs.updatePodcastsCustomOrder(updatedOrder)
        }
    }

    fun updateSelectedFolderId(id: String?) { _selectedFolderId.value = id }
    fun updatePodcastsSelectedCategory(category: String) { _podcastsSelectedCategory.value = category }

    fun clearPodcastsFilters() {
        _searchQuery.value = ""
        _selectedFolderId.value = null
        _podcastsSelectedCategory.value = "Todos"
    }

    fun refreshLibrary() {
        scope.launch {
            _isRefreshing.value = true
            repository.refreshLibraryData(onAutoRoutedEpisodes = onAutoRoutedEpisodes)
            if (autoDownloadSubscribed()) {
                launch(Dispatchers.IO) { runAutoDownloadIfEnabled() }
            }
            _isRefreshing.value = false
        }
    }

    fun saveRssChannel(
        channel: RssChannel,
        onSuccess: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) = rssOperations.saveRssChannel(channel, onSuccess, onError)

    fun removeSavedRssChannel(
        feedUrl: String,
        onSuccess: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) = rssOperations.removeSavedRssChannel(feedUrl, onSuccess, onError)

    fun selectRssFeed(feedUrl: String) = rssOperations.selectRssFeed(feedUrl)

    fun addCustomRssFeed(url: String) = rssOperations.addCustomRssFeed(url)

    fun fetchEpisodesFromRss(feedUrl: String, isBackground: Boolean = false) =
        rssOperations.fetchEpisodesFromRss(feedUrl, isBackground)

    fun getEpisodesForPodcast(podcastId: String): Flow<List<EpisodeEntity>> =
        repository.getEpisodesForPodcast(podcastId)

    fun toggleSubscribeChannel(
        creatorName: String,
        creatorAvatar: String,
        feedUrl: String,
        channelId: String = "",
        category: String = "Inscrito",
        onSuccess: ((Boolean) -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) = rssOperations.toggleSubscribeChannel(
        creatorName = creatorName,
        creatorAvatar = creatorAvatar,
        feedUrl = feedUrl,
        channelId = channelId,
        category = category,
        onSuccess = onSuccess,
        onError = onError
    )

    fun toggleLike(episodeId: String) {
        scope.launch(Dispatchers.IO) {
            repository.toggleLikeEpisode(episodeId)
            CloudSyncRepository.getInstance(application).uploadBackup()
            val current = PlaybackManager.activeEpisodeState.value
            if (current?.id == episodeId) {
                PlaybackManager.updateActiveEpisode(
                    current.copy(
                        isLiked = !current.isLiked,
                        likesCount = if (current.isLiked) current.likesCount - 1 else current.likesCount + 1
                    )
                )
            }
        }
    }

    fun deleteEpisode(episode: PodcastEpisode) {
        onMarkEpisodeRemoved(episode.id)
        onRemoveFromWaitingList(episode)
        scope.launch(Dispatchers.IO) {
            repository.deleteEpisode(episode)
            onStopPlaybackIfEpisodeId(episode.id)
        }
    }
}
