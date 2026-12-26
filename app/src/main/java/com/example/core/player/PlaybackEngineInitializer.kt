package com.example.core.player

import android.content.Context
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Metadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.example.data.UserPreferencesRepository
import com.example.data.database.EpisodeChapter
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import com.example.data.rss.ChapterHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

internal class PlaybackEngineHost(
    val tag: String,
    val scope: CoroutineScope,
    val getRepository: () -> CastRepository?,
    val getUserPrefs: () -> UserPreferencesRepository?,
    val getLoadingTimeoutJob: () -> Job?,
    val cancelLoadingTimeout: () -> Unit,
    val activeEpisodeState: MutableStateFlow<PodcastEpisode?>,
    val mainActiveEpisode: MutableStateFlow<PodcastEpisode?>,
    val isPlaying: MutableStateFlow<Boolean>,
    val isLoadingAudio: MutableStateFlow<Boolean>,
    val isPlayingFullEpisode: MutableStateFlow<Boolean>,
    val isForYouPreview: MutableStateFlow<Boolean>,
    val isEpisodeCompleted: MutableStateFlow<Boolean>,
    val playbackProgress: MutableStateFlow<Float>,
    val currentPositionMs: MutableStateFlow<Long>,
    val totalDurationMs: MutableStateFlow<Long>,
    val id3Chapters: MutableStateFlow<List<EpisodeChapter>>,
    val queue: MutableStateFlow<List<PodcastEpisode>>,
    val audioError: MutableStateFlow<String?>,
    val onPlaybackEnded: MutableSharedFlow<Unit>,
    val onDownloadsUpdated: MutableSharedFlow<Unit>,
    val getTimeoutOrErrorListener: () -> ((PodcastEpisode) -> Unit)?,
    val getQueueAutoAdvanceListener: () -> ((PodcastEpisode?, PodcastEpisode) -> Unit)?,
    val getEpisodeCompletedListener: () -> ((PodcastEpisode?) -> Unit)?,
    val onFlushListeningTime: () -> Unit,
    val onPlayAutoplayBeep: () -> Unit,
    val onPlayEpisode: (Context, PodcastEpisode) -> Unit,
    val onReleasePlayer: () -> Unit,
    val onRecoverCodecPlayback: (Context, PodcastEpisode, Long, Boolean, Boolean) -> Unit,
    val onUpdateWidget: (Context) -> Unit,
    val onUpdateNotificationThrottled: (Context) -> Unit
)

internal object PlaybackEngineInitializer {

    @androidx.annotation.OptIn(UnstableApi::class)
    fun buildExoPlayer(context: Context, host: PlaybackEngineHost): ExoPlayer {
        val appCtx = context.applicationContext
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Android; LydraCast/1.0)")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(15000)
        val dataSourceFactory = DefaultDataSource.Factory(appCtx, httpDataSourceFactory)

        val renderersFactory = DefaultRenderersFactory(appCtx)
            .setEnableDecoderFallback(true)

