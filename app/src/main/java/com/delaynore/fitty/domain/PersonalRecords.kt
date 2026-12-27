package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal enum class ExercisePrMetric {
    MAX_WEIGHT,
    MAX_ESTIMATED_LOAD_PER_REP,
    ESTIMATED_ONE_RM,
    REPS_AT_WEIGHT,
    SET_TONNAGE,
    MAX_WEIGHT_FOR_REPS,
    SESSION_EXTERNAL_TONNAGE,
    MAX_REPS,
    SESSION_TOTAL_REPS,
    MAX_DURATION_SECONDS,
    SESSION_TOTAL_DURATION_SECONDS,
    MAX_DISTANCE_METERS,
    SESSION_TOTAL_DISTANCE_METERS,
}

internal enum class RecordStatus {
    BASELINE,
    PERSONAL_RECORD,
    REPEAT,
}

internal data class ExercisePrEvent(
    val sessionId: Long,
    val finishedAtMillis: Long,
    val metric: ExercisePrMetric,
    val status: RecordStatus,
    val value: Double,
    val previousBestValue: Double? = null,
    val setId: Long? = null,
    val setResult: SetResult? = null,
    val qualifierWeightKg: Double? = null,
    val qualifierReps: Int? = null,
    val isDueToBodyWeightIncrease: Boolean = false,
)

internal data class RepMaxRecord(
    val reps: Int,
    val weightKg: Double,
    val sessionId: Long,
    val finishedAtMillis: Long,
    val setId: Long,
    val sharedMetrics: Set<ExercisePrMetric> = emptySet(),
)

internal data class ExerciseVariantPrSummary(
    val type: ExerciseType,
    val weightRecordingMethod: WeightRecordingMethod?,
    val isPerSideSet: Boolean,
    val machineStartingResistanceMode: MachineStartingResistanceMode,
    val hasComparableHistory: Boolean,
    val repMaxTable: List<RepMaxRecord>,
    val currentRecords: Map<ExercisePrMetric, ExercisePrEvent>,
    val currentRepsAtWeight: Map<Long, ExercisePrEvent>,
    val events: List<ExercisePrEvent>,
    val sessionEvents: Map<Long, List<ExercisePrEvent>>,
) {
    fun currentRepsAtWeightKg(weightKg: Double): ExercisePrEvent? =
        currentRepsAtWeight[canonicalWeightKey(weightKg)]
}

internal fun canonicalWeightKey(weightKg: Double): Long = (weightKg * 10_000.0).roundToLong()

internal fun supportsFullWeightedPrs(
    type: ExerciseType,
    weightRecordingMethod: WeightRecordingMethod?,
): Boolean = type == ExerciseType.WEIGHT_AND_REPS && (
    weightRecordingMethod == WeightRecordingMethod.TOTAL_WEIGHT ||
        weightRecordingMethod == WeightRecordingMethod.WEIGHT_PER_IMPLEMENT ||
        weightRecordingMethod == WeightRecordingMethod.MACHINE_LOAD
    )

