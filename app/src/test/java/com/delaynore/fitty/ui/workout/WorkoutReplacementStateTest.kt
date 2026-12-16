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
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.NoopWorkoutTimerStore
import com.delaynore.fitty.domain.SetInput
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.ui.hasWeightField
import com.delaynore.fitty.ui.measureLabel
import kotlinx.coroutines.CompletableDeferred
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
        val pushup = CatalogExercise("push-up", "Отжимания", ExerciseType.REPS)
        val day = WorkoutSession(WorkoutSummary(0, "Strength", "Day A", null), listOf(bench))
        val workouts = FakeWorkoutsRepository(mapOf(1L to day))
        val active = ActiveWorkoutState(
            workouts, -1, { testScheduler.currentTime }, NoTimerSignals, backgroundScope, NoopWorkoutTimerStore, InMemoryWorkoutPreferencesStore(),
        )
        val id = requireNotNull(workouts.startWorkout(1L))
        active.open(id)
        runCurrent()
        active.changeDraft(bench, 1, SetInputField.Weight, "60")
        active.changeDraft(bench, 1, SetInputField.Measure, "8")
        assertEquals(SetInput(ExerciseType.WEIGHT_AND_REPS, "60", "8"), active.uiState.value.rows(bench.id).inputs[1])

        active.replaceExercise(bench.id, pushup)
        runCurrent()
        val state = active.uiState.value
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
        val active = ActiveWorkoutState(
            workouts, -1, { testScheduler.currentTime }, NoTimerSignals, backgroundScope, NoopWorkoutTimerStore, InMemoryWorkoutPreferencesStore(),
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

        val replacement = CatalogExercise("side-plank", "Боковая планка", ExerciseType.DURATION)
        active.replaceExercise(plank.id, replacement)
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
            workouts, -1, { testScheduler.currentTime }, signals, backgroundScope, NoopWorkoutTimerStore, InMemoryWorkoutPreferencesStore(),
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

        active.replaceExercise(plank.id, sidePlank)
        runCurrent()

        assertTrue(active.uiState.value.pendingRemovals.isEmpty())
        assertTrue(active.uiState.value.rows(plank.id).inputs.isEmpty())
        assertNull(active.uiState.value.savedPosition)
        assertEquals(restDeadline, active.uiState.value.restDeadlineMillis)
        assertEquals(sidePlank.id, active.uiState.value.session?.exercises?.single()?.catalogExerciseId)

        // Start timer (which cancels rest timer per #131), enter draft, delete empty row on replaced exercise, then revert.
        val replaced = requireNotNull(active.uiState.value.session).exercises.single()
        active.changeDraft(replaced, 1, SetInputField.Measure, "50")
        active.deleteRow(id, replaced, 1, 1, isRecorded = false)
        runCurrent()
        active.changeDraft(replaced, 2, SetInputField.Measure, "40")
        active.startSetTimer(id, replaced.id, 3)
        val secondToken = requireNotNull(active.uiState.value.setTimer?.token)
        assertNull(active.uiState.value.restDeadlineMillis)

        active.revertExercise(replaced.id)
        runCurrent()

        assertNull(active.uiState.value.setTimer)
        assertEquals(listOf(secondToken), signals.cancelledTokens)
        assertTrue(active.uiState.value.pendingRemovals.isEmpty())
        assertTrue(active.uiState.value.rows(plank.id).inputs.isEmpty())
        assertNull(active.uiState.value.savedPosition)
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
            workouts, -1, { testScheduler.currentTime }, signals, backgroundScope, NoopWorkoutTimerStore, InMemoryWorkoutPreferencesStore(),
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

    @Test
    fun replacingAndRevertingInAlternatingWeekClearsStaleSuggestionAndLoadsSameVariantCrossDayHistory() = runTest {
        val bench = WorkoutExercise(1, "Жим штанги", emptyList(), catalogExerciseId = "barbell-bench")
        val dumbbellBench = WorkoutExercise(2, "Жим гантелей", emptyList(), catalogExerciseId = "dumbbell-bench")
        val day1 = WorkoutSession(
            WorkoutSummary(0, "Силовая", "День А", null, programId = 1L, trainingDayId = 10L, weekVariant = WeekVariant.LIGHT),
            listOf(bench),
        )
        val day2 = WorkoutSession(
            WorkoutSummary(0, "Силовая", "День Б", null, programId = 1L, trainingDayId = 20L, weekVariant = WeekVariant.LIGHT),
            listOf(dumbbellBench),
        )
        val fake = FakeWorkoutsRepository(mapOf(10L to day1, 20L to day2))

        // Seed completed LIGHT history on Day 1 (bench 60x10), Day 2 LIGHT (dumbbell 22x10), and Day 2 HEAVY (dumbbell 32x8).
        val pastDay1Light = requireNotNull(fake.startWorkout(10L, TrainingWeekVariant.LIGHT))
        fake.logSet(pastDay1Light, bench, LoggedSet(1, SetResult.WeightAndReps(60.0, 10)))
        fake.finishWorkout(pastDay1Light)

        val pastDay2Light = requireNotNull(fake.startWorkout(20L, TrainingWeekVariant.LIGHT))
        fake.logSet(pastDay2Light, dumbbellBench, LoggedSet(1, SetResult.WeightAndReps(22.0, 10)))
        fake.finishWorkout(pastDay2Light)

        val pastDay2Heavy = requireNotNull(fake.startWorkout(20L, TrainingWeekVariant.HEAVY))
        fake.logSet(pastDay2Heavy, dumbbellBench, LoggedSet(1, SetResult.WeightAndReps(32.0, 8)))
        fake.finishWorkout(pastDay2Heavy)

        var gate: CompletableDeferred<Unit>? = null
        val workouts = object : WorkoutsRepository by fake {
            override suspend fun firstSetSuggestions(sessionId: Long): Map<Long, SetResult> {
                gate?.await()
                return fake.firstSetSuggestions(sessionId)
            }
        }
        val active = ActiveWorkoutState(
            workouts, -1, { testScheduler.currentTime }, NoTimerSignals, backgroundScope, NoopWorkoutTimerStore, InMemoryWorkoutPreferencesStore(),
        )
        val activeId = requireNotNull(workouts.startWorkout(10L, TrainingWeekVariant.LIGHT))
        active.open(activeId)
        runCurrent()

        val initialExercise = requireNotNull(active.uiState.value.session).exercises.single()
        val initialSuggestion = requireNotNull(active.uiState.value.suggestionFor(initialExercise, 1))
        assertEquals("60" to "10", initialSuggestion.weight to initialSuggestion.measure)

        // Pause refreshFirstSetSuggestions mid-flight to verify no stale suggestion leaks after replacement.
        val replacementGate = CompletableDeferred<Unit>()
        gate = replacementGate
        active.replaceExercise(initialExercise.id, CatalogExercise("dumbbell-bench", "Жим гантелей", ExerciseType.WEIGHT_AND_REPS))
        runCurrent()

        val replacedMidFlight = requireNotNull(active.uiState.value.session).exercises.single()
        assertEquals("dumbbell-bench", replacedMidFlight.catalogExerciseId)
        assertNull(active.uiState.value.suggestionFor(replacedMidFlight, 1))

        replacementGate.complete(Unit)
        gate = null
        runCurrent()

        val replaced = requireNotNull(active.uiState.value.session).exercises.single()
        val replacedSuggestion = requireNotNull(active.uiState.value.suggestionFor(replaced, 1))
        assertEquals("22" to "10", replacedSuggestion.weight to replacedSuggestion.measure)

        // Reverting restores the original Day 1 LIGHT suggestion.
        active.revertExercise(replaced.id)
        runCurrent()
        val reverted = requireNotNull(active.uiState.value.session).exercises.single()
        assertEquals("barbell-bench", reverted.catalogExerciseId)
        val revertedSuggestion = requireNotNull(active.uiState.value.suggestionFor(reverted, 1))
        assertEquals("60" to "10", revertedSuggestion.weight to revertedSuggestion.measure)
    }

    @Test
    fun chainedVariantReplacementAToBToCRevertsToOriginalVariantAAndGoal() = runTest {
        val originalGoal = ExerciseGoal.Repetitions(repetitions = 8, maxRepetitions = 12)
        val variantA = WorkoutExercise(
            id = 1,
            name = "Жим лёжа",
            sets = emptyList(),
            catalogExerciseId = "bench",
            catalogVariantId = "bench:base",
            type = ExerciseType.WEIGHT_AND_REPS,
            recommendedSets = 4,
            goal = originalGoal,
        )
        val variantB = CatalogExercise(
            id = "bench",
            name = "Жим лёжа — С паузой",
            type = ExerciseType.WEIGHT_AND_REPS,
            variantId = "bench:pause",
        )
        val variantC = CatalogExercise(
            id = "push-up",
            name = "Отжимания",
            type = ExerciseType.REPS,
            variantId = "push-up:base",
        )
        val day = WorkoutSession(WorkoutSummary(0, "Strength", "Day A", null), listOf(variantA))
        val workouts = FakeWorkoutsRepository(mapOf(1L to day))
        val active = ActiveWorkoutState(
            workouts, -1, { testScheduler.currentTime }, NoTimerSignals, backgroundScope, NoopWorkoutTimerStore, InMemoryWorkoutPreferencesStore(),
        )
        val id = requireNotNull(workouts.startWorkout(1L))
        active.open(id)
        runCurrent()

        // A -> B (different variant of the SAME exercise, goal preserved)
        active.replaceExercise(variantA.id, variantB)
        runCurrent()
        val afterB = requireNotNull(active.uiState.value.session).exercises.single()
        assertEquals("bench", afterB.catalogExerciseId)
        assertEquals("bench:pause", afterB.catalogVariantId)
        assertEquals("Жим лёжа — С паузой", afterB.name)
        assertEquals(originalGoal, afterB.goal)
        assertEquals("bench:base", afterB.originalExercise?.catalogVariantId)

        // B -> C (WEIGHT_AND_REPS -> REPS, compatible goal preserved, original stays A)
        active.replaceExercise(variantA.id, variantC)
        runCurrent()
        val afterC = requireNotNull(active.uiState.value.session).exercises.single()
        assertEquals("push-up", afterC.catalogExerciseId)
        assertEquals("push-up:base", afterC.catalogVariantId)
        assertEquals(originalGoal, afterC.goal)
        assertEquals("bench:base", afterC.originalExercise?.catalogVariantId)
        assertEquals("Жим лёжа", afterC.originalExercise?.name)

        // Revert restores A, its snapshot name, and its original goal
        active.revertExercise(variantA.id)
        runCurrent()
        val reverted = requireNotNull(active.uiState.value.session).exercises.single()
        assertEquals("bench", reverted.catalogExerciseId)
        assertEquals("bench:base", reverted.catalogVariantId)
        assertEquals("Жим лёжа", reverted.name)
        assertEquals(ExerciseType.WEIGHT_AND_REPS, reverted.type)
        assertEquals(originalGoal, reverted.goal)
        assertNull(reverted.originalExercise)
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
