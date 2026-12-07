package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.WorkoutExercise

internal const val DEFAULT_CALIBRATION_TARGET_RANGE = "8–12"
internal const val DEFAULT_CALIBRATION_FORMULA_TARGET_REPS = 10

private val calibrationWeightPattern = Regex("[0-9]+([.,][0-9]{1,4})?")

internal data class CalibrationTargetReps(
    val displayText: String,
    val formulaTargetReps: Int,
    val isDefaultGuideline: Boolean,
)

internal data class CalibrationTrialValues(
    val weightKg: Double,
    val repetitions: Int,
)

internal data class CalibrationTrialErrors(
    val weight: String? = null,
    val repetitions: String? = null,
) {
    val hasErrors: Boolean
        get() = weight != null || repetitions != null
}

internal sealed interface CalibrationTrialParseResult {
    data class Valid(val values: CalibrationTrialValues) : CalibrationTrialParseResult
    data class Invalid(val errors: CalibrationTrialErrors) : CalibrationTrialParseResult
}

internal fun canCalibrateExercise(
    exercise: WorkoutExercise,
    exercisesWithNormalHistory: Set<Long>,
): Boolean = exercise.type == ExerciseType.WEIGHT_AND_REPS &&
    exercise.sets.isEmpty() &&
    exercise.id !in exercisesWithNormalHistory

internal fun resolveCalibrationTargetReps(goal: ExerciseGoal?): CalibrationTargetReps {
    if (goal is ExerciseGoal.Repetitions && goal.repetitions > 0) {
        val max = goal.maxRepetitions?.takeIf { it > goal.repetitions }
        return if (max != null) {
            CalibrationTargetReps(
                displayText = "${goal.repetitions}–$max",
                formulaTargetReps = max,
                isDefaultGuideline = false,
            )
        } else {
            CalibrationTargetReps(
                displayText = goal.repetitions.toString(),
                formulaTargetReps = goal.repetitions,
                isDefaultGuideline = false,
            )
        }
    }
    return CalibrationTargetReps(
        displayText = DEFAULT_CALIBRATION_TARGET_RANGE,
        formulaTargetReps = DEFAULT_CALIBRATION_FORMULA_TARGET_REPS,
        isDefaultGuideline = true,
    )
}

internal fun parseCalibrationWeightKg(text: String): Double? {
    val trimmed = text.trim()
    if (!calibrationWeightPattern.matches(trimmed)) return null
    return trimmed.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
}

internal fun parseCalibrationRepetitions(text: String): Int? =
    parseWholeNumber(text)?.takeIf { it > 0 }

internal fun parseCalibrationTrial(
    weightText: String,
    repetitionsText: String,
): CalibrationTrialParseResult {
    val weight = parseCalibrationWeightKg(weightText)
    val reps = parseCalibrationRepetitions(repetitionsText)
    if (weight != null && reps != null) {
        return CalibrationTrialParseResult.Valid(CalibrationTrialValues(weight, reps))
    }
    return CalibrationTrialParseResult.Invalid(
        CalibrationTrialErrors(
            weight = if (weight == null) "Введи вес, например 20" else null,
            repetitions = if (reps == null) "Целое число от 1" else null,
        ),
    )
}
