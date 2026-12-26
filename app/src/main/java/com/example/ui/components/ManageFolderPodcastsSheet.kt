package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastChannel
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.IndustrialAI
import com.example.ui.viewmodel.SmartFolderTemplateSpec

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ManageFolderPodcastsSheet(
    folderTitle: String,
    allSubscribedChannels: List<PodcastChannel>,
    initialSelectedFeedUrls: Set<String>,
    onSave: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val selectedFeeds = remember(folderTitle, initialSelectedFeedUrls) {
        mutableStateListOf<String>().apply { addAll(initialSelectedFeedUrls) }
    }
    val filteredChannels = remember(allSubscribedChannels, search) {
        val q = search.trim()
        if (q.isBlank()) allSubscribedChannels
        else allSubscribedChannels.filter {
            it.title.contains(q, ignoreCase = true) || it.category.contains(q, ignoreCase = true)
        }
    }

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
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .testTag("manage_folder_podcasts_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Podcasts em \"$folderTitle\"",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = CleanTextPrimary
            )

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filtrar podcasts inscritos...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = CleanPrimary) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        allSubscribedChannels.forEach { if (it.feedUrl !in selectedFeeds) selectedFeeds.add(it.feedUrl) }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Selecionar todos", color = CleanPrimary, fontWeight = FontWeight.Bold)
                }
                TextButton(
                    onClick = { selectedFeeds.clear() },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Limpar", color = CleanTextSecondary)
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filteredChannels, key = { it.feedUrl }) { channel ->
                    val checked = channel.feedUrl in selectedFeeds
                    Surface(
                        onClick = {
                            if (checked) selectedFeeds.remove(channel.feedUrl)
                            else selectedFeeds.add(channel.feedUrl)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (checked) CleanPrimary.copy(alpha = 0.08f) else Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PodcastCoverImage(
                                imageUrl = channel.displayImageUrl,
                                contentDescription = channel.title,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop,
                                fallbackTitle = channel.title
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = channel.title,
                                    fontWeight = FontWeight.Bold,
                                    color = CleanTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (channel.category.isNotBlank()) {
                                    Text(channel.category, fontSize = 11.sp, color = CleanTextSecondary, maxLines = 1)
                                }
                            }
                            Checkbox(
                                checked = checked,
                                onCheckedChange = null
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text("Cancelar", color = CleanTextSecondary)
                }
                Button(
                    onClick = {
                        onSave(selectedFeeds.toSet())
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("save_folder_podcasts_btn"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary)
                ) {
                    Text("Guardar (${selectedFeeds.size})", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FolderCreateModeSheet(
    templates: List<SmartFolderTemplateSpec>,
    existingTitles: Set<String>,
    onCreateDynamic: () -> Unit,
    onCreateManual: () -> Unit,
    onAutoGroup: () -> Unit,
    onApplyTemplate: (SmartFolderTemplateSpec) -> Unit,
    onDismiss: () -> Unit
) {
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
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .testTag("folder_create_mode_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Nova Pasta",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = CleanTextPrimary
            )
            Text(
                text = "Organize por regras automáticas ou coleções personalizadas.",
                style = MaterialTheme.typography.bodySmall,
                color = CleanTextSecondary
            )

            CreateModeOptionCard(
                title = "Pasta Dinâmica (Regras)",
                subtitle = "Atualiza sozinha por duração, não ouvidos, offline ou idioma",
                icon = Icons.Filled.Tune,
                tint = IndustrialAI,
                onClick = { onDismiss(); onCreateDynamic() }
            )
            CreateModeOptionCard(
                title = "Pasta Manual (Shows)",
                subtitle = "Escolha podcasts, cor e ícone como no Pocket Casts",
                icon = Icons.Filled.CreateNewFolder,
                tint = CleanPrimary,
                onClick = { onDismiss(); onCreateManual() }
            )
            CreateModeOptionCard(
                title = "Auto-agrupar Biblioteca",
                subtitle = "Cria pastas pelas categorias dos seus podcasts inscritos",
                icon = Icons.Filled.AutoAwesome,
                tint = CleanTextPrimary,
                onClick = { onDismiss(); onAutoGroup() }
            )

            Text(
                text = "Modelos em 1 toque",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = CleanTextSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                templates.forEach { spec ->
                    val exists = spec.title.lowercase() in existingTitles
                    AssistChip(
                        onClick = {
                            if (!exists) {
                                onApplyTemplate(spec)
                                onDismiss()
                            }
                        },
                        label = { Text(if (exists) "${spec.title} ✓" else spec.title) }
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun CreateModeOptionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = tint.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.22f)),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 14.sp)
                Text(subtitle, fontSize = 11.sp, color = CleanTextSecondary)
            }
        }
    }
}
