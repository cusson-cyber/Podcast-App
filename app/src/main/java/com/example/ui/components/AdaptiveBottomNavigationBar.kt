package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanSecondary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.IndustrialPlay

data class BottomNavTabItem(
    val tabId: String,
    val label: String,
    val icon: ImageVector
)

internal val DefaultBottomNavTabs = listOf(
    BottomNavTabItem("podcasts", "Podcasts", Icons.Filled.GridView),
    BottomNavTabItem("discover", "Descobrir", Icons.Filled.Explore),
    BottomNavTabItem("filters", "Filtros", Icons.Filled.FilterList),
    BottomNavTabItem("feed", "Para Você", Icons.Filled.Headphones),
    BottomNavTabItem("profile", "Perfil", Icons.Filled.AccountCircle)
)

/**
 * Responsive bottom navigation bar:
 * - On phones (`< 600.dp`): preserves the compact M3 bar with icon-only tabs above system insets.
 * - On large portrait screens (`>= 600.dp` / > 7" tablets): uses a Pocket Casts-style centered
 *   row (`widthIn(max = 640.dp)`) inside a full-width surface with scaled icons, single-line
 *   labels, subtle top divider, and generous touch targets.
 */
@Composable
fun AdaptiveBottomNavigationBar(
    activeTab: String,
    adaptiveMetrics: AdaptiveLayoutMetrics,
    onSelectTab: (String) -> Unit,
    modifier: Modifier = Modifier,
    items: List<BottomNavTabItem> = DefaultBottomNavTabs
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("main_nav_bar"),
        color = CleanSurface,
        tonalElevation = if (adaptiveMetrics.isLargePortraitBar) 4.dp else 8.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = CleanOutline.copy(alpha = 0.25f)
            )
            if (adaptiveMetrics.isLargePortraitBar) {
                TabletCenteredBottomBarContent(
                    activeTab = activeTab,
                    adaptiveMetrics = adaptiveMetrics,
                    items = items,
                    onSelectTab = onSelectTab
                )
            } else {
                NavigationBar(
                    containerColor = Color.Transparent,
                    tonalElevation = 0.dp,
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .height(adaptiveMetrics.bottomBarHeight)
                ) {
                    items.forEach { item ->
                        NavigationBarItem(
                            selected = activeTab == item.tabId,
                            modifier = Modifier.testTag("bottom_tab_${item.tabId}"),
                            onClick = { onSelectTab(item.tabId) },
                            icon = {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    modifier = Modifier.size(adaptiveMetrics.bottomBarIconSize)
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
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
        }
    }
}

@Composable
private fun TabletCenteredBottomBarContent(
    activeTab: String,
    adaptiveMetrics: AdaptiveLayoutMetrics,
    items: List<BottomNavTabItem>,
    onSelectTab: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = adaptiveMetrics.bottomBarMaxContentWidth)
                .fillMaxWidth()
                .heightIn(min = adaptiveMetrics.bottomBarHeight)
                .padding(vertical = 6.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = activeTab == item.tabId
                val tintColor by animateColorAsState(
                    targetValue = if (selected) IndustrialPlay else CleanTextSecondary,
                    animationSpec = tween(durationMillis = 180),
                    label = "tablet_nav_tint_${item.tabId}"
                )
                val pillColor by animateColorAsState(
                    targetValue = if (selected) CleanSecondary else Color.Transparent,
                    animationSpec = tween(durationMillis = 180),
                    label = "tablet_nav_pill_${item.tabId}"
                )
                val interactionSource = remember { MutableInteractionSource() }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = adaptiveMetrics.bottomBarItemMinHeight)
                        .widthIn(min = adaptiveMetrics.bottomBarItemMinWidth)
                        .clip(RoundedCornerShape(14.dp))
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            interactionSource = interactionSource,
                            indication = ripple(bounded = true, color = IndustrialPlay.copy(alpha = 0.25f)),
                            onClick = { onSelectTab(item.tabId) }
                        )
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .testTag("bottom_tab_${item.tabId}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(
                                width = adaptiveMetrics.bottomBarIndicatorWidth,
                                height = adaptiveMetrics.bottomBarIndicatorHeight
                            )
                            .clip(RoundedCornerShape(16.dp))
                            .background(pillColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = tintColor,
                            modifier = Modifier.size(adaptiveMetrics.bottomBarIconSize)
                        )
                    }
                    Spacer(modifier = Modifier.height(adaptiveMetrics.bottomBarIconLabelSpacing))
                    Text(
                        text = item.label,
                        color = tintColor,
                        fontSize = adaptiveMetrics.bottomBarLabelSize,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
