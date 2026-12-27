package com.delaynore.fitty.domain

enum class BodyMeasurementDirection {
    UP,
    DOWN,
    FLAT,
    NONE,
}

data class AnalyticsBodyMeasurementItem(
    val metric: BodyMetric,
    val side: MeasurementSide = MeasurementSide.UNSPECIFIED,
    val latestValue: Double? = null,
    val latestRecordedAtMinuteMillis: Long? = null,
    val delta: Double? = null,
    val direction: BodyMeasurementDirection = BodyMeasurementDirection.NONE,
    val sparklineValues: List<Double> = emptyList(),
)

private const val MAX_SPARKLINE_POINTS = 12
private const val DIRECTION_EPSILON = 1e-9

internal fun previousMeasurementsBefore(
    entries: List<BodyMeasurementEntry>,
    beforeMinute: Long,
): List<BodyMeasurement> {
    val previous = mutableMapOf<Pair<String, MeasurementSide>, TimedBodyMeasurement>()
    for (entry in entries) {
        val minute = entry.recordedAtMinuteMillis
        if (minute >= beforeMinute) continue
        for (measurement in entry.measurements) {
            val key = measurement.metricId to measurement.side
            val latest = previous[key]
            if (latest == null || latest.recordedAtMinuteMillis < minute) {
                previous[key] = TimedBodyMeasurement(measurement, minute)
            }
        }
    }
    return previous.values.map { it.measurement }
}

fun buildAnalyticsBodyMeasurementItems(
    metrics: List<BodyMetric>,
    entries: List<BodyMeasurementEntry>,
    maxSparklinePoints: Int = MAX_SPARKLINE_POINTS,
): List<AnalyticsBodyMeasurementItem> {
    val activeMetrics = metrics
        .filterNot { it.isArchived }
        .sortedWith(
            compareByDescending<BodyMetric> { it.isPinned }
                .thenBy { it.pinnedOrder ?: Int.MAX_VALUE }
                .thenBy { it.defaultOrder }
                .thenBy { it.createdAtMillis }
                .thenBy { it.name.lowercase() },
        )

    val historyByKey = entries
        .flatMap { entry ->
            entry.measurements.map { measurement ->
                TimedBodyMeasurement(measurement, entry.recordedAtMinuteMillis)
            }
        }
        .sortedWith(
            compareBy<TimedBodyMeasurement> { it.recordedAtMinuteMillis }
                .thenBy { it.measurement.id },
        )
        .groupBy { it.measurement.metricId to it.measurement.side }

    return activeMetrics.flatMap { metric ->
        if (!metric.supportsSide) {
            val history = historyByKey[metric.id to MeasurementSide.UNSPECIFIED].orEmpty()
            if (!metric.isPinned && history.isEmpty()) {
                emptyList()
            } else {
                listOf(buildItem(metric, MeasurementSide.UNSPECIFIED, history, maxSparklinePoints))
            }
        } else {
            val sideItems = PAIRED_SIDES.mapNotNull { side ->
                val history = historyByKey[metric.id to side].orEmpty()
                if (history.isEmpty()) null else buildItem(metric, side, history, maxSparklinePoints)
            }
            when {
                sideItems.isNotEmpty() -> sideItems
                metric.isPinned -> listOf(
                    buildItem(metric, MeasurementSide.LEFT, emptyList(), maxSparklinePoints),
                )
                else -> emptyList()
            }
        }
    }
}

private fun buildItem(
    metric: BodyMetric,
    side: MeasurementSide,
    chronologicalHistory: List<TimedBodyMeasurement>,
    maxSparklinePoints: Int,
): AnalyticsBodyMeasurementItem {
    val latest = chronologicalHistory.lastOrNull()
    val previous = if (chronologicalHistory.size >= 2) {
        chronologicalHistory[chronologicalHistory.lastIndex - 1]
    } else {
        null
    }
    val delta = if (latest != null && previous != null) {
        latest.measurement.value - previous.measurement.value
    } else {
        null
    }
    val direction = when {
        delta == null -> BodyMeasurementDirection.NONE
        delta > DIRECTION_EPSILON -> BodyMeasurementDirection.UP
        delta < -DIRECTION_EPSILON -> BodyMeasurementDirection.DOWN
        else -> BodyMeasurementDirection.FLAT
    }
    val sparklineValues = chronologicalHistory
        .takeLast(maxSparklinePoints.coerceAtLeast(2))
        .map { it.measurement.value }
    return AnalyticsBodyMeasurementItem(
        metric = metric,
        side = side,
        latestValue = latest?.measurement?.value,
        latestRecordedAtMinuteMillis = latest?.recordedAtMinuteMillis,
        delta = delta,
        direction = direction,
        sparklineValues = sparklineValues,
    )
}
