package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.viewmodel.CastViewModel
import kotlinx.coroutines.launch

@Composable
fun InboxScreen(
    viewModel: CastViewModel,
    onBack: () -> Unit,
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onEpisodeDetail: (PodcastEpisode) -> Unit
) {
    val inboxEpisodes by viewModel.triage.inboxEpisodes.collectAsStateWithLifecycle()
    val archivedEpisodes by viewModel.triage.archivedEpisodes.collectAsStateWithLifecycle()
    val lastUndo by viewModel.triage.lastUndo.collectAsStateWithLifecycle()

    InboxScreenContent(
        inboxEpisodes = inboxEpisodes,
        archivedEpisodes = archivedEpisodes,
        undoMessage = lastUndo?.label,
        onBack = onBack,
        onPlayEpisode = onPlayEpisode,
        onEpisodeDetail = onEpisodeDetail,
        onPlayNext = { viewModel.triage.triagePlayNext(it) },
        onPlayLast = { viewModel.triage.triagePlayLast(it) },
        onArchive = { viewModel.triage.triageArchive(it) },
        onRestore = { viewModel.triage.toggleArchive(it) },
        onArchiveAll = { viewModel.triage.archiveAllPending(inboxEpisodes) },
        onUndo = { viewModel.triage.restoreLastUndo() },
        onDismissUndo = { viewModel.triage.clearUndo() }
    )
}

@Composable
internal fun InboxScreenContent(
    inboxEpisodes: List<PodcastEpisode>,
    archivedEpisodes: List<PodcastEpisode>,
    undoMessage: String?,
    onBack: () -> Unit,
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onEpisodeDetail: (PodcastEpisode) -> Unit,
    onPlayNext: (PodcastEpisode) -> Unit,
    onPlayLast: (PodcastEpisode) -> Unit,
    onArchive: (PodcastEpisode) -> Unit,
    onRestore: (PodcastEpisode) -> Unit,
    onArchiveAll: () -> Unit,
    onUndo: () -> Unit,
    onDismissUndo: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(undoMessage) {
        if (!undoMessage.isNullOrBlank()) {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = undoMessage,
                actionLabel = "Desfazer",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                onUndo()
            } else {
                onDismissUndo()
            }
        }
    }

    val displayedEpisodes = if (selectedTab == 0) inboxEpisodes else archivedEpisodes

    Scaffold(
        containerColor = CleanBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("inbox_undo_snackbar")
            )
        },
        modifier = Modifier.testTag("inbox_screen")
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .statusBarsPadding()
                .widthIn(max = 760.dp)
                .background(CleanBackground)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("inbox_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Voltar",
                        tint = CleanTextPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Caixa de Entrada",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = CleanTextPrimary
                    )
                    Text(
                        text = if (inboxEpisodes.size == 1) "1 episódio pendente"
                        else "${inboxEpisodes.size} episódios pendentes",
                        fontSize = 12.sp,
                        color = CleanTextSecondary
                    )
                }
                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.testTag("inbox_overflow_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Mais opções da caixa de entrada",
                            tint = CleanTextPrimary
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Arquivar todos pendentes") },
                            leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null) },
                            enabled = inboxEpisodes.isNotEmpty(),
                            modifier = Modifier.testTag("inbox_archive_all_action"),
                            onClick = {
                                showOverflowMenu = false
                                onArchiveAll()
                                scope.launch {
                                    snackbarHostState.showSnackbar("Todos os pendentes foram arquivados")
                                }
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InboxSegmentTab(
                    label = "Pendentes (${inboxEpisodes.size})",
                    selected = selectedTab == 0,
                    tag = "inbox_tab_pending",
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.weight(1f)
                )
                InboxSegmentTab(
                    label = "Arquivados (${archivedEpisodes.size})",
                    selected = selectedTab == 1,
                    tag = "inbox_tab_archived",
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.weight(1f)
                )
            }

            if (selectedTab == 0 && inboxEpisodes.isNotEmpty()) {
                Text(
                    text = "Desliza para a direita para pôr no topo da fila ou esquerda para arquivar.",
                    fontSize = 11.sp,
                    color = CleanTextSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            if (displayedEpisodes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp)
                        .testTag("inbox_empty_state"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (selectedTab == 0) Icons.Default.Inbox else Icons.Default.Archive,
                            contentDescription = null,
                            tint = CleanPrimary,
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = if (selectedTab == 0) "Tudo em dia!" else "Nenhum episódio arquivado",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = CleanTextPrimary
                        )
                        Text(
                            text = if (selectedTab == 0) {
                                "Novos episódios dos seus podcasts subscritos vão aparecer aqui para triagem rápida."
                            } else {
                                "Episódios arquivados na triagem ou ao concluir a reprodução ficam guardados aqui."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = CleanTextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(displayedEpisodes, key = { "${selectedTab}_${it.id}" }) { ep ->
                        InboxTriageRow(
                            episode = ep,
                            isArchivedTab = selectedTab == 1,
                            onPlayNow = { onPlayEpisode(ep) },
                            onOpenDetail = { onEpisodeDetail(ep) },
                            onPlayNext = { onPlayNext(ep) },
                            onPlayLast = { onPlayLast(ep) },
                            onArchive = { onArchive(ep) },
                            onRestore = { onRestore(ep) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InboxSegmentTab(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) CleanPrimary else CleanSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) CleanPrimary else CleanOutline.copy(alpha = 0.22f)
        ),
        modifier = modifier
            .height(48.dp)
            .testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else CleanTextPrimary,
                maxLines = 1
            )
        }
    }
}
