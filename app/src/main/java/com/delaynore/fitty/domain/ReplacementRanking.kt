package com.delaynore.fitty.domain

internal enum class ReplacementProximityTier {
    SAME_EXERCISE_VARIANT,
    SAME_PRIMARY_MOVEMENT,
    SAME_MOVEMENT_FAMILY,
    SAME_MOVEMENT_AS_ADDITIONAL,
    SAME_MUSCLES,
    OTHER,
}

internal val EffectiveExerciseVariant.isMarkedForReplacementRanking: Boolean
    get() = !movementClassification.isUnclassified || !muscles.isEmpty

internal fun List<CatalogFilterMatch>.excludingVariant(
    excludedVariantId: String?,
): List<CatalogFilterMatch> {
    if (excludedVariantId == null) return this
    return mapNotNull { match ->
        val remaining = match.matchingVariants.filterNot { it.variantId == excludedVariantId }
        if (remaining.isEmpty()) null else match.copy(matchingVariants = remaining)
    }
}

internal fun replacementProximityTier(
    source: EffectiveExerciseVariant,
    candidate: EffectiveExerciseVariant,
): ReplacementProximityTier {
    if (candidate.exerciseId == source.exerciseId && candidate.variantId != source.variantId) {
        return ReplacementProximityTier.SAME_EXERCISE_VARIANT
    }

    val sourcePrimary = source.movementClassification.primary
    if (sourcePrimary != null) {
        val candidatePrimary = candidate.movementClassification.primary
        if (candidatePrimary == sourcePrimary) {
            return ReplacementProximityTier.SAME_PRIMARY_MOVEMENT
        }
        if (candidatePrimary != null && candidatePrimary.family == sourcePrimary.family) {
            return ReplacementProximityTier.SAME_MOVEMENT_FAMILY
        }
        if (sourcePrimary in candidate.movementClassification.additional) {
            return ReplacementProximityTier.SAME_MOVEMENT_AS_ADDITIONAL
        }
    }

    val sourceMuscles = source.muscles.primary.ifEmpty { source.muscles.assisting }
    if (sourceMuscles.isNotEmpty()) {
        val candidateMuscles = candidate.muscles.primary.ifEmpty { candidate.muscles.assisting }
        if ((sourceMuscles intersect candidateMuscles).isNotEmpty()) {
            return ReplacementProximityTier.SAME_MUSCLES
        }
    }

    return ReplacementProximityTier.OTHER
}

internal fun rankReplacementMatches(
    matches: List<CatalogFilterMatch>,
    source: EffectiveExerciseVariant?,
    queryHasText: Boolean,
): List<CatalogFilterMatch> {
    if (source == null || !source.isMarkedForReplacementRanking || matches.size <= 1) {
        return matches
    }
    val bestTierByExerciseId = matches.associate { match ->
        val bestTier = match.matchingVariants
            .minOfOrNull { replacementProximityTier(source, it) }
            ?: ReplacementProximityTier.OTHER
        match.exercise.id to bestTier
    }
    val comparator = if (queryHasText) {
        compareByDescending<CatalogFilterMatch> { it.matchedExerciseName }
            .thenBy { bestTierByExerciseId.getValue(it.exercise.id).ordinal }
            .thenComparator { a, b -> exerciseComparator.compare(a.exercise, b.exercise) }
    } else {
        compareBy<CatalogFilterMatch> { bestTierByExerciseId.getValue(it.exercise.id).ordinal }
            .thenComparator { a, b -> exerciseComparator.compare(a.exercise, b.exercise) }
    }
    return matches.sortedWith(comparator)
}
