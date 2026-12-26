package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.example.core.player.InterruptedEpisodeState
import com.example.core.player.PlaybackHandoffCandidate
import com.example.data.UserPreferencesRepository
import com.example.data.database.PodcastEpisode
import com.example.feature.foryou.PodcastRecommendation
import com.example.ui.components.AdaptiveBottomNavigationBar
import com.example.ui.components.AdaptiveLayoutMetrics
import com.example.ui.components.CrossDeviceHandoffBanner
import com.example.ui.components.UpNextQueueModalSheet
import com.example.ui.theme.CleanBackground
import com.example.ui.viewmodel.CastViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun MainPortraitScaffold(
    adaptiveMetrics: AdaptiveLayoutMetrics,
    showBottomBar: Boolean,
    activeTab: String,
    currentRoute: String,
    navController: NavHostController,
    scope: CoroutineScope,
    userPreferencesRepository: UserPreferencesRepository,
    onActiveTabChange: (String) -> Unit,
    navHostSlot: @Composable (Dp, Boolean) -> Unit,
    activeEpisode: PodcastEpisode?,
    isMiniPlayerHiddenForFeed: Boolean,
    isPlaying: Boolean,
    isForYouPreview: Boolean,
    playbackProgress: Float,
    isLoadingAudio: Boolean,
    isEpisodeCompleted: Boolean,
    waitingListCount: Int,
    onOpenQueueSheet: () -> Unit,
    crossDeviceHandoff: PlaybackHandoffCandidate?,
    isCarModeActive: Boolean,
    viewModel: CastViewModel
) {
    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val currentEp = activeEpisode
                    if (currentEp != null && !isMiniPlayerHiddenForFeed) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            MiniPlayer(
                                activeEpisode = currentEp,
                                isPlaying = isPlaying && !isForYouPreview,
                                playbackProgress = if (isForYouPreview) 0f else playbackProgress,
                                isLoadingAudio = isLoadingAudio && !isForYouPreview,
                                onTogglePlayPause = { viewModel.togglePlayPause() },
                                onSkipBackward = { viewModel.skipBackward10s() },
                                onSkipForward = { viewModel.skipForward10s() },
                                onOpenFullPlayer = {
                                    if (currentEp.id.isNotBlank()) {
                                        navController.navigate("player/${encodeNavArg(currentEp.id)}")
                                    }
                                },
                                onClose = { /* Keep player running */ },
                                isMinimized = false,
                                queueCount = waitingListCount,
                                onOpenQueue = onOpenQueueSheet,
                                isCompleted = isEpisodeCompleted && !isPlaying && !isForYouPreview,
                                modifier = if (adaptiveMetrics.isLargePortraitBar) {
                                    Modifier.widthIn(max = adaptiveMetrics.miniPlayerMaxWidth)
                                } else {
                                    Modifier
                                }
                            )
                        }
                    }
                    AdaptiveBottomNavigationBar(
                        activeTab = activeTab,
                        adaptiveMetrics = adaptiveMetrics,
                        onSelectTab = { tabId ->
                            if (currentRoute != "home") {
                                navController.popBackStack("home", inclusive = false)
                            }
                            onActiveTabChange(tabId)
                            scope.launch { userPreferencesRepository.saveLastActiveTab(tabId) }
                        }
                    )
                }
            }
        },
        containerColor = CleanBackground
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            navHostSlot(
                if (showBottomBar) innerPadding.calculateBottomPadding() else 0.dp,
                false
            )

            CrossDeviceHandoffBanner(
                candidate = crossDeviceHandoff,
                visible = !isCarModeActive && !currentRoute.startsWith("player"),
                onResume = { candidate ->
                    viewModel.resumeCrossDeviceHandoff(candidate) { resumedEp ->
                        if (resumedEp.id.isNotBlank()) {
                            val targetRoute = "player/${encodeNavArg(resumedEp.id)}"
                            if (navController.currentBackStackEntry?.destination?.route != targetRoute) {
                                navController.navigate(targetRoute) {
                                    launchSingleTop = true
                                }
                            }
                        }
                    }
                },
                onDismiss = { candidate ->
                    viewModel.dismissCrossDeviceHandoff(candidate)
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
internal fun BoxScope.MainAppGlobalOverlays(
    viewModel: CastViewModel,
    isCarModeActive: Boolean,
    onExitCarMode: () -> Unit,
    activeEpisode: PodcastEpisode?,
    feedRecommendations: List<PodcastRecommendation>,
    allEpisodesState: List<PodcastEpisode>,
    showMiniPlayerQueueSheet: Boolean,
    onDismissQueueSheet: () -> Unit,
    waitingList: List<PodcastEpisode>,
    previousEpisodes: List<PodcastEpisode>,
    interruptedEpisode: InterruptedEpisodeState?,
    snackbarHostState: SnackbarHostState,
    showBottomBar: Boolean,
    bottomBarHeight: Dp = 64.dp,
    hasMiniPlayer: Boolean = false
) {
    val carModeEpisode = activeEpisode
        ?: feedRecommendations.firstOrNull()?.toPodcastEpisodeFallback(formatDuration = false)
        ?: allEpisodesState.firstOrNull()

    AnimatedVisibility(
        visible = isCarModeActive && carModeEpisode != null,
        enter = fadeIn(tween(220)) + slideInVertically(initialOffsetY = { it / 6 }),
        exit = fadeOut(tween(180))
    ) {
        carModeEpisode?.let { ep ->
            CarModeScreen(
                episode = ep,
                viewModel = viewModel,
                onExit = onExitCarMode
            )
        }
    }

    var showSmartQueueBuilder by remember { mutableStateOf(false) }

    if (showMiniPlayerQueueSheet) {
        UpNextQueueModalSheet(
            currentEpisode = activeEpisode,
            waitingList = waitingList,
            previousEpisodes = previousEpisodes,
            interruptedEpisode = interruptedEpisode,
            onPlayFromQueue = { ep -> viewModel.playFromQueue(ep) },
            onMoveItem = { from, to -> viewModel.moveWaitingListItem(from, to) },
            onRemoveFromQueue = { ep -> viewModel.removeFromWaitingList(ep) },
            onShuffleQueue = { viewModel.shuffleWaitingList() },
            onClearQueue = { viewModel.clearWaitingList() },
            onPlayPrevious = { ep -> viewModel.playPreviousEpisode(ep) },
            onReturnToInterrupted = { viewModel.returnToInterruptedEpisode() },
            onPlayNext = { ep -> viewModel.playNextInQueue(ep) },
            onAddToQueue = { ep -> viewModel.addToWaitingList(ep) },
            onDismiss = onDismissQueueSheet,
            onMovePreviousItem = { from, to -> viewModel.movePreviousEpisodeItem(from, to) },
            onRemovePrevious = { ep -> viewModel.removeFromPreviousEpisodes(ep) },
            onOpenSmartQueueBuilder = { showSmartQueueBuilder = true }
        )
    }

    com.example.ui.components.SmartQueueBuilderHost(
        viewModel = viewModel,
        visible = showSmartQueueBuilder,
        onDismiss = { showSmartQueueBuilder = false }
    )

    val snackbarBottomPadding = when {
        !showBottomBar -> 16.dp
        hasMiniPlayer -> bottomBarHeight + 86.dp
        else -> bottomBarHeight + 12.dp
    }

    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = snackbarBottomPadding, start = 16.dp, end = 16.dp)
    )
}
