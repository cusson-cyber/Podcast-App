package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.util.Log
import com.example.data.UserPreferencesRepository
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.database.RssChannel
import com.example.data.repository.CastRepository
import com.example.data.repository.CloudSyncRepository
import com.example.data.repository.RemoteConfigRepository
import com.example.data.rss.LydraRssResolver
import com.example.data.rss.PodcastUrlResolver
import com.example.feature.foryou.LearningEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class CastChannelRssOperations(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: CastRepository,
    private val remoteConfigRepository: RemoteConfigRepository,
    private val userPrefs: UserPreferencesRepository,
    private val selectedRssFeedUrl: MutableStateFlow<String?>,
    private val selectedChannel: MutableStateFlow<PodcastChannel?>,
    private val rssEpisodes: MutableStateFlow<List<PodcastEpisode>>,
    private val isLoadingRss: MutableStateFlow<Boolean>,
    private val rssError: MutableStateFlow<String?>,
    private val onAddCuratedChannel: (RssChannel) -> Unit
) {
    fun initChannelMigrationFixV3() {
        scope.launch(Dispatchers.IO) {
            if (!userPrefs.hasPerformedSubscribedFixV3Flow.first()) {
                userPrefs.markSubscribedFixV3Performed()
                userPrefs.markDefaultsCleaned()
            }
        }

        scope.launch(Dispatchers.IO) {
            val sp = application.getSharedPreferences("castflow_rss_feeds", Context.MODE_PRIVATE)
            val currentSet = sp.getStringSet("saved_rss_channels_set", emptySet()) ?: emptySet()
            if (currentSet.isNotEmpty()) {
                currentSet.forEach { serialized ->
                    try {
                        val parts = serialized.split("|||")
                        if (parts.size >= 5) {
                            val feedUrl = parts[2]
                            val existing = repository.getChannelByUrl(feedUrl)
                            if (existing == null || !existing.isSubscribed) {
                                repository.subscribeChannel(
                                    PodcastChannel(
                                        feedUrl = feedUrl,
                                        channelId = feedUrl,
                                        title = parts[0],
                                        description = parts[1],
                                        imageUrl = parts[3],
                                        category = parts[4],
                                        isSubscribed = true
                                    )
                                )
                            }
                        }
                    } catch (e: Exception) {
                        Log.e("CastFlow", "Error migrating prefs feed to Room", e)
                    }
                }
                sp.edit().remove("saved_rss_channels_set").apply()
            }
        }
    }

    fun saveRssChannel(
        channel: RssChannel,
        onSuccess: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        scope.launch(Dispatchers.IO) {
            try {
                val existingOriginal = repository.getChannelByUrl(channel.feedUrl)
                val resolvedUrl = try {
                    LydraRssResolver.resolveRssUrl(channel.feedUrl)
                } catch (_: Exception) {
                    channel.feedUrl
                }
                val isSynthetic = com.example.data.api.AppleIdAndUrlHelper.isAppleSyntheticOrDirectoryTarget(channel.feedUrl)
                val canonicalFeedUrl = existingOriginal?.feedUrl ?: if (isSynthetic && resolvedUrl.startsWith("http", true) && !com.example.data.api.AppleIdAndUrlHelper.isAppleSyntheticOrDirectoryTarget(resolvedUrl)) resolvedUrl else channel.feedUrl.ifBlank { resolvedUrl }
                val appleId = com.example.data.api.AppleIdAndUrlHelper.extractAppleCollectionId(channel.feedUrl)

                val channelToSave = PodcastChannel(
                    feedUrl = canonicalFeedUrl,
                    channelId = existingOriginal?.channelId?.takeIf { it.isNotBlank() } ?: appleId?.let { "apple_$it" } ?: canonicalFeedUrl,
                    title = channel.title.ifBlank { existingOriginal?.title ?: "Podcast" },
                    description = channel.description.ifBlank { existingOriginal?.description ?: "" },
                    imageUrl = channel.imageUrl.ifBlank { existingOriginal?.imageUrl ?: "" },
                    rssImageUrl = existingOriginal?.rssImageUrl ?: "",
                    category = channel.category.ifBlank { existingOriginal?.category ?: "Podcast" },
                    isSubscribed = true
                )

                var savedChannel = repository.subscribeChannel(channelToSave)
                if (savedChannel.displayImageUrl.isBlank() &&
                    (resolvedUrl.startsWith("http://") || resolvedUrl.startsWith("https://"))
                ) {
                    try {
                        val enriched = repository.enrichChannelMetadataIfNeeded(canonicalFeedUrl)
                        if (enriched != null) {
                            savedChannel = enriched
                        } else {
                            val fetchedEpisodes = CastRssFeedParserDelegate.parseRssFeedNetwork(resolvedUrl)
                            if (fetchedEpisodes.isNotEmpty()) {
                                val first = fetchedEpisodes.first()
                                savedChannel = repository.subscribeChannel(
                                    savedChannel.copy(
                                        title = if (savedChannel.title.isBlank() || savedChannel.title == "Podcast RSS") {
                                            first.creatorName
                                        } else {
                                            savedChannel.title
                                        },
                                        rssImageUrl = first.creatorAvatar
                                    )
                                )
                                repository.insertEpisodes(fetchedEpisodes.map { ep -> ep.copy(feedUrl = canonicalFeedUrl) })
                            }
                        }
                    } catch (e: Exception) {
                        Log.w("CastFlow", "Enriching RSS metadata failed during subscribe, keeping channel", e)
                    }
                }

                CloudSyncRepository.getInstance(application).subscribePodcast(savedChannel)
                val currentProfile = userPrefs.userBehaviorProfileFlow.first()
                userPrefs.updateUserBehaviorProfile(LearningEngine.onSubscribe(currentProfile, savedChannel.feedUrl, savedChannel.category))

                withContext(Dispatchers.Main) { onSuccess?.invoke() }
            } catch (e: Exception) {
                Log.e("CastFlow", "Error in saveRssChannel", e)
                withContext(Dispatchers.Main) {
                    onError?.invoke("Não foi possível se inscrever no podcast. Tente novamente.")
                }
            }
        }
    }

    fun removeSavedRssChannel(
        feedUrl: String,
        onSuccess: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        scope.launch(Dispatchers.IO) {
            try {
                val cleanUrl = feedUrl.trim()
                val channel = repository.getChannelByUrl(cleanUrl) ?: repository.allSubscribedChannels.first().firstOrNull {
                    it.feedUrl.trimEnd('/') == cleanUrl.trimEnd('/') || it.channelId == cleanUrl
                }
                val targetFeedUrl = channel?.feedUrl?.takeIf { it.isNotBlank() } ?: cleanUrl

                repository.unsubscribeChannel(targetFeedUrl)
                repository.unsubscribeChannel(cleanUrl)
                channel?.let {
                    repository.unsubscribeChannel(it.feedUrl)
                    repository.unsubscribeChannelById(it.channelId)
                }

                try {
                    val db = com.example.data.database.AppDatabase.getDatabase(application)
                    db.podcastChannelDao().updateSubscriptionStatus(targetFeedUrl, false)
                    db.podcastChannelDao().updateSubscriptionStatus(cleanUrl, false)
                    channel?.let { db.podcastChannelDao().updateSubscriptionStatus(it.feedUrl, false) }
                } catch (_: Exception) {}

                withContext(Dispatchers.Main) { onSuccess?.invoke() }
                channel?.let { ch ->
                    scope.launch(Dispatchers.IO) {
                        runCatching {
                            CloudSyncRepository.getInstance(application).unsubscribePodcast(ch)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("CastFlow", "Error in removeSavedRssChannel", e)
                withContext(Dispatchers.Main) {
                    onError?.invoke("Não foi possível cancelar a inscrição. Tente novamente.")
                }
            }
        }
    }

    fun selectRssFeed(feedUrl: String) {
        val isSwitchingFeed = selectedRssFeedUrl.value != feedUrl
        if (!isSwitchingFeed && rssEpisodes.value.isNotEmpty()) return
        if (isSwitchingFeed) {
            rssEpisodes.value = emptyList()
        }
        selectedRssFeedUrl.value = feedUrl
        rssError.value = null
        isLoadingRss.value = true

        scope.launch(Dispatchers.IO) {
            var channel = resolveOrStageChannel(feedUrl)
            if (channel.feedUrl.isNotBlank()) {
                runCatching { repository.upsertChannel(channel) }
            }
            com.example.data.api.NavigationStagingCache.stageChannel(channel)
            selectedChannel.value = channel

            val canonicalKey = channel.feedUrl.ifBlank { feedUrl }
            val cachedEpisodes = repository.getEpisodesByFeedUrlSync(canonicalKey).ifEmpty {
                if (canonicalKey != feedUrl) repository.getEpisodesByFeedUrlSync(feedUrl) else emptyList()
            }
            if (cachedEpisodes.isNotEmpty()) {
                com.example.data.api.NavigationStagingCache.stageEpisodes(cachedEpisodes)
                rssEpisodes.value = cachedEpisodes
                isLoadingRss.value = false
                if (channel.isSubscribed) fetchEpisodesFromRssInternal(feedUrl, channel, isBackground = true)
            } else {
                fetchEpisodesFromRssInternal(feedUrl, channel, isBackground = false)
            }
        }
    }

    fun addCustomRssFeed(url: String) {
        if (url.isBlank()) return
        scope.launch(Dispatchers.IO) {
            isLoadingRss.value = true
            rssError.value = null
            try {
                val resolvedUrl = PodcastUrlResolver.resolvePodcastUrl(url)
                val fetched = CastRssFeedParserDelegate.parseRssFeedNetwork(resolvedUrl)
                if (fetched.isNotEmpty()) {
                    val firstEpisode = fetched.first()
                    val newChannel = RssChannel(
                        title = firstEpisode.creatorName.ifBlank { "Podcast RSS" },
                        description = "Canal RSS customizável adicionado pelo utilizador.",
                        feedUrl = resolvedUrl,
                        imageUrl = firstEpisode.creatorAvatar,
                        category = "Personalizado"
                    )
                    onAddCuratedChannel(newChannel)
                    saveRssChannel(newChannel)
                    selectedRssFeedUrl.value = resolvedUrl
                    rssEpisodes.value = fetched
                } else {
                    rssError.value = "O feed RSS fornecido está vazio ou não possui um formato de áudio legível."
                }
            } catch (e: Exception) {
                Log.e("CastFlowRSS", "Erro em addCustomRssFeed: ${e.message}")
                rssError.value = e.message ?: "Falha ao carregar o feed RSS. Verifique a URL do canal."
            } finally {
                isLoadingRss.value = false
            }
        }
    }

    fun fetchEpisodesFromRss(feedUrl: String, isBackground: Boolean = false) {
        scope.launch(Dispatchers.IO) {
            val preferred = selectedChannel.value?.takeIf { it.feedUrl == feedUrl }
            fetchEpisodesFromRssInternal(feedUrl, preferred, isBackground)
        }
    }

    private suspend fun resolveOrStageChannel(feedUrl: String): PodcastChannel {
        val dbExisting = repository.getChannelByUrl(feedUrl)
        if (dbExisting != null) return dbExisting

        val staged = com.example.data.api.NavigationStagingCache.getChannel(feedUrl)
        if (staged != null) {
            val matchedByCanonical = repository.getChannelByUrl(staged.feedUrl)
            return if (matchedByCanonical != null) {
                matchedByCanonical.copy(
                    title = matchedByCanonical.title.takeIf { it.isNotBlank() && it != "Podcast" } ?: staged.title,
                    imageUrl = matchedByCanonical.imageUrl.ifBlank { staged.imageUrl },
                    rssImageUrl = matchedByCanonical.rssImageUrl.ifBlank { staged.rssImageUrl }
                )
            } else {
                staged
            }
        }

        val searchQuery = com.example.data.api.AppleIdAndUrlHelper.extractAppleSearchQuery(feedUrl)
        val collectionId = com.example.data.api.AppleIdAndUrlHelper.extractAppleCollectionId(feedUrl)
        val appleCandidate = when {
            searchQuery != null -> runCatching {
                com.example.data.api.AppleIdAndUrlHelper.searchShowByName(searchQuery)
            }.getOrNull()
            collectionId != null -> runCatching {
                com.example.data.api.AppleIdAndUrlHelper.lookupShowByCollectionId(collectionId)
            }.getOrNull()
            else -> null
        }
        val materialized = appleCandidate?.let {
            com.example.data.repository.AppleCatalogMaterializer.toPodcastChannel(it)
        }
        if (materialized != null) {
            val matchedDb = repository.getChannelByUrl(materialized.feedUrl)
            return if (matchedDb != null) matchedDb.copy(isSubscribed = matchedDb.isSubscribed) else materialized
        }

        return PodcastChannel(
            feedUrl = feedUrl,
            channelId = collectionId?.let { "apple_$it" } ?: "rss_${feedUrl.hashCode().toUInt()}",
            title = searchQuery ?: "Podcast",
            description = "Canal RSS",
            category = "Podcast",
            isSubscribed = false
        )
    }

    private suspend fun fetchEpisodesFromRssInternal(
        feedUrl: String,
        preferredChannel: PodcastChannel?,
        isBackground: Boolean
    ) {
        if (!isBackground) isLoadingRss.value = true
        rssError.value = null
        try {
            var currentChannel = preferredChannel
                ?: repository.getChannelByUrl(feedUrl)
                ?: com.example.data.api.NavigationStagingCache.getChannel(feedUrl)
            var collectionId = com.example.data.api.AppleIdAndUrlHelper.extractAppleCollectionId(feedUrl)
                ?: com.example.data.api.AppleIdAndUrlHelper.extractAppleCollectionId(currentChannel?.channelId)
                ?: com.example.data.api.AppleIdAndUrlHelper.extractAppleCollectionId(currentChannel?.feedUrl)

            var rssCandidateUrl = currentChannel?.feedUrl
                ?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
                ?: feedUrl.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
                ?: ""

            if (rssCandidateUrl.isBlank() || com.example.data.api.AppleIdAndUrlHelper.isAppleSyntheticOrDirectoryTarget(rssCandidateUrl)) {
                val searchQuery = com.example.data.api.AppleIdAndUrlHelper.extractAppleSearchQuery(feedUrl)
                val showCandidate = when {
                    collectionId != null -> runCatching {
                        com.example.data.api.AppleIdAndUrlHelper.lookupShowByCollectionId(collectionId)
                    }.getOrNull()
                    searchQuery != null -> runCatching {
                        com.example.data.api.AppleIdAndUrlHelper.searchShowByName(searchQuery)
                    }.getOrNull()
                    else -> null
                }
                if (showCandidate != null) {
                    if (collectionId == null && showCandidate.collectionId > 0L) {
                        collectionId = showCandidate.collectionId
                    }
                    val cleanShowFeed = com.example.data.api.AppleDirectorySearchDataSource.sanitizeHttpUrl(showCandidate.feedUrl)
                    if (cleanShowFeed.isNotBlank()) rssCandidateUrl = cleanShowFeed
                    val upgraded = com.example.data.repository.AppleCatalogMaterializer.toPodcastChannel(showCandidate)
                    if (upgraded != null) {
                        val existingByUpgraded = repository.getChannelByUrl(upgraded.feedUrl)
                        val updatedChannel = (existingByUpgraded ?: upgraded).copy(
                            isSubscribed = (currentChannel?.isSubscribed == true) || (existingByUpgraded?.isSubscribed == true)
                        )
                        currentChannel = updatedChannel
                        repository.upsertChannel(updatedChannel)
                        selectedChannel.value = updatedChannel
                    }
                }
            }

            val resolvedUrl = if (rssCandidateUrl.isNotBlank()) {
                runCatching { LydraRssResolver.resolveRssUrl(rssCandidateUrl) }.getOrDefault(rssCandidateUrl)
            } else {
                ""
            }

            if (resolvedUrl.startsWith("http://", true) || resolvedUrl.startsWith("https://", true)) {
                val fetchedChannel = repository.fetchChannelFromRss(resolvedUrl)
                if (fetchedChannel != null) {
                    val merged = fetchedChannel.copy(
                        isSubscribed = (currentChannel?.isSubscribed == true) || fetchedChannel.isSubscribed,
                        channelId = currentChannel?.channelId?.takeIf { it.isNotBlank() } ?: fetchedChannel.channelId
                    )
                    repository.upsertChannel(merged)
                    currentChannel = merged
                    selectedChannel.value = merged
                }
            }

            val canonicalFeed = currentChannel?.feedUrl?.takeIf { it.isNotBlank() } ?: resolvedUrl.ifBlank { feedUrl }
            var fetched = repository.getEpisodesByFeedUrlSync(canonicalFeed).ifEmpty {
                if (resolvedUrl.isNotBlank() && resolvedUrl != canonicalFeed) {
                    repository.getEpisodesByFeedUrlSync(resolvedUrl)
                } else emptyList()
            }

            if (fetched.isEmpty() && (resolvedUrl.startsWith("http://", true) || resolvedUrl.startsWith("https://", true))) {
                fetched = CastRssFeedParserDelegate.parseRssFeedNetwork(resolvedUrl).map {
                    it.copy(
                        feedUrl = canonicalFeed,
                        channelId = currentChannel?.channelId ?: it.channelId
                    )
                }
                if (fetched.isNotEmpty()) repository.insertEpisodes(fetched)
            }

            if (fetched.isEmpty() && collectionId != null && collectionId > 0L) {
                val lookupEpisodes = runCatching {
                    com.example.data.api.AppleMagicMixCatalogClient().lookupShowEpisodes(
                        collectionId = collectionId,
                        limit = 25
                    )
                }.getOrDefault(emptyList())
                fetched = lookupEpisodes.mapNotNull { cand ->
                    com.example.data.repository.AppleCatalogMaterializer.toPodcastEpisode(cand, currentChannel)
                        ?.copy(feedUrl = canonicalFeed)
                }
                if (fetched.isNotEmpty()) repository.insertEpisodes(fetched)
            }

            if (fetched.isNotEmpty()) {
                com.example.data.api.NavigationStagingCache.stageEpisodes(fetched)
                rssEpisodes.value = fetched
            } else if (!isBackground) {
                rssError.value = "Não foi possível encontrar nenhum episódio neste feed."
            }
        } catch (e: Exception) {
            Log.e("CastFlowRSS", "Erro em fetchEpisodesFromRss: ${e.message}")
            if (!isBackground) rssError.value = "Erro ao conectar ao feed RSS."
        } finally {
            if (!isBackground) isLoadingRss.value = false
        }
    }

    fun toggleSubscribeChannel(
        creatorName: String,
        creatorAvatar: String,
        feedUrl: String,
        channelId: String = "",
        category: String = "Inscrito",
        onSuccess: ((Boolean) -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        scope.launch(Dispatchers.IO) {
            try {
                val targetUrl = feedUrl.ifEmpty { channelId }
                if (targetUrl.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        onError?.invoke("Não foi possível identificar o link do canal.")
                    }
                    return@launch
                }
                val existing = repository.getChannelByUrl(targetUrl)
                val willSubscribe = !(existing != null && existing.isSubscribed)
                if (willSubscribe) {
                    val channelToSave = PodcastChannel(
                        title = creatorName,
                        description = existing?.description ?: "Canal de podcast inscrito.",
                        feedUrl = targetUrl,
                        channelId = channelId.ifBlank { existing?.channelId ?: targetUrl },
                        imageUrl = creatorAvatar.ifBlank { existing?.imageUrl ?: "" },
                        rssImageUrl = existing?.rssImageUrl ?: "",
                        category = category,
                        isSubscribed = true
                    )
                    var finalChannel = repository.subscribeChannel(channelToSave)
                    if (finalChannel.displayImageUrl.isBlank() && (targetUrl.startsWith("http://") || targetUrl.startsWith("https://"))) {
                        finalChannel = repository.enrichChannelMetadataIfNeeded(targetUrl) ?: finalChannel
                    }
                    CloudSyncRepository.getInstance(application).subscribePodcast(finalChannel)
                } else {
                    repository.unsubscribeChannel(targetUrl)
                    existing?.let { CloudSyncRepository.getInstance(application).unsubscribePodcast(it) }
                }
                userPrefs.saveLastUpdated(System.currentTimeMillis())
                withContext(Dispatchers.Main) { onSuccess?.invoke(willSubscribe) }
            } catch (e: Exception) {
                Log.e("CastFlow", "Error in toggleSubscribeChannel", e)
                withContext(Dispatchers.Main) { onError?.invoke("Não foi possível atualizar a inscrição. Tente novamente.") }
            }
        }
    }
}


