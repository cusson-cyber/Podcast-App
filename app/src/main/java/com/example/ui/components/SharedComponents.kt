package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.data.rss.UrlSanitizer
import com.example.ui.theme.AppTheme
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.resolvedTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class DynamicArtworkColors(
    val backgroundColor: Color,
    val accentColor: Color
)

@Immutable
data class RawArtworkSwatches(
    val darkBgRgb: Int?,
    val lightBgRgb: Int?,
    val accentRgb: Int?
)

@Stable
class DynamicArtworkState internal constructor(
    val backgroundColor: Color,
    val accentColor: Color,
    val onDrawableLoaded: (Drawable?) -> Unit,
    val onDrawableFailed: () -> Unit
)

object ArtworkColorExtractor {
    private val swatchCache = LruCache<String, RawArtworkSwatches>(64)

    fun getCachedSwatches(url: String): RawArtworkSwatches? {
        val key = UrlSanitizer.sanitizeUrl(url)
        if (key.isBlank()) return null
        return swatchCache.get(key)
    }

    fun cacheSwatches(url: String, swatches: RawArtworkSwatches) {
        val key = UrlSanitizer.sanitizeUrl(url)
        if (key.isNotBlank()) {
            swatchCache.put(key, swatches)
        }
    }

    fun darkenForBackdrop(
        color: Color,
        maxLuminance: Float = 0.14f,
        darkBase: Color = Color(0xFF0A0A0F)
    ): Color {
        val blended = lerp(color, darkBase, 0.38f)
        if (blended.luminance() <= maxLuminance) return blended

        var low = 0f
        var high = 1f
        var result = darkBase
        repeat(8) {
            val mid = (low + high) * 0.5f
            val candidate = lerp(blended, darkBase, mid)
            if (candidate.luminance() > maxLuminance) {
                low = mid
            } else {
                high = mid
                result = candidate
            }
        }
        return result
    }

    fun tintLightBackdrop(
        color: Color,
        lightBase: Color = Color(0xFFF8F9FA),
        minLuminance: Float = 0.74f
    ): Color {
        val blended = lerp(color, lightBase, 0.72f)
        if (blended.luminance() >= minLuminance) return blended

        var low = 0f
        var high = 1f
        var result = lightBase
        repeat(8) {
            val mid = (low + high) * 0.5f
            val candidate = lerp(blended, lightBase, mid)
            if (candidate.luminance() < minLuminance) {
                low = mid
            } else {
                high = mid
                result = candidate
            }
        }
        return result
    }

    fun ensureAccentContrast(color: Color, minLuminance: Float = 0.24f): Color {
        if (color.luminance() >= minLuminance) return color

        var low = 0f
        var high = 1f
        var result = Color.White
        repeat(8) {
            val mid = (low + high) * 0.5f
            val candidate = lerp(color, Color.White, mid)
            if (candidate.luminance() < minLuminance) {
                low = mid
            } else {
                high = mid
                result = candidate
            }
        }
        return result
    }

    fun adaptAccentForLight(color: Color, maxLuminance: Float = 0.36f): Color {
        if (color.luminance() <= maxLuminance) return color

        val deepNeutral = Color(0xFF14161F)
        var low = 0f
        var high = 1f
        var result = deepNeutral
        repeat(8) {
            val mid = (low + high) * 0.5f
            val candidate = lerp(color, deepNeutral, mid)
            if (candidate.luminance() > maxLuminance) {
                low = mid
            } else {
                high = mid
                result = candidate
            }
        }
        return result
    }

    fun adaptColorsForTheme(
        swatches: RawArtworkSwatches,
        isLightTheme: Boolean,
        defaultBg: Color,
        defaultAccent: Color
    ): DynamicArtworkColors {
        val bgRgb = if (isLightTheme) swatches.lightBgRgb ?: swatches.darkBgRgb else swatches.darkBgRgb
        val bg = bgRgb?.let { rgb ->
            if (isLightTheme) {
                tintLightBackdrop(Color(rgb), lightBase = defaultBg)
            } else {
                val darkAnchor = if (defaultBg.luminance() <= 0.14f) defaultBg else Color(0xFF0A0A0F)
                darkenForBackdrop(Color(rgb), darkBase = darkAnchor)
            }
        } ?: defaultBg

        val accent = swatches.accentRgb?.let { rgb ->
            if (isLightTheme) {
                adaptAccentForLight(Color(rgb))
            } else {
                ensureAccentContrast(Color(rgb))
            }
        } ?: defaultAccent

        return DynamicArtworkColors(bg, accent)
    }

