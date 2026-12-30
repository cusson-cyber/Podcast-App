package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.CleanOutline
import kotlin.math.roundToInt

/**
 * Adaptive presentation container for "Lista de Reprodução":
 * - Mobile (< 600.dp): bottom sheet anchored at the bottom with swipe-down handle.
 * - Desktop / Tablet (>= 600.dp): full-height right-docked side panel over a scrim.
 */
@Composable
fun AdaptiveQueueContainer(
    onDismiss: () -> Unit,
    containerColor: Color,
    dragHandleColor: Color = CleanOutline.copy(alpha = 0.3f),
    content: @Composable ColumnScope.(isSidePanel: Boolean) -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            val isDesktopSidePanel = maxWidth >= 600.dp
            if (isDesktopSidePanel) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    AnimatedVisibility(
                        visible = visible,
                        enter = fadeIn() + slideInHorizontally(
                            initialOffsetX = { it },
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        ),
                        exit = fadeOut() + slideOutHorizontally(targetOffsetX = { it })
                    ) {
                        Surface(
                            color = containerColor,
                            shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
                            border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.25f)),
                            tonalElevation = 4.dp,
                            shadowElevation = 12.dp,
                            modifier = Modifier
                                .widthIn(min = 340.dp, max = 420.dp)
                                .fillMaxWidth(0.46f)
                                .fillMaxHeight()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {}
                                )
                                .testTag("queue_side_panel")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .windowInsetsPadding(WindowInsets.systemBars)
                                    .padding(top = 8.dp),
                                content = { content(true) }
                            )
                        }
                    }
                }
            } else {
                var dragOffsetY by remember { mutableFloatStateOf(0f) }
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    AnimatedVisibility(
                        visible = visible,
                        enter = fadeIn() + slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        ),
                        exit = fadeOut() + slideOutVertically(targetOffsetY = { it })
                    ) {
                        Surface(
                            color = containerColor,
                            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                            border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.2f)),
                            tonalElevation = 4.dp,
                            shadowElevation = 12.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(0.86f)
                                .offset { IntOffset(0, dragOffsetY.roundToInt().coerceAtLeast(0)) }
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {}
                                )
                                .testTag("queue_bottom_sheet")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .navigationBarsPadding()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pointerInput(Unit) {
                                            detectVerticalDragGestures(
                                                onDragEnd = {
                                                    if (dragOffsetY > 180f) {
                                                        onDismiss()
                                                    } else {
                                                        dragOffsetY = 0f
                                                    }
                                                },
                                                onDragCancel = { dragOffsetY = 0f },
                                                onVerticalDrag = { _, dragAmount ->
                                                    dragOffsetY = (dragOffsetY + dragAmount).coerceAtLeast(0f)
                                                }
                                            )
                                        }
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(36.dp)
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(dragHandleColor)
                                    )
                                }
                                content(false)
                            }
                        }
                    }
                }
            }
        }
    }
}
