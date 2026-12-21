package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val COMPARISON_ONE_RM_MAX_REPS = 15

internal enum class ComparisonTrend {
    UP,
    SAME,
    DOWN,
    NEUTRAL,
}

internal enum class ExerciseComparisonStatus {
    COMPARED,
    FIRST_RECORD,
    LIGHTENED,
}

internal enum class ComparisonMetricKind {
    BEST_SET_WEIGHT_AND_REPS,
    EXTERNAL_TONNAGE_KG,
    BEST_SET_REPS,
    TOTAL_REPS,
    BEST_SET_DURATION_SECONDS,
    TOTAL_DURATION_SECONDS,
    BEST_SEGMENT_DISTANCE_METERS,
    TOTAL_DISTANCE_METERS,
}

internal data class ExercisePeakComparison(
    val kind: ComparisonMetricKind,
    val bestSet: SetResult,
    val baselineBestSet: SetResult? = null,
    val trend: ComparisonTrend? = null,
    val estimatedOneRmKg: Double? = null,
    val baselineEstimatedOneRmKg: Double? = null,
    val oneRmDeltaKg: Int? = null,
)

internal data class ExerciseTotalComparison(
    val kind: ComparisonMetricKind,
    val value: Double,
    val baselineValue: Double? = null,
    val delta: Double? = null,
    val trend: ComparisonTrend? = null,
)

internal data class ExerciseWorkoutComparison(
    val sessionId: Long,
    val finishedAtMillis: Long,
    val weekVariant: WeekVariant,
    val isLightened: Boolean,
    val type: ExerciseType,
    val weightRecordingMethod: WeightRecordingMethod?,
    val isPerSideSet: Boolean,
    val machineStartingResistanceMode: MachineStartingResistanceMode,
    val setCount: Int,
    val status: ExerciseComparisonStatus,
    val baselineSessionId: Long? = null,
    val peak: ExercisePeakComparison,
    val total: ExerciseTotalComparison,
)

internal fun compareExerciseWorkouts(
    completed: List<WorkoutSession>,
    target: WorkoutExercise,
    oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
): List<ExerciseWorkoutComparison> {
    if (completed.isEmpty()) return emptyList()

    val targetNormalizedName = target.normalizedNameForMatch()
    val targetType = target.type
    val targetMethod = target.effectiveWeightRecordingMethod()
    val targetIsPerSide = target.snapshot?.isPerSideSet ?: false
    val targetResistanceMode =
        target.snapshot?.machineStartingResistanceMode ?: MachineStartingResistanceMode.FULL_WEIGHT

    val points = completed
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
            if (matchingSets.isEmpty()) return@mapNotNull null

            val bestSet = selectBestSet(
                sets = matchingSets.map { it.result },
                type = targetType,
                weightRecordingMethod = targetMethod,
                oneRmFormula = oneRmFormula,
            ) ?: return@mapNotNull null

            val totalValue = calculateTotalMetricValue(
                sets = matchingSets.map { it.result },
                weightRecordingMethod = targetMethod,
                isPerSideSet = targetIsPerSide,
            )

            ExerciseWorkoutPoint(
                summary = session.summary,
                finishedAtMillis = session.summary.finishedAtMillis!!,
                setCount = matchingSets.size,
                bestSet = bestSet,
                totalValue = totalValue,
            )
        }
        .toList()

    val peakKind = peakMetricKind(targetType)
    val totalKind = totalMetricKind(targetType, targetMethod)
    val normalHistory = mutableListOf<ExerciseWorkoutPoint>()

    return points.map { point ->
        if (point.summary.isLightened) {
            return@map ExerciseWorkoutComparison(
                sessionId = point.summary.id,
                finishedAtMillis = point.finishedAtMillis,
                weekVariant = point.summary.weekVariant,
                isLightened = true,
                type = targetType,
                weightRecordingMethod = targetMethod,
                isPerSideSet = targetIsPerSide,
                machineStartingResistanceMode = targetResistanceMode,
                setCount = point.setCount,
                status = ExerciseComparisonStatus.LIGHTENED,
                baselineSessionId = null,
                peak = ExercisePeakComparison(
                    kind = peakKind,
                    bestSet = point.bestSet,
                ),
                total = ExerciseTotalComparison(
                    kind = totalKind,
                    value = point.totalValue,
                ),
            )
        }

        val sameVariantHistory = normalHistory.filter { it.summary.weekVariant == point.summary.weekVariant }
        val baseline = sameVariantHistory.lastOrNull { matchesTrainingDay(point.summary, it.summary) }
            ?: sameVariantHistory.lastOrNull()

        normalHistory.add(point)

        if (baseline == null) {
            return@map ExerciseWorkoutComparison(
                sessionId = point.summary.id,
                finishedAtMillis = point.finishedAtMillis,
                weekVariant = point.summary.weekVariant,
                isLightened = false,
                type = targetType,
                weightRecordingMethod = targetMethod,
                isPerSideSet = targetIsPerSide,
                machineStartingResistanceMode = targetResistanceMode,
                setCount = point.setCount,
                status = ExerciseComparisonStatus.FIRST_RECORD,
                baselineSessionId = null,
                peak = ExercisePeakComparison(
                    kind = peakKind,
                    bestSet = point.bestSet,
                ),
                total = ExerciseTotalComparison(
                    kind = totalKind,
                    value = point.totalValue,
                ),
            )
        }

        val peak = comparePeak(
            kind = peakKind,
            current = point.bestSet,
            baseline = baseline.bestSet,
            weightRecordingMethod = targetMethod,
            oneRmFormula = oneRmFormula,
        )
        val total = compareTotal(
            kind = totalKind,
            current = point.totalValue,
            baseline = baseline.totalValue,
        )

        ExerciseWorkoutComparison(
            sessionId = point.summary.id,
            finishedAtMillis = point.finishedAtMillis,
            weekVariant = point.summary.weekVariant,
            isLightened = false,
            type = targetType,
            weightRecordingMethod = targetMethod,
            isPerSideSet = targetIsPerSide,
            machineStartingResistanceMode = targetResistanceMode,
            setCount = point.setCount,
            status = ExerciseComparisonStatus.COMPARED,
            baselineSessionId = baseline.summary.id,
            peak = peak,
            total = total,
        )
    }
}

