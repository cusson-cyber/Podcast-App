package com.example.feature.foryou

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.player.PlaybackManager
import com.example.data.repository.TranscriptSyncPreferences
import com.example.ui.components.EpisodeChaptersSheet
import com.example.ui.components.GeminiByokConfigDialog
import com.example.ui.components.SpotifyTranscriptSheet
import com.example.ui.viewmodel.CastViewModel

@Stable
internal class ForYouMediaToolsState {
    var showTranscript by mutableStateOf(false)
    var showChapters by mutableStateOf(false)

    fun openTranscript() {
        showChapters = false
        showTranscript = true
    }

    fun openChapters() {
        showTranscript = false
        showChapters = true
    }

    fun dismissAll() {
        showTranscript = false
        showChapters = false
    }
}

@Composable
internal fun rememberForYouMediaToolsState(): ForYouMediaToolsState =
    remember { ForYouMediaToolsState() }

@Composable
internal fun ForYouTranscriptAndChaptersHost(
    viewModel: CastViewModel,
    currentRec: PodcastRecommendation?,
    activePreviewId: String?,
    isPlaying: Boolean,
    state: ForYouMediaToolsState,
    onJumpToKeyMoment: (PodcastRecommendation, Long) -> Unit
) {
    val context = LocalContext.current
    val rec = currentRec ?: return
    val episode = remember(rec.id, rec.audio, rec.transcriptUrl, rec.chaptersUrl, rec.chaptersJson) {
        rec.toPodcastEpisode()
    }

    val chaptersMap by viewModel.episodeChapters.collectAsStateWithLifecycle()
    val isLoadingChaptersId by viewModel.isLoadingChapters.collectAsStateWithLifecycle()
    val structuredTranscripts by viewModel.transcriptDelegate.structuredTranscripts.collectAsStateWithLifecycle()
    val generatedTranscripts by viewModel.generatedTranscripts.collectAsStateWithLifecycle()
    val transcriptErrors by viewModel.transcriptErrors.collectAsStateWithLifecycle()
    val transcriptProgressMap by viewModel.transcriptProgress.collectAsStateWithLifecycle()
    val transcriptStates by viewModel.transcriptStates.collectAsStateWithLifecycle()
    val dataSaverConfirmIds by viewModel.transcriptDataSaverConfirmIds.collectAsStateWithLifecycle()
    val isTranscribingId by viewModel.isTranscribing.collectAsStateWithLifecycle()
    val aiCredentialStatus by viewModel.aiCredentialStatus.collectAsStateWithLifecycle()

    LaunchedEffect(rec.id) {
        viewModel.loadCachedTranscriptAndQa(rec.id)
        viewModel.loadChaptersForEpisode(episode)
    }

    BackHandler(enabled = state.showTranscript || state.showChapters) {
        state.dismissAll()
    }

    val isPreviewActive = activePreviewId == rec.id
    val livePosMs by PlaybackManager.currentPositionMs.collectAsStateWithLifecycle()
    val liveDurMs by PlaybackManager.totalDurationMs.collectAsStateWithLifecycle()
    val effectivePosMs = if (isPreviewActive) livePosMs else 0L
    val effectiveDurMs = if (isPreviewActive && liveDurMs > 0L) liveDurMs else episode.fullDurationMs
    val chapters = chaptersMap[rec.id].orEmpty()
    val hasCreatorTranscript = rec.transcriptUrl.isNotBlank() ||
        com.example.data.rss.CreatorTranscriptLinkExtractor.extractBestUrlFromShowNotes(rec.description).isNotBlank()

    if (state.showTranscript) {
        var showByokForTranscript by remember(rec.id) { mutableStateOf(false) }
        var autoFetchedRss by remember(rec.id) { mutableStateOf(false) }
        LaunchedEffect(rec.id, hasCreatorTranscript) {
            if (!autoFetchedRss && hasCreatorTranscript && structuredTranscripts[rec.id] == null && isTranscribingId != rec.id) {
                autoFetchedRss = true
                viewModel.generateTranscript(episode, creatorOnly = true)
            }
        }
        SpotifyTranscriptSheet(
            episodeTitle = rec.title,
            creatorName = rec.author,
            artworkUrl = rec.imageUrl,
            transcript = structuredTranscripts[rec.id],
            rawFallbackTranscript = generatedTranscripts[rec.id],
            chapters = chapters,
            positionMs = effectivePosMs,
            durationMs = effectiveDurMs,
            isPlaying = isPreviewActive && isPlaying,
            isTranscribing = isTranscribingId == rec.id,
            progress = transcriptProgressMap[rec.id],
            transcriptError = transcriptErrors[rec.id],
            transcriptStatus = transcriptStates[rec.id]?.status
                ?: structuredTranscripts[rec.id]?.status
                ?: com.example.data.database.AiLoadStatus.IDLE,
            hasRssTranscript = hasCreatorTranscript,
            hasAiKey = aiCredentialStatus.hasAnyAsrCredential,
            needsDataSaverConfirmation = rec.id in dataSaverConfirmIds,
            initialFollowPlayback = remember { TranscriptSyncPreferences.isAutoFollowEnabled(context) },
            onFollowPlaybackChanged = { enabled ->
                TranscriptSyncPreferences.setAutoFollowEnabled(context, enabled)
            },
            onSeekToMs = { targetMs -> onJumpToKeyMoment(rec, targetMs) },
            onTogglePlayPause = { viewModel.toggleForYouPreviewPlayPause(episode) },
            onGenerateTranscript = {
                if (!hasCreatorTranscript && !aiCredentialStatus.hasAnyAsrCredential) {
                    showByokForTranscript = true
                } else {
                    viewModel.generateTranscript(episode)
                }
            },
            onRegenerateTranscript = { viewModel.generateTranscript(episode, forceRefresh = true) },
            onCancelTranscript = { viewModel.cancelTranscript(rec.id) },
            onConfirmMeteredTranscript = { viewModel.generateTranscript(episode, bypassDataSaver = true) },
            onDismissMeteredTranscript = { viewModel.dismissTranscriptDataSaverPrompt(rec.id) },
            onOpenChapters = { state.openChapters() },
            onDismiss = { state.showTranscript = false }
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

    if (state.showChapters) {
        EpisodeChaptersSheet(
            episodeTitle = rec.title,
            chapters = chapters,
            currentPositionMs = effectivePosMs,
            isLoading = isLoadingChaptersId == rec.id,
            hasRemoteChaptersUrl = rec.chaptersUrl.isNotBlank(),
            onRefresh = { viewModel.loadChaptersForEpisode(episode, forceRefresh = true) },
            onSelectChapter = { chapter ->
                onJumpToKeyMoment(rec, chapter.startTimeMs)
                state.showChapters = false
            },
            onDismiss = { state.showChapters = false },
            canGenerateAiChapters = aiCredentialStatus.hasUserApiKey,
            onGenerateAiChapters = {
                viewModel.generateAiChaptersForEpisode(episode)
            }
        )
    }
}
