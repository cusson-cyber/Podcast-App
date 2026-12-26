package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastChannel
import com.example.ui.components.PodcastCoverImage
import com.example.ui.theme.*

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChannelHeaderSection(
    channel: PodcastChannel?,
    episodeCount: Int,
    artworkSize: Dp,
    userRating: Int?,
    canEditCategory: Boolean = false,
    hasCategoryOverride: Boolean = false,
    onCategoryLongPress: () -> Unit = {},
    onCategoryTapHint: () -> Unit = {},
    onRate: (Int) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(CleanPurpleContainer, CleanBackground)
                )
            )
            .statusBarsPadding()
            .padding(top = 52.dp, start = 16.dp, end = 16.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CleanSurface,
            border = BorderStroke(1.dp, CleanOutline),
            shadowElevation = 6.dp,
            modifier = Modifier.size(artworkSize)
        ) {
            if (channel != null) {
                PodcastCoverImage(
                    imageUrl = channel.displayImageUrl,
                    contentDescription = channel.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    fallbackTitle = channel.title
                )
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = null,
                        tint = CleanPrimary,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = channel?.title.orEmpty(),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = CleanTextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp)
        )

        val rawCategory = channel?.category?.trim().orEmpty()
        val categoryText = if (rawCategory.isNotEmpty()) rawCategory else if (canEditCategory) "Podcast" else ""
        if (categoryText.isNotEmpty() || episodeCount > 0) {
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (categoryText.isNotEmpty()) {
                    val badgeModifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .then(
                            if (canEditCategory) {
                                Modifier
                                    .combinedClickable(
                                        onClick = onCategoryTapHint,
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onCategoryLongPress()
                                        }
                                    )
                                    .semantics {
                                        contentDescription = "$categoryText. Segure para alterar a categoria"
                                    }
                            } else {
                                Modifier
                            }
                        )
                        .testTag("channel_category_badge")
                    Box(modifier = badgeModifier, contentAlignment = Alignment.Center) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = CleanSecondary,
                            border = BorderStroke(
                                width = if (hasCategoryOverride) 1.dp else 0.5.dp,
                                color = CleanPrimary.copy(alpha = if (hasCategoryOverride) 0.55f else 0.25f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = categoryText.uppercase(),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CleanPrimary,
                                    letterSpacing = 0.8.sp
                                )
                                if (canEditCategory) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = null,
                                        tint = CleanPrimary.copy(alpha = 0.85f),
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                if (episodeCount > 0) {
                    Text(
                        text = if (episodeCount == 1) "1 episódio" else "$episodeCount episódios",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = CleanTextSecondary
                    )
                }
            }
        }

        val descriptionPreview = channel?.description?.trim().orEmpty()
        if (descriptionPreview.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = descriptionPreview,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = CleanTextSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        Spacer(Modifier.height(6.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            repeat(5) { index ->
                val ratingValue = index + 1
                val isFilled = userRating != null && index < userRating
                IconButton(
                    onClick = { onRate(ratingValue) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("rate_star_$ratingValue")
                ) {
                    Icon(
                        imageVector = if (isFilled) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = "Avaliar com $ratingValue estrelas",
                        tint = if (isFilled) CleanGold else CleanTextSecondary.copy(alpha = 0.55f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (userRating != null) "Sua avaliação: $userRating/5" else "Avaliar",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (userRating != null) CleanPrimary else CleanTextSecondary
            )
        }
    }
}

@Composable
internal fun CompactChannelControlBar(
    isSubscribed: Boolean,
    selectedTab: Int,
    isSearchExpanded: Boolean,
    searchQuery: String,
    hasCustomProfile: Boolean = false,
    onToggleFollow: () -> Unit,
    onOpenProfile: () -> Unit = {},
    onShare: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onExpandSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded) {
            focusRequester.requestFocus()
        }
    }

    AnimatedContent(
        targetState = isSearchExpanded,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "compact_control_bar_transition",
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) { expanded ->
        if (expanded) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                singleLine = true,
                placeholder = {
                    Text(
                        text = "Pesquisar episódios...",
                        fontSize = 13.sp,
                        color = CleanTextSecondary
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = CleanPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    IconButton(
                        onClick = {
                            keyboardController?.hide()
                            onCloseSearch()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("channel_search_close")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Fechar pesquisa",
                            tint = CleanTextSecondary
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CleanSurface,
                    unfocusedContainerColor = CleanSurface,
                    focusedBorderColor = CleanPrimary,
                    unfocusedBorderColor = CleanOutline,
                    focusedTextColor = CleanTextPrimary,
                    unfocusedTextColor = CleanTextPrimary,
                    cursorColor = CleanPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .testTag("channel_search_input")
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CompactControlPill(
                    label = if (isSubscribed) "Seguindo" else "Seguir",
                    icon = if (isSubscribed) Icons.Filled.Check else Icons.Filled.Add,
                    selected = isSubscribed,
                    onClick = onToggleFollow,
                    testTag = "channel_follow_button"
                )
                CompactControlPill(
                    label = "Perfil",
                    icon = Icons.Filled.Tune,
                    selected = hasCustomProfile,
                    onClick = onOpenProfile,
                    testTag = "channel_profile_button"
                )
                CompactControlPill(
                    label = "Partilhar",
                    icon = Icons.Filled.Share,
                    selected = false,
                    onClick = onShare,
                    testTag = "channel_share_button"
                )
                CompactControlPill(
                    label = "Episódios",
                    icon = null,
                    selected = selectedTab == 0,
                    onClick = { onSelectTab(0) },
                    testTag = "channel_tab_episodes"
                )
                CompactControlPill(
                    label = "Sobre",
                    icon = null,
                    selected = selectedTab == 1,
                    onClick = { onSelectTab(1) },
                    testTag = "channel_tab_about"
                )
                Surface(
                    onClick = onExpandSearch,
                    shape = CircleShape,
                    color = CleanSurface,
                    border = BorderStroke(1.dp, CleanOutline),
                    modifier = Modifier.testTag("channel_search_button")
                ) {
                    Box(
                        modifier = Modifier.size(36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Pesquisar episódios",
                            tint = CleanPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactControlPill(
    label: String,
    icon: ImageVector?,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) CleanPrimary else CleanSurface,
        border = if (selected) null else BorderStroke(1.dp, CleanOutline),
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .height(36.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.onPrimary else CleanPrimary,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else CleanTextPrimary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
