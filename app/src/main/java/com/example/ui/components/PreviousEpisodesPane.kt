package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import coil.compose.AsyncImage
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PreviousEpisodesPane(
    previousEpisodes: List<PodcastEpisode>,
    onPlayPrevious: (PodcastEpisode) -> Unit,
    onPlayNext: (PodcastEpisode) -> Unit,
    onAddToQueue: (PodcastEpisode) -> Unit,
    onMovePreviousItem: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
    onRemovePrevious: (PodcastEpisode) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (previousEpisodes.isEmpty()) {
        Box(
            modifier = modifier.padding(vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = CleanOutline,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Ainda não existem episódios anteriores.",
                    color = CleanTextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Os episódios anteriores aparecem aqui sem perder a tua fila.",
                    color = CleanTextSecondary.copy(alpha = 0.75f),
                    fontSize = 11.sp
                )
            }
        }
        return
    }

    val haptic = LocalHapticFeedback.current
    val onPrimarySwipeContentColor = remember(CleanPrimary) {
        if (CleanPrimary.luminance() > 0.55f) Color(0xFF111827) else Color.White
    }

    val safePrevious = remember(previousEpisodes) {
        previousEpisodes.distinctBy { it.id }.take(com.example.core.player.UpNextQueueStateHelper.MAX_PREVIOUS_SIZE)
    }
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        itemsIndexed(safePrevious, key = { _, ep -> "prev_${ep.id}" }) { idx, ep ->
            val currentIdx by rememberUpdatedState(idx)
            val currentEp by rememberUpdatedState(ep)
            val currentOnPlayPrevious by rememberUpdatedState(onPlayPrevious)
            val currentOnMovePreviousItem by rememberUpdatedState(onMovePreviousItem)
            val currentOnRemovePrevious by rememberUpdatedState(onRemovePrevious)

            val dismissState = rememberSwipeToDismissBoxState(
                initialValue = SwipeToDismissBoxValue.Settled,
                positionalThreshold = { totalDistance -> totalDistance * 0.35f },
                confirmValueChange = { target ->
                    when (target) {
                        SwipeToDismissBoxValue.StartToEnd -> {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (currentIdx > 0) {
                                currentOnMovePreviousItem(currentIdx, 0)
                                false
                            } else {
                                currentOnPlayPrevious(currentEp)
                                true
                            }
                        }
                        SwipeToDismissBoxValue.EndToStart -> {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnRemovePrevious(currentEp)
                            true
                        }
                        SwipeToDismissBoxValue.Settled -> false
                    }
                }
            )

            SwipeToDismissBox(
                state = dismissState,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem(
                        placementSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                    .testTag("previous_swipe_box_${ep.id}"),
                backgroundContent = {
                    QueueSwipeBackground(
                        dismissState = dismissState,
                        canMoveToTop = idx > 0,
                        onPrimarySwipeContentColor = onPrimarySwipeContentColor,
                        startTag = "previous_swipe_bg_start_${ep.id}",
                        endTag = "previous_swipe_bg_end_${ep.id}"
                    )
                }
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayPrevious(ep) }
                        .testTag("previous_item_${ep.id}"),
                    colors = CardDefaults.cardColors(containerColor = CleanBackground),
                    border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.2f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = ep.creatorAvatar,
                            contentDescription = null,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ep.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${ep.creatorName} • ${ep.fullDuration}",
                                fontSize = 11.sp,
                                color = CleanTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onPlayNext(ep) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("previous_play_next_$idx")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                                contentDescription = "Reproduzir a seguir",
                                tint = CleanPrimary
                            )
                        }
                        IconButton(
                            onClick = { onAddToQueue(ep) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("previous_add_queue_$idx")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                contentDescription = "Adicionar à lista de reprodução",
                                tint = CleanTextSecondary
                            )
                        }
                        IconButton(
                            onClick = { onPlayPrevious(ep) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("previous_play_$idx")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Reproduzir episódio anterior",
                                tint = CleanPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}
