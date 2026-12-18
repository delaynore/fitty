package com.delaynore.fitty.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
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
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.domain.MachineStartingResistanceMode
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WeightRecordingMethod
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "workout_sessions")
internal data class WorkoutSessionEntity(
    val programName: String,
    val dayName: String,
    val startedAtMillis: Long,
    val finishedAtMillis: Long? = null,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programId: Long? = null,
    val trainingDayId: Long? = null,
    @ColumnInfo(defaultValue = "'REGULAR'") val weekVariant: WeekVariant = WeekVariant.REGULAR,
    @ColumnInfo(defaultValue = "0") val isLightened: Boolean = false,
    val activeLighteningMode: SessionLighteningMode? = null,
)

internal data class StoredWorkoutExerciseSnapshot(
    val exerciseName: String,
    val variantName: String? = null,
    val primaryEquipment: String,
    val additionalEquipment: String = "",
    val weightRecordingMethod: WeightRecordingMethod? = null,
    val primaryMovement: String? = null,
    val additionalMovements: String = "",
    val primaryMuscles: String = "",
    val assistingMuscles: String = "",
    val chestAccents: String = "",
    val difficulty: TechniqueDifficulty? = null,
    val technique: String? = null,
    val isPerSideSet: Boolean = false,
    val machineStartingResistanceMode: MachineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
)

