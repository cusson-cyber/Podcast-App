package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.example.core.player.PlaybackManager
import com.example.data.api.NavigationStagingCache
import com.example.data.database.GlobalRadios
import com.example.data.database.PodcastEpisode
import com.example.data.database.RadioStation
import com.example.feature.discover.DiscoverScreen
import com.example.feature.discover.DiscoverViewModel
import com.example.feature.foryou.ForYouScreen
import com.example.feature.foryou.PodcastRecommendation
import com.example.ui.theme.CleanPrimary
import com.example.ui.viewmodel.CastViewModel
import com.example.ui.viewmodel.MagicMixAssistantUiState
import com.example.ui.viewmodel.ProfileState
import com.example.ui.viewmodel.ProfileViewModel

internal fun PodcastRecommendation.toPodcastEpisodeFallback(formatDuration: Boolean = true): PodcastEpisode {
    val formattedDuration = if (formatDuration && fullDurationMs > 0L) {
        val mins = fullDurationMs / 60000L
        val secs = (fullDurationMs % 60000L) / 1000L
        "%02d:%02d".format(mins, secs)
    } else {
        "15:00"
    }
    return PodcastEpisode(
        id = id,
        title = title,
        description = description,
        creatorName = author,
        creatorAvatar = imageUrl,
        topic = category,
        audioUrl = audio,
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = formattedDuration,
        fullDurationMs = fullDurationMs.takeIf { it > 0L } ?: 900000L,
        cutDuration = "15:00",
        youtubeUrl = youtubeUrl,
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = summaryText,
        feedUrl = feedUrl,
        transcriptUrl = transcriptUrl,
        chaptersUrl = chaptersUrl,
        chaptersJson = chaptersJson
    )
}

@Composable
private fun ResolveOrRenderEpisodeRoute(
    episodeId: String,
    immediateEpisode: PodcastEpisode?,
    viewModel: CastViewModel,
    notFoundMessage: String,
    onBack: () -> Unit,
    content: @Composable (PodcastEpisode) -> Unit
) {
    val context = LocalContext.current
    var resolvedEpisode by remember(episodeId) { mutableStateOf(immediateEpisode) }
    var isResolving by remember(episodeId) { mutableStateOf(immediateEpisode == null) }

    LaunchedEffect(episodeId, immediateEpisode) {
        if (immediateEpisode != null) {
            resolvedEpisode = immediateEpisode
            isResolving = false
            return@LaunchedEffect
        }
        if (episodeId.isBlank()) {
            isResolving = false
            onBack()
            return@LaunchedEffect
        }
        isResolving = true
        val fetched = viewModel.resolveEpisodeById(episodeId)
        if (fetched != null) {
            NavigationStagingCache.stageEpisode(fetched)
            resolvedEpisode = fetched
            isResolving = false
        } else {
            isResolving = false
            Toast.makeText(context, notFoundMessage, Toast.LENGTH_SHORT).show()
            onBack()
        }
    }

    val current = resolvedEpisode
    when {
        current != null -> content(current)
        isResolving -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = CleanPrimary)
            }
        }
    }
}

