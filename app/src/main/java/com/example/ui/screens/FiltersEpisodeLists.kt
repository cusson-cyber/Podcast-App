package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.viewmodel.CastViewModel

internal fun LazyListScope.filtersSelectedSectionContent(
    selectedSection: String,
    sectionEpisodes: List<PodcastEpisode>,
    searchQuery: String,
    storageBytes: Long,
    storageEpisodeCount: Int,
    maxPerChannel: Int,
    autoDeleteCompleted: Boolean,
    viewModel: CastViewModel,
    activeEpisodeId: String?,
    completedEpisodeIds: Set<String>,
    downloadedIds: Set<String>,
    downloadingEpisodeIds: Set<String>,
    waitingListIds: Set<String>,
    archivedEpisodeIds: Set<String>,
    onManageStorage: () -> Unit,
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onEpisodeDetail: (PodcastEpisode) -> Unit,
    onToggleArchive: (PodcastEpisode) -> Unit
) {
    if (selectedSection == "Downloads") {
        item {
            DownloadsStorageSummaryBanner(
                totalBytes = storageBytes,
                episodeCount = storageEpisodeCount,
                maxPerChannel = maxPerChannel,
                autoDeleteCompleted = autoDeleteCompleted,
                onManageClick = onManageStorage
            )
        }
    }

    if (sectionEpisodes.isEmpty()) {
        item {
            if (selectedSection == "Downloads") {
                EmptyLibraryState(
                    message = if (searchQuery.isNotBlank()) {
                        "Nenhum download encontrado para \"$searchQuery\""
                    } else {
                        "Não tem nenhum episódio baixado"
                    },
                    subtitle = if (searchQuery.isNotBlank()) null else {
                        "Baixe episódios para ouvir offline e sincronizar entre os seus dispositivos."
                    },
                    icon = Icons.Default.DownloadForOffline
                )
            } else {
                EmptyLibraryState(message = "Nenhum item em $selectedSection")
            }
        }
    } else {
        items(sectionEpisodes.distinctBy { it.id }, key = { "${selectedSection}_${it.id}" }) { episode ->
            FiltersUnifiedEpisodeCard(
                episode = episode,
                viewModel = viewModel,
                isPlaying = activeEpisodeId == episode.id,
                completedEpisodeIds = completedEpisodeIds,
                downloadedIds = downloadedIds,
                downloadingEpisodeIds = downloadingEpisodeIds,
                waitingListIds = waitingListIds,
                isArchived = episode.id in archivedEpisodeIds,
                showHistoryInfo = selectedSection == "Histórico",
                isInProgressSection = selectedSection == "Continuar",
                showOfflineStatus = selectedSection == "Downloads",
                isRecommendedSection = selectedSection == "Para Você",
                onPlay = { onPlayEpisode(episode) },
                onInfo = { onEpisodeDetail(episode) },
                onToggleArchive = { onToggleArchive(episode) }
            )
        }
    }
}

internal fun LazyListScope.filtersDownloadsSection(
    filteredDownloadedEpisodes: List<PodcastEpisode>,
    hasAnyDownloads: Boolean,
    searchQuery: String,
    storageBytes: Long,
    storageEpisodeCount: Int,
    maxPerChannel: Int,
    autoDeleteCompleted: Boolean,
    viewModel: CastViewModel,
    activeEpisodeId: String?,
    completedEpisodeIds: Set<String>,
    downloadedIds: Set<String>,
    downloadingEpisodeIds: Set<String>,
    waitingListIds: Set<String>,
    archivedEpisodeIds: Set<String>,
    onManageStorage: () -> Unit,
    onClearAllDownloads: () -> Unit,
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onEpisodeDetail: (PodcastEpisode) -> Unit,
    onToggleArchive: (PodcastEpisode) -> Unit
) {
    item {
        DownloadsStorageSummaryBanner(
            totalBytes = storageBytes,
            episodeCount = storageEpisodeCount,
            maxPerChannel = maxPerChannel,
            autoDeleteCompleted = autoDeleteCompleted,
            onManageClick = onManageStorage
        )
    }
    item {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Episódios Baixados (${filteredDownloadedEpisodes.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = CleanTextPrimary
            )
            if (hasAnyDownloads) {
                TextButton(onClick = onClearAllDownloads) {
                    Text("Limpar tudo", fontSize = 12.sp, color = CleanLiveRed)
                }
            }
        }
    }

    if (filteredDownloadedEpisodes.isEmpty()) {
        item {
            EmptyLibraryState(
                message = if (searchQuery.isNotBlank()) {
                    "Nenhum download encontrado para \"$searchQuery\""
                } else {
                    "Não tem nenhum episódio baixado"
                },
                subtitle = if (searchQuery.isNotBlank()) null else {
                    "Toque no ícone de download em qualquer episódio para o guardar neste dispositivo e sincronizar na nuvem."
                },
                icon = Icons.Default.DownloadForOffline
            )
        }
    } else {
        items(filteredDownloadedEpisodes.distinctBy { it.id }, key = { "download_${it.id}" }) { episode ->
            FiltersUnifiedEpisodeCard(
                episode = episode,
                viewModel = viewModel,
                isPlaying = activeEpisodeId == episode.id,
                completedEpisodeIds = completedEpisodeIds,
                downloadedIds = downloadedIds,
                downloadingEpisodeIds = downloadingEpisodeIds,
                waitingListIds = waitingListIds,
                isArchived = episode.id in archivedEpisodeIds,
                showOfflineStatus = true,
                onPlay = { onPlayEpisode(episode) },
                onInfo = { onEpisodeDetail(episode) },
                onToggleArchive = { onToggleArchive(episode) }
            )
        }
    }
}

internal fun LazyListScope.filtersEpisodeFeedBlock(
    title: String,
    keyPrefix: String,
    episodes: List<PodcastEpisode>,
    emptyMessage: String,
    isRecommendedSection: Boolean,
    viewModel: CastViewModel,
    activeEpisodeId: String?,
    completedEpisodeIds: Set<String>,
    downloadedIds: Set<String>,
    downloadingEpisodeIds: Set<String>,
    waitingListIds: Set<String>,
    archivedEpisodeIds: Set<String>,
    onSeeAll: (() -> Unit)?,
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onEpisodeDetail: (PodcastEpisode) -> Unit,
    onToggleArchive: (PodcastEpisode) -> Unit
) {
    item {
        LibrarySectionHeader(title = title, onSeeAll = onSeeAll)
    }

    if (episodes.isEmpty()) {
        item { EmptyLibraryState(message = emptyMessage) }
    } else {
        items(episodes.distinctBy { it.id }, key = { "${keyPrefix}_${it.id}" }) { episode ->
            FiltersUnifiedEpisodeCard(
                episode = episode,
                viewModel = viewModel,
                isPlaying = activeEpisodeId == episode.id,
                completedEpisodeIds = completedEpisodeIds,
                downloadedIds = downloadedIds,
                downloadingEpisodeIds = downloadingEpisodeIds,
                waitingListIds = waitingListIds,
                isArchived = episode.id in archivedEpisodeIds,
                isRecommendedSection = isRecommendedSection,
                onPlay = { onPlayEpisode(episode) },
                onInfo = { onEpisodeDetail(episode) },
                onToggleArchive = { onToggleArchive(episode) }
            )
        }
    }
}
