package com.delaynore.fitty.ui.workout

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.MachineStartingResistanceMode
import com.delaynore.fitty.domain.NoopWorkoutTimerStore
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.WorkoutPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeightCalculatorStateTest {

    @Test
    fun calculatorComputesBasePlusDoublePerSideAndPersistsParamsOnLoggedSet() = runBlocking {
        val workouts = FakeWorkoutsRepository(mapOf(1L to barbellTemplate()))
        val sessionId = requireNotNull(workouts.startWorkout(1L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newState(workouts, scope)
            state.open(sessionId)
            val exercise = state.uiState.value.session!!.exercises.single()

            state.openWeightCalculator(exercise, 1)
            state.selectCalculatorBasePreset(20.0)
            state.changeCalculatorPerSide("15")
            state.applyWeightCalculator(sessionId)

            state.changeDraft(exercise, 1, SetInputField.Measure, "8")
            state.logSet(sessionId, exercise, 1)

            val logged = state.uiState.value.session!!.exercises.single().sets.single()
            assertEquals(SetResult.WeightAndReps(50.0, 8), logged.result)
            assertEquals(20.0, logged.calculatorBaseKg!!, 1e-6)
            assertEquals(15.0, logged.calculatorPerSideKg!!, 1e-6)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun manualWeightEntryWithoutCalculatorLeavesCalculatorParamsNull() = runBlocking {
        val workouts = FakeWorkoutsRepository(mapOf(1L to barbellTemplate()))
        val sessionId = requireNotNull(workouts.startWorkout(1L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newState(workouts, scope)
            state.open(sessionId)
            val exercise = state.uiState.value.session!!.exercises.single()

            state.changeDraft(exercise, 1, SetInputField.Weight, "60")
            state.changeDraft(exercise, 1, SetInputField.Measure, "10")
            state.logSet(sessionId, exercise, 1)

            val logged = state.uiState.value.session!!.exercises.single().sets.single()
            assertEquals(SetResult.WeightAndReps(60.0, 10), logged.result)
            assertNull(logged.calculatorBaseKg)
            assertNull(logged.calculatorPerSideKg)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun remembersLastSelectedBasePerVariantAcrossSetsAndNextWorkout() = runBlocking {
        val workouts = FakeWorkoutsRepository(mapOf(1L to barbellTemplate()))
        val session1 = requireNotNull(workouts.startWorkout(1L))
        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state1 = newState(workouts, scope1)
            state1.open(session1)
            val ex1 = state1.uiState.value.session!!.exercises.single()

            state1.openWeightCalculator(ex1, 1)
            state1.selectCalculatorBasePreset(15.0)
            state1.changeCalculatorPerSide("10")
            state1.applyWeightCalculator(session1)
            state1.changeDraft(ex1, 1, SetInputField.Measure, "8")
            state1.logSet(session1, ex1, 1)

            // Next set in same workout pre-fills 15
            state1.openWeightCalculator(ex1, 2)
            assertEquals("15", state1.uiState.value.weightCalculator?.baseText)
            state1.closeWeightCalculator()

            workouts.finishWorkout(session1)
        } finally {
            scope1.cancel()
        }

        // Next workout with a fresh ActiveWorkoutState pre-fills 15 from repository
        val session2 = requireNotNull(workouts.startWorkout(1L))
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state2 = newState(workouts, scope2)
            state2.open(session2)
            val ex2 = state2.uiState.value.session!!.exercises.single()

            state2.openWeightCalculator(ex2, 1)
            assertEquals("15", state2.uiState.value.weightCalculator?.baseText)
        } finally {
            scope2.cancel()
        }
    }

    @Test
    fun machinePlatesOnlyModeMarksSnapshotAndRecordsOnlyPlateWeight() = runBlocking {
        val workouts = FakeWorkoutsRepository(mapOf(2L to machineTemplate()))
        val sessionId = requireNotNull(workouts.startWorkout(2L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newState(workouts, scope)
            state.open(sessionId)
            val exercise = state.uiState.value.session!!.exercises.single()

            state.openWeightCalculator(exercise, 1)
            state.changeCalculatorBase("25")
            state.toggleCalculatorPlatesOnly(true)
            state.changeCalculatorPerSide("20")
            state.applyWeightCalculator(sessionId)

            val updatedExercise = state.uiState.value.session!!.exercises.single()
            assertEquals(
                MachineStartingResistanceMode.PLATES_ONLY,
                updatedExercise.snapshot?.machineStartingResistanceMode,
            )

            state.changeDraft(updatedExercise, 1, SetInputField.Measure, "12")
            state.logSet(sessionId, updatedExercise, 1)

            val logged = state.uiState.value.session!!.exercises.single().sets.single()
            assertEquals(SetResult.WeightAndReps(40.0, 12), logged.result)
            assertEquals(0.0, logged.calculatorBaseKg!!, 1e-6)
            assertEquals(20.0, logged.calculatorPerSideKg!!, 1e-6)
        } finally {
            scope.cancel()
        }
    }

    private fun newState(workouts: FakeWorkoutsRepository, scope: CoroutineScope) = ActiveWorkoutState(
        workouts = workouts,
        bootCount = 1,
        timerClock = { 10_000L },
        setTimerSignals = object : SetTimerSignalScheduler {
            override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
            override fun cancel(token: String) = Unit
            override fun cancelWorkout(workoutId: Long) = Unit
        },
        scope = scope,
        timerStore = NoopWorkoutTimerStore,
        preferencesStore = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restAutoStart = false)),
    )

    private fun barbellTemplate() = WorkoutSession(
        summary = WorkoutSummary(id = 0, programName = "P", dayName = "D", finishedAtMillis = null),
        exercises = listOf(
            WorkoutExercise(
                id = 100L,
                name = "Жим лёжа",
                sets = emptyList(),
                recommendedSets = 3,
                goal = ExerciseGoal.Repetitions(8, 10),
                catalogExerciseId = "bench-press",
                catalogVariantId = "bench-press-barbell",
                type = ExerciseType.WEIGHT_AND_REPS,
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = "Жим лёжа",
                    variantName = "Штанга",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
                    weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                ),
            ),
        ),
    )

    private fun machineTemplate() = WorkoutSession(
        summary = WorkoutSummary(id = 0, programName = "P", dayName = "D", finishedAtMillis = null),
        exercises = listOf(
            WorkoutExercise(
                id = 200L,
                name = "Жим ногами",
                sets = emptyList(),
                recommendedSets = 3,
                goal = ExerciseGoal.Repetitions(10, 12),
                catalogExerciseId = "leg-press",
                catalogVariantId = "leg-press-machine",
                type = ExerciseType.WEIGHT_AND_REPS,
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = "Жим ногами",
                    variantName = "Тренажёр",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.MACHINE),
                    weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
                ),
            ),
        ),
    )
}
