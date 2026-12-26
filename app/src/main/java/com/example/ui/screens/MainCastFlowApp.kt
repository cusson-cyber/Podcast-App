package com.example.ui.screens

import android.util.Base64
import android.widget.Toast
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.player.PlaybackManager
import com.example.data.UserPreferencesRepository
import com.example.ui.components.computeAdaptiveLayoutMetrics
import com.example.ui.viewmodel.CastViewModel
import java.net.URLDecoder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun encodeNavArg(value: String): String =
    Base64.encodeToString(value.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

internal fun decodeNavArg(value: String?): String {
    if (value.isNullOrBlank()) return ""
    return try {
        String(Base64.decode(value, Base64.URL_SAFE), Charsets.UTF_8)
    } catch (e: Exception) {
        try {
            URLDecoder.decode(value, "UTF-8")
        } catch (e2: Exception) {
            value
        }
    }
}

@Composable
fun MainCastFlowApp(
    viewModel: CastViewModel,
    initialTab: String?,
    userPreferencesRepository: UserPreferencesRepository,
    pendingDeepLinkEpisodeId: String? = null,
    pendingDeepLinkStartPositionMs: Long? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val navController = rememberNavController()
    var activeTab by rememberSaveable {
        val sanitized = if (initialTab == "ai_assistant") "filters" else initialTab
        mutableStateOf(sanitized ?: "podcasts")
    }
    var openedPlayerFromForYou by rememberSaveable { mutableStateOf(false) }
    var isCarModeActive by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(initialTab) {
        if (initialTab != null) {
            activeTab = if (initialTab == "ai_assistant") "filters" else initialTab
        }
    }

    val scope = rememberCoroutineScope()

    val allEpisodesState by viewModel.allEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val feedRecommendations by viewModel.feedState.collectAsStateWithLifecycle()
    val historyEpisodesState by viewModel.historyEpisodes.collectAsStateWithLifecycle()

    val profileViewModel = rememberMainProfileViewModel(castViewModel = viewModel)
    val discoverViewModel = rememberMainDiscoverViewModel()
    val profileState by profileViewModel.state.collectAsStateWithLifecycle()
    val rssEpisodesState by viewModel.rssEpisodes.collectAsStateWithLifecycle()

    val audioError by viewModel.audioError.collectAsStateWithLifecycle()

    val activeEpisode by viewModel.activeEpisode.collectAsStateWithLifecycle()
    val isForYouPreview by viewModel.isForYouPreview.collectAsStateWithLifecycle()
    val waitingList by viewModel.waitingList.collectAsStateWithLifecycle()
    val waitingListIds by viewModel.waitingListIds.collectAsStateWithLifecycle()
    val previousEpisodes by viewModel.previousEpisodes.collectAsStateWithLifecycle()
    val interruptedEpisode by viewModel.interruptedEpisode.collectAsStateWithLifecycle()
    val isPlaying by PlaybackManager.isPlaying.collectAsStateWithLifecycle()
    val isEpisodeCompleted by viewModel.isEpisodeCompleted.collectAsStateWithLifecycle()
    val playbackProgress by PlaybackManager.playbackProgress.collectAsStateWithLifecycle()
    val isLoadingAudio by PlaybackManager.isLoadingAudio.collectAsStateWithLifecycle()
    val isMiniPlayerHiddenForFeed by viewModel.isMiniPlayerHiddenForFeed.collectAsStateWithLifecycle()
    val crossDeviceHandoff by viewModel.crossDeviceHandoff.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showMiniPlayerQueueSheet by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.queueEvents.collect { msg ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    LaunchedEffect(audioError) {
        audioError?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearAudioError()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: "home"

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val adaptiveMetrics = computeAdaptiveLayoutMetrics(
            windowWidthDp = maxWidth.value,
            windowHeightDp = maxHeight.value,
            smallestScreenWidthDp = configuration.smallestScreenWidthDp
        )
        val isLandscape = adaptiveMetrics.isLandscape
        val isSplitScreenLandscape = adaptiveMetrics.isSplitScreenLandscape

        LaunchedEffect(isSplitScreenLandscape, currentRoute) {
            if (isSplitScreenLandscape && currentRoute.startsWith("player")) {
                if (openedPlayerFromForYou || activeTab == "feed") {
                    openedPlayerFromForYou = false
                    viewModel.setMiniPlayerHiddenForFeed(false)
                    activeTab = "filters"
                    userPreferencesRepository.saveLastActiveTab("filters")
                }
                navController.popBackStack("home", inclusive = false)
            }
        }

        LaunchedEffect(pendingDeepLinkEpisodeId, pendingDeepLinkStartPositionMs, isSplitScreenLandscape) {
            val targetId = pendingDeepLinkEpisodeId
            if (!targetId.isNullOrBlank()) {
                var resolved = viewModel.resolveEpisodeById(targetId)
                if (resolved == null) {
                    delay(1500)
                    resolved = viewModel.resolveEpisodeById(targetId)
                }
                if (resolved != null) {
                    viewModel.playEpisode(
                        episode = resolved,
                        forceFull = true,
                        initialPosition = pendingDeepLinkStartPositionMs
                    )
                    if (!isSplitScreenLandscape) {
                        val targetRoute = "player/${encodeNavArg(resolved.id)}"
                        if (navController.currentBackStackEntry?.destination?.route != targetRoute) {
                            navController.navigate(targetRoute) {
                                launchSingleTop = true
                            }
                        }
                    } else if (currentRoute != "home") {
                        navController.popBackStack("home", inclusive = false)
                    }
                } else {
                    Toast.makeText(context, "Episódio partilhado não encontrado no catálogo.", Toast.LENGTH_LONG).show()
                }
                onDeepLinkConsumed()
            }
        }

        val showBottomBar = !currentRoute.startsWith("player") && !isLandscape
        var lastNonFeedTab by rememberSaveable {
            mutableStateOf(if (activeTab != "feed") activeTab else "podcasts")
        }

        val onTabSelected: (String) -> Unit = { newTab ->
            openedPlayerFromForYou = false
            if (newTab != "feed") {
                lastNonFeedTab = newTab
            }
            activeTab = newTab
        }

        val onOpenFullPlayerFromForYou: (com.example.data.database.PodcastEpisode) -> Unit = { episode ->
            com.example.data.api.NavigationStagingCache.stageEpisode(episode)
            viewModel.promoteForYouEpisode(episode, forceFull = true)
            if (isSplitScreenLandscape) {
                openedPlayerFromForYou = false
                viewModel.setMiniPlayerHiddenForFeed(false)
                val targetTab = lastNonFeedTab.takeIf { it != "feed" } ?: "filters"
                activeTab = targetTab
                scope.launch { userPreferencesRepository.saveLastActiveTab(targetTab) }
            } else if (episode.id.isNotBlank()) {
                openedPlayerFromForYou = true
                val targetRoute = "player/${encodeNavArg(episode.id)}"
                if (navController.currentBackStackEntry?.destination?.route != targetRoute) {
                    navController.navigate(targetRoute) {
                        launchSingleTop = true
                    }
                }
            }
        }

        val onMinimizeFullPlayer: () -> Unit = {
            val shouldRouteToFilters = openedPlayerFromForYou || activeTab == "feed"
            openedPlayerFromForYou = false
            if (shouldRouteToFilters) {
                viewModel.setMiniPlayerHiddenForFeed(false)
                activeTab = "filters"
                scope.launch { userPreferencesRepository.saveLastActiveTab("filters") }
            }
            if (!navController.popBackStack("home", inclusive = false)) {
                navController.popBackStack()
            }
        }

        val navHostSlot = remember {
            movableContentOf<Dp, Boolean> { bottomPaddingDp, inSplitMode ->
                MainAppNavHost(
                    navController = navController,
                    bottomPaddingDp = bottomPaddingDp,
                    inSplitMode = inSplitMode,
                    activeTab = activeTab,
                    onActiveTabChange = onTabSelected,
                    onOpenFullPlayerFromForYou = onOpenFullPlayerFromForYou,
                    onMinimizeFullPlayer = onMinimizeFullPlayer,
                    viewModel = viewModel,
                    profileViewModel = profileViewModel,
                    discoverViewModel = discoverViewModel,
                    profileState = profileState,
                    allEpisodesState = allEpisodesState,
                    rssEpisodesState = rssEpisodesState,
                    historyEpisodesState = historyEpisodesState,
                    activeEpisode = activeEpisode,
                    waitingListIds = waitingListIds,
                    onEnterCarMode = { isCarModeActive = true }
                )
            }
        }

        val mainSnapshot by PlaybackManager.mainPlaybackSnapshot.collectAsStateWithLifecycle()
        val preservedMainEpisode = mainSnapshot?.episode ?: activeEpisode

        if (isSplitScreenLandscape) {
            MainLandscapeSplitLayout(
                adaptiveMetrics = adaptiveMetrics,
                activeTab = activeTab,
                currentRoute = currentRoute,
                navController = navController,
                scope = scope,
                userPreferencesRepository = userPreferencesRepository,
                onActiveTabChange = onTabSelected,
                navHostSlot = navHostSlot,
                crossDeviceHandoff = crossDeviceHandoff,
                isCarModeActive = isCarModeActive,
                viewModel = viewModel,
                activeEpisode = activeEpisode,
                feedRecommendations = feedRecommendations,
                allEpisodesState = allEpisodesState,
                preservedMainEpisode = preservedMainEpisode,
                onReturnFromForYou = {
                    val targetTab = lastNonFeedTab.takeIf { it != "feed" } ?: "podcasts"
                    if (currentRoute != "home") {
                        navController.popBackStack("home", inclusive = false)
                    }
                    onTabSelected(targetTab)
                    scope.launch { userPreferencesRepository.saveLastActiveTab(targetTab) }
                },
                onEnterCarMode = { isCarModeActive = true }
            )
        } else {
            MainPortraitScaffold(
                adaptiveMetrics = adaptiveMetrics,
                showBottomBar = showBottomBar,
                activeTab = activeTab,
                currentRoute = currentRoute,
                navController = navController,
                scope = scope,
                userPreferencesRepository = userPreferencesRepository,
                onActiveTabChange = onTabSelected,
                navHostSlot = navHostSlot,
                activeEpisode = activeEpisode,
                isMiniPlayerHiddenForFeed = isMiniPlayerHiddenForFeed,
                isPlaying = isPlaying,
                isForYouPreview = isForYouPreview,
                playbackProgress = playbackProgress,
                isLoadingAudio = isLoadingAudio,
                isEpisodeCompleted = isEpisodeCompleted,
                waitingListCount = waitingList.size,
                onOpenQueueSheet = { showMiniPlayerQueueSheet = true },
                crossDeviceHandoff = crossDeviceHandoff,
                isCarModeActive = isCarModeActive,
                viewModel = viewModel
            )
        }

        LaunchedEffect(activeTab, isSplitScreenLandscape) {
            val enteringFeed = activeTab == "feed"
            viewModel.setMiniPlayerHiddenForFeed(enteringFeed)
            if (enteringFeed) {
                if (isSplitScreenLandscape && !PlaybackManager.isForYouPreview.value && PlaybackManager.isPlaying.value) {
                    PlaybackManager.pausePlayback(context)
                }
            } else {
                viewModel.exitForYouPreview()
            }
        }

        MainAppGlobalOverlays(
            viewModel = viewModel,
            isCarModeActive = isCarModeActive,
            onExitCarMode = { isCarModeActive = false },
            activeEpisode = activeEpisode,
            feedRecommendations = feedRecommendations,
            allEpisodesState = allEpisodesState,
            showMiniPlayerQueueSheet = showMiniPlayerQueueSheet,
            onDismissQueueSheet = { showMiniPlayerQueueSheet = false },
            waitingList = waitingList,
            previousEpisodes = previousEpisodes,
            interruptedEpisode = interruptedEpisode,
            snackbarHostState = snackbarHostState,
            showBottomBar = showBottomBar,
            bottomBarHeight = adaptiveMetrics.bottomBarHeight,
            hasMiniPlayer = activeEpisode != null && !isMiniPlayerHiddenForFeed
        )
    }
}
