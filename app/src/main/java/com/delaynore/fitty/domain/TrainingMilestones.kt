package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private const val MILESTONE_EPSILON: Double = 1e-9

internal enum class MilestoneMetric(val baseScale: List<Long>) {
    WORKOUTS(listOf(10, 25, 50, 100, 250, 500, 1_000)),
    TRAINING_DAYS(listOf(10, 30, 50, 100, 250, 365, 500, 1_000)),
    LOGGED_SETS(listOf(100, 500, 1_000, 2_500, 5_000, 10_000)),
    REPS(listOf(1_000, 5_000, 10_000, 25_000, 50_000, 100_000)),
    EXTERNAL_TONNAGE_TONNES(listOf(1, 10, 50, 100, 250, 500, 1_000)),
    DISTANCE_KM(listOf(10, 50, 100, 250, 500, 1_000)),
    DURATION_HOURS(listOf(1, 5, 10, 25, 50, 100, 250, 500)),
}

internal sealed interface MilestoneScope {
    data object Global : MilestoneScope
    data class Variant(val key: ExerciseRecordKey, val exerciseName: String) : MilestoneScope
}

internal data class AchievedMilestone(
    val metric: MilestoneMetric,
    val threshold: Long,
    val sessionId: Long,
    val achievedAtMillis: Long,
)

internal data class MilestoneEvent(
    val scope: MilestoneScope,
    val metric: MilestoneMetric,
    val threshold: Long,
    val sessionId: Long,
    val achievedAtMillis: Long,
    val previousTotal: Double,
    val newTotal: Double,
    val isCelebrationCandidate: Boolean,
)

internal data class MilestoneProgress(
    val metric: MilestoneMetric,
    val currentValue: Double,
    val achieved: List<AchievedMilestone>,
    val nextTarget: Long,
    val previousTarget: Long?,
) {
    val remaining: Double
        get() = (nextTarget.toDouble() - currentValue).coerceAtLeast(0.0)

    /**
     * Progress within the current segment `[previousTarget .. nextTarget]`, clamped to `0f..1f`.
     * Uses `0.0` as base when no milestone has been reached yet.
     */
    val progressFraction: Float
        get() {
            val base = (previousTarget ?: 0L).toDouble()
            val span = nextTarget.toDouble() - base
            if (span <= 0.0) return 0f
            return ((currentValue - base) / span).toFloat().coerceIn(0f, 1f)
        }
}

internal data class TrainingMilestoneHistory(
    val globalMilestones: List<MilestoneProgress>,
    val variantMilestonesByKey: Map<ExerciseRecordKey, List<MilestoneProgress>>,
    val eventsBySessionId: Map<Long, List<MilestoneEvent>>,
) {
    fun globalMilestone(metric: MilestoneMetric): MilestoneProgress? =
        globalMilestones.find { it.metric == metric }

    fun variantMilestones(query: ExerciseRecordQuery): List<MilestoneProgress> =
        variantMilestonesByKey[query.toKey()].orEmpty()

    fun events(sessionId: Long): List<MilestoneEvent> =
        eventsBySessionId[sessionId].orEmpty()

    fun celebrationEvents(sessionId: Long): List<MilestoneEvent> =
        eventsBySessionId[sessionId].orEmpty().filter { it.isCelebrationCandidate }
}

internal fun nextScaleMilestoneAfter(value: Double, baseScale: List<Long>): Long {
    require(baseScale.isNotEmpty()) { "Base milestone scale must not be empty" }
    for (threshold in baseScale) {
        if (threshold.toDouble() > value + MILESTONE_EPSILON) return threshold
    }
    val last = baseScale.last()
    var decade = 1L
    while (decade * 10L <= last) {
        decade *= 10L
    }
    var stepIndex = if (last == decade) {
        1 // 2.5 * decade
    } else if (last == 5L * decade) {
        decade *= 10L
        0 // 1 * next decade
    } else {
        decade *= 10L
        0
    }
    while (true) {
        val candidate = when (stepIndex) {
            0 -> decade
            1 -> (decade / 10L) * 25L
            else -> decade * 5L
        }
        if (candidate.toDouble() > value + MILESTONE_EPSILON) return candidate
        stepIndex += 1
        if (stepIndex > 2) {
            stepIndex = 0
            decade *= 10L
        }
    }
}

internal fun milestoneTargetsCrossed(
    previousTotal: Double,
    newTotal: Double,
    baseScale: List<Long>,
): List<Long> {
    if (newTotal <= previousTotal + MILESTONE_EPSILON) return emptyList()
    val crossed = mutableListOf<Long>()
    var next = nextScaleMilestoneAfter(previousTotal, baseScale)
    while (next.toDouble() <= newTotal + MILESTONE_EPSILON) {
        crossed += next
        next = nextScaleMilestoneAfter(next.toDouble(), baseScale)
    }
    return crossed
}

