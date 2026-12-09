package com.delaynore.fitty.ui

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.domain.DistanceUnit
import com.delaynore.fitty.domain.WorkoutPreferences

internal const val SET_WEIGHT_LABEL = "Вес, кг"

internal fun formatRestDuration(seconds: Int): String {
    val normalized = WorkoutPreferences.normalizeRestSeconds(seconds)
    val minutes = normalized / 60
    val remainder = normalized % 60
    return "$minutes:${remainder.toString().padStart(2, '0')}"
}
internal val ExerciseType.hasWeightField: Boolean get() = this == ExerciseType.WEIGHT_AND_REPS
internal val ExerciseType.measureLabel: String get() = measureLabel(DistanceUnit.METERS)
internal fun ExerciseType.measureLabel(distanceUnit: DistanceUnit = DistanceUnit.METERS): String = when (this) {
    ExerciseType.WEIGHT_AND_REPS, ExerciseType.REPS -> "Повторения"
    ExerciseType.DURATION -> "Время, с"
    ExerciseType.DISTANCE -> "Дистанция, ${distanceUnit.label}"
}
internal val ExerciseType.measureTag: String
    get() = when (this) {
        ExerciseType.WEIGHT_AND_REPS, ExerciseType.REPS -> "repetitions"
        ExerciseType.DURATION -> "duration"
        ExerciseType.DISTANCE -> "distance"
    }
