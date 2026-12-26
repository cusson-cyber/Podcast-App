package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.core.player.PlaybackManager
import com.example.core.player.PlaybackWidgetHydrator
import com.example.data.database.PodcastEpisode

class PodcastLargeWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_WIDGET_PLAY_PAUSE = "com.example.widget.large.ACTION_WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_FORWARD = "com.example.widget.large.ACTION_WIDGET_FORWARD"
        const val ACTION_WIDGET_REWIND = "com.example.widget.large.ACTION_WIDGET_REWIND"
        const val ACTION_WIDGET_FAVORITE = "com.example.widget.large.ACTION_WIDGET_FAVORITE"
        const val ACTION_WIDGET_SAVE = "com.example.widget.large.ACTION_WIDGET_SAVE"
        const val ACTION_WIDGET_SPEED = "com.example.widget.large.ACTION_WIDGET_SPEED"
        const val ACTION_WIDGET_SLEEP = "com.example.widget.large.ACTION_WIDGET_SLEEP"
        const val ACTION_WIDGET_PLAY_QUEUE = "com.example.widget.large.ACTION_WIDGET_PLAY_QUEUE"
        const val EXTRA_QUEUE_INDEX = "extra_queue_index"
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
                if (PlaybackManager.activeEpisodeState.value == null || PlaybackManager.queue.value.isEmpty()) {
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
            ACTION_WIDGET_SLEEP -> {
                PlaybackWidgetHydrator.hydrateSyncIfNeeded(context)
                PlaybackManager.cycleSleepTimer(context)
                triggerWidgetUpdate(context)
            }
            ACTION_WIDGET_PLAY_QUEUE -> {
                val idx = intent.getIntExtra(EXTRA_QUEUE_INDEX, -1)
                if (idx >= 0) {
                    PocketCastsWidgetHelper.playFromQueueIndex(context, idx)
                    triggerWidgetUpdate(context)
                }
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

        val activeEp = PlaybackManager.activeEpisodeState.value
        val isPlaying = PlaybackManager.isPlaying.value
        val isCompleted = PlaybackManager.isEpisodeCompleted.value && !isPlaying
        val progress = PlaybackManager.playbackProgress.value
        val podcastTitle = PlaybackManager.activePodcastTitle.value

        if (activeEp != null) {
            val showName = podcastTitle?.takeIf { it.isNotBlank() } ?: activeEp.creatorName
            val totalMs = PlaybackManager.totalDurationMs.value.takeIf { it > 0L } ?: activeEp.fullDurationMs
            val meta = if (activeEp.creatorName.isNotBlank() && !showName.equals(activeEp.creatorName, ignoreCase = true)) {
                "$showName • ${activeEp.creatorName}"
            } else {
                showName
            }
            views.setTextViewText(R.id.widget_title, activeEp.title)
            views.setTextViewText(R.id.widget_channel, meta)
            views.setTextViewText(
                R.id.widget_remaining,
                PocketCastsWidgetHelper.formatRemainingTime(totalMs, PlaybackManager.currentPositionMs.value)
            )
        } else {
            views.setTextViewText(R.id.widget_title, "Nenhum episódio ativo")
            views.setTextViewText(R.id.widget_channel, "LydraCast • Abra e comece a ouvir")
            views.setTextViewText(R.id.widget_remaining, "00:00")
        }

        PocketCastsWidgetHelper.bindArtwork(
            context = context,
            views = views,
            imageViewId = R.id.widget_artwork,
            rawBitmap = PlaybackManager.activeEpisodeBitmap,
            cornerRadiusDp = 8f,
            sizeDp = 64
        )

        views.setProgressBar(R.id.widget_progress, 1000, (progress.coerceIn(0f, 1f) * 1000).toInt(), false)

        val isFav = activeEp?.isLiked == true
        views.setImageViewResource(
            R.id.widget_btn_favorite,
            if (isFav) R.drawable.ic_pc_heart_filled else R.drawable.ic_pc_heart_outline
        )

        val isSaved = activeEp?.isSavedForOffline == true || activeEp?.isDownloaded == true
        views.setImageViewResource(
            R.id.widget_btn_save,
            if (isSaved) R.drawable.ic_pc_download_done else R.drawable.ic_pc_download_outline
        )

        val speed = PlaybackManager.playbackSpeed.value
        val isSpeedBoosted = speed != 1.0f
        views.setTextViewText(R.id.widget_chip_speed, PocketCastsWidgetHelper.formatSpeedLabel(speed))
        views.setTextColor(
            R.id.widget_chip_speed,
            if (isSpeedBoosted) 0xFFF43E37.toInt() else 0xFFFFFFFF.toInt()
        )
        views.setImageViewResource(
            R.id.widget_chip_speed_bg,
            if (isSpeedBoosted) R.drawable.widget_chip_active_bg else R.drawable.widget_chip_bg
        )

        val sleepTime = PlaybackManager.sleepTimerTimeLeft.value
        views.setTextViewText(
            R.id.widget_chip_sleep,
            if (sleepTime != null) "−${(sleepTime / 60).coerceAtLeast(1)}m" else "Sleep off"
        )
        views.setTextColor(
            R.id.widget_chip_sleep,
            if (sleepTime != null) 0xFFF43E37.toInt() else 0xFFFFFFFF.toInt()
        )
        views.setImageViewResource(
            R.id.widget_chip_sleep_bg,
            if (sleepTime != null) R.drawable.widget_chip_active_bg else R.drawable.widget_chip_bg
        )

        views.setImageViewResource(
            R.id.widget_btn_play_pause,
            PocketCastsWidgetHelper.resolvePlayPauseReplayIcon(isPlaying, isCompleted)
        )
        views.setImageViewResource(R.id.widget_btn_rewind, R.drawable.ic_pc_skip_back_10)
        views.setImageViewResource(R.id.widget_btn_forward, R.drawable.ic_pc_skip_forward_30)

        bindUpNextQueue(context, views, PlaybackManager.queue.value)

        views.setOnClickPendingIntent(
            R.id.widget_btn_play_pause,
            PocketCastsWidgetHelper.broadcastPendingIntent(context, PodcastLargeWidgetProvider::class.java, ACTION_WIDGET_PLAY_PAUSE, 20)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_forward,
            PocketCastsWidgetHelper.broadcastPendingIntent(context, PodcastLargeWidgetProvider::class.java, ACTION_WIDGET_FORWARD, 21)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_rewind,
            PocketCastsWidgetHelper.broadcastPendingIntent(context, PodcastLargeWidgetProvider::class.java, ACTION_WIDGET_REWIND, 22)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_favorite,
            PocketCastsWidgetHelper.broadcastPendingIntent(context, PodcastLargeWidgetProvider::class.java, ACTION_WIDGET_FAVORITE, 25)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_save,
            PocketCastsWidgetHelper.broadcastPendingIntent(context, PodcastLargeWidgetProvider::class.java, ACTION_WIDGET_SAVE, 26)
        )
        views.setOnClickPendingIntent(
            R.id.widget_chip_speed_box,
            PocketCastsWidgetHelper.broadcastPendingIntent(context, PodcastLargeWidgetProvider::class.java, ACTION_WIDGET_SPEED, 27)
        )
        views.setOnClickPendingIntent(
            R.id.widget_chip_sleep_box,
            PocketCastsWidgetHelper.broadcastPendingIntent(context, PodcastLargeWidgetProvider::class.java, ACTION_WIDGET_SLEEP, 28)
        )
        views.setOnClickPendingIntent(
            R.id.widget_container,
            PocketCastsWidgetHelper.openAppPendingIntent(context, 23)
        )

        try {
            appWidgetManager.updateAppWidget(appWidgetId, views)
        } catch (e: Exception) {
            android.util.Log.w("PodcastLargeWidget", "Failed updating widget $appWidgetId", e)
        }
    }

    private fun bindUpNextQueue(context: Context, views: RemoteViews, queue: List<PodcastEpisode>) {
        views.setTextViewText(R.id.widget_queue_count, "${queue.size} na fila")
        views.setViewVisibility(R.id.widget_queue_empty, if (queue.isEmpty()) View.VISIBLE else View.GONE)

        val rows = listOf(
            Triple(R.id.widget_queue_row_1, R.id.widget_queue_art_1, Pair(R.id.widget_queue_title_1, R.id.widget_queue_meta_1)),
            Triple(R.id.widget_queue_row_2, R.id.widget_queue_art_2, Pair(R.id.widget_queue_title_2, R.id.widget_queue_meta_2)),
            Triple(R.id.widget_queue_row_3, R.id.widget_queue_art_3, Pair(R.id.widget_queue_title_3, R.id.widget_queue_meta_3))
        )
        val playButtons = listOf(R.id.widget_queue_play_1, R.id.widget_queue_play_2, R.id.widget_queue_play_3)

        rows.forEachIndexed { index, (rowId, artId, textIds) ->
            val episode = queue.getOrNull(index)
            if (episode == null) {
                views.setViewVisibility(rowId, View.GONE)
            } else {
                views.setViewVisibility(rowId, View.VISIBLE)
                views.setTextViewText(textIds.first, episode.title)
                val dur = PocketCastsWidgetHelper.formatQueueDuration(episode.fullDurationMs)
                val meta = if (dur.isNotBlank()) "${episode.creatorName} • $dur" else episode.creatorName
                views.setTextViewText(textIds.second, meta)
                PocketCastsWidgetHelper.bindCachedAvatarForUrl(
                    context = context,
                    views = views,
                    imageViewId = artId,
                    avatarUrl = episode.creatorAvatar,
                    cornerRadiusDp = 6f,
                    sizeDp = 38
                )
                val playQueueIntent = PocketCastsWidgetHelper.broadcastPendingIntent(
                    context = context,
                    receiverClass = PodcastLargeWidgetProvider::class.java,
                    action = ACTION_WIDGET_PLAY_QUEUE,
                    requestCode = 40 + index
                ) {
                    putExtra(EXTRA_QUEUE_INDEX, index)
                }
                views.setOnClickPendingIntent(rowId, playQueueIntent)
                views.setOnClickPendingIntent(playButtons[index], playQueueIntent)
            }
        }
    }
}
