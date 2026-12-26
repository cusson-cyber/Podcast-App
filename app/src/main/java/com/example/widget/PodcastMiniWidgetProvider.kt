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

class PodcastMiniWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_WIDGET_PLAY_PAUSE = "com.example.widget.mini.ACTION_WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_FORWARD = "com.example.widget.mini.ACTION_WIDGET_FORWARD"
        const val ACTION_WIDGET_REWIND = "com.example.widget.mini.ACTION_WIDGET_REWIND"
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
                    PocketCastsWidgetHelper.hydrateAsyncAndRefresh(this, context)
                }
            }
            ACTION_WIDGET_PLAY_PAUSE -> {
                val wasIdle = PlaybackManager.activeEpisodeState.value == null
                PocketCastsWidgetHelper.handlePlayPauseOrOpen(context)
                triggerWidgetUpdate(context)
                if (wasIdle) PocketCastsWidgetHelper.hydrateAsyncAndRefresh(this, context)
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
            UPDATE_PLAYBACK_STATE -> {
                triggerWidgetUpdate(context)
            }
        }
    }

    private fun triggerWidgetUpdate(context: Context) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val thisAppWidget = ComponentName(context.packageName, PodcastMiniWidgetProvider::class.java.name)
        val appWidgetIds = appWidgetManager.getAppWidgetIds(thisAppWidget)
        onUpdate(context, appWidgetManager, appWidgetIds)
    }

    private fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
        val views = RemoteViews(context.packageName, R.layout.podcast_mini_widget_layout)

        val activeEp = PlaybackManager.activeEpisodeState.value
        val isPlaying = PlaybackManager.isPlaying.value
        val isCompleted = PlaybackManager.isEpisodeCompleted.value && !isPlaying
        val progress = PlaybackManager.playbackProgress.value
        val podcastTitle = PlaybackManager.activePodcastTitle.value

        if (activeEp != null) {
            views.setTextViewText(R.id.widget_title, activeEp.title)
            val showName = podcastTitle?.takeIf { it.isNotBlank() } ?: activeEp.creatorName
            val totalMs = PlaybackManager.totalDurationMs.value.takeIf { it > 0L } ?: activeEp.fullDurationMs
            val rem = PocketCastsWidgetHelper.formatRemainingTime(totalMs, PlaybackManager.currentPositionMs.value)
            val subtitle = if (totalMs > 0L) "$showName • $rem" else showName
            views.setTextViewText(R.id.widget_subtitle, subtitle)
        } else {
            views.setTextViewText(R.id.widget_title, "LydraCast")
            views.setTextViewText(R.id.widget_subtitle, "Toque para escolher um episódio")
        }

        views.setProgressBar(R.id.widget_progress, 1000, (progress.coerceIn(0f, 1f) * 1000).toInt(), false)

        PocketCastsWidgetHelper.bindArtwork(
            context = context,
            views = views,
            imageViewId = R.id.widget_artwork,
            rawBitmap = PlaybackManager.activeEpisodeBitmap,
            cornerRadiusDp = 6f,
            sizeDp = 44
        )

        views.setImageViewResource(
            R.id.widget_btn_play_pause,
            PocketCastsWidgetHelper.resolvePlayPauseReplayIcon(isPlaying, isCompleted)
        )
        views.setImageViewResource(R.id.widget_btn_rewind, R.drawable.ic_pc_skip_back_10)
        views.setImageViewResource(R.id.widget_btn_forward, R.drawable.ic_pc_skip_forward_30)

        views.setOnClickPendingIntent(
            R.id.widget_btn_play_pause,
            PocketCastsWidgetHelper.broadcastPendingIntent(context, PodcastMiniWidgetProvider::class.java, ACTION_WIDGET_PLAY_PAUSE, 30)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_forward,
            PocketCastsWidgetHelper.broadcastPendingIntent(context, PodcastMiniWidgetProvider::class.java, ACTION_WIDGET_FORWARD, 31)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_rewind,
            PocketCastsWidgetHelper.broadcastPendingIntent(context, PodcastMiniWidgetProvider::class.java, ACTION_WIDGET_REWIND, 32)
        )
        views.setOnClickPendingIntent(
            R.id.widget_container,
            PocketCastsWidgetHelper.openAppPendingIntent(context, 33)
        )

        try {
            appWidgetManager.updateAppWidget(appWidgetId, views)
        } catch (e: Exception) {
            android.util.Log.w("PodcastMiniWidget", "Failed updating widget $appWidgetId", e)
        }
    }
}
