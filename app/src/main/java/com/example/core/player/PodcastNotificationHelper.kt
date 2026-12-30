package com.example.core.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.graphics.ColorUtils
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaStyleNotificationHelper
import com.example.MainActivity
import com.example.R
import com.google.common.collect.ImmutableList

internal object PodcastNotificationHelper {

    private const val LYDRA_RED_ACCENT = 0xFFFF2A2A.toInt()
    private const val DARK_OBSIDIAN_BASE = 0xFF1D1E23.toInt()
    private const val LEGACY_MEDIA3_CHANNEL_ID = "default_channel_id"
    private val LEGACY_PLAYBACK_CHANNEL_IDS = setOf(
        LEGACY_MEDIA3_CHANNEL_ID,
        "podcast_playback_channel",
        "podcast_playback_channel_v1",
        "podcast_playback_channel_v2",
        "podcast_playback_channel_v3"
    )

    @OptIn(UnstableApi::class)
    class PodcastMediaNotificationProvider(
        private val context: Context,
        private val notificationId: Int,
        private val channelId: String,
        private val onCustomAction: (String) -> Boolean
    ) : MediaNotification.Provider {

        override fun createNotification(
            mediaSession: MediaSession,
            customLayout: ImmutableList<CommandButton>,
            actionFactory: MediaNotification.ActionFactory,
            onNotificationChangedCallback: MediaNotification.Provider.Callback
        ): MediaNotification {
            val librarySession = mediaSession as? MediaLibrarySession
            val notification = buildNotification(context, channelId, librarySession)
            return MediaNotification(notificationId, notification)
        }

        override fun handleCustomCommand(
            session: MediaSession,
            action: String,
            extras: Bundle
        ): Boolean = onCustomAction(action)
    }

