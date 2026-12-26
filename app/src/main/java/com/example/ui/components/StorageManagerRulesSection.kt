package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.DownloadManager
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StorageUsageSummaryCard(
    storageStats: DownloadManager.DownloadStorageStats,
    formattedUsed: String,
    limitLabel: String,
    storageLimitMb: Int,
    limitFraction: Float,
    onRunSmartCleanup: () -> Unit,
    onClearCompleted: () -> Unit,
    onRequestClearAll: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CleanBackground,
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.16f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("storage_usage_summary_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(CleanPrimary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Storage,
                            contentDescription = null,
                            tint = CleanPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = formattedUsed,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 22.sp,
                            color = CleanTextPrimary
                        )
                        Text(
                            text = "${storageStats.episodeCount} episódio(s) guardado(s)",
                            fontSize = 12.sp,
                            color = CleanTextSecondary
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CleanPrimary.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "Limite: $limitLabel",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CleanPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (storageLimitMb > 0) {
                Spacer(modifier = Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { limitFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (limitFraction >= 0.9f) CleanLiveRed else CleanPrimary,
                    trackColor = CleanOutline.copy(alpha = 0.18f)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onRunSmartCleanup,
                    enabled = storageStats.episodeCount > 0,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("storage_apply_rules_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CleanPrimary.copy(alpha = 0.5f))
                ) {
                    Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp), tint = CleanPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Aplicar Regras", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = CleanPrimary)
                }

                if (storageStats.completedDownloadedCount > 0) {
                    OutlinedButton(
                        onClick = onClearCompleted,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("storage_clear_completed_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.35f))
                    ) {
                        Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp), tint = CleanTextPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "Limpar Concluídos (${storageStats.completedDownloadedCount})",
                            fontSize = 12.sp,
                            color = CleanTextPrimary
                        )
                    }
                }

                if (storageStats.episodeCount > 0 || storageStats.totalBytes > 0L) {
                    OutlinedButton(
                        onClick = onRequestClearAll,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("storage_clear_all_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CleanLiveRed.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp), tint = CleanLiveRed)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Limpar Tudo", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = CleanLiveRed)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AutoDownloadRulesCard(
    autoDownloadSubscribed: Boolean,
    isManagingAutoDownloads: Boolean,
    autoDeleteCompleted: Boolean,
    maxPerChannel: Int,
    storageLimitMb: Int,
    onAutoDownloadChange: (Boolean) -> Unit,
    onRunAutoDownloadNow: () -> Unit,
    onAutoDeleteChange: (Boolean) -> Unit,
    onMaxPerChannelChange: (Int) -> Unit,
    onStorageLimitChange: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CleanBackground,
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.16f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.DownloadForOffline, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Download de Subscritos", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = CleanTextPrimary)
                    Text(
                        "Baixa automaticamente os episódios mais recentes dos seus canais.",
                        fontSize = 11.sp,
                        color = CleanTextSecondary,
                        lineHeight = 15.sp
                    )
                }
                if (isManagingAutoDownloads) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(18.dp),
                        strokeWidth = 2.dp,
                        color = CleanPrimary
                    )
                }
                Switch(
                    checked = autoDownloadSubscribed,
                    onCheckedChange = onAutoDownloadChange,
                    modifier = Modifier.testTag("storage_auto_download_switch"),
                    colors = SwitchDefaults.colors(checkedTrackColor = CleanPrimary)
                )
            }

            if (autoDownloadSubscribed) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onRunAutoDownloadNow,
                    enabled = !isManagingAutoDownloads,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("storage_sync_autodownload_now_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp), tint = CleanPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Verificar e Baixar Novos Episódios", fontSize = 13.sp, color = CleanPrimary)
                }
            }

            HorizontalDivider(
                color = CleanOutline.copy(alpha = 0.14f),
                modifier = Modifier.padding(vertical = 12.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.AutoDelete, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Eliminar Concluídos", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = CleanTextPrimary)
                    Text(
                        "Remove automaticamente o ficheiro de áudio quando terminar de ouvir um episódio.",
                        fontSize = 11.sp,
                        color = CleanTextSecondary,
                        lineHeight = 15.sp
                    )
                }
                Switch(
                    checked = autoDeleteCompleted,
                    onCheckedChange = onAutoDeleteChange,
                    modifier = Modifier.testTag("storage_auto_delete_completed_switch"),
                    colors = SwitchDefaults.colors(checkedTrackColor = CleanPrimary)
                )
            }

            HorizontalDivider(
                color = CleanOutline.copy(alpha = 0.14f),
                modifier = Modifier.padding(vertical = 12.dp)
            )

            Text(
                text = "Manter por canal",
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = CleanTextPrimary
            )
            Text(
                text = "Define quantos downloads recentes cada podcast pode manter antes de limpar os mais antigos.",
                fontSize = 11.sp,
                color = CleanTextSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            val perChannelOptions = listOf(1 to "Último 1", 3 to "Últimos 3", 5 to "Últimos 5", 10 to "Últimos 10", 0 to "Sem limite")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                perChannelOptions.forEach { (limitVal, label) ->
                    val selected = maxPerChannel == limitVal
                    FilterChip(
                        selected = selected,
                        onClick = { onMaxPerChannelChange(limitVal) },
                        label = { Text(label, fontSize = 12.sp) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("storage_per_channel_chip_$limitVal"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CleanPrimary,
                            selectedLabelColor = Color.White,
                            containerColor = CleanSurface,
                            labelColor = CleanTextPrimary
                        )
                    )
                }
            }

            HorizontalDivider(
                color = CleanOutline.copy(alpha = 0.14f),
                modifier = Modifier.padding(vertical = 12.dp)
            )

            Text(
                text = "Limite máximo no dispositivo",
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = CleanTextPrimary
            )
            Text(
                text = "Quando o total ultrapassar este limite, os downloads mais antigos são removidos primeiro.",
                fontSize = 11.sp,
                color = CleanTextSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            val storageCapOptions = listOf(500 to "500 MB", 1000 to "1 GB", 2000 to "2 GB", 5000 to "5 GB", 0 to "Sem limite")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                storageCapOptions.forEach { (limitMb, label) ->
                    val selected = storageLimitMb == limitMb
                    FilterChip(
                        selected = selected,
                        onClick = { onStorageLimitChange(limitMb) },
                        label = { Text(label, fontSize = 12.sp) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("storage_limit_chip_$limitMb"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CleanPrimary,
                            selectedLabelColor = Color.White,
                            containerColor = CleanSurface,
                            labelColor = CleanTextPrimary
                        )
                    )
                }
            }
        }
    }
}