internal fun calculateExerciseVariantPrs(
    completed: List<WorkoutSession>,
    target: WorkoutExercise,
    oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
    measurements: List<BodyMeasurementEntry> = emptyList(),
): ExerciseVariantPrSummary {
    val targetType = target.type
    val targetMethod = target.effectiveWeightRecordingMethod()
    val targetIsPerSide = target.snapshot?.isPerSideSet ?: false
    val targetResistanceMode =
        target.snapshot?.machineStartingResistanceMode ?: MachineStartingResistanceMode.FULL_WEIGHT
    val targetNormalizedName = target.normalizedNameForMatch()

    val sessionsWithSets = completed
        .asSequence()
        .filter { it.summary.finishedAtMillis != null }
        .sortedWith(
            compareBy<WorkoutSession> { it.summary.finishedAtMillis!! }
                .thenBy { it.summary.id },
        )
        .mapNotNull { session ->
            val matchingExercises = session.exercises.filter {
                it.matchesExerciseHistoryFor(target, targetNormalizedName)
            }
            val matchingSets = matchingExercises.flatMap { it.sets }.filter { it.result.isValid() }
            val bodyWeight = session.bodyWeightKg(measurements)
            val fullBodyWeightSets = matchingExercises
                .filter { it.snapshot?.bodyWeightParticipation == BodyWeightParticipation.FULL }
                .flatMap { it.sets }
                .filter { it.result.isValid() }
            if (matchingSets.isEmpty()) null
            else SessionSets(
                sessionId = session.summary.id,
                finishedAtMillis = session.summary.finishedAtMillis!!,
                sets = matchingSets,
                bodyWeightKg = bodyWeight,
                fullBodyWeightSets = fullBodyWeightSets,
            )
        }
        .toList()

    if (sessionsWithSets.isEmpty()) {
        return ExerciseVariantPrSummary(
            type = targetType,
            weightRecordingMethod = targetMethod,
            isPerSideSet = targetIsPerSide,
            machineStartingResistanceMode = targetResistanceMode,
            hasComparableHistory = false,
            repMaxTable = emptyList(),
            currentRecords = emptyMap(),
            currentRepsAtWeight = emptyMap(),
            events = emptyList(),
            sessionEvents = emptyMap(),
        )
    }

    val isFullWeighted = supportsFullWeightedPrs(targetType, targetMethod)
    val isAssistance = targetType == ExerciseType.WEIGHT_AND_REPS &&
        targetMethod == WeightRecordingMethod.ASSISTANCE

    val bestSingle = mutableMapOf<ExercisePrMetric, ExercisePrEvent>()
    val bestRepsAtWeight = mutableMapOf<Long, ExercisePrEvent>()
    val bestWeightForReps = mutableMapOf<Int, ExercisePrEvent>()
    val allEvents = mutableListOf<ExercisePrEvent>()
    val eventsBySession = linkedMapOf<Long, MutableList<ExercisePrEvent>>()
    var bodyWeightAtEstimatedRecord: Double? = null

    fun recordEvent(event: ExercisePrEvent) {
        if (event.status == RecordStatus.BASELINE) return
        allEvents.add(event)
        eventsBySession.getOrPut(event.sessionId) { mutableListOf() }.add(event)
    }

    fun evaluateSingleMetric(
        sessionId: Long,
        finishedAtMillis: Long,
        metric: ExercisePrMetric,
        candidateValue: Double,
        setId: Long?,
        setResult: SetResult?,
        lowerIsBetter: Boolean = false,
    ): ExercisePrEvent {
        val current = bestSingle[metric]
        if (current == null) {
            return ExercisePrEvent(
                sessionId = sessionId,
                finishedAtMillis = finishedAtMillis,
                metric = metric,
                status = RecordStatus.BASELINE,
                value = candidateValue,
                setId = setId,
                setResult = setResult,
            )
        }
        val diff = if (lowerIsBetter) current.value - candidateValue else candidateValue - current.value
        val status = when {
            diff > PR_EPSILON -> RecordStatus.PERSONAL_RECORD
            abs(diff) <= PR_EPSILON -> RecordStatus.REPEAT
            else -> return ExercisePrEvent(
                sessionId = sessionId,
                finishedAtMillis = finishedAtMillis,
                metric = metric,
                status = RecordStatus.BASELINE,
                value = candidateValue,
                previousBestValue = current.value,
                setId = setId,
                setResult = setResult,
            )
        }
        return ExercisePrEvent(
            sessionId = sessionId,
            finishedAtMillis = finishedAtMillis,
            metric = metric,
            status = status,
            value = candidateValue,
            previousBestValue = current.value,
            setId = setId,
            setResult = setResult,
        )
    }

    fun evaluateSessionSingleBest(
        sessionId: Long,
        finishedAtMillis: Long,
        metric: ExercisePrMetric,
        candidates: List<Triple<Double, Long?, SetResult?>>,
        lowerIsBetter: Boolean = false,
    ) {
        val bestCandidate = if (lowerIsBetter) {
            candidates.minByOrNull { it.first }
        } else {
            candidates.maxByOrNull { it.first }
        } ?: return
        val existing = bestSingle[metric]
        val event = evaluateSingleMetric(
            sessionId = sessionId,
            finishedAtMillis = finishedAtMillis,
            metric = metric,
            candidateValue = bestCandidate.first,
            setId = bestCandidate.second,
            setResult = bestCandidate.third,
            lowerIsBetter = lowerIsBetter,
        )
        if (existing == null) {
            bestSingle[metric] = event
        } else if (event.status == RecordStatus.PERSONAL_RECORD) {
            bestSingle[metric] = event
            recordEvent(event)
        } else if (event.status == RecordStatus.REPEAT) {
            recordEvent(event)
        }
    }

    sessionsWithSets.forEach { session ->
        val sessionId = session.sessionId
        val finishedAtMillis = session.finishedAtMillis

        val bodyWeight = session.bodyWeightKg
        if (bodyWeight != null) {
            val peakLoad = session.fullBodyWeightSets.mapNotNull { logged ->
                val estimate = calculateEstimatedSetLoad(
                    logged.result, BodyWeightParticipation.FULL, targetMethod, bodyWeight, targetIsPerSide,
                )
                estimate.perRepLoadKg?.takeIf { estimate.isComplete }?.let { it to logged }
            }.maxByOrNull { it.first }
            if (peakLoad != null) {
                val (load, logged) = peakLoad
                val metric = ExercisePrMetric.MAX_ESTIMATED_LOAD_PER_REP
                val previous = bestSingle[metric]
                val event = evaluateSingleMetric(sessionId, finishedAtMillis, metric, load, logged.id, logged.result)
                val previousBodyWeight = bodyWeightAtEstimatedRecord
                val dueToBodyWeight = event.status == RecordStatus.PERSONAL_RECORD &&
                    previous != null && previousBodyWeight != null &&
                    load - bodyWeight <= previous.value - previousBodyWeight + PR_EPSILON
                val estimatedRecord = event.copy(isDueToBodyWeightIncrease = dueToBodyWeight)
                if (previous == null || event.status == RecordStatus.PERSONAL_RECORD) {
                    bestSingle[metric] = estimatedRecord
                    bodyWeightAtEstimatedRecord = bodyWeight
                }
                recordEvent(estimatedRecord)
            }
        }

        when (targetType) {
            ExerciseType.WEIGHT_AND_REPS -> {
                val method = targetMethod ?: WeightRecordingMethod.TOTAL_WEIGHT
                val weighted = session.sets.mapNotNull { logged ->
                    val res = logged.result as? SetResult.WeightAndReps ?: return@mapNotNull null
                    logged to res
                }
                if (weighted.isEmpty()) return@forEach

                // 1. Peak weight (or min assistance)
                evaluateSessionSingleBest(
                    sessionId = sessionId,
                    finishedAtMillis = finishedAtMillis,
                    metric = ExercisePrMetric.MAX_WEIGHT,
                    candidates = weighted.map { (logged, res) -> Triple(res.weightKg, logged.id, res) },
                    lowerIsBetter = isAssistance,
                )

                // 2. e1RM & Set tonnage & Max weight for reps (full weighted only)
                if (isFullWeighted) {
                    val oneRmCandidates = weighted.mapNotNull { (logged, res) ->
                        if (res.repetitions > COMPARISON_ONE_RM_MAX_REPS) return@mapNotNull null
                        val oneRm = oneRmFormula.calculateOneRm(res.weightKg, res.repetitions)
                            ?: return@mapNotNull null
                        Triple(oneRm.roundToInt().toDouble(), logged.id, res as SetResult)
                    }
                    evaluateSessionSingleBest(
                        sessionId = sessionId,
                        finishedAtMillis = finishedAtMillis,
                        metric = ExercisePrMetric.ESTIMATED_ONE_RM,
                        candidates = oneRmCandidates,
                    )

                    val setTonnageCandidates = weighted.map { (logged, res) ->
                        val tonnage = calculateExternalTonnageKg(res, method, targetIsPerSide)
                        Triple(tonnage, logged.id, res as SetResult)
                    }
                    evaluateSessionSingleBest(
                        sessionId = sessionId,
                        finishedAtMillis = finishedAtMillis,
                        metric = ExercisePrMetric.SET_TONNAGE,
                        candidates = setTonnageCandidates,
                    )

                    // Group by reps: pick max weight in this session per rep count
                    weighted.groupBy { it.second.repetitions }.forEach { (reps, setsForReps) ->
                        val (bestLogged, bestRes) = setsForReps.maxBy { it.second.weightKg }
                        val existing = bestWeightForReps[reps]
                        if (existing == null) {
                            bestWeightForReps[reps] = ExercisePrEvent(
                                sessionId = sessionId,
                                finishedAtMillis = finishedAtMillis,
                                metric = ExercisePrMetric.MAX_WEIGHT_FOR_REPS,
                                status = RecordStatus.BASELINE,
                                value = bestRes.weightKg,
                                setId = bestLogged.id,
                                setResult = bestRes,
                                qualifierReps = reps,
                            )
                        } else {
                            val diff = bestRes.weightKg - existing.value
                            if (diff > PR_EPSILON) {
                                val pr = ExercisePrEvent(
                                    sessionId = sessionId,
                                    finishedAtMillis = finishedAtMillis,
                                    metric = ExercisePrMetric.MAX_WEIGHT_FOR_REPS,
                                    status = RecordStatus.PERSONAL_RECORD,
                                    value = bestRes.weightKg,
                                    previousBestValue = existing.value,
                                    setId = bestLogged.id,
                                    setResult = bestRes,
                                    qualifierReps = reps,
                                )
                                bestWeightForReps[reps] = pr
                                recordEvent(pr)
                            } else if (abs(diff) <= PR_EPSILON) {
                                recordEvent(
                                    ExercisePrEvent(
                                        sessionId = sessionId,
                                        finishedAtMillis = finishedAtMillis,
                                        metric = ExercisePrMetric.MAX_WEIGHT_FOR_REPS,
                                        status = RecordStatus.REPEAT,
                                        value = bestRes.weightKg,
                                        previousBestValue = existing.value,
                                        setId = bestLogged.id,
                                        setResult = bestRes,
                                        qualifierReps = reps,
                                    ),
                                )
                            }
                        }
                    }
                }

                // 3. Reps at specific weight (all WEIGHT_AND_REPS methods including ADDED_WEIGHT and ASSISTANCE)
                weighted.groupBy { canonicalWeightKey(it.second.weightKg) }.forEach { (weightKey, setsForWeight) ->
                    val (bestLogged, bestRes) = setsForWeight.maxBy { it.second.repetitions }
                    val existing = bestRepsAtWeight[weightKey]
                    if (existing == null) {
                        bestRepsAtWeight[weightKey] = ExercisePrEvent(
                            sessionId = sessionId,
                            finishedAtMillis = finishedAtMillis,
                            metric = ExercisePrMetric.REPS_AT_WEIGHT,
                            status = RecordStatus.BASELINE,
                            value = bestRes.repetitions.toDouble(),
                            setId = bestLogged.id,
                            setResult = bestRes,
                            qualifierWeightKg = bestRes.weightKg,
                        )
                    } else {
                        val diff = bestRes.repetitions - existing.value
                        if (diff > PR_EPSILON) {
                            val pr = ExercisePrEvent(
                                sessionId = sessionId,
                                finishedAtMillis = finishedAtMillis,
                                metric = ExercisePrMetric.REPS_AT_WEIGHT,
                                status = RecordStatus.PERSONAL_RECORD,
                                value = bestRes.repetitions.toDouble(),
                                previousBestValue = existing.value,
                                setId = bestLogged.id,
                                setResult = bestRes,
                                qualifierWeightKg = bestRes.weightKg,
                            )
                            bestRepsAtWeight[weightKey] = pr
                            recordEvent(pr)
                        } else if (abs(diff) <= PR_EPSILON) {
                            recordEvent(
                                ExercisePrEvent(
                                    sessionId = sessionId,
                                    finishedAtMillis = finishedAtMillis,
                                    metric = ExercisePrMetric.REPS_AT_WEIGHT,
                                    status = RecordStatus.REPEAT,
                                    value = bestRes.repetitions.toDouble(),
                                    previousBestValue = existing.value,
                                    setId = bestLogged.id,
                                    setResult = bestRes,
                                    qualifierWeightKg = bestRes.weightKg,
                                ),
                            )
                        }
                    }
                }

                // 4. Session total: external tonnage (or total reps for ASSISTANCE)
                if (isAssistance) {
                    val totalReps = weighted.sumOf { (_, res) ->
                        calculateSetVolume(res, method, targetIsPerSide).repetitions
                    }.toDouble()
                    evaluateSessionSingleBest(
                        sessionId = sessionId,
                        finishedAtMillis = finishedAtMillis,
                        metric = ExercisePrMetric.SESSION_TOTAL_REPS,
                        candidates = listOf(Triple(totalReps, null, null)),
                    )
                } else {
                    val totalTonnage = weighted.sumOf { (_, res) ->
                        calculateExternalTonnageKg(res, method, targetIsPerSide)
                    }
                    evaluateSessionSingleBest(
                        sessionId = sessionId,
                        finishedAtMillis = finishedAtMillis,
                        metric = ExercisePrMetric.SESSION_EXTERNAL_TONNAGE,
                        candidates = listOf(Triple(totalTonnage, null, null)),
                    )
                }
            }

            ExerciseType.REPS -> {
                val repSets = session.sets.mapNotNull { logged ->
                    val res = logged.result as? SetResult.Reps ?: return@mapNotNull null
                    logged to res
                }
                if (repSets.isEmpty()) return@forEach
                evaluateSessionSingleBest(
                    sessionId = sessionId,
                    finishedAtMillis = finishedAtMillis,
                    metric = ExercisePrMetric.MAX_REPS,
                    candidates = repSets.map { (logged, res) -> Triple(res.repetitions.toDouble(), logged.id, res) },
                )
                val totalReps = repSets.sumOf { (_, res) ->
                    calculateSetVolume(res, null, targetIsPerSide).repetitions
                }.toDouble()
                evaluateSessionSingleBest(
                    sessionId = sessionId,
                    finishedAtMillis = finishedAtMillis,
                    metric = ExercisePrMetric.SESSION_TOTAL_REPS,
                    candidates = listOf(Triple(totalReps, null, null)),
                )
            }

            ExerciseType.DURATION -> {
                val durSets = session.sets.mapNotNull { logged ->
                    val res = logged.result as? SetResult.Duration ?: return@mapNotNull null
                    logged to res
                }
                if (durSets.isEmpty()) return@forEach
                evaluateSessionSingleBest(
                    sessionId = sessionId,
                    finishedAtMillis = finishedAtMillis,
                    metric = ExercisePrMetric.MAX_DURATION_SECONDS,
                    candidates = durSets.map { (logged, res) -> Triple(res.seconds.toDouble(), logged.id, res) },
                )
                val totalSeconds = durSets.sumOf { (_, res) ->
                    calculateSetVolume(res, null, targetIsPerSide).durationSeconds
                }.toDouble()
                evaluateSessionSingleBest(
                    sessionId = sessionId,
                    finishedAtMillis = finishedAtMillis,
                    metric = ExercisePrMetric.SESSION_TOTAL_DURATION_SECONDS,
                    candidates = listOf(Triple(totalSeconds, null, null)),
                )
            }

            ExerciseType.DISTANCE -> {
                val distSets = session.sets.mapNotNull { logged ->
                    val res = logged.result as? SetResult.Distance ?: return@mapNotNull null
                    logged to res
                }
                if (distSets.isEmpty()) return@forEach
                evaluateSessionSingleBest(
                    sessionId = sessionId,
                    finishedAtMillis = finishedAtMillis,
                    metric = ExercisePrMetric.MAX_DISTANCE_METERS,
                    candidates = distSets.map { (logged, res) -> Triple(res.meters, logged.id, res) },
                )
                val totalMeters = distSets.sumOf { (_, res) ->
                    calculateSetVolume(res, null, false).distanceMeters
                }
                evaluateSessionSingleBest(
                    sessionId = sessionId,
                    finishedAtMillis = finishedAtMillis,
                    metric = ExercisePrMetric.SESSION_TOTAL_DISTANCE_METERS,
                    candidates = listOf(Triple(totalMeters, null, null)),
                )
            }
        }
    }

    val metricsBySet = mutableMapOf<Pair<Long, Long>, MutableSet<ExercisePrMetric>>()
    bestSingle.values.forEach { event ->
        val setId = event.setId ?: return@forEach
        metricsBySet.getOrPut(event.sessionId to setId) { linkedSetOf() }.add(event.metric)
    }
    bestRepsAtWeight.values.forEach { event ->
        val setId = event.setId ?: return@forEach
        metricsBySet.getOrPut(event.sessionId to setId) { linkedSetOf() }.add(event.metric)
    }
    bestWeightForReps.values.forEach { event ->
        val setId = event.setId ?: return@forEach
        metricsBySet.getOrPut(event.sessionId to setId) { linkedSetOf() }.add(event.metric)
    }

    val repMaxTable = if (isFullWeighted) {
        var maxWeightAtHigherReps = Double.NEGATIVE_INFINITY
        bestWeightForReps.entries
            .sortedByDescending { it.key }
            .mapNotNull { (reps, event) ->
                val setId = event.setId ?: return@mapNotNull null
                if (event.value <= maxWeightAtHigherReps + PR_EPSILON) {
                    return@mapNotNull null
                }
                maxWeightAtHigherReps = event.value
                RepMaxRecord(
                    reps = reps,
                    weightKg = event.value,
                    sessionId = event.sessionId,
                    finishedAtMillis = event.finishedAtMillis,
                    setId = setId,
                    sharedMetrics = metricsBySet[event.sessionId to setId]?.toSet().orEmpty(),
                )
            }
            .reversed()
    } else {
        emptyList()
    }

    return ExerciseVariantPrSummary(
        type = targetType,
        weightRecordingMethod = targetMethod,
        isPerSideSet = targetIsPerSide,
        machineStartingResistanceMode = targetResistanceMode,
        hasComparableHistory = true,
        repMaxTable = repMaxTable,
        currentRecords = bestSingle.toMap(),
        currentRepsAtWeight = bestRepsAtWeight.toMap(),
        events = allEvents.toList(),
        sessionEvents = eventsBySession.mapValues { it.value.toList() },
    )
}

