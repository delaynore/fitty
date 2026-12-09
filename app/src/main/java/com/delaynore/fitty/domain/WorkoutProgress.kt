package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.WorkoutExercise
import kotlin.math.abs

internal fun isWorkoutExerciseDone(
    exercise: WorkoutExercise,
    effectivePlannedSets: Int? = exercise.recommendedSets,
): Boolean = if (effectivePlannedSets != null && effectivePlannedSets > 0) {
    exercise.sets.size >= effectivePlannedSets
} else {
    exercise.sets.isNotEmpty()
}

internal fun formatRussianSetCount(count: Int): String {
    val absolute = abs(count)
    val mod100 = absolute % 100
    val mod10 = absolute % 10
    val word = when {
        mod100 in 11..14 -> "подходов"
        mod10 == 1 -> "подход"
        mod10 in 2..4 -> "подхода"
        else -> "подходов"
    }
    return "$count $word"
}

internal fun truncateHeroTimerLabel(name: String, maxChars: Int = 14): String {
    val trimmed = name.trim()
    if (trimmed.length <= maxChars) return trimmed
    return "${trimmed.take((maxChars - 1).coerceAtLeast(1)).trimEnd()}…"
}
