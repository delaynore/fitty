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
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WorkoutTimerStore
import com.delaynore.fitty.domain.WorkoutTimersSnapshot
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
class WorkoutCalibrationStateTest {

    @Test
    fun eligibilityRespectsExerciseTypeLightenedOnlyHistoryAndHeavyWeekHistoryOnFirstLightWeek() = runTest {
        val bench = WorkoutExercise(
            id = 1L,
            name = "Жим штанги",
            sets = emptyList(),
            recommendedSets = 3,
            goal = ExerciseGoal.Repetitions(8, 12),
            catalogExerciseId = "barbell-bench",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val row = WorkoutExercise(
            id = 2L,
            name = "Тяга гантели",
            sets = emptyList(),
            recommendedSets = 3,
            goal = ExerciseGoal.Repetitions(10),
            catalogExerciseId = "dumbbell-row",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val pushUps = WorkoutExercise(
            id = 3L,
            name = "Отжимания",
            sets = emptyList(),
            catalogExerciseId = "push-up",
            type = ExerciseType.REPS,
        )
        val plank = WorkoutExercise(
            id = 4L,
            name = "Планка",
            sets = emptyList(),
            catalogExerciseId = "plank",
            type = ExerciseType.DURATION,
        )
        val carry = WorkoutExercise(
            id = 5L,
            name = "Прогулка фермера",
            sets = emptyList(),
            catalogExerciseId = "farmers-carry",
            type = ExerciseType.DISTANCE,
        )
        val day = WorkoutSession(
            summary = WorkoutSummary(
                id = 0L,
                programName = "Силовая",
                dayName = "День А",
                finishedAtMillis = null,
                programId = 1L,
                trainingDayId = 10L,
                weekVariant = WeekVariant.HEAVY,
            ),
            exercises = listOf(bench, row, pushUps, plank, carry),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to day))

        // 1. Seed a completed LIGHTENED session for row only -> row must remain eligible.
        val lightenedId = requireNotNull(
            workouts.startWorkout(10L, TrainingWeekVariant.HEAVY, SessionLighteningMode.FEWER_SETS),
        )
        assertTrue(workouts.logSet(lightenedId, row, LoggedSet(1, SetResult.WeightAndReps(18.0, 10))))
        assertTrue(workouts.finishWorkout(lightenedId))

        // 2. Seed a completed NORMAL HEAVY session for bench -> bench must NOT be eligible on planned LIGHT week.
        val heavyId = requireNotNull(workouts.startWorkout(10L, TrainingWeekVariant.HEAVY))
        assertTrue(workouts.logSet(heavyId, bench, LoggedSet(1, SetResult.WeightAndReps(60.0, 8))))
        assertTrue(workouts.finishWorkout(heavyId))

        // 3. Start first planned LIGHT week session and open ActiveWorkoutState.
        val lightId = requireNotNull(workouts.startWorkout(10L, TrainingWeekVariant.LIGHT))
        val active = ActiveWorkoutState(
            workouts, -1, { testScheduler.currentTime }, NoTimerSignals, backgroundScope, NoopWorkoutTimerStore, InMemoryWorkoutPreferencesStore(),
        )
        active.open(lightId)
        runCurrent()

        val state = active.uiState.value
        val exercises = requireNotNull(state.session).exercises
        assertFalse("Heavy normal history should hide calibration on first light week", state.canCalibrate(exercises[0]))
        assertTrue("Lightened-only history must keep calibration available", state.canCalibrate(exercises[1]))
        assertFalse(state.canCalibrate(exercises[2]))
        assertFalse(state.canCalibrate(exercises[3]))
        assertFalse(state.canCalibrate(exercises[4]))

        // Logging set 1 on row hides calibration immediately.
        assertTrue(workouts.logSet(lightId, exercises[1], LoggedSet(1, SetResult.WeightAndReps(20.0, 10))))
        runCurrent()
        val updatedRow = requireNotNull(active.uiState.value.session).exercises[1]
        assertFalse(active.uiState.value.canCalibrate(updatedRow))
    }

    @Test
    fun feelTooLightAndTooHeavyShowFeedbackWithoutLoggingToHistory() = runTest {
        val dumbbellPress = WorkoutExercise(
            id = 1L,
            name = "Жим гантелей",
            sets = emptyList(),
            recommendedSets = 3,
            goal = ExerciseGoal.Repetitions(8, 12),
            catalogExerciseId = "dumbbell-press",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val day = WorkoutSession(WorkoutSummary(0L, "Силовая", "День А", null), listOf(dumbbellPress))
        val workouts = FakeWorkoutsRepository(mapOf(10L to day))
        val timerStore = InMemoryWorkoutTimerStore()
        val active = ActiveWorkoutState(
            workouts, 1, { testScheduler.currentTime }, NoTimerSignals, backgroundScope, timerStore, InMemoryWorkoutPreferencesStore(),
        )
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        active.open(sessionId)
        runCurrent()

        val exercise = requireNotNull(active.uiState.value.session).exercises.single()
        active.openCalibration(exercise)
        active.changeCalibrationFeelWeight("14")
        active.changeCalibrationFeelReps("12")

        active.selectCalibrationFeelTooLight()
        assertEquals(CalibrationFeelFeedback.TOO_LIGHT, active.uiState.value.calibration?.feelFeedback)
        assertTrue(requireNotNull(active.uiState.value.session).exercises.single().sets.isEmpty())

        active.changeCalibrationFeelWeight("24")
        assertNull(active.uiState.value.calibration?.feelFeedback)

        active.selectCalibrationFeelTooHeavy()
        assertEquals(CalibrationFeelFeedback.TOO_HEAVY, active.uiState.value.calibration?.feelFeedback)
        assertTrue(requireNotNull(active.uiState.value.session).exercises.single().sets.isEmpty())
        assertNull(timerStore.read().restTimer)
    }

    @Test
    fun feelJustRightValidatesLogsFirstSetStartsRestAndSeedsSecondRowSuggestion() = runTest {
        val dumbbellPress = WorkoutExercise(
            id = 1L,
            name = "Жим гантелей",
            sets = emptyList(),
            recommendedSets = 3,
            goal = ExerciseGoal.Repetitions(8, 12),
            catalogExerciseId = "dumbbell-press",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val day = WorkoutSession(WorkoutSummary(0L, "Силовая", "День А", null), listOf(dumbbellPress))
        val workouts = FakeWorkoutsRepository(mapOf(10L to day))
        val prefs = InMemoryWorkoutPreferencesStore()
        val active = ActiveWorkoutState(
            workouts, 1, { testScheduler.currentTime }, NoTimerSignals, backgroundScope, NoopWorkoutTimerStore, prefs,
        )
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        active.open(sessionId)
        runCurrent()

        val exercise = requireNotNull(active.uiState.value.session).exercises.single()
        active.openCalibration(exercise)

        // Empty submission shows validation errors and does not log or close sheet.
        active.submitCalibrationFeelJustRight(sessionId, exercise)
        runCurrent()
        assertNotNull(active.uiState.value.calibration)
        assertNotNull(active.uiState.value.calibration?.feelErrors?.weight)
        assertNotNull(active.uiState.value.calibration?.feelErrors?.repetitions)
        assertTrue(requireNotNull(active.uiState.value.session).exercises.single().sets.isEmpty())

        // Start rest manually before accepting trial to confirm Just Right bypasses row rest-guard.
        active.startRestTimer(exercise.id)
        testScheduler.advanceTimeBy(15_000L)

        active.changeCalibrationFeelWeight("22,5")
        active.changeCalibrationFeelReps("10")
        active.submitCalibrationFeelJustRight(sessionId, exercise)
        runCurrent()

        val state = active.uiState.value
        assertNull(state.calibration)
        val updated = requireNotNull(state.session).exercises.single()
        assertEquals(listOf(LoggedSet(1, SetResult.WeightAndReps(22.5, 10), id = 1L)), updated.sets)
        assertFalse(state.canCalibrate(updated))
        // Rest auto-start restarted from current time (15_000 + default 120_000 = 135_000).
        assertEquals(135_000L, state.restDeadlineMillis)
        assertEquals(updated.id, state.restOwnerExerciseId)
        // Row 2 receives Set suggestion from logged 1st set.
        val row2Suggestion = requireNotNull(state.suggestionFor(updated, 2))
        assertEquals("22,5", row2Suggestion.weight)
        assertEquals("10", row2Suggestion.measure)
    }

    @Test
    fun calibrationStateResetsOnCloseReplaceRevertSwitchAndProcessRestart() = runTest {
        val newEx = WorkoutExercise(
            id = 1L,
            name = "Жим в тренажёре",
            sets = emptyList(),
            catalogExerciseId = "machine-press",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val secondEx = WorkoutExercise(
            id = 2L,
            name = "Тяга блока",
            sets = emptyList(),
            catalogExerciseId = "lat-pulldown",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val benchTemplate = WorkoutExercise(
            id = 9L,
            name = "Жим штанги",
            sets = emptyList(),
            catalogExerciseId = "barbell-bench",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val day1 = WorkoutSession(WorkoutSummary(0L, "Силовая", "День А", null), listOf(newEx, secondEx))
        val day2 = WorkoutSession(WorkoutSummary(0L, "Силовая", "День Б", null), listOf(benchTemplate))
        val workouts = FakeWorkoutsRepository(mapOf(10L to day1, 20L to day2))

        // Give barbell-bench completed normal history.
        val pastId = requireNotNull(workouts.startWorkout(20L))
        assertTrue(workouts.logSet(pastId, benchTemplate, LoggedSet(1, SetResult.WeightAndReps(70.0, 8))))
        assertTrue(workouts.finishWorkout(pastId))

        val timerStore = InMemoryWorkoutTimerStore()
        val active = ActiveWorkoutState(
            workouts, 1, { testScheduler.currentTime }, NoTimerSignals, backgroundScope, timerStore, InMemoryWorkoutPreferencesStore(),
        )
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        active.open(sessionId)
        runCurrent()

        val first = requireNotNull(active.uiState.value.session).exercises[0]
        assertTrue(active.uiState.value.canCalibrate(first))

        // Close resets calibration.
        active.openCalibration(first)
        active.changeCalibrationFeelWeight("30")
        active.closeCalibration()
        assertNull(active.uiState.value.calibration)

        // Switching exercise resets calibration.
        active.openCalibration(first)
        active.selectExercise(1)
        assertNull(active.uiState.value.calibration)
        active.selectExercise(0)

        // Replacing with an exercise that has normal history clears calibration and disables eligibility.
        active.openCalibration(first)
        active.changeCalibrationFeelWeight("25")
        active.replaceExercise(first.id, CatalogExercise("barbell-bench", "Жим штанги", ExerciseType.WEIGHT_AND_REPS))
        runCurrent()
        assertNull(active.uiState.value.calibration)
        val replaced = requireNotNull(active.uiState.value.session).exercises[0]
        assertFalse(active.uiState.value.canCalibrate(replaced))

        // Reverting restores original exercise without history -> eligible again.
        active.revertExercise(replaced.id)
        runCurrent()
        val reverted = requireNotNull(active.uiState.value.session).exercises[0]
        assertTrue(active.uiState.value.canCalibrate(reverted))

        // Simulate process restart while calibration is open: new ActiveWorkoutState starts clean.
        active.openCalibration(reverted)
        active.changeCalibrationFeelWeight("20")
        active.changeCalibrationFeelReps("10")
        active.selectCalibrationFeelTooLight()

        val restarted = ActiveWorkoutState(
            workouts, 1, { testScheduler.currentTime }, NoTimerSignals, backgroundScope, timerStore, InMemoryWorkoutPreferencesStore(),
        )
        restarted.open(sessionId)
        runCurrent()
        assertNull(restarted.uiState.value.calibration)
        assertTrue(requireNotNull(restarted.uiState.value.session).exercises[0].sets.isEmpty())
    }

    private class InMemoryWorkoutTimerStore : WorkoutTimerStore {
        private var snapshot = WorkoutTimersSnapshot()
        override fun read(): WorkoutTimersSnapshot = snapshot
        override fun save(snapshot: WorkoutTimersSnapshot) {
            this.snapshot = snapshot
        }
    }

    private object NoTimerSignals : SetTimerSignalScheduler {
        override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
        override fun cancel(token: String) = Unit
        override fun cancelWorkout(workoutId: Long) = Unit
    }
}
