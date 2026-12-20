package com.delaynore.fitty.domain

import kotlinx.coroutines.flow.Flow

interface BodyMeasurementsRepository {
    val metrics: Flow<List<BodyMetric>>
    val summaries: Flow<List<BodyMetricSummary>>
    val presets: Flow<List<BodyMetricPreset>>

    suspend fun getLatestBodyWeightAtOrBefore(timestampMillis: Long): BodyMeasurement?

    suspend fun getLatestValueBefore(
        metricId: String,
        side: MeasurementSide = MeasurementSide.UNSPECIFIED,
        beforeMinuteMillis: Long,
    ): Double?

    suspend fun saveEntry(
        recordedAtMinuteMillis: Long,
        inputs: List<BodyMeasurementInput>,
        replaceExisting: Boolean = false,
    ): SaveEntryResult

    suspend fun countAffectedCompletedWorkouts(
        changedAtMinuteMillis: Long,
    ): Int

    suspend fun setMetricPinned(metricId: String, isPinned: Boolean)

    suspend fun reorderPinnedMetrics(orderedMetricIds: List<String>)

    suspend fun savePreset(
        id: String? = null,
        name: String,
        metricIds: List<String>,
    ): String

    suspend fun deletePreset(presetId: String)
}
