package com.delaynore.fitty.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteDatabase
import com.delaynore.fitty.domain.BodyMetricKind
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.MeasurementSide
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "body_metrics")
internal data class BodyMetricEntity(
    @PrimaryKey val id: String,
    val name: String,
    val unit: String,
    val kind: BodyMetricKind,
    val supportsSide: Boolean,
    val isBuiltIn: Boolean,
    val isPinned: Boolean,
    val pinnedOrder: Int? = null,
    val defaultOrder: Int,
    val isArchived: Boolean = false,
    val createdAtMillis: Long = 0L,
)

@Entity(
    tableName = "body_measurement_entries",
    indices = [Index(value = ["recordedAtMinuteMillis"], unique = true)],
)
internal data class BodyMeasurementEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recordedAtMinuteMillis: Long,
)

@Entity(
    tableName = "body_measurements",
    foreignKeys = [
        ForeignKey(
            entity = BodyMeasurementEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["entryId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = BodyMetricEntity::class,
            parentColumns = ["id"],
            childColumns = ["metricId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["entryId"]),
        Index(value = ["metricId"]),
        Index(value = ["entryId", "metricId", "side"], unique = true),
    ],
)
internal data class BodyMeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entryId: Long,
    val metricId: String,
    val side: MeasurementSide,
    val value: Double,
)

@Entity(tableName = "body_metric_presets")
internal data class BodyMetricPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sortOrder: Int,
)

@Entity(
    tableName = "body_metric_preset_items",
    primaryKeys = ["presetId", "metricId"],
    foreignKeys = [
        ForeignKey(
            entity = BodyMetricPresetEntity::class,
            parentColumns = ["id"],
            childColumns = ["presetId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = BodyMetricEntity::class,
            parentColumns = ["id"],
            childColumns = ["metricId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["metricId"])],
)
internal data class BodyMetricPresetItemEntity(
    val presetId: String,
    val metricId: String,
    val position: Int,
)

internal data class BodyMeasurementWithTime(
    val id: Long,
    val entryId: Long,
    val metricId: String,
    val side: MeasurementSide,
    val value: Double,
    val recordedAtMinuteMillis: Long,
)

@Dao
internal interface BodyMeasurementsDao {
    @Query(
        """
        SELECT * FROM body_metrics
        WHERE isArchived = 0
        ORDER BY isPinned DESC, COALESCE(pinnedOrder, 2147483647) ASC, defaultOrder ASC, name ASC
        """,
    )
    fun observeActiveMetrics(): Flow<List<BodyMetricEntity>>

    @Query(
        """
        SELECT * FROM body_metrics
        WHERE isArchived = 1
        ORDER BY name ASC, createdAtMillis DESC
        """,
    )
    fun observeArchivedMetrics(): Flow<List<BodyMetricEntity>>

    @Query(
        """
        SELECT * FROM body_metrics
        ORDER BY isArchived ASC, isPinned DESC, COALESCE(pinnedOrder, 2147483647) ASC, defaultOrder ASC, name ASC
        """,
    )
    fun observeAllMetrics(): Flow<List<BodyMetricEntity>>

    @Query("SELECT * FROM body_metrics")
    suspend fun getAllMetrics(): List<BodyMetricEntity>

    @Query("SELECT MAX(defaultOrder) FROM body_metrics")
    suspend fun getMaxDefaultOrder(): Int?

    @Query("SELECT * FROM body_metrics WHERE id = :id LIMIT 1")
    suspend fun getMetric(id: String): BodyMetricEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMetric(metric: BodyMetricEntity)

    @Update
    suspend fun updateMetric(metric: BodyMetricEntity)

    @Query("SELECT COUNT(*) FROM body_measurements WHERE metricId = :metricId")
    suspend fun countMeasurementsForMetric(metricId: String): Int

    @Query("DELETE FROM body_metrics WHERE id = :metricId AND isBuiltIn = 0")
    suspend fun deleteCustomMetricById(metricId: String): Int

    @Query(
        """
        DELETE FROM body_measurement_entries
        WHERE id NOT IN (SELECT DISTINCT entryId FROM body_measurements)
        """,
    )
    suspend fun deleteEmptyEntries(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMetricsIfMissing(metrics: List<BodyMetricEntity>)

    @Query(
        """
        SELECT m.id, m.entryId, m.metricId, m.side, m.value, e.recordedAtMinuteMillis
        FROM body_measurements m
        INNER JOIN body_measurement_entries e ON e.id = m.entryId
        ORDER BY e.recordedAtMinuteMillis DESC, m.id DESC
        """,
    )
    fun observeAllMeasurementsWithTime(): Flow<List<BodyMeasurementWithTime>>

    @Query("SELECT * FROM body_measurement_entries WHERE id = :entryId LIMIT 1")
    suspend fun getEntryById(entryId: Long): BodyMeasurementEntryEntity?

    @Query("SELECT * FROM body_measurement_entries WHERE recordedAtMinuteMillis = :minuteMillis LIMIT 1")
    suspend fun getEntryByMinute(minuteMillis: Long): BodyMeasurementEntryEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEntry(entry: BodyMeasurementEntryEntity): Long

    @Update
    suspend fun updateEntry(entry: BodyMeasurementEntryEntity)

    @Query("DELETE FROM body_measurement_entries WHERE id = :entryId")
    suspend fun deleteEntryById(entryId: Long)

    @Query("SELECT * FROM body_measurements WHERE id = :measurementId LIMIT 1")
    suspend fun getMeasurementById(measurementId: Long): BodyMeasurementEntity?

    @Query("SELECT * FROM body_measurements WHERE entryId = :entryId")
    suspend fun getMeasurementsForEntry(entryId: Long): List<BodyMeasurementEntity>

    @Query("DELETE FROM body_measurements WHERE entryId = :entryId")
    suspend fun deleteMeasurementsForEntry(entryId: Long)

    @Query("DELETE FROM body_measurements WHERE id = :measurementId")
    suspend fun deleteMeasurementById(measurementId: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMeasurement(measurement: BodyMeasurementEntity): Long

    @Update
    suspend fun updateMeasurement(measurement: BodyMeasurementEntity)

    @Query(
        """
        SELECT m.*
        FROM body_measurements m
        INNER JOIN body_measurement_entries e ON e.id = m.entryId
        WHERE m.metricId = :metricId
          AND m.side = :side
          AND e.recordedAtMinuteMillis <= :atOrBeforeMinuteMillis
        ORDER BY e.recordedAtMinuteMillis DESC, m.id DESC
        LIMIT 1
        """,
    )
    suspend fun getLatestAtOrBefore(
        metricId: String,
        side: MeasurementSide,
        atOrBeforeMinuteMillis: Long,
    ): BodyMeasurementEntity?

    @Query(
        """
        SELECT m.value
        FROM body_measurements m
        INNER JOIN body_measurement_entries e ON e.id = m.entryId
        WHERE m.metricId = :metricId
          AND m.side = :side
          AND e.recordedAtMinuteMillis < :beforeMinuteMillis
        ORDER BY e.recordedAtMinuteMillis DESC, m.id DESC
        LIMIT 1
        """,
    )
    suspend fun getLatestValueBefore(
        metricId: String,
        side: MeasurementSide,
        beforeMinuteMillis: Long,
    ): Double?

    @Query(
        """
        SELECT e.recordedAtMinuteMillis
        FROM body_measurements m
        INNER JOIN body_measurement_entries e ON e.id = m.entryId
        WHERE m.metricId = :metricId
          AND m.side = :side
          AND e.recordedAtMinuteMillis > :afterMinuteMillis
        ORDER BY e.recordedAtMinuteMillis ASC
        LIMIT 1
        """,
    )
    suspend fun getNextRecordedMinuteAfter(
        metricId: String,
        side: MeasurementSide,
        afterMinuteMillis: Long,
    ): Long?

    @Query("SELECT MAX(pinnedOrder) FROM body_metrics WHERE isPinned = 1")
    suspend fun getMaxPinnedOrder(): Int?

    @Query(
        """
        SELECT id FROM body_metrics
        WHERE isPinned = 1 AND isArchived = 0
        ORDER BY COALESCE(pinnedOrder, 2147483647) ASC, defaultOrder ASC, name ASC
        """,
    )
    suspend fun getPinnedMetricIds(): List<String>

    @Query("UPDATE body_metrics SET isPinned = :isPinned, pinnedOrder = :pinnedOrder WHERE id = :metricId")
    suspend fun updateMetricPin(metricId: String, isPinned: Boolean, pinnedOrder: Int?)

    @Query("SELECT * FROM body_metric_presets ORDER BY sortOrder ASC, name ASC")
    fun observePresets(): Flow<List<BodyMetricPresetEntity>>

    @Query("SELECT * FROM body_metric_preset_items ORDER BY presetId ASC, position ASC")
    fun observeAllPresetItems(): Flow<List<BodyMetricPresetItemEntity>>

    @Query("SELECT * FROM body_metric_presets WHERE id = :id LIMIT 1")
    suspend fun getPreset(id: String): BodyMetricPresetEntity?

    @Query("SELECT MAX(sortOrder) FROM body_metric_presets")
    suspend fun getMaxPresetSortOrder(): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreset(preset: BodyMetricPresetEntity)

    @Query("DELETE FROM body_metric_presets WHERE id = :presetId")
    suspend fun deletePresetById(presetId: String)

    @Query("DELETE FROM body_metric_preset_items WHERE presetId = :presetId")
    suspend fun deletePresetItems(presetId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPresetItems(items: List<BodyMetricPresetItemEntity>)

    companion object {
        fun seedBuiltInMetrics(db: SupportSQLiteDatabase) {
            val existingCount = db.query("SELECT COUNT(*) FROM body_metrics WHERE isBuiltIn = 1").use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }
            if (existingCount >= BuiltInBodyMetrics.ALL.size) return

            val startedTransaction = !db.inTransaction()
            if (startedTransaction) {
                db.beginTransaction()
            }
            try {
                for (metric in BuiltInBodyMetrics.ALL) {
                    db.execSQL(
                        """
                        INSERT OR IGNORE INTO body_metrics
                        (id, name, unit, kind, supportsSide, isBuiltIn, isPinned, pinnedOrder, defaultOrder, isArchived, createdAtMillis)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent(),
                        arrayOf<Any?>(
                            metric.id,
                            metric.name,
                            metric.unit,
                            metric.kind.name,
                            if (metric.supportsSide) 1 else 0,
                            if (metric.isBuiltIn) 1 else 0,
                            if (metric.isPinned) 1 else 0,
                            metric.pinnedOrder,
                            metric.defaultOrder,
                            if (metric.isArchived) 1 else 0,
                            metric.createdAtMillis,
                        ),
                    )
                }
                if (startedTransaction) {
                    db.setTransactionSuccessful()
                }
            } finally {
                if (startedTransaction) {
                    db.endTransaction()
                }
            }
        }
    }
}
