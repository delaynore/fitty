package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal data class TrainingAnniversary(
    val yearNumber: Int,
    val date: LocalDate,
    val achievedAtMillis: Long,
    val periodStartDate: LocalDate,
    val periodEndDate: LocalDate,
    val firstSessionId: Long,
    val completedWorkoutsCount: Int,
    val externalTonnageKg: Double,
    val personalRecordCount: Int,
)

internal fun calculateTrainingAnniversaries(
    completedSessions: List<WorkoutSession>,
    oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
    precomputedExerciseHistory: ExercisePersonalRecordHistory? = null,
    precomputedSessionWeekHistory: SessionAndWeekRecordHistory? = null,
): List<TrainingAnniversary> {
    val chronological = chronologicalCompletedSessions(completedSessions)
    if (chronological.isEmpty()) return emptyList()

    val firstSession = chronological.first()
    val firstFinishedAt = firstSession.summary.finishedAtMillis ?: return emptyList()
    val startDate = Instant.ofEpochMilli(firstFinishedAt).atZone(zoneId).toLocalDate()
    val firstYearDate = startDate.plusYears(1L)
    if (firstYearDate.isAfter(today)) return emptyList()

    val exerciseHistory = precomputedExerciseHistory
        ?: calculateExercisePersonalRecords(chronological, oneRmFormula)
    val sessionWeekHistory = precomputedSessionWeekHistory
        ?: calculateSessionAndWeekRecords(chronological, zoneId = zoneId)

    val sessionsWithDates = chronological.mapNotNull { session ->
        val totals = aggregateSessionTotals(session, zoneId) ?: return@mapNotNull null
        val sessionId = session.summary.id
        val prCount = exerciseHistory.sessionRecords(sessionId).sumOf { it.newRecords.size } +
            sessionWeekHistory.sessionEvents(sessionId).count { it.status == RecordEventStatus.NEW_RECORD } +
            sessionWeekHistory.weekEvents(sessionId).count { it.status == RecordEventStatus.NEW_RECORD }
        Triple(totals, totals.externalTonnageKg, prCount)
    }

    val result = mutableListOf<TrainingAnniversary>()
    var yearNumber = 1
    while (true) {
        val periodStart = startDate.plusYears((yearNumber - 1).toLong())
        val periodEnd = startDate.plusYears(yearNumber.toLong())
        if (periodEnd.isAfter(today)) break

        var workoutsCount = 0
        var externalTonnageKg = 0.0
        var prCount = 0
        for ((totals, sessionTonnageKg, sessionPrCount) in sessionsWithDates) {
            if (!totals.completionDate.isBefore(periodStart) && totals.completionDate.isBefore(periodEnd)) {
                workoutsCount += 1
                externalTonnageKg += sessionTonnageKg
                prCount += sessionPrCount
            }
        }

        result += TrainingAnniversary(
            yearNumber = yearNumber,
            date = periodEnd,
            achievedAtMillis = periodEnd.atStartOfDay(zoneId).toInstant().toEpochMilli(),
            periodStartDate = periodStart,
            periodEndDate = periodEnd,
            firstSessionId = firstSession.summary.id,
            completedWorkoutsCount = workoutsCount,
            externalTonnageKg = externalTonnageKg,
            personalRecordCount = prCount,
        )
        yearNumber += 1
    }
    return result
}

internal fun selectPendingTrainingAnniversary(
    completedSessions: List<WorkoutSession>,
    markers: AchievementCelebrationMarkers,
    oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): TrainingAnniversary? {
    if (!markers.isCutoffInitialized) return null
    val anniversaries = calculateTrainingAnniversaries(
        completedSessions = completedSessions,
        oneRmFormula = oneRmFormula,
        today = today,
        zoneId = zoneId,
    )
    return anniversaries
        .filter { anniversary ->
            markers.isEligibleForCelebration(anniversary.achievedAtMillis) &&
                !markers.isAnniversaryShown(anniversary.yearNumber, anniversary.date)
        }
        .maxByOrNull { it.yearNumber }
}

internal fun initializeAchievementCelebrationCutoff(
    completedSessions: List<WorkoutSession>,
    celebrationStore: AchievementCelebrationStore,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
) {
    if (celebrationStore.markers.value.isCutoffInitialized) return
    val preExistingPassed = calculateTrainingAnniversaries(
        completedSessions = completedSessions,
        today = today,
        zoneId = zoneId,
    ).filter { it.date.isBefore(today) }
    for (anniversary in preExistingPassed) {
        celebrationStore.markAnniversaryShown(anniversary.yearNumber, anniversary.date)
    }
    val latestFinishedAt = completedSessions.maxOfOrNull { it.summary.finishedAtMillis ?: 0L }
    celebrationStore.ensureHistoryCutoffInitialized(latestFinishedAt)
}
