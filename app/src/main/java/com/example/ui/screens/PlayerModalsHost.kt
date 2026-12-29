package com.example.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.Bookmark
import com.example.data.database.BookmarkHelper
import com.example.data.database.EpisodeChapter
import com.example.data.database.PodcastEpisode
import com.example.ui.components.AddToPlaylistBottomSheet
import com.example.ui.components.BookmarkEditorDialog
import com.example.ui.components.EpisodeBookmarksSheet
import com.example.ui.components.EpisodeChaptersSheet
import com.example.ui.components.EpisodeQaBottomSheet
import com.example.ui.components.GeminiByokConfigDialog
import com.example.ui.components.SpotifyTranscriptSheet
import com.example.ui.viewmodel.CastViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerModalsHost(
    episode: PodcastEpisode,
    viewModel: CastViewModel,
    context: Context,
    sheetState: SheetState,
    playbackSpeed: Float,
    volumeBoostGains: Int,
    isTrimSilenceEnabled: Boolean,
    silenceSavedSeconds: Int,
    sleepTimerTimeLeft: Int?,
    isSummarizing: String?,
    generatedTranscripts: Map<String, String>,
    transcriptInsights: Map<String, String>,
    transcriptErrors: Map<String, String>,
    isTranscribing: String?,
    isSummarizingTranscript: String?,
    isCurrentEpisodeActive: Boolean,
    displayProgress: Float,
    waitingList: List<PodcastEpisode>,
    episodeBookmarks: List<Bookmark>,
    currentBookmarkPositionMs: Long,
    chapters: List<EpisodeChapter>,
    isLoadingChapters: String?,
    showEffectsPopup: Boolean,
    showSummaryPopup: Boolean,
    showTranscriptPopup: Boolean,
    showAboutPopup: Boolean,
    showQueuePopup: Boolean,
    showAddToPlaylistSheet: Boolean,
    showBookmarksSheet: Boolean,
    showAddBookmarkDialog: Boolean,
    editingBookmark: Bookmark?,
    showChaptersSheet: Boolean,
    showQaSheet: Boolean = false,
    showToolbarReorderSheet: Boolean = false,
    toolbarOrderIds: List<String> = PlayerToolAction.DEFAULT_IDS,
    dynamicAccentColor: Color = com.example.ui.theme.CleanPrimary,
    onDismissEffects: () -> Unit,
    onDismissSummary: () -> Unit,
    onDismissTranscript: () -> Unit,
    onDismissAbout: () -> Unit,
    onDismissQueue: () -> Unit,
    onDismissAddToPlaylist: () -> Unit,
    onDismissBookmarks: () -> Unit,
    onOpenAddBookmark: () -> Unit,
    onDismissAddBookmark: () -> Unit,
    onEditBookmark: (Bookmark?) -> Unit,
    onDismissChapters: () -> Unit,
    onDismissQa: () -> Unit = {},
    onDismissToolbarReorder: () -> Unit = {},
    onNavigateToEpisode: (String) -> Unit
) {
    if (showEffectsPopup) {
        PlayerEffectsBottomSheet(
            playbackSpeed = playbackSpeed,
            volumeBoostGains = volumeBoostGains,
            isTrimSilenceEnabled = isTrimSilenceEnabled,
            silenceSavedSeconds = silenceSavedSeconds,
            sleepTimerTimeLeft = sleepTimerTimeLeft,
            viewModel = viewModel,
            onDismiss = onDismissEffects
        )
    }

    if (showSummaryPopup) {
        PlayerSummaryDialog(
            episode = episode,
            isSummarizing = isSummarizing,
            context = context,
            onGenerateSummary = { viewModel.generateSummary(episode, forceRefresh = true) },
            onDismiss = onDismissSummary
        )
    }

    if (showTranscriptPopup) {
        val activeTotalDurMs by com.example.core.player.PlaybackManager.totalDurationMs.collectAsStateWithLifecycle()
        val activePosMs by com.example.core.player.PlaybackManager.currentPositionMs.collectAsStateWithLifecycle()
        val activePlaying by com.example.core.player.PlaybackManager.isPlaying.collectAsStateWithLifecycle()
        val structuredTranscripts by viewModel.transcriptDelegate.structuredTranscripts.collectAsStateWithLifecycle()
        val transcriptProgressMap by viewModel.transcriptProgress.collectAsStateWithLifecycle()
        val transcriptStates by viewModel.transcriptStates.collectAsStateWithLifecycle()
        val dataSaverConfirmIds by viewModel.transcriptDataSaverConfirmIds.collectAsStateWithLifecycle()
        val aiCredStatus by viewModel.aiCredentialStatus.collectAsStateWithLifecycle()
        val effectiveDurMs = if (isCurrentEpisodeActive && activeTotalDurMs > 0L) activeTotalDurMs else episode.fullDurationMs
        val effectivePosMs = if (isCurrentEpisodeActive) activePosMs else (displayProgress * effectiveDurMs.coerceAtLeast(1L)).toLong()
        var showByokForTranscript by remember(episode.id) { mutableStateOf(false) }
        var autoFetchedRss by remember(episode.id) { mutableStateOf(false) }
        val hasCreatorTranscript = episode.transcriptUrl.isNotBlank() ||
            com.example.data.rss.CreatorTranscriptLinkExtractor.extractBestUrlFromShowNotes(episode.description).isNotBlank()
        LaunchedEffect(episode.id, hasCreatorTranscript) {
            if (!autoFetchedRss && hasCreatorTranscript && structuredTranscripts[episode.id] == null && isTranscribing != episode.id) {
                autoFetchedRss = true
                viewModel.generateTranscript(episode, creatorOnly = true)
            }
        }
        SpotifyTranscriptSheet(
            episodeTitle = episode.title,
            creatorName = episode.creatorName,
            artworkUrl = episode.creatorAvatar,
            transcript = structuredTranscripts[episode.id],
            rawFallbackTranscript = generatedTranscripts[episode.id],
            chapters = chapters,
            positionMs = effectivePosMs,
            durationMs = effectiveDurMs,
            isPlaying = isCurrentEpisodeActive && activePlaying,
            isTranscribing = isTranscribing == episode.id,
            progress = transcriptProgressMap[episode.id],
            transcriptError = transcriptErrors[episode.id],
            transcriptStatus = transcriptStates[episode.id]?.status
                ?: structuredTranscripts[episode.id]?.status
                ?: com.example.data.database.AiLoadStatus.IDLE,
            hasRssTranscript = hasCreatorTranscript,
            hasAiKey = aiCredStatus.hasAnyAsrCredential,
            needsDataSaverConfirmation = episode.id in dataSaverConfirmIds,
            initialFollowPlayback = com.example.data.repository.TranscriptSyncPreferences.isAutoFollowEnabled(context),
            onFollowPlaybackChanged = { enabled ->
                com.example.data.repository.TranscriptSyncPreferences.setAutoFollowEnabled(context, enabled)
            },
            onSeekToMs = { targetMs ->
                if (isCurrentEpisodeActive) viewModel.seekToMs(targetMs.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt())
                else viewModel.playEpisode(episode, forceFull = true, initialPosition = targetMs)
            },
            onTogglePlayPause = {
                if (isCurrentEpisodeActive) viewModel.togglePlayPause()
                else viewModel.playEpisode(episode, forceFull = true)
            },
            onGenerateTranscript = {
                if (!hasCreatorTranscript && !aiCredStatus.hasAnyAsrCredential) {
                    showByokForTranscript = true
                } else {
                    viewModel.generateTranscript(episode)
                }
            },
            onRegenerateTranscript = { viewModel.generateTranscript(episode, forceRefresh = true) },
            onCancelTranscript = { viewModel.cancelTranscript(episode.id) },
            onConfirmMeteredTranscript = { viewModel.generateTranscript(episode, bypassDataSaver = true) },
            onDismissMeteredTranscript = { viewModel.dismissTranscriptDataSaverPrompt(episode.id) },
            onDismiss = onDismissTranscript
        )
        if (showByokForTranscript) {
            GeminiByokConfigDialog(
                viewModel = viewModel,
                onDismiss = { showByokForTranscript = false },
                onConfiguredAndContinue = {
                    showByokForTranscript = false
                    viewModel.generateTranscript(episode)
                }
            )
        }
    }

    if (showAboutPopup) {
        PlayerAboutEpisodeSheet(
            episode = episode,
            sheetState = sheetState,
            context = context,
            onDismiss = onDismissAbout
        )
    }

    if (showQueuePopup) {
        PlayerQueueDialog(
            waitingList = waitingList,
            viewModel = viewModel,
            onDismiss = onDismissQueue
        )
    }



    if (showAddToPlaylistSheet) {
        val manualPlaylists by viewModel.manualPlaylists.collectAsStateWithLifecycle()
        AddToPlaylistBottomSheet(
            episodeId = episode.id,
            playlists = manualPlaylists,
            onDismiss = onDismissAddToPlaylist,
            onAddToPlaylist = { playlistId ->
                viewModel.addEpisodeToPlaylist(playlistId, episode.id)
                Toast.makeText(context, "Adicionado à playlist", Toast.LENGTH_SHORT).show()
            },
            onCreatePlaylist = { name -> viewModel.createManualPlaylist(name) }
        )
    }

    if (showBookmarksSheet) {
        EpisodeBookmarksSheet(
            episodeTitle = episode.title,
            bookmarks = episodeBookmarks,
            currentPositionMs = currentBookmarkPositionMs,
            onDismiss = onDismissBookmarks,
            onAddCurrentMoment = onOpenAddBookmark,
            onPlayAtBookmark = { bookmark ->
                viewModel.playBookmark(bookmark, fallbackEpisode = episode)
                onDismissBookmarks()
            },
            onEditBookmark = { bookmark -> onEditBookmark(bookmark) },
            onShareBookmark = { bookmark ->
                viewModel.shareBookmark(context, bookmark, fallbackEpisode = episode)
            },
            onDeleteBookmark = { bookmark ->
                viewModel.deleteBookmark(bookmark)
                Toast.makeText(context, "Marcador eliminado", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showAddBookmarkDialog) {
        BookmarkEditorDialog(
            initialTimestampMs = currentBookmarkPositionMs,
            maxDurationMs = episode.fullDurationMs,
            episodeTitle = episode.title,
            isEditing = false,
            onDismiss = onDismissAddBookmark,
            onSave = { tsMs, note ->
                viewModel.addEpisodeBookmark(episode, tsMs, note) {
                    Toast.makeText(context, "Marcador guardado!", Toast.LENGTH_SHORT).show()
                }
                onDismissAddBookmark()
            }
        )
    }

    editingBookmark?.let { targetBookmark ->
        BookmarkEditorDialog(
            initialTimestampMs = targetBookmark.timestampMs,
            maxDurationMs = episode.fullDurationMs,
            initialNote = BookmarkHelper.effectiveNote(targetBookmark),
            episodeTitle = episode.title,
            isEditing = true,
            onDismiss = { onEditBookmark(null) },
            onSave = { _, newNote ->
                viewModel.updateBookmarkNote(targetBookmark, newNote)
                onEditBookmark(null)
                Toast.makeText(context, "Nota atualizada", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showChaptersSheet) {
        val aiCredentialStatus by viewModel.aiCredentialStatus.collectAsStateWithLifecycle()
        EpisodeChaptersSheet(
            episodeTitle = episode.title,
            chapters = chapters,
            currentPositionMs = currentBookmarkPositionMs,
            isLoading = isLoadingChapters == episode.id,
            hasRemoteChaptersUrl = episode.chaptersUrl.isNotBlank(),
            onRefresh = { viewModel.loadChaptersForEpisode(episode, forceRefresh = true) },
            onSelectChapter = { chapter ->
                viewModel.seekToChapter(episode, chapter)
                onDismissChapters()
            },
            onDismiss = onDismissChapters,
            canGenerateAiChapters = aiCredentialStatus.isAnyAiAvailable,
            onGenerateAiChapters = {
                viewModel.generateAiChaptersForEpisode(episode) { count ->
                    val msg = if (count > 0) "$count capítulos gerados com IA" else "Não foi possível gerar capítulos."
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (showQaSheet) {
        val qaHistories by viewModel.episodeQaHistories.collectAsStateWithLifecycle()
        val qaStreaming by viewModel.episodeQaStreamingReplies.collectAsStateWithLifecycle()
        val qaLoadingId by viewModel.episodeQaLoadingId.collectAsStateWithLifecycle()
        val qaErrors by viewModel.episodeQaErrors.collectAsStateWithLifecycle()
        val aiCredentialStatus by viewModel.aiCredentialStatus.collectAsStateWithLifecycle()
        EpisodeQaBottomSheet(
            episode = episode,
            messages = qaHistories[episode.id].orEmpty(),
            streamingReply = qaStreaming[episode.id],
            isLoading = qaLoadingId == episode.id,
            errorMessage = qaErrors[episode.id],
            hasAiReady = aiCredentialStatus.isAnyAiAvailable,
            onAskQuestion = { q -> viewModel.askEpisodeQuestion(episode, q) },
            onSeekToTimestampMs = { ms ->
                if (isCurrentEpisodeActive) {
                    viewModel.seekToMs(ms.toInt())
                } else {
                    viewModel.playEpisode(episode, forceFull = true, initialPosition = ms)
                }
            },
            onClearHistory = { viewModel.clearEpisodeQa(episode.id) },
            onDismiss = onDismissQa
        )
    }

    if (showToolbarReorderSheet) {
        PlayerToolbarReorderSheet(
            currentOrderIds = toolbarOrderIds,
            accentColor = dynamicAccentColor,
            onUpdateOrder = { newOrder -> viewModel.updatePlayerToolbarOrder(newOrder) },
            onDismiss = onDismissToolbarReorder
        )
    }
}
