package com.delaynore.fitty

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.ui.FittyConfirmationSheet
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = RootNavigationTestApplication::class)
class RootNavigationTest {
    @get:Rule(order = 0)
    val database = FittyDatabaseRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun bottomBarIs64DpOnRootTabsHiddenOnChildrenAndBackReturnsToHome() {
        compose.awaitText("Fitty")
        compose.onNodeWithTag("bottom-nav-bar").assertIsDisplayed().assertHeightIsEqualTo(64.dp)
        compose.onNodeWithContentDescription("Главная").assertIsSelected()

        compose.onNodeWithContentDescription("История").assertIsNotSelected().performClick()
        compose.awaitNode(hasTestTag("history-calendar-zone"))
        compose.onNodeWithTag("bottom-nav-bar").assertIsDisplayed().assertHeightIsEqualTo(64.dp)
        compose.onNodeWithContentDescription("История").assertIsSelected()

        compose.onNodeWithContentDescription("Аналитика").assertIsNotSelected().performClick()
        compose.awaitNode(hasTestTag("analytics-empty-state"))
        compose.onNodeWithTag("bottom-nav-bar").assertIsDisplayed().assertHeightIsEqualTo(64.dp)
        compose.onNodeWithContentDescription("Аналитика").assertIsSelected()

        // Back from Analytics returns directly to Home
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.awaitText("Fitty")
        compose.onNodeWithContentDescription("Главная").assertIsSelected()

        compose.onNodeWithContentDescription("Настройки").assertIsNotSelected().performClick()
        compose.awaitText("О приложении")
        compose.onNodeWithTag("bottom-nav-bar").assertIsDisplayed().assertHeightIsEqualTo(64.dp)
        compose.onNodeWithContentDescription("Настройки").assertIsSelected()

        compose.scrollAboveBottomBar("Каталог упражнений").performClick()
        compose.awaitText("Каталог упражнений")
        compose.onNodeWithTag("bottom-nav-bar").assertDoesNotExist()

        compose.onNodeWithContentDescription("Назад").performClick()
        compose.awaitText("О приложении")
        compose.onNodeWithTag("bottom-nav-bar").assertIsDisplayed()

        // Back from Settings after switching from History returns directly to Home
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.awaitText("Fitty")
        compose.onNodeWithText("О приложении").assertDoesNotExist()
    }

    @Test
    fun floatingBarHandlesHorizontalAndVerticalSwipesAndTapsAboveTheIcon() {
        compose.awaitText("Fitty")
        val bar = compose.onNodeWithTag("bottom-nav-bar")
        bar.performTouchInput { swipeLeft() }
        compose.awaitNode(hasTestTag("history-calendar-zone"))
        compose.onNodeWithContentDescription("История").assertIsSelected()

        compose.onNodeWithContentDescription("Настройки").performTouchInput {
            click(center.copy(y = height * 0.06f))
        }
        compose.onNodeWithContentDescription("Настройки").assertIsSelected()
        val settingsHeader = compose.onNodeWithText("Настройки").assertIsDisplayed()

        bar.performTouchInput { swipe(center, center.copy(y = -height * 4f)) }
        settingsHeader.assertIsNotDisplayed()
        compose.onNodeWithContentDescription("Настройки").assertIsSelected()
    }

    @Test
    fun diagonalSwipeStaysInTrainingDayRowWhenDaysFit() {
        assertDiagonalSwipeStaysInTrainingDayRow(dayCount = 1)
    }

    @Test
    fun diagonalSwipeScrollsOverflowingTrainingDayRow() {
        assertDiagonalSwipeStaysInTrainingDayRow(dayCount = 12)
    }

    @Test
    fun swipingExerciseCardChangesOneDayAndStaysOnHomeAtBothEnds() {
        showTrainingDays(2)
        val card = compose.scrollAboveBottomBar(compose.onNodeWithTag("home-day-exercises"))
        val title = compose.onNodeWithTag("home-selected-day-title")
        title.assertTextEquals("Day 1")
        card.performTouchInput { swipeLeft() }
        title.assertTextEquals("Day 2")
        card.performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Главная").assertIsSelected()
        title.assertTextEquals("Day 2")
        card.performTouchInput { swipeRight() }
        title.assertTextEquals("Day 1")
        card.performTouchInput { swipeRight() }
        title.assertTextEquals("Day 1")
        compose.onNodeWithContentDescription("Главная").assertIsSelected()
    }

