package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.PlaybackManager

class PodcastMiniWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_WIDGET_PLAY_PAUSE = "com.example.widget.mini.ACTION_WIDGET_PLAY_PAUSE"
        const val UPDATE_PLAYBACK_STATE = "com.example.widget.UPDATE_PLAYBACK_STATE"
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_PLAY_PAUSE -> {
                PlaybackManager.togglePlayPause(context)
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

        val activeEp = PlaybackManager.activeEpisode.value
        val isPlaying = PlaybackManager.isPlaying.value

        // Setup texts
        if (activeEp != null) {
            views.setTextViewText(R.id.widget_title, activeEp.title)
        } else {
            views.setTextViewText(R.id.widget_title, "Sem áudio")
        }

        // Setup Play/Pause icon
        val playIcon = if (isPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        views.setImageViewResource(R.id.widget_btn_play_pause, playIcon)

        // Setup PendingIntents for controls
        val playPauseIntent = Intent(context, PodcastMiniWidgetProvider::class.java).apply {
            action = ACTION_WIDGET_PLAY_PAUSE
        }
        val pendingPlayPause = PendingIntent.getBroadcast(
            context, 30, playPauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_btn_play_pause, pendingPlayPause)

        // Setup PendingIntent to open app on container click
        val openAppIntent = Intent(context, MainActivity::class.java)
        val pendingOpenApp = PendingIntent.getActivity(
            context, 33, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_container, pendingOpenApp)

        // Update widget
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }
}
