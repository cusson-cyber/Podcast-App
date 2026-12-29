package com.example.ui.screens

import android.text.Html
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.api.RelatedEpisodeInsights
import com.example.data.database.Bookmark
import com.example.data.database.BookmarkHelper
import com.example.data.database.EpisodeChapter
import com.example.data.database.ManualPlaylistWithEpisodes
import com.example.data.database.PodcastEpisode
import com.example.data.rss.ChapterHelper
import com.example.ui.components.AddToPlaylistBottomSheet
import com.example.ui.components.BookmarkEditorDialog
import com.example.ui.components.BookmarkItemCard
import com.example.ui.components.ChapterRowItem
import com.example.ui.components.EpisodeAiInsightsSection
import com.example.ui.components.EpisodeQaInlineCard
import com.example.ui.components.MoreFromThisPodcastCarousel
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.viewmodel.CastViewModel

@Composable
internal fun EpisodeDetailBodySections(
    episode: PodcastEpisode,
    episodeBookmarks: List<Bookmark>,
    episodeChapters: List<EpisodeChapter>,
    isLoadingChaptersForEpisode: Boolean,
    isCurrentActive: Boolean,
    capturePositionMs: Long,
    hasAiKey: Boolean,
    isSummarizing: Boolean,
    transcript: String?,
    transcriptError: String?,
    transcriptInsight: String?,
    isTranscribing: Boolean,
    isSummarizingTranscript: Boolean,
    relatedInsights: RelatedEpisodeInsights?,
    isLoadingRelated: Boolean,
    waitingListIds: Set<String>,
    selectedFilterTab: String,
    viewModel: CastViewModel,
    onOpenAddBookmarkDialog: () -> Unit,
    onEditBookmark: (Bookmark) -> Unit,
    onNavigateToChannelDetails: (String) -> Unit,
    onNavigateToEpisodeDetail: (PodcastEpisode) -> Unit = { viewModel.playEpisode(it, forceFull = true) }
) {
    val context = LocalContext.current

    val showAll = selectedFilterTab == "Tudo"

    if (showAll) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            Text(
                text = "Notas do Episódio",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = CleanTextPrimary
            )
            Spacer(modifier = Modifier.height(16.dp))

            val cleanDescription = remember(episode.description) {
                Html.fromHtml(episode.description ?: "", Html.FROM_HTML_MODE_COMPACT).toString()
            }

            Text(
                text = cleanDescription,
                style = MaterialTheme.typography.bodyLarge,
                color = CleanTextSecondary,
                lineHeight = 26.sp
            )

            Spacer(modifier = Modifier.height(28.dp))
        }

        val allEpisodes = viewModel.allEpisodes.collectAsStateWithLifecycle(initialValue = emptyList()).value
        MoreFromThisPodcastCarousel(
            currentEpisode = episode,
            allEpisodes = allEpisodes,
            waitingListIds = waitingListIds,
            onPlayEpisode = { relEp ->
                com.example.data.api.NavigationStagingCache.stageEpisode(relEp)
                viewModel.playEpisode(relEp, forceFull = true)
            },
            onAddToQueue = { relEp -> viewModel.addToWaitingList(relEp) },
            onRemoveFromQueue = { relEp -> viewModel.removeFromWaitingList(relEp) },
            onOpenEpisodeDetail = { relEp ->
                com.example.data.api.NavigationStagingCache.stageEpisode(relEp)
                onNavigateToEpisodeDetail(relEp)
            }
        )
    }

    if (showAll || selectedFilterTab == "Marcadores") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Marcadores e Notas",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = CleanTextPrimary
                )
                FilledTonalButton(
                    onClick = onOpenAddBookmarkDialog,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Guardar", fontWeight = FontWeight.Bold)
                }
            }

            if (episodeBookmarks.isEmpty()) {
                Text(
                    text = "Guarde momentos exatos deste episódio com uma nota ou citação pessoal.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CleanTextSecondary
                )
            } else {
                episodeBookmarks.forEach { bookmark ->
                    BookmarkItemCard(
                        bookmark = bookmark,
                        showEpisodeHeader = false,
                        onPlayAtBookmark = { viewModel.playBookmark(bookmark, fallbackEpisode = episode) },
                        onEdit = { onEditBookmark(bookmark) },
                        onShare = { viewModel.shareBookmark(context, bookmark, fallbackEpisode = episode) },
                        onDelete = {
                            viewModel.deleteBookmark(bookmark)
                            Toast.makeText(context, "Marcador eliminado", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(28.dp))
    }

    if (showAll || selectedFilterTab == "Capítulos") {
        val activeChapterIdx = ChapterHelper.findCurrentChapterIndex(episodeChapters, capturePositionMs)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (episodeChapters.isNotEmpty()) "Capítulos (${episodeChapters.size})" else "Capítulos",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = CleanTextPrimary
                )
                if (hasAiKey && !isLoadingChaptersForEpisode) {
                    TextButton(
                        onClick = {
                            viewModel.generateAiChaptersForEpisode(episode) { count ->
                                val msg = if (count > 0) "$count capítulos gerados com IA" else "Não foi possível gerar capítulos."
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = if (episodeChapters.isEmpty()) "Gerar com IA" else "Recriar IA",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            if (isLoadingChaptersForEpisode && episodeChapters.isEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = CleanPrimary)
                    Text("A preparar capítulos...", style = MaterialTheme.typography.bodyMedium, color = CleanTextSecondary)
                }
            } else if (episodeChapters.isEmpty()) {
                Text(
                    text = "Sem capítulos nativos RSS. Toque em \"Gerar com IA\" para criar marcadores automáticos.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CleanTextSecondary
                )
            } else {
                if (showAll && episodeChapters.size > 2) {
                    com.example.ui.components.ChaptersCompactStrip(
                        chapters = episodeChapters,
                        currentPositionMs = capturePositionMs,
                        isCurrentActive = isCurrentActive,
                        onSelectChapter = { ch -> viewModel.seekToChapter(episode, ch) }
                    )
                }
                episodeChapters.forEachIndexed { idx, chapter ->
                    ChapterRowItem(
                        index = idx,
                        chapter = chapter,
                        isActive = isCurrentActive && idx == activeChapterIdx,
                        currentPositionMs = capturePositionMs,
                        onClick = { viewModel.seekToChapter(episode, chapter) }
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(28.dp))
    }

    if (showAll || selectedFilterTab == "IA & Resumo") {
        val qaHistories = viewModel.episodeQaHistories.collectAsStateWithLifecycle().value
        val qaStreaming = viewModel.episodeQaStreamingReplies.collectAsStateWithLifecycle().value
        val qaLoadingId = viewModel.episodeQaLoadingId.collectAsStateWithLifecycle().value
        val qaErrors = viewModel.episodeQaErrors.collectAsStateWithLifecycle().value
        val structuredTranscripts = viewModel.transcriptDelegate.structuredTranscripts.collectAsStateWithLifecycle().value
        val structuredSummaries = viewModel.transcriptDelegate.structuredSummaries.collectAsStateWithLifecycle().value
        val transcriptProgressMap = viewModel.transcriptProgress.collectAsStateWithLifecycle().value
        val transcriptStates = viewModel.transcriptStates.collectAsStateWithLifecycle().value
        val dataSaverConfirmIds = viewModel.transcriptDataSaverConfirmIds.collectAsStateWithLifecycle().value
        val epTranscriptState = transcriptStates[episode.id]
        val needsDataSaverConfirm = episode.id in dataSaverConfirmIds
        val hasCreatorTranscript = episode.transcriptUrl.isNotBlank() ||
            com.example.data.rss.CreatorTranscriptLinkExtractor.extractBestUrlFromShowNotes(episode.description).isNotBlank()
        var showSpotifyTranscript by androidx.compose.runtime.remember(episode.id) { androidx.compose.runtime.mutableStateOf(false) }
        var showByokForTranscript by androidx.compose.runtime.remember(episode.id) { androidx.compose.runtime.mutableStateOf(false) }
        var autoFetchedRss by androidx.compose.runtime.remember(episode.id) { androidx.compose.runtime.mutableStateOf(false) }
        val seekHandler: (Long) -> Unit = { ms ->
            if (isCurrentActive) viewModel.seekToMs(ms.toInt())
            else viewModel.playEpisode(episode, forceFull = true, initialPosition = ms)
        }
        EpisodeQaInlineCard(
            episode = episode,
            messages = qaHistories[episode.id].orEmpty(),
            streamingReply = qaStreaming[episode.id],
            isLoading = qaLoadingId == episode.id,
            errorMessage = qaErrors[episode.id],
            hasAiReady = hasAiKey,
            onAskQuestion = { q -> viewModel.askEpisodeQuestion(episode, q) },
            onSeekToTimestampMs = seekHandler,
            onClearHistory = { viewModel.clearEpisodeQa(episode.id) },
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        EpisodeAiInsightsSection(
            episode = episode,
            hasAiKey = hasAiKey,
            isSummarizing = isSummarizing,
            transcript = transcript,
            transcriptError = transcriptError,
            transcriptInsight = transcriptInsight,
            isTranscribing = isTranscribing,
            isSummarizingTranscript = isSummarizingTranscript,
            relatedInsights = relatedInsights,
            isLoadingRelated = isLoadingRelated,
            waitingListIds = waitingListIds,
            onGenerateSummary = { force -> viewModel.transcriptDelegate.generateEpisodeSummary(episode, forceRefresh = force, chapters = episodeChapters) },
            onGenerateTranscript = {
                if (!hasCreatorTranscript && !hasAiKey) showByokForTranscript = true
                else viewModel.generateTranscript(episode)
            },
            onSummarizeTranscript = { viewModel.summarizeTranscriptWithGemini(episode) },
            onLoadRelated = { force -> viewModel.loadRelatedInsights(episode, forceRefresh = force) },
            onOpenChannel = { ch ->
                com.example.data.api.NavigationStagingCache.stageChannel(ch)
                val target = com.example.data.api.AppleIdAndUrlHelper.resolveChannelNavTarget(
                    feedUrl = ch.feedUrl,
                    channelId = ch.channelId,
                    creatorName = ch.title
                )
                if (target.isNotBlank()) onNavigateToChannelDetails(target)
            },
            onPlayEpisode = { relEp ->
                com.example.data.api.NavigationStagingCache.stageEpisode(relEp)
                viewModel.playEpisode(relEp, forceFull = true)
            },
            onAddToQueue = { relEp -> viewModel.addToWaitingList(relEp) },
            structuredTranscript = structuredTranscripts[episode.id],
            structuredSummary = structuredSummaries[episode.id],
            chapters = episodeChapters,
            currentPositionMs = capturePositionMs,
            initialFollowPlayback = remember { com.example.data.repository.TranscriptSyncPreferences.isAutoFollowEnabled(context) },
            onFollowPlaybackChanged = { enabled ->
                com.example.data.repository.TranscriptSyncPreferences.setAutoFollowEnabled(context, enabled)
            },
            onSeekToMs = seekHandler,
            transcriptProgress = transcriptProgressMap[episode.id],
            onExpandTranscript = { showSpotifyTranscript = true },
            transcriptStatus = epTranscriptState?.status
                ?: structuredTranscripts[episode.id]?.status
                ?: com.example.data.database.AiLoadStatus.IDLE,
            needsDataSaverConfirmation = needsDataSaverConfirm,
            onRegenerateTranscript = { viewModel.generateTranscript(episode, forceRefresh = true) },
            onCancelTranscript = { viewModel.cancelTranscript(episode.id) },
            onConfirmMeteredTranscript = { viewModel.generateTranscript(episode, bypassDataSaver = true) },
            onDismissMeteredTranscript = { viewModel.dismissTranscriptDataSaverPrompt(episode.id) }
        )
        if (showSpotifyTranscript) {
            val liveDurMs = com.example.core.player.PlaybackManager.totalDurationMs.collectAsStateWithLifecycle().value
            val livePlaying = com.example.core.player.PlaybackManager.isPlaying.collectAsStateWithLifecycle().value
            val aiCredStatus = viewModel.aiCredentialStatus.collectAsStateWithLifecycle().value
            androidx.compose.runtime.LaunchedEffect(episode.id, hasCreatorTranscript) {
                if (!autoFetchedRss && hasCreatorTranscript && structuredTranscripts[episode.id] == null && !isTranscribing) {
                    autoFetchedRss = true
                    viewModel.generateTranscript(episode, creatorOnly = true)
                }
            }
            com.example.ui.components.SpotifyTranscriptSheet(
                episodeTitle = episode.title,
                creatorName = episode.creatorName,
                artworkUrl = episode.creatorAvatar,
                transcript = structuredTranscripts[episode.id],
                rawFallbackTranscript = transcript,
                chapters = episodeChapters,
                positionMs = capturePositionMs,
                durationMs = if (isCurrentActive && liveDurMs > 0L) liveDurMs else episode.fullDurationMs,
                isPlaying = isCurrentActive && livePlaying,
                isTranscribing = isTranscribing,
                progress = transcriptProgressMap[episode.id],
                transcriptError = transcriptError,
                transcriptStatus = epTranscriptState?.status
                    ?: structuredTranscripts[episode.id]?.status
                    ?: com.example.data.database.AiLoadStatus.IDLE,
                hasRssTranscript = hasCreatorTranscript,
                hasAiKey = aiCredStatus.hasAnyAsrCredential,
                needsDataSaverConfirmation = needsDataSaverConfirm,
                initialFollowPlayback = remember { com.example.data.repository.TranscriptSyncPreferences.isAutoFollowEnabled(context) },
                onFollowPlaybackChanged = { enabled ->
                    com.example.data.repository.TranscriptSyncPreferences.setAutoFollowEnabled(context, enabled)
                },
                onSeekToMs = seekHandler,
                onTogglePlayPause = {
                    if (isCurrentActive) viewModel.togglePlayPause()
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
                onDismiss = { showSpotifyTranscript = false }
            )
        }
        if (showByokForTranscript) {
            com.example.ui.components.GeminiByokConfigDialog(
                viewModel = viewModel,
                onDismiss = { showByokForTranscript = false },
                onConfiguredAndContinue = {
                    showByokForTranscript = false
                    viewModel.generateTranscript(episode)
                }
            )
        }
        Spacer(modifier = Modifier.height(28.dp))
    }
}

@Composable
internal fun EpisodeDetailModals(
    episode: PodcastEpisode,
    manualPlaylists: List<ManualPlaylistWithEpisodes>,
    capturePositionMs: Long,
    showPlaylistSheet: Boolean,
    showAddBookmarkDialog: Boolean,
    editingBookmark: Bookmark?,
    viewModel: CastViewModel,
    onDismissPlaylistSheet: () -> Unit,
    onDismissAddBookmark: () -> Unit,
    onDismissEditBookmark: () -> Unit
) {
    val context = LocalContext.current

    if (showPlaylistSheet) {
        AddToPlaylistBottomSheet(
            episodeId = episode.id,
            playlists = manualPlaylists,
            onDismiss = onDismissPlaylistSheet,
            onAddToPlaylist = { playlistId ->
                viewModel.addEpisodeToPlaylist(playlistId, episode.id)
                Toast.makeText(context, "Adicionado à playlist", Toast.LENGTH_SHORT).show()
            },
            onCreatePlaylist = { name ->
                viewModel.createManualPlaylist(name)
                Toast.makeText(context, "Playlist \"$name\" criada", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showAddBookmarkDialog) {
        BookmarkEditorDialog(
            initialTimestampMs = capturePositionMs,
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
            onDismiss = onDismissEditBookmark,
            onSave = { _, newNote ->
                viewModel.updateBookmarkNote(targetBookmark, newNote)
                onDismissEditBookmark()
                Toast.makeText(context, "Nota atualizada", Toast.LENGTH_SHORT).show()
            }
        )
    }
}
