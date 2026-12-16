package com.delaynore.fitty.data.exercises

import androidx.room.withTransaction
import com.delaynore.fitty.data.local.BuiltInExerciseOverrideEntity
import com.delaynore.fitty.data.local.BuiltInVariantOverrideEntity
import com.delaynore.fitty.data.local.CustomExerciseVariantEntity
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.local.StoredExerciseProgramUsage
import com.delaynore.fitty.data.local.runStorageOperation
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseMergeCompatibility
import com.delaynore.fitty.domain.ExerciseOverridableProperties
import com.delaynore.fitty.domain.ExercisePersonalOverrides
import com.delaynore.fitty.domain.ExerciseVariant
import com.delaynore.fitty.domain.MergeMappingValidationResult
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.PersonalPropertyOverride
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.VariantMergeAction
import com.delaynore.fitty.domain.VariantOverrides
import com.delaynore.fitty.domain.VariantPersonalOverrides
import com.delaynore.fitty.domain.VariantPropertyOverride
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.catalogExerciseComparator
import com.delaynore.fitty.domain.compatibleTargetVariantsForSameExercise
import com.delaynore.fitty.domain.evaluateExerciseMergeCompatibility
import com.delaynore.fitty.domain.excludePrimaryFromAdditional
import com.delaynore.fitty.domain.exerciseComparator
import com.delaynore.fitty.domain.normalizeExerciseName
import com.delaynore.fitty.domain.validateExerciseMergeMappings
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

