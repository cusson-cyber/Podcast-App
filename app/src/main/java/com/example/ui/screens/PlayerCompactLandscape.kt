package com.example.ui.screens

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastEpisode
import com.example.ui.components.AudioWaveformBars
import com.example.ui.components.DynamicArtworkState
import com.example.ui.components.PodcastCoverImage
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel

@Composable
internal fun ColumnScope.PlayerCompactLandscapeContent(
    episode: PodcastEpisode,
    isEpisodePlaying: Boolean,
    isCurrentEpisodeActive: Boolean,
    isLightTheme: Boolean,
    isDisliked: Boolean,
    isLiked: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    bookmarksCount: Int = 0,
    waitingListSize: Int = 0,
    dynamicArtwork: DynamicArtworkState,
    dynamicAccentColor: Color,
    playerTextPrimary: Color,
    playerTextSecondary: Color,
    viewModel: CastViewModel,
    context: Context,
    onDislike: () -> Unit,
    onOpenBookmarks: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onShowCreatorProfile: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val scale by animateFloatAsState(targetValue = if (isEpisodePlaying) 1.03f else 1.0f, label = "compactArtworkScale")
        Card(
            modifier = Modifier
                .fillMaxHeight(0.95f)
                .widthIn(max = 138.dp)
                .aspectRatio(1f)
                .graphicsLayer(scaleX = scale, scaleY = scale)
                .clickable { onShowCreatorProfile() },
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
            border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = if (isLightTheme) 0.5f else 0.14f))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                PodcastCoverImage(
                    imageUrl = episode.creatorAvatar,
                    contentDescription = episode.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    fallbackTitle = episode.title,
                    onImageSuccess = { drawable -> dynamicArtwork.onDrawableLoaded(drawable) },
                    onImageError = { dynamicArtwork.onDrawableFailed() }
                )
                AudioWaveformBars(
                    isPlaying = isEpisodePlaying,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 6.dp)
                        .fillMaxWidth()
                        .height(18.dp),
                    barColor = dynamicAccentColor
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = episode.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                color = playerTextPrimary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(
                        iterations = Int.MAX_VALUE,
                        velocity = 40.dp,
                        initialDelayMillis = 1200
                    )
                    .testTag("compact_landscape_episode_title")
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = episode.creatorName.ifBlank { "Canal de Podcast" },
                fontSize = 12.sp,
                color = dynamicAccentColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { onShowCreatorProfile() }
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDislike,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_dislike_button")
                ) {
                    Icon(
                        imageVector = if (isDisliked) Icons.Filled.ThumbDown else Icons.Default.ThumbDownOffAlt,
                        contentDescription = "Não gostar",
                        tint = if (isDisliked) CleanLiveRed else playerTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = { viewModel.toggleLike(episode.id) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_like_button")
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (isLiked) "Gostei" else "Gostar",
                        tint = if (isLiked) dynamicAccentColor else playerTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onOpenBookmarks,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_bookmark_button")
                ) {
                    Icon(
                        imageVector = if (bookmarksCount > 0) Icons.Filled.Bookmark else Icons.Filled.BookmarkAdd,
                        contentDescription = if (bookmarksCount > 0) "Marcadores ($bookmarksCount)" else "Marcador",
                        tint = if (bookmarksCount > 0) dynamicAccentColor else playerTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = {
                        if (!isDownloading) {
                            viewModel.toggleSaveOfflineWithEpisode(episode)
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_save_button")
                ) {
                    if (isDownloading) {
                        CircularProgressIndicator(
                            color = dynamicAccentColor,
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (isDownloaded) Icons.Filled.DownloadDone else Icons.Default.Download,
                            contentDescription = if (isDownloaded) "Baixado" else "Baixar episódio",
                            tint = if (isDownloaded) dynamicAccentColor else playerTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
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
                        .size(48.dp)
                        .testTag("player_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Partilhar",
                        tint = playerTextSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onOpenQueue,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_queue_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = if (waitingListSize > 0) "Fila ($waitingListSize)" else "Fila",
                        tint = if (waitingListSize > 0) dynamicAccentColor else playerTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerCompactLandscapeControls(
    episode: PodcastEpisode,
    displayProgress: Float,
    isCurrentEpisodeActive: Boolean,
    isEpisodePlaying: Boolean,
    isEpisodeReplay: Boolean = false,
    isLoadingAudio: Boolean,
    hasPreviousEpisode: Boolean,
    hasNextInQueue: Boolean,
    dynamicAccentColor: Color,
    onAccentColor: Color,
    playerTrackInactive: Color,
    playerTextPrimary: Color,
    playerTextSecondary: Color,
    viewModel: CastViewModel,
    onToggleOrStartPlayback: () -> Unit,
    onPlayPrevious: () -> Unit,
    onSkipNext: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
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
            modifier = Modifier.fillMaxWidth().height(26.dp),
            thumb = {
                Surface(
                    modifier = Modifier.size(12.dp),
                    shape = CircleShape,
                    color = dynamicAccentColor,
                    shadowElevation = 2.dp
                ) {}
            },
            track = { sliderState ->
                SliderDefaults.Track(
                    sliderState = sliderState,
                    modifier = Modifier.height(3.dp),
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
                fontSize = 10.sp,
                color = playerTextSecondary,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = episode.fullDuration,
                fontSize = 10.sp,
                color = playerTextSecondary,
                fontWeight = FontWeight.Medium
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPlayPrevious,
                enabled = hasPreviousEpisode,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("player_previous_btn")
            ) {
                Icon(
                    Icons.Filled.SkipPrevious,
                    contentDescription = "Episódio anterior",
                    tint = if (hasPreviousEpisode) playerTextPrimary else playerTextSecondary.copy(alpha = 0.35f),
                    modifier = Modifier.size(24.dp)
                )
            }

            IconButton(
                onClick = { viewModel.skipBackward10s() },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("player_skip_back_btn")
            ) {
                Icon(Icons.Filled.Replay10, contentDescription = "Recuar 10s", tint = playerTextPrimary, modifier = Modifier.size(24.dp))
            }

            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .clickable { onToggleOrStartPlayback() }
                    .testTag("player_play_pause_btn"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(54.dp)) {
                    drawArc(
                        color = playerTrackInactive,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                    drawArc(
                        color = dynamicAccentColor,
                        startAngle = -90f,
                        sweepAngle = displayProgress * 360f,
                        useCenter = false,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    color = dynamicAccentColor,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                    shadowElevation = 6.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isLoadingAudio && isCurrentEpisodeActive) {
                            CircularProgressIndicator(color = onAccentColor, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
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
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = { viewModel.skipForward10s() },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("player_skip_forward_btn")
            ) {
                Icon(Icons.Filled.Forward30, contentDescription = "Avançar 30s", tint = playerTextPrimary, modifier = Modifier.size(24.dp))
            }

            IconButton(
                onClick = onSkipNext,
                enabled = hasNextInQueue,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("player_next_btn")
            ) {
                Icon(
                    Icons.Filled.SkipNext,
                    contentDescription = "Próximo na fila",
                    tint = if (hasNextInQueue) playerTextPrimary else playerTextSecondary.copy(alpha = 0.35f),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
