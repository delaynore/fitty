package com.delaynore.fitty

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.NoopWorkoutTimerStore
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.ui.theme.FittyTheme
import com.delaynore.fitty.ui.workout.ActiveWorkoutState
import com.delaynore.fitty.ui.workout.WorkoutScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkoutHeaderWeekBadgeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun heavyWorkoutHeaderShowsHeavyLampAndLabel() {
        renderWorkout(WeekVariant.HEAVY, ExerciseGoal.Repetitions(8, 12)) {
            compose.onNodeWithTag("workout-header-week-badge").assertIsDisplayed()
            compose.onNodeWithContentDescription("Тяжёлая неделя").assertIsDisplayed()
            compose.onNodeWithText("Тяжёлая неделя").assertIsDisplayed()
            compose.onNodeWithText("3 × 8–12").assertIsDisplayed()
        }
    }

    @Test
    fun lightWorkoutHeaderShowsLightLampLabelAndLightPlanChip() {
        renderWorkout(WeekVariant.LIGHT, ExerciseGoal.Repetitions(6, 10)) {
            compose.onNodeWithTag("workout-header-week-badge").assertIsDisplayed()
            compose.onNodeWithContentDescription("Лёгкая неделя").assertIsDisplayed()
            compose.onNodeWithText("Лёгкая неделя").assertIsDisplayed()
            compose.onNodeWithTag("workout-plan-chip", useUnmergedTree = true).assertIsDisplayed()
            compose.onNodeWithText("3 × 6–10").assertIsDisplayed()
        }
    }

    @Test
    fun regularWorkoutHeaderOmitsWeekLampAndLabel() {
        renderWorkout(WeekVariant.REGULAR, ExerciseGoal.Repetitions(8, 12)) {
            compose.onNodeWithTag("workout-header-week-badge").assertDoesNotExist()
            compose.onNodeWithText("Тяжёлая неделя").assertDoesNotExist()
            compose.onNodeWithText("Лёгкая неделя").assertDoesNotExist()
            compose.onNodeWithText("3 × 8–12").assertIsDisplayed()
        }
    }

    @Test
    fun switchingBetweenSingleAndTwoLineTitlesKeepsSetTableVerticalPositionStable() {
        val session = WorkoutSession(
            WorkoutSummary(
                id = 0,
                programName = "Силовая",
                dayName = "День А",
                finishedAtMillis = null,
                programId = 1L,
                trainingDayId = 10L,
                weekVariant = WeekVariant.REGULAR,
            ),
            listOf(
                WorkoutExercise(
                    id = 1,
                    name = "Жим ногами",
                    sets = emptyList(),
                    recommendedSets = 4,
                    goal = ExerciseGoal.Repetitions(8, 12),
                    type = ExerciseType.WEIGHT_AND_REPS,
                ),
                WorkoutExercise(
                    id = 2,
                    name = "Жим гантелей над головой",
                    sets = emptyList(),
                    recommendedSets = 4,
                    goal = ExerciseGoal.Repetitions(8, 12),
                    type = ExerciseType.WEIGHT_AND_REPS,
                ),
            ),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to session))
        val id = requireNotNull(runBlocking { workouts.startWorkout(10L) })
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            val active = ActiveWorkoutState(
                workouts,
                -1,
                { 0L },
                NoTimerSignals,
                scope,
                NoopWorkoutTimerStore,
                InMemoryWorkoutPreferencesStore(),
            )
            compose.setContent {
                FittyTheme {
                    WorkoutScreen(
                        id = id,
                        activeWorkout = active,
                        onBack = {},
                        onFinished = {},
                    )
                }
            }
            val firstTableTop = compose.onNodeWithTag("workout-sets").getUnclippedBoundsInRoot().top
            compose.onNodeWithContentDescription("Следующее упражнение").performClick()
            compose.waitForIdle()
            val secondTableTop = compose.onNodeWithTag("workout-sets").getUnclippedBoundsInRoot().top
            assertEquals(firstTableTop.value, secondTableTop.value, 0.5f)
        } finally {
            scope.cancel()
        }
    }

    private fun renderWorkout(
        weekVariant: WeekVariant,
        goal: ExerciseGoal,
        assertions: () -> Unit,
    ) {
        val session = WorkoutSession(
            WorkoutSummary(
                id = 0,
                programName = "Силовая",
                dayName = "День А",
                finishedAtMillis = null,
                programId = 1L,
                trainingDayId = 10L,
                weekVariant = weekVariant,
            ),
            listOf(
                WorkoutExercise(
                    id = 1,
                    name = "Жим штанги",
                    sets = emptyList(),
                    recommendedSets = 3,
                    goal = goal,
                    type = ExerciseType.WEIGHT_AND_REPS,
                ),
            ),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to session))
        val id = requireNotNull(runBlocking { workouts.startWorkout(10L) })
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            val active = ActiveWorkoutState(
                workouts,
                -1,
                { 0L },
                NoTimerSignals,
                scope,
                NoopWorkoutTimerStore,
                InMemoryWorkoutPreferencesStore(),
            )
            compose.setContent {
                FittyTheme {
                    WorkoutScreen(
                        id = id,
                        activeWorkout = active,
                        onBack = {},
                        onFinished = {},
                    )
                }
            }
            assertions()
        } finally {
            scope.cancel()
        }
    }

    private object NoTimerSignals : SetTimerSignalScheduler {
        override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
        override fun cancel(token: String) = Unit
        override fun cancelWorkout(workoutId: Long) = Unit
    }
}
