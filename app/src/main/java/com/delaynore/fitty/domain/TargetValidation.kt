package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType

internal const val MIN_RECOMMENDED_SETS = 1
internal const val MAX_RECOMMENDED_SETS = 99
internal const val MIN_DURATION_SECONDS = 5
internal const val DURATION_STEP_SECONDS = 5
internal const val MIN_DISTANCE_METERS = 1.0

internal enum class TargetValidationError {
    SETS_INVALID_FORMAT,
    SETS_OUT_OF_RANGE,
    REPS_INVALID,
    REPS_RANGE_INCOMPLETE,
    REPS_RANGE_ORDER,
    DURATION_INVALID_FORMAT,
    DURATION_TOO_SHORT,
    DURATION_INVALID_STEP,
    DISTANCE_INVALID_FORMAT,
    DISTANCE_TOO_SHORT,
}

internal data class TargetValidationResult<out T>(
    val value: T? = null,
    val error: TargetValidationError? = null,
) {
    val isValid: Boolean get() = error == null
}

internal data class ExerciseTargetValidation(
    val sets: TargetValidationResult<Int>,
    val goal: TargetValidationResult<ExerciseGoal>,
) {
    val isValid: Boolean get() = sets.isValid && goal.isValid
}

internal fun validateSets(raw: String): TargetValidationResult<Int> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return TargetValidationResult()
    val parsed = parseWholeNumber(trimmed)
        ?: return TargetValidationResult(error = TargetValidationError.SETS_INVALID_FORMAT)
    if (parsed !in MIN_RECOMMENDED_SETS..MAX_RECOMMENDED_SETS) {
        return TargetValidationResult(error = TargetValidationError.SETS_OUT_OF_RANGE)
    }
    return TargetValidationResult(value = parsed)
}

internal fun validateExactRepetitions(raw: String): TargetValidationResult<ExerciseGoal.Repetitions> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return TargetValidationResult()
    val parsed = parseWholeNumber(trimmed)
    if (parsed == null || parsed < 1) {
        return TargetValidationResult(error = TargetValidationError.REPS_INVALID)
    }
    return TargetValidationResult(value = ExerciseGoal.Repetitions(parsed))
}

internal fun validateRepetitionsRange(
    minRaw: String,
    maxRaw: String,
): TargetValidationResult<ExerciseGoal.Repetitions> {
    val minTrimmed = minRaw.trim()
    val maxTrimmed = maxRaw.trim()
    if (minTrimmed.isEmpty() && maxTrimmed.isEmpty()) return TargetValidationResult()
    if (minTrimmed.isEmpty() || maxTrimmed.isEmpty()) {
        return TargetValidationResult(error = TargetValidationError.REPS_RANGE_INCOMPLETE)
    }
    val min = parseWholeNumber(minTrimmed)
    val max = parseWholeNumber(maxTrimmed)
    if (min == null || min < 1 || max == null || max < 1) {
        return TargetValidationResult(error = TargetValidationError.REPS_INVALID)
    }
    if (min >= max) {
        return TargetValidationResult(error = TargetValidationError.REPS_RANGE_ORDER)
    }
    return TargetValidationResult(value = ExerciseGoal.Repetitions(min, max))
}

internal fun validateDurationSeconds(seconds: Int?): TargetValidationResult<ExerciseGoal.Duration> {
    if (seconds == null) return TargetValidationResult()
    if (seconds < MIN_DURATION_SECONDS) {
        return TargetValidationResult(error = TargetValidationError.DURATION_TOO_SHORT)
    }
    if (seconds % DURATION_STEP_SECONDS != 0) {
        return TargetValidationResult(error = TargetValidationError.DURATION_INVALID_STEP)
    }
    return TargetValidationResult(value = ExerciseGoal.Duration(seconds))
}

internal fun validateDurationInput(raw: String): TargetValidationResult<ExerciseGoal.Duration> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return TargetValidationResult()
    val parsed = parseWholeNumber(trimmed)
        ?: return TargetValidationResult(error = TargetValidationError.DURATION_INVALID_FORMAT)
    return validateDurationSeconds(parsed)
}

internal fun validateDistanceMeters(meters: Double?): TargetValidationResult<ExerciseGoal.Distance> {
    if (meters == null) return TargetValidationResult()
    if (!meters.isFinite() || meters < MIN_DISTANCE_METERS) {
        return TargetValidationResult(error = TargetValidationError.DISTANCE_TOO_SHORT)
    }
    return TargetValidationResult(value = ExerciseGoal.Distance(meters))
}

private val decimalInputPattern = Regex("[0-9]+([.,][0-9]+)?")

internal fun validateDistanceInput(
    raw: String,
    unit: DistanceDisplayUnit = DistanceDisplayUnit.METERS,
): TargetValidationResult<ExerciseGoal.Distance> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return TargetValidationResult()
    if (!decimalInputPattern.matches(trimmed)) {
        return TargetValidationResult(error = TargetValidationError.DISTANCE_INVALID_FORMAT)
    }
    val parsed = trimmed.replace(',', '.').toDoubleOrNull()
        ?: return TargetValidationResult(error = TargetValidationError.DISTANCE_INVALID_FORMAT)
    val meters = when (unit) {
        DistanceDisplayUnit.METERS -> parsed
        DistanceDisplayUnit.KILOMETERS -> parsed * 1000.0
    }
    return validateDistanceMeters(meters)
}

internal fun calculateLightTargetFromValidated(
    type: ExerciseType,
    heavy: ExerciseTargetValidation,
    rule: LightWeekRule,
    progressionEnabled: Boolean,
): LightTargetResult = calculateLightTarget(
    type = type,
    heavySets = heavy.sets.value,
    heavyGoal = heavy.goal.value,
    rule = rule,
    progressionEnabled = progressionEnabled,
    heavyValid = heavy.isValid,
)
