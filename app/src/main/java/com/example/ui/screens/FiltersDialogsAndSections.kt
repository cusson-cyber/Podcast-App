package com.example.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.MagicMixWithEpisodes
import com.example.data.database.ManualPlaylistWithEpisodes
import com.example.data.database.PodcastEpisode
import com.example.ui.components.GeminiByokConfigDialog
import com.example.ui.components.PlaylistDetailContent
import com.example.ui.components.StorageManagerSheet
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel

@Composable
internal fun FiltersHeaderSection(
    selectedSection: String?,
    isSearchExpanded: Boolean,
    searchQuery: String,
    streakDays: Int,
    weeklyStats: Triple<Int, Int, Int>,
    onBackSection: () -> Unit,
    onExpandSearch: () -> Unit,
    onOpenMagicMix: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    hasMorningSummaryBadge: Boolean = false,
    isMorningSummaryOpen: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 16.dp, start = 16.dp, end = 16.dp, bottom = 8.dp)
    ) {
        val focusRequester = remember { FocusRequester() }

        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).animateContentSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (!isSearchExpanded) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedSection != null) {
                        IconButton(onClick = onBackSection) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = CleanTextPrimary)
                        }
                    }
                    Text(
                        text = selectedSection ?: "Biblioteca",
                        color = CleanTextPrimary,
                        fontWeight = FontWeight.Black,
                        fontSize = if (selectedSection == null) 24.sp else 28.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (selectedSection == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onExpandSearch) {
                            Icon(Icons.Default.Search, contentDescription = "Pesquisar na biblioteca", tint = CleanTextPrimary)
                        }
                        Box(contentAlignment = Alignment.TopEnd) {
                            IconButton(
                                onClick = onOpenMagicMix,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isMorningSummaryOpen) IndustrialAI.copy(alpha = 0.16f) else Color.Transparent
                                    )
                                    .testTag("filters_magic_mix_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "Magic Mix",
                                    tint = IndustrialAI
                                )
                            }
                            if (!isMorningSummaryOpen && hasMorningSummaryBadge) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 8.dp, end = 8.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(IndustrialAI)
                                        .testTag("filters_magic_mix_badge_dot")
                                )
                            }
                        }
                        StreakBadge(streakDays = streakDays)
                    }
                }
            } else {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .focusRequester(focusRequester),
                    placeholder = { Text("Pesquisar na biblioteca", fontSize = 14.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(20.dp), tint = CleanPrimary) },
                    trailingIcon = {
                        IconButton(onClick = onCloseSearch) {
                            Icon(Icons.Default.Close, contentDescription = "Fechar", tint = CleanOutline)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium
                )
                LaunchedEffect(Unit) {
                    focusRequester.requestFocus()
                }
            }
        }

        if (selectedSection == null) {
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatItem(label = "Horas esta semana", value = "${weeklyStats.first / 60}h ${weeklyStats.first % 60}m")
                StatItem(label = "Episódios ouvidos", value = "${weeklyStats.second}")
            }
        }
    }
}

@Composable
internal fun CoreLibraryCardsGrid(
    continueCount: Int,
    historyCount: Int,
    likedCount: Int,
    savedCount: Int,
    recentCount: Int,
    yesterdayCount: Int,
    onSelectSection: (String) -> Unit,
    inboxCount: Int = 0,
    onOpenInbox: () -> Unit = {}
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LibrarySquareCard(
                title = "Caixa de Entrada",
                subtitle = "Triagem rápida",
                icon = Icons.Filled.Inbox,
                color = CleanPrimary,
                count = inboxCount,
                modifier = Modifier
                    .width(165.dp)
                    .testTag("filter_card_caixa_de_entrada"),
                onClick = onOpenInbox
            )
        }
        item {
            LibrarySquareCard(
                title = "Continuar",
                subtitle = "Retomar agora",
                icon = Icons.Filled.PlayCircleFilled,
                color = CleanPrimary,
                count = continueCount,
                modifier = Modifier.width(165.dp),
                onClick = { onSelectSection("Continuar") }
            )
        }
        item {
            LibrarySquareCard(
                title = "Histórico",
                subtitle = "Ouvidos",
                icon = Icons.Filled.History,
                color = Color(0xFF2E9E6B),
                count = historyCount,
                modifier = Modifier.width(165.dp),
                onClick = { onSelectSection("Histórico") }
            )
        }
        item {
            LibrarySquareCard(
                title = "Favoritos",
                subtitle = "Curtidos",
                icon = Icons.Filled.Favorite,
                color = Color(0xFFE91E63),
                count = likedCount,
                modifier = Modifier.width(165.dp),
                onClick = { onSelectSection("Favoritos") }
            )
        }
        item {
            LibrarySquareCard(
                title = "Salvos",
                subtitle = "Guardados",
                icon = Icons.Filled.Bookmark,
                color = IndustrialPlaylist,
                count = savedCount,
                modifier = Modifier.width(165.dp),
                onClick = { onSelectSection("Salvos") }
            )
        }
        item {
            LibrarySquareCard(
                title = "Novidades",
                subtitle = "Recentes",
                icon = Icons.Default.NewReleases,
                color = CleanGold,
                count = recentCount,
                modifier = Modifier.width(165.dp),
                onClick = { onSelectSection("Novidades") }
            )
        }
        item {
            LibrarySquareCard(
                title = "Ouvido Ontem",
                subtitle = "Sessão anterior",
                icon = Icons.Filled.Event,
                color = Color(0xFF009688),
                count = yesterdayCount,
                modifier = Modifier.width(165.dp),
                onClick = { onSelectSection("Ontem") }
            )
        }
    }
}

