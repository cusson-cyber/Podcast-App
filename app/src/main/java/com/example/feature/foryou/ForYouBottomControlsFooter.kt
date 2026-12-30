package com.example.feature.foryou

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.player.PlaybackManager
import com.example.data.database.PodcastEpisode
import com.example.ui.viewmodel.CastViewModel

@Composable
internal fun ForYouBottomControlsFooter(
    viewModel: CastViewModel,
    currentRec: PodcastRecommendation?,
    activePreviewId: String?,
    isPlaying: Boolean,
    isEpisodeCompleted: Boolean,
    likedEpisodeIds: Set<String>,
    savedEpisodeIds: Set<String>,
    waitingListIds: Set<String>,
    isSummarizing: String?,
    mediaTools: ForYouMediaToolsState?,
    context: Context,
    haptic: HapticFeedback,
    isLandscape: Boolean,
    compact: Boolean,
    onOpenFullPlayer: (PodcastEpisode) -> Unit,
    onShowSummary: (PodcastEpisode) -> Unit,
    onShowQueue: () -> Unit
) {
    val isPreviewActive = activePreviewId != null && currentRec?.id == activePreviewId
    val mediaActions = if (mediaTools != null && currentRec != null) {
        val chaptersMap = viewModel.episodeChapters.collectAsStateWithLifecycle().value
        val isLoadingChId = viewModel.isLoadingChapters.collectAsStateWithLifecycle().value
        val isTransId = viewModel.isTranscribing.collectAsStateWithLifecycle().value
        val trMap = viewModel.transcriptDelegate.structuredTranscripts.collectAsStateWithLifecycle().value
        ForYouMediaActionsUi(
            chaptersCount = chaptersMap[currentRec.id]?.size ?: 0,
            isLoadingChapters = isLoadingChId == currentRec.id,
            hasTranscript = trMap.containsKey(currentRec.id),
            isTranscribing = isTransId == currentRec.id,
            onOpenTranscript = { mediaTools.openTranscript() },
            onOpenChapters = { mediaTools.openChapters() }
        )
    } else ForYouMediaActionsUi()

    Box(
        modifier = Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .testTag("foryou_bottom_controls_box"),
        contentAlignment = Alignment.Center
    ) {
        ForYouLiveControlsSection(
            currentRec = currentRec,
            isPreviewActive = isPreviewActive,
            isPlaying = isPlaying,
            isEpisodeCompleted = isEpisodeCompleted,
            likedEpisodeIds = likedEpisodeIds,
            savedEpisodeIds = savedEpisodeIds,
            isSummarizing = isSummarizing,
            onToggleLike = { rec -> viewModel.toggleLikeRecommendation(rec) },
            onToggleSave = { rec -> viewModel.toggleSaveRecommendation(rec) },
            onDislike = { showId, category ->
                com.example.feature.discover.MutedShowsStore.mute(
                    context = context,
                    name = currentRec?.author?.ifBlank { showId } ?: showId,
                    feedUrl = currentRec?.feedUrl.orEmpty(),
                    artworkUrl = currentRec?.imageUrl.orEmpty()
                )
                viewModel.dislikeShow(showId, category)
            },
            onShare = { rec ->
                val isActive = activePreviewId == rec.id
                val livePos = PlaybackManager.currentPositionMs.value
                val liveDur = PlaybackManager.totalDurationMs.value
                viewModel.shareRecommendation(
                    context = context,
                    recommendation = rec,
                    currentPosMs = if (isActive) livePos else 0L,
                    totalDurationMs = if (isActive && liveDur > 0L) liveDur else rec.fullDurationMs
                )
            },
            onOpenFullPlayer = onOpenFullPlayer,
            onShowSummary = onShowSummary,
            onShowQueue = onShowQueue,
            onNavigateToYouTube = { rec ->
                openYouTubeEpisode(context, rec.youtubeUrl.ifBlank { "" }, rec.title, rec.author)
            },
            context = context,
            haptic = haptic,
            isLandscape = isLandscape,
            isQueued = currentRec != null && waitingListIds.contains(currentRec.id),
            onTogglePlayPause = { rec -> viewModel.toggleForYouPreviewPlayPause(rec.toPodcastEpisode()) },
            onAddToQueue = { rec -> viewModel.addToWaitingList(rec.toPodcastEpisode()) },
            mediaActions = mediaActions,
            compact = compact
        )
    }
}
