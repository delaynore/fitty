package com.delaynore.fitty.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.restoreGoal
import com.delaynore.fitty.domain.LightWeekRule
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "training_programs")
internal data class TrainingProgramEntity(
    val name: String,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(defaultValue = "0") val alternatingWeeks: Boolean = false,
    @ColumnInfo(defaultValue = "'EASIER_SETS'") val lightWeekRule: LightWeekRule = LightWeekRule.EASIER_SETS,
)

@Entity(
    tableName = "training_days",
    foreignKeys = [ForeignKey(
        entity = TrainingProgramEntity::class,
        parentColumns = ["id"],
        childColumns = ["programId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("programId")],
)
internal data class TrainingDayEntity(
    val programId: Long,
    val name: String,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(defaultValue = "0") val position: Int = 0,
)

@Entity(
    tableName = "training_exercises",
    foreignKeys = [ForeignKey(
        entity = TrainingDayEntity::class,
        parentColumns = ["id"],
        childColumns = ["dayId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("dayId")],
)
internal data class TrainingExerciseEntity(
    val dayId: Long,
    val name: String,
    val recommendedSets: Int? = null,
    val recommendedRepetitions: Int? = null,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(defaultValue = "0") val position: Int = 0,
    val catalogExerciseId: String? = null,
    val catalogVariantId: String? = null,
    @ColumnInfo(defaultValue = "'WEIGHT_AND_REPS'") val type: ExerciseType = ExerciseType.WEIGHT_AND_REPS,
    val recommendedDurationSeconds: Int? = null,
    val recommendedDistanceMeters: Double? = null,
    @ColumnInfo(defaultValue = "1") val progressionEnabled: Boolean = true,
    val recommendedRepetitionsMax: Int? = null,
    @ColumnInfo(defaultValue = "0") val lightManualOverride: Boolean = false,
    val lightRecommendedSets: Int? = null,
    val lightRecommendedRepetitions: Int? = null,
    val lightRecommendedRepetitionsMax: Int? = null,
    val lightRecommendedDurationSeconds: Int? = null,
    val lightRecommendedDistanceMeters: Double? = null,
)

internal val TrainingExerciseEntity.goal
    get() = type.restoreGoal(
        repetitions = recommendedRepetitions,
        seconds = recommendedDurationSeconds,
        meters = recommendedDistanceMeters,
        repetitionsMax = recommendedRepetitionsMax,
    )

internal val TrainingExerciseEntity.lightGoal
    get() = type.restoreGoal(
        repetitions = lightRecommendedRepetitions,
        seconds = lightRecommendedDurationSeconds,
        meters = lightRecommendedDistanceMeters,
        repetitionsMax = lightRecommendedRepetitionsMax,
    )

@Entity(
    tableName = "home_program",
    foreignKeys = [ForeignKey(
        entity = TrainingProgramEntity::class,
        parentColumns = ["id"],
        childColumns = ["programId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("programId")],
)
internal data class HomeProgramEntity(
    val programId: Long,
    @PrimaryKey val id: Int = 0,
)

internal data class StoredTrainingDay(
    @Embedded val day: TrainingDayEntity,
    @Relation(parentColumn = "id", entityColumn = "dayId")
    val exercises: List<TrainingExerciseEntity>,
)

// Migrated exercises all have position 0. Their IDs preserve the original order.
internal fun StoredTrainingDay.orderedExercises() =
    exercises.sortedWith(compareBy(TrainingExerciseEntity::position, TrainingExerciseEntity::id))

internal data class StoredTrainingProgram(
    @Embedded val program: TrainingProgramEntity,
    @Relation(entity = TrainingDayEntity::class, parentColumn = "id", entityColumn = "programId")
    val days: List<StoredTrainingDay>,
)

// Migrated days all have position 0. Their IDs preserve the original order.
internal fun List<StoredTrainingDay>.orderedDays() =
    sortedWith(compareBy({ it.day.position }, { it.day.id }))

internal data class StoredProgramSelection(
    @Embedded val program: TrainingProgramEntity,
    @Relation(entity = TrainingDayEntity::class, parentColumn = "id", entityColumn = "programId")
    val days: List<StoredTrainingDay>,
    val selected: Boolean,
)

internal data class StoredExerciseProgramUsage(
    val programId: Long,
    val programName: String,
    val dayId: Long,
    val dayName: String,
)

@Dao
internal interface ProgramDao {
    @Transaction
    @Query("SELECT training_programs.* FROM training_programs JOIN home_program ON home_program.programId = training_programs.id WHERE home_program.id = 0")
    fun observeHomeProgram(): Flow<StoredTrainingProgram?>

    @Transaction
    @Query("SELECT *, id = COALESCE((SELECT programId FROM home_program WHERE id = 0), 0) AS selected FROM training_programs ORDER BY id")
    fun observePrograms(): Flow<List<StoredProgramSelection>>

    @Transaction
    @Query("SELECT * FROM training_programs WHERE id = :programId")
    fun observeProgram(programId: Long): Flow<StoredTrainingProgram?>

    @Transaction
    @Query("SELECT * FROM training_programs WHERE id = :programId")
    suspend fun trainingProgram(programId: Long): StoredTrainingProgram?

    @Query("SELECT programId FROM home_program WHERE id = 0")
    suspend fun homeProgramId(): Long?

    @Query("SELECT COUNT(*) FROM training_programs")
    suspend fun programCount(): Int

    @Query("SELECT id FROM training_programs ORDER BY id LIMIT 1")
    suspend fun firstProgramId(): Long?

    @Transaction
    @Query("SELECT * FROM training_days WHERE id = :dayId")
    suspend fun trainingDay(dayId: Long): StoredTrainingDay?

    @Query("SELECT name FROM training_programs WHERE id = :programId")
    suspend fun programName(programId: Long): String

    @Insert suspend fun insertProgram(program: TrainingProgramEntity): Long
    @Insert suspend fun insertDay(day: TrainingDayEntity): Long
    @Insert suspend fun insertExercise(exercise: TrainingExerciseEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun selectHomeProgram(selection: HomeProgramEntity)

    @Update suspend fun updateProgram(program: TrainingProgramEntity)
    @Update suspend fun updateDay(day: TrainingDayEntity)
    @Update suspend fun updateExercise(exercise: TrainingExerciseEntity)

    @Query("DELETE FROM training_programs WHERE id = :programId")
    suspend fun deleteProgram(programId: Long)

    @Query("DELETE FROM training_days WHERE id IN (:ids)")
    suspend fun deleteDays(ids: List<Long>)

    @Query("DELETE FROM training_exercises WHERE id IN (:ids)")
    suspend fun deleteExercises(ids: List<Long>)

    @Query("UPDATE training_exercises SET name = :name WHERE catalogExerciseId = :exerciseId")
    suspend fun renameCatalogExercise(exerciseId: String, name: String)

    @Query(
        """
        UPDATE training_exercises
        SET name = :name
        WHERE catalogExerciseId = :exerciseId
          AND (catalogVariantId IS NULL OR catalogVariantId = :baseVariantId)
        """,
    )
    suspend fun renameCatalogExerciseBase(exerciseId: String, baseVariantId: String, name: String)

    @Query("UPDATE training_exercises SET name = :name WHERE catalogVariantId = :variantId")
    suspend fun renameCatalogVariant(variantId: String, name: String)

    @Query("SELECT EXISTS(SELECT 1 FROM training_exercises WHERE catalogVariantId = :variantId)")
    suspend fun isVariantUsedInPrograms(variantId: String): Boolean

    @Query(
        """
        SELECT DISTINCT
            training_programs.id AS programId,
            training_programs.name AS programName,
            training_days.id AS dayId,
            training_days.name AS dayName
        FROM training_exercises
        JOIN training_days ON training_days.id = training_exercises.dayId
        JOIN training_programs ON training_programs.id = training_days.programId
        WHERE training_exercises.catalogExerciseId = :exerciseId
        ORDER BY training_programs.id, training_days.position, training_days.id
        """,
    )
    suspend fun exerciseProgramUsages(exerciseId: String): List<StoredExerciseProgramUsage>

    @Query(
        """
        SELECT DISTINCT
            training_programs.id AS programId,
            training_programs.name AS programName,
            training_days.id AS dayId,
            training_days.name AS dayName
        FROM training_exercises
        JOIN training_days ON training_days.id = training_exercises.dayId
        JOIN training_programs ON training_programs.id = training_days.programId
        WHERE training_exercises.catalogVariantId = :variantId
        ORDER BY training_programs.id, training_days.position, training_days.id
        """,
    )
    suspend fun variantProgramUsages(variantId: String): List<StoredExerciseProgramUsage>

    @Query(
        """
        UPDATE training_exercises
        SET catalogExerciseId = :targetExerciseId,
            catalogVariantId = :targetVariantId,
            name = :targetDisplayName
        WHERE catalogVariantId = :sourceVariantId
        """,
    )
    suspend fun rebindProgramVariant(
        sourceVariantId: String,
        targetExerciseId: String,
        targetVariantId: String,
        targetDisplayName: String,
    )

    @Query(
        """
        UPDATE training_exercises
        SET catalogExerciseId = :targetExerciseId,
            catalogVariantId = :targetVariantId,
            name = :targetDisplayName
        WHERE catalogExerciseId = :sourceExerciseId
          AND catalogVariantId IS NULL
        """,
    )
    suspend fun rebindProgramExerciseLegacyBase(
        sourceExerciseId: String,
        targetExerciseId: String,
        targetVariantId: String,
        targetDisplayName: String,
    )
}
