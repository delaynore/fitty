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
            val matchingSets = session.exercises
                .filter { it.matchesExerciseHistoryFor(target, targetNormalizedName) }
                .flatMap { it.sets }
                .filter { it.result.isValid() }
            if (matchingSets.isEmpty()) null
            else SessionSets(
                sessionId = session.summary.id,
                finishedAtMillis = session.summary.finishedAtMillis!!,
                sets = matchingSets,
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
        bestWeightForReps.entries
            .sortedBy { it.key }
            .mapNotNull { (reps, event) ->
                val setId = event.setId ?: return@mapNotNull null
                RepMaxRecord(
                    reps = reps,
                    weightKg = event.value,
                    sessionId = event.sessionId,
                    finishedAtMillis = event.finishedAtMillis,
                    setId = setId,
                    sharedMetrics = metricsBySet[event.sessionId to setId]?.toSet().orEmpty(),
                )
            }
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
)

internal data class PreliminarySetPr(
    val status: RecordStatus,
    val metrics: List<ExercisePrEvent>,
)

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
    val method = exercise.effectiveWeightRecordingMethod() ?: WeightRecordingMethod.TOTAL_WEIGHT
    val isPerSide = exercise.snapshot?.isPerSideSet ?: false
    val isFullWeighted = supportsFullWeightedPrs(targetType, method)
    val isAssistance = targetType == ExerciseType.WEIGHT_AND_REPS && method == WeightRecordingMethod.ASSISTANCE

    val bestSingle = historySummary.currentRecords.toMutableMap()
    val bestRepsAtWeight = historySummary.currentRepsAtWeight.toMutableMap()
    val bestWeightForReps = historySummary.repMaxTable.associateTo(mutableMapOf()) { record ->
        record.reps to ExercisePrEvent(
            sessionId = record.sessionId,
            finishedAtMillis = record.finishedAtMillis,
            metric = ExercisePrMetric.MAX_WEIGHT_FOR_REPS,
            status = RecordStatus.BASELINE,
            value = record.weightKg,
            setId = record.setId,
            qualifierReps = record.reps,
        )
    }

    val result = linkedMapOf<Int, PreliminarySetPr>()

    fun evaluateSingle(
        metric: ExercisePrMetric,
        candidateValue: Double,
        logged: LoggedSet,
        lowerIsBetter: Boolean = false,
    ): ExercisePrEvent? {
        val current = bestSingle[metric] ?: return null
        val diff = if (lowerIsBetter) current.value - candidateValue else candidateValue - current.value
        val status = when {
            diff > PR_EPSILON -> RecordStatus.PERSONAL_RECORD
            abs(diff) <= PR_EPSILON -> RecordStatus.REPEAT
            else -> return null
        }
        val event = ExercisePrEvent(
            sessionId = currentSessionId,
            finishedAtMillis = nowMillis,
            metric = metric,
            status = status,
            value = candidateValue,
            previousBestValue = current.value,
            setId = logged.id,
            setResult = logged.result,
        )
        if (status == RecordStatus.PERSONAL_RECORD) {
            bestSingle[metric] = event
        }
        return event
    }

    for (logged in validSets) {
        val prEvents = mutableListOf<ExercisePrEvent>()
        val repeatEvents = mutableListOf<ExercisePrEvent>()

        fun collect(event: ExercisePrEvent?) {
            if (event == null) return
            when (event.status) {
                RecordStatus.PERSONAL_RECORD -> prEvents.add(event)
                RecordStatus.REPEAT -> repeatEvents.add(event)
                RecordStatus.BASELINE -> Unit
            }
        }

        when (val res = logged.result) {
            is SetResult.WeightAndReps -> {
                if (targetType != ExerciseType.WEIGHT_AND_REPS) continue
                collect(
                    evaluateSingle(
                        metric = ExercisePrMetric.MAX_WEIGHT,
                        candidateValue = res.weightKg,
                        logged = logged,
                        lowerIsBetter = isAssistance,
                    ),
                )
                if (isFullWeighted) {
                    if (res.repetitions <= COMPARISON_ONE_RM_MAX_REPS) {
                        val oneRm = oneRmFormula.calculateOneRm(res.weightKg, res.repetitions)
                        if (oneRm != null) {
                            collect(
                                evaluateSingle(
                                    metric = ExercisePrMetric.ESTIMATED_ONE_RM,
                                    candidateValue = oneRm.roundToInt().toDouble(),
                                    logged = logged,
                                ),
                            )
                        }
                    }
                    val tonnage = calculateExternalTonnageKg(res, method, isPerSide)
                    collect(
                        evaluateSingle(
                            metric = ExercisePrMetric.SET_TONNAGE,
                            candidateValue = tonnage,
                            logged = logged,
                        ),
                    )
                    val existingForReps = bestWeightForReps[res.repetitions]
                    if (existingForReps != null) {
                        val diff = res.weightKg - existingForReps.value
                        val status = when {
                            diff > PR_EPSILON -> RecordStatus.PERSONAL_RECORD
                            abs(diff) <= PR_EPSILON -> RecordStatus.REPEAT
                            else -> null
                        }
                        if (status != null) {
                            val event = ExercisePrEvent(
                                sessionId = currentSessionId,
                                finishedAtMillis = nowMillis,
                                metric = ExercisePrMetric.MAX_WEIGHT_FOR_REPS,
                                status = status,
                                value = res.weightKg,
                                previousBestValue = existingForReps.value,
                                setId = logged.id,
                                setResult = res,
                                qualifierReps = res.repetitions,
                            )
                            if (status == RecordStatus.PERSONAL_RECORD) {
                                bestWeightForReps[res.repetitions] = event
                            }
                            collect(event)
                        }
                    }
                }
                val weightKey = canonicalWeightKey(res.weightKg)
                val existingAtWeight = bestRepsAtWeight[weightKey]
                if (existingAtWeight != null) {
                    val diff = res.repetitions - existingAtWeight.value
                    val status = when {
                        diff > PR_EPSILON -> RecordStatus.PERSONAL_RECORD
                        abs(diff) <= PR_EPSILON -> RecordStatus.REPEAT
                        else -> null
                    }
                    if (status != null) {
                        val event = ExercisePrEvent(
                            sessionId = currentSessionId,
                            finishedAtMillis = nowMillis,
                            metric = ExercisePrMetric.REPS_AT_WEIGHT,
                            status = status,
                            value = res.repetitions.toDouble(),
                            previousBestValue = existingAtWeight.value,
                            setId = logged.id,
                            setResult = res,
                            qualifierWeightKg = res.weightKg,
                        )
                        if (status == RecordStatus.PERSONAL_RECORD) {
                            bestRepsAtWeight[weightKey] = event
                        }
                        collect(event)
                    }
                }
            }

            is SetResult.Reps -> {
                if (targetType != ExerciseType.REPS) continue
                collect(
                    evaluateSingle(
                        metric = ExercisePrMetric.MAX_REPS,
                        candidateValue = res.repetitions.toDouble(),
                        logged = logged,
                    ),
                )
            }

            is SetResult.Duration -> {
                if (targetType != ExerciseType.DURATION) continue
                collect(
                    evaluateSingle(
                        metric = ExercisePrMetric.MAX_DURATION_SECONDS,
                        candidateValue = res.seconds.toDouble(),
                        logged = logged,
                    ),
                )
            }

            is SetResult.Distance -> {
                if (targetType != ExerciseType.DISTANCE) continue
                collect(
                    evaluateSingle(
                        metric = ExercisePrMetric.MAX_DISTANCE_METERS,
                        candidateValue = res.meters,
                        logged = logged,
                    ),
                )
            }
        }

        if (prEvents.isNotEmpty()) {
            result[logged.position] = PreliminarySetPr(
                status = RecordStatus.PERSONAL_RECORD,
                metrics = prEvents,
            )
        } else if (repeatEvents.isNotEmpty()) {
            result[logged.position] = PreliminarySetPr(
                status = RecordStatus.REPEAT,
                metrics = repeatEvents,
            )
        }
    }

    return result
}

private const val PR_EPSILON = 1e-9
