package com.example.feature.discover

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.api.AppleDirectorySearchDataSource
import com.example.data.database.PodcastChannel
import com.example.data.rss.OpmlManager
import com.example.feature.discover.components.DiscoverContent
import com.example.feature.discover.components.DiscoverTodosBottomSheet
import com.example.feature.discover.components.DiscoveryRegionBottomSheet
import com.example.feature.discover.components.DiscoverSearchResultsContent
import com.example.feature.discover.components.EmptySearchState
import com.example.feature.discover.state.DiscoverUiIntent
import com.example.feature.discover.state.DiscoverUiState
import com.example.feature.discover.state.ViewMode
import com.example.ui.components.ManualRssFeedDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    viewModel: DiscoverViewModel,
    onNavigateToPodcast: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = remember(context) {
        context.getSystemService(android.content.ClipboardManager::class.java)
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    var viewMode by remember { mutableStateOf(ViewMode.List) }
    var showTodosSheet by remember { mutableStateOf(false) }
    var todosSheetStartMulti by remember { mutableStateOf(false) }
    var showRegionPicker by remember { mutableStateOf(false) }
    var showManualRssDialog by remember { mutableStateOf(false) }
    val selectedDiscoveryRegion = (uiState as? DiscoverUiState.Success)?.selectedDiscoveryRegion
        ?: DiscoveryRegionPrefs.get(context)
    var isSearchExpanded by rememberSaveable { mutableStateOf(searchQuery.isNotBlank()) }
    val searchFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    val navigateToPodcastAction: (PodcastChannel) -> Unit = { channel ->
        viewModel.openPodcastChannel(channel) { url ->
            if (url.isNotBlank()) onNavigateToPodcast(url)
        }
    }

    LaunchedEffect(searchQuery) {
        if (searchQuery.isNotBlank()) {
            isSearchExpanded = true
        }
    }

    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded && searchQuery.isBlank()) {
            try {
                searchFocusRequester.requestFocus()
            } catch (_: IllegalStateException) {
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.uiEvents.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    BackHandler(enabled = isSearchExpanded || showTodosSheet || showRegionPicker) {
        if (showRegionPicker) {
            showRegionPicker = false
        } else if (showTodosSheet) {
            showTodosSheet = false
        } else if (isSearchExpanded) {
            isSearchExpanded = false
            viewModel.handleIntent(DiscoverUiIntent.Search(""))
            focusManager.clearFocus()
        }
    }

    Scaffold(
        topBar = {
            DiscoverTopBar(
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                viewMode = viewMode,
                selectedRegion = selectedDiscoveryRegion,
                onOpenRegionPicker = { showRegionPicker = true },
                searchFocusRequester = searchFocusRequester,
                onExpandSearch = { isSearchExpanded = true },
                onOpenManualRss = { showManualRssDialog = true },
                onToggleViewMode = { viewMode = if (viewMode == ViewMode.List) ViewMode.Grid else ViewMode.List },
                onRefresh = { viewModel.handleIntent(DiscoverUiIntent.Refresh) },
                onCloseSearch = {
                    isSearchExpanded = false
                    viewModel.handleIntent(DiscoverUiIntent.Search(""))
                    focusManager.clearFocus()
                },
                onQueryChange = { viewModel.handleIntent(DiscoverUiIntent.Search(it)) },
                onSearchFocusChanged = { if (it) isSearchExpanded = true },
                onSubmitQuery = {
                    val trimmed = searchQuery.trim()
                    if (OpmlManager.looksLikeFeedOrUrl(trimmed) || (!trimmed.contains(' ') && trimmed.contains('.'))) {
                        viewModel.handleIntent(DiscoverUiIntent.SubmitRssUrl(trimmed))
                    }
                },
                onPasteRssClick = {
                    val pasted = clipboardManager?.primaryClip
                        ?.takeIf { it.itemCount > 0 }
                        ?.getItemAt(0)
                        ?.coerceToText(context)
                        ?.toString()
                        ?.trim()
                        .orEmpty()
                    if (pasted.isNotBlank()) {
                        viewModel.handleIntent(DiscoverUiIntent.SubmitRssUrl(pasted))
                    } else {
                        showManualRssDialog = true
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            when (val state = uiState) {
                is DiscoverUiState.Loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                is DiscoverUiState.Error -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.ErrorOutline, null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(16.dp))
                        Text(state.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(24.dp))
                        Button(onClick = { viewModel.handleIntent(DiscoverUiIntent.Refresh) }) {
                            Text("Tentar Novamente")
                        }
                    }
                }
                is DiscoverUiState.Success -> {
                    val hasRssBanner = state.isRssLoading || state.directRssChannel != null || state.rssError != null

                    Column(modifier = Modifier.fillMaxSize()) {
                        if (hasRssBanner) {
                            DirectRssLookupCard(
                                isLoading = state.isRssLoading,
                                channel = state.directRssChannel,
                                error = state.rssError,
                                isSubscribed = state.directRssChannel?.let { state.subscribedChannelIds.contains(it.feedUrl) } == true,
                                onRetry = { viewModel.handleIntent(DiscoverUiIntent.SubmitRssUrl(searchQuery)) },
                                onDismissError = { viewModel.handleIntent(DiscoverUiIntent.ClearRssState) },
                                onOpenChannel = navigateToPodcastAction,
                                onToggleSubscribe = { ch -> viewModel.handleIntent(DiscoverUiIntent.ToggleSubscription(ch)) }
                            )
                        }

                        if (searchQuery.isNotBlank()) {
                            val trimmedQuery = searchQuery.trim()
                            val directRssKey = state.directRssChannel?.feedUrl?.let {
                                AppleDirectorySearchDataSource.normalizeFeedUrlKey(it)
                            }.orEmpty()
                            val localResults = state.searchResults.filterNot {
                                val chKey = AppleDirectorySearchDataSource.normalizeFeedUrlKey(it.feedUrl)
                                state.directRssChannel != null && (it.feedUrl == state.directRssChannel.feedUrl || (directRssKey.isNotBlank() && chKey == directRssKey))
                            }
                            val appleResults = state.appleSearchResults
                            val hasAnyResults = localResults.isNotEmpty() || appleResults.isNotEmpty()
                            val isShortKeyword = !OpmlManager.looksLikeFeedOrUrl(trimmedQuery) &&
                                trimmedQuery.length < AppleDirectorySearchDataSource.MIN_QUERY_LENGTH

                            when {
                                !hasAnyResults && state.isAppleSearching -> {
                                    DiscoverSearchResultsContent(
                                        localResults = emptyList(),
                                        appleResults = emptyList(),
                                        subscribedChannelIds = state.subscribedChannelIds,
                                        isAppleSearching = true,
                                        appleSearchError = null,
                                        viewMode = viewMode,
                                        onNavigateToPodcast = navigateToPodcastAction,
                                        onToggleSubscription = { viewModel.handleIntent(DiscoverUiIntent.ToggleSubscription(it)) },
                                        onRetryAppleSearch = { viewModel.handleIntent(DiscoverUiIntent.RetryAppleSearch) }
                                    )
                                }
                                !hasAnyResults && state.appleSearchError != null && !hasRssBanner -> {
                                    DiscoverAppleErrorEmptyState(
                                        errorMessage = state.appleSearchError,
                                        onClearSearch = { viewModel.handleIntent(DiscoverUiIntent.Search("")) },
                                        onRetryAppleSearch = { viewModel.handleIntent(DiscoverUiIntent.RetryAppleSearch) }
                                    )
                                }
                                !hasAnyResults && !hasRssBanner && isShortKeyword -> {
                                    DiscoverShortKeywordHint()
                                }
                                !hasAnyResults && !hasRssBanner -> {
                                    EmptySearchState(
                                        searchQuery = trimmedQuery,
                                        onClearSearch = { viewModel.handleIntent(DiscoverUiIntent.Search("")) },
                                        onTryAsRssUrl = { viewModel.handleIntent(DiscoverUiIntent.SubmitRssUrl(trimmedQuery)) }
                                    )
                                }
                                hasAnyResults || state.isAppleSearching || state.appleSearchError != null -> {
                                    DiscoverSearchResultsContent(
                                        localResults = localResults,
                                        appleResults = appleResults,
                                        subscribedChannelIds = state.subscribedChannelIds,
                                        isAppleSearching = state.isAppleSearching,
                                        appleSearchError = state.appleSearchError,
                                        viewMode = viewMode,
                                        onNavigateToPodcast = navigateToPodcastAction,
                                        onToggleSubscription = { viewModel.handleIntent(DiscoverUiIntent.ToggleSubscription(it)) },
                                        onRetryAppleSearch = { viewModel.handleIntent(DiscoverUiIntent.RetryAppleSearch) }
                                    )
                                }
                            }
                        } else if (state.curatedChannels.isEmpty() && state.topCharts.isEmpty() && state.featuredChannels.isEmpty()) {
                            DiscoverEmptyCatalogState(
                                onRefresh = { viewModel.handleIntent(DiscoverUiIntent.Refresh) }
                            )
                        } else {
                            DiscoverContent(
                                state = state,
                                viewMode = viewMode,
                                searchQuery = searchQuery,
                                onQueryChange = { viewModel.handleIntent(DiscoverUiIntent.Search(it)) },
                                onCategoryClick = { category ->
                                    viewModel.handleIntent(DiscoverUiIntent.Search(""))
                                    viewModel.handleIntent(DiscoverUiIntent.FilterByCategory(category))
                                },
                                onDurationClick = { duration ->
                                    viewModel.handleIntent(DiscoverUiIntent.FilterBy(state.region, state.language, duration))
                                },
                                onNavigateToPodcast = navigateToPodcastAction,
                                onIntent = viewModel::handleIntent,
                                onOpenTodosSheet = { startInMulti ->
                                    todosSheetStartMulti = startInMulti
                                    showTodosSheet = true
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showManualRssDialog) {
        val rssLoading = (uiState as? DiscoverUiState.Success)?.isRssLoading == true
        ManualRssFeedDialog(
            initialUrl = if (OpmlManager.looksLikeFeedOrUrl(searchQuery)) searchQuery else "",
            isLoading = rssLoading,
            onDismiss = { showManualRssDialog = false },
            onSubmitUrl = { url ->
                isSearchExpanded = true
                viewModel.handleIntent(DiscoverUiIntent.SubmitRssUrl(url))
                showManualRssDialog = false
            }
        )
    }

    if (showTodosSheet) {
        val successState = uiState as? DiscoverUiState.Success
        DiscoverTodosBottomSheet(
            startInMultiSelect = todosSheetStartMulti,
            activeMode = successState?.categoryMode ?: DiscoveryCategoryMode.MIXED,
            selectedCategory = successState?.selectedCategory ?: "Todos",
            selectedCategoryKeys = successState?.selectedCategoryKeys.orEmpty(),
            categoryOptions = successState?.categoryOptions.orEmpty(),
            onDismiss = { showTodosSheet = false },
            onSelectMixed = {
                viewModel.handleIntent(DiscoverUiIntent.Search(""))
                viewModel.handleIntent(DiscoverUiIntent.SetCategoryMode(DiscoveryCategoryMode.MIXED))
            },
            onSelectExpanded = {
                viewModel.handleIntent(DiscoverUiIntent.Search(""))
                viewModel.handleIntent(DiscoverUiIntent.SetCategoryMode(DiscoveryCategoryMode.EXPANDED))
            },
            onApplyMulti = { keys ->
                viewModel.handleIntent(DiscoverUiIntent.Search(""))
                viewModel.handleIntent(DiscoverUiIntent.ApplySelectedCategoryKeys(keys))
            }
        )
    }

    if (showRegionPicker) {
        DiscoveryRegionBottomSheet(
            selectedRegion = selectedDiscoveryRegion,
            onSelectRegion = { region ->
                showRegionPicker = false
                viewModel.handleIntent(DiscoverUiIntent.SelectDiscoveryRegion(region))
            },
            onDismiss = { showRegionPicker = false }
        )
    }
}
