package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.player.PlaybackManager
import com.example.data.database.Bookmark
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.CleanBackground
import com.example.ui.viewmodel.CastViewModel

@Composable
fun EpisodeDetailScreen(
    episode: PodcastEpisode,
    viewModel: CastViewModel,
    onBack: () -> Unit,
    onNavigateToChannelDetails: (String) -> Unit = {},
    onNavigateToEpisodeDetail: (PodcastEpisode) -> Unit = { viewModel.playEpisode(it, forceFull = true) }
) {
    val context = LocalContext.current
    val likedEpisodeIds by viewModel.likedEpisodeIds.collectAsStateWithLifecycle()
    val completedEpisodeIds by viewModel.completedEpisodeIds.collectAsStateWithLifecycle()
    val downloadedEpisodes by viewModel.downloadedEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val downloadingEpisodeIds by viewModel.downloadingEpisodeIds.collectAsStateWithLifecycle()
    val manualPlaylists by viewModel.manualPlaylists.collectAsStateWithLifecycle()
    val allBookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val episodeBookmarks = remember(allBookmarks, episode.id) {
        allBookmarks.filter { it.episodeId == episode.id }.sortedBy { it.timestampMs }
    }
    val waitingListIds by viewModel.waitingListIds.collectAsStateWithLifecycle()
    val activeMainEpisode by viewModel.activeEpisode.collectAsStateWithLifecycle()
    val isQueued = episode.id in waitingListIds
    val livePositionMs by PlaybackManager.currentPositionMs.collectAsStateWithLifecycle()
    val isCurrentActive = activeMainEpisode?.id == episode.id
    val capturePositionMs = if (isCurrentActive) livePositionMs else episode.playbackPositionMs

    val chaptersMap by viewModel.episodeChapters.collectAsStateWithLifecycle()
    val isLoadingChapters by viewModel.isLoadingChapters.collectAsStateWithLifecycle()
    val aiCredentialStatus by viewModel.aiCredentialStatus.collectAsStateWithLifecycle()
    val isSummarizing by viewModel.isSummarizing.collectAsStateWithLifecycle()
    val generatedTranscripts by viewModel.generatedTranscripts.collectAsStateWithLifecycle()
    val transcriptErrors by viewModel.transcriptErrors.collectAsStateWithLifecycle()
    val transcriptInsights by viewModel.transcriptInsights.collectAsStateWithLifecycle()
    val isTranscribing by viewModel.isTranscribing.collectAsStateWithLifecycle()
    val isSummarizingTranscript by viewModel.isSummarizingTranscript.collectAsStateWithLifecycle()
    val relatedInsightsMap by viewModel.relatedInsights.collectAsStateWithLifecycle()
    val isLoadingRelated by viewModel.isLoadingRelated.collectAsStateWithLifecycle()

    val resolvedEpisode = remember(episode, activeMainEpisode) {
        val active = activeMainEpisode
        if (active != null && active.id == episode.id && !active.summaryText.isNullOrBlank()) {
            active
        } else {
            episode
        }
    }
    val episodeChapters = chaptersMap[resolvedEpisode.id].orEmpty()
    LaunchedEffect(resolvedEpisode.id) {
        viewModel.loadChaptersForEpisode(resolvedEpisode)
        viewModel.loadCachedTranscriptAndQa(resolvedEpisode.id)
    }

    var showMoreMenu by remember { mutableStateOf(false) }
    var showPlaylistSheet by remember { mutableStateOf(false) }
    var showAddBookmarkDialog by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var editingBookmark by remember { mutableStateOf<Bookmark?>(null) }
    var selectedFilterTab by remember { mutableStateOf("Tudo") }

    val isLiked = resolvedEpisode.id in likedEpisodeIds || resolvedEpisode.isLiked
    val isCompleted = resolvedEpisode.id in completedEpisodeIds || resolvedEpisode.isListened
    val isDownloadedOnDevice = resolvedEpisode.isDownloaded || downloadedEpisodes.any { it.id == resolvedEpisode.id }
    val isDownloading = resolvedEpisode.id in downloadingEpisodeIds

    val onShareEpisode: () -> Unit = {
        viewModel.shareEpisode(
            context = context,
            episode = resolvedEpisode,
            currentPosMs = if (PlaybackManager.getCurrentEpisodeId() == resolvedEpisode.id) {
                PlaybackManager.currentPositionMs.value
            } else 0L
        )
    }

    Scaffold(
        topBar = {
            EpisodeDetailTopBar(
                isQueued = isQueued,
                showMoreMenu = showMoreMenu,
                onShowMoreMenuChange = { showMoreMenu = it },
                onBack = onBack,
                onPlayNext = { viewModel.playNextInQueue(resolvedEpisode) },
                onToggleQueue = {
                    if (isQueued) viewModel.removeFromWaitingList(resolvedEpisode)
                    else viewModel.addToWaitingList(resolvedEpisode)
                },
                onGenerateSummary = {
                    viewModel.generateEpisodeSummary(resolvedEpisode, forceRefresh = true)
                    Toast.makeText(context, "A gerar resumo inteligente...", Toast.LENGTH_SHORT).show()
                },
                onExportStudy = { showExportSheet = true }
            )
        },
        containerColor = CleanBackground
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            EpisodeDetailHeaderAndPlaySection(
                episode = resolvedEpisode,
                isQueued = isQueued,
                isDownloadedOnDevice = isDownloadedOnDevice,
                isDownloading = isDownloading,
                isLiked = isLiked,
                activeMainEpisodeId = activeMainEpisode?.id,
                capturePositionMs = capturePositionMs,
                selectedFilterTab = selectedFilterTab,
                onNavigateToChannelDetails = onNavigateToChannelDetails,
                onPlayOrTogglePause = {
                    if (activeMainEpisode?.id == resolvedEpisode.id) {
                        viewModel.togglePlayPause()
                    } else {
                        viewModel.playEpisode(resolvedEpisode, forceFull = true)
                    }
                },
                onToggleQueue = {
                    if (isQueued) viewModel.removeFromWaitingList(resolvedEpisode)
                    else viewModel.addToWaitingList(resolvedEpisode)
                },
                onDownloadClick = {
                    if (!isDownloading) viewModel.toggleSaveOfflineWithEpisode(resolvedEpisode)
                },
                onToggleLike = { viewModel.toggleLike(resolvedEpisode.id) },
                onShare = onShareEpisode,
                onFilterSelected = { selectedFilterTab = it }
            )



            Spacer(modifier = Modifier.height(24.dp))

            EpisodeDetailBodySections(
                episode = resolvedEpisode,
                episodeBookmarks = episodeBookmarks,
                episodeChapters = episodeChapters,
                isLoadingChaptersForEpisode = isLoadingChapters == resolvedEpisode.id,
                isCurrentActive = isCurrentActive,
                capturePositionMs = capturePositionMs,
                hasAiKey = aiCredentialStatus.isAnyAiAvailable,
                isSummarizing = isSummarizing == resolvedEpisode.id,
                transcript = generatedTranscripts[resolvedEpisode.id],
                transcriptError = transcriptErrors[resolvedEpisode.id],
                transcriptInsight = transcriptInsights[resolvedEpisode.id],
                isTranscribing = isTranscribing == resolvedEpisode.id,
                isSummarizingTranscript = isSummarizingTranscript == resolvedEpisode.id,
                relatedInsights = relatedInsightsMap[resolvedEpisode.id],
                isLoadingRelated = isLoadingRelated == resolvedEpisode.id,
                waitingListIds = waitingListIds,
                selectedFilterTab = selectedFilterTab,
                viewModel = viewModel,
                onOpenAddBookmarkDialog = { showAddBookmarkDialog = true },
                onEditBookmark = { editingBookmark = it },
                onNavigateToChannelDetails = onNavigateToChannelDetails,
                onNavigateToEpisodeDetail = onNavigateToEpisodeDetail
            )
        }
    }

    EpisodeDetailModals(
        episode = episode,
        manualPlaylists = manualPlaylists,
        capturePositionMs = capturePositionMs,
        showPlaylistSheet = showPlaylistSheet,
        showAddBookmarkDialog = showAddBookmarkDialog,
        editingBookmark = editingBookmark,
        viewModel = viewModel,
        onDismissPlaylistSheet = { showPlaylistSheet = false },
        onDismissAddBookmark = { showAddBookmarkDialog = false },
        onDismissEditBookmark = { editingBookmark = null }
    )

    if (showExportSheet) {
        val structuredTranscripts = viewModel.transcriptDelegate.structuredTranscripts.collectAsStateWithLifecycle().value
        val structuredSummaries = viewModel.transcriptDelegate.structuredSummaries.collectAsStateWithLifecycle().value
        val qaHistories = viewModel.episodeQaHistories.collectAsStateWithLifecycle().value
        val exportBundle = remember(
            resolvedEpisode,
            episodeBookmarks,
            episodeChapters,
            structuredSummaries,
            generatedTranscripts,
            structuredTranscripts,
            qaHistories
        ) {
            com.example.data.repository.EpisodeStudyExportBundle(
                episode = resolvedEpisode,
                bookmarks = episodeBookmarks,
                chapters = episodeChapters,
                structuredSummary = structuredSummaries[resolvedEpisode.id],
                rawSummaryText = resolvedEpisode.summaryText,
                structuredTranscript = structuredTranscripts[resolvedEpisode.id],
                rawTranscript = generatedTranscripts[resolvedEpisode.id],
                qaMessages = qaHistories[resolvedEpisode.id].orEmpty()
            )
        }
        com.example.ui.components.EpisodeStudyExportSheet(
            bundle = exportBundle,
            onDismiss = { showExportSheet = false }
        )
    }
}