private data class SessionSets(
    val sessionId: Long,
    val finishedAtMillis: Long,
    val sets: List<LoggedSet>,
    val bodyWeightKg: Double?,
    val fullBodyWeightSets: List<LoggedSet>,
)

internal data class PreliminarySetPr(
    val status: RecordStatus,
    val metrics: List<ExercisePrEvent>,
    val weightRecordingMethod: WeightRecordingMethod? = null,
)

internal fun distinctExerciseVariants(exercises: Iterable<WorkoutExercise>): List<WorkoutExercise> {
    val uniqueVariants = mutableListOf<WorkoutExercise>()
    for (exercise in exercises) {
        if (exercise.sets.none { it.result.isValid() }) continue
        val normalized = exercise.normalizedNameForMatch()
        val alreadySeen = uniqueVariants.any { existing ->
            existing.matchesExerciseHistoryFor(exercise, normalized)
        }
        if (!alreadySeen) {
            uniqueVariants.add(exercise)
        }
    }
    return uniqueVariants
}

internal fun distinctExerciseVariantsFromSessions(sessions: List<WorkoutSession>): List<WorkoutExercise> =
    distinctExerciseVariants(sessions.asSequence().flatMap { it.exercises.asSequence() }.asIterable())

private sealed interface PreliminaryMetricKey {
    data class Single(val metric: ExercisePrMetric) : PreliminaryMetricKey
    data class RepsAtWeight(val weightKey: Long) : PreliminaryMetricKey
    data class MaxWeightForReps(val reps: Int) : PreliminaryMetricKey
}

