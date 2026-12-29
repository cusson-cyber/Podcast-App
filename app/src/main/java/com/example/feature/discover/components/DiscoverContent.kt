package com.example.feature.discover.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastChannel
import com.example.feature.discover.DiscoveryCategoryMode
import com.example.feature.discover.state.DiscoverUiIntent
import com.example.feature.discover.state.DiscoverUiState
import com.example.feature.discover.state.ViewMode
import com.example.ui.components.CategoryVerticalItem

@Composable
fun DiscoverContent(
    state: DiscoverUiState.Success,
    viewMode: ViewMode,
    searchQuery: String,
    onQueryChange: (String) -> Unit,
    onCategoryClick: (String) -> Unit,
    onDurationClick: (String) -> Unit,
    onNavigateToPodcast: (PodcastChannel) -> Unit,
    onIntent: (DiscoverUiIntent) -> Unit,
    onOpenTodosSheet: (startInMulti: Boolean) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideLayout = maxWidth >= 600.dp
        val isExpanded = state.categoryMode == DiscoveryCategoryMode.EXPANDED

        if (isExpanded) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (isWideLayout) 3 else 2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                renderHeaders(
                    selectedCategory = state.selectedCategory,
                    categoryMode = state.categoryMode,
                    selectedCategoryKeys = state.selectedCategoryKeys,
                    categories = state.categories,
                    isWideLayout = isWideLayout,
                    onCategoryClick = onCategoryClick,
                    onOpenTodosSheet = onOpenTodosSheet,
                    onIntent = onIntent,
                    gridScope = this
                )
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("discover_expanded_section"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Todas as categorias (${state.expandedChannels.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { onIntent(DiscoverUiIntent.SetCategoryMode(DiscoveryCategoryMode.MIXED)) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("discover_collapse_expanded_btn")
                        ) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Recolher")
                        }
                    }
                }
                items(
                    state.expandedChannels.distinctBy { it.feedUrl },
                    key = { "expanded_${it.feedUrl}" }
                ) { channel ->
                    CuratedPodcastCard(
                        channel = channel,
                        isSubscribed = state.subscribedChannelIds.contains(channel.feedUrl),
                        onPodcastClick = { onNavigateToPodcast(channel) },
                        onToggleSubscription = { onIntent(DiscoverUiIntent.ToggleSubscription(channel)) }
                    )
                }
            }
        } else if (viewMode == ViewMode.Grid) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (isWideLayout) 3 else 2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                renderHeaders(
                    selectedCategory = state.selectedCategory,
                    categoryMode = state.categoryMode,
                    selectedCategoryKeys = state.selectedCategoryKeys,
                    categories = state.categories,
                    isWideLayout = isWideLayout,
                    onCategoryClick = onCategoryClick,
                    onOpenTodosSheet = onOpenTodosSheet,
                    onIntent = onIntent,
                    gridScope = this
                )
                renderSections(state, viewMode, onNavigateToPodcast, onIntent, gridScope = this)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                renderHeaders(
                    selectedCategory = state.selectedCategory,
                    categoryMode = state.categoryMode,
                    selectedCategoryKeys = state.selectedCategoryKeys,
                    categories = state.categories,
                    isWideLayout = isWideLayout,
                    onCategoryClick = onCategoryClick,
                    onOpenTodosSheet = onOpenTodosSheet,
                    onIntent = onIntent,
                    listScope = this
                )
                renderSections(state, viewMode, onNavigateToPodcast, onIntent, listScope = this)
            }
        }
    }
}

