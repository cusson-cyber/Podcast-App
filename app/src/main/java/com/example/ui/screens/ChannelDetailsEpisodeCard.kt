package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.data.database.PodcastEpisode
import com.example.ui.components.UnifiedEpisodeRowCard

@Composable
internal fun EpisodeRowItem(
    episode: PodcastEpisode,
    channelImageUrl: String?,
    playbackState: PlaybackState,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    isQueued: Boolean,
    isArchived: Boolean,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onToggleQueue: () -> Unit,
    onAddToQueue: () -> Unit,
    onRemoveFromQueue: () -> Unit,
    onMarkAsPlayed: () -> Unit,
    onToggleArchive: () -> Unit,
    onInfo: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier
) {
    UnifiedEpisodeRowCard(
        episode = episode,
        channelImageUrl = channelImageUrl,
        playbackState = playbackState,
        isCurrentlyPlaying = false,
        isDownloaded = isDownloaded,
        isDownloading = isDownloading,
        isQueued = isQueued,
        isArchived = isArchived,
        showCreatorName = false,
        onPlay = onPlay,
        onPlayNext = onPlayNext,
        onToggleQueue = onToggleQueue,
        onAddToQueue = onAddToQueue,
        onRemoveFromQueue = onRemoveFromQueue,
        onMarkAsPlayed = onMarkAsPlayed,
        onToggleArchive = onToggleArchive,
        onInfo = onInfo,
        onDownload = onDownload,
        modifier = modifier
    )
}
