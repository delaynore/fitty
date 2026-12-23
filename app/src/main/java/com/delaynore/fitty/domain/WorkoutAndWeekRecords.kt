package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

internal enum class WorkoutPrMetric {
    EXTERNAL_TONNAGE_KG,
    ESTIMATED_TONNAGE_KG,
    LOGGED_SETS,
    TOTAL_REPS,
    TOTAL_DISTANCE_METERS,
    TOTAL_DURATION_SECONDS,
}

internal enum class WeekPrMetric {
    EXTERNAL_TONNAGE_KG,
    ESTIMATED_TONNAGE_KG,
    LOGGED_SETS,
    TOTAL_REPS,
    TOTAL_DISTANCE_METERS,
    TOTAL_DURATION_SECONDS,
    COMPLETED_WORKOUTS,
    TRAINING_DAYS,
}

internal data class WorkoutPrEvent(
    val sessionId: Long,
    val finishedAtMillis: Long,
    val metric: WorkoutPrMetric,
    val status: RecordStatus,
    val value: Double,
    val previousBestValue: Double? = null,
)

internal data class WeekPrEvent(
    val sessionId: Long,
    val finishedAtMillis: Long,
    val weekStart: LocalDate,
    val metric: WeekPrMetric,
    val status: RecordStatus,
    val value: Double,
    val previousBestValue: Double? = null,
)

internal data class WorkoutAndWeekRecordsSummary(
    val currentWorkoutRecords: Map<WorkoutPrMetric, WorkoutPrEvent>,
    val currentWeekRecords: Map<WeekPrMetric, WeekPrEvent>,
    val workoutEvents: List<WorkoutPrEvent>,
    val weekEvents: List<WeekPrEvent>,
    val workoutEventsBySession: Map<Long, List<WorkoutPrEvent>>,
    val weekEventsBySession: Map<Long, List<WeekPrEvent>>,
)

