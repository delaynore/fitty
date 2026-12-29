package com.delaynore.fitty

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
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
                WorkoutExercise(
                    id = 3,
                    name = "Отжимания",
                    sets = emptyList(),
                    recommendedSets = 4,
                    goal = ExerciseGoal.Repetitions(15),
                    type = ExerciseType.REPS,
                ),
                WorkoutExercise(
                    id = 4,
                    name = "Бег на дорожке",
                    sets = emptyList(),
                    recommendedSets = 4,
                    goal = ExerciseGoal.Distance(500.0),
                    type = ExerciseType.DISTANCE,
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
            val firstPlanBounds = compose.onNodeWithTag("workout-plan-chip", useUnmergedTree = true).getUnclippedBoundsInRoot()
            val firstCalBounds = compose.onNodeWithTag("workout-calibrate-chip", useUnmergedTree = true).getUnclippedBoundsInRoot()
            val firstTableTop = compose.onNodeWithTag("workout-sets").getUnclippedBoundsInRoot().top
            val firstConfirmBounds = compose.onNodeWithTag("workout-log-set-1").getUnclippedBoundsInRoot()
            val firstWeightInputHeight = compose.onNodeWithTag("workout-weight-1").getUnclippedBoundsInRoot().height

            // Plan chip and Calibrate chip sit on the exact same horizontal line and height.
            assertEquals(firstPlanBounds.top.value, firstCalBounds.top.value, 0.5f)
            assertEquals(firstPlanBounds.bottom.value, firstCalBounds.bottom.value, 0.5f)
            assertEquals(44f, firstConfirmBounds.width.value, 0.5f)
            assertEquals(44f, firstConfirmBounds.height.value, 0.5f)
            assertEquals(48f, firstWeightInputHeight.value, 0.5f)

            // 2-line exercise title keeps plan chip, calibrate chip, and set table at the exact same Y.
            compose.onNodeWithContentDescription("Следующее упражнение").performClick()
            compose.waitForIdle()
            val secondPlanBounds = compose.onNodeWithTag("workout-plan-chip", useUnmergedTree = true).getUnclippedBoundsInRoot()
            val secondCalBounds = compose.onNodeWithTag("workout-calibrate-chip", useUnmergedTree = true).getUnclippedBoundsInRoot()
            val secondTableTop = compose.onNodeWithTag("workout-sets").getUnclippedBoundsInRoot().top
            assertEquals(firstPlanBounds.top.value, secondPlanBounds.top.value, 0.5f)
            assertEquals(secondPlanBounds.top.value, secondCalBounds.top.value, 0.5f)
            assertEquals(firstTableTop.value, secondTableTop.value, 0.5f)

            // REPS exercise keeps plan chip, set table Y, and 44 dp confirm button identical.
            compose.onNodeWithContentDescription("Следующее упражнение").performClick()
            compose.waitForIdle()
            val repsTableTop = compose.onNodeWithTag("workout-sets").getUnclippedBoundsInRoot().top
            val repsConfirmBounds = compose.onNodeWithTag("workout-log-set-1").getUnclippedBoundsInRoot()
            assertEquals(firstTableTop.value, repsTableTop.value, 0.5f)
            assertEquals(44f, repsConfirmBounds.width.value, 0.5f)
            assertEquals(44f, repsConfirmBounds.height.value, 0.5f)

            // DISTANCE exercise keeps plan chip, set table Y, and 44 dp confirm button identical.
            compose.onNodeWithContentDescription("Следующее упражнение").performClick()
            compose.waitForIdle()
            val distTableTop = compose.onNodeWithTag("workout-sets").getUnclippedBoundsInRoot().top
            val distConfirmBounds = compose.onNodeWithTag("workout-log-set-1").getUnclippedBoundsInRoot()
            assertEquals(firstTableTop.value, distTableTop.value, 0.5f)
            assertEquals(44f, distConfirmBounds.width.value, 0.5f)
            assertEquals(44f, distConfirmBounds.height.value, 0.5f)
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