    fun extractSwatchesFromDrawable(drawable: Drawable?): RawArtworkSwatches? {
        if (drawable == null) return null
        val bitmap = drawableToSoftwareBitmap(drawable) ?: return null
        return try {
            val palette = Palette.from(bitmap)
                .maximumColorCount(12)
                .generate()

            val darkBgRgb = palette.darkMutedSwatch?.rgb
                ?: palette.darkVibrantSwatch?.rgb
                ?: palette.mutedSwatch?.rgb
                ?: palette.dominantSwatch?.rgb

            val lightBgRgb = palette.lightVibrantSwatch?.rgb
                ?: palette.lightMutedSwatch?.rgb
                ?: palette.vibrantSwatch?.rgb
                ?: palette.mutedSwatch?.rgb
                ?: palette.dominantSwatch?.rgb

            val accentRgb = palette.vibrantSwatch?.rgb
                ?: palette.darkVibrantSwatch?.rgb
                ?: palette.lightVibrantSwatch?.rgb
                ?: palette.dominantSwatch?.rgb

            RawArtworkSwatches(
                darkBgRgb = darkBgRgb,
                lightBgRgb = lightBgRgb,
                accentRgb = accentRgb
            )
        } catch (_: Exception) {
            null
        }
    }

    fun extractFromDrawable(
        drawable: Drawable?,
        defaultBg: Color,
        defaultAccent: Color,
        isLightTheme: Boolean = false
    ): DynamicArtworkColors {
        val swatches = extractSwatchesFromDrawable(drawable)
            ?: return DynamicArtworkColors(defaultBg, defaultAccent)
        return adaptColorsForTheme(swatches, isLightTheme, defaultBg, defaultAccent)
    }

