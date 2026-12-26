package com.example.core.player

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.UserPreferencesRepository
import com.example.data.database.EpisodeChapter
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import com.example.data.rss.ChapterHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class PlaybackSessionHost(
    val tag: String,
    val scope: CoroutineScope,
    val getOrCreatePlayer: (Context) -> ExoPlayer,
    val getExistingPlayer: () -> ExoPlayer?,
    val getRepository: () -> CastRepository?,
    val getUserPrefs: () -> UserPreferencesRepository?,
    val setAppContext: (Context) -> Unit,
    val activeEpisodeState: MutableStateFlow<PodcastEpisode?>,
    val mainActiveEpisode: MutableStateFlow<PodcastEpisode?>,
    val mainPlaybackSnapshot: MutableStateFlow<PlaybackManager.MainPlaybackSnapshot?>,
    val isForYouPreview: MutableStateFlow<Boolean>,
    val isPlaying: MutableStateFlow<Boolean>,
    val isLoadingAudio: MutableStateFlow<Boolean>,
    val isPlayingFullEpisode: MutableStateFlow<Boolean>,
    val isEpisodeCompleted: MutableStateFlow<Boolean>,
    val currentEpisodeId: MutableStateFlow<String?>,
    val currentPositionMs: MutableStateFlow<Long>,
    val totalDurationMs: MutableStateFlow<Long>,
    val playbackProgress: MutableStateFlow<Float>,
    val playbackSpeed: MutableStateFlow<Float>,
    val id3Chapters: MutableStateFlow<List<EpisodeChapter>>,
    val queue: MutableStateFlow<List<PodcastEpisode>>,
    val audioError: MutableStateFlow<String?>,
    val activePodcastTitle: MutableStateFlow<String?>,
    val activeEpisodeColor: MutableStateFlow<Int>,
    val getActiveEpisodeBitmap: () -> Bitmap?,
    val getActiveEpisodeArtworkBytes: () -> ByteArray?,
    val setActiveEpisodeBitmap: (Bitmap?, ByteArray?) -> Unit,
    val getPlayJob: () -> Job?,
    val setPlayJob: (Job?) -> Unit,
    val getLoadingTimeoutJob: () -> Job?,
    val setLoadingTimeoutJob: (Job?) -> Unit,
    val onFlushListeningTime: () -> Unit,
    val onResetOutroSkipped: () -> Unit,
    val getTimeoutOrErrorListener: () -> ((PodcastEpisode) -> Unit)?,
    val onReleasePlayer: () -> Unit,
    val onStartForegroundService: (Context) -> Unit,
    val onUpdateWidget: (Context) -> Unit
)

internal object PlaybackSessionStarter {

    @Volatile
    private var loadedMediaEpisodeId: String? = null

    internal fun clearLoadedMediaEpisodeId() {
        loadedMediaEpisodeId = null
    }

    internal fun markLoadedMediaEpisodeForTest(episodeId: String?) {
        loadedMediaEpisodeId = episodeId
    }

    fun playEpisodeList(
        host: PlaybackSessionHost,
        context: Context,
        episodes: List<PodcastEpisode>,
        startIndex: Int,
        initialPositionMs: Long?
    ) {
        if (episodes.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, episodes.lastIndex)
        val target = episodes[safeIdx]
        val remaining = episodes.drop(safeIdx + 1)
        if (remaining.isNotEmpty()) {
            host.queue.value = remaining
        }
        playEpisode(host, context, target, forceFull = true, attempt = 0, initialPosition = initialPositionMs)
    }

    fun playForYouPreview(host: PlaybackSessionHost, context: Context, episode: PodcastEpisode) {
        if (!host.isForYouPreview.value) {
            val currentMain = host.activeEpisodeState.value
            if (currentMain != null) {
                val pos = (host.getExistingPlayer()?.currentPosition ?: host.currentPositionMs.value).coerceAtLeast(0L)
                host.mainPlaybackSnapshot.value = PlaybackManager.MainPlaybackSnapshot(
                    episode = currentMain,
                    positionMs = pos,
                    wasPlayingFull = host.isPlayingFullEpisode.value
                )
                host.mainActiveEpisode.value = currentMain
                PlaybackPersistenceHelper.updateSimpleProgressAsync(
                    scope = host.scope,
                    repository = host.getRepository(),
                    userPrefs = host.getUserPrefs(),
                    episode = currentMain,
                    positionMs = pos
                )
            }
            host.isForYouPreview.value = true
        }
        startPlaybackInternal(host, context, episode, forceFull = true, attempt = 0, initialPosition = 0L, isPreview = true, autoPlay = true)
    }

