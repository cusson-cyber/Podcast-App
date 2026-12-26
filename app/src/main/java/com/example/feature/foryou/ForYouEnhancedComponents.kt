package com.example.feature.foryou

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.player.PlaybackManager
import com.example.data.database.PodcastEpisode
import com.example.ui.components.AudioWaveformBars
import com.example.ui.components.ForYouReasonBadge
import com.example.ui.components.TimeOverlayBadge
import com.example.ui.theme.*
import kotlinx.coroutines.delay

internal class DynamicExternalNoticeState(
    isVisibleState: MutableState<Boolean>,
    private val onManualReveal: () -> Unit
) {
    var isVisible by isVisibleState
        private set

    fun toggle() {
        if (isVisible) {
            isVisible = false
        } else {
            isVisible = true
            onManualReveal()
        }
    }

    fun dismiss() {
        isVisible = false
    }
}

@Composable
internal fun rememberDynamicExternalNoticeState(
    originState: ForYouFeedOriginState,
    hasPlayableCards: Boolean = false
): DynamicExternalNoticeState {
    val isVisibleState = remember { mutableStateOf(false) }
    var manualRevealToken by remember { mutableIntStateOf(0) }
    val latestHasPlayableCards by rememberUpdatedState(hasPlayableCards)

    LaunchedEffect(
        originState.activeCategory,
        originState.isSearchingExternal,
        originState.isUsingExternalCatalog,
        originState.externalError,
        originState.externalNoticeMessage
    ) {
        when {
            originState.isSearchingExternal -> {
                if (!latestHasPlayableCards) {
                    isVisibleState.value = true
                }
            }
            originState.isUsingExternalCatalog || !originState.externalError.isNullOrBlank() -> {
                isVisibleState.value = true
                delay(5_000L)
                isVisibleState.value = false
            }
            else -> {
                isVisibleState.value = false
            }
        }
    }

    LaunchedEffect(manualRevealToken) {
        if (manualRevealToken > 0 && !originState.isSearchingExternal) {
            delay(5_000L)
            isVisibleState.value = false
        }
    }

    return remember {
        DynamicExternalNoticeState(
            isVisibleState = isVisibleState,
            onManualReveal = { manualRevealToken++ }
        )
    }
}

@Composable
internal fun ForYouNotificationsButton(
    originState: ForYouFeedOriginState,
    isNoticeVisible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasActiveNotice = originState.isSearchingExternal ||
        originState.isUsingExternalCatalog ||
        !originState.externalError.isNullOrBlank()

    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(48.dp)
            .testTag("foryou_notifications_btn")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (hasActiveNotice || isNoticeVisible) {
                    Icons.Default.Notifications
                } else {
                    Icons.Outlined.Notifications
                },
                contentDescription = if (isNoticeVisible) {
                    "Ocultar notificações do feed"
                } else {
                    "Mostrar notificações do feed"
                },
                tint = when {
                    hasActiveNotice -> IndustrialAI
                    isNoticeVisible -> CleanPrimary
                    else -> CleanTextSecondary
                }
            )
            if (hasActiveNotice && !isNoticeVisible) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-1).dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(IndustrialAI)
                        .testTag("foryou_notifications_badge_dot")
                )
            }
        }
    }
}

