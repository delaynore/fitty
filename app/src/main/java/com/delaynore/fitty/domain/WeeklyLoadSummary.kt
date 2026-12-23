package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

internal data class WeeklyWorkoutEntry(
    val sessionId: Long,
    val dayName: String,
    val programName: String,
    val finishedAtMillis: Long,
    val durationMillis: Long?,
    val weekVariant: WeekVariant,
    val isLightened: Boolean,
    val loggedSetCount: Int,
    val externalTonnageKg: Double,
)

internal data class WeeklyLoadSummary(
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val isCurrentWeek: Boolean,
    val completedWorkoutsCount: Int,
    val totalWorkoutDurationMillis: Long,
    val workoutsWithDurationCount: Int,
    val totalLoggedSets: Int,
    val weightedReps: Int?,
    val externalTonnageKg: Double?,
    val bodyweightReps: Int?,
    val durationExerciseSeconds: Int?,
    val distanceMeters: Double?,
    val uniqueExercisesCount: Int,
    val muscleParticipation: MuscleParticipationSummary,
    val workouts: List<WeeklyWorkoutEntry>,
    val tonnageComparison: TonnageComparison? = null,
) {
    val isEmpty: Boolean
        get() = completedWorkoutsCount == 0
}

internal fun calendarWeekStart(date: LocalDate): LocalDate =
    date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

internal fun calendarWeekStart(
    epochMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
): LocalDate = calendarWeekStart(Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate())

internal fun calculateWeeklyLoadSummary(
    completedWorkouts: Iterable<WorkoutSession>,
    weekStart: LocalDate,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
    measurements: List<BodyMeasurementEntry>? = null,
): WeeklyLoadSummary {
    val normalizedStart = calendarWeekStart(weekStart)
    val weekEnd = normalizedStart.plusDays(6)
    val currentWeekStart = calendarWeekStart(today)
    val isCurrentWeek = normalizedStart == currentWeekStart
    val effectiveEnd = if (isCurrentWeek && today.isBefore(weekEnd)) today else weekEnd

    val previousStart = normalizedStart.minusWeeks(1)
    val previousEnd = effectiveEnd.minusWeeks(1)
    val currentSessions = mutableListOf<WorkoutSession>()
    val previousSessions = mutableListOf<WorkoutSession>()

    var completedCount = 0
    var totalWorkoutDurationMillis = 0L
    var workoutsWithDurationCount = 0
    var totalLoggedSets = 0
    var hasWeighted = false
    var weightedReps = 0
    var hasExternalTonnage = false
    var externalTonnageKg = 0.0
    var hasBodyweightReps = false
    var bodyweightReps = 0
    var hasDuration = false
    var durationExerciseSeconds = 0
    var hasDistance = false
    var distanceMeters = 0.0
    val uniqueExerciseKeys = linkedSetOf<String>()
    val muscleRecords = mutableListOf<MuscleSetRecord>()
    val workoutEntries = mutableListOf<WeeklyWorkoutEntry>()

    for (session in completedWorkouts) {
        val finishedAt = session.summary.finishedAtMillis ?: continue
        val localDate = Instant.ofEpochMilli(finishedAt).atZone(zoneId).toLocalDate()
        if (localDate.isBefore(normalizedStart) || localDate.isAfter(effectiveEnd)) {
            if (measurements != null && localDate in previousStart..previousEnd) {
                previousSessions.add(session)
            }
            continue
        }
        if (measurements != null) currentSessions.add(session)

        var sessionSetCount = 0
        var sessionExternalTonnage = 0.0

        for (exercise in session.exercises) {
            val validSets = exercise.sets.filter { it.result.isValid() }
            if (validSets.isEmpty()) continue

            val type = exercise.type
            val isPerSideSet = exercise.snapshot?.isPerSideSet == true && isPerSideSetAllowed(type)
            val weightMethod = exercise.effectiveWeightRecordingMethod()
            val markup = exercise.snapshot?.muscles ?: MuscleMarkup.EMPTY
            val canonicalKey = exercise.catalogExerciseId
                ?.trim()
                ?.takeIf(String::isNotEmpty)
                ?.let { "id:$it" }
                ?: "name:${normalizeExerciseName(exercise.name)}"
            uniqueExerciseKeys.add(canonicalKey)

            when (type) {
                ExerciseType.WEIGHT_AND_REPS -> {
                    hasWeighted = true
                    if (weightMethod != WeightRecordingMethod.ASSISTANCE) {
                        hasExternalTonnage = true
                    }
                }
                ExerciseType.REPS -> hasBodyweightReps = true
                ExerciseType.DURATION -> hasDuration = true
                ExerciseType.DISTANCE -> hasDistance = true
            }

            for (loggedSet in validSets) {
                val volume = calculateSetVolume(
                    result = loggedSet.result,
                    weightRecordingMethod = weightMethod,
                    isPerSideSet = isPerSideSet,
                )
                sessionSetCount += volume.setCount
                totalLoggedSets += volume.setCount
                muscleRecords.add(MuscleSetRecord(exerciseType = type, markup = markup))

                when (loggedSet.result) {
                    is SetResult.WeightAndReps -> {
                        weightedReps += volume.repetitions
                        externalTonnageKg += volume.externalTonnageKg
                        sessionExternalTonnage += volume.externalTonnageKg
                    }
                    is SetResult.Reps -> bodyweightReps += volume.repetitions
                    is SetResult.Duration -> durationExerciseSeconds += volume.durationSeconds
                    is SetResult.Distance -> distanceMeters += volume.distanceMeters
                }
            }
        }

        if (sessionSetCount == 0) continue

        completedCount++
        val durationMillis = session.summary.startedAtMillis?.let { startedAt ->
            val elapsed = finishedAt - startedAt
            if (elapsed in 0L..MAX_WORKOUT_DURATION_MILLIS) elapsed else null
        }
        if (durationMillis != null) {
            totalWorkoutDurationMillis += durationMillis
            workoutsWithDurationCount++
        }
        workoutEntries.add(
            WeeklyWorkoutEntry(
                sessionId = session.summary.id,
                dayName = session.summary.dayName,
                programName = session.summary.programName,
                finishedAtMillis = finishedAt,
                durationMillis = durationMillis,
                weekVariant = session.summary.weekVariant,
                isLightened = session.summary.isLightened,
                loggedSetCount = sessionSetCount,
                externalTonnageKg = sessionExternalTonnage,
            ),
        )
    }

    return WeeklyLoadSummary(
        weekStart = normalizedStart,
        weekEnd = weekEnd,
        isCurrentWeek = isCurrentWeek,
        completedWorkoutsCount = completedCount,
        totalWorkoutDurationMillis = totalWorkoutDurationMillis,
        workoutsWithDurationCount = workoutsWithDurationCount,
        totalLoggedSets = totalLoggedSets,
        weightedReps = if (hasWeighted) weightedReps else null,
        externalTonnageKg = if (hasExternalTonnage) externalTonnageKg else null,
        bodyweightReps = if (hasBodyweightReps) bodyweightReps else null,
        durationExerciseSeconds = if (hasDuration) durationExerciseSeconds else null,
        distanceMeters = if (hasDistance) distanceMeters else null,
        uniqueExercisesCount = uniqueExerciseKeys.size,
        muscleParticipation = calculateMuscleParticipation(muscleRecords),
        tonnageComparison = measurements?.let {
            TonnageComparison(
                current = calculateWeeklyTonnageTotals(currentSessions, it),
                previous = previousSessions.takeIf(List<WorkoutSession>::isNotEmpty)?.let { sessions ->
                    calculateWeeklyTonnageTotals(sessions, it)
                },
            )
        },
        workouts = workoutEntries.sortedWith(
            compareByDescending<WeeklyWorkoutEntry> { it.finishedAtMillis }.thenByDescending { it.sessionId },
        ),
    )
}

