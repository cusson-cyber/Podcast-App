package com.example.feature.foryou

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.viewmodel.CastViewModel

@Composable
internal fun ForYouPortraitLayout(
    viewModel: CastViewModel,
    selectedCategory: String,
    originState: ForYouFeedOriginState,
    autoPlayNext: Boolean,
    recommendations: List<PodcastRecommendation>,
    filteredRecommendations: List<PodcastRecommendation>,
    currentRec: PodcastRecommendation?,
    pagerState: PagerState,
    isPlaying: Boolean,
    isEpisodeCompleted: Boolean,
    activePreviewId: String?,
    likedEpisodeIds: Set<String>,
    savedEpisodeIds: Set<String>,
    waitingListIds: Set<String>,
    subscribedChannelUrls: Set<String>,
    isSummarizing: String?,
    animatedAccentColor: Color,
    pillPalette: ForYouArtworkPillPalette = rememberForYouPillPalette(artworkAccentColor = animatedAccentColor),
    context: Context,
    haptic: HapticFeedback,
    onOpenCategoryPicker: () -> Unit,
    durationFilter: ForYouDurationFilter,
    languageFilter: ForYouLanguageFilter,
    countryFilter: ForYouCountryFilter,
    onOpenFiltersPicker: () -> Unit,
    onRetryExternal: () -> Unit,
    onOpenFullPlayer: (PodcastEpisode) -> Unit,
    onNavigateToPodcast: (String) -> Unit,
    onShowAboutApp: () -> Unit,
    onShowDescription: (PodcastRecommendation) -> Unit,
    onShowSummary: (PodcastEpisode) -> Unit,
    onShowQueue: () -> Unit,
    mediaTools: ForYouMediaToolsState? = null,
    applyNavigationBarPadding: Boolean = false,
    isLargeScreen: Boolean = false,
    isCompactHeight: Boolean = false
) {
    val noticeState = rememberDynamicExternalNoticeState(
        originState = originState,
        hasPlayableCards = filteredRecommendations.isNotEmpty()
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (applyNavigationBarPadding) Modifier.navigationBarsPadding() else Modifier)
            .padding(top = 0.dp, bottom = if (isCompactHeight) 4.dp else 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().statusBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .then(if (isLargeScreen) Modifier.widthIn(max = 680.dp) else Modifier)
                    .fillMaxWidth()
                    .padding(top = if (isCompactHeight) 2.dp else 4.dp, bottom = 0.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 0.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Para Você",
                        color = CleanTextPrimary,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.5).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).padding(end = 4.dp)
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ForYouNotificationsButton(
                            originState = originState,
                            isNoticeVisible = noticeState.isVisible,
                            onClick = { noticeState.toggle() }
                        )
                        IconButton(
                            onClick = { viewModel.refreshRecommendations() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("foryou_refresh_btn")
                        ) {
                            Icon(Icons.Default.Refresh, "Atualizar", tint = CleanPrimary)
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        AutoplayToggleSwitch(
                            checked = autoPlayNext,
                            onCheckedChange = { viewModel.updateAutoPlayNext(it) },
                            modifier = Modifier
                                .semantics {
                                    contentDescription = if (autoPlayNext) "Autoplay ativado" else "Autoplay desativado"
                                }
                                .testTag("foryou_autoplay_switch")
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = if (isCompactHeight) 2.dp else 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ForYouCategoryMenuButton(
                        selectedCategory = selectedCategory,
                        pillPalette = pillPalette,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOpenCategoryPicker()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    ForYouFiltersMenuButton(
                        durationFilter = durationFilter,
                        languageFilter = languageFilter,
                        countryFilter = countryFilter,
                        isUsingExternal = originState.isUsingExternalCatalog || originState.isSearchingExternal,
                        pillPalette = pillPalette,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOpenFiltersPicker()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            if (filteredRecommendations.isEmpty()) {
                val hasActiveFilters = selectedCategory != "Todos" ||
                    countryFilter != ForYouCountryFilter.ALL ||
                    languageFilter != ForYouLanguageFilter.ALL ||
                    durationFilter != ForYouDurationFilter.ALL
                val showLoading = originState.isSearchingExternal ||
                    (!hasActiveFilters && recommendations.isEmpty() && originState.externalError == null)
                if (showLoading) {
                    LoadingRecommendationView(
                        onShowAboutApp = onShowAboutApp,
                        isLandscape = false,
                        context = context,
                        haptic = haptic
                    )
                } else {
                    EmptyForYouCategoryState(
                        selectedCategory = selectedCategory,
                        pillPalette = pillPalette,
                        errorMessage = originState.externalError,
                        onRetryExternal = if (selectedCategory != "Todos" || countryFilter != ForYouCountryFilter.ALL || languageFilter != ForYouLanguageFilter.ALL) onRetryExternal else null,
                        onResetCategory = { viewModel.updateSelectedCategory("Todos") }
                    )
                }
            } else {
                RecommendationPager(
                    pagerState = pagerState,
                    filteredRecommendations = filteredRecommendations,
                    isPlaying = isPlaying,
                    currentPos = 0L,
                    totalDur = 0L,
                    playbackProgress = 0f,
                    onNavigateToPodcast = onNavigateToPodcast,
                    haptic = haptic,
                    onDislike = { showId, category ->
                        val matched = filteredRecommendations.firstOrNull { it.author == showId } ?: currentRec
                        com.example.feature.discover.MutedShowsStore.mute(
                            context = context,
                            name = matched?.author?.ifBlank { showId } ?: showId,
                            feedUrl = matched?.feedUrl.orEmpty(),
                            artworkUrl = matched?.imageUrl.orEmpty()
                        )
                        viewModel.dislikeShow(showId, category)
                    },
                    onToggleLike = { viewModel.toggleLikeRecommendation(it) },
                    likedEpisodeIds = likedEpisodeIds,
                    onShowDescription = onShowDescription,
                    subscribedChannels = subscribedChannelUrls.toList(),
                    onToggleSubscription = { rec ->
                        viewModel.toggleSubscribeChannel(
                            creatorName = rec.author.ifBlank { "Canal de Podcast" },
                            creatorAvatar = rec.imageUrl,
                            feedUrl = rec.feedUrl.ifEmpty { rec.audio },
                            channelId = if (rec.collectionId > 0L) "apple_${rec.collectionId}" else "",
                            category = rec.category.ifBlank { "Inscrito" }
                        )
                    },
                    onOpenFullPlayer = onOpenFullPlayer,
                    isSummarizing = isSummarizing,
                    onGenerateSummary = { recommendation ->
                        viewModel.generateEpisodeSummary(recommendation.toPodcastEpisode())
                    },
                    accentColor = animatedAccentColor,
                    activePreviewEpisodeId = activePreviewId
                )
            }

            ForYouDynamicNoticeOverlay(
                originState = originState,
                visible = noticeState.isVisible,
                onRetry = onRetryExternal,
                onDismiss = { noticeState.dismiss() },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

        ForYouBottomControlsFooter(
            viewModel = viewModel,
            currentRec = currentRec,
            activePreviewId = activePreviewId,
            isPlaying = isPlaying,
            isEpisodeCompleted = isEpisodeCompleted,
            likedEpisodeIds = likedEpisodeIds,
            savedEpisodeIds = savedEpisodeIds,
            waitingListIds = waitingListIds,
            isSummarizing = isSummarizing,
            mediaTools = mediaTools,
            context = context,
            haptic = haptic,
            isLandscape = false,
            compact = isCompactHeight,
            onOpenFullPlayer = onOpenFullPlayer,
            onShowSummary = onShowSummary,
            onShowQueue = onShowQueue
        )
    }
}

@Composable
internal fun ForYouLandscapeLayout(
    viewModel: CastViewModel,
    selectedCategory: String,
    originState: ForYouFeedOriginState,
    autoPlayNext: Boolean,
    filteredRecommendations: List<PodcastRecommendation>,
    currentRec: PodcastRecommendation? = null,
    pagerState: PagerState,
    isPlaying: Boolean,
    isEpisodeCompleted: Boolean,
    activePreviewId: String?,
    likedEpisodeIds: Set<String>,
    savedEpisodeIds: Set<String>,
    waitingListIds: Set<String>,
    isSummarizing: String?,
    animatedAccentColor: Color,
    pillPalette: ForYouArtworkPillPalette = rememberForYouPillPalette(artworkAccentColor = animatedAccentColor),
    context: Context,
    haptic: HapticFeedback,
    onOpenCategoryPicker: () -> Unit,
    durationFilter: ForYouDurationFilter,
    languageFilter: ForYouLanguageFilter,
    countryFilter: ForYouCountryFilter,
    onOpenFiltersPicker: () -> Unit,
    onRetryExternal: () -> Unit,
    onOpenFullPlayer: (PodcastEpisode) -> Unit,
    onNavigateToPodcast: (String) -> Unit,
    onShowAboutApp: () -> Unit,
    onShowDescription: (PodcastRecommendation) -> Unit,
    onShowSummary: (PodcastEpisode) -> Unit,
    onShowQueue: () -> Unit,
    mediaTools: ForYouMediaToolsState? = null
) {
    val noticeState = rememberDynamicExternalNoticeState(
        originState = originState,
        hasPlayableCards = filteredRecommendations.isNotEmpty()
    )
    val effectiveCurrentRec = currentRec ?: filteredRecommendations.getOrNull(
        pagerState.currentPage.coerceIn(0, (filteredRecommendations.size - 1).coerceAtLeast(0))
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Para Você",
                color = CleanTextPrimary,
                fontWeight = FontWeight.Black,
                fontSize = 14.sp,
                maxLines = 1
            )
            ForYouCategoryMenuButton(
                selectedCategory = selectedCategory,
                pillPalette = pillPalette,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onOpenCategoryPicker()
                },
                modifier = Modifier.weight(1f).widthIn(min = 72.dp, max = 180.dp)
            )
            ForYouFiltersMenuButton(
                durationFilter = durationFilter,
                languageFilter = languageFilter,
                countryFilter = countryFilter,
                isUsingExternal = originState.isUsingExternalCatalog || originState.isSearchingExternal,
                pillPalette = pillPalette,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onOpenFiltersPicker()
                },
                modifier = Modifier.weight(1f).widthIn(min = 72.dp, max = 168.dp)
            )
            ForYouNotificationsButton(
                originState = originState,
                isNoticeVisible = noticeState.isVisible,
                onClick = { noticeState.toggle() }
            )
            IconButton(
                onClick = { viewModel.refreshRecommendations() },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("foryou_refresh_btn")
            ) {
                Icon(Icons.Default.Refresh, "Atualizar", tint = CleanPrimary)
            }
            AutoplayToggleSwitch(
                checked = autoPlayNext,
                onCheckedChange = { viewModel.updateAutoPlayNext(it) },
                modifier = Modifier
                    .semantics {
                        contentDescription = if (autoPlayNext) "Autoplay ativado" else "Autoplay desativado"
                    }
                    .testTag("foryou_autoplay_switch")
            )
        }

        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center
        ) {
            if (filteredRecommendations.isEmpty()) {
                val hasActiveFilters = selectedCategory != "Todos" ||
                    countryFilter != ForYouCountryFilter.ALL ||
                    languageFilter != ForYouLanguageFilter.ALL ||
                    durationFilter != ForYouDurationFilter.ALL
                if (hasActiveFilters && !originState.isSearchingExternal) {
                    EmptyForYouCategoryState(
                        selectedCategory = selectedCategory,
                        pillPalette = pillPalette,
                        errorMessage = originState.externalError,
                        onRetryExternal = onRetryExternal,
                        onResetCategory = { viewModel.updateSelectedCategory("Todos") }
                    )
                } else {
                    LoadingRecommendationView(
                        onShowAboutApp = onShowAboutApp,
                        isLandscape = true,
                        context = context,
                        haptic = haptic
                    )
                }
            } else {
                RecommendationPager(
                    pagerState = pagerState,
                    filteredRecommendations = filteredRecommendations,
                    isPlaying = isPlaying,
                    currentPos = 0L,
                    totalDur = 0L,
                    playbackProgress = 0f,
                    onNavigateToPodcast = onNavigateToPodcast,
                    haptic = haptic,
                    onDislike = { showId, category ->
                        val matched = filteredRecommendations.firstOrNull { it.author == showId } ?: currentRec
                        com.example.feature.discover.MutedShowsStore.mute(
                            context = context,
                            name = matched?.author?.ifBlank { showId } ?: showId,
                            feedUrl = matched?.feedUrl.orEmpty(),
                            artworkUrl = matched?.imageUrl.orEmpty()
                        )
                        viewModel.dislikeShow(showId, category)
                    },
                    onToggleLike = { viewModel.toggleLikeRecommendation(it) },
                    likedEpisodeIds = likedEpisodeIds,
                    onShowDescription = onShowDescription,
                    isLandscape = true,
                    isSummarizing = isSummarizing,
                    onGenerateSummary = { recommendation ->
                        viewModel.generateEpisodeSummary(recommendation.toPodcastEpisode())
                    },
                    accentColor = animatedAccentColor,
                    activePreviewEpisodeId = activePreviewId
                )
            }

            ForYouDynamicNoticeOverlay(
                originState = originState,
                visible = noticeState.isVisible,
                onRetry = onRetryExternal,
                onDismiss = { noticeState.dismiss() },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

        ForYouBottomControlsFooter(
            viewModel = viewModel,
            currentRec = effectiveCurrentRec,
            activePreviewId = activePreviewId,
            isPlaying = isPlaying,
            isEpisodeCompleted = isEpisodeCompleted,
            likedEpisodeIds = likedEpisodeIds,
            savedEpisodeIds = savedEpisodeIds,
            waitingListIds = waitingListIds,
            isSummarizing = isSummarizing,
            mediaTools = mediaTools,
            context = context,
            haptic = haptic,
            isLandscape = true,
            compact = true,
            onOpenFullPlayer = onOpenFullPlayer,
            onShowSummary = onShowSummary,
            onShowQueue = onShowQueue
        )
    }
}
