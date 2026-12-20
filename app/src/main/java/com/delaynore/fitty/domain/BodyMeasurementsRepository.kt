package com.delaynore.fitty.domain

import kotlinx.coroutines.flow.Flow

interface BodyMeasurementsRepository {
    val metrics: Flow<List<BodyMetric>>
    val summaries: Flow<List<BodyMetricSummary>>
    val entries: Flow<List<BodyMeasurementEntry>>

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
}
