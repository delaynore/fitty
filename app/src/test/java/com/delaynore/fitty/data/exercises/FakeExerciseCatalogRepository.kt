package com.delaynore.fitty.data.exercises

import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExercisePersonalOverrides
import com.delaynore.fitty.domain.ExerciseVariant
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.VariantPersonalOverrides
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.catalogExerciseComparator
import com.delaynore.fitty.domain.exerciseComparator
import com.delaynore.fitty.domain.normalizeEquipmentSelection
import com.delaynore.fitty.domain.normalizeExerciseName
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

internal class FakeExerciseCatalogRepository : ExerciseCatalogRepository {
    override val allExercises = MutableStateFlow(emptyList<CatalogExercise>())
    val customDomainExercises = MutableStateFlow(emptyList<Exercise.Custom>())
    val builtInDomainExercises = MutableStateFlow(emptyList<Exercise.BuiltIn>())

    override val exercises: Flow<List<Exercise>> = kotlinx.coroutines.flow.combine(
        builtInDomainExercises,
        customDomainExercises,
        allExercises,
    ) { builtIns, customs, legacy ->
        val domain = if (builtIns.isEmpty() && customs.isEmpty() && legacy.isNotEmpty()) {
            val builtInById = BuiltInExercises.exercises.associateBy(Exercise.BuiltIn::id)
            legacy.map { item ->
                if (!item.isCustom) {
                    builtInById[item.id] ?: item.toDomainCustomExercise()
                } else {
                    item.toDomainCustomExercise()
                }
            }
        } else {
            builtIns + customs
        }
        domain.sortedWith(exerciseComparator)
    }

    val usageByExerciseId = mutableMapOf<String, ExerciseUsage>()
    val usageByVariantId = mutableMapOf<String, VariantUsage>()
    var failUsage: Boolean = false
    var failDelete: Boolean = false
    private var nextId = 1
    private var nextVariantId = 1

    override fun observeExercise(exerciseId: String): Flow<Exercise?> =
        exercises.map { list -> list.firstOrNull { it.id == exerciseId } }

    override suspend fun findExercise(exerciseId: String): Exercise? =
        builtInDomainExercises.value.firstOrNull { it.id == exerciseId }
            ?: customDomainExercises.value.firstOrNull { it.id == exerciseId }

    override suspend fun create(
        name: String,
        type: ExerciseType,
        equipment: Set<Equipment>,
        primaryMuscle: MuscleGroup?,
        assistingMuscles: Set<MuscleGroup>,
        difficulty: TechniqueDifficulty?,
        technique: String?,
    ): CatalogExercise {
        val exercise = CatalogExercise(
            id = "custom:${nextId++}",
            name = name.trim(),
            type = type,
            equipment = normalizeEquipmentSelection(equipment),
            primaryMuscle = primaryMuscle,
            assistingMuscles = primaryMuscle?.let { assistingMuscles - it } ?: assistingMuscles,
            difficulty = difficulty,
            technique = technique?.trim()?.takeIf(String::isNotEmpty),
        )
        allExercises.value += exercise
        customDomainExercises.value += exercise.toDomainCustomExercise()
        return exercise
    }

    override suspend fun createCustomExercise(draft: CreateCustomExerciseDraft): Exercise.Custom {
        val id = "custom:${nextId++}"
        val created = Exercise.Custom(
            id = id,
            name = draft.name.trim(),
            type = draft.type,
            primaryEquipment = draft.primaryEquipment,
            weightRecordingMethod = draft.weightRecordingMethod,
            primaryMovement = draft.primaryMovement,
            properties = draft.properties,
            baseVariant = ExerciseVariant.Base(
                id = "$id:base",
                isBuiltIn = false,
                isPerSideSet = draft.baseIsPerSideSet,
            ),
            namedVariants = draft.namedVariants.map { variant ->
                ExerciseVariant.Named.Custom(
                    id = "$id:variant:${nextVariantId++}",
                    name = variant.name.trim(),
                    isPerSideSet = variant.isPerSideSet,
                    overrides = variant.overrides,
                )
            },
        )
        customDomainExercises.value += created
        allExercises.value = (allExercises.value + created.toLegacyCatalogExercise()).sortedWith(catalogExerciseComparator)
        return created
    }

    override suspend fun updateCustom(exercise: CatalogExercise): UpdateCustomExerciseResult {
        val existing = allExercises.value.find { it.id == exercise.id } ?: return UpdateCustomExerciseResult.NotFound
        if (exercise.type != existing.type && usageByExerciseId[exercise.id]?.isTypeLocked == true) {
            return UpdateCustomExerciseResult.TypeLocked
        }
        val normalized = exercise.copy(
            name = exercise.name.trim(),
            equipment = normalizeEquipmentSelection(exercise.equipment),
            assistingMuscles = exercise.primaryMuscle?.let { exercise.assistingMuscles - it }
                ?: exercise.assistingMuscles,
            technique = exercise.technique?.trim()?.takeIf(String::isNotEmpty),
        )
        allExercises.value = allExercises.value.map { if (it.id == normalized.id) normalized else it }
        customDomainExercises.value = customDomainExercises.value.map {
            if (it.id == normalized.id) normalized.toDomainCustomExercise(existing = it) else it
        }
        return UpdateCustomExerciseResult.Updated(normalized)
    }