internal class RoomExerciseCatalogRepository(
    private val database: FittyDatabase,
    private val builtInTemplates: List<Exercise.BuiltIn> = BuiltInExercises.exercises,
) : ExerciseCatalogRepository {
    private val custom = database.customExercises()
    private val programs = database.programs()
    private val workouts = database.workouts()
    private val builtInById = builtInTemplates.associateBy(Exercise.BuiltIn::id)

    private val allDomainExercises: Flow<List<Exercise>> = combine(
        custom.observeAllCustomExercises(),
        custom.observeBuiltInCustomVariants(),
        custom.observeBuiltInExerciseOverrides(),
        custom.observeBuiltInVariantOverrides(),
    ) { customExercises, builtInCustomVariants, exerciseOverrides, variantOverrides ->
        val customVariantsByExercise = builtInCustomVariants.groupBy { it.exerciseId }
        val exerciseOverridesById = exerciseOverrides.associateBy { it.exerciseId }
        val variantOverridesByExercise = variantOverrides.groupBy { it.exerciseId }

        val builtIns = builtInTemplates.map { template ->
            assembleBuiltInExercise(
                template = template,
                exerciseOverride = exerciseOverridesById[template.id],
                variantOverrides = variantOverridesByExercise[template.id].orEmpty(),
                customVariants = customVariantsByExercise[template.id].orEmpty(),
            )
        }
        (builtIns + customExercises.map { it.toDomain() }).sortedWith(exerciseComparator)
    }

    override val exercises: Flow<List<Exercise>> = allDomainExercises.map { list ->
        list.filterNot(Exercise::isArchived).map { it.withOnlyActiveVariants() }
    }

    override val archivedExercises: Flow<List<Exercise>> = allDomainExercises.map { list ->
        list.filter { it.isArchived || it.namedVariants.any(ExerciseVariant.Named::isArchived) }
    }

    override val allExercises: Flow<List<CatalogExercise>> = exercises.map { list ->
        list.map(Exercise::toLegacyCatalogExercise).sortedWith(catalogExerciseComparator)
    }

    override fun observeExercise(exerciseId: String): Flow<Exercise?> {
        val template = builtInById[exerciseId]
        return if (template != null) {
            combine(
                custom.observeBuiltInExerciseOverride(exerciseId),
                custom.observeBuiltInVariantOverridesForExercise(exerciseId),
                custom.observeVariantsForExercise(exerciseId),
            ) { exerciseOverride, variantOverrides, customVariants ->
                assembleBuiltInExercise(
                    template = template,
                    exerciseOverride = exerciseOverride,
                    variantOverrides = variantOverrides,
                    customVariants = customVariants,
                )
            }
        } else {
            custom.observeCustomExercise(exerciseId).map { it?.toDomain() }
        }
    }

    override suspend fun findExercise(exerciseId: String): Exercise? = runStorageOperation {
        database.withTransaction {
            loadExercise(exerciseId)
        }
    }

    override suspend fun create(
        name: String,
        type: ExerciseType,
        equipment: Set<Equipment>,
        primaryMuscle: MuscleGroup?,
        assistingMuscles: Set<MuscleGroup>,
        difficulty: TechniqueDifficulty?,
        technique: String?,
    ): CatalogExercise = runStorageOperation {
        val id = "$CUSTOM_EXERCISE_ID_PREFIX${UUID.randomUUID()}"
        val legacy = CatalogExercise(
            id = id,
            name = name.trim(),
            type = type,
            equipment = equipment,
            primaryMuscle = primaryMuscle,
            assistingMuscles = assistingMuscles,
            difficulty = difficulty,
            technique = technique,
        )
        val domain = legacy.toDomainCustomExercise()
        custom.insert(domain.toEntity())
        domain.toLegacyCatalogExercise()
    }

    override suspend fun createCustomExercise(draft: CreateCustomExerciseDraft): Exercise.Custom = runStorageOperation {
        val id = "$CUSTOM_EXERCISE_ID_PREFIX${UUID.randomUUID()}"
        val exercise = Exercise.Custom(
            id = id,
            name = draft.name.trim(),
            type = draft.type,
            primaryEquipment = draft.primaryEquipment,
            weightRecordingMethod = draft.weightRecordingMethod,
            primaryMovement = draft.primaryMovement,
            properties = draft.properties.normalized(),
            baseVariant = ExerciseVariant.Base(
                id = "$id:base",
                isBuiltIn = false,
                isPerSideSet = draft.baseIsPerSideSet,
            ),
            namedVariants = draft.namedVariants.map { variantDraft ->
                ExerciseVariant.Named.Custom(
                    id = newVariantId(id),
                    name = variantDraft.name.trim(),
                    isPerSideSet = variantDraft.isPerSideSet,
                    overrides = variantDraft.overrides.normalized(),
                )
            },
        )
        database.withTransaction {
            custom.insert(exercise.toEntity())
            if (exercise.namedVariants.isNotEmpty()) {
                custom.insertVariants(
                    exercise.namedVariants.mapIndexed { index, variant ->
                        variant.toEntity(exerciseId = exercise.id, position = index)
                    },
                )
            }
        }
        exercise
    }

    override suspend fun updateCustom(exercise: CatalogExercise): UpdateCustomExerciseResult = runStorageOperation {
        require(exercise.isCustom)
        val trimmedName = exercise.name.trim()
        require(trimmedName.isNotEmpty())
        database.withTransaction {
            val existing = custom.findCustomExercise(exercise.id)?.toDomain()
                ?: return@withTransaction UpdateCustomExerciseResult.NotFound
            if (isTypeChangeBlocked(exercise.id, existing.type, exercise.type)) {
                return@withTransaction UpdateCustomExerciseResult.TypeLocked
            }
            val updated = exercise.toDomainCustomExercise(existing = existing)
            persistCustomExerciseUpdate(existing, updated)
            UpdateCustomExerciseResult.Updated(updated.toLegacyCatalogExercise())
        }
    }

    override suspend fun updateCustomExercise(exercise: Exercise.Custom): UpdateExerciseResult = runStorageOperation {
        require(exercise.isCustom)
        val normalized = exercise.normalized()
        database.withTransaction {
            val existing = custom.findCustomExercise(exercise.id)?.toDomain()
                ?: return@withTransaction UpdateExerciseResult.NotFound
            if (isTypeChangeBlocked(exercise.id, existing.type, normalized.type)) {
                return@withTransaction UpdateExerciseResult.TypeLocked
            }
            persistCustomExerciseUpdate(existing, normalized)
            UpdateExerciseResult.Updated(normalized)
        }
    }

    override suspend fun updateCustomPrimaryEquipment(
        exerciseId: String,
        primaryEquipment: PrimaryEquipment,
        weightRecordingMethod: WeightRecordingMethod?,
    ): UpdateExerciseResult = runStorageOperation {
        database.withTransaction {
            val stored = custom.findCustomExercise(exerciseId)
                ?: return@withTransaction UpdateExerciseResult.NotFound
            val existing = stored.toDomain()
            val resolvedMethod = weightRecordingMethod ?: existing.weightRecordingMethod
            val updated = existing.withPrimaryEquipment(
                primaryEquipment = primaryEquipment,
                weightRecordingMethod = resolvedMethod,
            )
            custom.update(updated.toEntity())
            val variantEntities = updated.namedVariants.mapIndexed { index, variant ->
                variant.toEntity(exerciseId = updated.id, position = index)
            }
            if (variantEntities.isNotEmpty()) {
                custom.updateVariants(variantEntities)
            }
            UpdateExerciseResult.Updated(updated)
        }
    }

    override suspend fun createCustomVariant(
        exerciseId: String,
        draft: CreateCustomVariantDraft,
    ): SaveCustomVariantResult = runStorageOperation {
        val trimmedName = draft.name.trim()
        require(trimmedName.isNotEmpty()) { "Variant name must not be blank" }
        database.withTransaction {
            val existingExercise = loadExercise(exerciseId)
                ?: return@withTransaction SaveCustomVariantResult.ExerciseNotFound
            if (hasVariantNameConflict(existingExercise, trimmedName, excludeVariantId = null)) {
                return@withTransaction SaveCustomVariantResult.DuplicateName
            }
            val variant = ExerciseVariant.Named.Custom(
                id = newVariantId(exerciseId),
                name = trimmedName,
                isPerSideSet = draft.isPerSideSet,
                overrides = draft.overrides.normalized(),
            )
            val updatedExercise = existingExercise.mapNamedVariants { it + variant }
            val position = custom.nextVariantPosition(exerciseId)
            custom.insertVariant(variant.toEntity(exerciseId = exerciseId, position = position))
            SaveCustomVariantResult.Saved(updatedExercise, variant)
        }
    }

    override suspend fun updateCustomVariant(
        exerciseId: String,
        variant: ExerciseVariant.Named.Custom,
    ): SaveCustomVariantResult = runStorageOperation {
        val normalizedVariant = variant.copy(
            name = variant.name.trim(),
            overrides = variant.overrides.normalized(),
        )
        database.withTransaction {
            val existingExercise = loadExercise(exerciseId)
                ?: return@withTransaction SaveCustomVariantResult.ExerciseNotFound
            val storedRow = custom.findVariantById(normalizedVariant.id)
                ?.takeIf { it.exerciseId == exerciseId }
                ?: return@withTransaction SaveCustomVariantResult.VariantNotFound
            if (hasVariantNameConflict(existingExercise, normalizedVariant.name, excludeVariantId = normalizedVariant.id)) {
                return@withTransaction SaveCustomVariantResult.DuplicateName
            }
            if (storedRow.isPerSideSet != normalizedVariant.isPerSideSet && isVariantPerSideLocked(normalizedVariant.id)) {
                return@withTransaction SaveCustomVariantResult.PerSideLocked
            }
            val updatedExercise = existingExercise.mapNamedVariants { variants ->
                variants.map { if (it.id == normalizedVariant.id) normalizedVariant else it }
            }
            custom.updateVariant(normalizedVariant.toEntity(exerciseId = exerciseId, position = storedRow.position))
            if (storedRow.name != normalizedVariant.name) {
                programs.renameCatalogVariant(
                    variantId = normalizedVariant.id,
                    name = "${existingExercise.name} — ${normalizedVariant.name}",
                )
            }
            SaveCustomVariantResult.Saved(updatedExercise, normalizedVariant)
        }
    }

    override suspend fun deleteCustomVariant(
        exerciseId: String,
        variantId: String,
    ): DeleteCustomVariantResult = runStorageOperation {
        database.withTransaction {
            val storedRow = custom.findVariantById(variantId)
                ?.takeIf { it.exerciseId == exerciseId }
                ?: return@withTransaction DeleteCustomVariantResult.NotFound
            val usages = programs.variantProgramUsages(variantId).map { it.toUsage() }
            if (usages.isNotEmpty()) {
                return@withTransaction DeleteCustomVariantResult.BlockedByPrograms(usages)
            }
            if (workouts.isVariantUsedInHistory(variantId)) {
                return@withTransaction DeleteCustomVariantResult.BlockedByHistory
            }
            custom.deleteVariantById(storedRow.id)
            val updatedExercise = loadExercise(exerciseId)
                ?: return@withTransaction DeleteCustomVariantResult.NotFound
            DeleteCustomVariantResult.Deleted(updatedExercise)
        }
    }

    override suspend fun saveBuiltInExerciseOverrides(
        exerciseId: String,
        overrides: ExercisePersonalOverrides,
    ): BuiltInOverrideResult = runStorageOperation {
        val normalized = overrides.normalized()
        database.withTransaction {
            val existing = loadBuiltInExercise(exerciseId)
                ?: return@withTransaction BuiltInOverrideResult.NotFound
            val updated = existing.withExercisePersonalOverrides(normalized)
            if (normalized.isEmpty && !existing.isArchived) {
                custom.deleteBuiltInExerciseOverride(exerciseId)
            } else {
                custom.upsertBuiltInExerciseOverride(
                    normalized.toEntity(exerciseId, isArchived = existing.isArchived),
                )
            }
            BuiltInOverrideResult.Updated(updated)
        }
    }

    override suspend fun resetBuiltInExerciseOverrides(exerciseId: String): BuiltInOverrideResult =
        saveBuiltInExerciseOverrides(exerciseId, ExercisePersonalOverrides.NONE)

    override suspend fun saveBuiltInVariantOverrides(
        exerciseId: String,
        variantId: String,
        overrides: VariantPersonalOverrides,
    ): BuiltInOverrideResult = runStorageOperation {
        val normalized = overrides.normalized()
        database.withTransaction {
            val existing = loadBuiltInExercise(exerciseId)
                ?: return@withTransaction BuiltInOverrideResult.NotFound
            val targetVariant = existing.namedVariants
                .filterIsInstance<ExerciseVariant.Named.BuiltIn>()
                .firstOrNull { it.id == variantId }
                ?: return@withTransaction BuiltInOverrideResult.NotFound
            val updated = existing.withVariantPersonalOverrides(targetVariant.id, normalized)
            if (normalized.isEmpty && !targetVariant.isArchived) {
                custom.deleteBuiltInVariantOverride(variantId)
            } else {
                custom.upsertBuiltInVariantOverride(
                    normalized.toEntity(exerciseId, variantId, isArchived = targetVariant.isArchived),
                )
            }
            BuiltInOverrideResult.Updated(updated)
        }
    }

    override suspend fun resetBuiltInVariantOverrides(
        exerciseId: String,
        variantId: String,
    ): BuiltInOverrideResult = saveBuiltInVariantOverrides(exerciseId, variantId, VariantPersonalOverrides.NONE)

    override suspend fun resetAllBuiltInOverrides(exerciseId: String): BuiltInOverrideResult = runStorageOperation {
        database.withTransaction {
            val existing = loadBuiltInExercise(exerciseId)
                ?: return@withTransaction BuiltInOverrideResult.NotFound
            val updated = existing.resetAllPersonalOverrides()
            if (existing.isArchived) {
                custom.upsertBuiltInExerciseOverride(
                    ExercisePersonalOverrides.NONE.toEntity(exerciseId, isArchived = true),
                )
            } else {
                custom.deleteBuiltInExerciseOverride(exerciseId)
            }
            val archivedVariantIds = existing.namedVariants
                .filterIsInstance<ExerciseVariant.Named.BuiltIn>()
                .filter { it.isArchived }
                .map { it.id }
            custom.deleteBuiltInVariantOverridesForExercise(exerciseId)
            for (archivedVariantId in archivedVariantIds) {
                custom.upsertBuiltInVariantOverride(
                    VariantPersonalOverrides.NONE.toEntity(exerciseId, archivedVariantId, isArchived = true),
                )
            }
            BuiltInOverrideResult.Updated(updated)
        }
    }

    override suspend fun usage(exerciseId: String): ExerciseUsage = runStorageOperation {
        database.withTransaction {
            ExerciseUsage(
                programDays = programs.exerciseProgramUsages(exerciseId).map { it.toUsage() },
                usedInActiveWorkout = workouts.isExerciseUsedInActiveWorkout(exerciseId),
                usedInHistory = workouts.isExerciseUsedInHistory(exerciseId),
            )
        }
    }

    override suspend fun variantUsage(exerciseId: String, variantId: String): ExerciseUsage = runStorageOperation {
        database.withTransaction {
            ExerciseUsage(
                programDays = programs.variantProgramUsages(variantId).map { it.toUsage() },
                usedInActiveWorkout = workouts.isVariantUsedInActiveWorkout(variantId),
                usedInHistory = workouts.isVariantUsedInHistory(variantId),
            )
        }
    }

    override suspend fun variantUsage(variantId: String): VariantUsage = runStorageOperation {
        database.withTransaction {
            VariantUsage(
                usedInPrograms = programs.isVariantUsedInPrograms(variantId),
                usedInActiveWorkout = workouts.isVariantUsedInActiveWorkout(variantId),
                usedInHistory = workouts.isVariantUsedInHistory(variantId),
            )
        }
    }

    override suspend fun deleteCustom(exerciseId: String): DeleteCustomExerciseResult = runStorageOperation {
        require(exerciseId.startsWith(CUSTOM_EXERCISE_ID_PREFIX))
        database.withTransaction {
            val usages = programs.exerciseProgramUsages(exerciseId).map { it.toUsage() }
            if (usages.isNotEmpty()) {
                DeleteCustomExerciseResult.BlockedByPrograms(usages)
            } else if (workouts.isExerciseUsedInHistory(exerciseId)) {
                DeleteCustomExerciseResult.BlockedByHistory
            } else if (custom.deleteCustomExerciseWithVariants(exerciseId) > 0) {
                DeleteCustomExerciseResult.Deleted
            } else {
                DeleteCustomExerciseResult.NotFound
            }
        }
    }

    override suspend fun archiveExercise(exerciseId: String): ArchiveExerciseResult = runStorageOperation {
        database.withTransaction {
            val usages = programs.exerciseProgramUsages(exerciseId).map { it.toUsage() }
            if (usages.isNotEmpty()) {
                return@withTransaction ArchiveExerciseResult.BlockedByPrograms(usages)
            }
            val builtIn = loadBuiltInExercise(exerciseId)
            if (builtIn != null) {
                custom.upsertBuiltInExerciseOverride(
                    builtIn.personalOverrides.toEntity(exerciseId, isArchived = true),
                )
                return@withTransaction ArchiveExerciseResult.Archived
            }
            val storedCustom = custom.findById(exerciseId)
                ?: return@withTransaction ArchiveExerciseResult.NotFound
            custom.update(storedCustom.copy(isArchived = true))
            ArchiveExerciseResult.Archived
        }
    }

    override suspend fun restoreExercise(exerciseId: String): RestoreExerciseResult = runStorageOperation {
        database.withTransaction {
            val builtIn = loadBuiltInExercise(exerciseId)
            if (builtIn != null) {
                if (builtIn.personalOverrides.isEmpty) {
                    custom.deleteBuiltInExerciseOverride(exerciseId)
                } else {
                    custom.upsertBuiltInExerciseOverride(
                        builtIn.personalOverrides.toEntity(exerciseId, isArchived = false),
                    )
                }
                return@withTransaction RestoreExerciseResult.Restored
            }
            val storedCustom = custom.findById(exerciseId)
                ?: return@withTransaction RestoreExerciseResult.NotFound
            custom.update(storedCustom.copy(isArchived = false))
            RestoreExerciseResult.Restored
        }
    }

    override suspend fun archiveVariant(exerciseId: String, variantId: String): ArchiveVariantResult =
        runStorageOperation {
            database.withTransaction {
                val usages = programs.variantProgramUsages(variantId).map { it.toUsage() }
                if (usages.isNotEmpty()) {
                    return@withTransaction ArchiveVariantResult.BlockedByPrograms(usages)
                }
                val storedCustomVariant = custom.findVariantById(variantId)?.takeIf { it.exerciseId == exerciseId }
                if (storedCustomVariant != null) {
                    custom.updateVariant(storedCustomVariant.copy(isArchived = true))
                    val updated = loadExercise(exerciseId)
                        ?: return@withTransaction ArchiveVariantResult.NotFound
                    return@withTransaction ArchiveVariantResult.Archived(updated)
                }
                val builtIn = loadBuiltInExercise(exerciseId)
                    ?: return@withTransaction ArchiveVariantResult.NotFound
                val builtInVariant = builtIn.namedVariants
                    .filterIsInstance<ExerciseVariant.Named.BuiltIn>()
                    .firstOrNull { it.id == variantId }
                    ?: return@withTransaction ArchiveVariantResult.NotFound
                custom.upsertBuiltInVariantOverride(
                    builtInVariant.personalOverrides.toEntity(exerciseId, variantId, isArchived = true),
                )
                val updated = loadBuiltInExercise(exerciseId)
                    ?: return@withTransaction ArchiveVariantResult.NotFound
                ArchiveVariantResult.Archived(updated)
            }
        }

    override suspend fun restoreVariant(exerciseId: String, variantId: String): RestoreVariantResult =
        runStorageOperation {
            database.withTransaction {
                val storedCustomVariant = custom.findVariantById(variantId)?.takeIf { it.exerciseId == exerciseId }
                if (storedCustomVariant != null) {
                    custom.updateVariant(storedCustomVariant.copy(isArchived = false))
                    val updated = loadExercise(exerciseId)
                        ?: return@withTransaction RestoreVariantResult.NotFound
                    return@withTransaction RestoreVariantResult.Restored(updated)
                }
                val builtIn = loadBuiltInExercise(exerciseId)
                    ?: return@withTransaction RestoreVariantResult.NotFound
                val builtInVariant = builtIn.namedVariants
                    .filterIsInstance<ExerciseVariant.Named.BuiltIn>()
                    .firstOrNull { it.id == variantId }
                    ?: return@withTransaction RestoreVariantResult.NotFound
                if (builtInVariant.personalOverrides.isEmpty) {
                    custom.deleteBuiltInVariantOverride(variantId)
                } else {
                    custom.upsertBuiltInVariantOverride(
                        builtInVariant.personalOverrides.toEntity(exerciseId, variantId, isArchived = false),
                    )
                }
                val updated = loadBuiltInExercise(exerciseId)
                    ?: return@withTransaction RestoreVariantResult.NotFound
                RestoreVariantResult.Restored(updated)
            }
        }

    override suspend fun mergeExercise(
        sourceExerciseId: String,
        targetExerciseId: String,
        variantMappings: Map<String, VariantMergeAction>,
        confirmedTargetPrimaryEquipment: PrimaryEquipment?,
    ): MergeExerciseResult = runStorageOperation {
        database.withTransaction {
            val source = custom.findCustomExercise(sourceExerciseId)?.toDomain()
                ?: return@withTransaction MergeExerciseResult.NotFound
            val target = loadExercise(targetExerciseId)
                ?: return@withTransaction MergeExerciseResult.NotFound

            val compatibility = evaluateExerciseMergeCompatibility(source, target)
            if (compatibility == ExerciseMergeCompatibility.Incompatible) {
                return@withTransaction MergeExerciseResult.Incompatible
            }
            if (compatibility is ExerciseMergeCompatibility.RequiresEquipmentConfirmation) {
                if (confirmedTargetPrimaryEquipment == null || confirmedTargetPrimaryEquipment !in compatibility.options) {
                    return@withTransaction MergeExerciseResult.Incompatible
                }
            }

            if (validateExerciseMergeMappings(source, target, variantMappings) != MergeMappingValidationResult.Valid) {
                return@withTransaction MergeExerciseResult.InvalidMapping
            }

            if (workouts.isExerciseUsedInActiveWorkout(source.id)) {
                return@withTransaction MergeExerciseResult.BlockedByActiveWorkout
            }

            val effectiveTargetPrimaryEquipment = if (
                target is Exercise.Custom &&
                confirmedTargetPrimaryEquipment != null &&
                confirmedTargetPrimaryEquipment != target.primaryEquipment
            ) {
                confirmedTargetPrimaryEquipment
            } else {
                target.primaryEquipment
            }

            if (target is Exercise.Custom &&
                effectiveTargetPrimaryEquipment != target.primaryEquipment
            ) {
                val storedTarget = custom.findById(target.id)
                    ?: return@withTransaction MergeExerciseResult.NotFound
                val prunedProperties = target.properties.copy(
                    additionalEquipment = excludePrimaryFromAdditional(
                        effectiveTargetPrimaryEquipment,
                        target.properties.additionalEquipment,
                    ),
                )
                val prunedNamedVariants = target.namedVariants.map { variant ->
                    val sanitizedOverrides = sanitizeVariantOverridesForTarget(
                        overrides = variant.overrides,
                        targetPrimaryEquipment = effectiveTargetPrimaryEquipment,
                        targetPrimaryMovement = target.primaryMovement,
                    )
                    if (sanitizedOverrides == variant.overrides) {
                        variant
                    } else {
                        variant.copy(overrides = sanitizedOverrides)
                    }
                }
                val updatedTarget = target.copy(
                    primaryEquipment = effectiveTargetPrimaryEquipment,
                    properties = prunedProperties,
                    namedVariants = prunedNamedVariants,
                    isArchived = storedTarget.isArchived,
                )
                custom.update(updatedTarget.toEntity())
                prunedNamedVariants.forEachIndexed { index, variant ->
                    if (variant != target.namedVariants[index]) {
                        val storedVariant = custom.findVariantById(variant.id)
                        if (storedVariant != null) {
                            custom.updateVariant(
                                variant.toEntity(
                                    exerciseId = target.id,
                                    position = storedVariant.position,
                                ),
                            )
                        }
                    }
                }
            }

            val sourceVariants = buildList<ExerciseVariant> {
                add(source.baseVariant)
                addAll(source.namedVariants)
            }
            var nextPosition = custom.nextVariantPosition(target.id)
            val resolvedTargets = mutableListOf<Triple<ExerciseVariant, String, String>>()
            for (sourceVariant in sourceVariants) {
                when (val action = variantMappings.getValue(sourceVariant.id)) {
                    is VariantMergeAction.MergeInto -> {
                        val targetDisplayName = target.resolveVariant(action.targetVariantId)?.displayName
                            ?: target.name
                        resolvedTargets += Triple(sourceVariant, action.targetVariantId, targetDisplayName)
                    }
                    is VariantMergeAction.TransferAsNew -> {
                        val trimmedName = action.name.trim()
                        val newVariantId = "${target.id}:variant:${UUID.randomUUID()}"
                        val overrides = when (sourceVariant) {
                            is ExerciseVariant.Base -> VariantOverrides.ALL_INHERITED
                            is ExerciseVariant.Named.Custom -> sanitizeVariantOverridesForTarget(
                                overrides = sourceVariant.overrides,
                                targetPrimaryEquipment = effectiveTargetPrimaryEquipment,
                                targetPrimaryMovement = target.primaryMovement,
                            )
                            is ExerciseVariant.Named.BuiltIn -> VariantOverrides.ALL_INHERITED
                        }
                        val newVariant = ExerciseVariant.Named.Custom(
                            id = newVariantId,
                            name = trimmedName,
                            isPerSideSet = sourceVariant.isPerSideSet,
                            overrides = overrides,
                        )
                        custom.insertVariant(
                            newVariant.toEntity(
                                exerciseId = target.id,
                                position = nextPosition++,
                            ),
                        )
                        val displayName = "${target.name} — $trimmedName"
                        resolvedTargets += Triple(sourceVariant, newVariantId, displayName)
                    }
                }
            }

            for ((sourceVariant, targetVariantId, targetDisplayName) in resolvedTargets) {
                programs.rebindProgramVariant(
                    sourceVariantId = sourceVariant.id,
                    targetExerciseId = target.id,
                    targetVariantId = targetVariantId,
                    targetDisplayName = targetDisplayName,
                )
                workouts.rebindHistoryVariant(
                    sourceVariantId = sourceVariant.id,
                    targetExerciseId = target.id,
                    targetVariantId = targetVariantId,
                )
                workouts.rebindHistoryOriginalVariant(
                    sourceVariantId = sourceVariant.id,
                    targetExerciseId = target.id,
                    targetVariantId = targetVariantId,
                )
                if (sourceVariant is ExerciseVariant.Base) {
                    programs.rebindProgramExerciseLegacyBase(
                        sourceExerciseId = source.id,
                        targetExerciseId = target.id,
                        targetVariantId = targetVariantId,
                        targetDisplayName = targetDisplayName,
                    )
                    workouts.rebindHistoryExerciseLegacyBase(
                        sourceExerciseId = source.id,
                        targetExerciseId = target.id,
                        targetVariantId = targetVariantId,
                    )
                    workouts.rebindHistoryOriginalExerciseLegacyBase(
                        sourceExerciseId = source.id,
                        targetExerciseId = target.id,
                        targetVariantId = targetVariantId,
                    )
                }
            }

            custom.deleteCustomExerciseWithVariants(source.id)
            MergeExerciseResult.Merged(targetExerciseId = target.id)
        }
    }

    override suspend fun mergeVariant(
        exerciseId: String,
        sourceVariantId: String,
        targetVariantId: String,
    ): MergeVariantResult = runStorageOperation {
        database.withTransaction {
            val exercise = loadExercise(exerciseId)
                ?: return@withTransaction MergeVariantResult.NotFound
            val sourceVariant = exercise.namedVariants.find { it.id == sourceVariantId }
                ?: return@withTransaction MergeVariantResult.NotFound
            val compatibleTargets = compatibleTargetVariantsForSameExercise(sourceVariant, exercise)
            val targetVariant = compatibleTargets.find { it.id == targetVariantId }
                ?: return@withTransaction MergeVariantResult.Incompatible

            if (workouts.isVariantUsedInActiveWorkout(sourceVariantId)) {
                return@withTransaction MergeVariantResult.BlockedByActiveWorkout
            }

            val targetDisplayName = exercise.resolveVariant(targetVariant.id)?.displayName
                ?: exercise.name
            programs.rebindProgramVariant(
                sourceVariantId = sourceVariantId,
                targetExerciseId = exercise.id,
                targetVariantId = targetVariant.id,
                targetDisplayName = targetDisplayName,
            )
            workouts.rebindHistoryVariant(
                sourceVariantId = sourceVariantId,
                targetExerciseId = exercise.id,
                targetVariantId = targetVariant.id,
            )
            workouts.rebindHistoryOriginalVariant(
                sourceVariantId = sourceVariantId,
                targetExerciseId = exercise.id,
                targetVariantId = targetVariant.id,
            )
            custom.deleteVariantById(sourceVariantId)
            val updated = loadExercise(exerciseId)
                ?: return@withTransaction MergeVariantResult.NotFound
            MergeVariantResult.Merged(updated)
        }
    }

    private suspend fun loadExercise(exerciseId: String): Exercise? =
        loadBuiltInExercise(exerciseId) ?: custom.findCustomExercise(exerciseId)?.toDomain()

    private suspend fun loadBuiltInExercise(exerciseId: String): Exercise.BuiltIn? {
        val template = builtInById[exerciseId] ?: return null
        return assembleBuiltInExercise(
            template = template,
            exerciseOverride = custom.findBuiltInExerciseOverride(exerciseId),
            variantOverrides = custom.builtInVariantOverridesForExercise(exerciseId),
            customVariants = custom.variantsForExercise(exerciseId),
        )
    }

    private fun assembleBuiltInExercise(
        template: Exercise.BuiltIn,
        exerciseOverride: BuiltInExerciseOverrideEntity?,
        variantOverrides: List<BuiltInVariantOverrideEntity>,
        customVariants: List<CustomExerciseVariantEntity>,
    ): Exercise.BuiltIn {
        val variantOverridesById = variantOverrides.associateBy { it.variantId }
        val builtInNamed = template.namedVariants.map { variant ->
            when (variant) {
                is ExerciseVariant.Named.BuiltIn -> {
                    val overrideEntity = variantOverridesById[variant.id]
                    if (overrideEntity != null) {
                        variant.copy(
                            personalOverrides = overrideEntity.toDomain(),
                            isArchived = overrideEntity.isArchived,
                        )
                    } else {
                        variant
                    }
                }
                is ExerciseVariant.Named.Custom -> variant
            }
        }
        return template.copy(
            personalOverrides = exerciseOverride?.toDomain() ?: template.personalOverrides,
            namedVariants = builtInNamed + customVariants.map(CustomExerciseVariantEntity::toDomain),
            isArchived = exerciseOverride?.isArchived == true,
        )
    }

    private fun Exercise.withOnlyActiveVariants(): Exercise = when (this) {
        is Exercise.Custom -> copy(namedVariants = namedVariants.filterNot(ExerciseVariant.Named::isArchived))
        is Exercise.BuiltIn -> copy(namedVariants = namedVariants.filterNot(ExerciseVariant.Named::isArchived))
    }

    private suspend fun isTypeChangeBlocked(
        exerciseId: String,
        existingType: ExerciseType,
        newType: ExerciseType,
    ): Boolean {
        if (existingType == newType) return false
        return programs.exerciseProgramUsages(exerciseId).isNotEmpty() ||
            workouts.isExerciseUsedInActiveWorkout(exerciseId) ||
            workouts.isExerciseUsedInHistory(exerciseId)
    }

    private suspend fun persistCustomExerciseUpdate(existing: Exercise.Custom, updated: Exercise.Custom) {
        custom.update(updated.toEntity())
        if (updated.namedVariants != existing.namedVariants) {
            custom.deleteVariantsForExercise(updated.id)
            if (updated.namedVariants.isNotEmpty()) {
                custom.insertVariants(
                    updated.namedVariants.mapIndexed { index, variant ->
                        variant.toEntity(exerciseId = updated.id, position = index)
                    },
                )
            }
        }
        if (existing.name != updated.name) {
            programs.renameCatalogExerciseBase(updated.id, updated.baseVariant.id, updated.name)
            updated.namedVariants.forEach { variant ->
                programs.renameCatalogVariant(
                    variantId = variant.id,
                    name = "${updated.name} — ${variant.name}",
                )
            }
        }
    }

    private suspend fun isVariantPerSideLocked(variantId: String): Boolean =
        programs.isVariantUsedInPrograms(variantId) ||
            workouts.isVariantUsedInActiveWorkout(variantId) ||
            workouts.isVariantUsedInHistory(variantId)

    private fun hasVariantNameConflict(
        exercise: Exercise,
        candidateName: String,
        excludeVariantId: String?,
    ): Boolean {
        val normalizedCandidate = normalizeExerciseName(candidateName)
        return exercise.namedVariants.any {
            !it.isArchived && it.id != excludeVariantId && normalizeExerciseName(it.name) == normalizedCandidate
        }
    }

    private fun Exercise.mapNamedVariants(
        transform: (List<ExerciseVariant.Named>) -> List<ExerciseVariant.Named>,
    ): Exercise = when (this) {
        is Exercise.Custom -> copy(
            namedVariants = transform(namedVariants).map { it as ExerciseVariant.Named.Custom },
        )
        is Exercise.BuiltIn -> copy(namedVariants = transform(namedVariants))
    }

    private fun newVariantId(exerciseId: String): String = "$exerciseId:variant:${UUID.randomUUID()}"
}

