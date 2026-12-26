package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QueueSwipeBackground(
    dismissState: SwipeToDismissBoxState,
    canMoveToTop: Boolean,
    onPrimarySwipeContentColor: Color,
    startTag: String,
    endTag: String
) {
    val direction = dismissState.dismissDirection
    val isThresholdReached = dismissState.targetValue != SwipeToDismissBoxValue.Settled
    val targetBgColor = when (direction) {
        SwipeToDismissBoxValue.StartToEnd ->
            CleanPrimary.copy(alpha = if (isThresholdReached) 1f else 0.85f)
        SwipeToDismissBoxValue.EndToStart ->
            CleanLiveRed.copy(alpha = if (isThresholdReached) 1f else 0.85f)
        SwipeToDismissBoxValue.Settled -> Color.Transparent
    }
    val bgColor by animateColorAsState(
        targetValue = targetBgColor,
        label = "queue_swipe_bg_color"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (isThresholdReached) 1.12f else 0.92f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "queue_swipe_icon_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .padding(horizontal = 18.dp),
        contentAlignment = when (direction) {
            SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
            SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
            SwipeToDismissBoxValue.Settled -> Alignment.Center
        }
    ) {
        when (direction) {
            SwipeToDismissBoxValue.StartToEnd -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        }
                        .testTag(startTag)
                ) {
                    Icon(
                        imageVector = if (canMoveToTop) Icons.Default.VerticalAlignTop else Icons.Default.PlayArrow,
                        contentDescription = if (canMoveToTop) "Mover para o topo" else "Reproduzir agora",
                        tint = onPrimarySwipeContentColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = if (canMoveToTop) "Mover para o topo" else "Reproduzir agora",
                        color = onPrimarySwipeContentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            SwipeToDismissBoxValue.EndToStart -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        }
                        .testTag(endTag)
                ) {
                    Text(
                        text = "Remover",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Remover da fila",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            SwipeToDismissBoxValue.Settled -> Unit
        }
    }
}
