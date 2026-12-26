package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.SmartFolderPrefsHelper
import com.example.data.repository.SmartFolderRuleEngine
import com.example.ui.components.AutoSmartFolderDialog
import com.example.ui.components.CreateManualFolderDialog
import com.example.ui.components.DynamicSmartFolderRuleDialog
import com.example.ui.components.ManageFolderPodcastsSheet
import com.example.ui.components.SmartFolderOptionsSheet
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.viewmodel.CastViewModel

private enum class FolderFilterMode(val label: String) {
    ALL("Todas"),
    PINNED("Fixadas"),
    DYNAMIC("Dinâmicas"),
    MANUAL("Manuais")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartFoldersScreen(
    viewModel: CastViewModel,
    onBack: () -> Unit,
    onNavigateToFolderDetails: (String) -> Unit
) {
    val context = LocalContext.current
    val smartFolders by viewModel.smartFoldersWithPodcasts.collectAsStateWithLifecycle()
    val allEpisodes by viewModel.allEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val allSubscribed by viewModel.subscribedChannels.collectAsStateWithLifecycle()
    val downloadedIds by viewModel.downloadedEpisodeIds.collectAsStateWithLifecycle(initialValue = emptySet())
    val completedIds by viewModel.completedEpisodeIds.collectAsStateWithLifecycle(initialValue = emptySet())
    val prefsState by viewModel.folderCustomization.prefsState.collectAsStateWithLifecycle()

    var showCreateDialog by remember { mutableStateOf(false) }
    var showAutoDialog by remember { mutableStateOf(false) }
    var showDynamicRuleDialog by remember { mutableStateOf(false) }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf(FolderFilterMode.ALL) }
    var isGridLayout by remember { mutableStateOf(true) }

    var optionsFolderId by remember { mutableStateOf<String?>(null) }
    var editingDynamicFolderId by remember { mutableStateOf<String?>(null) }
    var managingPodcastsFolderId by remember { mutableStateOf<String?>(null) }

    val allSnapshots = remember(smartFolders, prefsState, allEpisodes, allSubscribed, downloadedIds, completedIds) {
        SmartFolderPrefsHelper.computeSnapshots(
            foldersWithPodcasts = smartFolders,
            prefsState = prefsState,
            allEpisodes = allEpisodes,
            allSubscribedChannels = allSubscribed,
            downloadedIds = downloadedIds,
            completedIds = completedIds
        )
    }

    val filteredSnapshots = remember(allSnapshots, filterMode, searchQuery) {
        val q = searchQuery.trim()
        allSnapshots.filter { snap ->
            val matchesFilter = when (filterMode) {
                FolderFilterMode.ALL -> true
                FolderFilterMode.PINNED -> snap.customization.isPinned
                FolderFilterMode.DYNAMIC -> snap.isDynamic
                FolderFilterMode.MANUAL -> !snap.isDynamic
            }
            val matchesQuery = q.isBlank() ||
                snap.folder.title.contains(q, ignoreCase = true) ||
                snap.folder.description.contains(q, ignoreCase = true) ||
                snap.podcasts.any { it.title.contains(q, ignoreCase = true) }
            matchesFilter && matchesQuery
        }
    }

