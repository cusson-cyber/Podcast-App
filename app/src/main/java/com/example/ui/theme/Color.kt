package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf

val Purple80 = Color(0xFFD0BCFF)
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)

val Purple40 = Color(0xFF6650a4)
val PurpleGrey40 = Color(0xFF625b71)
val Pink40 = Color(0xFF7D5260)

// --- Dynamic Theme Definitions ---
enum class AppTheme {
    SYSTEM,
    LIGHT,
    DARK,
    COSMIC_NAVY,
    FOREST_WARM,
    AMOLED_BLACK,
    SUNSET_VIBE
}

var currentAppTheme by mutableStateOf(AppTheme.SYSTEM)
var isSystemInDark by mutableStateOf(false)

val resolvedTheme: AppTheme
    get() = if (currentAppTheme == AppTheme.SYSTEM) {
        if (isSystemInDark) AppTheme.DARK else AppTheme.LIGHT
    } else {
        currentAppTheme
    }

val CleanBackground: Color
    get() = when (resolvedTheme) {
        AppTheme.DARK -> Color(0xFF0F0F11)
        AppTheme.LIGHT -> Color(0xFFF8F9FA)
        AppTheme.COSMIC_NAVY -> Color(0xFF0A1128)
        AppTheme.FOREST_WARM -> Color(0xFF0B1411)
        AppTheme.AMOLED_BLACK -> Color(0xFF000000)
        AppTheme.SUNSET_VIBE -> Color(0xFF1A121F)
        else -> Color(0xFF0F0F11) // Fallback
    }

val CleanPrimary: Color
    get() = when (resolvedTheme) {
        AppTheme.DARK -> Color(0xFFFF5A5F)
        AppTheme.LIGHT -> Color(0xFFFF5A5F)
        AppTheme.COSMIC_NAVY -> Color(0xFF00D2FF)
        AppTheme.FOREST_WARM -> Color(0xFFFFB300)
        AppTheme.AMOLED_BLACK -> Color(0xFFFF2A5F)
        AppTheme.SUNSET_VIBE -> Color(0xFFFF8C42)
        else -> Color(0xFFFF5A5F)
    }

val CleanSecondary: Color
    get() = when (resolvedTheme) {
        AppTheme.DARK -> Color(0xFF2E1C1D)
        AppTheme.LIGHT -> Color(0xFFFFEAEA)
        AppTheme.COSMIC_NAVY -> Color(0xFF101F42)
        AppTheme.FOREST_WARM -> Color(0xFF14241F)
        AppTheme.AMOLED_BLACK -> Color(0xFF221115)
        AppTheme.SUNSET_VIBE -> Color(0xFF2D1E2F)
        else -> Color(0xFF2E1C1D)
    }

val CleanTextPrimary: Color
    get() = when (resolvedTheme) {
        AppTheme.DARK -> Color(0xFFF5F5F7)
        AppTheme.LIGHT -> Color(0xFF1A202C)
        AppTheme.COSMIC_NAVY -> Color(0xFFE2E8F0)
        AppTheme.FOREST_WARM -> Color(0xFFE6F0EC)
        AppTheme.AMOLED_BLACK -> Color(0xFFFFFFFF)
        AppTheme.SUNSET_VIBE -> Color(0xFFFFE5D9)
        else -> Color(0xFFF5F5F7)
    }

val CleanTextSecondary: Color
    get() = when (resolvedTheme) {
        AppTheme.DARK -> Color(0xFFA1A1AA)
        AppTheme.LIGHT -> Color(0xFF718096)
        AppTheme.COSMIC_NAVY -> Color(0xFF8A99AD)
        AppTheme.FOREST_WARM -> Color(0xFF8FA19B)
        AppTheme.AMOLED_BLACK -> Color(0xFFAAAAAA)
        AppTheme.SUNSET_VIBE -> Color(0xFFB08968)
        else -> Color(0xFFA1A1AA)
    }

val CleanSurface: Color
    get() = when (resolvedTheme) {
        AppTheme.DARK -> Color(0xFF1B1B1F)
        AppTheme.LIGHT -> Color(0xFFFFFFFF)
        AppTheme.COSMIC_NAVY -> Color(0xFF14224A)
        AppTheme.FOREST_WARM -> Color(0xFF172C26)
        AppTheme.AMOLED_BLACK -> Color(0xFF121212)
        AppTheme.SUNSET_VIBE -> Color(0xFF241A2B)
        else -> Color(0xFF1B1B1F)
    }

val CleanOutline: Color
    get() = when (resolvedTheme) {
        AppTheme.DARK -> Color(0xFF2C2C30)
        AppTheme.LIGHT -> Color(0xFFE2E8F0)
        AppTheme.COSMIC_NAVY -> Color(0xFF1E2D5A)
        AppTheme.FOREST_WARM -> Color(0xFF1F352E)
        AppTheme.AMOLED_BLACK -> Color(0xFF222222)
        AppTheme.SUNSET_VIBE -> Color(0xFF3C2A3F)
        else -> Color(0xFF2C2C30)
    }

val CleanLiveRed = Color(0xFFEF4444)

val CleanPurpleContainer: Color
    get() = when (resolvedTheme) {
        AppTheme.DARK -> Color(0xFF241820)
        AppTheme.LIGHT -> Color(0xFFFFF0F1)
        AppTheme.COSMIC_NAVY -> Color(0xFF0F1E36)
        AppTheme.FOREST_WARM -> Color(0xFF122E25)
        AppTheme.AMOLED_BLACK -> Color(0xFF161012)
        AppTheme.SUNSET_VIBE -> Color(0xFF332031)
        else -> Color(0xFF241820)
    }

val CleanGold = Color(0xFFFFB300)
val CleanTikTokCyan = Color(0xFF00F2EA)
val CleanTikTokMagenta = Color(0xFFFF0050)
val CleanYouTubeRed = Color(0xFFFF0000)

val IndustrialPlay = CleanYouTubeRed
val IndustrialYouTube = CleanYouTubeRed
val IndustrialAI = Color(0xFF8B5CF6)
val IndustrialPlaylist = Color(0xFF3B82F6)

