package com.delaynore.fitty.domain

import kotlinx.coroutines.flow.Flow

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
