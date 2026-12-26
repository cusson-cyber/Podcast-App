package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.api.RelatedEpisodeInsights
import com.example.data.database.AiLoadStatus
import com.example.data.database.EpisodeChapter
import com.example.data.database.EpisodeSmartSummary
import com.example.data.database.EpisodeTranscript
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.rss.CreatorTranscriptLinkExtractor
import com.example.data.rss.TranscriptProgress
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.IndustrialPlay

@Composable
fun EpisodeAiInsightsSection(
    episode: PodcastEpisode,
    hasAiKey: Boolean,
    isSummarizing: Boolean,
    transcript: String?,
    transcriptError: String?,
    transcriptInsight: String?,
    isTranscribing: Boolean,
    isSummarizingTranscript: Boolean,
    relatedInsights: RelatedEpisodeInsights?,
    isLoadingRelated: Boolean,
    waitingListIds: Set<String>,
    onGenerateSummary: (forceRefresh: Boolean) -> Unit,
    onGenerateTranscript: () -> Unit,
    onSummarizeTranscript: () -> Unit,
    onLoadRelated: (forceRefresh: Boolean) -> Unit,
    onOpenChannel: (PodcastChannel) -> Unit,
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onAddToQueue: (PodcastEpisode) -> Unit,
    structuredTranscript: EpisodeTranscript? = null,
    structuredSummary: EpisodeSmartSummary? = null,
    chapters: List<EpisodeChapter> = emptyList(),
    currentPositionMs: Long = 0L,
    initialFollowPlayback: Boolean = true,
    onFollowPlaybackChanged: (Boolean) -> Unit = {},
    onSeekToMs: (Long) -> Unit = {},
    transcriptProgress: TranscriptProgress? = null,
    onExpandTranscript: (() -> Unit)? = null,
    transcriptStatus: AiLoadStatus = structuredTranscript?.status ?: AiLoadStatus.IDLE,
    needsDataSaverConfirmation: Boolean = false,
    onRegenerateTranscript: (() -> Unit)? = null,
    onCancelTranscript: (() -> Unit)? = null,
    onConfirmMeteredTranscript: (() -> Unit)? = null,
    onDismissMeteredTranscript: (() -> Unit)? = null
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Insights & Descoberta IA",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = CleanTextPrimary
        )

        SmartSummaryCollapsibleCard(
            episode = episode,
            structuredSummary = structuredSummary,
            chapters = chapters,
            hasAiKey = hasAiKey,
            isSummarizing = isSummarizing,
            onCopy = { text ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Resumo", text))
                Toast.makeText(context, "Resumo copiado!", Toast.LENGTH_SHORT).show()
            },
            onSeekToMs = onSeekToMs,
            onGenerateSummary = onGenerateSummary
        )

        val hasCreatorLink = episode.transcriptUrl.isNotBlank() ||
            CreatorTranscriptLinkExtractor.extractBestUrlFromShowNotes(episode.description).isNotBlank()
        SyncedTranscriptCard(
            transcript = structuredTranscript,
            rawFallbackTranscript = transcript,
            positionMs = currentPositionMs,
            hasAiKey = hasAiKey,
            hasRssTranscript = hasCreatorLink,
            transcriptError = transcriptError,
            transcriptInsight = transcriptInsight,
            isTranscribing = isTranscribing,
            isSummarizingTranscript = isSummarizingTranscript,
            transcriptStatus = transcriptStatus,
            needsDataSaverConfirmation = needsDataSaverConfirmation,
            initialFollowPlayback = initialFollowPlayback,
            onFollowPlaybackChanged = onFollowPlaybackChanged,
            onSeekToMs = onSeekToMs,
            onGenerateTranscript = onGenerateTranscript,
            onRegenerateTranscript = onRegenerateTranscript,
            onCancelTranscript = onCancelTranscript,
            onConfirmMeteredTranscript = onConfirmMeteredTranscript,
            onDismissMeteredTranscript = onDismissMeteredTranscript,
            onSummarizeTranscript = onSummarizeTranscript,
            progress = transcriptProgress,
            onExpandFullScreen = onExpandTranscript
        )

        EpisodeRelatedAiCard(
            relatedInsights = relatedInsights,
            isLoadingRelated = isLoadingRelated,
            waitingListIds = waitingListIds,
            onLoadRelated = onLoadRelated,
            onOpenChannel = onOpenChannel,
            onPlayEpisode = onPlayEpisode,
            onAddToQueue = onAddToQueue
        )
    }
}

@Composable
private fun EpisodeRelatedAiCard(
    relatedInsights: RelatedEpisodeInsights?,
    isLoadingRelated: Boolean,
    waitingListIds: Set<String>,
    onLoadRelated: (forceRefresh: Boolean) -> Unit,
    onOpenChannel: (PodcastChannel) -> Unit,
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onAddToQueue: (PodcastEpisode) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CleanSurface,
        border = BorderStroke(0.5.dp, CleanTextSecondary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("episode_detail_related_ai_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Explore, contentDescription = null, tint = IndustrialPlay, modifier = Modifier.size(18.dp))
                    Text("Relacionados (Apple + IA)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = CleanTextPrimary)
                }
                if (relatedInsights != null && !isLoadingRelated) {
                    IconButton(onClick = { onLoadRelated(true) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = "Atualizar relacionados", tint = CleanPrimary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (isLoadingRelated) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = IndustrialPlay)
                    Text("A descobrir episódios e programas relacionados...", fontSize = 12.sp, color = CleanTextSecondary)
                }
            } else if (relatedInsights == null) {
                Text(
                    text = "Encontre programas e episódios reais do Apple Podcasts ligados a este tema.",
                    fontSize = 12.sp,
                    color = CleanTextSecondary
                )
                OutlinedButton(
                    onClick = { onLoadRelated(false) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("episode_detail_discover_related_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.35f))
                ) {
                    Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(16.dp), tint = IndustrialPlay)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Descobrir Relacionados", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CleanTextPrimary)
                }
            } else {
                Text(
                    text = relatedInsights.insightSummary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = CleanTextSecondary
                )
                if (relatedInsights.relatedShows.isNotEmpty()) {
                    AppleShowSuggestionsRow(
                        title = "Programas relacionados",
                        shows = relatedInsights.relatedShows,
                        onOpenChannel = onOpenChannel
                    )
                }
                if (relatedInsights.relatedEpisodes.isNotEmpty()) {
                    Text(
                        text = "Episódios sugeridos",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = CleanTextSecondary
                    )
                    relatedInsights.relatedEpisodes.take(5).forEach { relEp ->
                        AppleEpisodeSuggestionRow(
                            episode = relEp,
                            isQueued = relEp.id in waitingListIds,
                            onPlay = { onPlayEpisode(relEp) },
                            onAddToQueue = { onAddToQueue(relEp) }
                        )
                    }
                }
            }
        }
    }
}
