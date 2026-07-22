package com.example.data

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PodcastPlaybackService : Service() {

    companion object {
        const val CHANNEL_ID = "podcast_playback_channel"
        const val NOTIFICATION_ID = 101
        
        const val ACTION_PLAY_PAUSE = "com.example.data.ACTION_PLAY_PAUSE"
        const val ACTION_FORWARD = "com.example.data.ACTION_FORWARD"
        const val ACTION_BACKWARD = "com.example.data.ACTION_BACKWARD"
        const val ACTION_STOP = "com.example.data.ACTION_STOP"
    }

    private val serviceScope = CoroutineScope(Dispatchers.Main)
    private var lastLoadedImageUrl: String? = null
    private var lastLoadedBitmap: Bitmap? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "START_FOREGROUND" -> {
                showNotification()
            }
            ACTION_PLAY_PAUSE -> {
                PlaybackManager.togglePlayPause(applicationContext)
                showNotification()
            }
            ACTION_FORWARD -> {
                PlaybackManager.skipForward(applicationContext)
                showNotification() // update state
            }
            ACTION_BACKWARD -> {
                PlaybackManager.skipBackward(applicationContext)
                showNotification() // update state
            }
            ACTION_STOP -> {
                PlaybackManager.stopPlayback(applicationContext)
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (!PlaybackManager.isPlaying.value) {
            stopSelf()
        }
    }

    private fun showNotification() {
        val activeEp = PlaybackManager.activeEpisode.value
        val imageUrl = activeEp?.creatorAvatar ?: ""

        if (imageUrl.isNotBlank() && imageUrl != lastLoadedImageUrl) {
            serviceScope.launch {
                val bitmap = loadBitmapFromUrl(imageUrl)
                if (bitmap != null) {
                    lastLoadedImageUrl = imageUrl
                    lastLoadedBitmap = bitmap
                    updateNotificationWithBitmap(bitmap)
                } else {
                    updateNotificationWithBitmap(null)
                }
            }
        } else {
            updateNotificationWithBitmap(lastLoadedBitmap)
        }
    }

    private suspend fun loadBitmapFromUrl(url: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val request = ImageRequest.Builder(applicationContext)
                .data(url)
                .allowHardware(false)
                .build()
            val result = applicationContext.imageLoader.execute(request)
            if (result is SuccessResult) {
                val drawable = result.drawable
                if (drawable is android.graphics.drawable.BitmapDrawable) {
                    drawable.bitmap
                } else {
                    null
                }
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun updateNotificationWithBitmap(bitmap: Bitmap?) {
        val activeEp = PlaybackManager.activeEpisode.value
        val isPlaying = PlaybackManager.isPlaying.value

        val title = activeEp?.title ?: "Nenhum podcast ativo"
        val subtitle = activeEp?.creatorName ?: "CastFlow Player"

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingOpenIntent = PendingIntent.getActivity(
            this, 0, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val playPauseIntent = Intent(this, PodcastPlaybackService::class.java).apply { action = ACTION_PLAY_PAUSE }
        val pendingPlayPause = PendingIntent.getService(this, 1, playPauseIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val forwardIntent = Intent(this, PodcastPlaybackService::class.java).apply { action = ACTION_FORWARD }
        val pendingForward = PendingIntent.getService(this, 2, forwardIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val stopIntent = Intent(this, PodcastPlaybackService::class.java).apply { action = ACTION_STOP }
        val pendingStop = PendingIntent.getService(this, 3, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val playPauseIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playPauseText = if (isPlaying) "Pausar" else "Reproduzir"

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(pendingOpenIntent)
            .setOngoing(isPlaying)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_rew, "Voltar 10s", PendingIntent.getService(
                this, 4, Intent(this, PodcastPlaybackService::class.java).apply { action = ACTION_BACKWARD },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            ))
            .addAction(playPauseIcon, playPauseText, pendingPlayPause)
            .addAction(android.R.drawable.ic_media_ff, "Avançar 30s", pendingForward)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Fechar", pendingStop)
            .setStyle(androidx.media.app.NotificationCompat.MediaStyle()
                .setShowActionsInCompactView(0, 1, 2)
            )
            .setColor(0xFFFF5A5F.toInt())

        if (bitmap != null) {
            builder.setLargeIcon(bitmap)
        }

        val notification = builder.build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                startForeground(
                    NOTIFICATION_ID, 
                    notification, 
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } catch (e: Exception) {
                startForeground(NOTIFICATION_ID, notification)
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "Podcast Playback Channel",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Canal para controle de reprodução de áudio em segundo plano"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(serviceChannel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
