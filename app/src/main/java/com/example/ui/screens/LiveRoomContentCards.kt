package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FrontHand
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.database.Participant
import com.example.data.database.PodcastEpisode
import com.example.data.database.RadioStation
import com.example.ui.theme.*

@Composable
internal fun DetailedCoListeningModule(
    viewerCount: Int,
    currentRadio: RadioStation?,
    activeEpisode: PodcastEpisode?,
    progress: Float
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = CleanSurface),
        border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CleanOutline.copy(0.15f))
                ) {
                    val imageUrl = currentRadio?.imageUrl ?: activeEpisode?.creatorAvatar ?: ""
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = currentRadio?.name ?: activeEpisode?.title ?: "Sala de Conversa",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = CleanTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (currentRadio != null) "Emissão em Direto" else activeEpisode?.creatorName ?: "LydraCast Live",
                        style = MaterialTheme.typography.bodySmall,
                        color = CleanPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Icon(Icons.Default.Podcasts, null, tint = CleanPrimary.copy(0.5f))
            }

            Spacer(Modifier.height(16.dp))

            if (currentRadio == null && activeEpisode != null) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                    color = CleanPrimary,
                    trackColor = CleanOutline.copy(0.2f)
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(20) { i ->
                        val anim = rememberInfiniteTransition(label = "wave_$i").animateFloat(
                            initialValue = 0.25f, targetValue = 1f,
                            animationSpec = infiniteRepeatable(tween(420 + i * 45), RepeatMode.Reverse),
                            label = "waveVal_$i"
                        )
                        Box(
                            Modifier
                                .weight(1f)
                                .height(12.dp * anim.value)
                                .background(CleanPrimary.copy(alpha = 0.35f + (anim.value * 0.45f)), CircleShape)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = when {
                    viewerCount <= 1 -> "És o primeiro na sala agora"
                    else -> "$viewerCount pessoas a participar em tempo real"
                },
                style = MaterialTheme.typography.labelSmall,
                color = CleanTextSecondary,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
internal fun SpeakerAvatar(participant: Participant) {
    val infiniteTransition = rememberInfiniteTransition(label = "speaker_${participant.id}")
    val ringAlpha by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1000), RepeatMode.Reverse),
        label = "ring_${participant.id}"
    )

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(80.dp), contentAlignment = Alignment.Center) {
            if (participant.isSpeaking) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawCircle(
                                color = CleanPrimary,
                                radius = size.minDimension / 2f + (6.dp.toPx() * ringAlpha),
                                alpha = 1f - ringAlpha,
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                )
            }
            Box(
                modifier = Modifier
                    .size(66.dp)
                    .clip(CircleShape)
                    .background(CleanSurface)
                    .border(
                        width = if (participant.isSpeaking) 2.dp else 1.dp,
                        color = if (participant.isSpeaking) CleanPrimary else CleanOutline.copy(0.3f),
                        shape = CircleShape
                    )
            ) {
                AsyncImage(
                    model = participant.avatarUrl,
                    contentDescription = participant.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            if (participant.isHost) {
                Surface(
                    modifier = Modifier.align(Alignment.BottomEnd).offset(x = (-4).dp, y = (-4).dp),
                    shape = CircleShape,
                    color = CleanPrimary,
                    shadowElevation = 4.dp
                ) {
                    Text("HOST", color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp), fontSize = 8.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = participant.name.split(" ").first(),
            style = MaterialTheme.typography.labelMedium,
            color = CleanTextPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun ListenerAvatar(participant: Participant) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(54.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(CleanSurface)
                    .border(1.dp, CleanOutline.copy(0.2f), CircleShape)
            ) {
                AsyncImage(
                    model = participant.avatarUrl,
                    contentDescription = participant.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            if (participant.handRaised) {
                Icon(
                    imageVector = Icons.Default.FrontHand,
                    contentDescription = "Mão levantada",
                    tint = CleanPrimary,
                    modifier = Modifier.align(Alignment.TopEnd).size(16.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = participant.name.split(" ").first(),
            style = MaterialTheme.typography.labelSmall,
            color = CleanTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
