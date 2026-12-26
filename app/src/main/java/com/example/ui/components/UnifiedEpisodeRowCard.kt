package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.*

@Composable
fun UnifiedEpisodeRowCard(
    episode: PodcastEpisode,
    channelImageUrl: String? = null,
    playbackState: PlaybackState,
    isCurrentlyPlaying: Boolean = false,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    isQueued: Boolean,
    isArchived: Boolean = false,
    showCreatorName: Boolean = false,
    contextBadgeText: String? = null,
    statusSubtitleOverride: String? = null,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onToggleQueue: () -> Unit,
    onAddToQueue: () -> Unit,
    onRemoveFromQueue: () -> Unit,
    onMarkAsPlayed: () -> Unit,
    onToggleArchive: () -> Unit,
    onInfo: () -> Unit,
    onDownload: () -> Unit,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val artworkUrl = episode.creatorAvatar.ifBlank { channelImageUrl.orEmpty() }
    val isCompleted = playbackState is PlaybackState.Completed
    val progressFraction = when (playbackState) {
        is PlaybackState.Completed -> 1f
        is PlaybackState.InProgress -> (playbackState.progressPercent / 100f).coerceIn(0f, 1f)
        is PlaybackState.Unplayed -> 0f
    }

    Surface(
        onClick = onInfo,
        shape = RoundedCornerShape(16.dp),
        color = CleanSurface,
        border = BorderStroke(0.75.dp, CleanOutline),
        modifier = modifier
            .fillMaxWidth()
            .testTag("episode_card_${episode.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, top = 12.dp, bottom = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                PodcastCoverImage(
                    imageUrl = artworkUrl,
                    contentDescription = episode.title,
                    fallbackTitle = episode.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(0.5.dp, CleanOutline, RoundedCornerShape(12.dp))
                )

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = episode.title,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isCurrentlyPlaying) CleanPrimary else CleanTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (showCreatorName && episode.creatorName.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = episode.creatorName,
                            fontSize = 12.sp,
                            color = CleanTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        val shortDate = formatShortDate(episode.pubDateMs)
                        if (shortDate.isNotEmpty()) {
                            Text(
                                text = shortDate,
                                fontSize = 11.sp,
                                color = CleanTextSecondary,
                                maxLines = 1
                            )
                            Text("•", fontSize = 11.sp, color = CleanTextSecondary.copy(alpha = 0.6f))
                        }
                        if (episode.fullDuration.isNotBlank()) {
                            Text(
                                text = episode.fullDuration,
                                fontSize = 11.sp,
                                color = CleanTextSecondary,
                                maxLines = 1
                            )
                        }
                        UnifiedPlaybackBadge(state = playbackState)
                        if (isQueued) {
                            QueuedBadge()
                        }
                        if (!contextBadgeText.isNullOrBlank()) {
                            EpisodeContextPill(label = contextBadgeText)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onPlay)
                        .semantics {
                            contentDescription = when {
                                isCurrentlyPlaying -> "A reproduzir ${episode.title}"
                                isCompleted -> "Repetir ${episode.title}"
                                else -> "Reproduzir ${episode.title}"
                            }
                        }
                        .testTag("episode_play_button_${episode.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(
                                color = if (isCompleted && !isCurrentlyPlaying) CleanSecondary else IndustrialPlay,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                isCurrentlyPlaying -> Icons.Filled.GraphicEq
                                isCompleted -> Icons.Filled.Replay
                                else -> Icons.Filled.PlayArrow
                            },
                            contentDescription = null,
                            tint = if (isCompleted && !isCurrentlyPlaying) CleanPrimary else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(CleanOutline.copy(alpha = 0.6f))
                ) {
                    if (progressFraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressFraction)
                                .clip(RoundedCornerShape(999.dp))
                                .background(CleanPrimary)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = statusSubtitleOverride ?: when (playbackState) {
                        is PlaybackState.Completed -> "Concluído"
                        is PlaybackState.InProgress -> "${playbackState.minutesRemaining} min restantes"
                        is PlaybackState.Unplayed -> "Não ouvido"
                    },
                    fontSize = 11.sp,
                    color = if (isCurrentlyPlaying) CleanPrimary else CleanTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    CompactEpisodeActionButton(
                        icon = if (isQueued) {
                            Icons.AutoMirrored.Filled.PlaylistAddCheck
                        } else {
                            Icons.AutoMirrored.Filled.PlaylistAdd
                        },
                        label = if (isQueued) "Na fila" else "Fila",
                        active = isQueued,
                        onClick = onToggleQueue,
                        testTag = "episode_queue_action_${episode.id}"
                    )
                    CompactEpisodeActionButton(
                        icon = if (isCompleted) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                        label = "Ouvido",
                        active = isCompleted,
                        onClick = onMarkAsPlayed,
                        testTag = "episode_played_action_${episode.id}"
                    )
                    CompactEpisodeActionButton(
                        icon = if (isArchived) Icons.Filled.Archive else Icons.Outlined.Archive,
                        label = if (isArchived) "Arquivado" else "Arquivo",
                        active = isArchived,
                        onClick = onToggleArchive,
                        testTag = "episode_archive_action_${episode.id}"
                    )
                    CompactEpisodeActionButton(
                        icon = if (isDownloaded) Icons.Filled.DownloadDone else Icons.Filled.Download,
                        label = when {
                            isDownloading -> "A transferir..."
                            isDownloaded -> "Transferido"
                            else -> "Transferir"
                        },
                        active = isDownloaded || isDownloading,
                        isLoading = isDownloading,
                        enabled = !isDownloading,
                        onClick = onDownload,
                        testTag = "episode_download_action_${episode.id}"
                    )
                    CompactEpisodeActionButton(
                        icon = Icons.Filled.SmartDisplay,
                        label = "YouTube",
                        active = false,
                        iconTint = IndustrialYouTube,
                        labelColor = IndustrialYouTube,
                        onClick = { launchYoutubeForEpisode(context, episode) },
                        testTag = "episode_youtube_action_${episode.id}"
                    )
                    if (onRemoveFromPlaylist != null) {
                        CompactEpisodeActionButton(
                            icon = Icons.Filled.DeleteOutline,
                            label = "Remover",
                            active = false,
                            iconTint = CleanLiveRed,
                            labelColor = CleanLiveRed,
                            onClick = onRemoveFromPlaylist,
                            testTag = "episode_remove_playlist_action_${episode.id}"
                        )
                    }
                }

                EpisodeQuickActionMenuButton(
                    episodeId = episode.id,
                    isQueued = isQueued,
                    onPlayNow = onPlay,
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onRemoveFromQueue = onRemoveFromQueue,
                    tint = CleanTextSecondary,
                    extraMenuItems = { dismiss ->
                        DropdownMenuItem(
                            text = { Text("Detalhes do episódio", color = CleanTextPrimary, fontSize = 14.sp) },
                            leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null, tint = CleanPrimary) },
                            onClick = {
                                dismiss()
                                onInfo()
                            }
                        )
                        if (onRemoveFromPlaylist != null) {
                            DropdownMenuItem(
                                text = { Text("Remover da playlist", color = CleanLiveRed, fontSize = 14.sp) },
                                leadingIcon = {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = CleanLiveRed)
                                },
                                onClick = {
                                    dismiss()
                                    onRemoveFromPlaylist()
                                }
                            )
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun CompactEpisodeActionButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    iconTint: Color? = null,
    labelColor: Color? = null
) {
    val resolvedIconTint = iconTint ?: if (active) CleanPrimary else CleanTextSecondary
    val resolvedLabelColor = labelColor ?: if (active) CleanPrimary else CleanTextSecondary

    Column(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = CleanPrimary,
                modifier = Modifier.size(17.dp),
                strokeWidth = 1.8.dp
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = resolvedIconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = resolvedLabelColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun UnifiedPlaybackBadge(state: PlaybackState) {
    val (text, bgColor, fgColor) = when (state) {
        is PlaybackState.Completed -> Triple("✓ Ouvido", CleanSecondary, CleanPrimary)
        is PlaybackState.InProgress -> Triple("▶ ${state.progressPercent}%", CleanGold.copy(alpha = 0.16f), CleanTextPrimary)
        is PlaybackState.Unplayed -> Triple("Não ouvido", CleanBackground, CleanTextSecondary)
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.7f))
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = fgColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun EpisodeContextPill(label: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = CleanBackground,
        border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.7f))
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = CleanPrimary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}
