package com.delaynore.fitty

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import com.delaynore.fitty.navigation.RootTab
import com.delaynore.fitty.navigation.RootTabTransition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RootTabTransitionTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun interruptedSlidesKeepPagesAdjacentAndSettleOnTheLatestTab() {
        var target by mutableStateOf(RootTab.Home)
        compose.setContent {
            RootTabTransition(target) { tab ->
                Box(
                    Modifier.fillMaxSize()
                        .testTag("tab-page")
                        .semantics { contentDescription = tab.name },
                )
            }
        }
        val pages = compose.onAllNodes(hasTestTag("tab-page"))
        val viewport = pages.fetchSemanticsNodes().single().boundsInRoot
        compose.mainClock.autoAdvance = false

        fun advanceFrames(count: Int) {
            repeat(count) {
                compose.mainClock.advanceTimeByFrame()
                val visible = pages.fetchSemanticsNodes()
                    .map { it.boundsInRoot }
                    .filter { it.width > 0f }
                    .sortedBy { it.left }
                assertTrue(visible.isNotEmpty())
                assertEquals(viewport.left, visible.first().left)
                assertEquals(viewport.right, visible.last().right)
                visible.zipWithNext().forEach { (left, right) -> assertEquals(left.right, right.left) }
                visible.forEach {
                    assertEquals(viewport.top, it.top)
                    assertEquals(viewport.bottom, it.bottom)
                }
            }
        }

        target = RootTab.Settings
        advanceFrames(6)
        compose.onNodeWithContentDescription(RootTab.History.name).assertDoesNotExist()
        val homeDuringForwardSlide = compose.onNodeWithContentDescription(RootTab.Home.name)
            .fetchSemanticsNode().boundsInRoot
        assertTrue(homeDuringForwardSlide.right < viewport.right)

        target = RootTab.History
        advanceFrames(6)
        assertTrue(
            compose.onNodeWithContentDescription(RootTab.Home.name).fetchSemanticsNode()
                .boundsInRoot.right > homeDuringForwardSlide.right,
        )
        target = RootTab.Home
        advanceFrames(22)
        assertEquals(viewport, pages.fetchSemanticsNodes().single().boundsInRoot)
        compose.onNodeWithContentDescription(RootTab.Home.name).assertExists()

        repeat(2) {
            target = RootTab.History
            advanceFrames(6)
            target = RootTab.Home
            advanceFrames(6)
            compose.onNodeWithContentDescription(RootTab.Settings.name).assertDoesNotExist()
        }
        advanceFrames(22)
        compose.onNodeWithContentDescription(RootTab.Home.name).assertExists()
        assertEquals(viewport, pages.fetchSemanticsNodes().single().boundsInRoot)
    }
}
