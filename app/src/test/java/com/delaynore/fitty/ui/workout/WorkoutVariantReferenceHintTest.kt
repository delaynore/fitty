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
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.VariantReferenceHint
import com.delaynore.fitty.domain.WeekVariant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutVariantReferenceHintTest {

    @Test
    fun activeWorkoutShowsReadOnlyReferenceHintWithoutAutoFillOrBlockingCalibrationAndClearsAfterOwnHistory() = runTest {
        val baseBench = WorkoutExercise(
            id = 1L,
            name = "Жим штанги",
            sets = emptyList(),
            recommendedSets = 3,
            goal = ExerciseGoal.Repetitions(8, 12),
            catalogExerciseId = "barbell-bench",
            catalogVariantId = "barbell-bench:base",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val closeGripBench = WorkoutExercise(
            id = 2L,
            name = "Жим штанги (узкий хват)",
            sets = emptyList(),
            recommendedSets = 3,
            goal = ExerciseGoal.Repetitions(8, 12),
            catalogExerciseId = "barbell-bench",
            catalogVariantId = "barbell-bench:close-grip",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val baseDay = WorkoutSession(
            summary = WorkoutSummary(
                id = 0L,
                programName = "Силовая",
                dayName = "День А",
                finishedAtMillis = null,
                programId = 1L,
                trainingDayId = 10L,
                weekVariant = WeekVariant.REGULAR,
            ),
            exercises = listOf(baseBench),
        )
        val namedDay = WorkoutSession(
            summary = WorkoutSummary(
                id = 0L,
                programName = "Силовая",
                dayName = "День Б",
                finishedAtMillis = null,
                programId = 1L,
                trainingDayId = 20L,
                weekVariant = WeekVariant.REGULAR,
            ),
            exercises = listOf(closeGripBench),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to baseDay, 20L to namedDay))

        // 1. Complete a normal session with the base variant.
        val baseSessionId = requireNotNull(workouts.startWorkout(10L))
        assertTrue(workouts.logSet(baseSessionId, baseBench, LoggedSet(1, SetResult.WeightAndReps(80.0, 8))))
        assertTrue(workouts.finishWorkout(baseSessionId))

        // 2. Start first session with the named variant.
        val firstNamedSessionId = requireNotNull(workouts.startWorkout(20L))
        val active = ActiveWorkoutState(
            workouts, -1, { testScheduler.currentTime }, NoOpTimerSignals, backgroundScope, NoopWorkoutTimerStore, InMemoryWorkoutPreferencesStore(),
        )
        active.open(firstNamedSessionId)
        runCurrent()

        val firstState = active.uiState.value
        val firstExercise = requireNotNull(firstState.session).exercises.single()
        assertEquals(
            VariantReferenceHint("Жим штанги", isFromBaseVariant = true, SetResult.WeightAndReps(80.0, 8)),
            firstState.variantReferenceHints[firstExercise.id],
        )
        assertNull("Reference hint must not auto-fill first set input", firstState.suggestionFor(firstExercise, 1))
        assertTrue("Weight calibration must remain available", firstState.canCalibrate(firstExercise))

        // 3. Log a set on the named variant and finish the session -> named variant now has own history.
        assertTrue(workouts.logSet(firstNamedSessionId, firstExercise, LoggedSet(1, SetResult.WeightAndReps(65.0, 10))))
        assertTrue(workouts.finishWorkout(firstNamedSessionId))

        // 4. Start second session with the named variant -> reference hint is gone, normal suggestion works.
        val secondNamedSessionId = requireNotNull(workouts.startWorkout(20L))
        active.open(secondNamedSessionId)
        runCurrent()

        val secondState = active.uiState.value
        val secondExercise = requireNotNull(secondState.session).exercises.single()
        assertNull(secondState.variantReferenceHints[secondExercise.id])
        assertEquals("65", secondState.suggestionFor(secondExercise, 1)?.weight)
        assertEquals("10", secondState.suggestionFor(secondExercise, 1)?.measure)
        assertFalse(secondState.canCalibrate(secondExercise))
    }

    private object NoOpTimerSignals : SetTimerSignalScheduler {
        override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
        override fun cancel(token: String) = Unit
        override fun cancelWorkout(workoutId: Long) = Unit
    }
}
