package com.example.feature.discover.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.api.AppleDirectorySearchDataSource
import com.example.data.database.PodcastChannel
import com.example.feature.discover.state.ViewMode

@Composable
fun DiscoverSearchResultsContent(
    localResults: List<PodcastChannel>,
    appleResults: List<PodcastChannel>,
    subscribedChannelIds: Set<String>,
    isAppleSearching: Boolean,
    appleSearchError: String?,
    viewMode: ViewMode,
    onNavigateToPodcast: (PodcastChannel) -> Unit,
    onToggleSubscription: (PodcastChannel) -> Unit,
    onRetryAppleSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val normalizedSubscribedKeys = remember(subscribedChannelIds) {
        subscribedChannelIds.mapTo(HashSet()) {
            AppleDirectorySearchDataSource.normalizeFeedUrlKey(it).ifBlank { it }
        }
    }

    fun isChannelSubscribed(channel: PodcastChannel): Boolean {
        if (subscribedChannelIds.contains(channel.feedUrl)) return true
        val key = AppleDirectorySearchDataSource.normalizeFeedUrlKey(channel.feedUrl)
        return key.isNotBlank() && normalizedSubscribedKeys.contains(key)
    }

    if (viewMode == ViewMode.Grid) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            if (localResults.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = "Na sua biblioteca e curadoria",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
                items(
                    items = localResults,
                    key = { "search_local_${it.feedUrl}" }
                ) { channel ->
                    CuratedPodcastCard(
                        channel = channel,
                        isSubscribed = isChannelSubscribed(channel),
                        onPodcastClick = { onNavigateToPodcast(channel) },
                        onToggleSubscription = { onToggleSubscription(channel) }
                    )
                }
            }

            if (isAppleSearching || appleResults.isNotEmpty() || appleSearchError != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    AppleDirectoryStatusHeader(isAppleSearching = isAppleSearching)
                }
                if (!isAppleSearching && appleSearchError != null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        AppleDirectoryErrorCard(
                            errorMessage = appleSearchError,
                            onRetryAppleSearch = onRetryAppleSearch
                        )
                    }
                }
                items(
                    items = appleResults,
                    key = { "search_apple_${it.feedUrl}" }
                ) { channel ->
                    CuratedPodcastCard(
                        channel = channel,
                        isSubscribed = isChannelSubscribed(channel),
                        onPodcastClick = { onNavigateToPodcast(channel) },
                        onToggleSubscription = { onToggleSubscription(channel) }
                    )
                }
            }
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            if (localResults.isNotEmpty()) {
                item {
                    Text(
                        text = "Na sua biblioteca e curadoria",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
                items(
                    items = localResults,
                    key = { "search_local_${it.feedUrl}" }
                ) { channel ->
                    ChannelItem(
                        channel = channel,
                        isSubscribed = isChannelSubscribed(channel),
                        onPodcastClick = { onNavigateToPodcast(channel) },
                        onToggleSubscription = { onToggleSubscription(channel) }
                    )
                }
            }

            if (isAppleSearching || appleResults.isNotEmpty() || appleSearchError != null) {
                item {
                    AppleDirectoryStatusHeader(isAppleSearching = isAppleSearching)
                }
                if (!isAppleSearching && appleSearchError != null) {
                    item {
                        AppleDirectoryErrorCard(
                            errorMessage = appleSearchError,
                            onRetryAppleSearch = onRetryAppleSearch
                        )
                    }
                }
                items(
                    items = appleResults,
                    key = { "search_apple_${it.feedUrl}" }
                ) { channel ->
                    ChannelItem(
                        channel = channel,
                        isSubscribed = isChannelSubscribed(channel),
                        onPodcastClick = { onNavigateToPodcast(channel) },
                        onToggleSubscription = { onToggleSubscription(channel) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppleDirectoryStatusHeader(isAppleSearching: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Public,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "Diretório Apple",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
        if (isAppleSearching) {
            CircularProgressIndicator(
                modifier = Modifier
                    .size(18.dp)
                    .testTag("discover_apple_loading"),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "A pesquisar...",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AppleDirectoryErrorCard(
    errorMessage: String,
    onRetryAppleSearch: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onRetryAppleSearch,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("discover_apple_retry_button")
            ) {
                Text("Tentar novamente")
            }
        }
    }
}
