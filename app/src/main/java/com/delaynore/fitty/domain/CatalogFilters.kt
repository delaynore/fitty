package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.TechniqueDifficulty

internal enum class MuscleRole(val label: String) {
    PRIMARY("Основная"),
    ASSISTING("Вспомогательная"),
    ANY("Любая"),
}

internal enum class MuscleMatchMode(val label: String) {
    ANY("Любая из"),
    ALL("Все"),
}

internal enum class MovementRole(val label: String) {
    PRIMARY("Основное"),
    ADDITIONAL("Дополнительное"),
    ANY("Любое"),
}

internal data class CatalogFilterMatch(
    val exercise: Exercise,
    val matchingVariants: List<EffectiveExerciseVariant>,
    val matchedExerciseName: Boolean,
)

internal sealed interface QuickSelectOutcome {
    data class SelectVariant(val variant: EffectiveExerciseVariant) : QuickSelectOutcome
    data class OpenVariantPicker(val variants: List<EffectiveExerciseVariant>) : QuickSelectOutcome
}

internal fun resolveQuickSelect(matchingVariants: List<EffectiveExerciseVariant>): QuickSelectOutcome? {
    if (matchingVariants.isEmpty()) return null
    if (matchingVariants.size == 1) return QuickSelectOutcome.SelectVariant(matchingVariants.first())
    val base = matchingVariants.firstOrNull { it.isBaseVariant }
    if (base != null) return QuickSelectOutcome.SelectVariant(base)
    return QuickSelectOutcome.OpenVariantPicker(matchingVariants)
}

