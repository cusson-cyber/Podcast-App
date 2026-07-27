package com.example.data

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.database.PodcastEpisode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

object FeedPlaybackManager {
    private var exoPlayer: ExoPlayer? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _activeEpisode = MutableStateFlow<PodcastEpisode?>(null)
    val activeEpisode: StateFlow<PodcastEpisode?> = _activeEpisode.asStateFlow()

    private val _playbackProgress = MutableStateFlow(0f)
    val playbackProgress: StateFlow<Float> = _playbackProgress.asStateFlow()

    private val _isLoadingAudio = MutableStateFlow(false)
    val isLoadingAudio: StateFlow<Boolean> = _isLoadingAudio.asStateFlow()

    fun getOrCreateExoPlayer(context: Context): ExoPlayer {
        if (exoPlayer == null) {
            val player = ExoPlayer.Builder(context.applicationContext).build().apply {
                val audioAttributes = AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build()
                setAudioAttributes(audioAttributes, true)
                
                addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _isPlaying.value = isPlaying
                    }
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        _isLoadingAudio.value = (playbackState == Player.STATE_BUFFERING)
                    }
                })
            }
            exoPlayer = player
            startProgressTracking()
        }
        return exoPlayer!!
    }

    private fun startProgressTracking() {
        scope.launch {
            while (true) {
                delay(250)
                val player = exoPlayer
                if (player != null && _isPlaying.value) {
                    val currentPos = player.currentPosition
                    val duration = player.duration
                    if (duration > 0) {
                        _playbackProgress.value = currentPos.toFloat() / duration.toFloat()
                    }
                }
            }
        }
    }

    fun getCurrentPosition(): Long {
        return exoPlayer?.currentPosition ?: 0L
    }

    fun playEpisode(context: Context, episode: PodcastEpisode) {
        _activeEpisode.value = episode
        val player = getOrCreateExoPlayer(context)
        
        // Notify global player to pause
        PlaybackManager.pausePlayback(context)

        scope.launch(Dispatchers.Main) {
            val mediaItem = MediaItem.fromUri(android.net.Uri.parse(episode.audioUrl))
            player.setMediaItem(mediaItem)
            player.prepare()
            player.playWhenReady = true
            _isPlaying.value = true
        }
    }

    fun pausePlayback() {
        exoPlayer?.let { player ->
            if (player.isPlaying) {
                player.pause()
                _isPlaying.value = false
            }
        }
    }

    fun togglePlayPause() {
        exoPlayer?.let { player ->
            if (player.isPlaying) {
                player.pause()
            } else {
                player.play()
            }
        }
    }
    
    fun releasePlayer() {
        exoPlayer?.release()
        exoPlayer = null
    }
}
