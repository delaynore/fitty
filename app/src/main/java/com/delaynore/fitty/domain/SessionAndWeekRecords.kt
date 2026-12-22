package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

private const val RECORD_EPSILON: Double = 1e-9

internal enum class SessionRecordMetric {
    EXTERNAL_TONNAGE_KG,
    LOGGED_SETS,
    TOTAL_REPS,
    TOTAL_DISTANCE_METERS,
    TOTAL_DURATION_SECONDS,
}

internal enum class WeekRecordMetric {
    EXTERNAL_TONNAGE_KG,
    LOGGED_SETS,
    TOTAL_REPS,
    TOTAL_DISTANCE_METERS,
    TOTAL_DURATION_SECONDS,
    WORKOUT_COUNT,
    TRAINING_DAYS,
}

internal data class SessionRecordEvent(
    val metric: SessionRecordMetric,
    val status: RecordEventStatus,
    val value: Double,
    val previousValue: Double,
    val sessionId: Long,
    val achievedAtMillis: Long,
    val previousSessionId: Long,
)

internal data class WeekRecordEvent(
    val metric: WeekRecordMetric,
    val status: RecordEventStatus,
    val value: Double,
    val previousValue: Double,
    val weekStart: LocalDate,
    val sessionId: Long,
    val achievedAtMillis: Long,
    val previousWeekStart: LocalDate,
)

internal data class WeekRecordHolder(
    val value: Double,
    val weekStart: LocalDate,
    val sessionId: Long,
    val achievedAtMillis: Long,
)

internal data class SessionAndWeekRecordHistory(
    val sessionEventsBySessionId: Map<Long, List<SessionRecordEvent>>,
    val weekEventsBySessionId: Map<Long, List<WeekRecordEvent>>,
    val bestSessionRecords: Map<SessionRecordMetric, RecordHolderSnapshot>,
    val bestWeekRecords: Map<WeekRecordMetric, WeekRecordHolder>,
) {
    fun sessionEvents(sessionId: Long): List<SessionRecordEvent> =
        sessionEventsBySessionId[sessionId].orEmpty()

    fun weekEvents(sessionId: Long): List<WeekRecordEvent> =
        weekEventsBySessionId[sessionId].orEmpty()
}

internal data class AggregatedSessionTotals(
    val session: WorkoutSession,
    val finishedAtMillis: Long,
    val completionDate: LocalDate,
    val weekStart: LocalDate,
    val loggedSets: Int,
    val externalTonnageKg: Double,
    val totalReps: Int,
    val totalDistanceMeters: Double,
    val totalDurationSeconds: Int,
)

internal fun chronologicalCompletedSessions(
    completedSessions: List<WorkoutSession>,
): List<WorkoutSession> = completedSessions
    .asSequence()
    .filter { session ->
        session.summary.finishedAtMillis != null &&
            session.exercises.any { ex -> ex.sets.any { set -> set.result.isValid() && set.result.type == ex.type } }
    }
    .sortedWith(
        compareBy<WorkoutSession> { it.summary.finishedAtMillis!! }
            .thenBy { it.summary.id },
    )
    .toList()

internal fun aggregateSessionTotals(
    session: WorkoutSession,
    zoneId: ZoneId,
): AggregatedSessionTotals? {
    val finishedAt = session.summary.finishedAtMillis ?: return null
    var loggedSets = 0
    var externalTonnageKg = 0.0
    var totalReps = 0
    var totalDistanceMeters = 0.0
    var totalDurationSeconds = 0

    for (exercise in session.exercises) {
        val validSets = exercise.sets.filter { it.result.isValid() && it.result.type == exercise.type }
        if (validSets.isEmpty()) continue
        val method = exercise.effectiveWeightRecordingMethod()
        val isPerSideSet = exercise.snapshot?.isPerSideSet == true && isPerSideSetAllowed(exercise.type)
        for (loggedSet in validSets) {
            val volume = calculateSetVolume(
                result = loggedSet.result,
                weightRecordingMethod = method,
                isPerSideSet = isPerSideSet,
            )
            loggedSets += volume.setCount
            when (loggedSet.result) {
                is SetResult.WeightAndReps -> {
                    externalTonnageKg += volume.externalTonnageKg
                    totalReps += volume.repetitions
                }
                is SetResult.Reps -> totalReps += volume.repetitions
                is SetResult.Duration -> totalDurationSeconds += volume.durationSeconds
                is SetResult.Distance -> totalDistanceMeters += volume.distanceMeters
            }
        }
    }

    if (loggedSets == 0) return null
    val completionDate = Instant.ofEpochMilli(finishedAt).atZone(zoneId).toLocalDate()
    return AggregatedSessionTotals(
        session = session,
        finishedAtMillis = finishedAt,
        completionDate = completionDate,
        weekStart = calendarWeekStart(completionDate),
        loggedSets = loggedSets,
        externalTonnageKg = externalTonnageKg,
        totalReps = totalReps,
        totalDistanceMeters = totalDistanceMeters,
        totalDurationSeconds = totalDurationSeconds,
    )
}

