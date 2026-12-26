package com.example.core.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.UserPreferencesRepository
import com.example.data.database.EpisodeChapter
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import com.example.data.repository.CloudSyncRepository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

object PlaybackManager {
    private const val TAG = "CorePlayerService"

    private var exoPlayer: ExoPlayer? = null
    private var repository: CastRepository? = null
    private var userPrefs: UserPreferencesRepository? = null
    private var appContext: Context? = null

    private val scope = CoroutineScope(
        Dispatchers.Main + SupervisorJob() + CoroutineExceptionHandler { _, throwable ->
            Log.e(TAG, "Global PlaybackManager error", throwable)
        }
    )

    private var playJob: Job? = null
    private var loadingTimeoutJob: Job? = null
    private var skipPrefsJob: Job? = null
    private var lastNotificationUpdate = 0L
    @Volatile var sessionGeneration: Long = 0L
        private set

    private val _onPlaybackEnded = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val onPlaybackEnded = _onPlaybackEnded.asSharedFlow()

    private val _onDownloadsUpdated = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val onDownloadsUpdated = _onDownloadsUpdated.asSharedFlow()

    data class MainPlaybackSnapshot(
        val episode: PodcastEpisode,
        val positionMs: Long,
        val wasPlayingFull: Boolean
    )

    private val _activeEpisodeState = MutableStateFlow<PodcastEpisode?>(null)
    val activeEpisodeState: StateFlow<PodcastEpisode?> = _activeEpisodeState.asStateFlow()

    private val _mainActiveEpisode = MutableStateFlow<PodcastEpisode?>(null)
    val mainActiveEpisode: StateFlow<PodcastEpisode?> = _mainActiveEpisode.asStateFlow()

    private val _isForYouPreview = MutableStateFlow(false)
    val isForYouPreview: StateFlow<Boolean> = _isForYouPreview.asStateFlow()

    private val _mainPlaybackSnapshot = MutableStateFlow<MainPlaybackSnapshot?>(null)
    val mainPlaybackSnapshot: StateFlow<MainPlaybackSnapshot?> = _mainPlaybackSnapshot.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isLoadingAudio = MutableStateFlow(false)
    val isLoadingAudio: StateFlow<Boolean> = _isLoadingAudio.asStateFlow()

    private val _isPlayingFullEpisode = MutableStateFlow(false)
    val isPlayingFullEpisode: StateFlow<Boolean> = _isPlayingFullEpisode.asStateFlow()

    private val _isEpisodeCompleted = MutableStateFlow(false)
    val isEpisodeCompleted: StateFlow<Boolean> = _isEpisodeCompleted.asStateFlow()

    private val _playbackProgress = MutableStateFlow(0f)
    val playbackProgress: StateFlow<Float> = _playbackProgress.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _totalDurationMs = MutableStateFlow(0L)
    val totalDurationMs: StateFlow<Long> = _totalDurationMs.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _id3Chapters = MutableStateFlow<List<EpisodeChapter>>(emptyList())
    val id3Chapters: StateFlow<List<EpisodeChapter>> = _id3Chapters.asStateFlow()

    private val _queue = MutableStateFlow<List<PodcastEpisode>>(emptyList())
    val queue: StateFlow<List<PodcastEpisode>> = _queue.asStateFlow()

    private val _audioError = MutableStateFlow<String?>(null)
    val audioError: StateFlow<String?> = _audioError.asStateFlow()

    private val _volumeBoostGains = MutableStateFlow(0)
    val volumeBoostGains: StateFlow<Int> = _volumeBoostGains.asStateFlow()

    private val _isTrimSilenceEnabled = MutableStateFlow(false)
    val isTrimSilenceEnabled: StateFlow<Boolean> = _isTrimSilenceEnabled.asStateFlow()

    private val _silenceSavedSeconds = MutableStateFlow(0)
    val silenceSavedSeconds: StateFlow<Int> = _silenceSavedSeconds.asStateFlow()