internal fun calculateWorkoutAndWeekRecords(
    completed: List<WorkoutSession>,
    zoneId: ZoneId = ZoneId.systemDefault(),
    measurements: List<BodyMeasurementEntry> = emptyList(),
): WorkoutAndWeekRecordsSummary {
    val sessions = aggregateCompletedSessions(completed, zoneId, measurements)
    val incompleteWeeks = sessions.filter { it.estimatedTonnage?.isComplete == false }
        .mapTo(hashSetOf()) { it.weekStart }
    if (sessions.isEmpty()) {
        return WorkoutAndWeekRecordsSummary(
            currentWorkoutRecords = emptyMap(),
            currentWeekRecords = emptyMap(),
            workoutEvents = emptyList(),
            weekEvents = emptyList(),
            workoutEventsBySession = emptyMap(),
            weekEventsBySession = emptyMap(),
        )
    }

    val bestWorkout = mutableMapOf<WorkoutPrMetric, WorkoutPrEvent>()
    val workoutEvents = mutableListOf<WorkoutPrEvent>()
    val workoutEventsBySession = linkedMapOf<Long, MutableList<WorkoutPrEvent>>()

    val bestClosedWeek = mutableMapOf<WeekPrMetric, Double>()
    val currentWeekPeak = mutableMapOf<WeekPrMetric, WeekPrEvent>()
    val weekEvents = mutableListOf<WeekPrEvent>()
    val weekEventsBySession = linkedMapOf<Long, MutableList<WeekPrEvent>>()

    var activeWeekStart: LocalDate? = null
    val activeWeekTotals = mutableMapOf<WeekPrMetric, Double>()
    val activeWeekDays = mutableSetOf<LocalDate>()
    val celebratedPrInWeek = mutableSetOf<WeekPrMetric>()
    val celebratedRepeatInWeek = mutableSetOf<WeekPrMetric>()

    fun foldActiveWeekIntoBest() {
        if (activeWeekStart == null) return
        activeWeekTotals.forEach { (metric, total) ->
            if (total > RECORD_EPSILON) {
                val prev = bestClosedWeek[metric]
                if (prev == null || total > prev) {
                    bestClosedWeek[metric] = total
                }
            }
        }
        activeWeekTotals.clear()
        activeWeekDays.clear()
        celebratedPrInWeek.clear()
        celebratedRepeatInWeek.clear()
    }

    sessions.forEach { agg ->
        // 1. Evaluate workout PRs
        agg.workoutMetrics().forEach { (metric, value) ->
            if (value <= RECORD_EPSILON) return@forEach
            val existing = bestWorkout[metric]
            if (existing == null) {
                bestWorkout[metric] = WorkoutPrEvent(
                    sessionId = agg.sessionId,
                    finishedAtMillis = agg.finishedAtMillis,
                    metric = metric,
                    status = RecordStatus.BASELINE,
                    value = value,
                )
            } else {
                val diff = value - existing.value
                when {
                    diff > RECORD_EPSILON -> {
                        val event = WorkoutPrEvent(
                            sessionId = agg.sessionId,
                            finishedAtMillis = agg.finishedAtMillis,
                            metric = metric,
                            status = RecordStatus.PERSONAL_RECORD,
                            value = value,
                            previousBestValue = existing.value,
                        )
                        bestWorkout[metric] = event
                        workoutEvents.add(event)
                        workoutEventsBySession.getOrPut(agg.sessionId) { mutableListOf() }.add(event)
                    }
                    abs(diff) <= RECORD_EPSILON -> {
                        val event = WorkoutPrEvent(
                            sessionId = agg.sessionId,
                            finishedAtMillis = agg.finishedAtMillis,
                            metric = metric,
                            status = RecordStatus.REPEAT,
                            value = value,
                            previousBestValue = existing.value,
                        )
                        workoutEvents.add(event)
                        workoutEventsBySession.getOrPut(agg.sessionId) { mutableListOf() }.add(event)
                    }
                }
            }
        }

        // 2. Evaluate calendar-week PRs (Mon–Sun)
        if (activeWeekStart != agg.weekStart) {
            foldActiveWeekIntoBest()
            activeWeekStart = agg.weekStart
        }

        if (agg.weekStart !in incompleteWeeks) {
            agg.estimatedTonnage?.tonnageKg?.let { tonnage ->
                val metric = WeekPrMetric.ESTIMATED_TONNAGE_KG
                activeWeekTotals[metric] = (activeWeekTotals[metric] ?: 0.0) + tonnage
            }
        }
        activeWeekDays.add(agg.localDate)
        activeWeekTotals[WeekPrMetric.EXTERNAL_TONNAGE_KG] =
            (activeWeekTotals[WeekPrMetric.EXTERNAL_TONNAGE_KG] ?: 0.0) + agg.externalTonnageKg
        activeWeekTotals[WeekPrMetric.LOGGED_SETS] =
            (activeWeekTotals[WeekPrMetric.LOGGED_SETS] ?: 0.0) + agg.loggedSets.toDouble()
        activeWeekTotals[WeekPrMetric.TOTAL_REPS] =
            (activeWeekTotals[WeekPrMetric.TOTAL_REPS] ?: 0.0) + agg.totalReps.toDouble()
        activeWeekTotals[WeekPrMetric.TOTAL_DISTANCE_METERS] =
            (activeWeekTotals[WeekPrMetric.TOTAL_DISTANCE_METERS] ?: 0.0) + agg.totalDistanceMeters
        activeWeekTotals[WeekPrMetric.TOTAL_DURATION_SECONDS] =
            (activeWeekTotals[WeekPrMetric.TOTAL_DURATION_SECONDS] ?: 0.0) + agg.totalDurationSeconds.toDouble()
        activeWeekTotals[WeekPrMetric.COMPLETED_WORKOUTS] =
            (activeWeekTotals[WeekPrMetric.COMPLETED_WORKOUTS] ?: 0.0) + 1.0
        activeWeekTotals[WeekPrMetric.TRAINING_DAYS] = activeWeekDays.size.toDouble()

        activeWeekTotals.forEach { (metric, total) ->
            if (total <= RECORD_EPSILON) return@forEach
            val prevPeak = currentWeekPeak[metric]
            val previousBestClosed = bestClosedWeek[metric]
            if (previousBestClosed == null) {
                if (prevPeak == null || total > prevPeak.value + RECORD_EPSILON) {
                    currentWeekPeak[metric] = WeekPrEvent(
                        sessionId = agg.sessionId,
                        finishedAtMillis = agg.finishedAtMillis,
                        weekStart = agg.weekStart,
                        metric = metric,
                        status = RecordStatus.BASELINE,
                        value = total,
                    )
                }
            } else {
                val diff = total - previousBestClosed
                when {
                    diff > RECORD_EPSILON -> {
                        if (metric !in celebratedPrInWeek) {
                            celebratedPrInWeek.add(metric)
                            val event = WeekPrEvent(
                                sessionId = agg.sessionId,
                                finishedAtMillis = agg.finishedAtMillis,
                                weekStart = agg.weekStart,
                                metric = metric,
                                status = RecordStatus.PERSONAL_RECORD,
                                value = total,
                                previousBestValue = previousBestClosed,
                            )
                            currentWeekPeak[metric] = event
                            weekEvents.add(event)
                            weekEventsBySession.getOrPut(agg.sessionId) { mutableListOf() }.add(event)
                        } else if (prevPeak == null || total > prevPeak.value + RECORD_EPSILON) {
                            // Quiet update within the same week after PR was already celebrated
                            currentWeekPeak[metric] = WeekPrEvent(
                                sessionId = agg.sessionId,
                                finishedAtMillis = agg.finishedAtMillis,
                                weekStart = agg.weekStart,
                                metric = metric,
                                status = RecordStatus.PERSONAL_RECORD,
                                value = total,
                                previousBestValue = previousBestClosed,
                            )
                        }
                    }
                    abs(diff) <= RECORD_EPSILON -> {
                        if (metric !in celebratedRepeatInWeek && metric !in celebratedPrInWeek) {
                            celebratedRepeatInWeek.add(metric)
                            val event = WeekPrEvent(
                                sessionId = agg.sessionId,
                                finishedAtMillis = agg.finishedAtMillis,
                                weekStart = agg.weekStart,
                                metric = metric,
                                status = RecordStatus.REPEAT,
                                value = total,
                                previousBestValue = previousBestClosed,
                            )
                            weekEvents.add(event)
                            weekEventsBySession.getOrPut(agg.sessionId) { mutableListOf() }.add(event)
                        }
                    }
                }
            }
        }
    }

    return WorkoutAndWeekRecordsSummary(
        currentWorkoutRecords = bestWorkout.toMap(),
        currentWeekRecords = currentWeekPeak.toMap(),
        workoutEvents = workoutEvents.toList(),
        weekEvents = weekEvents.toList(),
        workoutEventsBySession = workoutEventsBySession.mapValues { it.value.toList() },
        weekEventsBySession = weekEventsBySession.mapValues { it.value.toList() },
    )
}

