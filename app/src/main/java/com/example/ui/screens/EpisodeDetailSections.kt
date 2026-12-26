package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.player.PlaybackManager
import com.example.data.database.PodcastEpisode
import com.example.ui.components.QueuedBadge
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EpisodeDetailTopBar(
    isQueued: Boolean,
    showMoreMenu: Boolean,
    onShowMoreMenuChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onPlayNext: () -> Unit,
    onToggleQueue: () -> Unit,
    onGenerateSummary: () -> Unit,
    onExportStudy: () -> Unit = {}
) {
    TopAppBar(
        title = {},
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = CleanTextPrimary)
            }
        },
        actions = {
            IconButton(
                onClick = onExportStudy,
                modifier = Modifier.size(48.dp).testTag("episode_detail_export_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.FileDownload,
                    contentDescription = "Exportar notas e estudo",
                    tint = CleanTextPrimary
                )
            }
            Box {
                IconButton(onClick = { onShowMoreMenuChange(true) }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Mais", tint = CleanTextPrimary)
                }
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { onShowMoreMenuChange(false) },
                    modifier = Modifier.background(CleanSurface)
                ) {
                    DropdownMenuItem(
                        text = { Text("Reproduzir a Seguir", color = CleanTextPrimary) },
                        onClick = {
                            onPlayNext()
                            onShowMoreMenuChange(false)
                        },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null, tint = CleanPrimary) }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (isQueued) "Remover da Lista de Reprodução" else "Adicionar à Lista de Reprodução",
                                color = if (isQueued) CleanLiveRed else CleanTextPrimary
                            )
                        },
                        onClick = {
                            onToggleQueue()
                            onShowMoreMenuChange(false)
                        },
                        leadingIcon = {
                            Icon(
                                Icons.AutoMirrored.Filled.QueueMusic,
                                null,
                                tint = if (isQueued) CleanLiveRed else CleanPrimary
                            )
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Gerar resumo por IA", color = CleanTextPrimary) },
                        onClick = {
                            onGenerateSummary()
                            onShowMoreMenuChange(false)
                        },
                        leadingIcon = { Icon(Icons.Default.AutoAwesome, null, tint = CleanPrimary) }
                    )
                    DropdownMenuItem(
                        text = { Text("Exportar estudo (.md / .txt)", color = CleanTextPrimary) },
                        onClick = {
                            onShowMoreMenuChange(false)
                            onExportStudy()
                        },
                        leadingIcon = { Icon(Icons.Default.Description, null, tint = CleanPrimary) },
                        modifier = Modifier.testTag("episode_detail_menu_export")
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
    )
}

    @Composable
internal fun EpisodeDetailHeaderAndPlaySection(
    episode: PodcastEpisode,
    isQueued: Boolean,
    isDownloadedOnDevice: Boolean,
    isDownloading: Boolean,
    isLiked: Boolean,
    activeMainEpisodeId: String?,
    capturePositionMs: Long,
    selectedFilterTab: String,
    onNavigateToChannelDetails: (String) -> Unit,
    onPlayOrTogglePause: () -> Unit,
    onToggleQueue: () -> Unit,
    onDownloadClick: () -> Unit,
    onToggleLike: () -> Unit,
    onShare: () -> Unit,
    onFilterSelected: (String) -> Unit
) {
    val palette = com.example.ui.components.rememberArtworkPalette(episode.creatorAvatar, episode.id)
    val dynamicColor = palette.dominantColor
    val isPlaying by PlaybackManager.isPlaying.collectAsStateWithLifecycle()
    val isEpisodeCompleted by PlaybackManager.isEpisodeCompleted.collectAsStateWithLifecycle()
    val isLoadingAudio by PlaybackManager.isLoadingAudio.collectAsStateWithLifecycle()
    val isPlayingNow = isPlaying && activeMainEpisodeId == episode.id
    val isReplay = activeMainEpisodeId == episode.id && isEpisodeCompleted && !isPlayingNow
    val isLoadingThisEpisode = isLoadingAudio && activeMainEpisodeId == episode.id

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        Card(
            modifier = Modifier
                .size(190.dp)
                .clip(RoundedCornerShape(24.dp)),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            AsyncImage(
                model = episode.creatorAvatar,
                contentDescription = episode.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = episode.title,
            style = MaterialTheme.typography.titleMedium,
            color = CleanTextPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .fillMaxWidth()
                .basicMarquee()
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = {
                    val url = com.example.data.api.AppleIdAndUrlHelper.resolveChannelNavTarget(
                        feedUrl = episode.feedUrl,
                        channelId = episode.channelId,
                        creatorName = episode.creatorName
                    )
                    if (url.isNotBlank()) onNavigateToChannelDetails(url)
                },
                shape = RoundedCornerShape(8.dp),
                color = CleanSurface
            ) {
                Text(
                    text = "por ${episode.creatorName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = dynamicColor,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        val totalDur = if (episode.fullDurationMs > 0) episode.fullDurationMs else 900000L
        val progress = (capturePositionMs.toFloat() / totalDur.toFloat()).coerceIn(0f, 1f)

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = dynamicColor,
            trackColor = CleanSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(capturePositionMs),
                style = MaterialTheme.typography.labelSmall,
                color = CleanTextSecondary
            )
            Text(
                text = episode.fullDuration.ifBlank { formatDuration(totalDur) },
                style = MaterialTheme.typography.labelSmall,
                color = CleanTextSecondary
            )
        }

    }

    Spacer(modifier = Modifier.height(16.dp))

    EpisodeDetailPlaybackRail(
        isPlayingNow = isPlayingNow,
        isReplay = isReplay,
        isLoadingThisEpisode = isLoadingThisEpisode,
        isQueued = isQueued,
        isDownloadedOnDevice = isDownloadedOnDevice,
        isDownloading = isDownloading,
        isLiked = isLiked,
        onPlayOrTogglePause = onPlayOrTogglePause,
        onToggleQueue = onToggleQueue,
        onDownloadClick = onDownloadClick,
        onToggleLike = onToggleLike,
        onShare = onShare
    )

    Spacer(modifier = Modifier.height(18.dp))

    EpisodeDetailFilterPillsRow(
        selectedTab = selectedFilterTab,
        activeColor = dynamicColor,
        onTabSelected = onFilterSelected
    )
}