private fun calculateWeeklyTonnageTotals(
    sessions: List<WorkoutSession>,
    measurements: List<BodyMeasurementEntry>,
): TonnageTotals {
    val totals = calculateTonnageTotals(sessions, measurements)
    return if (totals.externalKg == null && totals.estimated.totalApplicableSets > 0 && totals.includesBodyWeight) {
        totals.copy(externalKg = 0.0)
    } else {
        totals
    }
}

internal fun formatWeeklyRangeLabel(weekStart: LocalDate): String {
    val start = calendarWeekStart(weekStart)
    val end = start.plusDays(6)
    return if (start.month == end.month && start.year == end.year) {
        "${start.dayOfMonth}–${end.dayOfMonth} ${formatShortMonthLower(start.month)}"
    } else {
        "${start.dayOfMonth} ${formatShortMonthLower(start.month)} – ${end.dayOfMonth} ${formatShortMonthLower(end.month)}"
    }
}

internal fun formatTotalWorkoutDurationPairs(totalMillis: Long): List<Pair<String, String>> {
    val safeMillis = totalMillis.coerceAtLeast(0L)
    val totalMinutes = (safeMillis / 60_000L).toInt()
    if (totalMinutes < 1) return listOf("< 1" to "мин")
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours == 0 -> listOf(minutes.toString() to "мин")
        minutes == 0 -> listOf(hours.toString() to "ч")
        else -> listOf(hours.toString() to "ч", minutes.toString() to "мин")
    }
}

internal fun formatTotalWorkoutDuration(totalMillis: Long): String =
    formatTotalWorkoutDurationPairs(totalMillis).joinToString(" ") { (value, unit) -> "$value $unit" }

internal fun formatWeeklyDistance(meters: Double): Pair<String, String> =
    if (meters >= 1000.0) {
        formatHistoryGroupedNumber(meters / 1000.0) to "км"
    } else {
        formatHistoryGroupedNumber(meters) to "м"
    }

private fun formatShortMonthLower(month: Month): String = when (month) {
    Month.JANUARY -> "янв"
    Month.FEBRUARY -> "фев"
    Month.MARCH -> "мар"
    Month.APRIL -> "апр"
    Month.MAY -> "мая"
    Month.JUNE -> "июн"
    Month.JULY -> "июл"
    Month.AUGUST -> "авг"
    Month.SEPTEMBER -> "сен"
    Month.OCTOBER -> "окт"
    Month.NOVEMBER -> "ноя"
    Month.DECEMBER -> "дек"
}
