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
import com.delaynore.fitty.domain.BodyMeasurementEntry
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BodyMeasurementsRepository
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.BodyMetricConflict
import com.delaynore.fitty.domain.BodyMetricKind
import com.delaynore.fitty.domain.BodyMetricPreset
import com.delaynore.fitty.domain.BodyMetricSummary
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.CustomMetricSaveResult
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.SaveEntryResult
import com.delaynore.fitty.domain.TimedBodyMeasurement
import com.delaynore.fitty.domain.buildBodyMetricSummaries
import com.delaynore.fitty.domain.normalizeToMinuteMillis
import com.delaynore.fitty.domain.validateCustomMetricName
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

    override val archivedMetrics: Flow<List<BodyMetric>> =
        dao.observeArchivedMetrics().map { list -> list.map { it.toDomain() } }

    override val allMetrics: Flow<List<BodyMetric>> =
        dao.observeAllMetrics().map { list -> list.map { it.toDomain() } }

    override val summaries: Flow<List<BodyMetricSummary>> = combine(
        dao.observeActiveMetrics(),
        dao.observeAllMeasurementsWithTime(),
    ) { metricEntities, allMeasurements ->
        buildBodyMetricSummaries(
            metrics = metricEntities.map { it.toDomain() },
            measurements = allMeasurements.map {
                TimedBodyMeasurement(
                    measurement = BodyMeasurement(it.id, it.entryId, it.metricId, it.side, it.value),
                    recordedAtMinuteMillis = it.recordedAtMinuteMillis,
                )
            },
        )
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
                upsertIntoExistingEntry(
                    targetEntryId = existingEntry.id,
                    inputs = inputs,
                    replaceExisting = replaceExisting,
                    onSaved = {
                        val affectsWeight = inputs.any { it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID }
                        val affectedCount = if (affectsWeight) countAffectedCompletedWorkoutsInDb(minuteMillis) else 0
                        SaveEntryResult.Saved(existingEntry.id, affectedCount)
                    },
                )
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
                upsertIntoExistingEntry(
                    targetEntryId = targetEntry.id,
                    inputs = inputs,
                    replaceExisting = replaceExisting,
                    onSaved = {
                        dao.deleteEntryById(entryId)
                        val affectedCount = countAffectedForUpdate(
                            oldMinuteMillis = oldMinuteMillis,
                            newMinuteMillis = newMinuteMillis,
                            oldHadWeight = oldMeasurements.any { it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID },
                            newHasWeight = inputs.any { it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID },
                        )
                        SaveEntryResult.Saved(targetEntry.id, affectedCount)
                    },
                )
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
                val affectedCount = countAffectedForUpdate(
                    oldMinuteMillis = oldMinuteMillis,
                    newMinuteMillis = newMinuteMillis,
                    oldHadWeight = oldMeasurements.any { it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID },
                    newHasWeight = inputs.any { it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID },
                )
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

    override suspend fun createCustomMetric(
        name: String,
        unit: String,
        supportsSide: Boolean,
        createdAtMillis: Long,
    ): CustomMetricSaveResult = runStorageOperation {
        database.withTransaction {
            val allMetrics = dao.getAllMetrics().map { it.toDomain() }
            val validationError = validateCustomMetricName(name, allMetrics)
            if (validationError != null) return@withTransaction validationError

            val nextOrder = (dao.getMaxDefaultOrder() ?: -1) + 1
            val entity = BodyMetricEntity(
                id = "custom_${UUID.randomUUID()}",
                name = name.trim(),
                unit = unit.trim(),
                kind = BodyMetricKind.CUSTOM,
                supportsSide = supportsSide,
                isBuiltIn = false,
                isPinned = false,
                pinnedOrder = null,
                defaultOrder = nextOrder,
                isArchived = false,
                createdAtMillis = createdAtMillis,
            )
            dao.insertMetric(entity)
            CustomMetricSaveResult.Success(entity.toDomain())
        }
    }

    override suspend fun updateCustomMetric(
        metricId: String,
        name: String,
        unit: String,
        supportsSide: Boolean,
    ): CustomMetricSaveResult = runStorageOperation {
        database.withTransaction {
            val existing = dao.getMetric(metricId) ?: return@withTransaction CustomMetricSaveResult.NotFound
            if (existing.isBuiltIn) return@withTransaction CustomMetricSaveResult.NotCustomMetric

            val allMetrics = dao.getAllMetrics().map { it.toDomain() }
            val validationError = validateCustomMetricName(name, allMetrics, excludeMetricId = metricId)
            if (validationError != null) return@withTransaction validationError

            val hasMeasurements = dao.countMeasurementsForMetric(metricId) > 0
            val updated = existing.copy(
                name = name.trim(),
                unit = if (hasMeasurements) existing.unit else unit.trim(),
                supportsSide = if (hasMeasurements) existing.supportsSide else supportsSide,
            )
            dao.updateMetric(updated)
            CustomMetricSaveResult.Success(updated.toDomain())
        }
    }

    override suspend fun setMetricArchived(metricId: String, archived: Boolean): Boolean =
        runStorageOperation {
            database.withTransaction {
                val existing = dao.getMetric(metricId) ?: return@withTransaction false
                if (existing.isBuiltIn) return@withTransaction false
                if (existing.isArchived == archived) return@withTransaction true
                dao.updateMetric(existing.copy(isArchived = archived, isPinned = if (archived) false else existing.isPinned))
                true
            }
        }

    override suspend fun countMeasurementsForMetric(metricId: String): Int =
        runStorageOperation {
            dao.countMeasurementsForMetric(metricId)
        }

    override suspend fun deleteCustomMetric(metricId: String): Int =
        runStorageOperation {
            database.withTransaction {
                val existing = dao.getMetric(metricId) ?: return@withTransaction 0
                if (existing.isBuiltIn) return@withTransaction 0
                val count = dao.countMeasurementsForMetric(metricId)
                dao.deleteCustomMetricById(metricId)
                dao.deleteEmptyEntries()
                count
            }
        }

    private suspend fun upsertIntoExistingEntry(
        targetEntryId: Long,
        inputs: List<BodyMeasurementInput>,
        replaceExisting: Boolean,
        onSaved: suspend () -> SaveEntryResult.Saved,
    ): SaveEntryResult {
        val existingMeasurements = dao.getMeasurementsForEntry(targetEntryId)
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
            return SaveEntryResult.Conflict(conflicts)
        }
        for (input in inputs) {
            val existing = byKey[input.metricId to input.side]
            if (existing != null) {
                dao.updateMeasurement(existing.copy(value = input.value))
            } else {
                dao.insertMeasurement(
                    BodyMeasurementEntity(
                        entryId = targetEntryId,
                        metricId = input.metricId,
                        side = input.side,
                        value = input.value,
                    ),
                )
            }
        }
        return onSaved()
    }

    override suspend fun countAffectedCompletedWorkoutsForEdit(
        originalMinute: Long,
        newMinute: Long,
        hadWeight: Boolean,
        hasWeight: Boolean,
    ): Int = runStorageOperation {
        database.withTransaction { countAffectedForUpdate(originalMinute, newMinute, hadWeight, hasWeight) }
    }

    private suspend fun countAffectedForUpdate(
        oldMinuteMillis: Long,
        newMinuteMillis: Long,
        oldHadWeight: Boolean,
        newHasWeight: Boolean,
    ): Int {
        if (!oldHadWeight && !newHasWeight) return 0
        if (oldMinuteMillis == newMinuteMillis) {
            return countAffectedCompletedWorkoutsInDb(newMinuteMillis)
        }
        val firstRange = if (oldHadWeight) {
            val end = dao.getNextRecordedMinuteAfter(
                metricId = BuiltInBodyMetrics.BODY_WEIGHT_ID,
                side = MeasurementSide.UNSPECIFIED,
                afterMinuteMillis = oldMinuteMillis,
            ) ?: Long.MAX_VALUE
            oldMinuteMillis to end
        } else {
            null
        }
        val secondRange = if (newHasWeight) {
            val next = dao.getNextRecordedMinuteAfter(
                metricId = BuiltInBodyMetrics.BODY_WEIGHT_ID,
                side = MeasurementSide.UNSPECIFIED,
                afterMinuteMillis = newMinuteMillis,
            )
            val end = if (oldHadWeight && next == oldMinuteMillis) {
                dao.getNextRecordedMinuteAfter(
                    metricId = BuiltInBodyMetrics.BODY_WEIGHT_ID,
                    side = MeasurementSide.UNSPECIFIED,
                    afterMinuteMillis = oldMinuteMillis,
                )
            } else {
                next
            }
            newMinuteMillis to (end ?: Long.MAX_VALUE)
        } else {
            null
        }
        val ranges = listOfNotNull(firstRange, secondRange).sortedBy { it.first }
        val merged = mutableListOf<Pair<Long, Long>>()
        for (range in ranges) {
            val last = merged.lastOrNull()
            if (last != null && range.first <= last.second) {
                merged[merged.lastIndex] = last.first to maxOf(last.second, range.second)
            } else {
                merged += range
            }
        }
        return merged.sumOf { (from, to) ->
            workoutDao.countCompletedBodyweightWorkoutsInRange(
                fromMillisInclusive = from,
                toMillisExclusive = to,
            )
        }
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
