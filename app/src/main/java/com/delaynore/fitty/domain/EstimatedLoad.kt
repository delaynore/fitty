package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise

internal const val BODY_WEIGHT_STALE_THRESHOLD_DAYS = 30
private const val MILLIS_PER_DAY = 86_400_000L

internal data class ResolvedBodyWeight(
    val weightKg: Double,
    val recordedAtMinuteMillis: Long,
    val ageDays: Int,
) {
    val isStale: Boolean
        get() = ageDays > BODY_WEIGHT_STALE_THRESHOLD_DAYS
}

internal enum class EstimatedLoadIncompletenessReason {
    MISSING_BODY_WEIGHT,
    ASSISTANCE_EXCEEDS_BODY_WEIGHT,
    PARTIAL_BODY_WEIGHT_PARTICIPATION,
    UNSPECIFIED_BODY_WEIGHT_PARTICIPATION,
}

internal data class EstimatedLoadFormula(
    val bodyWeightKg: Double,
    val externalWeightKg: Double,
    val isAssistance: Boolean,
    val isPairedImplement: Boolean,
    val isPerSideSet: Boolean,
    val resultPerRepKg: Double?,
)

internal data class EstimatedSetLoad(
    val perRepLoadKg: Double?,
    val tonnageKg: Double?,
    val isComplete: Boolean,
    val isLowerBound: Boolean,
    val incompletenessReason: EstimatedLoadIncompletenessReason?,
    val formula: EstimatedLoadFormula? = null,
)

internal data class IncompleteEstimatedExercise(
    val exerciseId: Long,
    val exerciseName: String,
    val reason: EstimatedLoadIncompletenessReason,
    val incompleteSets: Int,
)

internal data class WorkoutEstimatedTonnage(
    val tonnageKg: Double?,
    val isComplete: Boolean,
    val isLowerBound: Boolean,
    val completeSets: Int,
    val totalApplicableSets: Int,
    val incompleteExercises: List<IncompleteEstimatedExercise>,
)

internal fun resolveBodyWeightAtOrBefore(
    startedAtMillis: Long,
    entries: List<BodyMeasurementEntry>,
): ResolvedBodyWeight? {
    val targetMinuteMillis = normalizeToMinuteMillis(startedAtMillis)
    val best = entries
        .asSequence()
        .filter { it.recordedAtMinuteMillis <= targetMinuteMillis }
        .flatMap { entry ->
            entry.measurements
                .asSequence()
                .filter {
                    it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID &&
                        it.side == MeasurementSide.UNSPECIFIED
                }
                .map { measurement -> entry.recordedAtMinuteMillis to measurement }
        }
        .sortedWith(
            compareByDescending<Pair<Long, BodyMeasurement>> { it.first }
                .thenByDescending { it.second.id },
        )
        .firstOrNull()
        ?: return null

    val recordedAtMinuteMillis = best.first
    val diffMillis = (startedAtMillis - recordedAtMinuteMillis).coerceAtLeast(0L)
    val ageDays = (diffMillis / MILLIS_PER_DAY).toInt()
    return ResolvedBodyWeight(
        weightKg = best.second.value,
        recordedAtMinuteMillis = recordedAtMinuteMillis,
        ageDays = ageDays,
    )
}