internal data class CatalogFilters(
    val customOnly: Boolean = false,
    val minDifficulty: TechniqueDifficulty = TechniqueDifficulty.BEGINNER,
    val maxDifficulty: TechniqueDifficulty = TechniqueDifficulty.ADVANCED,
    val muscles: Set<MuscleId> = emptySet(),
    val muscleRole: MuscleRole = MuscleRole.PRIMARY,
    val muscleMatchMode: MuscleMatchMode = MuscleMatchMode.ANY,
    val movements: Set<MovementSelection> = emptySet(),
    val movementRole: MovementRole = MovementRole.ANY,
    val availableEquipment: Set<EquipmentKind> = emptySet(),
    val equipmentFreeOnly: Boolean = false,
) {
    init {
        require(minDifficulty.ordinal <= maxDifficulty.ordinal) {
            "minDifficulty ($minDifficulty) must not exceed maxDifficulty ($maxDifficulty)"
        }
        require(!(equipmentFreeOnly && availableEquipment.isNotEmpty())) {
            "equipmentFreeOnly cannot be combined with specific availableEquipment"
        }
    }

    val isDifficultyFiltered: Boolean
        get() = minDifficulty != TechniqueDifficulty.BEGINNER || maxDifficulty != TechniqueDifficulty.ADVANCED

    val isEquipmentFiltered: Boolean
        get() = equipmentFreeOnly || availableEquipment.isNotEmpty()

    val activeCount: Int
        get() = (if (customOnly) 1 else 0) +
            (if (isDifficultyFiltered) 1 else 0) +
            muscles.size +
            movements.size +
            (if (equipmentFreeOnly) 1 else availableEquipment.size)

    fun applyTo(exercises: List<Exercise>, query: String): List<CatalogFilterMatch> {
        val words = normalizedQueryWords(query)
        val matches = exercises.mapNotNull { exercise ->
            val nameMatches = words.isEmpty() || matchesAllWords(normalizeExerciseName(exercise.name), words)
            val resolvedVariants = exercise.resolveAllVariants()
            val passingVariants = resolvedVariants.filter { variant ->
                matchesNonTextFilters(variant) && (nameMatches || matchesVariantText(variant, words))
            }
            if (passingVariants.isEmpty()) {
                null
            } else {
                CatalogFilterMatch(
                    exercise = exercise,
                    matchingVariants = passingVariants,
                    matchedExerciseName = words.isNotEmpty() && nameMatches,
                )
            }
        }
        return if (words.isEmpty()) {
            matches.sortedWith(compareBy(exerciseComparator) { it.exercise })
        } else {
            matches.sortedWith(
                compareByDescending<CatalogFilterMatch> { it.matchedExerciseName }
                    .thenComparator { a, b -> exerciseComparator.compare(a.exercise, b.exercise) },
            )
        }
    }

    private fun matchesNonTextFilters(variant: EffectiveExerciseVariant): Boolean {
        if (customOnly && variant.isBuiltInExercise && variant.isBuiltInVariant) {
            return false
        }
        if (isDifficultyFiltered) {
            val diff = variant.difficulty ?: return false
            if (diff.ordinal !in minDifficulty.ordinal..maxDifficulty.ordinal) return false
        }
        if (muscles.isNotEmpty()) {
            val matchesMuscles = when (muscleMatchMode) {
                MuscleMatchMode.ANY -> muscles.any { matchesMuscle(variant, it, muscleRole) }
                MuscleMatchMode.ALL -> muscles.all { matchesMuscle(variant, it, muscleRole) }
            }
            if (!matchesMuscles) return false
        }
        if (movements.isNotEmpty()) {
            val variantMovements = when (movementRole) {
                MovementRole.PRIMARY -> listOfNotNull(variant.movementClassification.primary)
                MovementRole.ADDITIONAL -> variant.movementClassification.additional
                MovementRole.ANY -> buildSet {
                    variant.movementClassification.primary?.let(::add)
                    addAll(variant.movementClassification.additional)
                }
            }
            val matchesMovements = movements.any { target ->
                variantMovements.any { candidate -> matchesMovement(candidate, target) }
            }
            if (!matchesMovements) return false
        }
        if (isEquipmentFiltered) {
            val equipmentSet = if (equipmentFreeOnly) emptySet() else availableEquipment
            if (!variant.isEquipmentAvailable(equipmentSet)) return false
        }
        return true
    }

    private fun matchesMuscle(
        variant: EffectiveExerciseVariant,
        target: MuscleId,
        role: MuscleRole,
    ): Boolean {
        val subtree = MuscleCatalog.subtreeOf(target)
        return when (role) {
            MuscleRole.PRIMARY -> variant.muscles.primary.any { it in subtree }
            MuscleRole.ASSISTING -> variant.muscles.assisting.any { it in subtree }
            MuscleRole.ANY -> variant.muscles.primary.any { it in subtree } ||
                variant.muscles.assisting.any { it in subtree }
        }
    }

    private fun matchesMovement(
        candidate: MovementSelection,
        target: MovementSelection,
    ): Boolean = when (target) {
        is MovementSelection.FamilyOnly -> candidate.family == target.family
        is MovementSelection.Specific -> candidate is MovementSelection.Specific && candidate.movement == target.movement
    }

    private fun matchesVariantText(
        variant: EffectiveExerciseVariant,
        words: List<String>,
    ): Boolean {
        val searchable = buildVariantSearchableText(variant)
        return matchesAllWords(searchable, words)
    }

    private fun buildVariantSearchableText(variant: EffectiveExerciseVariant): String {
        val tokens = mutableListOf<String>()
        tokens += variant.exerciseName
        variant.variantName?.let { tokens += it }

        val allMuscleIds = variant.muscles.primary + variant.muscles.assisting
        for (id in allMuscleIds) {
            val node = MuscleCatalog.node(id)
            tokens += node.label
            tokens += node.synonyms
            for (ancestor in MuscleCatalog.ancestorsOf(id)) {
                tokens += ancestor.label
                tokens += ancestor.synonyms
            }
        }
        for (accent in variant.muscles.chestAccents) {
            tokens += accent.label
            tokens += accent.synonyms
        }

        val allMovements = buildList {
            variant.movementClassification.primary?.let(::add)
            addAll(variant.movementClassification.additional)
        }
        for (selection in allMovements) {
            tokens += selection.family.label
            if (selection is MovementSelection.Specific) {
                tokens += selection.movement.label
            }
        }

        when (val primary = variant.primaryEquipment) {
            is PrimaryEquipment.Specific -> tokens += primary.equipment.label
            PrimaryEquipment.EquipmentFree -> tokens += "без инвентаря"
            PrimaryEquipment.Unspecified -> Unit
        }
        for (additional in variant.additionalEquipment) {
            tokens += additional.equipment.label
        }

        return normalizeExerciseName(tokens.joinToString(" "))
    }

    private fun matchesAllWords(normalizedText: String, words: List<String>): Boolean =
        words.all { it in normalizedText }

    fun withDifficultyRange(min: TechniqueDifficulty, max: TechniqueDifficulty): CatalogFilters {
        val low = if (min.ordinal <= max.ordinal) min else max
        val high = if (min.ordinal <= max.ordinal) max else min
        return copy(minDifficulty = low, maxDifficulty = high)
    }

    fun resetDifficulty(): CatalogFilters = copy(
        minDifficulty = TechniqueDifficulty.BEGINNER,
        maxDifficulty = TechniqueDifficulty.ADVANCED,
    )

    fun toggleMuscle(muscle: MuscleId): CatalogFilters {
        val updated = if (muscle in muscles) muscles - muscle else muscles + muscle
        return copy(
            muscles = updated,
            muscleRole = if (updated.isEmpty()) MuscleRole.PRIMARY else muscleRole,
            muscleMatchMode = if (updated.size <= 1) MuscleMatchMode.ANY else muscleMatchMode,
        )
    }

    fun clearMuscles(): CatalogFilters = copy(
        muscles = emptySet(),
        muscleRole = MuscleRole.PRIMARY,
        muscleMatchMode = MuscleMatchMode.ANY,
    )

    fun selectMuscleRole(role: MuscleRole): CatalogFilters =
        if (muscles.isEmpty()) this else copy(muscleRole = role)

    fun selectMuscleMatchMode(mode: MuscleMatchMode): CatalogFilters =
        if (muscles.size <= 1) this else copy(muscleMatchMode = mode)

    fun toggleMovement(selection: MovementSelection): CatalogFilters {
        val updated = if (selection in movements) movements - selection else movements + selection
        return copy(
            movements = updated,
            movementRole = if (updated.isEmpty()) MovementRole.ANY else movementRole,
        )
    }

    fun clearMovements(): CatalogFilters = copy(
        movements = emptySet(),
        movementRole = MovementRole.ANY,
    )

    fun selectMovementRole(role: MovementRole): CatalogFilters =
        if (movements.isEmpty()) this else copy(movementRole = role)

    fun toggleEquipment(equipment: EquipmentKind): CatalogFilters {
        val updated = if (equipment in availableEquipment) {
            availableEquipment - equipment
        } else {
            availableEquipment + equipment
        }
        return copy(
            availableEquipment = updated,
            equipmentFreeOnly = false,
        )
    }

    fun toggleEquipmentFree(): CatalogFilters =
        if (equipmentFreeOnly) {
            copy(equipmentFreeOnly = false)
        } else {
            copy(availableEquipment = emptySet(), equipmentFreeOnly = true)
        }
}
