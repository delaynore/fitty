package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PRELIMINARY_PR_EPSILON: Double = 1e-9

internal data class PreliminarySetKey(
    val exerciseId: Long,
    val position: Int,
)

internal data class PreliminarySetRecordEvent(
    val metric: PersonalRecordMetric,
    val status: RecordEventStatus,
    val value: Double,
    val previousValue: Double,
    val previousAchievedAtMillis: Long,
    val exerciseId: Long,
    val setPosition: Int,
    val result: SetResult,
    val weightRecordingMethod: WeightRecordingMethod?,
    val isPerSideSet: Boolean,
    val qualifierWeightKg: Double? = null,
    val qualifierReps: Int? = null,
    val estimatedOneRmKg: Int? = null,
)

internal data class PreliminarySetRecordSummary(
    val events: List<PreliminarySetRecordEvent>,
) {
    val newRecords: List<PreliminarySetRecordEvent>
        get() = events.filter { it.status == RecordEventStatus.NEW_RECORD }

    val matchedRecords: List<PreliminarySetRecordEvent>
        get() = events.filter { it.status == RecordEventStatus.MATCHED }

    val hasNewRecord: Boolean
        get() = events.any { it.status == RecordEventStatus.NEW_RECORD }

    val hasMatchedOnly: Boolean
        get() = events.isNotEmpty() && !hasNewRecord

    val status: RecordEventStatus
        get() = if (hasNewRecord) RecordEventStatus.NEW_RECORD else RecordEventStatus.MATCHED
}

