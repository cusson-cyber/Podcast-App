package com.example.feature.foryou

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.api.NavigationStagingCache
import com.example.data.database.PodcastEpisode
import com.example.feature.discover.MutedShowsStore
import com.example.feature.discover.components.MutedShowUndoBar
import com.example.feature.discover.components.MutedShowsBottomSheet
import com.example.ui.components.rememberAnimatedDynamicArtworkColors
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanPrimary
import com.example.ui.viewmodel.CastViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForYouScreen(
    viewModel: CastViewModel,
    activeTab: String,
    onOpenFullPlayer: (PodcastEpisode) -> Unit,
    onNavigateToPodcast: (String) -> Unit,
    inSplitMode: Boolean = false
) {
    val recommendations by viewModel.feedState.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isPlaying by com.example.core.player.PlaybackManager.isPlaying.collectAsStateWithLifecycle()
    val isEpisodeCompleted by com.example.core.player.PlaybackManager.isEpisodeCompleted.collectAsStateWithLifecycle()
    val isForYouPreview by viewModel.isForYouPreview.collectAsStateWithLifecycle()
    val previewEpisode by viewModel.previewEpisode.collectAsStateWithLifecycle()
    val waitingListIds by viewModel.waitingListIds.collectAsStateWithLifecycle()
    val activePreviewId = if (isForYouPreview) previewEpisode?.id else null

    var showSummary by remember { mutableStateOf<PodcastEpisode?>(null) }
    var showDescription by remember { mutableStateOf<PodcastRecommendation?>(null) }
    var showQueue by remember { mutableStateOf(false) }
    var showAboutApp by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showFiltersPicker by remember { mutableStateOf(false) }
    var showMutedSheet by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { MutedShowsStore.ensureLoaded(context) }
    val mutedShows by MutedShowsStore.mutedShows.collectAsStateWithLifecycle()
    val lastMutedEvent by MutedShowsStore.lastMutedEvent.collectAsStateWithLifecycle()
    LaunchedEffect(lastMutedEvent) {
        if (lastMutedEvent != null) { delay(5000); MutedShowsStore.clearLastMutedEvent() }
    }
    val mediaTools = rememberForYouMediaToolsState()
    val scope = rememberCoroutineScope()

    BackHandler(enabled = showSummary != null || showDescription != null || showQueue || showAboutApp || showCategoryPicker || showFiltersPicker || showMutedSheet) {
        when {
            showMutedSheet -> showMutedSheet = false
            showFiltersPicker -> showFiltersPicker = false
            showCategoryPicker -> showCategoryPicker = false
            showSummary != null -> showSummary = null
            showDescription != null -> showDescription = null
            showQueue -> showQueue = false
            showAboutApp -> showAboutApp = false
        }
    }

    val isSummarizing by viewModel.isSummarizing.collectAsStateWithLifecycle()
    val likedEpisodeIds by viewModel.likedEpisodeIds.collectAsStateWithLifecycle()
    val savedEpisodeIds by viewModel.savedEpisodeIds.collectAsStateWithLifecycle()
    val historyEpisodes by viewModel.historyEpisodes.collectAsStateWithLifecycle()
    val dataSaverEnabled by viewModel.dataSaverEnabled.collectAsStateWithLifecycle()

    val originState by viewModel.forYouExternal.feedOriginState.collectAsStateWithLifecycle()
    val aiHooks by viewModel.forYouExternal.aiHooks.collectAsStateWithLifecycle()
    val loadingHookId by viewModel.forYouExternal.loadingHookId.collectAsStateWithLifecycle()
    val durationFilter by viewModel.forYouExternal.durationFilter.collectAsStateWithLifecycle()
    val languageFilter by viewModel.forYouExternal.languageFilter.collectAsStateWithLifecycle()
    val countryFilter by viewModel.forYouExternal.countryFilter.collectAsStateWithLifecycle()
    val pagerResetNonce by viewModel.forYouPagerResetNonce.collectAsStateWithLifecycle()

    val filteredRecommendations = remember(recommendations, selectedCategory, durationFilter, languageFilter, countryFilter, mutedShows) {
        viewModel.forYouExternal.filterRecommendations(
            items = recommendations,
            category = selectedCategory,
            duration = durationFilter,
            language = languageFilter,
            country = countryFilter
        ).distinctBy { it.id }.filterNot { MutedShowsStore.isMuted(it.feedUrl, it.author, mutedShows) }
    }
    val pagerState = key(selectedCategory, durationFilter, languageFilter, countryFilter, pagerResetNonce) {
        val safeInitialPage = if (filteredRecommendations.isEmpty()) 0 else {
            viewModel.activeRecommendationIndex.value.coerceIn(0, filteredRecommendations.lastIndex)
        }
        rememberPagerState(
            initialPage = safeInitialPage,
            pageCount = { filteredRecommendations.size }
        )
    }
    val haptic = LocalHapticFeedback.current
    val userSession by viewModel.userSessionState.collectAsStateWithLifecycle()
    val autoPlayNext = userSession.autoPlayNext

    val subscribedChannels by viewModel.subscribedChannels.collectAsStateWithLifecycle()
    val subscribedChannelUrls = remember(subscribedChannels) { subscribedChannels.map { it.feedUrl }.toSet() }

    var anchoredEpisodeId by remember(selectedCategory, durationFilter, languageFilter, countryFilter, pagerResetNonce) {
        mutableStateOf<String?>(null)
    }
    var lastAnchoredFeedIds by remember(selectedCategory, durationFilter, languageFilter, countryFilter, pagerResetNonce) {
        mutableStateOf<List<String>>(emptyList())
    }
    val currentFeedIds = remember(filteredRecommendations) { filteredRecommendations.map { it.id } }

    LaunchedEffect(currentFeedIds, pagerState.isScrollInProgress, selectedCategory, durationFilter, languageFilter, countryFilter, pagerResetNonce) {
        if (filteredRecommendations.isEmpty()) {
            anchoredEpisodeId = null
            lastAnchoredFeedIds = emptyList()
            return@LaunchedEffect
        }
        if (pagerState.isScrollInProgress) return@LaunchedEffect
        if (currentFeedIds != lastAnchoredFeedIds) {
            lastAnchoredFeedIds = currentFeedIds
            val currentAnchor = anchoredEpisodeId
            if (currentAnchor != null) {
                val anchoredIdx = filteredRecommendations.indexOfFirst { it.id == currentAnchor }
                if (anchoredIdx in filteredRecommendations.indices) {
                    if (pagerState.currentPage != anchoredIdx) {
                        runCatching { pagerState.scrollToPage(anchoredIdx) }
                    }
                    viewModel.setActiveRecommendationIndex(anchoredIdx)
                    return@LaunchedEffect
                }
            }
            val targetIdx = if (isForYouPreview && previewEpisode != null) {
                val previewIdx = filteredRecommendations.indexOfFirst { it.id == previewEpisode?.id }
                if (previewIdx in filteredRecommendations.indices) previewIdx
                else pagerState.currentPage.coerceIn(0, filteredRecommendations.lastIndex)
            } else {
                pagerState.currentPage.coerceIn(0, filteredRecommendations.lastIndex)
            }
            if (pagerState.currentPage != targetIdx) {
                runCatching { pagerState.scrollToPage(targetIdx) }
            }
            anchoredEpisodeId = filteredRecommendations.getOrNull(targetIdx)?.id
            viewModel.setActiveRecommendationIndex(targetIdx)
        }
    }

    var pendingKeyMomentSeek by remember { mutableStateOf<Pair<String, Long>?>(null) }
    LaunchedEffect(activePreviewId, isPlaying, pendingKeyMomentSeek) {
        val pending = pendingKeyMomentSeek ?: return@LaunchedEffect
        if (activePreviewId == pending.first) {
            delay(120)
            viewModel.seekToMs(pending.second.toInt())
            pendingKeyMomentSeek = null
        }
    }

    val isListAnchored = currentFeedIds == lastAnchoredFeedIds
    val settledRecId = if (pagerState.isScrollInProgress || !isListAnchored) null else {
        filteredRecommendations.getOrNull(pagerState.currentPage)?.id
    }
    LaunchedEffect(
        pagerState.currentPage,
        pagerState.isScrollInProgress,
        dataSaverEnabled,
        activeTab,
        settledRecId
    ) {
        if (activeTab == "feed" && !pagerState.isScrollInProgress && !dataSaverEnabled && settledRecId != null) {
            val page = pagerState.currentPage
            val currentRec = filteredRecommendations.getOrNull(page)
            if (currentRec != null && currentRec.audio.isNotBlank()) {
                delay(450)
                if (activeTab == "feed" && pagerState.currentPage == page && !pagerState.isScrollInProgress) {
                    val episode = currentRec.toPodcastEpisode()
                    NavigationStagingCache.stageEpisode(episode)
                    val currentPreview = previewEpisode
                    if (episode.audioUrl.isNotBlank() && (!isForYouPreview || currentPreview?.id != episode.id)) {
                        viewModel.playForYouPreview(episode)
                    }
                }
            }
        }
    }

    LaunchedEffect(pagerState.currentPage, pagerState.isScrollInProgress, currentFeedIds) {
        if (!pagerState.isScrollInProgress && filteredRecommendations.isNotEmpty()) {
            val page = pagerState.currentPage.coerceIn(0, filteredRecommendations.lastIndex)
            val settled = filteredRecommendations.getOrNull(page)
            if (currentFeedIds == lastAnchoredFeedIds && settled != null && settled.id.isNotBlank()) {
                anchoredEpisodeId = settled.id
            }
            viewModel.setActiveRecommendationIndex(page)
            settled?.let { currentRec ->
                if (currentRec.id.isNotBlank()) {
                    viewModel.onEpisodeViewed(currentRec.id)
                }
            }
        }
    }

    val latestIsForYouPreview by rememberUpdatedState(isForYouPreview)
    val latestFilteredRecs by rememberUpdatedState(filteredRecommendations)
    LaunchedEffect(autoPlayNext, activeTab) {
        if (autoPlayNext && activeTab == "feed") {
            com.example.core.player.PlaybackManager.onPlaybackEnded.collect {
                val recs = latestFilteredRecs
                if (latestIsForYouPreview && pagerState.currentPage < recs.size - 1) {
                    com.example.core.player.PlaybackManager.playAutoplayBeep()
                    delay(1200)
                    scope.launch {
                        val nextPage = pagerState.currentPage + 1
                        if (nextPage in recs.indices && nextPage < pagerState.pageCount) {
                            runCatching {
                                pagerState.animateScrollToPage(
                                    page = nextPage,
                                    animationSpec = tween(durationMillis = 800, easing = LinearOutSlowInEasing)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    var lastAutoRefreshTailId by remember(selectedCategory, durationFilter, languageFilter, countryFilter, pagerResetNonce) {
        mutableStateOf<String?>(null)
    }
    LaunchedEffect(
        pagerState.currentPage,
        filteredRecommendations.size,
        activeTab,
        originState.isSearchingExternal
    ) {
        if (activeTab == "feed" &&
            !originState.isSearchingExternal &&
            filteredRecommendations.size >= 5 &&
            pagerState.currentPage >= filteredRecommendations.size - 1
        ) {
            val tailId = filteredRecommendations.lastOrNull()?.id
            if (tailId != null && tailId != lastAutoRefreshTailId) {
                delay(300)
                if (pagerState.currentPage >= filteredRecommendations.size - 1 &&
                    !originState.isSearchingExternal
                ) {
                    lastAutoRefreshTailId = tailId
                    viewModel.loadMoreForYouSilently()
                }
            }
        }
    }

    val sheetCategories by viewModel.lydraSheetRepository.categories.collectAsStateWithLifecycle()
    val customCategoryOrder by viewModel.forYouExternal.categoryOrder.collectAsStateWithLifecycle()
    val categories = remember(sheetCategories, customCategoryOrder) {
        viewModel.forYouExternal.mergeCategoriesWithOrder(
            baseCategories = CategoryMapper.mergeCategories(sheetCategories),
            customOrder = customCategoryOrder
        )
    }
    val safeCurrentPage = if (filteredRecommendations.isEmpty()) 0 else {
        pagerState.currentPage.coerceIn(0, filteredRecommendations.lastIndex)
    }
    val currentRec = remember(
        filteredRecommendations,
        safeCurrentPage,
        anchoredEpisodeId,
        pagerState.isScrollInProgress,
        isListAnchored
    ) {
        if (!pagerState.isScrollInProgress && !isListAnchored && anchoredEpisodeId != null) {
            filteredRecommendations.firstOrNull { it.id == anchoredEpisodeId }
                ?: filteredRecommendations.getOrNull(safeCurrentPage)
        } else {
            filteredRecommendations.getOrNull(safeCurrentPage)
        }
    }

    val dynamicArtwork = rememberAnimatedDynamicArtworkColors(
        imageUrl = currentRec?.imageUrl,
        defaultBg = CleanBackground,
        defaultAccent = CleanPrimary,
        debounceMs = 600L,
        animationDurationMs = 1200
    )
    val animatedBgColor = dynamicArtwork.backgroundColor
    val animatedAccentColor = dynamicArtwork.accentColor
    val pillPalette = rememberForYouPillPalette(
        artworkBgColor = animatedBgColor,
        artworkAccentColor = animatedAccentColor
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanBackground)
    ) {
        if (currentRec != null) {
            val bgImageRequest = remember(currentRec.imageUrl) {
                currentRec.imageUrl.takeIf { it.isNotBlank() }?.let { url ->
                    ImageRequest.Builder(context)
                        .data(url)
                        .size(360)
                        .crossfade(true)
                        .build()
                }
            }
            Box(modifier = Modifier.fillMaxSize()) {
                if (bgImageRequest != null) {
                    AsyncImage(
                        model = bgImageRequest,
                        contentDescription = null,
                        onSuccess = { dynamicArtwork.onDrawableLoaded(it.result.drawable) },
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(0.28f),
                        contentScale = ContentScale.Crop
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    animatedBgColor.copy(alpha = 0.45f),
                                    animatedBgColor.copy(alpha = 0.88f),
                                    CleanBackground
                                )
                            )
                        )
                )
            }
        }

        val isLandscape = maxHeight < 540.dp
        val isLargeScreen = !isLandscape && maxWidth >= 600.dp
        val isCompactHeight = maxHeight < 680.dp
        val onJumpToKeyMoment: (PodcastRecommendation, Long) -> Unit = { rec, targetMs ->
            val clampedTargetMs = targetMs.coerceIn(0L, Int.MAX_VALUE.toLong())
            if (rec.audio.isNotBlank()) {
                val ep = rec.toPodcastEpisode()
                NavigationStagingCache.stageEpisode(ep)
                if (activePreviewId == rec.id) {
                    viewModel.seekToMs(clampedTargetMs.toInt())
                    if (!isPlaying) viewModel.toggleForYouPreviewPlayPause(ep)
                } else {
                    pendingKeyMomentSeek = rec.id to clampedTargetMs
                    viewModel.playForYouPreview(ep)
                }
            }
        }
        val onMoreLikeThis: (PodcastRecommendation) -> Unit = { rec ->
            viewModel.forYouExternal.boostSimilar(rec) {
                viewModel.loadMoreForYouSilently()
            }
        }

        if (!isLandscape) {
            ForYouPortraitLayout(
                viewModel = viewModel, selectedCategory = selectedCategory, originState = originState,
                autoPlayNext = autoPlayNext, recommendations = recommendations, filteredRecommendations = filteredRecommendations,
                currentRec = currentRec, pagerState = pagerState, isPlaying = isPlaying, isEpisodeCompleted = isEpisodeCompleted,
                activePreviewId = activePreviewId, likedEpisodeIds = likedEpisodeIds, savedEpisodeIds = savedEpisodeIds,
                waitingListIds = waitingListIds, subscribedChannelUrls = subscribedChannelUrls, isSummarizing = isSummarizing,
                animatedAccentColor = animatedAccentColor, pillPalette = pillPalette, context = context, haptic = haptic,
                onOpenCategoryPicker = { showCategoryPicker = true }, durationFilter = durationFilter, languageFilter = languageFilter,
                countryFilter = countryFilter,
                onOpenFiltersPicker = { showFiltersPicker = true }, onRetryExternal = { viewModel.retryForYouExternalFallback() },
                onOpenFullPlayer = onOpenFullPlayer, onNavigateToPodcast = onNavigateToPodcast,
                onShowAboutApp = { showAboutApp = true }, onShowDescription = { showDescription = it },
                onShowSummary = { showSummary = it }, onShowQueue = { showQueue = true }, mediaTools = mediaTools,
                applyNavigationBarPadding = inSplitMode, isLargeScreen = isLargeScreen, isCompactHeight = isCompactHeight
            )
        } else {
            ForYouLandscapeLayout(
                viewModel = viewModel, selectedCategory = selectedCategory, originState = originState,
                autoPlayNext = autoPlayNext, filteredRecommendations = filteredRecommendations, currentRec = currentRec,
                pagerState = pagerState, isPlaying = isPlaying, isEpisodeCompleted = isEpisodeCompleted, activePreviewId = activePreviewId,
                likedEpisodeIds = likedEpisodeIds, savedEpisodeIds = savedEpisodeIds, waitingListIds = waitingListIds,
                isSummarizing = isSummarizing, animatedAccentColor = animatedAccentColor, pillPalette = pillPalette,
                context = context, haptic = haptic, onOpenCategoryPicker = { showCategoryPicker = true },
                durationFilter = durationFilter, languageFilter = languageFilter, countryFilter = countryFilter,
                onOpenFiltersPicker = { showFiltersPicker = true }, onRetryExternal = { viewModel.retryForYouExternalFallback() },
                onOpenFullPlayer = onOpenFullPlayer, onNavigateToPodcast = onNavigateToPodcast,
                onShowAboutApp = { showAboutApp = true }, onShowDescription = { showDescription = it },
                onShowSummary = { showSummary = it }, onShowQueue = { showQueue = true }, mediaTools = mediaTools
            )
        }

        if (showCategoryPicker) {
            ForYouCategoryPickerSheet(
                categories = categories,
                selectedCategory = selectedCategory,
                pillPalette = pillPalette,
                onCategorySelected = { category -> viewModel.updateSelectedCategory(category) },
                onReorderCategories = { reordered -> viewModel.forYouExternal.updateCategoryOrder(reordered) },
                onDismiss = { showCategoryPicker = false }
            )
        }

        if (showFiltersPicker) {
            ForYouFiltersPickerSheet(
                durationFilter = durationFilter,
                languageFilter = languageFilter,
                countryFilter = countryFilter,
                isUsingExternal = originState.isUsingExternalCatalog || originState.isSearchingExternal,
                pillPalette = pillPalette,
                onDurationSelected = { viewModel.forYouExternal.updateDurationFilter(it) },
                onLanguageSelected = { viewModel.forYouExternal.updateLanguageFilter(it) },
                onCountrySelected = { viewModel.forYouExternal.updateCountryFilter(it) },
                onForceExternalSearch = {
                    viewModel.forYouExternal.forceExternalSearch(selectedCategory) { viewModel.updateSelectedCategory(it) }
                    viewModel.retryForYouExternalFallback()
                },
                mutedCount = mutedShows.size,
                onOpenMutedShows = { showMutedSheet = true },
                onDismiss = { showFiltersPicker = false }
            )
        }
        if (showMutedSheet) {
            MutedShowsBottomSheet(
                mutedShows = mutedShows,
                onUnmute = { MutedShowsStore.unmute(context, it.key) },
                onUnmuteAll = { MutedShowsStore.unmuteAll(context) },
                onDismiss = { showMutedSheet = false }
            )
        }
        MutedShowUndoBar(
            entry = lastMutedEvent,
            onUndo = { MutedShowsStore.unmute(context, it.key) },
            onDismiss = { MutedShowsStore.clearLastMutedEvent() },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp)
        )

        ForYouDialogsHost(
            showQueue = showQueue,
            showAboutApp = showAboutApp,
            showSummary = showSummary,
            showDescription = showDescription,
            recommendations = recommendations,
            filteredRecommendations = filteredRecommendations,
            currentIndex = pagerState.currentPage,
            historyEpisodes = historyEpisodes,
            isSummarizing = isSummarizing,
            isPlaying = isPlaying,
            isEpisodeCompleted = isEpisodeCompleted,
            activePreviewEpisodeId = activePreviewId,
            aiHooks = aiHooks,
            loadingHookId = loadingHookId,
            haptic = haptic,
            context = context,
            onDismissQueue = { showQueue = false },
            onDismissAboutApp = { showAboutApp = false },
            onDismissSummary = { showSummary = null },
            onDismissDescription = { showDescription = null },
            onSelectQueueEpisode = { index ->
                scope.launch {
                    if (index in filteredRecommendations.indices) {
                        runCatching { pagerState.animateScrollToPage(index) }
                    }
                    showQueue = false
                }
            },
            onPlayHistoryEpisode = { episode ->
                viewModel.promoteForYouEpisode(episode, forceFull = true)
                showQueue = false
            },
            onSaveSummaryOffline = { episodeId -> viewModel.toggleSaveOffline(episodeId) },
            onGenerateSummary = { episode -> viewModel.generateEpisodeSummary(episode, forceRefresh = true) },
            onRequestAiHook = { rec -> viewModel.forYouExternal.generateAiHook(rec) },
            onJumpToKeyMoment = onJumpToKeyMoment,
            onMoreLikeThis = onMoreLikeThis,
            onTogglePlayPause = { rec -> viewModel.toggleForYouPreviewPlayPause(rec.toPodcastEpisode()) },
            onOpenFullPlayer = onOpenFullPlayer
        )
        ForYouTranscriptAndChaptersHost(viewModel, currentRec, activePreviewId, isPlaying, mediaTools, onJumpToKeyMoment)
    }
}
