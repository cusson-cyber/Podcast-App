package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.PlaylistDetailContent
import com.example.data.database.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(
    viewModel: CastViewModel,
    onBack: () -> Unit,
    onEpisodeDetail: (PodcastEpisode) -> Unit = { viewModel.playEpisode(it) }
) {
    val manualPlaylists by viewModel.manualPlaylists.collectAsStateWithLifecycle()
    val magicMixes by viewModel.magicMixes.collectAsStateWithLifecycle()

    var selectedMixId by remember { mutableStateOf<String?>(null) }
    var selectedManualId by remember { mutableStateOf<String?>(null) }
    val sheetState = rememberModalBottomSheetState()

    Scaffold(
        containerColor = CleanBackground
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // FLOATING HEADER
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 16.dp, start = 16.dp, end = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = CleanTextPrimary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Suas Playlists",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        color = CleanTextPrimary
                    )
                }
            }

            // MAGIC MIXES SECTION
            if (magicMixes.isNotEmpty()) {
                item {
                    Text(
                        text = "Magic Mixes (IA)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = CleanPrimary
                    )
                }

                items(magicMixes.distinctBy { it.playlist.id }, key = { "mix_${it.playlist.id}" }) { mix ->
                    PlaylistListItem(
                        title = mix.playlist.title,
                        subtitle = "Prompt: ${mix.playlist.prompt}",
                        count = mix.episodes.size,
                        icon = Icons.Default.AutoAwesome,
                        color = IndustrialAI,
                        onClick = { selectedMixId = mix.playlist.id },
                        onPlay = { viewModel.playPlaylist(mix.episodes) },
                        onDelete = { viewModel.deleteMagicMix(mix.playlist.id) }
                    )
                }
            }

            // MANUAL PLAYLISTS SECTION
            item {
                Text(
                    text = "Suas Coleções",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CleanTextSecondary
                )
            }

            items(manualPlaylists.distinctBy { it.playlist.id }, key = { "manual_${it.playlist.id}" }) { playlist ->
                PlaylistListItem(
                    title = playlist.playlist.title,
                    subtitle = "Criada por você",
                    count = playlist.episodes.size,
                    icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                    color = CleanPrimary,
                    onClick = { selectedManualId = playlist.playlist.id },
                    onPlay = { viewModel.playPlaylist(playlist.episodes) },
                    onDelete = { viewModel.deleteManualPlaylist(playlist.playlist.id) }
                )
            }

            if (manualPlaylists.isEmpty() && magicMixes.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 100.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Nenhuma playlist ainda.\nCrie uma no player ou use o Magic Mix!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CleanTextSecondary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }
        }

        // Detail Bottom Sheet for Magic Mix
        magicMixes.find { it.playlist.id == selectedMixId }?.let { mix ->
            ModalBottomSheet(
                onDismissRequest = { selectedMixId = null },
                sheetState = sheetState,
                containerColor = CleanSurface
            ) {
                PlaylistDetailContent(
                    title = mix.playlist.title,
                    episodes = mix.episodes,
                    onPlay = {
                        viewModel.playPlaylist(mix.episodes)
                        selectedMixId = null
                    },
                    onRemoveEpisode = { epId: String -> viewModel.removeEpisodeFromMagicMix(mix.playlist.id, epId) },
                    onDismiss = { selectedMixId = null },
                    viewModel = viewModel,
                    onPlayEpisode = { ep -> viewModel.playEpisode(ep) },
                    onEpisodeDetail = { ep ->
                        selectedMixId = null
                        onEpisodeDetail(ep)
                    }
                )
            }
        }

        // Detail Bottom Sheet for Manual Playlist
        manualPlaylists.find { it.playlist.id == selectedManualId }?.let { playlist ->
            ModalBottomSheet(
                onDismissRequest = { selectedManualId = null },
                sheetState = sheetState,
                containerColor = CleanSurface
            ) {
                PlaylistDetailContent(
                    title = playlist.playlist.title,
                    episodes = playlist.episodes,
                    onPlay = {
                        viewModel.playPlaylist(playlist.episodes)
                        selectedManualId = null
                    },
                    onRemoveEpisode = { epId: String -> viewModel.removeEpisodeFromPlaylist(playlist.playlist.id, epId) },
                    onDismiss = { selectedManualId = null },
                    viewModel = viewModel,
                    onPlayEpisode = { ep -> viewModel.playEpisode(ep) },
                    onEpisodeDetail = { ep ->
                        selectedManualId = null
                        onEpisodeDetail(ep)
                    }
                )
            }
        }
    }
}

@Composable
fun PlaylistListItem(
    title: String,
    subtitle: String,
    count: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CleanSurface)
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(color.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = color, modifier = Modifier.size(24.dp))
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = CleanTextPrimary
                )
                Text(
                    text = "$count episódios · $subtitle",
                    style = MaterialTheme.typography.labelSmall,
                    color = CleanTextSecondary
                )
            }

            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, null, tint = CleanTextSecondary.copy(alpha = 0.5f), modifier = Modifier.size(20.dp))
            }

            IconButton(onClick = onPlay) {
                Icon(Icons.Default.PlayArrow, null, tint = color, modifier = Modifier.size(24.dp))
            }
        }
    }
}