@Composable
internal fun SmartPlaylistsSection(
    recommendationsCount: Int,
    totalPlaylistsCount: Int,
    onSelectSection: (String) -> Unit,
    onNavigateToPlaylists: () -> Unit
) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Smart Playlists",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = CleanTextPrimary
        )

        LibrarySquareCard(
            title = "Para Você (IA)",
            subtitle = "Sugestões",
            icon = Icons.Default.AutoAwesome,
            color = IndustrialAI,
            count = recommendationsCount,
            modifier = Modifier.fillMaxWidth(),
            onClick = { onSelectSection("Para Você") }
        )

        LibrarySquareCard(
            title = "Playlists",
            subtitle = "Coleções e Magic Mix",
            icon = Icons.AutoMirrored.Filled.PlaylistPlay,
            color = Color(0xFF607D8B),
            count = totalPlaylistsCount,
            modifier = Modifier.fillMaxWidth(),
            onClick = onNavigateToPlaylists
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FiltersScreenDialogsAndSheets(
    viewModel: CastViewModel,
    sheetState: SheetState,
    showClearDownloadsDialog: Boolean,
    onDismissClearDownloads: () -> Unit,
    showStorageManagerSheet: Boolean,
    onDismissStorageManager: () -> Unit,
    showMagicMixHub: Boolean,
    magicMixLocalMode: Boolean,
    onDismissMagicMixHub: () -> Unit,
    showAiConfigDialog: Boolean,
    onOpenAiConfigDialog: () -> Unit,
    onDismissAiConfigDialog: () -> Unit,
    onOpenMagicMixHubAfterConfig: () -> Unit,
    onContinueLocalMagicMix: () -> Unit,
    librarySummaryHint: String,
    showCreatePlaylistDialog: Boolean,
    newPlaylistName: String,
    onNewPlaylistNameChange: (String) -> Unit,
    onConfirmCreatePlaylist: () -> Unit,
    onDismissCreatePlaylist: () -> Unit,
    selectedMix: MagicMixWithEpisodes?,
    onDismissMix: () -> Unit,
    selectedManual: ManualPlaylistWithEpisodes?,
    onDismissManual: () -> Unit,
    onPlayEpisode: (PodcastEpisode) -> Unit = { viewModel.playEpisode(it) },
    onEpisodeDetail: (PodcastEpisode) -> Unit = onPlayEpisode,
    onNavigateToChannelDetails: (String) -> Unit = {}
) {
    if (showClearDownloadsDialog) {
        AlertDialog(
            onDismissRequest = onDismissClearDownloads,
            title = { Text("Remover todos os downloads?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Os ficheiros de áudio serão removidos deste dispositivo e a sua lista de downloads será atualizada na nuvem.",
                    fontSize = 14.sp,
                    color = CleanTextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllOfflineEpisodes()
                        onDismissClearDownloads()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CleanLiveRed)
                ) {
                    Text("Remover tudo", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissClearDownloads) {
                    Text("Cancelar")
                }
            },
            containerColor = CleanSurface,
            shape = RoundedCornerShape(16.dp)
        )
    }

    if (showStorageManagerSheet) {
        StorageManagerSheet(
            viewModel = viewModel,
            onDismiss = onDismissStorageManager
        )
    }

    if (showMagicMixHub) {
        MagicMixAiHubSheet(
            viewModel = viewModel,
            librarySummaryHint = librarySummaryHint,
            isLocalModeOnly = magicMixLocalMode,
            onOpenConfigDialog = onOpenAiConfigDialog,
            onNavigateToChannelDetails = onNavigateToChannelDetails,
            onDismiss = onDismissMagicMixHub
        )
    }

    if (showAiConfigDialog) {
        GeminiByokConfigDialog(
            viewModel = viewModel,
            onDismiss = onDismissAiConfigDialog,
            onConfiguredAndContinue = onOpenMagicMixHubAfterConfig,
            onContinueLocal = onContinueLocalMagicMix
        )
    }

    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = onDismissCreatePlaylist,
            title = { Text("Nova Playlist", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = onNewPlaylistNameChange,
                    placeholder = { Text("Nome da playlist") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmCreatePlaylist,
                    colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary)
                ) {
                    Text("Criar", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissCreatePlaylist) {
                    Text("Cancelar")
                }
            },
            containerColor = CleanSurface
        )
    }

    selectedMix?.let { mix ->
        ModalBottomSheet(
            onDismissRequest = onDismissMix,
            sheetState = sheetState,
            containerColor = CleanSurface
        ) {
            PlaylistDetailContent(
                title = mix.playlist.title,
                episodes = mix.episodes,
                onPlay = {
                    viewModel.playPlaylist(mix.episodes)
                    onDismissMix()
                },
                onRemoveEpisode = { epId: String -> viewModel.removeEpisodeFromMagicMix(mix.playlist.id, epId) },
                onDismiss = onDismissMix,
                viewModel = viewModel,
                onPlayEpisode = onPlayEpisode,
                onEpisodeDetail = { ep ->
                    onDismissMix()
                    onEpisodeDetail(ep)
                }
            )
        }
    }

    selectedManual?.let { playlist ->
        ModalBottomSheet(
            onDismissRequest = onDismissManual,
            sheetState = sheetState,
            containerColor = CleanSurface
        ) {
            PlaylistDetailContent(
                title = playlist.playlist.title,
                episodes = playlist.episodes,
                onPlay = {
                    viewModel.playPlaylist(playlist.episodes)
                    onDismissManual()
                },
                onRemoveEpisode = { epId: String -> viewModel.removeEpisodeFromPlaylist(playlist.playlist.id, epId) },
                onDismiss = onDismissManual,
                viewModel = viewModel,
                onPlayEpisode = onPlayEpisode,
                onEpisodeDetail = { ep ->
                    onDismissManual()
                    onEpisodeDetail(ep)
                }
            )
        }
    }
}
