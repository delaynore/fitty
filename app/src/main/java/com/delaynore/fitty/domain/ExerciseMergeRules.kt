package com.delaynore.fitty.domain

internal sealed interface ExerciseMergeCompatibility {
    data object Compatible : ExerciseMergeCompatibility

    data class RequiresEquipmentConfirmation(
        val options: List<PrimaryEquipment>,
        val defaultEquipment: PrimaryEquipment,
    ) : ExerciseMergeCompatibility

    data object Incompatible : ExerciseMergeCompatibility
}

internal sealed interface VariantMergeAction {
    data class MergeInto(val targetVariantId: String) : VariantMergeAction
    data class TransferAsNew(val name: String) : VariantMergeAction
}

internal sealed interface MergeMappingValidationResult {
    data object Valid : MergeMappingValidationResult
    data class MissingMapping(val sourceVariantId: String) : MergeMappingValidationResult
    data class IncompatibleTargetVariant(val sourceVariantId: String, val targetVariantId: String) : MergeMappingValidationResult
    data class BlankTransferName(val sourceVariantId: String) : MergeMappingValidationResult
    data class DuplicateTransferName(val sourceVariantId: String, val name: String) : MergeMappingValidationResult
}

internal fun evaluateExerciseMergeCompatibility(
    source: Exercise.Custom,
    target: Exercise,
): ExerciseMergeCompatibility {
    if (source.id == target.id) return ExerciseMergeCompatibility.Incompatible
    if (source.isArchived || target.isArchived) return ExerciseMergeCompatibility.Incompatible
    if (source.type != target.type) return ExerciseMergeCompatibility.Incompatible
    if (source.weightRecordingMethod != target.weightRecordingMethod) return ExerciseMergeCompatibility.Incompatible

    val sourceEquipment = source.primaryEquipment
    val targetEquipment = target.primaryEquipment
    return when {
        sourceEquipment == targetEquipment -> ExerciseMergeCompatibility.Compatible
        sourceEquipment == PrimaryEquipment.Unspecified && targetEquipment != PrimaryEquipment.Unspecified -> {
            ExerciseMergeCompatibility.RequiresEquipmentConfirmation(
                options = listOf(targetEquipment),
                defaultEquipment = targetEquipment,
            )
        }
        sourceEquipment != PrimaryEquipment.Unspecified && targetEquipment == PrimaryEquipment.Unspecified -> {
            val options = if (target is Exercise.Custom) {
                listOf(sourceEquipment, PrimaryEquipment.Unspecified)
            } else {
                listOf(sourceEquipment)
            }
            ExerciseMergeCompatibility.RequiresEquipmentConfirmation(
                options = options,
                defaultEquipment = sourceEquipment,
            )
        }
        else -> ExerciseMergeCompatibility.Incompatible
    }
}

internal fun compatibleMergeTargets(
    source: Exercise.Custom,
    catalog: List<Exercise>,
): List<Exercise> = catalog.filter { target ->
    evaluateExerciseMergeCompatibility(source, target) != ExerciseMergeCompatibility.Incompatible
}

internal fun isVariantMergeCompatible(
    sourceIsPerSideSet: Boolean,
    targetIsPerSideSet: Boolean,
): Boolean = sourceIsPerSideSet == targetIsPerSideSet

internal fun compatibleTargetVariantsForExerciseMerge(
    sourceVariant: ExerciseVariant,
    targetExercise: Exercise,
): List<ExerciseVariant> {
    if (targetExercise.isArchived) return emptyList()
    val candidates = buildList<ExerciseVariant> {
        add(targetExercise.baseVariant)
        addAll(targetExercise.namedVariants.filter { !it.isArchived })
    }
    return candidates.filter { isVariantMergeCompatible(sourceVariant.isPerSideSet, it.isPerSideSet) }
}

