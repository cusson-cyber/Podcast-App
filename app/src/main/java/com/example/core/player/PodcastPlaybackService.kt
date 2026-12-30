package com.example.core.player

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.lang.ref.WeakReference

class PodcastPlaybackService : MediaLibraryService() {

    private var mediaLibrarySession: MediaLibrarySession? = null
    private var lastCustomLayoutSignature: String? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        const val CHANNEL_ID = "podcast_playback_channel_v4"
        const val NOTIFICATION_ID = 2024

        const val ACTION_PLAY_PAUSE = "com.example.data.ACTION_PLAY_PAUSE"
        const val ACTION_FORWARD = "com.example.data.ACTION_FORWARD"
        const val ACTION_BACKWARD = "com.example.data.ACTION_BACKWARD"
        const val ACTION_STOP = "com.example.data.ACTION_STOP"
        const val ACTION_TOGGLE_FAVORITE = "com.example.data.ACTION_TOGGLE_FAVORITE"
        const val ACTION_CHANGE_SPEED = "com.example.data.ACTION_CHANGE_SPEED"
        const val ACTION_UPDATE_NOTIFICATION = "com.example.data.ACTION_UPDATE_NOTIFICATION"
        const val ACTION_TOGGLE_SAVE = "com.example.data.ACTION_TOGGLE_SAVE"
        const val ACTION_TOGGLE_SLEEP = "com.example.data.ACTION_TOGGLE_SLEEP"
        const val ACTION_SKIP_PREVIOUS = "com.example.data.ACTION_SKIP_PREVIOUS"
        const val ACTION_SKIP_NEXT = "com.example.data.ACTION_SKIP_NEXT"

        internal const val CUSTOM_CMD_REWIND_10 = "com.example.auto.REWIND_10"
        internal const val CUSTOM_CMD_FORWARD_30 = "com.example.auto.FORWARD_30"
        internal const val CUSTOM_CMD_TOGGLE_FAVORITE = "com.example.auto.TOGGLE_FAVORITE"
        internal const val CUSTOM_CMD_CYCLE_SPEED = "com.example.auto.CYCLE_SPEED"

        @Volatile
        private var isServiceRunning = false
        private var activeInstance: WeakReference<PodcastPlaybackService>? = null

