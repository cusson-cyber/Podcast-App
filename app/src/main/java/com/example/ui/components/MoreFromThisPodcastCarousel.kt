package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.*

@Composable
fun MoreFromThisPodcastCarousel(
    currentEpisode: PodcastEpisode,
    allEpisodes: List<PodcastEpisode>,
    waitingListIds: Set<String>,
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onAddToQueue: (PodcastEpisode) -> Unit,
    onRemoveFromQueue: (PodcastEpisode) -> Unit,
    onOpenEpisodeDetail: (PodcastEpisode) -> Unit
) {
    val siblingEpisodes = remember(currentEpisode, allEpisodes) {
        allEpisodes.filter { ep ->
            ep.id != currentEpisode.id &&
                ((currentEpisode.feedUrl.isNotBlank() && ep.feedUrl == currentEpisode.feedUrl) ||
                    (currentEpisode.creatorName.isNotBlank() && ep.creatorName.equals(currentEpisode.creatorName, ignoreCase = true)))
        }.distinctBy { it.id }.take(15)
    }

    if (siblingEpisodes.isEmpty()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Mais deste Podcast",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = CleanTextPrimary
        )

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            items(siblingEpisodes, key = { it.id }) { ep ->
                val isQueued = ep.id in waitingListIds
                Card(
                    modifier = Modifier
                        .width(220.dp)
                        .clickable { onOpenEpisodeDetail(ep) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = CleanSurface),
                    border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.16f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CleanBackground)
                        ) {
                            AsyncImage(
                                model = ep.creatorAvatar.ifBlank { currentEpisode.creatorAvatar },
                                contentDescription = ep.title,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            Surface(
                                onClick = { onPlayEpisode(ep) },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .size(36.dp),
                                shape = CircleShape,
                                color = CleanPrimary,
                                shadowElevation = 4.dp
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Ouvir",
                                        tint = androidx.compose.ui.graphics.Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = ep.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = CleanTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 18.sp
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = ep.fullDuration.ifBlank { "15 min" },
                                style = MaterialTheme.typography.labelSmall,
                                color = CleanTextSecondary
                            )
                            IconButton(
                                onClick = {
                                    if (isQueued) onRemoveFromQueue(ep)
                                    else onAddToQueue(ep)
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (isQueued) Icons.AutoMirrored.Filled.PlaylistAddCheck else Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = if (isQueued) "Na Fila" else "Adicionar à Fila",
                                    tint = if (isQueued) CleanPrimary else CleanTextSecondary,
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
