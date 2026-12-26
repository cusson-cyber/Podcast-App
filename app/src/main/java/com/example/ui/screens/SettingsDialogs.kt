package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.ui.theme.AppTheme
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

internal fun themeDisplayName(theme: AppTheme?): String = when (theme) {
    AppTheme.SYSTEM, null -> "Automático (Sistema)"
    AppTheme.LIGHT -> "Claro"
    AppTheme.DARK -> "Escuro"
    AppTheme.COSMIC_NAVY -> "Cosmos Navy"
    AppTheme.FOREST_WARM -> "Floresta"
    AppTheme.AMOLED_BLACK -> "AMOLED Preto"
    AppTheme.SUNSET_VIBE -> "Sunset"
}

@Composable
internal fun SettingsThemeDialog(
    currentTheme: AppTheme?,
    onSelectTheme: (AppTheme) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Escolher Tema", fontWeight = FontWeight.Bold, color = CleanTextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AppTheme.entries.forEach { themeOption ->
                    val selected = (currentTheme ?: AppTheme.SYSTEM) == themeOption
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onSelectTheme(themeOption)
                                onDismiss()
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) CleanPrimary.copy(alpha = 0.14f) else CleanBackground,
                        border = BorderStroke(
                            1.dp,
                            if (selected) CleanPrimary else CleanOutline.copy(alpha = 0.25f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = themeDisplayName(themeOption),
                                color = if (selected) CleanPrimary else CleanTextPrimary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 14.sp
                            )
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar", color = CleanPrimary)
            }
        },
        containerColor = CleanSurface
    )
}

@Composable
internal fun SettingsVersionDialog(
    currentYear: Int,
    onCopyDetails: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sobre o LydraCast", fontWeight = FontWeight.Bold, color = CleanTextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Versão: ${BuildConfig.VERSION_NAME}", color = CleanTextPrimary, fontSize = 14.sp)
                Text("Build: ${BuildConfig.VERSION_CODE}", color = CleanTextSecondary, fontSize = 13.sp)
                Text("Identificador: ${BuildConfig.APPLICATION_ID}", color = CleanTextSecondary, fontSize = 12.sp)
                Text("© $currentYear LydraCast", color = CleanTextSecondary, fontSize = 12.sp)
            }
        },
        confirmButton = {
            Button(
                onClick = onCopyDetails,
                colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Copiar Detalhes", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar", color = CleanTextSecondary)
            }
        },
        containerColor = CleanSurface
    )
}