    private val _sleepTimerTimeLeft = MutableStateFlow<Int?>(null)
    val sleepTimerTimeLeft: StateFlow<Int?> = _sleepTimerTimeLeft.asStateFlow()

    private val _sleepTimerMode = MutableStateFlow(PlaybackEffectsAndSleepController.SleepTimerMode.OFF)
    val sleepTimerMode: StateFlow<PlaybackEffectsAndSleepController.SleepTimerMode> = _sleepTimerMode.asStateFlow()

    var activeEpisodeBitmap: Bitmap? = null
    var activeEpisodeArtworkBytes: ByteArray? = null
    private val _activePodcastTitle = MutableStateFlow<String?>(null)
    val activePodcastTitle: StateFlow<String?> = _activePodcastTitle.asStateFlow()
    private val _activeEpisodeColor = MutableStateFlow(Color.BLACK)
    val activeEpisodeColor: StateFlow<Int> = _activeEpisodeColor.asStateFlow()

    private val _currentEpisodeId = MutableStateFlow<String?>(null)
    val currentEpisodeId: StateFlow<String?> = _currentEpisodeId.asStateFlow()

    var onTimeoutOrErrorListener: ((PodcastEpisode) -> Unit)? = null
    var onQueueAutoAdvanceListener: ((finishedEpisode: PodcastEpisode?, nextEpisode: PodcastEpisode) -> Unit)? = null
    var onEpisodeCompletedListener: ((finishedEpisode: PodcastEpisode?) -> Unit)? = null
    var onSkipToNextEpisodeListener: (() -> PodcastEpisode?)? = null
    var onSkipToPreviousEpisodeListener: (() -> PodcastEpisode?)? = null

    private val progressTracker = PlaybackProgressTracker(
        scope = scope,
        getPlayer = { exoPlayer },
        getRepository = { repository },
        getUserPrefs = { userPrefs },
        getAppContext = { appContext },
        activeEpisodeState = _activeEpisodeState,
        isPlaying = _isPlaying,
        isForYouPreview = _isForYouPreview,
        isPlayingFullEpisode = _isPlayingFullEpisode,
        isTrimSilenceEnabled = _isTrimSilenceEnabled,
        silenceSavedSeconds = _silenceSavedSeconds,
        playbackProgress = _playbackProgress,
        currentPositionMs = _currentPositionMs,
        totalDurationMs = _totalDurationMs,
        onUpdateActiveEpisode = ::updateActiveEpisode,
        tag = TAG
    )

    private val engineHost = PlaybackEngineHost(
        tag = TAG,
        scope = scope,
        getRepository = { repository },
        getUserPrefs = { userPrefs },
        getLoadingTimeoutJob = { loadingTimeoutJob },
        cancelLoadingTimeout = { loadingTimeoutJob?.cancel() },
        activeEpisodeState = _activeEpisodeState,
        mainActiveEpisode = _mainActiveEpisode,
        isPlaying = _isPlaying,
        isLoadingAudio = _isLoadingAudio,
        isPlayingFullEpisode = _isPlayingFullEpisode,
        isForYouPreview = _isForYouPreview,
        isEpisodeCompleted = _isEpisodeCompleted,
        playbackProgress = _playbackProgress,
        currentPositionMs = _currentPositionMs,
        totalDurationMs = _totalDurationMs,
        id3Chapters = _id3Chapters,
        queue = _queue,
        audioError = _audioError,
        onPlaybackEnded = _onPlaybackEnded,
        onDownloadsUpdated = _onDownloadsUpdated,
        getTimeoutOrErrorListener = { onTimeoutOrErrorListener },
        getQueueAutoAdvanceListener = { onQueueAutoAdvanceListener },
        getEpisodeCompletedListener = { onEpisodeCompletedListener },
        onFlushListeningTime = progressTracker::flushListeningTime,
        onPlayAutoplayBeep = ::playAutoplayBeep,
        onPlayEpisode = { ctx, next -> playEpisode(ctx, next) },
        onReleasePlayer = ::releasePlayer,
        onRecoverCodecPlayback = { ctx, ep, pos, full, preview ->
            PlaybackSessionStarter.startPlaybackInternal(sessionHost, ctx, ep, full, 1, pos, preview, true)
        },
        onUpdateWidget = ::updateWidget,
        onUpdateNotificationThrottled = ::updateNotificationThrottled
    )

