package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.SmartFolderPrefsHelper
import com.example.ui.components.DynamicFolderEpisodeRow
import com.example.ui.components.DynamicSmartFolderRuleDialog
import com.example.ui.components.ManageFolderPodcastsSheet
import com.example.ui.components.SmartFolderOptionsSheet
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.viewmodel.CastViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SmartFolderDetailScreen(
    viewModel: CastViewModel,
    folderId: String,
    onBack: () -> Unit,
    onNavigateToChannelDetails: (String) -> Unit,
    onPlayEpisode: (com.example.data.database.PodcastEpisode) -> Unit = { viewModel.playEpisode(it) },
    onEpisodeDetail: (com.example.data.database.PodcastEpisode) -> Unit = { viewModel.playEpisode(it) }
) {
    val folderWithPodcastsState by viewModel.getSmartFolderWithPodcasts(folderId).collectAsStateWithLifecycle(initialValue = null)
    val allEpisodes by viewModel.allEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val allSubscribed by viewModel.subscribedChannels.collectAsStateWithLifecycle()
    val channelStats by viewModel.channelStats.collectAsStateWithLifecycle()
    val downloadedIds by viewModel.downloadedEpisodeIds.collectAsStateWithLifecycle(initialValue = emptySet())
    val completedIds by viewModel.completedEpisodeIds.collectAsStateWithLifecycle(initialValue = emptySet())
    val prefsState by viewModel.folderCustomization.prefsState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showEditDialog by remember { mutableStateOf(false) }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var showManagePodcastsSheet by remember { mutableStateOf(false) }

    val snapshot = remember(folderWithPodcastsState, prefsState, allEpisodes, allSubscribed, downloadedIds, completedIds) {
        folderWithPodcastsState?.let { entry ->
            SmartFolderPrefsHelper.computeSnapshots(
                foldersWithPodcasts = listOf(entry),
                prefsState = prefsState,
                allEpisodes = allEpisodes,
                allSubscribedChannels = allSubscribed,
                downloadedIds = downloadedIds,
                completedIds = completedIds
            ).firstOrNull()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = CleanTextPrimary)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showOptionsSheet = true },
                        modifier = Modifier.testTag("folder_detail_customize_btn")
                    ) {
                        Icon(Icons.Filled.Palette, contentDescription = "Personalizar pasta", tint = snapshot?.accentColor ?: CleanPrimary)
                    }
                    IconButton(
                        onClick = { showEditDialog = true },
                        modifier = Modifier.testTag("folder_detail_edit_btn")
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Editar pasta", tint = CleanTextPrimary)
                    }
                    IconButton(
                        onClick = {
                            snapshot?.folder?.let {
                                viewModel.deleteSmartFolder(it)
                                onBack()
                            }
                        },
                        modifier = Modifier.testTag("folder_detail_delete_btn")
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Apagar pasta", tint = CleanLiveRed)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = CleanBackground
                )
            )
        },
        containerColor = CleanBackground
    ) { paddingValues ->
        snapshot?.let { snap ->
            val accent = snap.accentColor
            val onAccent = if (accent.luminance() > 0.55f) Color(0xFF111827) else Color.White
            val sortedPodcasts = remember(snap.podcasts, snap.customization.sortMode, channelStats) {
                SmartFolderPrefsHelper.sortFolderPodcasts(
                    podcasts = snap.podcasts,
                    sortMode = snap.customization.sortMode,
                    channelStats = channelStats
                )
            }

            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(310.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    accent.copy(alpha = 0.28f),
                                    accent.copy(alpha = 0.08f),
                                    CleanBackground
                                )
                            )
                        )
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = paddingValues.calculateBottomPadding())
                        .testTag("folder_detail_list"),
                    contentPadding = PaddingValues(top = 76.dp, bottom = 120.dp)
                ) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            FolderMosaicCover(
                                previewPodcasts = snap.previewPodcasts,
                                accentColor = accent,
                                folderIcon = snap.icon,
                                isPinned = snap.customization.isPinned,
                                unplayedCount = snap.unplayedCount,
                                showUnplayedBadge = snap.customization.showUnplayedBadge,
                                hasNew = snap.hasNew,
                                cornerRadius = 28.dp,
                                modifier = Modifier.size(172.dp)
                            )

                            Spacer(Modifier.height(18.dp))

                            Text(
                                text = snap.folder.title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Black,
                                color = CleanTextPrimary,
                                textAlign = TextAlign.Center
                            )

                            Spacer(Modifier.height(4.dp))

                            val remainLabel = SmartFolderPrefsHelper.formatDurationSummary(snap.remainingDurationMs)
                            Text(
                                text = if (snap.isDynamic) {
                                    "Dinâmica · ${snap.matchingEpisodes.size} ep. · ${snap.unplayedCount} por ouvir ($remainLabel)"
                                } else {
                                    "${snap.podcasts.size} podcasts · ${snap.unplayedCount} por ouvir ($remainLabel)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = CleanTextSecondary,
                                textAlign = TextAlign.Center
                            )

                            if (snap.ruleBadges.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    snap.ruleBadges.forEach { badge ->
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = accent.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = badge,
                                                color = accent,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(18.dp))

                            SmartFolderDetailActionBar(
                                accentColor = accent,
                                onAccentColor = onAccent,
                                isDynamic = snap.isDynamic,
                                onPlayAll = {
                                    if (snap.matchingEpisodes.isNotEmpty()) {
                                        viewModel.playPlaylist(snap.matchingEpisodes)
                                    } else {
                                        Toast.makeText(context, "Nenhum episódio disponível nesta pasta.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onEnqueue = {
                                    val added = viewModel.folderCustomization.enqueueFolderUnplayed(
                                        snap.matchingEpisodes,
                                        completedIds
                                    )
                                    Toast.makeText(
                                        context,
                                        if (added > 0) "$added episódios adicionados à fila" else "Sem novos episódios por ouvir",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onDownloadNext = {
                                    val queued = viewModel.folderCustomization.downloadNextInFolder(
                                        snap.matchingEpisodes,
                                        completedIds,
                                        downloadedIds
                                    )
                                    Toast.makeText(
                                        context,
                                        if (queued > 0) "A transferir $queued episódios" else "Sem novos episódios para transferir",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onManage = {
                                    if (snap.isDynamic) showEditDialog = true else showManagePodcastsSheet = true
                                }
                            )

                            if (snap.folder.description.isNotBlank()) {
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = snap.folder.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CleanTextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    if (snap.isDynamic) {
                        item {
                            Spacer(Modifier.height(22.dp))
                            Text(
                                text = "EPISÓDIOS CORRESPONDENTES (${snap.matchingEpisodes.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = CleanTextSecondary,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                            )
                        }

                        if (snap.matchingEpisodes.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Nenhum episódio corresponde às regras atuais", color = CleanTextSecondary)
                                }
                            }
                        } else {
                            items(snap.matchingEpisodes.distinctBy { it.id }.take(60), key = { "dyn_ep_${it.id}" }) { episode ->
                                DynamicFolderEpisodeRow(
                                    episode = episode,
                                    onPlay = { onPlayEpisode(episode) },
                                    onDetail = {
                                        com.example.data.api.NavigationStagingCache.stageEpisode(episode)
                                        onEpisodeDetail(episode)
                                    }
                                )
                            }
                        }
                    } else {
                        item {
                            Spacer(Modifier.height(22.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "PODCASTS NA PASTA (${sortedPodcasts.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CleanTextSecondary,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 1.sp
                                )
                                TextButton(
                                    onClick = { showManagePodcastsSheet = true },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Adicionar / Remover", color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }

                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(
                                    listOf(
                                        "custom" to "Ordem",
                                        "recent" to "Mais novos",
                                        "unplayed" to "Por ouvir",
                                        "az" to "A - Z"
                                    )
                                ) { (mode, label) ->
                                    FilterChip(
                                        selected = snap.customization.sortMode == mode,
                                        onClick = {
                                            viewModel.folderCustomization.setFolderSortMode(snap.folder.id, mode, snap.folder)
                                        },
                                        label = { Text(label, fontSize = 12.sp) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("folder_sort_$mode")
                                    )
                                }
                            }
                        }

                        if (sortedPodcasts.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 40.dp, horizontal = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("Nenhum podcast adicionado", color = CleanTextSecondary)
                                    Spacer(Modifier.height(10.dp))
                                    Button(
                                        onClick = { showManagePodcastsSheet = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = onAccent),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Escolher Podcasts", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        } else {
                            items(sortedPodcasts.distinctBy { it.feedUrl }, key = { "pod_${it.feedUrl}" }) { podcast ->
                                val st = channelStats[podcast.feedUrl]
                                FolderDetailPodcastRow(
                                    podcast = podcast,
                                    accentColor = accent,
                                    unplayedCount = st?.unplayedCount ?: 0,
                                    progress = st?.progress ?: 0f,
                                    onClick = { onNavigateToChannelDetails(podcast.feedUrl) },
                                    onRemove = { viewModel.removePodcastFromSmartFolder(snap.folder.id, podcast.feedUrl) }
                                )
                            }
                        }
                    }
                }
            }

            if (showEditDialog) {
                if (snap.isDynamic) {
                    DynamicSmartFolderRuleDialog(
                        viewModel = viewModel,
                        editingFolder = snap.folder,
                        initialRule = snap.rule,
                        onDismiss = { showEditDialog = false }
                    )
                } else {
                    RenameFolderAlertDialog(
                        initialTitle = snap.folder.title,
                        initialDescription = snap.folder.description,
                        onSave = { newTitle, newDesc ->
                            viewModel.updateSmartFolder(
                                snap.folder.copy(title = newTitle, description = newDesc)
                            )
                            showEditDialog = false
                        },
                        onDismiss = { showEditDialog = false }
                    )
                }
            }

            if (showOptionsSheet) {
                SmartFolderOptionsSheet(
                    snapshot = snap,
                    canMoveBefore = false,
                    canMoveAfter = false,
                    onDismiss = { showOptionsSheet = false },
                    onOpenDetails = { showOptionsSheet = false },
                    onPlayAll = {
                        if (snap.matchingEpisodes.isNotEmpty()) viewModel.playPlaylist(snap.matchingEpisodes)
                    },
                    onEnqueueUnplayed = {
                        viewModel.folderCustomization.enqueueFolderUnplayed(snap.matchingEpisodes, completedIds)
                    },
                    onDownloadNext = {
                        viewModel.folderCustomization.downloadNextInFolder(snap.matchingEpisodes, completedIds, downloadedIds)
                    },
                    onSelectColor = { viewModel.folderCustomization.setFolderColor(snap.folder.id, it, snap.folder) },
                    onSelectIcon = { viewModel.folderCustomization.setFolderIcon(snap.folder.id, it, snap.folder) },
                    onTogglePin = { viewModel.folderCustomization.togglePinFolder(snap.folder.id, snap.folder) },
                    onToggleBadge = { viewModel.folderCustomization.toggleUnplayedBadge(snap.folder.id, snap.folder) },
                    onMoveBefore = {},
                    onMoveAfter = {},
                    onEditOrManagePodcasts = {
                        if (snap.isDynamic) showEditDialog = true else showManagePodcastsSheet = true
                    },
                    onDeleteFolder = {
                        viewModel.deleteSmartFolder(snap.folder)
                        onBack()
                    }
                )
            }

            if (showManagePodcastsSheet) {
                val currentFeeds = snap.podcasts.map { it.feedUrl }.toSet()
                ManageFolderPodcastsSheet(
                    folderTitle = snap.folder.title,
                    allSubscribedChannels = allSubscribed,
                    initialSelectedFeedUrls = currentFeeds,
                    onSave = { desired ->
                        viewModel.folderCustomization.replaceManualFolderPodcasts(
                            folderId = snap.folder.id,
                            currentFeedUrls = currentFeeds,
                            desiredFeedUrls = desired
                        )
                    },
                    onDismiss = { showManagePodcastsSheet = false }
                )
            }
        }
    }
}
