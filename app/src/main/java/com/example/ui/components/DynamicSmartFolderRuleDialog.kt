package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.SmartFolder
import com.example.data.database.SmartFolderRuleSpec
import com.example.data.repository.SmartFolderRuleEngine
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DynamicSmartFolderRuleDialog(
    viewModel: CastViewModel,
    editingFolder: SmartFolder? = null,
    initialRule: SmartFolderRuleSpec = SmartFolderRuleSpec(unplayedOnly = true, maxDurationMinutes = 30),
    onDismiss: () -> Unit
) {
    val allEpisodes by viewModel.allEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val downloadedIds by viewModel.downloadedEpisodeIds.collectAsStateWithLifecycle(initialValue = emptySet())
    val completedIds by viewModel.completedEpisodeIds.collectAsStateWithLifecycle(initialValue = emptySet())

    var folderTitle by remember(editingFolder?.id) {
        mutableStateOf(editingFolder?.title.orEmpty().ifBlank { "Rápidos por Ouvir" })
    }
    var maxDurationMinutes by remember(editingFolder?.id) { mutableStateOf(initialRule.maxDurationMinutes) }
    var unplayedOnly by remember(editingFolder?.id) { mutableStateOf(initialRule.unplayedOnly) }
    var downloadedOnly by remember(editingFolder?.id) { mutableStateOf(initialRule.downloadedOnly) }
    var recentDays by remember(editingFolder?.id) { mutableStateOf(initialRule.recentDays) }
    var topicFilter by remember(editingFolder?.id) { mutableStateOf(initialRule.topicFilter) }
    var languageFilter by remember(editingFolder?.id) { mutableStateOf(initialRule.languageFilter) }

    val draftRule = remember(
        maxDurationMinutes,
        unplayedOnly,
        downloadedOnly,
        recentDays,
        topicFilter,
        languageFilter
    ) {
        SmartFolderRuleSpec(
            maxDurationMinutes = maxDurationMinutes,
            unplayedOnly = unplayedOnly,
            downloadedOnly = downloadedOnly,
            recentDays = recentDays,
            topicFilter = topicFilter.trim(),
            languageFilter = languageFilter.trim()
        )
    }

    val matchedCount = remember(draftRule, allEpisodes, downloadedIds, completedIds) {
        SmartFolderRuleEngine.evaluateMatchingEpisodes(
            rule = draftRule,
            allEpisodes = allEpisodes,
            downloadedIds = downloadedIds,
            completedIds = completedIds
        ).size
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CleanSurface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = CleanOutline.copy(alpha = 0.3f)) },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, null, tint = IndustrialAI, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (editingFolder == null) "Pasta Dinâmica por Regras" else "Editar Regras Dinâmicas",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = CleanTextPrimary
                )
            }

            Text(
                text = "Combina duração, estado, recência, tema e idioma. Atualiza automaticamente conforme chegam novos episódios.",
                style = MaterialTheme.typography.bodySmall,
                color = CleanTextSecondary
            )

            OutlinedTextField(
                value = folderTitle,
                onValueChange = { folderTitle = it },
                label = { Text("Nome da pasta") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dynamic_folder_title_input"),
                shape = RoundedCornerShape(14.dp)
            )

            Text("Predefinições rápidas", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = CleanTextSecondary)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RulePresetChip("Curtos ≤ 20m") {
                    folderTitle = "Curtos ≤ 20m"
                    maxDurationMinutes = 20
                    unplayedOnly = true
                    downloadedOnly = false
                    recentDays = null
                }
                RulePresetChip("Offline por ouvir") {
                    folderTitle = "Offline por Ouvir"
                    maxDurationMinutes = null
                    unplayedOnly = true
                    downloadedOnly = true
                    recentDays = null
                }
                RulePresetChip("Esta semana") {
                    folderTitle = "Novos desta Semana"
                    maxDurationMinutes = null
                    unplayedOnly = true
                    downloadedOnly = false
                    recentDays = 7
                }
            }

            Text("Duração máxima", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = CleanTextSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(null to "Qualquer", 15 to "≤ 15 min", 30 to "≤ 30 min", 60 to "≤ 60 min").forEach { (mins, label) ->
                    FilterChip(
                        selected = maxDurationMinutes == mins,
                        onClick = { maxDurationMinutes = mins },
                        label = { Text(label) }
                    )
                }
            }

            Text("Estado & Offline", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = CleanTextSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = unplayedOnly,
                    onClick = { unplayedOnly = !unplayedOnly },
                    label = { Text("Apenas não ouvidos") },
                    leadingIcon = if (unplayedOnly) {
                        { Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp)) }
                    } else null
                )
                FilterChip(
                    selected = downloadedOnly,
                    onClick = { downloadedOnly = !downloadedOnly },
                    label = { Text("Apenas offline") },
                    leadingIcon = if (downloadedOnly) {
                        { Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp)) }
                    } else null
                )
            }

            Text("Recência", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = CleanTextSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null to "Todas as datas", 7 to "7 dias", 30 to "30 dias").forEach { (days, label) ->
                    FilterChip(
                        selected = recentDays == days,
                        onClick = { recentDays = days },
                        label = { Text(label) }
                    )
                }
            }

            OutlinedTextField(
                value = topicFilter,
                onValueChange = { topicFilter = it },
                label = { Text("Filtrar por tema ou palavra-chave (opcional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            Text("Idioma", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = CleanTextSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("" to "Todos", "Português" to "Português", "Inglês" to "Inglês", "Francês" to "Francês").forEach { (lang, label) ->
                    FilterChip(
                        selected = languageFilter.equals(lang, ignoreCase = true),
                        onClick = { languageFilter = lang },
                        label = { Text(label) }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CleanPrimary.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, CleanPrimary.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (draftRule.isDynamic) {
                            "Corresponde agora a $matchedCount episódios"
                        } else {
                            "Ative pelo menos uma regra dinâmica"
                        },
                        color = CleanTextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }

            Button(
                onClick = {
                    val cleanTitle = folderTitle.trim()
                    if (cleanTitle.isNotBlank() && draftRule.isDynamic) {
                        val encodedRule = SmartFolderRuleEngine.encodeRule(draftRule)
                        val summaryDesc = SmartFolderRuleEngine.buildRuleSummaryBadges(draftRule).joinToString(" · ")
                        if (editingFolder != null) {
                            viewModel.updateSmartFolder(
                                editingFolder.copy(
                                    title = cleanTitle,
                                    description = summaryDesc,
                                    isAutoGenerated = true,
                                    ruleJson = encodedRule
                                )
                            )
                        } else {
                            viewModel.createSmartFolder(
                                title = cleanTitle,
                                description = summaryDesc,
                                isAutoGenerated = true,
                                ruleJson = encodedRule
                            )
                        }
                        onDismiss()
                    }
                },
                enabled = folderTitle.isNotBlank() && draftRule.isDynamic,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_dynamic_folder_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = IndustrialAI,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    text = if (editingFolder != null) "Guardar Regras" else "Criar Pasta Dinâmica",
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun RulePresetChip(label: String, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(label, fontSize = 12.sp) }
    )
}

@Composable
fun DynamicFolderEpisodeRow(
    episode: com.example.data.database.PodcastEpisode,
    onPlay: () -> Unit,
    onDetail: () -> Unit
) {
    Surface(
        onClick = onDetail,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp),
        shape = RoundedCornerShape(18.dp),
        color = CleanSurface,
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            coil.compose.AsyncImage(
                model = episode.creatorAvatar,
                contentDescription = episode.title,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CleanTextPrimary,
                    maxLines = 2
                )
                Text(
                    text = "${episode.creatorName} · ${episode.fullDuration}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CleanTextSecondary,
                    maxLines = 1
                )
            }
            IconButton(onClick = onPlay, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Reproduzir", tint = CleanPrimary)
            }
        }
    }
}
