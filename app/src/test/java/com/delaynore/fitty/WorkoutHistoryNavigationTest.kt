package com.delaynore.fitty

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w390dp-h844dp", application = ConsentedTestApplication::class)
class WorkoutHistoryNavigationTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val application get() = ApplicationProvider.getApplicationContext<FittyApplication>()

    @After
    fun deleteDatabase() {
        application.deleteDatabase()
    }

    @Test
    fun backFromCompletedWorkoutReturnsToHistory() {
        val id = createWorkout()
        runBlocking { assertTrue(application.appContainer(null).workouts.finishWorkout(id)) }

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithContentDescription("История").performClick()
            compose.awaitNode(hasTestTag("history-calendar-list"))
            compose.onNodeWithTag("history-calendar-list").performScrollToNode(hasTestTag("history-card-$id"))
            compose.scrollAboveBottomBar(compose.onNodeWithTag("history-card-$id")).performClick()
            compose.awaitText("60,5 кг × 8")
            compose.onNodeWithText("Жим штанги лёжа").assertIsDisplayed()

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

            compose.onNodeWithText("60,5 кг × 8").assertDoesNotExist()
            compose.onNodeWithText("День А").assertIsDisplayed()
            compose.onNodeWithText("Силовая").assertIsDisplayed()
        }
    }

    @Test
    fun backFromDetailsOpenedDuringTheHistorySlideShowsHistoryInPlace() {
        val id = createCompletedWorkouts(count = 1).single()
        val card = compose.onNodeWithTag("history-card-$id")
        val history = compose.onNodeWithContentDescription("История")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            history.performClick()
            compose.awaitNode(hasTestTag("history-card-$id"))
            compose.onNodeWithTag("history-calendar-list").performScrollToNode(hasTestTag("history-card-$id"))
            compose.scrollAboveBottomBar(card)
            val settledBounds = card.getUnclippedBoundsInRoot()
            compose.onNodeWithContentDescription("Главная").performClick()
            compose.waitForIdle()

            compose.mainClock.autoAdvance = false
            history.performClick()
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(160)
            assertTrue(card.getUnclippedBoundsInRoot().left > settledBounds.left)
            card.performClick()
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(400)
            compose.onNodeWithTag("bottom-nav-bar").assertDoesNotExist()
            compose.mainClock.autoAdvance = true
            compose.awaitText("60,5 кг × 8")

            compose.mainClock.autoAdvance = false
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(64)
            compose.onNodeWithText("60,5 кг × 8").assertDoesNotExist()
            assertEquals(settledBounds, card.getUnclippedBoundsInRoot())
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun historyPreservesScrollOnBackFromDetailsAndScrollsToTopOnActiveTabRetap() {
        val completedIds = createCompletedWorkouts(count = 14)
        val oldestId = completedIds.first()
        val newestId = completedIds.last()

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithContentDescription("История").performClick()
            compose.awaitNode(hasTestTag("history-mode-list"))
            compose.onNodeWithTag("history-mode-list").performClick()
            compose.awaitText("День 14")

            compose.onNodeWithTag("history-feed-list")
                .performScrollToNode(hasTestTag("history-card-$oldestId"))
            compose.onNodeWithText("День 1").assertIsDisplayed()
            compose.onNodeWithText("День 14").assertDoesNotExist()

            compose.onNodeWithTag("history-card-$oldestId").performClick()
            compose.awaitText("60,5 кг × 8")
            compose.onNodeWithTag("bottom-nav-bar").assertDoesNotExist()

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

            compose.awaitText("День 1")
            compose.onNodeWithText("День 1").assertIsDisplayed()
            compose.onNodeWithText("День 14").assertDoesNotExist()

            // Re-tap active History tab in bottom nav bar to scroll smoothly to top
            compose.onNodeWithContentDescription("История").performClick()
            compose.waitUntil(timeoutMillis = 5_000) {
                compose.onAllNodes(hasTestTag("history-card-$newestId")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("День 14").assertIsDisplayed()
        }
    }

    @Test
    fun cancellingWorkoutRequiresConfirmationAndReturnsToTheTrainingDay() {
        createWorkout()
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.awaitText("1 подход")
            compose.onNodeWithText("Отменить").performClick()
            compose.onNodeWithText("Отменить тренировку?").assertIsDisplayed()
            compose.onNodeWithText("Оставить тренировку").performClick()
            compose.onNodeWithText("Продолжить тренировку").assertIsDisplayed()

            compose.onNodeWithText("Отменить").performClick()
            compose.onNodeWithText("Отменить тренировку").performClick()
            compose.waitUntil(timeoutMillis = 5_000) {
                compose.onAllNodes(hasText("Начать тренировку") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Продолжить тренировку").assertDoesNotExist()
        }
    }

    @Test
    fun calendarSwipeStaysInCalendarAndCardSwipeSwitchesTabs() {
        val id = createCompletedWorkouts(count = 1).single()

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("История").performClick()
            compose.awaitNode(hasTestTag("history-calendar-zone"))
            compose.awaitNode(hasTestTag("history-card-$id"))

            // Swiping left and right on the calendar at its single-month boundary stays on History
            val calendarZone = compose.onNodeWithTag("history-calendar-zone")
            calendarZone.performTouchInput { swipeLeft() }
            compose.onNodeWithContentDescription("История").assertIsSelected()
            calendarZone.performTouchInput { swipeRight() }
            compose.onNodeWithContentDescription("История").assertIsSelected()

            // Swiping left outside the calendar (on the workout card) switches to Analytics
            compose.onNodeWithTag("history-card-$id").performTouchInput { swipeLeft() }
            compose.onNodeWithContentDescription("Аналитика").assertIsSelected()
        }
    }

    @Test
    fun modePreferencePersistsAcrossRelaunch() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("История").performClick()
            compose.awaitNode(hasTestTag("history-mode-calendar"))
            compose.onNodeWithTag("history-mode-calendar").assertIsSelected()
            compose.onNodeWithTag("history-mode-list").performClick()
            compose.onNodeWithTag("history-mode-list").assertIsSelected()
        }
        application.closeDatabase()

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("История").performClick()
            compose.awaitNode(hasTestTag("history-mode-list"))
            compose.onNodeWithTag("history-mode-list").assertIsSelected()
        }
    }

    private fun createWorkout(): Long = runBlocking {
        val container = application.appContainer(null)
        container.programs.saveProgram(TrainingProgram(0, "Силовая", listOf(
            TrainingDay(0, "День А", listOf(TrainingExercise(0, "Жим штанги лёжа", null, null))),
        )))
        val dayId = requireNotNull(container.programs.homeProgram.first()).days.single().id
        val workoutId = requireNotNull(container.workouts.startWorkout(dayId))
        val exercise = requireNotNull(container.workouts.observeWorkout(workoutId).first()).exercises.single()
        assertTrue(container.workouts.logSet(workoutId, exercise, LoggedSet(1, SetResult.WeightAndReps(60.5, 8))))
        workoutId
    }

    private fun createCompletedWorkouts(count: Int): List<Long> = runBlocking {
        val container = application.appContainer(null)
        val days = (1..count).map { index ->
            TrainingDay(0, "День $index", listOf(TrainingExercise(0, "Жим штанги лёжа", null, null)))
        }
        container.programs.saveProgram(TrainingProgram(0, "Силовая", days))
        val savedDays = requireNotNull(container.programs.homeProgram.first()).days
        savedDays.map { day ->
            val workoutId = requireNotNull(container.workouts.startWorkout(day.id))
            val exercise = requireNotNull(container.workouts.observeWorkout(workoutId).first()).exercises.single()
            assertTrue(container.workouts.logSet(workoutId, exercise, LoggedSet(1, SetResult.WeightAndReps(60.5, 8))))
            assertTrue(container.workouts.finishWorkout(workoutId))
            workoutId
        }
    }
}