@Composable
internal fun MainAppNavHost(
    navController: NavHostController,
    bottomPaddingDp: Dp,
    inSplitMode: Boolean,
    activeTab: String,
    onActiveTabChange: (String) -> Unit,
    onOpenFullPlayerFromForYou: (PodcastEpisode) -> Unit,
    onMinimizeFullPlayer: () -> Unit,
    viewModel: CastViewModel,
    profileViewModel: ProfileViewModel,
    discoverViewModel: DiscoverViewModel,
    profileState: ProfileState?,
    allEpisodesState: List<PodcastEpisode>,
    rssEpisodesState: List<PodcastEpisode>,
    historyEpisodesState: List<PodcastEpisode>,
    activeEpisode: PodcastEpisode?,
    waitingListIds: Set<String>,
    onEnterCarMode: () -> Unit
) {
    val downloadedEpisodesState by viewModel.downloadedEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val continueListeningState by viewModel.continueListening.collectAsStateWithLifecycle(initialValue = emptyList())
    val recentSubscribedState by viewModel.recentSubscribed.collectAsStateWithLifecycle(initialValue = emptyList())
    val heardYesterdayState by viewModel.heardYesterday.collectAsStateWithLifecycle(initialValue = emptyList())
    val magicMixesState by viewModel.magicMixes.collectAsStateWithLifecycle(initialValue = emptyList())
    val lastCreatedMagicMix by viewModel.lastCreatedMagicMix.collectAsStateWithLifecycle()
    val aiAssistantState by viewModel.aiAssistantState.collectAsStateWithLifecycle()

    fun findImmediateEpisode(id: String): PodcastEpisode? {
        if (id.isBlank()) return null
        return NavigationStagingCache.getEpisode(id)
            ?: allEpisodesState.find { it.id == id }
            ?: rssEpisodesState.find { it.id == id }
            ?: viewModel.recommendationsForYou.value.find { it.id == id }
            ?: continueListeningState.find { it.id == id }
            ?: recentSubscribedState.find { it.id == id }
            ?: heardYesterdayState.find { it.id == id }
            ?: downloadedEpisodesState.find { it.id == id }
            ?: magicMixesState.asSequence().flatMap { it.episodes.asSequence() }.firstOrNull { it.id == id }
            ?: lastCreatedMagicMix?.episodes?.find { it.id == id }
            ?: (aiAssistantState as? MagicMixAssistantUiState.Success)
                ?.suggestedEpisodes?.find { it.id == id }
            ?: activeEpisode?.takeIf { it.id == id }
            ?: PlaybackManager.mainActiveEpisode.value?.takeIf { it.id == id }
            ?: historyEpisodesState.find { it.id == id }
            ?: (viewModel.feedState.value.find { it.id == id }
                ?: viewModel.recommendations.value.find { it.id == id })?.toPodcastEpisodeFallback()
    }

    val navigateToEpisodeDetail: (PodcastEpisode) -> Unit = { episode ->
        if (episode.id.isNotBlank()) {
            NavigationStagingCache.stageEpisode(episode)
            navController.navigate("episode_detail/${encodeNavArg(episode.id)}")
        }
    }

    NavHost(
        navController = navController,
        startDestination = "home",
        enterTransition = { slideInVertically(initialOffsetY = { it }, animationSpec = tween(350)) + fadeIn() },
        exitTransition = { slideOutVertically(targetOffsetY = { it }, animationSpec = tween(300)) + fadeOut() },
        popEnterTransition = { slideInVertically(initialOffsetY = { it }, animationSpec = tween(350)) + fadeIn() },
        popExitTransition = { slideOutVertically(targetOffsetY = { it }, animationSpec = tween(300)) + fadeOut() },
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = bottomPaddingDp)
    ) {
        composable("home") {
            Box(modifier = Modifier.fillMaxSize()) {
                when (activeTab) {
                    "podcasts" -> PodcastsTabScreen(
                        viewModel = viewModel,
                        onNavigateToDiscover = { onActiveTabChange("discover") },
                        onNavigateToChannelDetails = { url ->
                            if (url.isNotBlank()) navController.navigate("channel_details/${encodeNavArg(url)}")
                        },
                        onNavigateToSettings = { navController.navigate("settings") },
                        onNavigateToFolderDetails = { folderId ->
                            if (folderId.isNotBlank()) navController.navigate("smart_folder_detail/${encodeNavArg(folderId)}")
                        },
                        onNavigateToFolders = { navController.navigate("smart_folders") },
                        onNavigateToPlaylists = { navController.navigate("playlists") },
                        onNavigateToRadios = { navController.navigate("radios") },
                        onNavigateToLiveRoom = { navController.navigate("live_room") },
                        onEpisodeDetail = navigateToEpisodeDetail
                    )
                    "discover" -> DiscoverScreen(
                        viewModel = discoverViewModel,
                        onNavigateToPodcast = { url ->
                            if (url.isNotBlank()) navController.navigate("channel_details/${encodeNavArg(url)}")
                        }
                    )
                    "filters" -> FiltersScreen(
                        viewModel = viewModel,
                        onPlayEpisode = { episode -> viewModel.playEpisode(episode) },
                        onNavigateToChannelDetails = { url ->
                            if (url.isNotBlank()) navController.navigate("channel_details/${encodeNavArg(url)}")
                        },
                        onNavigateToPlaylists = { navController.navigate("playlists") },
                        onNavigateToRadios = { navController.navigate("radios") },
                        onNavigateToLiveRoom = { navController.navigate("live_room") },
                        onNavigateToInbox = { navController.navigate("inbox") },
                        onEpisodeDetail = navigateToEpisodeDetail
                    )
                    "feed" -> ForYouScreen(
                        viewModel = viewModel,
                        activeTab = activeTab,
                        onOpenFullPlayer = onOpenFullPlayerFromForYou,
                        onNavigateToPodcast = { url ->
                            if (url.isNotBlank()) navController.navigate("channel_details/${encodeNavArg(url)}")
                        },
                        inSplitMode = inSplitMode
                    )
                    "profile" -> ProfileScreen(
                        viewModel = profileViewModel,
                        state = profileState,
                        onNavigateToHistory = { navController.navigate("history") },
                        onNavigateToLiveRoom = { navController.navigate("live_room") },
                        onNavigateToSettings = { navController.navigate("settings") },
                        onThemeSelect = { theme -> viewModel.selectTheme(theme) }
                    )
                }
            }
        }

        composable("smart_folders") {
            SmartFoldersScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToFolderDetails = { folderId ->
                    if (folderId.isNotBlank()) navController.navigate("smart_folder_detail/${encodeNavArg(folderId)}")
                }
            )
        }

        composable("playlists") {
            PlaylistsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onEpisodeDetail = navigateToEpisodeDetail
            )
        }

        composable("inbox") {
            InboxScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onPlayEpisode = { episode -> viewModel.playEpisode(episode) },
                onEpisodeDetail = navigateToEpisodeDetail
            )
        }

        composable("channel_details/{url}") { backStackEntry ->
            val url = decodeNavArg(backStackEntry.arguments?.getString("url"))
            if (url.isBlank()) {
                LaunchedEffect(Unit) { navController.popBackStack() }
            } else {
                ChannelDetailsScreen(
                    channelUrl = url,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onPlayEpisode = { viewModel.playEpisode(it) },
                    onEpisodeDetail = navigateToEpisodeDetail
                )
            }
        }

        composable("episode_detail/{episodeId}") { backStackEntry ->
            val id = decodeNavArg(backStackEntry.arguments?.getString("episodeId"))
            ResolveOrRenderEpisodeRoute(
                episodeId = id,
                immediateEpisode = findImmediateEpisode(id),
                viewModel = viewModel,
                notFoundMessage = "Não foi possível abrir os detalhes deste episódio.",
                onBack = { navController.popBackStack() }
            ) { episode ->
                EpisodeDetailScreen(
                    episode = episode,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onNavigateToChannelDetails = { url ->
                        if (url.isNotBlank()) navController.navigate("channel_details/${encodeNavArg(url)}")
                    },
                    onNavigateToEpisodeDetail = navigateToEpisodeDetail
                )
            }
        }

        composable("player/{episodeId}") { backStackEntry ->
            val id = decodeNavArg(backStackEntry.arguments?.getString("episodeId"))
            ResolveOrRenderEpisodeRoute(
                episodeId = id,
                immediateEpisode = findImmediateEpisode(id),
                viewModel = viewModel,
                notFoundMessage = "Não foi possível carregar este episódio no leitor.",
                onBack = { navController.popBackStack() }
            ) { currentEpisode ->
                PlayerScreen(
                    episode = currentEpisode,
                    viewModel = viewModel,
                    onBack = onMinimizeFullPlayer,
                    onNavigateToEpisode = { epId ->
                        if (epId.isNotBlank()) navController.navigate("player/${encodeNavArg(epId)}")
                    },
                    onNavigateToChannelDetails = { url ->
                        if (url.isNotBlank()) navController.navigate("channel_details/${encodeNavArg(url)}")
                    },
                    onNavigateToHistory = { navController.navigate("history") },
                    onEnterCarMode = onEnterCarMode
                )
            }
        }

        composable("history") {
            HistoryScreen(
                episodes = historyEpisodesState.ifEmpty { profileState?.listenedHistory ?: emptyList() },
                waitingListIds = waitingListIds,
                onPlayEpisode = { episode ->
                    NavigationStagingCache.stageEpisode(episode)
                    viewModel.playEpisode(episode, forceFull = true)
                    val prevEntry = navController.previousBackStackEntry
                    val cameFromPlayer = prevEntry?.destination?.route?.startsWith("player") == true
                    if (!inSplitMode && cameFromPlayer && episode.id.isNotBlank()) {
                        val playerDestId = prevEntry?.destination?.id
                        navController.navigate("player/${encodeNavArg(episode.id)}") {
                            if (playerDestId != null) {
                                popUpTo(playerDestId) { inclusive = true }
                            } else {
                                popUpTo("history") { inclusive = true }
                            }
                        }
                    }
                },
                onPlayNext = { ep -> viewModel.playNextInQueue(ep) },
                onAddToQueue = { ep -> viewModel.addToWaitingList(ep) },
                onRemoveFromQueue = { ep -> viewModel.removeFromWaitingList(ep) },
                onBack = { navController.popBackStack() }
            )
        }

        composable("radios") {
            RadiosScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToRadioDetails = { radioId ->
                    if (radioId.isNotBlank()) navController.navigate("radio_details/${encodeNavArg(radioId)}")
                }
            )
        }

        composable("live_room") {
            LiveStreamScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToRoom = { roomId ->
                    if (roomId.isNotBlank()) navController.navigate("live_stream/${encodeNavArg(roomId)}")
                },
                onNavigateToRadioDetails = { radioId ->
                    if (radioId.isNotBlank()) navController.navigate("radio_details/${encodeNavArg(radioId)}")
                }
            )
        }

        composable("radio_details/{radioId}") { backStackEntry ->
            val radioId = decodeNavArg(backStackEntry.arguments?.getString("radioId"))
            val allRadios by viewModel.allRadios.collectAsStateWithLifecycle(initialValue = emptyList())
            val radio = GlobalRadios.find { it.id == radioId }
                ?: allRadios.find { it.id == radioId }?.let { entity ->
                    RadioStation(
                        id = entity.id,
                        name = entity.name,
                        region = entity.region,
                        streamUrl = entity.streamUrl,
                        imageUrl = entity.imageUrl,
                        description = entity.description,
                        category = entity.category,
                        websiteUrl = entity.websiteUrl,
                        isCustom = !entity.isCurated
                    )
                }
            if (radio != null) {
                RadioDetailsScreen(
                    radio = radio,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onJoinRoom = { navController.navigate("live_stream/${encodeNavArg(radio.id)}") }
                )
            } else {
                LaunchedEffect(radioId, allRadios.size) {
                    if (allRadios.isNotEmpty() || radioId.isBlank()) {
                        navController.popBackStack()
                    }
                }
            }
        }

        composable("live_stream/{roomId}") { backStackEntry ->
            val roomId = decodeNavArg(backStackEntry.arguments?.getString("roomId"))
            LiveRoomScreen(
                roomId = roomId,
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onMinimize = { navController.popBackStack() }
            )
        }

        composable("smart_folder_detail/{folderId}") { backStackEntry ->
            val folderId = decodeNavArg(backStackEntry.arguments?.getString("folderId"))
            SmartFolderDetailScreen(
                viewModel = viewModel,
                folderId = folderId,
                onBack = { navController.popBackStack() },
                onNavigateToChannelDetails = { url ->
                    if (url.isNotBlank()) navController.navigate("channel_details/${encodeNavArg(url)}")
                },
                onEpisodeDetail = navigateToEpisodeDetail
            )
        }

        composable("settings") {
            SettingsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
