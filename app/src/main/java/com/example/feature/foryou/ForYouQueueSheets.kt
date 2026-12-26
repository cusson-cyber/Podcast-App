package com.example.feature.foryou

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.api.AppleDirectorySearchDataSource
import com.example.data.api.AppleIdAndUrlHelper
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    queue: List<PodcastRecommendation>,
    currentIndex: Int,
    historyEpisodes: List<PodcastEpisode>,
    onDismiss: () -> Unit,
    onSelectEpisode: (Int) -> Unit,
    onPlayHistoryEpisode: (PodcastEpisode) -> Unit
) {
    var activeTab by remember { mutableStateOf(0) } // 0: Fila, 1: Histórico

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CleanBackground,
        dragHandle = { BottomSheetDefaults.DragHandle(color = CleanPrimary.copy(alpha = 0.5f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 32.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = CleanSurface,
                    border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.15f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { activeTab = 0 },
                            shape = RoundedCornerShape(20.dp),
                            color = if (activeTab == 0) CleanPrimary else Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = null,
                                    tint = if (activeTab == 0) Color.White else CleanTextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Fila",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (activeTab == 0) Color.White else CleanTextSecondary
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { activeTab = 1 },
                            shape = RoundedCornerShape(20.dp),
                            color = if (activeTab == 1) CleanPrimary else Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = null,
                                    tint = if (activeTab == 1) Color.White else CleanTextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Histórico",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (activeTab == 1) Color.White else CleanTextSecondary
                                )
                                if (historyEpisodes.isNotEmpty()) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Surface(
                                        shape = CircleShape,
                                        color = if (activeTab == 1) Color.White.copy(alpha = 0.25f) else CleanPrimary.copy(alpha = 0.15f)
                                    ) {
                                        Text(
                                            text = "${historyEpisodes.size}",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (activeTab == 1) Color.White else CleanPrimary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (activeTab == 0) {
                if (queue.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        Text("Fila vazia", color = CleanTextSecondary, fontSize = 13.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 350.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            items = queue,
                            key = { index, rec -> rec.id.takeIf { it.isNotBlank() } ?: "q_$index" }
                        ) { index, rec ->
                            QueueItem(
                                recommendation = rec,
                                isActive = index == currentIndex,
                                onClick = { onSelectEpisode(index) }
                            )
                        }
                    }
                }
            } else {
                val distinctHistory = remember(historyEpisodes) { historyEpisodes.distinctBy { it.id } }
                if (distinctHistory.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        Text("Nenhum episódio no histórico recente", color = CleanTextSecondary, fontSize = 13.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 350.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(distinctHistory, key = { it.id }) { episode ->
                            HistoryQueueItem(
                                episode = episode,
                                onClick = { onPlayHistoryEpisode(episode) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryQueueItem(
    episode: PodcastEpisode,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CleanSurface)
            .clickable { onClick() }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = episode.creatorAvatar,
            contentDescription = null,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                episode.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = CleanTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                episode.creatorName,
                style = MaterialTheme.typography.labelSmall,
                color = CleanTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            Icons.Filled.PlayArrow,
            contentDescription = "Reproduzir",
            tint = CleanPrimary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun QueueItem(
    recommendation: PodcastRecommendation,
    isActive: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isActive) CleanPrimary.copy(alpha = 0.1f) else Color.Transparent)
            .clickable { onClick() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = recommendation.imageUrl,
            contentDescription = null,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop
        )

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                recommendation.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                color = if (isActive) CleanPrimary else CleanTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                recommendation.author,
                style = MaterialTheme.typography.labelSmall,
                color = CleanTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isActive) {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = "Tocando agora",
                tint = CleanPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

internal fun PodcastRecommendation.toPodcastEpisode(): PodcastEpisode {
    val durMs = fullDurationMs.takeIf { it > 0L }?.coerceAtMost(86_400_000L) ?: 900_000L
    val mins = (durMs / 60_000L).toInt()
    val secs = ((durMs % 60_000L) / 1000L).toInt()
    val formattedDur = "%02d:%02d".format(mins, secs)
    val safeAudio = AppleDirectorySearchDataSource.sanitizeHttpUrl(audio).ifBlank {
        val trimmed = audio.trim()
        if (trimmed.startsWith("content://", true) || trimmed.startsWith("file://", true)) trimmed else ""
    }
    val safeImage = AppleDirectorySearchDataSource.sanitizeHttpUrl(imageUrl)
    val trimmedFeed = feedUrl.trim()
    val safeFeed = AppleDirectorySearchDataSource.sanitizeHttpUrl(trimmedFeed).ifBlank {
        if (AppleIdAndUrlHelper.isAppleSyntheticOrDirectoryTarget(trimmedFeed)) trimmedFeed
        else if (collectionId > 0L) "${AppleIdAndUrlHelper.APPLE_SHOW_PREFIX}$collectionId"
        else ""
    }
    val safeTitle = title.trim().ifBlank { "Episódio sem título" }
    val safeAuthor = author.trim().ifBlank { "Canal de Podcast" }
    val safeId = id.trim().ifBlank { "rec_${safeTitle.hashCode()}_${safeAudio.hashCode()}" }
    return PodcastEpisode(
        id = safeId,
        title = safeTitle,
        description = description,
        creatorName = safeAuthor,
        creatorAvatar = safeImage,
        topic = category.ifBlank { "Podcast" },
        audioUrl = safeAudio,
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = formattedDur,
        fullDurationMs = durMs,
        cutDuration = formattedDur,
        youtubeUrl = youtubeUrl.trim(),
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = summaryText,
        language = lang.ifBlank { "Português" },
        feedUrl = safeFeed,
        transcriptUrl = transcriptUrl.trim(),
        chaptersUrl = chaptersUrl.trim(),
        chaptersJson = chaptersJson
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ForYouDialogsHost(
    showQueue: Boolean,
    showAboutApp: Boolean,
    showSummary: PodcastEpisode?,
    showDescription: PodcastRecommendation?,
    recommendations: List<PodcastRecommendation>,
    filteredRecommendations: List<PodcastRecommendation>,
    currentIndex: Int,
    historyEpisodes: List<PodcastEpisode>,
    isSummarizing: String?,
    isPlaying: Boolean,
    isEpisodeCompleted: Boolean = false,
    activePreviewEpisodeId: String? = null,
    aiHooks: Map<String, ForYouAiHook> = emptyMap(),
    loadingHookId: String? = null,
    haptic: HapticFeedback,
    context: Context,
    onDismissQueue: () -> Unit,
    onDismissAboutApp: () -> Unit,
    onDismissSummary: () -> Unit,
    onDismissDescription: () -> Unit,
    onSelectQueueEpisode: (Int) -> Unit,
    onPlayHistoryEpisode: (PodcastEpisode) -> Unit,
    onSaveSummaryOffline: (String) -> Unit,
    onGenerateSummary: (PodcastEpisode) -> Unit,
    onRequestAiHook: (PodcastRecommendation) -> Unit = {},
    onJumpToKeyMoment: (PodcastRecommendation, Long) -> Unit = { _, _ -> },
    onMoreLikeThis: (PodcastRecommendation) -> Unit = {},
    onTogglePlayPause: (PodcastRecommendation) -> Unit = {},
    onOpenFullPlayer: (PodcastEpisode) -> Unit
) {
    if (showQueue) {
        QueueBottomSheet(
            queue = filteredRecommendations,
            currentIndex = currentIndex,
            historyEpisodes = historyEpisodes,
            onDismiss = onDismissQueue,
            onSelectEpisode = onSelectQueueEpisode,
            onPlayHistoryEpisode = onPlayHistoryEpisode
        )
    }

    if (showAboutApp) {
        AboutAppBottomSheet(onDismiss = onDismissAboutApp)
    }

    showSummary?.let { episode ->
        val matchedRec = remember(episode.id, recommendations, filteredRecommendations) {
            filteredRecommendations.firstOrNull { it.id == episode.id }
                ?: recommendations.firstOrNull { it.id == episode.id }
                ?: PodcastRecommendation(
                    id = episode.id,
                    title = episode.title,
                    author = episode.creatorName,
                    category = episode.topic,
                    theme = episode.topic,
                    lang = episode.language,
                    region = "",
                    audio = episode.audioUrl,
                    imageUrl = episode.creatorAvatar,
                    description = episode.description,
                    feedUrl = episode.feedUrl,
                    fullDurationMs = episode.fullDurationMs,
                    summaryText = episode.summaryText,
                    chaptersJson = episode.chaptersJson
                )
        }
        val liveSummary = matchedRec.summaryText ?: episode.summaryText
        val syncedEpisode = if (liveSummary != episode.summaryText) episode.copy(summaryText = liveSummary) else episode
        com.example.ui.screens.SummaryOverlay(
            episode = syncedEpisode,
            isSummarizing = isSummarizing == syncedEpisode.id,
            onDismiss = onDismissSummary,
            onSaveOffline = {
                onSaveSummaryOffline(syncedEpisode.id)
                Toast.makeText(context, "Resumo salvo offline!", Toast.LENGTH_SHORT).show()
            },
            onGenerateSummary = { onGenerateSummary(syncedEpisode) },
            aiHook = aiHooks[syncedEpisode.id],
            isLoadingAiHook = loadingHookId == syncedEpisode.id,
            defaultKeyMomentMs = ForYouAiHookHelper.computeKeyMomentMs(matchedRec),
            onRequestAiHook = { onRequestAiHook(matchedRec) },
            onJumpToKeyMoment = { targetMs ->
                onJumpToKeyMoment(matchedRec, targetMs)
                onDismissSummary()
            },
            onMoreLikeThis = {
                onMoreLikeThis(matchedRec)
                onDismissSummary()
            }
        )
    }

    showDescription?.let { rec ->
        ForYouDescriptionBottomSheet(
            recommendation = rec,
            isPlaying = isPlaying,
            isEpisodeCompleted = isEpisodeCompleted,
            activePreviewEpisodeId = activePreviewEpisodeId,
            haptic = haptic,
            context = context,
            onDismiss = onDismissDescription,
            onTogglePlayPause = onTogglePlayPause,
            onOpenFullPlayer = onOpenFullPlayer
        )
    }
}
