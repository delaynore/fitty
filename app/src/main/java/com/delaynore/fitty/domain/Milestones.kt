package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal enum class MilestoneMetric {
    WORKOUTS,
    TRAINING_DAYS,
    LOGGED_SETS,
    REPETITIONS,
    EXTERNAL_TONNAGE_TONS,
    DISTANCE_KM,
    DURATION_HOURS,
}

internal data class AchievedMilestone(
    val metric: MilestoneMetric,
    val threshold: Long,
    val sessionId: Long,
    val finishedAtMillis: Long,
    val isCelebrationTarget: Boolean,
)

internal data class MilestoneMetricProgress(
    val metric: MilestoneMetric,
    val currentValue: Double,
    val achieved: List<AchievedMilestone>,
    val nextThreshold: Long,
    val progressFraction: Float,
    val remainingValue: Double,
)

internal data class MilestonesSummary(
    val progress: List<MilestoneMetricProgress>,
    val events: List<AchievedMilestone>,
    val eventsBySession: Map<Long, List<AchievedMilestone>>,
) {
    fun progressFor(metric: MilestoneMetric): MilestoneMetricProgress =
        progress.first { it.metric == metric }
}

internal fun milestoneThresholds(
    metric: MilestoneMetric,
    maxThreshold: Long,
): List<Long> {
    val base = metric.baseThresholds()
    val result = base.filter { it <= maxThreshold }.toMutableList()
    val lastBase = base.last()
    if (maxThreshold <= lastBase) return result

    var decade = 10L
    while (decade <= maxThreshold) {
        val candidates = longArrayOf(decade, (decade / 2L) * 5L, decade * 5L)
        for (candidate in candidates) {
            if (candidate in (lastBase + 1L)..maxThreshold) {
                result.add(candidate)
            }
        }
        if (decade > Long.MAX_VALUE / 10L) break
        decade *= 10L
    }
    return result
}

internal fun nextMilestoneThreshold(
    metric: MilestoneMetric,
    currentValue: Double,
): Long {
    val base = metric.baseThresholds()
    for (t in base) {
        if (t.toDouble() > currentValue + RECORD_EPSILON) return t
    }
    val lastBase = base.last()
    var decade = 10L
    while (true) {
        val candidates = longArrayOf(decade, (decade / 2L) * 5L, decade * 5L)
        for (candidate in candidates) {
            if (candidate > lastBase && candidate.toDouble() > currentValue + RECORD_EPSILON) {
                return candidate
            }
        }
        if (decade > Long.MAX_VALUE / 10L) return Long.MAX_VALUE
        decade *= 10L
    }
}

internal fun relevantMilestoneMetricsForVariant(
    type: ExerciseType,
    weightRecordingMethod: WeightRecordingMethod?,
): List<MilestoneMetric> = when (type) {
    ExerciseType.WEIGHT_AND_REPS -> if (weightRecordingMethod == WeightRecordingMethod.ASSISTANCE) {
        listOf(
            MilestoneMetric.WORKOUTS,
            MilestoneMetric.TRAINING_DAYS,
            MilestoneMetric.LOGGED_SETS,
            MilestoneMetric.REPETITIONS,
        )
    } else {
        listOf(
            MilestoneMetric.WORKOUTS,
            MilestoneMetric.TRAINING_DAYS,
            MilestoneMetric.LOGGED_SETS,
            MilestoneMetric.REPETITIONS,
            MilestoneMetric.EXTERNAL_TONNAGE_TONS,
        )
    }
    ExerciseType.REPS -> listOf(
        MilestoneMetric.WORKOUTS,
        MilestoneMetric.TRAINING_DAYS,
        MilestoneMetric.LOGGED_SETS,
        MilestoneMetric.REPETITIONS,
    )
    ExerciseType.DURATION -> listOf(
        MilestoneMetric.WORKOUTS,
        MilestoneMetric.TRAINING_DAYS,
        MilestoneMetric.LOGGED_SETS,
        MilestoneMetric.DURATION_HOURS,
    )
    ExerciseType.DISTANCE -> listOf(
        MilestoneMetric.WORKOUTS,
        MilestoneMetric.TRAINING_DAYS,
        MilestoneMetric.LOGGED_SETS,
        MilestoneMetric.DISTANCE_KM,
    )
}

