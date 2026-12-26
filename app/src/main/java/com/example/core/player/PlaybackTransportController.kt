package com.example.core.player

import android.content.Context
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.UserPreferencesRepository
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import com.example.data.repository.CloudSyncRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

internal class PlaybackTransportHost(
    val scope: CoroutineScope,
    val getPlayer: () -> ExoPlayer?,
    val getRepository: () -> CastRepository?,
    val getUserPrefs: () -> UserPreferencesRepository?,
    val getAppContext: () -> Context?,
    val activeEpisodeState: MutableStateFlow<PodcastEpisode?>,
    val isPlaying: MutableStateFlow<Boolean>,
    val isLoadingAudio: MutableStateFlow<Boolean>,
    val isPlayingFullEpisode: MutableStateFlow<Boolean>,
    val isForYouPreview: MutableStateFlow<Boolean>,
    val isEpisodeCompleted: MutableStateFlow<Boolean>,
    val playbackProgress: MutableStateFlow<Float>,
    val currentPositionMs: MutableStateFlow<Long>,
    val totalDurationMs: MutableStateFlow<Long>,
    val playbackSpeed: MutableStateFlow<Float>,
    val onFlushListeningTime: () -> Unit,
    val onResetOutroSkipped: () -> Unit,
    val onStartPlaybackInternal: (
        context: Context,
        episode: PodcastEpisode,
        forceFull: Boolean,
        attempt: Int,
        initialPosition: Long?,
        isPreview: Boolean,
        autoPlay: Boolean
    ) -> Unit,
    val onReleasePlayer: () -> Unit,
    val onStartForegroundService: (Context) -> Unit,
    val onUpdateWidget: (Context) -> Unit,
    val onUpdateNotificationThrottled: (Context) -> Unit
)

internal object PlaybackTransportController {

    fun playOrResumeFromController(host: PlaybackTransportHost, context: Context) {
        val player = host.getPlayer()
        if (player?.isPlaying == true && !host.isEpisodeCompleted.value) {
            host.isPlaying.value = true
            host.onStartForegroundService(context)
            return
        }
        togglePlayPause(host, context)
    }

    fun skipToNextEpisode(
        host: PlaybackTransportHost,
        context: Context,
        onSkipToNextListener: (() -> PodcastEpisode?)?,
        queue: MutableStateFlow<List<PodcastEpisode>>
    ) {
        val handledByListener = onSkipToNextListener?.invoke()
        if (handledByListener != null) return
        val next = queue.value.firstOrNull() ?: return
        queue.value = queue.value.drop(1)
        host.onStartPlaybackInternal(context, next, true, 0, null, false, true)
    }

    fun skipToPreviousEpisode(
        host: PlaybackTransportHost,
        context: Context,
        onSkipToPreviousListener: (() -> PodcastEpisode?)?
    ) {
        val handledByListener = onSkipToPreviousListener?.invoke()
        if (handledByListener != null) return
        if (host.activeEpisodeState.value != null) {
            seekToMs(host, context, 0)
        }
    }

