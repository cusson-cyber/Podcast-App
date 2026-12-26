package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SmartFolderPrefsHelper
import com.example.data.SmartFolderSnapshot
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun InlineFolderStripCard(
    snapshot: SmartFolderSnapshot,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val accent = snapshot.accentColor
    val badgeTextColor = if (accent.luminance() > 0.55f) Color(0xFF111827) else Color.White

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) accent.copy(alpha = 0.14f) else CleanSurface,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) accent else CleanOutline.copy(alpha = 0.28f)
        ),
        modifier = Modifier
            .width(152.dp)
            .defaultMinSize(minHeight = 64.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            )
            .testTag("podcasts_folder_chip_${snapshot.folder.id}")
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FolderMosaicCover(
                previewPodcasts = snapshot.previewPodcasts,
                accentColor = accent,
                folderIcon = snapshot.icon,
                isPinned = false,
                unplayedCount = 0,
                showUnplayedBadge = false,
                cornerRadius = 10.dp,
                modifier = Modifier.size(44.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (snapshot.customization.isPinned) {
                        Icon(
                            Icons.Filled.PushPin,
                            contentDescription = "Fixada",
                            tint = accent,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                    }
                    Text(
                        text = snapshot.folder.title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = CleanTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val info = if (snapshot.isDynamic) {
                        "${snapshot.matchingEpisodes.size} ep."
                    } else {
                        "${snapshot.podcasts.size} shows"
                    }
                    Text(
                        text = info,
                        fontSize = 10.sp,
                        color = CleanTextSecondary,
                        maxLines = 1
                    )
                    if (snapshot.customization.showUnplayedBadge && snapshot.unplayedCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(accent)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = snapshot.unplayedCount.toString(),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                color = badgeTextColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ActiveFolderFilterBanner(
    snapshot: SmartFolderSnapshot,
    onPlayAll: () -> Unit,
    onOpenDetails: () -> Unit,
    onClear: () -> Unit
) {
    val accent = snapshot.accentColor
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("podcasts_active_folder_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(snapshot.icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = snapshot.folder.title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = CleanTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${snapshot.unplayedCount} por ouvir · ${SmartFolderPrefsHelper.formatDurationSummary(snapshot.remainingDurationMs)}",
                    fontSize = 10.sp,
                    color = CleanTextSecondary,
                    maxLines = 1
                )
            }
            IconButton(onClick = onPlayAll) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Ouvir pasta", tint = accent, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onOpenDetails) {
                Icon(Icons.Filled.FolderOpen, contentDescription = "Abrir pasta", tint = CleanTextPrimary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onClear) {
                Icon(Icons.Filled.Close, contentDescription = "Limpar filtro de pasta", tint = CleanTextSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
internal fun StarterFolderActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = tint.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.25f)),
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CleanTextPrimary, maxLines = 1)
        }
    }
}