@Composable
internal fun EpisodeDetailFilterPillsRow(
    selectedTab: String,
    activeColor: Color,
    onTabSelected: (String) -> Unit
) {
    val tabs = listOf("Tudo", "IA & Resumo", "Capítulos", "Marcadores")
    androidx.compose.foundation.lazy.LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(tabs.size) { idx ->
            val tab = tabs[idx]
            val isSelected = tab == selectedTab
            FilterChip(
                selected = isSelected,
                onClick = { onTabSelected(tab) },
                label = { Text(tab, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal, fontSize = 12.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = activeColor,
                    selectedLabelColor = Color.White,
                    containerColor = CleanSurface,
                    labelColor = CleanTextPrimary
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = CleanOutline.copy(alpha = 0.2f)
                )
            )
        }
    }
}

@Composable
internal fun EpisodeDetailSecondaryActionsRow(
    episode: PodcastEpisode,
    isDownloadedOnDevice: Boolean,
    isDownloading: Boolean,
    isQueued: Boolean,
    isCompleted: Boolean,
    bookmarkCount: Int,
    viewModel: CastViewModel,
    onOpenPlaylistSheet: () -> Unit,
    onOpenAddBookmarkDialog: () -> Unit
) {
    val context = LocalContext.current
    val sleepTimerLeft by PlaybackManager.sleepTimerTimeLeft.collectAsStateWithLifecycle()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        ActionIcon(
            icon = if (isDownloadedOnDevice) Icons.Filled.DownloadDone else Icons.Default.Download,
            label = when {
                isDownloading -> "Baixando..."
                isDownloadedOnDevice -> "Baixado"
                else -> "Download"
            },
            active = isDownloadedOnDevice || isDownloading,
            onClick = { if (!isDownloading) viewModel.toggleSaveOfflineWithEpisode(episode) }
        )
        ActionIcon(
            icon = if (isQueued) Icons.AutoMirrored.Filled.PlaylistAddCheck else Icons.AutoMirrored.Filled.QueueMusic,
            label = if (isQueued) "Na Fila" else "+ Fila",
            active = isQueued,
            onClick = {
                if (isQueued) viewModel.removeFromWaitingList(episode)
                else viewModel.addToWaitingList(episode)
            }
        )
        ActionIcon(
            icon = Icons.AutoMirrored.Filled.PlaylistAdd,
            label = "Playlist",
            onClick = onOpenPlaylistSheet
        )
        ActionIcon(
            icon = Icons.Default.DoneAll,
            label = if (isCompleted) "Concluído" else "Tocado",
            active = isCompleted,
            onClick = {
                viewModel.markEpisodeAsCompleted(episode.id)
                Toast.makeText(context, "Marcado como concluído", Toast.LENGTH_SHORT).show()
            }
        )
        ActionIcon(
            icon = Icons.Default.BookmarkAdd,
            label = if (bookmarkCount > 0) "Marc. ($bookmarkCount)" else "Marcador",
            active = bookmarkCount > 0,
            onClick = onOpenAddBookmarkDialog
        )
        ActionIcon(
            icon = Icons.Default.Alarm,
            label = "Sleep Timer",
            active = sleepTimerLeft != null,
            onClick = {
                PlaybackManager.cycleSleepTimer(context)
                val left = PlaybackManager.sleepTimerTimeLeft.value
                val msg = if (left != null) "Temporizador: ${left / 60} min" else "Temporizador desligado"
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
fun ActionIcon(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit = {}
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(56.dp)
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(if (active) CleanPrimary.copy(alpha = 0.1f) else CleanSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (active) CleanPrimary else CleanTextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            label,
            fontSize = 10.sp,
            color = if (active) CleanPrimary else CleanTextSecondary,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "00:00"
    val totalSeconds = ms / 1000
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format("%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}


