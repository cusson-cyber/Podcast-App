package com.example.ui.screens

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.ui.components.PlaybackState
import com.example.ui.components.PodcastCoverImage
import com.example.ui.components.UnifiedEpisodeRowCard
import com.example.ui.components.resolvePlaybackState
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StatItem(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = CleanTextSecondary)
        Text(text = value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = CleanTextPrimary)
    }
}

@Composable
fun StreakBadge(streakDays: Int) {
    if (streakDays <= 0) return

    val flameColor = when {
        streakDays <= 3 -> Color(0xFFFFB74D)
        streakDays <= 14 -> Color(0xFFFF7043)
        else -> Color(0xFF7C4DFF)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "streak_pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    Surface(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale),
        color = Color(0xFF11131C),
        border = BorderStroke(1.dp, Color(0xFF252735)),
        shape = RoundedCornerShape(50.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Whatshot,
                contentDescription = null,
                tint = flameColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "$streakDays ${if (streakDays == 1) "dia" else "dias"}",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}

@Composable
fun LibrarySquareCard(
    title: String,
    icon: ImageVector,
    color: Color,
    count: Int,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    val resolvedSubtitle = subtitle ?: if (count == 1) "1 episódio" else "$count episódios"
    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 108.dp)
            .testTag("filter_card_${title.lowercase().replace(" ", "_")}"),
        shape = RoundedCornerShape(22.dp),
        color = CleanSurface,
        border = BorderStroke(1.dp, color.copy(alpha = 0.22f)),
        shadowElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            color.copy(alpha = 0.13f),
                            CleanSurface,
                            CleanSurface
                        )
                    )
                )
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(38.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = color.copy(alpha = 0.16f),
                        border = BorderStroke(0.75.dp, color.copy(alpha = 0.30f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = color,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = color.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = count.toString(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = color,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = CleanTextSecondary.copy(alpha = 0.65f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = CleanTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = resolvedSubtitle,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = CleanTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun LibrarySectionHeader(title: String, onSeeAll: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 20.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = CleanTextPrimary)
        if (onSeeAll != null) {
            TextButton(onClick = onSeeAll) {
                Text("Ver Tudo", fontSize = 12.sp, color = CleanPrimary)
            }
        }
    }
}

@Composable
fun LibraryChannelItem(channel: PodcastChannel, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PodcastCoverImage(
            imageUrl = channel.displayImageUrl,
            contentDescription = channel.title,
            modifier = Modifier
                .size(60.dp)
                .clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Crop,
            fallbackTitle = channel.title
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = channel.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = CleanTextPrimary)
            Text(text = channel.category, fontSize = 12.sp, color = CleanTextSecondary)
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = CleanOutline, modifier = Modifier.size(20.dp))
    }
}

@Composable
internal fun FiltersUnifiedEpisodeCard(
    episode: PodcastEpisode,
    viewModel: CastViewModel,
    isPlaying: Boolean,
    completedEpisodeIds: Set<String>,
    downloadedIds: Set<String>,
    downloadingEpisodeIds: Set<String>,
    waitingListIds: Set<String>,
    isArchived: Boolean,
    showHistoryInfo: Boolean = false,
    isInProgressSection: Boolean = false,
    showOfflineStatus: Boolean = false,
    isRecommendedSection: Boolean = false,
    onPlay: () -> Unit,
    onInfo: () -> Unit,
    onToggleArchive: () -> Unit
) {
    val context = LocalContext.current
    val playbackState = resolvePlaybackState(episode, completedEpisodeIds)
    val isQueued = episode.id in waitingListIds
    val isDownloaded = episode.isDownloaded || episode.id in downloadedIds
    val isDownloading = episode.id in downloadingEpisodeIds

    LibraryEpisodeItem(
        episode = episode,
        playbackState = playbackState,
        isPlaying = isPlaying,
        isQueued = isQueued,
        isDownloaded = isDownloaded,
        isDownloading = isDownloading,
        isArchived = isArchived,
        showHistoryInfo = showHistoryInfo,
        isInProgressSection = isInProgressSection,
        showOfflineStatus = showOfflineStatus,
        isRecommendedSection = isRecommendedSection,
        onClick = onPlay,
        onInfo = onInfo,
        onPlayNext = { viewModel.playNextInQueue(episode) },
        onToggleQueue = {
            if (isQueued) viewModel.removeFromWaitingList(episode)
            else viewModel.addToWaitingList(episode)
        },
        onAddToQueue = { viewModel.addToWaitingList(episode) },
        onRemoveFromQueue = { viewModel.removeFromWaitingList(episode) },
        onMarkAsPlayed = {
            if (playbackState is PlaybackState.Completed) {
                Toast.makeText(context, "Episódio já marcado como ouvido", Toast.LENGTH_SHORT).show()
            } else {
                viewModel.markEpisodeAsCompleted(episode.id)
                Toast.makeText(context, "Marcado como ouvido", Toast.LENGTH_SHORT).show()
            }
        },
        onToggleArchive = onToggleArchive,
        onToggleDownload = { viewModel.toggleSaveOfflineWithEpisode(episode) }
    )
}

@Composable
fun LibraryEpisodeItem(
    episode: PodcastEpisode,
    isPlaying: Boolean,
    isQueued: Boolean = false,
    showHistoryInfo: Boolean = false,
    isInProgressSection: Boolean = false,
    isDownloading: Boolean = false,
    showOfflineStatus: Boolean = false,
    isRecommendedSection: Boolean = false,
    playbackState: PlaybackState = resolvePlaybackState(episode),
    isDownloaded: Boolean = episode.isDownloaded,
    isArchived: Boolean = false,
    onClick: () -> Unit,
    onInfo: () -> Unit = onClick,
    onPlayNext: () -> Unit = {},
    onToggleQueue: () -> Unit = onAddToQueueFallback(isQueued, onAddToQueue = {}, onRemoveFromQueue = {}),
    onAddToQueue: () -> Unit = {},
    onRemoveFromQueue: () -> Unit = {},
    onMarkAsPlayed: () -> Unit = {},
    onToggleArchive: () -> Unit = {},
    onToggleDownload: () -> Unit
) {
    val dateStr = if (showHistoryInfo && episode.lastPlayedTimestamp > 0L) {
        SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(episode.lastPlayedTimestamp))
    } else null

    val statusOverride = when {
        dateStr != null -> "Ouvido em $dateStr"
        isInProgressSection && isPlaying -> "A reproduzir agora"
        isInProgressSection && isQueued && episode.playbackPositionMs <= 0L -> "Na lista de reprodução"
        showOfflineStatus && playbackState !is PlaybackState.Completed -> "Offline • Disponível"
        else -> null
    }

    val contextBadgeText = when {
        showOfflineStatus || isDownloaded -> "Offline"
        isRecommendedSection -> "IA"
        else -> null
    }

    UnifiedEpisodeRowCard(
        episode = episode,
        playbackState = playbackState,
        isCurrentlyPlaying = isPlaying,
        isDownloaded = isDownloaded,
        isDownloading = isDownloading,
        isQueued = isQueued,
        isArchived = isArchived,
        showCreatorName = true,
        contextBadgeText = contextBadgeText,
        statusSubtitleOverride = statusOverride,
        onPlay = onClick,
        onPlayNext = onPlayNext,
        onToggleQueue = onToggleQueue,
        onAddToQueue = onAddToQueue,
        onRemoveFromQueue = onRemoveFromQueue,
        onMarkAsPlayed = onMarkAsPlayed,
        onToggleArchive = onToggleArchive,
        onInfo = onInfo,
        onDownload = onToggleDownload,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
    )
}

private fun onAddToQueueFallback(
    isQueued: Boolean,
    onAddToQueue: () -> Unit,
    onRemoveFromQueue: () -> Unit
): () -> Unit = {
    if (isQueued) onRemoveFromQueue() else onAddToQueue()
}

@Composable
fun EmptyLibraryState(
    message: String,
    subtitle: String? = null,
    icon: ImageVector = Icons.Default.Inbox
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = CleanOutline, modifier = Modifier.size(52.dp))
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = message,
            color = CleanTextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                color = CleanTextSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
