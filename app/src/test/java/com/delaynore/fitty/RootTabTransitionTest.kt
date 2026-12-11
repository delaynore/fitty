package com.delaynore.fitty

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.navigation.RootTab
import com.delaynore.fitty.navigation.RootTabTransition
import com.delaynore.fitty.navigation.RootTabTransitionState
import com.delaynore.fitty.navigation.rootTabSwipe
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

    private var selected by mutableStateOf(RootTab.Home)

    private fun setSwipeContent() {
        compose.setContent {
            val transition = remember { RootTabTransitionState(selected) }
            Box(
                Modifier.fillMaxSize()
                    .testTag("tab-viewport")
                    .rootTabSwipe(
                        tab = selected,
                        transition = transition,
                        systemGestures = WindowInsets(0, 0, 0, 0),
                        contentPadding = PaddingValues(),
                        layoutDirection = LayoutDirection.Ltr,
                        onSelect = { selected = it },
                    ),
            ) {
                RootTabTransition(selected, transition) { tab ->
                    Box(Modifier.fillMaxSize().semantics { contentDescription = tab.name })
                }
            }
        }
    }

    @Test
    fun swipeMovesAdjacentPagesBeforeReleaseAndSelectsOnlyOneTab() {
        setSwipeContent()
        val viewport = compose.onNodeWithTag("tab-viewport")
        val home = compose.onNodeWithContentDescription(RootTab.Home.name)
        val history = compose.onNodeWithContentDescription(RootTab.History.name)
        val initialBounds = home.fetchSemanticsNode().boundsInRoot

        viewport.performTouchInput {
            down(centerRight.copy(x = width * 0.9f))
            moveTo(center)
        }
        val homeDuringDrag = home.fetchSemanticsNode().boundsInRoot
        val historyDuringDrag = history.fetchSemanticsNode().boundsInRoot
        assertTrue(homeDuringDrag.right < initialBounds.right)
        assertEquals(homeDuringDrag.right, historyDuringDrag.left)
        assertEquals(initialBounds.right, historyDuringDrag.right)
        compose.runOnIdle { assertEquals(RootTab.Home, selected) }

        viewport.performTouchInput {
            moveTo(centerLeft)
            up()
        }
        compose.runOnIdle { assertEquals(RootTab.History, selected) }
        assertEquals(initialBounds, history.fetchSemanticsNode().boundsInRoot)
        home.assertDoesNotExist()
    }

    @Test
    fun shortSwipeEndingBeforeRecompositionReturnsHomeAndAllowsAnotherSwipe() {
        assertBatchedSwipeReturnsHome(cancelled = false)
    }

    @Test
    fun cancelledSwipeEndingBeforeRecompositionReturnsHomeAndAllowsAnotherSwipe() {
        assertBatchedSwipeReturnsHome(cancelled = true)
    }

    private fun assertBatchedSwipeReturnsHome(cancelled: Boolean) {
        setSwipeContent()
        val viewport = compose.onNodeWithTag("tab-viewport")
        val home = compose.onNodeWithContentDescription(RootTab.Home.name)
        val history = compose.onNodeWithContentDescription(RootTab.History.name)
        val initialBounds = home.fetchSemanticsNode().boundsInRoot

        compose.mainClock.autoAdvance = false
        viewport.performTouchInput {
            down(center)
            val beyondSlop = if (cancelled) 40.dp.toPx() else 6.dp.toPx()
            moveBy(Offset(-viewConfiguration.touchSlop - beyondSlop, 0f))
            if (cancelled) cancel() else up()
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(350)
        assertEquals(initialBounds, home.fetchSemanticsNode().boundsInRoot)
        history.assertDoesNotExist()
        compose.runOnIdle { assertEquals(RootTab.Home, selected) }

        viewport.performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(350)
        assertEquals(initialBounds, history.fetchSemanticsNode().boundsInRoot)
        home.assertDoesNotExist()
        compose.runOnIdle { assertEquals(RootTab.History, selected) }
    }

    @Test
    fun interruptedSlidesKeepPagesAdjacentAndSettleOnTheLatestTab() {
        var target by mutableStateOf(RootTab.Home)
        compose.setContent {
            val transition = remember { RootTabTransitionState(target) }
            RootTabTransition(target, transition) { tab ->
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