    @Test
    fun draggingExercisesPreviewsTheNeighborBeforeReleaseAndCanBeReversed() {
        showTrainingDays(2)
        val card = compose.scrollAboveBottomBar(compose.onNodeWithTag("home-day-exercises"))
        val title = compose.onNodeWithTag("home-selected-day-title")
        val start = title.getUnclippedBoundsInRoot().left
        card.performTouchInput {
            down(center.copy(x = width * 0.8f))
            moveBy(Offset(-width * 0.1f, 0f))
            moveBy(Offset(-width * 0.55f, 0f))
        }
        assertTrue(title.getUnclippedBoundsInRoot().left < start)
        val tabs = hasAnyAncestor(hasTestTag("home-day-chips"))
        compose.onNode(tabs and hasText("Day 2")).assertIsSelected()
        title.assertTextEquals("Day 1")
        card.performTouchInput {
            moveBy(Offset(width * 0.65f, 0f))
            up()
        }
        title.assertTextEquals("Day 1")
        compose.onNode(tabs and hasText("Day 1")).assertIsSelected()
        assertEquals(start, title.getUnclippedBoundsInRoot().left)
    }

    private fun showTrainingDays(dayCount: Int) {
        val programs = ApplicationProvider.getApplicationContext<FittyApplication>()
            .appContainer(null).programs
        runBlocking {
            val exercise = TrainingExercise(0, "Bench press", null, null)
            programs.saveProgram(
                TrainingProgram(0, "Strength", List(dayCount) { TrainingDay(0, "Day ${it + 1}", listOf(exercise)) }),
            )
        }
        compose.awaitNode(hasTestTag("home-day-chips"))
    }

    private fun assertDiagonalSwipeStaysInTrainingDayRow(dayCount: Int) {
        showTrainingDays(dayCount)
        val row = compose.scrollAboveBottomBar(compose.onNodeWithTag("home-day-chips"))
        val initialScroll = row.fetchSemanticsNode().config[SemanticsProperties.HorizontalScrollAxisRange].value()
        row.performTouchInput {
            val slop = viewConfiguration.touchSlop
            down(centerRight.copy(x = width * 0.8f))
            // The diagonal crosses radial slop before it crosses horizontal slop.
            moveBy(Offset(-0.8f * slop, 0.7f * slop))
            moveTo(center.copy(x = width * 0.2f))
            up()
        }
        compose.onNodeWithContentDescription("Главная").assertIsSelected()
        val finalScroll = row.fetchSemanticsNode().config[SemanticsProperties.HorizontalScrollAxisRange].value()
        if (dayCount > 1) assertTrue(finalScroll > initialScroll)
    }

