package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.player.PlaybackManager
import com.example.data.database.PodcastEpisode
import com.example.data.rss.ChapterHelper
import com.example.ui.components.ReturnToCurrentEpisodeBanner
import com.example.ui.components.UpNextQueueModalSheet
import com.example.ui.components.rememberAnimatedDynamicArtworkColors
import com.example.ui.theme.CleanPrimary
import com.example.ui.viewmodel.CastViewModel

@Composable
fun CarModeScreen(
    episode: PodcastEpisode,
    viewModel: CastViewModel,
    onExit: () -> Unit
) {
    BackHandler { onExit() }

    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val isEpisodeCompleted by viewModel.isEpisodeCompleted.collectAsStateWithLifecycle()
    val isLoadingAudio by viewModel.isLoadingAudio.collectAsStateWithLifecycle()
    val playbackProgress by viewModel.playbackProgress.collectAsStateWithLifecycle()
    val playbackSpeed by viewModel.playbackSpeed.collectAsStateWithLifecycle()
    val currentPosMs by PlaybackManager.currentPositionMs.collectAsStateWithLifecycle()
    val totalDurMs by PlaybackManager.totalDurationMs.collectAsStateWithLifecycle()
    val activeEpisode by viewModel.activeEpisode.collectAsStateWithLifecycle()
    val waitingList by viewModel.waitingList.collectAsStateWithLifecycle()
    val previousEpisodes by viewModel.previousEpisodes.collectAsStateWithLifecycle()
    val interruptedEpisode by viewModel.interruptedEpisode.collectAsStateWithLifecycle()
    val chaptersMap by viewModel.episodeChapters.collectAsStateWithLifecycle()
    val isSpeakingTts by viewModel.isSpeakingBriefing.collectAsStateWithLifecycle()
    val carContext = androidx.compose.ui.platform.LocalContext.current

    val effectiveEpisode = activeEpisode ?: episode
    LaunchedEffect(effectiveEpisode.id) {
        viewModel.loadChaptersForEpisode(effectiveEpisode)
    }

    val isCurrentActive = activeEpisode?.id == effectiveEpisode.id
    val isPlayingNow = isPlaying && isCurrentActive
    val isReplay = isCurrentActive && isEpisodeCompleted && !isPlayingNow
    val displayProgress = if (isCurrentActive) playbackProgress else 0f
    val effectiveDurMs = if (isCurrentActive && totalDurMs > 0L) totalDurMs else effectiveEpisode.fullDurationMs.coerceAtLeast(1L)
    val effectivePosMs = if (isCurrentActive) currentPosMs else effectiveEpisode.playbackPositionMs

    val chapters = chaptersMap[effectiveEpisode.id].orEmpty()
    val activeChapterIdx = ChapterHelper.findCurrentChapterIndex(chapters, effectivePosMs)
    val activeChapter = chapters.getOrNull(activeChapterIdx)

    val dynamicArtwork = rememberAnimatedDynamicArtworkColors(
        imageUrl = effectiveEpisode.creatorAvatar,
        defaultBg = CarBgTop,
        defaultAccent = CleanPrimary,
        isLightTheme = false,
        debounceMs = 0L
    )
    val accent = dynamicArtwork.accentColor
    val onAccent = if (accent.luminance() > 0.55f) Color(0xFF0B0E14) else Color.White

    var showCarQueueSheet by remember { mutableStateOf(false) }
    var showCarChaptersSheet by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(CarBgTop, CarBgBottom)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("car_mode_screen")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            val isWide = maxWidth >= 600.dp

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                CarModeTopBar(accent = accent, onExit = onExit)

                interruptedEpisode?.let { interrupted ->
                    Spacer(modifier = Modifier.height(6.dp))
                    ReturnToCurrentEpisodeBanner(
                        interrupted = interrupted,
                        onReturn = { viewModel.returnToInterruptedEpisode() }
                    )
                }

                CarModeEpisodeAndProgressSection(
                    effectiveEpisode = effectiveEpisode,
                    activeChapter = activeChapter,
                    activeChapterIdx = activeChapterIdx,
                    chaptersCount = chapters.size,
                    isWide = isWide,
                    accent = accent,
                    displayProgress = displayProgress,
                    effectivePosMs = effectivePosMs,
                    effectiveDurMs = effectiveDurMs,
                    onOpenChapters = { showCarChaptersSheet = true }
                )

                CarModePrimaryControls(
                    isWide = isWide,
                    isLoadingAudio = isLoadingAudio,
                    isCurrentActive = isCurrentActive,
                    isPlayingNow = isPlayingNow,
                    isReplay = isReplay,
                    accent = accent,
                    onAccent = onAccent,
                    onSkipBack = { viewModel.skipBackward10s() },
                    onPlayPause = {
                        if (isCurrentActive) viewModel.togglePlayPause()
                        else viewModel.playEpisode(effectiveEpisode, forceFull = true)
                    },
                    onSkipForward = { viewModel.skipForward10s() }
                )

                Spacer(modifier = Modifier.height(10.dp))

                CarModeSecondaryControls(
                    hasChapters = chapters.isNotEmpty(),
                    hasPreviousEpisodes = previousEpisodes.isNotEmpty(),
                    waitingListCount = waitingList.size,
                    playbackSpeed = playbackSpeed,
                    isSpeakingSummary = isSpeakingTts,
                    hasReadableSummary = !effectiveEpisode.summaryText.isNullOrBlank() || effectiveEpisode.description.isNotBlank(),
                    accent = accent,
                    onPrevChapter = { viewModel.skipToPreviousChapter(effectiveEpisode) },
                    onOpenChapters = { showCarChaptersSheet = true },
                    onNextChapter = { viewModel.skipToNextChapter(effectiveEpisode) },
                    onPlayPrevious = { viewModel.playPreviousEpisode() },
                    onOpenQueue = { showCarQueueSheet = true },
                    onSkipNextQueue = { viewModel.skipToNextInQueue() },
                    onCycleSpeed = { PlaybackManager.cyclePlaybackSpeed() },
                    onQuickBookmark = {
                        viewModel.addEpisodeBookmark(effectiveEpisode, effectivePosMs, "Marcador Modo Carro") {
                            android.widget.Toast.makeText(carContext, "Marcador guardado!", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    onToggleTtsSummary = {
                        if (isSpeakingTts) {
                            viewModel.stopTts()
                        } else {
                            val textToRead = effectiveEpisode.summaryText?.takeIf { it.isNotBlank() }
                                ?: effectiveEpisode.description
                            if (textToRead.isNotBlank()) {
                                viewModel.speakTtsText("${effectiveEpisode.title}. $textToRead")
                            } else {
                                android.widget.Toast.makeText(carContext, "Sem resumo disponível para leitura.", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
            }
        }
    }

    if (showCarChaptersSheet) {
        CarChaptersModalSheet(
            chapters = chapters,
            activeChapterIdx = activeChapterIdx,
            accent = accent,
            onSelectChapter = { ch ->
                viewModel.seekToChapter(effectiveEpisode, ch)
                showCarChaptersSheet = false
            },
            onDismiss = { showCarChaptersSheet = false }
        )
    }

    if (showCarQueueSheet) {
        UpNextQueueModalSheet(
            currentEpisode = effectiveEpisode,
            waitingList = waitingList,
            previousEpisodes = previousEpisodes,
            interruptedEpisode = interruptedEpisode,
            onPlayFromQueue = { qEp -> viewModel.playFromQueue(qEp) },
            onMoveItem = { from, to -> viewModel.moveWaitingListItem(from, to) },
            onRemoveFromQueue = { qEp -> viewModel.removeFromWaitingList(qEp) },
            onShuffleQueue = { viewModel.shuffleWaitingList() },
            onClearQueue = { viewModel.clearWaitingList() },
            onPlayPrevious = { prevEp -> viewModel.playPreviousEpisode(prevEp) },
            onReturnToInterrupted = { viewModel.returnToInterruptedEpisode() },
            onPlayNext = { ep -> viewModel.playNextInQueue(ep) },
            onAddToQueue = { ep -> viewModel.addToWaitingList(ep) },
            onDismiss = { showCarQueueSheet = false },
            onMovePreviousItem = { from, to -> viewModel.movePreviousEpisodeItem(from, to) },
            onRemovePrevious = { ep -> viewModel.removeFromPreviousEpisodes(ep) }
        )
    }
}
