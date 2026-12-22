package com.delaynore.fitty.ui.analytics

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.delaynore.fitty.data.exercises.ExerciseType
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
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnalyticsDynamicsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val utc: ZoneId = ZoneId.of("UTC")
    private val wednesday: LocalDate = LocalDate.of(2026, 4, 15)

    @Test
    fun dynamicsShowsDefaultsSwitchesPeriodsAndMetricsAndOpensWeekWorkouts() {
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(1L to sampleDay()),
        )
        val finishedSessionId = runBlocking {
            val sessionId = checkNotNull(workouts.startWorkout(1L))
            val session = checkNotNull(workouts.observeWorkout(sessionId).first())
            val exercise = session.exercises.first()
            assertTrue(workouts.logSet(sessionId, exercise, LoggedSet(1, SetResult.WeightAndReps(80.0, 10))))
            assertTrue(workouts.logSet(sessionId, exercise, LoggedSet(2, SetResult.WeightAndReps(80.0, 8))))
            assertTrue(workouts.finishWorkout(sessionId))
            sessionId
        }

        // FakeWorkoutsRepository finishes workouts at epoch millis = 0 (1970-01-01, Thursday -> incomplete week 1969-12-29..1970-01-04)
        val epochThursday = LocalDate.of(1970, 1, 1)
        val viewModel = AnalyticsViewModel(
            workouts = workouts,
            today = { epochThursday },
            zoneId = { utc },
        )
        var openedWorkoutId: Long? = null

        compose.setContent {
            FittyTheme {
                AnalyticsScreen(
                    viewModel = viewModel,
                    onOpenWorkoutDetails = { openedWorkoutId = it },
                    muscleMapViewport = { _, _, modifier -> Box(modifier) },
                )
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("analytics-mode-dynamics").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("analytics-dynamics-content").assertIsDisplayed()
        compose.onNodeWithTag("dynamics-slice-workouts").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithTag("dynamics-period-8").assertIsSelected()
        compose.onNodeWithTag("dynamics-weeks-count").assertTextContains("8 нед")
        compose.onNodeWithTag("dynamics-chart-type-label").assertTextContains("Столбцы")
        compose.onNodeWithTag("dynamics-badge-incomplete").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("dynamics-badge-first-week").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("dynamics-selected-value").performScrollTo().assertTextContains("2")

        // Switch period to 52 weeks
        compose.onNodeWithTag("dynamics-period-52").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-period-52").assertIsSelected()
        compose.onNodeWithTag("dynamics-weeks-count").assertTextContains("52 нед")

        // Switch metric to External Tonnage, then Average Duration (line chart)
        compose.onNodeWithTag("dynamics-metric-external_tonnage").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-chart-type-label").assertTextContains("Столбцы")
        compose.onNodeWithTag("dynamics-selected-value").assertTextContains("1 440 кг")

        compose.onNodeWithTag("dynamics-metric-average_duration").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-chart-type-label").assertTextContains("Линия")

        // Open week workouts sheet and click workout
        compose.onNodeWithTag("dynamics-open-week-workouts").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-week-workouts-sheet").assertIsDisplayed()
        compose.onNodeWithTag("dynamics-week-workout-$finishedSessionId").performClick()
        compose.waitForIdle()
        assertEquals(finishedSessionId, openedWorkoutId)

        // Delete workout -> empty state updates dynamically
        runBlocking {
            assertTrue(workouts.deleteCompletedWorkout(finishedSessionId))
        }
        compose.waitUntil(2_000) { !viewModel.uiState.value.hasCompletedWorkouts }
        compose.onNodeWithTag("analytics-dynamics-empty-state").assertIsDisplayed()
        compose.onNodeWithText("Здесь появится динамика после первой завершённой тренировки").assertIsDisplayed()
    }

    private fun sampleDay(): WorkoutSession = WorkoutSession(
        summary = WorkoutSummary(
            id = 1L,
            programName = "Upper / Lower",
            dayName = "Upper A",
            finishedAtMillis = null,
        ),
        exercises = listOf(
            WorkoutExercise(
                id = 10L,
                name = "Жим лёжа",
                sets = emptyList(),
                type = ExerciseType.WEIGHT_AND_REPS,
            ),
        ),
    )
}