    val organizedShowCount = remember(allSnapshots) {
        allSnapshots.flatMap { it.podcasts.map { ch -> ch.feedUrl } }.distinct().size
    }
    val totalUnplayed = remember(allSnapshots) { allSnapshots.sumOf { it.unplayedCount } }
    val totalRemainingMs = remember(allSnapshots) { allSnapshots.sumOf { it.remainingDurationMs } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (isSearchExpanded) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Pesquisar pastas ou shows...") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("smart_folders_search_input")
                        )
                    } else {
                        Text(
                            text = "Suas Pastas",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = CleanTextPrimary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = CleanTextPrimary)
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (isSearchExpanded) {
                                isSearchExpanded = false
                                searchQuery = ""
                            } else {
                                isSearchExpanded = true
                            }
                        },
                        modifier = Modifier.testTag("smart_folders_search_toggle")
                    ) {
                        Icon(
                            if (isSearchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = if (isSearchExpanded) "Fechar pesquisa" else "Pesquisar pastas",
                            tint = CleanTextPrimary
                        )
                    }
                    IconButton(
                        onClick = { isGridLayout = !isGridLayout },
                        modifier = Modifier.testTag("smart_folders_layout_toggle")
                    ) {
                        Icon(
                            if (isGridLayout) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                            contentDescription = "Alternar visualização",
                            tint = CleanPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CleanBackground)
            )
        },
        containerColor = CleanBackground
    ) { paddingValues ->
        val columnsCount = if (isGridLayout) 2 else 1
        LazyVerticalGrid(
            columns = GridCells.Fixed(columnsCount),
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .testTag("smart_folders_grid"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(span = { GridItemSpan(columnsCount) }) {
                SmartFoldersSummaryHero(
                    folderCount = allSnapshots.size,
                    organizedPodcastCount = organizedShowCount,
                    totalUnplayed = totalUnplayed,
                    totalRemainingMs = totalRemainingMs,
                    onCreateDynamic = { showDynamicRuleDialog = true },
                    onCreateManual = { showCreateDialog = true },
                    onAutoGroup = { showAutoDialog = true }
                )
            }

            item(span = { GridItemSpan(columnsCount) }) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(FolderFilterMode.entries) { mode ->
                        FilterChip(
                            selected = filterMode == mode,
                            onClick = { filterMode = mode },
                            label = { Text(mode.label, fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("smart_folders_filter_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            item(span = { GridItemSpan(columnsCount) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Modelos inteligentes em 1 toque",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = CleanTextSecondary
                    )
                    SmartFoldersTemplatesStrip(
                        templates = viewModel.folderCustomization.templates,
                        existingTitles = allSnapshots.map { it.folder.title.lowercase() }.toSet(),
                        onApplyTemplate = { spec ->
                            viewModel.folderCustomization.createFromTemplate(spec.id)
                            Toast.makeText(context, "Pasta \"${spec.title}\" criada", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }

            item(span = { GridItemSpan(columnsCount) }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Suas Coleções (${filteredSnapshots.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = CleanTextPrimary
                    )
                    Text(
                        text = "Segure para personalizar",
                        style = MaterialTheme.typography.labelSmall,
                        color = CleanTextSecondary
                    )
                }
            }

            if (filteredSnapshots.isEmpty()) {
                item(span = { GridItemSpan(columnsCount) }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 44.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Filled.FolderSpecial,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = CleanOutline.copy(alpha = 0.28f)
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = if (allSnapshots.isEmpty()) "Ainda não tem pastas" else "Nenhuma pasta corresponde ao filtro",
                            style = MaterialTheme.typography.titleMedium,
                            color = CleanTextPrimary,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Use os botões acima ou um modelo em 1 toque para organizar os seus podcasts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CleanTextSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                    }
                }
            } else {
                items(filteredSnapshots, key = { it.folder.id }) { snap ->
                    val onPlayAll = {
                        if (snap.matchingEpisodes.isNotEmpty()) {
                            viewModel.playPlaylist(snap.matchingEpisodes)
                        } else {
                            Toast.makeText(context, "Nenhum episódio disponível nesta pasta.", Toast.LENGTH_SHORT).show()
                        }
                    }
                    if (isGridLayout) {
                        SmartFolderGridCard(
                            snapshot = snap,
                            onClick = { onNavigateToFolderDetails(snap.folder.id) },
                            onPlayAll = onPlayAll,
                            onOpenOptions = { optionsFolderId = snap.folder.id }
                        )
                    } else {
                        SmartFolderListRow(
                            snapshot = snap,
                            onClick = { onNavigateToFolderDetails(snap.folder.id) },
                            onPlayAll = onPlayAll,
                            onOpenOptions = { optionsFolderId = snap.folder.id }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateManualFolderDialog(
            viewModel = viewModel,
            onDismiss = { showCreateDialog = false }
        )
    }

    if (showAutoDialog) {
        AutoSmartFolderDialog(
            viewModel = viewModel,
            onDismiss = { showAutoDialog = false }
        )
    }

    if (showDynamicRuleDialog) {
        DynamicSmartFolderRuleDialog(
            viewModel = viewModel,
            onDismiss = { showDynamicRuleDialog = false }
        )
    }

    val activeOptions = allSnapshots.firstOrNull { it.folder.id == optionsFolderId }
    if (activeOptions != null) {
        val visibleIds = allSnapshots.map { it.folder.id }
        val idx = visibleIds.indexOf(activeOptions.folder.id)
        SmartFolderOptionsSheet(
            snapshot = activeOptions,
            canMoveBefore = idx > 0,
            canMoveAfter = idx in 0 until visibleIds.lastIndex,
            onDismiss = { optionsFolderId = null },
            onOpenDetails = { onNavigateToFolderDetails(activeOptions.folder.id) },
            onPlayAll = {
                if (activeOptions.matchingEpisodes.isNotEmpty()) {
                    viewModel.playPlaylist(activeOptions.matchingEpisodes)
                } else {
                    Toast.makeText(context, "Nenhum episódio disponível nesta pasta.", Toast.LENGTH_SHORT).show()
                }
            },
            onEnqueueUnplayed = {
                val added = viewModel.folderCustomization.enqueueFolderUnplayed(
                    activeOptions.matchingEpisodes,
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
                    activeOptions.matchingEpisodes,
                    completedIds,
                    downloadedIds
                )
                Toast.makeText(
                    context,
                    if (queued > 0) "A transferir $queued episódios" else "Sem novos episódios para transferir",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onSelectColor = { viewModel.folderCustomization.setFolderColor(activeOptions.folder.id, it, activeOptions.folder) },
            onSelectIcon = { viewModel.folderCustomization.setFolderIcon(activeOptions.folder.id, it, activeOptions.folder) },
            onTogglePin = { viewModel.folderCustomization.togglePinFolder(activeOptions.folder.id, activeOptions.folder) },
            onToggleBadge = { viewModel.folderCustomization.toggleUnplayedBadge(activeOptions.folder.id, activeOptions.folder) },
            onMoveBefore = { viewModel.folderCustomization.moveFolderInOrder(activeOptions.folder.id, visibleIds, -1) },
            onMoveAfter = { viewModel.folderCustomization.moveFolderInOrder(activeOptions.folder.id, visibleIds, 1) },
            onEditOrManagePodcasts = {
                if (activeOptions.isDynamic) editingDynamicFolderId = activeOptions.folder.id
                else managingPodcastsFolderId = activeOptions.folder.id
            },
            onDeleteFolder = { viewModel.deleteSmartFolder(activeOptions.folder) }
        )
    }

    val editingDynamic = allSnapshots.firstOrNull { it.folder.id == editingDynamicFolderId }
    if (editingDynamic != null) {
        DynamicSmartFolderRuleDialog(
            viewModel = viewModel,
            editingFolder = editingDynamic.folder,
            initialRule = SmartFolderRuleEngine.decodeRule(editingDynamic.folder.ruleJson),
            onDismiss = { editingDynamicFolderId = null }
        )
    }

    val managingManual = allSnapshots.firstOrNull { it.folder.id == managingPodcastsFolderId }
    if (managingManual != null) {
        val currentFeeds = managingManual.podcasts.map { it.feedUrl }.toSet()
        ManageFolderPodcastsSheet(
            folderTitle = managingManual.folder.title,
            allSubscribedChannels = allSubscribed,
            initialSelectedFeedUrls = currentFeeds,
            onSave = { desired ->
                viewModel.folderCustomization.replaceManualFolderPodcasts(
                    folderId = managingManual.folder.id,
                    currentFeedUrls = currentFeeds,
                    desiredFeedUrls = desired
                )
            },
            onDismiss = { managingPodcastsFolderId = null }
        )
    }
}
