package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.SmartFolderPrefsHelper
import com.example.data.repository.SmartFolderRuleEngine
import com.example.ui.components.CreateManualFolderDialog
import com.example.ui.components.DynamicSmartFolderRuleDialog
import com.example.ui.components.FolderCreateModeSheet
import com.example.ui.components.ManageFolderPodcastsSheet
import com.example.ui.components.SmartFolderOptionsSheet
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.viewmodel.CastViewModel

@Composable
internal fun PodcastsTabFoldersSection(
    viewModel: CastViewModel,
    selectedFolderId: String?,
    onNavigateToFolders: () -> Unit,
    onNavigateToFolderDetails: (String) -> Unit
) {
    val context = LocalContext.current
    val smartFolders by viewModel.smartFoldersWithPodcasts.collectAsStateWithLifecycle()
    val allEpisodes by viewModel.allEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val allSubscribed by viewModel.subscribedChannels.collectAsStateWithLifecycle()
    val downloadedIds by viewModel.downloadedEpisodeIds.collectAsStateWithLifecycle(initialValue = emptySet())
    val completedIds by viewModel.completedEpisodeIds.collectAsStateWithLifecycle(initialValue = emptySet())
    val prefsState by viewModel.folderCustomization.prefsState.collectAsStateWithLifecycle()

    val snapshots = remember(smartFolders, prefsState, allEpisodes, allSubscribed, downloadedIds, completedIds) {
        SmartFolderPrefsHelper.computeSnapshots(
            foldersWithPodcasts = smartFolders,
            prefsState = prefsState,
            allEpisodes = allEpisodes,
            allSubscribedChannels = allSubscribed,
            downloadedIds = downloadedIds,
            completedIds = completedIds
        )
    }

    var showCreateModeSheet by remember { mutableStateOf(false) }
    var showCreateManualDialog by remember { mutableStateOf(false) }
    var showCreateDynamicDialog by remember { mutableStateOf(false) }
    var optionsFolderId by remember { mutableStateOf<String?>(null) }
    var editingDynamicFolderId by remember { mutableStateOf<String?>(null) }
    var managingPodcastsFolderId by remember { mutableStateOf<String?>(null) }

    val selectedSnapshot = remember(snapshots, selectedFolderId) {
        snapshots.firstOrNull { it.folder.id == selectedFolderId }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .testTag("podcasts_folders_section")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Suas pastas",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Black,
                    color = CleanTextPrimary
                )
                if (snapshots.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = CleanPrimary.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "${snapshots.size}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = CleanPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { showCreateModeSheet = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("podcasts_quick_create_folder_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Nova", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CleanPrimary)
                }
                TextButton(
                    onClick = onNavigateToFolders,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("podcasts_manage_folders_btn")
                ) {
                    Text(
                        text = if (snapshots.isEmpty()) "Explorar" else "Gerir",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = CleanTextSecondary
                    )
                }
            }
        }

        if (snapshots.isEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    StarterFolderActionPill(
                        label = "Auto-agrupar biblioteca",
                        icon = Icons.Filled.AutoAwesome,
                        tint = CleanPrimary,
                        testTag = "podcasts_folders_autogroup_pill",
                        onClick = {
                            viewModel.folderCustomization.autoGroupTopCategories()
                            Toast.makeText(context, "Pastas criadas por categorias", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
                items(viewModel.folderCustomization.templates.take(2), key = { it.id }) { spec ->
                    val accent = SmartFolderPrefsHelper.resolveColor(spec.colorKey, isDynamic = true)
                    val icon = SmartFolderPrefsHelper.resolveIcon(spec.iconKey, isDynamic = true)
                    StarterFolderActionPill(
                        label = spec.title,
                        icon = icon,
                        tint = accent,
                        testTag = "podcasts_folder_starter_${spec.id}",
                        onClick = {
                            viewModel.folderCustomization.createFromTemplate(spec.id)
                            Toast.makeText(context, "Pasta \"${spec.title}\" criada", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(snapshots, key = { it.folder.id }) { snap ->
                    val isSelected = selectedFolderId == snap.folder.id
                    InlineFolderStripCard(
                        snapshot = snap,
                        isSelected = isSelected,
                        onClick = {
                            viewModel.updateSelectedFolderId(if (isSelected) null else snap.folder.id)
                        },
                        onLongClick = { optionsFolderId = snap.folder.id }
                    )
                }
            }

            if (selectedSnapshot != null) {
                Spacer(Modifier.height(8.dp))
                ActiveFolderFilterBanner(
                    snapshot = selectedSnapshot,
                    onPlayAll = {
                        if (selectedSnapshot.matchingEpisodes.isNotEmpty()) {
                            viewModel.playPlaylist(selectedSnapshot.matchingEpisodes)
                        } else {
                            Toast.makeText(context, "Sem episódios para reproduzir.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onOpenDetails = { onNavigateToFolderDetails(selectedSnapshot.folder.id) },
                    onClear = { viewModel.updateSelectedFolderId(null) }
                )
            }
        }
    }

    if (showCreateModeSheet) {
        FolderCreateModeSheet(
            templates = viewModel.folderCustomization.templates,
            existingTitles = snapshots.map { it.folder.title.lowercase() }.toSet(),
            onCreateDynamic = { showCreateDynamicDialog = true },
            onCreateManual = { showCreateManualDialog = true },
            onAutoGroup = {
                viewModel.folderCustomization.autoGroupTopCategories()
                Toast.makeText(context, "Pastas geradas a partir da biblioteca", Toast.LENGTH_SHORT).show()
            },
            onApplyTemplate = { spec ->
                viewModel.folderCustomization.createFromTemplate(spec.id)
                Toast.makeText(context, "Pasta \"${spec.title}\" criada", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showCreateModeSheet = false }
        )
    }

    if (showCreateManualDialog) {
        CreateManualFolderDialog(
            viewModel = viewModel,
            onDismiss = { showCreateManualDialog = false }
        )
    }

    if (showCreateDynamicDialog) {
        DynamicSmartFolderRuleDialog(
            viewModel = viewModel,
            onDismiss = { showCreateDynamicDialog = false }
        )
    }

    val activeOptionsSnapshot = snapshots.firstOrNull { it.folder.id == optionsFolderId }
    if (activeOptionsSnapshot != null) {
        val visibleIds = snapshots.map { it.folder.id }
        val idx = visibleIds.indexOf(activeOptionsSnapshot.folder.id)
        SmartFolderOptionsSheet(
            snapshot = activeOptionsSnapshot,
            canMoveBefore = idx > 0,
            canMoveAfter = idx in 0 until visibleIds.lastIndex,
            onDismiss = { optionsFolderId = null },
            onOpenDetails = { onNavigateToFolderDetails(activeOptionsSnapshot.folder.id) },
            onPlayAll = {
                if (activeOptionsSnapshot.matchingEpisodes.isNotEmpty()) {
                    viewModel.playPlaylist(activeOptionsSnapshot.matchingEpisodes)
                } else {
                    Toast.makeText(context, "Nenhum episódio disponível nesta pasta.", Toast.LENGTH_SHORT).show()
                }
            },
            onEnqueueUnplayed = {
                val added = viewModel.folderCustomization.enqueueFolderUnplayed(
                    activeOptionsSnapshot.matchingEpisodes,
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
                    activeOptionsSnapshot.matchingEpisodes,
                    completedIds,
                    downloadedIds
                )
                Toast.makeText(
                    context,
                    if (queued > 0) "A transferir $queued episódios" else "Sem novos episódios para transferir",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onSelectColor = { colorKey ->
                viewModel.folderCustomization.setFolderColor(
                    activeOptionsSnapshot.folder.id,
                    colorKey,
                    activeOptionsSnapshot.folder
                )
            },
            onSelectIcon = { iconKey ->
                viewModel.folderCustomization.setFolderIcon(
                    activeOptionsSnapshot.folder.id,
                    iconKey,
                    activeOptionsSnapshot.folder
                )
            },
            onTogglePin = {
                viewModel.folderCustomization.togglePinFolder(
                    activeOptionsSnapshot.folder.id,
                    activeOptionsSnapshot.folder
                )
            },
            onToggleBadge = {
                viewModel.folderCustomization.toggleUnplayedBadge(
                    activeOptionsSnapshot.folder.id,
                    activeOptionsSnapshot.folder
                )
            },
            onMoveBefore = {
                viewModel.folderCustomization.moveFolderInOrder(activeOptionsSnapshot.folder.id, visibleIds, -1)
            },
            onMoveAfter = {
                viewModel.folderCustomization.moveFolderInOrder(activeOptionsSnapshot.folder.id, visibleIds, 1)
            },
            onEditOrManagePodcasts = {
                if (activeOptionsSnapshot.isDynamic) {
                    editingDynamicFolderId = activeOptionsSnapshot.folder.id
                } else {
                    managingPodcastsFolderId = activeOptionsSnapshot.folder.id
                }
            },
            onDeleteFolder = {
                if (selectedFolderId == activeOptionsSnapshot.folder.id) {
                    viewModel.updateSelectedFolderId(null)
                }
                viewModel.deleteSmartFolder(activeOptionsSnapshot.folder)
            }
        )
    }

    val editingDynamicSnapshot = snapshots.firstOrNull { it.folder.id == editingDynamicFolderId }
    if (editingDynamicSnapshot != null) {
        DynamicSmartFolderRuleDialog(
            viewModel = viewModel,
            editingFolder = editingDynamicSnapshot.folder,
            initialRule = SmartFolderRuleEngine.decodeRule(editingDynamicSnapshot.folder.ruleJson),
            onDismiss = { editingDynamicFolderId = null }
        )
    }

    val managingSnapshot = snapshots.firstOrNull { it.folder.id == managingPodcastsFolderId }
    if (managingSnapshot != null) {
        val currentFeedUrls = managingSnapshot.podcasts.map { it.feedUrl }.toSet()
        ManageFolderPodcastsSheet(
            folderTitle = managingSnapshot.folder.title,
            allSubscribedChannels = allSubscribed,
            initialSelectedFeedUrls = currentFeedUrls,
            onSave = { desired ->
                viewModel.folderCustomization.replaceManualFolderPodcasts(
                    folderId = managingSnapshot.folder.id,
                    currentFeedUrls = currentFeedUrls,
                    desiredFeedUrls = desired
                )
            },
            onDismiss = { managingPodcastsFolderId = null }
        )
    }
}
