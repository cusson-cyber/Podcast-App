package com.example.data

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URL
import java.net.URI

object PlaybackManager {
    private const val TAG = "PlaybackManager"
    
    private var exoPlayer: ExoPlayer? = null
    private var repository: CastRepository? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var progressJob: Job? = null
    
    // Playback state flows
    private val _activeEpisode = MutableStateFlow<PodcastEpisode?>(null)
    val activeEpisode: StateFlow<PodcastEpisode?> = _activeEpisode.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isLoadingAudio = MutableStateFlow(false)
    val isLoadingAudio: StateFlow<Boolean> = _isLoadingAudio.asStateFlow()

    private val _isPlayingFullEpisode = MutableStateFlow(false)
    val isPlayingFullEpisode: StateFlow<Boolean> = _isPlayingFullEpisode.asStateFlow()

    private val _playbackProgress = MutableStateFlow(0f)
    val playbackProgress: StateFlow<Float> = _playbackProgress.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _audioError = MutableStateFlow<String?>(null)
    val audioError: StateFlow<String?> = _audioError.asStateFlow()

    // Volume Booster State (Gain in mB, 0 to 3000mB where 0 is off)
    private val _volumeBoostGains = MutableStateFlow(0)
    val volumeBoostGains: StateFlow<Int> = _volumeBoostGains.asStateFlow()

    private var loudnessEnhancer: android.media.audiofx.LoudnessEnhancer? = null

    // Trim Silence State
    private val _isTrimSilenceEnabled = MutableStateFlow(false)
    val isTrimSilenceEnabled: StateFlow<Boolean> = _isTrimSilenceEnabled.asStateFlow()

    private val _silenceSavedSeconds = MutableStateFlow(0)
    val silenceSavedSeconds: StateFlow<Int> = _silenceSavedSeconds.asStateFlow()

    // Sleep Timer State (in seconds remaining, null when inactive)
    private val _sleepTimerTimeLeft = MutableStateFlow<Int?>(null)
    val sleepTimerTimeLeft: StateFlow<Int?> = _sleepTimerTimeLeft.asStateFlow()

    private var sleepTimerJob: Job? = null
    private var loadingTimeoutJob: Job? = null
    var onTimeoutOrErrorListener: ((PodcastEpisode) -> Unit)? = null

    private var appContext: Context? = null

