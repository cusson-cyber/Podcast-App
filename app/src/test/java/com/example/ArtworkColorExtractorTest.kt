package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import com.example.ui.components.ArtworkColorExtractor
import com.example.ui.components.RawArtworkSwatches
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkColorExtractorTest {

    @Test
    fun darkenForBackdrop_capsBrightColorsForContrast() {
        val brightColors = listOf(
            Color.White,
            Color.Yellow,
            Color.Cyan,
            Color(0xFFFFD54F),
            Color(0xFF81D4FA)
        )

        brightColors.forEach { bright ->
            val darkened = ArtworkColorExtractor.darkenForBackdrop(bright, maxLuminance = 0.14f)
            assertTrue(
                "Expected darkened luminance <= 0.145f for $bright, got ${darkened.luminance()}",
                darkened.luminance() <= 0.145f
            )
        }
    }

    @Test
    fun tintLightBackdrop_keepsLightThemeBrightAndReadable() {
        val darkOrVividColors = listOf(
            Color.Black,
            Color(0xFF1A0E24),
            Color(0xFF8B0000),
            Color(0xFF004D40),
            Color(0xFFFF5A5F)
        )

        darkOrVividColors.forEach { sample ->
            val tinted = ArtworkColorExtractor.tintLightBackdrop(
                color = sample,
                lightBase = Color(0xFFF8F9FA),
                minLuminance = 0.74f
            )
            assertTrue(
                "Expected light backdrop luminance >= 0.73f for $sample, got ${tinted.luminance()}",
                tinted.luminance() >= 0.73f
            )
        }
    }

    @Test
    fun ensureAccentContrast_liftsVeryDarkAccents() {
        val veryDarkColors = listOf(
            Color.Black,
            Color(0xFF121218),
            Color(0xFF1A0E24)
        )

        veryDarkColors.forEach { dark ->
            val lifted = ArtworkColorExtractor.ensureAccentContrast(dark, minLuminance = 0.24f)
            assertTrue(
                "Expected lifted accent luminance >= 0.22f for $dark, got ${lifted.luminance()}",
                lifted.luminance() >= 0.22f
            )
        }
    }

    @Test
    fun adaptAccentForLight_darkensBrightPastelAccents() {
        val brightAccents = listOf(
            Color.White,
            Color.Yellow,
            Color(0xFFFFF59D),
            Color(0xFF80DEEA)
        )

        brightAccents.forEach { bright ->
            val adapted = ArtworkColorExtractor.adaptAccentForLight(bright, maxLuminance = 0.36f)
            assertTrue(
                "Expected light-mode accent luminance <= 0.37f for $bright, got ${adapted.luminance()}",
                adapted.luminance() <= 0.37f
            )
        }
    }

    @Test
    fun adaptColorsForTheme_respectsLightAndDarkModesFromSameSwatches() {
        val swatches = RawArtworkSwatches(
            darkBgRgb = Color(0xFF1B2838).toArgb(),
            lightBgRgb = Color(0xFFD6E4F0).toArgb(),
            accentRgb = Color(0xFFFFEB3B).toArgb()
        )

        val lightResult = ArtworkColorExtractor.adaptColorsForTheme(
            swatches = swatches,
            isLightTheme = true,
            defaultBg = Color(0xFFF8F9FA),
            defaultAccent = Color(0xFFFF5A5F)
        )
        val darkResult = ArtworkColorExtractor.adaptColorsForTheme(
            swatches = swatches,
            isLightTheme = false,
            defaultBg = Color(0xFF0F0F11),
            defaultAccent = Color(0xFFFF5A5F)
        )

        assertTrue(lightResult.backgroundColor.luminance() >= 0.73f)
        assertTrue(lightResult.accentColor.luminance() <= 0.37f)
        assertTrue(darkResult.backgroundColor.luminance() <= 0.145f)
        assertTrue(darkResult.accentColor.luminance() >= 0.24f)
    }

    @Test
    fun extractFromDrawable_returnsFallbackWhenDrawableIsNull() {
        val fallbackBg = Color(0xFFF8F9FA)
        val fallbackAccent = Color(0xFF7B61FF)
        val result = ArtworkColorExtractor.extractFromDrawable(
            drawable = null,
            defaultBg = fallbackBg,
            defaultAccent = fallbackAccent,
            isLightTheme = true
        )
        assertEquals(fallbackBg, result.backgroundColor)
        assertEquals(fallbackAccent, result.accentColor)
    }
}