    suspend fun extractSwatchesFromUrl(
        context: Context,
        imageUrl: String?
    ): RawArtworkSwatches? {
        val sanitized = UrlSanitizer.sanitizeUrl(imageUrl)
        if (sanitized.isBlank()) return null

        getCachedSwatches(sanitized)?.let { return it }

        return withContext(Dispatchers.IO) {
            try {
                val loader = coil.Coil.imageLoader(context)
                val request = ImageRequest.Builder(context)
                    .data(sanitized)
                    .size(120, 120)
                    .allowHardware(false)
                    .build()
                val drawable = (loader.execute(request) as? SuccessResult)?.drawable
                val swatches = extractSwatchesFromDrawable(drawable)
                if (swatches != null) {
                    cacheSwatches(sanitized, swatches)
                }
                swatches
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun drawableToSoftwareBitmap(drawable: Drawable): Bitmap? {
        return try {
            if (drawable is BitmapDrawable) {
                val bmp = drawable.bitmap ?: return null
                if (bmp.isRecycled) return null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bmp.config == Bitmap.Config.HARDWARE) {
                    bmp.copy(Bitmap.Config.ARGB_8888, false)
                } else if (bmp.width > 160 || bmp.height > 160) {
                    Bitmap.createScaledBitmap(bmp, 120, 120, true)
                } else {
                    bmp
                }
            } else {
                val w = drawable.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(120) ?: 120
                val h = drawable.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(120) ?: 120
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
                bmp
            }
        } catch (_: Exception) {
            null
        }
    }
}

@Composable
fun rememberAnimatedDynamicArtworkColors(
    imageUrl: String?,
    defaultBg: Color = CleanBackground,
    defaultAccent: Color = CleanPrimary,
    isLightTheme: Boolean = resolvedTheme == AppTheme.LIGHT,
    debounceMs: Long = 0L,
    animationDurationMs: Int = 900
): DynamicArtworkState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sanitizedUrl = remember(imageUrl) { UrlSanitizer.sanitizeUrl(imageUrl) }

    var targetColors by remember {
        mutableStateOf(
            ArtworkColorExtractor.getCachedSwatches(sanitizedUrl)?.let {
                ArtworkColorExtractor.adaptColorsForTheme(it, isLightTheme, defaultBg, defaultAccent)
            } ?: DynamicArtworkColors(defaultBg, defaultAccent)
        )
    }
    var latestRequestedUrl by remember { mutableStateOf(sanitizedUrl) }
    latestRequestedUrl = sanitizedUrl

    LaunchedEffect(sanitizedUrl, isLightTheme, defaultBg, defaultAccent) {
        if (sanitizedUrl.isBlank()) {
            targetColors = DynamicArtworkColors(defaultBg, defaultAccent)
            return@LaunchedEffect
        }

        ArtworkColorExtractor.getCachedSwatches(sanitizedUrl)?.let { cached ->
            targetColors = ArtworkColorExtractor.adaptColorsForTheme(
                swatches = cached,
                isLightTheme = isLightTheme,
                defaultBg = defaultBg,
                defaultAccent = defaultAccent
            )
            return@LaunchedEffect
        }

        if (debounceMs > 0L) {
            delay(debounceMs)
            if (latestRequestedUrl != sanitizedUrl) return@LaunchedEffect
        }

        val swatches = ArtworkColorExtractor.extractSwatchesFromUrl(
            context = context,
            imageUrl = sanitizedUrl
        )
        if (latestRequestedUrl == sanitizedUrl) {
            targetColors = if (swatches != null) {
                ArtworkColorExtractor.adaptColorsForTheme(swatches, isLightTheme, defaultBg, defaultAccent)
            } else {
                DynamicArtworkColors(defaultBg, defaultAccent)
            }
        }
    }

    val animatedBgColor by animateColorAsState(
        targetValue = targetColors.backgroundColor,
        animationSpec = tween(durationMillis = animationDurationMs, easing = FastOutSlowInEasing),
        label = "dynamicArtworkBg"
    )
    val animatedAccentColor by animateColorAsState(
        targetValue = targetColors.accentColor,
        animationSpec = tween(durationMillis = animationDurationMs, easing = FastOutSlowInEasing),
        label = "dynamicArtworkAccent"
    )

    val onDrawableLoaded: (Drawable?) -> Unit = remember(sanitizedUrl, isLightTheme, defaultBg, defaultAccent) {
        { drawable ->
            if (sanitizedUrl.isNotBlank() && drawable != null) {
                val cached = ArtworkColorExtractor.getCachedSwatches(sanitizedUrl)
                if (cached != null) {
                    targetColors = ArtworkColorExtractor.adaptColorsForTheme(
                        swatches = cached,
                        isLightTheme = isLightTheme,
                        defaultBg = defaultBg,
                        defaultAccent = defaultAccent
                    )
                } else {
                    scope.launch(Dispatchers.Default) {
                        val swatches = ArtworkColorExtractor.extractSwatchesFromDrawable(
                            drawable = drawable
                        )
                        if (swatches != null) {
                            ArtworkColorExtractor.cacheSwatches(sanitizedUrl, swatches)
                        }
                        val adapted = if (swatches != null) {
                            ArtworkColorExtractor.adaptColorsForTheme(swatches, isLightTheme, defaultBg, defaultAccent)
                        } else {
                            DynamicArtworkColors(defaultBg, defaultAccent)
                        }
                        withContext(Dispatchers.Main) {
                            if (latestRequestedUrl == sanitizedUrl) {
                                targetColors = adapted
                            }
                        }
                    }
                }
            }
        }
    }

    val onDrawableFailed: () -> Unit = remember(sanitizedUrl, defaultBg, defaultAccent) {
        {
            if (latestRequestedUrl == sanitizedUrl) {
                targetColors = DynamicArtworkColors(defaultBg, defaultAccent)
            }
        }
    }

    return DynamicArtworkState(
        backgroundColor = animatedBgColor,
        accentColor = animatedAccentColor,
        onDrawableLoaded = onDrawableLoaded,
        onDrawableFailed = onDrawableFailed
    )
}