    fun exitForYouPreview(host: PlaybackSessionHost, context: Context) {
        if (!host.isForYouPreview.value) return
        host.isForYouPreview.value = false
        val snap = host.mainPlaybackSnapshot.value
        host.mainPlaybackSnapshot.value = null
        host.getPlayJob()?.cancel()
        host.getLoadingTimeoutJob()?.cancel()
        PlaybackCodecLifecycleHelper.cancelIdleCodecRelease()
        PlaybackCodecLifecycleHelper.stopAndClearMediaOnly(host.getExistingPlayer())
        host.isPlaying.value = false
        host.isLoadingAudio.value = false
        host.isEpisodeCompleted.value = false
        if (snap != null) {
            host.mainActiveEpisode.value = snap.episode
            startPlaybackInternal(host, context, snap.episode, snap.wasPlayingFull, 0, snap.positionMs, isPreview = false, autoPlay = false)
        } else {
            host.activeEpisodeState.value = null
            host.mainActiveEpisode.value = null
            host.activePodcastTitle.value = null
            host.setActiveEpisodeBitmap(null, null)
            host.currentEpisodeId.value = null
            host.currentPositionMs.value = 0L
            host.totalDurationMs.value = 0L
            host.playbackProgress.value = 0f
            host.id3Chapters.value = emptyList()
            host.onUpdateWidget(context)
            PodcastPlaybackService.updateNotification(context, allowStartService = false)
        }
    }