internal fun calculatePreliminarySetRecords(
    activeSession: WorkoutSession,
    completedSessions: List<WorkoutSession>,
    oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
): Map<PreliminarySetKey, PreliminarySetRecordSummary> {
    val eligibleHistory = completedSessions.filter { it.summary.id != activeSession.summary.id }
    if (eligibleHistory.isEmpty()) return emptyMap()

    val prHistory = calculateExercisePersonalRecords(eligibleHistory, oneRmFormula)
    val groupedSets = linkedMapOf<ExerciseRecordKey, MutableList<ActiveCandidateSet>>()

    for (exercise in activeSession.exercises) {
        val validSets = exercise.sets
            .filter { it.result.isValid() && it.result.type == exercise.type }
            .sortedBy { it.position }
        if (validSets.isEmpty()) continue
        val key = exercise.toExerciseRecordKey()
        val bucket = groupedSets.getOrPut(key) { mutableListOf() }
        for (loggedSet in validSets) {
            bucket += ActiveCandidateSet(
                exerciseId = exercise.id,
                setPosition = loggedSet.position,
                result = loggedSet.result,
            )
        }
    }

    val eventsBySet = linkedMapOf<PreliminarySetKey, MutableList<PreliminarySetRecordEvent>>()

    for ((key, sets) in groupedSets) {
        val baseline = prHistory.summariesByKey[key] ?: continue
        val baselineRepMax = baseline.repMaxTable.associateBy { it.repetitions }
        val method = key.weightRecordingMethod ?: WeightRecordingMethod.TOTAL_WEIGHT

        val maxWeightCandidates = mutableListOf<ScoredCandidate>()
        val minAssistanceCandidates = mutableListOf<ScoredCandidate>()
        val oneRmCandidates = mutableListOf<ScoredCandidate>()
        val setTonnageCandidates = mutableListOf<ScoredCandidate>()
        val maxSetRepsCandidates = mutableListOf<ScoredCandidate>()
        val maxSetDurationCandidates = mutableListOf<ScoredCandidate>()
        val maxSetDistanceCandidates = mutableListOf<ScoredCandidate>()
        val repsAtWeightCandidates = linkedMapOf<BigDecimal, MutableList<ScoredCandidate>>()
        val weightAtRepsCandidates = linkedMapOf<Int, MutableList<ScoredCandidate>>()

        for (set in sets) {
            val volume = calculateSetVolume(
                result = set.result,
                weightRecordingMethod = key.weightRecordingMethod,
                isPerSideSet = key.isPerSideSet,
            )
            when (val result = set.result) {
                is SetResult.WeightAndReps -> {
                    val weightKey = canonicalPreliminaryWeightKey(result.weightKg)
                    if (method == WeightRecordingMethod.ASSISTANCE) {
                        minAssistanceCandidates += ScoredCandidate(set, result.weightKg, result.repetitions)
                        repsAtWeightCandidates.getOrPut(weightKey) { mutableListOf() } +=
                            ScoredCandidate(set, result.repetitions.toDouble())
                    } else {
                        maxWeightCandidates += ScoredCandidate(set, result.weightKg, result.repetitions)
                        repsAtWeightCandidates.getOrPut(weightKey) { mutableListOf() } +=
                            ScoredCandidate(set, result.repetitions.toDouble())
                        if (method.supportsOneRmAndRepMax()) {
                            if (result.repetitions <= PERSONAL_RECORD_ONE_RM_MAX_REPS) {
                                val rawOneRm = oneRmFormula.calculateOneRm(result.weightKg, result.repetitions)
                                if (rawOneRm != null) {
                                    val roundedOneRm = rawOneRm.roundToInt()
                                    oneRmCandidates += ScoredCandidate(set, roundedOneRm.toDouble())
                                }
                            }
                            setTonnageCandidates += ScoredCandidate(set, volume.externalTonnageKg)
                            weightAtRepsCandidates.getOrPut(result.repetitions) { mutableListOf() } +=
                                ScoredCandidate(set, result.weightKg)
                        }
                    }
                }
                is SetResult.Reps -> {
                    maxSetRepsCandidates += ScoredCandidate(set, result.repetitions.toDouble())
                }
                is SetResult.Duration -> {
                    maxSetDurationCandidates += ScoredCandidate(set, result.seconds.toDouble())
                }
                is SetResult.Distance -> {
                    maxSetDistanceCandidates += ScoredCandidate(set, result.meters)
                }
            }
        }

        fun evaluate(
            metric: PersonalRecordMetric,
            candidates: List<ScoredCandidate>,
            baselineHolder: RecordHolderSnapshot?,
            lowerIsBetter: Boolean = false,
            isOneRm: Boolean = false,
            qualifierWeightKg: Double? = null,
            qualifierReps: Int? = null,
        ) {
            if (baselineHolder == null || candidates.isEmpty()) return
            val baselineValue = baselineHolder.value
            val best = candidates.fold<ScoredCandidate, ScoredCandidate?>(null) { current, candidate ->
                if (current == null) return@fold candidate
                val cmp = if (isOneRm) {
                    candidate.value.toInt().compareTo(current.value.toInt())
                } else {
                    comparePreliminaryCanonical(candidate.value, current.value, lowerIsBetter)
                }
                when {
                    cmp > 0 -> candidate
                    cmp == 0 && candidate.tieBreakerReps > current.tieBreakerReps -> candidate
                    else -> current
                }
            } ?: return

            val vsBaseline = if (isOneRm) {
                best.value.toInt().compareTo(baselineValue.toInt())
            } else {
                comparePreliminaryCanonical(best.value, baselineValue, lowerIsBetter)
            }

            if (vsBaseline > 0) {
                val targetKey = PreliminarySetKey(best.set.exerciseId, best.set.setPosition)
                eventsBySet.getOrPut(targetKey) { mutableListOf() } += PreliminarySetRecordEvent(
                    metric = metric,
                    status = RecordEventStatus.NEW_RECORD,
                    value = best.value,
                    previousValue = baselineValue,
                    previousAchievedAtMillis = baselineHolder.achievedAtMillis,
                    exerciseId = best.set.exerciseId,
                    setPosition = best.set.setPosition,
                    result = best.set.result,
                    weightRecordingMethod = if (key.type == ExerciseType.WEIGHT_AND_REPS) method else null,
                    isPerSideSet = key.isPerSideSet,
                    qualifierWeightKg = qualifierWeightKg,
                    qualifierReps = qualifierReps,
                    estimatedOneRmKg = if (isOneRm) best.value.toInt() else null,
                )
            } else if (vsBaseline == 0) {
                for (candidate in candidates) {
                    val eq = if (isOneRm) {
                        candidate.value.toInt().compareTo(baselineValue.toInt()) == 0
                    } else {
                        comparePreliminaryCanonical(candidate.value, baselineValue, lowerIsBetter) == 0
                    }
                    if (!eq) continue
                    val targetKey = PreliminarySetKey(candidate.set.exerciseId, candidate.set.setPosition)
                    eventsBySet.getOrPut(targetKey) { mutableListOf() } += PreliminarySetRecordEvent(
                        metric = metric,
                        status = RecordEventStatus.MATCHED,
                        value = candidate.value,
                        previousValue = baselineValue,
                        previousAchievedAtMillis = baselineHolder.achievedAtMillis,
                        exerciseId = candidate.set.exerciseId,
                        setPosition = candidate.set.setPosition,
                        result = candidate.set.result,
                        weightRecordingMethod = if (key.type == ExerciseType.WEIGHT_AND_REPS) method else null,
                        isPerSideSet = key.isPerSideSet,
                        qualifierWeightKg = qualifierWeightKg,
                        qualifierReps = qualifierReps,
                        estimatedOneRmKg = if (isOneRm) candidate.value.toInt() else null,
                    )
                }
            }
        }

        evaluate(PersonalRecordMetric.MAX_WEIGHT, maxWeightCandidates, baseline.maxWeightHolder)
        evaluate(
            metric = PersonalRecordMetric.MIN_ASSISTANCE,
            candidates = minAssistanceCandidates,
            baselineHolder = baseline.minAssistanceHolder,
            lowerIsBetter = true,
        )
        evaluate(
            metric = PersonalRecordMetric.ESTIMATED_ONE_RM,
            candidates = oneRmCandidates,
            baselineHolder = baseline.estimatedOneRmHolder,
            isOneRm = true,
        )
        evaluate(PersonalRecordMetric.MAX_SET_TONNAGE, setTonnageCandidates, baseline.maxSetTonnageHolder)
        evaluate(PersonalRecordMetric.MAX_SET_REPS, maxSetRepsCandidates, baseline.maxSetRepsHolder)
        evaluate(PersonalRecordMetric.MAX_SET_DURATION, maxSetDurationCandidates, baseline.maxSetDurationHolder)
        evaluate(PersonalRecordMetric.MAX_SET_DISTANCE, maxSetDistanceCandidates, baseline.maxSetDistanceHolder)

        for ((weightKey, candidates) in repsAtWeightCandidates) {
            evaluate(
                metric = PersonalRecordMetric.MAX_REPS_AT_WEIGHT,
                candidates = candidates,
                baselineHolder = baseline.maxRepsAtWeight[weightKey],
                qualifierWeightKg = weightKey.toDouble(),
            )
        }

        for ((reps, candidates) in weightAtRepsCandidates) {
            val repMax = baselineRepMax[reps] ?: continue
            val holder = RecordHolderSnapshot(
                value = repMax.weightKg,
                sessionId = repMax.sessionId,
                achievedAtMillis = repMax.achievedAtMillis,
                setId = repMax.setId,
                exerciseId = repMax.exerciseId,
                setPosition = repMax.setPosition,
            )
            evaluate(
                metric = PersonalRecordMetric.MAX_WEIGHT_AT_REPS,
                candidates = candidates,
                baselineHolder = holder,
                qualifierReps = reps,
            )
        }
    }

    return eventsBySet.mapValues { (_, events) ->
        PreliminarySetRecordSummary(
            events = events.sortedWith(
                compareBy<PreliminarySetRecordEvent> {
                    if (it.status == RecordEventStatus.NEW_RECORD) 0 else 1
                }.thenBy { metricDisplayPriority(it.metric) },
            ),
        )
    }
}

