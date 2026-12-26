package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel

@Composable
fun LibraryPlaylistItem(
    title: String,
    count: Int,
    isMagic: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(CleanSurface)
                .border(1.dp, CleanOutline.copy(0.1f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isMagic) Icons.Default.AutoAwesome else Icons.AutoMirrored.Filled.PlaylistPlay,
                contentDescription = null,
                tint = if (isMagic) IndustrialAI else CleanPrimary,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(text = title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = CleanTextPrimary)
            Text(text = if (isMagic) "Magic Mix • $count itens" else "Playlist • $count itens", fontSize = 12.sp, color = CleanTextSecondary)
        }
    }
}

@Composable
fun PlaylistDetailContent(
    title: String,
    episodes: List<PodcastEpisode>,
    onPlay: () -> Unit,
    onRemoveEpisode: (String) -> Unit,
    onDismiss: () -> Unit,
    viewModel: CastViewModel? = null,
    onPlayEpisode: ((PodcastEpisode) -> Unit)? = null,
    onEpisodeDetail: ((PodcastEpisode) -> Unit)? = null
) {
    val context = LocalContext.current
    val activeEpisode by viewModel?.activeEpisode?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(null) }
    val completedEpisodeIds by viewModel?.completedEpisodeIds?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(emptySet()) }
    val waitingListIds by viewModel?.waitingListIds?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(emptySet()) }
    val downloadedEpisodes by viewModel?.downloadedEpisodes?.collectAsStateWithLifecycle(initialValue = emptyList())
        ?: remember { mutableStateOf(emptyList()) }
    val downloadingEpisodeIds by viewModel?.downloadingEpisodeIds?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(emptySet()) }
    val downloadedIds = remember(downloadedEpisodes) { downloadedEpisodes.map { it.id }.toSet() }
    val archivedEpisodeIds by viewModel?.triage?.archivedEpisodeIds?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(emptySet()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    color = CleanTextPrimary
                )
                Text(
                    text = if (episodes.size == 1) "1 episódio" else "${episodes.size} episódios",
                    style = MaterialTheme.typography.bodySmall,
                    color = CleanTextSecondary
                )
            }

            IconButton(
                onClick = onPlay,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(CleanPrimary)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Reproduzir playlist", tint = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (episodes.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Esta playlist ainda não tem episódios",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CleanTextSecondary
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(episodes.distinctBy { it.id }, key = { "playlist_ep_${it.id}" }) { episode ->
                    val playbackState = resolvePlaybackState(episode, completedEpisodeIds)
                    val isQueued = episode.id in waitingListIds
                    val isArchived = episode.id in archivedEpisodeIds
                    val isDownloaded = episode.isDownloaded || episode.id in downloadedIds
                    val isDownloading = episode.id in downloadingEpisodeIds
                    val playAction = {
                        onPlayEpisode?.invoke(episode) ?: viewModel?.playEpisode(episode) ?: Unit
                    }

                    UnifiedEpisodeRowCard(
                        episode = episode,
                        playbackState = playbackState,
                        isCurrentlyPlaying = activeEpisode?.id == episode.id,
                        isDownloaded = isDownloaded,
                        isDownloading = isDownloading,
                        isQueued = isQueued,
                        isArchived = isArchived,
                        showCreatorName = true,
                        onPlay = playAction,
                        onPlayNext = { viewModel?.playNextInQueue(episode) },
                        onToggleQueue = {
                            if (viewModel != null) {
                                if (isQueued) viewModel.removeFromWaitingList(episode)
                                else viewModel.addToWaitingList(episode)
                            }
                        },
                        onAddToQueue = { viewModel?.addToWaitingList(episode) },
                        onRemoveFromQueue = { viewModel?.removeFromWaitingList(episode) },
                        onMarkAsPlayed = {
                            if (playbackState is PlaybackState.Completed) {
                                Toast.makeText(context, "Episódio já marcado como ouvido", Toast.LENGTH_SHORT).show()
                            } else {
                                viewModel?.markEpisodeAsCompleted(episode.id)
                                Toast.makeText(context, "Marcado como ouvido", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onToggleArchive = {
                            viewModel?.triage?.toggleArchive(episode)
                            val msg = if (isArchived) "Removido do arquivo" else "Episódio arquivado"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        },
                        onInfo = { onEpisodeDetail?.invoke(episode) ?: playAction() },
                        onDownload = { viewModel?.toggleSaveOfflineWithEpisode(episode) },
                        onRemoveFromPlaylist = { onRemoveEpisode(episode.id) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = CleanSurface),
            border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.2f))
        ) {
            Text("Fechar", color = CleanTextPrimary)
        }
    }
}
