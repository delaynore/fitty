package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal data class DailyActivityDay(
    val dayOfWeek: DayOfWeek,
    val date: LocalDate,
    val loggedSets: Int,
    val isFuture: Boolean,
)

internal data class WeeklyDailyActivity(
    val days: List<DailyActivityDay>,
    val trainingDaysCount: Int,
    val restDaysCount: Int,
) {
    val maxSets: Int
        get() = days.maxOfOrNull { it.loggedSets } ?: 0
}

internal fun calculateWeeklyDailyActivity(
    completedWorkouts: Iterable<WorkoutSession>,
    weekStart: LocalDate,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): WeeklyDailyActivity {
    val normalizedStart = calendarWeekStart(weekStart)
    val weekEnd = normalizedStart.plusDays(6)
    val isCurrentWeek = normalizedStart == calendarWeekStart(today)
    val effectiveEnd = if (isCurrentWeek && today.isBefore(weekEnd)) today else weekEnd

    val setsByDate = mutableMapOf<LocalDate, Int>()
    for (session in completedWorkouts) {
        val finishedAt = session.summary.finishedAtMillis ?: continue
        val localDate = Instant.ofEpochMilli(finishedAt).atZone(zoneId).toLocalDate()
        if (localDate.isBefore(normalizedStart) || localDate.isAfter(effectiveEnd)) continue

        val sessionValidSets = session.exercises.sumOf { exercise ->
            exercise.sets.count { it.result.isValid() }
        }
        if (sessionValidSets > 0) {
            setsByDate[localDate] = (setsByDate[localDate] ?: 0) + sessionValidSets
        }
    }

    val days = (0L..6L).map { offset ->
        val date = normalizedStart.plusDays(offset)
        val isFuture = isCurrentWeek && date.isAfter(today)
        DailyActivityDay(
            dayOfWeek = date.dayOfWeek,
            date = date,
            loggedSets = if (isFuture) 0 else (setsByDate[date] ?: 0),
            isFuture = isFuture,
        )
    }

    return WeeklyDailyActivity(
        days = days,
        trainingDaysCount = days.count { !it.isFuture && it.loggedSets > 0 },
        restDaysCount = days.count { !it.isFuture && it.loggedSets == 0 },
    )
}

internal fun formatWeeklyBalanceDaysCount(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val word = when {
        mod100 in 11..14 -> "дней"
        mod10 == 1 -> "день"
        mod10 in 2..4 -> "дня"
        else -> "дней"
    }
    return "$count $word"
}

internal fun DayOfWeek.shortRuLabel(): String = when (this) {
    DayOfWeek.MONDAY -> "Пн"
    DayOfWeek.TUESDAY -> "Вт"
    DayOfWeek.WEDNESDAY -> "Ср"
    DayOfWeek.THURSDAY -> "Чт"
    DayOfWeek.FRIDAY -> "Пт"
    DayOfWeek.SATURDAY -> "Сб"
    DayOfWeek.SUNDAY -> "Вс"
}
