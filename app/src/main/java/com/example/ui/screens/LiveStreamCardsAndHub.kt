package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.database.LiveRoom
import com.example.ui.theme.*

@Composable
internal fun LiveRoomsPulseIndicator(
    label: String,
    color: Color = CleanLiveRed,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "live_rooms_pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "pulse"
    )
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(0.5.dp, color.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .graphicsLayer { scaleX = pulse; scaleY = pulse }
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.6.sp,
                color = color
            )
        }
    }
}

@Composable
fun CreationHubSection(onStartRoom: (String) -> Unit) {
    val accent = CleanLiveRed
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("live_rooms_creation_hub"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = CleanSurface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(accent.copy(alpha = 0.14f), CleanSurface)
                    )
                )
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Abrir o seu palco",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = CleanTextPrimary
                    )
                    Text(
                        text = "Escolha o formato e comece a conversar em direto.",
                        fontSize = 12.sp,
                        color = CleanTextSecondary
                    )
                }
                LiveRoomsPulseIndicator(label = "ESTÚDIO", color = accent)
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CreationModeButton(
                    icon = Icons.Default.Mic,
                    label = "Apenas Voz",
                    subtitle = "Debate livre",
                    color = CleanLiveRed,
                    modifier = Modifier.weight(1f).testTag("create_room_voice_btn"),
                    onClick = { onStartRoom("voice") }
                )
                CreationModeButton(
                    icon = Icons.Default.Podcasts,
                    label = "Podcast",
                    subtitle = "Ouvir juntos",
                    color = CleanPrimary,
                    modifier = Modifier.weight(1f).testTag("create_room_podcast_btn"),
                    onClick = { onStartRoom("podcast") }
                )
                CreationModeButton(
                    icon = Icons.Default.Radio,
                    label = "Transmissão",
                    subtitle = "Emissão",
                    color = IndustrialPlaylist,
                    modifier = Modifier.weight(1f).testTag("create_room_radio_btn"),
                    onClick = { onStartRoom("radio") }
                )
            }
        }
    }
}

@Composable
fun CreationModeButton(
    icon: ImageVector,
    label: String,
    subtitle: String = "",
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .heightIn(min = 96.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        color = color.copy(alpha = 0.11f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                color = CleanTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 9.sp,
                    color = color,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun LiveHubRoomCard(room: LiveRoom, onJoin: () -> Unit) {
    val accent = if (room.isStreaming) CleanLiveRed else CleanPrimary
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clickable(onClick = onJoin)
            .testTag("live_hub_room_card_${room.id}"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = CleanSurface),
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.28f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CleanPrimary.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = room.category.ifBlank { "Geral" }.uppercase(),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.6.sp,
                            color = CleanPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (room.isStreaming) {
                        LiveRoomsPulseIndicator(
                            label = if (room.viewerCount > 0) "${room.viewerCount} NO AR" else "NO AR",
                            color = CleanLiveRed
                        )
                    }
                }
                val modeIcon = when (room.contentType) {
                    "radio" -> Icons.Default.Radio
                    "podcast" -> Icons.Default.Podcasts
                    else -> Icons.Default.Mic
                }
                Icon(
                    imageVector = modeIcon,
                    contentDescription = null,
                    tint = CleanTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Groups,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = room.title.ifBlank { "Sala ao Vivo" },
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = CleanTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Anfitrião: ${room.hostName.ifBlank { "Comunidade" }}",
                        fontSize = 12.sp,
                        color = CleanTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!room.currentContentUrl.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    color = CleanBackground.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = CleanPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Áudio partilhado em direto",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CleanTextPrimary.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((-8).dp)
                ) {
                    room.speakers.take(4).forEach { speaker ->
                        AsyncImage(
                            model = speaker.avatarUrl,
                            contentDescription = speaker.name,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .border(2.dp, CleanSurface, CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    }
                    if (room.speakers.size > 4) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(CleanOutline)
                                .border(2.dp, CleanSurface, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "+${room.speakers.size - 4}",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                color = CleanTextPrimary
                            )
                        }
                    }
                    if (room.speakers.isEmpty()) {
                        Text(
                            text = "Sala aberta para entrar",
                            fontSize = 11.sp,
                            color = CleanTextSecondary,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }

                Button(
                    onClick = onJoin,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Entrar", fontSize = 13.sp, fontWeight = FontWeight.Black, color = Color.White)
                }
            }
        }
    }
}

@Composable
internal fun LiveRoomsEmptyState(
    hasFilter: Boolean,
    onClearFilter: () -> Unit,
    onCreateRoom: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        shape = RoundedCornerShape(22.dp),
        color = CleanSurface,
        border = BorderStroke(0.8.dp, CleanOutline.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(CleanLiveRed.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Groups,
                    contentDescription = null,
                    tint = CleanLiveRed,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = if (hasFilter) "Nenhuma sala nesta categoria" else "Nenhuma sala ao vivo agora",
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = CleanTextPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (hasFilter) {
                    "Experimente outra categoria ou abra uma sala agora."
                } else {
                    "Seja o primeiro a iniciar uma conversa de áudio em direto."
                },
                fontSize = 12.sp,
                color = CleanTextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasFilter) {
                    OutlinedButton(
                        onClick = onClearFilter,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Ver todas", color = CleanTextPrimary, fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    onClick = onCreateRoom,
                    colors = ButtonDefaults.buttonColors(containerColor = CleanLiveRed),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Criar sala", fontWeight = FontWeight.Black, color = Color.White)
                }
            }
        }
    }
}
