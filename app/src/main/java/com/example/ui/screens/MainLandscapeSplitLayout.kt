package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.example.core.player.PlaybackHandoffCandidate
import com.example.data.UserPreferencesRepository
import com.example.data.database.PodcastEpisode
import com.example.feature.foryou.PodcastRecommendation
import com.example.ui.components.AdaptiveLayoutMetrics
import com.example.ui.components.CrossDeviceHandoffBanner
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSecondary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.IndustrialPlay
import com.example.ui.viewmodel.CastViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun MainLandscapeSplitLayout(
    adaptiveMetrics: AdaptiveLayoutMetrics,
    activeTab: String,
    currentRoute: String,
    navController: NavHostController,
    scope: CoroutineScope,
    userPreferencesRepository: UserPreferencesRepository,
    onActiveTabChange: (String) -> Unit,
    navHostSlot: @Composable (Dp, Boolean) -> Unit,
    crossDeviceHandoff: PlaybackHandoffCandidate?,
    isCarModeActive: Boolean,
    viewModel: CastViewModel,
    activeEpisode: PodcastEpisode?,
    feedRecommendations: List<PodcastRecommendation>,
    allEpisodesState: List<PodcastEpisode>,
    preservedMainEpisode: PodcastEpisode? = activeEpisode,
    onReturnFromForYou: () -> Unit = {
        if (currentRoute != "home") {
            navController.popBackStack("home", inclusive = false)
        }
        onActiveTabChange("podcasts")
    },
    onEnterCarMode: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanBackground)
    ) {
        // Ergonomic Navigation Rail (Left Edge)
        NavigationRail(
            containerColor = CleanSurface,
            header = {
                if (!adaptiveMetrics.isCompactHeightLandscape) {
                    Icon(
                        Icons.Filled.Podcasts,
                        contentDescription = "LydraCast",
                        tint = CleanPrimary,
                        modifier = Modifier
                            .padding(top = 12.dp, bottom = 8.dp)
                            .size(30.dp)
                    )
                }
            },
            modifier = Modifier
                .width(adaptiveMetrics.navigationRailWidth)
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (adaptiveMetrics.isCompactHeightLandscape) {
                    Arrangement.SpaceEvenly
                } else {
                    Arrangement.Center
                }
            ) {
                val railItems = listOf(
                    Triple("podcasts", "Podcasts", Icons.Filled.GridView),
                    Triple("discover", "Descobrir", Icons.Filled.Explore),
                    Triple("filters", "Filtros", Icons.Filled.FilterList),
                    Triple("feed", "Para Você", Icons.Filled.Headphones),
                    Triple("profile", "Perfil", Icons.Filled.AccountCircle)
                )
                railItems.forEach { (tabId, label, icon) ->
                    NavigationRailItem(
                        selected = activeTab == tabId && currentRoute == "home",
                        onClick = {
                            if (currentRoute != "home") {
                                navController.popBackStack("home", inclusive = false)
                            }
                            onActiveTabChange(tabId)
                            scope.launch { userPreferencesRepository.saveLastActiveTab(tabId) }
                        },
                        icon = {
                            Icon(
                                icon,
                                contentDescription = label,
                                modifier = Modifier.size(if (adaptiveMetrics.isCompactHeightLandscape) 20.dp else 24.dp)
                            )
                        },
                        label = {
                            Text(
                                text = label,
                                fontSize = if (adaptiveMetrics.isCompactHeightLandscape) 9.sp else 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier
                            .padding(vertical = if (adaptiveMetrics.isCompactHeightLandscape) 1.dp else 4.dp)
                            .testTag("rail_tab_$tabId"),
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = IndustrialPlay,
                            selectedTextColor = IndustrialPlay,
                            indicatorColor = CleanSecondary,
                            unselectedIconColor = CleanTextSecondary,
                            unselectedTextColor = CleanTextSecondary
                        )
                    )
                }
            }
        }

        VerticalDivider(
            thickness = 1.dp,
            color = CleanOutline.copy(alpha = 0.45f)
        )

        // LEFT PANE: Active Tab AND all secondary sub-screens
        Box(
            modifier = Modifier
                .weight(adaptiveMetrics.leftPaneWeight)
                .fillMaxHeight()
                .background(CleanBackground)
                .testTag("split_left_pane")
        ) {
            navHostSlot(0.dp, true)

            CrossDeviceHandoffBanner(
                candidate = crossDeviceHandoff,
                visible = !isCarModeActive && !currentRoute.startsWith("player"),
                onResume = { candidate ->
                    viewModel.resumeCrossDeviceHandoff(candidate)
                },
                onDismiss = { candidate ->
                    viewModel.dismissCrossDeviceHandoff(candidate)
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        // Clear Visual Separation between Browsing (Left) and Main Playback (Right)
        VerticalDivider(
            thickness = 1.5.dp,
            color = CleanOutline.copy(alpha = 0.65f)
        )

        // RIGHT PANE: Always-Visible Full Player Screen
        val dockedEpisode = activeEpisode
            ?: feedRecommendations.firstOrNull()?.toPodcastEpisodeFallback(formatDuration = true)
            ?: allEpisodesState.firstOrNull()

        Surface(
            modifier = Modifier
                .weight(adaptiveMetrics.rightPaneWeight)
                .fillMaxHeight()
                .testTag("split_right_player_pane"),
            color = CleanBackground,
            tonalElevation = 2.dp
        ) {
            val isForYouTabActive = activeTab == "feed" && currentRoute == "home"
            if (isForYouTabActive) {
                ForYouLandscapeStandbyPane(
                    preservedEpisode = preservedMainEpisode,
                    isCompactHeight = adaptiveMetrics.isCompactHeightLandscape,
                    onReturnToPlayer = onReturnFromForYou
                )
            } else if (dockedEpisode != null) {
                PlayerScreen(
                    episode = dockedEpisode,
                    viewModel = viewModel,
                    onBack = {},
                    onNavigateToEpisode = { epId ->
                        scope.launch {
                            viewModel.resolveEpisodeById(epId)?.let { viewModel.playEpisode(it, forceFull = true) }
                        }
                    },
                    onNavigateToChannelDetails = { url ->
                        if (url.isNotBlank()) navController.navigate("channel_details/${encodeNavArg(url)}")
                    },
                    onNavigateToHistory = {
                        navController.navigate("history") { launchSingleTop = true }
                    },
                    onEnterCarMode = onEnterCarMode,
                    isDockedSplitPane = true,
                    isLargeTablet11Plus = adaptiveMetrics.isLargeTablet11Plus
                )
            } else {
                DockedPlayerPlaceholderPane(
                    onExplorePodcasts = {
                        if (currentRoute != "home") {
                            navController.popBackStack("home", inclusive = false)
                        }
                        onActiveTabChange("discover")
                    }
                )
            }
        }
    }
}

@Composable
private fun DockedPlayerPlaceholderPane(
    onExplorePodcasts: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanBackground)
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.widthIn(max = 360.dp)
        ) {
            Surface(
                modifier = Modifier.size(80.dp),
                shape = RoundedCornerShape(24.dp),
                color = CleanPrimary.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, CleanPrimary.copy(alpha = 0.3f))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Headphones,
                        contentDescription = null,
                        tint = CleanPrimary,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }
            Text(
                text = "Player Principal Pronto",
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                color = CleanTextPrimary
            )
            Text(
                text = "Seleciona um episódio no painel esquerdo ou na aba Para Você para controlar a reprodução aqui.",
                fontSize = 13.sp,
                color = CleanTextSecondary,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp
            )
            Button(
                onClick = onExplorePodcasts,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Filled.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Descobrir Episódios", fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}
