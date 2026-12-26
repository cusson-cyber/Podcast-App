package com.example.core.player

import android.content.Context
import android.util.Log
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.database.PodcastEpisode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

internal object PlaybackCodecLifecycleHelper {

    private const val TAG = "PlaybackCodecLifecycle"
    private const val IDLE_PAUSE_RELEASE_DELAY_MS = 12_000L

    private var idleReleaseJob: Job? = null
    @Volatile
    private var lastRecoveredEpisodeId: String? = null

    fun isCodecOrAudioTrackError(error: PlaybackException): Boolean {
        val code = error.errorCode
        if (code == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            code == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
            code == PlaybackException.ERROR_CODE_DECODING_FAILED ||
            code == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ||
            code == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
            code == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
            code == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED
        ) {
            return true
        }
        val msg = "${error.message.orEmpty()} ${error.cause?.message.orEmpty()}".lowercase()
        return error.cause is IllegalStateException ||
            "mediacodec" in msg ||
            "resource manager" in msg ||
            "codec" in msg
    }

    fun canAttemptCodecRecovery(episodeId: String): Boolean {
        if (episodeId.isBlank() || lastRecoveredEpisodeId == episodeId) return false
        lastRecoveredEpisodeId = episodeId
        return true
    }

    fun resetRecoveryTracking() {
        lastRecoveredEpisodeId = null
    }

    fun stopAndClearMediaOnly(player: ExoPlayer?) {
        if (player != null) {
            runCatching {
                player.playWhenReady = false
                if (player.playbackState != Player.STATE_IDLE || player.mediaItemCount > 0) {
                    player.stop()
                    player.clearMediaItems()
                }
            }.onFailure { e ->
                Log.w(TAG, "Failed stopping/clearing ExoPlayer media items", e)
            }
        }
        PlaybackSessionStarter.clearLoadedMediaEpisodeId()
    }

    fun cancelIdleCodecRelease() {
        idleReleaseJob?.cancel()
        idleReleaseJob = null
    }

    fun scheduleIdleCodecRelease(
        scope: CoroutineScope,
        getPlayer: () -> ExoPlayer?,
        isPlaying: MutableStateFlow<Boolean>,
        isLoadingAudio: MutableStateFlow<Boolean>,
        currentPositionMs: MutableStateFlow<Long>,
        delayMs: Long = IDLE_PAUSE_RELEASE_DELAY_MS
    ) {
        idleReleaseJob?.cancel()
        idleReleaseJob = scope.launch(Dispatchers.Main.immediate) {
            delay(delayMs)
            if (!isPlaying.value && !isLoadingAudio.value) {
                val player = getPlayer()
                if (player != null && !player.isPlaying) {
                    runCatching {
                        val pos = player.currentPosition
                        if (pos > 0L) currentPositionMs.value = pos
                    }
                    stopAndClearMediaOnly(player)
                }
            }
        }
    }

    fun launchIdleMetadataSync(
        host: PlaybackSessionHost,
        context: Context,
        episode: PodcastEpisode
    ): Job {
        return host.scope.launch {
            PlaybackArtworkAndWidgets.loadArtworkAndRefreshUi(
                scope = host.scope,
                context = context,
                avatarUrlRaw = episode.creatorAvatar,
                activeEpisodeColor = host.activeEpisodeColor,
                onBitmapLoaded = host.setActiveEpisodeBitmap
            )
            val resolvedTitle = kotlinx.coroutines.withContext(Dispatchers.IO) {
                episode.feedUrl.takeIf { it.isNotBlank() }?.let { feed ->
                    runCatching { host.getRepository()?.getChannelByUrl(feed)?.title?.takeIf { it.isNotBlank() } }.getOrNull()
                } ?: episode.creatorName.takeIf { it.isNotBlank() }
            }
            host.activePodcastTitle.value = resolvedTitle
            kotlinx.coroutines.withContext(Dispatchers.Main.immediate) {
                host.onUpdateWidget(context)
                PodcastPlaybackService.updateNotification(context, allowStartService = false)
            }
        }
    }
}