    override suspend fun updateCustomExercise(exercise: Exercise.Custom): UpdateExerciseResult {
        val existing = customDomainExercises.value.find { it.id == exercise.id } ?: return UpdateExerciseResult.NotFound
        if (exercise.type != existing.type && usageByExerciseId[exercise.id]?.isTypeLocked == true) {
            return UpdateExerciseResult.TypeLocked
        }
        customDomainExercises.value = customDomainExercises.value.map { if (it.id == exercise.id) exercise else it }
        val legacy = exercise.toLegacyCatalogExercise()
        allExercises.value = allExercises.value.map { if (it.id == legacy.id) legacy else it }
        return UpdateExerciseResult.Updated(exercise)
    }

    override suspend fun updateCustomPrimaryEquipment(
        exerciseId: String,
        primaryEquipment: PrimaryEquipment,
        weightRecordingMethod: WeightRecordingMethod?,
    ): UpdateExerciseResult {
        val existing = customDomainExercises.value.find { it.id == exerciseId } ?: return UpdateExerciseResult.NotFound
        val updated = existing.withPrimaryEquipment(
            primaryEquipment = primaryEquipment,
            weightRecordingMethod = weightRecordingMethod ?: existing.weightRecordingMethod,
        )
        customDomainExercises.value = customDomainExercises.value.map { if (it.id == exerciseId) updated else it }
        val legacy = updated.toLegacyCatalogExercise()
        allExercises.value = allExercises.value.map { if (it.id == legacy.id) legacy else it }
        return UpdateExerciseResult.Updated(updated)
    }

    override suspend fun createCustomVariant(
        exerciseId: String,
        draft: CreateCustomVariantDraft,
    ): SaveCustomVariantResult {
        val existing: Exercise = builtInDomainExercises.value.find { it.id == exerciseId }
            ?: customDomainExercises.value.find { it.id == exerciseId }
            ?: return SaveCustomVariantResult.ExerciseNotFound
        val trimmedName = draft.name.trim()
        if (existing.namedVariants.any { normalizeExerciseName(it.name) == normalizeExerciseName(trimmedName) }) {
            return SaveCustomVariantResult.DuplicateName
        }
        val variant = ExerciseVariant.Named.Custom(
            id = "$exerciseId:variant:${nextVariantId++}",
            name = trimmedName,
            isPerSideSet = draft.isPerSideSet,
            overrides = draft.overrides,
        )
        val updated = when (existing) {
            is Exercise.BuiltIn -> {
                val next = existing.copy(namedVariants = existing.namedVariants + variant)
                builtInDomainExercises.value = builtInDomainExercises.value.map { if (it.id == exerciseId) next else it }
                next
            }
            is Exercise.Custom -> {
                val next = existing.copy(namedVariants = existing.namedVariants + variant)
                customDomainExercises.value = customDomainExercises.value.map { if (it.id == exerciseId) next else it }
                next
            }
        }
        return SaveCustomVariantResult.Saved(updated, variant)
    }

    override suspend fun updateCustomVariant(
        exerciseId: String,
        variant: ExerciseVariant.Named.Custom,
    ): SaveCustomVariantResult {
        val existing: Exercise = builtInDomainExercises.value.find { it.id == exerciseId }
            ?: customDomainExercises.value.find { it.id == exerciseId }
            ?: return SaveCustomVariantResult.ExerciseNotFound
        val previous = existing.namedVariants.find { it.id == variant.id }
            ?: return SaveCustomVariantResult.VariantNotFound
        if (existing.namedVariants.any {
                it.id != variant.id && normalizeExerciseName(it.name) == normalizeExerciseName(variant.name)
            }
        ) {
            return SaveCustomVariantResult.DuplicateName
        }
        if (previous.isPerSideSet != variant.isPerSideSet && usageByVariantId[variant.id]?.isPerSideLocked == true) {
            return SaveCustomVariantResult.PerSideLocked
        }
        val updated = when (existing) {
            is Exercise.BuiltIn -> {
                val next = existing.copy(
                    namedVariants = existing.namedVariants.map { if (it.id == variant.id) variant else it },
                )
                builtInDomainExercises.value = builtInDomainExercises.value.map { if (it.id == exerciseId) next else it }
                next
            }
            is Exercise.Custom -> {
                val next = existing.copy(
                    namedVariants = existing.namedVariants.map { if (it.id == variant.id) variant else it },
                )
                customDomainExercises.value = customDomainExercises.value.map { if (it.id == exerciseId) next else it }
                next
            }
        }
        return SaveCustomVariantResult.Saved(updated, variant)
    }

