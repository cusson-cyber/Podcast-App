package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.repository.DownloadManager
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.viewmodel.CastViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageManagerSheet(
    viewModel: CastViewModel,
    onDismiss: () -> Unit
) {
    val storageStats by viewModel.downloadStorageStats.collectAsStateWithLifecycle()
    val autoDownloadSubscribed by viewModel.autoDownloadSubscribed.collectAsStateWithLifecycle()
    val maxPerChannel by viewModel.maxDownloadsPerChannel.collectAsStateWithLifecycle()
    val autoDeleteCompleted by viewModel.autoDeleteCompletedDownloads.collectAsStateWithLifecycle()
    val storageLimitMb by viewModel.storageLimitMB.collectAsStateWithLifecycle()
    val completedEpisodeIds by viewModel.completedEpisodeIds.collectAsStateWithLifecycle()
    val isManagingAutoDownloads by viewModel.isManagingAutoDownloads.collectAsStateWithLifecycle()

    var confirmClearAll by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshDownloadStorageStats()
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val usedMb = storageStats.totalBytes / (1024f * 1024f)
    val limitFraction = if (storageLimitMb > 0) (usedMb / storageLimitMb.toFloat()).coerceIn(0f, 1f) else 0f
    val formattedUsed = DownloadManager.formatStorageSize(storageStats.totalBytes)
    val limitLabel = when (storageLimitMb) {
        0 -> "Sem limite"
        in 1000..Int.MAX_VALUE -> {
            val gb = storageLimitMb / 1000f
            if (gb == gb.toInt().toFloat()) "${gb.toInt()} GB" else String.format(Locale.US, "%.1f GB", gb)
        }
        else -> "$storageLimitMb MB"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CleanSurface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = CleanOutline.copy(alpha = 0.4f)) }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Gestor de Armazenamento",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = CleanTextPrimary
                        )
                        Text(
                            text = "Downloads automáticos, limites por canal e limpeza",
                            fontSize = 12.sp,
                            color = CleanTextSecondary
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("storage_sheet_close_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar gestor", tint = CleanTextSecondary)
                    }
                }
            }

            item {
                StorageUsageSummaryCard(
                    storageStats = storageStats,
                    formattedUsed = formattedUsed,
                    limitLabel = limitLabel,
                    storageLimitMb = storageLimitMb,
                    limitFraction = limitFraction,
                    onRunSmartCleanup = { viewModel.runSmartStorageCleanup(showToast = true) },
                    onClearCompleted = { viewModel.clearCompletedDownloads() },
                    onRequestClearAll = { confirmClearAll = true }
                )
            }

            item {
                Text(
                    text = "AUTO-DOWNLOAD E LIMPEZA INTELIGENTE",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = CleanTextSecondary,
                    letterSpacing = 0.8.sp
                )
            }

            item {
                AutoDownloadRulesCard(
                    autoDownloadSubscribed = autoDownloadSubscribed,
                    isManagingAutoDownloads = isManagingAutoDownloads,
                    autoDeleteCompleted = autoDeleteCompleted,
                    maxPerChannel = maxPerChannel,
                    storageLimitMb = storageLimitMb,
                    onAutoDownloadChange = { viewModel.updateAutoDownloadSubscribed(it) },
                    onRunAutoDownloadNow = { viewModel.runAutoDownloadForSubscribedChannels(showToast = true) },
                    onAutoDeleteChange = { viewModel.updateAutoDeleteCompletedDownloads(it) },
                    onMaxPerChannelChange = { viewModel.updateMaxDownloadsPerChannel(it) },
                    onStorageLimitChange = { viewModel.setStorageLimitMB(it) }
                )
            }

            item {
                Text(
                    text = "ESPAÇO POR CANAL (${storageStats.channelBreakdowns.size})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = CleanTextSecondary,
                    letterSpacing = 0.8.sp
                )
            }

            if (storageStats.channelBreakdowns.isEmpty()) {
                item {
                    EmptyOfflineDownloadsCard()
                }
            } else {
                items(storageStats.channelBreakdowns, key = { it.channelKey }) { breakdown ->
                    ChannelStorageBreakdownCard(
                        breakdown = breakdown,
                        completedIds = completedEpisodeIds,
                        onDeleteChannel = { viewModel.deleteChannelDownloads(breakdown.channelKey) },
                        onDeleteEpisode = { viewModel.deleteSingleDownload(it) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (confirmClearAll) {
        ConfirmClearAllDownloadsDialog(
            episodeCount = storageStats.episodeCount,
            formattedUsed = formattedUsed,
            onConfirm = {
                viewModel.clearAllOfflineEpisodes()
                confirmClearAll = false
            },
            onDismiss = { confirmClearAll = false }
        )
    }
}