private fun renderHeaders(
    selectedCategory: String,
    categoryMode: DiscoveryCategoryMode,
    selectedCategoryKeys: Set<String>,
    categories: List<String>,
    isWideLayout: Boolean,
    onCategoryClick: (String) -> Unit,
    onOpenTodosSheet: (startInMulti: Boolean) -> Unit,
    onIntent: (DiscoverUiIntent) -> Unit,
    gridScope: LazyGridScope? = null,
    listScope: LazyListScope? = null
) {
    val categoryItem = @Composable {
        var popoverExpanded by remember { mutableStateOf(false) }

        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val displayCategories = if (categories.isEmpty()) listOf("Todos") else categories.take(6)
            items(displayCategories, key = { it }) { category ->
                val isTodos = category.equals("Todos", ignoreCase = true)
                val isSelected = if (isTodos) {
                    selectedCategory == "Todos" ||
                        categoryMode == DiscoveryCategoryMode.MULTI ||
                        categoryMode == DiscoveryCategoryMode.EXPANDED
                } else {
                    selectedCategory == category && categoryMode != DiscoveryCategoryMode.MULTI
                }
                val showMultiCount = isTodos && categoryMode == DiscoveryCategoryMode.MULTI && selectedCategoryKeys.isNotEmpty()

                Box(modifier = if (isTodos) Modifier.testTag("discover_cat_Todos") else Modifier) {
                    CategoryVerticalItem(
                        category = if (showMultiCount) "Todos (${selectedCategoryKeys.size})" else category,
                        isSelected = isSelected,
                        onClick = {
                            if (isTodos) {
                                if (isWideLayout) popoverExpanded = true else onOpenTodosSheet(false)
                            } else {
                                onCategoryClick(category)
                            }
                        }
                    )
                    if (isTodos) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(end = 6.dp)
                                .size(if (showMultiCount) 20.dp else 18.dp)
                                .clip(CircleShape)
                                .background(
                                    if (showMultiCount) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (showMultiCount) {
                                Text(
                                    text = selectedCategoryKeys.size.toString(),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Abrir opções de Todos",
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (isWideLayout) {
                            DiscoverTodosPopoverMenu(
                                expanded = popoverExpanded,
                                activeMode = categoryMode,
                                selectedCategory = selectedCategory,
                                selectedCategoryKeys = selectedCategoryKeys,
                                onDismiss = { popoverExpanded = false },
                                onSelectMixed = { onIntent(DiscoverUiIntent.SetCategoryMode(DiscoveryCategoryMode.MIXED)) },
                                onSelectExpanded = { onIntent(DiscoverUiIntent.SetCategoryMode(DiscoveryCategoryMode.EXPANDED)) },
                                onOpenMultiPicker = { onOpenTodosSheet(true) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (gridScope != null) {
        gridScope.item(span = { GridItemSpan(maxLineSpan) }) { categoryItem() }
    } else {
        listScope?.item { categoryItem() }
    }
}

private fun renderSections(
    state: DiscoverUiState.Success,
    @Suppress("UNUSED_PARAMETER") viewMode: ViewMode,
    onNavigateToPodcast: (PodcastChannel) -> Unit,
    onIntent: (DiscoverUiIntent) -> Unit,
    gridScope: LazyGridScope? = null,
    listScope: LazyListScope? = null
) {
    fun addHeader(title: String) {
        if (gridScope != null) {
            gridScope.item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            listScope?.item {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }

    fun addHorizontalSection(title: String, channels: List<PodcastChannel>?) {
        if (channels.isNullOrEmpty()) return
        addHeader(title)
        val content = @Composable {
            LazyRow(
                modifier = Modifier.fillMaxWidth().height(210.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(channels.filter { it.feedUrl.isNotBlank() }.distinctBy { it.feedUrl }, key = { it.feedUrl }) { channel ->
                    CuratedPodcastCard(
                        channel = channel,
                        isSubscribed = state.subscribedChannelIds.contains(channel.feedUrl),
                        onPodcastClick = { onNavigateToPodcast(channel) },
                        onToggleSubscription = { onIntent(DiscoverUiIntent.ToggleSubscription(channel)) }
                    )
                }
            }
        }

        if (gridScope != null) {
            gridScope.item(span = { GridItemSpan(maxLineSpan) }) { content() }
        } else {
            listScope?.item { content() }
        }
    }

    val multiCount = if (state.categoryMode == DiscoveryCategoryMode.MULTI) state.selectedCategoryKeys.size else 0
    if (multiCount > 0) {
        addHorizontalSection("Curadoria ($multiCount categorias)", state.curatedFromRss)
    } else if (state.selectedCategory != "Todos") {
        if (state.curatedFromRss.isEmpty()) {
            addHeader("A carregar curadoria em tempo real...")
            val loadingContent = @Composable {
                Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            }
            if (gridScope != null) gridScope.item(span = { GridItemSpan(maxLineSpan) }) { loadingContent() }
            else listScope?.item { loadingContent() }
        } else {
            addHorizontalSection("Curadoria para ${state.selectedCategory}", state.curatedFromRss)
        }
    } else if (state.curatedFromRss.isNotEmpty()) {
        addHorizontalSection("Curadoria em Destaque", state.curatedFromRss)
    }

    addHorizontalSection("Destaques Locais", state.curatedChannels)

    if (state.trendingNow.isNotEmpty()) {
        val trending = state.trendingNow.take(5)
        addHeader("Trending agora")
        if (gridScope != null) {
            gridScope.items(trending, span = { GridItemSpan(maxLineSpan) }, key = { "trending_${it.feedUrl}" }) { channel ->
                TrendingItem(trending.indexOf(channel) + 1, channel, state.subscribedChannelIds.contains(channel.feedUrl), { onNavigateToPodcast(channel) }, { onIntent(DiscoverUiIntent.ToggleSubscription(channel)) })
            }
        } else {
            listScope?.items(trending, key = { "trending_${it.feedUrl}" }) { channel ->
                TrendingItem(trending.indexOf(channel) + 1, channel, state.subscribedChannelIds.contains(channel.feedUrl), { onNavigateToPodcast(channel) }, { onIntent(DiscoverUiIntent.ToggleSubscription(channel)) })
            }
        }
    }

    addHorizontalSection("Poderá Gostar", state.recommendedChannels)

    if (state.featuredChannels.isNotEmpty()) {
        addHeader("Destaques")
        if (gridScope != null) {
            gridScope.items(state.featuredChannels.distinctBy { it.feedUrl }, key = { "featured_${it.feedUrl}" }) { channel ->
                CuratedPodcastCard(channel, state.subscribedChannelIds.contains(channel.feedUrl), { onNavigateToPodcast(channel) }, { onIntent(DiscoverUiIntent.ToggleSubscription(channel)) })
            }
        } else {
            listScope?.items(state.featuredChannels.distinctBy { it.feedUrl }, key = { "featured_${it.feedUrl}" }) { channel ->
                ChannelItem(channel, state.subscribedChannelIds.contains(channel.feedUrl), { onNavigateToPodcast(channel) }, { onIntent(DiscoverUiIntent.ToggleSubscription(channel)) })
            }
        }
    }

    if (state.newAndNotable.isNotEmpty()) {
        addHeader("Novos e Notáveis")
        if (gridScope != null) {
            gridScope.items(state.newAndNotable.distinctBy { it.feedUrl }, key = { "new_${it.feedUrl}" }) { channel ->
                CuratedPodcastCard(channel, state.subscribedChannelIds.contains(channel.feedUrl), { onNavigateToPodcast(channel) }, { onIntent(DiscoverUiIntent.ToggleSubscription(channel)) })
            }
        } else {
            listScope?.items(state.newAndNotable.distinctBy { it.feedUrl }, key = { "new_${it.feedUrl}" }) { channel ->
                ChannelItem(channel, state.subscribedChannelIds.contains(channel.feedUrl), { onNavigateToPodcast(channel) }, { onIntent(DiscoverUiIntent.ToggleSubscription(channel)) })
            }
        }
    }

    if (state.topCharts.isNotEmpty()) {
        addHeader("Top Charts")
        if (gridScope != null) {
            gridScope.items(state.topCharts.distinctBy { it.feedUrl }, key = { "top_${it.feedUrl}" }) { channel ->
                CuratedPodcastCard(channel, state.subscribedChannelIds.contains(channel.feedUrl), { onNavigateToPodcast(channel) }, { onIntent(DiscoverUiIntent.ToggleSubscription(channel)) })
            }
        } else {
            listScope?.items(state.topCharts.distinctBy { it.feedUrl }, key = { "top_${it.feedUrl}" }) { channel ->
                ChannelItem(channel, state.subscribedChannelIds.contains(channel.feedUrl), { onNavigateToPodcast(channel) }, { onIntent(DiscoverUiIntent.ToggleSubscription(channel)) })
            }
        }
    }
}
