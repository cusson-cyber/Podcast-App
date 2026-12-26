package com.example.ui.screens

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.ManualRssFeedDialog
import com.example.ui.components.rememberOpmlLaunchers
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.viewmodel.CastViewModel
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PodcastsTabScreen(
    viewModel: CastViewModel,
    onNavigateToDiscover: () -> Unit,
    onNavigateToChannelDetails: (String) -> Unit,
    onNavigateToFolderDetails: (String) -> Unit,
    onNavigateToFolders: () -> Unit,
    onNavigateToPlaylists: () -> Unit,
    onNavigateToSettings: () -> Unit = {},
    onNavigateToRadios: () -> Unit = {},
    onNavigateToLiveRoom: () -> Unit = {},
    onEpisodeDetail: (com.example.data.database.PodcastEpisode) -> Unit = { viewModel.playEpisode(it) }
) {
    val rawSavedFeeds by viewModel.filteredFeeds.collectAsStateWithLifecycle()
    val savedFeeds = remember(rawSavedFeeds) { rawSavedFeeds.distinctBy { it.feedUrl } }
    val allSubscribed by viewModel.subscribedChannels.collectAsStateWithLifecycle()
    val channelStats by viewModel.channelStats.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val layoutMode by viewModel.layoutMode.collectAsStateWithLifecycle()
    val selectedSortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val selectedFolderId by viewModel.selectedFolderId.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.podcastsSelectedCategory.collectAsStateWithLifecycle()

    val newEpisodesCount by viewModel.newEpisodesCount.collectAsStateWithLifecycle()

    var isSearchExpanded by remember { mutableStateOf(searchQuery.isNotEmpty()) }
    LaunchedEffect(searchQuery) {
        if (searchQuery.isNotEmpty()) isSearchExpanded = true
    }
    var showSortDialog by remember { mutableStateOf(false) }

    var draggedFeedUrl by remember { mutableStateOf<String?>(null) }
    var dragGrabOffsetFromItem by remember { mutableStateOf(Offset.Zero) }
    var dragPointerPos by remember { mutableStateOf(Offset.Zero) }
    var lastDraggedTranslation by remember { mutableStateOf(Offset.Zero) }
    var lastSwapTargetUrl by remember { mutableStateOf<String?>(null) }
    var lastDragEndElapsedMs by remember { mutableStateOf(0L) }
    val lazyGridState = rememberLazyGridState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val categories = remember(allSubscribed) {
        listOf("Todos") + allSubscribed.map { it.category }.distinct().filter { it.isNotBlank() }
    }

    LaunchedEffect(allSubscribed, selectedCategory) {
        if (selectedCategory != "Todos" &&
            allSubscribed.isNotEmpty() &&
            allSubscribed.none { it.category.equals(selectedCategory, ignoreCase = true) }
        ) {
            viewModel.updatePodcastsSelectedCategory("Todos")
        }
    }

    val maxLineSpan = if (layoutMode == "grid_small") 3 else if (layoutMode == "grid_big") 2 else 1

    var isOptionsMenuExpanded by remember { mutableStateOf(false) }
    var showAddRssDialog by remember { mutableStateOf(false) }
    var isAddingManualRss by remember { mutableStateOf(false) }
    var showGlobalSearch by remember { mutableStateOf(false) }
    val (launchImportOpml, launchExportOpml) = rememberOpmlLaunchers(viewModel)
    val tabContext = LocalContext.current

    Scaffold(
        topBar = {
            PodcastsTabTopBar(
                channelsCount = savedFeeds.size,
                newEpisodesCount = newEpisodesCount,
                isSearchExpanded = isSearchExpanded,
                onSearchExpandedChange = { isSearchExpanded = it },
                searchQuery = searchQuery,
                onSearchQueryChange = { viewModel.updateSearchQuery(it) },
                isOptionsMenuExpanded = isOptionsMenuExpanded,
                onOptionsMenuExpandedChange = { isOptionsMenuExpanded = it },
                layoutMode = layoutMode,
                onUpdateLayoutMode = { viewModel.updateLayoutMode(it) },
                onRefreshLibrary = { viewModel.refreshLibrary() },
                onOpenSortDialog = { showSortDialog = true },
                onOpenAddRssDialog = { showAddRssDialog = true },
                onLaunchImportOpml = launchImportOpml,
                onLaunchExportOpml = launchExportOpml,
                onNavigateToFolders = onNavigateToFolders,
                onNavigateToSettings = onNavigateToSettings,
                onOpenGlobalSearch = { showGlobalSearch = true }
            )
        }
    ) { paddingValues ->
        val currentSavedFeeds by rememberUpdatedState(savedFeeds)
        val currentDragPointerPos by rememberUpdatedState(dragPointerPos)

        LaunchedEffect(savedFeeds) {
            lastSwapTargetUrl = null
        }

        val edgeScrollThresholdPx = with(density) { 56.dp.toPx() }
        val maxAutoScrollPx = with(density) { 10.dp.toPx() }
        LaunchedEffect(draggedFeedUrl) {
            while (draggedFeedUrl != null) {
                val viewportHeight = lazyGridState.layoutInfo.viewportSize.height.toFloat()
                if (viewportHeight > 0f) {
                    val pointerY = currentDragPointerPos.y
                    val scrollDelta = when {
                        pointerY < edgeScrollThresholdPx -> {
                            val ratio = ((edgeScrollThresholdPx - pointerY) / edgeScrollThresholdPx).coerceIn(0f, 1f)
                            -maxAutoScrollPx * ratio
                        }
                        pointerY > viewportHeight - edgeScrollThresholdPx -> {
                            val ratio = ((pointerY - (viewportHeight - edgeScrollThresholdPx)) / edgeScrollThresholdPx).coerceIn(0f, 1f)
                            maxAutoScrollPx * ratio
                        }
                        else -> 0f
                    }
                    if (scrollDelta != 0f) {
                        lazyGridState.scrollBy(scrollDelta)
                    }
                }
                delay(16L)
            }
        }

        LazyVerticalGrid(
            state = lazyGridState,
            columns = GridCells.Fixed(maxLineSpan),
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(CleanBackground)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downPos = down.position
                        val hitItem = lazyGridState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                            val keyStr = item.key.toString()
                            if (!keyStr.startsWith("channel_")) return@firstOrNull false
                            val left = item.offset.x.toFloat()
                            val top = item.offset.y.toFloat()
                            val right = left + item.size.width.toFloat()
                            val bottom = top + item.size.height.toFloat()
                            downPos.x in left..right && downPos.y in top..bottom
                        } ?: return@awaitEachGesture

                        val feedUrl = hitItem.key.toString().removePrefix("channel_")
                        if (feedUrl.isBlank()) return@awaitEachGesture

                        val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture

                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        draggedFeedUrl = feedUrl
                        dragGrabOffsetFromItem = longPress.position - Offset(
                            hitItem.offset.x.toFloat(),
                            hitItem.offset.y.toFloat()
                        )
                        dragPointerPos = longPress.position
                        lastDraggedTranslation = Offset.Zero
                        lastSwapTargetUrl = null

                        try {
                            drag(longPress.id) { change ->
                                if (change.positionChange() != Offset.Zero) {
                                    change.consume()
                                }
                                dragPointerPos = change.position
                                val activeDrag = draggedFeedUrl ?: return@drag
                                val targetItem = lazyGridState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                    val keyStr = item.key.toString()
                                    if (!keyStr.startsWith("channel_")) return@firstOrNull false
                                    val left = item.offset.x.toFloat()
                                    val top = item.offset.y.toFloat()
                                    val right = left + item.size.width.toFloat()
                                    val bottom = top + item.size.height.toFloat()
                                    dragPointerPos.x in left..right && dragPointerPos.y in top..bottom
                                }
                                val targetUrl = targetItem?.key?.toString()?.removePrefix("channel_")
                                if (!targetUrl.isNullOrBlank() &&
                                    targetUrl != activeDrag &&
                                    targetUrl != lastSwapTargetUrl
                                ) {
                                    val feedsSnapshot = currentSavedFeeds
                                    val fromIdx = feedsSnapshot.indexOfFirst { it.feedUrl == activeDrag }
                                    val toIdx = feedsSnapshot.indexOfFirst { it.feedUrl == targetUrl }
                                    if (fromIdx != -1 && toIdx != -1 && fromIdx != toIdx) {
                                        lastSwapTargetUrl = targetUrl
                                        viewModel.reorderSubscribedChannels(activeDrag, targetUrl)
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            }
                        } finally {
                            lastDragEndElapsedMs = SystemClock.elapsedRealtime()
                            draggedFeedUrl = null
                            dragGrabOffsetFromItem = Offset.Zero
                            lastDraggedTranslation = Offset.Zero
                            lastSwapTargetUrl = null
                        }
                    }
                }
                .testTag("podcasts_grid"),
            contentPadding = PaddingValues(bottom = 120.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    PodcastsTabTopicsRow(
                        viewModel = viewModel,
                        categories = categories,
                        selectedCategory = selectedCategory,
                        selectedFolderId = selectedFolderId,
                        onClearFilters = { viewModel.clearPodcastsFilters() },
                        onSelectCategory = { category ->
                            viewModel.updatePodcastsSelectedCategory(
                                if (selectedCategory.equals(category, ignoreCase = true)) "Todos" else category
                            )
                        },
                        onNavigateToRadios = onNavigateToRadios,
                        onNavigateToLiveRoom = onNavigateToLiveRoom
                    )

                    PodcastsTabFoldersSection(
                        viewModel = viewModel,
                        selectedFolderId = selectedFolderId,
                        onNavigateToFolders = onNavigateToFolders,
                        onNavigateToFolderDetails = onNavigateToFolderDetails
                    )
                }
            }

            if (savedFeeds.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 60.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.Podcasts, null, modifier = Modifier.size(64.dp), tint = CleanOutline.copy(alpha = 0.25f))
                        Spacer(modifier = Modifier.height(16.dp))
                        if (allSubscribed.isNotEmpty()) {
                            Text(
                                "Nenhum podcast corresponde aos filtros ativos",
                                color = CleanTextPrimary,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    isSearchExpanded = false
                                    viewModel.clearPodcastsFilters()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary)
                            ) {
                                Text("Mostrar todos (${allSubscribed.size})")
                            }
                        } else {
                            Text("Ainda não tens podcasts guardados", color = CleanTextSecondary, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(onClick = onNavigateToDiscover, colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary)) {
                                Text("Descobrir Podcasts")
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(savedFeeds, key = { _, feed -> "channel_${feed.feedUrl}" }) { _, feed ->
                    val stats = channelStats[feed.feedUrl]
                    val unplayedCount = stats?.unplayedCount ?: 0
                    val hasNew = stats?.hasNew ?: false
                    val progress = stats?.progress ?: 0f
                    val isDraggingThis = draggedFeedUrl == feed.feedUrl

                    val itemScale by animateFloatAsState(
                        targetValue = if (isDraggingThis) 1.03f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "item_scale"
                    )
                    val itemElevation by animateDpAsState(
                        targetValue = if (isDraggingThis) 10.dp else 0.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label = "item_elevation"
                    )

                    val currentSlotTranslation = if (isDraggingThis) {
                        val currentItemInfo = lazyGridState.layoutInfo.visibleItemsInfo.firstOrNull {
                            it.key == "channel_${feed.feedUrl}"
                        }
                        if (currentItemInfo != null) {
                            val slotTopLeft = Offset(currentItemInfo.offset.x.toFloat(), currentItemInfo.offset.y.toFloat())
                            val desiredTopLeft = dragPointerPos - dragGrabOffsetFromItem
                            (desiredTopLeft - slotTopLeft).also { lastDraggedTranslation = it }
                        } else {
                            lastDraggedTranslation
                        }
                    } else {
                        Offset.Zero
                    }

                    val itemPlacementModifier = if (isDraggingThis) {
                        Modifier
                    } else {
                        Modifier.animateItem(
                            placementSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    }

                    val reorderModifier = itemPlacementModifier
                        .zIndex(if (isDraggingThis) 12f else 0f)
                        .graphicsLayer {
                            scaleX = itemScale
                            scaleY = itemScale
                            translationX = currentSlotTranslation.x
                            translationY = currentSlotTranslation.y
                        }

                    val cardBorder = if (isDraggingThis) {
                        BorderStroke(1.5.dp, CleanPrimary.copy(alpha = 0.75f))
                    } else {
                        BorderStroke(1.dp, CleanOutline.copy(alpha = 0.14f))
                    }
                    val itemShape = RoundedCornerShape(if (layoutMode == "list") 14.dp else 10.dp)
                    val onCardClick = {
                        val elapsedSinceDrag = SystemClock.elapsedRealtime() - lastDragEndElapsedMs
                        if (draggedFeedUrl == null && elapsedSinceDrag > 250L) {
                            onNavigateToChannelDetails(feed.feedUrl)
                        }
                    }

                    if (layoutMode == "list") {
                        PodcastChannelListCard(
                            feed = feed,
                            progress = progress,
                            hasNew = hasNew,
                            unplayedCount = unplayedCount,
                            isDraggingThis = isDraggingThis,
                            itemElevation = itemElevation,
                            itemShape = itemShape,
                            cardBorder = cardBorder,
                            modifier = reorderModifier,
                            onClick = onCardClick
                        )
                    } else {
                        PodcastChannelGridCard(
                            feed = feed,
                            progress = progress,
                            hasNew = hasNew,
                            unplayedCount = unplayedCount,
                            itemElevation = itemElevation,
                            itemShape = itemShape,
                            cardBorder = cardBorder,
                            modifier = reorderModifier,
                            onClick = onCardClick
                        )
                    }
                }
            }
        }
    }

    if (showSortDialog) {
        PodcastsSortDialog(
            selectedSortOrder = selectedSortOrder,
            onDismiss = { showSortDialog = false },
            onSelectSortOrder = { viewModel.updateSortOrder(it) }
        )
    }

    if (showAddRssDialog) {
        ManualRssFeedDialog(
            isLoading = isAddingManualRss,
            onDismiss = { showAddRssDialog = false },
            onSubmitUrl = { url ->
                isAddingManualRss = true
                viewModel.subscribeManualRssFeed(url) { result ->
                    isAddingManualRss = false
                    result.onSuccess { channel ->
                        showAddRssDialog = false
                        Toast.makeText(tabContext, "Subscrito: ${channel.title}", Toast.LENGTH_LONG).show()
                    }.onFailure { err ->
                        Toast.makeText(
                            tabContext,
                            err.message ?: "Não foi possível adicionar este link RSS.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    GlobalSearchSheet(
        viewModel = viewModel,
        visible = showGlobalSearch,
        onDismiss = { showGlobalSearch = false },
        onNavigateToChannelDetails = onNavigateToChannelDetails,
        onEpisodeDetail = onEpisodeDetail
    )
}
