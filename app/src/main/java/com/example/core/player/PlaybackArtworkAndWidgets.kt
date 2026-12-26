package com.example.core.player

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.AudioManager
import android.media.ToneGenerator
import android.util.Log
import android.util.LruCache
import androidx.palette.graphics.Palette
import com.example.data.network.NetworkClient
import com.example.widget.PodcastLargeWidgetProvider
import com.example.widget.PodcastMiniWidgetProvider
import com.example.widget.PodcastWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request

internal object PlaybackArtworkAndWidgets {

    private const val MAX_ARTWORK_BYTES = 4 * 1024 * 1024L

    private data class CachedArtwork(
        val bitmap: Bitmap,
        val bytes: ByteArray?,
        val dominantColor: Int
    )

    private val artworkCache = LruCache<String, CachedArtwork>(16)
    @Volatile
    private var artworkLoadJob: Job? = null

    fun getCachedBitmap(avatarUrlRaw: String?): Bitmap? {
        val url = avatarUrlRaw?.trim().orEmpty()
        if (url.isBlank()) return null
        val entry = artworkCache.get(url) ?: return null
        return entry.bitmap.takeIf { !it.isRecycled }
    }

    fun getCachedBytes(avatarUrlRaw: String?): ByteArray? {
        val url = avatarUrlRaw?.trim().orEmpty()
        if (url.isBlank()) return null
        return artworkCache.get(url)?.bytes
    }

    fun loadArtworkAndRefreshUi(
        scope: CoroutineScope,
        context: Context,
        avatarUrlRaw: String,
        activeEpisodeColor: MutableStateFlow<Int>,
        onBitmapLoaded: (Bitmap?, ByteArray?) -> Unit,
        isPreview: Boolean = PlaybackManager.isForYouPreview.value
    ) {
        val avatarUrl = avatarUrlRaw.trim()
        artworkLoadJob?.cancel()
        val cached = artworkCache.get(avatarUrl)
        if (cached != null && !cached.bitmap.isRecycled) {
            onBitmapLoaded(cached.bitmap, cached.bytes)
            activeEpisodeColor.value = cached.dominantColor
            if (!isPreview) {
                PodcastPlaybackService.updateNotification(context, allowStartService = false)
                updateAllWidgets(context)
            }
            return
        }

        artworkLoadJob = scope.launch(Dispatchers.IO) {
            try {
                if (isPreview) {
                    delay(180)
                }
                ensureActive()
                if (avatarUrl.startsWith("http://") || avatarUrl.startsWith("https://")) {
                    val req = Request.Builder().url(avatarUrl).build()
                    val bytes = NetworkClient.imageOkHttpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) ByteArray(0)
                        else {
                            val source = resp.body?.source()
                            if (source == null) ByteArray(0)
                            else {
                                source.request(MAX_ARTWORK_BYTES)
                                val available = minOf(source.buffer.size, MAX_ARTWORK_BYTES)
                                if (available > 0L) source.buffer.readByteArray(available) else ByteArray(0)
                            }
                        }
                    }
                    ensureActive()
                    val decoded = decodeSampledBitmap(bytes, maxDim = 512)
                    val encodedArtwork = PodcastMediaMetadataMapper.bitmapToArtworkBytes(decoded)
                    ensureActive()
                    onBitmapLoaded(decoded, encodedArtwork)
                    val dominantColor = if (decoded != null && !decoded.isRecycled) {
                        val palette = Palette.from(decoded).generate()
                        val resolved = palette.getVibrantColor(palette.getDominantColor(Color.BLACK))
                        artworkCache.put(avatarUrl, CachedArtwork(decoded, encodedArtwork, resolved))
                        resolved
                    } else {
                        Color.BLACK
                    }
                    ensureActive()
                    activeEpisodeColor.value = dominantColor
                } else {
                    onBitmapLoaded(null, null)
                    activeEpisodeColor.value = Color.BLACK
                }

                if (!isPreview) {
                    withContext(Dispatchers.Main) {
                        PodcastPlaybackService.updateNotification(context, allowStartService = false)
                        updateAllWidgets(context)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onBitmapLoaded(null, null)
                activeEpisodeColor.value = Color.BLACK
            }
        }
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
        if (bytes.isEmpty()) return null
        return try {
            val boundsOpts = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
            var sampleSize = 1
            val h = boundsOpts.outHeight
            val w = boundsOpts.outWidth
            if (h > maxDim || w > maxDim) {
                while ((h / sampleSize) > maxDim || (w / sampleSize) > maxDim) {
                    sampleSize *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    fun updateAllWidgets(context: Context) {
        val appCtx = context.applicationContext ?: context
        val manager = runCatching { AppWidgetManager.getInstance(appCtx) }.getOrNull() ?: return
        listOf(
            PodcastMiniWidgetProvider(),
            PodcastWidgetProvider(),
            PodcastLargeWidgetProvider()
        ).forEach { provider ->
            runCatching {
                val ids = manager.getAppWidgetIds(android.content.ComponentName(appCtx, provider::class.java))
                if (ids.isNotEmpty()) {
                    provider.onUpdate(appCtx, manager, ids)
                }
            }.onFailure { e ->
                Log.w("PlaybackWidgets", "Failed updating ${provider::class.java.simpleName}", e)
            }
        }
    }

    fun playAutoplayBeep(scope: CoroutineScope, tag: String) {
        scope.launch(Dispatchers.IO) {
            try {
                val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 70)
                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 100)
                delay(150)
                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 100)
                delay(150)
                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 250)
                delay(300)
                tg.release()
            } catch (e: Exception) {
                Log.e(tag, "Failed to play beep", e)
            }
        }
    }
}
