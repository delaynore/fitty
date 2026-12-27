package com.delaynore.fitty.domain

import kotlinx.coroutines.flow.Flow

internal suspend fun BodyMeasurementsRepository.checkEntryWarnings(
    minute: Long,
    inputs: List<BodyMeasurementInput>,
    metrics: List<BodyMetric>,
): List<String> = buildList {
    for (input in inputs) {
        val metric = metrics.firstOrNull { it.id == input.metricId } ?: continue
        val previous = getLatestValueBefore(metric.id, input.side, minute)
        val warning = checkBodyMeasurementDeviation(metric, input.value, previous, input.side) ?: continue
        add("${warning.metricName} — изменение более чем на 20 %")
    }
    if (inputs.any { it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID }) {
        val affected = countAffectedCompletedWorkouts(minute)
        if (affected > 0) add("Затронуто завершённых тренировок: $affected")
    }
}

interface BodyMeasurementsRepository {
    val metrics: Flow<List<BodyMetric>>
    val archivedMetrics: Flow<List<BodyMetric>>
    val allMetrics: Flow<List<BodyMetric>>
    val summaries: Flow<List<BodyMetricSummary>>
    val entries: Flow<List<BodyMeasurementEntry>>
    val presets: Flow<List<BodyMetricPreset>>

    suspend fun getLatestBodyWeightAtOrBefore(timestampMillis: Long): BodyMeasurement?

    suspend fun getLatestValueBefore(
        metricId: String,
        side: MeasurementSide = MeasurementSide.UNSPECIFIED,
        beforeMinuteMillis: Long,
    ): Double?

    suspend fun getEntryById(entryId: Long): BodyMeasurementEntry?

    suspend fun saveEntry(
        recordedAtMinuteMillis: Long,
        inputs: List<BodyMeasurementInput>,
        replaceExisting: Boolean = false,
    ): SaveEntryResult

    suspend fun updateEntry(
        entryId: Long,
        recordedAtMinuteMillis: Long,
        inputs: List<BodyMeasurementInput>,
        replaceExisting: Boolean = false,
    ): SaveEntryResult

    suspend fun deleteMeasurement(measurementId: Long): Boolean

    suspend fun deleteEntry(entryId: Long)

    suspend fun countAffectedCompletedWorkouts(
        changedAtMinuteMillis: Long,
    ): Int

    suspend fun countAffectedCompletedWorkoutsForEdit(
        originalMinute: Long,
        newMinute: Long,
        hadWeight: Boolean,
        hasWeight: Boolean,
    ): Int

    suspend fun createCustomMetric(
        name: String,
        unit: String,
        supportsSide: Boolean,
        createdAtMillis: Long = System.currentTimeMillis(),
    ): CustomMetricSaveResult

    suspend fun updateCustomMetric(
        metricId: String,
        name: String,
        unit: String,
        supportsSide: Boolean,
    ): CustomMetricSaveResult

    suspend fun setMetricArchived(metricId: String, archived: Boolean): Boolean

    suspend fun countMeasurementsForMetric(metricId: String): Int

    suspend fun deleteCustomMetric(metricId: String): Int

    suspend fun setMetricPinned(metricId: String, isPinned: Boolean)

    suspend fun reorderPinnedMetrics(orderedMetricIds: List<String>)

    suspend fun savePreset(
        id: String? = null,
        name: String,
        metricIds: List<String>,
    ): String

    suspend fun deletePreset(presetId: String)
}
