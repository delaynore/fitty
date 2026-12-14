package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.WorkoutSummary
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs

private const val MAX_MONTHLY_SESSION_DURATION_MILLIS = 8L * 60L * 60L * 1_000L

internal val HistoryWorkoutComparator: Comparator<WorkoutSummary> =
    compareByDescending<WorkoutSummary> { it.finishedAtMillis }.thenByDescending { it.id }

internal enum class HistoryCalendarTone(val priority: Int) {
    HEAVY(4),
    REGULAR(3),
    LIGHT(2),
    LIGHTENED(1),
}

internal data class HistoryCalendarDayMarker(
    val primaryTone: HistoryCalendarTone,
    val showLightenedDot: Boolean,
    val workoutCount: Int,
)

internal data class HistoryCalendarMonthlyTotals(
    val workoutCount: Int,
    val validDurationMillis: Long,
    val formattedDuration: String,
    val tonnageKg: Double?,
    val formattedTonnage: String?,
)

internal data class HistoryCalendarRange(
    val minMonth: YearMonth,
    val maxMonth: YearMonth,
    val isEmpty: Boolean,
)

internal data class HistoryCalendarCell(
    val date: LocalDate?,
    val isToday: Boolean = false,
    val isSelected: Boolean = false,
    val marker: HistoryCalendarDayMarker? = null,
    val contentDescription: String? = null,
)

internal data class HistoryCalendarMonthState(
    val displayedMonth: YearMonth,
    val selectedDate: LocalDate?,
    val range: HistoryCalendarRange,
    val canGoPrevious: Boolean,
    val canGoNext: Boolean,
    val showTodayAction: Boolean,
    val monthNameUppercase: String,
    val year: Int,
    val rowCount: Int,
    val cells: List<HistoryCalendarCell>,
    val totals: HistoryCalendarMonthlyTotals,
    val selectedDayWorkouts: List<WorkoutSummary>,
    val activeMonths: Set<YearMonth>,
)

internal fun workoutCompletionDate(
    workout: WorkoutSummary,
    zoneId: ZoneId = ZoneId.systemDefault(),
): LocalDate? = workout.finishedAtMillis?.let { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }

internal fun resolveHistoryCalendarRange(
    history: List<WorkoutSummary>,
    today: LocalDate,
    zoneId: ZoneId = ZoneId.systemDefault(),
): HistoryCalendarRange {
    val currentMonth = YearMonth.from(today)
    val months = history.mapNotNull { workoutCompletionDate(it, zoneId)?.let(YearMonth::from) }
    if (months.isEmpty()) {
        return HistoryCalendarRange(minMonth = currentMonth, maxMonth = currentMonth, isEmpty = true)
    }
    val earliest = months.min()
    val latest = months.max()
    return HistoryCalendarRange(
        minMonth = minOf(earliest, currentMonth),
        maxMonth = maxOf(latest, currentMonth),
        isEmpty = false,
    )
}

internal fun latestWorkoutDateInMonth(
    history: List<WorkoutSummary>,
    month: YearMonth,
    zoneId: ZoneId = ZoneId.systemDefault(),
): LocalDate? = history
    .asSequence()
    .mapNotNull { workout -> workoutCompletionDate(workout, zoneId)?.takeIf { YearMonth.from(it) == month } }
    .maxOrNull()

internal fun reconcileCalendarSelection(
    displayedMonth: YearMonth,
    selectedDate: LocalDate?,
    history: List<WorkoutSummary>,
    today: LocalDate,
    zoneId: ZoneId = ZoneId.systemDefault(),
): Pair<YearMonth, LocalDate?> {
    val range = resolveHistoryCalendarRange(history, today, zoneId)
    if (range.isEmpty) {
        return YearMonth.from(today) to null
    }
    if (displayedMonth < range.minMonth) {
        return range.minMonth to latestWorkoutDateInMonth(history, range.minMonth, zoneId)
    }
    if (displayedMonth > range.maxMonth) {
        return range.maxMonth to latestWorkoutDateInMonth(history, range.maxMonth, zoneId)
    }
    val monthDates = history
        .asSequence()
        .mapNotNull { workoutCompletionDate(it, zoneId) }
        .filter { YearMonth.from(it) == displayedMonth }
        .toSet()
    val resolvedDate = when {
        selectedDate != null && selectedDate in monthDates -> selectedDate
        else -> monthDates.maxOrNull()
    }
    return displayedMonth to resolvedDate
}

