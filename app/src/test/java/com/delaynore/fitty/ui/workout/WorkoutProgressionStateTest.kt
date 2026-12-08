package com.delaynore.fitty.ui.workout

import com.delaynore.fitty.data.exercises.CatalogExercise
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
import com.delaynore.fitty.domain.ProgressionDirection
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WorkoutPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutProgressionStateTest {

    @Test
    fun promptShowsWithoutAlteringFirstSetSuggestionAndHidesOnDismissLogSetLightenOrReplace() = runBlocking {
        val workouts = seededRepositoryWithIncreaseAndDecrease()
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(loadPromptsEnabled = true))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newActiveWorkoutState(workouts, scope, prefs)
            state.open(sessionId)

            val initial = state.uiState.value
            val bench = initial.session!!.exercises[0]
            val row = initial.session.exercises[1]

            // Both prompts active, and row-1 suggestion remains unchanged (60 kg x 12)
            assertEquals(ProgressionDirection.INCREASE, initial.activeProgressionPrompt(bench)?.direction)
            assertEquals(ProgressionDirection.DECREASE, initial.activeProgressionPrompt(row)?.direction)
            assertEquals("60", initial.suggestionFor(bench, 1)?.weight)
            assertEquals("12", initial.suggestionFor(bench, 1)?.measure)

            // Toggling loadPromptsEnabled off hides prompts immediately; toggling back restores them
            prefs.update { it.copy(loadPromptsEnabled = false) }
            assertNull(state.uiState.value.activeProgressionPrompt(bench))
            assertNull(state.uiState.value.activeProgressionPrompt(row))
            prefs.update { it.copy(loadPromptsEnabled = true) }
            assertNotNull(state.uiState.value.activeProgressionPrompt(bench))

            // Enabling lightening hides prompts immediately; reverting before logging restores them
            state.setLighteningMode(sessionId, SessionLighteningMode.EASIER_SETS)
            assertNull(state.uiState.value.activeProgressionPrompt(state.uiState.value.session!!.exercises[0]))
            state.setLighteningMode(sessionId, null)
            assertEquals(
                ProgressionDirection.INCREASE,
                state.uiState.value.activeProgressionPrompt(state.uiState.value.session!!.exercises[0])?.direction,
            )

            // Replacing bench hides its prompt; reverting before logging restores it
            state.replaceExercise(bench.id, CatalogExercise("dumbbell-bench", "Жим гантелей", ExerciseType.WEIGHT_AND_REPS))
            assertNull(state.uiState.value.activeProgressionPrompt(state.uiState.value.session!!.exercises[0]))
            state.revertExercise(bench.id)
            assertEquals(
                ProgressionDirection.INCREASE,
                state.uiState.value.activeProgressionPrompt(state.uiState.value.session!!.exercises[0])?.direction,
            )

            // Dismissing row hides only row for the rest of the session
            state.dismissProgressionPrompt(row.id)
            assertNull(state.uiState.value.activeProgressionPrompt(state.uiState.value.session!!.exercises[1]))
            assertNotNull(state.uiState.value.activeProgressionPrompt(state.uiState.value.session!!.exercises[0]))

            // Logging set 1 on bench auto-hides bench's prompt
            val currentBench = state.uiState.value.session!!.exercises[0]
            state.changeDraft(currentBench, 1, SetInputField.Weight, "62,5")
            state.changeDraft(currentBench, 1, SetInputField.Measure, "10")
            state.logSet(sessionId, currentBench, 1)
            assertNull(state.uiState.value.activeProgressionPrompt(state.uiState.value.session!!.exercises[0]))
        } finally {
            scope.cancel()
        }
    }

    private suspend fun seededRepositoryWithIncreaseAndDecrease(): FakeWorkoutsRepository {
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

        // Session 1: bench 3x10, row 3x6
        val s1 = requireNotNull(workouts.startWorkout(10L))
        val s1Ex = workouts.observeWorkout(s1).first()!!
        listOf(10, 10, 10).forEachIndexed { i, r -> workouts.logSet(s1, s1Ex.exercises[0], LoggedSet(i + 1, SetResult.WeightAndReps(60.0, r))) }
        listOf(6, 6, 6).forEachIndexed { i, r -> workouts.logSet(s1, s1Ex.exercises[1], LoggedSet(i + 1, SetResult.WeightAndReps(70.0, r))) }
        workouts.finishWorkout(s1)

        // Session 2: bench 3x12 (INCREASE), row 3x6 (DECREASE after 2 consecutive)
        val s2 = requireNotNull(workouts.startWorkout(10L))
        val s2Ex = workouts.observeWorkout(s2).first()!!
        listOf(12, 12, 12).forEachIndexed { i, r -> workouts.logSet(s2, s2Ex.exercises[0], LoggedSet(i + 1, SetResult.WeightAndReps(60.0, r))) }
        listOf(6, 6, 6).forEachIndexed { i, r -> workouts.logSet(s2, s2Ex.exercises[1], LoggedSet(i + 1, SetResult.WeightAndReps(70.0, r))) }
        workouts.finishWorkout(s2)

        return workouts
    }

    private fun newActiveWorkoutState(
        workouts: FakeWorkoutsRepository,
        scope: CoroutineScope,
        prefs: InMemoryWorkoutPreferencesStore,
    ) = ActiveWorkoutState(
        workouts = workouts,
        bootCount = 1,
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
}