    private val sessionHost = PlaybackSessionHost(
        tag = TAG,
        scope = scope,
        getOrCreatePlayer = ::getOrCreateExoPlayer,
        getExistingPlayer = { exoPlayer },
        getRepository = { repository },
        getUserPrefs = { userPrefs },
        setAppContext = { appContext = it },
        activeEpisodeState = _activeEpisodeState,
        mainActiveEpisode = _mainActiveEpisode,
        mainPlaybackSnapshot = _mainPlaybackSnapshot,
        isForYouPreview = _isForYouPreview,
        isPlaying = _isPlaying,
        isLoadingAudio = _isLoadingAudio,
        isPlayingFullEpisode = _isPlayingFullEpisode,
        isEpisodeCompleted = _isEpisodeCompleted,
        currentEpisodeId = _currentEpisodeId,
        currentPositionMs = _currentPositionMs,
        totalDurationMs = _totalDurationMs,
        playbackProgress = _playbackProgress,
        playbackSpeed = _playbackSpeed,
        id3Chapters = _id3Chapters,
        queue = _queue,
        audioError = _audioError,
        activePodcastTitle = _activePodcastTitle,
        activeEpisodeColor = _activeEpisodeColor,
        getActiveEpisodeBitmap = { activeEpisodeBitmap },
        getActiveEpisodeArtworkBytes = { activeEpisodeArtworkBytes },
        setActiveEpisodeBitmap = { bmp, bytes -> activeEpisodeBitmap = bmp; activeEpisodeArtworkBytes = bytes },
        getPlayJob = { playJob },
        setPlayJob = { playJob = it },
        getLoadingTimeoutJob = { loadingTimeoutJob },
        setLoadingTimeoutJob = { loadingTimeoutJob = it },
        onFlushListeningTime = progressTracker::flushListeningTime,
        onResetOutroSkipped = { progressTracker.lastOutroSkippedEpisodeId = null },
        getTimeoutOrErrorListener = { onTimeoutOrErrorListener },
        onReleasePlayer = ::releasePlayer,
        onStartForegroundService = ::startForegroundPlaybackService,
        onUpdateWidget = ::updateWidget
    )

    private val transportHost = PlaybackTransportHost(
        scope = scope,
        getPlayer = { exoPlayer },
        getRepository = { repository },
        getUserPrefs = { userPrefs },
        getAppContext = { appContext },
        activeEpisodeState = _activeEpisodeState,
        isPlaying = _isPlaying,
        isLoadingAudio = _isLoadingAudio,
        isPlayingFullEpisode = _isPlayingFullEpisode,
        isForYouPreview = _isForYouPreview,
        isEpisodeCompleted = _isEpisodeCompleted,
        playbackProgress = _playbackProgress,
        currentPositionMs = _currentPositionMs,
        totalDurationMs = _totalDurationMs,
        playbackSpeed = _playbackSpeed,
        onFlushListeningTime = progressTracker::flushListeningTime,
        onResetOutroSkipped = { progressTracker.lastOutroSkippedEpisodeId = null },
        onStartPlaybackInternal = { ctx, ep, full, att, pos, prev, auto ->
            PlaybackSessionStarter.startPlaybackInternal(sessionHost, ctx, ep, full, att, pos, prev, auto)
        },
        onReleasePlayer = ::releasePlayer,
        onStartForegroundService = ::startForegroundPlaybackService,
        onUpdateWidget = ::updateWidget,
        onUpdateNotificationThrottled = ::updateNotificationThrottled
    )

