package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import java.math.BigDecimal

internal fun formatDecimal(value: Double): String =
    BigDecimal.valueOf(value).stripTrailingZeros().toPlainString().replace('.', ',')

internal fun SetResult.formatResult(): String = when (this) {
    is SetResult.WeightAndReps -> "${formatDecimal(weightKg)} кг × $repetitions"
    is SetResult.Reps -> "$repetitions ${type.unit}"
    is SetResult.Duration -> "$seconds ${type.unit}"
    is SetResult.Distance -> "${formatDecimal(meters)} ${type.unit}"
}

internal fun formatRecommendation(sets: Int?, goal: ExerciseGoal?): String? {
    val target = when (goal) {
        is ExerciseGoal.Repetitions -> {
            val reps = if (goal.maxRepetitions != null) "${goal.repetitions}–${goal.maxRepetitions}" else goal.repetitions.toString()
            if (sets == null) "$reps повт." else reps
        }
        is ExerciseGoal.Duration -> "${goal.seconds} с"
        is ExerciseGoal.Distance -> "${formatDecimal(goal.meters)} м"
        null -> null
    }
    return when {
        sets != null && target != null -> "$sets × $target"
        sets != null -> "$sets подх."
        else -> target
    }
}

internal fun ExerciseGoal.inputText(): String = when (this) {
    is ExerciseGoal.Repetitions -> repetitions.toString()
    is ExerciseGoal.Duration -> seconds.toString()
    is ExerciseGoal.Distance -> formatDecimal(meters)
}

private val positiveDecimalPattern = Regex("[0-9]+([.,][0-9]+)?")
private val wholeNumberPattern = Regex("[0-9]+")

internal fun parseWholeNumber(value: String): Int? =
    value.trim().takeIf(wholeNumberPattern::matches)?.toIntOrNull()

internal fun ExerciseType.parseGoal(value: String): ExerciseGoal? {
    val text = value.trim()
    val integer = parseWholeNumber(text)?.takeIf { it > 0 }
    return when (this) {
        ExerciseType.WEIGHT_AND_REPS, ExerciseType.REPS -> integer?.let { ExerciseGoal.Repetitions(it) }
        ExerciseType.DURATION -> integer?.let { ExerciseGoal.Duration(it) }
        ExerciseType.DISTANCE -> text.takeIf(positiveDecimalPattern::matches)?.replace(',', '.')
            ?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }?.let { ExerciseGoal.Distance(it) }
    }
}
