package com.delaynore.fitty.ui.analytics

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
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
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.DynamicsPeriod
import com.delaynore.fitty.domain.DynamicsSlice
import com.delaynore.fitty.domain.DynamicsWorkoutMetric
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleMapZone
import com.delaynore.fitty.domain.MuscleMarkup
import com.delaynore.fitty.domain.WeeklyFactAction
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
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
class WeeklyFactsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val utc: ZoneId = ZoneId.of("UTC")
    private val weekStart: LocalDate = LocalDate.of(2026, 3, 2)
    private val today: LocalDate = LocalDate.of(2026, 3, 8)

    @Test
    fun hidesFactsSectionWhenNoFactsQualify() {
        // Single reps-only workout with 1 exercise on 1 muscle and no duration -> no facts qualify
        val workouts = CompletedWorkoutsRepository(
            listOf(
                workout(
                    id = 1L,
                    dayName = "A",
                    date = weekStart,
                    durationMinutes = null,
                    exercises = listOf(
                        WorkoutExercise(
                            id = 1,
                            name = "Отжимания",
                            catalogExerciseId = "pushups",
                            type = ExerciseType.REPS,
                            sets = (1..3).map { LoggedSet(it, SetResult.Reps(15)) },
                            snapshot = WorkoutExerciseSnapshot(
                                exerciseName = "Отжимания",
                                type = ExerciseType.REPS,
                                muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
                            ),
                        ),
                    ),
                ),
            ),
        )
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
        compose.onNodeWithTag("analytics-facts-section").assertDoesNotExist()
        compose.onNodeWithText("Интересные факты").assertDoesNotExist()
    }

    @Test
    fun weekSectionShowsUpToThreeFactsExpandsDetailsAndOpensAllFacts() {
        val workouts = CompletedWorkoutsRepository(fourFactsWorkouts())
        val viewModel = AnalyticsViewModel(
            workouts = workouts,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { today },
            zoneId = { utc },
        )
        var openedAllFacts = false

        compose.setContent {
            FittyTheme {
                AnalyticsScreen(
                    viewModel = viewModel,
                    onOpenWeeklyFacts = { openedAllFacts = true },
                    muscleMapViewport = { _, _, modifier -> Box(modifier) },
                )
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }

        compose.onNodeWithTag("analytics-facts-section").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("analytics-fact-card-MOST_FREQUENT_EXERCISE").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("analytics-fact-card-PRIMARY_MUSCLES_DISTRIBUTION").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("analytics-fact-card-LONGEST_WORKOUT").performScrollTo().assertIsDisplayed()
        // 4th fact is not shown in the 3-card summary
        compose.onNodeWithTag("analytics-fact-card-EXERCISE_VARIETY").assertDoesNotExist()

        // Expand inline calculation details
        compose.onNodeWithTag("analytics-fact-details-toggle-MOST_FREQUENT_EXERCISE")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("analytics-fact-details-MOST_FREQUENT_EXERCISE")
            .performScrollTo()
            .assertIsDisplayed()

        // Open "Все факты"
        compose.onNodeWithTag("analytics-facts-all-button")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertTrue(openedAllFacts)
    }

    @Test
    fun allFactsScreenShowsAllFourFactsAndExpandsDetailsAndNavigatesBack() {
        val workouts = CompletedWorkoutsRepository(fourFactsWorkouts())
        val viewModel = AnalyticsViewModel(
            workouts = workouts,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { today },
            zoneId = { utc },
        )
        var wentBack = false

        compose.setContent {
            FittyTheme {
                WeeklyFactsScreen(
                    viewModel = viewModel,
                    onBack = { wentBack = true },
                )
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }

        compose.onNodeWithTag("weekly-facts-screen").assertIsDisplayed()
        compose.onNodeWithTag("weekly-facts-item-MOST_FREQUENT_EXERCISE").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("weekly-facts-item-PRIMARY_MUSCLES_DISTRIBUTION").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("weekly-facts-item-LONGEST_WORKOUT").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("weekly-facts-item-EXERCISE_VARIETY").performScrollTo().assertIsDisplayed()

        compose.onNodeWithTag("weekly-facts-details-toggle-EXERCISE_VARIETY")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("weekly-facts-details-EXERCISE_VARIETY")
            .performScrollTo()
            .assertIsDisplayed()

        compose.onNodeWithTag("weekly-facts-back").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(wentBack)
    }

    @Test
    fun unusualEventCardRendersOnWeekAndAllFactsWithInlineCalculationDetails() {
        val workouts = CompletedWorkoutsRepository(
            listOf(
                workout(
                    id = 1L,
                    dayName = "Старая",
                    date = weekStart.minusWeeks(5),
                    durationMinutes = 45,
                    exercises = listOf(
                        weightedExercise(1, "Жим лёжа", "bench", MuscleId.CHEST, sets = 4),
                    ),
                ),
                workout(
                    id = 2L,
                    dayName = "Недавняя",
                    date = weekStart.minusWeeks(1),
                    durationMinutes = 45,
                    exercises = listOf(
                        weightedExercise(2, "Разводка", "fly", MuscleId.CHEST, sets = 3),
                    ),
                ),
                workout(
                    id = 3L,
                    dayName = "Возвращение",
                    date = weekStart,
                    durationMinutes = 50,
                    exercises = listOf(
                        weightedExercise(3, "Жим лёжа", "bench", MuscleId.CHEST, sets = 4),
                    ),
                ),
            ),
        )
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

        compose.onNodeWithTag("analytics-fact-card-EXERCISE_RETURN").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Необычное событие").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("analytics-fact-details-toggle-EXERCISE_RETURN")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("analytics-fact-details-EXERCISE_RETURN")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("Перерыв: 5 недель (35 дн.)").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun funComparisonCardRendersOnWeekAndExpandsCalculationDetails() {
        // 15 240 kg -> ~3 elephants
        val workouts = CompletedWorkoutsRepository(
            listOf(
                workout(
                    id = 1L,
                    dayName = "Ноги",
                    date = weekStart,
                    durationMinutes = null,
                    exercises = listOf(
                        WorkoutExercise(
                            id = 1,
                            name = "Приседания",
                            catalogExerciseId = "squat",
                            type = ExerciseType.WEIGHT_AND_REPS,
                            sets = (1..12).map { LoggedSet(it, SetResult.WeightAndReps(127.0, 10)) },
                            snapshot = WorkoutExerciseSnapshot(
                                exerciseName = "Приседания",
                                muscles = MuscleMarkup(primary = setOf(MuscleId.QUADRICEPS)),
                            ),
                        ),
                    ),
                ),
            ),
        )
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

        compose.onNodeWithTag("analytics-fact-card-FUN_COMPARISON").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Сравнение").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("analytics-fact-details-toggle-FUN_COMPARISON")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("analytics-fact-details-FUN_COMPARISON")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText(
            "Тоннаж за неделю — 15 240 кг. Для сравнения используем условную массу слона 5 000 кг.",
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun clickingMuscleWorkoutAndExerciseFactsOnWeekTriggersDeepLinks() {
        val workouts = CompletedWorkoutsRepository(fourFactsWorkouts())
        val viewModel = AnalyticsViewModel(
            workouts = workouts,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { today },
            zoneId = { utc },
        )
        var openedMuscleZone: MuscleMapZone? = null
        var openedWorkoutId: Long? = null

        compose.setContent {
            FittyTheme {
                AnalyticsScreen(
                    viewModel = viewModel,
                    onOpenMuscleMap = { openedMuscleZone = it },
                    onOpenWorkoutDetails = { openedWorkoutId = it },
                    muscleMapViewport = { _, _, modifier -> Box(modifier) },
                )
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }

        compose.onNodeWithTag("analytics-fact-card-PRIMARY_MUSCLES_DISTRIBUTION")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertEquals(MuscleMapZone.CHEST, openedMuscleZone)

        compose.onNodeWithTag("analytics-fact-card-LONGEST_WORKOUT")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertEquals(2L, openedWorkoutId)

        compose.onNodeWithTag("analytics-fact-card-MOST_FREQUENT_EXERCISE")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertEquals(AnalyticsMode.DYNAMICS, viewModel.uiState.value.mode)
        assertEquals(DynamicsSlice.EXERCISES, viewModel.uiState.value.dynamicsSlice)
        assertEquals("exercise:bench", viewModel.uiState.value.dynamicsExerciseSeries?.exercise?.key)
    }

    @Test
    fun clickingFunComparisonFactOnWeekOpensDynamicsWithMatchingMetricAndPeriod() {
        val workouts = CompletedWorkoutsRepository(
            listOf(
                workout(
                    id = 1L,
                    dayName = "Ноги",
                    date = weekStart,
                    durationMinutes = null,
                    exercises = listOf(
                        WorkoutExercise(
                            id = 1,
                            name = "Приседания",
                            catalogExerciseId = "squat",
                            type = ExerciseType.WEIGHT_AND_REPS,
                            sets = (1..12).map { LoggedSet(it, SetResult.WeightAndReps(127.0, 10)) },
                            snapshot = WorkoutExerciseSnapshot(
                                exerciseName = "Приседания",
                                muscles = MuscleMarkup(primary = setOf(MuscleId.QUADRICEPS)),
                            ),
                        ),
                    ),
                ),
            ),
        )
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

        compose.onNodeWithTag("analytics-fact-card-FUN_COMPARISON")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        val after = viewModel.uiState.value
        assertEquals(AnalyticsMode.DYNAMICS, after.mode)
        assertEquals(DynamicsSlice.WORKOUTS, after.dynamicsSlice)
        assertEquals(DynamicsWorkoutMetric.EXTERNAL_TONNAGE, after.dynamicsSeries?.selectedMetric)
        assertEquals(DynamicsPeriod.WEEKS_8, after.dynamicsSeries?.period)
    }

    @Test
    fun allFactsScreenTriggersDeepLinksAndKeepsUnmappedFactNonClickable() {
        val workouts = CompletedWorkoutsRepository(fourFactsWorkouts())
        val viewModel = AnalyticsViewModel(
            workouts = workouts,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { today },
            zoneId = { utc },
        )
        var openedMuscleZone: MuscleMapZone? = null
        var openedWorkoutId: Long? = null
        var openedDynamicsAction: WeeklyFactAction? = null

        compose.setContent {
            FittyTheme {
                WeeklyFactsScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onOpenMuscleMap = { openedMuscleZone = it },
                    onOpenWorkoutDetails = { openedWorkoutId = it },
                    onOpenDynamicsFact = { openedDynamicsAction = it },
                )
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }

        compose.onNodeWithTag("weekly-facts-item-PRIMARY_MUSCLES_DISTRIBUTION")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertEquals(MuscleMapZone.CHEST, openedMuscleZone)

        compose.onNodeWithTag("weekly-facts-item-LONGEST_WORKOUT")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertEquals(2L, openedWorkoutId)

        compose.onNodeWithTag("weekly-facts-item-MOST_FREQUENT_EXERCISE")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertEquals(WeeklyFactAction.OpenExercise("exercise:bench"), openedDynamicsAction)

        compose.onNodeWithTag("weekly-facts-item-EXERCISE_VARIETY")
            .performScrollTo()
            .assertHasNoClickAction()
    }

    private fun fourFactsWorkouts(): List<WorkoutSession> = listOf(
        workout(
            id = 1L,
            dayName = "День A",
            date = weekStart,
            durationMinutes = 45,
            exercises = listOf(
                weightedExercise(1, "Жим лёжа", "bench", MuscleId.CHEST, sets = 4),
                weightedExercise(2, "Тяга штанги", "row", MuscleId.BACK, sets = 3),
                weightedExercise(3, "Присед", "squat", MuscleId.QUADRICEPS, sets = 3),
            ),
        ),
        workout(
            id = 2L,
            dayName = "День B",
            date = weekStart.plusDays(2),
            durationMinutes = 70,
            exercises = listOf(
                weightedExercise(4, "Жим лёжа", "bench", MuscleId.CHEST, sets = 3),
                weightedExercise(5, "Жим стоя", "ohp", MuscleId.SHOULDERS, sets = 3),
                weightedExercise(6, "Сгибания", "curl", MuscleId.BICEPS, sets = 2),
            ),
        ),
    )

    private fun workout(
        id: Long,
        dayName: String,
        date: LocalDate,
        durationMinutes: Long?,
        exercises: List<WorkoutExercise>,
    ): WorkoutSession {
        val finishedAtMillis = date.atTime(18, 0).atZone(utc).toInstant().toEpochMilli()
        val startedAtMillis = durationMinutes?.let { finishedAtMillis - it * 60_000L }
        return WorkoutSession(
            summary = WorkoutSummary(
                id = id,
                programName = "База",
                dayName = dayName,
                finishedAtMillis = finishedAtMillis,
                startedAtMillis = startedAtMillis,
            ),
            exercises = exercises,
        )
    }

    private fun weightedExercise(
        id: Long,
        name: String,
        catalogId: String,
        primaryMuscle: MuscleId,
        sets: Int,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = name,
        catalogExerciseId = catalogId,
        type = ExerciseType.WEIGHT_AND_REPS,
        sets = (1..sets).map { LoggedSet(it, SetResult.WeightAndReps(60.0, 10)) },
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = name,
            muscles = MuscleMarkup(primary = setOf(primaryMuscle)),
        ),
    )

    private class CompletedWorkoutsRepository(
        sessions: List<WorkoutSession>,
        private val delegate: FakeWorkoutsRepository = FakeWorkoutsRepository(),
    ) : WorkoutsRepository by delegate {
        override val completedWorkouts: Flow<List<WorkoutSession>> = flowOf(sessions)
    }
}
