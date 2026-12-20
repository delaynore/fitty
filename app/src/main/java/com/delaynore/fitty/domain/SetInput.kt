package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import java.math.BigDecimal
import kotlin.math.roundToLong

private val decimalPattern = Regex("[0-9]+([.,][0-9]{1,4})?")
private val distanceDecimalPattern = Regex("[0-9]+([.,][0-9]+)?")
internal data class SetInputErrors(val weight: String? = null, val measure: String? = null)
internal enum class SetInputField { Weight, Measure }

internal enum class DistanceUnit(val label: String) {
    METERS("м"),
    KILOMETERS("км"),
}

internal fun parseDistanceMeters(text: String, unit: DistanceUnit): Double? {
    val amount = parseDistanceAmount(text) ?: return null
    val meters = if (unit == DistanceUnit.KILOMETERS) amount.movePointRight(3) else amount
    return meters.toDouble().takeIf { it.isFinite() && it > 0.0 }
}

internal fun parseDistanceAmount(text: String): BigDecimal? = text.trim()
    .takeIf(distanceDecimalPattern::matches)?.replace(',', '.')?.toBigDecimalOrNull()

internal fun BigDecimal.toDecimalInputText(): String = stripTrailingZeros().toPlainString().replace('.', ',')

internal fun formatDistanceValue(meters: Double, unit: DistanceUnit): String = when (unit) {
    DistanceUnit.METERS -> formatDecimal(meters)
    DistanceUnit.KILOMETERS -> formatDecimal((meters / 1_000.0 * 10_000.0).roundToLong() / 10_000.0)
}

internal fun convertDistanceDraft(text: String, from: DistanceUnit, to: DistanceUnit): String {
    if (from == to || text.isBlank()) return text
    val amount = parseDistanceAmount(text) ?: return text
    return when (to) {
        DistanceUnit.METERS -> amount.movePointRight(3)
        DistanceUnit.KILOMETERS -> amount.movePointLeft(3)
    }.toDecimalInputText()
}

internal fun quickAdjustSteps(
    type: ExerciseType,
    currentMetersOrReps: Double?,
    unit: DistanceUnit = DistanceUnit.METERS,
): List<Double> = when (type) {
    ExerciseType.REPS -> listOf(-2.0, -1.0, 1.0, 2.0)
    ExerciseType.DISTANCE -> when {
        unit == DistanceUnit.KILOMETERS -> listOf(-0.5, -0.1, 0.1, 0.5)
        (currentMetersOrReps ?: 0.0) >= 200.0 -> listOf(-100.0, -50.0, 50.0, 100.0)
        else -> listOf(-10.0, -5.0, 5.0, 10.0)
    }
    else -> emptyList()
}

internal fun formatQuickAdjustLabel(delta: Double): String {
    val sign = if (delta >= 0.0) "+" else "−"
    return "$sign${formatDecimal(kotlin.math.abs(delta))}"
}

internal fun applyQuickAdjust(
    type: ExerciseType,
    baseDisplayValue: Double?,
    delta: Double,
    unit: DistanceUnit = DistanceUnit.METERS,
): String {
    val start = baseDisplayValue ?: 0.0
    return when (type) {
        ExerciseType.REPS, ExerciseType.DURATION -> {
            val next = (start + delta).toInt().coerceAtLeast(1)
            next.toString()
        }
        ExerciseType.DISTANCE -> {
            val min = if (unit == DistanceUnit.KILOMETERS) 0.1 else 1.0
            val rounded = (((start + delta) * 100.0).roundToLong() / 100.0).coerceAtLeast(min)
            formatDecimal(rounded)
        }
        else -> formatDecimal((start + delta).coerceAtLeast(1.0))
    }
}

internal data class SetInput(
    val type: ExerciseType,
    val weight: String = "",
    val measure: String = "",
    val errors: SetInputErrors? = null,
    private val originalWeight: String? = null,
    val distanceUnit: DistanceUnit = DistanceUnit.METERS,
    val weightRecordingMethod: WeightRecordingMethod? = null,
) {
    fun change(field: SetInputField, text: String): SetInput {
        val updated = when (field) {
            SetInputField.Weight -> copy(weight = text)
            SetInputField.Measure -> copy(measure = text)
        }
        return if (errors == null) updated else updated.validate()
    }

    private val requiresPositiveWeight: Boolean
        get() = weightRecordingMethod == WeightRecordingMethod.ADDED_WEIGHT ||
            weightRecordingMethod == WeightRecordingMethod.ASSISTANCE

    private val parsedWeight: Double?
        get() = weight.trim().takeIf { it == originalWeight || decimalPattern.matches(it) }
            ?.replace(',', '.')?.toDoubleOrNull()?.takeIf {
                it.isFinite() && if (requiresPositiveWeight) it > 0.0 else it >= 0.0
            }
    private val parsedGoal: ExerciseGoal?
        get() = if (type == ExerciseType.DISTANCE) {
            parseDistanceMeters(measure, distanceUnit)?.let { ExerciseGoal.Distance(it) }
        } else {
            type.parseGoal(measure)
        }
    private val parsedDuration: Int? get() = parseWholeNumber(measure)

    fun validate(): SetInput = copy(errors = SetInputErrors(
        weight = if (type == ExerciseType.WEIGHT_AND_REPS && parsedWeight == null) {
            if (requiresPositiveWeight) "Введи положительный вес без знаков" else "Введи вес, например 62,5"
        } else null,
        measure = when (type) {
            ExerciseType.DURATION -> if (parsedDuration == null) "Целое число от 0" else null
            ExerciseType.DISTANCE -> if (parsedGoal == null) "Введи расстояние больше 0" else null
            else -> if (parsedGoal == null) "Целое число от 1" else null
        },
    ))

    fun toLoggedSet(position: Int): LoggedSet? {
        if (type == ExerciseType.DURATION) return parsedDuration?.let { LoggedSet(position, SetResult.Duration(it)) }
        val result = when (val value = parsedGoal) {
            is ExerciseGoal.Repetitions -> if (type == ExerciseType.WEIGHT_AND_REPS) {
                SetResult.WeightAndReps(parsedWeight ?: return null, value.repetitions)
            } else SetResult.Reps(value.repetitions)
            is ExerciseGoal.Duration -> return null
            is ExerciseGoal.Distance -> SetResult.Distance(value.meters)
            null -> return null
        }
        return LoggedSet(position, result)
    }

    fun formatDraft(): String {
        val value = measure.ifBlank { "−" }
        return when (type) {
            ExerciseType.WEIGHT_AND_REPS -> "${weight.ifBlank { "−" }} кг × $value"
            ExerciseType.DISTANCE -> "$value ${distanceUnit.label}"
            else -> "$value ${type.unit}"
        }
    }
}

internal fun SetResult.toInput(
    distanceUnit: DistanceUnit = DistanceUnit.METERS,
    weightRecordingMethod: WeightRecordingMethod? = null,
): SetInput = when (this) {
    is SetResult.WeightAndReps -> formatDecimal(weightKg).let {
        SetInput(type, it, repetitions.toString(), originalWeight = it, weightRecordingMethod = weightRecordingMethod)
    }
    is SetResult.Reps -> SetInput(type, measure = repetitions.toString())
    is SetResult.Duration -> SetInput(type, measure = seconds.toString())
    is SetResult.Distance -> SetInput(
        type,
        measure = convertDistanceDraft(formatDecimal(meters), DistanceUnit.METERS, distanceUnit),
        distanceUnit = distanceUnit,
    )
}