internal fun calculatePreliminarySetPrs(
    completed: List<WorkoutSession>,
    exercise: WorkoutExercise,
    oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
    currentSessionId: Long = 0L,
    nowMillis: Long = 0L,
): Map<Int, PreliminarySetPr> {
    val validSets = exercise.sets
        .filter { it.result.isValid() }
        .sortedBy { it.position }
    if (validSets.isEmpty()) return emptyMap()

    val history = completed.filter { it.summary.finishedAtMillis != null && it.summary.id != currentSessionId }
    val historySummary = calculateExerciseVariantPrs(history, exercise, oneRmFormula)
    if (!historySummary.hasComparableHistory) return emptyMap()

    val targetType = exercise.type
    val rawMethod = exercise.effectiveWeightRecordingMethod()
    val method = rawMethod ?: WeightRecordingMethod.TOTAL_WEIGHT
    val isPerSide = exercise.snapshot?.isPerSideSet ?: false
    val isFullWeighted = supportsFullWeightedPrs(targetType, method)
    val isAssistance = targetType == ExerciseType.WEIGHT_AND_REPS && method == WeightRecordingMethod.ASSISTANCE

    val baselineSingle = historySummary.currentRecords
    val baselineRepsAtWeight = historySummary.currentRepsAtWeight
    val baselineWeightForReps = historySummary.repMaxTable.associateBy { it.reps }

    val bestPrByMetric = linkedMapOf<PreliminaryMetricKey, Pair<Int, ExercisePrEvent>>()
    val repeatsByPosition = linkedMapOf<Int, MutableList<Pair<PreliminaryMetricKey, ExercisePrEvent>>>()

    fun considerMetric(
        key: PreliminaryMetricKey,
        metric: ExercisePrMetric,
        baselineValue: Double,
        candidateValue: Double,
        logged: LoggedSet,
        lowerIsBetter: Boolean = false,
        qualifierWeightKg: Double? = null,
        qualifierReps: Int? = null,
    ) {
        val diff = if (lowerIsBetter) baselineValue - candidateValue else candidateValue - baselineValue
        when {
            diff > PR_EPSILON -> {
                val event = ExercisePrEvent(
                    sessionId = currentSessionId,
                    finishedAtMillis = nowMillis,
                    metric = metric,
                    status = RecordStatus.PERSONAL_RECORD,
                    value = candidateValue,
                    previousBestValue = baselineValue,
                    setId = logged.id,
                    setResult = logged.result,
                    qualifierWeightKg = qualifierWeightKg,
                    qualifierReps = qualifierReps,
                )
                val existing = bestPrByMetric[key]
                val isBetter = existing == null || (
                    if (lowerIsBetter) existing.second.value - candidateValue > PR_EPSILON
                    else candidateValue - existing.second.value > PR_EPSILON
                    )
                if (isBetter) {
                    bestPrByMetric[key] = logged.position to event
                }
            }
            abs(diff) <= PR_EPSILON -> {
                val event = ExercisePrEvent(
                    sessionId = currentSessionId,
                    finishedAtMillis = nowMillis,
                    metric = metric,
                    status = RecordStatus.REPEAT,
                    value = candidateValue,
                    previousBestValue = baselineValue,
                    setId = logged.id,
                    setResult = logged.result,
                    qualifierWeightKg = qualifierWeightKg,
                    qualifierReps = qualifierReps,
                )
                repeatsByPosition.getOrPut(logged.position) { mutableListOf() }.add(key to event)
            }
        }
    }

    for (logged in validSets) {
        when (val res = logged.result) {
            is SetResult.WeightAndReps -> {
                if (targetType != ExerciseType.WEIGHT_AND_REPS) continue
                baselineSingle[ExercisePrMetric.MAX_WEIGHT]?.let { baseline ->
                    considerMetric(
                        key = PreliminaryMetricKey.Single(ExercisePrMetric.MAX_WEIGHT),
                        metric = ExercisePrMetric.MAX_WEIGHT,
                        baselineValue = baseline.value,
                        candidateValue = res.weightKg,
                        logged = logged,
                        lowerIsBetter = isAssistance,
                    )
                }
                if (isFullWeighted) {
                    if (res.repetitions <= COMPARISON_ONE_RM_MAX_REPS) {
                        val oneRm = oneRmFormula.calculateOneRm(res.weightKg, res.repetitions)
                        val baselineOneRm = baselineSingle[ExercisePrMetric.ESTIMATED_ONE_RM]
                        if (oneRm != null && baselineOneRm != null) {
                            considerMetric(
                                key = PreliminaryMetricKey.Single(ExercisePrMetric.ESTIMATED_ONE_RM),
                                metric = ExercisePrMetric.ESTIMATED_ONE_RM,
                                baselineValue = baselineOneRm.value,
                                candidateValue = oneRm.roundToInt().toDouble(),
                                logged = logged,
                            )
                        }
                    }
                    baselineSingle[ExercisePrMetric.SET_TONNAGE]?.let { baseline ->
                        val tonnage = calculateExternalTonnageKg(res, method, isPerSide)
                        considerMetric(
                            key = PreliminaryMetricKey.Single(ExercisePrMetric.SET_TONNAGE),
                            metric = ExercisePrMetric.SET_TONNAGE,
                            baselineValue = baseline.value,
                            candidateValue = tonnage,
                            logged = logged,
                        )
                    }
                    baselineWeightForReps[res.repetitions]?.let { baseline ->
                        considerMetric(
                            key = PreliminaryMetricKey.MaxWeightForReps(res.repetitions),
                            metric = ExercisePrMetric.MAX_WEIGHT_FOR_REPS,
                            baselineValue = baseline.weightKg,
                            candidateValue = res.weightKg,
                            logged = logged,
                            qualifierReps = res.repetitions,
                        )
                    }
                }
                val weightKey = canonicalWeightKey(res.weightKg)
                baselineRepsAtWeight[weightKey]?.let { baseline ->
                    considerMetric(
                        key = PreliminaryMetricKey.RepsAtWeight(weightKey),
                        metric = ExercisePrMetric.REPS_AT_WEIGHT,
                        baselineValue = baseline.value,
                        candidateValue = res.repetitions.toDouble(),
                        logged = logged,
                        qualifierWeightKg = res.weightKg,
                    )
                }
            }

            is SetResult.Reps -> {
                if (targetType != ExerciseType.REPS) continue
                baselineSingle[ExercisePrMetric.MAX_REPS]?.let { baseline ->
                    considerMetric(
                        key = PreliminaryMetricKey.Single(ExercisePrMetric.MAX_REPS),
                        metric = ExercisePrMetric.MAX_REPS,
                        baselineValue = baseline.value,
                        candidateValue = res.repetitions.toDouble(),
                        logged = logged,
                    )
                }
            }

            is SetResult.Duration -> {
                if (targetType != ExerciseType.DURATION) continue
                baselineSingle[ExercisePrMetric.MAX_DURATION_SECONDS]?.let { baseline ->
                    considerMetric(
                        key = PreliminaryMetricKey.Single(ExercisePrMetric.MAX_DURATION_SECONDS),
                        metric = ExercisePrMetric.MAX_DURATION_SECONDS,
                        baselineValue = baseline.value,
                        candidateValue = res.seconds.toDouble(),
                        logged = logged,
                    )
                }
            }

            is SetResult.Distance -> {
                if (targetType != ExerciseType.DISTANCE) continue
                baselineSingle[ExercisePrMetric.MAX_DISTANCE_METERS]?.let { baseline ->
                    considerMetric(
                        key = PreliminaryMetricKey.Single(ExercisePrMetric.MAX_DISTANCE_METERS),
                        metric = ExercisePrMetric.MAX_DISTANCE_METERS,
                        baselineValue = baseline.value,
                        candidateValue = res.meters,
                        logged = logged,
                    )
                }
            }
        }
    }

    val prsByPosition = linkedMapOf<Int, MutableList<ExercisePrEvent>>()
    bestPrByMetric.values.forEach { (position, event) ->
        prsByPosition.getOrPut(position) { mutableListOf() }.add(event)
    }

    val result = linkedMapOf<Int, PreliminarySetPr>()
    for (logged in validSets) {
        val pos = logged.position
        val prEvents = prsByPosition[pos]
        if (!prEvents.isNullOrEmpty()) {
            result[pos] = PreliminarySetPr(
                status = RecordStatus.PERSONAL_RECORD,
                metrics = prEvents.toList(),
                weightRecordingMethod = rawMethod,
            )
            continue
        }
        val repeatEvents = repeatsByPosition[pos]
            ?.filter { (key, _) -> key !in bestPrByMetric }
            ?.map { it.second }
        if (!repeatEvents.isNullOrEmpty()) {
            result[pos] = PreliminarySetPr(
                status = RecordStatus.REPEAT,
                metrics = repeatEvents,
                weightRecordingMethod = rawMethod,
            )
        }
    }

    return result
}

private const val PR_EPSILON = 1e-9
