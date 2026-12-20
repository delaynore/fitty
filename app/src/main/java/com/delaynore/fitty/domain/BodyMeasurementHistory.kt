package com.delaynore.fitty.domain

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class MeasurementHistoryPeriod(val label: String, val days: Long?) {
    ALL("Всё время", null),
    DAYS_7("7 дней", 7L),
    DAYS_30("30 дней", 30L),
    DAYS_90("90 дней", 90L),
}

data class MeasurementMonthGroup(
    val yearMonth: YearMonth,
    val label: String,
    val entries: List<BodyMeasurementEntry>,
)

private val MONTH_YEAR_FORMAT = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("ru"))

fun formatMonthGroupLabel(yearMonth: YearMonth): String {
    val raw = yearMonth.format(MONTH_YEAR_FORMAT)
    return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.forLanguageTag("ru")) else it.toString() }
}

fun filterAndGroupMeasurementEntries(
    entries: List<BodyMeasurementEntry>,
    period: MeasurementHistoryPeriod,
    metricId: String?,
    nowMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
): List<MeasurementMonthGroup> {
    val cutoffMillis = period.days?.let { days ->
        nowMillis - days * 24L * 60L * 60_000L
    }

    val filtered = entries
        .asSequence()
        .filter { entry -> cutoffMillis == null || entry.recordedAtMinuteMillis >= cutoffMillis }
        .filter { entry -> metricId == null || entry.measurements.any { it.metricId == metricId } }
        .sortedByDescending { it.recordedAtMinuteMillis }
        .toList()

    if (filtered.isEmpty()) return emptyList()

    return filtered
        .groupBy { entry ->
            YearMonth.from(Instant.ofEpochMilli(entry.recordedAtMinuteMillis).atZone(zoneId))
        }
        .entries
        .sortedByDescending { it.key }
        .map { (yearMonth, monthEntries) ->
            MeasurementMonthGroup(
                yearMonth = yearMonth,
                label = formatMonthGroupLabel(yearMonth),
                entries = monthEntries.sortedByDescending { it.recordedAtMinuteMillis },
            )
        }
}

fun entryLocalDate(recordedAtMinuteMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(recordedAtMinuteMillis).atZone(zoneId).toLocalDate()
