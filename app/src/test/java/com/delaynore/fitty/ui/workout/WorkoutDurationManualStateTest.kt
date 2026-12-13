package com.delaynore.fitty.ui.workout

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.NoopWorkoutTimerStore
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.WorkoutPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutDurationManualStateTest {

    @Test
    fun manualDurationLogsInOneTapWithoutActiveRest() = runBlocking {
        var now = 10_000L
        val template = durationTemplate()
        val workouts = FakeWorkoutsRepository(mapOf(10L to template))
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newState(workouts, scope, now = { now }, restAutoStart = false)
            state.open(sessionId)
            val exercise = state.uiState.value.session!!.exercises.single()

            state.changeDraft(exercise, 1, SetInputField.Measure, "65")
            state.logSet(sessionId, exercise, 1)

            val updated = state.uiState.value.session!!.exercises.single()
            assertEquals(1, updated.sets.size)
            assertEquals(1, updated.sets.single().position)
            assertEquals(SetResult.Duration(65), updated.sets.single().result)
            assertNull(state.uiState.value.restGuardArmed)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun manualDurationRequiresTwoTapsDuringActiveRestForSameExercise() = runBlocking {
        var now = 10_000L
        val template = durationTemplate()
        val workouts = FakeWorkoutsRepository(mapOf(10L to template))
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newState(workouts, scope, now = { now }, restAutoStart = true)
            state.open(sessionId)
            val exercise = state.uiState.value.session!!.exercises.single()

            // First set logs in one tap and auto-starts rest for this exercise.
            state.changeDraft(exercise, 1, SetInputField.Measure, "60")
            state.logSet(sessionId, exercise, 1)
            assertEquals(1, state.uiState.value.session!!.exercises.single().sets.size)
            assertEquals(exercise.id, state.uiState.value.restOwnerExerciseId)

            // Second set during active rest: first tap arms guard without logging.
            val exAfter1 = state.uiState.value.session!!.exercises.single()
            state.changeDraft(exAfter1, 2, SetInputField.Measure, "75")
            state.logSet(sessionId, exAfter1, 2)

            assertEquals(1, state.uiState.value.session!!.exercises.single().sets.size)
            assertNotNull(state.uiState.value.restGuardArmed)
            assertEquals(2, state.uiState.value.restGuardArmed?.position)

            // Second tap within armed window logs the set.
            now += 1_000L
            state.logSet(sessionId, exAfter1, 2)

            val exAfter2 = state.uiState.value.session!!.exercises.single()
            assertEquals(2, exAfter2.sets.size)
            assertEquals(SetResult.Duration(75), exAfter2.sets.last().result)
            assertNull(state.uiState.value.restGuardArmed)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun manualDurationRequiresFreshConfirmationAfterGuardWindowExpires() = runBlocking {
        var now = 10_000L
        val template = durationTemplate()
        val workouts = FakeWorkoutsRepository(mapOf(10L to template))
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newState(workouts, scope, now = { now }, restAutoStart = true)
            state.open(sessionId)
            val exercise = state.uiState.value.session!!.exercises.single()

            state.changeDraft(exercise, 1, SetInputField.Measure, "60")
            state.logSet(sessionId, exercise, 1)

            val exAfter1 = state.uiState.value.session!!.exercises.single()
            state.changeDraft(exAfter1, 2, SetInputField.Measure, "50")
            state.logSet(sessionId, exAfter1, 2)
            assertNotNull(state.uiState.value.restGuardArmed)

            // Advance past REST_GUARD_ARMED_MILLIS: next tap must re-arm, not log.
            now += REST_GUARD_ARMED_MILLIS + 100L
            state.logSet(sessionId, exAfter1, 2)
            assertEquals(1, state.uiState.value.session!!.exercises.single().sets.size)
            assertNotNull(state.uiState.value.restGuardArmed)

            // Confirming within the new window logs the set.
            now += 500L
            state.logSet(sessionId, exAfter1, 2)
            assertEquals(2, state.uiState.value.session!!.exercises.single().sets.size)
            assertEquals(SetResult.Duration(50), state.uiState.value.session!!.exercises.single().sets.last().result)
        } finally {
            scope.cancel()
        }
    }

    private fun durationTemplate(): WorkoutSession = WorkoutSession(
        summary = WorkoutSummary(0L, "Силовая", "День А", null, 1L, 10L),
        exercises = listOf(
            WorkoutExercise(
                id = 1L,
                name = "Планка",
                sets = emptyList(),
                recommendedSets = 3,
                type = ExerciseType.DURATION,
                goal = ExerciseGoal.Duration(60),
            ),
        ),
    )

    private fun newState(
        workouts: FakeWorkoutsRepository,
        scope: CoroutineScope,
        now: () -> Long,
        restAutoStart: Boolean,
    ): ActiveWorkoutState = ActiveWorkoutState(
        workouts = workouts,
        bootCount = -1,
        timerClock = now,
        setTimerSignals = object : SetTimerSignalScheduler {
            override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
            override fun cancel(token: String) = Unit
            override fun cancelWorkout(workoutId: Long) = Unit
        },
        scope = scope,
        timerStore = NoopWorkoutTimerStore,
        preferencesStore = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restAutoStart = restAutoStart)),
    )
}
