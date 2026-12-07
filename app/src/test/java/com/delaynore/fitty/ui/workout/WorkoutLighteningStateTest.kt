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
import com.delaynore.fitty.domain.LightWeekHint
import com.delaynore.fitty.domain.NoopWorkoutTimerStore
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.WeekVariant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutLighteningStateTest {

    @Test
    fun fewerSetsReducesPlannedSetsAndDefaultRowsWithoutAlteringLoggedSets() = runBlocking {
        val template = WorkoutSession(
            summary = WorkoutSummary(
                id = 0,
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
                    type = ExerciseType.WEIGHT_AND_REPS,
                ),
                WorkoutExercise(
                    id = 2L,
                    name = "Становая тяга",
                    sets = emptyList(),
                    recommendedSets = 1,
                    goal = ExerciseGoal.Repetitions(5),
                    type = ExerciseType.WEIGHT_AND_REPS,
                ),
                WorkoutExercise(
                    id = 3L,
                    name = "Подтягивания",
                    sets = emptyList(),
                    recommendedSets = null,
                    goal = ExerciseGoal.Repetitions(10),
                    type = ExerciseType.REPS,
                ),
            ),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to template))
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newActiveWorkoutState(workouts, scope)
            state.open(sessionId)

            val firstExercise = state.uiState.value.session!!.exercises[0]
            state.changeDraft(firstExercise, 1, SetInputField.Weight, "80")
            state.changeDraft(firstExercise, 1, SetInputField.Measure, "10")
            state.logSet(sessionId, firstExercise, 1)

            state.setLighteningMode(sessionId, SessionLighteningMode.FEWER_SETS)

            val ui = state.uiState.value
            assertEquals(SessionLighteningMode.FEWER_SETS, ui.activeLighteningMode)
            assertTrue(ui.showLightenedLamp)
            assertFalse(ui.isSessionLightened)

            val bench = ui.session!!.exercises[0]
            assertEquals(listOf(SetResult.WeightAndReps(80.0, 10)), bench.sets.map { it.result })
            assertEquals(2, ui.effectivePlannedSets(bench))
            assertEquals(ExerciseGoal.Repetitions(8, 12), ui.effectiveGoal(bench))
            assertEquals(2, ui.effectiveDefaultRowCount(bench))
            assertNull(ui.effectiveTarget(bench).hint)

            val deadlift = ui.session.exercises[1]
            assertEquals(1, ui.effectivePlannedSets(deadlift))
            assertEquals(LightWeekHint.EASIER_BY_FEEL, ui.effectiveTarget(deadlift).hint)

            val pullups = ui.session.exercises[2]
            assertNull(ui.effectivePlannedSets(pullups))
            assertEquals(3, ui.effectiveDefaultRowCount(pullups))

            state.setLighteningMode(sessionId, null)
            val reverted = state.uiState.value
            assertNull(reverted.activeLighteningMode)
            assertEquals(3, reverted.effectivePlannedSets(reverted.session!!.exercises[0]))
            assertEquals(4, reverted.effectiveDefaultRowCount(reverted.session.exercises[2]))
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun easierSetsUpdatesFirstSetSuggestionsAndDurationTargetsWhilePreservingManualOverride() = runBlocking {
        val template = WorkoutSession(
            summary = WorkoutSummary(
                id = 0,
                programName = "Силовая",
                dayName = "День А",
                finishedAtMillis = null,
                programId = 1L,
                trainingDayId = 10L,
                weekVariant = WeekVariant.LIGHT,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Жим штанги",
                    sets = emptyList(),
                    recommendedSets = 3,
                    goal = ExerciseGoal.Repetitions(6, 10),
                    type = ExerciseType.WEIGHT_AND_REPS,
                    progressionEnabled = false,
                ),
                WorkoutExercise(
                    id = 2L,
                    name = "Гантели без цели",
                    sets = emptyList(),
                    recommendedSets = 3,
                    goal = null,
                    type = ExerciseType.WEIGHT_AND_REPS,
                    progressionEnabled = false,
                ),
                WorkoutExercise(
                    id = 3L,
                    name = "Планка",
                    sets = emptyList(),
                    recommendedSets = 3,
                    goal = ExerciseGoal.Duration(60),
                    type = ExerciseType.DURATION,
                    progressionEnabled = false,
                ),
                WorkoutExercise(
                    id = 4L,
                    name = "Вис без цели",
                    sets = emptyList(),
                    recommendedSets = 2,
                    goal = null,
                    type = ExerciseType.DURATION,
                    progressionEnabled = false,
                ),
            ),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to template))
        // Seed completed normal LIGHT workout for first-set suggestions
        val pastId = requireNotNull(workouts.startWorkout(10L))
        val pastSession = workouts.observeWorkout(pastId).first()!!
        workouts.logSet(pastId, pastSession.exercises[0], LoggedSet(1, SetResult.WeightAndReps(70.0, 10)))
        workouts.logSet(pastId, pastSession.exercises[1], LoggedSet(1, SetResult.WeightAndReps(20.0, 12)))
        workouts.logSet(pastId, pastSession.exercises[3], LoggedSet(1, SetResult.Duration(45)))
        workouts.finishWorkout(pastId)

        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newActiveWorkoutState(workouts, scope)
            state.open(sessionId)

            val initial = state.uiState.value
            val benchInitial = initial.session!!.exercises[0]
            assertEquals("70", initial.suggestionFor(benchInitial, 1)?.weight)
            assertEquals("10", initial.suggestionFor(benchInitial, 1)?.measure)
            assertEquals(60, initial.sessionDurationTargetFor(initial.session.exercises[2]))
            assertNull(initial.sessionDurationTargetFor(initial.session.exercises[3]))

            // Enable EASIER_SETS on top of planned LIGHT week + progressionEnabled = false
            state.setLighteningMode(sessionId, SessionLighteningMode.EASIER_SETS)
            val eased = state.uiState.value
            val bench = eased.session!!.exercises[0]
            assertEquals(ExerciseGoal.Repetitions(4, 8), eased.effectiveGoal(bench))
            assertEquals("70", eased.suggestionFor(bench, 1)?.weight)
            assertEquals("8", eased.suggestionFor(bench, 1)?.measure)

            val unsetBench = eased.session.exercises[1]
            assertEquals(ExerciseGoal.Repetitions(10), eased.effectiveGoal(unsetBench))
            assertEquals("20", eased.suggestionFor(unsetBench, 1)?.weight)
            assertEquals("10", eased.suggestionFor(unsetBench, 1)?.measure)

            val plank = eased.session.exercises[2]
            assertEquals(50, eased.sessionDurationTargetFor(plank))
            val unsetHang = eased.session.exercises[3]
            assertEquals(35, eased.sessionDurationTargetFor(unsetHang))

            // Manual duration override survives mode switch
            state.stepSessionDurationTarget(plank, +1) // 50 + 5 = 55
            assertEquals(55, state.uiState.value.sessionDurationTargetFor(plank))
            state.setLighteningMode(sessionId, null)
            assertEquals(55, state.uiState.value.sessionDurationTargetFor(plank))
            assertNull(state.uiState.value.sessionDurationTargetFor(unsetHang))

            // FEWER_SETS preserves normal first-set suggestion
            state.setLighteningMode(sessionId, SessionLighteningMode.FEWER_SETS)
            val fewer = state.uiState.value
            assertEquals("70", fewer.suggestionFor(fewer.session!!.exercises[0], 1)?.weight)
            assertEquals("10", fewer.suggestionFor(fewer.session.exercises[0], 1)?.measure)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun deferredIsLightenedStaysFalseIfRevertedBeforeLoggingAndPersistsAcrossRestartAfterLogging() = runBlocking {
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
                    type = ExerciseType.WEIGHT_AND_REPS,
                ),
            ),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to template))

        // Session 1: toggle on, revert before logging -> finishes as normal (isLightened = false)
        val s1 = requireNotNull(workouts.startWorkout(10L))
        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state1 = newActiveWorkoutState(workouts, scope1)
            state1.open(s1)
            state1.setLighteningMode(s1, SessionLighteningMode.FEWER_SETS)
            state1.setLighteningMode(s1, null)

            val ex = state1.uiState.value.session!!.exercises[0]
            state1.changeDraft(ex, 1, SetInputField.Weight, "80")
            state1.changeDraft(ex, 1, SetInputField.Measure, "10")
            state1.logSet(s1, ex, 1)
            state1.finish(s1)

            val saved1 = workouts.observeWorkout(s1).first()!!
            assertFalse(saved1.summary.isLightened)
        } finally {
            scope1.cancel()
        }

        // Session 2: log set while lightened -> survives restart -> revert mode -> still isLightened = true on finish
        val s2 = requireNotNull(workouts.startWorkout(10L))
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state2 = newActiveWorkoutState(workouts, scope2)
            state2.open(s2)
            state2.setLighteningMode(s2, SessionLighteningMode.EASIER_SETS)

            val ex = state2.uiState.value.session!!.exercises[0]
            state2.changeDraft(ex, 1, SetInputField.Weight, "80")
            state2.changeDraft(ex, 1, SetInputField.Measure, "8")
            state2.logSet(s2, ex, 1)
            assertTrue(state2.uiState.value.isSessionLightened)
        } finally {
            scope2.cancel()
        }

        // Simulate restart with fresh ActiveWorkoutState
        val scope3 = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val restarted = newActiveWorkoutState(workouts, scope3)
            restarted.open(s2)
            assertEquals(SessionLighteningMode.EASIER_SETS, restarted.uiState.value.activeLighteningMode)
            assertTrue(restarted.uiState.value.isSessionLightened)
            assertTrue(restarted.uiState.value.showLightenedLamp)

            // Turn lightening back off — lamp stays because session already has a lightened set
            restarted.setLighteningMode(s2, null)
            assertNull(restarted.uiState.value.activeLighteningMode)
            assertTrue(restarted.uiState.value.isSessionLightened)
            assertTrue(restarted.uiState.value.showLightenedLamp)

            restarted.finish(s2)
            val saved2 = workouts.observeWorkout(s2).first()!!
            assertTrue(saved2.summary.isLightened)
        } finally {
            scope3.cancel()
        }
    }

    private fun newActiveWorkoutState(
        workouts: FakeWorkoutsRepository,
        scope: CoroutineScope,
    ): ActiveWorkoutState = ActiveWorkoutState(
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
        preferencesStore = InMemoryWorkoutPreferencesStore(),
    )
}
