package com.delaynore.fitty.data.measurements

import androidx.room.withTransaction
import com.delaynore.fitty.data.local.BodyMeasurementEntity
import com.delaynore.fitty.data.local.BodyMeasurementEntryEntity
import com.delaynore.fitty.data.local.BodyMetricEntity
import com.delaynore.fitty.data.local.BodyMetricPresetEntity
import com.delaynore.fitty.data.local.BodyMetricPresetItemEntity
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.local.runStorageOperation
import com.delaynore.fitty.domain.BodyMeasurement
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BodyMeasurementsRepository
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.BodyMetricConflict
import com.delaynore.fitty.domain.BodyMetricPreset
import com.delaynore.fitty.domain.BodyMetricSummary
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.SaveEntryResult
import com.delaynore.fitty.domain.normalizeToMinuteMillis
import java.util.UUID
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

    override val presets: Flow<List<BodyMetricPreset>> = combine(
        dao.observePresets(),
        dao.observeAllPresetItems(),
    ) { presetEntities, itemEntities ->
        val itemsByPreset = itemEntities.groupBy { it.presetId }
        presetEntities.map { preset ->
            BodyMetricPreset(
                id = preset.id,
                name = preset.name,
                sortOrder = preset.sortOrder,
                metricIds = itemsByPreset[preset.id].orEmpty().sortedBy { it.position }.map { it.metricId },
            )
        }
    }

    override suspend fun setMetricPinned(metricId: String, isPinned: Boolean): Unit =
        runStorageOperation {
            database.withTransaction {
                if (isPinned) {
                    val existing = dao.getMetric(metricId) ?: return@withTransaction
                    if (!existing.isPinned) {
                        val nextOrder = (dao.getMaxPinnedOrder() ?: -1) + 1
                        dao.updateMetricPin(metricId = metricId, isPinned = true, pinnedOrder = nextOrder)
                    }
                } else {
                    dao.updateMetricPin(metricId = metricId, isPinned = false, pinnedOrder = null)
                    dao.getPinnedMetricIds().forEachIndexed { index, id ->
                        dao.updateMetricPin(metricId = id, isPinned = true, pinnedOrder = index)
                    }
                }
            }
        }

    override suspend fun reorderPinnedMetrics(orderedMetricIds: List<String>): Unit =
        runStorageOperation {
            database.withTransaction {
                orderedMetricIds.distinct().forEachIndexed { index, id ->
                    dao.updateMetricPin(metricId = id, isPinned = true, pinnedOrder = index)
                }
            }
        }

    override suspend fun savePreset(
        id: String?,
        name: String,
        metricIds: List<String>,
    ): String = runStorageOperation {
        val trimmedName = name.trim()
        require(trimmedName.isNotEmpty()) { "Preset name must not be empty" }
        val distinctIds = metricIds.distinct()
        database.withTransaction {
            val existing = id?.let { dao.getPreset(it) }
            val presetId = existing?.id ?: (id ?: UUID.randomUUID().toString())
            val sortOrder = existing?.sortOrder ?: ((dao.getMaxPresetSortOrder() ?: -1) + 1)
            dao.upsertPreset(
                BodyMetricPresetEntity(
                    id = presetId,
                    name = trimmedName,
                    sortOrder = sortOrder,
                ),
            )
            dao.deletePresetItems(presetId)
            if (distinctIds.isNotEmpty()) {
                dao.insertPresetItems(
                    distinctIds.mapIndexed { index, metricId ->
                        BodyMetricPresetItemEntity(
                            presetId = presetId,
                            metricId = metricId,
                            position = index,
                        )
                    },
                )
            }
            presetId
        }
    }

    override suspend fun deletePreset(presetId: String): Unit = runStorageOperation {
        dao.deletePresetById(presetId)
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
