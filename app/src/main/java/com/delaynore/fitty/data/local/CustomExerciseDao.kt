package com.delaynore.fitty.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.domain.BodyWeightParticipation
import com.delaynore.fitty.domain.WeightRecordingMethod
import kotlinx.coroutines.flow.Flow

internal enum class OverrideState {
    INHERITED,
    OVERRIDDEN,
    CLEARED,
}

internal enum class PersonalOverrideState {
    NONE,
    OVERRIDDEN,
    CLEARED,
}

internal enum class VariantPersonalOverrideState {
    NONE,
    INHERITED,
    OVERRIDDEN,
    CLEARED,
}

@Entity(tableName = "custom_exercises")
internal data class CustomExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: ExerciseType,
    val primaryEquipment: String,
    val weightRecordingMethod: WeightRecordingMethod?,
    val primaryMovement: String?,
    val primaryMuscles: String,
    val assistingMuscles: String,
    val chestAccents: String,
    val additionalMovements: String,
    val additionalEquipment: String,
    val difficulty: TechniqueDifficulty?,
    val technique: String?,
    val baseVariantId: String,
    val baseVariantIsPerSideSet: Boolean,
    @androidx.room.ColumnInfo(defaultValue = "0")
    val isArchived: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "'UNSPECIFIED'")
    val bodyWeightParticipation: BodyWeightParticipation = BodyWeightParticipation.UNSPECIFIED,
)

@Entity(
    tableName = "custom_exercise_variants",
    indices = [
        Index("exerciseId"),
        Index(value = ["exerciseId", "position"]),
    ],
)
internal data class CustomExerciseVariantEntity(
    @PrimaryKey val id: String,
    val exerciseId: String,
    val position: Int,
    val name: String,
    val isPerSideSet: Boolean,
    val musclesState: OverrideState,
    val primaryMuscles: String?,
    val assistingMuscles: String?,
    val chestAccents: String?,
    val additionalMovementsState: OverrideState,
    val additionalMovements: String?,
    val additionalEquipmentState: OverrideState,
    val additionalEquipment: String?,
    val difficultyState: OverrideState,
    val difficulty: TechniqueDifficulty?,
    val techniqueState: OverrideState,
    val technique: String?,
    @androidx.room.ColumnInfo(defaultValue = "0")
    val isArchived: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "'INHERITED'")
    val bodyWeightParticipationState: OverrideState = OverrideState.INHERITED,
    val bodyWeightParticipation: BodyWeightParticipation? = null,
)

@Entity(tableName = "built_in_exercise_overrides")
internal data class BuiltInExerciseOverrideEntity(
    @PrimaryKey val exerciseId: String,
    val musclesState: PersonalOverrideState,
    val primaryMuscles: String?,
    val assistingMuscles: String?,
    val chestAccents: String?,
    val additionalMovementsState: PersonalOverrideState,
    val additionalMovements: String?,
    val additionalEquipmentState: PersonalOverrideState,
    val additionalEquipment: String?,
    val difficultyState: PersonalOverrideState,
    val difficulty: TechniqueDifficulty?,
    val techniqueState: PersonalOverrideState,
    val technique: String?,
    @androidx.room.ColumnInfo(defaultValue = "0")
    val isArchived: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "'NONE'")
    val bodyWeightParticipationState: PersonalOverrideState = PersonalOverrideState.NONE,
    val bodyWeightParticipation: BodyWeightParticipation? = null,
)

@Entity(
    tableName = "built_in_variant_overrides",
    indices = [Index("exerciseId")],
)
internal data class BuiltInVariantOverrideEntity(
    @PrimaryKey val variantId: String,
    val exerciseId: String,
    val musclesState: VariantPersonalOverrideState,
    val primaryMuscles: String?,
    val assistingMuscles: String?,
    val chestAccents: String?,
    val additionalMovementsState: VariantPersonalOverrideState,
    val additionalMovements: String?,
    val additionalEquipmentState: VariantPersonalOverrideState,
    val additionalEquipment: String?,
    val difficultyState: VariantPersonalOverrideState,
    val difficulty: TechniqueDifficulty?,
    val techniqueState: VariantPersonalOverrideState,
    val technique: String?,
    @androidx.room.ColumnInfo(defaultValue = "0")
    val isArchived: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "'NONE'")
    val bodyWeightParticipationState: VariantPersonalOverrideState = VariantPersonalOverrideState.NONE,
    val bodyWeightParticipation: BodyWeightParticipation? = null,
)

internal data class StoredCustomExercise(
    @Embedded val exercise: CustomExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "exerciseId")
    val namedVariants: List<CustomExerciseVariantEntity>,
)

internal fun StoredCustomExercise.orderedVariants(): List<CustomExerciseVariantEntity> =
    namedVariants.sortedWith(compareBy(CustomExerciseVariantEntity::position, CustomExerciseVariantEntity::id))

