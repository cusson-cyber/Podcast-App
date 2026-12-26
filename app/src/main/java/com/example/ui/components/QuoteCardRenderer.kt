package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class QuoteCardFormat(
    val labelPt: String,
    val widthPx: Int,
    val heightPx: Int,
    val aspectRatio: Float
) {
    SQUARE("1:1", 1080, 1080, 1f),
    PORTRAIT("4:5", 1080, 1350, 4f / 5f),
    STORY("9:16", 1080, 1920, 9f / 16f)
}

enum class QuoteCardTheme(val labelPt: String) {
    EDITORIAL_LIGHT("Editorial Claro"),
    NIGHT_DARK("Noite"),
    COVER_ACCENT("Destaque da Capa")
}

data class QuoteCardPayload(
    val quoteText: String,
    val speaker: String?,
    val timestampLabel: String,
    val episodeTitle: String,
    val creatorName: String,
    val artworkUrl: String?,
    val format: QuoteCardFormat,
    val theme: QuoteCardTheme,
    val fallbackAccentArgb: Int
)

object QuoteCardRenderer {
    private const val CACHE_DIR_NAME = "quote_cards"
    private const val MAX_CACHED_FILES = 10

    suspend fun renderBitmap(
        payload: QuoteCardPayload,
        coverBitmap: Bitmap? = null
    ): Bitmap = withContext(Dispatchers.Default) {
        val width = payload.format.widthPx
        val height = payload.format.heightPx
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val extractedAccent = coverBitmap?.let { bmp ->
            runCatching {
                val palette = Palette.from(bmp).generate()
                palette.getVibrantColor(palette.getDominantColor(payload.fallbackAccentArgb))
            }.getOrDefault(payload.fallbackAccentArgb)
        } ?: payload.fallbackAccentArgb

        val bgStart: Int
        val bgEnd: Int
        val textPrimary: Int
        val textSecondary: Int
        val accentColor: Int
        val cardFill: Int

        when (payload.theme) {
            QuoteCardTheme.EDITORIAL_LIGHT -> {
                bgStart = Color.parseColor("#FAF6F1")
                bgEnd = Color.parseColor("#EFE7DD")
                textPrimary = Color.parseColor("#1D1A16")
                textSecondary = Color.parseColor("#5C5349")
                accentColor = darkenIfTooLight(extractedAccent)
                cardFill = Color.argb(235, 255, 255, 255)
            }
            QuoteCardTheme.NIGHT_DARK -> {
                bgStart = Color.parseColor("#141519")
                bgEnd = Color.parseColor("#23262E")
                textPrimary = Color.parseColor("#F5F6FA")
                textSecondary = Color.parseColor("#B0B6C6")
                accentColor = lightenIfTooDark(extractedAccent)
                cardFill = Color.argb(210, 29, 31, 38)
            }
            QuoteCardTheme.COVER_ACCENT -> {
                val baseDark = blendColor(extractedAccent, Color.parseColor("#101218"), 0.52f)
                val baseDeep = blendColor(extractedAccent, Color.BLACK, 0.72f)
                bgStart = baseDark
                bgEnd = baseDeep
                textPrimary = Color.WHITE
                textSecondary = Color.argb(215, 240, 242, 248)
                accentColor = lightenIfTooDark(extractedAccent)
                cardFill = Color.argb(58, 255, 255, 255)
            }
        }

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                bgStart, bgEnd,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Subtle decorative glow orb
        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(if (payload.theme == QuoteCardTheme.EDITORIAL_LIGHT) 32 else 54, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        }
        canvas.drawCircle(width * 0.85f, height * 0.14f, width * 0.34f, orbPaint)

        val outerMargin = (width * 0.08f)
        val innerPad = (width * 0.07f)
        val cardTop = if (payload.format == QuoteCardFormat.STORY) height * 0.14f else height * 0.085f
        val cardBottom = if (payload.format == QuoteCardFormat.STORY) height * 0.86f else height * 0.915f
        val cardRect = RectF(outerMargin, cardTop, width - outerMargin, cardBottom)

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardFill }
        canvas.drawRoundRect(cardRect, 48f, 48f, cardPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.argb(65, Color.red(textSecondary), Color.green(textSecondary), Color.blue(textSecondary))
        }
        canvas.drawRoundRect(cardRect, 48f, 48f, borderPaint)

        val contentLeft = cardRect.left + innerPad
        val contentWidth = (cardRect.width() - innerPad * 2f).toInt().coerceAtLeast(100)

        // Opening quote mark
        val quoteMarkPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 136f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val quoteMarkY = cardRect.top + innerPad + 86f
        canvas.drawText("“", contentLeft - 8f, quoteMarkY, quoteMarkPaint)

