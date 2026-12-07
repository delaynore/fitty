package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeightCalibrationTest {

    @Test
    fun canCalibrateOnlyWeightAndRepsWithZeroSetsAndNoNormalHistory() {
        val eligible = WorkoutExercise(
            id = 10L,
            name = "Жим гантелей",
            sets = emptyList(),
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        assertTrue(canCalibrateExercise(eligible, emptySet()))
        assertTrue(canCalibrateExercise(eligible, setOf(99L)))
        assertFalse(canCalibrateExercise(eligible, setOf(10L)))

        val withSet = eligible.copy(
            sets = listOf(LoggedSet(position = 1, result = SetResult.WeightAndReps(20.0, 10))),
        )
        assertFalse(canCalibrateExercise(withSet, emptySet()))

        for (otherType in listOf(ExerciseType.REPS, ExerciseType.DURATION, ExerciseType.DISTANCE)) {
            assertFalse(
                canCalibrateExercise(eligible.copy(type = otherType), emptySet()),
            )
        }
    }

    @Test
    fun resolvesCalibrationTargetRepsFromPlannedGoalOrSoftDefault() {
        val rangeTarget = resolveCalibrationTargetReps(ExerciseGoal.Repetitions(6, 10))
        assertEquals("6–10", rangeTarget.displayText)
        assertEquals(10, rangeTarget.formulaTargetReps)
        assertFalse(rangeTarget.isDefaultGuideline)

        val exactTarget = resolveCalibrationTargetReps(ExerciseGoal.Repetitions(8))
        assertEquals("8", exactTarget.displayText)
        assertEquals(8, exactTarget.formulaTargetReps)
        assertFalse(exactTarget.isDefaultGuideline)

        val unsetTarget = resolveCalibrationTargetReps(null)
        assertEquals("8–12", unsetTarget.displayText)
        assertEquals(10, unsetTarget.formulaTargetReps)
        assertTrue(unsetTarget.isDefaultGuideline)

        val nonRepGoalTarget = resolveCalibrationTargetReps(ExerciseGoal.Duration(60))
        assertEquals("8–12", nonRepGoalTarget.displayText)
        assertEquals(10, nonRepGoalTarget.formulaTargetReps)
        assertTrue(nonRepGoalTarget.isDefaultGuideline)
    }

    @Test
    fun parsesValidCalibrationTrialWeightsAndReps() {
        val commaWeight = parseCalibrationTrial("22,5", "10")
        assertTrue(commaWeight is CalibrationTrialParseResult.Valid)
        val validComma = commaWeight as CalibrationTrialParseResult.Valid
        assertEquals(22.5, validComma.values.weightKg, 0.0001)
        assertEquals(10, validComma.values.repetitions)

        val dotWeight = parseCalibrationTrial(" 60.25 ", " 8 ")
        assertTrue(dotWeight is CalibrationTrialParseResult.Valid)
        val validDot = dotWeight as CalibrationTrialParseResult.Valid
        assertEquals(60.25, validDot.values.weightKg, 0.0001)
        assertEquals(8, validDot.values.repetitions)

        val zeroWeight = parseCalibrationTrial("0", "12")
        assertTrue(zeroWeight is CalibrationTrialParseResult.Valid)
        val validZero = zeroWeight as CalibrationTrialParseResult.Valid
        assertEquals(0.0, validZero.values.weightKg, 0.0001)
        assertEquals(12, validZero.values.repetitions)
    }

    @Test
    fun rejectsInvalidCalibrationTrialInputsWithFieldSpecificErrors() {
        val bothEmpty = parseCalibrationTrial("", "")
        assertTrue(bothEmpty is CalibrationTrialParseResult.Invalid)
        val bothErrors = (bothEmpty as CalibrationTrialParseResult.Invalid).errors
        assertNotNull(bothErrors.weight)
        assertNotNull(bothErrors.repetitions)
        assertTrue(bothErrors.hasErrors)

        val badWeight = parseCalibrationTrial("-5", "10")
        assertTrue(badWeight is CalibrationTrialParseResult.Invalid)
        val badWeightErrors = (badWeight as CalibrationTrialParseResult.Invalid).errors
        assertNotNull(badWeightErrors.weight)
        assertNull(badWeightErrors.repetitions)

        val zeroReps = parseCalibrationTrial("20", "0")
        assertTrue(zeroReps is CalibrationTrialParseResult.Invalid)
        val zeroRepsErrors = (zeroReps as CalibrationTrialParseResult.Invalid).errors
        assertNull(zeroRepsErrors.weight)
        assertNotNull(zeroRepsErrors.repetitions)

        val fractionalReps = parseCalibrationTrial("20", "8.5")
        assertTrue(fractionalReps is CalibrationTrialParseResult.Invalid)
        assertNotNull((fractionalReps as CalibrationTrialParseResult.Invalid).errors.repetitions)
    }
}
