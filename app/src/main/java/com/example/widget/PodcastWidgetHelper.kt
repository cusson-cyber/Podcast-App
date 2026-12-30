package com.example.widget

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.core.player.PlaybackArtworkAndWidgets
import com.example.core.player.PlaybackManager
import com.example.core.player.PlaybackWidgetHydrator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

internal object PodcastWidgetHelper {

    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun hydrateAsyncAndRefresh(receiver: BroadcastReceiver, context: Context) {
        val pendingResult = runCatching { receiver.goAsync() }.getOrNull()
        widgetScope.launch {
            try {
                PlaybackWidgetHydrator.hydrateAsyncFromStore(context)
                PlaybackArtworkAndWidgets.updateAllWidgets(context)
            } finally {
                runCatching { pendingResult?.finish() }
            }
        }
    }

    fun openAppPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun broadcastPendingIntent(
        context: Context,
        receiverClass: Class<*>,
        action: String,
        requestCode: Int,
        configure: (Intent.() -> Unit)? = null
    ): PendingIntent {
        val intent = Intent(context, receiverClass).apply {
            this.action = action
            setPackage(context.packageName)
            configure?.invoke(this)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun handlePlayPauseOrOpen(context: Context) {
        PlaybackWidgetHydrator.hydrateSyncIfNeeded(context)
        val activeEp = PlaybackManager.activeEpisodeState.value
        if (activeEp != null) {
            PlaybackManager.togglePlayPause(context)
            return
        }
        val currentQueue = PlaybackManager.queue.value
        val firstQueued = currentQueue.firstOrNull()
        if (firstQueued != null) {
            val remaining = currentQueue.drop(1)
            PlaybackManager.setQueue(remaining)
            widgetScope.launch(Dispatchers.IO) {
                PlaybackWidgetHydrator.persistQueueFromWidget(context, remaining)
            }
            PlaybackManager.playEpisode(context, firstQueued)
            return
        }
        runCatching {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            context.startActivity(openIntent)
        }
    }

    fun playFromQueueIndex(context: Context, index: Int) {
        PlaybackWidgetHydrator.hydrateSyncIfNeeded(context)
        val currentQueue = PlaybackManager.queue.value
        val target = currentQueue.getOrNull(index) ?: return
        val remaining = currentQueue.filterIndexed { i, _ -> i != index }
        PlaybackManager.setQueue(remaining)
        widgetScope.launch(Dispatchers.IO) {
            PlaybackWidgetHydrator.persistQueueFromWidget(context, remaining)
        }
        PlaybackManager.playEpisode(context, target)
    }

    fun bindArtwork(
        context: Context,
        views: RemoteViews,
        imageViewId: Int,
        rawBitmap: Bitmap?,
        cornerRadiusDp: Float,
        sizeDp: Int
    ) {
        if (rawBitmap != null && !rawBitmap.isRecycled) {
            val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
            val targetPx = (sizeDp * density).toInt().coerceIn(48, 256)
            val radiusPx = cornerRadiusDp * density
            val rounded = createRoundedSquareBitmap(rawBitmap, targetPx, radiusPx)
            views.setImageViewBitmap(imageViewId, rounded ?: rawBitmap)
        } else {
            views.setImageViewResource(imageViewId, R.mipmap.ic_launcher)
        }
    }

    fun bindCachedAvatarForUrl(
        context: Context,
        views: RemoteViews,
        imageViewId: Int,
        avatarUrl: String?,
        cornerRadiusDp: Float,
        sizeDp: Int
    ) {
        val cached = PlaybackArtworkAndWidgets.getCachedBitmap(avatarUrl)
        bindArtwork(context, views, imageViewId, cached, cornerRadiusDp, sizeDp)
    }

    fun resolvePlayPauseReplayIcon(isPlaying: Boolean, isCompleted: Boolean): Int {
        return when {
            isPlaying -> R.drawable.ic_player_pause
            isCompleted -> R.drawable.ic_replay_player
            else -> R.drawable.ic_player_play
        }
    }

    fun formatRemainingTime(totalMs: Long, posMs: Long): String {
        if (totalMs <= 0L) return "00:00"
        val remMs = (totalMs - posMs).coerceAtLeast(0L)
        val totalSec = remMs / 1000L
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) {
            "−%d:%02d:%02d".format(hours, mins, secs)
        } else {
            "−%02d:%02d".format(mins, secs)
        }
    }

    fun formatSpeedLabel(speed: Float): String {
        val rounded = (speed * 100f).toInt()
        return when {
            rounded % 100 == 0 -> "${rounded / 100}.0×"
            rounded % 10 == 0 -> "${rounded / 100}.${(rounded % 100) / 10}×"
            else -> "${speed}×"
        }
    }

    fun formatQueueDuration(durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val mins = (durationMs / 60_000L).toInt()
        return if (mins < 1) "< 1 min" else "$mins min"
    }

    internal fun createRoundedSquareBitmap(source: Bitmap, targetPx: Int, radiusPx: Float): Bitmap? {
        if (source.isRecycled || targetPx <= 0) return null
        return try {
            val output = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val rectF = RectF(0f, 0f, targetPx.toFloat(), targetPx.toFloat())
            canvas.drawARGB(0, 0, 0, 0)
            canvas.drawRoundRect(rectF, radiusPx, radiusPx, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)

            val srcW = source.width
            val srcH = source.height
            val minSide = minOf(srcW, srcH).coerceAtLeast(1)
            val left = (srcW - minSide) / 2
            val top = (srcH - minSide) / 2
            val srcRect = Rect(left, top, left + minSide, top + minSide)
            canvas.drawBitmap(source, srcRect, rectF, paint)
            output
        } catch (_: Throwable) {
            null
        }
    }
}
