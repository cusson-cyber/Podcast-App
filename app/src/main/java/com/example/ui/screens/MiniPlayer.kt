package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastEpisode
import com.example.ui.components.PodcastCoverImage
import com.example.ui.theme.*

@Composable
fun MiniPlayer(
    activeEpisode: PodcastEpisode,
    isPlaying: Boolean,
    playbackProgress: Float,
    isLoadingAudio: Boolean,
    onTogglePlayPause: () -> Unit,
    onSkipBackward: () -> Unit,
    onSkipForward: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    onClose: () -> Unit,
    isMinimized: Boolean = false,
    queueCount: Int = 0,
    onOpenQueue: (() -> Unit)? = null,
    isCompleted: Boolean = false,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = if (isMinimized) 0.dp else 6.dp)
            .then(if (isMinimized) Modifier.height(0.dp) else Modifier.heightIn(min = 68.dp))
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    if (dragAmount < -20) {
                        onOpenFullPlayer()
                    }
                }
            }
            .clickable { onOpenFullPlayer() }
            .testTag("mini_player"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                progress = { playbackProgress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = IndustrialPlay,
                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PodcastCoverImage(
                    imageUrl = activeEpisode.creatorAvatar,
                    contentDescription = activeEpisode.title,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Crop,
                    fallbackTitle = activeEpisode.title
                )

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenFullPlayer() }
                        .padding(end = 4.dp)
                        .testTag("mini_player_info")
                ) {
                    Text(
                        text = activeEpisode.title,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = activeEpisode.creatorName.ifBlank { "LydraCast" },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isLoadingAudio) {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp
                        )
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onSkipBackward,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("mini_player_skip_back")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Replay10,
                                contentDescription = "Recuar 10 segundos",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        IconButton(
                            onClick = onTogglePlayPause,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("mini_player_play_pause")
                        ) {
                            AnimatedContent(
                                targetState = isPlaying to isCompleted,
                                transitionSpec = {
                                    fadeIn(animationSpec = tween(250)) togetherWith fadeOut(animationSpec = tween(250))
                                },
                                label = "play_pause_anim"
                            ) { (playing, completed) ->
                                if (!playing && completed) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .shadow(4.dp, CircleShape)
                                            .clip(CircleShape)
                                            .background(IndustrialPlay),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Replay,
                                            contentDescription = "Repetir",
                                            tint = androidx.compose.ui.graphics.Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = if (playing) Icons.Filled.PauseCircle else Icons.Filled.PlayCircle,
                                        contentDescription = if (playing) "Pausar" else "Reproduzir",
                                        tint = IndustrialPlay,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .shadow(4.dp, CircleShape)
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onSkipForward,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("mini_player_skip_forward")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Forward30,
                                contentDescription = "Avançar 30 segundos",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        if (onOpenQueue != null) {
                            IconButton(
                                onClick = onOpenQueue,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("mini_player_queue_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (queueCount > 0) {
                                            Badge(
                                                containerColor = CleanPrimary,
                                                contentColor = androidx.compose.ui.graphics.Color.White
                                            ) {
                                                Text(
                                                    text = if (queueCount > 99) "99+" else queueCount.toString(),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                        contentDescription = "Abrir lista de reprodução",
                                        tint = if (queueCount > 0) CleanPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
