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

class PodcastLargeWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_WIDGET_PLAY_PAUSE = "com.example.widget.large.ACTION_WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_FORWARD = "com.example.widget.large.ACTION_WIDGET_FORWARD"
        const val ACTION_WIDGET_REWIND = "com.example.widget.large.ACTION_WIDGET_REWIND"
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
            ACTION_WIDGET_FORWARD -> {
                PlaybackManager.skipForward(context)
                triggerWidgetUpdate(context)
            }
            ACTION_WIDGET_REWIND -> {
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
        val thisAppWidget = ComponentName(context.packageName, PodcastLargeWidgetProvider::class.java.name)
        val appWidgetIds = appWidgetManager.getAppWidgetIds(thisAppWidget)
        onUpdate(context, appWidgetManager, appWidgetIds)
    }

    private fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
        val views = RemoteViews(context.packageName, R.layout.podcast_large_widget_layout)

        val activeEp = PlaybackManager.activeEpisode.value
        val isPlaying = PlaybackManager.isPlaying.value

        // Setup texts
        if (activeEp != null) {
            views.setTextViewText(R.id.widget_title, activeEp.title)
            views.setTextViewText(R.id.widget_subtitle, activeEp.creatorName)
            views.setTextViewText(R.id.widget_status_text, if (isPlaying) "REPRODUZINDO" else "PAUSADO")
        } else {
            views.setTextViewText(R.id.widget_title, "Nenhum podcast ativo")
            views.setTextViewText(R.id.widget_subtitle, "Abra o CastFlow e comece a ouvir!")
            views.setTextViewText(R.id.widget_status_text, "MODO OFFLINE PRONTO")
        }

        // Setup Play/Pause icon
        val playIcon = if (isPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        views.setImageViewResource(R.id.widget_btn_play_pause, playIcon)

        // Setup PendingIntents for controls
        val playPauseIntent = Intent(context, PodcastLargeWidgetProvider::class.java).apply {
            action = ACTION_WIDGET_PLAY_PAUSE
        }
        val pendingPlayPause = PendingIntent.getBroadcast(
            context, 20, playPauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_btn_play_pause, pendingPlayPause)

        val forwardIntent = Intent(context, PodcastLargeWidgetProvider::class.java).apply {
            action = ACTION_WIDGET_FORWARD
        }
        val pendingForward = PendingIntent.getBroadcast(
            context, 21, forwardIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_btn_forward, pendingForward)

        val rewindIntent = Intent(context, PodcastLargeWidgetProvider::class.java).apply {
            action = ACTION_WIDGET_REWIND
        }
        val pendingRewind = PendingIntent.getBroadcast(
            context, 22, rewindIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_btn_rewind, pendingRewind)

        // Setup PendingIntent to open app on container click
        val openAppIntent = Intent(context, MainActivity::class.java)
        val pendingOpenApp = PendingIntent.getActivity(
            context, 23, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_container, pendingOpenApp)

        // Update widget
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }
}