internal fun calculateSessionAndWeekRecords(
    completedSessions: List<WorkoutSession>,
    zoneId: ZoneId = ZoneId.systemDefault(),
): SessionAndWeekRecordHistory {
    val aggregated = chronologicalCompletedSessions(completedSessions)
        .mapNotNull { aggregateSessionTotals(it, zoneId) }

    val sessionEventsBySessionId = linkedMapOf<Long, MutableList<SessionRecordEvent>>()
    val weekEventsBySessionId = linkedMapOf<Long, MutableList<WeekRecordEvent>>()
    val bestSession = linkedMapOf<SessionRecordMetric, RecordHolderSnapshot>()
    val priorWeeksBest = linkedMapOf<WeekRecordMetric, WeekRecordHolder>()

    var activeWeekStart: LocalDate? = null
    var weekTonnage = 0.0
    var weekSets = 0
    var weekReps = 0
    var weekDistance = 0.0
    var weekDuration = 0
    var weekWorkouts = 0
    val weekDays = linkedSetOf<LocalDate>()
    var weekLastSessionId = 0L
    var weekLastFinishedAt = 0L
    val weekMetricLastSession = mutableMapOf<WeekRecordMetric, Pair<Long, Long>>()
    val celebratedWeekMetrics = mutableSetOf<WeekRecordMetric>()
    val matchedWeekMetrics = mutableSetOf<WeekRecordMetric>()

    fun flushActiveWeek() {
        val weekStart = activeWeekStart ?: return
        val metrics = weekMetricValues(
            tonnageKg = weekTonnage,
            loggedSets = weekSets,
            totalReps = weekReps,
            distanceMeters = weekDistance,
            durationSeconds = weekDuration,
            workoutCount = weekWorkouts,
            trainingDays = weekDays.size,
        )
        for ((metric, value) in metrics) {
            val previous = priorWeeksBest[metric]
            if (previous == null || value > previous.value + RECORD_EPSILON) {
                val (metricSessionId, metricFinishedAt) =
                    weekMetricLastSession[metric] ?: (weekLastSessionId to weekLastFinishedAt)
                priorWeeksBest[metric] = WeekRecordHolder(
                    value = value,
                    weekStart = weekStart,
                    sessionId = metricSessionId,
                    achievedAtMillis = metricFinishedAt,
                )
            }
        }
    }

    for (entry in aggregated) {
        val sessionId = entry.session.summary.id
        val finishedAt = entry.finishedAtMillis

        // 1. Session-level records
        val sessionMetrics = sessionMetricValues(entry)
        for ((metric, value) in sessionMetrics) {
            val previous = bestSession[metric]
            if (previous == null) {
                bestSession[metric] = RecordHolderSnapshot(
                    value = value,
                    sessionId = sessionId,
                    achievedAtMillis = finishedAt,
                )
            } else {
                val cmp = comparePositiveMetric(value, previous.value)
                when {
                    cmp > 0 -> {
                        sessionEventsBySessionId.getOrPut(sessionId) { mutableListOf() } +=
                            SessionRecordEvent(
                                metric = metric,
                                status = RecordEventStatus.NEW_RECORD,
                                value = value,
                                previousValue = previous.value,
                                sessionId = sessionId,
                                achievedAtMillis = finishedAt,
                                previousSessionId = previous.sessionId,
                            )
                        bestSession[metric] = RecordHolderSnapshot(
                            value = value,
                            sessionId = sessionId,
                            achievedAtMillis = finishedAt,
                        )
                    }
                    cmp == 0 -> {
                        sessionEventsBySessionId.getOrPut(sessionId) { mutableListOf() } +=
                            SessionRecordEvent(
                                metric = metric,
                                status = RecordEventStatus.MATCHED,
                                value = value,
                                previousValue = previous.value,
                                sessionId = sessionId,
                                achievedAtMillis = finishedAt,
                                previousSessionId = previous.sessionId,
                            )
                    }
                }
            }
        }

        // 2. Calendar-week records (Mon-Sun)
        if (activeWeekStart != entry.weekStart) {
            flushActiveWeek()
            activeWeekStart = entry.weekStart
            weekTonnage = 0.0
            weekSets = 0
            weekReps = 0
            weekDistance = 0.0
            weekDuration = 0
            weekWorkouts = 0
            weekDays.clear()
            weekMetricLastSession.clear()
            celebratedWeekMetrics.clear()
            matchedWeekMetrics.clear()
        }

        weekTonnage += entry.externalTonnageKg
        weekSets += entry.loggedSets
        weekReps += entry.totalReps
        weekDistance += entry.totalDistanceMeters
        weekDuration += entry.totalDurationSeconds
        weekWorkouts += 1
        val addedNewDay = weekDays.add(entry.completionDate)
        weekLastSessionId = sessionId
        weekLastFinishedAt = finishedAt
        val sessionStamp = sessionId to finishedAt
        if (entry.externalTonnageKg > RECORD_EPSILON) {
            weekMetricLastSession[WeekRecordMetric.EXTERNAL_TONNAGE_KG] = sessionStamp
        }
        if (entry.loggedSets > 0) {
            weekMetricLastSession[WeekRecordMetric.LOGGED_SETS] = sessionStamp
        }
        if (entry.totalReps > 0) {
            weekMetricLastSession[WeekRecordMetric.TOTAL_REPS] = sessionStamp
        }
        if (entry.totalDistanceMeters > RECORD_EPSILON) {
            weekMetricLastSession[WeekRecordMetric.TOTAL_DISTANCE_METERS] = sessionStamp
        }
        if (entry.totalDurationSeconds > 0) {
            weekMetricLastSession[WeekRecordMetric.TOTAL_DURATION_SECONDS] = sessionStamp
        }
        weekMetricLastSession[WeekRecordMetric.WORKOUT_COUNT] = sessionStamp
        if (addedNewDay) {
            weekMetricLastSession[WeekRecordMetric.TRAINING_DAYS] = sessionStamp
        }

        val weekMetrics = weekMetricValues(
            tonnageKg = weekTonnage,
            loggedSets = weekSets,
            totalReps = weekReps,
            distanceMeters = weekDistance,
            durationSeconds = weekDuration,
            workoutCount = weekWorkouts,
            trainingDays = weekDays.size,
        )
        for ((metric, value) in weekMetrics) {
            val previous = priorWeeksBest[metric] ?: continue
            val cmp = comparePositiveMetric(value, previous.value)
            when {
                cmp > 0 && metric !in celebratedWeekMetrics -> {
                    celebratedWeekMetrics += metric
                    weekEventsBySessionId.getOrPut(sessionId) { mutableListOf() } +=
                        WeekRecordEvent(
                            metric = metric,
                            status = RecordEventStatus.NEW_RECORD,
                            value = value,
                            previousValue = previous.value,
                            weekStart = entry.weekStart,
                            sessionId = sessionId,
                            achievedAtMillis = finishedAt,
                            previousWeekStart = previous.weekStart,
                        )
                }
                cmp == 0 && metric !in celebratedWeekMetrics && metric !in matchedWeekMetrics -> {
                    matchedWeekMetrics += metric
                    weekEventsBySessionId.getOrPut(sessionId) { mutableListOf() } +=
                        WeekRecordEvent(
                            metric = metric,
                            status = RecordEventStatus.MATCHED,
                            value = value,
                            previousValue = previous.value,
                            weekStart = entry.weekStart,
                            sessionId = sessionId,
                            achievedAtMillis = finishedAt,
                            previousWeekStart = previous.weekStart,
                        )
                }
            }
        }
    }

    flushActiveWeek()

    return SessionAndWeekRecordHistory(
        sessionEventsBySessionId = sessionEventsBySessionId,
        weekEventsBySessionId = weekEventsBySessionId,
        bestSessionRecords = bestSession,
        bestWeekRecords = priorWeeksBest,
    )
}

