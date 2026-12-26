package com.example.ui.viewmodel

import android.app.Application
import com.example.core.player.InterruptedEpisodeState
import com.example.core.player.PlaybackManager
import com.example.core.player.UpNextQueueState
import com.example.core.player.UpNextQueueStateHelper
import com.example.data.UserPreferencesRepository
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import com.example.feature.foryou.PodcastRecommendation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class CastPlaybackQueueOperations(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: CastRepository,
    private val userPrefs: UserPreferencesRepository,
    private val getFeedEpisodes: () -> List<PodcastEpisode>,
    private val findRecommendationById: (String) -> PodcastRecommendation?,
    private val waitingList: MutableStateFlow<List<PodcastEpisode>>,
    private val previousEpisodes: MutableStateFlow<List<PodcastEpisode>>,
    private val interruptedEpisode: MutableStateFlow<InterruptedEpisodeState?>,
    private val pendingReturnEpisode: MutableStateFlow<InterruptedEpisodeState?>,
    private val queueEvents: MutableSharedFlow<String>,
    private val isEpisodeUnfinished: (PodcastEpisode?, Long) -> Boolean,
    private val updatePendingReturn: (InterruptedEpisodeState?) -> Unit,
    private val persistQueueAndPrevious: (List<PodcastEpisode>, List<PodcastEpisode>, InterruptedEpisodeState?) -> Unit,
    private val playEpisodeNow: (PodcastEpisode, Boolean, Long?, Boolean) -> Unit,
    private val resetConsecutiveAutoAdvanceErrors: () -> Unit
) {

    fun currentQueueState(): UpNextQueueState = UpNextQueueState(
        currentEpisode = PlaybackManager.mainActiveEpisode.value,
        waitingList = waitingList.value,
        previousEpisodes = previousEpisodes.value,
        interrupted = interruptedEpisode.value
    )

    fun handleEpisodeCompleted(finishedEp: PodcastEpisode?) {
        if (PlaybackManager.isForYouPreview.value) return

        // Always remove any episode played in its entirety from the Up Next playback queue
        val cleanedWaiting = UpNextQueueStateHelper.removeEpisodeFromWaitingList(waitingList.value, finishedEp?.id)
        if (cleanedWaiting.size != waitingList.value.size) {
            persistQueueAndPrevious(cleanedWaiting, previousEpisodes.value, interruptedEpisode.value)
        }
        if (finishedEp != null && finishedEp.feedUrl.isNotBlank()) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val profile = com.example.data.repository.PodcastPlaybackProfileRepository
                        .getInstance(application)
                        .getProfile(finishedEp.feedUrl)
                    if (profile?.autoArchiveOnComplete == true) {
                        com.example.data.database.AppDatabase.getDatabase(application)
                            .episodeDao()
                            .updateTriageState(
                                id = finishedEp.id,
                                state = com.example.data.database.EpisodeTriageState.ARCHIVED.storageValue,
                                timestampMs = System.currentTimeMillis()
                            )
                    }
                }
            }
        }

        // 1. If user stepped back to a previous episode and it finished -> return to interruptedEpisode
        val interrupted = interruptedEpisode.value
        if (interrupted != null && interrupted.episode.id != finishedEp?.id) {
            PlaybackManager.playAutoplayBeep()
            if (returnToInterruptedEpisode(finishedEp)) {
                queueEvents.tryEmit("A retomar: ${interrupted.episode.title}")
                return
            }
        }

        // 2. If user started an interrupting episode while another unfinished episode was active -> return to it
        val pending = pendingReturnEpisode.value
        if (pending != null && pending.episode.id != finishedEp?.id) {
            scope.launch {
                val completedIds = runCatching { userPrefs.completedEpisodeIdsFlow.first() }.getOrDefault(emptySet())
                val dbEp = withContext(Dispatchers.IO) { repository.getEpisodeById(pending.episode.id) } ?: pending.episode
                val stillUnfinished = dbEp.id !in completedIds && isEpisodeUnfinished(dbEp, pending.positionMs)
                updatePendingReturn(null)
                if (stillUnfinished) {
                    resetConsecutiveAutoAdvanceErrors()
                    PlaybackManager.playAutoplayBeep()
                    val nextPrevious = UpNextQueueStateHelper.pushPrevious(
                        previousEpisodes = previousEpisodes.value,
                        episode = finishedEp,
                        excludeId = dbEp.id
                    )
                    persistQueueAndPrevious(waitingList.value, nextPrevious, interruptedEpisode.value)
                    PlaybackManager.playEpisode(
                        application,
                        dbEp.copy(playbackPositionMs = pending.positionMs),
                        forceFull = true,
                        initialPosition = pending.positionMs
                    )
                    queueEvents.tryEmit("A retomar: ${dbEp.title}")
                } else if (waitingList.value.isNotEmpty()) {
                    val next = waitingList.value.first()
                    PlaybackManager.playAutoplayBeep()
                    handleQueueAutoAdvance(finishedEp, next)
                } else {
                    fallbackAutoPlayIfEnabled(finishedEp)
                }
            }
            return
        }

        // 3. Standard waitingList progression
        val queue = waitingList.value
        if (queue.isNotEmpty()) {
            val next = queue.first()
            PlaybackManager.playAutoplayBeep()
            handleQueueAutoAdvance(finishedEp, next)
            return
        }

        // 4. Empty queue fallback: check unfinished previousEpisodes or feed episodes
        scope.launch {
            fallbackAutoPlayIfEnabled(finishedEp)
        }
    }

    private suspend fun fallbackAutoPlayIfEnabled(finishedEp: PodcastEpisode?) {
        val autoPlay = runCatching { userPrefs.autoPlayNextFlow.first() }.getOrDefault(true)
        if (!autoPlay) return
        val completedIds = runCatching { userPrefs.completedEpisodeIdsFlow.first() }.getOrDefault(emptySet())
        val finishedId = finishedEp?.id

        val prevCandidate = previousEpisodes.value.firstOrNull { prev ->
            prev.id != finishedId && prev.id !in completedIds && !prev.isListened
        }?.let { candidate ->
            val dbEp = withContext(Dispatchers.IO) { repository.getEpisodeById(candidate.id) } ?: candidate
            val pos = dbEp.playbackPositionMs
            if (!dbEp.isListened && dbEp.id !in completedIds && isEpisodeUnfinished(dbEp, pos)) {
                dbEp to pos.takeIf { it > 0L }
            } else null
        }

        if (prevCandidate != null) {
            val (ep, pos) = prevCandidate
            resetConsecutiveAutoAdvanceErrors()
            PlaybackManager.playAutoplayBeep()
            val nextPrevious = previousEpisodes.value
                .filterNot { it.id == ep.id }
                .let { list -> UpNextQueueStateHelper.pushPrevious(list, finishedEp, excludeId = ep.id) }
            persistQueueAndPrevious(waitingList.value, nextPrevious, interruptedEpisode.value)
            PlaybackManager.playEpisode(application, ep, forceFull = true, initialPosition = pos)
            queueEvents.tryEmit("A retomar: ${ep.title}")
            return
        }

        val feedList = getFeedEpisodes()
        if (feedList.isNotEmpty()) {
            val currentIdx = feedList.indexOfFirst { it.id == finishedId }
            val nextFeedEp = if (currentIdx != -1 && currentIdx + 1 < feedList.size) {
                feedList[currentIdx + 1]
            } else {
                feedList.firstOrNull { it.id != finishedId && it.id !in completedIds }
            }
            if (nextFeedEp != null && nextFeedEp.id != finishedId) {
                PlaybackManager.playAutoplayBeep()
                playEpisodeNow(nextFeedEp, true, null, false)
            }
        }
    }

    fun handleQueueAutoAdvance(finishedEp: PodcastEpisode?, nextEp: PodcastEpisode) {
        updatePendingReturn(null)
        val nextState = UpNextQueueStateHelper.onQueueAutoAdvance(currentQueueState(), finishedEp, nextEp)
        persistQueueAndPrevious(nextState.waitingList, nextState.previousEpisodes, nextState.interrupted)
        PlaybackManager.playEpisode(application, nextEp, forceFull = true, initialPosition = null)
    }

    fun addToWaitingList(episode: PodcastEpisode): Boolean {
        val result = UpNextQueueStateHelper.enqueuePlayLast(waitingList.value, episode)
        if (result.changed) {
            persistQueueAndPrevious(result.waitingList, previousEpisodes.value, interruptedEpisode.value)
            scope.launch(Dispatchers.IO) { runCatching { repository.insertEpisode(episode) } }
            queueEvents.tryEmit("Adicionado à Lista de Reprodução")
        } else {
            queueEvents.tryEmit("Já está na Lista de Reprodução")
        }
        return result.changed
    }

    fun playNextInQueue(episode: PodcastEpisode): Boolean {
        val result = UpNextQueueStateHelper.enqueuePlayNext(waitingList.value, episode)
        if (result.changed) {
            persistQueueAndPrevious(result.waitingList, previousEpisodes.value, interruptedEpisode.value)
            scope.launch(Dispatchers.IO) { runCatching { repository.insertEpisode(episode) } }
            queueEvents.tryEmit("Reproduzirá a seguir")
        } else {
            queueEvents.tryEmit("Já é o próximo da lista")
        }
        return result.changed
    }

    fun playFromQueue(episode: PodcastEpisode) {
        resetConsecutiveAutoAdvanceErrors()
        updatePendingReturn(null)
        val nextState = UpNextQueueStateHelper.onPlayFromQueue(currentQueueState(), episode)
        persistQueueAndPrevious(nextState.waitingList, nextState.previousEpisodes, nextState.interrupted)
        PlaybackManager.playEpisode(application, episode, forceFull = true, initialPosition = null)
    }

    fun moveWaitingListItem(fromIndex: Int, toIndex: Int) {
        val moved = UpNextQueueStateHelper.moveItem(waitingList.value, fromIndex, toIndex)
        if (moved != waitingList.value) {
            persistQueueAndPrevious(moved, previousEpisodes.value, interruptedEpisode.value)
        }
    }

    fun removeFromWaitingList(episode: PodcastEpisode) {
        val updated = waitingList.value.filterNot { it.id == episode.id }
        if (updated.size != waitingList.value.size) {
            persistQueueAndPrevious(updated, previousEpisodes.value, interruptedEpisode.value)
        }
    }

    fun movePreviousEpisodeItem(fromIndex: Int, toIndex: Int) {
        val moved = UpNextQueueStateHelper.moveItem(previousEpisodes.value, fromIndex, toIndex)
        if (moved != previousEpisodes.value) {
            persistQueueAndPrevious(waitingList.value, moved, interruptedEpisode.value)
        }
    }

    fun removeFromPreviousEpisodes(episode: PodcastEpisode) {
        val updated = previousEpisodes.value.filterNot { it.id == episode.id }
        if (updated.size != previousEpisodes.value.size) {
            persistQueueAndPrevious(waitingList.value, updated, interruptedEpisode.value)
        }
    }

    fun clearWaitingList() {
        persistQueueAndPrevious(emptyList(), previousEpisodes.value, interruptedEpisode.value)
        queueEvents.tryEmit("Lista de reprodução limpa")
    }

    fun shuffleWaitingList() {
        if (waitingList.value.size > 1) {
            persistQueueAndPrevious(waitingList.value.shuffled(), previousEpisodes.value, interruptedEpisode.value)
            queueEvents.tryEmit("Ordem da lista baralhada")
        }
    }

    fun skipToNextInQueue(): PodcastEpisode? {
        val (nextState, next) = UpNextQueueStateHelper.onSkipToNextInQueue(currentQueueState())
        if (next == null) return null
        resetConsecutiveAutoAdvanceErrors()
        updatePendingReturn(null)
        persistQueueAndPrevious(nextState.waitingList, nextState.previousEpisodes, nextState.interrupted)
        PlaybackManager.playEpisode(application, next, forceFull = true)
        return next
    }

    fun playPreviousEpisode(episode: PodcastEpisode? = null): PodcastEpisode? {
        val currentPos = if (PlaybackManager.isForYouPreview.value) {
            PlaybackManager.mainPlaybackSnapshot.value?.positionMs ?: 0L
        } else {
            PlaybackManager.currentPositionMs.value
        }
        val (nextState, chosen) = UpNextQueueStateHelper.onPlayPreviousEpisode(
            state = currentQueueState(),
            currentPositionMs = currentPos,
            targetEpisode = episode
        )
        if (chosen == null) {
            queueEvents.tryEmit("Sem episódio anterior")
            return null
        }
        resetConsecutiveAutoAdvanceErrors()
        persistQueueAndPrevious(nextState.waitingList, nextState.previousEpisodes, nextState.interrupted)
        PlaybackManager.playEpisode(application, chosen, forceFull = true, initialPosition = null)
        return chosen
    }

    fun returnToInterruptedEpisode(finishedEpisode: PodcastEpisode? = null): Boolean {
        val (nextState, interrupted) = UpNextQueueStateHelper.onReturnToInterruptedEpisode(
            state = currentQueueState(),
            finishedEpisode = finishedEpisode
        )
        if (interrupted == null) return false
        resetConsecutiveAutoAdvanceErrors()
        persistQueueAndPrevious(nextState.waitingList, nextState.previousEpisodes, nextState.interrupted)
        PlaybackManager.playEpisode(
            application,
            interrupted.episode,
            forceFull = true,
            initialPosition = interrupted.positionMs
        )
        return true
    }

    suspend fun resolveEpisodeById(episodeId: String): PodcastEpisode? {
        if (episodeId.isBlank()) return null
        com.example.data.api.NavigationStagingCache.getEpisode(episodeId)?.let { return it }
        PlaybackManager.mainActiveEpisode.value?.takeIf { it.id == episodeId }?.let { return it }
        repository.getEpisodeById(episodeId)?.let { return it }
        val feedMatch = findRecommendationById(episodeId)
        if (feedMatch != null) {
            return PodcastEpisode(
                id = feedMatch.id,
                title = feedMatch.title,
                description = feedMatch.description,
                creatorName = feedMatch.author,
                creatorAvatar = feedMatch.imageUrl,
                topic = feedMatch.category,
                audioUrl = feedMatch.audio,
                cutStartMs = 0L,
                cutEndMs = 0L,
                fullDuration = if (feedMatch.fullDurationMs > 0L) formatTime(feedMatch.fullDurationMs) else "15:00",
                fullDurationMs = feedMatch.fullDurationMs.takeIf { it > 0L } ?: 900000L,
                cutDuration = "15:00",
                youtubeUrl = feedMatch.youtubeUrl,
                likesCount = 0,
                sharesCount = 0,
                tipsCount = 0,
                summaryText = feedMatch.summaryText,
                language = feedMatch.lang,
                feedUrl = feedMatch.feedUrl,
                transcriptUrl = feedMatch.transcriptUrl,
                chaptersUrl = feedMatch.chaptersUrl,
                chaptersJson = feedMatch.chaptersJson
            ).also { com.example.data.api.NavigationStagingCache.stageEpisode(it) }
        }

        val trackId = com.example.data.api.AppleIdAndUrlHelper.extractAppleEpisodeTrackId(episodeId)
            ?: return null
        val candidate = withContext(Dispatchers.IO) {
            com.example.data.api.AppleIdAndUrlHelper.lookupEpisodeByTrackId(trackId)
        } ?: return null
        val materialized = com.example.data.repository.AppleCatalogMaterializer.toPodcastEpisode(candidate)
            ?: return null
        val finalEpisode = if (materialized.id == episodeId) materialized else materialized.copy(id = episodeId)
        withContext(Dispatchers.IO) { runCatching { repository.insertEpisode(finalEpisode) } }
        com.example.data.api.NavigationStagingCache.stageEpisode(finalEpisode)
        return finalEpisode
    }

    fun formatTime(ms: Long): String {
        val totalSeconds = ms / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) String.format("%02d:%02d:%02d", hours, minutes, seconds)
        else String.format("%02d:%02d", minutes, seconds)
    }

    fun formatRemaining(ms: Long): String {
        val totalSec = ms / 1000
        val hours = totalSec / 3600
        val mins = (totalSec % 3600) / 60
        return if (hours > 0) "${hours}h ${mins}m restantes" else "${mins} min restantes"
    }
}
