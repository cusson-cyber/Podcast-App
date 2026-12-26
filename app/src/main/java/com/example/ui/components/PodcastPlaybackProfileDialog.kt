package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.NewEpisodeRouting
import com.example.data.database.PodcastPlaybackProfileEntity
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PodcastPlaybackProfileDialog(
    podcastTitle: String,
    existingProfile: PodcastPlaybackProfileEntity?,
    defaultSpeed: Float,
    defaultSkipIntroMs: Long,
    defaultSkipOutroMs: Long,
    onSave: (speed: Float, skipIntroMs: Long, skipOutroMs: Long) -> Unit,
    onResetToGlobal: () -> Unit,
    onDismiss: () -> Unit,
    pendingInboxCount: Int = 0,
    onSaveWithAutomation: ((speed: Float, skipIntroMs: Long, skipOutroMs: Long, routing: NewEpisodeRouting, autoArchive: Boolean, applyToPending: Boolean) -> Unit)? = null
) {
    var selectedSpeed by remember(existingProfile, defaultSpeed) {
        mutableFloatStateOf(existingProfile?.playbackSpeed ?: defaultSpeed)
    }
    var selectedIntroMs by remember(existingProfile, defaultSkipIntroMs) {
        mutableLongStateOf(existingProfile?.skipIntroMs ?: defaultSkipIntroMs)
    }
    var selectedOutroMs by remember(existingProfile, defaultSkipOutroMs) {
        mutableLongStateOf(existingProfile?.skipOutroMs ?: defaultSkipOutroMs)
    }
    var selectedRouting by remember(existingProfile) {
        mutableStateOf(NewEpisodeRouting.fromStorage(existingProfile?.newEpisodeRouting))
    }
    var autoArchiveEnabled by remember(existingProfile) {
        mutableStateOf(existingProfile?.autoArchiveOnComplete ?: false)
    }
    var applyToPending by remember(existingProfile, pendingInboxCount) {
        mutableStateOf(false)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CleanSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, tint = CleanPrimary)
                    Column {
                        Text(
                            text = "Perfil do Podcast",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = CleanTextPrimary
                        )
                        Text(
                            text = podcastTitle.ifBlank { "Canal selecionado" },
                            fontSize = 12.sp,
                            color = CleanTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Fechar", tint = CleanTextSecondary)
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = CleanPrimary.copy(alpha = 0.08f),
                border = BorderStroke(0.5.dp, CleanPrimary.copy(alpha = 0.25f))
            ) {
                Text(
                    text = if (existingProfile != null) {
                        "Perfil personalizado ativo — substitui velocidade, saltos e triagem apenas neste programa."
                    } else {
                        "A usar definições globais. Personaliza abaixo para este programa."
                    },
                    fontSize = 12.sp,
                    color = CleanTextSecondary,
                    modifier = Modifier.padding(12.dp)
                )
            }

            Text("Velocidade preferida", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CleanTextPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0.8f, 1.0f, 1.1f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { speed ->
                    val selected = kotlin.math.abs(selectedSpeed - speed) < 0.02f
                    FilterChip(
                        selected = selected,
                        onClick = { selectedSpeed = speed },
                        label = { Text("${speed}×", fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CleanPrimary.copy(alpha = 0.16f),
                            selectedLabelColor = CleanPrimary
                        )
                    )
                }
            }

            Text("Saltar introdução", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CleanTextPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0L, 10_000L, 20_000L, 30_000L, 45_000L, 60_000L).forEach { ms ->
                    val label = if (ms == 0L) "Desligado" else "${ms / 1000}s"
                    FilterChip(
                        selected = selectedIntroMs == ms,
                        onClick = { selectedIntroMs = ms },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CleanPrimary.copy(alpha = 0.16f),
                            selectedLabelColor = CleanPrimary
                        )
                    )
                }
            }

            Text("Saltar encerramento (Outro)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CleanTextPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0L, 15_000L, 30_000L, 45_000L, 60_000L).forEach { ms ->
                    val label = if (ms == 0L) "Desligado" else "${ms / 1000}s"
                    FilterChip(
                        selected = selectedOutroMs == ms,
                        onClick = { selectedOutroMs = ms },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CleanPrimary.copy(alpha = 0.16f),
                            selectedLabelColor = CleanPrimary
                        )
                    )
                }
            }

            HorizontalDivider(color = CleanOutline.copy(alpha = 0.14f))

            Text("Novos episódios", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CleanTextPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NewEpisodeRouting.entries.forEach { option ->
                    val selected = selectedRouting == option
                    FilterChip(
                        selected = selected,
                        onClick = { selectedRouting = option },
                        label = { Text(option.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("profile_routing_${option.storageValue.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CleanPrimary.copy(alpha = 0.16f),
                            selectedLabelColor = CleanPrimary
                        )
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Arquivar automaticamente ao terminar",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CleanTextPrimary
                    )
                    Text(
                        text = "Move episódios concluídos deste canal para Arquivados.",
                        fontSize = 11.sp,
                        color = CleanTextSecondary
                    )
                }
                Switch(
                    checked = autoArchiveEnabled,
                    onCheckedChange = { autoArchiveEnabled = it },
                    modifier = Modifier.testTag("profile_auto_archive_switch"),
                    colors = SwitchDefaults.colors(checkedTrackColor = CleanPrimary)
                )
            }

            if (pendingInboxCount > 0 && selectedRouting != NewEpisodeRouting.INBOX && onSaveWithAutomation != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Aplicar também aos $pendingInboxCount pendentes na Caixa de Entrada",
                        fontSize = 12.sp,
                        color = CleanTextPrimary,
                        modifier = Modifier.weight(1f).padding(end = 12.dp)
                    )
                    Switch(
                        checked = applyToPending,
                        onCheckedChange = { applyToPending = it },
                        modifier = Modifier.testTag("profile_apply_pending_switch"),
                        colors = SwitchDefaults.colors(checkedTrackColor = CleanPrimary)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (existingProfile != null) {
                    OutlinedButton(
                        onClick = {
                            onResetToGlobal()
                            onDismiss()
                        },
                        border = BorderStroke(1.dp, CleanOutline),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("profile_reset_button")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Usar Global", color = CleanTextPrimary)
                    }
                }
                Button(
                    onClick = {
                        if (onSaveWithAutomation != null) {
                            onSaveWithAutomation(
                                selectedSpeed,
                                selectedIntroMs,
                                selectedOutroMs,
                                selectedRouting,
                                autoArchiveEnabled,
                                applyToPending
                            )
                        } else {
                            onSave(selectedSpeed, selectedIntroMs, selectedOutroMs)
                        }
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CleanPrimary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("profile_save_button")
                ) {
                    Text("Guardar Perfil", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
