package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal data class TrainingAnniversary(
    val year: Int,
    val firstWorkoutDate: LocalDate,
    val firstWorkoutSessionId: Long,
    val periodStartDate: LocalDate,
    val periodEndDate: LocalDate,
    val anniversaryDate: LocalDate,
    val achievedAtMillis: Long,
    val completedWorkoutsCount: Int,
    val externalTonnageKg: Double,
    val personalRecordCount: Int,
)

internal data class PendingTrainingAnniversary(
    val anniversary: TrainingAnniversary,
    val yearsToMarkShown: Set<Int>,
)

internal fun calculateTrainingAnniversaries(
    completed: List<WorkoutSession>,
    oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): List<TrainingAnniversary> {
    val eligibleSessions = completed
        .filter { session ->
            session.summary.finishedAtMillis != null &&
                session.exercises.any { ex -> ex.sets.any { it.result.isValid() } }
        }
        .sortedWith(
            compareBy<WorkoutSession> { it.summary.finishedAtMillis!! }
                .thenBy { it.summary.id },
        )
    val firstSession = eligibleSessions.firstOrNull() ?: return emptyList()
    val firstWorkoutDate = Instant.ofEpochMilli(firstSession.summary.finishedAtMillis!!)
        .atZone(zoneId)
        .toLocalDate()

    val maxCompletedYear = computeCompletedYears(firstWorkoutDate, today)
    if (maxCompletedYear <= 0) return emptyList()

    val prTimestamps = collectPersonalRecordTimestamps(eligibleSessions, oneRmFormula, today, zoneId)
    val sessionsWithDates = eligibleSessions.map { session ->
        session to Instant.ofEpochMilli(session.summary.finishedAtMillis!!)
            .atZone(zoneId)
            .toLocalDate()
    }
    val prDates = prTimestamps.map { millis ->
        Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()
    }

    return (1..maxCompletedYear).map { year ->
        val periodStart = firstWorkoutDate.plusYears((year - 1).toLong())
        val anniversaryDate = firstWorkoutDate.plusYears(year.toLong())
        val periodEnd = anniversaryDate.minusDays(1)
        val inPeriod = sessionsWithDates.filter { (_, date) ->
            !date.isBefore(periodStart) && date.isBefore(anniversaryDate)
        }
        val tonnageKg = inPeriod.sumOf { (session, _) ->
            calculateWorkoutExternalTonnageKg(session.exercises) ?: 0.0
        }
        val prCount = prDates.count { date ->
            !date.isBefore(periodStart) && date.isBefore(anniversaryDate)
        }
        TrainingAnniversary(
            year = year,
            firstWorkoutDate = firstWorkoutDate,
            firstWorkoutSessionId = firstSession.summary.id,
            periodStartDate = periodStart,
            periodEndDate = periodEnd,
            anniversaryDate = anniversaryDate,
            achievedAtMillis = anniversaryDate.atStartOfDay(zoneId).toInstant().toEpochMilli(),
            completedWorkoutsCount = inPeriod.size,
            externalTonnageKg = tonnageKg,
            personalRecordCount = prCount,
        )
    }
}

internal fun selectPendingTrainingAnniversary(
    anniversaries: List<TrainingAnniversary>,
    cutoff: AchievementCutoff?,
    shownYears: Set<Int>,
    zoneId: ZoneId = ZoneId.systemDefault(),
): PendingTrainingAnniversary? {
    val cutoffDate = cutoff?.let {
        Instant.ofEpochMilli(it.finishedAtMillis).atZone(zoneId).toLocalDate()
    }
    val eligible = anniversaries.filter { anniversary ->
        val afterCutoff = cutoffDate == null || anniversary.anniversaryDate.isAfter(cutoffDate)
        afterCutoff && anniversary.year !in shownYears
    }
    val latest = eligible.maxByOrNull { it.year } ?: return null
    return PendingTrainingAnniversary(
        anniversary = latest,
        yearsToMarkShown = eligible.mapTo(linkedSetOf()) { it.year },
    )
}

internal fun formatAnniversaryYearsWord(year: Int): String {
    val mod100 = year % 100
    val mod10 = year % 10
    return when {
        mod100 in 11..14 -> "лет"
        mod10 == 1 -> "год"
        mod10 in 2..4 -> "года"
        else -> "лет"
    }
}

internal fun formatAnniversaryTitle(year: Int): String =
    "$year ${formatAnniversaryYearsWord(year)} тренировок"

internal fun formatAnniversaryTonnage(tonnageKg: Double): String =
    if (tonnageKg >= 1_000.0) {
        "${formatDecimal(kotlin.math.round(tonnageKg / 100.0) / 10.0)} т"
    } else {
        "${formatDecimal(kotlin.math.round(tonnageKg * 10.0) / 10.0)} кг"
    }

private fun computeCompletedYears(firstDate: LocalDate, today: LocalDate): Int {
    if (today.isBefore(firstDate)) return 0
    var year = 1
    while (!firstDate.plusYears(year.toLong()).isAfter(today)) {
        year++
    }
    return year - 1
}

private fun collectPersonalRecordTimestamps(
    finishedSessions: List<WorkoutSession>,
    oneRmFormula: OneRmFormula,
    today: LocalDate,
    zoneId: ZoneId,
): List<Long> {
    val timestamps = mutableListOf<Long>()

    val uniqueVariants = mutableListOf<WorkoutExercise>()
    for (session in finishedSessions) {
        for (exercise in session.exercises) {
            if (exercise.sets.none { it.result.isValid() }) continue
            val normalized = exercise.normalizedNameForMatch()
            val alreadySeen = uniqueVariants.any { existing ->
                existing.matchesExerciseHistoryFor(exercise, normalized)
            }
            if (!alreadySeen) uniqueVariants.add(exercise)
        }
    }

    for (variant in uniqueVariants) {
        val summary = calculateExerciseVariantPrs(finishedSessions, variant, oneRmFormula)
        summary.events
            .filter { it.status == RecordStatus.PERSONAL_RECORD }
            .forEach { timestamps.add(it.finishedAtMillis) }
    }

    val workoutWeek = calculateWorkoutAndWeekRecords(finishedSessions, zoneId)
    workoutWeek.workoutEvents
        .filter { it.status == RecordStatus.PERSONAL_RECORD }
        .forEach { timestamps.add(it.finishedAtMillis) }
    workoutWeek.weekEvents
        .filter { it.status == RecordStatus.PERSONAL_RECORD }
        .forEach { timestamps.add(it.finishedAtMillis) }

    val streaks = calculateWeeklyStreaks(finishedSessions, today, zoneId)
    streaks.categories.flatMap { it.events }
        .filter { it.kind == WeeklyStreakEventKind.RECORD }
        .forEach { timestamps.add(it.finishedAtMillis) }

    return timestamps
}