internal fun compareExerciseWorkout(
    completed: List<WorkoutSession>,
    targetSessionId: Long,
    target: WorkoutExercise,
    oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
): ExerciseWorkoutComparison? =
    compareExerciseWorkouts(
        completed = completed,
        target = target,
        oneRmFormula = oneRmFormula,
    ).firstOrNull { it.sessionId == targetSessionId }

private data class ExerciseWorkoutPoint(
    val summary: WorkoutSummary,
    val finishedAtMillis: Long,
    val setCount: Int,
    val bestSet: SetResult,
    val totalValue: Double,
)

private fun peakMetricKind(type: ExerciseType): ComparisonMetricKind = when (type) {
    ExerciseType.WEIGHT_AND_REPS -> ComparisonMetricKind.BEST_SET_WEIGHT_AND_REPS
    ExerciseType.REPS -> ComparisonMetricKind.BEST_SET_REPS
    ExerciseType.DURATION -> ComparisonMetricKind.BEST_SET_DURATION_SECONDS
    ExerciseType.DISTANCE -> ComparisonMetricKind.BEST_SEGMENT_DISTANCE_METERS
}

private fun totalMetricKind(
    type: ExerciseType,
    weightRecordingMethod: WeightRecordingMethod?,
): ComparisonMetricKind = when (type) {
    ExerciseType.WEIGHT_AND_REPS ->
        if (weightRecordingMethod == WeightRecordingMethod.ASSISTANCE) {
            ComparisonMetricKind.TOTAL_REPS
        } else {
            ComparisonMetricKind.EXTERNAL_TONNAGE_KG
        }
    ExerciseType.REPS -> ComparisonMetricKind.TOTAL_REPS
    ExerciseType.DURATION -> ComparisonMetricKind.TOTAL_DURATION_SECONDS
    ExerciseType.DISTANCE -> ComparisonMetricKind.TOTAL_DISTANCE_METERS
}

