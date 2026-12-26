package com.example.ui.screens

import android.text.format.DateUtils
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InboxTriageRow(
    episode: PodcastEpisode,
    isArchivedTab: Boolean,
    onPlayNow: () -> Unit,
    onOpenDetail: () -> Unit,
    onPlayNext: () -> Unit,
    onPlayLast: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var thresholdHapticFired by remember(episode.id) { mutableStateOf(false) }

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (!isArchivedTab) {
                        onPlayNext()
                    } else {
                        onRestore()
                    }
                    true
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    if (!isArchivedTab) {
                        onArchive()
                    } else {
                        onRestore()
                    }
                    true
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    LaunchedEffect(dismissState.targetValue) {
        if (dismissState.targetValue != SwipeToDismissBoxValue.Settled && !thresholdHapticFired) {
            thresholdHapticFired = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        } else if (dismissState.targetValue == SwipeToDismissBoxValue.Settled) {
            thresholdHapticFired = false
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.fillMaxWidth(),
        enableDismissFromStartToEnd = true,
        enableDismissFromEndToStart = !isArchivedTab,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val bgColor by animateColorAsState(
                targetValue = when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> CleanPrimary.copy(alpha = 0.22f)
                    SwipeToDismissBoxValue.EndToStart -> CleanOutline.copy(alpha = 0.24f)
                    SwipeToDismissBoxValue.Settled -> Color.Transparent
                },
                label = "inbox_swipe_bg"
            )
            val alignment = if (direction == SwipeToDismissBoxValue.StartToEnd) {
                Alignment.CenterStart
            } else {
                Alignment.CenterEnd
            }
            val icon = when {
                isArchivedTab -> Icons.Default.Unarchive
                direction == SwipeToDismissBoxValue.StartToEnd -> Icons.Default.VerticalAlignTop
                else -> Icons.Default.Archive
            }
            val label = when {
                isArchivedTab -> "Restaurar"
                direction == SwipeToDismissBoxValue.StartToEnd -> "Próximo na fila"
                else -> "Arquivar"
            }
            val tint = if (direction == SwipeToDismissBoxValue.StartToEnd) CleanPrimary else CleanTextPrimary

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = alignment
            ) {
                if (direction != SwipeToDismissBoxValue.Settled) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (direction == SwipeToDismissBoxValue.EndToStart) {
                            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = tint)
                        }
                        Icon(icon, contentDescription = label, tint = tint)
                        if (direction == SwipeToDismissBoxValue.StartToEnd) {
                            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = tint)
                        }
                    }
                }
            }
        }
    ) {
        InboxEpisodeCard(
            episode = episode,
            isArchivedTab = isArchivedTab,
            onPlayNow = onPlayNow,
            onOpenDetail = onOpenDetail,
            onPlayNext = onPlayNext,
            onPlayLast = onPlayLast,
            onArchive = onArchive,
            onRestore = onRestore
        )
    }
}

@Composable
private fun InboxEpisodeCard(
    episode: PodcastEpisode,
    isArchivedTab: Boolean,
    onPlayNow: () -> Unit,
    onOpenDetail: () -> Unit,
    onPlayNext: () -> Unit,
    onPlayLast: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit
) {
    val relativeDate = remember(episode.pubDateMs) {
        if (episode.pubDateMs > 0L) {
            DateUtils.getRelativeTimeSpanString(
                episode.pubDateMs,
                System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS,
                DateUtils.FORMAT_ABBREV_RELATIVE
            ).toString()
        } else {
            ""
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CleanSurface,
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.14f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("inbox_row_${episode.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenDetail),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = episode.creatorAvatar,
                    contentDescription = "Capa de ${episode.creatorName}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CleanOutline.copy(alpha = 0.12f))
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = episode.creatorName.ifBlank { "Podcast" },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CleanPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = episode.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = CleanTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    val meta = listOf(episode.fullDuration.takeIf { it.isNotBlank() }, relativeDate.takeIf { it.isNotBlank() })
                        .filterNotNull()
                        .joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            fontSize = 11.sp,
                            color = CleanTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onPlayNow,
                    modifier = Modifier.testTag("inbox_play_${episode.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Reproduzir ${episode.title}",
                        tint = CleanPrimary
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            if (isArchivedTab) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TriageActionChip(
                        icon = Icons.Default.Unarchive,
                        label = "Restaurar",
                        tint = CleanPrimary,
                        tag = "inbox_restore_${episode.id}",
                        onClick = onRestore
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TriageActionChip(
                        icon = Icons.Default.VerticalAlignTop,
                        label = "Topo",
                        tint = CleanPrimary,
                        tag = "inbox_top_${episode.id}",
                        onClick = onPlayNext,
                        modifier = Modifier.weight(1f)
                    )
                    TriageActionChip(
                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                        label = "Fim",
                        tint = CleanTextPrimary,
                        tag = "inbox_end_${episode.id}",
                        onClick = onPlayLast,
                        modifier = Modifier.weight(1f)
                    )
                    TriageActionChip(
                        icon = Icons.Default.Archive,
                        label = "Arquivar",
                        tint = CleanTextSecondary,
                        tag = "inbox_archive_${episode.id}",
                        onClick = onArchive,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TriageActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.08f),
        border = BorderStroke(0.8.dp, tint.copy(alpha = 0.22f)),
        modifier = modifier
            .height(48.dp)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