@Entity(
    tableName = "workout_exercises",
    foreignKeys = [ForeignKey(
        entity = WorkoutSessionEntity::class,
        parentColumns = ["id"],
        childColumns = ["sessionId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index(value = ["sessionId", "position"], unique = true)],
)
internal data class WorkoutExerciseEntity(
    val sessionId: Long,
    val position: Int,
    val name: String,
    val recommendedSets: Int? = null,
    val recommendedRepetitions: Int? = null,
    val catalogExerciseId: String? = null,
    val catalogVariantId: String? = null,
    @ColumnInfo(defaultValue = "'WEIGHT_AND_REPS'") val type: ExerciseType = ExerciseType.WEIGHT_AND_REPS,
    val recommendedDurationSeconds: Int? = null,
    val recommendedDistanceMeters: Double? = null,
    @ColumnInfo(defaultValue = "0") val hasEverLoggedSet: Boolean = false,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recommendedRepetitionsMax: Int? = null,
    val originalCatalogExerciseId: String? = null,
    val originalCatalogVariantId: String? = null,
    val originalName: String? = null,
    val originalType: ExerciseType? = null,
    val originalRecommendedSets: Int? = null,
    val originalRecommendedRepetitions: Int? = null,
    val originalRecommendedRepetitionsMax: Int? = null,
    val originalRecommendedDurationSeconds: Int? = null,
    val originalRecommendedDistanceMeters: Double? = null,
    @ColumnInfo(defaultValue = "1") val progressionEnabled: Boolean = true,
    @Embedded(prefix = "snapshot_") val snapshot: StoredWorkoutExerciseSnapshot? = null,
    @Embedded(prefix = "originalSnapshot_") val originalSnapshot: StoredWorkoutExerciseSnapshot? = null,
)

@Entity(
    tableName = "logged_sets",
    foreignKeys = [ForeignKey(
        entity = WorkoutExerciseEntity::class,
        parentColumns = ["id"],
        childColumns = ["exerciseId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index(value = ["exerciseId", "position"], unique = true)],
)
internal data class LoggedSetEntity(
    val exerciseId: Long,
    val position: Int,
    val weightKg: Double? = null,
    val repetitions: Int? = null,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val durationSeconds: Int? = null,
    val distanceMeters: Double? = null,
    val calculatorBaseKg: Double? = null,
    val calculatorPerSideKg: Double? = null,
)

@Entity(tableName = "variant_calculator_bases")
internal data class VariantCalculatorBaseEntity(
    @PrimaryKey val catalogVariantId: String,
    val baseKg: Double,
)

@Entity(
    tableName = "removed_set_positions",
    primaryKeys = ["exerciseId", "position"],
    foreignKeys = [ForeignKey(
        entity = WorkoutExerciseEntity::class,
        parentColumns = ["id"],
        childColumns = ["exerciseId"],
        onDelete = ForeignKey.CASCADE,
    )],
)
internal data class RemovedSetPositionEntity(val exerciseId: Long, val position: Int)

internal data class StoredWorkoutExercise(
    @Embedded val exercise: WorkoutExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "exerciseId") val sets: List<LoggedSetEntity>,
    @Relation(parentColumn = "id", entityColumn = "exerciseId", entity = RemovedSetPositionEntity::class, projection = ["position"])
    val removedPositions: List<Int>,
)

internal data class StoredWorkout(
    @Embedded val session: WorkoutSessionEntity,
    @Relation(entity = WorkoutExerciseEntity::class, parentColumn = "id", entityColumn = "sessionId")
    val exercises: List<StoredWorkoutExercise>,
)

internal data class StoredInProgressWorkout(
    val id: Long,
    val dayName: String,
    val setCount: Int,
    val programId: Long?,
    val programName: String,
    val trainingDayId: Long?,
    val weekVariant: WeekVariant,
    val isLightened: Boolean,
    val activeLighteningMode: SessionLighteningMode?,
)

internal data class StoredCompletedSet(@Embedded val set: LoggedSetEntity, val type: ExerciseType)

internal data class StoredHistorySummary(
    @Embedded val session: WorkoutSessionEntity,
    val tonnageKg: Double?,
)

@Dao
internal interface WorkoutDao {
    @Query("""
        SELECT workout_sessions.id, dayName, programId, programName, trainingDayId, weekVariant,
            isLightened, activeLighteningMode, (
            SELECT COUNT(*) FROM logged_sets
            JOIN workout_exercises ON logged_sets.exerciseId = workout_exercises.id
            WHERE workout_exercises.sessionId = workout_sessions.id
        ) AS setCount
        FROM workout_sessions WHERE finishedAtMillis IS NULL LIMIT 1
    """)
    fun observeInProgressWorkout(): Flow<StoredInProgressWorkout?>

    @Query("SELECT * FROM workout_sessions WHERE id = :id")
    suspend fun session(id: Long): WorkoutSessionEntity?

    @Query("SELECT id FROM workout_sessions WHERE finishedAtMillis IS NULL LIMIT 1")
    suspend fun inProgressWorkoutId(): Long?

    @Query(
        """
        SELECT workout_sessions.*,
            (
                SELECT SUM(logged_sets.weightKg * logged_sets.repetitions)
                FROM logged_sets
                JOIN workout_exercises ON workout_exercises.id = logged_sets.exerciseId
                WHERE workout_exercises.sessionId = workout_sessions.id
                  AND workout_exercises.type = 'WEIGHT_AND_REPS'
                  AND logged_sets.weightKg IS NOT NULL
                  AND logged_sets.repetitions IS NOT NULL
            ) AS tonnageKg
        FROM workout_sessions
        WHERE finishedAtMillis IS NOT NULL
        ORDER BY finishedAtMillis DESC, id DESC
        """,
    )
    fun observeHistory(): Flow<List<StoredHistorySummary>>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE finishedAtMillis IS NOT NULL ORDER BY finishedAtMillis DESC, id DESC")
    fun observeCompletedWorkouts(): Flow<List<StoredWorkout>>

    @Transaction
    @Query(
        "SELECT * FROM workout_sessions WHERE finishedAtMillis IS NOT NULL AND isLightened = 0 " +
            "ORDER BY finishedAtMillis DESC, id DESC",
    )
    fun observeCompletedNormalWorkouts(): Flow<List<StoredWorkout>>

    @Query(
        """
        SELECT logged_sets.*
        FROM logged_sets
        JOIN workout_exercises ON workout_exercises.id = logged_sets.exerciseId
        JOIN workout_sessions ON workout_sessions.id = workout_exercises.sessionId
        WHERE workout_sessions.finishedAtMillis IS NOT NULL AND workout_sessions.isLightened = 0
        ORDER BY logged_sets.id
        """,
    )
    fun observeCompletedNormalSets(): Flow<List<LoggedSetEntity>>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :id")
    fun observeWorkout(id: Long): Flow<StoredWorkout?>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :id")
    suspend fun workoutSnapshot(id: Long): StoredWorkout?

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE finishedAtMillis IS NOT NULL ORDER BY finishedAtMillis DESC, id DESC")
    suspend fun completedWorkouts(): List<StoredWorkout>

    @Transaction
    @Query(
        "SELECT * FROM workout_sessions WHERE finishedAtMillis IS NOT NULL AND isLightened = 0 " +
            "ORDER BY finishedAtMillis DESC, id DESC",
    )
    suspend fun completedNormalWorkouts(): List<StoredWorkout>

    @Transaction
    @Query(
        """
        SELECT * FROM workout_sessions
        WHERE finishedAtMillis IS NOT NULL
          AND finishedAtMillis <= :beforeOrAtMillis
          AND isLightened = 0
          AND trainingDayId = :trainingDayId
          AND weekVariant = :weekVariant
          AND id != :excludeSessionId
        ORDER BY finishedAtMillis DESC, id DESC
        LIMIT :limit
        """,
    )
    suspend fun recentComparableNormalWorkouts(
        trainingDayId: Long,
        weekVariant: WeekVariant,
        excludeSessionId: Long,
        limit: Int,
        beforeOrAtMillis: Long = Long.MAX_VALUE,
    ): List<StoredWorkout>

    @Query("UPDATE workout_sessions SET activeLighteningMode = :mode WHERE id = :sessionId AND finishedAtMillis IS NULL")
    suspend fun updateActiveLighteningMode(sessionId: Long, mode: SessionLighteningMode?): Int

    @Query("UPDATE workout_sessions SET isLightened = 1 WHERE id = :sessionId AND finishedAtMillis IS NULL")
    suspend fun markSessionLightened(sessionId: Long)

    @Insert suspend fun insertSession(session: WorkoutSessionEntity): Long
    @Insert suspend fun insertExercises(exercises: List<WorkoutExerciseEntity>)
    @Insert suspend fun insertSet(set: LoggedSetEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRemovedSetPosition(position: RemovedSetPositionEntity): Long

    @Query("SELECT EXISTS(SELECT 1 FROM removed_set_positions WHERE exerciseId = :exerciseId AND position = :position)")
    suspend fun isRemovedSetPosition(exerciseId: Long, position: Int): Boolean

    @Query("DELETE FROM removed_set_positions WHERE exerciseId = :exerciseId AND position = :position")
    suspend fun restoreSetPosition(exerciseId: Long, position: Int): Int

    @Query("DELETE FROM removed_set_positions WHERE exerciseId = :exerciseId")
    suspend fun clearRemovedSetPositions(exerciseId: Long)

    @Query("SELECT * FROM workout_exercises WHERE id = :exerciseId AND sessionId = :sessionId")
    suspend fun workoutExercise(exerciseId: Long, sessionId: Long): WorkoutExerciseEntity?

    @Transaction
    @Query("SELECT * FROM workout_exercises WHERE id = :exerciseId AND sessionId = :sessionId")
    suspend fun workoutExerciseSnapshot(exerciseId: Long, sessionId: Long): StoredWorkoutExercise?

    @Transaction
    @Query(
        """
        SELECT workout_exercises.* FROM workout_exercises
        JOIN workout_sessions ON workout_sessions.id = workout_exercises.sessionId
        WHERE workout_exercises.id = :exerciseId
          AND workout_sessions.finishedAtMillis IS NOT NULL
        """,
    )
    suspend fun completedWorkoutExerciseSnapshot(exerciseId: Long): StoredWorkoutExercise?

    @Delete
    suspend fun deleteExercise(exercise: WorkoutExerciseEntity)

    @Update
    suspend fun updateExercise(exercise: WorkoutExerciseEntity): Int

    @Query("UPDATE workout_exercises SET hasEverLoggedSet = 1 WHERE id = :exerciseId")
    suspend fun markSetLogged(exerciseId: Long)

    @Query("SELECT * FROM logged_sets WHERE exerciseId = :exerciseId AND position = :position")
    suspend fun loggedSetAtPosition(exerciseId: Long, position: Int): LoggedSetEntity?

    @Update
    suspend fun updateSet(set: LoggedSetEntity): Int

    @Query("DELETE FROM logged_sets WHERE id = :id")
    suspend fun deleteInProgressSet(id: Long): Int

    @Query("SELECT EXISTS(SELECT 1 FROM logged_sets WHERE exerciseId = :exerciseId)")
    suspend fun hasLoggedSetsForExercise(exerciseId: Long): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM logged_sets JOIN workout_exercises ON logged_sets.exerciseId = workout_exercises.id WHERE workout_exercises.sessionId = :sessionId)")
    suspend fun hasLoggedSets(sessionId: Long): Boolean

    @Query("DELETE FROM workout_exercises WHERE sessionId = :sessionId AND NOT EXISTS (SELECT 1 FROM logged_sets WHERE logged_sets.exerciseId = workout_exercises.id)")
    suspend fun deleteExercisesWithoutLoggedSets(sessionId: Long): Int

    @Query("UPDATE workout_sessions SET finishedAtMillis = :finishedAtMillis WHERE id = :sessionId AND finishedAtMillis IS NULL")
    suspend fun finishWorkout(sessionId: Long, finishedAtMillis: Long): Int

    @Query("DELETE FROM workout_sessions WHERE id = :sessionId AND finishedAtMillis IS NULL")
    suspend fun cancelWorkout(sessionId: Long): Int

    @Query(
        """
        SELECT logged_sets.*, workout_exercises.type FROM logged_sets
        JOIN workout_exercises ON workout_exercises.id = logged_sets.exerciseId
        JOIN workout_sessions ON workout_sessions.id = workout_exercises.sessionId
        WHERE logged_sets.id = :setId AND workout_sessions.id = :sessionId
            AND workout_sessions.finishedAtMillis IS NOT NULL
        """,
    )
    suspend fun completedSet(sessionId: Long, setId: Long): StoredCompletedSet?

    @Query(
        """
        DELETE FROM logged_sets
        WHERE id = :setId AND exerciseId IN (
            SELECT workout_exercises.id FROM workout_exercises
            JOIN workout_sessions ON workout_sessions.id = workout_exercises.sessionId
            WHERE workout_sessions.id = :sessionId AND workout_sessions.finishedAtMillis IS NOT NULL
        ) AND (
            SELECT COUNT(*) FROM logged_sets
            JOIN workout_exercises ON workout_exercises.id = logged_sets.exerciseId
            WHERE workout_exercises.sessionId = :sessionId
        ) > 1
        """,
    )
    suspend fun deleteCompletedSet(sessionId: Long, setId: Long): Int

    @Query("DELETE FROM workout_sessions WHERE id = :sessionId AND finishedAtMillis IS NOT NULL")
    suspend fun deleteCompletedWorkout(sessionId: Long): Int

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM workout_exercises
            JOIN workout_sessions ON workout_sessions.id = workout_exercises.sessionId
            WHERE workout_sessions.finishedAtMillis IS NULL
              AND (workout_exercises.catalogExerciseId = :exerciseId
                OR workout_exercises.originalCatalogExerciseId = :exerciseId)
        )
        """,
    )
    suspend fun isExerciseUsedInActiveWorkout(exerciseId: String): Boolean

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM workout_exercises
            JOIN workout_sessions ON workout_sessions.id = workout_exercises.sessionId
            WHERE workout_sessions.finishedAtMillis IS NOT NULL
              AND (workout_exercises.catalogExerciseId = :exerciseId
                OR workout_exercises.originalCatalogExerciseId = :exerciseId)
        )
        """,
    )
    suspend fun isExerciseUsedInHistory(exerciseId: String): Boolean

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM workout_exercises
            JOIN workout_sessions ON workout_sessions.id = workout_exercises.sessionId
            WHERE workout_sessions.finishedAtMillis IS NULL
              AND (workout_exercises.catalogVariantId = :variantId
                OR workout_exercises.originalCatalogVariantId = :variantId)
        )
        """,
    )
    suspend fun isVariantUsedInActiveWorkout(variantId: String): Boolean

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM workout_exercises
            JOIN workout_sessions ON workout_sessions.id = workout_exercises.sessionId
            WHERE workout_sessions.finishedAtMillis IS NOT NULL
              AND (workout_exercises.catalogVariantId = :variantId
                OR workout_exercises.originalCatalogVariantId = :variantId)
        )
        """,
    )
    suspend fun isVariantUsedInHistory(variantId: String): Boolean
    @Query(
        """
        UPDATE workout_exercises
        SET catalogExerciseId = :targetExerciseId,
            catalogVariantId = :targetVariantId
        WHERE catalogVariantId = :sourceVariantId
          AND sessionId IN (SELECT id FROM workout_sessions WHERE finishedAtMillis IS NOT NULL)
        """,
    )
    suspend fun rebindHistoryVariant(
        sourceVariantId: String,
        targetExerciseId: String,
        targetVariantId: String,
    )

    @Query(
        """
        UPDATE workout_exercises
        SET catalogExerciseId = :targetExerciseId,
            catalogVariantId = :targetVariantId
        WHERE catalogExerciseId = :sourceExerciseId
          AND catalogVariantId IS NULL
          AND sessionId IN (SELECT id FROM workout_sessions WHERE finishedAtMillis IS NOT NULL)
        """,
    )
    suspend fun rebindHistoryExerciseLegacyBase(
        sourceExerciseId: String,
        targetExerciseId: String,
        targetVariantId: String,
    )

    @Query(
        """
        UPDATE workout_exercises
        SET originalCatalogExerciseId = :targetExerciseId,
            originalCatalogVariantId = :targetVariantId
        WHERE originalCatalogVariantId = :sourceVariantId
          AND sessionId IN (SELECT id FROM workout_sessions WHERE finishedAtMillis IS NOT NULL)
        """,
    )
    suspend fun rebindHistoryOriginalVariant(
        sourceVariantId: String,
        targetExerciseId: String,
        targetVariantId: String,
    )

    @Query(
        """
        UPDATE workout_exercises
        SET originalCatalogExerciseId = :targetExerciseId,
            originalCatalogVariantId = :targetVariantId
        WHERE originalCatalogExerciseId = :sourceExerciseId
          AND originalCatalogVariantId IS NULL
          AND sessionId IN (SELECT id FROM workout_sessions WHERE finishedAtMillis IS NOT NULL)
        """,
    )
    suspend fun rebindHistoryOriginalExerciseLegacyBase(
        sourceExerciseId: String,
        targetExerciseId: String,
        targetVariantId: String,
    )

    @Query("SELECT baseKg FROM variant_calculator_bases WHERE catalogVariantId = :catalogVariantId")
    suspend fun variantCalculatorBaseKg(catalogVariantId: String): Double?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVariantCalculatorBase(entry: VariantCalculatorBaseEntity)

    @Query(
        """
        SELECT DISTINCT workout_sessions.*
        FROM workout_sessions
        JOIN workout_exercises ON workout_exercises.sessionId = workout_sessions.id
        WHERE workout_sessions.finishedAtMillis IS NOT NULL
          AND (
              workout_exercises.catalogVariantId = :variantId
              OR (:includeLegacyBase = 1
                  AND workout_exercises.catalogExerciseId = :exerciseId
                  AND workout_exercises.catalogVariantId IS NULL)
          )
        ORDER BY workout_sessions.finishedAtMillis DESC, workout_sessions.id DESC
        """,
    )
    suspend fun completedSessionsForVariant(
        exerciseId: String,
        variantId: String,
        includeLegacyBase: Boolean,
    ): List<WorkoutSessionEntity>

    @Query(
        """
        SELECT workout_exercises.*
        FROM workout_exercises
        JOIN workout_sessions ON workout_sessions.id = workout_exercises.sessionId
        WHERE workout_sessions.finishedAtMillis IS NOT NULL
          AND (
              workout_exercises.catalogVariantId = :variantId
              OR (:includeLegacyBase = 1
                  AND workout_exercises.catalogExerciseId = :exerciseId
                  AND workout_exercises.catalogVariantId IS NULL)
          )
        """,
    )
    suspend fun completedExercisesForVariant(
        exerciseId: String,
        variantId: String,
        includeLegacyBase: Boolean,
    ): List<WorkoutExerciseEntity>
}
