package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SmartFolderPrefsHelper
import com.example.data.SmartFolderSnapshot
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SmartFolderOptionsSheet(
    snapshot: SmartFolderSnapshot,
    canMoveBefore: Boolean,
    canMoveAfter: Boolean,
    onDismiss: () -> Unit,
    onOpenDetails: () -> Unit,
    onPlayAll: () -> Unit,
    onEnqueueUnplayed: () -> Unit,
    onDownloadNext: () -> Unit,
    onSelectColor: (String) -> Unit,
    onSelectIcon: (String) -> Unit,
    onTogglePin: () -> Unit,
    onToggleBadge: () -> Unit,
    onMoveBefore: () -> Unit,
    onMoveAfter: () -> Unit,
    onEditOrManagePodcasts: () -> Unit,
    onDeleteFolder: () -> Unit
) {
    val accent = snapshot.accentColor
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CleanSurface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = CleanOutline.copy(alpha = 0.35f)) },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .testTag("smart_folder_options_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accent.copy(alpha = 0.14f),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(snapshot.icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = snapshot.folder.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = CleanTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val durText = SmartFolderPrefsHelper.formatDurationSummary(snapshot.remainingDurationMs)
                    Text(
                        text = "${snapshot.unplayedCount} por ouvir · $durText",
                        style = MaterialTheme.typography.bodySmall,
                        color = CleanTextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SheetQuickActionPill(
                    label = "Ouvir",
                    icon = Icons.Filled.PlayArrow,
                    tint = accent,
                    modifier = Modifier.weight(1f),
                    onClick = { onPlayAll(); onDismiss() }
                )
                SheetQuickActionPill(
                    label = "Fila",
                    icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                    tint = CleanTextPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = { onEnqueueUnplayed(); onDismiss() }
                )
                SheetQuickActionPill(
                    label = "Offline",
                    icon = Icons.Filled.Download,
                    tint = CleanTextPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = { onDownloadNext(); onDismiss() }
                )
                SheetQuickActionPill(
                    label = "Abrir",
                    icon = Icons.Filled.FolderOpen,
                    tint = CleanPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = { onDismiss(); onOpenDetails() }
                )
            }

            Text(
                text = "Cor da pasta",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = CleanTextSecondary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SmartFolderPrefsHelper.colorPalette.forEach { option ->
                    val selected = snapshot.customization.colorKey == option.key
                    val checkTint = if (option.accent.luminance() > 0.55f) Color(0xFF111827) else Color.White
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { onSelectColor(option.key) }
                            .testTag("folder_color_${option.key}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(option.accent)
                                .border(
                                    width = if (selected) 2.5.dp else 0.dp,
                                    color = if (selected) CleanTextPrimary else Color.Transparent,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(Icons.Filled.Check, contentDescription = option.label, tint = checkTint, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            Text(
                text = "Ícone da pasta",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = CleanTextSecondary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SmartFolderPrefsHelper.iconPalette.forEach { option ->
                    val selected = snapshot.customization.iconKey == option.key
                    Surface(
                        onClick = { onSelectIcon(option.key) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) accent.copy(alpha = 0.16f) else CleanOutline.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, if (selected) accent else Color.Transparent),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("folder_icon_${option.key}")
                    ) {
                        Box(modifier = Modifier.padding(12.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = option.icon,
                                contentDescription = option.label,
                                tint = if (selected) accent else CleanTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = CleanOutline.copy(alpha = 0.18f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable { onTogglePin() }
                    .padding(vertical = 4.dp)
                    .testTag("folder_pin_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.PushPin, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Fixar no topo", color = CleanTextPrimary, fontWeight = FontWeight.SemiBold)
                }
                Switch(checked = snapshot.customization.isPinned, onCheckedChange = { onTogglePin() })
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable { onToggleBadge() }
                    .padding(vertical = 4.dp)
                    .testTag("folder_badge_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Mostrar contagem por ouvir", color = CleanTextPrimary, fontWeight = FontWeight.SemiBold)
                    Text("Estilo Pocket Casts no canto da capa", fontSize = 11.sp, color = CleanTextSecondary)
                }
                Switch(checked = snapshot.customization.showUnplayedBadge, onCheckedChange = { onToggleBadge() })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onMoveBefore,
                    enabled = canMoveBefore,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Mover antes", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onMoveAfter,
                    enabled = canMoveAfter,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Mover depois", fontSize = 12.sp)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onDismiss(); onEditOrManagePodcasts() },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("folder_manage_action_btn"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (snapshot.isDynamic) "Editar Regras" else "Gerir Podcasts",
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = { onDismiss(); onDeleteFolder() },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("folder_delete_action_btn"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CleanLiveRed.copy(alpha = 0.4f))
                ) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Apagar pasta", tint = CleanLiveRed, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SheetQuickActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = tint.copy(alpha = 0.1f),
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(3.dp))
            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tint, maxLines = 1)
        }
    }
}
