package com.delaynore.fitty.ui.workout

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
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutCancelInputStateTest {

    @Test
    fun cancelDraftClearsValuesAndErrorsAcrossAllExerciseTypesAndPreservesSuggestion() = runBlocking {
        val template = WorkoutSession(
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
                WorkoutExercise(1L, "Жим штанги", emptyList(), recommendedSets = 3, type = ExerciseType.WEIGHT_AND_REPS),
                WorkoutExercise(2L, "Подтягивания", emptyList(), recommendedSets = 3, type = ExerciseType.REPS),
                WorkoutExercise(3L, "Планка", emptyList(), recommendedSets = 3, goal = ExerciseGoal.Duration(60), type = ExerciseType.DURATION),
                WorkoutExercise(4L, "Прогулка фермера", emptyList(), recommendedSets = 3, type = ExerciseType.DISTANCE),
            ),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to template))
        val prevId = requireNotNull(workouts.startWorkout(10L))
        val prevExercises = workouts.observeWorkout(prevId).first()!!.exercises
        workouts.logSet(prevId, prevExercises[0], LoggedSet(1, SetResult.WeightAndReps(80.0, 8)))
        workouts.logSet(prevId, prevExercises[1], LoggedSet(1, SetResult.Reps(12)))
        workouts.logSet(prevId, prevExercises[2], LoggedSet(1, SetResult.Duration(60)))
        workouts.logSet(prevId, prevExercises[3], LoggedSet(1, SetResult.Distance(40.0)))
        workouts.finishWorkout(prevId)

        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newActiveWorkoutState(workouts, scope)
            state.open(sessionId)

            // 1. Weight and reps (including invalid input -> error)
            val weighted = state.uiState.value.session!!.exercises[0]
            state.changeDraft(weighted, 1, SetInputField.Weight, "-5")
            state.changeDraft(weighted, 1, SetInputField.Measure, "0")
            state.logSet(sessionId, weighted, 1)
            assertNotNull(state.uiState.value.rows(weighted.id).inputs[1]?.errors)
            state.clearDraftInput(weighted, 1)
            assertNull(state.uiState.value.rows(weighted.id).inputs[1])
            assertEquals(1L, state.uiState.value.rows(weighted.id).resetVersions[1])
            assertEquals("80", state.uiState.value.suggestionFor(weighted, 1)?.weight)
            assertEquals("8", state.uiState.value.suggestionFor(weighted, 1)?.measure)

            // 2. Reps
            state.selectExercise(1)
            val reps = state.uiState.value.session!!.exercises[1]
            state.changeDraft(reps, 1, SetInputField.Measure, "0")
            state.logSet(sessionId, reps, 1)
            assertNotNull(state.uiState.value.rows(reps.id).inputs[1]?.errors)
            state.clearDraftInput(reps, 1)
            assertNull(state.uiState.value.rows(reps.id).inputs[1])
            assertEquals("12", state.uiState.value.suggestionFor(reps, 1)?.measure)

            // 3. Duration
            state.selectExercise(2)
            val duration = state.uiState.value.session!!.exercises[2]
            state.changeDraft(duration, 1, SetInputField.Measure, "-5")
            state.logSet(sessionId, duration, 1)
            assertNotNull(state.uiState.value.rows(duration.id).inputs[1]?.errors)
            state.clearDraftInput(duration, 1)
            assertNull(state.uiState.value.rows(duration.id).inputs[1])

            // 4. Distance
            state.selectExercise(3)
            val distance = state.uiState.value.session!!.exercises[3]
            state.changeDraft(distance, 1, SetInputField.Measure, "0")
            state.logSet(sessionId, distance, 1)
            assertNotNull(state.uiState.value.rows(distance.id).inputs[1]?.errors)
            state.clearDraftInput(distance, 1)
            assertNull(state.uiState.value.rows(distance.id).inputs[1])
            assertEquals("40", state.uiState.value.suggestionFor(distance, 1)?.measure)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun cancelLoggedSecondSetReturnsRowToInputWithFirstSetSuggestionAndPreservesThird() = runBlocking {
        val template = WorkoutSession(
            summary = WorkoutSummary(0L, "Силовая", "День А", null, 1L, 10L),
            exercises = listOf(
                WorkoutExercise(1L, "Жим штанги", emptyList(), recommendedSets = 3, type = ExerciseType.WEIGHT_AND_REPS),
            ),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to template))
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newActiveWorkoutState(
                workouts = workouts,
                scope = scope,
                preferences = WorkoutPreferences(restAutoStart = false),
            )
            state.open(sessionId)

            val ex0 = state.uiState.value.session!!.exercises.single()
            state.changeDraft(ex0, 1, SetInputField.Weight, "60")
            state.changeDraft(ex0, 1, SetInputField.Measure, "10")
            state.logSet(sessionId, ex0, 1)

            val ex1 = state.uiState.value.session!!.exercises.single()
            state.changeDraft(ex1, 2, SetInputField.Weight, "65")
            state.changeDraft(ex1, 2, SetInputField.Measure, "8")
            state.logSet(sessionId, ex1, 2)

            val ex2 = state.uiState.value.session!!.exercises.single()
            state.changeDraft(ex2, 3, SetInputField.Weight, "70")
            state.changeDraft(ex2, 3, SetInputField.Measure, "6")
            state.logSet(sessionId, ex2, 3)

            val ex3 = state.uiState.value.session!!.exercises.single()
            val set2 = ex3.sets.first { it.position == 2 }
            state.openSetEditor(ex3, number = 2, set = set2)
            assertNotNull(state.uiState.value.editingSet)

            state.clearLoggedSet(sessionId, ex3, position = 2)

            assertNull(state.uiState.value.editingSet)
            val afterClear = state.uiState.value.session!!.exercises.single()
            assertEquals(listOf(1, 3), afterClear.sets.map { it.position })
            assertTrue(afterClear.removedPositions.isEmpty())
            assertEquals(SetResult.WeightAndReps(70.0, 6), afterClear.sets.first { it.position == 3 }.result)

            val suggestionFor2 = state.uiState.value.suggestionFor(afterClear, 2)
            assertEquals("60", suggestionFor2?.weight)
            assertEquals("10", suggestionFor2?.measure)

            // Re-logging into position 2 replaces the result in the same row
            state.changeDraft(afterClear, 2, SetInputField.Weight, "62.5")
            state.changeDraft(afterClear, 2, SetInputField.Measure, "9")
            state.logSet(sessionId, afterClear, 2)

            val afterRelog = state.uiState.value.session!!.exercises.single()
            assertEquals(listOf(1, 2, 3), afterRelog.sets.map { it.position }.sorted())
            assertEquals(SetResult.WeightAndReps(62.5, 9), afterRelog.sets.first { it.position == 2 }.result)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun cancelFirstLoggedSetUsesFirstSetSuggestionSourceAndExcludesClearedAndSubsequentSets() = runBlocking {
        val template = WorkoutSession(
            summary = WorkoutSummary(0L, "Силовая", "День А", null, 1L, 10L),
            exercises = listOf(
                WorkoutExercise(1L, "Жим штанги", emptyList(), recommendedSets = 3, type = ExerciseType.WEIGHT_AND_REPS),
            ),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to template))
        val prevId = requireNotNull(workouts.startWorkout(10L))
        val prevEx = workouts.observeWorkout(prevId).first()!!.exercises.single()
        workouts.logSet(prevId, prevEx, LoggedSet(1, SetResult.WeightAndReps(50.0, 12)))
        workouts.finishWorkout(prevId)

        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newActiveWorkoutState(
                workouts = workouts,
                scope = scope,
                preferences = WorkoutPreferences(restAutoStart = false),
            )
            state.open(sessionId)

            val ex0 = state.uiState.value.session!!.exercises.single()
            state.changeDraft(ex0, 1, SetInputField.Weight, "60")
            state.changeDraft(ex0, 1, SetInputField.Measure, "10")
            state.logSet(sessionId, ex0, 1)

            val ex1 = state.uiState.value.session!!.exercises.single()
            state.changeDraft(ex1, 2, SetInputField.Weight, "65")
            state.changeDraft(ex1, 2, SetInputField.Measure, "8")
            state.logSet(sessionId, ex1, 2)

            val ex2 = state.uiState.value.session!!.exercises.single()
            state.clearLoggedSet(sessionId, ex2, position = 1)

            val afterClear = state.uiState.value.session!!.exercises.single()
            assertEquals(listOf(2), afterClear.sets.map { it.position })
            assertTrue(afterClear.removedPositions.isEmpty())

            // Suggestion for row 1 must come from history (50x12), NOT cleared #1 (60x10) or subsequent #2 (65x8)
            val suggestionFor1 = state.uiState.value.suggestionFor(afterClear, 1)
            assertEquals("50", suggestionFor1?.weight)
            assertEquals("12", suggestionFor1?.measure)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun cancelDurationSetLoggedByTimerAndCancelOtherRowWhileTimerRuns() = runBlocking {
        val template = WorkoutSession(
            summary = WorkoutSummary(0L, "Силовая", "День А", null, 1L, 10L),
            exercises = listOf(
                WorkoutExercise(1L, "Планка", emptyList(), recommendedSets = 3, goal = ExerciseGoal.Duration(60), type = ExerciseType.DURATION),
            ),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to template))
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        var now = 10_000L
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newActiveWorkoutState(
                workouts = workouts,
                scope = scope,
                clock = { now },
                preferences = WorkoutPreferences(restAutoStart = false),
            )
            state.open(sessionId)

            // Log set 1 via exercise timer
            state.startSetTimer(sessionId, exerciseId = 1L, position = 1)
            val token1 = requireNotNull(state.uiState.value.setTimer?.token)
            now += 30_000L
            state.stopSetTimer(token1)
            assertEquals(listOf(LoggedSet(1, SetResult.Duration(30), id = 1L)), state.uiState.value.session!!.exercises.single().sets)

            // Start timer on set 2, then cancel logged set 1 while timer on set 2 is running
            state.startSetTimer(sessionId, exerciseId = 1L, position = 2)
            val token2 = requireNotNull(state.uiState.value.setTimer?.token)
            val exBeforeClear = state.uiState.value.session!!.exercises.single()
            state.clearLoggedSet(sessionId, exBeforeClear, position = 1)

            // Timer on set 2 must keep running
            assertEquals(token2, state.uiState.value.setTimer?.token)
            assertEquals(2, state.uiState.value.setTimer?.position)

            // Stopping timer logs into original position 2
            now += 45_000L
            state.stopSetTimer(token2)
            val afterStop = state.uiState.value.session!!.exercises.single()
            assertEquals(listOf(2), afterStop.sets.map { it.position })
            assertEquals(SetResult.Duration(45), afterStop.sets.single().result)

            // Position 1 is open for manual entry
            state.changeDraft(afterStop, 1, SetInputField.Measure, "35")
            state.logSet(sessionId, afterStop, 1)
            val afterManual = state.uiState.value.session!!.exercises.single()
            assertEquals(setOf(1, 2), afterManual.sets.map { it.position }.toSet())
            assertEquals(SetResult.Duration(35), afterManual.sets.first { it.position == 1 }.result)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun cancelInputPreservesRestTimerDeadlineAndOwner() = runBlocking {
        val template = WorkoutSession(
            summary = WorkoutSummary(0L, "Силовая", "День А", null, 1L, 10L),
            exercises = listOf(
                WorkoutExercise(1L, "Жим штанги", emptyList(), recommendedSets = 3, type = ExerciseType.WEIGHT_AND_REPS),
            ),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to template))
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        var now = 10_000L
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newActiveWorkoutState(
                workouts = workouts,
                scope = scope,
                clock = { now },
                preferences = WorkoutPreferences(restDefaultSeconds = 90, restAutoStart = true),
            )
            state.open(sessionId)

            val ex0 = state.uiState.value.session!!.exercises.single()
            state.changeDraft(ex0, 1, SetInputField.Weight, "60")
            state.changeDraft(ex0, 1, SetInputField.Measure, "10")
            state.logSet(sessionId, ex0, 1)

            val deadlineAfterLog = requireNotNull(state.uiState.value.restDeadlineMillis)
            assertEquals(1L, state.uiState.value.restOwnerExerciseId)

            // Cancel draft in row 2 during rest
            now += 5_000L
            val ex1 = state.uiState.value.session!!.exercises.single()
            state.changeDraft(ex1, 2, SetInputField.Weight, "65")
            state.clearDraftInput(ex1, 2)
            assertEquals(deadlineAfterLog, state.uiState.value.restDeadlineMillis)
            assertEquals(1L, state.uiState.value.restOwnerExerciseId)

            // Cancel logged set 1 during rest
            state.clearLoggedSet(sessionId, ex1, 1)
            assertEquals(deadlineAfterLog, state.uiState.value.restDeadlineMillis)
            assertEquals(1L, state.uiState.value.restOwnerExerciseId)

            // Re-logging during rest follows normal two-tap soft guard
            val ex2 = state.uiState.value.session!!.exercises.single()
            state.changeDraft(ex2, 1, SetInputField.Weight, "62.5")
            state.changeDraft(ex2, 1, SetInputField.Measure, "10")
            state.logSet(sessionId, ex2, 1)
            assertNotNull(state.uiState.value.restGuardArmed)
            assertTrue(state.uiState.value.session!!.exercises.single().sets.isEmpty())

            // Second tap confirms and restarts rest timer
            now += 1_000L
            state.logSet(sessionId, ex2, 1)
            assertEquals(1, state.uiState.value.session!!.exercises.single().sets.size)
            assertEquals(now + 90_000L, state.uiState.value.restDeadlineMillis)
        } finally {
            scope.cancel()
        }
    }

    private fun newActiveWorkoutState(
        workouts: FakeWorkoutsRepository,
        scope: CoroutineScope,
        clock: () -> Long = { 10_000L },
        preferences: WorkoutPreferences = WorkoutPreferences(),
    ): ActiveWorkoutState = ActiveWorkoutState(
        workouts = workouts,
        bootCount = 1,
        timerClock = clock,
        setTimerSignals = object : SetTimerSignalScheduler {
            override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
            override fun cancel(token: String) = Unit
            override fun cancelWorkout(workoutId: Long) = Unit
        },
        scope = scope,
        timerStore = NoopWorkoutTimerStore,
        preferencesStore = InMemoryWorkoutPreferencesStore(preferences),
    )
}