        return ExoPlayer.Builder(appCtx, renderersFactory)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(appCtx).setDataSourceFactory(dataSourceFactory)
            )
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(10000L)
            .setSeekForwardIncrementMs(30000L)
            .build()
            .apply {
                val audioAttributes = AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build()
                setAudioAttributes(audioAttributes, true)
                addListener(createPlayerListener(appCtx, this, host))
            }
    }

    private fun createPlayerListener(
        context: Context,
        player: ExoPlayer,
        host: PlaybackEngineHost
    ): Player.Listener {
        return object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                host.isPlaying.value = isPlaying
                if (isPlaying) {
                    PlaybackCodecLifecycleHelper.cancelIdleCodecRelease()
                }
                host.onUpdateWidget(context)
                PodcastPlaybackService.updateNotification(context, allowStartService = false)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> host.isLoadingAudio.value = true
                    Player.STATE_READY -> {
                        host.cancelLoadingTimeout()
                        host.isLoadingAudio.value = false
                    }
                    Player.STATE_ENDED -> handlePlaybackEnded(context, player, host)
                    Player.STATE_IDLE -> host.isLoadingAudio.value = false
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                host.cancelLoadingTimeout()
                Log.e(host.tag, "ExoPlayer Error (${error.errorCodeName}): ${error.message}", error)
                host.isLoadingAudio.value = false
                val wasActivelyPlaying = host.isPlaying.value || player.playWhenReady
                host.isPlaying.value = false
                val episode = host.activeEpisodeState.value
                val currentPos = runCatching { player.currentPosition }
                    .getOrDefault(host.currentPositionMs.value)
                    .coerceAtLeast(0L)
                if (episode != null && !host.isForYouPreview.value) {
                    PlaybackPersistenceHelper.recordProgressAsync(
                        scope = host.scope,
                        repository = host.getRepository(),
                        userPrefs = host.getUserPrefs(),
                        episode = episode,
                        positionMs = currentPos,
                        nonCancellable = true
                    )
                }
                val isCodecError = PlaybackCodecLifecycleHelper.isCodecOrAudioTrackError(error)
                if (isCodecError) {
                    host.onReleasePlayer()
                    if (episode != null &&
                        wasActivelyPlaying &&
                        PlaybackCodecLifecycleHelper.canAttemptCodecRecovery(episode.id)
                    ) {
                        Log.w(host.tag, "Codec reclaimed/failed; attempting single clean recovery for ${episode.id}")
                        host.onRecoverCodecPlayback(
                            context,
                            episode,
                            currentPos,
                            host.isPlayingFullEpisode.value,
                            host.isForYouPreview.value
                        )
                        return
                    }
                } else {
                    PlaybackCodecLifecycleHelper.stopAndClearMediaOnly(player)
                }
                if (episode != null) {
                    host.audioError.value = "Erro no leitor: ${error.localizedMessage ?: error.errorCodeName}"
                    host.getTimeoutOrErrorListener()?.invoke(episode)
                }
            }

            override fun onMetadata(metadata: Metadata) {
                val discovered = PlaybackEffectsAndSleepController.extractId3Chapters(metadata)
                if (discovered.isNotEmpty()) {
                    val merged = ChapterHelper.normalizeChapters(host.id3Chapters.value + discovered)
                    host.id3Chapters.value = merged
                    val activeEp = host.activeEpisodeState.value
                    if (activeEp != null && activeEp.chaptersJson.isBlank()) {
                        val encoded = ChapterHelper.encodeChapters(merged)
                        if (encoded.isNotBlank()) {
                            host.activeEpisodeState.value = activeEp.copy(chaptersJson = encoded)
                            host.scope.launch(Dispatchers.IO) {
                                runCatching { host.getRepository()?.updateEpisodeChaptersJson(activeEp.id, encoded) }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun handlePlaybackEnded(context: Context, player: ExoPlayer, host: PlaybackEngineHost) {
        host.cancelLoadingTimeout()
        host.isLoadingAudio.value = false
        host.playbackProgress.value = 1f
        host.isPlaying.value = false
        host.isEpisodeCompleted.value = true
        val finishedEp = host.activeEpisodeState.value
        val wasFullEpisode = host.isPlayingFullEpisode.value
        val inPreview = host.isForYouPreview.value
        host.onFlushListeningTime()
        host.onUpdateWidget(context)
        PodcastPlaybackService.updateNotification(context, allowStartService = false)

        if (!inPreview && finishedEp != null && finishedEp.id.isNotBlank()) {
            host.queue.value = host.queue.value.filterNot { it.id == finishedEp.id }
        }

        if (!inPreview && finishedEp != null && wasFullEpisode) {
            val completedPos = maxOf(
                host.totalDurationMs.value,
                host.currentPositionMs.value,
                finishedEp.playbackPositionMs
            )
            PlaybackPersistenceHelper.handleEpisodeCompletion(
                scope = host.scope,
                context = context,
                repository = host.getRepository(),
                userPrefs = host.getUserPrefs(),
                finishedEp = finishedEp,
                completedPos = completedPos,
                onMarkListenedInUi = { doneEp ->
                    if (host.activeEpisodeState.value?.id == doneEp.id) {
                        host.activeEpisodeState.value = host.activeEpisodeState.value?.copy(isListened = true)
                        if (!host.isForYouPreview.value) {
                            host.mainActiveEpisode.value = host.activeEpisodeState.value
                        }
                    }
                },
                onAutoDeletedInUi = { doneEp ->
                    if (host.activeEpisodeState.value?.id == doneEp.id) {
                        host.activeEpisodeState.value = host.activeEpisodeState.value?.copy(
                            isListened = true,
                            isDownloaded = false,
                            isSavedForOffline = false,
                            localFilePath = null
                        )
                        if (!host.isForYouPreview.value) {
                            host.mainActiveEpisode.value = host.activeEpisodeState.value
                        }
                    }
                },
                onDownloadsUpdated = { host.onDownloadsUpdated.tryEmit(Unit) },
                tag = host.tag
            )
        }

        host.scope.launch { host.onPlaybackEnded.emit(Unit) }

        val completedListener = host.getEpisodeCompletedListener()
        if (!inPreview && completedListener != null) {
            PlaybackCodecLifecycleHelper.stopAndClearMediaOnly(player)
            completedListener.invoke(finishedEp)
        } else if (!inPreview && host.queue.value.isNotEmpty()) {
            host.onPlayAutoplayBeep()
            val next = host.queue.value.first()
            host.queue.value = host.queue.value.drop(1)
            val listener = host.getQueueAutoAdvanceListener()
            if (listener != null) {
                listener.invoke(finishedEp, next)
            } else {
                host.onPlayEpisode(context, next)
            }
        } else {
            // Release MediaCodec decoder promptly when finished with no immediate next track
            PlaybackCodecLifecycleHelper.stopAndClearMediaOnly(player)
        }
    }
}