internal fun relevantMilestoneMetrics(key: ExerciseRecordKey): List<MilestoneMetric> = buildList {
    add(MilestoneMetric.WORKOUTS)
    add(MilestoneMetric.TRAINING_DAYS)
    add(MilestoneMetric.LOGGED_SETS)
    when (key.type) {
        ExerciseType.WEIGHT_AND_REPS -> {
            add(MilestoneMetric.REPS)
            if (key.weightRecordingMethod != WeightRecordingMethod.ASSISTANCE) {
                add(MilestoneMetric.EXTERNAL_TONNAGE_TONNES)
            }
        }
        ExerciseType.REPS -> add(MilestoneMetric.REPS)
        ExerciseType.DURATION -> add(MilestoneMetric.DURATION_HOURS)
        ExerciseType.DISTANCE -> add(MilestoneMetric.DISTANCE_KM)
    }
}

internal fun calculateTrainingMilestones(
    completedSessions: List<WorkoutSession>,
    zoneId: ZoneId = ZoneId.systemDefault(),
): TrainingMilestoneHistory {
    val chronological = chronologicalCompletedSessions(completedSessions)
    val eventsBySessionId = linkedMapOf<Long, MutableList<MilestoneEvent>>()

    val globalTracker = MilestoneTracker(
        scope = MilestoneScope.Global,
        metrics = MilestoneMetric.entries,
    )
    val variantTrackers = linkedMapOf<ExerciseRecordKey, VariantMilestoneState>()

    for (session in chronological) {
        val finishedAt = session.summary.finishedAtMillis ?: continue
        val sessionId = session.summary.id
        val completionDate = Instant.ofEpochMilli(finishedAt).atZone(zoneId).toLocalDate()

        var sessionSets = 0
        var sessionReps = 0
        var sessionTonnageKg = 0.0
        var sessionDistanceMeters = 0.0
        var sessionDurationSeconds = 0

        // Collapse compatible slots of the same variant inside one session.
        val variantDeltas = linkedMapOf<ExerciseRecordKey, VariantSessionDelta>()

        for (exercise in session.exercises) {
            val validSets = exercise.sets.filter { it.result.isValid() && it.result.type == exercise.type }
            if (validSets.isEmpty()) continue
            val key = exercise.toExerciseRecordKey()
            val method = exercise.effectiveWeightRecordingMethod()
            val isPerSideSet = exercise.snapshot?.isPerSideSet == true && isPerSideSetAllowed(exercise.type)
            val delta = variantDeltas.getOrPut(key) { VariantSessionDelta(exerciseName = exercise.name) }
            delta.exerciseName = exercise.name

            for (loggedSet in validSets) {
                val volume = calculateSetVolume(
                    result = loggedSet.result,
                    weightRecordingMethod = method,
                    isPerSideSet = isPerSideSet,
                )
                sessionSets += volume.setCount
                delta.sets += volume.setCount
                when (loggedSet.result) {
                    is SetResult.WeightAndReps -> {
                        sessionReps += volume.repetitions
                        sessionTonnageKg += volume.externalTonnageKg
                        delta.reps += volume.repetitions
                        delta.tonnageKg += volume.externalTonnageKg
                    }
                    is SetResult.Reps -> {
                        sessionReps += volume.repetitions
                        delta.reps += volume.repetitions
                    }
                    is SetResult.Duration -> {
                        sessionDurationSeconds += volume.durationSeconds
                        delta.durationSeconds += volume.durationSeconds
                    }
                    is SetResult.Distance -> {
                        sessionDistanceMeters += volume.distanceMeters
                        delta.distanceMeters += volume.distanceMeters
                    }
                }
            }
        }

        if (sessionSets == 0) continue

        val globalEvents = globalTracker.recordSession(
            sessionId = sessionId,
            achievedAtMillis = finishedAt,
            completionDate = completionDate,
            sets = sessionSets,
            reps = sessionReps,
            tonnageKg = sessionTonnageKg,
            distanceMeters = sessionDistanceMeters,
            durationSeconds = sessionDurationSeconds,
        )
        if (globalEvents.isNotEmpty()) {
            eventsBySessionId.getOrPut(sessionId) { mutableListOf() } += globalEvents
        }

        for ((key, delta) in variantDeltas) {
            val state = variantTrackers.getOrPut(key) {
                VariantMilestoneState(
                    exerciseName = delta.exerciseName,
                    tracker = MilestoneTracker(
                        scope = MilestoneScope.Variant(key = key, exerciseName = delta.exerciseName),
                        metrics = relevantMilestoneMetrics(key),
                    ),
                )
            }
            state.exerciseName = delta.exerciseName
            val variantEvents = state.tracker.recordSession(
                sessionId = sessionId,
                achievedAtMillis = finishedAt,
                completionDate = completionDate,
                sets = delta.sets,
                reps = delta.reps,
                tonnageKg = delta.tonnageKg,
                distanceMeters = delta.distanceMeters,
                durationSeconds = delta.durationSeconds,
            )
            if (variantEvents.isNotEmpty()) {
                eventsBySessionId.getOrPut(sessionId) { mutableListOf() } += variantEvents
            }
        }
    }

    return TrainingMilestoneHistory(
        globalMilestones = globalTracker.buildProgressList(),
        variantMilestonesByKey = variantTrackers.mapValues { (_, state) -> state.tracker.buildProgressList() },
        eventsBySessionId = eventsBySessionId,
    )
}