private fun ExerciseOverridableProperties.normalized(): ExerciseOverridableProperties = copy(
    technique = technique?.trim()?.takeIf(String::isNotEmpty),
)

private fun VariantPropertyOverride<String>.normalizedTechnique(): VariantPropertyOverride<String> = when (this) {
    VariantPropertyOverride.Inherited,
    VariantPropertyOverride.Cleared,
    -> this
    is VariantPropertyOverride.Overridden -> {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) VariantPropertyOverride.Cleared else VariantPropertyOverride.Overridden(trimmed)
    }
}

private fun VariantOverrides.normalized(): VariantOverrides = copy(
    technique = technique.normalizedTechnique(),
)

private fun ExercisePersonalOverrides.normalized(): ExercisePersonalOverrides = copy(
    technique = when (val current = technique) {
        PersonalPropertyOverride.None,
        PersonalPropertyOverride.Cleared,
        -> current
        is PersonalPropertyOverride.Overridden -> {
            val trimmed = current.value.trim()
            if (trimmed.isEmpty()) PersonalPropertyOverride.Cleared else PersonalPropertyOverride.Overridden(trimmed)
        }
    },
)

private fun VariantPersonalOverrides.normalized(): VariantPersonalOverrides = copy(
    technique = technique?.normalizedTechnique(),
)