    fun playAutoplayBeep() {
        PlaybackArtworkAndWidgets.playAutoplayBeep(scope, TAG)
    }

    internal fun setQueueQuiet(episodes: List<PodcastEpisode>) {
        _queue.value = episodes
    }

    fun setQueue(episodes: List<PodcastEpisode>) {
        _queue.value = episodes
        appContext?.let(::updateWidget)
    }

    fun addToQueue(episode: PodcastEpisode) {
        if (_queue.value.none { it.id == episode.id }) {
            _queue.value = _queue.value + episode
            appContext?.let(::updateWidget)
        }
    }

    fun clearQueue() {
        _queue.value = emptyList()
        appContext?.let(::updateWidget)
    }

    fun updateActiveEpisode(updated: PodcastEpisode) {
        if (_activeEpisodeState.value?.id == updated.id) {
            _activeEpisodeState.value = updated
            if (!_isForYouPreview.value) _mainActiveEpisode.value = updated
            appContext?.let { ctx -> PodcastPlaybackService.updateNotification(ctx, false); updateWidget(ctx) }
        } else if (_mainActiveEpisode.value?.id == updated.id) {
            _mainActiveEpisode.value = updated
            _mainPlaybackSnapshot.value = _mainPlaybackSnapshot.value?.let { snap ->
                if (snap.episode.id == updated.id) snap.copy(episode = updated) else snap
            }
        }
    }

    fun clearAudioError() {
        _audioError.value = null
    }

