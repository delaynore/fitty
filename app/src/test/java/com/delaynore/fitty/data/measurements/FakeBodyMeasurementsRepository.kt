package com.delaynore.fitty.data.measurements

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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeBodyMeasurementsRepository(
    initialMetrics: List<BodyMetric> = BuiltInBodyMetrics.ALL,
) : BodyMeasurementsRepository {
    private val metricsFlow = MutableStateFlow(initialMetrics)
    private val entriesFlow = MutableStateFlow<List<BodyMeasurementEntry>>(emptyList())
    private var nextEntryId = 1L
    private var nextMeasurementId = 1L
    var affectedWorkoutsCount: Int = 0

    override val metrics: Flow<List<BodyMetric>> = metricsFlow

    override val summaries: Flow<List<BodyMetricSummary>> = entriesFlow.map { entries ->
        val flattened = entries
            .sortedByDescending { it.recordedAtMinuteMillis }
            .flatMap { entry ->
                entry.measurements
                    .filter { it.side == MeasurementSide.UNSPECIFIED }
                    .map { entry.recordedAtMinuteMillis to it }
            }
            .groupBy { it.second.metricId }
        metricsFlow.value.filterNot { it.isArchived }.map { metric ->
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
}