    override suspend fun deleteCustomVariant(exerciseId: String, variantId: String): DeleteCustomVariantResult {
        val existing: Exercise = builtInDomainExercises.value.find { it.id == exerciseId }
            ?: customDomainExercises.value.find { it.id == exerciseId }
            ?: return DeleteCustomVariantResult.NotFound
        if (existing.namedVariants.none { it.id == variantId }) return DeleteCustomVariantResult.NotFound
        val updated = when (existing) {
            is Exercise.BuiltIn -> {
                val next = existing.copy(namedVariants = existing.namedVariants.filterNot { it.id == variantId })
                builtInDomainExercises.value = builtInDomainExercises.value.map { if (it.id == exerciseId) next else it }
                next
            }
            is Exercise.Custom -> {
                val next = existing.copy(namedVariants = existing.namedVariants.filterNot { it.id == variantId })
                customDomainExercises.value = customDomainExercises.value.map { if (it.id == exerciseId) next else it }
                next
            }
        }
        return DeleteCustomVariantResult.Deleted(updated)
    }

    override suspend fun saveBuiltInExerciseOverrides(
        exerciseId: String,
        overrides: ExercisePersonalOverrides,
    ): BuiltInOverrideResult {
        val existing = builtInDomainExercises.value.find { it.id == exerciseId }
            ?: return BuiltInOverrideResult.NotFound
        val updated = existing.withExercisePersonalOverrides(overrides)
        builtInDomainExercises.value = builtInDomainExercises.value.map { if (it.id == exerciseId) updated else it }
        return BuiltInOverrideResult.Updated(updated)
    }

    override suspend fun resetBuiltInExerciseOverrides(exerciseId: String): BuiltInOverrideResult =
        saveBuiltInExerciseOverrides(exerciseId, ExercisePersonalOverrides.NONE)

    override suspend fun saveBuiltInVariantOverrides(
        exerciseId: String,
        variantId: String,
        overrides: VariantPersonalOverrides,
    ): BuiltInOverrideResult {
        val existing = builtInDomainExercises.value.find { it.id == exerciseId }
            ?: return BuiltInOverrideResult.NotFound
        if (existing.namedVariants.none { it is ExerciseVariant.Named.BuiltIn && it.id == variantId }) {
            return BuiltInOverrideResult.NotFound
        }
        val updated = existing.withVariantPersonalOverrides(variantId, overrides)
        builtInDomainExercises.value = builtInDomainExercises.value.map { if (it.id == exerciseId) updated else it }
        return BuiltInOverrideResult.Updated(updated)
    }

    override suspend fun resetBuiltInVariantOverrides(
        exerciseId: String,
        variantId: String,
    ): BuiltInOverrideResult = saveBuiltInVariantOverrides(exerciseId, variantId, VariantPersonalOverrides.NONE)

    override suspend fun resetAllBuiltInOverrides(exerciseId: String): BuiltInOverrideResult {
        val existing = builtInDomainExercises.value.find { it.id == exerciseId }
            ?: return BuiltInOverrideResult.NotFound
        val updated = existing.resetAllPersonalOverrides()
        builtInDomainExercises.value = builtInDomainExercises.value.map { if (it.id == exerciseId) updated else it }
        return BuiltInOverrideResult.Updated(updated)
    }

    override suspend fun usage(exerciseId: String): ExerciseUsage {
        if (failUsage) throw com.delaynore.fitty.domain.StorageException(RuntimeException("Simulated usage failure"))
        return usageByExerciseId[exerciseId] ?: ExerciseUsage()
    }

    override suspend fun variantUsage(variantId: String): VariantUsage {
        if (failUsage) throw com.delaynore.fitty.domain.StorageException(RuntimeException("Simulated usage failure"))
        return usageByVariantId[variantId] ?: VariantUsage()
    }

    override suspend fun deleteCustom(exerciseId: String): DeleteCustomExerciseResult {
        if (failDelete) throw com.delaynore.fitty.domain.StorageException(RuntimeException("Simulated delete failure"))
        val usages = usageByExerciseId[exerciseId]?.programDays.orEmpty()
        if (usages.isNotEmpty()) return DeleteCustomExerciseResult.BlockedByPrograms(usages)
        val existed = allExercises.value.any { it.id == exerciseId } ||
            customDomainExercises.value.any { it.id == exerciseId }
        if (!existed) return DeleteCustomExerciseResult.NotFound
        allExercises.value = allExercises.value.filterNot { it.id == exerciseId }
        customDomainExercises.value = customDomainExercises.value.filterNot { it.id == exerciseId }
        return DeleteCustomExerciseResult.Deleted
    }
}
