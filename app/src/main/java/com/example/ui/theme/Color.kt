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
    POCKET_DARK,   // Charcoal Background + Coral Red accent
    POCKET_LIGHT,  // White Background + Coral Red accent
    COSMIC_NAVY,   // Deep Navy + Cyan accent
    FOREST_WARM,   // Dark Forest Green + Gold/Amber accent
    AMOLED_BLACK   // Pure Pitch Black + Red/Pink accent
}

var currentAppTheme by mutableStateOf(AppTheme.POCKET_DARK)

val CleanBackground: Color
    get() = when (currentAppTheme) {
        AppTheme.POCKET_DARK -> Color(0xFF0F0F11)
        AppTheme.POCKET_LIGHT -> Color(0xFFF8F9FA)
        AppTheme.COSMIC_NAVY -> Color(0xFF0A1128)
        AppTheme.FOREST_WARM -> Color(0xFF0B1411)
        AppTheme.AMOLED_BLACK -> Color(0xFF000000)
    }

val CleanPrimary: Color
    get() = when (currentAppTheme) {
        AppTheme.POCKET_DARK -> Color(0xFFFF5A5F)
        AppTheme.POCKET_LIGHT -> Color(0xFFFF5A5F)
        AppTheme.COSMIC_NAVY -> Color(0xFF00D2FF)
        AppTheme.FOREST_WARM -> Color(0xFFFFB300)
        AppTheme.AMOLED_BLACK -> Color(0xFFFF2A5F)
    }

val CleanSecondary: Color
    get() = when (currentAppTheme) {
        AppTheme.POCKET_DARK -> Color(0xFF2E1C1D)
        AppTheme.POCKET_LIGHT -> Color(0xFFFFEAEA)
        AppTheme.COSMIC_NAVY -> Color(0xFF101F42)
        AppTheme.FOREST_WARM -> Color(0xFF14241F)
        AppTheme.AMOLED_BLACK -> Color(0xFF221115)
    }

val CleanTextPrimary: Color
    get() = when (currentAppTheme) {
        AppTheme.POCKET_DARK -> Color(0xFFF5F5F7)
        AppTheme.POCKET_LIGHT -> Color(0xFF1A202C)
        AppTheme.COSMIC_NAVY -> Color(0xFFE2E8F0)
        AppTheme.FOREST_WARM -> Color(0xFFE6F0EC)
        AppTheme.AMOLED_BLACK -> Color(0xFFFFFFFF)
    }

val CleanTextSecondary: Color
    get() = when (currentAppTheme) {
        AppTheme.POCKET_DARK -> Color(0xFFA1A1AA)
        AppTheme.POCKET_LIGHT -> Color(0xFF718096)
        AppTheme.COSMIC_NAVY -> Color(0xFF8A99AD)
        AppTheme.FOREST_WARM -> Color(0xFF8FA19B)
        AppTheme.AMOLED_BLACK -> Color(0xFFAAAAAA)
    }

val CleanSurface: Color
    get() = when (currentAppTheme) {
        AppTheme.POCKET_DARK -> Color(0xFF1B1B1F)
        AppTheme.POCKET_LIGHT -> Color(0xFFFFFFFF)
        AppTheme.COSMIC_NAVY -> Color(0xFF14224A)
        AppTheme.FOREST_WARM -> Color(0xFF172C26)
        AppTheme.AMOLED_BLACK -> Color(0xFF121212)
    }

val CleanOutline: Color
    get() = when (currentAppTheme) {
        AppTheme.POCKET_DARK -> Color(0xFF2C2C30)
        AppTheme.POCKET_LIGHT -> Color(0xFFE2E8F0)
        AppTheme.COSMIC_NAVY -> Color(0xFF1E2D5A)
        AppTheme.FOREST_WARM -> Color(0xFF1F352E)
        AppTheme.AMOLED_BLACK -> Color(0xFF222222)
    }

val CleanLiveRed = Color(0xFFEF4444)

val CleanPurpleContainer: Color
    get() = when (currentAppTheme) {
        AppTheme.POCKET_DARK -> Color(0xFF241820)
        AppTheme.POCKET_LIGHT -> Color(0xFFFFF0F1)
        AppTheme.COSMIC_NAVY -> Color(0xFF0F1E36)
        AppTheme.FOREST_WARM -> Color(0xFF122E25)
        AppTheme.AMOLED_BLACK -> Color(0xFF161012)
    }

val CleanGold = Color(0xFFFFB300)

