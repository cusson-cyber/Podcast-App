package com.example.feature.discover.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastChannel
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
    onShowAllCategories: () -> Unit
) {
    if (viewMode == ViewMode.Grid) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            renderHeaders(
                searchQuery, onQueryChange, state.selectedCategory,
                state.categories,
                onCategoryClick, state.duration, onDurationClick,
                onShowAllCategories, gridScope = this
            )
            renderSections(state, viewMode, onNavigateToPodcast, onIntent, gridScope = this)
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            renderHeaders(
                searchQuery, onQueryChange, state.selectedCategory,
                state.categories,
                onCategoryClick, state.duration, onDurationClick,
                onShowAllCategories, listScope = this
            )
            renderSections(state, viewMode, onNavigateToPodcast, onIntent, listScope = this)
        }
    }
}

private fun renderHeaders(
    @Suppress("UNUSED_PARAMETER") query: String,
    @Suppress("UNUSED_PARAMETER") onQueryChange: (String) -> Unit,
    selectedCategory: String,
    categories: List<String>,
    onCategoryClick: (String) -> Unit,
    @Suppress("UNUSED_PARAMETER") selectedDuration: String,
    @Suppress("UNUSED_PARAMETER") onDurationClick: (String) -> Unit,
    onShowAllCategories: () -> Unit,
    gridScope: LazyGridScope? = null,
    listScope: LazyListScope? = null
) {
    val categoryItem = @Composable {
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val displayCategories = if (categories.isEmpty()) listOf("Todos") else categories.take(6)
            items(displayCategories, key = { it }) { category ->
                CategoryVerticalItem(
                    category = category,
                    isSelected = selectedCategory == category,
                    onClick = { onCategoryClick(category) }
                )
            }
            item {
                Column(
                    modifier = Modifier
                        .width(72.dp)
                        .clickable(onClick = onShowAllCategories),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier.size(56.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.MoreHoriz,
                            null,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Ver todas",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                        letterSpacing = 0.4.sp
                    )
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

    // 1. Curadoria Dinâmica (Firestore RSS)
    if (state.selectedCategory != "Todos") {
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

    // 2. Destaques Locais (originally Curadoria)
    addHorizontalSection("Destaques Locais", state.curatedChannels)

    // 3. Trending agora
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

    // 4. Poderá Gostar
    addHorizontalSection("Poderá Gostar", state.recommendedChannels)

    // 5. Destaques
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

    // 6. Novos e Notáveis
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

    // 7. Top Charts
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
