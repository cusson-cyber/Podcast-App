package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.player.InterruptedEpisodeState
import com.example.core.player.PlaybackHandoffPlanner
import com.example.ui.theme.*

@Composable
fun QueuedBadge(
    modifier: Modifier = Modifier,
    text: String = "Na Fila"
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = CleanPrimary.copy(alpha = 0.14f),
        border = BorderStroke(0.5.dp, CleanPrimary.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.PlaylistAddCheck,
                contentDescription = null,
                tint = CleanPrimary,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = text,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = CleanPrimary
            )
        }
    }
}

@Composable
fun EpisodeQuickActionMenuButton(
    episodeId: String,
    isQueued: Boolean,
    onPlayNow: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onRemoveFromQueue: (() -> Unit)? = null,
    tint: Color = CleanTextSecondary,
    modifier: Modifier = Modifier,
    extraMenuItems: (@Composable (dismiss: () -> Unit) -> Unit)? = null
) {
    var expanded by remember(episodeId) { mutableStateOf(false) }

    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier
                .size(48.dp)
                .testTag("episode_quick_actions_$episodeId")
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = "Ações do episódio",
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = CleanSurface
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        text = "Reproduzir Agora",
                        color = CleanTextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                },
                leadingIcon = {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = CleanPrimary)
                },
                onClick = {
                    expanded = false
                    onPlayNow()
                },
                modifier = Modifier.testTag("action_play_now_$episodeId")
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = "Reproduzir a Seguir",
                        color = CleanTextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                },
                leadingIcon = {
                    Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null, tint = CleanPrimary)
                },
                onClick = {
                    expanded = false
                    onPlayNext()
                },
                modifier = Modifier.testTag("action_play_next_$episodeId")
            )
            if (isQueued && onRemoveFromQueue != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Remover da Lista de Reprodução",
                            color = CleanLiveRed,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = CleanLiveRed)
                    },
                    onClick = {
                        expanded = false
                        onRemoveFromQueue()
                    },
                    modifier = Modifier.testTag("action_remove_queue_$episodeId")
                )
            } else {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Adicionar à Lista de Reprodução",
                            color = CleanTextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, tint = CleanPrimary)
                    },
                    onClick = {
                        expanded = false
                        onAddToQueue()
                    },
                    modifier = Modifier.testTag("action_add_queue_$episodeId")
                )
            }
            extraMenuItems?.invoke { expanded = false }
        }
    }
}

@Composable
fun ReturnToCurrentEpisodeBanner(
    interrupted: InterruptedEpisodeState,
    onReturn: () -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
    containerColor: Color = CleanPrimary.copy(alpha = 0.12f),
    borderColor: Color = CleanPrimary.copy(alpha = 0.35f),
    shadowElevation: Dp = 0.dp
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("return_to_interrupted_banner"),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = shadowElevation
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = if (onDismiss != null) 4.dp else 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Undo,
                contentDescription = null,
                tint = CleanPrimary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "A reproduzir episódio anterior",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = CleanPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${interrupted.episode.title} • ${PlaybackHandoffPlanner.formatPlaybackTime(interrupted.positionMs)}",
                    fontSize = 12.sp,
                    color = CleanTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onReturn,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CleanPrimary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("return_to_interrupted_button")
            ) {
                Text(
                    text = "Regressar",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("dismiss_interrupted_banner_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = "Minimizar notificação",
                        tint = CleanTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
