package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val PERSONAL_RECORD_ONE_RM_MAX_REPS: Int = COMPARISON_ONE_RM_MAX_REPS
private const val PR_EPSILON: Double = 1e-9

internal enum class PersonalRecordMetric {
    MAX_WEIGHT,
    MIN_ASSISTANCE,
    ESTIMATED_ONE_RM,
    MAX_REPS_AT_WEIGHT,
    MAX_SET_TONNAGE,
    MAX_WEIGHT_AT_REPS,
    MAX_SET_REPS,
    MAX_SET_DURATION,
    MAX_SET_DISTANCE,
    SESSION_VOLUME,
}

internal enum class RecordEventStatus {
    NEW_RECORD,
    MATCHED,
}

internal data class ExerciseRecordKey(
    val catalogExerciseId: String?,
    val effectiveVariantId: String?,
    val normalizedLegacyName: String?,
    val type: ExerciseType,
    val weightRecordingMethod: WeightRecordingMethod?,
    val isPerSideSet: Boolean,
    val machineStartingResistanceMode: MachineStartingResistanceMode,
)

internal data class ExerciseRecordQuery(
    val catalogExerciseId: String,
    val catalogVariantId: String,
    val type: ExerciseType,
    val weightRecordingMethod: WeightRecordingMethod?,
    val isPerSideSet: Boolean = false,
    val machineStartingResistanceMode: MachineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
) {
    fun toKey(): ExerciseRecordKey = ExerciseRecordKey(
        catalogExerciseId = catalogExerciseId,
        effectiveVariantId = resolveEffectiveVariantId(catalogExerciseId, catalogVariantId),
        normalizedLegacyName = null,
        type = type,
        weightRecordingMethod = weightRecordingMethod,
        isPerSideSet = isPerSideSet,
        machineStartingResistanceMode = machineStartingResistanceMode,
    )
}

internal data class ExerciseRecordEvent(
    val key: ExerciseRecordKey,
    val metric: PersonalRecordMetric,
    val status: RecordEventStatus,
    val value: Double,
    val previousValue: Double?,
    val sessionId: Long,
    val achievedAtMillis: Long,
    val previousSessionId: Long?,
    val setId: Long? = null,
    val exerciseId: Long? = null,
    val setPosition: Int? = null,
    val result: SetResult? = null,
    val qualifierWeightKg: Double? = null,
    val qualifierReps: Int? = null,
    val estimatedOneRmKg: Int? = null,
)

internal data class ExerciseSessionRecords(
    val key: ExerciseRecordKey,
    val sessionId: Long,
    val finishedAtMillis: Long,
    val exerciseName: String,
    val setCount: Int,
    val sessionVolume: Double,
    val events: List<ExerciseRecordEvent>,
) {
    val newRecords: List<ExerciseRecordEvent>
        get() = events.filter { it.status == RecordEventStatus.NEW_RECORD }

    val matchedRecords: List<ExerciseRecordEvent>
        get() = events.filter { it.status == RecordEventStatus.MATCHED }
}

internal data class RepMaxEntry(
    val repetitions: Int,
    val weightKg: Double,
    val sessionId: Long,
    val achievedAtMillis: Long,
    val setId: Long,
    val exerciseId: Long,
    val setPosition: Int,
    val estimatedOneRmKg: Int?,
    val heldMetricKinds: Set<PersonalRecordMetric>,
)

internal data class RecordHolderSnapshot(
    val value: Double,
    val sessionId: Long,
    val achievedAtMillis: Long,
    val setId: Long? = null,
    val exerciseId: Long? = null,
    val setPosition: Int? = null,
    val result: SetResult? = null,
)

