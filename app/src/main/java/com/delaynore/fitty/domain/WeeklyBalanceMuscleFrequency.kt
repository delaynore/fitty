package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

internal data class MuscleGroupWeeklyFrequency(
    val zone: MuscleMapZone,
    val directDays: Int,
    val assistingDays: Int,
    val totalDays: Int,
    val lastDirectLoadDate: LocalDate?,
    val daysSinceLastDirectLoad: Int?,
)

internal fun calculateMuscleGroupWeeklyFrequencies(
    completedWorkouts: Iterable<WorkoutSession>,
    weekStart: LocalDate,
    effectiveEnd: LocalDate,
    zoneId: ZoneId,
): List<MuscleGroupWeeklyFrequency> {
    val directDaysByZone = mutableMapOf<MuscleMapZone, MutableSet<LocalDate>>()
    val assistingDaysByZone = mutableMapOf<MuscleMapZone, MutableSet<LocalDate>>()
    val totalDaysByZone = mutableMapOf<MuscleMapZone, MutableSet<LocalDate>>()
    val lastDirectDateByZone = mutableMapOf<MuscleMapZone, LocalDate>()

    for (session in completedWorkouts) {
        val finishedAt = session.summary.finishedAtMillis ?: continue
        val localDate = Instant.ofEpochMilli(finishedAt).atZone(zoneId).toLocalDate()
        if (localDate.isAfter(effectiveEnd)) continue
        val inSelectedWeek = !localDate.isBefore(weekStart)

        for (exercise in session.exercises) {
            if (exercise.type == ExerciseType.DISTANCE) continue
            if (exercise.sets.none { it.result.isValid() }) continue

            val markup = exercise.snapshot?.muscles ?: MuscleMarkup.EMPTY
            if (markup.primary.isEmpty() && markup.assisting.isEmpty()) continue

            val participation = mapMarkupToMuscleMapZones(markup)
            for (zone in participation.primaryZones) {
                val previous = lastDirectDateByZone[zone]
                if (previous == null || localDate.isAfter(previous)) {
                    lastDirectDateByZone[zone] = localDate
                }
                if (inSelectedWeek) {
                    directDaysByZone.getOrPut(zone) { mutableSetOf() }.add(localDate)
                    totalDaysByZone.getOrPut(zone) { mutableSetOf() }.add(localDate)
                }
            }
            if (inSelectedWeek) {
                for (zone in participation.assistingZones) {
                    assistingDaysByZone.getOrPut(zone) { mutableSetOf() }.add(localDate)
                    totalDaysByZone.getOrPut(zone) { mutableSetOf() }.add(localDate)
                }
            }
        }
    }

    return MuscleMapZone.entries
        .mapNotNull { zone ->
            val totalDays = totalDaysByZone[zone]?.size ?: 0
            if (totalDays == 0) return@mapNotNull null
            val lastDirectDate = lastDirectDateByZone[zone]
            MuscleGroupWeeklyFrequency(
                zone = zone,
                directDays = directDaysByZone[zone]?.size ?: 0,
                assistingDays = assistingDaysByZone[zone]?.size ?: 0,
                totalDays = totalDays,
                lastDirectLoadDate = lastDirectDate,
                daysSinceLastDirectLoad = lastDirectDate?.let {
                    ChronoUnit.DAYS.between(it, effectiveEnd).toInt()
                },
            )
        }
        .sortedWith(
            compareByDescending<MuscleGroupWeeklyFrequency> { it.totalDays }
                .thenByDescending { it.directDays }
                .thenBy { it.zone.ordinal },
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

internal fun formatDirectLoadRecency(
    daysSince: Int,
    isCurrentWeek: Boolean,
): String = when {
    daysSince == 0 && isCurrentWeek -> "Прямая нагрузка: сегодня"
    daysSince == 1 && isCurrentWeek -> "Прямая нагрузка: вчера"
    daysSince == 0 -> "Прямая нагрузка: 0 дней назад"
    else -> "Прямая нагрузка: ${formatWeeklyBalanceDaysCount(daysSince)} назад"
}