    @Test
    fun barSwipeDuringTabSlideSelectsNeighborAndNextTapRedirectsSlide() {
        compose.awaitText("Fitty")
        val home = compose.onNodeWithContentDescription("Главная")
        val history = compose.onNodeWithContentDescription("История")
        val analytics = compose.onNodeWithContentDescription("Аналитика")
        val bar = compose.onNodeWithTag("bottom-nav-bar")
        compose.mainClock.autoAdvance = false

        history.performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(80)
        history.assertIsSelected()

        bar.performTouchInput { swipeLeft(durationMillis = 100) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(48)
        analytics.assertIsSelected()

        home.performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        home.assertIsSelected()
        analytics.assertIsNotSelected()
        compose.onNodeWithText("Fitty").assertIsDisplayed()

        history.performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(80)
        history.assertIsSelected()
        bar.performTouchInput {
            down(centerRight.copy(x = width * 0.9f))
            moveBy(Offset(-40.dp.toPx(), 0f))
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        history.assertIsSelected()
        bar.performTouchInput {
            moveTo(centerLeft)
            up()
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(350)
        analytics.assertIsSelected()
    }

    @Test
    fun barSwipeReversedAfterTabSlideSelectsTheVisibleNeighbor() {
        assertBarSwipeReversalAfterTabSlide(reverseBy = 32.dp, expectedTab = "Главная")
    }

    @Test
    fun barSwipeReversedBelowThresholdAfterTabSlideStaysOnTheCurrentTab() {
        assertBarSwipeReversalAfterTabSlide(reverseBy = 16.dp, expectedTab = "История")
    }

    private fun assertBarSwipeReversalAfterTabSlide(reverseBy: Dp, expectedTab: String) {
        val home = compose.onNodeWithContentDescription("Главная")
        val history = compose.onNodeWithContentDescription("История")
        val heading = compose.onNodeWithText("История")
        val bar = compose.onNodeWithTag("bottom-nav-bar")
        compose.awaitText("Создать программу")
        history.performClick()
        compose.awaitNode(hasTestTag("history-calendar-zone"))
        home.performClick()
        compose.awaitText("Создать программу")
        compose.mainClock.autoAdvance = false

        history.performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(80)
        history.assertIsSelected()
        bar.performTouchInput {
            down(center)
            moveBy(Offset(-80.dp.toPx(), 0f))
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        val settledLeft = heading.getUnclippedBoundsInRoot().left

        bar.performTouchInput { moveBy(Offset(reverseBy.toPx(), 0f)) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        assertEquals(settledLeft + reverseBy, heading.getUnclippedBoundsInRoot().left)
        bar.performTouchInput { up() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(350)
        compose.onNodeWithContentDescription(expectedTab).assertIsSelected()
        compose.mainClock.autoAdvance = true
    }

    @Test
    @Config(qualifiers = "w360dp-h230dp")
    fun floatingBarScrollsEmptyHistoryAndRetapReturnsToTop() {
        compose.awaitText("Fitty")
        val historyTab = compose.onNodeWithContentDescription("История")
        historyTab.performClick()

        val targetTag = "history-calendar-zone"
        compose.awaitNode(hasTestTag(targetTag))
        val target = compose.onNodeWithTag(targetTag)
        val initialTop = target.getUnclippedBoundsInRoot().top
        val bar = compose.onNodeWithTag("bottom-nav-bar")
        bar.performTouchInput { swipe(center, center.copy(y = -height.toFloat())) }
        val scrolledTop = target.getUnclippedBoundsInRoot().top
        assertTrue("The bar should scroll the empty History state", scrolledTop < initialTop)

        compose.onNodeWithContentDescription("Главная").performClick()
        historyTab.performClick()
        compose.awaitNode(hasTestTag(targetTag))
        assertEquals(scrolledTop, target.getUnclippedBoundsInRoot().top)

        historyTab.performClick()
        assertEquals(initialTop, target.getUnclippedBoundsInRoot().top)
    }

    @Test
    @Config(qualifiers = "w360dp-h230dp")
    fun leavingHistoryStopsItsRetapScrollAtTheCurrentPosition() {
        compose.awaitText("Fitty")
        val history = compose.onNodeWithContentDescription("История")
        history.performClick()
        compose.awaitNode(hasTestTag("history-calendar-zone"))
        val zone = compose.onNodeWithTag("history-calendar-zone")
        val initialTop = zone.getUnclippedBoundsInRoot().top
        compose.onNodeWithTag("bottom-nav-bar").performTouchInput {
            swipe(center, center.copy(y = -height * 3f))
        }
        val scrolledTop = zone.getUnclippedBoundsInRoot().top
        assertTrue(scrolledTop < initialTop)

        compose.mainClock.autoAdvance = false
        history.performClick()
        repeat(4) { compose.mainClock.advanceTimeByFrame() }
        assertTrue(zone.getUnclippedBoundsInRoot().top > scrolledTop)

        val home = compose.onNodeWithContentDescription("Главная")
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeUntil(192) { home.fetchSemanticsNode().config[SemanticsProperties.Selected] }
        val topAfterLeaving = zone.getUnclippedBoundsInRoot().top
        assertTrue(topAfterLeaving < initialTop)
        compose.mainClock.advanceTimeBy(600)
        compose.mainClock.autoAdvance = true
        history.performClick()
        compose.awaitNode(hasTestTag("history-calendar-zone"))

        assertEquals(topAfterLeaving, zone.getUnclippedBoundsInRoot().top)
    }

    @Test
    @Config(qualifiers = "w360dp-h230dp")
    fun analyticsSwipeOrderScrollPreservationAndRetapToTop() {
        compose.awaitText("Fitty")
        val bar = compose.onNodeWithTag("bottom-nav-bar")
        val history = compose.onNodeWithContentDescription("История")
        val analytics = compose.onNodeWithContentDescription("Аналитика")
        val settings = compose.onNodeWithContentDescription("Настройки")

        history.performClick()
        compose.awaitNode(hasTestTag("history-calendar-zone"))

        bar.performTouchInput { swipeLeft() }
        compose.awaitNode(hasTestTag("analytics-empty-state"))
        analytics.assertIsSelected()

        val emptyState = compose.onNodeWithTag("analytics-empty-state")
        val initialTop = emptyState.getUnclippedBoundsInRoot().top
        bar.performTouchInput { swipe(center, center.copy(y = -height.toFloat())) }
        val scrolledTop = emptyState.getUnclippedBoundsInRoot().top
        assertTrue("Expected bottom bar vertical swipe to scroll Analytics", scrolledTop < initialTop)

        bar.performTouchInput { swipeLeft() }
        compose.awaitText("О приложении")
        settings.assertIsSelected()

        bar.performTouchInput { swipeRight() }
        compose.awaitNode(hasTestTag("analytics-empty-state"))
        analytics.assertIsSelected()
        assertEquals(scrolledTop, emptyState.getUnclippedBoundsInRoot().top)

        analytics.performClick()
        compose.waitForIdle()
        assertEquals(initialTop, emptyState.getUnclippedBoundsInRoot().top)
    }

    @Test
    fun analyticsSelectedWeekPersistsAcrossRootTabsAndChildNavigation() {
        val container = ApplicationProvider.getApplicationContext<FittyApplication>().appContainer(null)
        runBlocking {
            container.programs.saveProgram(
                TrainingProgram(
                    id = 0,
                    name = "Strength",
                    days = listOf(TrainingDay(0, "Day 1", listOf(TrainingExercise(0, "Bench press", null, null)))),
                ),
            )
            val savedProgram = checkNotNull(container.programs.homeProgram.first())
            val sessionId = checkNotNull(container.workouts.startWorkout(savedProgram.days.first().id))
            val session = checkNotNull(container.workouts.observeWorkout(sessionId).first())
            assertTrue(
                container.workouts.logSet(
                    sessionId,
                    session.exercises.first(),
                    LoggedSet(1, SetResult.WeightAndReps(60.0, 10)),
                ),
            )
            assertTrue(container.workouts.finishWorkout(sessionId))
        }

        compose.awaitText("Fitty")
        compose.onNodeWithContentDescription("Аналитика").performClick()
        compose.awaitNode(hasTestTag("analytics-week-kpi"))
        val currentWeekLabel = compose.onNodeWithTag("analytics-week-label")
            .fetchSemanticsNode().config[SemanticsProperties.Text].single().text

        compose.onNodeWithTag("analytics-week-prev").performClick()
        compose.awaitNode(hasTestTag("analytics-empty-week-state"))
        val pastWeekLabel = compose.onNodeWithTag("analytics-week-label")
            .fetchSemanticsNode().config[SemanticsProperties.Text].single().text
        assertTrue("Expected week label to change after tapping previous week", pastWeekLabel != currentWeekLabel)

        // Switch through root tabs and open/close a child screen
        compose.onNodeWithContentDescription("Главная").performClick()
        compose.awaitText("Fitty")
        compose.onNodeWithContentDescription("История").performClick()
        compose.awaitNode(hasTestTag("history-calendar-zone"))
        compose.onNodeWithContentDescription("Настройки").performClick()
        compose.awaitText("О приложении")
        compose.scrollAboveBottomBar("Каталог упражнений").performClick()
        compose.awaitText("Каталог упражнений")
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.awaitText("О приложении")

        // Return to Analytics -> previously selected past week is still active
        compose.onNodeWithContentDescription("Аналитика").performClick()
        compose.awaitNode(hasTestTag("analytics-empty-week-state"))
        compose.onNodeWithTag("analytics-week-label").assertTextEquals(pastWeekLabel)
    }

    @Test
    fun achievementsTileOpensChildWithoutBottomBarPreservesWeekAndOpensWorkoutAndExercise() {
        val container = ApplicationProvider.getApplicationContext<FittyApplication>().appContainer(null)
        runBlocking {
            container.programs.saveProgram(
                TrainingProgram(
                    id = 0,
                    name = "Strength",
                    days = listOf(TrainingDay(0, "Day 1", listOf(TrainingExercise(0, "Bench press", null, null, catalogExerciseId = "barbell-bench-press")))),
                ),
            )
            val savedProgram = checkNotNull(container.programs.homeProgram.first())
            val s1 = checkNotNull(container.workouts.startWorkout(savedProgram.days.first().id))
            val session1 = checkNotNull(container.workouts.observeWorkout(s1).first())
            assertTrue(container.workouts.logSet(s1, session1.exercises.first(), LoggedSet(1, SetResult.WeightAndReps(60.0, 10))))
            assertTrue(container.workouts.finishWorkout(s1))

            val s2 = checkNotNull(container.workouts.startWorkout(savedProgram.days.first().id))
            val session2 = checkNotNull(container.workouts.observeWorkout(s2).first())
            assertTrue(container.workouts.logSet(s2, session2.exercises.first(), LoggedSet(1, SetResult.WeightAndReps(80.0, 8))))
            assertTrue(container.workouts.finishWorkout(s2))
        }

        compose.awaitText("Fitty")
        compose.onNodeWithContentDescription("Аналитика").performClick()
        compose.awaitNode(hasTestTag("analytics-week-kpi"))
        compose.onNodeWithTag("analytics-week-prev").performClick()
        compose.awaitNode(hasTestTag("analytics-empty-week-state"))
        val pastWeekLabel = compose.onNodeWithTag("analytics-week-label")
            .fetchSemanticsNode().config[SemanticsProperties.Text].single().text

        // Open Records & Achievements from the bento tile -> bottom bar hidden
        compose.onNodeWithTag("analytics-achievements-card").performScrollTo().performClick()
        compose.awaitNode(hasTestTag("achievements-screen"))
        compose.onNodeWithTag("bottom-nav-bar").assertDoesNotExist()

        // Tap exercise record -> opens ExerciseCardRoute, back returns to Achievements
        compose.onNodeWithTag("achievements-screen").performScrollToNode(hasTestTag("achievements-best-exercise-0"))
        compose.onNodeWithTag("achievements-best-exercise-0").performClick()
        compose.awaitText("Жим штанги лёжа")
        compose.onNodeWithTag("bottom-nav-bar").assertDoesNotExist()
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.awaitNode(hasTestTag("achievements-screen"))

        // Tap session record -> opens WorkoutDetailsRoute, back returns to Achievements
        compose.onNodeWithTag("achievements-screen").performScrollToNode(hasTestTag("achievements-best-session-0"))
        compose.onNodeWithTag("achievements-best-session-0").performClick()
        compose.awaitNode(hasTestTag("workout-details-hero"))
        compose.onNodeWithTag("bottom-nav-bar").assertDoesNotExist()
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.awaitNode(hasTestTag("achievements-screen"))

        // Back from Achievements returns to Analytics with preserved week and bottom bar restored
        compose.onNodeWithTag("achievements-back").performClick()
        compose.awaitNode(hasTestTag("analytics-empty-week-state"))
        compose.onNodeWithTag("analytics-week-label").assertTextEquals(pastWeekLabel)
        compose.onNodeWithTag("bottom-nav-bar").assertIsDisplayed()
    }
}

internal fun ComposeTestRule.scrollAboveBottomBar(text: String): SemanticsNodeInteraction =
    scrollAboveBottomBar(onNodeWithText(text))

internal fun ComposeTestRule.scrollAboveBottomBar(node: SemanticsNodeInteraction): SemanticsNodeInteraction {
    node.performScrollTo()
    val bar = onNodeWithTag("bottom-nav-bar")
    val overlap = node.fetchSemanticsNode().boundsInRoot.bottom - bar.fetchSemanticsNode().boundsInRoot.top
    if (overlap > 0) {
        bar.performSemanticsAction(SemanticsActions.ScrollBy) { scrollBy ->
            val _ = scrollBy(0f, overlap)
        }
    }
    return node
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TabScrollAndBackPriorityTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun tabScrollStatePreservesAcrossSwitchAndResetsToZeroOnActiveRetap() {
        var activeTab by mutableStateOf(0)
        lateinit var scrollA: androidx.compose.foundation.ScrollState
        lateinit var scope: kotlinx.coroutines.CoroutineScope

        rule.setContent {
            scrollA = rememberScrollState()
            val scrollB = rememberScrollState()
            scope = rememberCoroutineScope()
            FittyTheme {
                Box(Modifier.height(200.dp)) {
                    if (activeTab == 0) {
                        Column(Modifier.fillMaxWidth().verticalScroll(scrollA)) {
                            repeat(30) { Text("Item A $it") }
                        }
                    } else {
                        Column(Modifier.fillMaxWidth().verticalScroll(scrollB)) {
                            repeat(30) { Text("Item B $it") }
                        }
                    }
                }
            }
        }

        rule.runOnIdle {
            scope.launch { scrollA.scrollTo(300) }
        }
        rule.waitForIdle()
        val savedScroll = scrollA.value
        assertTrue(savedScroll > 0)

        activeTab = 1
        rule.waitForIdle()
        activeTab = 0
        rule.waitForIdle()
        assertEquals(savedScroll, scrollA.value)

        // Simulate active-tab retap scrolling smoothly to 0
        rule.runOnIdle {
            scope.launch { scrollA.animateScrollTo(0) }
        }
        rule.waitForIdle()
        assertEquals(0, scrollA.value)
    }

    @Test
    fun backClosesModalSheetBeforeScreenAndIsIgnoredWhileSaving() {
        var showSheet by mutableStateOf(true)
        var saving by mutableStateOf(false)
        var screenBackCount = 0
        lateinit var dispatcher: androidx.activity.OnBackPressedDispatcher

        rule.setContent {
            dispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            FittyTheme {
                BackHandler(enabled = !saving) { screenBackCount++ }
                if (showSheet) {
                    FittyConfirmationSheet(
                        title = "Подтверждение",
                        confirmLabel = "Ок",
                        dismissLabel = "Отмена",
                        onConfirm = {},
                        onDismiss = { showSheet = false },
                        busy = saving,
                    )
                }
            }
        }

        // With sheet open and not saving, Back closes the sheet without triggering screen Back
        rule.runOnIdle {
            (checkNotNull(ShadowDialog.getLatestDialog()) as androidx.activity.ComponentDialog)
                .onBackPressedDispatcher
                .onBackPressed()
        }
        rule.waitUntil(2_000) { !showSheet }
        assertEquals(0, screenBackCount)

        // While saving = true, screen Back is ignored
        saving = true
        rule.waitForIdle()
        rule.runOnIdle { dispatcher.onBackPressed() }
        rule.waitForIdle()
        assertEquals(0, screenBackCount)

        // Once saving finishes, Back navigates back on the screen
        saving = false
        rule.waitForIdle()
        rule.runOnIdle { dispatcher.onBackPressed() }
        rule.waitForIdle()
        assertEquals(1, screenBackCount)
    }
}

class RootNavigationTestApplication : ConsentedTestApplication() {
    override val databaseName = "root-navigation-test.db"
}
