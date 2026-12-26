package com.example.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.example.core.player.InterruptedEpisodeState
import com.example.data.database.Bookmark
import com.example.data.database.EpisodeChapter
import com.example.data.database.PodcastEpisode
import com.example.ui.components.DynamicArtworkState
import com.example.ui.components.ReturnToCurrentEpisodeBanner
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanSurface
import com.example.ui.viewmodel.CastViewModel

@Composable
internal fun PlayerDynamicBackground(
    creatorAvatar: String,
    dynamicBgColor: Color,
    isLightTheme: Boolean
) {
    if (creatorAvatar.isNotBlank()) {
        AsyncImage(
            model = creatorAvatar,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .blur(48.dp)
                .graphicsLayer(alpha = if (isLightTheme) 0.14f else 0.35f),
            contentScale = ContentScale.Crop
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to dynamicBgColor.copy(alpha = 0.76f),
                        0.45f to dynamicBgColor.copy(alpha = 0.90f),
                        0.80f to CleanBackground.copy(alpha = 0.96f),
                        1.0f to CleanBackground
                    )
                )
            )
    )
}

@Composable
internal fun PlayerMainContentPane(
    displayEpisode: PodcastEpisode,
    chapters: List<EpisodeChapter>,
    episodeBookmarks: List<Bookmark>,
    previousEpisodes: List<PodcastEpisode>,
    waitingList: List<PodcastEpisode>,
    interruptedEpisode: InterruptedEpisodeState?,
    isInterruptedBannerExpanded: Boolean,
    isDockedSplitPane: Boolean,
    isLargeTablet11Plus: Boolean,
    isLightTheme: Boolean,
    isCurrentEpisodeActive: Boolean,
    isEpisodePlaying: Boolean,
    isEpisodeReplay: Boolean,
    isLoadingAudio: Boolean,
    playbackProgress: Float,
    displayProgress: Float,
    currentBookmarkPositionMs: Long,
    volumeBoostGains: Int,
    isTrimSilenceEnabled: Boolean,
    sleepTimerTimeLeft: Int?,
    isSummarizing: String?,
    generatedTranscripts: Map<String, String>,
    isTranscribing: String?,
    isLoadingChapters: String?,
    likedEpisodeIds: Set<String>,
    downloadedEpisodes: List<PodcastEpisode>,
    downloadingEpisodeIds: Set<String>,
    toolbarOrderIds: List<String> = PlayerToolAction.DEFAULT_IDS,
    primaryTouchTarget: Dp,
    secondaryTouchTarget: Dp,
    playRingSize: Dp,
    playInnerSize: Dp,
    dynamicArtwork: DynamicArtworkState,
    dynamicAccentColor: Color,
    onAccentColor: Color,
    playerTextPrimary: Color,
    playerTextSecondary: Color,
    playerControlSurface: Color,
    playerTrackInactive: Color,
    viewModel: CastViewModel,
    context: Context,
    onBack: () -> Unit,
    onEnterCarMode: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onShowCreatorProfile: () -> Unit,
    onOpenToolbarReorder: () -> Unit = {},
    onReorderToolbar: (List<String>) -> Unit = {},
    onToggleInterruptedBanner: () -> Unit,
    onReturnToInterrupted: () -> Unit,
    onDismissInterruptedBanner: () -> Unit,
    onToggleOrStartPlayback: () -> Unit,
    onPlayPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onOpenEffects: () -> Unit,
    onOpenSummary: () -> Unit,
    onOpenTranscript: () -> Unit,
    onOpenQa: () -> Unit = {},
    onOpenChapters: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenPlaylist: () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val paneMaxHeight = maxHeight
        val isCompactHeightPane = paneMaxHeight < 520.dp
        val maxArtworkSize = when {
            paneMaxHeight < 580.dp -> 200.dp
            paneMaxHeight < 700.dp -> 260.dp
            isLargeTablet11Plus -> 350.dp
            else -> 310.dp
        }
        val controlsHorizSpacing = if (isLargeTablet11Plus) 32.dp else 18.dp
        val isLiked = likedEpisodeIds.contains(displayEpisode.id)
        val isDownloaded = displayEpisode.isDownloaded || downloadedEpisodes.any { it.id == displayEpisode.id }
        val isDownloading = downloadingEpisodeIds.contains(displayEpisode.id)
        var isDisliked by remember(displayEpisode.id) { mutableStateOf(false) }

        val onDislikeEpisode: () -> Unit = {
            isDisliked = true
            viewModel.dislikeShow(
                showId = displayEpisode.creatorName.ifBlank { displayEpisode.feedUrl.ifBlank { displayEpisode.id } },
                category = displayEpisode.topic.ifBlank { "Geral" }
            )
            Toast.makeText(context, "Menos episódios como este", Toast.LENGTH_SHORT).show()
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            PlayerTopHeader(
                episode = displayEpisode,
                playbackProgress = playbackProgress,
                isDockedSplitPane = isDockedSplitPane,
                isEpisodePlaying = isEpisodePlaying,
                dynamicAccentColor = dynamicAccentColor,
                playerControlSurface = playerControlSurface,
                playerTextPrimary = playerTextPrimary,
                playerTextSecondary = playerTextSecondary,
                viewModel = viewModel,
                context = context,
                onBack = onBack,
                onEnterCarMode = onEnterCarMode,
                onNavigateToHistory = onNavigateToHistory,
                onShowCreatorProfile = onShowCreatorProfile,
                onOpenToolbarReorder = onOpenToolbarReorder,
                hasInterruptedEpisode = interruptedEpisode != null,
                isInterruptedBannerExpanded = isInterruptedBannerExpanded,
                onToggleInterruptedBanner = onToggleInterruptedBanner
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    if (isCompactHeightPane) {
                        PlayerCompactLandscapeContent(
                            episode = displayEpisode,
                            isEpisodePlaying = isEpisodePlaying,
                            isCurrentEpisodeActive = isCurrentEpisodeActive,
                            isLightTheme = isLightTheme,
                            isDisliked = isDisliked,
                            isLiked = isLiked,
                            isDownloaded = isDownloaded,
                            isDownloading = isDownloading,
                            bookmarksCount = episodeBookmarks.size,
                            waitingListSize = waitingList.size,
                            dynamicArtwork = dynamicArtwork,
                            dynamicAccentColor = dynamicAccentColor,
                            playerTextPrimary = playerTextPrimary,
                            playerTextSecondary = playerTextSecondary,
                            viewModel = viewModel,
                            context = context,
                            onDislike = onDislikeEpisode,
                            onOpenBookmarks = onOpenBookmarks,
                            onOpenQueue = onOpenQueue,
                            onShowCreatorProfile = onShowCreatorProfile
                        )
                        PlayerCompactLandscapeControls(
                            episode = displayEpisode,
                            displayProgress = displayProgress,
                            isCurrentEpisodeActive = isCurrentEpisodeActive,
                            isEpisodePlaying = isEpisodePlaying,
                            isEpisodeReplay = isEpisodeReplay,
                            isLoadingAudio = isLoadingAudio,
                            hasPreviousEpisode = previousEpisodes.isNotEmpty(),
                            hasNextInQueue = waitingList.isNotEmpty(),
                            dynamicAccentColor = dynamicAccentColor,
                            onAccentColor = onAccentColor,
                            playerTrackInactive = playerTrackInactive,
                            playerTextPrimary = playerTextPrimary,
                            playerTextSecondary = playerTextSecondary,
                            viewModel = viewModel,
                            onToggleOrStartPlayback = onToggleOrStartPlayback,
                            onPlayPrevious = onPlayPrevious,
                            onSkipNext = onSkipNext
                        )
                    } else {
                        PlayerPortraitArtworkCard(
                            episode = displayEpisode,
                            maxArtworkSize = maxArtworkSize,
                            isEpisodePlaying = isEpisodePlaying,
                            isLightTheme = isLightTheme,
                            dynamicArtwork = dynamicArtwork,
                            dynamicAccentColor = dynamicAccentColor,
                            onShowCreatorProfile = onShowCreatorProfile
                        )
                        PlayerPortraitLowerControls(
                            episode = displayEpisode,
                            chapters = chapters,
                            currentBookmarkPositionMs = currentBookmarkPositionMs,
                            displayProgress = displayProgress,
                            isCurrentEpisodeActive = isCurrentEpisodeActive,
                            isEpisodePlaying = isEpisodePlaying,
                            isEpisodeReplay = isEpisodeReplay,
                            isLoadingAudio = isLoadingAudio,
                            isLargeTablet11Plus = isLargeTablet11Plus,
                            hasPreviousEpisode = previousEpisodes.isNotEmpty(),
                            hasNextInQueue = waitingList.isNotEmpty(),
                            isDisliked = isDisliked,
                            isLiked = isLiked,
                            isDownloaded = isDownloaded,
                            isDownloading = isDownloading,
                            bookmarksCount = episodeBookmarks.size,
                            waitingListSize = waitingList.size,
                            primaryTouchTarget = primaryTouchTarget,
                            secondaryTouchTarget = secondaryTouchTarget,
                            playRingSize = playRingSize,
                            playInnerSize = playInnerSize,
                            controlsHorizSpacing = controlsHorizSpacing,
                            dynamicAccentColor = dynamicAccentColor,
                            onAccentColor = onAccentColor,
                            playerTextPrimary = playerTextPrimary,
                            playerTextSecondary = playerTextSecondary,
                            playerControlSurface = playerControlSurface,
                            playerTrackInactive = playerTrackInactive,
                            viewModel = viewModel,
                            context = context,
                            onOpenChaptersSheet = onOpenChapters,
                            onOpenBookmarks = onOpenBookmarks,
                            onOpenQueue = onOpenQueue,
                            onDislike = onDislikeEpisode,
                            onShowCreatorProfile = onShowCreatorProfile,
                            onToggleOrStartPlayback = onToggleOrStartPlayback,
                            onPlayPrevious = onPlayPrevious,
                            onSkipNext = onSkipNext,
                            onNavigateToHistory = onNavigateToHistory
                        )
                    }
                }

                InterruptedEpisodeOverlayBanner(
                    interruptedEpisode = interruptedEpisode,
                    visible = interruptedEpisode != null && isInterruptedBannerExpanded,
                    dynamicAccentColor = dynamicAccentColor,
                    onReturn = onReturnToInterrupted,
                    onDismiss = onDismissInterruptedBanner,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .zIndex(20f)
                        .padding(top = 6.dp)
                )
            }

            PlayerToolBar(
                episode = displayEpisode,
                isLightTheme = isLightTheme,
                isLargeTablet11Plus = isLargeTablet11Plus,
                isCompactHeightPane = isCompactHeightPane,
                volumeBoostGains = volumeBoostGains,
                isTrimSilenceEnabled = isTrimSilenceEnabled,
                sleepTimerTimeLeft = sleepTimerTimeLeft,
                isSummarizing = isSummarizing,
                generatedTranscripts = generatedTranscripts,
                isTranscribing = isTranscribing,
                chapters = chapters,
                isLoadingChapters = isLoadingChapters,
                toolbarOrderIds = toolbarOrderIds,
                dynamicAccentColor = dynamicAccentColor,
                playerTextSecondary = playerTextSecondary,
                context = context,
                onReorderToolbar = onReorderToolbar,
                onOpenEffects = onOpenEffects,
                onOpenSummary = onOpenSummary,
                onOpenTranscript = onOpenTranscript,
                onOpenQa = onOpenQa,
                onOpenChapters = onOpenChapters,
                onOpenPlaylist = onOpenPlaylist
            )
        }
    }
}

@Composable
internal fun InterruptedEpisodeOverlayBanner(
    interruptedEpisode: InterruptedEpisodeState?,
    visible: Boolean,
    dynamicAccentColor: Color,
    onReturn: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(240)) +
            scaleIn(
                initialScale = 0.2f,
                transformOrigin = TransformOrigin(0.86f, 0f),
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ) +
            expandVertically(expandFrom = Alignment.Top),
        exit = fadeOut(tween(220)) +
            scaleOut(
                targetScale = 0.15f,
                transformOrigin = TransformOrigin(0.86f, 0f),
                animationSpec = tween(240)
            ) +
            shrinkVertically(shrinkTowards = Alignment.Top),
        modifier = modifier
    ) {
        interruptedEpisode?.let { interrupted ->
            ReturnToCurrentEpisodeBanner(
                interrupted = interrupted,
                onReturn = onReturn,
                onDismiss = onDismiss,
                containerColor = CleanSurface.copy(alpha = 0.95f),
                borderColor = dynamicAccentColor.copy(alpha = 0.55f),
                shadowElevation = 10.dp
            )
        }
    }
}
