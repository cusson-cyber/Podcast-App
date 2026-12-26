package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.database.RadioStationEntity
import com.example.ui.theme.*

@Composable
internal fun RadioOnAirBadge(
    label: String = "NO AR",
    color: Color = CleanPrimary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = CleanSurface.copy(alpha = 0.92f),
        border = BorderStroke(0.5.dp, color.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp,
                color = color,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RadioLinearSignalBar(
    isPlaying: Boolean,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    val trackColor = CleanOutline.copy(alpha = 0.18f)
    if (isLoading) {
        LinearProgressIndicator(
            modifier = modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .testTag("radio_hero_signal_bar"),
            color = CleanPrimary,
            trackColor = trackColor
        )
    } else {
        val transition = rememberInfiniteTransition(label = "signal_level")
        val sweep by transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "signal_sweep"
        )
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(3.dp)
                .testTag("radio_hero_signal_bar"),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val segments = 12
            val activeSegments = if (isPlaying) (segments * sweep).toInt().coerceIn(2, segments) else 1
            for (i in 0 until segments) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(if (i < activeSegments) CleanPrimary else trackColor)
                )
            }
        }
    }
}

@Composable
internal fun RadioNowPlayingHero(
    radio: RadioStationEntity?,
    fallbackTitle: String,
    isPlaying: Boolean,
    isLoading: Boolean,
    onTogglePlayPause: () -> Unit,
    onToggleSubscribe: (() -> Unit)? = null,
    onOpenDetails: (() -> Unit)?
) {
    val borderColor = if (isPlaying) CleanPrimary.copy(alpha = 0.55f) else CleanOutline.copy(alpha = 0.25f)
    val statusLabel = when {
        isLoading -> "A LIGAR"
        isPlaying -> "EM DIRETO"
        else -> "PAUSADO"
    }
    val statusColor = if (isPlaying || isLoading) CleanPrimary else CleanTextSecondary

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (onOpenDetails != null) Modifier.clickable(onClick = onOpenDetails) else Modifier
            )
            .testTag("radio_now_playing_hero"),
        shape = RoundedCornerShape(16.dp),
        color = CleanSurface,
        border = BorderStroke(0.5.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CleanBackground)
                        .border(0.5.dp, CleanOutline.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (radio?.imageUrl?.isNotBlank() == true) {
                        AsyncImage(
                            model = radio.imageUrl,
                            contentDescription = radio.name,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Radio,
                            contentDescription = null,
                            tint = CleanPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = statusLabel,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp,
                            color = statusColor,
                            maxLines = 1
                        )
                        Text(
                            text = "• LIVE",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp,
                            color = CleanTextSecondary,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = radio?.name ?: fallbackTitle,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        color = CleanTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = radio?.let { "${it.region} · ${it.category}" } ?: "Stream de áudio em direto",
                        fontSize = 11.sp,
                        color = CleanTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (radio != null && onToggleSubscribe != null) {
                        IconButton(
                            onClick = onToggleSubscribe,
                            modifier = Modifier.size(48.dp).testTag("radio_hero_fav_button")
                        ) {
                            Icon(
                                imageVector = if (radio.isSubscribed) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = if (radio.isSubscribed) "Remover dos favoritos" else "Guardar rádio",
                                tint = if (radio.isSubscribed) CleanPrimary else CleanTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier.size(48.dp).testTag("radio_hero_play_pause_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(CleanPrimary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pausar rádio" else "Reproduzir rádio",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            RadioLinearSignalBar(
                isPlaying = isPlaying,
                isLoading = isLoading
            )
        }
    }
}

@Composable
internal fun FeaturedRadiosCarousel(
    radios: List<RadioStationEntity>,
    activeAudioUrl: String?,
    isPlaying: Boolean,
    onDetails: (RadioStationEntity) -> Unit,
    onPlayToggle: (RadioStationEntity) -> Unit
) {
    if (radios.isEmpty()) return
    Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp)) {
        Text(
            text = "EM DESTAQUE",
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.2.sp,
            color = CleanTextSecondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(radios.take(6), key = { "feat_${it.id}" }) { radio ->
                val isActive = activeAudioUrl == radio.streamUrl
                val isRadioPlaying = isActive && isPlaying
                Surface(
                    modifier = Modifier
                        .width(220.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onDetails(radio) },
                    shape = RoundedCornerShape(14.dp),
                    color = CleanSurface,
                    border = BorderStroke(
                        width = if (isActive) 1.dp else 0.5.dp,
                        color = if (isActive) CleanPrimary else CleanOutline.copy(alpha = 0.25f)
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AsyncImage(
                            model = radio.imageUrl,
                            contentDescription = radio.name,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(0.5.dp, CleanOutline.copy(alpha = 0.2f), RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = radio.region.uppercase(),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                                color = CleanPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = radio.name,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = radio.category,
                                fontSize = 10.sp,
                                color = CleanTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onPlayToggle(radio) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (isRadioPlaying) CleanPrimary else CleanBackground)
                                    .border(
                                        0.5.dp,
                                        if (isRadioPlaying) CleanPrimary else CleanOutline.copy(alpha = 0.3f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isRadioPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isRadioPlaying) "Pausar ${radio.name}" else "Ouvir ${radio.name}",
                                    tint = if (isRadioPlaying) Color.White else CleanTextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
