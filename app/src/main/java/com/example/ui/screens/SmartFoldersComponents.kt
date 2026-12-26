package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SmartFolderPrefsHelper
import com.example.data.SmartFolderSnapshot
import com.example.data.database.PodcastChannel
import com.example.ui.components.PodcastCoverImage
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

@Composable
internal fun FolderMosaicCover(
    previewPodcasts: List<PodcastChannel>,
    accentColor: Color,
    folderIcon: androidx.compose.ui.graphics.vector.ImageVector,
    isPinned: Boolean = false,
    unplayedCount: Int = 0,
    showUnplayedBadge: Boolean = true,
    hasNew: Boolean = false,
    cornerRadius: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    val badgeTextColor = if (accentColor.luminance() > 0.55f) Color(0xFF111827) else Color.White
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.22f),
                        accentColor.copy(alpha = 0.08f)
                    )
                )
            )
            .border(1.dp, accentColor.copy(alpha = 0.28f), RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        if (previewPodcasts.isEmpty()) {
            Icon(
                imageVector = folderIcon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(38.dp)
            )
        } else {
            val tiles = previewPodcasts.take(4)
            if (tiles.size == 1) {
                PodcastCoverImage(
                    imageUrl = tiles[0].displayImageUrl,
                    contentDescription = tiles[0].title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    fallbackTitle = tiles[0].title
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(1.5.dp)
                ) {
                    val rows = if (tiles.size > 2) 2 else 1
                    for (r in 0 until rows) {
                        Row(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(1.5.dp)
                        ) {
                            for (c in 0 until 2) {
                                val idx = r * 2 + c
                                if (idx < tiles.size) {
                                    PodcastCoverImage(
                                        imageUrl = tiles[idx].displayImageUrl,
                                        contentDescription = tiles[idx].title,
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                        contentScale = ContentScale.Crop,
                                        fallbackTitle = tiles[idx].title
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .background(accentColor.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = folderIcon,
                                            contentDescription = null,
                                            tint = accentColor.copy(alpha = 0.7f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isPinned) {
            Surface(
                shape = CircleShape,
                color = CleanSurface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.PushPin,
                    contentDescription = "Pasta fixada",
                    tint = accentColor,
                    modifier = Modifier
                        .padding(4.dp)
                        .size(12.dp)
                )
            }
        } else {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = CleanSurface.copy(alpha = 0.9f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
            ) {
                Icon(
                    imageVector = folderIcon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier
                        .padding(4.dp)
                        .size(13.dp)
                )
            }
        }

        if (showUnplayedBadge && unplayedCount > 0) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = accentColor,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (hasNew) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(badgeTextColor)
                        )
                    }
                    Text(
                        text = if (unplayedCount > 99) "99+" else unplayedCount.toString(),
                        color = badgeTextColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SmartFolderGridCard(
    snapshot: SmartFolderSnapshot,
    onClick: () -> Unit,
    onPlayAll: () -> Unit,
    onOpenOptions: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val accent = snapshot.accentColor
    val subtitle = buildFolderSubtitle(snapshot)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = CleanSurface,
        border = BorderStroke(
            width = if (snapshot.customization.isPinned) 1.5.dp else 1.dp,
            color = if (snapshot.customization.isPinned) accent.copy(alpha = 0.55f) else CleanOutline.copy(alpha = 0.28f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onOpenOptions()
                }
            )
            .testTag("smart_folder_card_${snapshot.folder.id}")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            FolderMosaicCover(
                previewPodcasts = snapshot.previewPodcasts,
                accentColor = accent,
                folderIcon = snapshot.icon,
                isPinned = snapshot.customization.isPinned,
                unplayedCount = snapshot.unplayedCount,
                showUnplayedBadge = snapshot.customization.showUnplayedBadge,
                hasNew = snapshot.hasNew,
                cornerRadius = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            )

            Spacer(Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = snapshot.folder.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = CleanTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (snapshot.isDynamic) accent else CleanTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            LinearProgressIndicator(
                progress = { snapshot.overallProgress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = accent,
                trackColor = CleanOutline.copy(alpha = 0.25f)
            )

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val timeLabel = if (snapshot.remainingDurationMs > 0L) {
                    SmartFolderPrefsHelper.formatDurationSummary(snapshot.remainingDurationMs)
                } else {
                    if (snapshot.isDynamic) "Regras IA" else "Coleção"
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accent.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = timeLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onPlayAll,
                        modifier = Modifier.testTag("smart_folder_play_${snapshot.folder.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Ouvir pasta ${snapshot.folder.title}",
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenOptions,
                        modifier = Modifier.testTag("smart_folder_more_${snapshot.folder.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Opções da pasta ${snapshot.folder.title}",
                            tint = CleanTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SmartFolderListRow(
    snapshot: SmartFolderSnapshot,
    onClick: () -> Unit,
    onPlayAll: () -> Unit,
    onOpenOptions: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val accent = snapshot.accentColor
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = CleanSurface,
        border = BorderStroke(
            width = if (snapshot.customization.isPinned) 1.5.dp else 1.dp,
            color = if (snapshot.customization.isPinned) accent.copy(alpha = 0.55f) else CleanOutline.copy(alpha = 0.25f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onOpenOptions()
                }
            )
            .testTag("smart_folder_row_${snapshot.folder.id}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FolderMosaicCover(
                previewPodcasts = snapshot.previewPodcasts,
                accentColor = accent,
                folderIcon = snapshot.icon,
                isPinned = snapshot.customization.isPinned,
                unplayedCount = snapshot.unplayedCount,
                showUnplayedBadge = snapshot.customization.showUnplayedBadge,
                hasNew = snapshot.hasNew,
                cornerRadius = 14.dp,
                modifier = Modifier.size(68.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = snapshot.folder.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = CleanTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = buildFolderSubtitle(snapshot),
                    style = MaterialTheme.typography.labelSmall,
                    color = CleanTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (snapshot.remainingDurationMs > 0L) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${SmartFolderPrefsHelper.formatDurationSummary(snapshot.remainingDurationMs)} por ouvir",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                }
            }
            IconButton(onClick = onPlayAll) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Ouvir tudo em ${snapshot.folder.title}",
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(onClick = onOpenOptions) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Personalizar ${snapshot.folder.title}",
                    tint = CleanTextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

internal fun buildFolderSubtitle(snapshot: SmartFolderSnapshot): String = when {
    snapshot.isDynamic -> "Dinâmica · ${snapshot.matchingEpisodes.size} ep."
    snapshot.podcasts.isEmpty() -> "Vazia · toque para adicionar"
    snapshot.unplayedCount > 0 -> "${snapshot.podcasts.size} podcasts · ${snapshot.unplayedCount} por ouvir"
    else -> "${snapshot.podcasts.size} podcasts"
}
