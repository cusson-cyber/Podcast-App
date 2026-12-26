package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.*
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UpNextListPane(
    waitingList: List<PodcastEpisode>,
    onPlayFromQueue: (PodcastEpisode) -> Unit,
    onMoveItem: (fromIndex: Int, toIndex: Int) -> Unit,
    onRemoveFromQueue: (PodcastEpisode) -> Unit,
    modifier: Modifier = Modifier
) {
    if (waitingList.isEmpty()) {
        Box(
            modifier = modifier.padding(vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                    contentDescription = null,
                    tint = CleanOutline,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Sem episódios em \"A Seguir\".",
                    color = CleanTextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Use \"Reproduzir a Seguir\" ou \"+ Lista\" em qualquer episódio.",
                    color = CleanTextSecondary.copy(alpha = 0.75f),
                    fontSize = 11.sp
                )
            }
        }
        return
    }

    val haptic = LocalHapticFeedback.current
    var draggedIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val itemStepPx = with(LocalDensity.current) { 78.dp.toPx() }
    val onPrimarySwipeContentColor = remember(CleanPrimary) {
        if (CleanPrimary.luminance() > 0.55f) Color(0xFF111827) else Color.White
    }

    val safeWaitingList = remember(waitingList) { waitingList.distinctBy { it.id } }
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        itemsIndexed(safeWaitingList, key = { _, ep -> ep.id }) { idx, ep ->
            val isDragging = draggedIndex == idx
            val currentIdx by rememberUpdatedState(idx)
            val currentEp by rememberUpdatedState(ep)
            val currentOnPlayFromQueue by rememberUpdatedState(onPlayFromQueue)
            val currentOnMoveItem by rememberUpdatedState(onMoveItem)
            val currentOnRemoveFromQueue by rememberUpdatedState(onRemoveFromQueue)

            val dismissState = rememberSwipeToDismissBoxState(
                initialValue = SwipeToDismissBoxValue.Settled,
                positionalThreshold = { totalDistance -> totalDistance * 0.35f },
                confirmValueChange = { target ->
                    when (target) {
                        SwipeToDismissBoxValue.StartToEnd -> {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (currentIdx > 0) {
                                currentOnMoveItem(currentIdx, 0)
                                false
                            } else {
                                currentOnPlayFromQueue(currentEp)
                                true
                            }
                        }
                        SwipeToDismissBoxValue.EndToStart -> {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnRemoveFromQueue(currentEp)
                            true
                        }
                        SwipeToDismissBoxValue.Settled -> false
                    }
                }
            )

            SwipeToDismissBox(
                state = dismissState,
                gesturesEnabled = draggedIndex == null,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem(
                        placementSpec = if (isDragging) null else spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                    .graphicsLayer {
                        translationY = if (isDragging) dragOffsetY else 0f
                        shadowElevation = if (isDragging) 10f else 0f
                    }
                    .testTag("queue_swipe_box_${ep.id}"),
                backgroundContent = {
                    QueueSwipeBackground(
                        dismissState = dismissState,
                        canMoveToTop = idx > 0,
                        onPrimarySwipeContentColor = onPrimarySwipeContentColor,
                        startTag = "queue_swipe_bg_start_${ep.id}",
                        endTag = "queue_swipe_bg_end_${ep.id}"
                    )
                }
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayFromQueue(ep) }
                        .testTag("queue_item_${ep.id}"),
                    colors = CardDefaults.cardColors(containerColor = CleanBackground),
                    border = BorderStroke(
                        width = if (isDragging) 1.5.dp else 0.5.dp,
                        color = if (isDragging) CleanPrimary else CleanOutline.copy(alpha = 0.2f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .pointerInput(ep.id, safeWaitingList.size) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            draggedIndex = idx
                                            dragOffsetY = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val activeIdx = draggedIndex ?: return@detectDragGesturesAfterLongPress
                                            dragOffsetY += dragAmount.y
                                            val steps = (dragOffsetY / itemStepPx).roundToInt()
                                            if (steps != 0) {
                                                val target = (activeIdx + steps).coerceIn(0, safeWaitingList.lastIndex)
                                                if (target != activeIdx) {
                                                    onMoveItem(activeIdx, target)
                                                    draggedIndex = target
                                                    dragOffsetY -= (target - activeIdx) * itemStepPx
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            draggedIndex = null
                                            dragOffsetY = 0f
                                        },
                                        onDragCancel = {
                                            draggedIndex = null
                                            dragOffsetY = 0f
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.DragHandle,
                                contentDescription = "Arrastar para reordenar",
                                tint = CleanTextSecondary.copy(alpha = 0.65f),
                                modifier = Modifier.size(20.dp)
                            )
                        }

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
                            onClick = { onMoveItem(idx, idx - 1) },
                            enabled = idx > 0,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("queue_move_up_$idx")
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowUp,
                                contentDescription = "Mover para cima",
                                tint = if (idx > 0) CleanTextPrimary else CleanOutline.copy(alpha = 0.4f)
                            )
                        }
                        IconButton(
                            onClick = { onMoveItem(idx, idx + 1) },
                            enabled = idx < safeWaitingList.lastIndex,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("queue_move_down_$idx")
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Mover para baixo",
                                tint = if (idx < safeWaitingList.lastIndex) CleanTextPrimary else CleanOutline.copy(alpha = 0.4f)
                            )
                        }
                        IconButton(
                            onClick = { onRemoveFromQueue(ep) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("queue_remove_$idx")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remover da fila",
                                tint = CleanLiveRed,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
