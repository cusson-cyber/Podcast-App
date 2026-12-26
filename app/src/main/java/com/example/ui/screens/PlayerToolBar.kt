package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.data.database.EpisodeChapter
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextSecondary
import kotlinx.coroutines.delay

@Composable
internal fun PlayerToolBar(
    episode: PodcastEpisode,
    isLightTheme: Boolean,
    isLargeTablet11Plus: Boolean,
    isCompactHeightPane: Boolean,
    volumeBoostGains: Int,
    isTrimSilenceEnabled: Boolean,
    sleepTimerTimeLeft: Int?,
    isSummarizing: String?,
    generatedTranscripts: Map<String, String>,
    isTranscribing: String?,
    chapters: List<EpisodeChapter>,
    isLoadingChapters: String?,
    toolbarOrderIds: List<String> = PlayerToolAction.DEFAULT_IDS,
    dynamicAccentColor: Color,
    playerTextSecondary: Color,
    context: Context,
    onReorderToolbar: (List<String>) -> Unit = {},
    onOpenEffects: () -> Unit,
    onOpenSummary: () -> Unit,
    onOpenTranscript: () -> Unit,
    onOpenQa: () -> Unit = {},
    onOpenChapters: () -> Unit,
    onOpenPlaylist: () -> Unit
) {
    val normalizedOrder = remember(toolbarOrderIds) {
        PlayerToolAction.normalizeOrder(toolbarOrderIds)
    }
    var orderedActions by remember { mutableStateOf(normalizedOrder) }
    var draggedToolId by remember { mutableStateOf<String?>(null) }
    var dragPointerX by remember { mutableFloatStateOf(0f) }
    var dragGrabOffsetX by remember { mutableFloatStateOf(0f) }
    var lastSwapTargetId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(normalizedOrder) {
        if (draggedToolId == null) {
            orderedActions = normalizedOrder
        }
    }

    val lazyListState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(draggedToolId) {
        while (draggedToolId != null) {
            val viewportWidth = lazyListState.layoutInfo.viewportSize.width.toFloat()
            if (viewportWidth > 0f) {
                val edgeThreshold = viewportWidth * 0.16f
                val maxScroll = 22f
                val delta = when {
                    dragPointerX < edgeThreshold -> {
                        val ratio = ((edgeThreshold - dragPointerX) / edgeThreshold).coerceIn(0f, 1f)
                        -maxScroll * ratio
                    }
                    dragPointerX > viewportWidth - edgeThreshold -> {
                        val ratio = ((dragPointerX - (viewportWidth - edgeThreshold)) / edgeThreshold).coerceIn(0f, 1f)
                        maxScroll * ratio
                    }
                    else -> 0f
                }
                if (delta != 0f) {
                    lazyListState.scrollBy(delta)
                }
            }
            delay(16L)
        }
    }

    val buttonTouchSize = when {
        isCompactHeightPane -> 48.dp
        isLargeTablet11Plus -> 62.dp
        else -> 56.dp
    }
    val visualBoxSize = when {
        isCompactHeightPane -> 44.dp
        isLargeTablet11Plus -> 56.dp
        else -> 52.dp
    }
    val iconSize = when {
        isCompactHeightPane -> 22.dp
        isLargeTablet11Plus -> 28.dp
        else -> 26.dp
    }
    val toolIdleBg = if (isLightTheme) CleanBackground else Color.White.copy(alpha = 0.08f)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = if (isCompactHeightPane) 2.dp else 8.dp)
            .testTag("player_bottom_toolbar"),
        colors = CardDefaults.cardColors(
            containerColor = if (isLightTheme) CleanSurface.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.09f)
        ),
        shape = RoundedCornerShape(if (isCompactHeightPane) 18.dp else 22.dp),
        border = BorderStroke(
            0.5.dp,
            if (isLightTheme) CleanOutline.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.16f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isLightTheme) 2.dp else 0.dp)
    ) {
        LazyRow(
            state = lazyListState,
            userScrollEnabled = draggedToolId == null,
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downX = down.position.x
                        val hitItem = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                            val keyStr = item.key.toString()
                            if (!keyStr.startsWith("tool_")) return@firstOrNull false
                            val left = item.offset.toFloat()
                            val right = left + item.size.toFloat()
                            downX in left..right
                        } ?: return@awaitEachGesture

                        val actionId = hitItem.key.toString().removePrefix("tool_")
                        if (actionId.isBlank()) return@awaitEachGesture

                        val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture

                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        draggedToolId = actionId
                        dragPointerX = longPress.position.x
                        dragGrabOffsetX = longPress.position.x - hitItem.offset.toFloat()
                        lastSwapTargetId = null

                        try {
                            drag(longPress.id) { change ->
                                if (change.positionChange() != Offset.Zero) {
                                    change.consume()
                                }
                                dragPointerX = change.position.x
                                val activeId = draggedToolId ?: return@drag
                                val targetItem = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                    val keyStr = item.key.toString()
                                    if (!keyStr.startsWith("tool_")) return@firstOrNull false
                                    val left = item.offset.toFloat()
                                    val right = left + item.size.toFloat()
                                    dragPointerX in left..right
                                }
                                val targetId = targetItem?.key?.toString()?.removePrefix("tool_")
                                if (!targetId.isNullOrBlank() &&
                                    targetId != activeId &&
                                    targetId != lastSwapTargetId
                                ) {
                                    val fromIdx = orderedActions.indexOfFirst { it.id == activeId }
                                    val toIdx = orderedActions.indexOfFirst { it.id == targetId }
                                    if (fromIdx != -1 && toIdx != -1 && fromIdx != toIdx) {
                                        lastSwapTargetId = targetId
                                        val mutable = orderedActions.toMutableList()
                                        val moved = mutable.removeAt(fromIdx)
                                        mutable.add(toIdx, moved)
                                        orderedActions = mutable
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            }
                        } finally {
                            val committed = orderedActions.map { it.id }
                            draggedToolId = null
                            dragPointerX = 0f
                            dragGrabOffsetX = 0f
                            lastSwapTargetId = null
                            onReorderToolbar(committed)
                        }
                    }
                },
            contentPadding = PaddingValues(
                horizontal = if (isCompactHeightPane) 10.dp else 12.dp,
                vertical = if (isCompactHeightPane) 6.dp else 10.dp
            ),
            horizontalArrangement = if (isLargeTablet11Plus && !isCompactHeightPane) {
                Arrangement.SpaceEvenly
            } else {
                Arrangement.spacedBy(10.dp)
            },
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(orderedActions, key = { "tool_${it.id}" }) { action ->
                val isDragging = draggedToolId == action.id
                val itemInfo = lazyListState.layoutInfo.visibleItemsInfo
                    .firstOrNull { it.key == "tool_${action.id}" }
                val rawTranslationX = if (isDragging && itemInfo != null) {
                    dragPointerX - dragGrabOffsetX - itemInfo.offset.toFloat()
                } else {
                    0f
                }
                val dragScale by animateFloatAsState(
                    targetValue = if (isDragging) 1.12f else 1f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "toolbarDragScale"
                )

                val isActive = when (action) {
                    PlayerToolAction.YOUTUBE -> true
                    PlayerToolAction.EFFECTS -> volumeBoostGains > 0 || isTrimSilenceEnabled || sleepTimerTimeLeft != null
                    PlayerToolAction.SUMMARY -> episode.summaryText != null || isSummarizing == episode.id
                    PlayerToolAction.QA -> false
                    PlayerToolAction.TRANSCRIPT -> generatedTranscripts.containsKey(episode.id) || isTranscribing == episode.id
                    PlayerToolAction.CHAPTERS -> chapters.isNotEmpty() || isLoadingChapters == episode.id
                    PlayerToolAction.PLAYLIST -> false
                }

                val description = when (action) {
                    PlayerToolAction.CHAPTERS -> if (chapters.isNotEmpty()) {
                        "Capítulos (${chapters.size})"
                    } else {
                        action.label
                    }
                    else -> action.label
                }

                val onClickAction: () -> Unit = when (action) {
                    PlayerToolAction.YOUTUBE -> {
                        {
                            try {
                                val intent = if (episode.youtubeUrl.isNotBlank()) {
                                    Intent(Intent.ACTION_VIEW, Uri.parse(episode.youtubeUrl))
                                } else {
                                    val searchQuery = Uri.encode("${episode.title} ${episode.creatorName}")
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$searchQuery"))
                                }
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                Toast.makeText(context, "Nenhuma aplicação disponível para abrir o link.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    PlayerToolAction.EFFECTS -> onOpenEffects
                    PlayerToolAction.SUMMARY -> onOpenSummary
                    PlayerToolAction.QA -> onOpenQa
                    PlayerToolAction.TRANSCRIPT -> onOpenTranscript
                    PlayerToolAction.CHAPTERS -> onOpenChapters
                    PlayerToolAction.PLAYLIST -> onOpenPlaylist
                }

                ToolItem(
                    icon = action.icon,
                    contentDescription = description,
                    isActive = isActive,
                    isDragging = isDragging,
                    onClick = { if (draggedToolId == null) onClickAction() },
                    tint = action.fixedTint,
                    accentColor = dynamicAccentColor,
                    idleIconTint = playerTextSecondary,
                    idleBackgroundColor = toolIdleBg,
                    touchTargetSize = buttonTouchSize,
                    visualBoxSize = visualBoxSize,
                    iconSize = iconSize,
                    modifier = Modifier
                        .zIndex(if (isDragging) 1f else 0f)
                        .animateItem(
                            placementSpec = if (isDragging) null else spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                        .graphicsLayer {
                            scaleX = dragScale
                            scaleY = dragScale
                            translationX = rawTranslationX
                        }
                        .testTag("player_tool_${action.id}")
                )
            }
        }
    }
}

@Composable
fun ToolItem(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDragging: Boolean = false,
    tint: Color? = null,
    accentColor: Color = CleanPrimary,
    idleIconTint: Color = CleanTextSecondary,
    idleBackgroundColor: Color = CleanSurface,
    touchTargetSize: Dp = 56.dp,
    visualBoxSize: Dp = 52.dp,
    iconSize: Dp = 26.dp
) {
    val activeColor = tint ?: accentColor
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(touchTargetSize)
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(visualBoxSize)
                .clip(RoundedCornerShape(15.dp))
                .background(
                    when {
                        isDragging -> activeColor.copy(alpha = 0.24f)
                        isActive -> activeColor.copy(alpha = 0.16f)
                        else -> idleBackgroundColor
                    }
                )
                .then(
                    if (isDragging || isActive) {
                        Modifier.border(
                            width = if (isDragging) 1.5.dp else 0.75.dp,
                            color = activeColor.copy(alpha = if (isDragging) 0.9f else 0.5f),
                            shape = RoundedCornerShape(15.dp)
                        )
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(iconSize),
                tint = if (isActive || isDragging) activeColor else (tint ?: idleIconTint)
            )
            if (isActive && tint == null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(activeColor)
                )
            }
        }
    }
}
