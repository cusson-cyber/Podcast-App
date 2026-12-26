package com.example.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

@Composable
internal fun PodcastsTabTopBar(
    channelsCount: Int,
    newEpisodesCount: Int,
    isSearchExpanded: Boolean,
    onSearchExpandedChange: (Boolean) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    isOptionsMenuExpanded: Boolean,
    onOptionsMenuExpandedChange: (Boolean) -> Unit,
    layoutMode: String,
    onUpdateLayoutMode: (String) -> Unit,
    onRefreshLibrary: () -> Unit,
    onOpenSortDialog: () -> Unit,
    onOpenAddRssDialog: () -> Unit,
    onLaunchImportOpml: () -> Unit,
    onLaunchExportOpml: () -> Unit,
    onNavigateToFolders: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onOpenGlobalSearch: () -> Unit = {}
) {
    Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, start = 16.dp, end = 16.dp, bottom = 12.dp)
        ) {
            val focusRequester = remember { FocusRequester() }
            val focusManager = LocalFocusManager.current

            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp).animateContentSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isSearchExpanded) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Podcasts",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Black,
                            color = CleanTextPrimary,
                            letterSpacing = (-0.5).sp
                        )
                        Text(
                            text = "$channelsCount canais · $newEpisodesCount novos",
                            style = MaterialTheme.typography.labelSmall,
                            color = CleanTextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onOpenGlobalSearch) {
                            Icon(Icons.Default.TravelExplore, contentDescription = "Pesquisa Global", tint = CleanPrimary)
                        }

                        IconButton(onClick = onNavigateToFolders) {
                            Icon(Icons.Default.FolderSpecial, contentDescription = "Pastas", tint = CleanTextSecondary)
                        }

                        IconButton(onClick = { onOptionsMenuExpandedChange(true) }) {
                            Icon(Icons.Default.Settings, contentDescription = "Opções", tint = CleanTextSecondary)
                        }

                        Box {
                            DropdownMenu(
                                expanded = isOptionsMenuExpanded,
                                onDismissRequest = { onOptionsMenuExpandedChange(false) },
                                modifier = Modifier.background(CleanSurface)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Atualizar", color = CleanTextPrimary) },
                                    onClick = {
                                        onRefreshLibrary()
                                        onOptionsMenuExpandedChange(false)
                                    },
                                    leadingIcon = { Icon(Icons.Default.Refresh, null, tint = CleanPrimary) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Pesquisar", color = CleanTextPrimary) },
                                    onClick = {
                                        onSearchExpandedChange(true)
                                        onOptionsMenuExpandedChange(false)
                                    },
                                    leadingIcon = { Icon(Icons.Default.Search, null, tint = CleanPrimary) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Ordenar", color = CleanTextPrimary) },
                                    onClick = {
                                        onOpenSortDialog()
                                        onOptionsMenuExpandedChange(false)
                                    },
                                    leadingIcon = { Icon(Icons.Default.SortByAlpha, null, tint = CleanPrimary) }
                                )
                                HorizontalDivider(color = CleanOutline.copy(alpha = 0.1f))

                                DropdownMenuItem(
                                    text = { Text("3 por linha", color = if (layoutMode == "grid_small") CleanPrimary else CleanTextPrimary) },
                                    onClick = {
                                        onUpdateLayoutMode("grid_small")
                                        onOptionsMenuExpandedChange(false)
                                    },
                                    leadingIcon = { Icon(Icons.Default.GridView, null, tint = if (layoutMode == "grid_small") CleanPrimary else CleanTextSecondary) }
                                )
                                DropdownMenuItem(
                                    text = { Text("2 por linha", color = if (layoutMode == "grid_big") CleanPrimary else CleanTextPrimary) },
                                    onClick = {
                                        onUpdateLayoutMode("grid_big")
                                        onOptionsMenuExpandedChange(false)
                                    },
                                    leadingIcon = { Icon(Icons.Default.ViewModule, null, tint = if (layoutMode == "grid_big") CleanPrimary else CleanTextSecondary) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Lista", color = if (layoutMode == "list") CleanPrimary else CleanTextPrimary) },
                                    onClick = {
                                        onUpdateLayoutMode("list")
                                        onOptionsMenuExpandedChange(false)
                                    },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ViewList, null, tint = if (layoutMode == "list") CleanPrimary else CleanTextSecondary) }
                                )
                                HorizontalDivider(color = CleanOutline.copy(alpha = 0.1f))
                                DropdownMenuItem(
                                    text = { Text("Adicionar link RSS", color = CleanTextPrimary) },
                                    onClick = {
                                        onOptionsMenuExpandedChange(false)
                                        onOpenAddRssDialog()
                                    },
                                    leadingIcon = { Icon(Icons.Default.RssFeed, null, tint = CleanPrimary) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Importar OPML (.opml)", color = CleanTextPrimary) },
                                    onClick = {
                                        onOptionsMenuExpandedChange(false)
                                        onLaunchImportOpml()
                                    },
                                    leadingIcon = { Icon(Icons.Default.FileUpload, null, tint = CleanPrimary) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Exportar OPML (.opml)", color = CleanTextPrimary) },
                                    onClick = {
                                        onOptionsMenuExpandedChange(false)
                                        onLaunchExportOpml()
                                    },
                                    leadingIcon = { Icon(Icons.Default.FileDownload, null, tint = CleanPrimary) }
                                )
                                HorizontalDivider(color = CleanOutline.copy(alpha = 0.1f))
                                DropdownMenuItem(
                                    text = { Text("Definições Gerais", color = CleanTextPrimary) },
                                    onClick = {
                                        onNavigateToSettings()
                                        onOptionsMenuExpandedChange(false)
                                    },
                                    leadingIcon = { Icon(Icons.Default.Settings, null, tint = CleanTextSecondary) }
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier.weight(1f).focusRequester(focusRequester),
                        placeholder = { Text("Pesquisar podcasts...", style = MaterialTheme.typography.bodyMedium) },
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = CleanPrimary) },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchQueryChange("") }) {
                                        Icon(Icons.Default.Clear, "Limpar")
                                    }
                                }
                                IconButton(onClick = {
                                    onSearchExpandedChange(false)
                                    onSearchQueryChange("")
                                    focusManager.clearFocus()
                                }) {
                                    Icon(Icons.Default.Close, "Fechar")
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent
                        )
                    )
                    LaunchedEffect(Unit) {
                        focusRequester.requestFocus()
                    }
                }
            }
        }
    }
}

@Composable
internal fun PodcastsSortDialog(
    selectedSortOrder: String,
    onDismiss: () -> Unit,
    onSelectSortOrder: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ordenar", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                listOf(
                    "recent" to "Recentes",
                    "az" to "A - Z",
                    "za" to "Z - A",
                    "custom" to "Ordem Personalizada"
                ).forEach { (id, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectSortOrder(id)
                                onDismiss()
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selectedSortOrder == id, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } }
    )
}
