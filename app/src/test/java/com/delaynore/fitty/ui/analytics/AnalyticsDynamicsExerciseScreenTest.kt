package com.delaynore.fitty.ui.analytics

import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnalyticsDynamicsExerciseScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val utc: ZoneId = ZoneOffset.UTC
    private val wednesday: LocalDate = LocalDate.of(2026, 4, 15)

    private fun epochAt(date: LocalDate, hour: Int = 10): Long =
        date.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun staticWorkoutsRepo(sessions: List<WorkoutSession>): WorkoutsRepository {
        val state = MutableStateFlow(sessions)
        val delegate = FakeWorkoutsRepository()
        return object : WorkoutsRepository by delegate {
            override val completedWorkouts: Flow<List<WorkoutSession>> = state
        }
    }

    @Test
    fun exercisesSliceDefaultsToByWorkoutAndE1rmAndPreservesPeriodOnByWeekToggle() {
        val sessions = listOf(
            WorkoutSession(
                summary = WorkoutSummary(
                    id = 10L,
                    programName = "Сила",
                    dayName = "Верх А",
                    finishedAtMillis = epochAt(LocalDate.of(2026, 4, 6)),
                ),
                exercises = listOf(
                    WorkoutExercise(
                        id = 1L,
                        name = "Жим лёжа",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        catalogVariantId = "bench_barbell",
                        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(100.0, 5))),
                    ),
                ),
            ),
            WorkoutSession(
                summary = WorkoutSummary(
                    id = 11L,
                    programName = "Сила",
                    dayName = "Верх Б",
                    finishedAtMillis = epochAt(LocalDate.of(2026, 4, 15)),
                ),
                exercises = listOf(
                    WorkoutExercise(
                        id = 2L,
                        name = "Жим лёжа",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        catalogVariantId = "bench_barbell",
                        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(105.0, 5))),
                    ),
                ),
            ),
        )
        val viewModel = AnalyticsViewModel(
            workouts = staticWorkoutsRepo(sessions),
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { wednesday },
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
        compose.onNodeWithTag("dynamics-slice-exercises").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("dynamics-exercise-mode-by-workout").assertIsSelected()
        compose.onNodeWithTag("dynamics-exercise-chart-metric-label")
            .assertTextContains("e1RM", substring = true)

        // Select 12 weeks period, switch to ByWeek, verify period preserved and 4-week average visible
        compose.onNodeWithTag("dynamics-period-12").performClick()
        compose.onNodeWithTag("dynamics-exercise-mode-by-week").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("dynamics-exercise-mode-by-week").assertIsSelected()
        compose.onNodeWithTag("dynamics-period-12").assertIsSelected()
        compose.onNodeWithTag("dynamics-exercise-detail-card").performScrollTo()
        compose.onNodeWithTag("dynamics-baseline-four-week").assertIsDisplayed()
    }

    @Test
    fun addedWeightAssistanceAndTypedExercisesExposeCorrectMetricsAndPeakClickOpensWorkout() {
        val sessions = listOf(
            WorkoutSession(
                summary = WorkoutSummary(
                    id = 21L,
                    programName = "Общая",
                    dayName = "День А",
                    finishedAtMillis = epochAt(LocalDate.of(2026, 4, 13), hour = 9),
                ),
                exercises = listOf(
                    WorkoutExercise(
                        id = 101L,
                        name = "Подтягивания с весом",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        catalogVariantId = "weighted_pullup",
                        snapshot = WorkoutExerciseSnapshot(
                            exerciseName = "Подтягивания с весом",
                            variantName = "Пояс",
                            type = ExerciseType.WEIGHT_AND_REPS,
                            weightRecordingMethod = WeightRecordingMethod.ADDED_WEIGHT,
                        ),
                        sets = listOf(
                            LoggedSet(1, SetResult.WeightAndReps(15.0, 5)),
                            LoggedSet(2, SetResult.WeightAndReps(15.0, 8)),
                        ),
                    ),
                    WorkoutExercise(
                        id = 102L,
                        name = "Гравитрон",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        catalogVariantId = "gravitron",
                        snapshot = WorkoutExerciseSnapshot(
                            exerciseName = "Гравитрон",
                            variantName = "Тренажёр",
                            type = ExerciseType.WEIGHT_AND_REPS,
                            weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
                        ),
                        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(25.0, 8))),
                    ),
                    WorkoutExercise(
                        id = 103L,
                        name = "Отжимания",
                        type = ExerciseType.REPS,
                        catalogVariantId = "pushups",
                        sets = listOf(LoggedSet(1, SetResult.Reps(30))),
                    ),
                ),
            ),
        )
        val viewModel = AnalyticsViewModel(
            workouts = staticWorkoutsRepo(sessions),
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { wednesday },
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
        compose.onNodeWithTag("dynamics-slice-exercises").performClick()
        compose.waitForIdle()

        // Pick Added weight exercise
        compose.onNodeWithTag("dynamics-exercise-picker-button").performClick()
        compose.onNodeWithTag("dynamics-exercise-option-variant:weighted_pullup").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("dynamics-exercise-chart-metric-label")
            .assertTextContains("Макс. доп. вес", substring = true)
        compose.onNodeWithTag("dynamics-exercise-peak-open-workout")
            .performScrollTo()
            .assertTextContains("Достижений пика: 2", substring = true)

        // Click peak to open workout details
        compose.onNodeWithTag("dynamics-exercise-peak-open-workout").performClick()
        assertEquals(21L, openedWorkoutId)

        // Pick Assistance exercise and verify tonnage in both chart modes
        compose.onNodeWithTag("dynamics-exercise-picker-button").performScrollTo().performClick()
        compose.onNodeWithTag("dynamics-exercise-option-variant:gravitron").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("dynamics-exercise-chart-metric-label")
            .assertTextContains("Мин. помощь", substring = true)
        compose.onNodeWithTag("dynamics-exercise-metric-e1rm").assertDoesNotExist()
        compose.onNodeWithTag("dynamics-exercise-metric-external_tonnage").performScrollTo().performClick()
        compose.onNodeWithTag("dynamics-tonnage-both").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("dynamics-tonnage-estimated").performScrollTo().performClick()
        compose.onNodeWithTag("dynamics-tonnage-external-series").assertDoesNotExist()
        compose.onNodeWithTag("dynamics-exercise-mode-by-week").performScrollTo().performClick()
        compose.onNodeWithTag("dynamics-tonnage-estimated").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("dynamics-exercise-mode-by-workout").performScrollTo().performClick()

        // Pick Reps exercise -> switch metric under chart
        compose.onNodeWithTag("dynamics-exercise-picker-button").performScrollTo().performClick()
        compose.onNodeWithTag("dynamics-exercise-option-variant:pushups").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("dynamics-exercise-chart-metric-label")
            .assertTextContains("Макс. повторений", substring = true)
        compose.onNodeWithTag("dynamics-exercise-metric-total_reps").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dynamics-exercise-chart-metric-label")
            .assertTextContains("Суммарные повторения", substring = true)
    }

    @Test
    fun editingSetInHistoryDynamicallyRecomputesExerciseDynamics() {
        val sampleDay = WorkoutSession(
            summary = WorkoutSummary(
                id = 1L,
                programName = "Сила",
                dayName = "Верх",
                finishedAtMillis = null,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 10L,
                    name = "Жим лёжа",
                    sets = emptyList(),
                    type = ExerciseType.WEIGHT_AND_REPS,
                    catalogVariantId = "bench_barbell",
                ),
            ),
        )
        val workouts = FakeWorkoutsRepository(trainingDays = mapOf(1L to sampleDay))
        val (sessionId, loggedExercise) = runBlocking {
            val id = checkNotNull(workouts.startWorkout(1L))
            val session = checkNotNull(workouts.observeWorkout(id).first())
            val ex = session.exercises.first()
            assertTrue(workouts.logSet(id, ex, LoggedSet(1, SetResult.WeightAndReps(80.0, 10))))
            assertTrue(workouts.finishWorkout(id))
            id to ex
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
        compose.onNodeWithTag("dynamics-slice-exercises").performClick()
        compose.onNodeWithTag("dynamics-exercise-metric-max_weight").performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("dynamics-exercise-selected-value")
            .performScrollTo()
            .assertTextContains("80 кг", substring = true)

        // Update set in history repository -> chart & peak recompute dynamically
        runBlocking {
            val completed = workouts.completedWorkouts.first().first { it.summary.id == sessionId }
            val setId = completed.exercises.first().sets.first().id
            assertTrue(
                workouts.updateCompletedSet(
                    sessionId = sessionId,
                    setId = setId,
                    result = SetResult.WeightAndReps(95.0, 10),
                ),
            )
        }
        compose.waitUntil(2_000) {
            viewModel.uiState.value.dynamicsExerciseSeries?.workoutPoints?.singleOrNull()?.value == 95.0
        }
        compose.onNodeWithTag("dynamics-exercise-selected-value")
            .performScrollTo()
            .assertTextContains("95 кг", substring = true)
    }

    @Test
    fun incompatibleSnapshotsShowSeriesSwitcherAndSwitchingUpdatesChartAndMetrics() {
        val sessions = listOf(
            WorkoutSession(
                summary = WorkoutSummary(
                    id = 1L,
                    programName = "Сила",
                    dayName = "Верх А",
                    finishedAtMillis = epochAt(LocalDate.of(2026, 4, 6)),
                ),
                exercises = listOf(
                    WorkoutExercise(
                        id = 10L,
                        name = "Жим гантелей",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        catalogVariantId = "db_press",
                        snapshot = WorkoutExerciseSnapshot(
                            exerciseName = "Жим гантелей",
                            variantName = "Гантели",
                            type = ExerciseType.WEIGHT_AND_REPS,
                            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                            isPerSideSet = false,
                        ),
                        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(60.0, 8))),
                    ),
                ),
            ),
            WorkoutSession(
                summary = WorkoutSummary(
                    id = 2L,
                    programName = "Сила",
                    dayName = "Верх А",
                    finishedAtMillis = epochAt(LocalDate.of(2026, 4, 15)),
                ),
                exercises = listOf(
                    WorkoutExercise(
                        id = 20L,
                        name = "Жим гантелей",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        catalogVariantId = "db_press",
                        snapshot = WorkoutExerciseSnapshot(
                            exerciseName = "Жим гантелей",
                            variantName = "Гантели",
                            type = ExerciseType.WEIGHT_AND_REPS,
                            weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                            isPerSideSet = true,
                        ),
                        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(24.0, 10))),
                    ),
                ),
            ),
        )
        val viewModel = AnalyticsViewModel(
            workouts = staticWorkoutsRepo(sessions),
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { wednesday },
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
        compose.onNodeWithTag("dynamics-slice-exercises").performClick()
        compose.onNodeWithTag("dynamics-exercise-metric-max_weight").performScrollTo().performClick()
        compose.waitForIdle()

        // Series switcher is displayed and defaults to most recent series (WEIGHT_PER_IMPLEMENT, per-side -> 24 kg)
        compose.onNodeWithTag("dynamics-exercise-series-switcher").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("dynamics-exercise-selected-value")
            .performScrollTo()
            .assertTextContains("24 кг", substring = true)

        // Switch to TOTAL_WEIGHT series -> updates chart & value to 60 kg without mixing
        val totalWeightKey = "WEIGHT_AND_REPS|TOTAL_WEIGHT|false|FULL_WEIGHT"
        compose.onNodeWithTag("dynamics-exercise-series-switcher").performScrollTo()
        compose.onNodeWithTag("dynamics-exercise-series-$totalWeightKey").performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("dynamics-exercise-selected-value")
            .performScrollTo()
            .assertTextContains("60 кг", substring = true)
    }

    @Test
    fun byWorkoutDisplaysNeutralDeltaSeparatelyFrom249ProgressEvaluationWithSameDayPriorityAndLightenedHandling() {
        val sessions = listOf(
            WorkoutSession(
                summary = WorkoutSummary(
                    id = 1L,
                    programName = "Сила",
                    dayName = "Верх А",
                    trainingDayId = 100L,
                    weekVariant = WeekVariant.HEAVY,
                    finishedAtMillis = epochAt(LocalDate.of(2026, 4, 1)),
                ),
                exercises = listOf(
                    WorkoutExercise(
                        id = 10L,
                        name = "Жим лёжа",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        catalogVariantId = "bench_barbell",
                        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(100.0, 5))),
                    ),
                ),
            ),
            WorkoutSession(
                summary = WorkoutSummary(
                    id = 2L,
                    programName = "Сила",
                    dayName = "Верх А",
                    trainingDayId = 100L,
                    weekVariant = WeekVariant.HEAVY,
                    isLightened = true,
                    finishedAtMillis = epochAt(LocalDate.of(2026, 4, 8)),
                ),
                exercises = listOf(
                    WorkoutExercise(
                        id = 20L,
                        name = "Жим лёжа",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        catalogVariantId = "bench_barbell",
                        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(70.0, 5))),
                    ),
                ),
            ),
            WorkoutSession(
                summary = WorkoutSummary(
                    id = 3L,
                    programName = "Сила",
                    dayName = "Верх А",
                    trainingDayId = 100L,
                    weekVariant = WeekVariant.HEAVY,
                    finishedAtMillis = epochAt(LocalDate.of(2026, 4, 15)),
                ),
                exercises = listOf(
                    WorkoutExercise(
                        id = 30L,
                        name = "Жим лёжа",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        catalogVariantId = "bench_barbell",
                        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(105.0, 5))),
                    ),
                ),
            ),
        )
        val viewModel = AnalyticsViewModel(
            workouts = staticWorkoutsRepo(sessions),
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { wednesday },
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
        compose.onNodeWithTag("dynamics-slice-exercises").performClick()
        compose.onNodeWithTag("dynamics-exercise-metric-max_weight").performScrollTo().performClick()
        compose.waitForIdle()

        // Selected session 3 (HEAVY, 105 kg):
        // Neutral delta compares with previous workout (session 2 = 70 kg) -> +35 кг (+50%)
        compose.onNodeWithTag("dynamics-exercise-detail-delta")
            .performScrollTo()
            .assertTextContains("+35 кг (+50%)", substring = true)

        // Separate #249 progress evaluation skips lightened session 2 and compares with session 1 (same day Верх А) -> Прогресс
        compose.onNodeWithTag("dynamics-exercise-progress-card").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("dynamics-exercise-progress-label")
            .assertTextContains("Прогресс", substring = true)
        compose.onNodeWithTag("dynamics-exercise-progress-baseline")
            .assertTextContains("Верх А", substring = true)

        // Select lightened session 2 -> neutral delta shown, progress evaluation does NOT conclude better/worse
        viewModel.selectDynamicsExerciseWorkout(2L)
        compose.waitForIdle()

        compose.onNodeWithTag("dynamics-exercise-detail-delta")
            .performScrollTo()
            .assertTextContains("−30 кг (−30%)", substring = true)
        compose.onNodeWithTag("dynamics-exercise-progress-label")
            .performScrollTo()
            .assertTextContains("Облегчённая тренировка", substring = true)
    }
}
