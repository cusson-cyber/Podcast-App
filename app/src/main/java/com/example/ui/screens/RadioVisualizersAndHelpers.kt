package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.data.database.RadioProgram
import com.example.ui.theme.CleanPrimary
import java.util.Calendar
import kotlin.math.sin

@Composable
fun WaveVisualizer(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "")
    val offset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * Math.PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = ""
    )
    Canvas(modifier) {
        val width = size.width
        val height = size.height
        val midY = height / 2f
        val path = Path()
        path.moveTo(0f, midY)
        val steps = 120
        for (i in 0..steps) {
            val x = width * i / steps
            val y = midY + (sin(offset + i * 0.18f) * height * 0.38f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, CleanPrimary.copy(0.8f), Color.White.copy(0.9f), CleanPrimary.copy(0.8f), Color.Transparent)
            ),
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun LiveVisualizer(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "")
    val heights = List(5) { i ->
        infiniteTransition.animateFloat(
            initialValue = 0.2f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(400 + i * 100, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = ""
        )
    }

    Row(
        modifier = modifier.height(20.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        heights.forEach { h ->
            Box(
                Modifier
                    .width(4.dp)
                    .fillMaxHeight(h.value)
                    .background(Color.White, RoundedCornerShape(2.dp))
            )
        }
    }
}

fun calculateProgramProgress(programs: List<RadioProgram>): Triple<RadioProgram?, Float, String> {
    if (programs.isEmpty()) return Triple(null, 0f, "")
    return try {
        val cal = Calendar.getInstance()
        val currentHour = cal.get(Calendar.HOUR_OF_DAY)
        val currentMin = cal.get(Calendar.MINUTE)
        val currentTotalMin = currentHour * 60 + currentMin

        val currentProgram = programs.lastOrNull { prog ->
            val parts = prog.time.split(":").mapNotNull { it.trim().toIntOrNull() }
            if (parts.size >= 2) (parts[0] * 60 + parts[1]) <= currentTotalMin else false
        }

        val nextProgram = programs.firstOrNull { prog ->
            val parts = prog.time.split(":").mapNotNull { it.trim().toIntOrNull() }
            if (parts.size >= 2) (parts[0] * 60 + parts[1]) > currentTotalMin else false
        }

        val startMin = currentProgram?.time?.split(":")?.let { p ->
            (p[0].trim().toIntOrNull() ?: 0) * 60 + (p[1].trim().toIntOrNull() ?: 0)
        } ?: 0

        val endMin = nextProgram?.time?.split(":")?.let { p ->
            (p[0].trim().toIntOrNull() ?: 0) * 60 + (p[1].trim().toIntOrNull() ?: 0)
        } ?: (startMin + 60)

        val duration = (endMin - startMin).coerceAtLeast(1)
        val elapsed = currentTotalMin - startMin
        val progress = (elapsed.toFloat() / duration).coerceIn(0f, 1f)

        val startLabel = currentProgram?.time ?: "--:--"
        val endLabel = nextProgram?.time ?: "--:--"

        Triple(currentProgram, progress, "$startLabel → $endLabel")
    } catch (_: Exception) {
        Triple(programs.firstOrNull(), 0f, "")
    }
}
