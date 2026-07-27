package com.example.ui.screens.podcast.components

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.*
import com.example.data.database.PodcastEpisode
import com.example.ui.screens.CircularProgressKnob

@Composable
fun FeedPageItem(
    episode: PodcastEpisode,
    isCurrentlyPlaying: Boolean,
    progress: Float,
    isLoading: Boolean = false,
    selectedLanguages: Set<String> = emptySet(),
    onToggleLanguage: (String) -> Unit = {},
    onPlayPauseToggle: () -> Unit,
    onLikeClick: () -> Unit,
    onShareClick: () -> Unit,
    onSummaryClick: () -> Unit,
    onSaveClick: () -> Unit,
    onListenFullClick: () -> Unit,
    onSkipForward10s: () -> Unit,
    onSkipBackward10s: () -> Unit,
    onRemoveClick: () -> Unit,
    onCreatorClick: (PodcastEpisode) -> Unit = {},
    onSeek: (Float) -> Unit,
    onPlayToPlayer: () -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanBackground)
    ) {
        val screenHeight = maxHeight
        val isShortScreen = screenHeight < 720.dp
        val isVeryShortScreen = screenHeight < 640.dp
        var isDescriptionExpanded by remember { mutableStateOf(false) }

        val artworkSize = when {
            isVeryShortScreen -> 110.dp
            isShortScreen -> 140.dp
            else -> 180.dp
        }

        val topPadding = when {
            isVeryShortScreen -> 90.dp
            isShortScreen -> 100.dp
            else -> 115.dp
        }

        val bottomPadding = when {
            isVeryShortScreen -> 100.dp
            isShortScreen -> 110.dp
            else -> 130.dp
        }

        val contentSpacing = when {
            isVeryShortScreen -> 6.dp
            isShortScreen -> 10.dp
            else -> 14.dp
        }

        // Decorative clean grid background line representation
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val lineDistance = 80.dp.toPx()
                    var x = 0f
                    while (x < size.width) {
                        drawLine(
                            color = CleanOutline.copy(alpha = 0.08f),
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 1f
                        )
                        x += lineDistance
                    }
                    var y = 0f
                    while (y < size.height) {
                        drawLine(
                            color = CleanOutline.copy(alpha = 0.08f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1f
                        )
                        y += lineDistance
                    }
                }
        )

        // Center Content Area: Artwork and visualizer
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topPadding, bottom = bottomPadding), // Adaptive top & bottom padding to dynamically leave space
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Topic tag at the top
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(CleanPurpleContainer)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(CleanPrimary)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = episode.topic,
                        color = CleanTextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(contentSpacing))

            // Minimalist Rounded Art Frame (adaptive sizing)
            Box(
                modifier = Modifier
                    .size(artworkSize)
                    .clip(RoundedCornerShape(28.dp))
                    .border(4.dp, CleanSurface, RoundedCornerShape(28.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(CleanPrimary, CleanSecondary)
                        )
                    )
                    .clickable { onCreatorClick(episode) },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = episode.creatorAvatar,
                    contentDescription = "Podcast avatar",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )

                // Quote overlay to give that custom design feel
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(0.35f))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "“",
                            color = Color.White.copy(0.8f),
                            fontSize = if (isVeryShortScreen) 24.sp else 32.sp,
                            fontWeight = FontWeight.Light
                        )
                        Text(
                            text = episode.title,
                            color = Color.White,
                            fontSize = if (isVeryShortScreen) 9.sp else 11.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            lineHeight = if (isVeryShortScreen) 11.sp else 14.sp,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(contentSpacing))

            // Author details clickable to open Creator Profile
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onCreatorClick(episode) }
                    .padding(horizontal = 10.dp, vertical = 2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = episode.creatorName,
                        color = CleanTextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isVeryShortScreen) 13.sp else 15.sp
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Filled.OpenInNew,
                        contentDescription = "Ver perfil",
                        tint = CleanPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = "Duração: ${episode.fullDuration} • Ver todos os episódios ›",
                    color = CleanPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (isVeryShortScreen) 9.sp else 10.sp
                )
            }

            Spacer(modifier = Modifier.height(contentSpacing))

            // Playback Controls Row (Play/Pause, Skip Backward 10s, Skip Forward 10s)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.padding(bottom = 2.dp)
            ) {
                // Rewind 10s button
                IconButton(
                    onClick = onSkipBackward10s,
                    modifier = Modifier
                        .size(if (isVeryShortScreen) 38.dp else 46.dp)
                        .clip(CircleShape)
                        .background(CleanSurface)
                        .testTag("feed_rewind_10s")
                ) {
                    Icon(
                        Icons.Filled.Replay10,
                        contentDescription = "Recuar 10 segundos",
                        tint = CleanPrimary,
                        modifier = Modifier.size(if (isVeryShortScreen) 20.dp else 24.dp)
                    )
                }

                // Play / Pause button
                CircularProgressKnob(
                    progress = progress,
                    onProgressChange = onSeek,
                    modifier = Modifier
                        .size(if (isVeryShortScreen) 70.dp else 88.dp)
                ) {
                    IconButton(
                        onClick = onPlayPauseToggle,
                        modifier = Modifier
                            .size(if (isVeryShortScreen) 50.dp else 60.dp)
                            .clip(CircleShape)
                            .background(CleanPrimary)
                            .testTag("feed_play_pause")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            AnimatedContent(
                                targetState = isCurrentlyPlaying,
                                transitionSpec = {
                                    fadeIn(animationSpec = tween(300)) togetherWith fadeOut(animationSpec = tween(300))
                                },
                                label = "play_pause_anim"
                            ) { playing ->
                                Icon(
                                    if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = "Tocar/Pausar",
                                    tint = Color.White,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }

                // Forward 10s button
                IconButton(
                    onClick = onSkipForward10s,
                    modifier = Modifier
                        .size(if (isVeryShortScreen) 38.dp else 46.dp)
                        .clip(CircleShape)
                        .background(CleanSurface)
                        .testTag("feed_forward_10s")
                ) {
                    Icon(
                        Icons.Filled.Forward10,
                        contentDescription = "Avançar 10 segundos",
                        tint = CleanPrimary,
                        modifier = Modifier.size(if (isVeryShortScreen) 20.dp else 24.dp)
                    )
                }
            }

            // Interactive action buttons row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onSummaryClick, modifier = Modifier.size(40.dp).testTag("feed_action_summary")) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = "Resumo IA", tint = CleanPrimary)
                }
                IconButton(onClick = onLikeClick, modifier = Modifier.size(40.dp).testTag("feed_action_like")) {
                    Icon(Icons.Filled.FavoriteBorder, contentDescription = "Curtir", tint = CleanPrimary)
                }
                IconButton(onClick = onShareClick, modifier = Modifier.size(40.dp).testTag("feed_action_share")) {
                    Icon(Icons.Filled.Share, contentDescription = "Compartilhar", tint = CleanPrimary)
                }
                IconButton(onClick = onPlayToPlayer, modifier = Modifier.size(40.dp).testTag("feed_action_play_to_player")) {
                    Icon(Icons.Filled.PlayCircleOutline, contentDescription = "Enviar ao Player", tint = CleanPrimary)
                }
            }

        }

        // Floating Right-Side Overlay Action Bar (TikTok / Reels style overlay)
        val context = LocalContext.current
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp)
                .background(CleanSurface.copy(alpha = 0.92f), RoundedCornerShape(24.dp))
                .padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
        }

        // Footer Actions (Description + Scrubber + Language)
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = if (isVeryShortScreen) 2.dp else 6.dp)
        ) {
            // Expandable episode description snippet
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isDescriptionExpanded = !isDescriptionExpanded }
                    .background(CleanSurface.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                    .padding(8.dp)
            ) {
                Text(
                    text = episode.description,
                    color = CleanTextPrimary,
                    fontSize = if (isVeryShortScreen) 9.sp else 11.sp,
                    maxLines = if (isDescriptionExpanded) 8 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isDescriptionExpanded) "Mostrar menos" else "Mais informações...",
                    color = CleanPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Language Selector Bar placed at bottom of Para Você
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Idioma:", fontSize = 9.sp, color = CleanTextSecondary, fontWeight = FontWeight.Bold)
                    listOf("Português", "Inglês", "Francês").forEach { lang ->
                        val isLangSelected = selectedLanguages.contains(lang)
                        FilterChip(
                            selected = isLangSelected,
                            onClick = { onToggleLanguage(lang) },
                            label = { Text(lang, fontSize = 9.sp, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CleanGold,
                                selectedLabelColor = Color.White,
                                containerColor = CleanSurface.copy(alpha = 0.85f),
                                labelColor = CleanTextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isLangSelected,
                                borderColor = CleanOutline.copy(alpha = 0.15f),
                                selectedBorderColor = CleanGold
                            ),
                            modifier = Modifier.height(24.dp)
                        )
                    }
                }
            }
        }
    }
}
