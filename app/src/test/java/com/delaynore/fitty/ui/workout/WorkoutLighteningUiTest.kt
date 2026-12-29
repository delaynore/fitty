package com.delaynore.fitty.ui.workout

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.NoopWorkoutTimerStore
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w390dp-h844dp")
class WorkoutLighteningUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun lightenButtonVisibleWhenReadinessDisabledAndFewerSetsUpdatesHeaderRowsAndAllExercises() {
        val template = WorkoutSession(
            summary = WorkoutSummary(
                id = 0,
                programName = "Базовая",
                dayName = "День А",
                finishedAtMillis = null,
                programId = 1L,
                trainingDayId = 10L,
                weekVariant = WeekVariant.REGULAR,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Жим штанги",
                    sets = emptyList(),
                    recommendedSets = 3,
                    goal = ExerciseGoal.Repetitions(8, 12),
                    type = ExerciseType.WEIGHT_AND_REPS,
                ),
                WorkoutExercise(
                    id = 2L,
                    name = "Подтягивания",
                    sets = emptyList(),
                    recommendedSets = null,
                    goal = ExerciseGoal.Repetitions(10),
                    type = ExerciseType.REPS,
                ),
            ),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to template))
        val id = requireNotNull(runBlocking { workouts.startWorkout(10L) })
        // Pre-log 2 sets on exercise 1 (under 3 normal sets, meets 2 eased sets!)
        runBlocking {
            val session = workouts.observeWorkout(id).first()!!
            workouts.logSet(id, session.exercises[0], LoggedSet(1, SetResult.WeightAndReps(80.0, 10)))
            workouts.logSet(id, session.exercises[0], LoggedSet(2, SetResult.WeightAndReps(80.0, 10)))
        }

        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(readinessCheckInEnabled = false))
        renderWorkout(workouts, id, prefs) {
            compose.onNodeWithTag("workout-lighten-button").assertIsDisplayed()
            compose.onNodeWithText("Облегчить").assertIsDisplayed()
            compose.onNodeWithText("3 × 8–12").assertIsDisplayed()

            // Open #1C231C sheet and choose FEWER_SETS
            compose.onNodeWithTag("workout-lighten-button").performClick()
            compose.onNodeWithTag("workout-lighten-sheet").assertIsDisplayed()
            compose.onNodeWithText("Облегчить тренировку сегодня").assertIsDisplayed()
            compose.onNodeWithTag("workout-lighten-reset").assertDoesNotExist()

            compose.onNodeWithTag("workout-lighten-option-fewer-sets").performClick()
            compose.onNodeWithTag("workout-lighten-option-fewer-sets").assertIsSelected()
            compose.onNodeWithTag("workout-lighten-reset").assertIsDisplayed()
            compose.onNodeWithTag("workout-lighten-done").performClick()

            // Header shows lavender lamp + Облегчена on REGULAR week and active pill label
            compose.onNodeWithTag("workout-header-week-badge").assertIsDisplayed()
            compose.onNodeWithContentDescription("Разовое облегчение").assertIsDisplayed()
            compose.onNodeWithText("Облегчена").assertIsDisplayed()
            compose.onNodeWithText("−1 подход").assertIsDisplayed()

            // Plan chip updated to 2 × 8–12 + ease hint shown + manual "+ Подход" still opens row 3
            compose.onNodeWithTag("workout-plan-chip", useUnmergedTree = true).assertIsDisplayed()
            compose.onNodeWithText("2 × 8–12").assertIsDisplayed()
            compose.onNodeWithTag("workout-ease-hint-note").assertIsDisplayed()
            compose.onNodeWithText("+ Подход").assertIsDisplayed()
            compose.onNodeWithText("+ Подход").performClick()
            compose.onNodeWithTag("workout-sets").performScrollToNode(hasTestTag("workout-set-row-3"))
            compose.onNodeWithTag("workout-set-row-3").assertIsDisplayed()

            // AllExercisesSheet immediately counts exercise 1 as completed (2/2, 1 из 2 выполнено)
            compose.onNodeWithTag("workout-plan-button").performClick()
            compose.onNodeWithTag("workout-all-exercises-sheet").assertIsDisplayed()
            compose.onNodeWithText("1 из 2 выполнено · 2 подхода").assertIsDisplayed()
            compose.onNodeWithText("2/2").assertIsDisplayed()

            // Jump to exercise 2 (recommendedSets == null): should render 3 rows instead of 4
            compose.onNodeWithText("Подтягивания").performClick()
            compose.onNodeWithTag("workout-sets").performScrollToNode(hasTestTag("workout-set-row-3"))
            compose.onNodeWithTag("workout-set-row-3").assertIsDisplayed()
            compose.onNodeWithTag("workout-set-row-4").assertDoesNotExist()
        }
    }

    @Test
    fun easierSetsUpdatesPlanChipHintDurationTargetAndHidesNoteWhileTimerRuns() {
        val template = WorkoutSession(
            summary = WorkoutSummary(
                id = 0,
                programName = "Силовая",
                dayName = "День Б",
                finishedAtMillis = null,
                programId = 1L,
                trainingDayId = 20L,
                weekVariant = WeekVariant.HEAVY,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Приседания",
                    sets = emptyList(),
                    recommendedSets = 3,
                    goal = ExerciseGoal.Repetitions(1, 3),
                    type = ExerciseType.WEIGHT_AND_REPS,
                    progressionEnabled = false,
                ),
                WorkoutExercise(
                    id = 2L,
                    name = "Планка",
                    sets = emptyList(),
                    recommendedSets = 3,
                    goal = ExerciseGoal.Duration(60),
                    type = ExerciseType.DURATION,
                    progressionEnabled = false,
                ),
            ),
        )
        val workouts = FakeWorkoutsRepository(mapOf(20L to template))
        val id = requireNotNull(runBlocking { workouts.startWorkout(20L) })

        renderWorkout(workouts, id) {
            compose.onNodeWithTag("workout-lighten-button").performClick()
            compose.onNodeWithTag("workout-lighten-option-easier-sets").performClick()
            compose.onNodeWithTag("workout-lighten-option-easier-sets").assertIsSelected()
            compose.onNodeWithTag("workout-lighten-option-fewer-sets").assertIsNotSelected()
            compose.onNodeWithTag("workout-lighten-done").performClick()

            // Paired lamps on HEAVY week + Легче pill + short-range hint on plan chip
            compose.onNodeWithContentDescription("Тяжёлая неделя").assertIsDisplayed()
            compose.onNodeWithContentDescription("Разовое облегчение").assertIsDisplayed()
            compose.onNodeWithText("Тяжёлая неделя").assertIsDisplayed()
            compose.onNodeWithText("Легче").assertIsDisplayed()
            compose.onNodeWithText("3 × 1–3 · легче вес").assertIsDisplayed()
            compose.onNodeWithTag("workout-ease-hint-note").assertIsDisplayed()

            // Go to Duration exercise (Планка): eased target 0:50 + ease hint hidden once timer starts
            compose.onNodeWithContentDescription("Следующее упражнение").performClick()
            compose.onNodeWithText("3 × 50 с").assertIsDisplayed()
            compose.onNodeWithTag("workout-session-target-value").assertTextContains("0:50")
            compose.onNodeWithTag("workout-ease-hint-note").assertIsDisplayed()

            compose.onNodeWithTag("workout-duration-start").performScrollTo().performClick()
            compose.onNodeWithTag("workout-duration-stop").assertIsDisplayed()
            compose.onNodeWithTag("workout-ease-hint-note").assertDoesNotExist()
        }
    }

    @Test
    fun cancelWorkoutSheetShowsPairedLampsAndResetRespectsDeferredIsLightened() {
        val template = WorkoutSession(
            summary = WorkoutSummary(
                id = 0,
                programName = "Силовая",
                dayName = "День В",
                finishedAtMillis = null,
                programId = 1L,
                trainingDayId = 30L,
                weekVariant = WeekVariant.LIGHT,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Тяга блока",
                    sets = emptyList(),
                    recommendedSets = 3,
                    goal = ExerciseGoal.Repetitions(8, 12),
                    type = ExerciseType.WEIGHT_AND_REPS,
                ),
            ),
        )
        val workouts = FakeWorkoutsRepository(mapOf(30L to template))
        val id = requireNotNull(runBlocking { workouts.startWorkout(30L, activeLighteningMode = SessionLighteningMode.FEWER_SETS) })

        renderWorkout(workouts, id) { active ->
            // Open AllExercisesSheet -> CancelWorkoutSheet: paired Light + Lightened lamps
            compose.onNodeWithTag("workout-plan-button").performClick()
            compose.onNodeWithTag("all-exercises-cancel-button").performClick()
            compose.onNodeWithTag("workout-cancel-sheet").assertIsDisplayed()
            compose.onAllNodesWithTag("workout-cancel-lamps").assertCountEquals(1)
            compose.onNodeWithText("Оставить тренировку").performClick()

            // Reset before logging -> lavender lamp disappears, isLightened remains false
            compose.onNodeWithTag("workout-lighten-button").performClick()
            compose.onNodeWithTag("workout-lighten-reset").performClick()
            compose.onNodeWithTag("workout-lighten-done").performClick()
            compose.onNodeWithContentDescription("Разовое облегчение").assertDoesNotExist()
            assertFalse(active.uiState.value.isSessionLightened)

            // Re-enable, log a set, then reset -> isLightened stays true and lavender lamp stays in header!
            compose.onNodeWithTag("workout-lighten-button").performClick()
            compose.onNodeWithTag("workout-lighten-option-easier-sets").performClick()
            compose.onNodeWithTag("workout-lighten-done").performClick()
            runBlocking {
                val session = workouts.observeWorkout(id).first()!!
                workouts.logSet(id, session.exercises[0], LoggedSet(1, SetResult.WeightAndReps(50.0, 10)))
            }
            compose.waitForIdle()
            assertTrue(active.uiState.value.isSessionLightened)

            compose.onNodeWithTag("workout-lighten-button").performClick()
            compose.onNodeWithTag("workout-lighten-reset").performClick()
            compose.onNodeWithTag("workout-lighten-done").performClick()
            compose.onNodeWithText("Облегчить").assertIsDisplayed()
            compose.onNodeWithContentDescription("Разовое облегчение").assertIsDisplayed()
        }
    }

    @Test
    fun easierSetsOneTapSuggestionAcceptsPreviousWeightWithEasedRepsAndSingleSetFewerSetsShowsFeelHint() {
        val template = WorkoutSession(
            summary = WorkoutSummary(
                id = 0,
                programName = "Силовая",
                dayName = "День Г",
                finishedAtMillis = null,
                programId = 1L,
                trainingDayId = 40L,
                weekVariant = WeekVariant.REGULAR,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Жим гантелей",
                    sets = emptyList(),
                    recommendedSets = 1,
                    goal = ExerciseGoal.Repetitions(8, 12),
                    type = ExerciseType.WEIGHT_AND_REPS,
                ),
            ),
        )
        val workouts = FakeWorkoutsRepository(mapOf(40L to template))
        runBlocking {
            val pastId = requireNotNull(workouts.startWorkout(40L))
            val past = workouts.observeWorkout(pastId).first()!!
            workouts.logSet(pastId, past.exercises[0], LoggedSet(1, SetResult.WeightAndReps(32.5, 12)))
            workouts.finishWorkout(pastId)
        }
        val id = requireNotNull(runBlocking { workouts.startWorkout(40L) })

        renderWorkout(workouts, id) { active ->
            compose.onNodeWithTag("workout-lighten-button").performClick()
            compose.onNodeWithTag("workout-lighten-option-fewer-sets").performClick()
            compose.onNodeWithTag("workout-lighten-done").performClick()
            compose.onNodeWithText("1 × 8–12 · по ощущениям").assertIsDisplayed()

            compose.onNodeWithTag("workout-lighten-button").performClick()
            compose.onNodeWithTag("workout-lighten-option-easier-sets").performClick()
            compose.onNodeWithTag("workout-lighten-done").performClick()
            compose.onNodeWithText("1 × 6–10").assertIsDisplayed()

            // One-tap confirm accepts previous weight (32.5) + eased reps (10)
            compose.onNodeWithTag("workout-log-set-1").performClick()
            compose.waitForIdle()
            val logged = active.uiState.value.session!!.exercises[0].sets
            org.junit.Assert.assertEquals(listOf(SetResult.WeightAndReps(32.5, 10)), logged.map { it.result })
            assertTrue(active.uiState.value.isSessionLightened)
        }
    }

    private fun renderWorkout(
        workouts: FakeWorkoutsRepository,
        id: Long,
        preferencesStore: InMemoryWorkoutPreferencesStore = InMemoryWorkoutPreferencesStore(),
        assertions: (ActiveWorkoutState) -> Unit,
    ) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            val active = ActiveWorkoutState(
                workouts = workouts,
                bootCount = -1,
                timerClock = { 10_000L },
                setTimerSignals = NoTimerSignals,
                scope = scope,
                timerStore = NoopWorkoutTimerStore,
                preferencesStore = preferencesStore,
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
            compose.waitForIdle()
            assertions(active)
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
