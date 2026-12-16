package com.delaynore.fitty.domain

import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise

internal enum class ProgramMovementRole {
    PRIMARY,
    ADDITIONAL,
    PRIMARY_AND_ADDITIONAL,
}

internal data class ProgramMovementCoverageItem(
    val family: MovementFamily,
    val primaryExerciseCount: Int,
    val additionalExerciseCount: Int,
) {
    val role: ProgramMovementRole
        get() = when {
            primaryExerciseCount > 0 && additionalExerciseCount > 0 -> ProgramMovementRole.PRIMARY_AND_ADDITIONAL
            primaryExerciseCount > 0 -> ProgramMovementRole.PRIMARY
            else -> ProgramMovementRole.ADDITIONAL
        }
}

internal data class ProgramMovementCoverage(
    val items: List<ProgramMovementCoverageItem> = emptyList(),
    val unclassifiedExerciseCount: Int = 0,
) {
    val isEmpty: Boolean
        get() = items.isEmpty()
}

internal fun calculateProgramMovementCoverage(
    days: List<TrainingDay>,
    exercises: List<Exercise>,
): ProgramMovementCoverage {
    val exercisesById = exercises.associateBy { it.id }
    val primaryCounts = linkedMapOf<MovementFamily, Int>()
    val additionalCounts = linkedMapOf<MovementFamily, Int>()
    var unclassifiedCount = 0

    for (day in days) {
        for (exercise in day.exercises) {
            val resolved = resolveTrainingExerciseVariant(exercise, exercisesById, exercises)
            val classification = resolved?.movementClassification
            val primary = classification?.primary
            if (primary == null) {
                unclassifiedCount += 1
                continue
            }

            primaryCounts[primary.family] = (primaryCounts[primary.family] ?: 0) + 1

            val additionalFamilies = classification.additional
                .mapTo(linkedSetOf()) { it.family }
            additionalFamilies.remove(primary.family)
            for (family in additionalFamilies) {
                additionalCounts[family] = (additionalCounts[family] ?: 0) + 1
            }
        }
    }

    val families = linkedSetOf<MovementFamily>().apply {
        addAll(primaryCounts.keys)
        addAll(additionalCounts.keys)
    }

    val items = families
        .map { family ->
            ProgramMovementCoverageItem(
                family = family,
                primaryExerciseCount = primaryCounts[family] ?: 0,
                additionalExerciseCount = additionalCounts[family] ?: 0,
            )
        }
        .sortedWith(
            compareByDescending<ProgramMovementCoverageItem> { it.primaryExerciseCount > 0 }
                .thenByDescending { it.primaryExerciseCount }
                .thenByDescending { it.additionalExerciseCount }
                .thenBy { it.family.ordinal },
        )

    return ProgramMovementCoverage(
        items = items,
        unclassifiedExerciseCount = unclassifiedCount,
    )
}

private fun resolveTrainingExerciseVariant(
    trainingExercise: TrainingExercise,
    exercisesById: Map<String, Exercise>,
    exercises: List<Exercise>,
): EffectiveExerciseVariant? {
    val variantId = trainingExercise.catalogVariantId
    val exerciseId = trainingExercise.catalogExerciseId
    val exercise = exerciseId?.let(exercisesById::get)
    if (variantId != null) {
        exercise?.resolveVariant(variantId)?.let { return it }
        for (candidate in exercises) {
            candidate.resolveVariant(variantId)?.let { return it }
        }
    }
    return exercise?.resolveBaseVariant()
}
