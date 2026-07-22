package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme =
  darkColorScheme(
    primary = Purple80,
    secondary = PurpleGrey80,
    tertiary = Pink80,
    background = Color(0xFF121212),
    surface = Color(0xFF1E1E1E)
  )

private val LightColorScheme =
  lightColorScheme(
    primary = CleanPrimary,
    secondary = CleanSecondary,
    background = CleanBackground,
    surface = CleanSurface,
    onPrimary = Color.White,
    onSecondary = CleanTextPrimary,
    onBackground = CleanTextPrimary,
    onSurface = CleanTextPrimary,
    outline = CleanOutline
  )

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = false,
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme = lightColorScheme(
    primary = CleanPrimary,
    secondary = CleanSecondary,
    background = CleanBackground,
    surface = CleanSurface,
    onPrimary = Color.White,
    onSecondary = CleanTextPrimary,
    onBackground = CleanTextPrimary,
    onSurface = CleanTextPrimary,
    outline = CleanOutline
  )

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