internal data class ExerciseVariantRecordSummary(
    val key: ExerciseRecordKey,
    val exerciseName: String,
    val sessionCount: Int,
    val maxWeightKg: Double?,
    val maxWeightHolder: RecordHolderSnapshot?,
    val minAssistanceKg: Double?,
    val minAssistanceHolder: RecordHolderSnapshot?,
    val estimatedOneRmKg: Int?,
    val estimatedOneRmHolder: RecordHolderSnapshot?,
    val maxSetTonnageKg: Double?,
    val maxSetTonnageHolder: RecordHolderSnapshot?,
    val maxSetReps: Int?,
    val maxSetRepsHolder: RecordHolderSnapshot?,
    val maxSetDurationSeconds: Int?,
    val maxSetDurationHolder: RecordHolderSnapshot?,
    val maxSetDistanceMeters: Double?,
    val maxSetDistanceHolder: RecordHolderSnapshot?,
    val bestSessionVolume: Double?,
    val bestSessionVolumeHolder: RecordHolderSnapshot?,
    val maxRepsAtWeight: Map<BigDecimal, RecordHolderSnapshot>,
    val repMaxTable: List<RepMaxEntry>,
) {
    val supportsRepMaxTable: Boolean
        get() = key.type == ExerciseType.WEIGHT_AND_REPS && key.weightRecordingMethod.supportsOneRmAndRepMax()
}

internal data class ExercisePersonalRecordHistory(
    val bySessionId: Map<Long, List<ExerciseSessionRecords>>,
    val summariesByKey: Map<ExerciseRecordKey, ExerciseVariantRecordSummary>,
    val oneRmFormula: OneRmFormula,
) {
    fun sessionRecords(sessionId: Long): List<ExerciseSessionRecords> =
        bySessionId[sessionId].orEmpty()

    fun variantSummary(query: ExerciseRecordQuery): ExerciseVariantRecordSummary? =
        summariesByKey[query.toKey()]
}

internal fun WeightRecordingMethod?.supportsOneRmAndRepMax(): Boolean =
    this == WeightRecordingMethod.TOTAL_WEIGHT ||
        this == WeightRecordingMethod.WEIGHT_PER_IMPLEMENT ||
        this == WeightRecordingMethod.MACHINE_LOAD

internal fun WorkoutExercise.toExerciseRecordKey(): ExerciseRecordKey = ExerciseRecordKey(
    catalogExerciseId = catalogExerciseId,
    effectiveVariantId = effectiveVariantId(),
    normalizedLegacyName = normalizedNameForMatch(),
    type = type,
    weightRecordingMethod = effectiveWeightRecordingMethod(),
    isPerSideSet = snapshot?.isPerSideSet ?: false,
    machineStartingResistanceMode =
        snapshot?.machineStartingResistanceMode ?: MachineStartingResistanceMode.FULL_WEIGHT,
)

internal fun calculateExercisePersonalRecords(
    completedSessions: List<WorkoutSession>,
    oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
): ExercisePersonalRecordHistory {
    val chronological = completedSessions
        .asSequence()
        .filter { session ->
            session.summary.finishedAtMillis != null &&
                session.exercises.any { ex -> ex.sets.any { set -> set.result.isValid() } }
        }
        .sortedWith(
            compareBy<WorkoutSession> { it.summary.finishedAtMillis!! }
                .thenBy { it.summary.id },
        )
        .toList()

    val trackers = linkedMapOf<ExerciseRecordKey, VariantRecordTracker>()
    val bySessionId = linkedMapOf<Long, MutableList<ExerciseSessionRecords>>()

    for (session in chronological) {
        val finishedAt = session.summary.finishedAtMillis!!
        val sessionId = session.summary.id

        // Collapse compatible slots of the same variant within one workout session.
        val groupedByKey = linkedMapOf<ExerciseRecordKey, MutableList<CandidateSet>>()
        val namesByKey = mutableMapOf<ExerciseRecordKey, String>()
        for (exercise in session.exercises) {
            val validSets = exercise.sets
                .filter { it.result.isValid() && it.result.type == exercise.type }
                .sortedBy { it.position }
            if (validSets.isEmpty()) continue
            val key = exercise.toExerciseRecordKey()
            namesByKey[key] = exercise.name
            val bucket = groupedByKey.getOrPut(key) { mutableListOf() }
            for (loggedSet in validSets) {
                bucket += CandidateSet(
                    sessionId = sessionId,
                    achievedAtMillis = finishedAt,
                    exerciseId = exercise.id,
                    setId = loggedSet.id,
                    setPosition = loggedSet.position,
                    result = loggedSet.result,
                )
            }
        }

        for ((key, sets) in groupedByKey) {
            val tracker = trackers.getOrPut(key) {
                VariantRecordTracker(key = key, exerciseName = namesByKey[key].orEmpty())
            }
            tracker.exerciseName = namesByKey[key].orEmpty()
            val sessionRecords = tracker.processSession(
                sessionId = sessionId,
                finishedAtMillis = finishedAt,
                sets = sets,
                oneRmFormula = oneRmFormula,
            )
            bySessionId.getOrPut(sessionId) { mutableListOf() } += sessionRecords
        }
    }

    val summaries = trackers.mapValues { (_, tracker) -> tracker.buildSummary(oneRmFormula) }
    return ExercisePersonalRecordHistory(
        bySessionId = bySessionId,
        summariesByKey = summaries,
        oneRmFormula = oneRmFormula,
    )
}

