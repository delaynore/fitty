package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

internal enum class BodyZone(val label: String) {
    UPPER("Верх"),
    LOWER("Низ"),
    CORE("Кор"),
}

internal data class BodyZoneShare(
    val zone: BodyZone,
    val sets: Int,
    val percent: Int?,
)

internal data class PressPullBalance(
    val pressSets: Int,
    val pullSets: Int,
    val pressPercent: Int?,
    val pullPercent: Int?,
) {
    val totalSets: Int
        get() = pressSets + pullSets

    val hasData: Boolean
        get() = totalSets > 0
}

internal data class WeeklyBalanceSummary(
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val isCurrentWeek: Boolean,
    val completedWorkoutsCount: Int,
    val totalLoggedSets: Int,
    val hasNonDistanceSets: Boolean,
    val zoneShares: List<BodyZoneShare>,
    val totalZoneSets: Int,
    val unmarkedPrimarySets: Int,
    val pressPull: PressPullBalance,
    val dailyActivity: WeeklyDailyActivity,
    val muscleFrequencies: List<MuscleGroupWeeklyFrequency> = emptyList(),
) {
    val isEmpty: Boolean
        get() = completedWorkoutsCount == 0

    val isDistanceOnly: Boolean
        get() = !isEmpty && !hasNonDistanceSets
}

internal fun MuscleMapZone.toBodyZone(): BodyZone = when (this) {
    MuscleMapZone.CHEST,
    MuscleMapZone.BACK,
    MuscleMapZone.SHOULDERS,
    MuscleMapZone.BICEPS,
    MuscleMapZone.TRICEPS,
    MuscleMapZone.FOREARMS,
    MuscleMapZone.UPPER_TRAPS,
    -> BodyZone.UPPER

    MuscleMapZone.GLUTES,
    MuscleMapZone.QUADRICEPS,
    MuscleMapZone.HAMSTRINGS,
    MuscleMapZone.HIP_FLEXORS,
    MuscleMapZone.CALVES,
    -> BodyZone.LOWER

    MuscleMapZone.ABS,
    MuscleMapZone.LOWER_BACK,
    -> BodyZone.CORE
}

internal fun MuscleId.toBodyZone(): BodyZone? = toMuscleMapZone()?.toBodyZone() ?: when (this) {
    MuscleId.ARMS,
    MuscleId.ELBOW_FLEXORS,
    MuscleId.ELBOW_EXTENSORS,
    -> BodyZone.UPPER

    MuscleId.THIGH,
    MuscleId.HIP_ADDUCTORS,
    MuscleId.LOWER_LEG,
    MuscleId.TIBIALIS_ANTERIOR,
    MuscleId.HIP_EXTENSORS,
    MuscleId.HIP_ABDUCTORS,
    -> BodyZone.LOWER

    MuscleId.CORE -> BodyZone.CORE

    MuscleId.NECK,
    MuscleId.NECK_FLEXORS,
    MuscleId.NECK_EXTENSORS,
    MuscleId.NECK_LATERAL_FLEXORS,
    -> null

    else -> null
}

internal fun resolvePrimaryBodyZone(markup: MuscleMarkup): BodyZone? {
    if (markup.primary.isEmpty()) return null
    val counts = mutableMapOf<BodyZone, Int>()
    for (muscleId in markup.primary) {
        val zone = muscleId.toBodyZone() ?: continue
        counts[zone] = (counts[zone] ?: 0) + 1
    }
    if (counts.isEmpty()) return null
    return BodyZone.entries
        .filter { counts.containsKey(it) }
        .maxWithOrNull(
            compareBy<BodyZone> { counts[it] ?: 0 }
                .thenByDescending { it.ordinal },
        )
}