        fun updateNotification(context: Context, allowStartService: Boolean = PlaybackManager.activeEpisodeState.value != null) {
            try {
                val instance = activeInstance?.get()
                if (isServiceRunning && instance != null) {
                    instance.refreshNotificationDirectly()
                    return
                }
                if (!allowStartService || PlaybackManager.activeEpisodeState.value == null) return

                val intent = Intent(context, PodcastPlaybackService::class.java).apply {
                    action = ACTION_UPDATE_NOTIFICATION
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.w("PodcastPlaybackService", "Unable to start/update notification service", e)
            }
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        activeInstance = WeakReference(this)
        PlaybackWidgetHydrator.hydrateSyncIfNeeded(applicationContext)
        PodcastNotificationHelper.createNotificationChannel(this, CHANNEL_ID)
        PodcastNotificationHelper.cleanupLegacyMedia3Notification(this)
        setMediaNotificationProvider(
            PodcastNotificationHelper.PodcastMediaNotificationProvider(
                context = this,
                notificationId = NOTIFICATION_ID,
                channelId = CHANNEL_ID,
                onCustomAction = ::handleCustomSessionAction
            )
        )
        initializeMediaLibrarySession()
        startForegroundWithNotification()
    }

    internal fun buildPlayerCustomButtons(): List<CommandButton> {
        val isLiked = PlaybackManager.activeEpisodeState.value?.isLiked == true
        val speedLabel = PodcastNotificationHelper.formatSpeedLabel(PlaybackManager.playbackSpeed.value)
        val favIcon = if (isLiked) R.drawable.ic_player_heart_filled else R.drawable.ic_player_heart_outline
        val favLabel = if (isLiked) "Desfavoritar" else "Favoritar"

        return listOf(
            CommandButton.Builder()
                .setDisplayName("-10s")
                .setIconResId(R.drawable.ic_player_skip_back_10)
                .setSessionCommand(SessionCommand(CUSTOM_CMD_REWIND_10, Bundle.EMPTY))
                .build(),
            CommandButton.Builder()
                .setDisplayName("+30s")
                .setIconResId(R.drawable.ic_player_skip_forward_30)
                .setSessionCommand(SessionCommand(CUSTOM_CMD_FORWARD_30, Bundle.EMPTY))
                .build(),
            CommandButton.Builder()
                .setDisplayName(favLabel)
                .setIconResId(favIcon)
                .setSessionCommand(SessionCommand(CUSTOM_CMD_TOGGLE_FAVORITE, Bundle.EMPTY))
                .build(),
            CommandButton.Builder()
                .setDisplayName(speedLabel)
                .setIconResId(R.drawable.ic_player_speed)
                .setSessionCommand(SessionCommand(CUSTOM_CMD_CYCLE_SPEED, Bundle.EMPTY))
                .build()
        )
    }

    private fun handleCustomSessionAction(customAction: String): Boolean {
        return when (customAction) {
            CUSTOM_CMD_REWIND_10 -> {
                PlaybackManager.skipBackward(applicationContext); true
            }
            CUSTOM_CMD_FORWARD_30 -> {
                PlaybackManager.skipForward(applicationContext); true
            }
            CUSTOM_CMD_TOGGLE_FAVORITE -> {
                PlaybackManager.toggleFavorite(applicationContext); true
            }
            CUSTOM_CMD_CYCLE_SPEED -> {
                PlaybackManager.cyclePlaybackSpeed(); true
            }
            else -> false
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun initializeMediaLibrarySession() {
        if (mediaLibrarySession != null) return

        try {
            val player = PlaybackManager.getOrCreateExoPlayer(applicationContext)
            val openAppIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                this, 0, openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val callback = PodcastMediaLibraryCallback(
                appContext = applicationContext,
                serviceScope = serviceScope,
                customButtonsProvider = ::buildPlayerCustomButtons,
                onCustomAction = ::handleCustomSessionAction
            )
            val initialButtons = buildPlayerCustomButtons()
            lastCustomLayoutSignature = initialButtons.joinToString("|") { "${it.displayName}:${it.iconResId}" }
            mediaLibrarySession = MediaLibrarySession.Builder(this, player, callback)
                .setSessionActivity(pendingIntent)
                .setId("LydraCastMediaSession")
                .setCustomLayout(initialButtons)
                .build()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        initializeMediaLibrarySession()
        return mediaLibrarySession
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        if (PlaybackManager.activeEpisodeState.value == null) return
        PodcastNotificationHelper.cleanupLegacyMedia3Notification(this)
        if (startInForegroundRequired || PlaybackManager.isPlaying.value || PlaybackManager.isLoadingAudio.value) {
            super.onUpdateNotification(session, startInForegroundRequired)
        } else {
            val librarySession = session as? MediaLibrarySession ?: mediaLibrarySession
            val notification = PodcastNotificationHelper.buildNotification(this, CHANNEL_ID, librarySession)
            getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        PlaybackWidgetHydrator.hydrateSyncIfNeeded(applicationContext)
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> PlaybackManager.togglePlayPause(applicationContext)
            ACTION_FORWARD -> PlaybackManager.skipForward(applicationContext)
            ACTION_BACKWARD -> PlaybackManager.skipBackward(applicationContext)
            ACTION_TOGGLE_FAVORITE -> PlaybackManager.toggleFavorite(applicationContext)
            ACTION_CHANGE_SPEED -> PlaybackManager.cyclePlaybackSpeed()
            ACTION_TOGGLE_SAVE -> PlaybackManager.toggleSaveCurrentEpisode(applicationContext)
            ACTION_TOGGLE_SLEEP -> PlaybackManager.cycleSleepTimer(applicationContext)
            ACTION_SKIP_PREVIOUS -> PlaybackManager.skipBackward(applicationContext)
            ACTION_SKIP_NEXT -> PlaybackManager.skipForward(applicationContext)
            ACTION_STOP -> {
                PlaybackManager.pausePlayback(applicationContext)
                stopForegroundService()
                return START_NOT_STICKY
            }
            ACTION_UPDATE_NOTIFICATION -> startForegroundWithNotification()
            else -> startForegroundWithNotification()
        }
        return START_STICKY
    }

    private fun syncCustomLayoutIfChanged() {
        val buttons = buildPlayerCustomButtons()
        val signature = buttons.joinToString("|") { "${it.displayName}:${it.iconResId}" }
        if (signature != lastCustomLayoutSignature) {
            lastCustomLayoutSignature = signature
            mediaLibrarySession?.setCustomLayout(buttons)
        }
    }

    private fun refreshNotificationDirectly() {
        try {
            if (PlaybackManager.activeEpisodeState.value == null) {
                stopForegroundService()
                return
            }
            syncCustomLayoutIfChanged()
            val session = mediaLibrarySession
            if (session != null) {
                onUpdateNotification(session, startInForegroundRequired = false)
            } else {
                PodcastNotificationHelper.cleanupLegacyMedia3Notification(this)
                val notification = PodcastNotificationHelper.buildNotification(this, CHANNEL_ID, null)
                getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w("PodcastPlaybackService", "Failed to refresh notification", e)
        }
    }

    private fun startForegroundWithNotification() {
        runCatching { syncCustomLayoutIfChanged() }
        PodcastNotificationHelper.cleanupLegacyMedia3Notification(this)
        val notification = PodcastNotificationHelper.buildNotification(this, CHANNEL_ID, mediaLibrarySession)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            if (PlaybackManager.activeEpisodeState.value == null && !PlaybackManager.isLoadingAudio.value) {
                stopForegroundService()
            }
        } catch (e: Throwable) {
            Log.w("PodcastPlaybackService", "startForeground failed safely", e)
        }
    }

    private fun stopForegroundService() {
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
            getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        stopSelf()
    }

    override fun onDestroy() {
        isServiceRunning = false
        activeInstance = null
        serviceScope.cancel()
        mediaLibrarySession?.run {
            release()
            mediaLibrarySession = null
        }
        if (!PlaybackManager.isPlaying.value &&
            !PlaybackManager.isLoadingAudio.value &&
            PlaybackManager.activeEpisodeState.value == null
        ) {
            PlaybackManager.releasePlayer()
        }
        super.onDestroy()
    }
}
