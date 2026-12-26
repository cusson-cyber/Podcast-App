package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.PodcastEpisode
import com.example.ui.components.FiltersFloatingDailyBriefingOverlay
import com.example.ui.components.LibraryPlaylistItem
import com.example.ui.components.MorningBriefingClock
import com.example.ui.components.rememberFloatingMorningSummaryState
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FiltersScreen(
    viewModel: CastViewModel,
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onNavigateToChannelDetails: (String) -> Unit,
    onNavigateToPlaylists: () -> Unit,
    onNavigateToLiveRoom: () -> Unit,
    onNavigateToRadios: () -> Unit = onNavigateToLiveRoom,
    onNavigateToInbox: () -> Unit = {},
    onEpisodeDetail: (PodcastEpisode) -> Unit = onPlayEpisode
) {
    val context = LocalContext.current
    val allEpisodes by viewModel.allEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val subscribedChannels by viewModel.subscribedChannels.collectAsStateWithLifecycle(initialValue = emptyList())
    val likedEpisodeIds by viewModel.likedEpisodeIds.collectAsStateWithLifecycle()
    val savedEpisodeIds by viewModel.savedEpisodeIds.collectAsStateWithLifecycle()
    val completedEpisodeIds by viewModel.completedEpisodeIds.collectAsStateWithLifecycle()
    val downloadedEpisodes by viewModel.downloadedEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val downloadedIds = remember(downloadedEpisodes) { downloadedEpisodes.map { it.id }.toSet() }
    val downloadingEpisodeIds by viewModel.downloadingEpisodeIds.collectAsStateWithLifecycle()
    val historyEpisodes by viewModel.historyEpisodes.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeEpisode by viewModel.activeEpisode.collectAsStateWithLifecycle()
    val waitingListIds by viewModel.waitingListIds.collectAsStateWithLifecycle()

    val continueListening by viewModel.continueListening.collectAsStateWithLifecycle()
    val recentSubscribed by viewModel.recentSubscribed.collectAsStateWithLifecycle()
    val heardYesterday by viewModel.heardYesterday.collectAsStateWithLifecycle()
    val recommendationsForYou by viewModel.recommendationsForYou.collectAsStateWithLifecycle()
    val manualPlaylists by viewModel.manualPlaylists.collectAsStateWithLifecycle(initialValue = emptyList())
    val magicMixes by viewModel.magicMixes.collectAsStateWithLifecycle(initialValue = emptyList())
    val streakDays by viewModel.streakDays.collectAsStateWithLifecycle()
    val weeklyStats by viewModel.weeklyStats.collectAsStateWithLifecycle()

    val lastEpisode by viewModel.lastPausedEpisode.collectAsStateWithLifecycle()
    val activeLiveRoom by viewModel.activeLiveRoom.collectAsStateWithLifecycle()
    val activeRooms by viewModel.activeRooms.collectAsStateWithLifecycle()
    val allRadios by viewModel.allRadios.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val playingRadioName = remember(activeEpisode, isPlaying, allRadios) {
        val ep = activeEpisode
        if (isPlaying && ep != null) {
            val matched = allRadios.firstOrNull { it.streamUrl == ep.audioUrl }
            when {
                matched != null -> matched.name
                ep.topic.equals("Rádio", ignoreCase = true) -> ep.title
                else -> null
            }
        } else {
            null
        }
    }

    val isDark = isSystemInDarkTheme() || currentAppTheme == AppTheme.DARK
    val cardColor = if (isDark) CleanSurface else Color.White
    val borderColor = if (isDark) CleanOutline.copy(alpha = 0.12f) else Color(0xFFE2DDD8)
    val cardElevation = if (isDark) 0.dp else 1.dp

    var selectedMixId by remember { mutableStateOf<String?>(null) }
    var selectedManualId by remember { mutableStateOf<String?>(null) }
    val archivedEpisodeIds by viewModel.triage.archivedEpisodeIds.collectAsStateWithLifecycle()
    val inboxCount by viewModel.triage.inboxCount.collectAsStateWithLifecycle()
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var showClearDownloadsDialog by remember { mutableStateOf(false) }
    var showStorageManagerSheet by remember { mutableStateOf(false) }
    val storageStats by viewModel.downloadStorageStats.collectAsStateWithLifecycle()
    val maxPerChannel by viewModel.maxDownloadsPerChannel.collectAsStateWithLifecycle()
    val autoDeleteCompleted by viewModel.autoDeleteCompletedDownloads.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var activeFilter by rememberSaveable { mutableStateOf("Todos") }
    var selectedSection by rememberSaveable { mutableStateOf<String?>(null) }

    val filteredChannels = subscribedChannels.filter {
        it.title.contains(searchQuery, ignoreCase = true)
    }

    val filteredRecommendationsForYou = recommendationsForYou.filter {
        it.title.contains(searchQuery, ignoreCase = true) ||
            it.creatorName.contains(searchQuery, ignoreCase = true) ||
            it.topic.contains(searchQuery, ignoreCase = true)
    }.distinctBy { it.id }

    val filteredDownloadedEpisodes = remember(downloadedEpisodes, searchQuery) {
        downloadedEpisodes
            .filter {
                searchQuery.isBlank() ||
                    it.title.contains(searchQuery, ignoreCase = true) ||
                    it.creatorName.contains(searchQuery, ignoreCase = true) ||
                    it.topic.contains(searchQuery, ignoreCase = true)
            }
            .distinctBy { it.id }
    }

    val filteredEpisodes = allEpisodes.filter {
        it.title.contains(searchQuery, ignoreCase = true) || it.creatorName.contains(searchQuery, ignoreCase = true)
    }.distinctBy { it.id }.take(10)

    val aiCredentialStatus by viewModel.aiCredentialStatus.collectAsStateWithLifecycle()
    val dailyBriefing by viewModel.dailyBriefing.collectAsStateWithLifecycle()
    var showMagicMixHub by remember { mutableStateOf(false) }
    var magicMixLocalMode by remember { mutableStateOf(false) }
    var showAiConfigDialog by remember { mutableStateOf(false) }
    var showSmartQueueBuilder by remember { mutableStateOf(false) }
    val morningOverlayState = rememberFloatingMorningSummaryState(viewModel = viewModel, isHomeSectionActive = selectedSection == null && !isSearchExpanded)

    val haptic = LocalHapticFeedback.current
    val filters = listOf("Todos", "Playlist", "Downloads", "Episódios", "Podcast")
    val toggleArchive: (PodcastEpisode) -> Unit = { ep ->
        val wasArchived = ep.id in archivedEpisodeIds
        viewModel.triage.toggleArchive(ep)
        Toast.makeText(context, if (wasArchived) "Removido do arquivo" else "Episódio arquivado", Toast.LENGTH_SHORT).show()
    }

    Box(modifier = Modifier.fillMaxSize().background(CleanBackground)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            item {
                FiltersHeaderSection(
                    selectedSection = selectedSection,
                    isSearchExpanded = isSearchExpanded,
                    searchQuery = searchQuery,
                    streakDays = streakDays,
                    weeklyStats = weeklyStats,
                    onBackSection = { selectedSection = null },
                    onExpandSearch = { isSearchExpanded = true },
                    onOpenMagicMix = { morningOverlayState.toggleFromTopAiButton() },
                    onSearchQueryChange = { searchQuery = it },
                    onCloseSearch = { isSearchExpanded = false; searchQuery = "" },
                    hasMorningSummaryBadge = dailyBriefing != null || MorningBriefingClock.isMorningNow(),
                    isMorningSummaryOpen = morningOverlayState.isVisible
                )
            }

            if (activeFilter == "Todos" && selectedSection == null) {
                item {
                    FiltersLiveAndResumeCards(
                        activeLiveRoom = activeLiveRoom,
                        lastEpisode = lastEpisode,
                        isDark = isDark,
                        cardColor = cardColor,
                        borderColor = borderColor,
                        cardElevation = cardElevation,
                        onNavigateToLiveRoom = onNavigateToLiveRoom,
                        onNavigateToRadios = onNavigateToRadios,
                        radiosCount = allRadios.size,
                        activeRoomsCount = activeRooms.count { it.isStreaming },
                        playingRadioName = playingRadioName,
                        onPlayEpisode = onPlayEpisode
                    )
                }
            }

            if (selectedSection == null) {
                item {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).testTag("filters_chip_row"),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filters) { filter ->
                            FilterChip(
                                selected = filter == activeFilter,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    activeFilter = filter
                                },
                                label = { Text(filter) },
                                shape = RoundedCornerShape(20.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = IndustrialPlay,
                                    selectedLabelColor = Color.White,
                                    containerColor = CleanSurface,
                                    labelColor = CleanTextSecondary
                                )
                            )
                        }
                    }
                }
            }

            if (selectedSection != null) {
                val sectionEpisodes = when (selectedSection) {
                    "Favoritos" -> allEpisodes.filter { it.id in likedEpisodeIds }
                    "Salvos" -> allEpisodes.filter { it.id in savedEpisodeIds || it.isSavedForOffline }
                    "Histórico" -> historyEpisodes
                    "Downloads" -> filteredDownloadedEpisodes
                    "Continuar" -> continueListening
                    "Ontem" -> heardYesterday
                    "Novidades" -> recentSubscribed
                    "Para Você" -> recommendationsForYou
                    else -> emptyList()
                }
                filtersSelectedSectionContent(
                    selectedSection = selectedSection ?: "",
                    sectionEpisodes = sectionEpisodes,
                    searchQuery = searchQuery,
                    storageBytes = storageStats.totalBytes,
                    storageEpisodeCount = storageStats.episodeCount,
                    maxPerChannel = maxPerChannel,
                    autoDeleteCompleted = autoDeleteCompleted,
                    viewModel = viewModel,
                    activeEpisodeId = activeEpisode?.id,
                    completedEpisodeIds = completedEpisodeIds,
                    downloadedIds = downloadedIds,
                    downloadingEpisodeIds = downloadingEpisodeIds,
                    waitingListIds = waitingListIds,
                    archivedEpisodeIds = archivedEpisodeIds,
                    onManageStorage = {
                        viewModel.refreshDownloadStorageStats()
                        showStorageManagerSheet = true
                    },
                    onPlayEpisode = onPlayEpisode,
                    onEpisodeDetail = onEpisodeDetail,
                    onToggleArchive = toggleArchive
                )
            } else {
                if (activeFilter == "Todos" || activeFilter == "Episódios") {
                    item {
                        CoreLibraryCardsGrid(
                            continueCount = continueListening.size,
                            historyCount = historyEpisodes.size,
                            likedCount = likedEpisodeIds.size,
                            savedCount = savedEpisodeIds.size,
                            recentCount = recentSubscribed.size,
                            yesterdayCount = heardYesterday.size,
                            onSelectSection = { selectedSection = it },
                            inboxCount = inboxCount,
                            onOpenInbox = onNavigateToInbox
                        )
                    }
                }

                if (activeFilter == "Playlist") {
                    item {
                        SmartPlaylistsSection(
                            recommendationsCount = recommendationsForYou.size,
                            totalPlaylistsCount = playlists.size + manualPlaylists.size + magicMixes.size,
                            onSelectSection = { selectedSection = it },
                            onNavigateToPlaylists = onNavigateToPlaylists
                        )
                    }
                }

                if (activeFilter == "Downloads") {
                    filtersDownloadsSection(
                        filteredDownloadedEpisodes = filteredDownloadedEpisodes,
                        hasAnyDownloads = downloadedEpisodes.isNotEmpty(),
                        searchQuery = searchQuery,
                        storageBytes = storageStats.totalBytes,
                        storageEpisodeCount = storageStats.episodeCount,
                        maxPerChannel = maxPerChannel,
                        autoDeleteCompleted = autoDeleteCompleted,
                        viewModel = viewModel,
                        activeEpisodeId = activeEpisode?.id,
                        completedEpisodeIds = completedEpisodeIds,
                        downloadedIds = downloadedIds,
                        downloadingEpisodeIds = downloadingEpisodeIds,
                        waitingListIds = waitingListIds,
                        archivedEpisodeIds = archivedEpisodeIds,
                        onManageStorage = {
                            viewModel.refreshDownloadStorageStats()
                            showStorageManagerSheet = true
                        },
                        onClearAllDownloads = { showClearDownloadsDialog = true },
                        onPlayEpisode = onPlayEpisode,
                        onEpisodeDetail = onEpisodeDetail,
                        onToggleArchive = toggleArchive
                    )
                }

                if (activeFilter == "Todos") {
                    filtersEpisodeFeedBlock(
                        title = "Para Você (IA)",
                        keyPrefix = "foryou_ep",
                        episodes = filteredRecommendationsForYou,
                        emptyMessage = "Nenhum episódio recomendado disponível",
                        isRecommendedSection = true,
                        viewModel = viewModel,
                        activeEpisodeId = activeEpisode?.id,
                        completedEpisodeIds = completedEpisodeIds,
                        downloadedIds = downloadedIds,
                        downloadingEpisodeIds = downloadingEpisodeIds,
                        waitingListIds = waitingListIds,
                        archivedEpisodeIds = archivedEpisodeIds,
                        onSeeAll = if (filteredRecommendationsForYou.isNotEmpty()) {
                            { selectedSection = "Para Você" }
                        } else null,
                        onPlayEpisode = onPlayEpisode,
                        onEpisodeDetail = onEpisodeDetail,
                        onToggleArchive = toggleArchive
                    )
                }

                if (activeFilter == "Podcast") {
                    item {
                        LibrarySectionHeader(title = "Seus Podcasts", onSeeAll = null)
                    }

                    if (filteredChannels.isEmpty()) {
                        item { EmptyLibraryState(message = "Nenhum podcast encontrado") }
                    } else {
                        items(filteredChannels.distinctBy { it.feedUrl }, key = { "sub_${it.feedUrl}" }) { channel ->
                            LibraryChannelItem(
                                channel = channel,
                                onClick = { onNavigateToChannelDetails(channel.feedUrl) }
                            )
                        }
                    }
                }

                if (activeFilter == "Episódios") {
                    filtersEpisodeFeedBlock(
                        title = "Episódios Recentes",
                        keyPrefix = "ep",
                        episodes = filteredEpisodes,
                        emptyMessage = "Nenhum episódio encontrado",
                        isRecommendedSection = false,
                        viewModel = viewModel,
                        activeEpisodeId = activeEpisode?.id,
                        completedEpisodeIds = completedEpisodeIds,
                        downloadedIds = downloadedIds,
                        downloadingEpisodeIds = downloadingEpisodeIds,
                        waitingListIds = waitingListIds,
                        archivedEpisodeIds = archivedEpisodeIds,
                        onSeeAll = null,
                        onPlayEpisode = onPlayEpisode,
                        onEpisodeDetail = onEpisodeDetail,
                        onToggleArchive = toggleArchive
                    )
                }

                if (activeFilter == "Todos" || activeFilter == "Playlist") {
                    item {
                        LibrarySectionHeader(title = "Suas Playlists", onSeeAll = onNavigateToPlaylists)
                    }

                    if (manualPlaylists.isEmpty() && magicMixes.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(CleanSurface)
                                    .border(1.dp, CleanOutline.copy(0.1f), RoundedCornerShape(16.dp))
                                    .clickable { showCreatePlaylistDialog = true }
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.Add, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(32.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("Criar Nova Playlist", fontWeight = FontWeight.Bold, color = CleanPrimary)
                                }
                            }
                        }
                    } else {
                        items(magicMixes.distinctBy { it.playlist.id }, key = { "mix_${it.playlist.id}" }) { mix ->
                            LibraryPlaylistItem(
                                title = mix.playlist.title,
                                count = mix.episodes.size,
                                isMagic = true,
                                onClick = { selectedMixId = mix.playlist.id }
                            )
                        }
                        items(manualPlaylists.distinctBy { it.playlist.id }, key = { "manual_${it.playlist.id}" }) { playlist ->
                            LibraryPlaylistItem(
                                title = playlist.playlist.title,
                                count = playlist.episodes.size,
                                isMagic = false,
                                onClick = { selectedManualId = playlist.playlist.id }
                            )
                        }
                    }
                }
            }
        }

        val selectedMix = magicMixes.find { it.playlist.id == selectedMixId }
        val selectedManual = manualPlaylists.find { it.playlist.id == selectedManualId }
        val librarySummaryHint = remember(subscribedChannels, allEpisodes) {
            val channels = subscribedChannels.take(8).joinToString(", ") { it.title }
            val topics = allEpisodes.map { it.topic }.filter { it.isNotBlank() }.distinct().take(6).joinToString(", ")
            "Canais subscritos: ${channels.ifBlank { "Nenhum" }} | Tópicos: ${topics.ifBlank { "Geral" }}"
        }
        FiltersScreenDialogsAndSheets(
            viewModel = viewModel,
            sheetState = sheetState,
            showClearDownloadsDialog = showClearDownloadsDialog,
            onDismissClearDownloads = { showClearDownloadsDialog = false },
            showStorageManagerSheet = showStorageManagerSheet,
            onDismissStorageManager = { showStorageManagerSheet = false },
            showMagicMixHub = showMagicMixHub,
            magicMixLocalMode = magicMixLocalMode,
            onDismissMagicMixHub = { showMagicMixHub = false },
            showAiConfigDialog = showAiConfigDialog,
            onOpenAiConfigDialog = { showAiConfigDialog = true },
            onDismissAiConfigDialog = { showAiConfigDialog = false },
            onOpenMagicMixHubAfterConfig = {
                magicMixLocalMode = false
                showMagicMixHub = true
            },
            onContinueLocalMagicMix = {
                magicMixLocalMode = true
                showMagicMixHub = true
            },
            librarySummaryHint = librarySummaryHint,
            showCreatePlaylistDialog = showCreatePlaylistDialog,
            newPlaylistName = newPlaylistName,
            onNewPlaylistNameChange = { newPlaylistName = it },
            onConfirmCreatePlaylist = {
                if (newPlaylistName.isNotBlank()) {
                    viewModel.createManualPlaylist(newPlaylistName.trim())
                    newPlaylistName = ""
                    showCreatePlaylistDialog = false
                }
            },
            onDismissCreatePlaylist = { showCreatePlaylistDialog = false },
            selectedMix = selectedMix,
            onDismissMix = { selectedMixId = null },
            selectedManual = selectedManual,
            onDismissManual = { selectedManualId = null },
            onPlayEpisode = onPlayEpisode,
            onEpisodeDetail = onEpisodeDetail,
            onNavigateToChannelDetails = onNavigateToChannelDetails
        )

        com.example.ui.components.SmartQueueBuilderHost(
            viewModel = viewModel,
            visible = showSmartQueueBuilder,
            onDismiss = { showSmartQueueBuilder = false }
        )

        FiltersFloatingDailyBriefingOverlay(
            viewModel = viewModel,
            visible = morningOverlayState.isVisible && selectedSection == null && !isSearchExpanded,
            onDismiss = { morningOverlayState.dismiss() },
            onOpenSmartQueueBuilder = { morningOverlayState.dismiss(); showSmartQueueBuilder = true },
            onOpenMagicMixHub = {
                morningOverlayState.dismiss()
                if (!aiCredentialStatus.isAnyAiAvailable) {
                    showAiConfigDialog = true
                } else {
                    magicMixLocalMode = false
                    showMagicMixHub = true
                }
            },
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 72.dp, start = 16.dp, end = 16.dp).zIndex(5f)
        )
    }
}
