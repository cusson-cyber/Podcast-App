package com.example.feature.foryou

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForYouCategoryPickerSheet(
    categories: List<String>,
    selectedCategory: String,
    pillPalette: ForYouArtworkPillPalette = rememberForYouPillPalette(),
    onCategorySelected: (String) -> Unit,
    onReorderCategories: (List<String>) -> Unit = {},
    onDismiss: () -> Unit
) {
    val uniqueCategories = remember(categories) {
        val base = categories.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (base.any { it.equals("Todos", ignoreCase = true) }) base else listOf("Todos") + base
    }
    var orderedCategories by remember { mutableStateOf(uniqueCategories) }
    var draggedCategory by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(uniqueCategories) {
        if (draggedCategory == null) {
            orderedCategories = uniqueCategories
        }
    }

    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val spacingPx = with(density) { 8.dp.toPx() }
    var itemHeightPx by remember { mutableFloatStateOf(with(density) { 52.dp.toPx() }) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CleanBackground,
        dragHandle = { BottomSheetDefaults.DragHandle(color = pillPalette.inactiveIconTint.copy(alpha = 0.6f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("foryou_category_picker_sheet")
        ) {
            Text(
                text = "Categorias",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = CleanTextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Toque para filtrar ou segure e arraste para reordenar suas categorias.",
                style = MaterialTheme.typography.bodySmall,
                color = CleanTextSecondary
            )
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                userScrollEnabled = draggedCategory == null,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(orderedCategories, key = { it }) { category ->
                    val isAllOption = category.equals("Todos", ignoreCase = true)
                    val isSelected = category.equals(selectedCategory, ignoreCase = true)
                    val isDragging = draggedCategory == category
                    val dragScale by animateFloatAsState(
                        targetValue = if (isDragging) 1.03f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "categoryDragScale"
                    )
                    val displayLabel = if (isAllOption) "All categories" else category

                    val surfaceColor = when {
                        isDragging -> pillPalette.dragHighlightContainer
                        isSelected -> pillPalette.activeContainer
                        else -> pillPalette.inactiveContainer
                    }
                    val borderColor = when {
                        isDragging -> pillPalette.dragHighlightBorder
                        isSelected -> pillPalette.activeBorder
                        else -> pillPalette.inactiveBorder
                    }
                    val labelColor = when {
                        isDragging -> pillPalette.inactiveContent
                        isSelected -> pillPalette.activeContent
                        else -> pillPalette.inactiveContent
                    }
                    val iconColor = when {
                        isDragging -> pillPalette.dragHighlightBorder
                        isSelected -> pillPalette.activeContent
                        else -> pillPalette.inactiveSecondaryContent
                    }

                    Surface(
                        onClick = {
                            if (draggedCategory == null) {
                                onCategorySelected(category)
                                onDismiss()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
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
                            .then(
                                if (isAllOption) {
                                    Modifier
                                } else {
                                    Modifier.pointerInput(category) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                draggedCategory = category
                                                dragOffsetY = 0f
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                val currentIdx = orderedCategories.indexOf(category)
                                                if (currentIdx < 1) return@detectDragGesturesAfterLongPress
                                                dragOffsetY += dragAmount.y
                                                val stepPx = (itemHeightPx + spacingPx).coerceAtLeast(1f)
                                                val steps = (dragOffsetY / stepPx).roundToInt()
                                                if (steps != 0) {
                                                    val targetIdx = (currentIdx + steps).coerceIn(1, orderedCategories.lastIndex)
                                                    if (targetIdx != currentIdx) {
                                                        val mutable = orderedCategories.toMutableList()
                                                        val moved = mutable.removeAt(currentIdx)
                                                        mutable.add(targetIdx, moved)
                                                        orderedCategories = mutable
                                                        dragOffsetY -= (targetIdx - currentIdx) * stepPx
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                }
                                            },
                                            onDragEnd = {
                                                val committed = orderedCategories
                                                draggedCategory = null
                                                dragOffsetY = 0f
                                                onReorderCategories(committed)
                                            },
                                            onDragCancel = {
                                                draggedCategory = null
                                                dragOffsetY = 0f
                                                orderedCategories = uniqueCategories
                                            }
                                        )
                                    }
                                }
                            )
                            .testTag("foryou_category_option_$category"),
                        shape = RoundedCornerShape(26.dp),
                        color = surfaceColor,
                        shadowElevation = if (isDragging) 10.dp else 0.dp,
                        border = BorderStroke(width = if (isDragging) 2.dp else 1.dp, color = borderColor)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = displayLabel,
                                color = labelColor,
                                fontSize = 14.sp,
                                fontWeight = if (isSelected || isDragging) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .basicMarquee()
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selecionado",
                                    tint = iconColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (!isAllOption) {
                                Icon(
                                    imageVector = Icons.Default.DragHandle,
                                    contentDescription = "Arrastar para reordenar $displayLabel",
                                    tint = iconColor.copy(alpha = if (isDragging) 1f else 0.72f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
