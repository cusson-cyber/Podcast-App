package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.IndustrialAI
import com.example.ui.theme.IndustrialPlaylist
import com.example.ui.theme.IndustrialYouTube
import kotlin.math.roundToInt

enum class PlayerToolAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val fixedTint: Color? = null
) {
    YOUTUBE("youtube", "YouTube", Icons.Filled.SmartDisplay, IndustrialYouTube),
    EFFECTS("effects", "Efeitos", Icons.Filled.Tune),
    SUMMARY("summary", "Resumo IA", Icons.Filled.AutoAwesome, IndustrialAI),
    QA("qa", "Perguntar IA", Icons.Filled.QuestionAnswer, IndustrialAI),
    TRANSCRIPT("transcript", "Transcrição", Icons.Filled.TextFields),
    CHAPTERS("chapters", "Capítulos", Icons.AutoMirrored.Filled.ListAlt),
    PLAYLIST("playlist", "Playlist", Icons.AutoMirrored.Filled.PlaylistAdd, IndustrialPlaylist);

    companion object {
        val DEFAULT_ORDER: List<PlayerToolAction> = listOf(
            YOUTUBE,
            EFFECTS,
            SUMMARY,
            QA,
            TRANSCRIPT,
            CHAPTERS,
            PLAYLIST
        )

        val DEFAULT_IDS: List<String> = DEFAULT_ORDER.map { it.id }

        fun fromId(rawId: String): PlayerToolAction? {
            return entries.firstOrNull { it.id.equals(rawId.trim(), ignoreCase = true) }
        }

        fun normalizeOrder(savedIds: List<String>): List<PlayerToolAction> {
            if (savedIds.isEmpty()) return DEFAULT_ORDER
            val resolved = savedIds.mapNotNull { fromId(it) }.distinct()
            if (resolved.isEmpty()) return DEFAULT_ORDER
            val missing = DEFAULT_ORDER.filterNot { it in resolved }
            return resolved + missing
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerToolbarReorderSheet(
    currentOrderIds: List<String>,
    accentColor: Color,
    onUpdateOrder: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val initialActions = remember(currentOrderIds) { PlayerToolAction.normalizeOrder(currentOrderIds) }
    var orderedActions by remember { mutableStateOf(initialActions) }
    var draggedAction by remember { mutableStateOf<PlayerToolAction?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(initialActions) {
        if (draggedAction == null) {
            orderedActions = initialActions
        }
    }

    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val spacingPx = with(density) { 8.dp.toPx() }
    var itemHeightPx by remember { mutableFloatStateOf(with(density) { 58.dp.toPx() }) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CleanBackground,
        dragHandle = { BottomSheetDefaults.DragHandle(color = CleanTextSecondary.copy(alpha = 0.5f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("player_toolbar_reorder_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Reordenar comandos",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = CleanTextPrimary
                    )
                    Text(
                        text = "Segure e arraste ou use as setas para organizar a barra inferior.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CleanTextSecondary
                    )
                }
                TextButton(
                    onClick = {
                        orderedActions = PlayerToolAction.DEFAULT_ORDER
                        onUpdateOrder(PlayerToolAction.DEFAULT_IDS)
                    },
                    modifier = Modifier.testTag("player_toolbar_reset_order_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("Padrão", color = accentColor, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp),
                userScrollEnabled = draggedAction == null,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(orderedActions, key = { _, item -> item.id }) { index, action ->
                    val isDragging = draggedAction == action
                    val dragScale by animateFloatAsState(
                        targetValue = if (isDragging) 1.03f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "playerToolSheetScale"
                    )
                    val tint = action.fixedTint ?: accentColor

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .zIndex(if (isDragging) 1f else 0f)
                            .animateItem(
                                placementSpec = if (isDragging) null else spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                            .onSizeChanged { size ->
                                if (size.height > 0) itemHeightPx = size.height.toFloat()
                            }
                            .graphicsLayer {
                                scaleX = dragScale
                                scaleY = dragScale
                                translationY = if (isDragging) dragOffsetY else 0f
                            }
                            .pointerInput(action.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggedAction = action
                                        dragOffsetY = 0f
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        val currentIdx = orderedActions.indexOf(action)
                                        if (currentIdx == -1) return@detectDragGesturesAfterLongPress
                                        dragOffsetY += dragAmount.y
                                        val stepPx = (itemHeightPx + spacingPx).coerceAtLeast(1f)
                                        val steps = (dragOffsetY / stepPx).roundToInt()
                                        if (steps != 0) {
                                            val targetIdx = (currentIdx + steps).coerceIn(0, orderedActions.lastIndex)
                                            if (targetIdx != currentIdx) {
                                                val mutable = orderedActions.toMutableList()
                                                val moved = mutable.removeAt(currentIdx)
                                                mutable.add(targetIdx, moved)
                                                orderedActions = mutable
                                                dragOffsetY -= (targetIdx - currentIdx) * stepPx
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        val committed = orderedActions.map { it.id }
                                        draggedAction = null
                                        dragOffsetY = 0f
                                        onUpdateOrder(committed)
                                    },
                                    onDragCancel = {
                                        draggedAction = null
                                        dragOffsetY = 0f
                                        orderedActions = initialActions
                                    }
                                )
                            }
                            .testTag("player_toolbar_reorder_item_${action.id}"),
                        shape = RoundedCornerShape(16.dp),
                        color = if (isDragging) accentColor.copy(alpha = 0.14f) else CleanSurface,
                        shadowElevation = if (isDragging) 8.dp else 0.dp,
                        border = BorderStroke(
                            width = if (isDragging) 1.5.dp else 0.5.dp,
                            color = if (isDragging) accentColor else CleanOutline
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tint.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = action.icon,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = action.label,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanTextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    if (index > 0) {
                                        val mutable = orderedActions.toMutableList()
                                        val moved = mutable.removeAt(index)
                                        mutable.add(index - 1, moved)
                                        orderedActions = mutable
                                        onUpdateOrder(mutable.map { it.id })
                                    }
                                },
                                enabled = index > 0,
                                modifier = Modifier.testTag("player_toolbar_move_up_${action.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ArrowUpward,
                                    contentDescription = "Mover ${action.label} para cima",
                                    tint = if (index > 0) CleanTextPrimary else CleanTextSecondary.copy(alpha = 0.3f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (index < orderedActions.lastIndex) {
                                        val mutable = orderedActions.toMutableList()
                                        val moved = mutable.removeAt(index)
                                        mutable.add(index + 1, moved)
                                        orderedActions = mutable
                                        onUpdateOrder(mutable.map { it.id })
                                    }
                                },
                                enabled = index < orderedActions.lastIndex,
                                modifier = Modifier.testTag("player_toolbar_move_down_${action.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ArrowDownward,
                                    contentDescription = "Mover ${action.label} para baixo",
                                    tint = if (index < orderedActions.lastIndex) CleanTextPrimary else CleanTextSecondary.copy(alpha = 0.3f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.DragHandle,
                                contentDescription = "Arrastar ${action.label}",
                                tint = CleanTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
