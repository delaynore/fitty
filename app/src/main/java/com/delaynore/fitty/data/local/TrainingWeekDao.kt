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
import androidx.room.Upsert
import com.delaynore.fitty.domain.TrainingWeekDayStatus
import com.delaynore.fitty.domain.TrainingWeekPass
import com.delaynore.fitty.domain.TrainingWeekVariant
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "training_week_passes",
    foreignKeys = [ForeignKey(
        entity = TrainingProgramEntity::class,
        parentColumns = ["id"],
        childColumns = ["programId"],
        onDelete = ForeignKey.CASCADE,
    )],
)
internal data class TrainingWeekPassEntity(
    @PrimaryKey val programId: Long,
    @ColumnInfo(defaultValue = "'HEAVY'") val variant: TrainingWeekVariant = TrainingWeekVariant.HEAVY,
    @ColumnInfo(defaultValue = "'HEAVY'") val proposedVariant: TrainingWeekVariant = TrainingWeekVariant.HEAVY,
    val lastResolvedDayId: Long? = null,
)

@Entity(
    tableName = "training_week_pass_days",
    primaryKeys = ["programId", "trainingDayId"],
    foreignKeys = [
        ForeignKey(
            entity = TrainingWeekPassEntity::class,
            parentColumns = ["programId"],
            childColumns = ["programId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TrainingDayEntity::class,
            parentColumns = ["id"],
            childColumns = ["trainingDayId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("programId"),
        Index("trainingDayId"),
    ],
)
internal data class TrainingWeekPassDayEntity(
    val programId: Long,
    val trainingDayId: Long,
    val status: TrainingWeekDayStatus,
)

internal data class StoredTrainingWeekPass(
    @Embedded val pass: TrainingWeekPassEntity,
    @Relation(parentColumn = "programId", entityColumn = "programId")
    val days: List<TrainingWeekPassDayEntity>,
)

internal fun StoredTrainingWeekPass?.toDomain(): TrainingWeekPass =
    this?.let { stored ->
        TrainingWeekPass(
            variant = stored.pass.variant,
            proposedVariant = stored.pass.proposedVariant,
            dayStatuses = stored.days
                .filter { it.status != TrainingWeekDayStatus.TODO }
                .associate { it.trainingDayId to it.status },
            lastResolvedDayId = stored.pass.lastResolvedDayId,
        )
    } ?: TrainingWeekPass.initial()

@Dao
internal interface TrainingWeekDao {
    @Transaction
    @Query("SELECT * FROM training_week_passes WHERE programId = :programId")
    fun observePass(programId: Long): Flow<StoredTrainingWeekPass?>

    @Transaction
    @Query("SELECT * FROM training_week_passes WHERE programId = :programId")
    suspend fun pass(programId: Long): StoredTrainingWeekPass?

    @Upsert
    suspend fun upsertPass(pass: TrainingWeekPassEntity)

    @Query("DELETE FROM training_week_passes WHERE programId = :programId")
    suspend fun deletePass(programId: Long)

    @Query("DELETE FROM training_week_pass_days WHERE programId = :programId")
    suspend fun deletePassDays(programId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPassDays(days: List<TrainingWeekPassDayEntity>)
}

internal suspend fun TrainingWeekDao.saveDomainPass(programId: Long, pass: TrainingWeekPass) {
    upsertPass(
        TrainingWeekPassEntity(
            programId = programId,
            variant = pass.variant,
            proposedVariant = pass.proposedVariant,
            lastResolvedDayId = pass.lastResolvedDayId,
        ),
    )
    deletePassDays(programId)
    val resolvedDays = pass.dayStatuses
        .filterValues { it != TrainingWeekDayStatus.TODO }
        .map { (dayId, status) ->
            TrainingWeekPassDayEntity(
                programId = programId,
                trainingDayId = dayId,
                status = status,
            )
        }
    if (resolvedDays.isNotEmpty()) {
        insertPassDays(resolvedDays)
    }
}
