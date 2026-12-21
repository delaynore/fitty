package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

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

            val participation = mapMarkupToMuscleMapZones(suppressPrimaryBranchOverlap(markup))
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
        .map { zone ->
            val lastDirectDate = lastDirectDateByZone[zone]
            MuscleGroupWeeklyFrequency(
                zone = zone,
                directDays = directDaysByZone[zone]?.size ?: 0,
                assistingDays = assistingDaysByZone[zone]?.size ?: 0,
                totalDays = totalDaysByZone[zone]?.size ?: 0,
                lastDirectLoadDate = lastDirectDate,
                daysSinceLastDirectLoad = lastDirectDate?.let {
                    ChronoUnit.DAYS.between(it, effectiveEnd).toInt()
                },
            )
        }
        .sortedWith(
            compareByDescending<MuscleGroupWeeklyFrequency> { it.totalDays > 0 }
                .thenByDescending { it.directDays }
                .thenByDescending { it.totalDays }
                .thenBy { if (it.totalDays == 0) it.daysSinceLastDirectLoad ?: Int.MAX_VALUE else 0 }
                .thenBy { it.zone.ordinal },
        )
}

private fun suppressPrimaryBranchOverlap(markup: MuscleMarkup): MuscleMarkup {
    if (markup.primary.isEmpty() || markup.assisting.isEmpty()) return markup
    val primaryBranches = buildSet {
        for (id in markup.primary) {
            add(id)
            addAll(MuscleCatalog.descendantsOf(id))
            for (ancestor in MuscleCatalog.ancestorsOf(id)) {
                add(ancestor.id)
            }
        }
    }
    val filteredAssisting = markup.assisting.filterNotTo(linkedSetOf()) { it in primaryBranches }
    if (filteredAssisting.size == markup.assisting.size) return markup
    return markup.copy(assisting = filteredAssisting)
}

internal fun formatWeeklyBalanceDaysCount(count: Int): String {
    val absolute = abs(count)
    val mod100 = absolute % 100
    val mod10 = absolute % 10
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