internal fun calculateEstimatedPerRepLoad(
    exerciseType: ExerciseType,
    participation: BodyWeightParticipation,
    weightRecordingMethod: WeightRecordingMethod?,
    weightKg: Double?,
    bodyWeightKg: Double?,
    isPerSideSet: Boolean = false,
): EstimatedSetLoad {
    if (exerciseType != ExerciseType.WEIGHT_AND_REPS && exerciseType != ExerciseType.REPS) {
        return EstimatedSetLoad(
            perRepLoadKg = null,
            tonnageKg = null,
            isComplete = true,
            isLowerBound = false,
            incompletenessReason = null,
        )
    }

    val effectiveMethod = when (exerciseType) {
        ExerciseType.WEIGHT_AND_REPS -> weightRecordingMethod ?: WeightRecordingMethod.TOTAL_WEIGHT
        ExerciseType.REPS, ExerciseType.DURATION, ExerciseType.DISTANCE -> null
    }
    val rawWeight = if (exerciseType == ExerciseType.WEIGHT_AND_REPS) (weightKg ?: 0.0) else 0.0
    val isAssistance = effectiveMethod == WeightRecordingMethod.ASSISTANCE
    val isPairedImplement = effectiveMethod == WeightRecordingMethod.WEIGHT_PER_IMPLEMENT
    val externalWeightPerRepKg = when (effectiveMethod) {
        WeightRecordingMethod.TOTAL_WEIGHT,
        WeightRecordingMethod.ADDED_WEIGHT,
        WeightRecordingMethod.MACHINE_LOAD,
        -> rawWeight
        WeightRecordingMethod.WEIGHT_PER_IMPLEMENT -> rawWeight * 2.0
        WeightRecordingMethod.ASSISTANCE, null -> 0.0
    }

    return when (participation) {
        BodyWeightParticipation.NONE -> EstimatedSetLoad(
            perRepLoadKg = externalWeightPerRepKg,
            tonnageKg = null,
            isComplete = true,
            isLowerBound = false,
            incompletenessReason = null,
        )

        BodyWeightParticipation.FULL -> {
            if (bodyWeightKg == null) {
                val hasKnownExternal = externalWeightPerRepKg > 0.0
                EstimatedSetLoad(
                    perRepLoadKg = if (hasKnownExternal) externalWeightPerRepKg else null,
                    tonnageKg = null,
                    isComplete = false,
                    isLowerBound = hasKnownExternal,
                    incompletenessReason = EstimatedLoadIncompletenessReason.MISSING_BODY_WEIGHT,
                )
            } else if (isAssistance && rawWeight >= bodyWeightKg) {
                EstimatedSetLoad(
                    perRepLoadKg = null,
                    tonnageKg = null,
                    isComplete = false,
                    isLowerBound = false,
                    incompletenessReason = EstimatedLoadIncompletenessReason.ASSISTANCE_EXCEEDS_BODY_WEIGHT,
                    formula = EstimatedLoadFormula(
                        bodyWeightKg = bodyWeightKg,
                        externalWeightKg = rawWeight,
                        isAssistance = true,
                        isPairedImplement = false,
                        isPerSideSet = isPerSideSet,
                        resultPerRepKg = null,
                    ),
                )
            } else {
                val perRep = if (isAssistance) {
                    bodyWeightKg - rawWeight
                } else {
                    bodyWeightKg + externalWeightPerRepKg
                }
                EstimatedSetLoad(
                    perRepLoadKg = perRep,
                    tonnageKg = null,
                    isComplete = true,
                    isLowerBound = false,
                    incompletenessReason = null,
                    formula = EstimatedLoadFormula(
                        bodyWeightKg = bodyWeightKg,
                        externalWeightKg = if (isAssistance) rawWeight else externalWeightPerRepKg,
                        isAssistance = isAssistance,
                        isPairedImplement = isPairedImplement,
                        isPerSideSet = isPerSideSet,
                        resultPerRepKg = perRep,
                    ),
                )
            }
        }

        BodyWeightParticipation.PARTIAL -> {
            val hasKnownExternal = externalWeightPerRepKg > 0.0
            EstimatedSetLoad(
                perRepLoadKg = if (hasKnownExternal) externalWeightPerRepKg else null,
                tonnageKg = null,
                isComplete = false,
                isLowerBound = hasKnownExternal,
                incompletenessReason = EstimatedLoadIncompletenessReason.PARTIAL_BODY_WEIGHT_PARTICIPATION,
            )
        }

        BodyWeightParticipation.UNSPECIFIED -> {
            val hasKnownExternal = externalWeightPerRepKg > 0.0
            EstimatedSetLoad(
                perRepLoadKg = if (hasKnownExternal) externalWeightPerRepKg else null,
                tonnageKg = null,
                isComplete = false,
                isLowerBound = hasKnownExternal,
                incompletenessReason = EstimatedLoadIncompletenessReason.UNSPECIFIED_BODY_WEIGHT_PARTICIPATION,
            )
        }
    }
}

internal fun calculateEstimatedSetLoad(
    result: SetResult,
    participation: BodyWeightParticipation,
    weightRecordingMethod: WeightRecordingMethod?,
    bodyWeightKg: Double?,
    isPerSideSet: Boolean = false,
): EstimatedSetLoad {
    require(result.isValid()) { "Invalid set result: $result" }
    val sideMultiplier = if (isPerSideSet) 2 else 1
    val (weightKg, reps) = when (result) {
        is SetResult.WeightAndReps -> result.weightKg to result.repetitions
        is SetResult.Reps -> null to result.repetitions
        is SetResult.Duration, is SetResult.Distance -> return EstimatedSetLoad(
            perRepLoadKg = null,
            tonnageKg = null,
            isComplete = true,
            isLowerBound = false,
            incompletenessReason = null,
        )
    }
    val perRep = calculateEstimatedPerRepLoad(
        exerciseType = result.type,
        participation = participation,
        weightRecordingMethod = weightRecordingMethod,
        weightKg = weightKg,
        bodyWeightKg = bodyWeightKg,
        isPerSideSet = isPerSideSet,
    )
    val tonnage = perRep.perRepLoadKg?.let { it * reps * sideMultiplier }
    return perRep.copy(tonnageKg = tonnage)
}

