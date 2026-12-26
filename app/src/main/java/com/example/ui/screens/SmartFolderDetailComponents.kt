package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastChannel
import com.example.ui.components.PodcastCoverImage
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

@Composable
internal fun SmartFolderDetailActionBar(
    accentColor: Color,
    onAccentColor: Color,
    isDynamic: Boolean,
    onPlayAll: () -> Unit,
    onEnqueue: () -> Unit,
    onDownloadNext: () -> Unit,
    onManage: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            onClick = onPlayAll,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 50.dp)
                .testTag("folder_detail_play_all_btn"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = onAccentColor)
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Ouvir Tudo", fontWeight = FontWeight.Bold)
        }

        FilledTonalIconButton(
            onClick = onEnqueue,
            modifier = Modifier
                .size(50.dp)
                .testTag("folder_detail_queue_btn"),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "Adicionar à fila")
        }

        FilledTonalIconButton(
            onClick = onDownloadNext,
            modifier = Modifier
                .size(50.dp)
                .testTag("folder_detail_download_btn"),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Filled.Download, contentDescription = "Transferir próximos")
        }

        FilledTonalIconButton(
            onClick = onManage,
            modifier = Modifier
                .size(50.dp)
                .testTag("folder_detail_manage_btn"),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(
                Icons.Filled.Tune,
                contentDescription = if (isDynamic) "Editar regras" else "Gerir podcasts"
            )
        }
    }
}

@Composable
internal fun FolderDetailPodcastRow(
    podcast: PodcastChannel,
    accentColor: Color,
    unplayedCount: Int,
    progress: Float,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = CleanSurface,
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PodcastCoverImage(
                imageUrl = podcast.displayImageUrl,
                contentDescription = podcast.title,
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop,
                fallbackTitle = podcast.title
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = podcast.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CleanTextPrimary,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee()
                )
                Text(
                    text = podcast.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = CleanTextSecondary,
                    maxLines = 1
                )
                Spacer(Modifier.height(5.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = accentColor,
                    trackColor = CleanOutline.copy(alpha = 0.25f)
                )
            }
            if (unplayedCount > 0) {
                Spacer(Modifier.width(8.dp))
                Surface(shape = RoundedCornerShape(999.dp), color = accentColor.copy(alpha = 0.14f)) {
                    Text(
                        text = "$unplayedCount",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Close, contentDescription = "Remover da pasta", tint = CleanTextSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
internal fun RenameFolderAlertDialog(
    initialTitle: String,
    initialDescription: String,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var editTitle by remember(initialTitle) { mutableStateOf(initialTitle) }
    var editDesc by remember(initialDescription) { mutableStateOf(initialDescription) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CleanSurface,
        title = { Text("Editar Pasta", fontWeight = FontWeight.Bold, color = CleanTextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = editTitle,
                    onValueChange = { editTitle = it },
                    label = { Text("Nome") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = editDesc,
                    onValueChange = { editDesc = it },
                    label = { Text("Descrição") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (editTitle.isNotBlank()) onSave(editTitle.trim(), editDesc.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary)
            ) {
                Text("Guardar", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = CleanTextSecondary) }
        }
    )
}