    @Synchronized
    fun releasePlayer() {
        PlaybackCodecLifecycleHelper.cancelIdleCodecRelease()
        try {
            PlaybackEffectsAndSleepController.releaseEnhancer()
            exoPlayer?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        exoPlayer = null
        PlaybackSessionStarter.clearLoadedMediaEpisodeId()
    }

    internal fun resetForTest() {
        skipPrefsJob?.cancel()
        skipPrefsJob = null
        releasePlayer()
        repository = null
        userPrefs = null
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    @Synchronized
    fun getOrCreateExoPlayer(context: Context): ExoPlayer {
        val current = exoPlayer
        if (current != null) return current
        val player = PlaybackEngineInitializer.buildExoPlayer(context, engineHost)
        exoPlayer = player
        return player
    }

    internal fun hasInitializedSessionDeps(): Boolean = repository != null && userPrefs != null && appContext != null
    internal fun getRepositoryOrNull(): CastRepository? = repository
    internal fun getUserPrefsOrNull(): UserPreferencesRepository? = userPrefs

    fun init(context: Context, repo: CastRepository) {
        this.appContext = context.applicationContext
        this.repository = repo
        this.userPrefs = UserPreferencesRepository(context.applicationContext)
        skipPrefsJob?.cancel()
        skipPrefsJob = scope.launch { userPrefs?.skipOutroMsFlow?.collect { progressTracker.cachedSkipOutroMs = it } }
        getOrCreateExoPlayer(context)
        progressTracker.startTracking()
    }

    fun updateNotificationThrottled(context: Context) {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastNotificationUpdate > 2000) {
            PodcastPlaybackService.updateNotification(context)
            lastNotificationUpdate = currentTime
        }
    }

    fun playEpisodeList(context: Context, episodes: List<PodcastEpisode>, startIndex: Int = 0, initialPositionMs: Long? = null) =
        PlaybackSessionStarter.playEpisodeList(sessionHost, context, episodes, startIndex, initialPositionMs)
    fun playForYouPreview(context: Context, episode: PodcastEpisode) =
        PlaybackSessionStarter.playForYouPreview(sessionHost, context, episode)
    fun exitForYouPreview(context: Context) = PlaybackSessionStarter.exitForYouPreview(sessionHost, context)
    fun promoteForYouEpisode(context: Context, episode: PodcastEpisode, forceFull: Boolean = true): PodcastEpisode? =
        PlaybackSessionStarter.promoteForYouEpisode(sessionHost, context, episode, forceFull)
    fun restoreSessionIfIdle(context: Context, episode: PodcastEpisode, positionMs: Long) =
        PlaybackSessionStarter.restoreSessionIfIdle(sessionHost, context, episode, positionMs)
    fun playEpisode(context: Context, episode: PodcastEpisode, forceFull: Boolean = true, attempt: Int = 0, initialPosition: Long? = null) =
        PlaybackSessionStarter.playEpisode(sessionHost, context, episode, forceFull, attempt, initialPosition)

    fun playOrResumeFromController(context: Context) = PlaybackTransportController.playOrResumeFromController(transportHost, context)
    fun skipToNextEpisode(context: Context) = PlaybackTransportController.skipToNextEpisode(transportHost, context, onSkipToNextEpisodeListener, _queue)
    fun skipToPreviousEpisode(context: Context) = PlaybackTransportController.skipToPreviousEpisode(transportHost, context, onSkipToPreviousEpisodeListener)
    fun togglePlayPause(context: Context) = PlaybackTransportController.togglePlayPause(transportHost, context)

    internal fun setEpisodeCompletedForTest(completed: Boolean) {
        _isEpisodeCompleted.value = completed
        if (completed) { _isPlaying.value = false; _playbackProgress.value = 1f }
    }

    fun pausePlayback(context: Context) = PlaybackTransportController.pausePlayback(transportHost, context)
    fun seekToMs(context: Context, targetMs: Int) = PlaybackTransportController.seekToMs(transportHost, context, targetMs)
    fun seekTo(context: Context, progress: Float) = PlaybackTransportController.seekTo(transportHost, context, progress)
    fun skipForward(context: Context) = PlaybackTransportController.skipForward(transportHost, context)
    fun skipBackward(context: Context) = PlaybackTransportController.skipBackward(transportHost, context)
    fun setPlaybackSpeed(speed: Float) = PlaybackTransportController.setPlaybackSpeed(transportHost, speed)
    fun cyclePlaybackSpeed() = PlaybackTransportController.cyclePlaybackSpeed(transportHost)

    fun toggleFavorite(context: Context) {
        val episode = _activeEpisodeState.value ?: return
        PlaybackPersistenceHelper.toggleFavoriteEpisode(scope, context, repository, userPrefs, episode, ::updateActiveEpisode)
    }

    fun setVolumeBoostEnabled(enabled: Boolean, gainmB: Int = 2000) =
        PlaybackEffectsAndSleepController.setVolumeBoostEnabled(scope, { exoPlayer }, enabled, gainmB, _volumeBoostGains, TAG)

    fun setTrimSilenceEnabled(enabled: Boolean) { _isTrimSilenceEnabled.value = enabled }
    fun startSleepTimer(context: Context, minutes: Int) =
        PlaybackEffectsAndSleepController.startSleepTimer(scope, context, minutes, _sleepTimerTimeLeft, _sleepTimerMode, { exoPlayer }, ::pausePlayback)
    fun startEndOfEpisodeSleepTimer(context: Context) =
        PlaybackEffectsAndSleepController.startEndOfEpisodeSleepTimer(scope, context, _activeEpisodeState.value?.id, { _activeEpisodeState.value?.id }, { _isEpisodeCompleted.value }, { _currentPositionMs.value }, { _totalDurationMs.value }, _sleepTimerTimeLeft, _sleepTimerMode, { exoPlayer }, ::pausePlayback)
    fun startEndOfChapterSleepTimer(context: Context, chapterEndMs: Long) =
        PlaybackEffectsAndSleepController.startEndOfChapterSleepTimer(scope, context, chapterEndMs, _activeEpisodeState.value?.id, { _activeEpisodeState.value?.id }, { _currentPositionMs.value }, _sleepTimerTimeLeft, _sleepTimerMode, { exoPlayer }, ::pausePlayback)
    fun cancelSleepTimer() = PlaybackEffectsAndSleepController.cancelSleepTimer(_sleepTimerTimeLeft, _sleepTimerMode, { exoPlayer })
    fun applyPodcastProfileUpdate(feedUrl: String, speed: Float?) {
        progressTracker.invalidateProfileCache()
        val activeFeed = _activeEpisodeState.value?.feedUrl.orEmpty()
        if (speed != null && activeFeed.isNotBlank() &&
            com.example.data.rss.UrlSanitizer.normalizeFeedUrlKey(activeFeed) == com.example.data.rss.UrlSanitizer.normalizeFeedUrlKey(feedUrl)
        ) {
            setPlaybackSpeed(speed)
        }
    }
    fun getCurrentEpisodeId(): String? = _activeEpisodeState.value?.id

    fun stopPlayback(context: Context) {
        sessionGeneration++
        playJob?.cancel()
        playJob = null
        PlaybackSessionStarter.clearLoadedMediaEpisodeId()
        progressTracker.cancelTracking()
        loadingTimeoutJob?.cancel()
        loadingTimeoutJob = null

        val inPreview = _isForYouPreview.value
        val activeEp = _activeEpisodeState.value
        val currentPos = exoPlayer?.currentPosition ?: _currentPositionMs.value

        val clearPlayerAndState = {
            exoPlayer?.let { player ->
                try {
                    player.playWhenReady = false
                    player.stop()
                    player.clearMediaItems()
                    if (!inPreview) progressTracker.flushListeningTime()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            _isPlaying.value = false
            _isLoadingAudio.value = false
            _isEpisodeCompleted.value = false
            _activeEpisodeState.value = null
            _mainActiveEpisode.value = null
            _mainPlaybackSnapshot.value = null
            _isForYouPreview.value = false
            _currentEpisodeId.value = null
            _currentPositionMs.value = 0L
            _totalDurationMs.value = 0L
            _playbackProgress.value = 0f
            _id3Chapters.value = emptyList()
            activeEpisodeBitmap = null
            activeEpisodeArtworkBytes = null
            _activePodcastTitle.value = null
            _activeEpisodeColor.value = Color.BLACK
            updateWidget(context)
            PodcastPlaybackService.updateNotification(context, allowStartService = false)
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            clearPlayerAndState()
        } else {
            scope.launch(Dispatchers.Main.immediate) { clearPlayerAndState() }
        }

        if (!inPreview) {
            scope.launch(NonCancellable + Dispatchers.IO) {
                if (activeEp != null) {
                    runCatching {
                        repository?.recordEpisodeProgress(activeEp, currentPos)
                        userPrefs?.savePlaybackState(
                            episodeId = activeEp.id,
                            positionMs = currentPos,
                            snapshot = ActiveEpisodeSnapshotDto.fromEpisode(activeEp)
                        )
                    }
                }
                runCatching { CloudSyncRepository.getInstance(context).uploadBackup() }
            }
        }
    }

    private fun startForegroundPlaybackService(context: Context) {
        PodcastPlaybackService.updateNotification(context, allowStartService = true)
        lastNotificationUpdate = System.currentTimeMillis()
    }

    fun toggleSaveCurrentEpisode(context: Context) {
        val episode = activeEpisodeState.value ?: return
        PlaybackPersistenceHelper.toggleSaveCurrentEpisode(scope, context, repository, episode, ::updateActiveEpisode)
    }

    fun cycleSleepTimer(context: Context) {
        PlaybackEffectsAndSleepController.cycleSleepTimer(scope, context, _sleepTimerTimeLeft, _sleepTimerMode, { exoPlayer }, ::pausePlayback)
    }

    fun updateAllWidgets(context: Context) = PlaybackArtworkAndWidgets.updateAllWidgets(context)

    fun updateWidget(context: Context) = PlaybackArtworkAndWidgets.updateAllWidgets(context)
}
