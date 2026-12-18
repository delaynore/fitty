package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.WorkoutExercise
import kotlin.math.round

internal const val DEFAULT_CALIBRATION_TARGET_RANGE = "8–12"
internal const val DEFAULT_CALIBRATION_FORMULA_TARGET_REPS = 10
internal const val MAX_CALIBRATION_REPS = 15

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

internal sealed interface RepMaxCalibrationResult {
    data object Incomplete : RepMaxCalibrationResult
    data class TooManyReps(val repetitions: Int) : RepMaxCalibrationResult
    data class Estimate(
        val oneRmKg: Double,
        val workingWeightKg: Double,
        val targetRepetitions: Int,
        val formula: OneRmFormula,
    ) : RepMaxCalibrationResult {
        val roundedWorkingWeightKg: Double
            get() = roundCalibrationWeightKg(workingWeightKg)
    }
}

internal fun roundCalibrationWeightKg(weightKg: Double): Double =
    round(weightKg * 100.0) / 100.0

internal fun isOneRmCalibrationAllowed(weightRecordingMethod: WeightRecordingMethod?): Boolean =
    when (weightRecordingMethod) {
        WeightRecordingMethod.ADDED_WEIGHT,
        WeightRecordingMethod.ASSISTANCE,
        -> false
        WeightRecordingMethod.TOTAL_WEIGHT,
        WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
        WeightRecordingMethod.MACHINE_LOAD,
        null,
        -> true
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

internal fun parseCalibrationWeightKg(
    text: String,
    weightRecordingMethod: WeightRecordingMethod? = null,
): Double? {
    val trimmed = text.trim()
    if (!calibrationWeightPattern.matches(trimmed)) return null
    val requiresPositive = weightRecordingMethod == WeightRecordingMethod.ADDED_WEIGHT ||
        weightRecordingMethod == WeightRecordingMethod.ASSISTANCE
    return trimmed.replace(',', '.').toDoubleOrNull()?.takeIf { value ->
        value.isFinite() && if (requiresPositive) value > 0.0 else value >= 0.0
    }
}

internal fun parseCalibrationRepetitions(text: String): Int? =
    parseWholeNumber(text)?.takeIf { it > 0 }

internal fun parseCalibrationTrial(
    weightText: String,
    repetitionsText: String,
    weightRecordingMethod: WeightRecordingMethod? = null,
): CalibrationTrialParseResult {
    val weight = parseCalibrationWeightKg(weightText, weightRecordingMethod)
    val reps = parseCalibrationRepetitions(repetitionsText)
    if (weight != null && reps != null) {
        return CalibrationTrialParseResult.Valid(CalibrationTrialValues(weight, reps))
    }
    val requiresPositive = weightRecordingMethod == WeightRecordingMethod.ADDED_WEIGHT ||
        weightRecordingMethod == WeightRecordingMethod.ASSISTANCE
    return CalibrationTrialParseResult.Invalid(
        CalibrationTrialErrors(
            weight = if (weight == null) {
                if (requiresPositive) "Введи положительный вес больше 0" else "Введи вес, например 20"
            } else {
                null
            },
            repetitions = if (reps == null) "Целое число от 1" else null,
        ),
    )
}

internal fun evaluateRepMaxCalibration(
    weightText: String,
    repetitionsText: String,
    goal: ExerciseGoal?,
    formula: OneRmFormula,
): RepMaxCalibrationResult {
    val reps = parseCalibrationRepetitions(repetitionsText) ?: return RepMaxCalibrationResult.Incomplete
    if (reps > MAX_CALIBRATION_REPS) {
        return RepMaxCalibrationResult.TooManyReps(reps)
    }
    val weight = parseCalibrationWeightKg(weightText)?.takeIf { it > 0.0 }
        ?: return RepMaxCalibrationResult.Incomplete
    val targetReps = resolveCalibrationTargetReps(goal).formulaTargetReps
    return calculateRepMaxCalibration(
        weightKg = weight,
        repetitions = reps,
        targetReps = targetReps,
        formula = formula,
    )
}

internal fun calculateRepMaxCalibration(
    weightKg: Double,
    repetitions: Int,
    targetReps: Int,
    formula: OneRmFormula,
): RepMaxCalibrationResult {
    if (repetitions > MAX_CALIBRATION_REPS) {
        return RepMaxCalibrationResult.TooManyReps(repetitions)
    }
    if (!weightKg.isFinite() || weightKg <= 0.0 || repetitions < 1 || targetReps < 1) {
        return RepMaxCalibrationResult.Incomplete
    }
    val oneRm = formula.calculateOneRm(weightKg = weightKg, reps = repetitions)
        ?: return RepMaxCalibrationResult.Incomplete
    val workingWeight = formula.estimateWorkingWeight(
        weightKg = weightKg,
        reps = repetitions,
        targetReps = targetReps,
    ) ?: return RepMaxCalibrationResult.Incomplete
    return RepMaxCalibrationResult.Estimate(
        oneRmKg = oneRm,
        workingWeightKg = workingWeight,
        targetRepetitions = targetReps,
        formula = formula,
    )
}
