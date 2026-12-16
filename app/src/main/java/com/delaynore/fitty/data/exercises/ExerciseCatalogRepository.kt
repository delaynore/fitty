package com.delaynore.fitty.data.exercises

import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseOverridableProperties
import com.delaynore.fitty.domain.ExercisePersonalOverrides
import com.delaynore.fitty.domain.ExerciseVariant
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.VariantMergeAction
import com.delaynore.fitty.domain.VariantOverrides
import com.delaynore.fitty.domain.VariantPersonalOverrides
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.recommendedWeightRecordingMethod
import kotlinx.coroutines.flow.Flow

internal data class ExerciseProgramUsage(
    val programId: Long,
    val programName: String,
    val dayId: Long,
    val dayName: String,
)

internal data class ExerciseUsage(
    val programDays: List<ExerciseProgramUsage> = emptyList(),
    val usedInActiveWorkout: Boolean = false,
    val usedInHistory: Boolean = false,
) {
    val usedInPrograms: Boolean
        get() = programDays.isNotEmpty()

    val isTypeLocked: Boolean
        get() = usedInPrograms || usedInActiveWorkout || usedInHistory
}

internal data class VariantUsage(
    val usedInPrograms: Boolean = false,
    val usedInActiveWorkout: Boolean = false,
    val usedInHistory: Boolean = false,
) {
    val isPerSideLocked: Boolean
        get() = usedInPrograms || usedInActiveWorkout || usedInHistory
}

internal sealed interface DeleteCustomExerciseResult {
    data object Deleted : DeleteCustomExerciseResult
    data class BlockedByPrograms(val usages: List<ExerciseProgramUsage>) : DeleteCustomExerciseResult
    data object BlockedByHistory : DeleteCustomExerciseResult
    data object NotFound : DeleteCustomExerciseResult
}

internal sealed interface ArchiveExerciseResult {
    data object Archived : ArchiveExerciseResult
    data class BlockedByPrograms(val usages: List<ExerciseProgramUsage>) : ArchiveExerciseResult
    data object NotFound : ArchiveExerciseResult
}

internal sealed interface RestoreExerciseResult {
    data object Restored : RestoreExerciseResult
    data object NotFound : RestoreExerciseResult
}

internal sealed interface ArchiveVariantResult {
    data class Archived(val exercise: Exercise) : ArchiveVariantResult
    data class BlockedByPrograms(val usages: List<ExerciseProgramUsage>) : ArchiveVariantResult
    data object NotFound : ArchiveVariantResult
}

internal sealed interface RestoreVariantResult {
    data class Restored(val exercise: Exercise) : RestoreVariantResult
    data object NotFound : RestoreVariantResult
}

internal sealed interface UpdateCustomExerciseResult {
    data class Updated(val exercise: CatalogExercise) : UpdateCustomExerciseResult
    data object TypeLocked : UpdateCustomExerciseResult
    data object NotFound : UpdateCustomExerciseResult
}

internal data class CreateCustomVariantDraft(
    val name: String,
    val isPerSideSet: Boolean = false,
    val overrides: VariantOverrides = VariantOverrides.ALL_INHERITED,
)

internal data class CreateCustomExerciseDraft(
    val name: String,
    val type: ExerciseType,
    val primaryEquipment: PrimaryEquipment = PrimaryEquipment.Unspecified,
    val weightRecordingMethod: WeightRecordingMethod? = recommendedWeightRecordingMethod(type, primaryEquipment),
    val primaryMovement: MovementSelection? = null,
    val properties: ExerciseOverridableProperties = ExerciseOverridableProperties.EMPTY,
    val baseIsPerSideSet: Boolean = false,
    val namedVariants: List<CreateCustomVariantDraft> = emptyList(),
)

internal sealed interface UpdateExerciseResult {
    data class Updated(val exercise: Exercise.Custom) : UpdateExerciseResult
    data object TypeLocked : UpdateExerciseResult
    data object NotFound : UpdateExerciseResult
}

internal sealed interface SaveCustomVariantResult {
    data class Saved(val exercise: Exercise, val variant: ExerciseVariant.Named.Custom) : SaveCustomVariantResult
    data object ExerciseNotFound : SaveCustomVariantResult
    data object VariantNotFound : SaveCustomVariantResult
    data object DuplicateName : SaveCustomVariantResult
    data object PerSideLocked : SaveCustomVariantResult
}

