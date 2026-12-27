package com.delaynore.fitty.data.measurements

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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class FakeBodyMeasurementsRepository(
    initialMetrics: List<BodyMetric> = BuiltInBodyMetrics.ALL,
) : BodyMeasurementsRepository {
    private val metricsFlow = MutableStateFlow(initialMetrics.sortedMetrics())
    private val entriesFlow = MutableStateFlow<List<BodyMeasurementEntry>>(emptyList())
    private val presetsFlow = MutableStateFlow<List<BodyMetricPreset>>(emptyList())
    private var nextEntryId = 1L
    private var nextMeasurementId = 1L
    private var nextCustomMetricId = 1
    var affectedWorkoutsCount: Int = 0

    override val metrics: Flow<List<BodyMetric>> = metricsFlow.map { list -> list.filterNot { it.isArchived } }

    override val archivedMetrics: Flow<List<BodyMetric>> = metricsFlow.map { list -> list.filter { it.isArchived } }

    override val allMetrics: Flow<List<BodyMetric>> = metricsFlow

    override val presets: Flow<List<BodyMetricPreset>> = presetsFlow

    override val entries: Flow<List<BodyMeasurementEntry>> = entriesFlow.map { list ->
        list.sortedByDescending { it.recordedAtMinuteMillis }
    }

    override suspend fun getEntryById(entryId: Long): BodyMeasurementEntry? =
        entriesFlow.value.firstOrNull { it.id == entryId }

    override val summaries: Flow<List<BodyMetricSummary>> = combine(
        metricsFlow,
        entriesFlow,
    ) { metrics, entries ->
        buildBodyMetricSummaries(
            metrics = metrics.filterNot { it.isArchived },
            measurements = entries.flatMap { entry ->
                entry.measurements.map { measurement ->
                    TimedBodyMeasurement(measurement, entry.recordedAtMinuteMillis)
                }
            },
        )
    }

    override suspend fun getLatestBodyWeightAtOrBefore(timestampMillis: Long): BodyMeasurement? {
        val minute = normalizeToMinuteMillis(timestampMillis)
        return entriesFlow.value
            .filter { it.recordedAtMinuteMillis <= minute }
            .sortedByDescending { it.recordedAtMinuteMillis }
            .flatMap { it.measurements }
            .firstOrNull {
                it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID &&
                    it.side == MeasurementSide.UNSPECIFIED
            }
    }

    override suspend fun getLatestValueBefore(
        metricId: String,
        side: MeasurementSide,
        beforeMinuteMillis: Long,
    ): Double? {
        return entriesFlow.value
            .filter { it.recordedAtMinuteMillis < beforeMinuteMillis }
            .sortedByDescending { it.recordedAtMinuteMillis }
            .flatMap { it.measurements }
            .firstOrNull { it.metricId == metricId && it.side == side }
            ?.value
    }

    override suspend fun saveEntry(
        recordedAtMinuteMillis: Long,
        inputs: List<BodyMeasurementInput>,
        replaceExisting: Boolean,
    ): SaveEntryResult {
        val minute = normalizeToMinuteMillis(recordedAtMinuteMillis)
        if (inputs.isEmpty()) return SaveEntryResult.Saved(-1L, 0)
        val current = entriesFlow.value.toMutableList()
        val existingIndex = current.indexOfFirst { it.recordedAtMinuteMillis == minute }
        if (existingIndex >= 0) {
            val existing = current[existingIndex]
            val byKey = existing.measurements.associateBy { it.metricId to it.side }
            val conflicts = inputs.mapNotNull { input ->
                val match = byKey[input.metricId to input.side] ?: return@mapNotNull null
                val name = metricsFlow.value.find { it.id == input.metricId }?.name ?: input.metricId
                BodyMetricConflict(input.metricId, name, input.side, match.value, input.value)
            }
            if (conflicts.isNotEmpty() && !replaceExisting) {
                return SaveEntryResult.Conflict(conflicts)
            }
            val updated = existing.measurements.toMutableList()
            for (input in inputs) {
                val idx = updated.indexOfFirst { it.metricId == input.metricId && it.side == input.side }
                if (idx >= 0) {
                    updated[idx] = updated[idx].copy(value = input.value)
                } else {
                    updated.add(BodyMeasurement(nextMeasurementId++, existing.id, input.metricId, input.side, input.value))
                }
            }
            current[existingIndex] = existing.copy(measurements = updated)
            entriesFlow.value = current
            return SaveEntryResult.Saved(existing.id, affectedWorkoutsCount)
        } else {
            val entryId = nextEntryId++
            val measurements = inputs.map {
                BodyMeasurement(nextMeasurementId++, entryId, it.metricId, it.side, it.value)
            }
            current.add(BodyMeasurementEntry(entryId, minute, measurements))
            entriesFlow.value = current
            return SaveEntryResult.Saved(entryId, affectedWorkoutsCount)
        }
    }

    override suspend fun updateEntry(
        entryId: Long,
        recordedAtMinuteMillis: Long,
        inputs: List<BodyMeasurementInput>,
        replaceExisting: Boolean,
    ): SaveEntryResult {
        val minute = normalizeToMinuteMillis(recordedAtMinuteMillis)
        val current = entriesFlow.value.toMutableList()
        val index = current.indexOfFirst { it.id == entryId }
        if (index < 0) return SaveEntryResult.Saved(-1L, 0)
        if (inputs.isEmpty()) {
            current.removeAt(index)
            entriesFlow.value = current
            return SaveEntryResult.Saved(-1L, affectedWorkoutsCount)
        }
        val targetIndex = current.indexOfFirst { it.id != entryId && it.recordedAtMinuteMillis == minute }
        if (targetIndex >= 0) {
            val target = current[targetIndex]
            val byKey = target.measurements.associateBy { it.metricId to it.side }
            val conflicts = inputs.mapNotNull { input ->
                val match = byKey[input.metricId to input.side] ?: return@mapNotNull null
                val name = metricsFlow.value.find { it.id == input.metricId }?.name ?: input.metricId
                BodyMetricConflict(input.metricId, name, input.side, match.value, input.value)
            }
            if (conflicts.isNotEmpty() && !replaceExisting) {
                return SaveEntryResult.Conflict(conflicts)
            }
            val updated = target.measurements.toMutableList()
            for (input in inputs) {
                val idx = updated.indexOfFirst { it.metricId == input.metricId && it.side == input.side }
                if (idx >= 0) {
                    updated[idx] = updated[idx].copy(value = input.value)
                } else {
                    updated.add(BodyMeasurement(nextMeasurementId++, target.id, input.metricId, input.side, input.value))
                }
            }
            current[targetIndex] = target.copy(measurements = updated)
            current.removeAt(index)
            entriesFlow.value = current
            return SaveEntryResult.Saved(target.id, affectedWorkoutsCount)
        }
        val measurements = inputs.map {
            BodyMeasurement(nextMeasurementId++, entryId, it.metricId, it.side, it.value)
        }
        current[index] = BodyMeasurementEntry(entryId, minute, measurements)
        entriesFlow.value = current
        return SaveEntryResult.Saved(entryId, affectedWorkoutsCount)
    }

    override suspend fun deleteMeasurement(measurementId: Long): Boolean {
        val current = entriesFlow.value.toMutableList()
        val entryIndex = current.indexOfFirst { entry -> entry.measurements.any { it.id == measurementId } }
        if (entryIndex < 0) return false
        val entry = current[entryIndex]
        val remaining = entry.measurements.filterNot { it.id == measurementId }
        return if (remaining.isEmpty()) {
            current.removeAt(entryIndex)
            entriesFlow.value = current
            true
        } else {
            current[entryIndex] = entry.copy(measurements = remaining)
            entriesFlow.value = current
            false
        }
    }

    override suspend fun deleteEntry(entryId: Long) {
        entriesFlow.value = entriesFlow.value.filterNot { it.id == entryId }
    }

    override suspend fun countAffectedCompletedWorkoutsForEdit(
        originalMinute: Long,
        newMinute: Long,
        hadWeight: Boolean,
        hasWeight: Boolean,
    ): Int = countAffectedCompletedWorkouts(minOf(originalMinute, newMinute))

    override suspend fun countAffectedCompletedWorkouts(changedAtMinuteMillis: Long): Int =
        affectedWorkoutsCount

    override suspend fun createCustomMetric(
        name: String,
        unit: String,
        supportsSide: Boolean,
        createdAtMillis: Long,
    ): CustomMetricSaveResult {
        val current = metricsFlow.value
        val error = validateCustomMetricName(name, current)
        if (error != null) return error
        val metric = BodyMetric(
            id = "custom_${nextCustomMetricId++}",
            name = name.trim(),
            unit = unit.trim(),
            kind = BodyMetricKind.CUSTOM,
            supportsSide = supportsSide,
            isBuiltIn = false,
            isPinned = false,
            pinnedOrder = null,
            defaultOrder = (current.maxOfOrNull { it.defaultOrder } ?: -1) + 1,
            isArchived = false,
            createdAtMillis = createdAtMillis,
        )
        metricsFlow.value = current + metric
        return CustomMetricSaveResult.Success(metric)
    }

    override suspend fun updateCustomMetric(
        metricId: String,
        name: String,
        unit: String,
        supportsSide: Boolean,
    ): CustomMetricSaveResult {
        val current = metricsFlow.value
        val existing = current.find { it.id == metricId } ?: return CustomMetricSaveResult.NotFound
        if (existing.isBuiltIn) return CustomMetricSaveResult.NotCustomMetric
        val error = validateCustomMetricName(name, current, excludeMetricId = metricId)
        if (error != null) return error
        val hasMeasurements = countMeasurementsForMetric(metricId) > 0
        val updated = existing.copy(
            name = name.trim(),
            unit = if (hasMeasurements) existing.unit else unit.trim(),
            supportsSide = if (hasMeasurements) existing.supportsSide else supportsSide,
        )
        metricsFlow.value = current.map { if (it.id == metricId) updated else it }
        return CustomMetricSaveResult.Success(updated)
    }

    override suspend fun setMetricArchived(metricId: String, archived: Boolean): Boolean {
        val current = metricsFlow.value
        val existing = current.find { it.id == metricId } ?: return false
        if (existing.isBuiltIn) return false
        metricsFlow.value = current.map {
            if (it.id == metricId) it.copy(isArchived = archived, isPinned = if (archived) false else it.isPinned) else it
        }
        return true
    }

    override suspend fun countMeasurementsForMetric(metricId: String): Int =
        entriesFlow.value.sumOf { entry -> entry.measurements.count { it.metricId == metricId } }

    override suspend fun deleteCustomMetric(metricId: String): Int {
        val existing = metricsFlow.value.find { it.id == metricId } ?: return 0
        if (existing.isBuiltIn) return 0
        val count = countMeasurementsForMetric(metricId)
        metricsFlow.value = metricsFlow.value.filterNot { it.id == metricId }
        entriesFlow.value = entriesFlow.value
            .map { entry -> entry.copy(measurements = entry.measurements.filterNot { it.metricId == metricId }) }
            .filter { it.measurements.isNotEmpty() }
        return count
    }

    override suspend fun setMetricPinned(metricId: String, isPinned: Boolean) {
        val current = metricsFlow.value.toMutableList()
        val idx = current.indexOfFirst { it.id == metricId }
        if (idx < 0) return
        if (isPinned) {
            if (!current[idx].isPinned) {
                val maxOrder = current.filter { it.isPinned }.mapNotNull { it.pinnedOrder }.maxOrNull() ?: -1
                current[idx] = current[idx].copy(isPinned = true, pinnedOrder = maxOrder + 1)
            }
        } else {
            current[idx] = current[idx].copy(isPinned = false, pinnedOrder = null)
            var order = 0
            for (i in current.indices) {
                if (current[i].isPinned) {
                    current[i] = current[i].copy(pinnedOrder = order++)
                }
            }
        }
        metricsFlow.value = current.sortedMetrics()
    }

    override suspend fun reorderPinnedMetrics(orderedMetricIds: List<String>) {
        val orderById = orderedMetricIds.distinct().withIndex().associate { it.value to it.index }
        metricsFlow.value = metricsFlow.value.map { metric ->
            val newOrder = orderById[metric.id]
            if (newOrder != null) {
                metric.copy(isPinned = true, pinnedOrder = newOrder)
            } else {
                metric
            }
        }.sortedMetrics()
    }

    override suspend fun savePreset(
        id: String?,
        name: String,
        metricIds: List<String>,
    ): String {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Preset name must not be empty" }
        val current = presetsFlow.value.toMutableList()
        val existingIdx = if (id != null) current.indexOfFirst { it.id == id } else -1
        val presetId = if (existingIdx >= 0) current[existingIdx].id else (id ?: UUID.randomUUID().toString())
        val sortOrder = if (existingIdx >= 0) {
            current[existingIdx].sortOrder
        } else {
            (current.maxOfOrNull { it.sortOrder } ?: -1) + 1
        }
        val preset = BodyMetricPreset(
            id = presetId,
            name = trimmed,
            sortOrder = sortOrder,
            metricIds = metricIds.distinct(),
        )
        if (existingIdx >= 0) {
            current[existingIdx] = preset
        } else {
            current.add(preset)
        }
        presetsFlow.value = current.sortedBy { it.sortOrder }
        return presetId
    }

    override suspend fun deletePreset(presetId: String) {
        presetsFlow.value = presetsFlow.value.filterNot { it.id == presetId }
    }

    private fun List<BodyMetric>.sortedMetrics(): List<BodyMetric> = sortedWith(
        compareByDescending<BodyMetric> { it.isPinned }
            .thenBy { it.pinnedOrder ?: Int.MAX_VALUE }
            .thenBy { it.defaultOrder }
            .thenBy { it.name },
    )
}