    fun cleanupLegacyMedia3Notification(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                manager.activeNotifications
                    .filter { sbn ->
                        val isLegacyChannel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            sbn.notification.channelId in LEGACY_PLAYBACK_CHANNEL_IDS
                        } else {
                            false
                        }
                        val isStaleTransport =
                            sbn.id != PodcastPlaybackService.NOTIFICATION_ID &&
                                sbn.notification.category == Notification.CATEGORY_TRANSPORT
                        isLegacyChannel || isStaleTransport
                    }
                    .forEach { sbn -> manager.cancel(sbn.tag, sbn.id) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                LEGACY_PLAYBACK_CHANNEL_IDS.forEach { legacyId ->
                    runCatching { manager.deleteNotificationChannel(legacyId) }
                }
            }
        }
    }

    fun createNotificationChannel(context: Context, channelId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val channelName = context.getString(R.string.playback_notification_channel_name)
                val serviceChannel = NotificationChannel(
                    channelId,
                    channelName,
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Controlo de reprodução na tela de bloqueio e notificações"
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                val manager = context.getSystemService(NotificationManager::class.java)
                manager?.createNotificationChannel(serviceChannel)
            }
        }
    }

    fun buildNotification(
        context: Context,
        channelId: String,
        mediaLibrarySession: MediaLibrarySession?
    ): Notification = buildBootstrapNotification(context, channelId, mediaLibrarySession)

    @OptIn(UnstableApi::class)
    fun buildBootstrapNotification(
        context: Context,
        channelId: String,
        mediaLibrarySession: MediaLibrarySession?
    ): Notification {
        createNotificationChannel(context, channelId)
        val episode = PlaybackManager.activeEpisodeState.value
        val isPlaying = PlaybackManager.isPlaying.value
        val isCompleted = PlaybackManager.isEpisodeCompleted.value && !isPlaying
        val podcastName = PlaybackManager.activePodcastTitle.value
        val speed = PlaybackManager.playbackSpeed.value
        val posMs = PlaybackManager.currentPositionMs.value
        val totalMs = PlaybackManager.totalDurationMs.value.takeIf { it > 0L } ?: (episode?.fullDurationMs ?: 0L)
        val isFavorite = episode?.isLiked == true

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val backwardIntent = serviceActionPendingIntent(context, 2, PodcastPlaybackService.ACTION_BACKWARD)
        val playPauseIntent = serviceActionPendingIntent(context, 1, PodcastPlaybackService.ACTION_PLAY_PAUSE)
        val forwardIntent = serviceActionPendingIntent(context, 3, PodcastPlaybackService.ACTION_FORWARD)
        val favoriteIntent = serviceActionPendingIntent(context, 4, PodcastPlaybackService.ACTION_TOGGLE_FAVORITE)
        val stopIntent = serviceActionPendingIntent(context, 5, PodcastPlaybackService.ACTION_STOP)

        val title = episode?.title?.takeIf { it.isNotBlank() } ?: "LydraCast"
        val showTitle = podcastName?.takeIf { it.isNotBlank() }
            ?: episode?.creatorName?.takeIf { it.isNotBlank() }
            ?: "Podcast em segundo plano"
        val statusSubText = buildStatusSubText(
            speed = speed,
            posMs = posMs,
            totalMs = totalMs,
            isCompleted = isCompleted,
            fallbackTopic = episode?.topic
        )

        val playIcon = when {
            isPlaying -> R.drawable.ic_player_pause
            isCompleted -> R.drawable.ic_replay_player
            else -> R.drawable.ic_player_play
        }
        val playTitle = when {
            isPlaying -> "Pausar"
            isCompleted -> "Repetir"
            else -> "Reproduzir"
        }
        val favIcon = if (isFavorite) R.drawable.ic_player_heart_filled else R.drawable.ic_player_heart_outline
        val favTitle = if (isFavorite) "Remover favorito" else "Favoritar"

        val bitmap = PlaybackManager.activeEpisodeBitmap?.takeIf { !it.isRecycled }
        val accentColor = resolveNotificationAccentColor(PlaybackManager.activeEpisodeColor.value)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notif_lydracast)
            .setLargeIcon(bitmap)
            .setColor(accentColor)
            .setColorized(true)
            .setContentTitle(title)
            .setContentText(showTitle)
            .setSubText(statusSubText)
            .setContentIntent(contentPendingIntent)
            .setDeleteIntent(stopIntent)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .addAction(R.drawable.ic_player_skip_back_10, "-10s", backwardIntent)
            .addAction(playIcon, playTitle, playPauseIntent)
            .addAction(R.drawable.ic_player_skip_forward_30, "+30s", forwardIntent)
            .addAction(favIcon, favTitle, favoriteIntent)
            .addAction(R.drawable.ic_player_close, "Fechar", stopIntent)

        if (mediaLibrarySession != null) {
            val mediaStyle = MediaStyleNotificationHelper.MediaStyle(mediaLibrarySession)
                .setShowActionsInCompactView(0, 1, 2)
            builder.setStyle(mediaStyle)
        }

        return builder.build()
    }

    internal fun buildStatusSubText(
        speed: Float,
        posMs: Long,
        totalMs: Long,
        isCompleted: Boolean,
        fallbackTopic: String?
    ): String? {
        val speedLabel = formatSpeedLabel(speed)
        if (isCompleted) return "$speedLabel • Concluído"
        if (totalMs > 0L) {
            val rem = formatRemainingDuration(totalMs - posMs)
            return "$speedLabel • $rem"
        }
        val topic = fallbackTopic?.takeIf { it.isNotBlank() }
        return if (topic != null) "$speedLabel • $topic" else speedLabel
    }

    internal fun formatRemainingDuration(remainingMs: Long): String {
        val safeSec = (remainingMs.coerceAtLeast(0L) / 1000L)
        val hours = safeSec / 3600L
        val mins = (safeSec % 3600L) / 60L
        val secs = safeSec % 60L
        return if (hours > 0L) {
            "−%d:%02d:%02d".format(hours, mins, secs)
        } else {
            "−%02d:%02d".format(mins, secs)
        }
    }

    internal fun formatSpeedLabel(speed: Float): String {
        val rounded = (speed * 100f).toInt()
        return when {
            rounded % 100 == 0 -> "${rounded / 100}.0×"
            rounded % 10 == 0 -> "${rounded / 100}.${(rounded % 100) / 10}×"
            else -> "${speed}×"
        }
    }

    internal fun resolveNotificationAccentColor(dominantColor: Int): Int {
        if (dominantColor == Color.BLACK || dominantColor == Color.TRANSPARENT) {
            return LYDRA_RED_ACCENT
        }
        return ColorUtils.blendARGB(DARK_OBSIDIAN_BASE, dominantColor, 0.55f)
    }

    private fun serviceActionPendingIntent(
        context: Context,
        requestCode: Int,
        actionName: String
    ): PendingIntent {
        val intent = Intent(context, PodcastPlaybackService::class.java).apply { action = actionName }
        return PendingIntent.getService(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
