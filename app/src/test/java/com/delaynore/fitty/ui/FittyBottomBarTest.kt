package com.delaynore.fitty.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import com.delaynore.fitty.ui.theme.FittyTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FittyBottomBarTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun tappingTheVisibleHistoryIconDuringTheSlideSelectsHistory() {
        var selected by mutableIntStateOf(0)
        val tabs = listOf(
            BottomTabItem("Home", BottomTabIcon.Home),
            BottomTabItem("History", BottomTabIcon.History),
            BottomTabItem("Settings", BottomTabIcon.Settings),
        )
        compose.setContent {
            FittyTheme {
                FittyBottomBar(tabs, selected, rememberScrollState()) { selected = it }
            }
        }

        val bar = compose.onNodeWithTag("bottom-nav-bar")
        val history = compose.onNodeWithContentDescription("History")
        val settings = compose.onNodeWithContentDescription("Settings")
        val restingHistoryIcon = Offset(
            x = history.fetchSemanticsNode().boundsInRoot.center.x - bar.fetchSemanticsNode().boundsInRoot.left,
            y = bar.fetchSemanticsNode().boundsInRoot.height / 2f,
        )
        compose.mainClock.autoAdvance = false
        settings.performTouchInput { click() }
        repeat(2) { compose.mainClock.advanceTimeByFrame() }
        settings.assertIsSelected()

        bar.performTouchInput { click(restingHistoryIcon) }
        repeat(2) { compose.mainClock.advanceTimeByFrame() }
        history.assertIsSelected()
    }
}