@Composable
internal fun ForYouDynamicNoticeOverlay(
    originState: ForYouFeedOriginState,
    visible: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut() + slideOutVertically { -it / 2 } + shrinkVertically()
    ) {
        ExternalRepositoryNoticeBanner(
            originState = originState,
            onRetry = onRetry,
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun ExternalRepositoryNoticeBanner(
    originState: ForYouFeedOriginState,
    onRetry: () -> Unit,
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val hasError = !originState.externalError.isNullOrBlank()
    val hasExternalContent = originState.isSearchingExternal || originState.isUsingExternalCatalog || hasError

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clickable(enabled = !originState.isSearchingExternal) { onDismiss() }
            .testTag("foryou_external_notice_banner"),
        shape = RoundedCornerShape(14.dp),
        color = CleanSurface.copy(alpha = 0.96f),
        shadowElevation = 6.dp,
        border = BorderStroke(
            width = 1.dp,
            color = if (hasExternalContent) IndustrialAI.copy(alpha = 0.5f) else CleanOutline.copy(alpha = 0.25f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when {
                originState.isSearchingExternal -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = IndustrialAI
                    )
                    Text(
                        text = "Sem resultados na Biblioteca/Descobrir. A procurar \"${originState.activeCategory}\" no repositório externo...",
                        color = CleanTextPrimary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.weight(1f)
                    )
                }

                hasError -> {
                    Icon(
                        imageVector = Icons.Default.Public,
                        contentDescription = "Erro no catálogo externo",
                        tint = IndustrialAI,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pesquisa fora do repositório LydraCast",
                            color = CleanTextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = originState.externalError.orEmpty(),
                            color = CleanTextSecondary,
                            fontSize = 10.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onRetry,
                        modifier = Modifier.size(48.dp).testTag("foryou_external_retry_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Atualizar catálogo externo",
                            tint = CleanPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                originState.isUsingExternalCatalog -> {
                    Icon(
                        imageVector = Icons.Default.Public,
                        contentDescription = "Catálogo externo",
                        tint = IndustrialAI,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = originState.externalNoticeMessage?.takeIf { it.isNotBlank() }
                                ?: "Conteúdo encontrado fora do repositório LydraCast",
                            color = CleanTextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Catálogo externo para \"${originState.activeCategory}\" (${originState.externalResultCount} episódios)",
                            color = CleanTextSecondary,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onRetry,
                        modifier = Modifier.size(48.dp).testTag("foryou_external_retry_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Atualizar catálogo externo",
                            tint = CleanPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                else -> {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = "Notificações do repositório",
                        tint = CleanPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Conteúdo do repositório LydraCast",
                            color = CleanTextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Sem notificações de pesquisa externa ativas.",
                            color = CleanTextSecondary,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ForYouOriginAndReasonBadges(recommendation: PodcastRecommendation) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (recommendation.isExternalSource || recommendation.sourceType == RecommendationSourceType.EXTERNAL_REPOSITORY) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = IndustrialAI.copy(alpha = 0.88f),
                modifier = Modifier.testTag("foryou_external_card_badge")
            ) {
                Text(
                    text = "Fora do LydraCast",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        } else {
            ForYouReasonBadge(recommendation.recommendationReason)
        }
    }
}

@Composable
internal fun BoxScope.ForYouLiveCardAudioOverlay(
    recommendation: PodcastRecommendation,
    isCardActive: Boolean,
    isPlaying: Boolean,
    accentColor: Color,
    context: Context
) {
    val cardPos = if (isCardActive) {
        PlaybackManager.currentPositionMs.collectAsStateWithLifecycle().value
    } else 0L
    val liveDur = if (isCardActive) {
        PlaybackManager.totalDurationMs.collectAsStateWithLifecycle().value
    } else 0L
    val cardProgress = if (isCardActive) {
        PlaybackManager.playbackProgress.collectAsStateWithLifecycle().value
    } else 0f
    val cardTotalDur = if (isCardActive && liveDur > 0L) liveDur else recommendation.fullDurationMs

    AudioWaveformBars(
        isPlaying = isPlaying && isCardActive,
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .align(Alignment.BottomCenter),
        barColor = accentColor
    )

    PodcastSlider(
        currentMs = cardPos,
        totalMs = cardTotalDur,
        progress = cardProgress,
        onValueChange = { progress ->
            if (isCardActive) {
                PlaybackManager.seekTo(context, progress)
            }
        },
        accentColor = accentColor,
        isFused = true,
        modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.BottomCenter)
            .padding(bottom = 2.dp)
    )
}

@Composable
internal fun ForYouLiveCardTimeBadge(
    recommendation: PodcastRecommendation,
    isCardActive: Boolean,
    modifier: Modifier = Modifier
) {
    val currentPos = if (isCardActive) {
        PlaybackManager.currentPositionMs.collectAsStateWithLifecycle().value
    } else 0L
    val liveDur = if (isCardActive) {
        PlaybackManager.totalDurationMs.collectAsStateWithLifecycle().value
    } else 0L
    val displayDuration = if (isCardActive && liveDur > 0L) liveDur else recommendation.fullDurationMs
    if (displayDuration > 0L) {
        TimeOverlayBadge(
            currentPos = currentPos,
            totalDuration = displayDuration,
            modifier = modifier
        )
    }
}

@Composable
internal fun ForYouLiveControlsSection(
    currentRec: PodcastRecommendation?,
    isPreviewActive: Boolean,
    isPlaying: Boolean,
    isEpisodeCompleted: Boolean,
    likedEpisodeIds: Set<String>,
    savedEpisodeIds: Set<String>,
    isSummarizing: String?,
    onToggleLike: (PodcastRecommendation) -> Unit,
    onToggleSave: (PodcastRecommendation) -> Unit,
    onDislike: (String, String) -> Unit,
    onShare: (PodcastRecommendation) -> Unit,
    onOpenFullPlayer: (PodcastEpisode) -> Unit,
    onShowSummary: (PodcastEpisode) -> Unit,
    onShowQueue: () -> Unit,
    onNavigateToYouTube: (PodcastRecommendation) -> Unit,
    context: Context,
    haptic: HapticFeedback,
    isLandscape: Boolean = false,
    isQueued: Boolean = false,
    onTogglePlayPause: (PodcastRecommendation) -> Unit,
    onAddToQueue: (PodcastRecommendation) -> Unit,
    mediaActions: ForYouMediaActionsUi = ForYouMediaActionsUi(),
    compact: Boolean = false
) {
    val currentPos = if (isPreviewActive) {
        PlaybackManager.currentPositionMs.collectAsStateWithLifecycle().value
    } else 0L
    val totalDur = if (isPreviewActive) {
        PlaybackManager.totalDurationMs.collectAsStateWithLifecycle().value
    } else 0L
    val playbackProgress = if (isPreviewActive) {
        PlaybackManager.playbackProgress.collectAsStateWithLifecycle().value
    } else 0f

    RecommendationControls(
        currentRec = currentRec,
        currentPos = currentPos,
        totalDur = totalDur,
        playbackProgress = playbackProgress,
        isPlaying = isPlaying && isPreviewActive,
        likedEpisodeIds = likedEpisodeIds,
        savedEpisodeIds = savedEpisodeIds,
        isSummarizing = isSummarizing,
        onToggleLike = onToggleLike,
        onToggleSave = onToggleSave,
        onDislike = onDislike,
        onShare = onShare,
        onOpenFullPlayer = onOpenFullPlayer,
        onShowSummary = onShowSummary,
        onShowQueue = onShowQueue,
        onNavigateToYouTube = onNavigateToYouTube,
        context = context,
        haptic = haptic,
        isLandscape = isLandscape,
        isQueued = isQueued,
        isCompleted = isPreviewActive && isEpisodeCompleted && !isPlaying,
        onTogglePlayPause = onTogglePlayPause,
        onAddToQueue = onAddToQueue,
        mediaActions = mediaActions,
        compact = compact
    )
}