internal fun resolveHistoryCalendarDayMarker(workouts: List<WorkoutSummary>): HistoryCalendarDayMarker {
    require(workouts.isNotEmpty()) { "Day marker requires at least one workout" }
    var bestTone = HistoryCalendarTone.LIGHTENED
    var anyLightened = false
    for (workout in workouts) {
        if (workout.isLightened) anyLightened = true
        val baseTone = when {
            workout.weekVariant == WeekVariant.HEAVY -> HistoryCalendarTone.HEAVY
            workout.weekVariant == WeekVariant.LIGHT -> HistoryCalendarTone.LIGHT
            workout.isLightened -> HistoryCalendarTone.LIGHTENED
            else -> HistoryCalendarTone.REGULAR
        }
        if (baseTone.priority > bestTone.priority) {
            bestTone = baseTone
        }
    }
    return HistoryCalendarDayMarker(
        primaryTone = bestTone,
        showLightenedDot = anyLightened && bestTone != HistoryCalendarTone.LIGHTENED,
        workoutCount = workouts.size,
    )
}

internal fun buildHistoryCalendarMonth(
    history: List<WorkoutSummary>,
    displayedMonth: YearMonth,
    selectedDate: LocalDate?,
    today: LocalDate,
    zoneId: ZoneId = ZoneId.systemDefault(),
): HistoryCalendarMonthState {
    val currentMonth = YearMonth.from(today)
    val range = resolveHistoryCalendarRange(history, today, zoneId)
    val completed = history
        .filter { it.finishedAtMillis != null }
        .sortedWith(HistoryWorkoutComparator)

    val activeMonths = mutableSetOf<YearMonth>()
    val byDateInMonth = LinkedHashMap<LocalDate, MutableList<WorkoutSummary>>()
    val monthWorkouts = mutableListOf<WorkoutSummary>()

    for (workout in completed) {
        val date = workoutCompletionDate(workout, zoneId) ?: continue
        val ym = YearMonth.from(date)
        activeMonths.add(ym)
        if (ym == displayedMonth) {
            monthWorkouts.add(workout)
            byDateInMonth.getOrPut(date) { mutableListOf() }.add(workout)
        }
    }

    val totals = calculateMonthlyTotals(monthWorkouts)

    val firstOfMonth = displayedMonth.atDay(1)
    val leadingBlanks = firstOfMonth.dayOfWeek.value - DayOfWeek.MONDAY.value // 0..6
    val daysInMonth = displayedMonth.lengthOfMonth()
    val rowCount = (leadingBlanks + daysInMonth + 6) / 7
    val totalCells = rowCount * 7

    val effectiveSelectedDate = selectedDate?.takeIf { byDateInMonth.containsKey(it) }
    val cells = List(totalCells) { index ->
        val dayOfMonth = index - leadingBlanks + 1
        if (dayOfMonth < 1 || dayOfMonth > daysInMonth) {
            HistoryCalendarCell(date = null)
        } else {
            val date = displayedMonth.atDay(dayOfMonth)
            val dayWorkouts = byDateInMonth[date].orEmpty()
            val isToday = date == today
            val isSelected = effectiveSelectedDate == date
            val marker = dayWorkouts.takeIf { it.isNotEmpty() }?.let(::resolveHistoryCalendarDayMarker)
            HistoryCalendarCell(
                date = date,
                isToday = isToday,
                isSelected = isSelected,
                marker = marker,
                contentDescription = formatCalendarCellDescription(
                    date = date,
                    isToday = isToday,
                    isSelected = isSelected,
                    marker = marker,
                ),
            )
        }
    }

    return HistoryCalendarMonthState(
        displayedMonth = displayedMonth,
        selectedDate = effectiveSelectedDate,
        range = range,
        canGoPrevious = displayedMonth > range.minMonth,
        canGoNext = displayedMonth < range.maxMonth,
        showTodayAction = displayedMonth < currentMonth,
        monthNameUppercase = formatRussianMonthNominative(displayedMonth.month).uppercase(),
        year = displayedMonth.year,
        rowCount = rowCount,
        cells = cells,
        totals = totals,
        selectedDayWorkouts = effectiveSelectedDate?.let { byDateInMonth[it].orEmpty() }.orEmpty(),
        activeMonths = activeMonths,
    )
}

internal fun formatHistoryMonthlyDuration(totalMillis: Long): String {
    if (totalMillis <= 0L) return "0 мин"
    if (totalMillis < 60_000L) return "< 1 мин"
    val totalMinutes = (totalMillis / 60_000L).toInt()
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours == 0 -> "$minutes мин"
        minutes == 0 -> "$hours ч"
        else -> "$hours ч $minutes мин"
    }
}

internal fun formatHistoryMonthlyTonnage(tonnageKg: Double?): String? {
    if (tonnageKg == null || !tonnageKg.isFinite()) return null
    if (tonnageKg < 1000.0) {
        return "${formatHistoryGroupedNumber(tonnageKg)} кг"
    }
    val tonnes = BigDecimal.valueOf(tonnageKg / 1000.0)
        .setScale(1, RoundingMode.HALF_UP)
        .toDouble()
    return "${formatHistoryGroupedNumber(tonnes)} т"
}

