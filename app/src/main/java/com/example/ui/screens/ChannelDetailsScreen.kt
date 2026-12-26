package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.PodcastEpisode
import com.example.data.database.RssChannel
import com.example.data.rss.UrlSanitizer
import com.example.ui.components.PlaybackState
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelDetailsScreen(
    channelUrl: String,
    viewModel: CastViewModel,
    onBack: () -> Unit,
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onEpisodeDetail: (PodcastEpisode) -> Unit
) {
    val rssEpisodes by viewModel.rssEpisodes.collectAsStateWithLifecycle()
    val isLoadingRss by viewModel.isLoadingRss.collectAsStateWithLifecycle()
    val channel by viewModel.selectedChannel.collectAsStateWithLifecycle()
    val rssError by viewModel.rssError.collectAsStateWithLifecycle()
    val waitingListIds by viewModel.waitingListIds.collectAsStateWithLifecycle()
    val savedFeedsState by viewModel.subscribedChannelsAsRss.collectAsStateWithLifecycle()
    val downloadedEpisodes by viewModel.downloadedEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val downloadingEpisodeIds by viewModel.downloadingEpisodeIds.collectAsStateWithLifecycle()
    val completedEpisodeIds by viewModel.completedEpisodeIds.collectAsStateWithLifecycle()
    val categoryOverrides by viewModel.channelCategoryOverrides.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var selectedTab by remember(channelUrl) { mutableIntStateOf(0) }
    var userRating by remember(channelUrl) { mutableStateOf<Int?>(null) }
    var aboutExpanded by remember(channelUrl) { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    var isSearchExpanded by remember(channelUrl) { mutableStateOf(false) }
    var searchQuery by remember(channelUrl) { mutableStateOf("") }
    var selectedFilter by remember(channelUrl) { mutableStateOf(EpisodeStatusFilter.ALL) }
    var sortOrder by remember(channelUrl) { mutableStateOf(EpisodeSortOrder.NEWEST) }
    val archivedEpisodeIds by viewModel.triage.archivedEpisodeIds.collectAsStateWithLifecycle()
    var isRemovingPodcast by remember(channelUrl) { mutableStateOf(false) }
    var showProfileDialog by remember(channelUrl) { mutableStateOf(false) }
    var showCategoryDialog by remember(channelUrl) { mutableStateOf(false) }
    val allProfiles by com.example.data.repository.PodcastPlaybackProfileRepository.getInstance(context)
        .observeAllProfiles().collectAsStateWithLifecycle(initialValue = emptyList())
    val resolvedProfileFeedUrl = channel?.feedUrl?.ifBlank { channelUrl } ?: channelUrl
    val normalizedProfileKey = remember(resolvedProfileFeedUrl) {
        UrlSanitizer.normalizeFeedUrlKey(resolvedProfileFeedUrl).ifBlank { resolvedProfileFeedUrl }
    }
    val channelProfile = remember(allProfiles, normalizedProfileKey, resolvedProfileFeedUrl) {
        allProfiles.firstOrNull { it.feedUrl == normalizedProfileKey || it.feedUrl == resolvedProfileFeedUrl }
    }

    LaunchedEffect(channelUrl) {
        viewModel.selectRssFeed(channelUrl)
    }

    val subscribedMatch = remember(savedFeedsState, channel?.feedUrl, channel?.channelId, channelUrl) {
        val targetFeed = channel?.feedUrl?.ifBlank { channelUrl } ?: channelUrl
        val normalizedTarget = UrlSanitizer.normalizeFeedUrlKey(targetFeed)
        val normalizedArg = UrlSanitizer.normalizeFeedUrlKey(channelUrl)
        val targetAppleId = com.example.data.api.AppleIdAndUrlHelper.extractAppleCollectionId(targetFeed)
            ?: com.example.data.api.AppleIdAndUrlHelper.extractAppleCollectionId(channel?.channelId)
            ?: com.example.data.api.AppleIdAndUrlHelper.extractAppleCollectionId(channelUrl)
        savedFeedsState.firstOrNull { feed ->
            val normFeed = UrlSanitizer.normalizeFeedUrlKey(feed.feedUrl)
            val feedAppleId = com.example.data.api.AppleIdAndUrlHelper.extractAppleCollectionId(feed.feedUrl)
            feed.feedUrl == targetFeed ||
                feed.feedUrl == channelUrl ||
                (normalizedTarget.isNotBlank() && normFeed == normalizedTarget) ||
                (normalizedArg.isNotBlank() && normFeed == normalizedArg) ||
                (targetAppleId != null && feedAppleId == targetAppleId)
        }
    }
    val isSubscribed = subscribedMatch != null || channel?.isSubscribed == true
    val isInLibrary = isSubscribed || downloadedEpisodes.any {
        UrlSanitizer.normalizeFeedUrlKey(it.feedUrl) == normalizedProfileKey
    }
    val activeCategoryOverride = remember(categoryOverrides, channel?.feedUrl, channel?.channelId, channelUrl) {
        com.example.data.ChannelCategoryOverrideHelper.findOverride(
            overrides = categoryOverrides,
            feedUrl = channel?.feedUrl?.ifBlank { channelUrl } ?: channelUrl,
            channelId = channel?.channelId
        )
    }
    val originalChannelCategory = remember(activeCategoryOverride, channel?.category, subscribedMatch?.category) {
        activeCategoryOverride?.originalCategory?.takeIf { it.isNotBlank() }
            ?: subscribedMatch?.category?.trim().orEmpty().ifBlank { channel?.category?.trim().orEmpty() }
    }

    val downloadedIds = remember(downloadedEpisodes) {
        downloadedEpisodes.map { it.id }.toSet()
    }

    val uniqueEpisodes = remember(rssEpisodes) {
        rssEpisodes.distinctBy { it.id }
    }

    val filteredEpisodes = remember(
        uniqueEpisodes,
        completedEpisodeIds,
        archivedEpisodeIds,
        searchQuery,
        selectedFilter,
        sortOrder
    ) {
        val query = searchQuery.trim()
        val matched = uniqueEpisodes.filter { episode ->
            val isArchived = episode.id in archivedEpisodeIds
            val matchesQuery = query.isEmpty() ||
                episode.title.contains(query, ignoreCase = true) ||
                episode.description.contains(query, ignoreCase = true)

            if (!matchesQuery) return@filter false

            val state = resolvePlaybackState(episode, completedEpisodeIds)
            when (selectedFilter) {
                EpisodeStatusFilter.ALL -> !isArchived
                EpisodeStatusFilter.UNPLAYED -> !isArchived && state is PlaybackState.Unplayed
                EpisodeStatusFilter.IN_PROGRESS -> !isArchived && state is PlaybackState.InProgress
                EpisodeStatusFilter.COMPLETED -> !isArchived && state is PlaybackState.Completed
                EpisodeStatusFilter.ARCHIVED -> isArchived
            }
        }
        when (sortOrder) {
            EpisodeSortOrder.NEWEST -> matched.sortedByDescending { it.pubDateMs }
            EpisodeSortOrder.OLDEST -> matched.sortedBy { it.pubDateMs }
        }
    }

    val shareChannelAction: () -> Unit = {
        try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "Confira o podcast ${channel?.title ?: ""}!")
            }
            context.startActivity(Intent.createChooser(shareIntent, "Partilhar"))
        } catch (e: Exception) {
            Toast.makeText(context, "Não foi possível abrir o partilhador", Toast.LENGTH_SHORT).show()
        }
    }

    val toggleFollowAction: () -> Unit = {
        channel?.let { ch ->
            com.example.data.api.NavigationStagingCache.stageChannel(ch)
            val resolvedFeedUrl = ch.feedUrl.ifBlank { channelUrl }
            val rssChannel = RssChannel(
                title = ch.title,
                description = ch.description,
                feedUrl = resolvedFeedUrl,
                imageUrl = ch.displayImageUrl,
                category = ch.category
            )
            if (isSubscribed) {
                viewModel.removeSavedRssChannel(resolvedFeedUrl, {}, {})
            } else {
                viewModel.saveRssChannel(rssChannel, {}, {})
            }
        }
    }

    Scaffold(
        containerColor = CleanBackground,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(CleanBackground)
        ) {
            when {
                isLoadingRss -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(strokeWidth = 2.5.dp, color = CleanPrimary)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "A carregar podcast...",
                                style = MaterialTheme.typography.bodySmall,
                                color = CleanTextSecondary
                            )
                        }
                    }
                }

                rssError != null -> {
                    val feedUrlToRemove = subscribedMatch?.feedUrl
                        ?: channel?.feedUrl?.takeIf { it.isNotBlank() }
                        ?: channelUrl
                    ChannelDetailsErrorState(
                        errorMessage = rssError ?: "Erro ao carregar o podcast.",
                        isSubscribed = isSubscribed,
                        isRemovingPodcast = isRemovingPodcast,
                        onBack = onBack,
                        onRetry = {
                            viewModel.fetchEpisodesFromRss(
                                channel?.feedUrl?.takeIf { it.isNotBlank() } ?: channelUrl
                            )
                        },
                        onRemovePodcast = {
                            if (!isRemovingPodcast) {
                                isRemovingPodcast = true
                                viewModel.removeSavedRssChannel(
                                    feedUrl = feedUrlToRemove,
                                    onSuccess = {
                                        viewModel.clearRssError()
                                        Toast.makeText(context, "Podcast removido", Toast.LENGTH_SHORT).show()
                                        onBack()
                                    },
                                    onError = { errMsg ->
                                        isRemovingPodcast = false
                                        Toast.makeText(context, errMsg, Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }
                    )
                }

                else -> {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val isWideLayout = maxWidth >= 600.dp
                        val artworkSize = if (isWideLayout) 144.dp else 124.dp

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 760.dp)
                                .align(Alignment.TopCenter),
                            contentPadding = PaddingValues(
                                bottom = WindowInsets.navigationBars
                                    .asPaddingValues()
                                    .calculateBottomPadding() + 28.dp
                            )
                        ) {
                            item(key = "channel_hero_header") {
                                ChannelHeaderSection(
                                    channel = channel,
                                    episodeCount = uniqueEpisodes.size,
                                    artworkSize = artworkSize,
                                    userRating = userRating,
                                    canEditCategory = isInLibrary && channel != null,
                                    hasCategoryOverride = activeCategoryOverride != null,
                                    onCategoryLongPress = { showCategoryDialog = true },
                                    onCategoryTapHint = {
                                        Toast.makeText(
                                            context,
                                            "Segure para alterar a categoria",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onRate = { ratingValue ->
                                        userRating = ratingValue
                                        channel?.let { ch ->
                                            viewModel.ratePodcast(ch.getCanonicalId(), ratingValue)
                                            Toast.makeText(
                                                context,
                                                "Avaliação de $ratingValue estrelas guardada",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                )
                            }

                            item(key = "channel_compact_bar") {
                                CompactChannelControlBar(
                                    isSubscribed = isSubscribed,
                                    selectedTab = selectedTab,
                                    isSearchExpanded = isSearchExpanded,
                                    searchQuery = searchQuery,
                                    hasCustomProfile = channelProfile != null,
                                    onToggleFollow = toggleFollowAction,
                                    onOpenProfile = { showProfileDialog = true },
                                    onShare = shareChannelAction,
                                    onSelectTab = { selectedTab = it },
                                    onExpandSearch = {
                                        selectedTab = 0
                                        isSearchExpanded = true
                                    },
                                    onSearchQueryChange = { searchQuery = it },
                                    onCloseSearch = {
                                        searchQuery = ""
                                        isSearchExpanded = false
                                    }
                                )
                            }

                            if (selectedTab == 0) {
                                if (uniqueEpisodes.isNotEmpty()) {
                                    item(key = "episode_filter_sort_bar") {
                                        EpisodeFilterAndSortBar(
                                            selectedFilter = selectedFilter,
                                            archivedCount = archivedEpisodeIds.size,
                                            sortOrder = sortOrder,
                                            onSelectFilter = { selectedFilter = it },
                                            onToggleSort = {
                                                sortOrder = if (sortOrder == EpisodeSortOrder.NEWEST) {
                                                    EpisodeSortOrder.OLDEST
                                                } else {
                                                    EpisodeSortOrder.NEWEST
                                                }
                                            }
                                        )
                                    }
                                }

                                when {
                                    uniqueEpisodes.isEmpty() -> {
                                        item(key = "empty_rss_state") {
                                            EmptyChannelEpisodesState(
                                                title = "Sem episódios disponíveis",
                                                subtitle = "Este canal ainda não tem episódios publicados no feed.",
                                                actionLabel = "Atualizar",
                                                onAction = {
                                                    channel?.feedUrl?.let { viewModel.fetchEpisodesFromRss(it) }
                                                        ?: viewModel.fetchEpisodesFromRss(channelUrl)
                                                }
                                            )
                                        }
                                    }

                                    filteredEpisodes.isEmpty() -> {
                                        item(key = "empty_filtered_state") {
                                            EmptyChannelEpisodesState(
                                                title = "Nenhum episódio encontrado",
                                                subtitle = if (searchQuery.isNotBlank()) {
                                                    "Nenhum resultado para \"$searchQuery\"."
                                                } else {
                                                    "Não existem episódios no filtro selecionado."
                                                },
                                                actionLabel = "Limpar filtros",
                                                onAction = {
                                                    searchQuery = ""
                                                    isSearchExpanded = false
                                                    selectedFilter = EpisodeStatusFilter.ALL
                                                }
                                            )
                                        }
                                    }

                                    else -> {
                                        items(
                                            items = filteredEpisodes,
                                            key = { episode -> episode.id }
                                        ) { episode ->
                                            val playbackState = resolvePlaybackState(episode, completedEpisodeIds)
                                            val isEpDownloaded = episode.isDownloaded || episode.id in downloadedIds
                                            val isEpDownloading = episode.id in downloadingEpisodeIds
                                            val isQueued = episode.id in waitingListIds
                                            val isArchived = episode.id in archivedEpisodeIds

                                            EpisodeRowItem(
                                                episode = episode,
                                                channelImageUrl = channel?.displayImageUrl,
                                                playbackState = playbackState,
                                                isDownloaded = isEpDownloaded,
                                                isDownloading = isEpDownloading,
                                                isQueued = isQueued,
                                                isArchived = isArchived,
                                                onPlay = { onPlayEpisode(episode) },
                                                onPlayNext = { viewModel.playNextInQueue(episode) },
                                                onToggleQueue = {
                                                    if (isQueued) viewModel.removeFromWaitingList(episode)
                                                    else viewModel.addToWaitingList(episode)
                                                },
                                                onAddToQueue = { viewModel.addToWaitingList(episode) },
                                                onRemoveFromQueue = { viewModel.removeFromWaitingList(episode) },
                                                onMarkAsPlayed = {
                                                    if (playbackState is PlaybackState.Completed) {
                                                        Toast.makeText(
                                                            context,
                                                            "Episódio já marcado como ouvido",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    } else {
                                                        viewModel.markEpisodeAsCompleted(episode.id)
                                                        Toast.makeText(
                                                            context,
                                                            "Marcado como ouvido",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                },
                                                onToggleArchive = {
                                                    viewModel.triage.toggleArchive(episode)
                                                    if (isArchived && selectedFilter == EpisodeStatusFilter.ARCHIVED &&
                                                        (archivedEpisodeIds - episode.id).isEmpty()
                                                    ) {
                                                        selectedFilter = EpisodeStatusFilter.ALL
                                                    }
                                                    val msg = if (isArchived) "Removido do arquivo" else "Episódio arquivado"
                                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                },
                                                onInfo = { onEpisodeDetail(episode) },
                                                onDownload = { viewModel.toggleSaveOfflineWithEpisode(episode) },
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            } else {
                                item(key = "about_section") {
                                    channel?.let { ch ->
                                        ChannelAboutSection(
                                            description = ch.description,
                                            websiteUrl = ch.feedUrl,
                                            isExpanded = aboutExpanded,
                                            onToggleExpand = { aboutExpanded = !aboutExpanded }
                                        )
                                    } ?: EmptyChannelEpisodesState(
                                        title = "Informação indisponível",
                                        subtitle = "Os detalhes do canal ainda não foram carregados.",
                                        actionLabel = "Atualizar",
                                        onAction = { viewModel.fetchEpisodesFromRss(channelUrl) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ChannelFloatingTopBar(
                showMoreMenu = showMoreMenu,
                onBack = onBack,
                onOpenMore = { showMoreMenu = true },
                onDismissMore = { showMoreMenu = false },
                onRefresh = {
                    showMoreMenu = false
                    viewModel.fetchEpisodesFromRss(channel?.feedUrl ?: channelUrl)
                },
                onShare = {
                    showMoreMenu = false
                    shareChannelAction()
                }
            )
        }
    }

    ChannelDetailsDialogsHost(
        viewModel = viewModel,
        context = context,
        channel = channel,
        resolvedProfileFeedUrl = resolvedProfileFeedUrl,
        channelProfile = channelProfile,
        isInLibrary = isInLibrary,
        originalChannelCategory = originalChannelCategory,
        activeCategoryOverride = activeCategoryOverride,
        showProfileDialog = showProfileDialog,
        showCategoryDialog = showCategoryDialog,
        onDismissProfile = { showProfileDialog = false },
        onDismissCategory = { showCategoryDialog = false }
    )
}
