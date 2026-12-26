package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.Bookmark
import com.example.data.database.BookmarkHelper
import com.example.ui.components.AllBookmarksSheet
import com.example.ui.components.BookmarkEditorDialog
import com.example.ui.theme.AppTheme
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.currentAppTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ProfileSettingsBottomSheet(
    isDark: Boolean,
    cardColor: Color,
    onDismiss: () -> Unit,
    onThemeSelect: (AppTheme) -> Unit,
    onNavigateToSettings: () -> Unit,
    onRequestClearHistory: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (isDark) Color(0xFF0C0C16) else Color(0xFFFAFAF8),
        dragHandle = {
            Box(
                modifier = Modifier
                    .width(28.dp)
                    .height(3.dp)
                    .padding(top = 10.dp, bottom = 10.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (isDark) Color(0xFF1E1E28) else Color(0xFFE2DDD8))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                text = "Definições",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = if (isDark) Color(0xFFCCCCCC) else Color(0xFF333333),
                modifier = Modifier.padding(bottom = 16.dp)
            )

            // APPEARANCE
            Text(
                text = "APARÊNCIA",
                fontSize = 8.sp,
                letterSpacing = 1.sp,
                color = if (isDark) Color(0xFF555555) else Color(0xFFBBBBBB),
                modifier = Modifier.padding(bottom = 8.dp)
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AppTheme.entries.forEach { themeEnum ->
                    val name = when (themeEnum) {
                        AppTheme.SYSTEM -> "Sistema"
                        AppTheme.LIGHT -> "Claro"
                        AppTheme.DARK -> "Escuro"
                        AppTheme.COSMIC_NAVY -> "Cosmos"
                        AppTheme.FOREST_WARM -> "Floresta"
                        AppTheme.AMOLED_BLACK -> "AMOLED"
                        AppTheme.SUNSET_VIBE -> "Sunset"
                    }
                    val isSelected = currentAppTheme == themeEnum

                    Surface(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clickable {
                                onThemeSelect(themeEnum)
                                onDismiss()
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) CleanPrimary.copy(alpha = 0.12f) else cardColor,
                        border = BorderStroke(
                            0.5.dp,
                            if (isSelected) CleanPrimary.copy(alpha = 0.4f) else CleanOutline.copy(alpha = 0.15f)
                        )
                    ) {
                        Text(
                            text = name,
                            textAlign = TextAlign.Center,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) CleanPrimary else CleanTextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // PRIVACY
            Text(
                text = "PRIVACIDADE & DADOS",
                fontSize = 8.sp,
                letterSpacing = 1.sp,
                color = if (isDark) Color(0xFF555555) else Color(0xFFBBBBBB),
                modifier = Modifier.padding(bottom = 8.dp)
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = if (isDark) Color(0xFF111120) else Color.White,
                border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.1f))
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDismiss()
                                onNavigateToSettings()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(CleanPrimary.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Shield,
                                null,
                                modifier = Modifier.size(13.dp),
                                tint = CleanPrimary
                            )
                        }
                        Text(
                            text = "Dados de escuta",
                            modifier = Modifier.weight(1f),
                            fontSize = 10.sp,
                            color = CleanTextPrimary
                        )
                        Text(
                            text = "Partilhados",
                            fontSize = 9.sp,
                            color = CleanTextSecondary
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            null,
                            modifier = Modifier.size(10.dp),
                            tint = CleanOutline.copy(alpha = 0.4f)
                        )
                    }

                    HorizontalDivider(
                        color = CleanOutline.copy(alpha = 0.08f),
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(start = 46.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onRequestClearHistory)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(CleanPrimary.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                null,
                                modifier = Modifier.size(13.dp),
                                tint = CleanPrimary
                            )
                        }
                        Text(
                            text = "Apagar histórico de escuta",
                            modifier = Modifier.weight(1f),
                            fontSize = 10.sp,
                            color = CleanTextPrimary
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            null,
                            modifier = Modifier.size(10.dp),
                            tint = CleanOutline.copy(alpha = 0.4f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProfileClearHistoryDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Apagar histórico de escuta", fontWeight = FontWeight.Bold) },
        text = { Text("Esta ação limpa a lista de episódios ouvidos recentemente. Pretende continuar?") },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary)
            ) {
                Text("Apagar", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        },
        containerColor = CleanSurface
    )
}

@Composable
internal fun ProfileBookmarksOverlays(
    showAllBookmarksSheet: Boolean,
    editingBookmark: Bookmark?,
    bookmarks: List<Bookmark>,
    onDismissAll: () -> Unit,
    onPlayBookmark: (Bookmark) -> Unit,
    onStartEditBookmark: (Bookmark) -> Unit,
    onShareBookmark: (Bookmark) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit,
    onDismissEdit: () -> Unit,
    onSaveBookmarkNote: (Bookmark, String) -> Unit
) {
    if (showAllBookmarksSheet) {
        AllBookmarksSheet(
            bookmarks = bookmarks,
            onDismiss = onDismissAll,
            onPlayAtBookmark = { bookmark ->
                onPlayBookmark(bookmark)
                onDismissAll()
            },
            onEditBookmark = onStartEditBookmark,
            onShareBookmark = onShareBookmark,
            onDeleteBookmark = onDeleteBookmark
        )
    }

    editingBookmark?.let { targetBookmark ->
        BookmarkEditorDialog(
            initialTimestampMs = targetBookmark.timestampMs,
            initialNote = BookmarkHelper.effectiveNote(targetBookmark),
            episodeTitle = targetBookmark.episodeTitle,
            isEditing = true,
            onDismiss = onDismissEdit,
            onSave = { _, newNote ->
                onSaveBookmarkNote(targetBookmark, newNote)
            }
        )
    }
}