internal fun formatRussianMonthNominative(month: Month): String = when (month) {
    Month.JANUARY -> "Январь"
    Month.FEBRUARY -> "Февраль"
    Month.MARCH -> "Март"
    Month.APRIL -> "Апрель"
    Month.MAY -> "Май"
    Month.JUNE -> "Июнь"
    Month.JULY -> "Июль"
    Month.AUGUST -> "Август"
    Month.SEPTEMBER -> "Сентябрь"
    Month.OCTOBER -> "Октябрь"
    Month.NOVEMBER -> "Ноябрь"
    Month.DECEMBER -> "Декабрь"
}

internal fun formatRussianMonthGenitive(month: Month): String = when (month) {
    Month.JANUARY -> "января"
    Month.FEBRUARY -> "февраля"
    Month.MARCH -> "марта"
    Month.APRIL -> "апреля"
    Month.MAY -> "мая"
    Month.JUNE -> "июня"
    Month.JULY -> "июля"
    Month.AUGUST -> "августа"
    Month.SEPTEMBER -> "сентября"
    Month.OCTOBER -> "октября"
    Month.NOVEMBER -> "ноября"
    Month.DECEMBER -> "декабря"
}

internal fun formatRussianMonthShortPicker(month: Month): String =
    formatHistoryShortMonth(month).lowercase().replaceFirstChar { it.titlecase() }

internal fun formatRussianDayHeading(date: LocalDate): String {
    val dayOfWeek: DayOfWeek = date.dayOfWeek
    val dow = when (dayOfWeek) {
        DayOfWeek.MONDAY -> "пн"
        DayOfWeek.TUESDAY -> "вт"
        DayOfWeek.WEDNESDAY -> "ср"
        DayOfWeek.THURSDAY -> "чт"
        DayOfWeek.FRIDAY -> "пт"
        DayOfWeek.SATURDAY -> "сб"
        DayOfWeek.SUNDAY -> "вс"
    }
    return "${date.dayOfMonth} ${formatRussianMonthGenitive(date.month)}, $dow"
}

internal fun formatRussianWorkoutCount(count: Int): String {
    val absCount = abs(count)
    val mod100 = absCount % 100
    val mod10 = absCount % 10
    val noun = when {
        mod100 in 11..14 -> "тренировок"
        mod10 == 1 -> "тренировка"
        mod10 in 2..4 -> "тренировки"
        else -> "тренировок"
    }
    return "$count $noun"
}

private fun calculateMonthlyTotals(monthWorkouts: List<WorkoutSummary>): HistoryCalendarMonthlyTotals {
    var validDurationMillis = 0L
    var hasWeighted = false
    var tonnageSum = 0.0
    for (workout in monthWorkouts) {
        val start = workout.startedAtMillis
        val end = workout.finishedAtMillis
        if (start != null && end != null) {
            val diff = end - start
            if (diff in 0L..MAX_MONTHLY_SESSION_DURATION_MILLIS) {
                validDurationMillis += diff
            }
        }
        val tonnage = workout.tonnageKg
        if (tonnage != null && tonnage.isFinite()) {
            hasWeighted = true
            tonnageSum += tonnage
        }
    }
    val totalTonnage = if (hasWeighted) tonnageSum else null
    return HistoryCalendarMonthlyTotals(
        workoutCount = monthWorkouts.size,
        validDurationMillis = validDurationMillis,
        formattedDuration = formatHistoryMonthlyDuration(validDurationMillis),
        tonnageKg = totalTonnage,
        formattedTonnage = formatHistoryMonthlyTonnage(totalTonnage),
    )
}

private fun formatCalendarCellDescription(
    date: LocalDate,
    isToday: Boolean,
    isSelected: Boolean,
    marker: HistoryCalendarDayMarker?,
): String {
    val dateText = "${date.dayOfMonth} ${formatRussianMonthGenitive(date.month)}"
    if (marker == null) {
        return if (isToday) "$dateText, сегодня, нет тренировок" else "$dateText, нет тренировок"
    }
    val parts = buildList {
        add(dateText)
        if (isToday) add("сегодня")
        if (isSelected) add("выбрана")
        add(formatRussianWorkoutCount(marker.workoutCount))
        add(
            when (marker.primaryTone) {
                HistoryCalendarTone.HEAVY -> "тяжёлая"
                HistoryCalendarTone.REGULAR -> "обычная"
                HistoryCalendarTone.LIGHT -> "лёгкая"
                HistoryCalendarTone.LIGHTENED -> "облегчённая"
            },
        )
        if (marker.showLightenedDot) add("есть облегчённая")
    }
    return parts.joinToString(", ")
}
