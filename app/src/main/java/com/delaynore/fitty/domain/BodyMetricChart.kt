package com.delaynore.fitty.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

enum class ChartPeriodType(val label: String) {
    DAYS_7("7 дней"),
    DAYS_30("30 дней"),
    MONTHS_3("3 месяца"),
    MONTHS_6("6 месяцев"),
    YEAR_1("год"),
    ALL_TIME("всё время"),
    CUSTOM("диапазон"),
}

enum class ChartAggregationMode(val label: String) {
    BY_DAY("По дням"),
    ALL_MEASUREMENTS("Все замеры"),
}

private val CHART_DATE_FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("ru"))
private val CHART_SHORT_DATE_FORMAT = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("ru"))

data class ChartPeriodSelection(
    val type: ChartPeriodType = ChartPeriodType.MONTHS_3,
    val customStartMillis: Long? = null,
    val customEndMillis: Long? = null,
) {
    fun label(zoneId: ZoneId = ZoneId.systemDefault()): String {
        if (type != ChartPeriodType.CUSTOM) return type.label
        val start = customStartMillis?.let { formatChartShortDate(it, zoneId) }
        val end = customEndMillis?.let { formatChartShortDate(it, zoneId) }
        return if (start != null && end != null) "$start – $end" else type.label
    }

    fun resolveBounds(
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Pair<Long?, Long?> {
        val nowZoned = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val endOfToday = nowZoned.toLocalDate().plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
        return when (type) {
            ChartPeriodType.DAYS_7 -> {
                val start = nowZoned.toLocalDate().minusDays(7).atStartOfDay(zoneId).toInstant().toEpochMilli()
                start to endOfToday
            }
            ChartPeriodType.DAYS_30 -> {
                val start = nowZoned.toLocalDate().minusDays(30).atStartOfDay(zoneId).toInstant().toEpochMilli()
                start to endOfToday
            }
            ChartPeriodType.MONTHS_3 -> {
                val start = nowZoned.toLocalDate().minusMonths(3).atStartOfDay(zoneId).toInstant().toEpochMilli()
                start to endOfToday
            }
            ChartPeriodType.MONTHS_6 -> {
                val start = nowZoned.toLocalDate().minusMonths(6).atStartOfDay(zoneId).toInstant().toEpochMilli()
                start to endOfToday
            }
            ChartPeriodType.YEAR_1 -> {
                val start = nowZoned.toLocalDate().minusYears(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
                start to endOfToday
            }
            ChartPeriodType.ALL_TIME -> null to null
            ChartPeriodType.CUSTOM -> {
                val start = customStartMillis?.let {
                    Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate().atStartOfDay(zoneId).toInstant().toEpochMilli()
                }
                val end = customEndMillis?.let {
                    Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate().plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
                }
                if (start != null && end != null && start > end) {
                    customEndMillis.let {
                        Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate().atStartOfDay(zoneId).toInstant().toEpochMilli()
                    } to Instant.ofEpochMilli(customStartMillis).atZone(zoneId).toLocalDate().plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
                } else {
                    start to end
                }
            }
        }
    }

    fun includes(
        timestampMillis: Long,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        val (start, end) = resolveBounds(nowMillis, zoneId)
        if (start != null && timestampMillis < start) return false
        if (end != null && timestampMillis > end) return false
        return true
    }

    fun expandToInclude(
        timestampMillis: Long,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): ChartPeriodSelection {
        if (includes(timestampMillis, nowMillis, zoneId)) return this
        val candidates = listOf(
            ChartPeriodType.DAYS_7,
            ChartPeriodType.DAYS_30,
            ChartPeriodType.MONTHS_3,
            ChartPeriodType.MONTHS_6,
            ChartPeriodType.YEAR_1,
            ChartPeriodType.ALL_TIME,
        )
        for (candidate in candidates) {
            val selection = ChartPeriodSelection(type = candidate)
            if (selection.includes(timestampMillis, nowMillis, zoneId)) {
                return selection
            }
        }
        return ChartPeriodSelection(type = ChartPeriodType.ALL_TIME)
    }

    fun normalized(): ChartPeriodSelection {
        if (type != ChartPeriodType.CUSTOM) {
            return copy(customStartMillis = null, customEndMillis = null)
        }
        return if (customStartMillis != null && customEndMillis != null && customStartMillis > customEndMillis) {
            copy(customStartMillis = customEndMillis, customEndMillis = customStartMillis)
        } else {
            this
        }
    }
}

data class BodyMetricChartPoint(
    val entryId: Long,
    val measurementId: Long,
    val recordedAtMinuteMillis: Long,
    val value: Double,
    val side: MeasurementSide,
    val deltaFromPrevious: Double? = null,
)

sealed interface BodyMetricPeriodChange {
    data object Empty : BodyMetricPeriodChange
    data class SinglePoint(val dateMillis: Long) : BodyMetricPeriodChange
    data class Comparison(
        val firstValue: Double,
        val lastValue: Double,
        val firstDateMillis: Long,
        val lastDateMillis: Long,
        val delta: Double,
        val percentChange: Double?,
        val formattedText: String,
    ) : BodyMetricPeriodChange
}

data class BodyMetricMovingAveragePoint(
    val recordedAtMinuteMillis: Long,
    val value: Double,
    val daysInWindow: Int,
)

data class SameEntrySideComparison(
    val entryId: Long,
    val leftValue: Double,
    val rightValue: Double,
    val leftMinusRight: Double,
    val rightMinusLeft: Double,
    val formattedText: String,
)

data class BodyMetricChartSeries(
    val side: MeasurementSide,
    val points: List<BodyMetricChartPoint>,
    val periodChange: BodyMetricPeriodChange,
    val minValue: Double?,
    val maxValue: Double?,
    val hasNegativeValues: Boolean,
)

fun buildPairedChartSeries(
    metric: BodyMetric,
    entries: List<BodyMeasurementEntry>,
    period: ChartPeriodSelection,
    mode: ChartAggregationMode,
    nowMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
): Map<MeasurementSide, BodyMetricChartSeries> =
    MeasurementSide.entries.associateWith { side ->
        buildChartSeries(
            metric = metric,
            entries = entries,
            period = period,
            mode = mode,
            nowMillis = nowMillis,
            side = side,
            zoneId = zoneId,
        )
    }

fun computeBodyWeightMovingAverage(
    metric: BodyMetric,
    entries: List<BodyMeasurementEntry>,
    period: ChartPeriodSelection,
    nowMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
): List<BodyMetricMovingAveragePoint> {
    if (metric.id != BuiltInBodyMetrics.BODY_WEIGHT_ID) return emptyList()

    val latestByDay = entries
        .asSequence()
        .flatMap { entry ->
            entry.measurements
                .asSequence()
                .filter { it.metricId == metric.id && it.side == MeasurementSide.UNSPECIFIED }
                .map { measurement ->
                    BodyMetricChartPoint(
                        entryId = entry.id,
                        measurementId = measurement.id,
                        recordedAtMinuteMillis = entry.recordedAtMinuteMillis,
                        value = measurement.value,
                        side = measurement.side,
                    )
                }
        }
        .groupBy { point ->
            Instant.ofEpochMilli(point.recordedAtMinuteMillis).atZone(zoneId).toLocalDate()
        }
        .mapValues { (_, dayPoints) ->
            dayPoints.maxWith(
                compareBy<BodyMetricChartPoint> { it.recordedAtMinuteMillis }
                    .thenBy { it.measurementId },
            )
        }

    return latestByDay
        .entries
        .sortedBy { it.key }
        .filter { (_, point) -> period.includes(point.recordedAtMinuteMillis, nowMillis, zoneId) }
        .mapNotNull { (day, dayPoint) ->
            val windowValues = (0L..6L).mapNotNull { offset ->
                latestByDay[day.minusDays(offset)]?.value
            }
            if (windowValues.size < 3) {
                null
            } else {
                BodyMetricMovingAveragePoint(
                    recordedAtMinuteMillis = dayPoint.recordedAtMinuteMillis,
                    value = windowValues.average(),
                    daysInWindow = windowValues.size,
                )
            }
        }
}

fun computeSameEntrySideComparison(
    metric: BodyMetric,
    entries: List<BodyMeasurementEntry>,
    entryId: Long,
): SameEntrySideComparison? {
    if (!metric.supportsSide) return null
    val entry = entries.firstOrNull { it.id == entryId } ?: return null
    val left = entry.measurements.firstOrNull { it.metricId == metric.id && it.side == MeasurementSide.LEFT }
        ?: return null
    val right = entry.measurements.firstOrNull { it.metricId == metric.id && it.side == MeasurementSide.RIGHT }
        ?: return null
    val leftMinusRight = left.value - right.value
    val rightMinusLeft = right.value - left.value
    val formatted = "Л − П: ${formatSignedChartDelta(leftMinusRight, metric.unit)}"
    return SameEntrySideComparison(
        entryId = entryId,
        leftValue = left.value,
        rightValue = right.value,
        leftMinusRight = leftMinusRight,
        rightMinusLeft = rightMinusLeft,
        formattedText = formatted,
    )
}

fun buildChartSeries(
    metric: BodyMetric,
    entries: List<BodyMeasurementEntry>,
    period: ChartPeriodSelection,
    mode: ChartAggregationMode,
    nowMillis: Long,
    side: MeasurementSide = MeasurementSide.UNSPECIFIED,
    zoneId: ZoneId = ZoneId.systemDefault(),
): BodyMetricChartSeries {
    val allRawPoints = entries
        .asSequence()
        .flatMap { entry ->
            entry.measurements
                .asSequence()
                .filter { it.metricId == metric.id && it.side == side }
                .map { measurement ->
                    BodyMetricChartPoint(
                        entryId = entry.id,
                        measurementId = measurement.id,
                        recordedAtMinuteMillis = entry.recordedAtMinuteMillis,
                        value = measurement.value,
                        side = measurement.side,
                    )
                }
        }
        .sortedWith(compareBy<BodyMetricChartPoint> { it.recordedAtMinuteMillis }.thenBy { it.measurementId })
        .toList()

    val allAggregated = when (mode) {
        ChartAggregationMode.ALL_MEASUREMENTS -> allRawPoints
        ChartAggregationMode.BY_DAY -> {
            allRawPoints
                .groupBy { point ->
                    Instant.ofEpochMilli(point.recordedAtMinuteMillis).atZone(zoneId).toLocalDate()
                }
                .entries
                .sortedBy { it.key }
                .map { (_, dayPoints) ->
                    dayPoints.maxWith(
                        compareBy<BodyMetricChartPoint> { it.recordedAtMinuteMillis }
                            .thenBy { it.measurementId },
                    )
                }
        }
    }

    val allWithDelta = allAggregated.mapIndexed { index, point ->
        val previousValue = if (index > 0) allAggregated[index - 1].value else null
        point.copy(deltaFromPrevious = previousValue?.let { point.value - it })
    }

    val pointsWithDelta = allWithDelta.filter { point ->
        period.includes(point.recordedAtMinuteMillis, nowMillis, zoneId)
    }

    val minVal = pointsWithDelta.minOfOrNull { it.value }
    val maxVal = pointsWithDelta.maxOfOrNull { it.value }

    return BodyMetricChartSeries(
        side = side,
        points = pointsWithDelta,
        periodChange = computePeriodChange(metric, pointsWithDelta),
        minValue = minVal,
        maxValue = maxVal,
        hasNegativeValues = pointsWithDelta.any { it.value < 0.0 },
    )
}

fun computePeriodChange(
    metric: BodyMetric,
    points: List<BodyMetricChartPoint>,
): BodyMetricPeriodChange {
    if (points.isEmpty()) return BodyMetricPeriodChange.Empty
    if (points.size == 1) {
        return BodyMetricPeriodChange.SinglePoint(dateMillis = points.first().recordedAtMinuteMillis)
    }

    val first = points.first()
    val last = points.last()
    val delta = last.value - first.value
    val isBodyFat = metric.kind == BodyMetricKind.BODY_FAT_PERCENT
    val deltaUnit = when {
        isBodyFat -> "п. п."
        metric.unit.isNotBlank() -> metric.unit
        else -> ""
    }

    if (first.value <= 0.0) {
        val deltaText = if (abs(delta) < 1e-9) {
            val unitPart = if (deltaUnit.isEmpty()) "" else " $deltaUnit"
            "0$unitPart"
        } else {
            formatSignedChartDelta(delta, deltaUnit)
        }
        return BodyMetricPeriodChange.Comparison(
            firstValue = first.value,
            lastValue = last.value,
            firstDateMillis = first.recordedAtMinuteMillis,
            lastDateMillis = last.recordedAtMinuteMillis,
            delta = if (abs(delta) < 1e-9) 0.0 else delta,
            percentChange = null,
            formattedText = deltaText,
        )
    }

    if (abs(delta) < 1e-9) {
        val unitPart = if (deltaUnit.isEmpty()) "" else " $deltaUnit"
        return BodyMetricPeriodChange.Comparison(
            firstValue = first.value,
            lastValue = last.value,
            firstDateMillis = first.recordedAtMinuteMillis,
            lastDateMillis = last.recordedAtMinuteMillis,
            delta = 0.0,
            percentChange = 0.0,
            formattedText = "0$unitPart (0%)",
        )
    }

    val deltaStr = formatSignedChartDelta(delta, deltaUnit)

    val percent = (delta / first.value) * 100.0
    val percentStr = formatSignedPercent(percent)
    return BodyMetricPeriodChange.Comparison(
        firstValue = first.value,
        lastValue = last.value,
        firstDateMillis = first.recordedAtMinuteMillis,
        lastDateMillis = last.recordedAtMinuteMillis,
        delta = delta,
        percentChange = percent,
        formattedText = "$deltaStr ($percentStr)",
    )
}

fun formatChartDate(timestampMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(timestampMillis).atZone(zoneId).toLocalDate().format(CHART_DATE_FORMAT)

fun formatChartShortDate(timestampMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(timestampMillis).atZone(zoneId).toLocalDate().format(CHART_SHORT_DATE_FORMAT)

fun formatChartNumber(value: Double): String {
    val absVal = abs(value)
    val rounded = kotlin.math.round(value * 100.0) / 100.0
    val text = if (abs(rounded - rounded.toLong()) < 1e-9) {
        rounded.toLong().toString()
    } else if (abs(rounded * 10.0 - kotlin.math.round(rounded * 10.0)) < 1e-9) {
        String.format(Locale.forLanguageTag("ru"), "%.1f", rounded)
    } else {
        String.format(Locale.forLanguageTag("ru"), "%.2f", rounded)
    }
    return if (absVal < 1e-9) "0" else text
}

fun formatSignedChartDelta(delta: Double, unit: String = ""): String {
    val unitPart = if (unit.isBlank()) "" else " $unit"
    if (abs(delta) < 1e-9) return "0$unitPart"
    val sign = if (delta > 0.0) "+" else ""
    return "$sign${formatChartNumber(delta)}$unitPart"
}

private fun formatSignedPercent(percent: Double): String {
    if (abs(percent) < 1e-9) return "0%"
    val sign = if (percent > 0.0) "+" else ""
    return "$sign${formatChartNumber(percent)}%"
}

fun parseLocalDateInput(raw: String, zoneId: ZoneId = ZoneId.systemDefault()): Long? {
    val trimmed = raw.trim()
    val formats = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("dd.MM.yyyy"),
        DateTimeFormatter.ofPattern("d.M.yyyy"),
    )
    for (formatter in formats) {
        val parsed = runCatching { LocalDate.parse(trimmed, formatter) }.getOrNull()
        if (parsed != null) {
            return parsed.atStartOfDay(zoneId).toInstant().toEpochMilli()
        }
    }
    return null
}
