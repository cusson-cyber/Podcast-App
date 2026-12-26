package com.example

import androidx.compose.ui.unit.dp
import com.example.ui.components.computeAdaptiveLayoutMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutTest {

    @Test
    fun phonePortrait_doesNotEnableSplitScreen() {
        val metrics = computeAdaptiveLayoutMetrics(
            windowWidthDp = 393f,
            windowHeightDp = 851f,
            smallestScreenWidthDp = 393
        )
        assertFalse(metrics.isLandscape)
        assertFalse(metrics.isSplitScreenLandscape)
        assertFalse(metrics.isLargePortraitBar)
        assertEquals(64.dp, metrics.bottomBarHeight)
        assertEquals(24.dp, metrics.bottomBarIconSize)
        assertTrue(metrics.primaryActionTargetSize >= 48.dp)
    }

    @Test
    fun phoneLandscape_enablesCompactSplitScreen() {
        val metrics = computeAdaptiveLayoutMetrics(
            windowWidthDp = 851f,
            windowHeightDp = 393f,
            smallestScreenWidthDp = 393
        )
        assertTrue(metrics.isLandscape)
        assertFalse(metrics.isLargeTabletScreen)
        assertTrue(metrics.isSplitScreenLandscape)
        assertTrue(metrics.isCompactHeightLandscape)
        assertEquals(72.dp, metrics.navigationRailWidth)
        assertEquals(0.45f, metrics.leftPaneWeight, 0.001f)
        assertEquals(0.55f, metrics.rightPaneWeight, 0.001f)
        assertTrue(metrics.primaryActionTargetSize >= 48.dp)
        assertTrue(metrics.secondaryActionTargetSize >= 48.dp)
    }

    @Test
    fun tablet7InchPortrait_enablesScaledCenteredBottomBar() {
        val metrics = computeAdaptiveLayoutMetrics(
            windowWidthDp = 600f,
            windowHeightDp = 960f,
            smallestScreenWidthDp = 600
        )
        assertFalse(metrics.isLandscape)
        assertFalse(metrics.isSplitScreenLandscape)
        assertTrue(metrics.isLargePortraitBar)
        assertTrue(metrics.bottomBarHeight in 72.dp..80.dp)
        assertEquals(28.dp, metrics.bottomBarIconSize)
        assertEquals(640.dp, metrics.bottomBarMaxContentWidth)
        assertTrue(metrics.bottomBarItemMinHeight >= 56.dp)
        assertTrue(metrics.bottomBarItemMinWidth >= 48.dp)
        assertEquals(720.dp, metrics.miniPlayerMaxWidth)
    }

    @Test
    fun tabletExpandedPortrait_scalesLabelSizeTo13Sp() {
        val metrics = computeAdaptiveLayoutMetrics(
            windowWidthDp = 834f,
            windowHeightDp = 1194f,
            smallestScreenWidthDp = 834
        )
        assertFalse(metrics.isLandscape)
        assertTrue(metrics.isLargePortraitBar)
        assertTrue(metrics.bottomBarHeight in 72.dp..80.dp)
        assertEquals(13f, metrics.bottomBarLabelSize.value, 0.01f)
        assertEquals(640.dp, metrics.bottomBarMaxContentWidth)
    }

    @Test
    fun tablet7InchLandscape_enablesSplitScreenWithBalancedWeights() {
        val metrics = computeAdaptiveLayoutMetrics(
            windowWidthDp = 960f,
            windowHeightDp = 600f,
            smallestScreenWidthDp = 600
        )
        assertTrue(metrics.isLandscape)
        assertTrue(metrics.isLargeTabletScreen)
        assertTrue(metrics.isSplitScreenLandscape)
        assertFalse(metrics.isCompactHeightLandscape)
        assertFalse(metrics.isLargeTablet11Plus)
        assertEquals(0.44f, metrics.leftPaneWeight, 0.001f)
        assertEquals(0.56f, metrics.rightPaneWeight, 0.001f)
        assertTrue(metrics.primaryActionTargetSize >= 48.dp)
        assertTrue(metrics.secondaryActionTargetSize >= 48.dp)
    }

    @Test
    fun tablet11InchLandscape_enablesLargeTabletErgonomics() {
        val metrics = computeAdaptiveLayoutMetrics(
            windowWidthDp = 1194f,
            windowHeightDp = 740f,
            smallestScreenWidthDp = 740
        )
        assertTrue(metrics.isSplitScreenLandscape)
        assertTrue(metrics.isLargeTablet11Plus)
        assertFalse(metrics.isCompactHeightLandscape)
        assertEquals(0.42f, metrics.leftPaneWeight, 0.001f)
        assertEquals(0.58f, metrics.rightPaneWeight, 0.001f)
        assertTrue(metrics.primaryActionTargetSize >= 52.dp)
        assertTrue(metrics.secondaryActionTargetSize >= 52.dp)
    }

    @Test
    fun tablet15InchLandscape_enablesSplitScreenAndLargeTargets() {
        val metrics = computeAdaptiveLayoutMetrics(
            windowWidthDp = 1480f,
            windowHeightDp = 900f,
            smallestScreenWidthDp = 900
        )
        assertTrue(metrics.isSplitScreenLandscape)
        assertTrue(metrics.isLargeTablet11Plus)
        assertTrue(metrics.leftPaneWeight in 0.40f..0.45f)
        assertTrue(metrics.rightPaneWeight in 0.55f..0.60f)
        assertEquals(1.0f, metrics.leftPaneWeight + metrics.rightPaneWeight, 0.001f)
    }
}
