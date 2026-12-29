package com.delaynore.fitty.ui.workout

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w390dp-h844dp")
class WorkoutProgressionUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun progressionStripRendersIncreaseAndDecreaseDismissesAndAutoHidesOnSetLog() {
        val workouts = runBlocking { seededRepository() }
        val id = requireNotNull(runBlocking { workouts.startWorkout(10L) })
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(loadPromptsEnabled = true))

        renderWorkout(workouts, id, prefs) {
            // Exercise 1 (bench): INCREASE strip shown below plan chip, plan chip unchanged
            compose.onNodeWithText("3 × 8–12").assertIsDisplayed()
            compose.onNodeWithTag("workout-progression-prompt").assertIsDisplayed()
            compose.onNodeWithTag("workout-progression-prompt-increase").assertIsDisplayed()
            compose.onNodeWithText("Можно попробовать вес потяжелее").assertIsDisplayed()

            // Switch to exercise 2 (row): DECREASE strip shown
            compose.onNodeWithContentDescription("Следующее упражнение").performClick()
            compose.onNodeWithTag("workout-progression-prompt").assertIsDisplayed()
            compose.onNodeWithTag("workout-progression-prompt-decrease").assertIsDisplayed()
            compose.onNodeWithText("Возможно, вес сейчас тяжеловат").assertIsDisplayed()

            // Dismiss via × button
            compose.onNodeWithTag("workout-progression-prompt-dismiss").performClick()
            compose.onNodeWithTag("workout-progression-prompt").assertDoesNotExist()

            // Switch back to exercise 1 (bench): still visible until set 1 is logged
            compose.onNodeWithContentDescription("Предыдущее упражнение").performClick()
            compose.onNodeWithTag("workout-progression-prompt-increase").assertIsDisplayed()

            // Log set 1 (using prefilled suggestion -> zero taps to ignore prompt)
            compose.onNodeWithContentDescription("Принять подсказку, подход 1").performClick()
            compose.onNodeWithTag("workout-progression-prompt").assertDoesNotExist()
        }
    }

    @Test
    fun progressionStripHidesWhenLoadPromptsDisabledOrLighteningEnabled() {
        val workouts = runBlocking { seededRepository() }
        val id = requireNotNull(runBlocking { workouts.startWorkout(10L) })
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(loadPromptsEnabled = true))

        renderWorkout(workouts, id, prefs) {
            compose.onNodeWithTag("workout-progression-prompt-increase").assertIsDisplayed()

            // Turning off loadPromptsEnabled hides strip immediately
            prefs.update { it.copy(loadPromptsEnabled = false) }
            compose.waitForIdle()
            compose.onNodeWithTag("workout-progression-prompt").assertDoesNotExist()

            // Turning back on restores strip
            prefs.update { it.copy(loadPromptsEnabled = true) }
            compose.waitForIdle()
            compose.onNodeWithTag("workout-progression-prompt-increase").assertIsDisplayed()

            // Enabling one-off lightening hides strip immediately and shows ease hint instead
            compose.onNodeWithTag("workout-lighten-button").performClick()
            compose.onNodeWithTag("workout-lighten-option-easier-sets").performClick()
            compose.onNodeWithTag("workout-lighten-done").performClick()
            compose.onNodeWithTag("workout-progression-prompt").assertDoesNotExist()
            compose.onNodeWithTag("workout-ease-hint-note").assertIsDisplayed()
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h640dp")
    fun tappingProgressionStripOpensFullExplanationWithoutModifyingOrLoggingDraftSet() {
        val workouts = runBlocking { seededRepository() }
        val id = requireNotNull(runBlocking { workouts.startWorkout(10L) })
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(loadPromptsEnabled = true))

        renderWorkout(workouts, id, prefs, fontScale = 2f) {
            compose.onNodeWithTag("workout-weight-1").performTextReplacement("62.5")
            compose.onNodeWithTag("workout-repetitions-1").performTextReplacement("10")

            compose.onNodeWithTag("workout-progression-prompt").performClick()

            compose.onNodeWithTag("workout-progression-prompt-sheet").assertIsDisplayed()
            compose.onNodeWithTag("workout-progression-prompt-sheet-title")
                .assertTextContains("Можно попробовать вес потяжелее")
                .assertIsDisplayed()
            compose.onNodeWithTag("workout-progression-prompt-sheet-reason")
                .assertTextContains("В прошлый раз все 3 подхода на 60 кг закрыты по верху 12 повт.")
                .assertIsDisplayed()

            compose.onNodeWithTag("workout-progression-prompt-sheet-close")
                .performScrollTo()
                .performClick()

            compose.onNodeWithTag("workout-progression-prompt-sheet").assertDoesNotExist()
            compose.onNodeWithTag("workout-weight-1").assertTextContains("62.5")
            compose.onNodeWithTag("workout-repetitions-1").assertTextContains("10")
            val beforeConfirm = runBlocking { workouts.observeWorkout(id).first()!! }
            assertTrue(beforeConfirm.exercises[0].sets.isEmpty())

            compose.onNodeWithTag("workout-log-set-1").performClick()
            compose.waitForIdle()
            val afterConfirm = runBlocking { workouts.observeWorkout(id).first()!! }
            assertEquals(
                listOf(1 to SetResult.WeightAndReps(62.5, 10)),
                afterConfirm.exercises[0].sets.map { it.position to it.result },
            )
        }
    }

    private suspend fun seededRepository(): FakeWorkoutsRepository {
        val template = WorkoutSession(
            summary = WorkoutSummary(
                id = 0,
                programName = "Силовая",
                dayName = "День А",
                finishedAtMillis = null,
                programId = 1L,
                trainingDayId = 10L,
                weekVariant = WeekVariant.HEAVY,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Жим штанги",
                    sets = emptyList(),
                    recommendedSets = 3,
                    goal = ExerciseGoal.Repetitions(8, 12),
                    catalogExerciseId = "barbell-bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                ),
                WorkoutExercise(
                    id = 2L,
                    name = "Тяга штанги",
                    sets = emptyList(),
                    recommendedSets = 3,
                    goal = ExerciseGoal.Repetitions(8, 12),
                    catalogExerciseId = "barbell-row",
                    type = ExerciseType.WEIGHT_AND_REPS,
                ),
            ),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to template))

        val s1 = requireNotNull(workouts.startWorkout(10L))
        val s1Ex = workouts.observeWorkout(s1).first()!!
        listOf(10, 10, 10).forEachIndexed { i, r -> workouts.logSet(s1, s1Ex.exercises[0], LoggedSet(i + 1, SetResult.WeightAndReps(60.0, r))) }
        listOf(6, 6, 6).forEachIndexed { i, r -> workouts.logSet(s1, s1Ex.exercises[1], LoggedSet(i + 1, SetResult.WeightAndReps(70.0, r))) }
        workouts.finishWorkout(s1)

        val s2 = requireNotNull(workouts.startWorkout(10L))
        val s2Ex = workouts.observeWorkout(s2).first()!!
        listOf(12, 12, 12).forEachIndexed { i, r -> workouts.logSet(s2, s2Ex.exercises[0], LoggedSet(i + 1, SetResult.WeightAndReps(60.0, r))) }
        listOf(6, 6, 6).forEachIndexed { i, r -> workouts.logSet(s2, s2Ex.exercises[1], LoggedSet(i + 1, SetResult.WeightAndReps(70.0, r))) }
        workouts.finishWorkout(s2)

        return workouts
    }

    private fun renderWorkout(
        workouts: FakeWorkoutsRepository,
        id: Long,
        prefs: InMemoryWorkoutPreferencesStore,
        fontScale: Float = 1f,
        assertions: () -> Unit,
    ) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            val activeWorkout = ActiveWorkoutState(
                workouts = workouts,
                bootCount = -1,
                timerClock = { 1_000L },
                setTimerSignals = object : SetTimerSignalScheduler {
                    override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
                    override fun cancel(token: String) = Unit
                    override fun cancelWorkout(workoutId: Long) = Unit
                },
                scope = scope,
                timerStore = NoopWorkoutTimerStore,
                preferencesStore = prefs,
            )
            compose.setContent {
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = fontScale),
                ) {
                    FittyTheme {
                        WorkoutScreen(
                            id = id,
                            activeWorkout = activeWorkout,
                            onBack = {},
                            onFinished = {},
                        )
                    }
                }
            }
            compose.waitForIdle()
            assertions()
        } finally {
            scope.cancel()
        }
    }
}
