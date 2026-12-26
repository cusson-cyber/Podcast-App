package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.Bookmark
import com.example.data.database.EpisodeChapter
import com.example.data.database.PodcastEpisode
import com.example.ui.components.InlineChapterPill
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerPortraitLowerControls(
    episode: PodcastEpisode,
    chapters: List<EpisodeChapter>,
    currentBookmarkPositionMs: Long,
    displayProgress: Float,
    isCurrentEpisodeActive: Boolean,
    isEpisodePlaying: Boolean,
    isEpisodeReplay: Boolean = false,
    isLoadingAudio: Boolean,
    isLargeTablet11Plus: Boolean,
    hasPreviousEpisode: Boolean,
    hasNextInQueue: Boolean,
    isDisliked: Boolean,
    isLiked: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    bookmarksCount: Int = 0,
    waitingListSize: Int = 0,
    primaryTouchTarget: Dp,
    secondaryTouchTarget: Dp,
    playRingSize: Dp,
    playInnerSize: Dp,
    controlsHorizSpacing: Dp,
    dynamicAccentColor: Color,
    onAccentColor: Color,
    playerTextPrimary: Color,
    playerTextSecondary: Color,
    playerControlSurface: Color,
    playerTrackInactive: Color,
    viewModel: CastViewModel,
    context: Context,
    onOpenChaptersSheet: () -> Unit,
    onOpenBookmarks: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onDislike: () -> Unit,
    onShowCreatorProfile: () -> Unit,
    onToggleOrStartPlayback: () -> Unit,
    onPlayPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onNavigateToHistory: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (isLargeTablet11Plus) 8.dp else 4.dp)
    ) {
        if (chapters.isNotEmpty()) {
            InlineChapterPill(
                chapters = chapters,
                currentPositionMs = currentBookmarkPositionMs,
                accentColor = dynamicAccentColor,
                textPrimaryColor = playerTextPrimary,
                surfaceColor = playerControlSurface,
                onOpenChaptersSheet = onOpenChaptersSheet,
                onPreviousChapter = { viewModel.skipToPreviousChapter(episode) },
                onNextChapter = { viewModel.skipToNextChapter(episode) }
            )
        }

        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Slider(
                value = displayProgress,
                onValueChange = {
                    if (isCurrentEpisodeActive) {
                        viewModel.seekTo(it)
                    }
                },
                colors = SliderDefaults.colors(
                    thumbColor = dynamicAccentColor,
                    activeTrackColor = dynamicAccentColor,
                    inactiveTrackColor = playerTrackInactive
                ),
                modifier = Modifier.fillMaxWidth().height(36.dp),
                thumb = {
                    Surface(
                        modifier = Modifier.size(if (isLargeTablet11Plus) 16.dp else 12.dp),
                        shape = CircleShape,
                        color = dynamicAccentColor,
                        shadowElevation = 3.dp
                    ) {}
                },
                track = { sliderState ->
                    SliderDefaults.Track(
                        sliderState = sliderState,
                        modifier = Modifier.height(if (isLargeTablet11Plus) 4.dp else 3.dp),
                        colors = SliderDefaults.colors(
                            activeTrackColor = dynamicAccentColor,
                            inactiveTrackColor = playerTrackInactive
                        )
                    )
                }
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val totalDurMs = parsePlayerDurationMs(episode.fullDuration)
                val elapsed = (displayProgress * totalDurMs / 1000).toLong()
                Text(
                    text = "%02d:%02d".format(elapsed / 60, elapsed % 60),
                    fontSize = 11.sp,
                    color = playerTextSecondary,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = episode.fullDuration,
                    fontSize = 11.sp,
                    color = playerTextSecondary,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onDislike,
                modifier = Modifier
                    .size(primaryTouchTarget)
                    .testTag("player_dislike_button")
            ) {
                Icon(
                    imageVector = if (isDisliked) Icons.Filled.ThumbDown else Icons.Default.ThumbDownOffAlt,
                    contentDescription = "Não gostar",
                    tint = if (isDisliked) CleanLiveRed else playerTextSecondary,
                    modifier = Modifier.size(26.dp)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = episode.title,
                    fontSize = if (isLargeTablet11Plus) 21.sp else 19.sp,
                    fontWeight = FontWeight.Black,
                    color = playerTextPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("player_episode_title")
                        .basicMarquee(
                            iterations = Int.MAX_VALUE,
                            velocity = 40.dp,
                            initialDelayMillis = 1200
                        )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = episode.creatorName.ifBlank { "Canal de Podcast" },
                    fontSize = 14.sp,
                    color = dynamicAccentColor,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onShowCreatorProfile() }
                        .basicMarquee(
                            iterations = Int.MAX_VALUE,
                            velocity = 40.dp,
                            initialDelayMillis = 1500
                        )
                )
            }

            IconButton(
                onClick = { viewModel.toggleLike(episode.id) },
                modifier = Modifier
                    .size(primaryTouchTarget)
                    .testTag("player_like_button")
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (isLiked) "Gostei" else "Gostar",
                    tint = if (isLiked) dynamicAccentColor else playerTextSecondary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(if (isLargeTablet11Plus) 20.dp else 6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = onPlayPrevious,
                    enabled = hasPreviousEpisode,
                    modifier = Modifier
                        .size(primaryTouchTarget)
                        .testTag("player_previous_btn")
                ) {
                    Icon(
                        Icons.Filled.SkipPrevious,
                        contentDescription = "Episódio anterior",
                        tint = if (hasPreviousEpisode) playerTextPrimary else playerTextSecondary.copy(alpha = 0.35f),
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text("Anterior", fontSize = 9.sp, color = playerTextSecondary)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = { viewModel.skipBackward10s() },
                    modifier = Modifier
                        .size(primaryTouchTarget)
                        .testTag("player_skip_back_btn")
                ) {
                    Icon(Icons.Filled.Replay10, contentDescription = "Recuar 10s", tint = playerTextPrimary, modifier = Modifier.size(28.dp))
                }
                Text("10s", fontSize = 9.sp, color = playerTextSecondary)
            }

            Box(
                modifier = Modifier
                    .size(playRingSize)
                    .clip(CircleShape)
                    .clickable { onToggleOrStartPlayback() }
                    .testTag("player_play_pause_btn"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(playRingSize)) {
                    drawArc(
                        color = playerTrackInactive,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = 3.dp.toPx())
                    )
                    drawArc(
                        color = dynamicAccentColor,
                        startAngle = -90f,
                        sweepAngle = displayProgress * 360f,
                        useCenter = false,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                Surface(
                    modifier = Modifier.size(playInnerSize),
                    shape = CircleShape,
                    color = dynamicAccentColor,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                    shadowElevation = 8.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isLoadingAudio && isCurrentEpisodeActive) {
                            CircularProgressIndicator(color = onAccentColor, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = when {
                                    isEpisodePlaying -> Icons.Filled.Pause
                                    isEpisodeReplay -> Icons.Filled.Replay
                                    else -> Icons.Filled.PlayArrow
                                },
                                contentDescription = when {
                                    isEpisodePlaying -> "Pausar"
                                    isEpisodeReplay -> "Repetir"
                                    else -> "Reproduzir"
                                },
                                tint = onAccentColor,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = { viewModel.skipForward10s() },
                    modifier = Modifier
                        .size(primaryTouchTarget)
                        .testTag("player_skip_forward_btn")
                ) {
                    Icon(Icons.Filled.Forward30, contentDescription = "Avançar 30s", tint = playerTextPrimary, modifier = Modifier.size(28.dp))
                }
                Text("30s", fontSize = 9.sp, color = playerTextSecondary)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = onSkipNext,
                    enabled = hasNextInQueue,
                    modifier = Modifier
                        .size(primaryTouchTarget)
                        .testTag("player_next_btn")
                ) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = "Próximo na fila",
                        tint = if (hasNextInQueue) playerTextPrimary else playerTextSecondary.copy(alpha = 0.35f),
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text("A seguir", fontSize = 9.sp, color = playerTextSecondary)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(
                if (isLargeTablet11Plus) controlsHorizSpacing else 10.dp,
                Alignment.CenterHorizontally
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onOpenBookmarks,
                modifier = Modifier
                    .size(secondaryTouchTarget)
                    .testTag("player_bookmark_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (bookmarksCount > 0) Icons.Filled.Bookmark else Icons.Filled.BookmarkAdd,
                        contentDescription = if (bookmarksCount > 0) "Marcadores ($bookmarksCount)" else "Marcador",
                        tint = if (bookmarksCount > 0) dynamicAccentColor else playerTextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                    if (bookmarksCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 5.dp, y = (-3).dp)
                                .clip(CircleShape)
                                .background(dynamicAccentColor)
                                .padding(horizontal = 4.dp, vertical = 0.5.dp)
                        ) {
                            Text(
                                text = bookmarksCount.coerceAtMost(99).toString(),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = onAccentColor
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = {
                    if (!isDownloading) {
                        viewModel.toggleSaveOfflineWithEpisode(episode)
                    }
                },
                modifier = Modifier
                    .size(secondaryTouchTarget)
                    .testTag("player_save_button")
            ) {
                if (isDownloading) {
                    CircularProgressIndicator(
                        color = dynamicAccentColor,
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = if (isDownloaded) Icons.Filled.DownloadDone else Icons.Default.Download,
                        contentDescription = if (isDownloaded) "Baixado" else "Baixar episódio",
                        tint = if (isDownloaded) dynamicAccentColor else playerTextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            IconButton(
                onClick = onNavigateToHistory,
                modifier = Modifier
                    .size(secondaryTouchTarget)
                    .testTag("player_quick_history_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.History,
                    contentDescription = "Histórico",
                    tint = playerTextSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }

            IconButton(
                onClick = {
                    viewModel.shareEpisode(
                        context = context,
                        episode = episode,
                        currentPosMs = if (isCurrentEpisodeActive) {
                            com.example.core.player.PlaybackManager.currentPositionMs.value
                        } else 0L
                    )
                },
                modifier = Modifier
                    .size(secondaryTouchTarget)
                    .testTag("player_share_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = "Partilhar",
                    tint = playerTextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = onOpenQueue,
                modifier = Modifier
                    .size(secondaryTouchTarget)
                    .testTag("player_queue_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = if (waitingListSize > 0) "Fila ($waitingListSize)" else "Fila",
                        tint = if (waitingListSize > 0) dynamicAccentColor else playerTextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                    if (waitingListSize > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 5.dp, y = (-3).dp)
                                .clip(CircleShape)
                                .background(dynamicAccentColor)
                                .padding(horizontal = 4.dp, vertical = 0.5.dp)
                        ) {
                            Text(
                                text = waitingListSize.coerceAtMost(99).toString(),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = onAccentColor
                            )
                        }
                    }
                }
            }
        }
    }
}

