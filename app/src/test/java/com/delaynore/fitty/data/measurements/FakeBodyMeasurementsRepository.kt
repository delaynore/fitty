package com.delaynore.fitty.data.measurements

import com.delaynore.fitty.domain.BodyMeasurement
import com.delaynore.fitty.domain.BodyMeasurementEntry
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
    var affectedWorkoutsCount: Int = 0

    override val metrics: Flow<List<BodyMetric>> = metricsFlow

    override val presets: Flow<List<BodyMetricPreset>> = presetsFlow

    override val summaries: Flow<List<BodyMetricSummary>> = combine(
        metricsFlow,
        entriesFlow,
    ) { metrics, entries ->
        val flattened = entries
            .sortedByDescending { it.recordedAtMinuteMillis }
            .flatMap { entry ->
                entry.measurements
                    .filter { it.side == MeasurementSide.UNSPECIFIED }
                    .map { entry.recordedAtMinuteMillis to it }
            }
            .groupBy { it.second.metricId }
        metrics.filterNot { it.isArchived }.map { metric ->
            val history = flattened[metric.id].orEmpty()
            val latest = history.firstOrNull()
            val previous = history.getOrNull(1)
            BodyMetricSummary(
                metric = metric,
                side = MeasurementSide.UNSPECIFIED,
                latest = latest?.second,
                latestRecordedAtMinuteMillis = latest?.first,
                previousValue = previous?.second?.value,
            )
        }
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

    override suspend fun countAffectedCompletedWorkouts(changedAtMinuteMillis: Long): Int =
        affectedWorkoutsCount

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
