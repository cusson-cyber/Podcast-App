package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.IndustrialAI
import com.example.ui.theme.IndustrialPlay
import com.example.ui.viewmodel.MagicMixCreatedSummary

@Composable
fun MagicMixCreatedResultCard(
    summary: MagicMixCreatedSummary,
    waitingListIds: Set<String> = emptySet(),
    onPlayMix: () -> Unit,
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onAddToQueue: (PodcastEpisode) -> Unit,
    onOpenChannel: (PodcastChannel) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CleanBackground,
        border = BorderStroke(1.dp, IndustrialPlay.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("magic_mix_created_summary_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summary.mixTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = CleanTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${summary.episodes.size} episódios · Apple Podcasts${if (summary.usedAi) " + Gemini IA" else ""}",
                        fontSize = 11.sp,
                        color = IndustrialPlay
                    )
                }
                Button(
                    onClick = onPlayMix,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("magic_mix_play_created_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = IndustrialPlay),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Ouvir Mix", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
                }
            }

            if (summary.suggestedShows.isNotEmpty()) {
                AppleShowSuggestionsRow(
                    title = "Programas sugeridos (Apple Podcasts)",
                    shows = summary.suggestedShows,
                    onOpenChannel = onOpenChannel
                )
            }

            summary.episodes.take(4).forEach { episode ->
                AppleEpisodeSuggestionRow(
                    episode = episode,
                    isQueued = episode.id in waitingListIds,
                    onPlay = { onPlayEpisode(episode) },
                    onAddToQueue = { onAddToQueue(episode) }
                )
            }
        }
    }
}

@Composable
fun AssistantAppleResultsSection(
    shows: List<PodcastChannel>,
    episodes: List<PodcastEpisode>,
    suggestedMixTitle: String,
    waitingListIds: Set<String> = emptySet(),
    onSaveAsMagicMix: () -> Unit,
    onOpenChannel: (PodcastChannel) -> Unit,
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onAddToQueue: (PodcastEpisode) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (episodes.isNotEmpty()) {
            OutlinedButton(
                onClick = onSaveAsMagicMix,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("assistant_save_magic_mix_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, IndustrialAI.copy(alpha = 0.5f))
            ) {
                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp), tint = IndustrialAI)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Guardar \"${suggestedMixTitle.ifBlank { "Sugestões" }}\" como Magic Mix",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = CleanTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (shows.isNotEmpty()) {
            AppleShowSuggestionsRow(
                title = "Programas Apple recomendados",
                shows = shows,
                onOpenChannel = onOpenChannel
            )
        }

        if (episodes.isNotEmpty()) {
            Text(
                text = "Episódios encontrados (${episodes.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = CleanTextSecondary
            )
            episodes.take(6).forEach { episode ->
                AppleEpisodeSuggestionRow(
                    episode = episode,
                    isQueued = episode.id in waitingListIds,
                    onPlay = { onPlayEpisode(episode) },
                    onAddToQueue = { onAddToQueue(episode) }
                )
            }
        }
    }
}

@Composable
fun AppleShowSuggestionsRow(
    title: String,
    shows: List<PodcastChannel>,
    onOpenChannel: (PodcastChannel) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = CleanTextSecondary
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(shows, key = { "apple_show_${it.feedUrl}_${it.channelId}_${it.title}" }) { show ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CleanSurface,
                    border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .width(156.dp)
                        .heightIn(min = 64.dp)
                        .clickable { onOpenChannel(show) }
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppleArtworkThumb(imageUrl = show.displayImageUrl, sizeDp = 44)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = show.title,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = CleanTextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = show.category,
                                fontSize = 10.sp,
                                color = CleanTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppleEpisodeSuggestionRow(
    episode: PodcastEpisode,
    isQueued: Boolean = false,
    onPlay: () -> Unit,
    onAddToQueue: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CleanSurface,
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.14f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppleArtworkThumb(imageUrl = episode.creatorAvatar, sizeDp = 44)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = episode.title,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = CleanTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${episode.creatorName} · ${episode.fullDuration}",
                    fontSize = 11.sp,
                    color = CleanTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onAddToQueue,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (isQueued) Icons.Default.Check else Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = if (isQueued) "Na fila" else "Adicionar à fila",
                    tint = if (isQueued) IndustrialPlay else CleanTextSecondary
                )
            }
            IconButton(
                onClick = onPlay,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(CleanPrimary.copy(alpha = 0.12f))
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Reproduzir episódio",
                    tint = CleanPrimary
                )
            }
        }
    }
}

@Composable
private fun AppleArtworkThumb(imageUrl: String, sizeDp: Int) {
    if (imageUrl.isNotBlank()) {
        AsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(CleanBackground)
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(CleanPrimary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Podcasts,
                contentDescription = null,
                tint = CleanPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
