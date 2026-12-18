package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadAccountingTest {

    @Test
    fun `weight recording method defines all 5 domain methods`() {
        assertEquals(
            setOf(
                WeightRecordingMethod.TOTAL_WEIGHT,
                WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                WeightRecordingMethod.ADDED_WEIGHT,
                WeightRecordingMethod.MACHINE_LOAD,
                WeightRecordingMethod.ASSISTANCE,
            ),
            WeightRecordingMethod.entries.toSet(),
        )
    }

    @Test
    fun `recommended weight recording method maps every primary equipment for WeightAndReps`() {
        assertEquals(
            WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
            recommendedWeightRecordingMethod(
                ExerciseType.WEIGHT_AND_REPS,
                PrimaryEquipment.Specific(EquipmentKind.DUMBBELLS),
            ),
        )
        for (kind in listOf(EquipmentKind.PULL_UP_BAR, EquipmentKind.DIP_BARS)) {
            assertEquals(
                WeightRecordingMethod.ADDED_WEIGHT,
                recommendedWeightRecordingMethod(ExerciseType.WEIGHT_AND_REPS, PrimaryEquipment.Specific(kind)),
            )
        }
        for (kind in listOf(EquipmentKind.MACHINE, EquipmentKind.CABLE, EquipmentKind.SMITH_MACHINE)) {
            assertEquals(
                WeightRecordingMethod.MACHINE_LOAD,
                recommendedWeightRecordingMethod(ExerciseType.WEIGHT_AND_REPS, PrimaryEquipment.Specific(kind)),
            )
        }
        assertEquals(
            WeightRecordingMethod.ASSISTANCE,
            recommendedWeightRecordingMethod(
                ExerciseType.WEIGHT_AND_REPS,
                PrimaryEquipment.Specific(EquipmentKind.GRAVITRON),
            ),
        )
        for (kind in listOf(
            EquipmentKind.BARBELL,
            EquipmentKind.KETTLEBELL,
            EquipmentKind.PLATES,
            EquipmentKind.BENCH,
            EquipmentKind.RACK,
            EquipmentKind.BAND,
            EquipmentKind.WEIGHT_BELT,
            EquipmentKind.LIFTING_BELT,
            EquipmentKind.STRAPS,
        )) {
            assertEquals(
                WeightRecordingMethod.TOTAL_WEIGHT,
                recommendedWeightRecordingMethod(ExerciseType.WEIGHT_AND_REPS, PrimaryEquipment.Specific(kind)),
            )
        }
        assertEquals(
            WeightRecordingMethod.TOTAL_WEIGHT,
            recommendedWeightRecordingMethod(ExerciseType.WEIGHT_AND_REPS, PrimaryEquipment.Unspecified),
        )
        assertNull(
            recommendedWeightRecordingMethod(ExerciseType.WEIGHT_AND_REPS, PrimaryEquipment.EquipmentFree),
        )
    }

    @Test
    fun `weight recording method is required only for WeightAndReps and disallowed for other types`() {
        assertFalse(isWeightRecordingMethodValid(ExerciseType.WEIGHT_AND_REPS, null))
        for (method in WeightRecordingMethod.entries) {
            assertTrue(isWeightRecordingMethodValid(ExerciseType.WEIGHT_AND_REPS, method))
        }

        for (type in listOf(ExerciseType.REPS, ExerciseType.DURATION, ExerciseType.DISTANCE)) {
            assertTrue(isWeightRecordingMethodValid(type, null))
            assertNull(recommendedWeightRecordingMethod(type, PrimaryEquipment.Specific(EquipmentKind.BARBELL)))
            assertNull(recommendedWeightRecordingMethod(type, PrimaryEquipment.EquipmentFree))
            for (method in WeightRecordingMethod.entries) {
                assertFalse(isWeightRecordingMethodValid(type, method))
            }
        }
    }

    @Test
    fun `per-side set is allowed for WeightAndReps, Reps, and Duration, and forbidden for Distance`() {
        assertTrue(isPerSideSetAllowed(ExerciseType.WEIGHT_AND_REPS))
        assertTrue(isPerSideSetAllowed(ExerciseType.REPS))
        assertTrue(isPerSideSetAllowed(ExerciseType.DURATION))
        assertFalse(isPerSideSetAllowed(ExerciseType.DISTANCE))
    }

    @Test
    fun `external tonnage handles all 5 weight recording methods`() {
        val totalWeight = calculateExternalTonnageKg(
            SetResult.WeightAndReps(weightKg = 60.0, repetitions = 10),
            WeightRecordingMethod.TOTAL_WEIGHT,
        )
        val perImplement = calculateExternalTonnageKg(
            SetResult.WeightAndReps(weightKg = 20.0, repetitions = 10),
            WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
        )
        val addedWeight = calculateExternalTonnageKg(
            SetResult.WeightAndReps(weightKg = 10.0, repetitions = 10),
            WeightRecordingMethod.ADDED_WEIGHT,
        )
        val machineLoad = calculateExternalTonnageKg(
            SetResult.WeightAndReps(weightKg = 50.0, repetitions = 10),
            WeightRecordingMethod.MACHINE_LOAD,
        )
        val assistance = calculateExternalTonnageKg(
            SetResult.WeightAndReps(weightKg = 30.0, repetitions = 10),
            WeightRecordingMethod.ASSISTANCE,
        )

        assertEquals(600.0, totalWeight, 1e-6)
        assertEquals(400.0, perImplement, 1e-6)
        assertEquals(100.0, addedWeight, 1e-6)
        assertEquals(500.0, machineLoad, 1e-6)
        assertEquals(0.0, assistance, 1e-6)
        assertEquals(1600.0, totalWeight + perImplement + addedWeight + machineLoad + assistance, 1e-6)
    }

    @Test
    fun `external tonnage rejects invalid weight-and-reps set results`() {
        assertThrows(IllegalArgumentException::class.java) {
            calculateExternalTonnageKg(
                SetResult.WeightAndReps(weightKg = -5.0, repetitions = 10),
                WeightRecordingMethod.TOTAL_WEIGHT,
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            calculateExternalTonnageKg(
                SetResult.WeightAndReps(weightKg = 50.0, repetitions = 0),
                WeightRecordingMethod.TOTAL_WEIGHT,
            )
        }
    }

    @Test
    fun `per-side set doubles external tonnage, reps, or duration while counting one set`() {
        val oneArmRow = calculateSetVolume(
            result = SetResult.WeightAndReps(weightKg = 20.0, repetitions = 10),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            isPerSideSet = true,
        )
        assertEquals(SetVolume(setCount = 1, externalTonnageKg = 400.0, repetitions = 20), oneArmRow)

        val singleLegPress = calculateSetVolume(
            result = SetResult.WeightAndReps(weightKg = 50.0, repetitions = 10),
            weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
            isPerSideSet = true,
        )
        assertEquals(SetVolume(setCount = 1, externalTonnageKg = 1000.0, repetitions = 20), singleLegPress)

        val twoDumbbellPress = calculateSetVolume(
            result = SetResult.WeightAndReps(weightKg = 20.0, repetitions = 10),
            weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
            isPerSideSet = false,
        )
        assertEquals(SetVolume(setCount = 1, externalTonnageKg = 400.0, repetitions = 10), twoDumbbellPress)

        val splitSquatPair = calculateSetVolume(
            result = SetResult.WeightAndReps(weightKg = 20.0, repetitions = 10),
            weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
            isPerSideSet = true,
        )
        assertEquals(SetVolume(setCount = 1, externalTonnageKg = 800.0, repetitions = 20), splitSquatPair)

        val assistedPerSide = calculateSetVolume(
            result = SetResult.WeightAndReps(weightKg = 30.0, repetitions = 10),
            weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
            isPerSideSet = true,
        )
        assertEquals(SetVolume(setCount = 1, externalTonnageKg = 0.0, repetitions = 20), assistedPerSide)

        assertEquals(
            SetVolume(setCount = 1, repetitions = 10),
            calculateSetVolume(SetResult.Reps(10), isPerSideSet = false),
        )
        assertEquals(
            SetVolume(setCount = 1, repetitions = 20),
            calculateSetVolume(SetResult.Reps(10), isPerSideSet = true),
        )

        assertEquals(
            SetVolume(setCount = 1, durationSeconds = 30),
            calculateSetVolume(SetResult.Duration(30), isPerSideSet = false),
        )
        assertEquals(
            SetVolume(setCount = 1, durationSeconds = 60),
            calculateSetVolume(SetResult.Duration(30), isPerSideSet = true),
        )

        assertEquals(
            SetVolume(setCount = 1, distanceMeters = 20.0),
            calculateSetVolume(SetResult.Distance(20.0), isPerSideSet = false),
        )
    }

    @Test
    fun `calculateSetVolume enforces per-side and weight recording method invariants`() {
        assertThrows(IllegalArgumentException::class.java) {
            calculateSetVolume(SetResult.Distance(20.0), isPerSideSet = true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            calculateSetVolume(
                SetResult.WeightAndReps(weightKg = 60.0, repetitions = 10),
                weightRecordingMethod = null,
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            calculateSetVolume(
                SetResult.Reps(10),
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            calculateSetVolume(
                SetResult.Duration(30),
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            calculateSetVolume(
                SetResult.Distance(100.0),
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            )
        }
    }

    @Test
    fun `weight meaning label describes all 5 methods and marks per-side sets`() {
        assertEquals("Общий вес с грифом", weightMeaningLabel(WeightRecordingMethod.TOTAL_WEIGHT))
        assertEquals("Вес одного снаряда из пары", weightMeaningLabel(WeightRecordingMethod.WEIGHT_PER_IMPLEMENT))
        assertEquals("Дополнительный вес", weightMeaningLabel(WeightRecordingMethod.ADDED_WEIGHT))
        assertEquals("Вес тренажёра", weightMeaningLabel(WeightRecordingMethod.MACHINE_LOAD))
        assertEquals("Вес помощи", weightMeaningLabel(WeightRecordingMethod.ASSISTANCE))

        assertEquals(
            "Общий вес с грифом · на сторону",
            weightMeaningLabel(WeightRecordingMethod.TOTAL_WEIGHT, isPerSideSet = true),
        )
    }

    @Test
    fun `band primary equipment helper detects only band`() {
        assertTrue(isBandPrimaryEquipment(PrimaryEquipment.Specific(EquipmentKind.BAND)))
        assertFalse(isBandPrimaryEquipment(PrimaryEquipment.Specific(EquipmentKind.BARBELL)))
        assertFalse(isBandPrimaryEquipment(PrimaryEquipment.EquipmentFree))
        assertFalse(isBandPrimaryEquipment(PrimaryEquipment.Unspecified))
        assertFalse(isBandPrimaryEquipment(null))
    }

    @Test
    fun `workout external tonnage returns null for assistance-only workout`() {
        val exercises = listOf(
            WorkoutExercise(
                id = 1L,
                name = "Подтягивания в гравитроне",
                type = ExerciseType.WEIGHT_AND_REPS,
                sets = listOf(LoggedSet(1, SetResult.WeightAndReps(30.0, 10))),
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = "Подтягивания",
                    weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
                ),
            ),
        )
        assertNull(calculateWorkoutExternalTonnageKg(exercises))
    }

    @Test
    fun `workout external tonnage sums all non-assistance methods and respects per-side sets`() {
        val exercises = listOf(
            WorkoutExercise(
                id = 1L,
                name = "Жим лёжа",
                type = ExerciseType.WEIGHT_AND_REPS,
                sets = listOf(LoggedSet(1, SetResult.WeightAndReps(60.0, 10))),
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = "Жим лёжа",
                    weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                ),
            ),
            WorkoutExercise(
                id = 2L,
                name = "Жим гантелей",
                type = ExerciseType.WEIGHT_AND_REPS,
                sets = listOf(LoggedSet(1, SetResult.WeightAndReps(20.0, 10))),
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = "Жим гантелей",
                    weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                ),
            ),
            WorkoutExercise(
                id = 3L,
                name = "Подтягивания с весом",
                type = ExerciseType.WEIGHT_AND_REPS,
                sets = listOf(LoggedSet(1, SetResult.WeightAndReps(10.0, 10))),
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = "Подтягивания с весом",
                    weightRecordingMethod = WeightRecordingMethod.ADDED_WEIGHT,
                ),
            ),
            WorkoutExercise(
                id = 4L,
                name = "Тяга блока одной рукой",
                type = ExerciseType.WEIGHT_AND_REPS,
                sets = listOf(LoggedSet(1, SetResult.WeightAndReps(25.0, 10))),
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = "Тяга блока одной рукой",
                    weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
                    isPerSideSet = true,
                ),
            ),
            WorkoutExercise(
                id = 5L,
                name = "Подтягивания в гравитроне",
                type = ExerciseType.WEIGHT_AND_REPS,
                sets = listOf(LoggedSet(1, SetResult.WeightAndReps(30.0, 10))),
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = "Подтягивания",
                    weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
                ),
            ),
        )
        // 600 + 400 + 100 + 500 + 0 = 1600
        assertEquals(1600.0, calculateWorkoutExternalTonnageKg(exercises)!!, 1e-6)
    }

    @Test
    fun `convertPlatesOnlySetToFullWeight adds starting resistance and updates calculator base`() {
        val plain = LoggedSet(1, SetResult.WeightAndReps(weightKg = 40.0, repetitions = 10), id = 7L)
        assertEquals(
            LoggedSet(1, SetResult.WeightAndReps(weightKg = 55.0, repetitions = 10), id = 7L),
            convertPlatesOnlySetToFullWeight(plain, startingResistanceKg = 15.0),
        )

        val calculated = LoggedSet(
            position = 2,
            result = SetResult.WeightAndReps(weightKg = 40.0, repetitions = 10),
            id = 8L,
            calculatorBaseKg = 0.0,
            calculatorPerSideKg = 20.0,
        )
        assertEquals(
            LoggedSet(
                position = 2,
                result = SetResult.WeightAndReps(weightKg = 55.0, repetitions = 10),
                id = 8L,
                calculatorBaseKg = 15.0,
                calculatorPerSideKg = 20.0,
            ),
            convertPlatesOnlySetToFullWeight(calculated, startingResistanceKg = 15.0),
        )

        assertThrows(IllegalArgumentException::class.java) {
            convertPlatesOnlySetToFullWeight(plain, startingResistanceKg = 0.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            convertPlatesOnlySetToFullWeight(plain, startingResistanceKg = -5.0)
        }
    }
}