private fun sessionMetricValues(entry: AggregatedSessionTotals): Map<SessionRecordMetric, Double> =
    buildMap {
        if (entry.externalTonnageKg > RECORD_EPSILON) {
            put(SessionRecordMetric.EXTERNAL_TONNAGE_KG, entry.externalTonnageKg)
        }
        if (entry.loggedSets > 0) {
            put(SessionRecordMetric.LOGGED_SETS, entry.loggedSets.toDouble())
        }
        if (entry.totalReps > 0) {
            put(SessionRecordMetric.TOTAL_REPS, entry.totalReps.toDouble())
        }
        if (entry.totalDistanceMeters > RECORD_EPSILON) {
            put(SessionRecordMetric.TOTAL_DISTANCE_METERS, entry.totalDistanceMeters)
        }
        if (entry.totalDurationSeconds > 0) {
            put(SessionRecordMetric.TOTAL_DURATION_SECONDS, entry.totalDurationSeconds.toDouble())
        }
    }

private fun weekMetricValues(
    tonnageKg: Double,
    loggedSets: Int,
    totalReps: Int,
    distanceMeters: Double,
    durationSeconds: Int,
    workoutCount: Int,
    trainingDays: Int,
): Map<WeekRecordMetric, Double> = buildMap {
    if (tonnageKg > RECORD_EPSILON) put(WeekRecordMetric.EXTERNAL_TONNAGE_KG, tonnageKg)
    if (loggedSets > 0) put(WeekRecordMetric.LOGGED_SETS, loggedSets.toDouble())
    if (totalReps > 0) put(WeekRecordMetric.TOTAL_REPS, totalReps.toDouble())
    if (distanceMeters > RECORD_EPSILON) put(WeekRecordMetric.TOTAL_DISTANCE_METERS, distanceMeters)
    if (durationSeconds > 0) put(WeekRecordMetric.TOTAL_DURATION_SECONDS, durationSeconds.toDouble())
    if (workoutCount > 0) put(WeekRecordMetric.WORKOUT_COUNT, workoutCount.toDouble())
    if (trainingDays > 0) put(WeekRecordMetric.TRAINING_DAYS, trainingDays.toDouble())
}

private fun comparePositiveMetric(current: Double, best: Double): Int = when {
    abs(current - best) <= RECORD_EPSILON -> 0
    current > best -> 1
    else -> -1
}