private data class VariantSessionDelta(
    var exerciseName: String,
    var sets: Int = 0,
    var reps: Int = 0,
    var tonnageKg: Double = 0.0,
    var distanceMeters: Double = 0.0,
    var durationSeconds: Int = 0,
)

private class VariantMilestoneState(
    var exerciseName: String,
    val tracker: MilestoneTracker,
)

private class MilestoneTracker(
    private val scope: MilestoneScope,
    private val metrics: List<MilestoneMetric>,
) {
    private var workouts: Int = 0
    private val trainingDays = linkedSetOf<LocalDate>()
    private var sets: Int = 0
    private var reps: Int = 0
    private var tonnageKg: Double = 0.0
    private var distanceMeters: Double = 0.0
    private var durationSeconds: Int = 0

    private val achievedByMetric: Map<MilestoneMetric, MutableList<AchievedMilestone>> =
        metrics.associateWith { mutableListOf() }

    private fun metricValue(metric: MilestoneMetric): Double = when (metric) {
        MilestoneMetric.WORKOUTS -> workouts.toDouble()
        MilestoneMetric.TRAINING_DAYS -> trainingDays.size.toDouble()
        MilestoneMetric.LOGGED_SETS -> sets.toDouble()
        MilestoneMetric.REPS -> reps.toDouble()
        MilestoneMetric.EXTERNAL_TONNAGE_TONNES -> tonnageKg / 1000.0
        MilestoneMetric.DISTANCE_KM -> distanceMeters / 1000.0
        MilestoneMetric.DURATION_HOURS -> durationSeconds / 3600.0
    }

    fun recordSession(
        sessionId: Long,
        achievedAtMillis: Long,
        completionDate: LocalDate,
        sets: Int,
        reps: Int,
        tonnageKg: Double,
        distanceMeters: Double,
        durationSeconds: Int,
    ): List<MilestoneEvent> {
        val before = metrics.associateWith(::metricValue)
        this.workouts += 1
        this.trainingDays.add(completionDate)
        this.sets += sets
        this.reps += reps
        this.tonnageKg += tonnageKg
        this.distanceMeters += distanceMeters
        this.durationSeconds += durationSeconds

        val events = mutableListOf<MilestoneEvent>()
        for (metric in metrics) {
            val prevValue = before.getValue(metric)
            val newValue = metricValue(metric)
            val crossed = milestoneTargetsCrossed(prevValue, newValue, metric.baseScale)
            if (crossed.isEmpty()) continue
            val achievedList = achievedByMetric.getValue(metric)
            val highest = crossed.last()
            for (threshold in crossed) {
                achievedList += AchievedMilestone(
                    metric = metric,
                    threshold = threshold,
                    sessionId = sessionId,
                    achievedAtMillis = achievedAtMillis,
                )
                events += MilestoneEvent(
                    scope = scope,
                    metric = metric,
                    threshold = threshold,
                    sessionId = sessionId,
                    achievedAtMillis = achievedAtMillis,
                    previousTotal = prevValue,
                    newTotal = newValue,
                    isCelebrationCandidate = threshold == highest,
                )
            }
        }
        return events
    }

    fun buildProgressList(): List<MilestoneProgress> = metrics.map { metric ->
        val value = metricValue(metric)
        val achieved = achievedByMetric.getValue(metric).toList()
        MilestoneProgress(
            metric = metric,
            currentValue = value,
            achieved = achieved,
            nextTarget = nextScaleMilestoneAfter(value, metric.baseScale),
            previousTarget = achieved.lastOrNull()?.threshold,
        )
    }
}
