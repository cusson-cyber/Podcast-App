package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.platform.LocalContext

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun MyApplicationTheme(
  content: @Composable () -> Unit,
) {
  // Update the global isSystemInDark to react to system theme changes
  isSystemInDark = androidx.compose.foundation.isSystemInDarkTheme()

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      view.context.findActivity()?.window?.let { window ->
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = resolvedTheme == AppTheme.LIGHT
      }
    }
  }

  // Create color schemes dynamically to ensure they react to currentAppTheme changes
  val colorScheme = when (resolvedTheme) {
    AppTheme.LIGHT -> lightColorScheme(
        primary = CleanPrimary,
        secondary = CleanSecondary,
        background = CleanBackground,
        surface = CleanSurface,
        onPrimary = Color.White,
        onSecondary = CleanTextPrimary,
        onBackground = CleanTextPrimary,
        onSurface = CleanTextPrimary,
        outline = CleanOutline,
        surfaceContainer = CleanSurface,
        onPrimaryContainer = CleanPrimary,
        primaryContainer = CleanPurpleContainer
    )
    else -> darkColorScheme(
        primary = CleanPrimary,
        secondary = CleanSecondary,
        background = CleanBackground,
        surface = CleanSurface,
        onPrimary = Color.White,
        onSecondary = CleanTextPrimary,
        onBackground = CleanTextPrimary,
        onSurface = CleanTextPrimary,
        outline = CleanOutline,
        surfaceContainer = CleanSurface,
        onPrimaryContainer = CleanPrimary,
        primaryContainer = CleanPurpleContainer
    )
  }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = Typography,
    content = content
  )
}

/**
 * Utility to get the system's dynamic color for the status bar separation.
 */
@Composable
fun getSystemDynamicColor(): Color {
    val context = LocalContext.current
    val isDark = androidx.compose.foundation.isSystemInDarkTheme()
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dynamicScheme = if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        // Using secondaryContainer for a subtle but distinct border
        dynamicScheme.secondaryContainer
    } else {
        // Fallback for older Android versions
        if (isDark) Color(0xFF1B1B1F) else Color(0xFFE2E8F0)
    }
}
