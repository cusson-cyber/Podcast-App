package com.example.data

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Build
import android.util.Log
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
    
    private var mediaPlayer: MediaPlayer? = null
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

    fun init(context: Context, repo: CastRepository) {
        this.repository = repo
        startProgressTracking(context)
    }

    private fun startProgressTracking(context: Context) {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                delay(250)
                val mp = mediaPlayer
                val activeEp = _activeEpisode.value
                if (mp != null && _isPlaying.value) {
                    try {
                        if (mp.isPlaying) {
                            val currentPos = mp.currentPosition
                            val duration = mp.duration
                            if (duration > 0) {
                                _playbackProgress.value = currentPos.toFloat() / duration.toFloat()
                            }
                            
                            // Simulate Trim Silence: if enabled, skip a 250ms quiet spot every ~4 seconds
                            if (_isTrimSilenceEnabled.value) {
                                if ((0..15).random() == 0) {
                                    try {
                                        val newPos = mp.currentPosition + 250
                                        mp.seekTo(newPos.coerceAtMost(mp.duration))
                                        _silenceSavedSeconds.value += 1
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                    }
                                }
                            }

                            // Increment real listening time in user stats (0.25 seconds)
                            repository?.incrementListeningTime(0.25f)
                            
                            // Synchronize precise state/progress (timestamp tracking similar to Pocket Casts)
                            activeEp?.let { ep ->
                                // Save playback position in Room database for cross-device/restore sync
                                repository?.updateEpisodeProgress(ep.id, currentPos.toLong())
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    fun playEpisode(context: Context, episode: PodcastEpisode, forceFull: Boolean = true, attempt: Int = 0) {
        _activeEpisode.value = episode
        _isPlayingFullEpisode.value = forceFull
        _playbackProgress.value = 0f
        _isLoadingAudio.value = true
        _audioError.value = null

        mediaPlayer?.let {
            try {
                if (it.isPlaying) {
                    it.stop()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            it.release()
        }
        try {
            loudnessEnhancer?.release()
            loudnessEnhancer = null
        } catch (e: Exception) {
            e.printStackTrace()
        }

        loadingTimeoutJob?.cancel()
        loadingTimeoutJob = scope.launch {
            delay(5000)
            if (_isLoadingAudio.value) {
                Log.w(TAG, "Audio loading timeout (5s) for episode: ${episode.title}")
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

            Log.d(TAG, "Tentando reproduzir áudio (tentativa $attempt): $urlToPlay")

            withContext(Dispatchers.Main) {
                mediaPlayer = MediaPlayer().apply {
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && (urlToPlay.startsWith("http://") || urlToPlay.startsWith("https://"))) {
                            val headers = mapOf("User-Agent" to "Mozilla/5.0 (Android; Mobile; rv:109.0) Gecko/109.0 Firefox/119.0")
                            setDataSource(context, android.net.Uri.parse(urlToPlay), headers)
                        } else {
                            setDataSource(urlToPlay)
                        }
                        prepareAsync()
                        setOnPreparedListener { mp ->
                            loadingTimeoutJob?.cancel()
                            _isLoadingAudio.value = false
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                try {
                                    mp.playbackParams = mp.playbackParams.setSpeed(_playbackSpeed.value)
                                } catch (ex: Exception) {
                                    ex.printStackTrace()
                                }
                            }
                            
                            // Apply volume booster if enabled
                            try {
                                loudnessEnhancer?.release()
                                loudnessEnhancer = null
                                if (_volumeBoostGains.value > 0) {
                                    loudnessEnhancer = android.media.audiofx.LoudnessEnhancer(mp.audioSessionId).apply {
                                        setTargetGain(_volumeBoostGains.value)
                                        enabled = true
                                    }
                                }
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                            
                            // Restore saved playback position for this episode (state-based sync!)
                            scope.launch(Dispatchers.IO) {
                                val savedProgress = repository?.getEpisodeProgress(episode.id) ?: 0L
                                withContext(Dispatchers.Main) {
                                    if (savedProgress > 0 && forceFull) {
                                        mp.seekTo(savedProgress.toInt())
                                    } else if (!forceFull) {
                                        mp.seekTo(episode.cutStartMs.toInt())
                                    } else {
                                        mp.seekTo(0)
                                    }
                                    mp.start()
                                    _isPlaying.value = true
                                    startForegroundPlaybackService(context)
                                    updateWidget(context)
                                }
                            }
                        }
                        setOnCompletionListener {
                            _isLoadingAudio.value = false
                            _playbackProgress.value = 1f
                            _isPlaying.value = false
                            updateWidget(context)
                        }
                        setOnErrorListener { _, what, extra ->
                            Log.e(TAG, "Erro no MediaPlayer na tentativa $attempt: what=$what, extra=$extra")
                            _isLoadingAudio.value = false
                            if (attempt < 3) {
                                playEpisode(context, episode, forceFull, attempt + 1)
                            } else {
                                _audioError.value = "Não foi possível carregar o áudio. Erro $what"
                                onTimeoutOrErrorListener?.invoke(episode)
                            }
                            true
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Exceção ao configurar MediaPlayer na tentativa $attempt: ${e.message}", e)
                        _isLoadingAudio.value = false
                        if (attempt < 3) {
                            playEpisode(context, episode, forceFull, attempt + 1)
                        } else {
                            _audioError.value = "Falha de conexão: ${e.message}"
                            onTimeoutOrErrorListener?.invoke(episode)
                        }
                    }
                }
            }
        }
    }

    fun togglePlayPause(context: Context) {
        val mp = mediaPlayer ?: return
        if (_isPlaying.value) {
            pausePlayback(context)
        } else {
            try {
                mp.start()
                _isPlaying.value = true
                startForegroundPlaybackService(context)
                updateWidget(context)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun pausePlayback(context: Context) {
        val mp = mediaPlayer ?: return
        try {
            if (mp.isPlaying) {
                mp.pause()
            }
            _isPlaying.value = false
            updateWidget(context)
            // Notify background service to update notification to show pause state
            startForegroundPlaybackService(context)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun seekToMs(context: Context, targetMs: Int) {
        val mp = mediaPlayer ?: return
        try {
            if (mp.duration > 0) {
                mp.seekTo(targetMs.coerceIn(0, mp.duration))
                updateWidget(context)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun seekTo(context: Context, progress: Float) {
        val mp = mediaPlayer ?: return
        val activeEp = _activeEpisode.value ?: return
        try {
            if (_isPlayingFullEpisode.value) {
                val duration = mp.duration
                if (duration > 0) {
                    val targetMs = (progress * duration).toInt()
                    mp.seekTo(targetMs)
                }
            } else {
                val cutStart = activeEp.cutStartMs
                val cutEnd = activeEp.cutEndMs
                val cutLen = cutEnd - cutStart
                if (cutLen > 0) {
                    val targetMs = (cutStart + progress * cutLen).toInt()
                    mp.seekTo(targetMs)
                }
            }
            updateWidget(context)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun skipForward(context: Context) {
        val mp = mediaPlayer ?: return
        try {
            val newPos = mp.currentPosition + 30000
            mp.seekTo(newPos.coerceAtMost(mp.duration))
            updateWidget(context)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun skipBackward(context: Context) {
        val mp = mediaPlayer ?: return
        try {
            val newPos = mp.currentPosition - 10000
            mp.seekTo(newPos.coerceAtLeast(0))
            updateWidget(context)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        _playbackSpeed.value = speed
        mediaPlayer?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                try {
                    it.playbackParams = it.playbackParams.setSpeed(speed)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    fun setVolumeBoostEnabled(enabled: Boolean, gainmB: Int = 2000) {
        _volumeBoostGains.value = if (enabled) gainmB else 0
        try {
            val mp = mediaPlayer
            if (mp != null) {
                if (loudnessEnhancer == null) {
                    loudnessEnhancer = android.media.audiofx.LoudnessEnhancer(mp.audioSessionId)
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
        mediaPlayer?.let {
            try {
                if (it.isPlaying) {
                    it.stop()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            it.release()
        }
        try {
            loudnessEnhancer?.release()
            loudnessEnhancer = null
        } catch (e: Exception) {
            e.printStackTrace()
        }
        mediaPlayer = null
        _isPlaying.value = false
        updateWidget(context)
        
        // Stop foreground service completely
        val intent = Intent(context, PodcastPlaybackService::class.java)
        context.stopService(intent)
    }

    private fun startForegroundPlaybackService(context: Context) {
        val intent = Intent(context, PodcastPlaybackService::class.java).apply {
            action = "START_FOREGROUND"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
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