private fun selectBestSet(
    sets: List<SetResult>,
    type: ExerciseType,
    weightRecordingMethod: WeightRecordingMethod?,
    oneRmFormula: OneRmFormula,
): SetResult? = when (type) {
    ExerciseType.WEIGHT_AND_REPS -> {
        val weighted = sets.filterIsInstance<SetResult.WeightAndReps>()
        if (weighted.isEmpty()) return null
        when (weightRecordingMethod) {
            WeightRecordingMethod.ASSISTANCE -> weighted.maxWith(
                compareBy<SetResult.WeightAndReps> { -it.weightKg }
                    .thenBy { it.repetitions },
            )
            WeightRecordingMethod.ADDED_WEIGHT -> weighted.maxWith(
                compareBy<SetResult.WeightAndReps> { it.weightKg }
                    .thenBy { it.repetitions },
            )
            WeightRecordingMethod.TOTAL_WEIGHT,
            WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
            WeightRecordingMethod.MACHINE_LOAD,
            null,
            -> {
                val eligibleForOneRm = weighted.filter { it.repetitions <= COMPARISON_ONE_RM_MAX_REPS }
                if (eligibleForOneRm.isNotEmpty()) {
                    eligibleForOneRm.maxWith(
                        compareBy<SetResult.WeightAndReps> {
                            oneRmFormula.calculateOneRm(it.weightKg, it.repetitions)
                                ?: Double.NEGATIVE_INFINITY
                        }
                            .thenBy { it.weightKg }
                            .thenBy { it.repetitions },
                    )
                } else {
                    weighted.maxWith(
                        compareBy<SetResult.WeightAndReps> { it.weightKg }
                            .thenBy { it.repetitions },
                    )
                }
            }
        }
    }
    ExerciseType.REPS -> sets.filterIsInstance<SetResult.Reps>().maxByOrNull { it.repetitions }
    ExerciseType.DURATION -> sets.filterIsInstance<SetResult.Duration>().maxByOrNull { it.seconds }
    ExerciseType.DISTANCE -> sets.filterIsInstance<SetResult.Distance>().maxByOrNull { it.meters }
}

private fun calculateTotalMetricValue(
    sets: List<SetResult>,
    weightRecordingMethod: WeightRecordingMethod?,
    isPerSideSet: Boolean,
): Double = sets.sumOf { result ->
    val volume = calculateSetVolume(
        result = result,
        weightRecordingMethod = weightRecordingMethod,
        isPerSideSet = isPerSideSet,
    )
    when (result) {
        is SetResult.WeightAndReps ->
            if (weightRecordingMethod == WeightRecordingMethod.ASSISTANCE) {
                volume.repetitions.toDouble()
            } else {
                volume.externalTonnageKg
            }
        is SetResult.Reps -> volume.repetitions.toDouble()
        is SetResult.Duration -> volume.durationSeconds.toDouble()
        is SetResult.Distance -> volume.distanceMeters
    }
}

private fun comparePeak(
    kind: ComparisonMetricKind,
    current: SetResult,
    baseline: SetResult,
    weightRecordingMethod: WeightRecordingMethod?,
    oneRmFormula: OneRmFormula,
): ExercisePeakComparison = when {
    current is SetResult.WeightAndReps && baseline is SetResult.WeightAndReps ->
        compareWeightedPeak(
            kind = kind,
            current = current,
            baseline = baseline,
            weightRecordingMethod = weightRecordingMethod ?: WeightRecordingMethod.TOTAL_WEIGHT,
            oneRmFormula = oneRmFormula,
        )
    current is SetResult.Reps && baseline is SetResult.Reps ->
        ExercisePeakComparison(
            kind = kind,
            bestSet = current,
            baselineBestSet = baseline,
            trend = compareDoubles(current.repetitions.toDouble(), baseline.repetitions.toDouble()),
        )
    current is SetResult.Duration && baseline is SetResult.Duration ->
        ExercisePeakComparison(
            kind = kind,
            bestSet = current,
            baselineBestSet = baseline,
            trend = compareDoubles(current.seconds.toDouble(), baseline.seconds.toDouble()),
        )
    current is SetResult.Distance && baseline is SetResult.Distance ->
        ExercisePeakComparison(
            kind = kind,
            bestSet = current,
            baselineBestSet = baseline,
            trend = compareDoubles(current.meters, baseline.meters),
        )
    else ->
        ExercisePeakComparison(
            kind = kind,
            bestSet = current,
            baselineBestSet = baseline,
            trend = ComparisonTrend.NEUTRAL,
        )
}

