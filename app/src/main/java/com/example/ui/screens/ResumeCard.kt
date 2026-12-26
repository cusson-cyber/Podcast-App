package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary

@Composable
fun ResumeCard(
    lastEpisode: PodcastEpisode,
    isDark: Boolean,
    surfaceColor: Color,
    borderColor: Color,
    elevation: androidx.compose.ui.unit.Dp,
    onResumeClick: () -> Unit
) {
    val totalMs = lastEpisode.fullDurationMs
    val currentMs = lastEpisode.playbackPositionMs
    val progress = if (totalMs > 0) currentMs.toFloat() / totalMs.toFloat() else 0f

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = surfaceColor,
        border = BorderStroke(0.5.dp, borderColor),
        shadowElevation = elevation
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Artwork
            if (lastEpisode.creatorAvatar.isNotEmpty()) {
                AsyncImage(
                    model = lastEpisode.creatorAvatar,
                    contentDescription = null,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CleanPrimary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = CleanPrimary
                    )
                }
            }

            // Info
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CONTINUARES ONDE PARASTE",
                    fontSize = 8.sp,
                    color = CleanPrimary,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp
                )
                Text(
                    text = lastEpisode.title,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isDark) Color(0xFFCCCCCC) else Color(0xFF1A0A06),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                // Progress bar
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(CleanOutline.copy(alpha = 0.15f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .height(2.dp)
                            .background(CleanPrimary)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                val pos = formatMs(currentMs)
                val dur = lastEpisode.fullDuration
                Text(
                    text = "$pos / $dur",
                    fontSize = 8.sp,
                    color = if (isDark) Color(0xFF888888) else Color(0xFF666666)
                )
            }

            // Resume button
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onResumeClick() },
                shape = RoundedCornerShape(8.dp),
                color = CleanPrimary.copy(alpha = 0.12f),
                border = BorderStroke(0.5.dp, CleanPrimary.copy(alpha = 0.3f))
            ) {
                Text(
                    text = "Retomar",
                    fontSize = 9.sp,
                    color = CleanPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = ms / 1000
    val hours = totalSec / 3600
    val mins = (totalSec % 3600) / 60
    val secs = totalSec % 60
    return if (hours > 0) {
        String.format("%02d:%02d:%02d", hours, mins, secs)
    } else {
        String.format("%02d:%02d", mins, secs)
    }
}