    fun releasePlayer() {
        try {
            exoPlayer?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        exoPlayer = null
    }

    fun getOrCreateExoPlayer(context: Context): ExoPlayer {
        if (exoPlayer == null) {
            val player = ExoPlayer.Builder(context.applicationContext).build().apply {
                val audioAttributes = AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build()
                setAudioAttributes(audioAttributes, true) // Handles Audio Focus automatically (pauses on calls / other media)
                
                addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _isPlaying.value = isPlaying
                        updateWidget(context)
                        updateNotificationThrottled(context)
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        when (playbackState) {
                            Player.STATE_BUFFERING -> {
                                _isLoadingAudio.value = true
                            }
                            Player.STATE_READY -> {
                                _isLoadingAudio.value = false
                            }
                            Player.STATE_ENDED -> {
                                _isLoadingAudio.value = false
                                _playbackProgress.value = 1f
                                _isPlaying.value = false
                                updateWidget(context)
                            }
                            Player.STATE_IDLE -> {
                                _isLoadingAudio.value = false
                            }
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.e(TAG, "ExoPlayer Error: ${error.message}", error)
                        _isLoadingAudio.value = false
                        val episode = _activeEpisode.value
                        if (episode != null) {
                            _audioError.value = "Erro no leitor: ${error.localizedMessage}"
                            onTimeoutOrErrorListener?.invoke(episode)
                        }
                    }
                })
            }
            exoPlayer = player
        }
        return exoPlayer!!
    }

    fun init(context: Context, repo: CastRepository) {
        this.appContext = context.applicationContext
        this.repository = repo
        getOrCreateExoPlayer(context)
        startProgressTracking(context)
    }

    private fun startProgressTracking(context: Context) {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                delay(250)
                val player = exoPlayer
                val activeEp = _activeEpisode.value
                if (player != null && _isPlaying.value) {
                    try {
                        if (player.isPlaying) {
                            val currentPos = player.currentPosition
                            val duration = player.duration
                            if (duration > 0) {
                                _playbackProgress.value = currentPos.toFloat() / duration.toFloat()
                            }
                            
                            // Simulate Trim Silence: if enabled, skip a 250ms quiet spot every ~4 seconds
                            if (_isTrimSilenceEnabled.value) {
                                if ((0..15).random() == 0) {
                                    try {
                                        val newPos = player.currentPosition + 250
                                        player.seekTo(newPos.coerceAtMost(player.duration))
                                        _silenceSavedSeconds.value += 1
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                    }
                                }
                            }

                            // Increment real listening time in user stats (0.25 seconds)
                            repository?.incrementListeningTime(0.25f)
                            
                            // Synchronize precise state/progress
                            activeEp?.let { ep ->
                                repository?.updateEpisodeProgress(ep.id, currentPos)
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    private var lastNotificationUpdate = 0L

    fun updateNotificationThrottled(context: Context) {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastNotificationUpdate > 2000) { // Throttle to 2000ms
            PodcastPlaybackService.updateNotification(context)
            lastNotificationUpdate = currentTime
        }
    }

    var activeEpisodeBitmap: android.graphics.Bitmap? = null
    
    fun playEpisode(context: Context, episode: PodcastEpisode, forceFull: Boolean = true, attempt: Int = 0, initialPosition: Long? = null) {
        com.example.data.FeedPlaybackManager.pausePlayback()
        _activeEpisode.value = episode
        _isPlayingFullEpisode.value = forceFull
        _playbackProgress.value = 0f
        _isLoadingAudio.value = true
        _audioError.value = null
        
        // Load bitmap in background
        scope.launch(Dispatchers.IO) {
            try {
                val url = java.net.URL(episode.creatorAvatar)
                activeEpisodeBitmap = android.graphics.BitmapFactory.decodeStream(url.openConnection().getInputStream())
                withContext(Dispatchers.Main) {
                    updateNotificationThrottled(context)
                }
            } catch (e: Exception) {
                activeEpisodeBitmap = null
            }
        }

        val player = getOrCreateExoPlayer(context)

        loadingTimeoutJob?.cancel()
        loadingTimeoutJob = scope.launch {
            delay(8000)
            if (_isLoadingAudio.value) {
                Log.w(TAG, "Audio loading timeout (8s) for episode: ${episode.title}")
                _isLoadingAudio.value = false
                onTimeoutOrErrorListener?.invoke(episode)
            }
        }

        scope.launch(Dispatchers.IO) {
            val isYoutube = episode.id.startsWith("yt_") || episode.audioUrl.contains("yewtu.be") || episode.youtubeUrl.contains("youtube.com") || episode.youtubeUrl.contains("youtu.be")
            val urlToPlay = if (isYoutube) {
                val videoId = if (episode.id.startsWith("yt_")) {
                    episode.id.substring(3)
                } else {
                    extractYoutubeVideoId(episode.audioUrl) ?: extractYoutubeVideoId(episode.youtubeUrl)
                }
                if (videoId != null) {
                    if (attempt <= 1) {
                        getUrlForAttempt("https://yewtu.be/latest_version?id=$videoId&itag=140", attempt)
                    } else {
                        if (attempt == 2) {
                            fetchYoutubeAudioFromCobalt(videoId) ?: getUrlForAttempt("https://yewtu.be/latest_version?id=$videoId&itag=140", attempt)
                        } else {
                            getUrlForAttempt("https://yewtu.be/latest_version?id=$videoId&itag=140", attempt)
                        }
                    }
                } else {
                    getUrlForAttempt(episode.audioUrl, attempt)
                }
            } else {
                episode.audioUrl
            }

            Log.d(TAG, "Tentando reproduzir áudio via ExoPlayer (tentativa $attempt): $urlToPlay")

            val savedProgress = repository?.getEpisodeProgress(episode.id) ?: 0L

            withContext(Dispatchers.Main) {
                try {
                    val mediaItem = MediaItem.fromUri(android.net.Uri.parse(urlToPlay))
                    player.setMediaItem(mediaItem)
                    player.setPlaybackSpeed(_playbackSpeed.value)
                    player.prepare()

                    if (initialPosition != null) {
                        player.seekTo(initialPosition)
                    } else if (savedProgress > 0 && forceFull) {
                        player.seekTo(savedProgress)
                    } else if (!forceFull) {
                        player.seekTo(episode.cutStartMs)
                    } else {
                        player.seekTo(0)
                    }

                    startForegroundPlaybackService(context)
                    player.playWhenReady = true
                    _isPlaying.value = true
                    updateWidget(context)
                } catch (e: Exception) {
                    Log.e(TAG, "Exceção ao configurar ExoPlayer na tentativa $attempt: ${e.message}", e)
                    _isLoadingAudio.value = false
                    if (attempt < 3) {
                        playEpisode(context, episode, forceFull, attempt + 1, initialPosition)
                    } else {
                        _audioError.value = "Falha de conexão: ${e.message}"
                        onTimeoutOrErrorListener?.invoke(episode)
                    }
                }
            }
        }
    }

    fun togglePlayPause(context: Context) {
        val player = exoPlayer ?: return
        if (player.isPlaying) {
            pausePlayback(context)
        } else {
            try {
                // Pause feed player if playing
                com.example.data.FeedPlaybackManager.pausePlayback()
                player.play()
                _isPlaying.value = true
                startForegroundPlaybackService(context)
                updateWidget(context)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun pausePlayback(context: Context) {
        val player = exoPlayer ?: return
        try {
            player.pause()
            _isPlaying.value = false
            updateWidget(context)
            startForegroundPlaybackService(context)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun seekToMs(context: Context, targetMs: Int) {
        val player = exoPlayer ?: return
        try {
            if (player.duration > 0) {
                player.seekTo(targetMs.toLong().coerceIn(0, player.duration))
                updateWidget(context)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun seekTo(context: Context, progress: Float) {
        val player = exoPlayer ?: return
        val activeEp = _activeEpisode.value ?: return
        try {
            if (_isPlayingFullEpisode.value) {
                val duration = player.duration
                if (duration > 0) {
                    val targetMs = (progress * duration).toLong()
                    player.seekTo(targetMs)
                }
            } else {
                val cutStart = activeEp.cutStartMs
                val cutEnd = activeEp.cutEndMs
                val cutLen = cutEnd - cutStart
                if (cutLen > 0) {
                    val targetMs = (cutStart + progress * cutLen).toLong()
                    player.seekTo(targetMs)
                }
            }
            updateWidget(context)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun skipForward(context: Context) {
        val player = exoPlayer ?: return
        try {
            val newPos = player.currentPosition + 15000
            player.seekTo(newPos.coerceAtMost(player.duration))
            updateWidget(context)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun skipBackward(context: Context) {
        val player = exoPlayer ?: return
        try {
            val newPos = player.currentPosition - 10000
            player.seekTo(newPos.coerceAtLeast(0))
            updateWidget(context)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        _playbackSpeed.value = speed
        exoPlayer?.let { player ->
            try {
                player.setPlaybackSpeed(speed)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun cyclePlaybackSpeed() {
        val speeds = listOf(1.0f, 1.25f, 1.5f, 2.0f)
        val currentSpeed = _playbackSpeed.value
        val nextSpeed = speeds[(speeds.indexOf(currentSpeed) + 1) % speeds.size]
        setPlaybackSpeed(nextSpeed)
        updateNotificationThrottled(appContext ?: return)
    }

    fun toggleFavorite(context: Context) {
        val episode = _activeEpisode.value ?: return
        scope.launch {
            repository?.toggleLikeEpisode(episode.id)
            _activeEpisode.value = episode.copy(isLiked = !episode.isLiked)
            updateNotificationThrottled(context)
        }
    }

    fun setVolumeBoostEnabled(enabled: Boolean, gainmB: Int = 2000) {
        _volumeBoostGains.value = if (enabled) gainmB else 0
        try {
            val player = exoPlayer
            if (player != null) {
                if (loudnessEnhancer == null) {
                    val audioSessionId = player.audioSessionId
                    if (audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                        loudnessEnhancer = android.media.audiofx.LoudnessEnhancer(audioSessionId)
                    }
                }
                loudnessEnhancer?.let {
                    it.enabled = enabled
                    if (enabled) {
                        it.setTargetGain(gainmB)
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun setTrimSilenceEnabled(enabled: Boolean) {
        _isTrimSilenceEnabled.value = enabled
    }

    fun startSleepTimer(context: Context, minutes: Int) {
        sleepTimerJob?.cancel()
        _sleepTimerTimeLeft.value = minutes * 60
        sleepTimerJob = scope.launch {
            while (_sleepTimerTimeLeft.value != null && _sleepTimerTimeLeft.value!! > 0) {
                delay(1000)
                _sleepTimerTimeLeft.value = _sleepTimerTimeLeft.value!! - 1
            }
            if (_sleepTimerTimeLeft.value == 0) {
                pausePlayback(context)
            }
            _sleepTimerTimeLeft.value = null
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        _sleepTimerTimeLeft.value = null
    }

    fun stopPlayback(context: Context) {
        exoPlayer?.let { player ->
            try {
                if (player.isPlaying) {
                    player.stop()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        _isPlaying.value = false
        _activeEpisode.value = null
        updateWidget(context)
        
        // Removed: context.stopService(intent) 
        // We should let the MediaSessionService handle its own lifecycle based on playback state
    }

    private fun startForegroundPlaybackService(context: Context) {
        updateNotificationThrottled(context)
    }

    fun updateWidget(context: Context) {
        val intent = Intent(context, com.example.widget.PodcastWidgetProvider::class.java).apply {
            action = "com.example.widget.UPDATE_PLAYBACK_STATE"
        }
        context.sendBroadcast(intent)

        val intentLarge = Intent(context, com.example.widget.PodcastLargeWidgetProvider::class.java).apply {
            action = "com.example.widget.UPDATE_PLAYBACK_STATE"
        }
        context.sendBroadcast(intentLarge)

        val intentMini = Intent(context, com.example.widget.PodcastMiniWidgetProvider::class.java).apply {
            action = "com.example.widget.UPDATE_PLAYBACK_STATE"
        }
        context.sendBroadcast(intentMini)
    }

    // Helper utilities for streaming Resolve
    private fun extractYoutubeVideoId(url: String): String? {
        val pattern = "(?i)(?:youtube\\.com\\/(?:[^\\/]+\\/.+\\/|(?:v|e(?:mbed)?)\\/|.*[?&]v=)|youtu\\.be\\/)([^\"&?\\/\\s]{11})".toRegex()
        return pattern.find(url)?.groupValues?.get(1)
    }

    private fun getUrlForAttempt(originalUrl: String, attempt: Int): String {
        if (originalUrl.contains("yewtu.be") || originalUrl.contains("latest_version")) {
            val domains = listOf(
                "yewtu.be",
                "invidious.nerdvpn.de",
                "invidious.flokinet.to",
                "invidious.privacydev.net",
                "iv.ggtyler.dev",
                "invidious.projectsegfau.lt",
                "invidious.lunar.icu"
            )
            val index = attempt % domains.size
            val baseHost = if (originalUrl.contains("yewtu.be")) "yewtu.be" else {
                try {
                    URI(originalUrl).host ?: ""
                } catch (e: Exception) {
                    ""
                }
            }
            if (baseHost.isNotEmpty()) {
                return originalUrl.replace(baseHost, domains[index])
            }
        }
        return originalUrl
    }

    private suspend fun fetchYoutubeAudioFromCobalt(videoId: String): String? {
        return withContext(Dispatchers.IO) {
            try {
                val url = URL("https://api.cobalt.tools/api/json")
                val connection = url.openConnection() as java.net.HttpURLConnection
                connection.requestMethod = "POST"
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Content-Type", "application/json")
                connection.connectTimeout = 5000
                connection.readTimeout = 5000
                connection.doOutput = true
                
                val jsonInputString = "{\"url\":\"https://www.youtube.com/watch?v=$videoId\",\"isAudioOnly\":true,\"audioFormat\":\"mp3\"}"
                connection.outputStream.use { os ->
                    val input = jsonInputString.toByteArray(charset("utf-8"))
                    os.write(input, 0, input.size)
                }
                
                if (connection.responseCode == 200) {
                    val responseText = connection.inputStream.bufferedReader().use { it.readText() }
                    val urlRegex = "\"url\"\\s*:\\s*\"([^\"]+)\"".toRegex()
                    val match = urlRegex.find(responseText)
                    if (match != null) {
                        return@withContext match.groupValues[1].replace("\\/", "/")
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            null
        }
    }
}