    fun promoteForYouEpisode(
        host: PlaybackSessionHost,
        context: Context,
        episode: PodcastEpisode,
        forceFull: Boolean
    ): PodcastEpisode? {
        val wasInPreview = host.isForYouPreview.value
        val previousMain = if (wasInPreview) host.mainPlaybackSnapshot.value?.episode else host.mainActiveEpisode.value
        val existingPlayer = host.getExistingPlayer()
        val isSameActiveEpisode = host.activeEpisodeState.value?.id == episode.id
        val continuePos = if (wasInPreview && isSameActiveEpisode) {
            (existingPlayer?.currentPosition ?: host.currentPositionMs.value).coerceAtLeast(0L)
        } else null

        host.isForYouPreview.value = false
        host.mainPlaybackSnapshot.value = null

        if (existingPlayer != null &&
            isSameActiveEpisode &&
            loadedMediaEpisodeId == episode.id &&
            existingPlayer.mediaItemCount > 0 &&
            existingPlayer.playbackState != Player.STATE_IDLE &&
            existingPlayer.playbackState != Player.STATE_ENDED
        ) {
            val pos = (existingPlayer.currentPosition.takeIf { it >= 0L } ?: host.currentPositionMs.value).coerceAtLeast(0L)
            val promotedEpisode = (host.activeEpisodeState.value ?: episode).copy(playbackPositionMs = pos)
            host.setAppContext(context.applicationContext)
            host.activeEpisodeState.value = promotedEpisode
            host.mainActiveEpisode.value = promotedEpisode
            host.currentEpisodeId.value = promotedEpisode.id
            host.isPlayingFullEpisode.value = forceFull
            host.isEpisodeCompleted.value = false
            host.isLoadingAudio.value = existingPlayer.playbackState == Player.STATE_BUFFERING
            host.audioError.value = null
            host.currentPositionMs.value = pos
            val dur = existingPlayer.duration.takeIf { it > 0L } ?: promotedEpisode.fullDurationMs
            host.totalDurationMs.value = dur
            host.playbackProgress.value = if (dur > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f

            if (!existingPlayer.isPlaying) {
                existingPlayer.playWhenReady = true
                existingPlayer.play()
            }
            host.isPlaying.value = true
            host.onStartForegroundService(context)
            host.onUpdateWidget(context)

            host.scope.launch(Dispatchers.IO) {
                PlaybackPersistenceHelper.recordPlaybackStartAndHistory(
                    userPrefs = host.getUserPrefs(),
                    repository = host.getRepository(),
                    episode = promotedEpisode,
                    positionMs = pos
                )
                PlaybackPersistenceHelper.recordProgressAsync(
                    scope = host.scope,
                    repository = host.getRepository(),
                    userPrefs = host.getUserPrefs(),
                    episode = promotedEpisode,
                    positionMs = pos,
                    nonCancellable = true
                )
            }
        } else {
            playEpisode(host, context, episode, forceFull = forceFull, attempt = 0, initialPosition = continuePos)
        }
        return previousMain?.takeIf { it.id != episode.id }
    }

    fun restoreSessionIfIdle(host: PlaybackSessionHost, context: Context, episode: PodcastEpisode, positionMs: Long) {
        if (host.activeEpisodeState.value != null || host.mainActiveEpisode.value != null) return
        val safePos = positionMs.coerceAtLeast(0L)
        val restored = episode.copy(playbackPositionMs = safePos)
        host.setAppContext(context.applicationContext)
        host.isForYouPreview.value = false
        host.isEpisodeCompleted.value = false
        host.activeEpisodeState.value = restored
        host.mainActiveEpisode.value = restored
        host.activePodcastTitle.value = restored.creatorName.takeIf { it.isNotBlank() }
        host.currentEpisodeId.value = restored.id
        host.isPlayingFullEpisode.value = true
        host.isPlaying.value = false
        host.currentPositionMs.value = safePos
        host.totalDurationMs.value = restored.fullDurationMs
        host.playbackProgress.value = if (restored.fullDurationMs > 0L) (safePos.toFloat() / restored.fullDurationMs.toFloat()).coerceIn(0f, 1f) else 0f
        host.id3Chapters.value = ChapterHelper.decodeStoredChapters(restored.chaptersJson)
        if (restored.creatorAvatar.isNotBlank() && host.getActiveEpisodeBitmap() == null) {
            PlaybackArtworkAndWidgets.loadArtworkAndRefreshUi(host.scope, context, restored.creatorAvatar, host.activeEpisodeColor, host.setActiveEpisodeBitmap, isPreview = false)
        }
        host.onUpdateWidget(context)
        PodcastPlaybackService.updateNotification(context, allowStartService = false)
    }

    fun playEpisode(
        host: PlaybackSessionHost,
        context: Context,
        episode: PodcastEpisode,
        forceFull: Boolean,
        attempt: Int,
        initialPosition: Long?
    ) {
        host.isForYouPreview.value = false
        host.mainPlaybackSnapshot.value = null
        startPlaybackInternal(host, context, episode, forceFull, attempt, initialPosition, isPreview = false, autoPlay = true)
    }

    fun startPlaybackInternal(
        host: PlaybackSessionHost,
        context: Context,
        episode: PodcastEpisode,
        forceFull: Boolean = true,
        attempt: Int = 0,
        initialPosition: Long? = null,
        isPreview: Boolean = false,
        autoPlay: Boolean = true
    ) {
        if (!isPreview) host.onFlushListeningTime()
        host.onResetOutroSkipped()
        if (attempt == 0) host.id3Chapters.value = ChapterHelper.decodeStoredChapters(episode.chaptersJson)

        val isSwitchingEpisode = host.activeEpisodeState.value?.id != episode.id
        if (isSwitchingEpisode) {
            host.setActiveEpisodeBitmap(null, null)
            host.activeEpisodeColor.value = android.graphics.Color.BLACK
        }

        PlaybackCodecLifecycleHelper.cancelIdleCodecRelease()
        if (attempt == 0) {
            PlaybackCodecLifecycleHelper.resetRecoveryTracking()
        }
        host.getPlayJob()?.cancel()
        host.getLoadingTimeoutJob()?.cancel()
        host.isEpisodeCompleted.value = false
        host.activeEpisodeState.value = episode
        if (!isPreview) host.mainActiveEpisode.value = episode
        host.activePodcastTitle.value = episode.creatorName.takeIf { it.isNotBlank() }
        host.currentEpisodeId.value = episode.id
        host.isPlayingFullEpisode.value = forceFull
        host.isLoadingAudio.value = autoPlay
        host.audioError.value = null
        host.currentPositionMs.value = initialPosition ?: episode.playbackPositionMs
        host.totalDurationMs.value = episode.fullDurationMs
        host.playbackProgress.value = if (episode.fullDurationMs > 0) {
            (host.currentPositionMs.value.toFloat() / episode.fullDurationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f
        host.setAppContext(context.applicationContext)
        if (!isPreview) {
            host.onUpdateWidget(context)
            PodcastPlaybackService.updateNotification(context, allowStartService = false)
        }

        if (!autoPlay) {
            // Do not prepare ExoPlayer / allocate MediaCodec when session is paused or restored idle
            PlaybackCodecLifecycleHelper.stopAndClearMediaOnly(host.getExistingPlayer())
            host.isPlaying.value = false
            host.isLoadingAudio.value = false
            host.setPlayJob(PlaybackCodecLifecycleHelper.launchIdleMetadataSync(host, context, episode))
            return
        }

        val job = host.scope.launch {
            PlaybackArtworkAndWidgets.loadArtworkAndRefreshUi(
                scope = host.scope,
                context = context,
                avatarUrlRaw = episode.creatorAvatar,
                activeEpisodeColor = host.activeEpisodeColor,
                onBitmapLoaded = host.setActiveEpisodeBitmap,
                isPreview = isPreview
            )

            host.getLoadingTimeoutJob()?.cancel()
            host.setLoadingTimeoutJob(
                host.scope.launch {
                    delay(8000)
                    if (host.isLoadingAudio.value && host.activeEpisodeState.value?.id == episode.id) {
                        Log.w(host.tag, "Audio loading timeout (8s) for episode: ${episode.title}")
                        host.isLoadingAudio.value = false
                        host.isPlaying.value = false
                        host.getPlayJob()?.cancel()
                        PlaybackCodecLifecycleHelper.stopAndClearMediaOnly(host.getExistingPlayer())
                        host.getTimeoutOrErrorListener()?.invoke(episode)
                    }
                }
            )

            val resolvedPodcastTitle = withContext(Dispatchers.IO) {
                episode.feedUrl.takeIf { it.isNotBlank() }?.let { feed ->
                    runCatching { host.getRepository()?.getChannelByUrl(feed)?.title?.takeIf { it.isNotBlank() } }.getOrNull()
                } ?: episode.creatorName.takeIf { it.isNotBlank() }
            }
            currentCoroutineContext().ensureActive()
            host.activePodcastTitle.value = resolvedPodcastTitle
            if (!isPreview) {
                withContext(Dispatchers.Main.immediate) { host.onUpdateWidget(context) }
            }

            val urlToPlay = withContext(Dispatchers.IO) {
                if (!isPreview) {
                    PlaybackPersistenceHelper.recordPlaybackStartAndHistory(
                        userPrefs = host.getUserPrefs(),
                        repository = host.getRepository(),
                        episode = episode,
                        positionMs = host.currentPositionMs.value
                    )
                }
                PlaybackStreamResolver.resolvePlayableAudioUrl(context, episode, attempt)
            }

            val trimmedUrl = urlToPlay.trim()
            val hasValidScheme = trimmedUrl.startsWith("http://", true) ||
                trimmedUrl.startsWith("https://", true) ||
                trimmedUrl.startsWith("content://", true) ||
                trimmedUrl.startsWith("file://", true)
            if (trimmedUrl.isBlank() || !hasValidScheme) {
                Log.w(host.tag, "URL de áudio inválida após resolução para episódio: ${episode.title} ($trimmedUrl)")
                host.getLoadingTimeoutJob()?.cancel()
                host.isLoadingAudio.value = false
                host.isPlaying.value = false
                if (autoPlay) {
                    host.audioError.value = "Áudio indisponível para este episódio."
                    host.getTimeoutOrErrorListener()?.invoke(episode)
                }
                return@launch
            }

            Log.d(host.tag, "Tentando reproduzir áudio via ExoPlayer (tentativa $attempt, preview=$isPreview): $urlToPlay")

            val savedProgress = if (isPreview) 0L else withContext(Dispatchers.IO) {
                host.getRepository()?.getEpisodeProgress(episode.id) ?: 0L
            }
            val rawDuration = episode.fullDurationMs.takeIf { it > 0L } ?: host.totalDurationMs.value
            val isSavedAtEnd = episode.isListened || (rawDuration > 0L && savedProgress >= (rawDuration * 0.95f).toLong())
            val resolvedSavedProgress = when {
                !forceFull -> savedProgress
                isSavedAtEnd -> 0L
                else -> maxOf(savedProgress, episode.playbackPositionMs.coerceAtLeast(0L))
            }
            val channelProfile = if (!isPreview && episode.feedUrl.isNotBlank()) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        com.example.data.repository.PodcastPlaybackProfileRepository
                            .getInstance(context)
                            .getProfile(episode.feedUrl)
                    }.getOrNull()
                }
            } else null

            val effectiveSpeed = if (!isPreview && channelProfile != null) {
                channelProfile.playbackSpeed
            } else if (!isPreview) {
                withContext(Dispatchers.IO) {
                    runCatching { host.getUserPrefs()?.playbackSpeedFlow?.first() }.getOrNull()
                } ?: host.playbackSpeed.value
            } else {
                host.playbackSpeed.value
            }
            host.playbackSpeed.value = effectiveSpeed

            val skipIntroMs = if (isPreview) 0L else (channelProfile?.skipIntroMs ?: withContext(Dispatchers.IO) {
                host.getUserPrefs()?.skipIntroMsFlow?.first() ?: 0L
            })

            try {
                currentCoroutineContext().ensureActive()
                val player = host.getOrCreatePlayer(context)
                PlaybackCodecLifecycleHelper.stopAndClearMediaOnly(player)
                val cachedBmp = host.getActiveEpisodeBitmap() ?: PlaybackArtworkAndWidgets.getCachedBitmap(episode.creatorAvatar)
                val cachedBytes = host.getActiveEpisodeArtworkBytes() ?: PlaybackArtworkAndWidgets.getCachedBytes(episode.creatorAvatar)
                val mediaItem = PodcastMediaMetadataMapper.buildPlayableMediaItem(
                    episode = episode,
                    playableUri = urlToPlay,
                    podcastName = resolvedPodcastTitle,
                    artworkBitmap = cachedBmp,
                    artworkBytes = cachedBytes,
                    playbackSpeed = effectiveSpeed,
                    currentPositionMs = host.currentPositionMs.value,
                    totalDurationMs = rawDuration
                )
                player.setMediaItem(mediaItem)
                player.volume = 1f
                player.setPlaybackSpeed(effectiveSpeed)
                player.prepare()

                val effectiveStartPos = when {
                    initialPosition != null -> initialPosition
                    resolvedSavedProgress > 0 && forceFull -> resolvedSavedProgress
                    forceFull && skipIntroMs > 0L && (episode.fullDurationMs <= 0L || skipIntroMs < episode.fullDurationMs - 5_000L) -> skipIntroMs
                    !forceFull -> episode.cutStartMs
                    else -> 0L
                }
                player.seekTo(effectiveStartPos)
                loadedMediaEpisodeId = episode.id

                if (!isPreview) {
                    PlaybackPersistenceHelper.recordProgressAsync(host.scope, host.getRepository(), host.getUserPrefs(), episode, effectiveStartPos, nonCancellable = true)
                }

                if (autoPlay) {
                    currentCoroutineContext().ensureActive()
                    if (!isPreview) host.onStartForegroundService(context)
                    player.playWhenReady = true
                    host.isPlaying.value = true
                } else {
                    player.playWhenReady = false
                    host.isPlaying.value = false
                    host.isLoadingAudio.value = false
                    PodcastPlaybackService.updateNotification(context, allowStartService = false)
                }
                if (!isPreview) host.onUpdateWidget(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(host.tag, "Exceção ao configurar ExoPlayer na tentativa $attempt: ${e.message}", e)
                host.isLoadingAudio.value = false
                host.isPlaying.value = false
                if (e is IllegalStateException) {
                    host.onReleasePlayer()
                } else {
                    PlaybackCodecLifecycleHelper.stopAndClearMediaOnly(host.getExistingPlayer())
                }
                val isStillTarget = currentCoroutineContext().isActive &&
                    host.activeEpisodeState.value?.id == episode.id
                if (attempt < 2 && autoPlay && isStillTarget) {
                    delay(150)
                    if (currentCoroutineContext().isActive && host.activeEpisodeState.value?.id == episode.id) {
                        startPlaybackInternal(host, context, episode, forceFull, attempt + 1, initialPosition, isPreview, autoPlay)
                    }
                } else if (autoPlay && isStillTarget) {
                    host.audioError.value = "Falha de conexão: ${e.message}"
                    host.getTimeoutOrErrorListener()?.invoke(episode)
                }
            }
        }
        host.setPlayJob(job)
    }
}
