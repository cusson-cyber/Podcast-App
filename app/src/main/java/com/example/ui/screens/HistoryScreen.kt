package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    episodes: List<PodcastEpisode>,
    waitingListIds: Set<String> = emptySet(),
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onPlayNext: (PodcastEpisode) -> Unit = {},
    onAddToQueue: (PodcastEpisode) -> Unit = {},
    onRemoveFromQueue: (PodcastEpisode) -> Unit = {},
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Histórico", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Voltar",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CleanBackground,
                    titleContentColor = CleanTextPrimary
                ),
                windowInsets = TopAppBarDefaults.windowInsets
            )
        },
        containerColor = CleanBackground
    ) { padding ->
        if (episodes.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = CleanOutline.copy(alpha = 0.3f)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("O teu histórico está vazio", color = CleanTextSecondary, fontSize = 13.sp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(episodes.distinctBy { it.id }, key = { it.id }) { episode ->
                    HistoryItem(
                        episode = episode,
                        isQueued = episode.id in waitingListIds,
                        onPlay = { onPlayEpisode(episode) },
                        onPlayNext = { onPlayNext(episode) },
                        onAddToQueue = { onAddToQueue(episode) },
                        onRemoveFromQueue = { onRemoveFromQueue(episode) }
                    )
                }
            }
        }
    }
}

@Composable
fun HistoryItem(
    episode: PodcastEpisode,
    isQueued: Boolean = false,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit = {},
    onAddToQueue: () -> Unit = {},
    onRemoveFromQueue: () -> Unit = {}
) {
    val progress = if (episode.fullDuration.isNotEmpty()) {
        val totalSec = episode.fullDuration.split(":").mapNotNull { it.toIntOrNull() }.let {
            if (it.size == 3) it[0] * 3600 + it[1] * 60 + it[2]
            else if (it.size == 2) it[0] * 60 + it[1]
            else 0
        }
        if (totalSec > 0) (episode.playbackPositionMs / 1000f) / totalSec else 0f
    } else 0f

    val dateStr = remember(episode.lastPlayedTimestamp) {
        val date = java.util.Date(episode.lastPlayedTimestamp)
        val format = java.text.SimpleDateFormat("dd MMM, HH:mm", java.util.Locale.getDefault())
        format.format(date)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clickable { onPlay() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CleanSurface),
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.05f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center) {
                AsyncImage(
                    model = episode.creatorAvatar,
                    contentDescription = null,
                    modifier = Modifier.size(60.dp).clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier.size(32.dp).background(CleanPrimary.copy(alpha = 0.8f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Tocar", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
            
            Spacer(modifier = Modifier.width(16.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = CleanTextPrimary
                )
                Text(
                    text = episode.creatorName,
                    style = MaterialTheme.typography.bodySmall,
                    color = CleanTextSecondary
                )
                
                Spacer(modifier = Modifier.height(4.dp))
                
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = dateStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = CleanPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (episode.isListened) "Concluído" else "${(progress * 100).toInt()}% ouvido",
                        style = MaterialTheme.typography.labelSmall,
                        color = CleanTextSecondary
                    )
                    if (isQueued) {
                        Spacer(modifier = Modifier.width(8.dp))
                        com.example.ui.components.QueuedBadge()
                    }
                }
                
                Spacer(modifier = Modifier.height(6.dp))
                
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(2.dp).clip(CircleShape),
                    color = if (episode.isListened) Color.Gray else CleanPrimary,
                    trackColor = CleanOutline.copy(alpha = 0.1f)
                )
            }

            com.example.ui.components.EpisodeQuickActionMenuButton(
                episodeId = episode.id,
                isQueued = isQueued,
                onPlayNow = onPlay,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onRemoveFromQueue = onRemoveFromQueue
            )
        }
    }
}