private fun Exercise.Custom.normalized(): Exercise.Custom = copy(
    name = name.trim(),
    properties = properties.normalized(),
    namedVariants = namedVariants.map { variant ->
        variant.copy(
            name = variant.name.trim(),
            overrides = variant.overrides.normalized(),
        )
    },
)

private fun StoredExerciseProgramUsage.toUsage() = ExerciseProgramUsage(
    programId = programId,
    programName = programName,
    dayId = dayId,
    dayName = dayName,
)

private fun sanitizeVariantOverridesForTarget(
    overrides: VariantOverrides,
    targetPrimaryEquipment: PrimaryEquipment,
    targetPrimaryMovement: MovementSelection?,
): VariantOverrides {
    val sanitizedMovements = when (val m = overrides.additionalMovements) {
        is VariantPropertyOverride.Overridden -> {
            if (targetPrimaryMovement == null) {
                VariantPropertyOverride.Inherited
            } else {
                val filtered = m.value.filterNot { it == targetPrimaryMovement }.toSet()
                if (filtered.isEmpty()) VariantPropertyOverride.Inherited else VariantPropertyOverride.Overridden(filtered)
            }
        }
        else -> m
    }
    val sanitizedEquipment = when (val e = overrides.additionalEquipment) {
        is VariantPropertyOverride.Overridden -> {
            val filtered = excludePrimaryFromAdditional(targetPrimaryEquipment, e.value)
            if (filtered.isEmpty()) VariantPropertyOverride.Inherited else VariantPropertyOverride.Overridden(filtered)
        }
        else -> e
    }
    return overrides.copy(
        additionalMovements = sanitizedMovements,
        additionalEquipment = sanitizedEquipment,
    )
}
