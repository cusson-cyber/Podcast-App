package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.R
import com.example.core.player.PlaybackManager
import com.example.core.player.PlaybackWidgetHydrator

class PodcastWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_WIDGET_PLAY_PAUSE = "com.example.widget.ACTION_WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_FORWARD = "com.example.widget.ACTION_WIDGET_FORWARD"
        const val ACTION_WIDGET_REWIND = "com.example.widget.ACTION_WIDGET_REWIND"
        const val ACTION_WIDGET_FAVORITE = "com.example.widget.ACTION_WIDGET_FAVORITE"
        const val ACTION_WIDGET_SAVE = "com.example.widget.ACTION_WIDGET_SAVE"
        const val ACTION_WIDGET_SPEED = "com.example.widget.ACTION_WIDGET_SPEED"
        const val UPDATE_PLAYBACK_STATE = "com.example.widget.UPDATE_PLAYBACK_STATE"
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        PlaybackWidgetHydrator.hydrateSyncIfNeeded(context)
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            AppWidgetManager.ACTION_APPWIDGET_UPDATE -> {
                if (PlaybackManager.activeEpisodeState.value == null) {
                    PodcastWidgetHelper.hydrateAsyncAndRefresh(this, context)
                }
            }
            ACTION_WIDGET_PLAY_PAUSE -> {
                val wasIdle = PlaybackManager.activeEpisodeState.value == null
                PodcastWidgetHelper.handlePlayPauseOrOpen(context)
                triggerWidgetUpdate(context)
                if (wasIdle) PodcastWidgetHelper.hydrateAsyncAndRefresh(this, context)
            }
            ACTION_WIDGET_FORWARD -> {
                PlaybackWidgetHydrator.hydrateSyncIfNeeded(context)
                PlaybackManager.skipForward(context)
                triggerWidgetUpdate(context)
            }
            ACTION_WIDGET_REWIND -> {
                PlaybackWidgetHydrator.hydrateSyncIfNeeded(context)
                PlaybackManager.skipBackward(context)
                triggerWidgetUpdate(context)
            }
            ACTION_WIDGET_FAVORITE -> {
                PlaybackWidgetHydrator.hydrateSyncIfNeeded(context)
                PlaybackManager.toggleFavorite(context)
                triggerWidgetUpdate(context)
            }
            ACTION_WIDGET_SAVE -> {
                PlaybackWidgetHydrator.hydrateSyncIfNeeded(context)
                PlaybackManager.toggleSaveCurrentEpisode(context)
                triggerWidgetUpdate(context)
            }
            ACTION_WIDGET_SPEED -> {
                PlaybackWidgetHydrator.hydrateSyncIfNeeded(context)
                PlaybackManager.cyclePlaybackSpeed()
                triggerWidgetUpdate(context)
            }
            UPDATE_PLAYBACK_STATE -> {
                triggerWidgetUpdate(context)
            }
        }
    }

    private fun triggerWidgetUpdate(context: Context) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val thisAppWidget = ComponentName(context.packageName, PodcastWidgetProvider::class.java.name)
        val appWidgetIds = appWidgetManager.getAppWidgetIds(thisAppWidget)
        onUpdate(context, appWidgetManager, appWidgetIds)
    }

    private fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
        val views = RemoteViews(context.packageName, R.layout.podcast_widget_layout)

        val activeEp = PlaybackManager.activeEpisodeState.value
        val isPlaying = PlaybackManager.isPlaying.value
        val isCompleted = PlaybackManager.isEpisodeCompleted.value && !isPlaying
        val progress = PlaybackManager.playbackProgress.value
        val podcastTitle = PlaybackManager.activePodcastTitle.value
        val speed = PlaybackManager.playbackSpeed.value

        if (activeEp != null) {
            val showName = podcastTitle?.takeIf { it.isNotBlank() } ?: activeEp.creatorName
            val totalMs = PlaybackManager.totalDurationMs.value.takeIf { it > 0L } ?: activeEp.fullDurationMs
            val rem = PodcastWidgetHelper.formatRemainingTime(totalMs, PlaybackManager.currentPositionMs.value)
            val meta = if (activeEp.creatorName.isNotBlank() && !showName.equals(activeEp.creatorName, ignoreCase = true)) {
                "$showName • ${activeEp.creatorName}"
            } else {
                showName
            }
            views.setTextViewText(R.id.widget_title, activeEp.title)
            views.setTextViewText(R.id.widget_channel, meta)
            views.setTextViewText(R.id.widget_remaining, rem)
        } else {
            views.setTextViewText(R.id.widget_title, "Nenhum episódio ativo")
            views.setTextViewText(R.id.widget_channel, "LydraCast • Abra e comece a ouvir")
            views.setTextViewText(R.id.widget_remaining, "00:00")
        }

        val isSpeedBoosted = speed != 1.0f
        views.setTextViewText(R.id.widget_chip_speed, PodcastWidgetHelper.formatSpeedLabel(speed))
        views.setTextColor(
            R.id.widget_chip_speed,
            if (isSpeedBoosted) 0xFFFF2A2A.toInt() else 0xFFE5E7EB.toInt()
        )
        views.setImageViewResource(
            R.id.widget_chip_speed_bg,
            if (isSpeedBoosted) R.drawable.widget_chip_active_bg else R.drawable.widget_chip_bg
        )

        PodcastWidgetHelper.bindArtwork(
            context = context,
            views = views,
            imageViewId = R.id.widget_artwork,
            rawBitmap = PlaybackManager.activeEpisodeBitmap,
            cornerRadiusDp = 8f,
            sizeDp = 50
        )

        views.setProgressBar(R.id.widget_progress, 1000, (progress.coerceIn(0f, 1f) * 1000).toInt(), false)

        val isFav = activeEp?.isLiked == true
        views.setImageViewResource(
            R.id.widget_btn_favorite,
            if (isFav) R.drawable.ic_player_heart_filled else R.drawable.ic_player_heart_outline
        )

        val isSaved = activeEp?.isSavedForOffline == true || activeEp?.isDownloaded == true
        views.setImageViewResource(
            R.id.widget_btn_save,
            if (isSaved) R.drawable.ic_player_download_done else R.drawable.ic_player_download_outline
        )

        views.setImageViewResource(
            R.id.widget_btn_play_pause,
            PodcastWidgetHelper.resolvePlayPauseReplayIcon(isPlaying, isCompleted)
        )
        views.setImageViewResource(R.id.widget_btn_rewind, R.drawable.ic_player_skip_back_10)
        views.setImageViewResource(R.id.widget_btn_forward, R.drawable.ic_player_skip_forward_30)

        views.setOnClickPendingIntent(
            R.id.widget_btn_play_pause,
            PodcastWidgetHelper.broadcastPendingIntent(context, PodcastWidgetProvider::class.java, ACTION_WIDGET_PLAY_PAUSE, 10)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_forward,
            PodcastWidgetHelper.broadcastPendingIntent(context, PodcastWidgetProvider::class.java, ACTION_WIDGET_FORWARD, 11)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_rewind,
            PodcastWidgetHelper.broadcastPendingIntent(context, PodcastWidgetProvider::class.java, ACTION_WIDGET_REWIND, 12)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_favorite,
            PodcastWidgetHelper.broadcastPendingIntent(context, PodcastWidgetProvider::class.java, ACTION_WIDGET_FAVORITE, 14)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_save,
            PodcastWidgetHelper.broadcastPendingIntent(context, PodcastWidgetProvider::class.java, ACTION_WIDGET_SAVE, 15)
        )
        views.setOnClickPendingIntent(
            R.id.widget_chip_speed_box,
            PodcastWidgetHelper.broadcastPendingIntent(context, PodcastWidgetProvider::class.java, ACTION_WIDGET_SPEED, 16)
        )
        views.setOnClickPendingIntent(
            R.id.widget_container,
            PodcastWidgetHelper.openAppPendingIntent(context, 13)
        )

        try {
            appWidgetManager.updateAppWidget(appWidgetId, views)
        } catch (e: Exception) {
            android.util.Log.w("PodcastWidgetProvider", "Failed updating widget $appWidgetId", e)
        }
    }
}
