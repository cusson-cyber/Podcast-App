package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastEpisode
import com.example.feature.foryou.CategoryMapper
import com.example.ui.components.AudioWaveformBars
import com.example.ui.components.DynamicArtworkState
import com.example.ui.components.PodcastCoverImage
import com.example.ui.theme.CleanOutline

@Composable
internal fun PlayerCompactTabsHeader(
    episode: PodcastEpisode,
    isCurrentEpisodeActive: Boolean,
    isEpisodePlaying: Boolean,
    isEpisodeReplay: Boolean = false,
    isLoadingAudio: Boolean,
    playerControlSurface: Color,
    playerTextPrimary: Color,
    playerTextSecondary: Color,
    dynamicAccentColor: Color,
    onAccentColor: Color,
    onBackToPlayer: () -> Unit,
    onTogglePlayback: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            IconButton(
                onClick = onBackToPlayer,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(playerControlSurface)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Voltar ao Player",
                    tint = playerTextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = episode.title,
                    color = playerTextPrimary,
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .basicMarquee(
                            iterations = Int.MAX_VALUE,
                            velocity = 40.dp,
                            initialDelayMillis = 1200
                        )
                )
                Text(
                    text = episode.creatorName,
                    color = playerTextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(
            onClick = onTogglePlayback,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(dynamicAccentColor)
                .testTag("player_compact_tabs_play_pause_btn")
        ) {
            if (isLoadingAudio && isCurrentEpisodeActive) {
                CircularProgressIndicator(
                    color = onAccentColor,
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = when {
                        isEpisodePlaying -> Icons.Filled.Pause
                        isEpisodeReplay -> Icons.Filled.Replay
                        else -> Icons.Filled.PlayArrow
                    },
                    contentDescription = when {
                        isEpisodePlaying -> "Pausar"
                        isEpisodeReplay -> "Repetir"
                        else -> "Reproduzir"
                    },
                    tint = onAccentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
internal fun ColumnScope.PlayerPortraitArtworkCard(
    episode: PodcastEpisode,
    maxArtworkSize: Dp,
    isEpisodePlaying: Boolean,
    isLightTheme: Boolean,
    dynamicArtwork: DynamicArtworkState,
    dynamicAccentColor: Color,
    onShowCreatorProfile: () -> Unit
) {
    val scale by animateFloatAsState(targetValue = if (isEpisodePlaying) 1.04f else 1.0f, label = "portraitArtworkScale")
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = maxArtworkSize)
                .fillMaxWidth(0.92f)
                .aspectRatio(1f)
                .graphicsLayer(scaleX = scale, scaleY = scale)
                .clickable { onShowCreatorProfile() },
            shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = if (isLightTheme) 0.5f else 0.14f))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                PodcastCoverImage(
                    imageUrl = episode.creatorAvatar,
                    contentDescription = episode.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    fallbackTitle = episode.title,
                    onImageSuccess = { drawable -> dynamicArtwork.onDrawableLoaded(drawable) },
                    onImageError = { dynamicArtwork.onDrawableFailed() }
                )

                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.45f),
                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.2f))
                ) {
                    Text(
                        text = CategoryMapper.map(episode.topic),
                        fontSize = 9.sp,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                AudioWaveformBars(
                    isPlaying = isEpisodePlaying,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                        .fillMaxWidth()
                        .height(24.dp),
                    barColor = dynamicAccentColor
                )
            }
        }
    }
}
