package com.delaynore.fitty.domain

import java.time.Instant
import java.time.Month
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HistoryTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

internal enum class HistoryLoadRibbon {
    NONE,
    HEAVY,
    LIGHT,
    LIGHTENED,
    HEAVY_LIGHTENED,
    LIGHT_LIGHTENED,
}

internal data class HistoryCalendarStamp(
    val dayOfMonth: String,
    val shortMonth: String,
    val completionTime: String,
    val duration: String?,
)

internal fun formatHistoryShortMonth(month: Month): String = when (month) {
    Month.JANUARY -> "ЯНВ"
    Month.FEBRUARY -> "ФЕВ"
    Month.MARCH -> "МАР"
    Month.APRIL -> "АПР"
    Month.MAY -> "МАЙ"
    Month.JUNE -> "ИЮН"
    Month.JULY -> "ИЮЛ"
    Month.AUGUST -> "АВГ"
    Month.SEPTEMBER -> "СЕН"
    Month.OCTOBER -> "ОКТ"
    Month.NOVEMBER -> "НОЯ"
    Month.DECEMBER -> "ДЕК"
}

internal fun formatHistoryCalendarStamp(
    startedAtMillis: Long?,
    finishedAtMillis: Long?,
    zoneId: ZoneId = ZoneId.systemDefault(),
): HistoryCalendarStamp? {
    if (finishedAtMillis == null) return null
    val dateTime = Instant.ofEpochMilli(finishedAtMillis).atZone(zoneId)
    return HistoryCalendarStamp(
        dayOfMonth = dateTime.dayOfMonth.toString(),
        shortMonth = formatHistoryShortMonth(dateTime.month),
        completionTime = dateTime.format(HistoryTimeFormatter),
        duration = formatWorkoutDuration(startedAtMillis, finishedAtMillis),
    )
}

internal fun formatHistoryLoadBadgeLabel(
    weekVariant: WeekVariant,
    isLightened: Boolean,
): String? {
    val weekLabel = when (weekVariant) {
        WeekVariant.HEAVY -> "Тяжёлая"
        WeekVariant.LIGHT -> "Лёгкая"
        WeekVariant.REGULAR -> null
    }
    return when {
        weekLabel != null && isLightened -> "$weekLabel · Облегчена"
        weekLabel != null -> weekLabel
        isLightened -> "Облегчена"
        else -> null
    }
}

internal fun resolveHistoryLoadRibbon(
    weekVariant: WeekVariant,
    isLightened: Boolean,
): HistoryLoadRibbon = when {
    weekVariant == WeekVariant.HEAVY && isLightened -> HistoryLoadRibbon.HEAVY_LIGHTENED
    weekVariant == WeekVariant.LIGHT && isLightened -> HistoryLoadRibbon.LIGHT_LIGHTENED
    weekVariant == WeekVariant.HEAVY -> HistoryLoadRibbon.HEAVY
    weekVariant == WeekVariant.LIGHT -> HistoryLoadRibbon.LIGHT
    isLightened -> HistoryLoadRibbon.LIGHTENED
    else -> HistoryLoadRibbon.NONE
}
