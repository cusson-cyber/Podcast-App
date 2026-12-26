package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.EpisodeStudyExportPreferences
import com.example.data.repository.StudyExportFormat
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

@Composable
internal fun SettingsStudyExportSection() {
    val context = LocalContext.current
    var options by remember { mutableStateOf(EpisodeStudyExportPreferences.loadOptions(context)) }

    fun updateOptions(transform: (com.example.data.repository.StudyExportOptions) -> com.example.data.repository.StudyExportOptions) {
        val updated = transform(options)
        options = updated
        EpisodeStudyExportPreferences.saveOptions(context, updated)
    }

    SettingsSection(title = "ESTUDO E EXPORTAÇÃO") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Formato padrão de exportação",
                color = CleanTextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
            Text(
                text = "Pré-selecionado ao exportar notas de um episódio no ecrã de detalhes.",
                color = CleanTextSecondary,
                fontSize = 11.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudyExportFormat.entries.forEach { format ->
                    val selected = options.format == format
                    FilterChip(
                        selected = selected,
                        onClick = { updateOptions { it.copy(format = format) } },
                        label = {
                            Text(
                                text = format.label,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_export_format_${format.extension}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CleanPrimary.copy(alpha = 0.16f),
                            selectedLabelColor = CleanPrimary
                        )
                    )
                }
            }
            SettingsExportToggleRow("Incluir resumo e pontos-chave", options.includeSummary, "settings_export_summary") { v ->
                updateOptions { it.copy(includeSummary = v) }
            }
            SettingsExportToggleRow("Incluir marcadores e notas", options.includeBookmarks, "settings_export_bookmarks") { v ->
                updateOptions { it.copy(includeBookmarks = v) }
            }
            SettingsExportToggleRow("Incluir capítulos", options.includeChapters, "settings_export_chapters") { v ->
                updateOptions { it.copy(includeChapters = v) }
            }
            SettingsExportToggleRow("Incluir notas do episódio", options.includeShowNotes, "settings_export_notes") { v ->
                updateOptions { it.copy(includeShowNotes = v) }
            }
            SettingsExportToggleRow("Incluir transcrição", options.includeTranscript, "settings_export_transcript") { v ->
                updateOptions { it.copy(includeTranscript = v) }
            }
        }
    }
}

@Composable
private fun SettingsExportToggleRow(
    label: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = CleanTextPrimary,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