internal fun compatibleTargetVariantsForSameExercise(
    sourceVariant: ExerciseVariant,
    exercise: Exercise,
): List<ExerciseVariant> {
    if (exercise.isArchived) return emptyList()
    if (sourceVariant !is ExerciseVariant.Named.Custom || sourceVariant.isArchived) return emptyList()
    val candidates = buildList<ExerciseVariant> {
        add(exercise.baseVariant)
        addAll(exercise.namedVariants.filter { !it.isArchived && it.id != sourceVariant.id })
    }
    return candidates.filter { isVariantMergeCompatible(sourceVariant.isPerSideSet, it.isPerSideSet) }
}

internal fun defaultExerciseMergeMappings(
    source: Exercise.Custom,
    target: Exercise,
): Map<String, VariantMergeAction> {
    val takenNames = target.namedVariants.mapTo(mutableSetOf()) { normalizeMergeVariantName(it.name) }
    val sourceVariants = buildList<ExerciseVariant> {
        add(source.baseVariant)
        addAll(source.namedVariants)
    }
    return buildMap {
        for (variant in sourceVariants) {
            val compatibleTargets = compatibleTargetVariantsForExerciseMerge(variant, target)
            if (variant is ExerciseVariant.Base && target.baseVariant in compatibleTargets) {
                put(variant.id, VariantMergeAction.MergeInto(target.baseVariant.id))
            } else if (compatibleTargets.isNotEmpty()) {
                put(variant.id, VariantMergeAction.MergeInto(compatibleTargets.first().id))
            } else {
                val baseName = when (variant) {
                    is ExerciseVariant.Base -> source.name
                    is ExerciseVariant.Named -> variant.name
                }.trim().ifEmpty { source.name.trim() }
                val uniqueName = suggestUniqueVariantName(baseName, takenNames)
                takenNames += normalizeMergeVariantName(uniqueName)
                put(variant.id, VariantMergeAction.TransferAsNew(uniqueName))
            }
        }
    }
}

internal fun validateExerciseMergeMappings(
    source: Exercise.Custom,
    target: Exercise,
    mappings: Map<String, VariantMergeAction>,
): MergeMappingValidationResult {
    val sourceVariants = buildList<ExerciseVariant> {
        add(source.baseVariant)
        addAll(source.namedVariants)
    }
    val activeTargetVariantsById = buildMap<String, ExerciseVariant> {
        put(target.baseVariant.id, target.baseVariant)
        target.namedVariants.filter { !it.isArchived }.forEach { put(it.id, it) }
    }
    val takenNames = target.namedVariants.mapTo(mutableSetOf()) { normalizeMergeVariantName(it.name) }

    for (sourceVariant in sourceVariants) {
        val action = mappings[sourceVariant.id]
            ?: return MergeMappingValidationResult.MissingMapping(sourceVariant.id)
        when (action) {
            is VariantMergeAction.MergeInto -> {
                val targetVariant = activeTargetVariantsById[action.targetVariantId]
                if (targetVariant == null || !isVariantMergeCompatible(sourceVariant.isPerSideSet, targetVariant.isPerSideSet)) {
                    return MergeMappingValidationResult.IncompatibleTargetVariant(sourceVariant.id, action.targetVariantId)
                }
            }
            is VariantMergeAction.TransferAsNew -> {
                val trimmed = action.name.trim()
                if (trimmed.isEmpty()) {
                    return MergeMappingValidationResult.BlankTransferName(sourceVariant.id)
                }
                val normalized = normalizeMergeVariantName(trimmed)
                if (!takenNames.add(normalized)) {
                    return MergeMappingValidationResult.DuplicateTransferName(sourceVariant.id, trimmed)
                }
            }
        }
    }
    return MergeMappingValidationResult.Valid
}

internal fun normalizeMergeVariantName(name: String): String =
    name.trim().lowercase().replace('ё', 'е')

private fun suggestUniqueVariantName(
    baseName: String,
    takenNormalizedNames: Set<String>,
): String {
    if (normalizeMergeVariantName(baseName) !in takenNormalizedNames) return baseName
    var suffix = 2
    while (true) {
        val candidate = "$baseName ($suffix)"
        if (normalizeMergeVariantName(candidate) !in takenNormalizedNames) return candidate
        suffix++
    }
}
