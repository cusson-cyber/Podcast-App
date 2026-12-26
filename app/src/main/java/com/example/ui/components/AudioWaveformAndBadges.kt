package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AudioWaveformBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    barColor: Color = MaterialTheme.colorScheme.primary
) {
    val barCount = 28

    val playFactor by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.05f,
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "playFactor"
    )

    val isAnimating = isPlaying || playFactor > 0.1f

    val timeState: State<Float>
    val pulseState: State<Float>
    if (isAnimating) {
        val infiniteTransition = rememberInfiniteTransition(label = "waveform")
        timeState = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 2f * Math.PI.toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "time"
        )
        pulseState = infiniteTransition.animateFloat(
            initialValue = 0.7f,
            targetValue = 1.3f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse"
        )
    } else {
        timeState = remember { mutableStateOf(0f) }
        pulseState = remember { mutableStateOf(1f) }
    }

    val overlayBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                Color.Black.copy(alpha = 0.1f),
                Color.Black.copy(alpha = 0.6f)
            )
        )
    }
    val barBrush = remember(barColor) {
        Brush.verticalGradient(
            colors = listOf(
                barColor.copy(alpha = 0.35f),
                barColor.copy(alpha = 0.6f),
                barColor.copy(alpha = 0.45f)
            )
        )
    }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(brush = overlayBrush)
        )

        Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp)) {
            val time = timeState.value
            val pulse = pulseState.value
            val barWidth = 4.dp.toPx()
            val spaceWidth = 3.dp.toPx()
            val totalWidth = (barWidth + spaceWidth) * barCount - spaceWidth
            val startX = (size.width - totalWidth) / 2
            val bottomY = size.height * 0.9f

            if (isAnimating) {
                val center = Offset(size.width / 2, bottomY)
                val radius = (size.width * 0.7f).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            barColor.copy(alpha = (0.3f * playFactor * pulse).coerceIn(0f, 1f)),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    ),
                    center = center,
                    radius = radius
                )
            }

            val maxHeight = size.height * 0.55f
            for (i in 0 until barCount) {
                val x = startX + i * (barWidth + spaceWidth) + barWidth / 2
                val wave = if (isAnimating) {
                    val phase = i.toFloat() / barCount
                    val sin1 = kotlin.math.sin(time + phase * 6.28f) * 0.4f
                    val sin2 = kotlin.math.sin(time * 2.2f + phase * 3.5f) * 0.3f
                    val sin3 = kotlin.math.cos(time * 0.7f + phase * 8f) * 0.2f
                    (sin1 + sin2 + sin3 + 0.6f).coerceIn(0.1f, 1.0f)
                } else {
                    0.2f
                }

                val currentBarHeight = maxHeight * wave * playFactor
                drawLine(
                    brush = barBrush,
                    start = Offset(x, bottomY - currentBarHeight),
                    end = Offset(x, bottomY),
                    strokeWidth = barWidth,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
fun TimeOverlayBadge(currentPos: Long, totalDuration: Long, modifier: Modifier = Modifier) {
    val displayTotal = if (totalDuration > 0) totalDuration else 0L
    if (displayTotal <= 0) return

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = Color.Black.copy(alpha = 0.75f)
    ) {
        Text(
            text = "${formatDuration(currentPos)} / ${formatDuration(displayTotal)}",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp
            ),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "00:00"
    val totalSeconds = ms / 1000
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format("%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

@Composable
fun ForYouReasonBadge(reason: String, modifier: Modifier = Modifier) {
    if (reason.isBlank()) return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = Color.Black.copy(alpha = 0.65f)
    ) {
        Text(
            text = reason,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