internal fun calculateGlobalMilestones(
    completed: List<WorkoutSession>,
    zoneId: ZoneId = ZoneId.systemDefault(),
): MilestonesSummary {
    val sessions = aggregateCompletedSessions(completed, zoneId)
    return evaluateMilestones(
        metrics = MilestoneMetric.entries,
        sessions = sessions,
    )
}

internal fun calculateVariantMilestones(
    completed: List<WorkoutSession>,
    target: WorkoutExercise,
    zoneId: ZoneId = ZoneId.systemDefault(),
): MilestonesSummary {
    val targetMethod = target.effectiveWeightRecordingMethod()
    val targetNormalizedName = target.normalizedNameForMatch()
    val relevantMetrics = relevantMilestoneMetricsForVariant(target.type, targetMethod)

    val variantSessions = completed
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

            val matchingExercises = session.exercises.filter {
                it.matchesExerciseHistoryFor(target, targetNormalizedName)
            }
            for (exercise in matchingExercises) {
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
            )
        }
        .toList()

    return evaluateMilestones(
        metrics = relevantMetrics,
        sessions = variantSessions,
    )
}

private fun evaluateMilestones(
    metrics: List<MilestoneMetric>,
    sessions: List<AggregatedWorkoutSession>,
): MilestonesSummary {
    val totals = metrics.associateWith { 0.0 }.toMutableMap()
    val achievedByMetric = metrics.associateWith { mutableListOf<AchievedMilestone>() }
    val allEvents = mutableListOf<AchievedMilestone>()
    val eventsBySession = linkedMapOf<Long, MutableList<AchievedMilestone>>()
    val seenDays = mutableSetOf<LocalDate>()

    var workoutCount = 0

    for (agg in sessions) {
        workoutCount++
        seenDays.add(agg.localDate)

        for (metric in metrics) {
            val prev = totals.getValue(metric)
            val next = when (metric) {
                MilestoneMetric.WORKOUTS -> workoutCount.toDouble()
                MilestoneMetric.TRAINING_DAYS -> seenDays.size.toDouble()
                MilestoneMetric.LOGGED_SETS -> prev + agg.loggedSets.toDouble()
                MilestoneMetric.REPETITIONS -> prev + agg.totalReps.toDouble()
                MilestoneMetric.EXTERNAL_TONNAGE_TONS -> prev + agg.externalTonnageKg / 1_000.0
                MilestoneMetric.DISTANCE_KM -> prev + agg.totalDistanceMeters / 1_000.0
                MilestoneMetric.DURATION_HOURS -> prev + agg.totalDurationSeconds.toDouble() / 3_600.0
            }
            totals[metric] = next

            val crossed = crossedThresholds(metric, prev, next)
            if (crossed.isNotEmpty()) {
                val maxCrossed = crossed.last()
                for (threshold in crossed) {
                    val event = AchievedMilestone(
                        metric = metric,
                        threshold = threshold,
                        sessionId = agg.sessionId,
                        finishedAtMillis = agg.finishedAtMillis,
                        isCelebrationTarget = threshold == maxCrossed,
                    )
                    achievedByMetric.getValue(metric).add(event)
                    allEvents.add(event)
                    eventsBySession.getOrPut(agg.sessionId) { mutableListOf() }.add(event)
                }
            }
        }
    }

    val progressList = metrics.map { metric ->
        val current = totals.getValue(metric)
        val next = nextMilestoneThreshold(metric, current)
        val fraction = if (next > 0L) (current / next.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
        val remaining = maxOf(0.0, next.toDouble() - current)
        MilestoneMetricProgress(
            metric = metric,
            currentValue = current,
            achieved = achievedByMetric.getValue(metric).toList(),
            nextThreshold = next,
            progressFraction = fraction,
            remainingValue = remaining,
        )
    }

    return MilestonesSummary(
        progress = progressList,
        events = allEvents.toList(),
        eventsBySession = eventsBySession.mapValues { it.value.toList() },
    )
}

private fun crossedThresholds(
    metric: MilestoneMetric,
    previousValue: Double,
    newValue: Double,
): List<Long> {
    if (newValue <= previousValue + RECORD_EPSILON) return emptyList()
    val upperLimit = (newValue + RECORD_EPSILON).toLong()
    return milestoneThresholds(metric, maxThreshold = upperLimit).filter { threshold ->
        val t = threshold.toDouble()
        previousValue < t - RECORD_EPSILON && newValue >= t - RECORD_EPSILON
    }
}

private fun MilestoneMetric.baseThresholds(): List<Long> = when (this) {
    MilestoneMetric.WORKOUTS -> WORKOUTS_BASE
    MilestoneMetric.TRAINING_DAYS -> TRAINING_DAYS_BASE
    MilestoneMetric.LOGGED_SETS -> LOGGED_SETS_BASE
    MilestoneMetric.REPETITIONS -> REPETITIONS_BASE
    MilestoneMetric.EXTERNAL_TONNAGE_TONS -> TONNAGE_TONS_BASE
    MilestoneMetric.DISTANCE_KM -> DISTANCE_KM_BASE
    MilestoneMetric.DURATION_HOURS -> DURATION_HOURS_BASE
}

private val WORKOUTS_BASE = listOf(10L, 25L, 50L, 100L, 250L, 500L, 1_000L)
private val TRAINING_DAYS_BASE = listOf(10L, 30L, 50L, 100L, 250L, 365L, 500L, 1_000L)
private val LOGGED_SETS_BASE = listOf(100L, 500L, 1_000L, 2_500L, 5_000L, 10_000L)
private val REPETITIONS_BASE = listOf(1_000L, 5_000L, 10_000L, 25_000L, 50_000L, 100_000L)
private val TONNAGE_TONS_BASE = listOf(1L, 10L, 50L, 100L, 250L, 500L, 1_000L)
private val DISTANCE_KM_BASE = listOf(10L, 50L, 100L, 250L, 500L, 1_000L)
private val DURATION_HOURS_BASE = listOf(1L, 5L, 10L, 25L, 50L, 100L, 250L, 500L)

internal fun milestoneLabel(metric: MilestoneMetric): String = when (metric) {
    MilestoneMetric.WORKOUTS -> "Тренировки"
    MilestoneMetric.TRAINING_DAYS -> "Тренировочные дни"
    MilestoneMetric.LOGGED_SETS -> "Подходы"
    MilestoneMetric.REPETITIONS -> "Повторения"
    MilestoneMetric.EXTERNAL_TONNAGE_TONS -> "Тоннаж"
    MilestoneMetric.DISTANCE_KM -> "Дистанция"
    MilestoneMetric.DURATION_HOURS -> "Время"
}

internal fun milestoneUnit(metric: MilestoneMetric): String = when (metric) {
    MilestoneMetric.WORKOUTS -> "трен."
    MilestoneMetric.TRAINING_DAYS -> "дн."
    MilestoneMetric.LOGGED_SETS -> "подх."
    MilestoneMetric.REPETITIONS -> "повт."
    MilestoneMetric.EXTERNAL_TONNAGE_TONS -> "т"
    MilestoneMetric.DISTANCE_KM -> "км"
    MilestoneMetric.DURATION_HOURS -> "ч"
}

internal fun formatMilestoneValue(metric: MilestoneMetric, threshold: Long): String =
    "$threshold ${milestoneUnit(metric)}"

internal fun formatMilestoneNumber(metric: MilestoneMetric, value: Double): String = when (metric) {
    MilestoneMetric.WORKOUTS,
    MilestoneMetric.TRAINING_DAYS,
    MilestoneMetric.LOGGED_SETS,
    MilestoneMetric.REPETITIONS,
    -> kotlin.math.round(value).toLong().toString()
    MilestoneMetric.EXTERNAL_TONNAGE_TONS,
    MilestoneMetric.DISTANCE_KM,
    MilestoneMetric.DURATION_HOURS,
    -> formatDecimal(kotlin.math.round(value * 10.0) / 10.0)
}

internal fun formatMilestoneCurrentValue(metric: MilestoneMetric, value: Double): String =
    "${formatMilestoneNumber(metric, value)} ${milestoneUnit(metric)}"