internal fun calculateWorkoutEstimatedTonnage(
    exercises: List<WorkoutExercise>,
    bodyWeightKg: Double?,
): WorkoutEstimatedTonnage {
    var totalApplicableSets = 0
    var completeSets = 0
    var hasKnownLoad = false
    var totalTonnage = 0.0
    val incompleteExercises = mutableListOf<IncompleteEstimatedExercise>()

    for (exercise in exercises) {
        if (exercise.type != ExerciseType.WEIGHT_AND_REPS && exercise.type != ExerciseType.REPS) {
            continue
        }
        val participation = exercise.snapshot?.bodyWeightParticipation ?: BodyWeightParticipation.UNSPECIFIED
        val method = exercise.snapshot?.weightRecordingMethod
            ?: if (exercise.type == ExerciseType.WEIGHT_AND_REPS) WeightRecordingMethod.TOTAL_WEIGHT else null
        val isPerSideSet = exercise.snapshot?.isPerSideSet == true

        var exerciseIncompleteCount = 0
        var exerciseIncompleteReason: EstimatedLoadIncompletenessReason? = null

        for (set in exercise.sets) {
            if (!set.result.isValid()) continue
            totalApplicableSets++
            val load = calculateEstimatedSetLoad(
                result = set.result,
                participation = participation,
                weightRecordingMethod = method,
                bodyWeightKg = bodyWeightKg,
                isPerSideSet = isPerSideSet,
            )
            if (load.isComplete) {
                completeSets++
            } else {
                exerciseIncompleteCount++
                if (exerciseIncompleteReason == null) {
                    exerciseIncompleteReason = load.incompletenessReason
                }
            }
            if (load.tonnageKg != null && (load.isComplete || load.isLowerBound)) {
                if (load.tonnageKg > 0.0 || (exercise.type == ExerciseType.WEIGHT_AND_REPS && method != WeightRecordingMethod.ASSISTANCE)) {
                    hasKnownLoad = true
                    totalTonnage += load.tonnageKg
                }
            }
        }

        if (exerciseIncompleteCount > 0 && exerciseIncompleteReason != null) {
            incompleteExercises += IncompleteEstimatedExercise(
                exerciseId = exercise.id,
                exerciseName = exercise.name,
                reason = exerciseIncompleteReason,
                incompleteSets = exerciseIncompleteCount,
            )
        }
    }

    val isComplete = completeSets == totalApplicableSets
    val tonnageKg = if (hasKnownLoad) totalTonnage else null
    val isLowerBound = !isComplete && tonnageKg != null

    return WorkoutEstimatedTonnage(
        tonnageKg = tonnageKg,
        isComplete = isComplete,
        isLowerBound = isLowerBound,
        completeSets = completeSets,
        totalApplicableSets = totalApplicableSets,
        incompleteExercises = incompleteExercises,
    )
}

internal fun formatEstimatedLoadFormula(formula: EstimatedLoadFormula): String {
    val bw = formatDecimal(formula.bodyWeightKg)
    return when {
        formula.isAssistance ->
            "$bw кг массы тела − ${formatDecimal(formula.externalWeightKg)} кг помощи"
        formula.externalWeightKg > 0.0 && formula.isPairedImplement ->
            "$bw кг массы тела + 2 × ${formatDecimal(formula.externalWeightKg / 2.0)} кг отягощения"
        formula.externalWeightKg > 0.0 ->
            "$bw кг массы тела + ${formatDecimal(formula.externalWeightKg)} кг отягощения"
        else ->
            "$bw кг массы тела"
    }
}

internal fun formatAssistanceExceedsBodyWeightExplanation(
    bodyWeightKg: Double,
    assistanceKg: Double,
): String =
    "Помощь (${formatDecimal(assistanceKg)} кг) не меньше массы тела (${formatDecimal(bodyWeightKg)} кг) — расчётная нагрузка не определена."
