package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SymmetricLoadCalculatorTest {

    @Test
    fun calculatesFullWeightAsBasePlusDoublePerSide() {
        val total = calculateSymmetricLoadKg(
            baseKg = 20.0,
            perSideKg = 15.0,
            mode = MachineStartingResistanceMode.FULL_WEIGHT,
        )
        assertEquals(50.0, total, 1e-6)
    }

    @Test
    fun calculatesPlatesOnlyWithoutAddingBase() {
        val total = calculateSymmetricLoadKg(
            baseKg = 20.0,
            perSideKg = 15.0,
            mode = MachineStartingResistanceMode.PLATES_ONLY,
        )
        assertEquals(30.0, total, 1e-6)
    }

    @Test
    fun exposesStandardBarbellPresets() {
        assertEquals(listOf(10.0, 15.0, 20.0), BARBELL_BASE_PRESETS_KG)
    }

    @Test
    fun parsesValidFullWeightDraft() {
        val result = parseSymmetricLoadDraft(
            baseText = "15",
            perSideText = "12.5",
            mode = MachineStartingResistanceMode.FULL_WEIGHT,
        )
        assertNotNull(result)
        assertEquals(40.0, result!!.totalWeightKg, 1e-6)
        assertEquals(15.0, result.baseKg, 1e-6)
        assertEquals(12.5, result.perSideKg, 1e-6)
    }

    @Test
    fun parsesValidPlatesOnlyDraftIgnoringEmptyBase() {
        val result = parseSymmetricLoadDraft(
            baseText = "",
            perSideText = "20",
            mode = MachineStartingResistanceMode.PLATES_ONLY,
        )
        assertNotNull(result)
        assertEquals(40.0, result!!.totalWeightKg, 1e-6)
        assertEquals(0.0, result.baseKg, 1e-6)
        assertEquals(20.0, result.perSideKg, 1e-6)
    }

    @Test
    fun rejectsNegativeOrNonPositiveTotalDrafts() {
        assertNull(parseSymmetricLoadDraft("-10", "10", MachineStartingResistanceMode.FULL_WEIGHT))
        assertNull(parseSymmetricLoadDraft("20", "-5", MachineStartingResistanceMode.FULL_WEIGHT))
        assertNull(parseSymmetricLoadDraft("0", "0", MachineStartingResistanceMode.FULL_WEIGHT))
        assertNull(parseSymmetricLoadDraft("", "0", MachineStartingResistanceMode.PLATES_ONLY))
    }

    @Test
    fun supportsPlatesOnlyModeForMachineExercises() {
        assertTrue(
            supportsPlatesOnlyMode(
                exerciseType = ExerciseType.WEIGHT_AND_REPS,
                weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
                primaryEquipment = PrimaryEquipment.Unspecified,
            ),
        )
        assertTrue(
            supportsPlatesOnlyMode(
                exerciseType = ExerciseType.WEIGHT_AND_REPS,
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.SMITH_MACHINE),
            ),
        )
        assertFalse(
            supportsPlatesOnlyMode(
                exerciseType = ExerciseType.WEIGHT_AND_REPS,
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            ),
        )
        assertFalse(
            supportsPlatesOnlyMode(
                exerciseType = ExerciseType.REPS,
                weightRecordingMethod = null,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.MACHINE),
            ),
        )
    }
}
