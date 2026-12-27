package com.delaynore.fitty.ui.analytics

import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleMarkup
import com.delaynore.fitty.domain.TonnageDisplayMode
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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
            preferencesStore = InMemoryWorkoutPreferencesStore(
                WorkoutPreferences(tonnageDisplayMode = TonnageDisplayMode.ESTIMATED),
            ),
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
        compose.onNodeWithTag("dynamics-slice-workouts").performScrollTo()
        compose.onNodeWithTag("dynamics-period-52").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-period-52").assertIsSelected()
        compose.onNodeWithTag("dynamics-weeks-count").assertTextContains("52 нед")

        // Switch metric to External Tonnage, then Average Duration (line chart)
        compose.onNodeWithTag("dynamics-metric-external_tonnage").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-chart-type-label").assertTextContains("Линия")
        compose.onNodeWithTag("dynamics-tonnage-estimated").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("dynamics-tonnage-external").performScrollTo().performClick()
        compose.onNodeWithTag("dynamics-tonnage-external").assertIsSelected()
        compose.onNodeWithTag("dynamics-tonnage-estimated-series").assertDoesNotExist()
        compose.onNodeWithTag("dynamics-tonnage-both").performScrollTo().performClick()
        compose.onNodeWithTag("dynamics-tonnage-external-series").assertExists()
        compose.onNodeWithTag("dynamics-tonnage-estimated-series").assertExists()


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

    @Test
    fun dynamicsSupportsSwipeNavigationTodayButtonDatePickerComparisonAverageLineFilterAndContext() {
        val today = LocalDate.of(2026, 4, 19) // Sunday (completed current week 2026-04-13..2026-04-19)
        val sessions = listOf(
            // Incomplete first week (starts Wednesday 2026-03-18) -> excluded from 4-week average
            completedSessionOn(
                id = 1L,
                date = LocalDate.of(2026, 3, 18),
                programName = "Upper / Lower",
                weekVariant = WeekVariant.REGULAR,
                setsCount = 12,
            ),
            // Week 2026-03-23: 6 sets
            completedSessionOn(
                id = 2L,
                date = LocalDate.of(2026, 3, 23),
                programName = "Upper / Lower",
                weekVariant = WeekVariant.HEAVY,
                setsCount = 6,
            ),
            // Week 2026-03-30: empty (0 sets)
            // Week 2026-04-06: 9 sets
            completedSessionOn(
                id = 3L,
                date = LocalDate.of(2026, 4, 6),
                programName = "Upper / Lower",
                weekVariant = WeekVariant.HEAVY,
                setsCount = 9,
            ),
            // Current week 2026-04-13: program switch to "Full Body", mixed HEAVY (6 sets) + LIGHT lightened (4 sets) = 10 sets
            completedSessionOn(
                id = 4L,
                date = LocalDate.of(2026, 4, 14),
                programName = "Full Body",
                weekVariant = WeekVariant.HEAVY,
                isLightened = false,
                setsCount = 6,
            ),
            completedSessionOn(
                id = 5L,
                date = LocalDate.of(2026, 4, 17),
                programName = "Full Body",
                weekVariant = WeekVariant.LIGHT,
                isLightened = true,
                setsCount = 4,
            ),
        )
        val workouts = StaticCompletedWorkoutsRepository(sessions)
        val viewModel = AnalyticsViewModel(
            workouts = workouts,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { today },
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
        compose.onNodeWithTag("analytics-mode-dynamics").performClick()
        compose.waitForIdle()

        // Context markers visible on chart and detail card
        compose.onNodeWithTag("dynamics-chart-context-legend").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("dynamics-badge-program-switch").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("dynamics-badge-mixed-variants").performScrollTo().assertIsDisplayed()

        // Average line is OFF by default
        compose.onNodeWithTag("dynamics-slice-workouts").performScrollTo()
        compose.onNodeWithTag("dynamics-average-line-toggle").performScrollTo().assertIsNotSelected()
        compose.onNodeWithTag("dynamics-average-line-value").assertDoesNotExist()

        // Toggle average line ON -> value badge appears
        compose.onNodeWithTag("dynamics-average-line-toggle").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-average-line-toggle").assertIsSelected()
        compose.onNodeWithTag("dynamics-average-line-value").assertIsDisplayed()

        // Switch comparison baseline to 4-week average -> "Среднее за 3 недели" (incomplete first week excluded)
        compose.onNodeWithTag("dynamics-week-detail").performScrollTo()
        compose.onNodeWithTag("dynamics-baseline-four-week").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-baseline-label").performScrollTo().assertTextContains("Среднее за 3 недели")
        compose.onNodeWithTag("dynamics-selected-delta").assertTextContains("+5 (+100%)")

        // Switch comparison baseline to Manual week (2026-03-23: 6 sets vs 10 sets -> +4)
        compose.onNodeWithTag("dynamics-week-detail").performScrollTo()
        compose.onNodeWithTag("dynamics-baseline-manual").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-manual-week-sheet").assertIsDisplayed()
        compose.onNodeWithTag("dynamics-manual-week-2026-03-23").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-selected-delta").performScrollTo().assertTextContains("+4 (+66,7%)")

        // Training week variant filter: HEAVY -> 6 sets, then reset to ALL -> 10 sets (includes lightened)
        compose.onNodeWithTag("dynamics-slice-workouts").performScrollTo()
        compose.onNodeWithTag("dynamics-filter-heavy").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-selected-value").performScrollTo().assertTextContains("6")

        compose.onNodeWithTag("dynamics-slice-workouts").performScrollTo()
        compose.onNodeWithTag("dynamics-filter-all").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-selected-value").performScrollTo().assertTextContains("10")

        // Horizontal swipe right on chart shifts window backward -> "Сегодня" appears; clicking returns to current
        compose.onNodeWithTag("dynamics-today-button").assertDoesNotExist()
        compose.onNodeWithTag("dynamics-chart-canvas").performScrollTo().performTouchInput {
            swipeRight()
        }
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-today-button").performScrollTo().assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-today-button").assertDoesNotExist()

        // Date picker opens and jumping to a past date shifts window & selected week
        compose.onNodeWithTag("dynamics-date-picker-button").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-date-picker-dialog").assertIsDisplayed()
        compose.onNodeWithTag("dynamics-date-picker-confirm").performClick()
        compose.waitForIdle()

        viewModel.jumpDynamicsToDate(LocalDate.of(2026, 3, 25))
        compose.waitForIdle()
        assertEquals(LocalDate.of(2026, 3, 23), viewModel.uiState.value.dynamicsSelectedWeekStart)
        compose.onNodeWithTag("dynamics-today-button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun muscleSliceSupportsPickerPairedBarsShareLineOtherMetricsAndWeekWorkoutsNavigation() {
        val sunday = LocalDate.of(2026, 4, 19) // full week 2026-04-13..2026-04-19
        val prevWeekSession = muscleSessionOn(
            id = 1L,
            date = LocalDate.of(2026, 4, 6),
            exercises = listOf(
                muscleExercise(id = 10L, name = "Жим лёжа", primary = setOf(MuscleId.CHEST), setCount = 5),
                muscleExercise(id = 11L, name = "Приседания", primary = setOf(MuscleId.QUADRICEPS), setCount = 5),
            ),
        ) // Chest share = 50%
        val currWeekSession = muscleSessionOn(
            id = 2L,
            date = LocalDate.of(2026, 4, 13),
            exercises = listOf(
                muscleExercise(id = 12L, name = "Жим лёжа", primary = setOf(MuscleId.CHEST), setCount = 11),
                muscleExercise(id = 13L, name = "Брусья", primary = setOf(MuscleId.TRICEPS), assisting = setOf(MuscleId.CHEST), setCount = 3),
                muscleExercise(id = 14L, name = "Приседания", primary = setOf(MuscleId.QUADRICEPS), setCount = 6),
            ),
        ) // Chest primary = 11, assisting = 3, total direct = 20 -> share = 55% (+5 п. п.)

        val viewModel = AnalyticsViewModel(
            workouts = StaticCompletedWorkoutsRepository(listOf(prevWeekSession, currWeekSession)),
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { sunday },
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

        // Switch to Muscles slice
        compose.onNodeWithTag("dynamics-slice-muscles").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-slice-muscles").assertIsSelected()

        // Open muscle picker and pick Chest
        compose.onNodeWithTag("dynamics-muscle-picker-button").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-muscle-picker-sheet").assertIsDisplayed()
        compose.onNodeWithTag("dynamics-muscle-option-chest").performScrollTo().performClick()
        compose.waitForIdle()

        // Default metric is Primary sets (11), no tonnage metric in list
        compose.onNodeWithTag("dynamics-chart-type-label").assertTextContains("Столбцы")
        compose.onNodeWithTag("dynamics-selected-value").performScrollTo().assertTextContains("11")
        compose.onNodeWithTag("dynamics-metric-external_tonnage").assertDoesNotExist()

        // Toggle paired bars mode -> shows primary (11) and assisting (3) without summing
        compose.onNodeWithTag("dynamics-paired-bars-toggle").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-chart-type-label").assertTextContains("Парные столбцы")
        compose.onNodeWithTag("dynamics-paired-bars-legend").assertIsDisplayed()
        compose.onNodeWithTag("dynamics-selected-value").performScrollTo().assertTextContains("11")
        compose.onNodeWithTag("dynamics-selected-paired-assisting").performScrollTo().assertTextContains("3")

        // Switch to Share metric -> line chart + percentage points delta (+5 п. п.)
        compose.onNodeWithTag("dynamics-muscle-metric-primary_share").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-chart-type-label").assertTextContains("Линия")
        compose.onNodeWithTag("dynamics-selected-value").performScrollTo().assertTextContains("55%")
        compose.onNodeWithTag("dynamics-selected-delta").performScrollTo().assertTextContains("+5 п. п.")

        // Switch through Primary days, Primary exercises, Assisting sets
        compose.onNodeWithTag("dynamics-muscle-metric-primary_days").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-selected-value").performScrollTo().assertTextContains("1")

        compose.onNodeWithTag("dynamics-muscle-metric-primary_exercises").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-selected-value").performScrollTo().assertTextContains("1")

        compose.onNodeWithTag("dynamics-muscle-metric-assisting_sets").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-selected-value").performScrollTo().assertTextContains("3")

        // Open week workouts sheet and navigate to workout details
        compose.onNodeWithTag("dynamics-open-week-workouts").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-week-workouts-sheet").assertIsDisplayed()
        compose.onNodeWithTag("dynamics-week-workout-2").performClick()
        compose.waitForIdle()
        assertEquals(2L, openedWorkoutId)
    }

    @Test
    fun muscleSliceRecomputesDynamicallyWhenWorkoutIsEditedOrDeleted() {
        val trainingDay = WorkoutSession(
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
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Жим лёжа",
                        variantName = "Базовый",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
                    ),
                ),
            ),
        )
        val workouts = FakeWorkoutsRepository(trainingDays = mapOf(1L to trainingDay))
        val sessionId = runBlocking {
            val id = checkNotNull(workouts.startWorkout(1L))
            val session = checkNotNull(workouts.observeWorkout(id).first())
            val exercise = session.exercises.first()
            assertTrue(workouts.logSet(id, exercise, LoggedSet(1, SetResult.WeightAndReps(80.0, 10))))
            assertTrue(workouts.logSet(id, exercise, LoggedSet(2, SetResult.WeightAndReps(80.0, 8))))
            assertTrue(workouts.finishWorkout(id))
            id
        }

        val epochThursday = LocalDate.of(1970, 1, 1)
        val viewModel = AnalyticsViewModel(
            workouts = workouts,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { epochThursday },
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
        compose.onNodeWithTag("analytics-mode-dynamics").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-slice-muscles").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-selected-value").performScrollTo().assertTextContains("2")

        // Delete workout -> empty state updates immediately
        runBlocking {
            assertTrue(workouts.deleteCompletedWorkout(sessionId))
        }
        compose.waitForIdle()
        compose.onNodeWithTag("analytics-dynamics-empty-state").assertIsDisplayed()
    }

    private fun muscleSessionOn(
        id: Long,
        date: LocalDate,
        exercises: List<WorkoutExercise>,
    ): WorkoutSession {
        val finishedAtMillis = date.atTime(18, 0).atZone(utc).toInstant().toEpochMilli()
        return WorkoutSession(
            summary = WorkoutSummary(
                id = id,
                programName = "Upper / Lower",
                dayName = "Day $id",
                startedAtMillis = finishedAtMillis - 45 * 60_000L,
                finishedAtMillis = finishedAtMillis,
            ),
            exercises = exercises,
        )
    }

    private fun muscleExercise(
        id: Long,
        name: String,
        primary: Set<MuscleId> = emptySet(),
        assisting: Set<MuscleId> = emptySet(),
        setCount: Int = 1,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = name,
        catalogExerciseId = name.lowercase(),
        type = ExerciseType.WEIGHT_AND_REPS,
        sets = List(setCount) { LoggedSet(it + 1, SetResult.WeightAndReps(60.0, 10)) },
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = name,
            variantName = "Базовый",
            type = ExerciseType.WEIGHT_AND_REPS,
            muscles = MuscleMarkup(primary = primary, assisting = assisting),
        ),
    )

    private fun completedSessionOn(
        id: Long,
        date: LocalDate,
        programName: String,
        weekVariant: WeekVariant,
        isLightened: Boolean = false,
        setsCount: Int,
    ): WorkoutSession {
        val finishedAtMillis = date.atTime(18, 0).atZone(utc).toInstant().toEpochMilli()
        return WorkoutSession(
            summary = WorkoutSummary(
                id = id,
                programName = programName,
                dayName = "Day $id",
                startedAtMillis = finishedAtMillis - 45 * 60_000L,
                finishedAtMillis = finishedAtMillis,
                weekVariant = weekVariant,
                isLightened = isLightened,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = id * 100,
                    name = "Жим лёжа",
                    type = ExerciseType.REPS,
                    sets = List(setsCount) { LoggedSet(it + 1, SetResult.Reps(10)) },
                ),
            ),
        )
    }

    private class StaticCompletedWorkoutsRepository(
        sessions: List<WorkoutSession>,
        private val delegate: FakeWorkoutsRepository = FakeWorkoutsRepository(),
    ) : WorkoutsRepository by delegate {
        override val completedWorkouts: Flow<List<WorkoutSession>> = flowOf(sessions)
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