private data class ActiveCandidateSet(
    val exerciseId: Long,
    val setPosition: Int,
    val result: SetResult,
)

private data class ScoredCandidate(
    val set: ActiveCandidateSet,
    val value: Double,
    val tieBreakerReps: Int = 0,
)

private fun metricDisplayPriority(metric: PersonalRecordMetric): Int = when (metric) {
    PersonalRecordMetric.MAX_WEIGHT -> 0
    PersonalRecordMetric.MIN_ASSISTANCE -> 1
    PersonalRecordMetric.MAX_SET_REPS -> 2
    PersonalRecordMetric.MAX_SET_DURATION -> 3
    PersonalRecordMetric.MAX_SET_DISTANCE -> 4
    PersonalRecordMetric.ESTIMATED_ONE_RM -> 5
    PersonalRecordMetric.MAX_SET_TONNAGE -> 6
    PersonalRecordMetric.MAX_WEIGHT_AT_REPS -> 7
    PersonalRecordMetric.MAX_REPS_AT_WEIGHT -> 8
    PersonalRecordMetric.SESSION_VOLUME -> 9
}

private fun canonicalPreliminaryWeightKey(weightKg: Double): BigDecimal {
    val bd = BigDecimal.valueOf(weightKg).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros()
    return if (bd.compareTo(BigDecimal.ZERO) == 0) BigDecimal.ZERO else bd
}

private fun comparePreliminaryCanonical(
    current: Double,
    best: Double,
    lowerIsBetter: Boolean = false,
): Int = when {
    abs(current - best) <= PRELIMINARY_PR_EPSILON -> 0
    lowerIsBetter -> if (current < best) 1 else -1
    else -> if (current > best) 1 else -1
}
