package com.example.ui.viewmodel

import android.app.Application
import com.example.core.player.ActiveEpisodeSnapshotDto
import com.example.core.player.InterruptedEpisodeState
import com.example.core.player.PlaybackManager
import com.example.core.player.UpNextQueueStateHelper
import com.example.data.UserPreferencesRepository
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import com.example.feature.foryou.PodcastRecommendation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class CastPlaybackDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: CastRepository,
    private val userPrefs: UserPreferencesRepository,
    private val getFeedEpisodes: () -> List<PodcastEpisode>,
    private val findRecommendationById: (String) -> PodcastRecommendation?,
    private val syncStateToCloud: () -> Unit
) {
    // Main player active episode (isolated from "Para Você" swipe previews)
    val activeRssEpisode: StateFlow<PodcastEpisode?> = PlaybackManager.mainActiveEpisode
    val activeEpisode: StateFlow<PodcastEpisode?> = PlaybackManager.mainActiveEpisode
    val previewEpisode: StateFlow<PodcastEpisode?> = PlaybackManager.activeEpisodeState
    val isForYouPreview: StateFlow<Boolean> = PlaybackManager.isForYouPreview
    val playbackPositionMs: StateFlow<Long> = PlaybackManager.currentPositionMs
    val playbackDurationMs: StateFlow<Long> = PlaybackManager.totalDurationMs

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isLoadingAudio = MutableStateFlow(false)
    val isLoadingAudio: StateFlow<Boolean> = _isLoadingAudio.asStateFlow()

    private val _isPlayingFullEpisode = MutableStateFlow(false)
    val isPlayingFullEpisode: StateFlow<Boolean> = _isPlayingFullEpisode.asStateFlow()

    val isEpisodeCompleted: StateFlow<Boolean> = PlaybackManager.isEpisodeCompleted

    private val _playbackProgress = MutableStateFlow(0f)
    val playbackProgress: StateFlow<Float> = _playbackProgress.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    val volumeBoostGains: StateFlow<Int> = PlaybackManager.volumeBoostGains
    val isTrimSilenceEnabled: StateFlow<Boolean> = PlaybackManager.isTrimSilenceEnabled
    val silenceSavedSeconds: StateFlow<Int> = PlaybackManager.silenceSavedSeconds
    val sleepTimerTimeLeft: StateFlow<Int?> = PlaybackManager.sleepTimerTimeLeft

    private val _audioError = MutableStateFlow<String?>(null)
    val audioError: StateFlow<String?> = _audioError.asStateFlow()

    private val _waitingList = MutableStateFlow<List<PodcastEpisode>>(emptyList())
    val waitingList: StateFlow<List<PodcastEpisode>> = _waitingList.asStateFlow()

    val waitingListIds: StateFlow<Set<String>> = _waitingList
        .map { list -> list.map { it.id }.toSet() }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    private val _previousEpisodes = MutableStateFlow<List<PodcastEpisode>>(emptyList())
    val previousEpisodes: StateFlow<List<PodcastEpisode>> = _previousEpisodes.asStateFlow()

    private val _interruptedEpisode = MutableStateFlow<InterruptedEpisodeState?>(null)
    val interruptedEpisode: StateFlow<InterruptedEpisodeState?> = _interruptedEpisode.asStateFlow()

    private val _pendingReturnEpisode = MutableStateFlow<InterruptedEpisodeState?>(null)
    val pendingReturnEpisode: StateFlow<InterruptedEpisodeState?> = _pendingReturnEpisode.asStateFlow()

    private val _listeningHistory = MutableStateFlow<List<PodcastEpisode>>(emptyList())
    val listeningHistory: StateFlow<List<PodcastEpisode>> = _listeningHistory.asStateFlow()

    private val _queueEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val queueEvents: SharedFlow<String> = _queueEvents.asSharedFlow()

    val upNextEpisode: StateFlow<PodcastEpisode?> = combine(
        activeRssEpisode,
        _waitingList
    ) { active, queue ->
        active ?: queue.firstOrNull()
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), null)

    val remainingTime: StateFlow<String> = combine(
        upNextEpisode,
        PlaybackManager.playbackProgress,
        PlaybackManager.totalDurationMs
    ) { ep, progress, totalMs ->
        if (ep == null) return@combine ""
        val remainingMs = if (totalMs > 0 && ep.id == activeRssEpisode.value?.id) {
            (totalMs * (1f - progress)).toLong()
        } else {
            ep.fullDuration.toDurationSeconds().toLong() * 1000
        }
        queueOps.formatRemaining(remainingMs)
    }.distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), "")

    private var consecutiveAutoAdvanceErrors = 0

    private val queueOps = CastPlaybackQueueOperations(
        application = application,
        scope = scope,
        repository = repository,
        userPrefs = userPrefs,
        getFeedEpisodes = getFeedEpisodes,
        findRecommendationById = findRecommendationById,
        waitingList = _waitingList,
        previousEpisodes = _previousEpisodes,
        interruptedEpisode = _interruptedEpisode,
        pendingReturnEpisode = _pendingReturnEpisode,
        queueEvents = _queueEvents,
        isEpisodeUnfinished = ::isEpisodeUnfinished,
        updatePendingReturn = ::updatePendingReturn,
        persistQueueAndPrevious = ::persistQueueAndPrevious,
        playEpisodeNow = ::playEpisodeNow,
        resetConsecutiveAutoAdvanceErrors = { consecutiveAutoAdvanceErrors = 0 }
    )

    fun initPlayback() {
        PlaybackManager.init(application, repository)
        PlaybackManager.onTimeoutOrErrorListener = { episode ->
            autoAdvanceNextEpisode(episode)
        }
        PlaybackManager.onQueueAutoAdvanceListener = { finishedEp, nextEp ->
            queueOps.handleQueueAutoAdvance(finishedEp, nextEp)
        }
        PlaybackManager.onEpisodeCompletedListener = { finishedEp ->
            handleEpisodeCompleted(finishedEp)
        }
        PlaybackManager.onSkipToNextEpisodeListener = { queueOps.skipToNextInQueue() }
        PlaybackManager.onSkipToPreviousEpisodeListener = { queueOps.playPreviousEpisode() }

        scope.launch {
            PlaybackManager.queue.collect { pmQueue ->
                if (pmQueue != _waitingList.value) {
                    _waitingList.value = pmQueue
                }
            }
        }

        hydrateSavedPlaybackState()

        scope.launch {
            PlaybackManager.mainActiveEpisode.collect { episode ->
                if (episode != null && !PlaybackManager.isForYouPreview.value) {
                    val currentHistory = _listeningHistory.value.toMutableList()
                    currentHistory.removeAll { it.id == episode.id }
                    currentHistory.add(0, episode)
                    if (currentHistory.size > 30) {
                        currentHistory.removeAt(currentHistory.lastIndex)
                    }
                    _listeningHistory.value = currentHistory
                }
            }
        }
        scope.launch {
            PlaybackManager.isPlaying.collect { playing ->
                _isPlaying.value = playing
                if (playing) consecutiveAutoAdvanceErrors = 0
            }
        }
        scope.launch { PlaybackManager.isLoadingAudio.collect { _isLoadingAudio.value = it } }
        scope.launch { PlaybackManager.isPlayingFullEpisode.collect { _isPlayingFullEpisode.value = it } }
        scope.launch { PlaybackManager.playbackProgress.collect { _playbackProgress.value = it } }
        scope.launch { PlaybackManager.playbackSpeed.collect { _playbackSpeed.value = it } }
        scope.launch { PlaybackManager.audioError.collect { _audioError.value = it } }
    }

    private fun hydrateSavedPlaybackState() {
        val startGen = PlaybackManager.sessionGeneration
        scope.launch(Dispatchers.IO) {
            val snapshots = userPrefs.getQueueSnapshots()
            val completedIds = runCatching { userPrefs.completedEpisodeIdsFlow.first() }.getOrDefault(emptySet())
            val savedQueueIds = userPrefs.queueFlow.first()
            if (savedQueueIds.isNotEmpty() && PlaybackManager.queue.value.isEmpty()) {
                val hydrated = savedQueueIds.mapNotNull { id ->
                    repository.getEpisodeById(id)
                        ?: snapshots[id]?.toPodcastEpisode(0L)?.also { ep ->
                            runCatching { repository.insertEpisode(ep) }
                        }
                        ?: resolveEpisodeById(id)
                }
                if (hydrated.isNotEmpty()) {
                    PlaybackManager.setQueue(hydrated)
                    _waitingList.value = hydrated
                }
            }

            val savedPrevIds = userPrefs.previousQueueFlow.first()
            if (savedPrevIds.isNotEmpty() && _previousEpisodes.value.isEmpty()) {
                val hydratedPrev = savedPrevIds.mapNotNull { id ->
                    repository.getEpisodeById(id)
                        ?: snapshots[id]?.toPodcastEpisode(0L)
                        ?: resolveEpisodeById(id)
                }.distinctBy { it.id }.take(UpNextQueueStateHelper.MAX_PREVIOUS_SIZE)
                if (hydratedPrev.isNotEmpty()) {
                    _previousEpisodes.value = hydratedPrev
                }
            }

            if (_interruptedEpisode.value == null) {
                userPrefs.getInterruptedState()?.let { (snap, pos) ->
                    if (snap.id.isNotBlank() && snap.id !in completedIds) {
                        val dbEp = repository.getEpisodeById(snap.id) ?: snap.toPodcastEpisode(pos)
                        if (isEpisodeUnfinished(dbEp, pos)) {
                            _interruptedEpisode.value = InterruptedEpisodeState(dbEp.copy(playbackPositionMs = pos), pos)
                        }
                    }
                }
            }

            if (_pendingReturnEpisode.value == null) {
                userPrefs.getPendingReturnState()?.let { (snap, pos) ->
                    if (snap.id.isNotBlank() && snap.id !in completedIds) {
                        val dbEp = repository.getEpisodeById(snap.id) ?: snap.toPodcastEpisode(pos)
                        if (isEpisodeUnfinished(dbEp, pos)) {
                            _pendingReturnEpisode.value = InterruptedEpisodeState(dbEp.copy(playbackPositionMs = pos), pos)
                        }
                    }
                }
            }

            val lastPlayback = userPrefs.getLastPlaybackState()
            val lastId = lastPlayback?.first
            val lastPos = lastPlayback?.second ?: 0L
            if (!lastId.isNullOrBlank() && lastId !in completedIds) {
                val lastEp = repository.getEpisodeById(lastId)
                    ?: userPrefs.getLastActiveEpisodeSnapshot()?.takeIf { it.id == lastId }?.toPodcastEpisode(lastPos)
                if (lastEp != null && isEpisodeUnfinished(lastEp, lastPos)) {
                    withContext(Dispatchers.Main) {
                        if (PlaybackManager.sessionGeneration == startGen) {
                            PlaybackManager.restoreSessionIfIdle(application, lastEp, lastPos)
                        }
                    }
                }
            }
        }
    }

    fun setLoadingAudio(loading: Boolean) { _isLoadingAudio.value = loading }

    fun clearAudioError() {
        _audioError.value = null
        PlaybackManager.clearAudioError()
    }
    fun stopPlayback() {
        updatePendingReturn(null)
        PlaybackManager.stopPlayback(application)
    }

    private fun isEpisodeUnfinished(ep: PodcastEpisode?, positionMs: Long): Boolean {
        if (ep == null || ep.id.isBlank() || ep.isListened) return false
        val activeDur = if (PlaybackManager.mainActiveEpisode.value?.id == ep.id) {
            PlaybackManager.totalDurationMs.value
        } else 0L
        val dur = maxOf(ep.fullDurationMs, activeDur)
        if (dur > 0L && positionMs >= (dur * 0.95f).toLong()) return false
        return true
    }

    private fun captureCurrentPlaybackPosMs(episodeId: String): Long {
        return when {
            PlaybackManager.isForYouPreview.value && PlaybackManager.mainPlaybackSnapshot.value?.episode?.id == episodeId ->
                PlaybackManager.mainPlaybackSnapshot.value?.positionMs ?: 0L
            PlaybackManager.mainActiveEpisode.value?.id == episodeId ->
                PlaybackManager.currentPositionMs.value
            else -> 0L
        }.coerceAtLeast(0L)
    }

    private fun updatePendingReturn(state: InterruptedEpisodeState?) {
        _pendingReturnEpisode.value = state
        scope.launch(NonCancellable + Dispatchers.IO) {
            runCatching {
                userPrefs.savePendingReturnState(
                    snapshot = state?.episode?.let { ActiveEpisodeSnapshotDto.fromEpisode(it) },
                    positionMs = state?.positionMs ?: 0L
                )
            }
        }
    }

    private fun persistQueueAndPrevious(
        waiting: List<PodcastEpisode>,
        previous: List<PodcastEpisode>,
        interrupted: InterruptedEpisodeState?
    ) {
        val cappedPrevious = previous.distinctBy { it.id }.take(UpNextQueueStateHelper.MAX_PREVIOUS_SIZE)
        _waitingList.value = waiting
        _previousEpisodes.value = cappedPrevious
        _interruptedEpisode.value = interrupted
        PlaybackManager.setQueue(waiting)
        scope.launch(NonCancellable + Dispatchers.IO) {
            runCatching {
                userPrefs.updateQueue(waiting.map { it.id })
                userPrefs.updatePreviousQueue(cappedPrevious.map { it.id })
                userPrefs.saveInterruptedState(
                    snapshot = interrupted?.episode?.let { ActiveEpisodeSnapshotDto.fromEpisode(it) },
                    positionMs = interrupted?.positionMs ?: 0L
                )
                val allToCache = waiting + cappedPrevious + listOfNotNull(
                    PlaybackManager.mainActiveEpisode.value,
                    interrupted?.episode,
                    _pendingReturnEpisode.value?.episode
                )
                val updatedSnapshots = allToCache
                    .filter { it.id.isNotBlank() }
                    .associate { it.id to ActiveEpisodeSnapshotDto.fromEpisode(it) }
                userPrefs.saveQueueSnapshots(updatedSnapshots)
            }
        }
    }

    internal fun handleEpisodeCompleted(finishedEp: PodcastEpisode?) =
        queueOps.handleEpisodeCompleted(finishedEp)

    fun autoAdvanceNextEpisode(failedEp: PodcastEpisode? = null) {
        if (PlaybackManager.isForYouPreview.value) {
            return
        }
        if (consecutiveAutoAdvanceErrors >= 3) {
            return
        }
        if (_waitingList.value.isNotEmpty()) {
            consecutiveAutoAdvanceErrors++
            skipToNextInQueue()
            return
        }
        val list = getFeedEpisodes()
        if (list.isEmpty()) return
        val currentId = failedEp?.id ?: PlaybackManager.mainActiveEpisode.value?.id
        val currentIndex = list.indexOfFirst { it.id == currentId }
        val nextIndex = if (currentIndex != -1 && currentIndex + 1 < list.size) currentIndex + 1 else 0
        val nextEp = list.getOrNull(nextIndex) ?: return
        if (nextEp.id != currentId) {
            consecutiveAutoAdvanceErrors++
            playEpisodeNow(nextEp, forceFull = true, initialPosition = null)
        }
    }

    fun selectEpisode(@Suppress("UNUSED_PARAMETER") episode: PodcastEpisode) = Unit

    fun playEpisode(episode: PodcastEpisode, forceFull: Boolean = true, initialPosition: Long? = null) {
        playEpisodeNow(episode, forceFull, initialPosition)
    }

    fun playEpisodeNow(
        episode: PodcastEpisode,
        forceFull: Boolean = true,
        initialPosition: Long? = null,
        capturePendingReturn: Boolean = true
    ) {
        consecutiveAutoAdvanceErrors = 0
        val currentMain = PlaybackManager.mainActiveEpisode.value
        val currentPos = currentMain?.let { captureCurrentPlaybackPosMs(it.id) } ?: 0L
        if (capturePendingReturn &&
            _pendingReturnEpisode.value == null &&
            currentMain != null &&
            currentMain.id != episode.id &&
            _waitingList.value.none { it.id == currentMain.id } &&
            isEpisodeUnfinished(currentMain, currentPos)
        ) {
            updatePendingReturn(
                InterruptedEpisodeState(
                    episode = currentMain.copy(playbackPositionMs = currentPos),
                    positionMs = currentPos
                )
            )
        } else if (_pendingReturnEpisode.value?.episode?.id == episode.id) {
            updatePendingReturn(null)
        }
        val nextState = UpNextQueueStateHelper.onPlayEpisodeNow(queueOps.currentQueueState(), episode)
        persistQueueAndPrevious(nextState.waitingList, nextState.previousEpisodes, nextState.interrupted)
        PlaybackManager.playEpisode(application, episode, forceFull, initialPosition = initialPosition)
    }

    fun playPlaylist(episodes: List<PodcastEpisode>) {
        if (episodes.isEmpty()) return
        consecutiveAutoAdvanceErrors = 0
        updatePendingReturn(null)
        val first = episodes.first()
        val nextPrevious = UpNextQueueStateHelper.pushPrevious(
            previousEpisodes = _previousEpisodes.value,
            episode = PlaybackManager.mainActiveEpisode.value,
            excludeId = first.id
        )
        persistQueueAndPrevious(episodes.drop(1), nextPrevious, null)
        PlaybackManager.playEpisode(application, first, true)
    }

    fun playForYouPreview(episode: PodcastEpisode) = PlaybackManager.playForYouPreview(application, episode)

    fun toggleForYouPreviewPlayPause(episode: PodcastEpisode) {
        if (PlaybackManager.isForYouPreview.value && PlaybackManager.activeEpisodeState.value?.id == episode.id) {
            PlaybackManager.togglePlayPause(application)
        } else {
            PlaybackManager.playForYouPreview(application, episode)
        }
    }

    fun exitForYouPreview() = PlaybackManager.exitForYouPreview(application)

    fun promoteForYouEpisode(episode: PodcastEpisode, forceFull: Boolean = true) {
        consecutiveAutoAdvanceErrors = 0
        val previousMain = if (PlaybackManager.isForYouPreview.value) {
            PlaybackManager.mainPlaybackSnapshot.value?.episode
        } else {
            PlaybackManager.mainActiveEpisode.value
        }
        val prevPos = previousMain?.let { captureCurrentPlaybackPosMs(it.id) } ?: 0L
        if (_pendingReturnEpisode.value == null &&
            previousMain != null &&
            previousMain.id != episode.id &&
            _waitingList.value.none { it.id == previousMain.id } &&
            isEpisodeUnfinished(previousMain, prevPos)
        ) {
            updatePendingReturn(
                InterruptedEpisodeState(
                    episode = previousMain.copy(playbackPositionMs = prevPos),
                    positionMs = prevPos
                )
            )
        } else if (_pendingReturnEpisode.value?.episode?.id == episode.id) {
            updatePendingReturn(null)
        }
        val nextWaiting = _waitingList.value.filterNot { it.id == episode.id }
        val nextPrevious = UpNextQueueStateHelper.pushPrevious(
            previousEpisodes = _previousEpisodes.value,
            episode = previousMain,
            excludeId = episode.id
        )
        persistQueueAndPrevious(nextWaiting, nextPrevious, null)
        PlaybackManager.promoteForYouEpisode(application, episode, forceFull = forceFull)
    }

    fun transferPlaybackFromFeed(episode: PodcastEpisode) = promoteForYouEpisode(episode, forceFull = true)
    fun togglePlayPause() = PlaybackManager.togglePlayPause(application)
    fun seekTo(progress: Float) = PlaybackManager.seekTo(application, progress)
    fun seekToMs(targetMs: Int) = PlaybackManager.seekToMs(application, targetMs)
    fun skipForward10s() = PlaybackManager.skipForward(application)
    fun skipBackward10s() = PlaybackManager.skipBackward(application)
    fun setPlaybackSpeed(speed: Float) = PlaybackManager.setPlaybackSpeed(speed)

    fun updatePlaybackSpeed(speed: Float) {
        scope.launch {
            userPrefs.updatePlaybackSpeed(speed)
            PlaybackManager.setPlaybackSpeed(speed)
            syncStateToCloud()
        }
    }

    fun setVolumeBoostEnabled(enabled: Boolean, gainmB: Int = 2000) = PlaybackManager.setVolumeBoostEnabled(enabled, gainmB)
    fun setTrimSilenceEnabled(enabled: Boolean) = PlaybackManager.setTrimSilenceEnabled(enabled)
    fun startSleepTimer(minutes: Int) = PlaybackManager.startSleepTimer(application, minutes)
    fun cancelSleepTimer() = PlaybackManager.cancelSleepTimer()

    fun addToWaitingList(episode: PodcastEpisode): Boolean = queueOps.addToWaitingList(episode)
    fun playNextInQueue(episode: PodcastEpisode): Boolean = queueOps.playNextInQueue(episode)
    fun playFromQueue(episode: PodcastEpisode) = queueOps.playFromQueue(episode)
    fun moveWaitingListItem(fromIndex: Int, toIndex: Int) = queueOps.moveWaitingListItem(fromIndex, toIndex)
    fun moveWaitingListItemUp(index: Int) = moveWaitingListItem(index, index - 1)
    fun moveWaitingListItemDown(index: Int) = moveWaitingListItem(index, index + 1)
    fun removeFromWaitingList(episode: PodcastEpisode) = queueOps.removeFromWaitingList(episode)
    fun movePreviousEpisodeItem(fromIndex: Int, toIndex: Int) = queueOps.movePreviousEpisodeItem(fromIndex, toIndex)
    fun removeFromPreviousEpisodes(episode: PodcastEpisode) = queueOps.removeFromPreviousEpisodes(episode)
    fun clearWaitingList() = queueOps.clearWaitingList()
    fun shuffleWaitingList() = queueOps.shuffleWaitingList()
    fun skipToNextInQueue(): PodcastEpisode? = queueOps.skipToNextInQueue()
    fun playPreviousEpisode(episode: PodcastEpisode? = null): PodcastEpisode? = queueOps.playPreviousEpisode(episode)
    fun returnToInterruptedEpisode(finishedEpisode: PodcastEpisode? = null): Boolean =
        queueOps.returnToInterruptedEpisode(finishedEpisode)

    fun clearListeningHistory() {
        _listeningHistory.value = emptyList()
        _previousEpisodes.value = emptyList()
        scope.launch(Dispatchers.IO) { userPrefs.updatePreviousQueue(emptyList()) }
    }

    suspend fun resolveEpisodeById(episodeId: String): PodcastEpisode? =
        queueOps.resolveEpisodeById(episodeId)

    fun formatTime(ms: Long): String = queueOps.formatTime(ms)
}
