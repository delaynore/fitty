package com.delaynore.fitty.data.measurements

import androidx.room.withTransaction
import com.delaynore.fitty.data.local.BodyMeasurementEntity
import com.delaynore.fitty.data.local.BodyMeasurementEntryEntity
import com.delaynore.fitty.data.local.BodyMetricEntity
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.local.runStorageOperation
import com.delaynore.fitty.domain.BodyMeasurement
import com.delaynore.fitty.domain.BodyMeasurementEntry
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BodyMeasurementsRepository
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.BodyMetricConflict
import com.delaynore.fitty.domain.BodyMetricSummary
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.SaveEntryResult
import com.delaynore.fitty.domain.normalizeToMinuteMillis
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

internal class RoomBodyMeasurementsRepository(
    private val database: FittyDatabase,
) : BodyMeasurementsRepository {
    private val dao = database.bodyMeasurements()
    private val workoutDao = database.workouts()

    override val metrics: Flow<List<BodyMetric>> =
        dao.observeActiveMetrics().map { list -> list.map { it.toDomain() } }

    override val summaries: Flow<List<BodyMetricSummary>> = combine(
        dao.observeActiveMetrics(),
        dao.observeAllMeasurementsWithTime(),
    ) { metricEntities, allMeasurements ->
        val byMetric = allMeasurements
            .filter { it.side == MeasurementSide.UNSPECIFIED }
            .groupBy { it.metricId }
        metricEntities.map { entity ->
            val metric = entity.toDomain()
            val history = byMetric[metric.id].orEmpty()
            val latest = history.firstOrNull()
            val previous = history.getOrNull(1)
            BodyMetricSummary(
                metric = metric,
                side = MeasurementSide.UNSPECIFIED,
                latest = latest?.let { BodyMeasurement(it.id, it.entryId, it.metricId, it.side, it.value) },
                latestRecordedAtMinuteMillis = latest?.recordedAtMinuteMillis,
                previousValue = previous?.value,
            )
        }
    }

    override val entries: Flow<List<BodyMeasurementEntry>> =
        dao.observeAllMeasurementsWithTime().map { allMeasurements ->
            allMeasurements
                .groupBy { it.entryId }
                .map { (entryId, rows) ->
                    BodyMeasurementEntry(
                        id = entryId,
                        recordedAtMinuteMillis = rows.first().recordedAtMinuteMillis,
                        measurements = rows
                            .sortedBy { it.id }
                            .map { row ->
                                BodyMeasurement(
                                    id = row.id,
                                    entryId = row.entryId,
                                    metricId = row.metricId,
                                    side = row.side,
                                    value = row.value,
                                )
                            },
                    )
                }
                .sortedByDescending { it.recordedAtMinuteMillis }
        }

    override suspend fun getEntryById(entryId: Long): BodyMeasurementEntry? = runStorageOperation {
        val entry = dao.getEntryById(entryId) ?: return@runStorageOperation null
        val measurements = dao.getMeasurementsForEntry(entryId)
            .sortedBy { it.id }
            .map { it.toDomain() }
        BodyMeasurementEntry(
            id = entry.id,
            recordedAtMinuteMillis = entry.recordedAtMinuteMillis,
            measurements = measurements,
        )
    }

    override suspend fun getLatestBodyWeightAtOrBefore(timestampMillis: Long): BodyMeasurement? =
        runStorageOperation {
            val minuteMillis = normalizeToMinuteMillis(timestampMillis)
            dao.getLatestAtOrBefore(
                metricId = BuiltInBodyMetrics.BODY_WEIGHT_ID,
                side = MeasurementSide.UNSPECIFIED,
                atOrBeforeMinuteMillis = minuteMillis,
            )?.toDomain()
        }

    override suspend fun getLatestValueBefore(
        metricId: String,
        side: MeasurementSide,
        beforeMinuteMillis: Long,
    ): Double? = runStorageOperation {
        dao.getLatestValueBefore(metricId, side, beforeMinuteMillis)
    }

    override suspend fun saveEntry(
        recordedAtMinuteMillis: Long,
        inputs: List<BodyMeasurementInput>,
        replaceExisting: Boolean,
    ): SaveEntryResult = runStorageOperation {
        val minuteMillis = normalizeToMinuteMillis(recordedAtMinuteMillis)
        if (inputs.isEmpty()) {
            return@runStorageOperation SaveEntryResult.Saved(entryId = -1L, affectedCompletedWorkouts = 0)
        }
        database.withTransaction {
            val existingEntry = dao.getEntryByMinute(minuteMillis)
            if (existingEntry != null) {
                val existingMeasurements = dao.getMeasurementsForEntry(existingEntry.id)
                val byKey = existingMeasurements.associateBy { it.metricId to it.side }
                val conflicts = inputs.mapNotNull { input ->
                    val existing = byKey[input.metricId to input.side] ?: return@mapNotNull null
                    val metricName = dao.getMetric(input.metricId)?.name ?: input.metricId
                    BodyMetricConflict(
                        metricId = input.metricId,
                        metricName = metricName,
                        side = input.side,
                        existingValue = existing.value,
                        newValue = input.value,
                    )
                }
                if (conflicts.isNotEmpty() && !replaceExisting) {
                    return@withTransaction SaveEntryResult.Conflict(conflicts)
                }
                for (input in inputs) {
                    val existing = byKey[input.metricId to input.side]
                    if (existing != null) {
                        dao.updateMeasurement(existing.copy(value = input.value))
                    } else {
                        dao.insertMeasurement(
                            BodyMeasurementEntity(
                                entryId = existingEntry.id,
                                metricId = input.metricId,
                                side = input.side,
                                value = input.value,
                            ),
                        )
                    }
                }
                val affectsWeight = inputs.any { it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID }
                val affectedCount = if (affectsWeight) countAffectedCompletedWorkoutsInDb(minuteMillis) else 0
                SaveEntryResult.Saved(existingEntry.id, affectedCount)
            } else {
                val entryId = dao.insertEntry(BodyMeasurementEntryEntity(recordedAtMinuteMillis = minuteMillis))
                for (input in inputs) {
                    dao.insertMeasurement(
                        BodyMeasurementEntity(
                            entryId = entryId,
                            metricId = input.metricId,
                            side = input.side,
                            value = input.value,
                        ),
                    )
                }
                val affectsWeight = inputs.any { it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID }
                val affectedCount = if (affectsWeight) countAffectedCompletedWorkoutsInDb(minuteMillis) else 0
                SaveEntryResult.Saved(entryId, affectedCount)
            }
        }
    }

    override suspend fun updateEntry(
        entryId: Long,
        recordedAtMinuteMillis: Long,
        inputs: List<BodyMeasurementInput>,
        replaceExisting: Boolean,
    ): SaveEntryResult = runStorageOperation {
        val newMinuteMillis = normalizeToMinuteMillis(recordedAtMinuteMillis)
        database.withTransaction {
            val existingEntry = dao.getEntryById(entryId)
                ?: return@withTransaction SaveEntryResult.Saved(entryId = -1L, affectedCompletedWorkouts = 0)
            val oldMinuteMillis = existingEntry.recordedAtMinuteMillis
            val oldMeasurements = dao.getMeasurementsForEntry(entryId)

            if (inputs.isEmpty()) {
                val hadWeight = oldMeasurements.any { it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID }
                dao.deleteEntryById(entryId)
                val affectedCount = if (hadWeight) countAffectedCompletedWorkoutsInDb(oldMinuteMillis) else 0
                return@withTransaction SaveEntryResult.Saved(entryId = -1L, affectedCompletedWorkouts = affectedCount)
            }

            val targetEntry = if (newMinuteMillis != oldMinuteMillis) {
                dao.getEntryByMinute(newMinuteMillis)?.takeIf { it.id != entryId }
            } else {
                null
            }

            if (targetEntry != null) {
                val targetMeasurements = dao.getMeasurementsForEntry(targetEntry.id)
                val targetByKey = targetMeasurements.associateBy { it.metricId to it.side }
                val conflicts = inputs.mapNotNull { input ->
                    val existing = targetByKey[input.metricId to input.side] ?: return@mapNotNull null
                    val metricName = dao.getMetric(input.metricId)?.name ?: input.metricId
                    BodyMetricConflict(
                        metricId = input.metricId,
                        metricName = metricName,
                        side = input.side,
                        existingValue = existing.value,
                        newValue = input.value,
                    )
                }
                if (conflicts.isNotEmpty() && !replaceExisting) {
                    return@withTransaction SaveEntryResult.Conflict(conflicts)
                }
                for (input in inputs) {
                    val existing = targetByKey[input.metricId to input.side]
                    if (existing != null) {
                        dao.updateMeasurement(existing.copy(value = input.value))
                    } else {
                        dao.insertMeasurement(
                            BodyMeasurementEntity(
                                entryId = targetEntry.id,
                                metricId = input.metricId,
                                side = input.side,
                                value = input.value,
                            ),
                        )
                    }
                }
                dao.deleteEntryById(entryId)
                val affectsWeight = inputs.any { it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID } ||
                    oldMeasurements.any { it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID }
                val affectedCount = if (affectsWeight) {
                    countAffectedCompletedWorkoutsInDb(minOf(oldMinuteMillis, newMinuteMillis))
                } else {
                    0
                }
                SaveEntryResult.Saved(targetEntry.id, affectedCount)
            } else {
                if (newMinuteMillis != oldMinuteMillis) {
                    dao.updateEntry(existingEntry.copy(recordedAtMinuteMillis = newMinuteMillis))
                }
                dao.deleteMeasurementsForEntry(entryId)
                for (input in inputs) {
                    dao.insertMeasurement(
                        BodyMeasurementEntity(
                            entryId = entryId,
                            metricId = input.metricId,
                            side = input.side,
                            value = input.value,
                        ),
                    )
                }
                val affectsWeight = inputs.any { it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID } ||
                    oldMeasurements.any { it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID }
                val affectedCount = if (affectsWeight) {
                    countAffectedCompletedWorkoutsInDb(minOf(oldMinuteMillis, newMinuteMillis))
                } else {
                    0
                }
                SaveEntryResult.Saved(entryId, affectedCount)
            }
        }
    }

    override suspend fun deleteMeasurement(measurementId: Long): Boolean = runStorageOperation {
        database.withTransaction {
            val measurement = dao.getMeasurementById(measurementId) ?: return@withTransaction false
            dao.deleteMeasurementById(measurementId)
            val remaining = dao.getMeasurementsForEntry(measurement.entryId)
            if (remaining.isEmpty()) {
                dao.deleteEntryById(measurement.entryId)
                true
            } else {
                false
            }
        }
    }

    override suspend fun deleteEntry(entryId: Long) = runStorageOperation {
        dao.deleteEntryById(entryId)
    }

    override suspend fun countAffectedCompletedWorkouts(changedAtMinuteMillis: Long): Int =
        runStorageOperation {
            countAffectedCompletedWorkoutsInDb(normalizeToMinuteMillis(changedAtMinuteMillis))
        }

    private suspend fun countAffectedCompletedWorkoutsInDb(changedAtMinuteMillis: Long): Int {
        val nextMinute = dao.getNextRecordedMinuteAfter(
            metricId = BuiltInBodyMetrics.BODY_WEIGHT_ID,
            side = MeasurementSide.UNSPECIFIED,
            afterMinuteMillis = changedAtMinuteMillis,
        ) ?: Long.MAX_VALUE
        return workoutDao.countCompletedBodyweightWorkoutsInRange(
            fromMillisInclusive = changedAtMinuteMillis,
            toMillisExclusive = nextMinute,
        )
    }
}

private fun BodyMetricEntity.toDomain() = BodyMetric(
    id = id,
    name = name,
    unit = unit,
    kind = kind,
    supportsSide = supportsSide,
    isBuiltIn = isBuiltIn,
    isPinned = isPinned,
    pinnedOrder = pinnedOrder,
    defaultOrder = defaultOrder,
    isArchived = isArchived,
    createdAtMillis = createdAtMillis,
)

private fun BodyMeasurementEntity.toDomain() = BodyMeasurement(
    id = id,
    entryId = entryId,
    metricId = metricId,
    side = side,
    value = value,
)
