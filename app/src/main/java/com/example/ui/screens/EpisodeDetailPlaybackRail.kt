package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.IndustrialPlay

/**
 * Pocket Casts-style Episode Detail playback control rail:
 * - Centered circular Play / Pause button (>= 64.dp visual & touch target).
 * - Full-width thin horizontal divider aligned through the exact vertical center of Play.
 * - Flanking symmetrical secondary controls directly below the divider:
 *   - Left: + Fila (Add to Queue) and Download.
 *   - Right: Gosto (Like) and Partilhar (Share).
 *
 * Uses strictly existing Light/Dark theme tokens with zero circular progress rings.
 */
@Composable
internal fun EpisodeDetailPlaybackRail(
    isPlayingNow: Boolean,
    isReplay: Boolean,
    isLoadingThisEpisode: Boolean,
    isQueued: Boolean,
    isDownloadedOnDevice: Boolean,
    isDownloading: Boolean,
    isLiked: Boolean,
    onPlayOrTogglePause: () -> Unit,
    onToggleQueue: () -> Unit,
    onDownloadClick: () -> Unit,
    onToggleLike: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playButtonSize = 68.dp
    val dividerCenterOffset = playButtonSize / 2 // 34.dp: exact vertical center of Play
    val cutoutWidth = playButtonSize + 10.dp // crisp breathing gap where divider meets circle

    val playCircleColor by animateColorAsState(
        targetValue = when {
            isReplay -> CleanPrimary
            else -> IndustrialPlay
        },
        animationSpec = tween(durationMillis = 180),
        label = "episode_detail_play_color"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("episode_detail_playback_rail")
    ) {
        HorizontalDivider(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = dividerCenterOffset - 0.5.dp)
                .testTag("episode_detail_rail_divider"),
            thickness = 1.dp,
            color = CleanTextSecondary.copy(alpha = 0.42f)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = dividerCenterOffset + 10.dp, start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .testTag("episode_detail_rail_left_actions"),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Top
            ) {
                EpisodeRailActionButton(
                    icon = if (isQueued) {
                        Icons.AutoMirrored.Filled.PlaylistAddCheck
                    } else {
                        Icons.AutoMirrored.Filled.QueueMusic
                    },
                    label = if (isQueued) "Na Fila" else "+ Fila",
                    contentDescription = if (isQueued) "Remover da fila" else "Adicionar à fila",
                    active = isQueued,
                    activeTint = CleanPrimary,
                    testTag = "episode_detail_queue_btn",
                    onClick = onToggleQueue,
                    modifier = Modifier.weight(1f)
                )
                EpisodeRailActionButton(
                    icon = when {
                        isDownloading -> Icons.Default.Downloading
                        isDownloadedOnDevice -> Icons.Filled.DownloadDone
                        else -> Icons.Default.Download
                    },
                    label = when {
                        isDownloading -> "Baixando"
                        isDownloadedOnDevice -> "Baixado"
                        else -> "Download"
                    },
                    contentDescription = when {
                        isDownloading -> "A transferir episódio"
                        isDownloadedOnDevice -> "Episódio transferido"
                        else -> "Transferir episódio"
                    },
                    active = isDownloadedOnDevice || isDownloading,
                    activeTint = CleanPrimary,
                    enabled = !isDownloading,
                    testTag = "episode_detail_download_btn",
                    onClick = onDownloadClick,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.width(cutoutWidth + 4.dp))

            Row(
                modifier = Modifier
                    .weight(1f)
                    .testTag("episode_detail_rail_right_actions"),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Top
            ) {
                EpisodeRailActionButton(
                    icon = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    label = "Gosto",
                    contentDescription = if (isLiked) "Remover gosto" else "Gosto",
                    active = isLiked,
                    activeTint = CleanLiveRed,
                    testTag = "episode_detail_like_btn",
                    onClick = onToggleLike,
                    modifier = Modifier.weight(1f)
                )
                EpisodeRailActionButton(
                    icon = Icons.Default.Share,
                    label = "Partilhar",
                    contentDescription = "Partilhar episódio",
                    active = false,
                    activeTint = CleanPrimary,
                    testTag = "episode_detail_share_btn",
                    onClick = onShare,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Clean background cutout separates the divider axis from the circular Play button
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(width = cutoutWidth, height = playButtonSize)
                .background(CleanBackground),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                onClick = onPlayOrTogglePause,
                modifier = Modifier
                    .size(playButtonSize)
                    .alpha(if (isLoadingThisEpisode) 0.78f else 1f)
                    .testTag("episode_detail_play_pause_btn"),
                shape = CircleShape,
                color = playCircleColor,
                border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.12f)),
                shadowElevation = 0.dp
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = when {
                            isLoadingThisEpisode -> Icons.Filled.GraphicEq
                            isPlayingNow -> Icons.Filled.Pause
                            isReplay -> Icons.Filled.Replay
                            else -> Icons.Filled.PlayArrow
                        },
                        contentDescription = when {
                            isLoadingThisEpisode -> "A carregar áudio"
                            isPlayingNow -> "Pausar"
                            isReplay -> "Repetir"
                            else -> "Reproduzir"
                        },
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeRailActionButton(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    active: Boolean,
    activeTint: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val iconTint by animateColorAsState(
        targetValue = if (active) activeTint else CleanTextPrimary,
        animationSpec = tween(durationMillis = 160),
        label = "rail_icon_tint_$testTag"
    )
    val labelTint by animateColorAsState(
        targetValue = if (active) activeTint else CleanTextSecondary,
        animationSpec = tween(durationMillis = 160),
        label = "rail_label_tint_$testTag"
    )
    val badgeBg by animateColorAsState(
        targetValue = if (active) activeTint.copy(alpha = 0.12f) else CleanSurface,
        animationSpec = tween(durationMillis = 160),
        label = "rail_bg_$testTag"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = activeTint.copy(alpha = 0.22f)),
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            color = labelTint,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.basicMarquee()
        )
    }
}
