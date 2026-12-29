package com.example.feature.discover.state

import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.feature.discover.DiscoveryCategoryMode
import com.example.feature.discover.DiscoveryRegion

enum class ViewMode { List, Grid }

sealed interface DiscoverUiState {
    data object Loading : DiscoverUiState
    data class Success(
        val curatedChannels: List<PodcastChannel> = emptyList(),
        val curatedFromRss: List<PodcastChannel> = emptyList(),
        val recommendedChannels: List<PodcastChannel> = emptyList(),
        val featuredChannels: List<PodcastChannel>,
        val newAndNotable: List<PodcastChannel>,
        val topCharts: List<PodcastChannel>,
        val trendingNow: List<PodcastChannel> = emptyList(),
        val searchResults: List<PodcastChannel> = emptyList(),
        val appleSearchResults: List<PodcastChannel> = emptyList(),
        val directRssChannel: PodcastChannel? = null,
        val rssError: String? = null,
        val isSearching: Boolean = false,
        val isRssLoading: Boolean = false,
        val isAppleSearching: Boolean = false,
        val appleSearchError: String? = null,
        val subscribedChannelIds: Set<String> = emptySet(),
        val categories: List<String> = emptyList(),
        val categoryOptions: List<Pair<String, String>> = emptyList(),
        val selectedCategory: String = "Todos",
        val categoryMode: DiscoveryCategoryMode = DiscoveryCategoryMode.MIXED,
        val selectedCategoryKeys: Set<String> = emptySet(),
        val expandedChannels: List<PodcastChannel> = emptyList(),
        val selectedDiscoveryRegion: DiscoveryRegion = DiscoveryRegion.ALL,
        val region: String = "Todos",
        val language: String = "Todas",
        val duration: String = "Qualquer"
    ) : DiscoverUiState
    data class Error(val message: String) : DiscoverUiState
}

sealed interface DiscoverUiIntent {
    data class Search(val query: String) : DiscoverUiIntent
    data class SubmitRssUrl(val url: String) : DiscoverUiIntent
    data object ClearRssState : DiscoverUiIntent
    data object RetryAppleSearch : DiscoverUiIntent
    data class FilterByCategory(val category: String) : DiscoverUiIntent
    data class SetCategoryMode(val mode: DiscoveryCategoryMode) : DiscoverUiIntent
    data class ApplySelectedCategoryKeys(val keys: Set<String>) : DiscoverUiIntent
    data class SelectDiscoveryRegion(val region: DiscoveryRegion) : DiscoverUiIntent
    data class FilterBy(val region: String, val language: String, val duration: String) : DiscoverUiIntent
    data object Refresh : DiscoverUiIntent
    data class ToggleSubscription(val podcast: PodcastChannel) : DiscoverUiIntent
}
