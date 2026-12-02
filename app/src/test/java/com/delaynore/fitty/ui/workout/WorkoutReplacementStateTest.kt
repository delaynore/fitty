package com.delaynore.fitty.ui.workout

import com.delaynore.fitty.data.exercises.BuiltInExercises
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.FakeExerciseCatalogRepository
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.NoopWorkoutTimerStore
import com.delaynore.fitty.domain.SetInput
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.ui.hasWeightField
import com.delaynore.fitty.ui.measureLabel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutReplacementStateTest {
    @Test
    fun choosingADifferentTypeClearsTheDraftAndChangesTheFields() = runTest {
        val bench = WorkoutExercise(1, "Bench press", emptyList(), catalogExerciseId = "barbell-bench-press")
        val day = WorkoutSession(WorkoutSummary(0, "Strength", "Day A", null), listOf(bench))
        val workouts = FakeWorkoutsRepository(mapOf(1L to day))
        val catalog = FakeExerciseCatalogRepository().apply { allExercises.value = BuiltInExercises.all }
        val active = ActiveWorkoutState(
            workouts, -1, { testScheduler.currentTime }, NoTimerSignals, catalog, backgroundScope, NoopWorkoutTimerStore,
        )
        val id = requireNotNull(workouts.startWorkout(1L))
        active.open(id)
        runCurrent()
        active.changeDraft(bench, 1, SetInputField.Weight, "60")
        active.changeDraft(bench, 1, SetInputField.Measure, "8")
        assertEquals(SetInput(ExerciseType.WEIGHT_AND_REPS, "60", "8"), active.uiState.value.rows(bench.id).inputs[1])

        active.openReplacement()
        runCurrent()
        val recommendations = requireNotNull(active.uiState.value.replacement?.options)
        assertEquals(listOf("dumbbell-bench-press", "chest-press"), recommendations.similar.map { it.id })
        val pushup = recommendations.sameMuscle.first()
        assertEquals("push-up", pushup.id)

        active.replaceExercise(pushup)
        runCurrent()
        val state = active.uiState.value
        assertNull(state.replacement)
        assertTrue(state.rows(bench.id).inputs.isEmpty())
        val replacement = requireNotNull(state.session).exercises.single()
        assertEquals("push-up", replacement.catalogExerciseId)
        assertEquals(ExerciseType.REPS, replacement.type)
        assertFalse(replacement.type.hasWeightField)
        assertEquals("Повторения", replacement.type.measureLabel)
    }

    @Test
    fun replacingDurationExerciseClearsPendingRemovalsAndActiveSetTimer() = runTest {
        val plank = WorkoutExercise(1, "Планка", emptyList(), catalogExerciseId = "plank", type = ExerciseType.DURATION)
        val day = WorkoutSession(WorkoutSummary(0, "Core", "Day A", null), listOf(plank))
        val workouts = FakeWorkoutsRepository(mapOf(1L to day))
        val catalog = FakeExerciseCatalogRepository().apply { allExercises.value = BuiltInExercises.all }
        val active = ActiveWorkoutState(
            workouts, -1, { testScheduler.currentTime }, NoTimerSignals, catalog, backgroundScope, NoopWorkoutTimerStore,
        )
        val id = requireNotNull(workouts.startWorkout(1L))
        active.open(id)
        runCurrent()

        active.changeDraft(plank, 1, SetInputField.Measure, "45")
        active.deleteRow(id, plank, 1, 1, isRecorded = false)
        runCurrent()
        assertEquals(1, active.uiState.value.pendingRemovals.size)

        active.startSetTimer(id, plank.id, 2)
        assertTrue(active.uiState.value.setTimer != null)

        active.openReplacement()
        runCurrent()
        val replacement = CatalogExercise("side-plank", "Боковая планка", ExerciseType.DURATION)
        active.replaceExercise(replacement)
        runCurrent()

        assertNull(active.uiState.value.setTimer)
        assertTrue(active.uiState.value.pendingRemovals.isEmpty())
        assertTrue(active.uiState.value.rows(plank.id).inputs.isEmpty())
    }

    @Test
    fun directReplaceAndRevertClearOwnSetTimerDraftAndUndoWhileKeepingRestTimer() = runTest {
        val plank = WorkoutExercise(1, "Планка", emptyList(), catalogExerciseId = "plank", type = ExerciseType.DURATION)
        val sidePlank = CatalogExercise("side-plank", "Боковая планка", ExerciseType.DURATION)
        val day = WorkoutSession(WorkoutSummary(0, "Core", "Day A", null), listOf(plank))
        val workouts = FakeWorkoutsRepository(mapOf(1L to day))
        val signals = RecordingTimerSignals()
        val active = ActiveWorkoutState(
            workouts, -1, { testScheduler.currentTime }, signals, FakeExerciseCatalogRepository(), backgroundScope, NoopWorkoutTimerStore,
        )
        val id = requireNotNull(workouts.startWorkout(1L))
        active.open(id)
        runCurrent()

        active.startRestTimer()
        val restDeadline = requireNotNull(active.uiState.value.restDeadlineMillis)
        active.changeDraft(plank, 1, SetInputField.Measure, "45")
        active.deleteRow(id, plank, 1, 1, isRecorded = false)
        runCurrent()
        assertEquals(1, active.uiState.value.pendingRemovals.size)
        active.changeDraft(plank, 2, SetInputField.Measure, "30")
        active.startSetTimer(id, plank.id, 3)
        val firstToken = requireNotNull(active.uiState.value.setTimer?.token)

        active.replaceExercise(plank.id, sidePlank)
        runCurrent()

        assertNull(active.uiState.value.setTimer)
        assertEquals(listOf(firstToken), signals.cancelledTokens)
        assertTrue(active.uiState.value.pendingRemovals.isEmpty())
        assertTrue(active.uiState.value.rows(plank.id).inputs.isEmpty())
        assertNull(active.uiState.value.savedPosition)
        assertEquals(restDeadline, active.uiState.value.restDeadlineMillis)
        assertEquals(sidePlank.id, active.uiState.value.session?.exercises?.single()?.catalogExerciseId)

        // Start timer, enter draft, delete empty row on replaced exercise, then revert.
        val replaced = requireNotNull(active.uiState.value.session).exercises.single()
        active.changeDraft(replaced, 1, SetInputField.Measure, "50")
        active.deleteRow(id, replaced, 1, 1, isRecorded = false)
        runCurrent()
        active.changeDraft(replaced, 2, SetInputField.Measure, "40")
        active.startSetTimer(id, replaced.id, 3)
        val secondToken = requireNotNull(active.uiState.value.setTimer?.token)

        active.revertExercise(replaced.id)
        runCurrent()

        assertNull(active.uiState.value.setTimer)
        assertEquals(listOf(firstToken, secondToken), signals.cancelledTokens)
        assertTrue(active.uiState.value.pendingRemovals.isEmpty())
        assertTrue(active.uiState.value.rows(plank.id).inputs.isEmpty())
        assertNull(active.uiState.value.savedPosition)
        assertEquals(restDeadline, active.uiState.value.restDeadlineMillis)
        val reverted = requireNotNull(active.uiState.value.session).exercises.single()
        assertEquals("plank", reverted.catalogExerciseId)
        assertNull(reverted.originalExercise)
    }

    @Test
    fun replacingCurrentExerciseDoesNotAffectSetTimerRunningOnAnotherExercise() = runTest {
        val plank = WorkoutExercise(1, "Планка", emptyList(), catalogExerciseId = "plank", type = ExerciseType.DURATION)
        val bench = WorkoutExercise(2, "Жим штанги", emptyList(), catalogExerciseId = "barbell-bench-press", type = ExerciseType.WEIGHT_AND_REPS)
        val pushup = CatalogExercise("push-up", "Отжимания", ExerciseType.REPS)
        val day = WorkoutSession(WorkoutSummary(0, "Full", "Day A", null), listOf(plank, bench))
        val workouts = FakeWorkoutsRepository(mapOf(1L to day))
        val signals = RecordingTimerSignals()
        val active = ActiveWorkoutState(
            workouts, -1, { testScheduler.currentTime }, signals, FakeExerciseCatalogRepository(), backgroundScope, NoopWorkoutTimerStore,
        )
        val id = requireNotNull(workouts.startWorkout(1L))
        active.open(id)
        runCurrent()

        // Start Exercise timer on plank (exercise 0), then switch to bench (exercise 1).
        active.startSetTimer(id, plank.id, 1)
        val plankTimer = requireNotNull(active.uiState.value.setTimer)
        active.startRestTimer()
        val restDeadline = requireNotNull(active.uiState.value.restDeadlineMillis)

        active.selectExercise(1)
        active.changeDraft(bench, 1, SetInputField.Weight, "60")
        active.replaceExercise(bench.id, pushup)
        runCurrent()

        assertEquals(plankTimer, active.uiState.value.setTimer)
        assertTrue(signals.cancelledTokens.isEmpty())
        assertEquals(restDeadline, active.uiState.value.restDeadlineMillis)
        assertTrue(active.uiState.value.rows(bench.id).inputs.isEmpty())
        assertEquals(pushup.id, active.uiState.value.session?.exercises?.get(1)?.catalogExerciseId)

        // Reverting bench also leaves plank's timer untouched.
        active.revertExercise(bench.id)
        runCurrent()

        assertNotNull(active.uiState.value.setTimer)
        assertEquals(plankTimer, active.uiState.value.setTimer)
        assertTrue(signals.cancelledTokens.isEmpty())
        assertEquals("barbell-bench-press", active.uiState.value.session?.exercises?.get(1)?.catalogExerciseId)
    }

    private class RecordingTimerSignals : SetTimerSignalScheduler {
        val cancelledTokens = mutableListOf<String>()
        override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
        override fun cancel(token: String) {
            cancelledTokens += token
        }
        override fun cancelWorkout(workoutId: Long) = Unit
    }

    private object NoTimerSignals : SetTimerSignalScheduler {
        override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
        override fun cancel(token: String) = Unit
        override fun cancelWorkout(workoutId: Long) = Unit
    }
}
