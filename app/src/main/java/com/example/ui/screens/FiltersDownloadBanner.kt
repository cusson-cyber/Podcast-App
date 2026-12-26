package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.LiveRoom
import com.example.data.database.PodcastEpisode
import com.example.data.repository.DownloadManager
import com.example.ui.theme.*

@Composable
internal fun FiltersLiveAndResumeCards(
    activeLiveRoom: LiveRoom?,
    lastEpisode: PodcastEpisode?,
    isDark: Boolean,
    cardColor: Color,
    borderColor: Color,
    cardElevation: Dp,
    onNavigateToLiveRoom: () -> Unit,
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onNavigateToRadios: () -> Unit = onNavigateToLiveRoom,
    radiosCount: Int = 0,
    activeRoomsCount: Int = 0,
    playingRadioName: String? = null
) {
    val effectiveRoomsCount = when {
        activeRoomsCount > 0 -> activeRoomsCount
        activeLiveRoom != null && activeLiveRoom.isStreaming -> 1
        else -> 0
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FiltersRadioEntryCard(
                isDark = isDark,
                radiosCount = radiosCount,
                playingRadioName = playingRadioName,
                onClick = onNavigateToRadios,
                modifier = Modifier.weight(1f)
            )
            FiltersLiveRoomsEntryCard(
                isDark = isDark,
                activeLiveRoom = activeLiveRoom,
                activeRoomsCount = effectiveRoomsCount,
                onClick = onNavigateToLiveRoom,
                modifier = Modifier.weight(1f)
            )
        }

        lastEpisode?.let { ep ->
            ResumeCard(
                lastEpisode = ep,
                isDark = isDark,
                surfaceColor = cardColor,
                borderColor = borderColor,
                elevation = cardElevation,
                onResumeClick = { onPlayEpisode(ep) }
            )
        }
    }
}

@Composable
private fun FiltersRadioEntryCard(
    isDark: Boolean,
    radiosCount: Int,
    playingRadioName: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = CleanPrimary
    val isRadioPlaying = !playingRadioName.isNullOrBlank()
    val subtitle = when {
        isRadioPlaying -> "A ouvir: $playingRadioName"
        radiosCount > 0 -> "$radiosCount estações em direto"
        else -> "Sintonize agora"
    }

    val bgBrush = Brush.linearGradient(
        colors = if (isDark) {
            listOf(accent.copy(alpha = 0.22f), CleanSurface)
        } else {
            listOf(accent.copy(alpha = 0.13f), Color.White)
        }
    )

    Surface(
        modifier = modifier
            .heightIn(min = 112.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("filters_radios_card"),
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = if (isRadioPlaying) 1.25.dp else 0.8.dp,
            color = if (isRadioPlaying) accent.copy(alpha = 0.65f) else accent.copy(alpha = 0.24f)
        ),
        shadowElevation = if (isDark) 0.dp else 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(bgBrush)
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Radio,
                        contentDescription = "Rádios",
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (isRadioPlaying) {
                    FiltersPulseStatusPill(label = "NO AR", color = accent)
                } else {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = accent.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "FM",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.8.sp,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Rádios",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        color = CleanTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = if (isRadioPlaying) accent else CleanTextSecondary,
                        fontWeight = if (isRadioPlaying) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = accent.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun FiltersLiveRoomsEntryCard(
    isDark: Boolean,
    activeLiveRoom: LiveRoom?,
    activeRoomsCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = CleanLiveRed
    val hasActive = activeRoomsCount > 0 || (activeLiveRoom != null && activeLiveRoom.isStreaming)
    val subtitle = when {
        activeRoomsCount > 1 -> "$activeRoomsCount salas no ar"
        activeRoomsCount == 1 && !activeLiveRoom?.title.isNullOrBlank() -> activeLiveRoom?.title.orEmpty()
        activeRoomsCount == 1 -> "1 sala aberta agora"
        else -> "Criar ou participar"
    }

    val bgBrush = Brush.linearGradient(
        colors = if (isDark) {
            listOf(accent.copy(alpha = 0.22f), CleanSurface)
        } else {
            listOf(accent.copy(alpha = 0.11f), Color.White)
        }
    )

    Surface(
        modifier = modifier
            .heightIn(min = 112.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("filters_live_rooms_card"),
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = if (hasActive) 1.25.dp else 0.8.dp,
            color = if (hasActive) accent.copy(alpha = 0.65f) else accent.copy(alpha = 0.24f)
        ),
        shadowElevation = if (isDark) 0.dp else 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(bgBrush)
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Groups,
                        contentDescription = "Salas ao Vivo",
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (hasActive) {
                    FiltersPulseStatusPill(label = "$activeRoomsCount LIVE", color = accent)
                } else {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = accent.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "LIVE",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.8.sp,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Salas ao Vivo",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        color = CleanTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = if (hasActive) accent else CleanTextSecondary,
                        fontWeight = if (hasActive) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = accent.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun FiltersPulseStatusPill(label: String, color: Color) {
    val infiniteTransition = rememberInfiniteTransition(label = "filters_live_pill")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "pulse"
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(0.5.dp, color.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .graphicsLayer { scaleX = pulse; scaleY = pulse }
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = label,
                fontSize = 8.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.6.sp,
                color = color
            )
        }
    }
}

@Composable
internal fun DownloadsStorageSummaryBanner(
    totalBytes: Long,
    episodeCount: Int,
    maxPerChannel: Int,
    autoDeleteCompleted: Boolean,
    onManageClick: () -> Unit
) {
    val sizeText = DownloadManager.formatStorageSize(totalBytes)
    val channelRuleText = if (maxPerChannel > 0) "Últimos $maxPerChannel/canal" else "Sem limite/canal"
    val autoCleanText = if (autoDeleteCompleted) "Auto-limpeza ativa" else "Manter concluídos"

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = CleanSurface,
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.16f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(CleanPrimary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Storage,
                    contentDescription = null,
                    tint = CleanPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$sizeText · $episodeCount episódio(s)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = CleanTextPrimary
                )
                Text(
                    text = "$channelRuleText · $autoCleanText",
                    fontSize = 11.sp,
                    color = CleanTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            FilledTonalButton(
                onClick = onManageClick,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("downloads_manage_storage_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Gerir", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
