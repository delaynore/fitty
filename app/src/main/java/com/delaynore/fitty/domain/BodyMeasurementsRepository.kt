package com.delaynore.fitty.domain

import kotlinx.coroutines.flow.Flow

interface BodyMeasurementsRepository {
    val metrics: Flow<List<BodyMetric>>
    val archivedMetrics: Flow<List<BodyMetric>>
    val summaries: Flow<List<BodyMetricSummary>>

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
}
