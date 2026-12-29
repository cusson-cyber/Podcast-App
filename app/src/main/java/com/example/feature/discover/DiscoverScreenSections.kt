package com.example.feature.discover

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.api.AppleDirectorySearchDataSource
import com.example.feature.discover.components.DiscoveryRegionPill
import com.example.feature.discover.components.SearchBar
import com.example.feature.discover.state.ViewMode
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.IndustrialPlay

@Composable
internal fun DiscoverTopBar(
    isSearchExpanded: Boolean,
    searchQuery: String,
    viewMode: ViewMode,
    selectedRegion: DiscoveryRegion,
    onOpenRegionPicker: () -> Unit,
    searchFocusRequester: FocusRequester,
    onExpandSearch: () -> Unit,
    onOpenManualRss: () -> Unit,
    onToggleViewMode: () -> Unit,
    onRefresh: () -> Unit,
    onCloseSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearchFocusChanged: (Boolean) -> Unit,
    onSubmitQuery: () -> Unit,
    onPasteRssClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, start = 16.dp, end = 16.dp, bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .animateContentSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isSearchExpanded) {
                    Text(
                        text = "Descobrir",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        letterSpacing = (-0.5).sp
                    )

                    var menuExpanded by remember { mutableStateOf(false) }

                    DiscoveryRegionPill(
                        selectedRegion = selectedRegion,
                        onClick = onOpenRegionPicker,
                        compact = true
                    )

                    IconButton(
                        onClick = onExpandSearch,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("discover_search_button"),
                        colors = IconButtonDefaults.iconButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(Icons.Default.Search, contentDescription = "Pesquisar")
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("discover_more_menu_button"),
                            colors = IconButtonDefaults.iconButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Mais opções")
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Adicionar link RSS") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.RssFeed,
                                        contentDescription = null,
                                        tint = CleanPrimary
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onOpenManualRss()
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("discover_add_rss_button")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(if (viewMode == ViewMode.List) "Mudar para grelha" else "Mudar para lista")
                                },
                                leadingIcon = {
                                    Icon(
                                        if (viewMode == ViewMode.List) Icons.Default.GridView else Icons.AutoMirrored.Filled.List,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onToggleViewMode()
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("discover_view_toggle_button")
                            )
                            DropdownMenuItem(
                                text = { Text("Atualizar") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = null,
                                        tint = IndustrialPlay
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onRefresh()
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("discover_refresh_button")
                            )
                        }
                    }
                } else {
                    IconButton(
                        onClick = onCloseSearch,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("discover_search_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    SearchBar(
                        query = searchQuery,
                        onQueryChange = onQueryChange,
                        modifier = Modifier.weight(1f),
                        focusRequester = searchFocusRequester,
                        onFocusChanged = onSearchFocusChanged,
                        onSubmit = onSubmitQuery
                    )
                }
            }

            if (isSearchExpanded && searchQuery.isBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = onPasteRssClick,
                        label = { Text("Colar link RSS", fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    AssistChip(
                        onClick = onOpenManualRss,
                        label = { Text("Inserir URL RSS", fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.RssFeed, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun DiscoverAppleErrorEmptyState(
    errorMessage: String,
    onClearSearch: () -> Unit,
    onRetryAppleSearch: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.CloudOff,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onClearSearch,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Limpar pesquisa")
            }
            Button(
                onClick = onRetryAppleSearch,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("discover_apple_empty_retry_button")
            ) {
                Text("Tentar novamente")
            }
        }
    }
}

@Composable
internal fun DiscoverEmptyCatalogState(onRefresh: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.align(Alignment.Center).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Default.CloudOff,
                null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "Ainda sem conteúdo para mostrar.",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Tente atualizar a página ou adicione um feed RSS manualmente.",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, null)
                Spacer(Modifier.width(8.dp))
                Text("Atualizar agora")
            }
        }
    }
}

@Composable
internal fun DiscoverShortKeywordHint() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Digite pelo menos ${AppleDirectorySearchDataSource.MIN_QUERY_LENGTH} caracteres para pesquisar no diretório Apple.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AllCategoriesModalSheet(
    categories: List<String>,
    selectedCategory: String?,
    sheetState: SheetState,
    onDismiss: () -> Unit,
    onSelectCategory: (String) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            item {
                Text(
                    "Todas as Categorias",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }
            items(categories) { category ->
                NavigationDrawerItem(
                    label = { Text(category) },
                    selected = selectedCategory == category,
                    onClick = { onSelectCategory(category) },
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
            item { Spacer(modifier = Modifier.height(32.dp)) }
        }
    }
}
