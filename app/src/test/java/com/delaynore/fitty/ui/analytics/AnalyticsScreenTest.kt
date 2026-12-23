package com.delaynore.fitty.ui.analytics

import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.height
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.MuscleLoadLevel
import com.delaynore.fitty.domain.MuscleMapFacing
import com.delaynore.fitty.domain.MuscleMapZone
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class AnalyticsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val utc: ZoneId = ZoneId.of("UTC")
    private val epochWeekToday: LocalDate = LocalDate.of(1970, 1, 2)

    @Test
    fun emptyHistoryWithActiveWorkoutShowsCalmPlaceholderWithoutModeSwitcherOrBanner() {
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(1L to sampleDay()),
        )
        runBlocking { workouts.startWorkout(1L) }

        val viewModel = AnalyticsViewModel(
            workouts = workouts,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { epochWeekToday },
            zoneId = { utc },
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
        compose.onNodeWithText("Данных для аналитики пока нет").assertIsDisplayed()
        compose.onNodeWithTag("analytics-mode-week").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithTag("analytics-mode-dynamics").assertIsDisplayed().assertIsNotSelected()
        compose.onNodeWithText("Продолжить тренировку").assertDoesNotExist()
        compose.onNodeWithText("Замеры тела").assertDoesNotExist()

        compose.onNodeWithTag("analytics-mode-dynamics").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("analytics-dynamics-empty-state").assertIsDisplayed()
        compose.onNodeWithText("Здесь появится динамика после первой завершённой тренировки").assertIsDisplayed()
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

        val viewModel = AnalyticsViewModel(
            workouts = workouts,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { epochWeekToday },
            zoneId = { utc },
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
        val weekTab = compose.onNodeWithTag("analytics-mode-week")
        val dynamicsTab = compose.onNodeWithTag("analytics-mode-dynamics")
        val header = compose.onNodeWithTag("analytics-header")

        weekTab.assertIsDisplayed().assertIsSelected()
        dynamicsTab.assertIsDisplayed().assertIsNotSelected()
        compose.onNodeWithTag("analytics-week-content").assertIsDisplayed()
        compose.onNodeWithTag("analytics-week-bar").assertIsDisplayed()
        compose.onNodeWithTag("analytics-week-slot").assertExists()
        compose.onNodeWithTag("analytics-week-kpi").assertExists()
        compose.onNodeWithTag("analytics-kpi-tonnage").assertExists()
        compose.onNodeWithTag("analytics-kpi-weighted-reps").assertExists()
        compose.onNodeWithTag("analytics-kpi-bodyweight-reps").assertDoesNotExist()
        compose.onNodeWithTag("analytics-kpi-exercise-duration").assertDoesNotExist()
        compose.onNodeWithTag("analytics-kpi-distance").assertDoesNotExist()
        compose.onNodeWithText("Продолжить тренировку").assertDoesNotExist()
        val weekHeaderHeight = header.getUnclippedBoundsInRoot().height

        dynamicsTab.performClick()
        compose.waitForIdle()
        dynamicsTab.assertIsSelected()
        weekTab.assertIsNotSelected()
        compose.onNodeWithTag("analytics-dynamics-content").assertIsDisplayed()
        compose.onNodeWithText("Продолжить тренировку").assertDoesNotExist()
        assertEquals(weekHeaderHeight, header.getUnclippedBoundsInRoot().height)

        weekTab.performClick()
        compose.waitForIdle()
        weekTab.assertIsSelected()
        compose.onNodeWithTag("analytics-week-content").assertIsDisplayed()
    }

    @Test
    fun weekSelectorBarKeepsConstantHeightAndEmptyWeekButtonsWork() {
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(1L to sampleDay()),
        )
        runBlocking {
            val sessionId = checkNotNull(workouts.startWorkout(1L))
            val session = checkNotNull(workouts.observeWorkout(sessionId).first())
            val exercise = session.exercises.first()
            assertTrue(workouts.logSet(sessionId, exercise, LoggedSet(1, SetResult.WeightAndReps(80.0, 5))))
            assertTrue(workouts.finishWorkout(sessionId))
        }

        val weekSelection = AnalyticsWeekSelection()
        val viewModel = AnalyticsViewModel(
            workouts = workouts,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            weekSelection = weekSelection,
            today = { epochWeekToday },
            zoneId = { utc },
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
        val weekBar = compose.onNodeWithTag("analytics-week-bar")
        val initialHeight = weekBar.getUnclippedBoundsInRoot().height
        compose.onNodeWithTag("analytics-week-next").assertIsNotEnabled()
        compose.onNodeWithTag("analytics-week-return-current").assertDoesNotExist()

        // Navigate to previous (empty) week
        compose.onNodeWithTag("analytics-week-prev").performClick()
        compose.waitForIdle()
        assertEquals(initialHeight, weekBar.getUnclippedBoundsInRoot().height)
        compose.onNodeWithTag("analytics-week-return-current").assertIsDisplayed()
        compose.onNodeWithTag("analytics-empty-week-state").assertIsDisplayed()
        compose.onNodeWithTag("analytics-week-kpi").assertDoesNotExist()

        // Return to current week via empty-week button
        compose.onNodeWithTag("analytics-empty-week-return").performClick()
        compose.waitForIdle()
        assertEquals(initialHeight, weekBar.getUnclippedBoundsInRoot().height)
        compose.onNodeWithTag("analytics-week-return-current").assertDoesNotExist()
        compose.onNodeWithTag("analytics-week-kpi").assertExists()

        // Navigate back to empty week and switch to Dynamics via empty-week button
        compose.onNodeWithTag("analytics-week-prev").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("analytics-empty-week-dynamics").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("analytics-dynamics-content").assertIsDisplayed()
        compose.onNodeWithTag("analytics-mode-dynamics").assertIsSelected()
    }

    @Test
    fun selectedWeekPersistsAcrossViewModelRecreationAndResetsOnNewWorkoutFinish() {
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(1L to sampleDay()),
        )
        runBlocking {
            val sessionId = checkNotNull(workouts.startWorkout(1L))
            val session = checkNotNull(workouts.observeWorkout(sessionId).first())
            val exercise = session.exercises.first()
            assertTrue(workouts.logSet(sessionId, exercise, LoggedSet(1, SetResult.WeightAndReps(50.0, 8))))
            assertTrue(workouts.finishWorkout(sessionId))
        }

        val weekSelection = AnalyticsWeekSelection()
        val firstVm = AnalyticsViewModel(
            workouts = workouts,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            weekSelection = weekSelection,
            today = { epochWeekToday },
            zoneId = { utc },
        )
        firstVm.selectPreviousWeek()
        val expectedPastWeek = LocalDate.of(1969, 12, 22)
        assertEquals(expectedPastWeek, weekSelection.selectedWeekStart.value)

        // Simulate switching tabs / opening child screen and recreating ViewModel
        val recreatedVm = AnalyticsViewModel(
            workouts = workouts,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            weekSelection = weekSelection,
            today = { epochWeekToday },
            zoneId = { utc },
        )
        compose.setContent {
            FittyTheme {
                AnalyticsScreen(
                    viewModel = recreatedVm,
                    muscleMapViewport = { _, _, modifier -> Box(modifier) },
                )
            }
        }
        compose.waitUntil(2_000) { !recreatedVm.uiState.value.isLoading }
        assertEquals(expectedPastWeek, recreatedVm.uiState.value.selectedWeekStart)
        compose.onNodeWithTag("analytics-empty-week-state").assertIsDisplayed()

        // Simulate finishing a new workout -> resetToCurrent()
        weekSelection.resetToCurrent()
        compose.waitUntil(2_000) { recreatedVm.uiState.value.selectedWeekStart == LocalDate.of(1969, 12, 29) }
        compose.onNodeWithTag("analytics-week-kpi").assertExists()
    }

    @Test
    fun inProgressWorkoutIsExcludedAndHistoryEditsAndDeletesRecalculateDynamically() {
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(1L to sampleDay()),
        )
        val firstSessionId = runBlocking {
            val sessionId = checkNotNull(workouts.startWorkout(1L))
            val session = checkNotNull(workouts.observeWorkout(sessionId).first())
            val exercise = session.exercises.first()
            assertTrue(workouts.logSet(sessionId, exercise, LoggedSet(1, SetResult.WeightAndReps(60.0, 10))))
            assertTrue(workouts.finishWorkout(sessionId))
            sessionId
        }

        val viewModel = AnalyticsViewModel(
            workouts = workouts,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { epochWeekToday },
            zoneId = { utc },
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
        assertEquals(600.0, checkNotNull(checkNotNull(viewModel.uiState.value.weeklySummary).externalTonnageKg), 1e-6)

        // Start in-progress workout and log a set -> KPIs must NOT change
        val setId = runBlocking {
            val completed = checkNotNull(workouts.observeWorkout(firstSessionId).first())
            val firstSetId = completed.exercises.first().sets.first().id
            val activeId = checkNotNull(workouts.startWorkout(1L))
            val active = checkNotNull(workouts.observeWorkout(activeId).first())
            assertTrue(workouts.logSet(activeId, active.exercises.first(), LoggedSet(1, SetResult.WeightAndReps(100.0, 10))))
            firstSetId
        }
        compose.waitForIdle()
        assertEquals(600.0, checkNotNull(checkNotNull(viewModel.uiState.value.weeklySummary).externalTonnageKg), 1e-6)

        // Edit completed set -> tonnage recalculates dynamically
        runBlocking {
            assertTrue(workouts.updateCompletedSet(firstSessionId, setId, SetResult.WeightAndReps(70.0, 10)))
        }
        compose.waitUntil(2_000) { viewModel.uiState.value.weeklySummary?.externalTonnageKg == 700.0 }

        // Delete completed workout -> entire history becomes empty -> calm empty state
        runBlocking {
            assertTrue(workouts.deleteCompletedWorkout(firstSessionId))
        }
        val remainingCompleted = runBlocking { workouts.completedWorkouts.first() }
        assertTrue("Expected no completed workouts, got: $remainingCompleted", remainingCompleted.isEmpty())
        compose.waitUntil(2_000) {
            compose.waitForIdle()
            !viewModel.uiState.value.hasCompletedWorkouts
        }
        assertFalse(viewModel.uiState.value.hasCompletedWorkouts)
        compose.onNodeWithTag("analytics-empty-state").assertIsDisplayed()
    }

    @Test
    fun deletingAllSetsFromWorkoutRemovesItFromWeeklySummaryDynamically() {
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(1L to sampleDay()),
        )
        val (sessionId, setIds) = runBlocking {
            val id = checkNotNull(workouts.startWorkout(1L))
            val session = checkNotNull(workouts.observeWorkout(id).first())
            val exercise = session.exercises.first()
            assertTrue(workouts.logSet(id, exercise, LoggedSet(1, SetResult.WeightAndReps(60.0, 10))))
            assertTrue(workouts.logSet(id, exercise, LoggedSet(2, SetResult.WeightAndReps(80.0, 5))))
            assertTrue(workouts.finishWorkout(id))
            val finished = checkNotNull(workouts.observeWorkout(id).first())
            id to finished.exercises.first().sets.map { it.id }
        }

        val viewModel = AnalyticsViewModel(
            workouts = workouts,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { epochWeekToday },
            zoneId = { utc },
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
        assertEquals(1000.0, checkNotNull(viewModel.uiState.value.weeklySummary?.externalTonnageKg), 1e-6)

        runBlocking {
            assertTrue(workouts.deleteCompletedSet(sessionId, setIds[0]))
        }
        compose.waitUntil(2_000) { viewModel.uiState.value.weeklySummary?.externalTonnageKg == 400.0 }
        assertEquals(1, viewModel.uiState.value.weeklySummary?.completedWorkoutsCount)

        // Repository invariant prevents deleting the sole remaining set of a completed workout
        runBlocking {
            assertFalse(workouts.deleteCompletedSet(sessionId, setIds[1]))
        }
        compose.waitForIdle()
        assertEquals(1, viewModel.uiState.value.weeklySummary?.completedWorkoutsCount)
        assertEquals(400.0, checkNotNull(viewModel.uiState.value.weeklySummary?.externalTonnageKg), 1e-6)

        // Deleting the workout removes it dynamically and returns to the calm empty state
        runBlocking {
            assertTrue(workouts.deleteCompletedWorkout(sessionId))
        }
        compose.waitUntil(2_000) {
            compose.waitForIdle()
            !viewModel.uiState.value.hasCompletedWorkouts
        }
        assertTrue(viewModel.uiState.value.weeklySummary?.isEmpty == true)
        compose.onNodeWithTag("analytics-empty-state").assertIsDisplayed()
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
            WorkoutExercise(
                id = 1L,
                name = "Жим лёжа",
                catalogExerciseId = "bench",
                type = ExerciseType.WEIGHT_AND_REPS,
                sets = emptyList(),
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = "Жим лёжа",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                ),
            ),
        ),
    )

    @Test
    fun muscleMapPreviewCardDisplaysAndSwitchesFacingAndHidesInEmptyWeek() {
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(1L to sampleDay()),
        )
        runBlocking {
            val sessionId = checkNotNull(workouts.startWorkout(1L))
            val session = checkNotNull(workouts.observeWorkout(sessionId).first())
            val exercise = session.exercises.first()
            assertTrue(workouts.logSet(sessionId, exercise, LoggedSet(1, SetResult.WeightAndReps(60.0, 10))))
            assertTrue(workouts.finishWorkout(sessionId))
        }

        val viewModel = AnalyticsViewModel(
            workouts = workouts,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { epochWeekToday },
            zoneId = { utc },
        )
        var capturedFacing: MuscleMapFacing? = null
        var capturedZones: Map<MuscleMapZone, MuscleLoadLevel>? = null

        compose.setContent {
            FittyTheme {
                AnalyticsScreen(
                    viewModel = viewModel,
                    muscleMapViewport = { zoneLoads, facing, modifier ->
                        capturedZones = zoneLoads
                        capturedFacing = facing
                        Box(modifier)
                    },
                )
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("analytics-muscle-map-card").assertIsDisplayed()
        compose.onNodeWithTag("muscle-map-facing-front").assertIsSelected()
        compose.onNodeWithTag("muscle-map-facing-back").assertIsNotSelected()
        assertEquals(MuscleMapFacing.FRONT, capturedFacing)
        assertEquals(14, capturedZones?.size)

        compose.onNodeWithTag("muscle-map-facing-back").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("muscle-map-facing-back").assertIsSelected()
        compose.onNodeWithTag("muscle-map-facing-front").assertIsNotSelected()
        assertEquals(MuscleMapFacing.BACK, capturedFacing)

        // Switching to an empty week hides the preview card
        compose.onNodeWithTag("analytics-week-prev").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("analytics-muscle-map-card").assertDoesNotExist()
        compose.onNodeWithTag("analytics-empty-week-state").assertIsDisplayed()
    }

    @Test
    fun achievementsBentoTileDisplaysStreakProgressAndInvokesOpenCallback() {
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(1L to sampleDay()),
        )
        runBlocking {
            val sessionId = checkNotNull(workouts.startWorkout(1L))
            val session = checkNotNull(workouts.observeWorkout(sessionId).first())
            val exercise = session.exercises.first()
            assertTrue(workouts.logSet(sessionId, exercise, LoggedSet(1, SetResult.WeightAndReps(80.0, 6))))
            assertTrue(workouts.finishWorkout(sessionId))
        }

        val viewModel = AnalyticsViewModel(
            workouts = workouts,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { epochWeekToday },
            zoneId = { utc },
        )
        var opened = false
        compose.setContent {
            FittyTheme {
                AnalyticsScreen(
                    viewModel = viewModel,
                    onOpenAchievements = { opened = true },
                    muscleMapViewport = { _, _, modifier -> Box(modifier) },
                )
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("analytics-achievements-card").assertIsDisplayed()
        compose.onNodeWithTag("analytics-achievements-streak", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("analytics-achievements-progress", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("analytics-achievements-card").performClick()
        assertTrue(opened)
    }
}
