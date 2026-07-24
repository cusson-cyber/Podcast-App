package com.example.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity

class PodcastPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    companion object {
        const val CHANNEL_ID = "podcast_playback_channel_v2"
        const val NOTIFICATION_ID = 1001

        const val ACTION_PLAY_PAUSE = "com.example.data.ACTION_PLAY_PAUSE"
        const val ACTION_FORWARD = "com.example.data.ACTION_FORWARD"
        const val ACTION_BACKWARD = "com.example.data.ACTION_BACKWARD"
        const val ACTION_STOP = "com.example.data.ACTION_STOP"
        const val ACTION_TOGGLE_FAVORITE = "com.example.data.ACTION_TOGGLE_FAVORITE"
        const val ACTION_CHANGE_SPEED = "com.example.data.ACTION_CHANGE_SPEED"
        const val ACTION_UPDATE_NOTIFICATION = "com.example.data.ACTION_UPDATE_NOTIFICATION"

        fun updateNotification(context: Context) {
            try {
                val intent = Intent(context, PodcastPlaybackService::class.java).apply {
                    action = ACTION_UPDATE_NOTIFICATION
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        // Promptly start foreground to satisfy Android foreground service requirement
        startForegroundWithNotification()

        try {
            val player = PlaybackManager.getOrCreateExoPlayer(applicationContext)
            val openAppIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                this, 0, openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            mediaSession = MediaSession.Builder(this, player)
                .setSessionActivity(pendingIntent)
                .build()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> {
                PlaybackManager.togglePlayPause(applicationContext)
            }
            ACTION_FORWARD -> {
                PlaybackManager.skipForward(applicationContext)
            }
            ACTION_BACKWARD -> {
                PlaybackManager.skipBackward(applicationContext)
            }
            ACTION_TOGGLE_FAVORITE -> {
                PlaybackManager.toggleFavorite(applicationContext)
            }
            ACTION_CHANGE_SPEED -> {
                PlaybackManager.cyclePlaybackSpeed()
            }
            ACTION_STOP -> {
                PlaybackManager.pausePlayback(applicationContext)
                stopForegroundService()
                return START_NOT_STICKY
            }
            ACTION_UPDATE_NOTIFICATION -> {
                startForegroundWithNotification()
            }
            else -> {
                startForegroundWithNotification()
            }
        }
        return START_STICKY
    }

    private fun startForegroundWithNotification() {
        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun buildNotification(): Notification {
        val episode = PlaybackManager.activeEpisode.value
        val isPlaying = PlaybackManager.isPlaying.value

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this, 0, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val playPauseIntent = Intent(this, PodcastPlaybackService::class.java).apply { action = ACTION_PLAY_PAUSE }
        val playPausePendingIntent = PendingIntent.getService(
            this, 1, playPauseIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val backwardIntent = Intent(this, PodcastPlaybackService::class.java).apply { action = ACTION_BACKWARD }
        val backwardPendingIntent = PendingIntent.getService(
            this, 2, backwardIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val forwardIntent = Intent(this, PodcastPlaybackService::class.java).apply { action = ACTION_FORWARD }
        val forwardPendingIntent = PendingIntent.getService(
            this, 3, forwardIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, PodcastPlaybackService::class.java).apply { action = ACTION_STOP }
        val stopPendingIntent = PendingIntent.getService(
            this, 4, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val favoriteIntent = Intent(this, PodcastPlaybackService::class.java).apply { action = ACTION_TOGGLE_FAVORITE }
        val favoritePendingIntent = PendingIntent.getService(
            this, 5, favoriteIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val speedIntent = Intent(this, PodcastPlaybackService::class.java).apply { action = ACTION_CHANGE_SPEED }
        val speedPendingIntent = PendingIntent.getService(
            this, 6, speedIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = episode?.title ?: "CastFlow Podcast"
        val creator = episode?.creatorName ?: "Tocando em segundo plano"

        val playPauseIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playPauseTitle = if (isPlaying) "Pausar" else "Reproduzir"
        val favoriteIcon = if (episode?.isLiked == true) android.R.drawable.btn_star_big_on else android.R.drawable.btn_star_big_off

        val mediaStyle = androidx.media.app.NotificationCompat.MediaStyle()
            .setShowActionsInCompactView(0, 1, 2)
        
        mediaSession?.let {
            mediaStyle.setMediaSession(it.sessionCompatToken)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setLargeIcon(PlaybackManager.activeEpisodeBitmap)
            .setContentTitle(title)
            .setContentText(creator)
            .setContentIntent(contentPendingIntent)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(android.R.drawable.ic_media_rew, "-10s", backwardPendingIntent)
            .addAction(playPauseIcon, playPauseTitle, playPausePendingIntent)
            .addAction(android.R.drawable.ic_media_ff, "+15s", forwardPendingIntent)
            .addAction(favoriteIcon, "Favorito", favoritePendingIntent)
            .addAction(android.R.drawable.ic_menu_sort_by_size, "Velocidade", speedPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Sair", stopPendingIntent)
            .setStyle(mediaStyle)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "CastFlow Controlo de Áudio",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Notificação persistente de reprodução do podcast"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(serviceChannel)
        }
    }

    private fun stopForegroundService() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        stopSelf()
    }

    override fun onDestroy() {
        mediaSession?.run {
            release()
            mediaSession = null
        }
        PlaybackManager.releasePlayer()
        super.onDestroy()
    }
}
