package com.example.core.player

import android.content.Context
import android.util.Log
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.UserPreferencesRepository
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import com.example.data.repository.CloudSyncRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal class PlaybackProgressTracker(
    private val scope: CoroutineScope,
    private val getPlayer: () -> ExoPlayer?,
    private val getRepository: () -> CastRepository?,
    private val getUserPrefs: () -> UserPreferencesRepository?,
    private val getAppContext: () -> Context?,
    private val activeEpisodeState: MutableStateFlow<PodcastEpisode?>,
    private val isPlaying: MutableStateFlow<Boolean>,
    private val isForYouPreview: MutableStateFlow<Boolean>,
    private val isPlayingFullEpisode: MutableStateFlow<Boolean>,
    private val isTrimSilenceEnabled: MutableStateFlow<Boolean>,
    private val silenceSavedSeconds: MutableStateFlow<Int>,
    private val playbackProgress: MutableStateFlow<Float>,
    private val currentPositionMs: MutableStateFlow<Long>,
    private val totalDurationMs: MutableStateFlow<Long>,
    private val onUpdateActiveEpisode: (PodcastEpisode) -> Unit,
    private val tag: String
) {
    private var progressJob: Job? = null

    @Volatile
    private var pendingListeningSeconds = 0f

    @Volatile
    var cachedSkipOutroMs = 0L

    @Volatile
    var lastOutroSkippedEpisodeId: String? = null

    @Volatile
    private var lastCloudProgressUploadMs = 0L

    @Volatile
    private var lastWidgetAndNotifRefreshMs = 0L

    @Volatile
    private var cachedOutroEpisodeId: String? = null

    @Volatile
    private var cachedProfileSkipOutroMs: Long? = null

    fun invalidateProfileCache() {
        cachedOutroEpisodeId = null
        cachedProfileSkipOutroMs = null
    }

    fun flushListeningTime() {
        val toFlush = pendingListeningSeconds
        if (toFlush < 0.5f) return
        pendingListeningSeconds = 0f
        PlaybackPersistenceHelper.flushListeningTime(
            scope = scope,
            repository = getRepository(),
            userPrefs = getUserPrefs(),
            seconds = toFlush,
            tag = tag
        )
    }

    fun startTracking() {
        progressJob?.cancel()
        progressJob = scope.launch {
            isPlaying.collectLatest { playing ->
                if (!playing) return@collectLatest
                while (currentCoroutineContext().isActive) {
                    delay(250)
                    val player = getPlayer()
                    val activeEp = activeEpisodeState.value
                    if (player != null && isPlaying.value) {
                        try {
                            if (player.isPlaying) {
                                processPlayingTick(player, activeEp)
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }
            }
        }
    }

    fun cancelTracking() {
        progressJob?.cancel()
        progressJob = null
    }

    private suspend fun processPlayingTick(player: ExoPlayer, activeEp: PodcastEpisode?) {
        val currentPos = player.currentPosition
        val duration = player.duration

        currentPositionMs.value = currentPos
        totalDurationMs.value = duration

        val inPreview = isForYouPreview.value

        if (!inPreview && activeEp != null && activeEp.id != cachedOutroEpisodeId) {
            cachedOutroEpisodeId = activeEp.id
            cachedProfileSkipOutroMs = null
            val feed = activeEp.feedUrl
            val ctx = getAppContext()
            if (feed.isNotBlank() && ctx != null) {
                scope.launch(Dispatchers.IO) {
                    val prof = runCatching {
                        com.example.data.repository.PodcastPlaybackProfileRepository.getInstance(ctx).getProfile(feed)
                    }.getOrNull()
                    if (cachedOutroEpisodeId == activeEp.id) {
                        cachedProfileSkipOutroMs = prof?.skipOutroMs
                    }
                }
            }
        }

        if (!inPreview && duration > 0 && activeEp != null &&
            (activeEp.fullDurationMs <= 0 || kotlin.math.abs(activeEp.fullDurationMs - duration) > 2000)
        ) {
            onUpdateActiveEpisode(activeEp.copy(fullDurationMs = duration))
            scope.launch(Dispatchers.IO) {
                runCatching { getRepository()?.updateEpisodeDuration(activeEp.id, duration) }
            }
        }

        if (duration > 0) {
            playbackProgress.value = currentPos.toFloat() / duration.toFloat()
        }

        if (isTrimSilenceEnabled.value && (0..15).random() == 0) {
            try {
                val dur = player.duration
                val newPos = player.currentPosition + 250
                val target = if (dur > 0) newPos.coerceAtMost(dur) else newPos
                player.seekTo(target)
                silenceSavedSeconds.value += 1
            } catch (e: Exception) {
                Log.w(tag, "Trim silence seek failed", e)
            }
        }

        if (!inPreview) {
            pendingListeningSeconds += 0.25f
            if (pendingListeningSeconds >= 5f) {
                flushListeningTime()
            }

            val outroMs = cachedProfileSkipOutroMs ?: cachedSkipOutroMs
            if (outroMs > 0L &&
                activeEp != null &&
                activeEp.id != lastOutroSkippedEpisodeId &&
                isPlayingFullEpisode.value &&
                duration > outroMs + 15_000L &&
                currentPos >= duration - outroMs
            ) {
                lastOutroSkippedEpisodeId = activeEp.id
                player.seekTo(duration)
            }

            activeEp?.let { ep ->
                val nowMs = System.currentTimeMillis()
                if (currentPos % 5000 < 250) {
                    PlaybackPersistenceHelper.recordProgressAsync(
                        scope = scope,
                        repository = getRepository(),
                        userPrefs = getUserPrefs(),
                        episode = ep,
                        positionMs = currentPos,
                        nonCancellable = true
                    )
                }

                if (duration > 0 && currentPos % 10000 < 250) {
                    val ratio = currentPos.toFloat() / duration.toFloat()
                    PlaybackPersistenceHelper.trackLearningProgress(
                        scope = scope,
                        userPrefs = getUserPrefs(),
                        episode = ep,
                        ratio = ratio
                    )
                }

                if (nowMs - lastCloudProgressUploadMs >= 30_000L) {
                    lastCloudProgressUploadMs = nowMs
                    scope.launch(Dispatchers.IO) {
                        getAppContext()?.let { ctx ->
                            CloudSyncRepository.getInstance(ctx).uploadBackup()
                        }
                    }
                }
            }
        }

        if (!inPreview) {
            val nowRefreshMs = System.currentTimeMillis()
            if (nowRefreshMs - lastWidgetAndNotifRefreshMs >= 3_000L) {
                lastWidgetAndNotifRefreshMs = nowRefreshMs
                getAppContext()?.let { ctx ->
                    PlaybackArtworkAndWidgets.updateAllWidgets(ctx)
                    PodcastPlaybackService.updateNotification(ctx, allowStartService = false)
                }
            }
        }
    }
}
