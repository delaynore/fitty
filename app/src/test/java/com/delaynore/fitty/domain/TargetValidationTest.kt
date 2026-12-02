package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetValidationTest {

    @Test
    fun `sets validation accepts blank and 1 to 99 and rejects 0, 100, and non-integers`() {
        assertEquals(TargetValidationResult<Int>(value = null, error = null), validateSets(""))
        assertEquals(TargetValidationResult<Int>(value = null, error = null), validateSets("   "))
        assertEquals(TargetValidationResult(value = 1, error = null), validateSets("1"))
        assertEquals(TargetValidationResult(value = 99, error = null), validateSets("99"))

        assertEquals(TargetValidationError.SETS_OUT_OF_RANGE, validateSets("0").error)
        assertEquals(TargetValidationError.SETS_OUT_OF_RANGE, validateSets("100").error)
        assertEquals(TargetValidationError.SETS_INVALID_FORMAT, validateSets("-1").error)
        assertEquals(TargetValidationError.SETS_INVALID_FORMAT, validateSets("3.5").error)
        assertEquals(TargetValidationError.SETS_INVALID_FORMAT, validateSets("abc").error)
    }

    @Test
    fun `exact repetitions validation accepts blank and integers at least 1`() {
        assertEquals(TargetValidationResult<ExerciseGoal.Repetitions>(null, null), validateExactRepetitions(""))
        assertEquals(TargetValidationResult(ExerciseGoal.Repetitions(1), null), validateExactRepetitions("1"))
        assertEquals(TargetValidationResult(ExerciseGoal.Repetitions(12), null), validateExactRepetitions("12"))

        assertEquals(TargetValidationError.REPS_INVALID, validateExactRepetitions("0").error)
        assertEquals(TargetValidationError.REPS_INVALID, validateExactRepetitions("-2").error)
        assertEquals(TargetValidationError.REPS_INVALID, validateExactRepetitions("8.5").error)
    }

    @Test
    fun `repetitions range validation handles empty, incomplete, invalid order, and valid ranges`() {
        assertEquals(
            TargetValidationResult<ExerciseGoal.Repetitions>(null, null),
            validateRepetitionsRange("", ""),
        )
        assertEquals(
            TargetValidationResult(ExerciseGoal.Repetitions(8, 12), null),
            validateRepetitionsRange("8", "12"),
        )
        assertEquals(TargetValidationError.REPS_RANGE_INCOMPLETE, validateRepetitionsRange("8", "").error)
        assertEquals(TargetValidationError.REPS_RANGE_INCOMPLETE, validateRepetitionsRange("", "12").error)
        assertEquals(TargetValidationError.REPS_INVALID, validateRepetitionsRange("0", "12").error)
        assertEquals(TargetValidationError.REPS_INVALID, validateRepetitionsRange("8", "0").error)
        assertEquals(TargetValidationError.REPS_RANGE_ORDER, validateRepetitionsRange("10", "10").error)
        assertEquals(TargetValidationError.REPS_RANGE_ORDER, validateRepetitionsRange("12", "8").error)
    }

    @Test
    fun `duration validation requires at least 5 seconds in 5 second steps`() {
        assertEquals(TargetValidationResult<ExerciseGoal.Duration>(null, null), validateDurationSeconds(null))
        assertEquals(TargetValidationResult(ExerciseGoal.Duration(5), null), validateDurationSeconds(5))
        assertEquals(TargetValidationResult(ExerciseGoal.Duration(45), null), validateDurationSeconds(45))

        assertEquals(TargetValidationError.DURATION_TOO_SHORT, validateDurationSeconds(0).error)
        assertEquals(TargetValidationError.DURATION_TOO_SHORT, validateDurationSeconds(4).error)
        assertEquals(TargetValidationError.DURATION_INVALID_STEP, validateDurationSeconds(7).error)
        assertEquals(TargetValidationError.DURATION_INVALID_STEP, validateDurationSeconds(12).error)

        assertEquals(TargetValidationResult<ExerciseGoal.Duration>(null, null), validateDurationInput(""))
        assertEquals(TargetValidationResult(ExerciseGoal.Duration(60), null), validateDurationInput("60"))
        assertEquals(TargetValidationError.DURATION_INVALID_FORMAT, validateDurationInput("abc").error)
    }

    @Test
    fun `distance validation requires at least 1 meter canonically`() {
        assertEquals(TargetValidationResult<ExerciseGoal.Distance>(null, null), validateDistanceMeters(null))
        assertEquals(TargetValidationResult(ExerciseGoal.Distance(1.0), null), validateDistanceMeters(1.0))
        assertEquals(TargetValidationResult(ExerciseGoal.Distance(1000.0), null), validateDistanceMeters(1000.0))

        assertEquals(TargetValidationError.DISTANCE_TOO_SHORT, validateDistanceMeters(0.0).error)
        assertEquals(TargetValidationError.DISTANCE_TOO_SHORT, validateDistanceMeters(0.5).error)

        assertEquals(TargetValidationResult<ExerciseGoal.Distance>(null, null), validateDistanceInput(""))
        assertEquals(
            TargetValidationResult(ExerciseGoal.Distance(1500.0), null),
            validateDistanceInput("1,5", DistanceDisplayUnit.KILOMETERS),
        )
        assertEquals(TargetValidationError.DISTANCE_TOO_SHORT, validateDistanceInput("0").error)
        assertEquals(TargetValidationError.DISTANCE_INVALID_FORMAT, validateDistanceInput("abc").error)
    }

    @Test
    fun `auto calculation pauses when validated heavy target is invalid`() {
        val invalidHeavy = ExerciseTargetValidation(
            sets = validateSets("3"),
            goal = validateRepetitionsRange("12", "8"),
        )
        assertEquals(
            LightTargetResult.PausedInvalidHeavy,
            calculateLightTargetFromValidated(
                type = ExerciseType.WEIGHT_AND_REPS,
                heavy = invalidHeavy,
                rule = LightWeekRule.EASIER_SETS,
                progressionEnabled = true,
            ),
        )

        val validHeavy = ExerciseTargetValidation(
            sets = validateSets("3"),
            goal = validateRepetitionsRange("8", "12"),
        )
        assertTrue(validHeavy.isValid)
        assertNull(validHeavy.sets.error)
        assertEquals(
            LightTargetResult.Computed(3, ExerciseGoal.Repetitions(6, 10), null),
            calculateLightTargetFromValidated(
                type = ExerciseType.WEIGHT_AND_REPS,
                heavy = validHeavy,
                rule = LightWeekRule.EASIER_SETS,
                progressionEnabled = true,
            ),
        )
    }
}