@Dao
internal interface CustomExerciseDao {
    @Transaction
    @Query("SELECT * FROM custom_exercises")
    fun observeAllCustomExercises(): Flow<List<StoredCustomExercise>>

    @Transaction
    @Query("SELECT * FROM custom_exercises WHERE id = :id")
    fun observeCustomExercise(id: String): Flow<StoredCustomExercise?>

    @Transaction
    @Query("SELECT * FROM custom_exercises WHERE id = :id")
    suspend fun findCustomExercise(id: String): StoredCustomExercise?

    @Query("SELECT * FROM custom_exercises WHERE id = :id")
    suspend fun findById(id: String): CustomExerciseEntity?

    @Query("SELECT * FROM custom_exercise_variants WHERE exerciseId = :exerciseId ORDER BY position, id")
    fun observeVariantsForExercise(exerciseId: String): Flow<List<CustomExerciseVariantEntity>>

    @Query("SELECT * FROM custom_exercise_variants WHERE exerciseId = :exerciseId ORDER BY position, id")
    suspend fun variantsForExercise(exerciseId: String): List<CustomExerciseVariantEntity>

    @Query("SELECT * FROM custom_exercise_variants WHERE exerciseId NOT LIKE 'custom:%' ORDER BY exerciseId, position, id")
    fun observeBuiltInCustomVariants(): Flow<List<CustomExerciseVariantEntity>>

    @Query("SELECT * FROM custom_exercise_variants WHERE id = :variantId")
    suspend fun findVariantById(variantId: String): CustomExerciseVariantEntity?

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM custom_exercise_variants WHERE exerciseId = :exerciseId")
    suspend fun nextVariantPosition(exerciseId: String): Int

    @Insert
    suspend fun insert(exercise: CustomExerciseEntity)

    @Update
    suspend fun update(exercise: CustomExerciseEntity)

    @Query("DELETE FROM custom_exercises WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Insert
    suspend fun insertVariant(variant: CustomExerciseVariantEntity)

    @Insert
    suspend fun insertVariants(variants: List<CustomExerciseVariantEntity>)

    @Update
    suspend fun updateVariant(variant: CustomExerciseVariantEntity)

    @Update
    suspend fun updateVariants(variants: List<CustomExerciseVariantEntity>)

    @Query("DELETE FROM custom_exercise_variants WHERE id = :variantId")
    suspend fun deleteVariantById(variantId: String): Int

    @Query("DELETE FROM custom_exercise_variants WHERE exerciseId = :exerciseId")
    suspend fun deleteVariantsForExercise(exerciseId: String)

    @Transaction
    suspend fun deleteCustomExerciseWithVariants(id: String): Int {
        deleteVariantsForExercise(id)
        return deleteById(id)
    }

    @Query("SELECT * FROM built_in_exercise_overrides")
    fun observeBuiltInExerciseOverrides(): Flow<List<BuiltInExerciseOverrideEntity>>

    @Query("SELECT * FROM built_in_exercise_overrides WHERE exerciseId = :exerciseId")
    fun observeBuiltInExerciseOverride(exerciseId: String): Flow<BuiltInExerciseOverrideEntity?>

    @Query("SELECT * FROM built_in_exercise_overrides WHERE exerciseId = :exerciseId")
    suspend fun findBuiltInExerciseOverride(exerciseId: String): BuiltInExerciseOverrideEntity?

    @Upsert
    suspend fun upsertBuiltInExerciseOverride(entity: BuiltInExerciseOverrideEntity)

    @Query("DELETE FROM built_in_exercise_overrides WHERE exerciseId = :exerciseId")
    suspend fun deleteBuiltInExerciseOverride(exerciseId: String)

    @Query("SELECT * FROM built_in_variant_overrides")
    fun observeBuiltInVariantOverrides(): Flow<List<BuiltInVariantOverrideEntity>>

    @Query("SELECT * FROM built_in_variant_overrides WHERE exerciseId = :exerciseId")
    fun observeBuiltInVariantOverridesForExercise(exerciseId: String): Flow<List<BuiltInVariantOverrideEntity>>

    @Query("SELECT * FROM built_in_variant_overrides WHERE exerciseId = :exerciseId")
    suspend fun builtInVariantOverridesForExercise(exerciseId: String): List<BuiltInVariantOverrideEntity>

    @Query("SELECT * FROM built_in_variant_overrides WHERE variantId = :variantId")
    suspend fun findBuiltInVariantOverride(variantId: String): BuiltInVariantOverrideEntity?

    @Upsert
    suspend fun upsertBuiltInVariantOverride(entity: BuiltInVariantOverrideEntity)

    @Query("DELETE FROM built_in_variant_overrides WHERE variantId = :variantId")
    suspend fun deleteBuiltInVariantOverride(variantId: String)

    @Query("DELETE FROM built_in_variant_overrides WHERE exerciseId = :exerciseId")
    suspend fun deleteBuiltInVariantOverridesForExercise(exerciseId: String)
}