internal fun resolveExerciseVariantRecordSummary(
    completedSessions: List<WorkoutSession>,
    target: ExerciseRecordQuery,
    oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
): ExerciseVariantRecordSummary? =
    calculateExercisePersonalRecords(completedSessions, oneRmFormula).variantSummary(target)

private data class CandidateSet(
    val sessionId: Long,
    val achievedAtMillis: Long,
    val exerciseId: Long,
    val setId: Long,
    val setPosition: Int,
    val result: SetResult,
)

private data class SetIdentity(
    val sessionId: Long,
    val exerciseId: Long,
    val setId: Long,
    val setPosition: Int,
) {
    companion object {
        fun from(holder: RecordHolderSnapshot): SetIdentity? {
            val exerciseId = holder.exerciseId ?: return null
            val position = holder.setPosition ?: return null
            return SetIdentity(
                sessionId = holder.sessionId,
                exerciseId = exerciseId,
                setId = holder.setId ?: 0L,
                setPosition = position,
            )
        }
    }
}

private class MetricBest(
    val value: Double,
    val snapshot: RecordHolderSnapshot,
    val tieBreakerReps: Int = 0,
)

private class VariantRecordTracker(
    val key: ExerciseRecordKey,
    var exerciseName: String,
) {
    private var sessionCount: Int = 0
    private var maxWeight: MetricBest? = null
    private var minAssistance: MetricBest? = null
    private var estimatedOneRm: MetricBest? = null
    private var maxSetTonnage: MetricBest? = null
    private var maxSetReps: MetricBest? = null
    private var maxSetDuration: MetricBest? = null
    private var maxSetDistance: MetricBest? = null
    private var bestSessionVolume: MetricBest? = null
    private val maxRepsAtWeight = linkedMapOf<BigDecimal, MetricBest>()
    private val maxWeightAtReps = linkedMapOf<Int, MetricBest>()

    fun processSession(
        sessionId: Long,
        finishedAtMillis: Long,
        sets: List<CandidateSet>,
        oneRmFormula: OneRmFormula,
    ): ExerciseSessionRecords {
        val isFirstSession = sessionCount == 0
        sessionCount += 1
        val events = mutableListOf<ExerciseRecordEvent>()

        var sessionVolume = 0.0
        var sessionMaxWeight: MetricBest? = null
        var sessionMinAssistance: MetricBest? = null
        var sessionOneRm: MetricBest? = null
        var sessionMaxSetTonnage: MetricBest? = null
        var sessionMaxSetReps: MetricBest? = null
        var sessionMaxSetDuration: MetricBest? = null
        var sessionMaxSetDistance: MetricBest? = null
        val sessionMaxRepsAtWeight = linkedMapOf<BigDecimal, MetricBest>()
        val sessionMaxWeightAtReps = linkedMapOf<Int, MetricBest>()

        for (set in sets) {
            val extracted = extractSetMetrics(
                result = set.result,
                key = key,
                oneRmFormula = oneRmFormula,
            )
            sessionVolume += extracted.sessionVolumeDelta
            extracted.minAssistanceKg?.let { weightKg ->
                sessionMinAssistance = pickBest(
                    current = sessionMinAssistance,
                    candidate = MetricBest(weightKg, set.toSnapshot(weightKg), extracted.tieBreakerReps),
                    lowerIsBetter = true,
                )
            }
            extracted.maxWeightKg?.let { weightKg ->
                sessionMaxWeight = pickBest(
                    current = sessionMaxWeight,
                    candidate = MetricBest(weightKg, set.toSnapshot(weightKg), extracted.tieBreakerReps),
                )
            }
            extracted.repsAtWeight?.let { (weightKey, reps) ->
                sessionMaxRepsAtWeight[weightKey] = pickBest(
                    current = sessionMaxRepsAtWeight[weightKey],
                    candidate = MetricBest(reps.toDouble(), set.toSnapshot(reps.toDouble())),
                )
            }
            extracted.estimatedOneRmKg?.let { roundedOneRm ->
                sessionOneRm = pickBest(
                    current = sessionOneRm,
                    candidate = MetricBest(
                        value = roundedOneRm.toDouble(),
                        snapshot = set.toSnapshot(roundedOneRm.toDouble()),
                    ),
                )
            }
            extracted.setTonnageKg?.let { tonnageKg ->
                sessionMaxSetTonnage = pickBest(
                    current = sessionMaxSetTonnage,
                    candidate = MetricBest(
                        value = tonnageKg,
                        snapshot = set.toSnapshot(tonnageKg),
                    ),
                )
            }
            extracted.weightAtReps?.let { (reps, weightKg) ->
                sessionMaxWeightAtReps[reps] = pickBest(
                    current = sessionMaxWeightAtReps[reps],
                    candidate = MetricBest(weightKg, set.toSnapshot(weightKg)),
                )
            }
            extracted.maxSetReps?.let { reps ->
                sessionMaxSetReps = pickBest(
                    current = sessionMaxSetReps,
                    candidate = MetricBest(
                        value = reps.toDouble(),
                        snapshot = set.toSnapshot(reps.toDouble()),
                    ),
                )
            }
            extracted.maxSetDurationSeconds?.let { seconds ->
                sessionMaxSetDuration = pickBest(
                    current = sessionMaxSetDuration,
                    candidate = MetricBest(
                        value = seconds.toDouble(),
                        snapshot = set.toSnapshot(seconds.toDouble()),
                    ),
                )
            }
            extracted.maxSetDistanceMeters?.let { meters ->
                sessionMaxSetDistance = pickBest(
                    current = sessionMaxSetDistance,
                    candidate = MetricBest(
                        value = meters,
                        snapshot = set.toSnapshot(meters),
                    ),
                )
            }
        }

        fun evaluateMetric(
            metric: PersonalRecordMetric,
            currentBest: MetricBest?,
            candidate: MetricBest?,
            lowerIsBetter: Boolean = false,
            qualifierWeightKg: Double? = null,
            qualifierReps: Int? = null,
            isOneRm: Boolean = false,
        ): MetricBest? {
            if (candidate == null) return currentBest
            if (currentBest == null) return candidate
            val cmp = if (isOneRm) {
                candidate.value.toInt().compareTo(currentBest.value.toInt())
            } else {
                compareCanonical(candidate.value, currentBest.value, lowerIsBetter)
            }
            if (!isFirstSession) {
                when {
                    cmp > 0 -> events += candidate.toEvent(
                        key = key,
                        metric = metric,
                        status = RecordEventStatus.NEW_RECORD,
                        previous = currentBest,
                        qualifierWeightKg = qualifierWeightKg,
                        qualifierReps = qualifierReps,
                        estimatedOneRmKg = if (isOneRm) candidate.value.toInt() else null,
                    )
                    cmp == 0 -> events += candidate.toEvent(
                        key = key,
                        metric = metric,
                        status = RecordEventStatus.MATCHED,
                        previous = currentBest,
                        qualifierWeightKg = qualifierWeightKg,
                        qualifierReps = qualifierReps,
                        estimatedOneRmKg = if (isOneRm) candidate.value.toInt() else null,
                    )
                }
            }
            return if (cmp > 0) candidate else currentBest
        }

        maxWeight = evaluateMetric(PersonalRecordMetric.MAX_WEIGHT, maxWeight, sessionMaxWeight)
        minAssistance = evaluateMetric(
            PersonalRecordMetric.MIN_ASSISTANCE,
            minAssistance,
            sessionMinAssistance,
            lowerIsBetter = true,
        )
        estimatedOneRm = evaluateMetric(
            PersonalRecordMetric.ESTIMATED_ONE_RM,
            estimatedOneRm,
            sessionOneRm,
            isOneRm = true,
        )
        maxSetTonnage = evaluateMetric(
            PersonalRecordMetric.MAX_SET_TONNAGE,
            maxSetTonnage,
            sessionMaxSetTonnage,
        )
        maxSetReps = evaluateMetric(PersonalRecordMetric.MAX_SET_REPS, maxSetReps, sessionMaxSetReps)
        maxSetDuration = evaluateMetric(
            PersonalRecordMetric.MAX_SET_DURATION,
            maxSetDuration,
            sessionMaxSetDuration,
        )
        maxSetDistance = evaluateMetric(
            PersonalRecordMetric.MAX_SET_DISTANCE,
            maxSetDistance,
            sessionMaxSetDistance,
        )

        for ((weightKey, candidate) in sessionMaxRepsAtWeight) {
            val updated = evaluateMetric(
                metric = PersonalRecordMetric.MAX_REPS_AT_WEIGHT,
                currentBest = maxRepsAtWeight[weightKey],
                candidate = candidate,
                qualifierWeightKg = weightKey.toDouble(),
            )
            if (updated != null) {
                maxRepsAtWeight[weightKey] = updated
            }
        }

        for ((reps, candidate) in sessionMaxWeightAtReps) {
            val updated = evaluateMetric(
                metric = PersonalRecordMetric.MAX_WEIGHT_AT_REPS,
                currentBest = maxWeightAtReps[reps],
                candidate = candidate,
                qualifierReps = reps,
            )
            if (updated != null) {
                maxWeightAtReps[reps] = updated
            }
        }

        val sessionVolumeCandidate = MetricBest(
            value = sessionVolume,
            snapshot = RecordHolderSnapshot(
                value = sessionVolume,
                sessionId = sessionId,
                achievedAtMillis = finishedAtMillis,
            ),
        )
        bestSessionVolume = evaluateMetric(
            PersonalRecordMetric.SESSION_VOLUME,
            bestSessionVolume,
            sessionVolumeCandidate,
        )

        return ExerciseSessionRecords(
            key = key,
            sessionId = sessionId,
            finishedAtMillis = finishedAtMillis,
            exerciseName = exerciseName,
            setCount = sets.size,
            sessionVolume = sessionVolume,
            events = events,
        )
    }

    fun buildSummary(oneRmFormula: OneRmFormula): ExerciseVariantRecordSummary {
        val maxWeightId = maxWeight?.snapshot?.let(SetIdentity::from)
        val oneRmId = estimatedOneRm?.snapshot?.let(SetIdentity::from)
        val setTonnageId = maxSetTonnage?.snapshot?.let(SetIdentity::from)

        val repMaxTable = maxWeightAtReps.entries
            .sortedBy { it.key }
            .map { (reps, best) ->
                val snapshot = best.snapshot
                val rowId = SetIdentity.from(snapshot)
                val held = linkedSetOf(PersonalRecordMetric.MAX_WEIGHT_AT_REPS)
                if (rowId != null) {
                    if (rowId == maxWeightId) held += PersonalRecordMetric.MAX_WEIGHT
                    if (rowId == oneRmId) held += PersonalRecordMetric.ESTIMATED_ONE_RM
                    if (rowId == setTonnageId) held += PersonalRecordMetric.MAX_SET_TONNAGE
                    val weightKey = canonicalWeightKey(best.value)
                    if (rowId == maxRepsAtWeight[weightKey]?.snapshot?.let(SetIdentity::from)) {
                        held += PersonalRecordMetric.MAX_REPS_AT_WEIGHT
                    }
                }
                val rowOneRm = if (reps <= PERSONAL_RECORD_ONE_RM_MAX_REPS) {
                    oneRmFormula.calculateOneRm(best.value, reps)?.roundToInt()
                } else {
                    null
                }
                RepMaxEntry(
                    repetitions = reps,
                    weightKg = best.value,
                    sessionId = snapshot.sessionId,
                    achievedAtMillis = snapshot.achievedAtMillis,
                    setId = snapshot.setId ?: 0L,
                    exerciseId = snapshot.exerciseId ?: 0L,
                    setPosition = snapshot.setPosition ?: 0,
                    estimatedOneRmKg = rowOneRm,
                    heldMetricKinds = held,
                )
            }

        return ExerciseVariantRecordSummary(
            key = key,
            exerciseName = exerciseName,
            sessionCount = sessionCount,
            maxWeightKg = maxWeight?.value,
            maxWeightHolder = maxWeight?.snapshot,
            minAssistanceKg = minAssistance?.value,
            minAssistanceHolder = minAssistance?.snapshot,
            estimatedOneRmKg = estimatedOneRm?.value?.toInt(),
            estimatedOneRmHolder = estimatedOneRm?.snapshot,
            maxSetTonnageKg = maxSetTonnage?.value,
            maxSetTonnageHolder = maxSetTonnage?.snapshot,
            maxSetReps = maxSetReps?.value?.toInt(),
            maxSetRepsHolder = maxSetReps?.snapshot,
            maxSetDurationSeconds = maxSetDuration?.value?.toInt(),
            maxSetDurationHolder = maxSetDuration?.snapshot,
            maxSetDistanceMeters = maxSetDistance?.value,
            maxSetDistanceHolder = maxSetDistance?.snapshot,
            bestSessionVolume = bestSessionVolume?.value,
            bestSessionVolumeHolder = bestSessionVolume?.snapshot,
            maxRepsAtWeight = maxRepsAtWeight.mapValues { it.value.snapshot },
            repMaxTable = repMaxTable,
        )
    }

    private fun pickBest(
        current: MetricBest?,
        candidate: MetricBest,
        lowerIsBetter: Boolean = false,
    ): MetricBest {
        if (current == null) return candidate
        val cmp = compareCanonical(candidate.value, current.value, lowerIsBetter)
        return when {
            cmp > 0 -> candidate
            cmp == 0 && candidate.tieBreakerReps > current.tieBreakerReps -> candidate
            else -> current
        }
    }

    private fun CandidateSet.toSnapshot(value: Double): RecordHolderSnapshot =
        RecordHolderSnapshot(
            value = value,
            sessionId = sessionId,
            achievedAtMillis = achievedAtMillis,
            setId = setId,
            exerciseId = exerciseId,
            setPosition = setPosition,
            result = result,
        )

    private fun MetricBest.toEvent(
        key: ExerciseRecordKey,
        metric: PersonalRecordMetric,
        status: RecordEventStatus,
        previous: MetricBest,
        qualifierWeightKg: Double? = null,
        qualifierReps: Int? = null,
        estimatedOneRmKg: Int? = null,
    ): ExerciseRecordEvent = ExerciseRecordEvent(
        key = key,
        metric = metric,
        status = status,
        value = value,
        previousValue = previous.value,
        sessionId = snapshot.sessionId,
        achievedAtMillis = snapshot.achievedAtMillis,
        previousSessionId = previous.snapshot.sessionId,
        setId = snapshot.setId,
        exerciseId = snapshot.exerciseId,
        setPosition = snapshot.setPosition,
        result = snapshot.result,
        qualifierWeightKg = qualifierWeightKg,
        qualifierReps = qualifierReps,
        estimatedOneRmKg = estimatedOneRmKg,
    )
}

