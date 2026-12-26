package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.player.PlaybackManager
import com.example.data.database.Bookmark
import com.example.data.database.PodcastEpisode
import com.example.ui.components.rememberAnimatedDynamicArtworkColors
import com.example.ui.theme.AppTheme
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.resolvedTheme
import com.example.ui.viewmodel.CastViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun PlayerScreen(
    episode: PodcastEpisode,
    viewModel: CastViewModel,
    onBack: () -> Unit,
    onNavigateToEpisode: (String) -> Unit,
    onNavigateToChannelDetails: (String) -> Unit = {},
    onNavigateToHistory: () -> Unit = {},
    onEnterCarMode: () -> Unit = {},
    isDockedSplitPane: Boolean = false,
    isLargeTablet11Plus: Boolean = false
) {
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val isPlayingFullEpisode by viewModel.isPlayingFullEpisode.collectAsStateWithLifecycle()
    val isEpisodeCompleted by viewModel.isEpisodeCompleted.collectAsStateWithLifecycle()
    val playbackProgress by viewModel.playbackProgress.collectAsStateWithLifecycle()
    val currentActiveEpisode by viewModel.activeEpisode.collectAsStateWithLifecycle()
    val previousEpisodes by viewModel.previousEpisodes.collectAsStateWithLifecycle()
    val interruptedEpisode by viewModel.interruptedEpisode.collectAsStateWithLifecycle()
    var isInterruptedBannerExpanded by remember { mutableStateOf(false) }
    var interruptedBannerTriggerCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(interruptedEpisode?.episode?.id, interruptedEpisode?.positionMs) {
        if (interruptedEpisode != null) {
            isInterruptedBannerExpanded = true
            interruptedBannerTriggerCount++
        } else {
            isInterruptedBannerExpanded = false
        }
    }

    LaunchedEffect(
        interruptedEpisode?.episode?.id,
        isInterruptedBannerExpanded,
        interruptedBannerTriggerCount
    ) {
        if (interruptedEpisode != null && isInterruptedBannerExpanded) {
            delay(5_000L)
            isInterruptedBannerExpanded = false
        }
    }
    var followActiveTrack by remember(episode.id) {
        mutableStateOf(isDockedSplitPane || currentActiveEpisode?.id == episode.id)
    }
    LaunchedEffect(currentActiveEpisode?.id, episode.id) {
        if (currentActiveEpisode?.id == episode.id) {
            followActiveTrack = true
        }
    }
    val displayEpisode = (if (followActiveTrack) currentActiveEpisode else null) ?: episode
    val isCurrentEpisodeActive = currentActiveEpisode?.id == displayEpisode.id
    val isEpisodePlaying = isPlaying && isCurrentEpisodeActive && (isPlayingFullEpisode || isDockedSplitPane || isPlaying)
    val isEpisodeReplay = isCurrentEpisodeActive && isEpisodeCompleted && !isEpisodePlaying
    val displayProgress = if (isCurrentEpisodeActive) playbackProgress else 0f
    val toggleOrStartPlayback: () -> Unit = {
        if (isCurrentEpisodeActive) {
            viewModel.togglePlayPause()
        } else {
            followActiveTrack = true
            viewModel.playEpisode(displayEpisode, forceFull = true)
        }
    }
    val primaryTouchTarget = if (isLargeTablet11Plus) 54.dp else 48.dp
    val secondaryTouchTarget = if (isLargeTablet11Plus) 52.dp else 48.dp
    val playRingSize = if (isLargeTablet11Plus) 72.dp else 64.dp
    val playInnerSize = if (isLargeTablet11Plus) 54.dp else 46.dp
    val isSummarizing by viewModel.isSummarizing.collectAsStateWithLifecycle()
    val isLoadingAudio by viewModel.isLoadingAudio.collectAsStateWithLifecycle()
    val playbackSpeed by viewModel.playbackSpeed.collectAsStateWithLifecycle()
    val volumeBoostGains by viewModel.volumeBoostGains.collectAsStateWithLifecycle()
    val isTrimSilenceEnabled by viewModel.isTrimSilenceEnabled.collectAsStateWithLifecycle()
    val silenceSavedSeconds by viewModel.silenceSavedSeconds.collectAsStateWithLifecycle()
    val sleepTimerTimeLeft by viewModel.sleepTimerTimeLeft.collectAsStateWithLifecycle()

    val waitingList by viewModel.waitingList.collectAsStateWithLifecycle(initialValue = emptyList())
    val generatedTranscripts by viewModel.generatedTranscripts.collectAsStateWithLifecycle(initialValue = emptyMap())
    val transcriptInsights by viewModel.transcriptInsights.collectAsStateWithLifecycle(initialValue = emptyMap())
    val transcriptErrors by viewModel.transcriptErrors.collectAsStateWithLifecycle(initialValue = emptyMap())
    val isTranscribing by viewModel.isTranscribing.collectAsStateWithLifecycle()
    val isSummarizingTranscript by viewModel.isSummarizingTranscript.collectAsStateWithLifecycle()
    val likedEpisodeIds by viewModel.likedEpisodeIds.collectAsStateWithLifecycle()
    val downloadedEpisodes by viewModel.downloadedEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val downloadingEpisodeIds by viewModel.downloadingEpisodeIds.collectAsStateWithLifecycle()
    val toolbarOrderIds by viewModel.playerToolbarOrder.collectAsStateWithLifecycle()

    var showEffectsPopup by remember { mutableStateOf(false) }
    var showSummaryPopup by remember { mutableStateOf(false) }
    var showTranscriptPopup by remember { mutableStateOf(false) }
    var showAboutPopup by remember { mutableStateOf(false) }
    var showQueuePopup by remember { mutableStateOf(false) }
    var showAddToPlaylistSheet by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var showAddBookmarkDialog by remember { mutableStateOf(false) }
    var editingBookmark by remember { mutableStateOf<Bookmark?>(null) }
    var showChaptersSheet by remember { mutableStateOf(false) }
    var showQaSheet by remember { mutableStateOf(false) }
    var showToolbarReorderSheet by remember { mutableStateOf(false) }

    val episodeChaptersMap by viewModel.episodeChapters.collectAsStateWithLifecycle()
    val isLoadingChapters by viewModel.isLoadingChapters.collectAsStateWithLifecycle()
    val chapters = episodeChaptersMap[displayEpisode.id].orEmpty()

    val hasInternalModalOpen = showEffectsPopup ||
        showSummaryPopup ||
        showTranscriptPopup ||
        showAboutPopup ||
        showQueuePopup ||
        showAddToPlaylistSheet ||
        showBookmarksSheet ||
        showAddBookmarkDialog ||
        editingBookmark != null ||
        showChaptersSheet ||
        showQaSheet ||
        showToolbarReorderSheet

    val onShowCreatorProfile: () -> Unit = {
        val url = displayEpisode.feedUrl.ifBlank { displayEpisode.creatorName }
        if (url.isNotBlank()) {
            onNavigateToChannelDetails(url)
        }
    }
    LaunchedEffect(displayEpisode.id) {
        viewModel.loadChaptersForEpisode(displayEpisode)
        viewModel.loadCachedTranscriptAndQa(displayEpisode.id)
    }

    val allBookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val episodeBookmarks = remember(allBookmarks, displayEpisode.id) {
        allBookmarks.filter { it.episodeId == displayEpisode.id }.sortedBy { it.timestampMs }
    }
    val livePositionMs by PlaybackManager.currentPositionMs.collectAsStateWithLifecycle()
    val currentBookmarkPositionMs = if (isCurrentEpisodeActive) livePositionMs else displayEpisode.playbackPositionMs

    val sheetState = rememberModalBottomSheetState()
    var isTabsExpanded by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val dragOffsetY = remember { Animatable(0f) }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    BackHandler(enabled = !isDockedSplitPane && !hasInternalModalOpen) {
        if (isTabsExpanded) {
            isTabsExpanded = false
        } else {
            onBack()
        }
    }

    val isLightTheme = resolvedTheme == AppTheme.LIGHT
    val dynamicArtwork = rememberAnimatedDynamicArtworkColors(
        imageUrl = displayEpisode.creatorAvatar,
        defaultBg = CleanBackground,
        defaultAccent = CleanPrimary,
        isLightTheme = isLightTheme,
        debounceMs = 0L,
        animationDurationMs = 900
    )
    val dynamicBgColor = dynamicArtwork.backgroundColor
    val dynamicAccentColor = dynamicArtwork.accentColor
    val onAccentColor = if (dynamicAccentColor.luminance() > 0.52f) Color(0xFF101016) else Color.White
    val playerTextPrimary = CleanTextPrimary
    val playerTextSecondary = CleanTextSecondary
    val playerControlSurface = if (isLightTheme) CleanSurface.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.12f)
    val playerTrackInactive = if (isLightTheme) CleanOutline else Color.White.copy(alpha = 0.18f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanBackground)
            .offset { IntOffset(0, if (isDockedSplitPane) 0 else dragOffsetY.value.roundToInt()) }
            .then(
                if (!isDockedSplitPane) {
                    Modifier.pointerInput(Unit) {
                        detectDragGestures(
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val newValue = (dragOffsetY.value + dragAmount.y).coerceAtLeast(0f)
                                scope.launch { dragOffsetY.snapTo(newValue) }
                            },
                            onDragEnd = {
                                val thresholdPx = with(density) { 150.dp.toPx() }
                                if (dragOffsetY.value > thresholdPx) {
                                    onBack()
                                } else {
                                    scope.launch {
                                        dragOffsetY.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioLowBouncy,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        )
                                    }
                                }
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, dragAmount ->
                        if (dragAmount < -20f) {
                            showAboutPopup = true
                        }
                    }
                )
            }
    ) {
        PlayerDynamicBackground(
            creatorAvatar = displayEpisode.creatorAvatar,
            dynamicBgColor = dynamicBgColor,
            isLightTheme = isLightTheme
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = if (isDockedSplitPane) 20.dp else 16.dp, vertical = 8.dp)
        ) {
            if (!isDockedSplitPane) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(36.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(if (isLightTheme) CleanOutline else Color.White.copy(alpha = 0.38f))
                )
                Spacer(modifier = Modifier.height(12.dp))
            } else {
                Spacer(modifier = Modifier.height(4.dp))
            }

            if (isTabsExpanded) {
                PlayerCompactTabsHeader(
                    episode = displayEpisode,
                    isCurrentEpisodeActive = isCurrentEpisodeActive,
                    isEpisodePlaying = isEpisodePlaying,
                    isEpisodeReplay = isEpisodeReplay,
                    isLoadingAudio = isLoadingAudio,
                    playerControlSurface = playerControlSurface,
                    playerTextPrimary = playerTextPrimary,
                    playerTextSecondary = playerTextSecondary,
                    dynamicAccentColor = dynamicAccentColor,
                    onAccentColor = onAccentColor,
                    onBackToPlayer = { isTabsExpanded = false },
                    onTogglePlayback = toggleOrStartPlayback
                )
            } else {
                PlayerMainContentPane(
                    displayEpisode = displayEpisode,
                    chapters = chapters,
                    episodeBookmarks = episodeBookmarks,
                    previousEpisodes = previousEpisodes,
                    waitingList = waitingList,
                    interruptedEpisode = interruptedEpisode,
                    isInterruptedBannerExpanded = isInterruptedBannerExpanded,
                    isDockedSplitPane = isDockedSplitPane,
                    isLargeTablet11Plus = isLargeTablet11Plus,
                    isLightTheme = isLightTheme,
                    isCurrentEpisodeActive = isCurrentEpisodeActive,
                    isEpisodePlaying = isEpisodePlaying,
                    isEpisodeReplay = isEpisodeReplay,
                    isLoadingAudio = isLoadingAudio,
                    playbackProgress = playbackProgress,
                    displayProgress = displayProgress,
                    currentBookmarkPositionMs = currentBookmarkPositionMs,
                    volumeBoostGains = volumeBoostGains,
                    isTrimSilenceEnabled = isTrimSilenceEnabled,
                    sleepTimerTimeLeft = sleepTimerTimeLeft,
                    isSummarizing = isSummarizing,
                    generatedTranscripts = generatedTranscripts,
                    isTranscribing = isTranscribing,
                    isLoadingChapters = isLoadingChapters,
                    likedEpisodeIds = likedEpisodeIds,
                    downloadedEpisodes = downloadedEpisodes,
                    downloadingEpisodeIds = downloadingEpisodeIds,
                    toolbarOrderIds = toolbarOrderIds,
                    primaryTouchTarget = primaryTouchTarget,
                    secondaryTouchTarget = secondaryTouchTarget,
                    playRingSize = playRingSize,
                    playInnerSize = playInnerSize,
                    dynamicArtwork = dynamicArtwork,
                    dynamicAccentColor = dynamicAccentColor,
                    onAccentColor = onAccentColor,
                    playerTextPrimary = playerTextPrimary,
                    playerTextSecondary = playerTextSecondary,
                    playerControlSurface = playerControlSurface,
                    playerTrackInactive = playerTrackInactive,
                    viewModel = viewModel,
                    context = context,
                    onBack = onBack,
                    onEnterCarMode = onEnterCarMode,
                    onNavigateToHistory = onNavigateToHistory,
                    onShowCreatorProfile = onShowCreatorProfile,
                    onOpenToolbarReorder = { showToolbarReorderSheet = true },
                    onReorderToolbar = { newOrder -> viewModel.updatePlayerToolbarOrder(newOrder) },
                    onToggleInterruptedBanner = {
                        if (isInterruptedBannerExpanded) {
                            isInterruptedBannerExpanded = false
                        } else {
                            interruptedBannerTriggerCount++
                            isInterruptedBannerExpanded = true
                        }
                    },
                    onReturnToInterrupted = {
                        followActiveTrack = true
                        viewModel.returnToInterruptedEpisode()
                    },
                    onDismissInterruptedBanner = { isInterruptedBannerExpanded = false },
                    onToggleOrStartPlayback = toggleOrStartPlayback,
                    onPlayPrevious = {
                        followActiveTrack = true
                        viewModel.playPreviousEpisode()
                    },
                    onSkipNext = {
                        followActiveTrack = true
                        viewModel.skipToNextInQueue()
                    },
                    onOpenEffects = { showEffectsPopup = true },
                    onOpenSummary = { showSummaryPopup = true },
                    onOpenTranscript = { showTranscriptPopup = true },
                    onOpenQa = { showQaSheet = true },
                    onOpenChapters = {
                        viewModel.loadChaptersForEpisode(displayEpisode)
                        showChaptersSheet = true
                    },
                    onOpenBookmarks = { showBookmarksSheet = true },
                    onOpenQueue = {
                        followActiveTrack = true
                        showQueuePopup = true
                    },
                    onOpenPlaylist = { showAddToPlaylistSheet = true }
                )
            }
        }

        PlayerModalsHost(
            episode = displayEpisode,
            viewModel = viewModel,
            context = context,
            sheetState = sheetState,
            playbackSpeed = playbackSpeed,
            volumeBoostGains = volumeBoostGains,
            isTrimSilenceEnabled = isTrimSilenceEnabled,
            silenceSavedSeconds = silenceSavedSeconds,
            sleepTimerTimeLeft = sleepTimerTimeLeft,
            isSummarizing = isSummarizing,
            generatedTranscripts = generatedTranscripts,
            transcriptInsights = transcriptInsights,
            transcriptErrors = transcriptErrors,
            isTranscribing = isTranscribing,
            isSummarizingTranscript = isSummarizingTranscript,
            isCurrentEpisodeActive = isCurrentEpisodeActive,
            displayProgress = displayProgress,
            waitingList = waitingList,
            episodeBookmarks = episodeBookmarks,
            currentBookmarkPositionMs = currentBookmarkPositionMs,
            chapters = chapters,
            isLoadingChapters = isLoadingChapters,
            showEffectsPopup = showEffectsPopup,
            showSummaryPopup = showSummaryPopup,
            showTranscriptPopup = showTranscriptPopup,
            showAboutPopup = showAboutPopup,
            showQueuePopup = showQueuePopup,
            showAddToPlaylistSheet = showAddToPlaylistSheet,
            showBookmarksSheet = showBookmarksSheet,
            showAddBookmarkDialog = showAddBookmarkDialog,
            editingBookmark = editingBookmark,
            showChaptersSheet = showChaptersSheet,
            showQaSheet = showQaSheet,
            showToolbarReorderSheet = showToolbarReorderSheet,
            toolbarOrderIds = toolbarOrderIds,
            dynamicAccentColor = dynamicAccentColor,
            onDismissEffects = { showEffectsPopup = false },
            onDismissSummary = { showSummaryPopup = false },
            onDismissTranscript = { showTranscriptPopup = false },
            onDismissAbout = { showAboutPopup = false },
            onDismissQueue = { showQueuePopup = false },
            onDismissAddToPlaylist = { showAddToPlaylistSheet = false },
            onDismissBookmarks = { showBookmarksSheet = false },
            onOpenAddBookmark = { showAddBookmarkDialog = true },
            onDismissAddBookmark = { showAddBookmarkDialog = false },
            onEditBookmark = { editingBookmark = it },
            onDismissChapters = { showChaptersSheet = false },
            onDismissQa = { showQaSheet = false },
            onDismissToolbarReorder = { showToolbarReorderSheet = false },
            onNavigateToEpisode = onNavigateToEpisode
        )
    }
}
