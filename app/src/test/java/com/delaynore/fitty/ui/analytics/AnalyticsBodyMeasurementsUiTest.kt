package com.delaynore.fitty.ui.analytics

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.measurements.FakeBodyMeasurementsRepository
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.BodyWeightParticipation
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.WeightRecordingMethod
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
class AnalyticsBodyMeasurementsUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val utc: ZoneId = ZoneId.of("UTC")
    private val epochWeekToday: LocalDate = LocalDate.of(1970, 1, 2)

    @Test
    fun emptyWorkoutHistoryHidesBodyMeasurementsSectionAndDynamicsLinkEvenWhenMeasurementsExist() {
        val workouts = FakeWorkoutsRepository(trainingDays = mapOf(1L to sampleDay()))
        val measurements = FakeBodyMeasurementsRepository()
        runBlocking {
            measurements.saveEntry(
                recordedAtMinuteMillis = 60_000L,
                inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 80.0)),
            )
            measurements.saveEntry(
                recordedAtMinuteMillis = 120_000L,
                inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 79.5)),
            )
        }

        val viewModel = AnalyticsViewModel(
            workouts = workouts,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            bodyMeasurements = measurements,
            today = { epochWeekToday },
            zoneId = { utc },
            nowMillis = { 180_000L },
        )

        compose.setContent {
            FittyTheme {
                AnalyticsScreen(
                    viewModel = viewModel,
                    muscleMapViewport = { _, _, modifier -> Box(modifier) },
                )
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("analytics-empty-state").assertIsDisplayed()
        compose.onNodeWithTag("analytics-body-measurements-section").assertDoesNotExist()

        compose.onNodeWithTag("analytics-mode-dynamics").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("analytics-dynamics-empty-state").assertIsDisplayed()
        compose.onNodeWithTag("dynamics-open-body-measurements").assertDoesNotExist()
    }

    @Test
    fun weekShowsBodyMeasurementsWithSparklinesQuickEntryAndChartNavigationAndDynamicsLink() {
        val workouts = FakeWorkoutsRepository(trainingDays = mapOf(1L to sampleDay()))
        val measurements = FakeBodyMeasurementsRepository()
        runBlocking {
            val sessionId = checkNotNull(workouts.startWorkout(1L))
            val session = checkNotNull(workouts.observeWorkout(sessionId).first())
            val exercise = session.exercises.first()
            assertTrue(workouts.logSet(sessionId, exercise, LoggedSet(1, SetResult.WeightAndReps(60.0, 10))))
            assertTrue(workouts.finishWorkout(sessionId))

            measurements.saveEntry(
                recordedAtMinuteMillis = 60_000L,
                inputs = listOf(
                    BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 80.0),
                    BodyMeasurementInput(BuiltInBodyMetrics.CHEST_ID, MeasurementSide.UNSPECIFIED, 100.0),
                ),
            )
            measurements.saveEntry(
                recordedAtMinuteMillis = 120_000L,
                inputs = listOf(
                    BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 79.0),
                    BodyMeasurementInput(BuiltInBodyMetrics.CHEST_ID, MeasurementSide.UNSPECIFIED, 101.0),
                ),
            )
        }

        val weekSelection = AnalyticsWeekSelection()
        var openedChartMetricId: String? = null
        var openedBodyMeasurements = false
        var currentTime = 180_000L

        val viewModel = AnalyticsViewModel(
            workouts = workouts,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            weekSelection = weekSelection,
            bodyMeasurements = measurements,
            today = { epochWeekToday },
            zoneId = { utc },
            nowMillis = { currentTime },
        )

        compose.setContent {
            FittyTheme {
                AnalyticsScreen(
                    viewModel = viewModel,
                    onOpenBodyMetricChart = { openedChartMetricId = it },
                    onOpenBodyMeasurements = { openedBodyMeasurements = true },
                    muscleMapViewport = { _, _, modifier -> Box(modifier) },
                )
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }

        compose.onNodeWithText("1 390 кг").assertExists()

        // Select previous week to verify week selection is preserved when opening chart
        compose.onNodeWithTag("analytics-week-prev").performScrollTo().performClick()
        compose.waitForIdle()
        val chosenWeek = viewModel.uiState.value.selectedWeekStart

        compose.onNodeWithTag("analytics-body-measurements-section").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("analytics-body-metric-body_weight").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("analytics-body-sparkline-body_weight", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("analytics-body-metric-body_weight").assertTextContains("↓", substring = true)
        compose.onNodeWithTag("analytics-body-metric-chest").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("analytics-body-metric-chest").assertTextContains("↑", substring = true)

        // Tap metric -> opens chart and keeps selected week
        compose.onNodeWithTag("analytics-body-metric-body_weight").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(BuiltInBodyMetrics.BODY_WEIGHT_ID, openedChartMetricId)
        assertEquals(chosenWeek, viewModel.uiState.value.selectedWeekStart)

        compose.onNodeWithTag("analytics-week-next").performScrollTo().performClick()
        val currentWeek = viewModel.uiState.value.selectedWeekStart

        // Quick entry updates the measurement and the visible weekly tonnage.
        compose.onNodeWithTag("analytics-body-measurements-add").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("analytics-quick-measurement-sheet").assertIsDisplayed()
        compose.onNodeWithText("Пред.: 79,0").assertExists()
        compose.runOnIdle { viewModel.updateQuickMeasurementMinute(120_000L) }
        compose.onNodeWithText("Пред.: 80,0").assertExists()
        compose.runOnIdle { viewModel.updateQuickMeasurementMinute(60_000L) }
        compose.onNodeWithText("Пред.: 80,0").assertDoesNotExist()
        compose.onNodeWithText("Пред.: 79,0").assertDoesNotExist()
        compose.runOnIdle { viewModel.updateQuickMeasurementUseCurrentTime(true) }
        compose.onNodeWithText("Пред.: 79,0").assertExists()
        compose.onNodeWithTag("measurement-input-body_weight").performScrollTo().performTextInput("81.5")
        compose.waitForIdle()
        currentTime = 240_000L
        compose.onNodeWithTag("analytics-quick-measurement-save").performClick()
        compose.waitForIdle()
        assertEquals(null, viewModel.uiState.value.quickMeasurementEntry)
        compose.waitUntil(2_000) {
            viewModel.uiState.value.bodyMeasurementItems
                .firstOrNull { it.metric.id == BuiltInBodyMetrics.BODY_WEIGHT_ID }
                ?.latestValue == 81.5
        }
        compose.onNodeWithTag("analytics-body-metric-body_weight")
            .performScrollTo()
            .assertTextContains("↑", substring = true)
        assertEquals(currentWeek, viewModel.uiState.value.selectedWeekStart)
        compose.onNodeWithText("1 415 кг").assertExists()

        // Switch to Dynamics -> link opens Body Measurements and mode stays DYNAMICS
        compose.onNodeWithTag("analytics-mode-dynamics").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-open-body-measurements").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(openedBodyMeasurements)
        assertEquals(AnalyticsMode.DYNAMICS, viewModel.uiState.value.mode)
    }

    private fun sampleDay(): WorkoutSession = WorkoutSession(
        summary = WorkoutSummary(
            id = 0L,
            programName = "Strength",
            dayName = "Day 1",
            startedAtMillis = 240_000L,
            finishedAtMillis = null,
            programId = 1L,
            trainingDayId = 1L,
        ),
        exercises = listOf(
            WorkoutExercise(
                id = 1L,
                name = "Жим лёжа",
                catalogExerciseId = "bench",
                type = ExerciseType.WEIGHT_AND_REPS,
                sets = emptyList(),
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = "Жим лёжа",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    weightRecordingMethod = WeightRecordingMethod.ADDED_WEIGHT,
                    bodyWeightParticipation = BodyWeightParticipation.FULL,
                ),
            ),
        ),
    )
}
