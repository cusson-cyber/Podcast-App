package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastEpisode
import com.example.data.repository.ChannelStorageBreakdown
import com.example.data.repository.DownloadManager
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

@Composable
internal fun EmptyOfflineDownloadsCard() {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CleanBackground,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Default.CloudDone, contentDescription = null, tint = CleanTextSecondary, modifier = Modifier.size(32.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Nenhum episódio armazenado offline",
                fontWeight = FontWeight.SemiBold,
                color = CleanTextPrimary,
                fontSize = 14.sp
            )
            Text(
                text = "Os downloads aparecem aqui organizados por canal.",
                color = CleanTextSecondary,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
internal fun ChannelStorageBreakdownCard(
    breakdown: ChannelStorageBreakdown,
    completedIds: Set<String>,
    onDeleteChannel: () -> Unit,
    onDeleteEpisode: (PodcastEpisode) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CleanBackground,
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.14f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Recolher canal" else "Expandir canal",
                    tint = CleanTextSecondary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = breakdown.channelName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = CleanTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${breakdown.episodeCount} episódio(s) · ${DownloadManager.formatStorageSize(breakdown.totalBytes)}",
                        fontSize = 12.sp,
                        color = CleanTextSecondary
                    )
                }
                IconButton(
                    onClick = onDeleteChannel,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Remover downloads de ${breakdown.channelName}",
                        tint = CleanLiveRed
                    )
                }
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(color = CleanOutline.copy(alpha = 0.12f))
                Spacer(modifier = Modifier.height(6.dp))
                breakdown.episodes.forEach { item ->
                    val isDone = item.episode.isListened || item.episode.id in completedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.episode.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = CleanTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = DownloadManager.formatStorageSize(item.sizeBytes),
                                    fontSize = 11.sp,
                                    color = CleanTextSecondary
                                )
                                if (isDone) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = CleanPrimary.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = "Concluído",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = CleanPrimary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                        IconButton(
                            onClick = { onDeleteEpisode(item.episode) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Eliminar ${item.episode.title}",
                                tint = CleanTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ConfirmClearAllDownloadsDialog(
    episodeCount: Int,
    formattedUsed: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Limpar todos os downloads?", fontWeight = FontWeight.Bold, color = CleanTextPrimary) },
        text = {
            Text(
                "Isto remove os $episodeCount episódio(s) locais ($formattedUsed) e sincroniza a remoção com a nuvem.",
                color = CleanTextSecondary,
                fontSize = 13.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = CleanLiveRed),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Limpar Tudo", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancelar", color = CleanTextSecondary)
            }
        },
        containerColor = CleanSurface
    )
}
