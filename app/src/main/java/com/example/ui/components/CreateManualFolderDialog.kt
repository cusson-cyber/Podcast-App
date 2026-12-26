package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.SmartFolderPrefsHelper
import com.example.data.database.PodcastChannel
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.viewmodel.CastViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateManualFolderDialog(
    viewModel: CastViewModel,
    onDismiss: () -> Unit
) {
    var folderName by remember { mutableStateOf("") }
    var folderDescription by remember { mutableStateOf("") }
    var selectedColorKey by remember { mutableStateOf("coral") }
    var selectedIconKey by remember { mutableStateOf("folder") }
    val savedFeeds by viewModel.allSubscribedChannels.collectAsStateWithLifecycle(initialValue = emptyList())
    val selectedPodcasts = remember { mutableStateListOf<String>() }
    val activeAccent = SmartFolderPrefsHelper.resolveColor(selectedColorKey, isDynamic = false)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CleanSurface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = CleanOutline.copy(alpha = 0.3f)) },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .testTag("create_manual_folder_sheet")
        ) {
            Text(
                text = "Nova Pasta",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = CleanTextPrimary
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = folderName,
                onValueChange = { folderName = it },
                label = { Text("Nome da Pasta (Obrigatório)") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("manual_folder_name_input"),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = activeAccent,
                    unfocusedBorderColor = CleanOutline.copy(alpha = 0.3f),
                    focusedLabelColor = activeAccent,
                    unfocusedLabelColor = CleanTextSecondary,
                    cursorColor = activeAccent
                ),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = folderDescription,
                onValueChange = { folderDescription = it },
                label = { Text("Descrição (Opcional)") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = activeAccent,
                    unfocusedBorderColor = CleanOutline.copy(alpha = 0.3f),
                    focusedLabelColor = activeAccent,
                    unfocusedLabelColor = CleanTextSecondary,
                    cursorColor = activeAccent
                ),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text("Cor & Ícone", fontWeight = FontWeight.Bold, color = CleanTextSecondary, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SmartFolderPrefsHelper.colorPalette.forEach { option ->
                    val selected = selectedColorKey == option.key
                    val checkTint = if (option.accent.luminance() > 0.55f) Color(0xFF111827) else Color.White
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { selectedColorKey = option.key },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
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
                                Icon(Icons.Filled.Check, contentDescription = option.label, tint = checkTint, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SmartFolderPrefsHelper.iconPalette.take(6).forEach { option ->
                    val selected = selectedIconKey == option.key
                    Surface(
                        onClick = { selectedIconKey = option.key },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) activeAccent.copy(alpha = 0.14f) else CleanOutline.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, if (selected) activeAccent else Color.Transparent),
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Box(modifier = Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                option.icon,
                                contentDescription = option.label,
                                tint = if (selected) activeAccent else CleanTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Selecionar Podcasts (${selectedPodcasts.size})",
                fontWeight = FontWeight.Bold,
                color = CleanTextPrimary,
                fontSize = 14.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier
                    .heightIn(max = 210.dp)
                    .fillMaxWidth()
            ) {
                if (savedFeeds.isEmpty()) {
                    item {
                        Text(
                            "Não tens podcasts na tua biblioteca.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CleanTextSecondary,
                            modifier = Modifier.padding(vertical = 14.dp)
                        )
                    }
                } else {
                    items(savedFeeds, key = { it.feedUrl }) { podcast ->
                        val isSelected = selectedPodcasts.contains(podcast.feedUrl)
                        PodcastSelectionItem(
                            podcast = podcast,
                            accentColor = activeAccent,
                            isSelected = isSelected,
                            onToggle = {
                                if (isSelected) selectedPodcasts.remove(podcast.feedUrl)
                                else selectedPodcasts.add(podcast.feedUrl)
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Cancelar", color = CleanTextSecondary)
                }

                Button(
                    onClick = {
                        if (folderName.isNotBlank()) {
                            viewModel.folderCustomization.createStyledManualFolder(
                                title = folderName,
                                description = folderDescription,
                                colorKey = selectedColorKey,
                                iconKey = selectedIconKey,
                                initialPodcasts = selectedPodcasts.toList()
                            )
                            onDismiss()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("create_manual_folder_submit_btn"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = activeAccent),
                    enabled = folderName.isNotBlank()
                ) {
                    Text("Criar Pasta", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
fun PodcastSelectionItem(
    podcast: PodcastChannel,
    accentColor: Color = CleanPrimary,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable { onToggle() }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PodcastCoverImage(
            imageUrl = podcast.displayImageUrl,
            contentDescription = podcast.title,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop,
            fallbackTitle = podcast.title
        )

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = podcast.title,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            color = CleanTextPrimary
        )

        Box(
            modifier = Modifier
                .size(24.dp)
                .border(
                    width = 2.dp,
                    color = if (isSelected) accentColor else CleanOutline.copy(alpha = 0.3f),
                    shape = CircleShape
                )
                .clip(CircleShape)
                .background(if (isSelected) accentColor else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
            }
        }
    }
}