internal data class ExtractedSetMetrics(
    val sessionVolumeDelta: Double,
    val maxWeightKg: Double? = null,
    val minAssistanceKg: Double? = null,
    val tieBreakerReps: Int = 0,
    val estimatedOneRmKg: Int? = null,
    val setTonnageKg: Double? = null,
    val maxSetReps: Int? = null,
    val maxSetDurationSeconds: Int? = null,
    val maxSetDistanceMeters: Double? = null,
    val repsAtWeight: Pair<BigDecimal, Int>? = null,
    val weightAtReps: Pair<Int, Double>? = null,
)

internal fun extractSetMetrics(
    result: SetResult,
    key: ExerciseRecordKey,
    oneRmFormula: OneRmFormula,
): ExtractedSetMetrics {
    val volume = calculateSetVolume(
        result = result,
        weightRecordingMethod = key.weightRecordingMethod,
        isPerSideSet = key.isPerSideSet,
    )
    return when (result) {
        is SetResult.WeightAndReps -> {
            val method = key.weightRecordingMethod ?: WeightRecordingMethod.TOTAL_WEIGHT
            val weightKey = canonicalWeightKey(result.weightKg)
            if (method == WeightRecordingMethod.ASSISTANCE) {
                ExtractedSetMetrics(
                    sessionVolumeDelta = volume.repetitions.toDouble(),
                    minAssistanceKg = result.weightKg,
                    tieBreakerReps = result.repetitions,
                    repsAtWeight = weightKey to result.repetitions,
                )
            } else {
                val supportsOneRm = method.supportsOneRmAndRepMax()
                val roundedOneRm = if (supportsOneRm && result.repetitions <= PERSONAL_RECORD_ONE_RM_MAX_REPS) {
                    oneRmFormula.calculateOneRm(result.weightKg, result.repetitions)?.roundToInt()
                } else {
                    null
                }
                ExtractedSetMetrics(
                    sessionVolumeDelta = volume.externalTonnageKg,
                    maxWeightKg = result.weightKg,
                    tieBreakerReps = result.repetitions,
                    estimatedOneRmKg = roundedOneRm,
                    setTonnageKg = if (supportsOneRm) volume.externalTonnageKg else null,
                    repsAtWeight = weightKey to result.repetitions,
                    weightAtReps = if (supportsOneRm) result.repetitions to result.weightKg else null,
                )
            }
        }
        is SetResult.Reps -> ExtractedSetMetrics(
            sessionVolumeDelta = volume.repetitions.toDouble(),
            maxSetReps = result.repetitions,
        )
        is SetResult.Duration -> ExtractedSetMetrics(
            sessionVolumeDelta = volume.durationSeconds.toDouble(),
            maxSetDurationSeconds = result.seconds,
        )
        is SetResult.Distance -> ExtractedSetMetrics(
            sessionVolumeDelta = volume.distanceMeters,
            maxSetDistanceMeters = result.meters,
        )
    }
}

internal fun canonicalWeightKey(weightKg: Double): BigDecimal {
    val bd = BigDecimal.valueOf(weightKg).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros()
    return if (bd.compareTo(BigDecimal.ZERO) == 0) BigDecimal.ZERO else bd
}

internal fun compareCanonical(
    current: Double,
    best: Double,
    lowerIsBetter: Boolean = false,
): Int = when {
    abs(current - best) <= PR_EPSILON -> 0
    lowerIsBetter -> if (current < best) 1 else -1
    else -> if (current > best) 1 else -1
}
