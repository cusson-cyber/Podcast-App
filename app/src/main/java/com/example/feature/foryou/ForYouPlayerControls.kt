package com.example.feature.foryou

import android.content.Context
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.*

@Composable
fun RecommendationControls(
    currentRec: PodcastRecommendation?,
    currentPos: Long,
    totalDur: Long,
    playbackProgress: Float,
    isPlaying: Boolean,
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
    onNavigateToYouTube: (PodcastRecommendation) -> Unit = {},
    context: Context,
    haptic: HapticFeedback,
    isLandscape: Boolean = false,
    isQueued: Boolean = false,
    isCompleted: Boolean = false,
    onTogglePlayPause: (PodcastRecommendation) -> Unit = {},
    onAddToQueue: (PodcastRecommendation) -> Unit = {},
    mediaActions: ForYouMediaActionsUi = ForYouMediaActionsUi(),
    compact: Boolean = false
) {
    val isPreviewActive = currentRec != null && (isPlaying || isCompleted || totalDur > 0L)
    val playRingSize = if (compact) 56.dp else 68.dp
    Surface(
        modifier = Modifier.fillMaxWidth(if (isLandscape) 1f else 0.98f),
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        border = null,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = if (compact) 0.dp else 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (isPreviewActive) {
                        com.example.core.player.PlaybackManager.skipBackward(context)
                    }
                }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Replay10, "Recuar 10 segundos", tint = CleanTextPrimary, modifier = Modifier.size(if (compact) 28.dp else 32.dp))
                }

                CircularProgressButton(
                    isPlaying = isPlaying,
                    isCompleted = isCompleted,
                    progress = playbackProgress,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentRec?.let { onTogglePlayPause(it) }
                    },
                    modifier = Modifier.size(playRingSize)
                )

                IconButton(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (isPreviewActive) {
                        com.example.core.player.PlaybackManager.skipForward(context)
                    }
                }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Forward30, "Avançar 30 segundos", tint = CleanTextPrimary, modifier = Modifier.size(if (compact) 28.dp else 32.dp))
                }
            }

            Spacer(modifier = Modifier.height(if (compact) 2.dp else 6.dp))

            ForYouBottomActionsRow(
                currentRec = currentRec,
                savedEpisodeIds = savedEpisodeIds,
                isQueued = isQueued,
                mediaActions = mediaActions,
                haptic = haptic,
                onShowQueue = onShowQueue,
                onAddToQueue = onAddToQueue,
                onNavigateToYouTube = onNavigateToYouTube,
                onShowSummary = onShowSummary,
                onToggleSave = onToggleSave,
                onOpenFullPlayer = onOpenFullPlayer,
                onShare = onShare
            )
        }
    }
}

@Composable
fun AutoplayToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "thumbOffset"
    )

    val trackColor = CleanOutline.copy(alpha = 0.5f)
    val thumbColor = if (checked) IndustrialPlay else CleanTextSecondary

    Box(
        modifier = modifier
            .width(44.dp)
            .height(24.dp)
            .clip(RoundedCornerShape(50))
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) }
            .padding(2.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(20.dp)
                .clip(CircleShape)
                .background(thumbColor),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = checked,
                transitionSpec = {
                    fadeIn(animationSpec = tween(200)).togetherWith(fadeOut(tween(200)))
                },
                label = "iconTransition"
            ) { isChecked ->
                Icon(
                    imageVector = if (isChecked) Icons.Default.PlayArrow else Icons.Default.Pause,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PodcastSlider(
    currentMs: Long,
    totalMs: Long,
    progress: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = CleanPrimary,
    isFused: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsDraggedAsState()

    val formatTime: (Long) -> String = { ms ->
        val safeMs = ms.coerceAtLeast(0L)
        val seconds = (safeMs / 1000) % 60
        val minutes = (safeMs / 1000) / 60
        "%02d:%02d".format(minutes, seconds)
    }

    val safeProgress = if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f
    val thumbSize by animateDpAsState(
        targetValue = if (isPressed) 14.dp else if (isFused) 0.dp else 12.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "thumbSize"
    )

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!isFused) {
                Text(
                    text = formatTime(currentMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = CleanTextSecondary,
                    modifier = Modifier.padding(end = 6.dp)
                )
            }

            Slider(
                value = safeProgress,
                onValueChange = { if (it.isFinite()) onValueChange(it.coerceIn(0f, 1f)) },
                interactionSource = interactionSource,
                modifier = Modifier
                    .weight(1f)
                    .height(if (isFused) 6.dp else 20.dp),
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = if (isFused) Color.White.copy(alpha = 0.2f) else CleanOutline.copy(alpha = 0.2f)
                ),
                thumb = {
                    if (thumbSize > 0.dp) {
                        Surface(
                            modifier = Modifier
                                .size(thumbSize)
                                .clip(CircleShape),
                            color = accentColor,
                            shadowElevation = 2.dp
                        ) {}
                    }
                },
                track = { sliderState ->
                    SliderDefaults.Track(
                        sliderState = sliderState,
                        modifier = Modifier.height(4.dp),
                        drawStopIndicator = null,
                        thumbTrackGapSize = 0.dp
                    )
                }
            )

            if (!isFused) {
                Text(
                    text = formatTime(totalMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = CleanTextSecondary,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
        }
    }
}

@Composable
fun CircularProgressButton(
    isPlaying: Boolean,
    progress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCompleted: Boolean = false
) {
    val trackColor = CleanOutline.copy(alpha = 0.15f)
    val progressColor = IndustrialPlay
    val iconTint = Color.White

    val safeProgress = if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = safeProgress,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "progress"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = 4.dp.toPx())
            )
            drawArc(
                color = progressColor,
                startAngle = -90f,
                sweepAngle = animatedProgress * 360f,
                useCenter = false,
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize(0.75f)
                .clip(CircleShape)
                .background(IndustrialPlay)
                .border(2.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                .shadow(8.dp, CircleShape)
                .clickable(onClick = onClick)
                .testTag("circular_progress_play_pause_btn")
        ) {
            AnimatedContent(
                targetState = isPlaying to isCompleted,
                transitionSpec = {
                    (fadeIn(animationSpec = spring(stiffness = Spring.StiffnessLow))
                        .togetherWith(fadeOut(animationSpec = spring(stiffness = Spring.StiffnessLow))))
                },
                label = "playPauseAnimation"
            ) { (playing, completed) ->
                Icon(
                    imageVector = when {
                        playing -> Icons.Default.Pause
                        completed -> Icons.Default.Replay
                        else -> Icons.Default.PlayArrow
                    },
                    contentDescription = when {
                        playing -> "Pausar"
                        completed -> "Repetir"
                        else -> "Reproduzir"
                    },
                    tint = iconTint,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
    }
}