internal fun calculateWeeklyBalanceSummary(
    completedWorkouts: Iterable<WorkoutSession>,
    weekStart: LocalDate,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): WeeklyBalanceSummary {
    val normalizedStart = calendarWeekStart(weekStart)
    val weekEnd = normalizedStart.plusDays(6)
    val currentWeekStart = calendarWeekStart(today)
    val isCurrentWeek = normalizedStart == currentWeekStart
    val effectiveEnd = if (isCurrentWeek && today.isBefore(weekEnd)) today else weekEnd

    var completedWorkoutsCount = 0
    var totalLoggedSets = 0
    var hasNonDistanceSets = false
    val zoneCounts = mutableMapOf<BodyZone, Int>()
    var unmarkedPrimarySets = 0
    var pressSets = 0
    var pullSets = 0

    for (session in completedWorkouts) {
        val finishedAt = session.summary.finishedAtMillis ?: continue
        val localDate = Instant.ofEpochMilli(finishedAt).atZone(zoneId).toLocalDate()
        if (localDate.isBefore(normalizedStart) || localDate.isAfter(effectiveEnd)) continue

        var sessionValidSets = 0
        for (exercise in session.exercises) {
            val validSetsCount = exercise.sets.count { it.result.isValid() }
            if (validSetsCount == 0) continue

            sessionValidSets += validSetsCount
            totalLoggedSets += validSetsCount

            if (exercise.type == ExerciseType.DISTANCE) {
                continue
            }

            hasNonDistanceSets = true
            val markup = exercise.snapshot?.muscles ?: MuscleMarkup.EMPTY
            val primaryZone = resolvePrimaryBodyZone(markup)
            if (primaryZone != null) {
                zoneCounts[primaryZone] = (zoneCounts[primaryZone] ?: 0) + validSetsCount
            } else {
                unmarkedPrimarySets += validSetsCount
            }

            when (exercise.snapshot?.primaryMovement?.family) {
                MovementFamily.PRESS -> pressSets += validSetsCount
                MovementFamily.PULL -> pullSets += validSetsCount
                else -> Unit
            }
        }

        if (sessionValidSets > 0) {
            completedWorkoutsCount++
        }
    }

    val totalZoneSets = BodyZone.entries.sumOf { zoneCounts[it] ?: 0 }
    val zoneShares = BodyZone.entries.map { zone ->
        val sets = zoneCounts[zone] ?: 0
        val percent = if (totalZoneSets > 0) {
            ((sets * 100.0) / totalZoneSets).roundToInt()
        } else {
            null
        }
        BodyZoneShare(
            zone = zone,
            sets = sets,
            percent = percent,
        )
    }

    val pressPullTotal = pressSets + pullSets
    val pressPull = PressPullBalance(
        pressSets = pressSets,
        pullSets = pullSets,
        pressPercent = if (pressPullTotal > 0) ((pressSets * 100.0) / pressPullTotal).roundToInt() else null,
        pullPercent = if (pressPullTotal > 0) ((pullSets * 100.0) / pressPullTotal).roundToInt() else null,
    )

    val dailyActivity = calculateWeeklyDailyActivity(
        completedWorkouts = completedWorkouts,
        weekStart = normalizedStart,
        today = today,
        zoneId = zoneId,
    )

    val muscleFrequencies = calculateMuscleGroupWeeklyFrequencies(
        completedWorkouts = completedWorkouts,
        weekStart = normalizedStart,
        effectiveEnd = effectiveEnd,
        zoneId = zoneId,
    )

    return WeeklyBalanceSummary(
        weekStart = normalizedStart,
        weekEnd = weekEnd,
        isCurrentWeek = isCurrentWeek,
        completedWorkoutsCount = completedWorkoutsCount,
        totalLoggedSets = totalLoggedSets,
        hasNonDistanceSets = hasNonDistanceSets,
        zoneShares = zoneShares,
        totalZoneSets = totalZoneSets,
        unmarkedPrimarySets = unmarkedPrimarySets,
        pressPull = pressPull,
        dailyActivity = dailyActivity,
        muscleFrequencies = muscleFrequencies,
    )
}

internal fun formatWeeklyBalanceSetsCount(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val word = when {
        mod100 in 11..14 -> "подходов"
        mod10 == 1 -> "подход"
        mod10 in 2..4 -> "подхода"
        else -> "подходов"
    }
    return "$count $word"
}