internal data class AggregatedWorkoutSession(
    val sessionId: Long,
    val finishedAtMillis: Long,
    val localDate: LocalDate,
    val weekStart: LocalDate,
    val externalTonnageKg: Double,
    val loggedSets: Int,
    val totalReps: Int,
    val totalDistanceMeters: Double,
    val totalDurationSeconds: Int,
    val estimatedTonnage: WorkoutEstimatedTonnage? = null,
) {
    fun workoutMetrics(): List<Pair<WorkoutPrMetric, Double>> = listOf(
        WorkoutPrMetric.EXTERNAL_TONNAGE_KG to externalTonnageKg,
        WorkoutPrMetric.LOGGED_SETS to loggedSets.toDouble(),
        WorkoutPrMetric.TOTAL_REPS to totalReps.toDouble(),
        WorkoutPrMetric.TOTAL_DISTANCE_METERS to totalDistanceMeters,
        WorkoutPrMetric.TOTAL_DURATION_SECONDS to totalDurationSeconds.toDouble(),
    ) + listOfNotNull(
        estimatedTonnage?.takeIf { it.isComplete }?.tonnageKg?.let {
            WorkoutPrMetric.ESTIMATED_TONNAGE_KG to it
        },
    )
}

internal fun aggregateCompletedSessions(
    completed: List<WorkoutSession>,
    zoneId: ZoneId = ZoneId.systemDefault(),
    measurements: List<BodyMeasurementEntry>? = null,
): List<AggregatedWorkoutSession> = completed
    .asSequence()
    .filter { it.summary.finishedAtMillis != null }
    .sortedWith(
        compareBy<WorkoutSession> { it.summary.finishedAtMillis!! }
            .thenBy { it.summary.id },
    )
    .mapNotNull { session ->
        val finishedAt = session.summary.finishedAtMillis ?: return@mapNotNull null
        var tonnage = 0.0
        var sets = 0
        var reps = 0
        var distance = 0.0
        var duration = 0

        for (exercise in session.exercises) {
            val validSets = exercise.sets.filter { it.result.isValid() }
            if (validSets.isEmpty()) continue
            val type = exercise.type
            val method = exercise.effectiveWeightRecordingMethod()
            val isPerSide = exercise.snapshot?.isPerSideSet == true && isPerSideSetAllowed(type)

            for (loggedSet in validSets) {
                val volume = calculateSetVolume(
                    result = loggedSet.result,
                    weightRecordingMethod = method,
                    isPerSideSet = isPerSide,
                )
                sets += volume.setCount
                when (loggedSet.result) {
                    is SetResult.WeightAndReps -> {
                        tonnage += volume.externalTonnageKg
                        reps += volume.repetitions
                    }
                    is SetResult.Reps -> reps += volume.repetitions
                    is SetResult.Duration -> duration += volume.durationSeconds
                    is SetResult.Distance -> distance += volume.distanceMeters
                }
            }
        }

        if (sets == 0) return@mapNotNull null
        val localDate = Instant.ofEpochMilli(finishedAt).atZone(zoneId).toLocalDate()
        AggregatedWorkoutSession(
            sessionId = session.summary.id,
            finishedAtMillis = finishedAt,
            localDate = localDate,
            weekStart = calendarWeekStart(localDate),
            externalTonnageKg = tonnage,
            loggedSets = sets,
            totalReps = reps,
            totalDistanceMeters = distance,
            totalDurationSeconds = duration,
            estimatedTonnage = measurements?.let {
                calculateWorkoutEstimatedTonnage(session.exercises, session.bodyWeightKg(it))
            },
        )
    }
    .toList()

internal const val RECORD_EPSILON = 1e-9
