package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType

internal enum class MovementAggregationMode {
    PRIMARY_ONLY,
    PRIMARY_AND_ADDITIONAL,
}

internal data class MovementSetSample(
    val exerciseType: ExerciseType,
    val classification: ExerciseMovementClassification,
)

internal data class MovementInvolvementSummary(
    val totalStrengthSets: Int = 0,
    val unclassifiedSets: Int = 0,
    val familySets: Map<MovementFamily, Int> = emptyMap(),
    val movementSets: Map<Movement, Int> = emptyMap(),
    val unspecifiedFamilySets: Map<MovementFamily, Int> = emptyMap(),
)

internal fun calculateMovementInvolvement(
    sets: Iterable<MovementSetSample>,
    mode: MovementAggregationMode = MovementAggregationMode.PRIMARY_ONLY,
): MovementInvolvementSummary {
    var totalStrengthSets = 0
    var unclassifiedSets = 0
    val familyCounts = linkedMapOf<MovementFamily, Int>()
    val movementCounts = linkedMapOf<Movement, Int>()
    val unspecifiedFamilyCounts = linkedMapOf<MovementFamily, Int>()

    for (sample in sets) {
        if (sample.exerciseType == ExerciseType.DISTANCE) continue
        totalStrengthSets += 1

        val primary = sample.classification.primary
        if (primary == null) {
            unclassifiedSets += 1
            continue
        }

        val selections = when (mode) {
            MovementAggregationMode.PRIMARY_ONLY -> setOf(primary)
            MovementAggregationMode.PRIMARY_AND_ADDITIONAL -> buildSet {
                add(primary)
                addAll(sample.classification.additional)
            }
        }

        val familiesInSet = linkedSetOf<MovementFamily>()
        val specificFamiliesInSet = linkedSetOf<MovementFamily>()
        val movementsInSet = linkedSetOf<Movement>()

        for (selection in selections) {
            familiesInSet += selection.family
            if (selection is MovementSelection.Specific) {
                specificFamiliesInSet += selection.family
                movementsInSet += selection.movement
            }
        }

        for (family in familiesInSet) {
            familyCounts[family] = (familyCounts[family] ?: 0) + 1
            if (family !in specificFamiliesInSet) {
                unspecifiedFamilyCounts[family] = (unspecifiedFamilyCounts[family] ?: 0) + 1
            }
        }

        for (movement in movementsInSet) {
            movementCounts[movement] = (movementCounts[movement] ?: 0) + 1
        }
    }

    return MovementInvolvementSummary(
        totalStrengthSets = totalStrengthSets,
        unclassifiedSets = unclassifiedSets,
        familySets = familyCounts.toMap(),
        movementSets = movementCounts.toMap(),
        unspecifiedFamilySets = unspecifiedFamilyCounts.toMap(),
    )
}