        // Speaker / timestamp pill text
        val badgeText = listOfNotNull(
            payload.speaker?.takeIf { it.isNotBlank() },
            payload.timestampLabel.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
        if (badgeText.isNotBlank()) {
            val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
                textSize = 30f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText(badgeText, contentLeft + 92f, quoteMarkY - 26f, badgePaint)
        }

        // Quote text with adaptive font size to fit neatly
        val footerReserve = 210f
        val quoteTop = quoteMarkY + 42f
        val maxQuoteHeight = (cardRect.bottom - innerPad - footerReserve - quoteTop).coerceAtLeast(160f)
        val cleanQuote = payload.quoteText.trim().ifBlank { "Citação do episódio" }
        var textSize = when (payload.format) {
            QuoteCardFormat.SQUARE -> 54f
            QuoteCardFormat.PORTRAIT -> 58f
            QuoteCardFormat.STORY -> 64f
        }
        var quoteLayout = buildLayout(cleanQuote, contentWidth, textSize, textPrimary)
        while (quoteLayout.height > maxQuoteHeight && textSize > 28f) {
            textSize -= 3f
            quoteLayout = buildLayout(cleanQuote, contentWidth, textSize, textPrimary)
        }
        val quoteOffsetY = quoteTop + ((maxQuoteHeight - quoteLayout.height) * 0.42f).coerceAtLeast(0f)
        canvas.save()
        canvas.translate(contentLeft, quoteOffsetY)
        quoteLayout.draw(canvas)
        canvas.restore()

        // Divider above footer
        val footerTop = cardRect.bottom - innerPad - 132f
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 2f
            color = Color.argb(55, Color.red(textSecondary), Color.green(textSecondary), Color.blue(textSecondary))
        }
        canvas.drawLine(contentLeft, footerTop - 28f, cardRect.right - innerPad, footerTop - 28f, dividerPaint)

        // Cover artwork or monogram badge
        val artSize = 104f
        val artRect = RectF(contentLeft, footerTop, contentLeft + artSize, footerTop + artSize)
        if (coverBitmap != null) {
            canvas.save()
            val clipPath = android.graphics.Path().apply {
                addRoundRect(artRect, 22f, 22f, android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(coverBitmap, null, artRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        } else {
            val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
            canvas.drawRoundRect(artRect, 22f, 22f, placeholderPaint)
            val monoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 46f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val mono = payload.creatorName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "L"
            canvas.drawText(mono, artRect.centerX(), artRect.centerY() + 16f, monoPaint)
        }

        // Episode & Creator meta
        val metaLeft = artRect.right + 28f
        val metaMaxWidth = (cardRect.right - innerPad - metaLeft).coerceAtLeast(80f)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 31f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val creatorPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textSecondary
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 22f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val epTitle = truncateForWidth(payload.episodeTitle.ifBlank { "Episódio" }, titlePaint, metaMaxWidth)
        val creator = truncateForWidth(payload.creatorName.ifBlank { "Podcast" }, creatorPaint, metaMaxWidth)
        canvas.drawText(epTitle, metaLeft, footerTop + 36f, titlePaint)
        canvas.drawText(creator, metaLeft, footerTop + 72f, creatorPaint)
        canvas.drawText("LYDRA", metaLeft, footerTop + 104f, brandPaint)

        bitmap
    }

    suspend fun loadCoverBitmap(context: Context, url: String?): Bitmap? = withContext(Dispatchers.IO) {
        if (url.isNullOrBlank()) return@withContext null
        try {
            val loader = ImageLoader(context)
            val request = ImageRequest.Builder(context)
                .data(url)
                .allowHardware(false)
                .size(256)
                .build()
            val result = loader.execute(request)
            if (result is SuccessResult) {
                (result.drawable as? BitmapDrawable)?.bitmap
            } else {
                null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveAndSharePng(context: Context, payload: QuoteCardPayload): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val cover = loadCoverBitmap(context, payload.artworkUrl)
                val bitmap = renderBitmap(payload, cover)
                val dir = File(context.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
                pruneOldFiles(dir)
                val outFile = File(dir, "lydra_quote_${System.currentTimeMillis()}.png")
                FileOutputStream(outFile).use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
                    stream.flush()
                }
                bitmap.recycle()

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(
                        Intent.EXTRA_TEXT,
                        "\"${payload.quoteText.trim()}\" — ${payload.creatorName.ifBlank { payload.episodeTitle }}"
                    )
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                withContext(Dispatchers.Main) {
                    val chooser = Intent.createChooser(shareIntent, "Partilhar citação").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(chooser)
                }
                Result.success(Unit)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun pruneOldFiles(dir: File) {
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
        if (files.size > MAX_CACHED_FILES) {
            files.drop(MAX_CACHED_FILES).forEach { runCatching { it.delete() } }
        }
    }

    private fun buildLayout(text: String, width: Int, textSizePx: Float, textColor: Int): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = textSizePx
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(10f, 1.15f)
            .setIncludePad(false)
            .build()
    }

    private fun truncateForWidth(text: String, paint: TextPaint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 3 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end).trimEnd() + "…"
    }

    private fun blendColor(a: Int, b: Int, ratioB: Float): Int {
        val inv = 1f - ratioB
        return Color.rgb(
            (Color.red(a) * inv + Color.red(b) * ratioB).toInt().coerceIn(0, 255),
            (Color.green(a) * inv + Color.green(b) * ratioB).toInt().coerceIn(0, 255),
            (Color.blue(a) * inv + Color.blue(b) * ratioB).toInt().coerceIn(0, 255)
        )
    }

    private fun darkenIfTooLight(color: Int): Int {
        val lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0
        return if (lum > 0.72) blendColor(color, Color.BLACK, 0.35f) else color
    }

    private fun lightenIfTooDark(color: Int): Int {
        val lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0
        return if (lum < 0.32) blendColor(color, Color.WHITE, 0.42f) else color
    }
}
