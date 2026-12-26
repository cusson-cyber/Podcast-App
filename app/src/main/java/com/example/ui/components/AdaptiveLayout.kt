package com.example.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class AdaptiveLayoutMetrics(
    val isLandscape: Boolean,
    val isLargeTabletScreen: Boolean,
    val isSplitScreenLandscape: Boolean,
    val isCompactHeightLandscape: Boolean,
    val isLargeTablet11Plus: Boolean,
    val isLargePortraitBar: Boolean = false,
    val navigationRailWidth: Dp,
    val leftPaneWeight: Float,
    val rightPaneWeight: Float,
    val playButtonRingSize: Dp,
    val playButtonInnerSize: Dp,
    val primaryActionTargetSize: Dp,
    val secondaryActionTargetSize: Dp,
    val bottomBarHeight: Dp = 64.dp,
    val bottomBarIconSize: Dp = 24.dp,
    val bottomBarLabelSize: TextUnit = 11.sp,
    val bottomBarIconLabelSpacing: Dp = 2.dp,
    val bottomBarItemMinHeight: Dp = 48.dp,
    val bottomBarItemMinWidth: Dp = 48.dp,
    val bottomBarMaxContentWidth: Dp = Dp.Unspecified,
    val bottomBarIndicatorWidth: Dp = 56.dp,
    val bottomBarIndicatorHeight: Dp = 32.dp,
    val miniPlayerMaxWidth: Dp = Dp.Unspecified
)

/**
 * Computes responsive layout metrics for LydraCast across phones and tablets.
 *
 * - Landscape: activates the dual-pane split view across all screen sizes, adapting
 *   pane proportions, rail width, and control sizing to the available dimensions.
 * - Portrait: keeps phones (< 600.dp) compact while scaling the bottom navigation bar
 *   and mini-player proportionally on large screens (>= 600.dp / > 7" portrait).
 */
fun computeAdaptiveLayoutMetrics(
    windowWidthDp: Float,
    windowHeightDp: Float,
    smallestScreenWidthDp: Int
): AdaptiveLayoutMetrics {
    val isLandscape = windowWidthDp > windowHeightDp
    val isLargeTabletScreen = windowWidthDp >= 800f &&
        (smallestScreenWidthDp >= 600 || windowHeightDp >= 500f)
    val isSplitScreenLandscape = isLandscape
    val isCompactHeightLandscape = isSplitScreenLandscape && windowHeightDp < 520f
    val isLargeTablet11Plus = isSplitScreenLandscape && windowWidthDp >= 1080f && windowHeightDp >= 620f
    val isLargePortraitBar = !isLandscape && windowWidthDp >= 600f
    val isExpandedPortrait = !isLandscape && windowWidthDp >= 800f

    // Balanced split proportions: ~42%-45% left navigation/content pane, ~55%-58% right Full Player pane
    val leftPaneWeight = when {
        isLargeTablet11Plus -> 0.42f
        isCompactHeightLandscape -> 0.45f
        else -> 0.44f
    }
    val rightPaneWeight = 1f - leftPaneWeight

    return AdaptiveLayoutMetrics(
        isLandscape = isLandscape,
        isLargeTabletScreen = isLargeTabletScreen,
        isSplitScreenLandscape = isSplitScreenLandscape,
        isCompactHeightLandscape = isCompactHeightLandscape,
        isLargeTablet11Plus = isLargeTablet11Plus,
        isLargePortraitBar = isLargePortraitBar,
        navigationRailWidth = if (isCompactHeightLandscape) 72.dp else 84.dp,
        leftPaneWeight = leftPaneWeight,
        rightPaneWeight = rightPaneWeight,
        playButtonRingSize = if (isLargeTablet11Plus) 72.dp else 64.dp,
        playButtonInnerSize = if (isLargeTablet11Plus) 54.dp else 46.dp,
        primaryActionTargetSize = if (isLargeTablet11Plus) 54.dp else 48.dp,
        secondaryActionTargetSize = if (isLargeTablet11Plus) 52.dp else 48.dp,
        bottomBarHeight = if (isLargePortraitBar) 76.dp else 64.dp,
        bottomBarIconSize = if (isLargePortraitBar) 28.dp else 24.dp,
        bottomBarLabelSize = when {
            isExpandedPortrait -> 13.sp
            isLargePortraitBar -> 12.sp
            else -> 11.sp
        },
        bottomBarIconLabelSpacing = if (isLargePortraitBar) 4.dp else 2.dp,
        bottomBarItemMinHeight = if (isLargePortraitBar) 60.dp else 48.dp,
        bottomBarItemMinWidth = if (isLargePortraitBar) 64.dp else 48.dp,
        bottomBarMaxContentWidth = if (isLargePortraitBar) 640.dp else Dp.Unspecified,
        bottomBarIndicatorWidth = if (isLargePortraitBar) 60.dp else 56.dp,
        bottomBarIndicatorHeight = if (isLargePortraitBar) 34.dp else 32.dp,
        miniPlayerMaxWidth = if (isLargePortraitBar) 720.dp else Dp.Unspecified
    )
}