    fun togglePlayPause(host: PlaybackTransportHost, context: Context) {
        PlaybackCodecLifecycleHelper.cancelIdleCodecRelease()
        host.scope.launch(Dispatchers.Main.immediate) {
            val activeEp = host.activeEpisodeState.value
            val player = host.getPlayer()
            if (player == null) {
                if (activeEp != null) {
                    val startPos = if (host.isEpisodeCompleted.value) {
                        if (host.isPlayingFullEpisode.value) 0L else activeEp.cutStartMs.coerceAtLeast(0L)
                    } else {
                        host.currentPositionMs.value.takeIf { it > 0L }
                    }
                    host.onStartPlaybackInternal(
                        context,
                        activeEp,
                        host.isPlayingFullEpisode.value,
                        0,
                        startPos,
                        host.isForYouPreview.value,
                        true
                    )
                }
                return@launch
            }
            if (player.isPlaying) {
                pausePlayback(host, context)
                return@launch
            }

            val isCompleted = host.isEpisodeCompleted.value ||
                player.playbackState == Player.STATE_ENDED ||
                (host.totalDurationMs.value > 0L && host.playbackProgress.value >= 0.999f)

            if (isCompleted && activeEp != null) {
                val startPos = if (host.isPlayingFullEpisode.value) 0L else activeEp.cutStartMs.coerceAtLeast(0L)
                host.isEpisodeCompleted.value = false
                host.currentPositionMs.value = startPos
                host.playbackProgress.value = if (activeEp.fullDurationMs > 0L && startPos > 0L) {
                    (startPos.toFloat() / activeEp.fullDurationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                host.onResetOutroSkipped()
                if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount == 0) {
                    host.onStartPlaybackInternal(
                        context,
                        activeEp,
                        host.isPlayingFullEpisode.value,
                        0,
                        startPos,
                        host.isForYouPreview.value,
                        true
                    )
                } else {
                    try {
                        if (player.playbackState == Player.STATE_IDLE) {
                            player.prepare()
                        }
                        player.seekTo(startPos)
                        player.playWhenReady = true
                        player.play()
                        host.isPlaying.value = true
                        if (!host.isForYouPreview.value) {
                            PlaybackPersistenceHelper.recordPlaybackStartedAsync(
                                scope = host.scope,
                                repository = host.getRepository(),
                                userPrefs = host.getUserPrefs(),
                                episode = activeEp,
                                startPos = startPos
                            )
                        }
                        host.onStartForegroundService(context)
                        host.onUpdateWidget(context)
                    } catch (e: Exception) {
                        e.printStackTrace()
                        host.onReleasePlayer()
                        host.onStartPlaybackInternal(
                            context,
                            activeEp,
                            host.isPlayingFullEpisode.value,
                            0,
                            startPos,
                            host.isForYouPreview.value,
                            true
                        )
                    }
                }
                return@launch
            }

            if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount == 0 && activeEp != null) {
                host.onStartPlaybackInternal(
                    context,
                    activeEp,
                    host.isPlayingFullEpisode.value,
                    0,
                    host.currentPositionMs.value.takeIf { it > 0L },
                    host.isForYouPreview.value,
                    true
                )
                return@launch
            }

            try {
                if (player.playbackState == Player.STATE_IDLE) {
                    player.prepare()
                }
                player.play()
                host.isPlaying.value = true
                host.onStartForegroundService(context)
                host.onUpdateWidget(context)
            } catch (e: Exception) {
                e.printStackTrace()
                if (activeEp != null) {
                    host.onReleasePlayer()
                    host.onStartPlaybackInternal(
                        context,
                        activeEp,
                        host.isPlayingFullEpisode.value,
                        0,
                        host.currentPositionMs.value.takeIf { it > 0L },
                        host.isForYouPreview.value,
                        true
                    )
                }
            }
        }
    }

