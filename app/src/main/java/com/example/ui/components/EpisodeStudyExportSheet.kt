package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.EpisodeStudyExportBundle
import com.example.data.repository.EpisodeStudyExportHelper
import com.example.data.repository.EpisodeStudyExportPreferences
import com.example.data.repository.StudyExportFormat
import com.example.data.repository.StudyExportOptions
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpisodeStudyExportSheet(
    bundle: EpisodeStudyExportBundle,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var options by remember { mutableStateOf(EpisodeStudyExportPreferences.loadOptions(context)) }
    val exportText by remember(bundle, options) {
        derivedStateOf { EpisodeStudyExportHelper.buildExportContent(bundle, options) }
    }
    val wordCount = remember(exportText) {
        exportText.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    }
    val previewSnippet = remember(exportText) {
        exportText.lines().take(18).joinToString("\n")
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(options.format.mimeType)
    ) { uri ->
        if (uri != null) {
            EpisodeStudyExportHelper.writeExportToUri(context, uri, exportText)
                .onSuccess {
                    Toast.makeText(
                        context,
                        "Ficheiro ${options.format.shortLabel} guardado com sucesso!",
                        Toast.LENGTH_LONG
                    ).show()
                    onDismiss()
                }
                .onFailure { err ->
                    Toast.makeText(
                        context,
                        err.message ?: "Não foi possível guardar o ficheiro.",
                        Toast.LENGTH_LONG
                    ).show()
                }
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CleanBackground,
        modifier = Modifier.testTag("episode_study_export_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Description, contentDescription = null, tint = CleanPrimary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Exportar notas e estudo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = CleanTextPrimary
                    )
                    Text(
                        text = bundle.episode.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = CleanTextSecondary,
                        maxLines = 1
                    )
                }
            }

            // Format picker
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudyExportFormat.entries.forEach { format ->
                    val selected = options.format == format
                    FilterChip(
                        selected = selected,
                        onClick = { options = options.copy(format = format) },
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
                            .testTag("export_format_${format.extension}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CleanPrimary.copy(alpha = 0.16f),
                            selectedLabelColor = CleanPrimary
                        )
                    )
                }
            }

            // Included sections card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CleanSurface,
                border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.18f))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    ExportSectionToggleRow(
                        label = "Resumo e pontos-chave",
                        detail = if (bundle.hasSummary) "Disponível" else "Vazio",
                        checked = options.includeSummary && bundle.hasSummary,
                        enabled = bundle.hasSummary,
                        testTag = "export_toggle_summary",
                        onCheckedChange = { options = options.copy(includeSummary = it) }
                    )
                    ExportSectionToggleRow(
                        label = "Marcadores e notas",
                        detail = "${bundle.bookmarks.size}",
                        checked = options.includeBookmarks && bundle.bookmarks.isNotEmpty(),
                        enabled = bundle.bookmarks.isNotEmpty(),
                        testTag = "export_toggle_bookmarks",
                        onCheckedChange = { options = options.copy(includeBookmarks = it) }
                    )
                    ExportSectionToggleRow(
                        label = "Capítulos",
                        detail = "${bundle.chapters.size}",
                        checked = options.includeChapters && bundle.chapters.isNotEmpty(),
                        enabled = bundle.chapters.isNotEmpty(),
                        testTag = "export_toggle_chapters",
                        onCheckedChange = { options = options.copy(includeChapters = it) }
                    )
                    ExportSectionToggleRow(
                        label = "Notas do episódio",
                        detail = if (bundle.hasShowNotes) "Disponível" else "Vazio",
                        checked = options.includeShowNotes && bundle.hasShowNotes,
                        enabled = bundle.hasShowNotes,
                        testTag = "export_toggle_notes",
                        onCheckedChange = { options = options.copy(includeShowNotes = it) }
                    )
                    ExportSectionToggleRow(
                        label = "Transcrição",
                        detail = if (bundle.hasTranscript) "Disponível" else "Sem transcrição",
                        checked = options.includeTranscript && bundle.hasTranscript,
                        enabled = bundle.hasTranscript,
                        testTag = "export_toggle_transcript",
                        onCheckedChange = { options = options.copy(includeTranscript = it) }
                    )
                    if (bundle.qaMessages.isNotEmpty()) {
                        ExportSectionToggleRow(
                            label = "Perguntas e respostas (IA)",
                            detail = "${bundle.qaMessages.size}",
                            checked = options.includeQa,
                            enabled = true,
                            testTag = "export_toggle_qa",
                            onCheckedChange = { options = options.copy(includeQa = it) }
                        )
                    }
                }
            }

            // Live preview
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CleanSurface,
                border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.16f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Pré-visualização (${options.format.shortLabel})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = CleanTextPrimary
                        )
                        Text(
                            text = "$wordCount palavras",
                            style = MaterialTheme.typography.labelSmall,
                            color = CleanTextSecondary
                        )
                    }
                    Text(
                        text = previewSnippet,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = CleanTextSecondary,
                        maxLines = 6,
                        modifier = Modifier.testTag("export_preview_text")
                    )
                }
            }

            // Action buttons
            Button(
                onClick = {
                    val fileName = EpisodeStudyExportHelper.buildSuggestedFileName(bundle.episode, options.format)
                    createDocumentLauncher.launch(fileName)
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("export_save_file_btn")
            ) {
                Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Guardar ficheiro ${options.format.shortLabel}", fontWeight = FontWeight.Bold, color = Color.White)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val copied = EpisodeStudyExportHelper.copyToClipboard(context, bundle.episode.title, exportText)
                        Toast.makeText(
                            context,
                            if (copied) "Notas copiadas para a área de transferência" else "Não foi possível copiar.",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_copy_btn")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copiar", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = {
                        EpisodeStudyExportHelper.shareAsText(context, bundle.episode.title, exportText)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_share_btn")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Partilhar", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ExportSectionToggleRow(
    label: String,
    detail: String,
    checked: Boolean,
    enabled: Boolean,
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
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (enabled) CleanTextPrimary else CleanTextSecondary.copy(alpha = 0.6f)
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = CleanTextSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}