private fun compareWeightedPeak(
    kind: ComparisonMetricKind,
    current: SetResult.WeightAndReps,
    baseline: SetResult.WeightAndReps,
    weightRecordingMethod: WeightRecordingMethod,
    oneRmFormula: OneRmFormula,
): ExercisePeakComparison {
    val weightDiff = current.weightKg - baseline.weightKg
    val weightsEqual = abs(weightDiff) <= COMPARISON_EPSILON
    val repsEqual = current.repetitions == baseline.repetitions

    if (weightsEqual && repsEqual) {
        return ExercisePeakComparison(
            kind = kind,
            bestSet = current,
            baselineBestSet = baseline,
            trend = ComparisonTrend.SAME,
        )
    }

    if (weightRecordingMethod == WeightRecordingMethod.ASSISTANCE) {
        val trend = when {
            weightDiff <= COMPARISON_EPSILON && current.repetitions >= baseline.repetitions ->
                ComparisonTrend.UP
            weightDiff >= -COMPARISON_EPSILON && current.repetitions <= baseline.repetitions ->
                ComparisonTrend.DOWN
            else -> ComparisonTrend.NEUTRAL
        }
        return ExercisePeakComparison(
            kind = kind,
            bestSet = current,
            baselineBestSet = baseline,
            trend = trend,
        )
    }

    // Direct dominance takes priority over e1RM (including crossing the 15-rep threshold).
    if (weightDiff >= -COMPARISON_EPSILON && current.repetitions >= baseline.repetitions) {
        return ExercisePeakComparison(
            kind = kind,
            bestSet = current,
            baselineBestSet = baseline,
            trend = ComparisonTrend.UP,
        )
    }
    if (weightDiff <= COMPARISON_EPSILON && current.repetitions <= baseline.repetitions) {
        return ExercisePeakComparison(
            kind = kind,
            bestSet = current,
            baselineBestSet = baseline,
            trend = ComparisonTrend.DOWN,
        )
    }

    // Opposing shift (weight up / reps down, or vice versa).
    val supportsOneRm = weightRecordingMethod == WeightRecordingMethod.TOTAL_WEIGHT ||
        weightRecordingMethod == WeightRecordingMethod.WEIGHT_PER_IMPLEMENT ||
        weightRecordingMethod == WeightRecordingMethod.MACHINE_LOAD
    if (!supportsOneRm ||
        current.repetitions > COMPARISON_ONE_RM_MAX_REPS ||
        baseline.repetitions > COMPARISON_ONE_RM_MAX_REPS
    ) {
        return ExercisePeakComparison(
            kind = kind,
            bestSet = current,
            baselineBestSet = baseline,
            trend = ComparisonTrend.NEUTRAL,
        )
    }

    val currentOneRm = oneRmFormula.calculateOneRm(current.weightKg, current.repetitions)
    val baselineOneRm = oneRmFormula.calculateOneRm(baseline.weightKg, baseline.repetitions)
    if (currentOneRm == null || baselineOneRm == null) {
        return ExercisePeakComparison(
            kind = kind,
            bestSet = current,
            baselineBestSet = baseline,
            trend = ComparisonTrend.NEUTRAL,
        )
    }

    val deltaKg = currentOneRm.roundToInt() - baselineOneRm.roundToInt()
    val trend = when {
        deltaKg > 0 -> ComparisonTrend.UP
        deltaKg < 0 -> ComparisonTrend.DOWN
        else -> ComparisonTrend.SAME
    }

    return ExercisePeakComparison(
        kind = kind,
        bestSet = current,
        baselineBestSet = baseline,
        trend = trend,
        estimatedOneRmKg = currentOneRm,
        baselineEstimatedOneRmKg = baselineOneRm,
        oneRmDeltaKg = deltaKg,
    )
}

private fun compareTotal(
    kind: ComparisonMetricKind,
    current: Double,
    baseline: Double,
): ExerciseTotalComparison = ExerciseTotalComparison(
    kind = kind,
    value = current,
    baselineValue = baseline,
    delta = current - baseline,
    trend = compareDoubles(current, baseline),
)

private fun compareDoubles(current: Double, baseline: Double): ComparisonTrend = when {
    current - baseline > COMPARISON_EPSILON -> ComparisonTrend.UP
    baseline - current > COMPARISON_EPSILON -> ComparisonTrend.DOWN
    else -> ComparisonTrend.SAME
}

private const val COMPARISON_EPSILON = 1e-9
