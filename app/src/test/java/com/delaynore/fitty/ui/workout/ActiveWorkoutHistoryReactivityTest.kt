package com.delaynore.fitty.ui.workout

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.DistanceUnit
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.NoopWorkoutTimerStore
import com.delaynore.fitty.domain.ProgressionDirection
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.ui.analytics.AnalyticsWeekSelection
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutHistoryReactivityTest {

    @Test
    fun editingCompletedSetRecomputesUntouchedSuggestionsAndProgressionWithoutTouchingLoggedSetsOrDrafts() = runTest {
        val workouts = FakeWorkoutsRepository(mapOf(10L to dayTemplate()))

        // Seed completed workout: bench 3x10@60, row 3x10@70 (no progression prompt yet).
        val completedId = requireNotNull(workouts.startWorkout(10L))
        val completedExercises = requireNotNull(workouts.observeWorkout(completedId).first()).exercises
        repeat(3) { index ->
            assertTrue(workouts.logSet(completedId, completedExercises[0], LoggedSet(index + 1, SetResult.WeightAndReps(60.0, 10))))
            assertTrue(workouts.logSet(completedId, completedExercises[1], LoggedSet(index + 1, SetResult.WeightAndReps(70.0, 10))))
        }
        assertTrue(workouts.finishWorkout(completedId))
        val finishedWorkout = requireNotNull(workouts.observeWorkout(completedId).first())
        val finishedRowSets = finishedWorkout.exercises[1].sets

        // Start active workout: log set 1 + type draft on row 2 for bench (Exercise A); leave row (Exercise B) untouched.
        val activeId = requireNotNull(workouts.startWorkout(10L))
        val active = ActiveWorkoutState(
            workouts = workouts,
            bootCount = 1,
            timerClock = { testScheduler.currentTime },
            setTimerSignals = NoTimerSignals,
            scope = backgroundScope,
            timerStore = NoopWorkoutTimerStore,
            preferencesStore = InMemoryWorkoutPreferencesStore(WorkoutPreferences(loadPromptsEnabled = true)),
        )
        active.open(activeId)
        runCurrent()

        val initial = active.uiState.value
        val bench = requireNotNull(initial.session).exercises[0]
        val row = initial.session.exercises[1]
        assertEquals("70" to "10", initial.suggestionFor(row, 1)?.let { it.weight to it.measure })
        assertNull(initial.activeProgressionPrompt(row))

        active.changeDraft(bench, 1, SetInputField.Weight, "62,5")
        active.changeDraft(bench, 1, SetInputField.Measure, "9")
        active.logSet(activeId, bench, 1)
        runCurrent()
        val benchAfterLog = requireNotNull(active.uiState.value.session).exercises[0]
        active.changeDraft(benchAfterLog, 2, SetInputField.Weight, "65")
        active.changeDraft(benchAfterLog, 2, SetInputField.Measure, "8")

        // Edit completed workout's row sets in History to 3x12@75 -> triggers INCREASE progression & updates suggestion.
        finishedRowSets.forEach { set ->
            assertTrue(workouts.updateCompletedSet(completedId, set.id, SetResult.WeightAndReps(75.0, 12)))
        }
        runCurrent()

        val updated = active.uiState.value
        val updatedBench = requireNotNull(updated.session).exercises[0]
        val updatedRow = updated.session.exercises[1]

        // Exercise B (untouched) immediately reflects updated suggestion and INCREASE progression prompt.
        assertEquals("75" to "12", updated.suggestionFor(updatedRow, 1)?.let { it.weight to it.measure })
        assertEquals(ProgressionDirection.INCREASE, updated.activeProgressionPrompt(updatedRow)?.direction)
        assertFalse(updated.canCalibrate(updatedRow))

        // Exercise A keeps its logged set and typed draft untouched.
        assertEquals(listOf(SetResult.WeightAndReps(62.5, 9)), updatedBench.sets.map { it.result })
        assertEquals("65", updated.rows(updatedBench.id).inputs[2]?.weight)
        assertEquals("8", updated.rows(updatedBench.id).inputs[2]?.measure)
    }

    @Test
    fun deletingLastNormalWorkoutClearsSuggestionAndPromptAndEnablesCalibrationForUntouchedWeightExercise() = runTest {
        val workouts = FakeWorkoutsRepository(mapOf(10L to dayTemplate()))

        // Seed completed workout with bench 3x12@60 (INCREASE) and row 1x10@70.
        val completedId = requireNotNull(workouts.startWorkout(10L))
        val completedExercises = requireNotNull(workouts.observeWorkout(completedId).first()).exercises
        repeat(3) { index ->
            assertTrue(workouts.logSet(completedId, completedExercises[0], LoggedSet(index + 1, SetResult.WeightAndReps(60.0, 12))))
        }
        assertTrue(workouts.logSet(completedId, completedExercises[1], LoggedSet(1, SetResult.WeightAndReps(70.0, 10))))
        assertTrue(workouts.finishWorkout(completedId))

        // Start active workout; both exercises untouched initially.
        val activeId = requireNotNull(workouts.startWorkout(10L))
        val active = ActiveWorkoutState(
            workouts = workouts,
            bootCount = 1,
            timerClock = { testScheduler.currentTime },
            setTimerSignals = NoTimerSignals,
            scope = backgroundScope,
            timerStore = NoopWorkoutTimerStore,
            preferencesStore = InMemoryWorkoutPreferencesStore(WorkoutPreferences(loadPromptsEnabled = true)),
        )
        active.open(activeId)
        runCurrent()

        val initial = active.uiState.value
        val bench = requireNotNull(initial.session).exercises[0]
        val row = initial.session.exercises[1]
        assertEquals("60" to "12", initial.suggestionFor(bench, 1)?.let { it.weight to it.measure })
        assertEquals(ProgressionDirection.INCREASE, initial.activeProgressionPrompt(bench)?.direction)
        assertFalse(initial.canCalibrate(bench))
        assertFalse(initial.canCalibrate(row))

        // Log set 1 on bench so bench is touched; leave row untouched.
        active.logSet(activeId, bench, 1)
        runCurrent()

        // Delete the sole set of row in the completed workout -> row loses normal history immediately.
        val completedRowSetId = requireNotNull(workouts.observeWorkout(completedId).first()).exercises[1].sets.single().id
        assertTrue(workouts.deleteCompletedSet(completedId, completedRowSetId))
        runCurrent()

        val afterSetDelete = active.uiState.value
        val rowAfterSetDelete = requireNotNull(afterSetDelete.session).exercises[1]
        assertNull(afterSetDelete.suggestionFor(rowAfterSetDelete, 1))
        assertNull(afterSetDelete.activeProgressionPrompt(rowAfterSetDelete))
        assertTrue(afterSetDelete.canCalibrate(rowAfterSetDelete))
        // Touched bench keeps its logged set and stays ineligible for calibration.
        val benchAfterSetDelete = afterSetDelete.session.exercises[0]
        assertEquals(listOf(SetResult.WeightAndReps(60.0, 12)), benchAfterSetDelete.sets.map { it.result })
        assertFalse(afterSetDelete.canCalibrate(benchAfterSetDelete))

        // Delete the entire completed workout -> bench still keeps its logged set, row remains calibratable.
        assertTrue(workouts.deleteCompletedWorkout(completedId))
        runCurrent()

        val afterWorkoutDelete = active.uiState.value
        assertEquals(listOf(SetResult.WeightAndReps(60.0, 12)), requireNotNull(afterWorkoutDelete.session).exercises[0].sets.map { it.result })
        assertTrue(afterWorkoutDelete.canCalibrate(afterWorkoutDelete.session.exercises[1]))
    }

    @Test
    fun deletingEntireLastNormalWorkoutEnablesCalibrationForUntouchedExerciseWithIncreasePrompt() = runTest {
        val workouts = FakeWorkoutsRepository(mapOf(10L to dayTemplate()))

        val completedId = requireNotNull(workouts.startWorkout(10L))
        val completedExercises = requireNotNull(workouts.observeWorkout(completedId).first()).exercises
        repeat(3) { index ->
            assertTrue(workouts.logSet(completedId, completedExercises[0], LoggedSet(index + 1, SetResult.WeightAndReps(60.0, 12))))
        }
        assertTrue(workouts.finishWorkout(completedId))

        val activeId = requireNotNull(workouts.startWorkout(10L))
        val active = ActiveWorkoutState(
            workouts = workouts,
            bootCount = 1,
            timerClock = { testScheduler.currentTime },
            setTimerSignals = NoTimerSignals,
            scope = backgroundScope,
            timerStore = NoopWorkoutTimerStore,
            preferencesStore = InMemoryWorkoutPreferencesStore(WorkoutPreferences(loadPromptsEnabled = true)),
        )
        active.open(activeId)
        runCurrent()

        val bench = requireNotNull(active.uiState.value.session).exercises[0]
        assertNotNull(active.uiState.value.suggestionFor(bench, 1))
        assertEquals(ProgressionDirection.INCREASE, active.uiState.value.activeProgressionPrompt(bench)?.direction)
        assertFalse(active.uiState.value.canCalibrate(bench))

        assertTrue(workouts.deleteCompletedWorkout(completedId))
        runCurrent()

        val updated = active.uiState.value
        val updatedBench = requireNotNull(updated.session).exercises[0]
        assertNull(updated.suggestionFor(updatedBench, 1))
        assertNull(updated.activeProgressionPrompt(updatedBench))
        assertTrue(updated.canCalibrate(updatedBench))
    }

    @Test
    fun restoringCompletedHistoryDismissesCalibrationAndBringsBackSuggestion() = runTest {
        val workouts = FakeWorkoutsRepository(mapOf(10L to dayTemplate()))

        // Completed workout has bench (1 set) and row (1 set).
        val completedId = requireNotNull(workouts.startWorkout(10L))
        val completedExercises = requireNotNull(workouts.observeWorkout(completedId).first()).exercises
        assertTrue(workouts.logSet(completedId, completedExercises[0], LoggedSet(1, SetResult.WeightAndReps(60.0, 10))))
        assertTrue(workouts.logSet(completedId, completedExercises[1], LoggedSet(1, SetResult.WeightAndReps(70.0, 10))))
        assertTrue(workouts.finishWorkout(completedId))
        val rowSet = requireNotNull(workouts.observeWorkout(completedId).first()).exercises[1].sets.single()

        // Start active workout; remove row's sole completed set so row has no normal history.
        val activeId = requireNotNull(workouts.startWorkout(10L))
        val active = ActiveWorkoutState(
            workouts = workouts,
            bootCount = 1,
            timerClock = { testScheduler.currentTime },
            setTimerSignals = NoTimerSignals,
            scope = backgroundScope,
            timerStore = NoopWorkoutTimerStore,
            preferencesStore = InMemoryWorkoutPreferencesStore(WorkoutPreferences(loadPromptsEnabled = true)),
        )
        active.open(activeId)
        runCurrent()

        val deletion = requireNotNull(workouts.deleteCompletedSetWithUndo(completedId, rowSet.id))
        runCurrent()

        val rowWithoutHistory = requireNotNull(active.uiState.value.session).exercises[1]
        assertTrue(active.uiState.value.canCalibrate(rowWithoutHistory))
        assertNull(active.uiState.value.suggestionFor(rowWithoutHistory, 1))

        // User opens calibration sheet for row.
        active.openCalibration(rowWithoutHistory)
        assertNotNull(active.uiState.value.calibration)

        assertTrue(workouts.restoreCompletedSet(deletion))
        runCurrent()

        val afterRestore = active.uiState.value
        val rowAfterRestore = requireNotNull(afterRestore.session).exercises[1]
        assertFalse(afterRestore.canCalibrate(rowAfterRestore))
        assertNull(afterRestore.calibration)
        assertEquals("70" to "10", afterRestore.suggestionFor(rowAfterRestore, 1)?.let { it.weight to it.measure })
    }

    @Test
    fun editingHistoryPreservesTheUnitOfAnActiveDistanceDraft() = runTest {
        val template = dayTemplate()
        val distance = template.exercises.first().copy(
            name = "Бег",
            goal = null,
            catalogExerciseId = "running",
            type = ExerciseType.DISTANCE,
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to template.copy(exercises = listOf(distance))))
        val completedId = requireNotNull(workouts.startWorkout(10L))
        val historicalExercise = requireNotNull(workouts.observeWorkout(completedId).first()).exercises.single()
        assertTrue(workouts.logSet(completedId, historicalExercise, LoggedSet(1, SetResult.Distance(1_000.0))))
        assertTrue(workouts.finishWorkout(completedId))
        val historicalSet = requireNotNull(workouts.observeWorkout(completedId).first()).exercises.single().sets.single()

        val activeId = requireNotNull(workouts.startWorkout(10L, activeLighteningMode = SessionLighteningMode.EASIER_SETS))
        val active = ActiveWorkoutState(
            workouts = workouts,
            bootCount = 1,
            timerClock = { testScheduler.currentTime },
            setTimerSignals = NoTimerSignals,
            scope = backgroundScope,
            timerStore = NoopWorkoutTimerStore,
            preferencesStore = InMemoryWorkoutPreferencesStore(WorkoutPreferences()),
        )
        active.open(activeId)
        runCurrent()
        val exercise = requireNotNull(active.uiState.value.session).exercises.single()
        assertEquals(DistanceUnit.METERS, active.uiState.value.distanceUnitFor(exercise))
        active.changeDraft(exercise, 1, SetInputField.Measure, "500")

        assertTrue(workouts.updateCompletedSet(completedId, historicalSet.id, SetResult.Distance(1_500.0)))
        runCurrent()
        assertEquals(DistanceUnit.METERS, active.uiState.value.distanceUnitFor(exercise))
        active.logSet(activeId, exercise, 1)
        runCurrent()
        assertEquals(SetResult.Distance(500.0), requireNotNull(active.uiState.value.session).exercises.single().sets.single().result)
    }

    @Test
    fun finishingWorkoutResetsAnalyticsWeekSelectionToCurrentWeek() = runTest {
        val workouts = FakeWorkoutsRepository(mapOf(10L to dayTemplate()))
        val weekSelection = AnalyticsWeekSelection()
        weekSelection.select(LocalDate.of(2026, 4, 6))
        assertEquals(LocalDate.of(2026, 4, 6), weekSelection.selectedWeekStart.value)

        val activeId = requireNotNull(workouts.startWorkout(10L))
        val active = ActiveWorkoutState(
            workouts = workouts,
            bootCount = 1,
            timerClock = { testScheduler.currentTime },
            setTimerSignals = NoTimerSignals,
            scope = backgroundScope,
            timerStore = NoopWorkoutTimerStore,
            preferencesStore = InMemoryWorkoutPreferencesStore(WorkoutPreferences()),
            onWorkoutFinished = weekSelection::resetToCurrent,
        )
        active.open(activeId)
        runCurrent()

        val bench = requireNotNull(active.uiState.value.session).exercises.first()
        active.changeDraft(bench, 1, SetInputField.Weight, "60")
        active.changeDraft(bench, 1, SetInputField.Measure, "10")
        active.logSet(activeId, bench, 1)
        runCurrent()

        active.finish(activeId)
        runCurrent()

        assertNull(weekSelection.selectedWeekStart.value)
    }

    private fun dayTemplate() = WorkoutSession(
        summary = WorkoutSummary(
            id = 0L,
            programName = "Силовая",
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

    private object NoTimerSignals : SetTimerSignalScheduler {
        override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
        override fun cancel(token: String) = Unit
        override fun cancelWorkout(workoutId: Long) = Unit
    }
}
