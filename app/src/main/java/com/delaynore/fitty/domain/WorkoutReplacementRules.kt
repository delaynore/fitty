package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.usesRepetitions

internal fun ExerciseType.isCompatibleForWorkoutReplacement(other: ExerciseType): Boolean =
    this == other || (usesRepetitions && other.usesRepetitions)

internal fun ExerciseType.compatibleWorkoutReplacementTypes(): Set<ExerciseType> = when (this) {
    ExerciseType.WEIGHT_AND_REPS, ExerciseType.REPS -> setOf(ExerciseType.WEIGHT_AND_REPS, ExerciseType.REPS)
    ExerciseType.DURATION -> setOf(ExerciseType.DURATION)
    ExerciseType.DISTANCE -> setOf(ExerciseType.DISTANCE)
}

internal fun CatalogExercise.isEligibleWorkoutReplacementFor(
    currentType: ExerciseType,
    currentCatalogExerciseId: String?,
    currentCatalogVariantId: String? = null,
): Boolean {
    if (!type.isCompatibleForWorkoutReplacement(currentType)) return false
    val excludedVariantId = resolveEffectiveVariantId(currentCatalogExerciseId, currentCatalogVariantId)
    return excludedVariantId == null || effectiveVariantId != excludedVariantId
}

internal fun List<CatalogExercise>.workoutReplacementCandidatesFor(
    currentType: ExerciseType,
    currentCatalogExerciseId: String?,
    currentCatalogVariantId: String? = null,
): List<CatalogExercise> = filter {
    it.isEligibleWorkoutReplacementFor(currentType, currentCatalogExerciseId, currentCatalogVariantId)
}

internal fun transferWorkoutGoal(
    goal: ExerciseGoal?,
    fromType: ExerciseType,
    toType: ExerciseType,
): ExerciseGoal? =
    if (fromType.isCompatibleForWorkoutReplacement(toType)) goal?.takeIf { it.isValidFor(toType) } else null