    fun pausePlayback(host: PlaybackTransportHost, context: Context) {
        host.scope.launch(Dispatchers.Main.immediate) {
            val player = host.getPlayer() ?: return@launch
            try {
                val activeEp = host.activeEpisodeState.value
                val currentPos = player.currentPosition
                val inPreview = host.isForYouPreview.value
                if (!inPreview) host.onFlushListeningTime()
                player.pause()
                host.isPlaying.value = false
                PlaybackCodecLifecycleHelper.scheduleIdleCodecRelease(
                    scope = host.scope,
                    getPlayer = host.getPlayer,
                    isPlaying = host.isPlaying,
                    isLoadingAudio = host.isLoadingAudio,
                    currentPositionMs = host.currentPositionMs
                )
                host.onUpdateWidget(context)
                PodcastPlaybackService.updateNotification(context, allowStartService = false)
                if (!inPreview) {
                    host.scope.launch(NonCancellable + Dispatchers.IO) {
                        if (activeEp != null) {
                            runCatching {
                                host.getRepository()?.recordEpisodeProgress(activeEp, currentPos)
                                host.getUserPrefs()?.savePlaybackState(
                                    episodeId = activeEp.id,
                                    positionMs = currentPos,
                                    snapshot = ActiveEpisodeSnapshotDto.fromEpisode(activeEp)
                                )
                            }
                        }
                        runCatching { CloudSyncRepository.getInstance(context).uploadBackup() }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun seekToMs(host: PlaybackTransportHost, context: Context, targetMs: Int) {
        host.scope.launch(Dispatchers.Main.immediate) {
            val player = host.getPlayer()
            val activeEp = host.activeEpisodeState.value
            val inPreview = host.isForYouPreview.value
            val loadedPlayer = player?.takeIf { it.mediaItemCount > 0 && it.playbackState != Player.STATE_IDLE }
            val dur = (loadedPlayer?.duration?.takeIf { it > 0L } ?: 0L)
                .takeIf { it > 0L } ?: host.totalDurationMs.value.takeIf { it > 0L } ?: (activeEp?.fullDurationMs ?: 0L)
            try {
                val clamped = if (dur > 0L) targetMs.toLong().coerceIn(0L, dur) else targetMs.toLong().coerceAtLeast(0L)
                loadedPlayer?.seekTo(clamped)
                host.currentPositionMs.value = clamped
                if (dur > 0L) {
                    host.playbackProgress.value = (clamped.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    if (clamped < dur - 500L) host.isEpisodeCompleted.value = false
                }
                if (!inPreview && activeEp != null) {
                    PlaybackPersistenceHelper.updateSimpleProgressAsync(
                        scope = host.scope,
                        repository = host.getRepository(),
                        userPrefs = host.getUserPrefs(),
                        episode = activeEp.copy(playbackPositionMs = clamped),
                        positionMs = clamped
                    )
                }
                host.onUpdateWidget(context)
                PodcastPlaybackService.updateNotification(context, allowStartService = false)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun seekTo(host: PlaybackTransportHost, context: Context, progress: Float) {
        host.scope.launch(Dispatchers.Main.immediate) {
            val player = host.getPlayer()
            val activeEp = host.activeEpisodeState.value ?: return@launch
            val inPreview = host.isForYouPreview.value
            val loadedPlayer = player?.takeIf { it.mediaItemCount > 0 && it.playbackState != Player.STATE_IDLE }
            try {
                val clampedProgress = progress.coerceIn(0f, 1f)
                var targetMs: Long? = null
                if (host.isPlayingFullEpisode.value) {
                    val duration = (loadedPlayer?.duration?.takeIf { it > 0L } ?: 0L)
                        .takeIf { it > 0L }
                        ?: host.totalDurationMs.value.takeIf { it > 0L }
                        ?: activeEp.fullDurationMs
                    if (duration > 0) {
                        targetMs = (clampedProgress * duration).toLong()
                        loadedPlayer?.seekTo(targetMs)
                    }
                } else {
                    val cutStart = activeEp.cutStartMs
                    val cutEnd = activeEp.cutEndMs
                    val cutLen = cutEnd - cutStart
                    if (cutLen > 0) {
                        targetMs = (cutStart + clampedProgress * cutLen).toLong()
                        loadedPlayer?.seekTo(targetMs)
                    }
                }
                if (clampedProgress < 0.99f) {
                    host.isEpisodeCompleted.value = false
                }
                host.playbackProgress.value = clampedProgress
                if (targetMs != null) {
                    host.currentPositionMs.value = targetMs
                    if (!inPreview) {
                        PlaybackPersistenceHelper.updateSimpleProgressAsync(
                            scope = host.scope,
                            repository = host.getRepository(),
                            userPrefs = host.getUserPrefs(),
                            episode = activeEp,
                            positionMs = targetMs
                        )
                    }
                }
                host.onUpdateWidget(context)
                PodcastPlaybackService.updateNotification(context, allowStartService = false)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun skipForward(host: PlaybackTransportHost, context: Context) {
        host.scope.launch(Dispatchers.Main.immediate) {
            val player = host.getPlayer()
            val activeEp = host.activeEpisodeState.value ?: return@launch
            val inPreview = host.isForYouPreview.value
            try {
                val loadedPlayer = player?.takeIf { it.mediaItemCount > 0 && it.playbackState != Player.STATE_IDLE }
                val dur = (loadedPlayer?.duration?.takeIf { it > 0L } ?: 0L)
                    .takeIf { it > 0L } ?: host.totalDurationMs.value.takeIf { it > 0L } ?: activeEp.fullDurationMs
                val basePos = loadedPlayer?.currentPosition ?: host.currentPositionMs.value
                val newPos = basePos + 30000L
                val target = if (dur > 0L) newPos.coerceAtMost(dur) else newPos
                loadedPlayer?.seekTo(target)
                host.currentPositionMs.value = target
                if (dur > 0L) {
                    host.playbackProgress.value = (target.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                }
                if (!inPreview) {
                    PlaybackPersistenceHelper.updateSimpleProgressAsync(
                        scope = host.scope,
                        repository = host.getRepository(),
                        userPrefs = host.getUserPrefs(),
                        episode = activeEp.copy(playbackPositionMs = target),
                        positionMs = target
                    )
                }
                host.onUpdateWidget(context)
                PodcastPlaybackService.updateNotification(context, allowStartService = false)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun skipBackward(host: PlaybackTransportHost, context: Context) {
        host.scope.launch(Dispatchers.Main.immediate) {
            val player = host.getPlayer()
            val activeEp = host.activeEpisodeState.value ?: return@launch
            val inPreview = host.isForYouPreview.value
            try {
                val loadedPlayer = player?.takeIf { it.mediaItemCount > 0 && it.playbackState != Player.STATE_IDLE }
                val dur = (loadedPlayer?.duration?.takeIf { it > 0L } ?: 0L)
                    .takeIf { it > 0L } ?: host.totalDurationMs.value.takeIf { it > 0L } ?: activeEp.fullDurationMs
                val basePos = loadedPlayer?.currentPosition ?: host.currentPositionMs.value
                val newPos = (basePos - 10000L).coerceAtLeast(0L)
                loadedPlayer?.seekTo(newPos)
                host.currentPositionMs.value = newPos
                host.isEpisodeCompleted.value = false
                if (dur > 0L) {
                    host.playbackProgress.value = (newPos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                }
                if (!inPreview) {
                    PlaybackPersistenceHelper.updateSimpleProgressAsync(
                        scope = host.scope,
                        repository = host.getRepository(),
                        userPrefs = host.getUserPrefs(),
                        episode = activeEp.copy(playbackPositionMs = newPos),
                        positionMs = newPos
                    )
                }
                host.onUpdateWidget(context)
                PodcastPlaybackService.updateNotification(context, allowStartService = false)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun setPlaybackSpeed(host: PlaybackTransportHost, speed: Float) {
        host.scope.launch(Dispatchers.Main.immediate) {
            host.playbackSpeed.value = speed
            host.getPlayer()?.let { player ->
                try {
                    player.setPlaybackSpeed(speed)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            host.getAppContext()?.let {
                PodcastPlaybackService.updateNotification(it, allowStartService = false)
                host.onUpdateWidget(it)
            }
        }
    }

    fun cyclePlaybackSpeed(host: PlaybackTransportHost) {
        val speeds = listOf(1.0f, 1.25f, 1.5f, 2.0f)
        val currentSpeed = host.playbackSpeed.value
        val nextSpeed = speeds[(speeds.indexOf(currentSpeed) + 1) % speeds.size]
        setPlaybackSpeed(host, nextSpeed)
        host.getAppContext()?.let { ctx ->
            host.scope.launch(Dispatchers.IO) {
                PlaybackWidgetHydrator.persistSpeedFromWidget(ctx, nextSpeed)
            }
        }
    }
}