internal sealed interface DeleteCustomVariantResult {
    data class Deleted(val exercise: Exercise) : DeleteCustomVariantResult
    data class BlockedByPrograms(val usages: List<ExerciseProgramUsage>) : DeleteCustomVariantResult
    data object BlockedByHistory : DeleteCustomVariantResult
    data object NotFound : DeleteCustomVariantResult
}

internal sealed interface BuiltInOverrideResult {
    data class Updated(val exercise: Exercise.BuiltIn) : BuiltInOverrideResult
    data object NotFound : BuiltInOverrideResult
}

internal sealed interface MergeExerciseResult {
    data class Merged(val targetExerciseId: String) : MergeExerciseResult
    data object BlockedByActiveWorkout : MergeExerciseResult
    data object Incompatible : MergeExerciseResult
    data object InvalidMapping : MergeExerciseResult
    data object NotFound : MergeExerciseResult
}

internal sealed interface MergeVariantResult {
    data class Merged(val exercise: Exercise) : MergeVariantResult
    data object BlockedByActiveWorkout : MergeVariantResult
    data object Incompatible : MergeVariantResult
    data object NotFound : MergeVariantResult
}

internal interface ExerciseCatalogRepository {
    val allExercises: Flow<List<CatalogExercise>>
    val exercises: Flow<List<Exercise>>
    val archivedExercises: Flow<List<Exercise>>
    fun observeExercise(exerciseId: String): Flow<Exercise?>
    suspend fun findExercise(exerciseId: String): Exercise?
    suspend fun create(
        name: String,
        type: ExerciseType,
        equipment: Set<Equipment> = emptySet(),
        primaryMuscle: MuscleGroup? = null,
        assistingMuscles: Set<MuscleGroup> = emptySet(),
        difficulty: TechniqueDifficulty? = null,
        technique: String? = null,
    ): CatalogExercise
    suspend fun createCustomExercise(draft: CreateCustomExerciseDraft): Exercise.Custom
    suspend fun updateCustom(exercise: CatalogExercise): UpdateCustomExerciseResult
    suspend fun updateCustomExercise(exercise: Exercise.Custom): UpdateExerciseResult
    suspend fun updateCustomPrimaryEquipment(
        exerciseId: String,
        primaryEquipment: PrimaryEquipment,
        weightRecordingMethod: WeightRecordingMethod? = null,
    ): UpdateExerciseResult
    suspend fun createCustomVariant(exerciseId: String, draft: CreateCustomVariantDraft): SaveCustomVariantResult
    suspend fun updateCustomVariant(exerciseId: String, variant: ExerciseVariant.Named.Custom): SaveCustomVariantResult
    suspend fun deleteCustomVariant(exerciseId: String, variantId: String): DeleteCustomVariantResult
    suspend fun saveBuiltInExerciseOverrides(
        exerciseId: String,
        overrides: ExercisePersonalOverrides,
    ): BuiltInOverrideResult
    suspend fun resetBuiltInExerciseOverrides(exerciseId: String): BuiltInOverrideResult
    suspend fun saveBuiltInVariantOverrides(
        exerciseId: String,
        variantId: String,
        overrides: VariantPersonalOverrides,
    ): BuiltInOverrideResult
    suspend fun resetBuiltInVariantOverrides(exerciseId: String, variantId: String): BuiltInOverrideResult
    suspend fun resetAllBuiltInOverrides(exerciseId: String): BuiltInOverrideResult
    suspend fun usage(exerciseId: String): ExerciseUsage
    suspend fun variantUsage(exerciseId: String, variantId: String): ExerciseUsage
    suspend fun variantUsage(variantId: String): VariantUsage
    suspend fun deleteCustom(exerciseId: String): DeleteCustomExerciseResult
    suspend fun archiveExercise(exerciseId: String): ArchiveExerciseResult
    suspend fun restoreExercise(exerciseId: String): RestoreExerciseResult
    suspend fun archiveVariant(exerciseId: String, variantId: String): ArchiveVariantResult
    suspend fun restoreVariant(exerciseId: String, variantId: String): RestoreVariantResult
    suspend fun mergeExercise(
        sourceExerciseId: String,
        targetExerciseId: String,
        variantMappings: Map<String, VariantMergeAction>,
        confirmedTargetPrimaryEquipment: PrimaryEquipment? = null,
    ): MergeExerciseResult
    suspend fun mergeVariant(
        exerciseId: String,
        sourceVariantId: String,
        targetVariantId: String,
    ): MergeVariantResult
}
