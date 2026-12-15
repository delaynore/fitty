package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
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
}
