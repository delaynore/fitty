package com.delaynore.fitty.ui.analytics

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.height
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnalyticsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun emptyHistoryWithActiveWorkoutShowsCalmPlaceholderWithoutModeSwitcherOrBanner() {
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(1L to sampleDay()),
        )
        runBlocking { workouts.startWorkout(1L) }

        val viewModel = AnalyticsViewModel(workouts)
        compose.setContent {
            FittyTheme {
                AnalyticsScreen(viewModel)
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("analytics-empty-state").assertIsDisplayed()
        compose.onNodeWithText("Данных для аналитики пока нет").assertIsDisplayed()
        compose.onNodeWithTag("analytics-mode-week").assertDoesNotExist()
        compose.onNodeWithTag("analytics-mode-dynamics").assertDoesNotExist()
        compose.onNodeWithText("Продолжить тренировку").assertDoesNotExist()
        compose.onNodeWithText("Замеры тела").assertDoesNotExist()
    }

    @Test
    fun completedWorkoutUnlocksModeSwitcherAndKeepsHeaderHeightStableAndHidesActiveBanner() {
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(1L to sampleDay()),
        )
        runBlocking {
            val sessionId = checkNotNull(workouts.startWorkout(1L))
            val session = checkNotNull(workouts.observeWorkout(sessionId).first())
            val exercise = session.exercises.first()
            assertTrue(workouts.logSet(sessionId, exercise, LoggedSet(1, SetResult.WeightAndReps(60.0, 10))))
            assertTrue(workouts.finishWorkout(sessionId))
            workouts.startWorkout(1L)
        }

        val viewModel = AnalyticsViewModel(workouts)
        compose.setContent {
            FittyTheme {
                AnalyticsScreen(viewModel)
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        val weekTab = compose.onNodeWithTag("analytics-mode-week")
        val dynamicsTab = compose.onNodeWithTag("analytics-mode-dynamics")
        val header = compose.onNodeWithTag("analytics-header")

        weekTab.assertIsDisplayed().assertIsSelected()
        dynamicsTab.assertIsDisplayed().assertIsNotSelected()
        compose.onNodeWithTag("analytics-week-content").assertIsDisplayed()
        compose.onNodeWithTag("analytics-week-slot").assertIsDisplayed()
        compose.onNodeWithText("Продолжить тренировку").assertDoesNotExist()
        val weekHeaderHeight = header.getUnclippedBoundsInRoot().height

        dynamicsTab.performClick()
        compose.waitForIdle()
        dynamicsTab.assertIsSelected()
        weekTab.assertIsNotSelected()
        compose.onNodeWithTag("analytics-dynamics-placeholder").assertIsDisplayed()
        compose.onNodeWithText("Динамика появится позже").assertIsDisplayed()
        compose.onNodeWithText("Продолжить тренировку").assertDoesNotExist()
        assertEquals(weekHeaderHeight, header.getUnclippedBoundsInRoot().height)

        weekTab.performClick()
        compose.waitForIdle()
        weekTab.assertIsSelected()
        compose.onNodeWithTag("analytics-week-content").assertIsDisplayed()
    }

    private fun sampleDay() = WorkoutSession(
        summary = WorkoutSummary(
            id = 0L,
            programName = "Strength",
            dayName = "Day 1",
            finishedAtMillis = null,
            programId = 1L,
            trainingDayId = 1L,
        ),
        exercises = listOf(
            WorkoutExercise(id = 1L, name = "Жим лёжа", sets = emptyList()),
        ),
    )
}
