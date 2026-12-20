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

    @Test
    fun repMaxCalibrationBlocksAboveFifteenRepsForAllFormulas() {
        OneRmFormula.entries.forEach { formula ->
            val result = evaluateRepMaxCalibration(
                weightText = "60",
                repetitionsText = "16",
                goal = ExerciseGoal.Repetitions(8, 12),
                formula = formula,
            )
            assertEquals(RepMaxCalibrationResult.TooManyReps(16), result)
        }

        // Also blocks >15 reps even when weight is empty so warning appears immediately.
        val emptyWeightOverCap = evaluateRepMaxCalibration(
            weightText = "",
            repetitionsText = "20",
            goal = null,
            formula = OneRmFormula.EPLEY,
        )
        assertEquals(RepMaxCalibrationResult.TooManyReps(20), emptyWeightOverCap)

        // Exactly 15 reps is still allowed.
        val atCap = evaluateRepMaxCalibration(
            weightText = "50",
            repetitionsText = "15",
            goal = ExerciseGoal.Repetitions(10),
            formula = OneRmFormula.EPLEY,
        )
        assertTrue(atCap is RepMaxCalibrationResult.Estimate)
        val estimate = atCap as RepMaxCalibrationResult.Estimate
        // Epley: 1RM = 50 * (1 + 15/30) = 75.0; work(10 + 2 = 12) = 75 / (1 + 12/30) = 53.5714...
        assertEquals(75.0, estimate.oneRmKg, 1e-4)
        assertEquals(53.5714, estimate.workingWeightKg, 1e-4)
        assertEquals(10, estimate.targetRepetitions)
    }

    @Test
    fun repMaxCalibrationUsesWeightAsOneRmAtSingleRepAcrossAllFormulas() {
        val expectedWorkingForTen = mapOf(
            OneRmFormula.EPLEY to 71.4286,
            OneRmFormula.BRZYCKI to 69.4444,
            OneRmFormula.OCONNER to 76.9231,
            OneRmFormula.LOMBARDI to 77.9977,
            OneRmFormula.LANDER to 69.2452,
            OneRmFormula.MAYHEW to 73.8562,
            OneRmFormula.WATHAN to 70.6736,
        )

        expectedWorkingForTen.forEach { (formula, expectedWorking) ->
            val result = evaluateRepMaxCalibration(
                weightText = "100",
                repetitionsText = "1",
                goal = ExerciseGoal.Repetitions(10),
                formula = formula,
            )
            assertTrue("Expected Estimate for ${formula.name}", result is RepMaxCalibrationResult.Estimate)
            val estimate = result as RepMaxCalibrationResult.Estimate
            assertEquals("1RM must equal weight for 1 rep (${formula.name})", 100.0, estimate.oneRmKg, 1e-9)
            assertEquals("Working weight mismatch (${formula.name})", expectedWorking, estimate.workingWeightKg, 1e-3)
            assertEquals(10, estimate.targetRepetitions)
            assertEquals(formula, estimate.formula)
        }
    }

    @Test
    fun repMaxCalibrationInvertsToTargetPlusTwoForAllSevenFormulasAndDefaultsUnsetGoalToTen() {
        // 60 kg × 8 reps under unset goal (defaults to target = 10 -> inverted at 12 reps).
        val expectedWorking = mapOf(
            OneRmFormula.EPLEY to 54.2857,
            OneRmFormula.BRZYCKI to 51.7241,
            OneRmFormula.OCONNER to 55.3846,
            OneRmFormula.LOMBARDI to 57.6159,
            OneRmFormula.LANDER to 51.9793,
            OneRmFormula.MAYHEW to 55.9621,
            OneRmFormula.WATHAN to 54.1379,
        )

        expectedWorking.forEach { (formula, expected) ->
            val result = evaluateRepMaxCalibration(
                weightText = "60",
                repetitionsText = "8",
                goal = null,
                formula = formula,
            )
            assertTrue("Expected Estimate for ${formula.name}", result is RepMaxCalibrationResult.Estimate)
            val estimate = result as RepMaxCalibrationResult.Estimate
            assertEquals(10, estimate.targetRepetitions)
            assertEquals("Working weight mismatch for ${formula.name}", expected, estimate.workingWeightKg, 1e-3)
        }

        // Range goal 8-12 uses upper bound 12 (inverted at 14 reps):
        // Epley: 60 * (1 + 8/30) = 76.0; 76.0 / (1 + 14/30) = 51.8182
        val rangeResult = evaluateRepMaxCalibration(
            weightText = "60,0",
            repetitionsText = "8",
            goal = ExerciseGoal.Repetitions(8, 12),
            formula = OneRmFormula.EPLEY,
        )
        assertTrue(rangeResult is RepMaxCalibrationResult.Estimate)
        val rangeEstimate = rangeResult as RepMaxCalibrationResult.Estimate
        assertEquals(12, rangeEstimate.targetRepetitions)
        assertEquals(76.0, rangeEstimate.oneRmKg, 1e-4)
        assertEquals(51.8182, rangeEstimate.workingWeightKg, 1e-4)
        assertEquals(51.82, rangeEstimate.roundedWorkingWeightKg, 1e-9)
    }

    @Test
    fun repMaxCalibrationReturnsIncompleteForMissingOrNonPositiveInputs() {
        assertEquals(
            RepMaxCalibrationResult.Incomplete,
            evaluateRepMaxCalibration("", "8", null, OneRmFormula.EPLEY),
        )
        assertEquals(
            RepMaxCalibrationResult.Incomplete,
            evaluateRepMaxCalibration("0", "8", null, OneRmFormula.EPLEY),
        )
        assertEquals(
            RepMaxCalibrationResult.Incomplete,
            evaluateRepMaxCalibration("60", "", null, OneRmFormula.EPLEY),
        )
        assertEquals(
            RepMaxCalibrationResult.Incomplete,
            evaluateRepMaxCalibration("60", "0", null, OneRmFormula.EPLEY),
        )
    }

    @Test
    fun oneRmCalibrationAllowedOnlyForTotalWeightWeightPerImplementAndMachineLoad() {
        assertTrue(isOneRmCalibrationAllowed(WeightRecordingMethod.TOTAL_WEIGHT))
        assertTrue(isOneRmCalibrationAllowed(WeightRecordingMethod.WEIGHT_PER_IMPLEMENT))
        assertTrue(isOneRmCalibrationAllowed(WeightRecordingMethod.MACHINE_LOAD))
        assertTrue(isOneRmCalibrationAllowed(null))
        assertFalse(isOneRmCalibrationAllowed(WeightRecordingMethod.ADDED_WEIGHT))
        assertFalse(isOneRmCalibrationAllowed(WeightRecordingMethod.ASSISTANCE))
    }
}
