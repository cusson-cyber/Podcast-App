package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface

@Composable
fun rememberArtworkPalette(imageUrl: String?, episodeId: String = ""): ArtworkPalette {
    var dominantColor by remember(imageUrl, episodeId) { mutableStateOf(CleanPrimary) }
    var containerColor by remember(imageUrl, episodeId) { mutableStateOf(CleanSurface) }

    val painter = rememberAsyncImagePainter(model = imageUrl)
    val state = painter.state

    LaunchedEffect(state, episodeId) {
        if (state is AsyncImagePainter.State.Success) {
            try {
                val drawable = state.result.drawable
                val bitmap = drawable.toBitmap(64, 64, Bitmap.Config.RGB_565)
                val color = extractDominantColor(bitmap)
                dominantColor = color
                containerColor = Color(
                    red = (color.red * 0.2f + 0.1f).coerceIn(0f, 1f),
                    green = (color.green * 0.2f + 0.1f).coerceIn(0f, 1f),
                    blue = (color.blue * 0.2f + 0.1f).coerceIn(0f, 1f),
                    alpha = 1f
                )
            } catch (_: Exception) {
            }
        }
    }

    return remember(dominantColor, containerColor) {
        ArtworkPalette(dominantColor = dominantColor, containerColor = containerColor)
    }
}

private fun extractDominantColor(bitmap: Bitmap): Color {
    var rSum = 0L
    var gSum = 0L
    var bSum = 0L
    var count = 0L

    val width = bitmap.width
    val height = bitmap.height

    for (x in 0 until width step 4) {
        for (y in 0 until height step 4) {
            val pixel = bitmap.getPixel(x, y)
            val r = (pixel shr 16) and 0xff
            val g = (pixel shr 8) and 0xff
            val b = pixel and 0xff
            // skip very dark or very bright
            val brightness = (r * 0.299 + g * 0.587 + b * 0.114)
            if (brightness > 20 && brightness < 235) {
                rSum += r
                gSum += g
                bSum += b
                count++
            }
        }
    }

    if (count == 0L) return CleanPrimary

    val avgR = (rSum / count).toInt().coerceIn(0, 255)
    val avgG = (gSum / count).toInt().coerceIn(0, 255)
    val avgB = (bSum / count).toInt().coerceIn(0, 255)
    return Color(avgR, avgG, avgB)
}

data class ArtworkPalette(
    val dominantColor: Color,
    val containerColor: Color
)
