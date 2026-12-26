package com.example.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.viewmodel.CastViewModel

@Composable
internal fun PlayerTopHeader(
    episode: PodcastEpisode,
    playbackProgress: Float,
    isDockedSplitPane: Boolean,
    isEpisodePlaying: Boolean,
    dynamicAccentColor: Color,
    playerControlSurface: Color,
    playerTextPrimary: Color,
    playerTextSecondary: Color,
    viewModel: CastViewModel,
    context: Context,
    onBack: () -> Unit,
    onEnterCarMode: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onShowCreatorProfile: () -> Unit,
    onOpenToolbarReorder: () -> Unit = {},
    hasInterruptedEpisode: Boolean = false,
    isInterruptedBannerExpanded: Boolean = false,
    onToggleInterruptedBanner: () -> Unit = {}
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isDockedSplitPane) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = dynamicAccentColor.copy(alpha = 0.14f),
                border = BorderStroke(0.5.dp, dynamicAccentColor.copy(alpha = 0.4f)),
                modifier = Modifier.testTag("docked_player_badge")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dynamicAccentColor)
                    )
                    Text(
                        text = "PLAYER",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp,
                        color = dynamicAccentColor
                    )
                }
            }
        } else {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("player_minimize_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(playerControlSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Minimizar",
                        tint = playerTextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isEpisodePlaying) "A REPRODUZIR AGORA" else "PRONTO A REPRODUZIR",
                fontSize = 9.sp,
                color = playerTextSecondary,
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = episode.creatorName,
                fontSize = 11.sp,
                color = dynamicAccentColor,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(
                onClick = onEnterCarMode,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("player_car_mode_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(playerControlSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.DirectionsCar,
                        contentDescription = "Modo Carro",
                        tint = dynamicAccentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            DynamicPlayerNotificationButton(
                hasActiveNotification = hasInterruptedEpisode,
                isNotificationExpanded = isInterruptedBannerExpanded,
                dynamicAccentColor = dynamicAccentColor,
                onToggleNotification = onToggleInterruptedBanner
            )

            var showMoreMenu by remember { mutableStateOf(false) }
            Box {
                IconButton(
                    onClick = { showMoreMenu = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_more_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Mais",
                        tint = playerTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false },
                    containerColor = CleanSurface
                ) {
                    DropdownMenuItem(
                        text = { Text("Histórico de episódios", color = CleanTextPrimary) },
                        onClick = {
                            showMoreMenu = false
                            onNavigateToHistory()
                        },
                        leadingIcon = { Icon(Icons.Filled.History, null, modifier = Modifier.size(18.dp)) }
                    )
                    DropdownMenuItem(
                        text = { Text("Ver perfil do criador", color = CleanTextPrimary) },
                        onClick = {
                            showMoreMenu = false
                            onShowCreatorProfile()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Partilhar episódio", color = CleanTextPrimary) },
                        onClick = {
                            showMoreMenu = false
                            val totalMs = parsePlayerDurationMs(episode.fullDuration)
                            viewModel.shareEpisode(
                                context = context,
                                episode = episode,
                                currentPosMs = (playbackProgress * totalMs).toLong()
                            )
                        },
                        leadingIcon = { Icon(Icons.Default.Share, null, modifier = Modifier.size(18.dp)) }
                    )
                    DropdownMenuItem(
                        text = { Text("Reordenar comandos", color = CleanTextPrimary) },
                        onClick = {
                            showMoreMenu = false
                            onOpenToolbarReorder()
                        },
                        leadingIcon = { Icon(Icons.Default.SwapHoriz, null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("player_menu_reorder_toolbar")
                    )
                    DropdownMenuItem(
                        text = { Text("Reportar episódio", color = CleanTextPrimary) },
                        onClick = {
                            showMoreMenu = false
                            Toast.makeText(context, "Obrigado pelo feedback", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DynamicPlayerNotificationButton(
    hasActiveNotification: Boolean,
    isNotificationExpanded: Boolean,
    dynamicAccentColor: Color,
    onToggleNotification: () -> Unit
) {
    val absorbScale = remember { Animatable(1f) }
    var previousExpanded by remember(hasActiveNotification) { mutableStateOf(isNotificationExpanded) }

    LaunchedEffect(hasActiveNotification, isNotificationExpanded) {
        if (hasActiveNotification && previousExpanded && !isNotificationExpanded) {
            absorbScale.snapTo(1f)
            absorbScale.animateTo(
                targetValue = 1.24f,
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)
            )
            absorbScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
        previousExpanded = isNotificationExpanded
    }

    val infiniteTransition = rememberInfiniteTransition(label = "interrupted_button_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "interrupted_pulse_scale"
    )
    val pulseRingAlpha by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "interrupted_pulse_alpha"
    )

    AnimatedVisibility(
        visible = hasActiveNotification,
        enter = fadeIn(tween(220)) +
            expandHorizontally(expandFrom = Alignment.End) +
            scaleIn(initialScale = 0.75f),
        exit = fadeOut(tween(180)) +
            shrinkHorizontally(shrinkTowards = Alignment.End) +
            scaleOut(targetScale = 0.75f)
    ) {
        val isCollapsed = !isNotificationExpanded
        val activeScale = if (isCollapsed) pulseScale * absorbScale.value else absorbScale.value

        IconButton(
            onClick = onToggleNotification,
            modifier = Modifier
                .size(48.dp)
                .testTag("player_interrupted_dynamic_button")
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .graphicsLayer {
                        scaleX = activeScale
                        scaleY = activeScale
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            if (isCollapsed) {
                                dynamicAccentColor.copy(alpha = 0.24f)
                            } else {
                                dynamicAccentColor.copy(alpha = 0.16f)
                            }
                        )
                        .border(
                            width = if (isCollapsed) 1.5.dp else 1.dp,
                            color = dynamicAccentColor.copy(
                                alpha = if (isCollapsed) pulseRingAlpha else 0.65f
                            ),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = if (isNotificationExpanded) {
                            "Minimizar aviso de episódio anterior"
                        } else {
                            "Expandir aviso de episódio anterior"
                        },
                        tint = dynamicAccentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (isCollapsed) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(2.dp)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(CleanLiveRed)
                            .border(1.dp, CleanSurface, CircleShape)
                    )
                }
            }
        }
    }
}

internal fun parsePlayerDurationMs(fullDuration: String): Long {
    return try {
        val parts = fullDuration.split(":")
        when (parts.size) {
            2 -> parts[0].toLong() * 60000 + parts[1].toLong() * 1000
            3 -> parts[0].toLong() * 3600000 + parts[1].toLong() * 60000 + parts[2].toLong() * 1000
            else -> 900000L
        }
    } catch (_: Exception) {
        900000L
    }
}
