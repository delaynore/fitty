package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToLong

internal enum class DynamicsExerciseMode(val label: String) {
    BY_WORKOUT("По тренировкам"),
    BY_WEEK("По неделям"),
}

internal sealed interface DynamicsExerciseWorkoutBaseline {
    data object PreviousWorkout : DynamicsExerciseWorkoutBaseline
    data class ManualWorkout(val sessionId: Long) : DynamicsExerciseWorkoutBaseline
}

internal enum class DynamicsExerciseMetric(
    val label: String,
    val chartType: DynamicsChartType,
    val aggregation: DynamicsMetricAggregation = DynamicsMetricAggregation.SUM,
) {
    E1RM("e1RM", DynamicsChartType.LINE, DynamicsMetricAggregation.AVERAGE_OR_PEAK),
    MAX_WEIGHT("Макс. вес", DynamicsChartType.LINE, DynamicsMetricAggregation.AVERAGE_OR_PEAK),
    MAX_ADDED_WEIGHT("Макс. доп. вес", DynamicsChartType.LINE, DynamicsMetricAggregation.AVERAGE_OR_PEAK),
    MIN_ASSISTANCE("Мин. помощь", DynamicsChartType.LINE, DynamicsMetricAggregation.AVERAGE_OR_PEAK),
    EXTERNAL_TONNAGE("Тоннаж", DynamicsChartType.BAR, DynamicsMetricAggregation.SUM),
    MAX_REPS("Макс. повторений", DynamicsChartType.LINE, DynamicsMetricAggregation.AVERAGE_OR_PEAK),
    TOTAL_REPS("Суммарные повторения", DynamicsChartType.BAR, DynamicsMetricAggregation.SUM),
    MAX_DISTANCE("Макс. дистанция", DynamicsChartType.LINE, DynamicsMetricAggregation.AVERAGE_OR_PEAK),
    TOTAL_DISTANCE("Суммарная дистанция", DynamicsChartType.BAR, DynamicsMetricAggregation.SUM),
    MAX_DURATION("Макс. время", DynamicsChartType.LINE, DynamicsMetricAggregation.AVERAGE_OR_PEAK),
    TOTAL_DURATION("Суммарное время", DynamicsChartType.BAR, DynamicsMetricAggregation.SUM),
    WORKOUTS("Тренировки", DynamicsChartType.BAR, DynamicsMetricAggregation.SUM),
    SETS("Подходы", DynamicsChartType.BAR, DynamicsMetricAggregation.SUM),
    ;

    val isPeakMetric: Boolean
        get() = aggregation == DynamicsMetricAggregation.AVERAGE_OR_PEAK
}

internal data class DynamicsExerciseOption(
    val key: String,
    val displayName: String,
    val type: ExerciseType,
    val weightRecordingMethod: WeightRecordingMethod?,
    val workoutCount: Int,
    val lastPerformedAtMillis: Long,
)

internal data class DynamicsExercisePeakDetail(
    val sessionId: Long,
    val finishedAtMillis: Long,
    val dayName: String,
    val programName: String,
    val setResult: SetResult,
    val formattedSet: String,
    val metricValue: Double,
    val achievementCount: Int,
)

internal data class DynamicsExerciseMetrics(
    val e1rmKg: Double? = null,
    val maxWeightKg: Double? = null,
    val maxAddedWeightKg: Double? = null,
    val minAssistanceKg: Double? = null,
    val externalTonnageKg: Double = 0.0,
    val maxReps: Int? = null,
    val totalReps: Int = 0,
    val maxDistanceMeters: Double? = null,
    val totalDistanceMeters: Double = 0.0,
    val maxDurationSeconds: Int? = null,
    val totalDurationSeconds: Int = 0,
    val workouts: Int = 0,
    val sets: Int = 0,
) {
    fun valueOf(metric: DynamicsExerciseMetric): Double? = when (metric) {
        DynamicsExerciseMetric.E1RM -> e1rmKg
        DynamicsExerciseMetric.MAX_WEIGHT -> maxWeightKg
        DynamicsExerciseMetric.MAX_ADDED_WEIGHT -> maxAddedWeightKg
        DynamicsExerciseMetric.MIN_ASSISTANCE -> minAssistanceKg
        DynamicsExerciseMetric.EXTERNAL_TONNAGE -> externalTonnageKg
        DynamicsExerciseMetric.MAX_REPS -> maxReps?.toDouble()
        DynamicsExerciseMetric.TOTAL_REPS -> totalReps.toDouble()
        DynamicsExerciseMetric.MAX_DISTANCE -> maxDistanceMeters
        DynamicsExerciseMetric.TOTAL_DISTANCE -> totalDistanceMeters
        DynamicsExerciseMetric.MAX_DURATION -> maxDurationSeconds?.toDouble()
        DynamicsExerciseMetric.TOTAL_DURATION -> totalDurationSeconds.toDouble()
        DynamicsExerciseMetric.WORKOUTS -> workouts.toDouble()
        DynamicsExerciseMetric.SETS -> sets.toDouble()
    }
}

internal data class DynamicsExerciseSnapshotSeries(
    val key: String,
    val label: String,
    val type: ExerciseType,
    val weightRecordingMethod: WeightRecordingMethod?,
    val isPerSideSet: Boolean,
    val machineStartingResistanceMode: MachineStartingResistanceMode,
    val workoutCount: Int,
    val lastPerformedAtMillis: Long,
)

internal enum class DynamicsExerciseProgressStatus {
    COMPARED,
    NO_COMPATIBLE_BASELINE,
    LIGHTENED,
    LIGHTENED_BASELINE,
    WEEK_VARIANT_MISMATCH,
}

internal data class DynamicsExerciseProgressEvaluation(
    val status: DynamicsExerciseProgressStatus,
    val baselineSessionId: Long? = null,
    val baselineDate: LocalDate? = null,
    val baselineDayName: String? = null,
    val isSameTrainingDay: Boolean = false,
    val peakTrend: ComparisonTrend? = null,
    val totalTrend: ComparisonTrend? = null,
    val oneRmDeltaKg: Int? = null,
)

internal data class DynamicsExerciseWorkoutPoint(
    val sessionId: Long,
    val finishedAtMillis: Long,
    val localDate: LocalDate,
    val dayName: String,
    val programName: String,
    val weekVariant: WeekVariant,
    val isLightened: Boolean,
    val metrics: DynamicsExerciseMetrics,
    val value: Double?,
    val peakByMetric: Map<DynamicsExerciseMetric, DynamicsExercisePeakDetail>,
    val comparisonByMetric: Map<DynamicsExerciseMetric, DynamicsWeekComparison>,
    val tonnage: TonnageComparison? = null,
    val peakEstimatedLoadKg: Double? = null,
    val bodyWeightLoadIncrease: BodyWeightLoadIncrease? = null,
    val progressEvaluation: DynamicsExerciseProgressEvaluation = DynamicsExerciseProgressEvaluation(
        status = DynamicsExerciseProgressStatus.NO_COMPATIBLE_BASELINE,
    ),
) {
    fun metricValue(metric: DynamicsExerciseMetric): Double? = metrics.valueOf(metric)
}

internal data class DynamicsExerciseWeekPoint(
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val isCurrentWeek: Boolean,
    val isIncompleteCurrentWeek: Boolean,
    val isFirstHistoryWeek: Boolean,
    val metrics: DynamicsExerciseMetrics,
    val value: Double?,
    val workouts: List<WeeklyWorkoutEntry>,
    val peakByMetric: Map<DynamicsExerciseMetric, DynamicsExercisePeakDetail>,
    val comparisonByMetric: Map<DynamicsExerciseMetric, DynamicsWeekComparison>,
    val programNames: List<String> = emptyList(),
    val hasProgramSwitch: Boolean = false,
    val weekVariants: Set<WeekVariant> = emptySet(),
    val hasMixedWeekVariants: Boolean = false,
    val hasLightenedSession: Boolean = false,
    val tonnage: TonnageComparison? = null,
    val peakEstimatedLoadKg: Double? = null,
    val bodyWeightLoadIncrease: BodyWeightLoadIncrease? = null,
) {
    fun metricValue(metric: DynamicsExerciseMetric): Double? = metrics.valueOf(metric)
}

internal data class ExerciseDynamicsSeries(
    val exercise: DynamicsExerciseOption,
    val mode: DynamicsExerciseMode,
    val period: DynamicsPeriod,
    val availableMetrics: List<DynamicsExerciseMetric>,
    val selectedMetric: DynamicsExerciseMetric,
    val today: LocalDate,
    val currentWeekStart: LocalDate,
    val windowEndWeekStart: LocalDate,
    val firstHistoryWeekStart: LocalDate?,
    val isFirstHistoryWeekIncomplete: Boolean,
    val workoutPoints: List<DynamicsExerciseWorkoutPoint>,
    val weekPoints: List<DynamicsExerciseWeekPoint>,
    val workoutBaseline: DynamicsExerciseWorkoutBaseline,
    val weekBaseline: DynamicsComparisonBaseline,
    val weekVariantFilter: WeekVariant? = null,
    val visiblePeriodAverage: Double? = null,
    val availableHistoryWeeks: List<LocalDate> = emptyList(),
    val availableWorkouts: List<DynamicsExerciseWorkoutPoint> = emptyList(),
    val snapshotSeries: List<DynamicsExerciseSnapshotSeries> = emptyList(),
    val selectedSnapshotSeriesKey: String? = null,
) {
    val hasMultipleSnapshotSeries: Boolean
        get() = snapshotSeries.size > 1

    val metricCategory: DynamicsExerciseMetricCategory
        get() {
            val active = snapshotSeries.firstOrNull { it.key == selectedSnapshotSeriesKey }
                ?: snapshotSeries.firstOrNull()
            return DynamicsExerciseMetricCategory.of(
                type = active?.type ?: exercise.type,
                weightRecordingMethod = active?.weightRecordingMethod ?: exercise.weightRecordingMethod,
            )
        }

    val isViewingCurrentPeriod: Boolean
        get() = !windowEndWeekStart.isBefore(currentWeekStart)
}

internal fun dynamicsExerciseKeyOf(exercise: WorkoutExercise): String {
    val variantId = exercise.catalogVariantId?.trim()?.takeIf(String::isNotEmpty)
    if (variantId != null) return "variant:$variantId"
    val exerciseId = exercise.catalogExerciseId?.trim()?.takeIf(String::isNotEmpty)
    if (exerciseId != null) return "exercise:$exerciseId"
    val normalized = exercise.name.trim().lowercase().replace(Regex("\\s+"), " ")
    return "name:$normalized:${exercise.type.name}"
}

internal fun listDynamicsExerciseOptions(
    completedWorkouts: Iterable<WorkoutSession>,
): List<DynamicsExerciseOption> {
    data class Acc(
        var displayName: String,
        var type: ExerciseType,
        var method: WeightRecordingMethod?,
        val sessionIds: MutableSet<Long>,
        var lastFinishedAtMillis: Long,
    )

    val byKey = LinkedHashMap<String, Acc>()
    completedWorkouts.forEach { session ->
        val finishedAtMillis = session.summary.finishedAtMillis ?: return@forEach
        session.exercises.forEach { exercise ->
            val hasValidSet = exercise.sets.any { it.result.isValid() }
            if (!hasValidSet) return@forEach
            val key = dynamicsExerciseKeyOf(exercise)
            val method = exercise.effectiveWeightRecordingMethod()
            val existing = byKey[key]
            if (existing == null) {
                byKey[key] = Acc(
                    displayName = exercise.name,
                    type = exercise.type,
                    method = method,
                    sessionIds = mutableSetOf(session.summary.id),
                    lastFinishedAtMillis = finishedAtMillis,
                )
            } else {
                existing.sessionIds.add(session.summary.id)
                if (finishedAtMillis >= existing.lastFinishedAtMillis) {
                    existing.displayName = exercise.name
                    existing.type = exercise.type
                    existing.method = method
                    existing.lastFinishedAtMillis = finishedAtMillis
                }
            }
        }
    }

    return byKey.entries
        .map { (key, acc) ->
            DynamicsExerciseOption(
                key = key,
                displayName = acc.displayName,
                type = acc.type,
                weightRecordingMethod = acc.method,
                workoutCount = acc.sessionIds.size,
                lastPerformedAtMillis = acc.lastFinishedAtMillis,
            )
        }
        .sortedWith(
            compareByDescending<DynamicsExerciseOption> { it.lastPerformedAtMillis }
                .thenBy { it.displayName.lowercase() },
        )
}

internal fun availableExerciseMetrics(
    type: ExerciseType,
    weightRecordingMethod: WeightRecordingMethod?,
): List<DynamicsExerciseMetric> = when (type) {
    ExerciseType.WEIGHT_AND_REPS -> when (weightRecordingMethod) {
        WeightRecordingMethod.ADDED_WEIGHT -> listOf(
            DynamicsExerciseMetric.MAX_ADDED_WEIGHT,
            DynamicsExerciseMetric.EXTERNAL_TONNAGE,
            DynamicsExerciseMetric.TOTAL_REPS,
            DynamicsExerciseMetric.WORKOUTS,
            DynamicsExerciseMetric.SETS,
        )
        WeightRecordingMethod.ASSISTANCE -> listOf(
            DynamicsExerciseMetric.MIN_ASSISTANCE,
            DynamicsExerciseMetric.EXTERNAL_TONNAGE,
            DynamicsExerciseMetric.TOTAL_REPS,
            DynamicsExerciseMetric.WORKOUTS,
            DynamicsExerciseMetric.SETS,
        )
        else -> listOf(
            DynamicsExerciseMetric.E1RM,
            DynamicsExerciseMetric.MAX_WEIGHT,
            DynamicsExerciseMetric.EXTERNAL_TONNAGE,
            DynamicsExerciseMetric.WORKOUTS,
            DynamicsExerciseMetric.SETS,
        )
    }
    ExerciseType.REPS -> listOf(
        DynamicsExerciseMetric.MAX_REPS,
        DynamicsExerciseMetric.EXTERNAL_TONNAGE,
        DynamicsExerciseMetric.TOTAL_REPS,
        DynamicsExerciseMetric.WORKOUTS,
        DynamicsExerciseMetric.SETS,
    )
    ExerciseType.DISTANCE -> listOf(
        DynamicsExerciseMetric.MAX_DISTANCE,
        DynamicsExerciseMetric.TOTAL_DISTANCE,
        DynamicsExerciseMetric.WORKOUTS,
        DynamicsExerciseMetric.SETS,
    )
    ExerciseType.DURATION -> listOf(
        DynamicsExerciseMetric.MAX_DURATION,
        DynamicsExerciseMetric.TOTAL_DURATION,
        DynamicsExerciseMetric.WORKOUTS,
        DynamicsExerciseMetric.SETS,
    )
}

private fun resolveDefaultExerciseMetric(
    completedWorkouts: Iterable<WorkoutSession>,
    exerciseKey: String,
    availableMetrics: List<DynamicsExerciseMetric>,
    snapshotSeriesKey: String?,
    oneRmFormula: OneRmFormula,
): DynamicsExerciseMetric {
    if (availableMetrics.first() != DynamicsExerciseMetric.E1RM) {
        return availableMetrics.first()
    }
    val hasEligibleE1rmSet = completedWorkouts.any { session ->
        session.exercises.any { exercise ->
            dynamicsExerciseKeyOf(exercise) == exerciseKey &&
                (snapshotSeriesKey == null || snapshotSeriesKeyOf(exercise) == snapshotSeriesKey) &&
                exercise.sets.any { set ->
                    val res = set.result
                    res is SetResult.WeightAndReps &&
                        res.isValid() &&
                        res.repetitions in 1..COMPARISON_ONE_RM_MAX_REPS &&
                        oneRmFormula.calculateOneRm(res.weightKg, res.repetitions) != null
                }
        }
    }
    return if (hasEligibleE1rmSet) {
        DynamicsExerciseMetric.E1RM
    } else {
        DynamicsExerciseMetric.MAX_WEIGHT
    }
}

private data class ExerciseSessionMatch(
    val session: WorkoutSession,
    val finishedAtMillis: Long,
    val exercises: List<WorkoutExercise>,
    val localDate: LocalDate,
    val weekStart: LocalDate,
)

private data class PeakCandidate(
    val sessionId: Long,
    val finishedAtMillis: Long,
    val setPosition: Int,
    val dayName: String,
    val programName: String,
    val result: SetResult,
    val metricValue: Double,
    val reps: Int,
)

private fun choosePeak(
    candidates: List<PeakCandidate>,
    minimize: Boolean = false,
): DynamicsExercisePeakDetail? {
    if (candidates.isEmpty()) return null
    val bestValue = if (minimize) {
        candidates.minOf { it.metricValue }
    } else {
        candidates.maxOf { it.metricValue }
    }
    val tied = candidates.filter { abs(it.metricValue - bestValue) < DELTA_EPSILON }
    val winner = tied.maxWithOrNull(
        compareBy<PeakCandidate> { it.reps }
            .thenBy { it.finishedAtMillis }
            .thenBy { it.setPosition },
    ) ?: return null
    return DynamicsExercisePeakDetail(
        sessionId = winner.sessionId,
        finishedAtMillis = winner.finishedAtMillis,
        dayName = winner.dayName,
        programName = winner.programName,
        setResult = winner.result,
        formattedSet = formatHistorySetResult(winner.result),
        metricValue = winner.metricValue,
        achievementCount = tied.size,
    )
}

private data class AggregatedExerciseData(
    val metrics: DynamicsExerciseMetrics,
    val peaks: Map<DynamicsExerciseMetric, DynamicsExercisePeakDetail>,
)

private fun aggregateExerciseMatches(
    matches: List<ExerciseSessionMatch>,
    method: WeightRecordingMethod?,
    oneRmFormula: OneRmFormula,
): AggregatedExerciseData {
    if (matches.isEmpty()) {
        return AggregatedExerciseData(
            metrics = DynamicsExerciseMetrics(),
            peaks = emptyMap(),
        )
    }

    val e1rmCandidates = mutableListOf<PeakCandidate>()
    val maxWeightCandidates = mutableListOf<PeakCandidate>()
    val maxAddedWeightCandidates = mutableListOf<PeakCandidate>()
    val minAssistanceCandidates = mutableListOf<PeakCandidate>()
    val maxRepsCandidates = mutableListOf<PeakCandidate>()
    val maxDistanceCandidates = mutableListOf<PeakCandidate>()
    val maxDurationCandidates = mutableListOf<PeakCandidate>()

    var externalTonnageKg = 0.0
    var totalReps = 0
    var totalDistanceMeters = 0.0
    var totalDurationSeconds = 0
    var totalSets = 0

    matches.forEach { match ->
        val summary = match.session.summary
        match.exercises.forEach { exercise ->
            val effectiveMethod = exercise.effectiveWeightRecordingMethod() ?: method
            val isPerSide = exercise.snapshot?.isPerSideSet == true
            val sideMultiplier = if (isPerSide) 2 else 1
            exercise.sets.forEach { loggedSet ->
                val result = loggedSet.result
                if (!result.isValid()) return@forEach
                totalSets += 1
                when (result) {
                    is SetResult.WeightAndReps -> {
                        totalReps += result.repetitions * sideMultiplier
                        if (effectiveMethod == WeightRecordingMethod.ASSISTANCE) {
                            minAssistanceCandidates.add(
                                PeakCandidate(
                                    sessionId = summary.id,
                                    finishedAtMillis = match.finishedAtMillis,
                                    setPosition = loggedSet.position,
                                    dayName = summary.dayName,
                                    programName = summary.programName,
                                    result = result,
                                    metricValue = result.weightKg,
                                    reps = result.repetitions,
                                ),
                            )
                        } else {
                            val tonnageMethod = effectiveMethod ?: WeightRecordingMethod.TOTAL_WEIGHT
                            externalTonnageKg += calculateExternalTonnageKg(
                                result = result,
                                weightRecordingMethod = tonnageMethod,
                                isPerSideSet = isPerSide,
                            )
                            if (effectiveMethod == WeightRecordingMethod.ADDED_WEIGHT) {
                                maxAddedWeightCandidates.add(
                                    PeakCandidate(
                                        sessionId = summary.id,
                                        finishedAtMillis = match.finishedAtMillis,
                                        setPosition = loggedSet.position,
                                        dayName = summary.dayName,
                                        programName = summary.programName,
                                        result = result,
                                        metricValue = result.weightKg,
                                        reps = result.repetitions,
                                    ),
                                )
                            } else {
                                maxWeightCandidates.add(
                                    PeakCandidate(
                                        sessionId = summary.id,
                                        finishedAtMillis = match.finishedAtMillis,
                                        setPosition = loggedSet.position,
                                        dayName = summary.dayName,
                                        programName = summary.programName,
                                        result = result,
                                        metricValue = result.weightKg,
                                        reps = result.repetitions,
                                    ),
                                )
                                if (result.repetitions in 1..COMPARISON_ONE_RM_MAX_REPS) {
                                    val oneRm = oneRmFormula.calculateOneRm(
                                        weightKg = result.weightKg,
                                        reps = result.repetitions,
                                    )
                                    if (oneRm != null) {
                                        e1rmCandidates.add(
                                            PeakCandidate(
                                                sessionId = summary.id,
                                                finishedAtMillis = match.finishedAtMillis,
                                                setPosition = loggedSet.position,
                                                dayName = summary.dayName,
                                                programName = summary.programName,
                                                result = result,
                                                metricValue = oneRm,
                                                reps = result.repetitions,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    is SetResult.Reps -> {
                        totalReps += result.repetitions * sideMultiplier
                        maxRepsCandidates.add(
                            PeakCandidate(
                                sessionId = summary.id,
                                finishedAtMillis = match.finishedAtMillis,
                                setPosition = loggedSet.position,
                                dayName = summary.dayName,
                                programName = summary.programName,
                                result = result,
                                metricValue = result.repetitions.toDouble(),
                                reps = result.repetitions,
                            ),
                        )
                    }
                    is SetResult.Distance -> {
                        totalDistanceMeters += result.meters
                        maxDistanceCandidates.add(
                            PeakCandidate(
                                sessionId = summary.id,
                                finishedAtMillis = match.finishedAtMillis,
                                setPosition = loggedSet.position,
                                dayName = summary.dayName,
                                programName = summary.programName,
                                result = result,
                                metricValue = result.meters,
                                reps = 0,
                            ),
                        )
                    }
                    is SetResult.Duration -> {
                        totalDurationSeconds += result.seconds * sideMultiplier
                        maxDurationCandidates.add(
                            PeakCandidate(
                                sessionId = summary.id,
                                finishedAtMillis = match.finishedAtMillis,
                                setPosition = loggedSet.position,
                                dayName = summary.dayName,
                                programName = summary.programName,
                                result = result,
                                metricValue = result.seconds.toDouble(),
                                reps = 0,
                            ),
                        )
                    }
                }
            }
        }
    }

    val peaks = buildMap {
        choosePeak(e1rmCandidates)?.let { put(DynamicsExerciseMetric.E1RM, it) }
        choosePeak(maxWeightCandidates)?.let { put(DynamicsExerciseMetric.MAX_WEIGHT, it) }
        choosePeak(maxAddedWeightCandidates)?.let { put(DynamicsExerciseMetric.MAX_ADDED_WEIGHT, it) }
        choosePeak(minAssistanceCandidates, minimize = true)?.let {
            put(DynamicsExerciseMetric.MIN_ASSISTANCE, it)
        }
        choosePeak(maxRepsCandidates)?.let { put(DynamicsExerciseMetric.MAX_REPS, it) }
        choosePeak(maxDistanceCandidates)?.let { put(DynamicsExerciseMetric.MAX_DISTANCE, it) }
        choosePeak(maxDurationCandidates)?.let { put(DynamicsExerciseMetric.MAX_DURATION, it) }
    }

    val metrics = DynamicsExerciseMetrics(
        e1rmKg = peaks[DynamicsExerciseMetric.E1RM]?.metricValue,
        maxWeightKg = peaks[DynamicsExerciseMetric.MAX_WEIGHT]?.metricValue,
        maxAddedWeightKg = peaks[DynamicsExerciseMetric.MAX_ADDED_WEIGHT]?.metricValue,
        minAssistanceKg = peaks[DynamicsExerciseMetric.MIN_ASSISTANCE]?.metricValue,
        externalTonnageKg = externalTonnageKg,
        maxReps = peaks[DynamicsExerciseMetric.MAX_REPS]?.metricValue?.roundToLong()?.toInt(),
        totalReps = totalReps,
        maxDistanceMeters = peaks[DynamicsExerciseMetric.MAX_DISTANCE]?.metricValue,
        totalDistanceMeters = totalDistanceMeters,
        maxDurationSeconds = peaks[DynamicsExerciseMetric.MAX_DURATION]?.metricValue?.roundToLong()?.toInt(),
        totalDurationSeconds = totalDurationSeconds,
        workouts = matches.size,
        sets = totalSets,
    )

    return AggregatedExerciseData(metrics = metrics, peaks = peaks)
}

internal fun snapshotSeriesKeyOf(exercise: WorkoutExercise): String {
    val method = exercise.effectiveWeightRecordingMethod()
    val isPerSide = exercise.snapshot?.isPerSideSet ?: false
    val resistanceMode =
        exercise.snapshot?.machineStartingResistanceMode ?: MachineStartingResistanceMode.FULL_WEIGHT
    return "${exercise.type.name}|${method?.name ?: "NONE"}|$isPerSide|${resistanceMode.name}"
}

private fun formatSnapshotSeriesLabel(
    type: ExerciseType,
    method: WeightRecordingMethod?,
    isPerSideSet: Boolean,
    machineStartingResistanceMode: MachineStartingResistanceMode,
): String = buildString {
    when (type) {
        ExerciseType.WEIGHT_AND_REPS -> append(
            when (method) {
                WeightRecordingMethod.TOTAL_WEIGHT, null -> "Общий вес"
                WeightRecordingMethod.WEIGHT_PER_IMPLEMENT -> "Вес на снаряд"
                WeightRecordingMethod.MACHINE_LOAD -> "Тренажёр"
                WeightRecordingMethod.ADDED_WEIGHT -> "Доп. вес"
                WeightRecordingMethod.ASSISTANCE -> "Помощь"
            },
        )
        ExerciseType.REPS -> append("Повторения")
        ExerciseType.DISTANCE -> append("Дистанция")
        ExerciseType.DURATION -> append("Время")
    }
    if (isPerSideSet) {
        append(" · на сторону")
    }
    if (machineStartingResistanceMode == MachineStartingResistanceMode.PLATES_ONLY) {
        append(" · только блины")
    }
}

internal fun listExerciseSnapshotSeries(
    completedWorkouts: Iterable<WorkoutSession>,
    exerciseKey: String,
): List<DynamicsExerciseSnapshotSeries> {
    data class Acc(
        val type: ExerciseType,
        val method: WeightRecordingMethod?,
        val isPerSideSet: Boolean,
        val resistanceMode: MachineStartingResistanceMode,
        val sessionIds: MutableSet<Long>,
        var lastFinishedAtMillis: Long,
    )

    val byKey = LinkedHashMap<String, Acc>()
    completedWorkouts.forEach { session ->
        val finishedAtMillis = session.summary.finishedAtMillis ?: return@forEach
        session.exercises.forEach { exercise ->
            if (dynamicsExerciseKeyOf(exercise) != exerciseKey) return@forEach
            if (exercise.sets.none { it.result.isValid() }) return@forEach
            val sKey = snapshotSeriesKeyOf(exercise)
            val method = exercise.effectiveWeightRecordingMethod()
            val isPerSide = exercise.snapshot?.isPerSideSet ?: false
            val resistanceMode = exercise.snapshot?.machineStartingResistanceMode
                ?: MachineStartingResistanceMode.FULL_WEIGHT
            val existing = byKey[sKey]
            if (existing == null) {
                byKey[sKey] = Acc(
                    type = exercise.type,
                    method = method,
                    isPerSideSet = isPerSide,
                    resistanceMode = resistanceMode,
                    sessionIds = mutableSetOf(session.summary.id),
                    lastFinishedAtMillis = finishedAtMillis,
                )
            } else {
                existing.sessionIds.add(session.summary.id)
                if (finishedAtMillis > existing.lastFinishedAtMillis) {
                    existing.lastFinishedAtMillis = finishedAtMillis
                }
            }
        }
    }

    return byKey.entries
        .map { (key, acc) ->
            DynamicsExerciseSnapshotSeries(
                key = key,
                label = formatSnapshotSeriesLabel(
                    type = acc.type,
                    method = acc.method,
                    isPerSideSet = acc.isPerSideSet,
                    machineStartingResistanceMode = acc.resistanceMode,
                ),
                type = acc.type,
                weightRecordingMethod = acc.method,
                isPerSideSet = acc.isPerSideSet,
                machineStartingResistanceMode = acc.resistanceMode,
                workoutCount = acc.sessionIds.size,
                lastPerformedAtMillis = acc.lastFinishedAtMillis,
            )
        }
        .sortedWith(
            compareByDescending<DynamicsExerciseSnapshotSeries> { it.lastPerformedAtMillis }
                .thenBy { it.label },
        )
}

internal fun calculateExerciseDynamicsSeries(
    completedWorkouts: Iterable<WorkoutSession>,
    exerciseKey: String,
    mode: DynamicsExerciseMode = DynamicsExerciseMode.BY_WORKOUT,
    period: DynamicsPeriod = DynamicsPeriod.DEFAULT,
    selectedMetric: DynamicsExerciseMetric? = null,
    savedMetricsByCategory: Map<DynamicsExerciseMetricCategory, DynamicsExerciseMetric> = emptyMap(),
    selectedSnapshotSeriesKey: String? = null,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
    windowEndWeekStart: LocalDate = calendarWeekStart(today),
    workoutBaseline: DynamicsExerciseWorkoutBaseline = DynamicsExerciseWorkoutBaseline.PreviousWorkout,
    weekBaseline: DynamicsComparisonBaseline = DynamicsComparisonBaseline.PreviousWeek,
    weekVariantFilter: WeekVariant? = null,
    oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
    measurements: List<BodyMeasurementEntry> = emptyList(),
): ExerciseDynamicsSeries {
    val allWorkoutsList = completedWorkouts.toList()
    val option = listDynamicsExerciseOptions(allWorkoutsList).firstOrNull { it.key == exerciseKey }
        ?: DynamicsExerciseOption(
            key = exerciseKey,
            displayName = "",
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = null,
            workoutCount = 0,
            lastPerformedAtMillis = 0L,
        )
    val snapshotSeriesList = listExerciseSnapshotSeries(allWorkoutsList, exerciseKey)
    val effectiveSnapshotSeries = snapshotSeriesList.firstOrNull { it.key == selectedSnapshotSeriesKey }
        ?: snapshotSeriesList.firstOrNull()
    val effectiveType = effectiveSnapshotSeries?.type ?: option.type
    val effectiveMethod = effectiveSnapshotSeries?.weightRecordingMethod ?: option.weightRecordingMethod
    val availableMetrics = availableExerciseMetrics(effectiveType, effectiveMethod)
    val defaultMetricForSeries = resolveDefaultExerciseMetric(
        completedWorkouts = allWorkoutsList,
        exerciseKey = exerciseKey,
        availableMetrics = availableMetrics,
        snapshotSeriesKey = effectiveSnapshotSeries?.key,
        oneRmFormula = oneRmFormula,
    )
    val metricCategory = DynamicsExerciseMetricCategory.of(effectiveType, effectiveMethod)
    val effectiveMetric = selectedMetric?.takeIf { it in availableMetrics }
        ?: savedMetricsByCategory[metricCategory]?.takeIf { it in availableMetrics }
        ?: defaultMetricForSeries

    val currentWeekStart = calendarWeekStart(today)
    val effectiveWindowEnd = calendarWeekStart(windowEndWeekStart).let {
        if (it.isAfter(currentWeekStart)) currentWeekStart else it
    }
    val windowStart = effectiveWindowEnd.minusWeeks(period.weeks - 1L)
    val windowEndDate = effectiveWindowEnd.plusDays(6)

    val allMatches = allWorkoutsList
        .mapNotNull { session ->
            if (weekVariantFilter != null && session.summary.weekVariant != weekVariantFilter) {
                return@mapNotNull null
            }
            val matchingExercises = session.exercises.filter { exercise ->
                dynamicsExerciseKeyOf(exercise) == exerciseKey &&
                    (effectiveSnapshotSeries == null || snapshotSeriesKeyOf(exercise) == effectiveSnapshotSeries.key) &&
                    exercise.sets.any { it.result.isValid() }
            }
            if (matchingExercises.isEmpty()) return@mapNotNull null
            val finishedAtMillis = session.summary.finishedAtMillis ?: return@mapNotNull null
            val localDate = Instant.ofEpochMilli(finishedAtMillis)
                .atZone(zoneId)
                .toLocalDate()
            ExerciseSessionMatch(
                session = session,
                finishedAtMillis = finishedAtMillis,
                exercises = matchingExercises,
                localDate = localDate,
                weekStart = calendarWeekStart(localDate),
            )
        }
        .sortedBy { it.finishedAtMillis }

    val firstHistoryDate = allMatches.firstOrNull()?.localDate
    val firstHistoryWeekStart = firstHistoryDate?.let(::calendarWeekStart)
    val isFirstHistoryWeekIncomplete = firstHistoryDate != null &&
        firstHistoryDate.dayOfWeek != DayOfWeek.MONDAY

    // Reuse #249 exercise comparison rules on compatible sessions for separate progress evaluation.
    val representativeTarget = allMatches.lastOrNull()?.exercises?.firstOrNull()
    val progressComparisonsBySessionId: Map<Long, ExerciseWorkoutComparison> =
        if (representativeTarget != null) {
            val compatibleSessions = allMatches.map { match ->
                match.session.copy(exercises = match.exercises)
            }
            compareExerciseWorkouts(
                completed = compatibleSessions,
                target = representativeTarget,
                oneRmFormula = oneRmFormula,
            ).associateBy { it.sessionId }
        } else {
            emptyMap()
        }
    val matchBySessionId = allMatches.associateBy { it.session.summary.id }

    // Build all workout points (for manual workout baseline picker and previous-workout lookup)
    val rawWorkoutData = allMatches.map { match ->
        match to aggregateExerciseMatches(listOf(match), effectiveMethod, oneRmFormula)
    }
    val scopedSessions = allMatches.associate { match ->
        val exercises = match.exercises.map { exercise ->
            exercise.copy(sets = exercise.sets.filter { it.result.isValid() })
        }
        match.session.summary.id to match.session.copy(exercises = exercises)
    }
    val estimatedPeaks = scopedSessions.mapValues { (_, session) ->
        val bodyWeight = session.bodyWeightKg(measurements)
        session.exercises.maxOfOrNull { exercise ->
            val snapshot = exercise.snapshot ?: return@maxOfOrNull 0.0
            if (snapshot.bodyWeightParticipation != BodyWeightParticipation.FULL) return@maxOfOrNull 0.0
            exercise.sets.mapNotNull { set ->
                calculateEstimatedSetLoad(
                    set.result,
                    snapshot.bodyWeightParticipation,
                    snapshot.weightRecordingMethod,
                    bodyWeight,
                    snapshot.isPerSideSet,
                ).takeIf { it.isComplete }?.perRepLoadKg
            }.maxOrNull() ?: 0.0
        }?.takeIf { it > 0 }
    }
    val workoutTonnages = scopedSessions.mapValues { (_, session) ->
        calculateDynamicsTonnage(listOf(session), measurements)
    }
    val manualBaselineMatch = (workoutBaseline as? DynamicsExerciseWorkoutBaseline.ManualWorkout)
        ?.let { manual -> rawWorkoutData.firstOrNull { it.first.session.summary.id == manual.sessionId } }

    val allWorkoutPoints = rawWorkoutData.mapIndexed { index, (match, aggregated) ->
        val baseline = when (workoutBaseline) {
            DynamicsExerciseWorkoutBaseline.PreviousWorkout ->
                rawWorkoutData.getOrNull(index - 1)
            is DynamicsExerciseWorkoutBaseline.ManualWorkout ->
                if (manualBaselineMatch?.first?.session?.summary?.id == match.session.summary.id) {
                    null
                } else {
                    manualBaselineMatch
                }
        }
        val baselineData = baseline?.second
        val comparisonByMetric = availableMetrics.associateWith { metric ->
            val currentVal = aggregated.metrics.valueOf(metric)
            val baseVal = baselineData?.metrics?.valueOf(metric)
            val delta = formatExerciseDynamicsDelta(metric, currentVal, baseVal)
            DynamicsWeekComparison(
                currentValue = currentVal,
                baselineValue = baseVal,
                fullPreviousWeekValue = null,
                isSameDaysToDate = false,
                deltaStatus = delta.status,
                formattedDelta = delta.formatted,
            )
        }
        val progressEvaluation = buildProgressEvaluation(
            match = match,
            comparison = progressComparisonsBySessionId[match.session.summary.id],
            matchBySessionId = matchBySessionId,
        )
        DynamicsExerciseWorkoutPoint(
            sessionId = match.session.summary.id,
            finishedAtMillis = match.finishedAtMillis,
            localDate = match.localDate,
            dayName = match.session.summary.dayName,
            programName = match.session.summary.programName,
            weekVariant = match.session.summary.weekVariant,
            isLightened = match.session.summary.isLightened,
            metrics = aggregated.metrics,
            value = aggregated.metrics.valueOf(effectiveMetric),
            peakByMetric = aggregated.peaks,
            comparisonByMetric = comparisonByMetric,
            tonnage = TonnageComparison(
                current = workoutTonnages.getValue(match.session.summary.id),
                previous = baseline?.first?.session?.summary?.id?.let(workoutTonnages::get),
            ),
            peakEstimatedLoadKg = estimatedPeaks[match.session.summary.id],
            bodyWeightLoadIncrease = compareBodyWeightLoad(
                current = scopedSessions.getValue(match.session.summary.id),
                previous = progressEvaluation.baselineSessionId?.let(scopedSessions::get),
                measurements = measurements,
            ).values.firstOrNull(),
            progressEvaluation = progressEvaluation,
        )
    }

    val workoutPointsByDate = allWorkoutPoints.groupBy { calendarWeekStart(it.localDate) }
    val visibleWorkoutPoints = allWorkoutPoints.filter { point ->
        !point.localDate.isBefore(windowStart) && !point.localDate.isAfter(windowEndDate)
    }

    // Build week points
    val matchesByWeek = allMatches.groupBy { it.weekStart }
    val programSwitchWeeks = detectProgramSwitchWeeks(
        programsByWeek = matchesByWeek.mapValues { (_, weekMatches) ->
            weekMatches
                .sortedWith(compareBy<ExerciseSessionMatch> { it.finishedAtMillis }.thenBy { it.session.summary.id })
                .map { it.session.summary.programName }
        },
    )
    val fullWeekCache = mutableMapOf<LocalDate, AggregatedExerciseData>()
    fun fullWeekData(weekStart: LocalDate): AggregatedExerciseData =
        fullWeekCache.getOrPut(weekStart) {
            aggregateExerciseMatches(
                matches = matchesByWeek[weekStart].orEmpty(),
                method = effectiveMethod,
                oneRmFormula = oneRmFormula,
            )
        }

    fun sameDaysWeekData(weekStart: LocalDate, maxDayOfWeek: Int): AggregatedExerciseData {
        val filtered = matchesByWeek[weekStart].orEmpty().filter {
            it.localDate.dayOfWeek.value <= maxDayOfWeek
        }
        return aggregateExerciseMatches(filtered, effectiveMethod, oneRmFormula)
    }

    val weekStarts = (0 until period.weeks).map { idx ->
        windowStart.plusWeeks(idx.toLong())
    }
    val tonnageForWeek = dynamicsWeekTonnage(
        today, firstHistoryWeekStart, isFirstHistoryWeekIncomplete, weekBaseline, measurements,
        matchesByWeek.mapValues { (_, matches) ->
            matches.map { it.localDate to scopedSessions.getValue(it.session.summary.id) }
        },
    )
    val weekPoints = weekStarts.map { weekStart ->
        val weekEnd = weekStart.plusDays(6)
        val isCurrentWeek = weekStart == currentWeekStart
        val isIncompleteCurrentWeek = isCurrentWeek && today.dayOfWeek != DayOfWeek.SUNDAY
        val isFirstHistoryWeek = firstHistoryWeekStart != null && weekStart == firstHistoryWeekStart
        val weekMatches = matchesByWeek[weekStart].orEmpty()
        val aggregated = fullWeekData(weekStart)

        val comparisonByMetric = availableMetrics.associateWith { metric ->
            val currentVal = aggregated.metrics.valueOf(metric)
            when (weekBaseline) {
                DynamicsComparisonBaseline.PreviousWeek -> {
                    val prevWeekStart = weekStart.minusWeeks(1)
                    val hasPrevHistory = firstHistoryWeekStart != null &&
                        !prevWeekStart.isBefore(firstHistoryWeekStart)
                    if (!hasPrevHistory) {
                        DynamicsWeekComparison(
                            currentValue = currentVal,
                            baselineValue = null,
                            fullPreviousWeekValue = null,
                            isSameDaysToDate = isIncompleteCurrentWeek,
                            deltaStatus = DynamicsDeltaStatus.NO_DATA,
                            formattedDelta = DYNAMICS_NO_DATA_LABEL,
                        )
                    } else {
                        val fullPrevVal = fullWeekData(prevWeekStart).metrics.valueOf(metric)
                        val baseVal = if (isIncompleteCurrentWeek) {
                            sameDaysWeekData(prevWeekStart, today.dayOfWeek.value).metrics.valueOf(metric)
                        } else {
                            fullPrevVal
                        }
                        val delta = formatExerciseDynamicsDelta(metric, currentVal, baseVal)
                        DynamicsWeekComparison(
                            currentValue = currentVal,
                            baselineValue = baseVal,
                            fullPreviousWeekValue = if (isIncompleteCurrentWeek) fullPrevVal else null,
                            isSameDaysToDate = isIncompleteCurrentWeek,
                            deltaStatus = delta.status,
                            formattedDelta = delta.formatted,
                        )
                    }
                }
                DynamicsComparisonBaseline.FourWeekAverage -> {
                    val avgResult = calculateDynamicsFourWeekAverage(
                        targetWeekStart = weekStart,
                        firstHistoryWeekStart = firstHistoryWeekStart,
                        isFirstHistoryWeekIncomplete = isFirstHistoryWeekIncomplete,
                        aggregation = metric.aggregation,
                        valueForWeek = { candidateWeek ->
                            if (isIncompleteCurrentWeek) {
                                sameDaysWeekData(candidateWeek, today.dayOfWeek.value).metrics.valueOf(metric)
                            } else {
                                fullWeekData(candidateWeek).metrics.valueOf(metric)
                            }
                        },
                    )
                    val delta = formatExerciseDynamicsDelta(metric, currentVal, avgResult.value)
                    DynamicsWeekComparison(
                        currentValue = currentVal,
                        baselineValue = avgResult.value,
                        fullPreviousWeekValue = null,
                        isSameDaysToDate = isIncompleteCurrentWeek,
                        deltaStatus = delta.status,
                        formattedDelta = delta.formatted,
                        baselineSampleSize = avgResult.sampleSize.takeIf { it > 0 },
                    )
                }
                is DynamicsComparisonBaseline.ManualWeek -> {
                    val baseWeekStart = calendarWeekStart(weekBaseline.weekStart)
                    val fullBaseVal = fullWeekData(baseWeekStart).metrics.valueOf(metric)
                    val baseVal = if (isIncompleteCurrentWeek) {
                        sameDaysWeekData(baseWeekStart, today.dayOfWeek.value).metrics.valueOf(metric)
                    } else {
                        fullBaseVal
                    }
                    val delta = formatExerciseDynamicsDelta(metric, currentVal, baseVal)
                    DynamicsWeekComparison(
                        currentValue = currentVal,
                        baselineValue = baseVal,
                        fullPreviousWeekValue = if (isIncompleteCurrentWeek) fullBaseVal else null,
                        isSameDaysToDate = isIncompleteCurrentWeek,
                        deltaStatus = delta.status,
                        formattedDelta = delta.formatted,
                    )
                }
            }
        }

        val entries = weekMatches.map { match ->
            val s = match.session.summary
            val durationMillis = s.startedAtMillis?.let { started ->
                val raw = match.finishedAtMillis - started
                raw.takeIf { it in 1L..MAX_WORKOUT_DURATION_MILLIS }
            }
            val setCount = match.exercises.sumOf { ex -> ex.sets.count { it.result.isValid() } }
            WeeklyWorkoutEntry(
                sessionId = s.id,
                dayName = s.dayName,
                programName = s.programName,
                finishedAtMillis = match.finishedAtMillis,
                durationMillis = durationMillis,
                weekVariant = s.weekVariant,
                isLightened = s.isLightened,
                loggedSetCount = setCount,
                externalTonnageKg = aggregateExerciseMatches(
                    listOf(match),
                    effectiveMethod,
                    oneRmFormula,
                ).metrics.externalTonnageKg,
            )
        }
        val programNames = weekMatches.mapNotNull { it.session.summary.programName.takeIf(String::isNotBlank) }.distinct()
        val weekVariants = weekMatches.map { it.session.summary.weekVariant }.toSet()

        DynamicsExerciseWeekPoint(
            weekStart = weekStart,
            weekEnd = weekEnd,
            isCurrentWeek = isCurrentWeek,
            isIncompleteCurrentWeek = isIncompleteCurrentWeek,
            isFirstHistoryWeek = isFirstHistoryWeek,
            metrics = aggregated.metrics,
            value = aggregated.metrics.valueOf(effectiveMetric),
            workouts = entries,
            peakByMetric = aggregated.peaks,
            comparisonByMetric = comparisonByMetric,
            programNames = programNames,
            hasProgramSwitch = weekStart in programSwitchWeeks,
            weekVariants = weekVariants,
            hasMixedWeekVariants = weekVariants.size > 1,
            hasLightenedSession = weekMatches.any { it.session.summary.isLightened },
            tonnage = tonnageForWeek(weekStart),
            peakEstimatedLoadKg = weekMatches.mapNotNull { estimatedPeaks[it.session.summary.id] }.maxOrNull(),
            bodyWeightLoadIncrease = workoutPointsByDate[weekStart].orEmpty()
                .mapNotNull { it.bodyWeightLoadIncrease }.lastOrNull(),
        )
    }

    val visibleAverage = when (mode) {
        DynamicsExerciseMode.BY_WORKOUT -> {
            val isCurrentWeekIncomplete = today.dayOfWeek != DayOfWeek.SUNDAY
            val values = visibleWorkoutPoints
                .filter { point ->
                    val ws = calendarWeekStart(point.localDate)
                    val inIncompleteCurrent = isCurrentWeekIncomplete && ws == currentWeekStart
                    val inIncompleteFirst = isFirstHistoryWeekIncomplete && ws == firstHistoryWeekStart
                    !inIncompleteCurrent && !inIncompleteFirst
                }
                .mapNotNull { it.value }
            if (values.isEmpty()) null else values.sum() / values.size
        }
        DynamicsExerciseMode.BY_WEEK -> calculateVisiblePeriodAverage(
            weekStarts = weekStarts,
            currentWeekStart = currentWeekStart,
            today = today,
            firstHistoryWeekStart = firstHistoryWeekStart,
            isFirstHistoryWeekIncomplete = isFirstHistoryWeekIncomplete,
            aggregation = effectiveMetric.aggregation,
            valueForWeek = { ws -> fullWeekData(ws).metrics.valueOf(effectiveMetric) },
        )
    }

    val availableHistoryWeeks = matchesByWeek.keys.sortedDescending()

    return ExerciseDynamicsSeries(
        exercise = option,
        mode = mode,
        period = period,
        availableMetrics = availableMetrics,
        selectedMetric = effectiveMetric,
        today = today,
        currentWeekStart = currentWeekStart,
        windowEndWeekStart = effectiveWindowEnd,
        firstHistoryWeekStart = firstHistoryWeekStart,
        isFirstHistoryWeekIncomplete = isFirstHistoryWeekIncomplete,
        workoutPoints = visibleWorkoutPoints,
        weekPoints = weekPoints,
        workoutBaseline = workoutBaseline,
        weekBaseline = weekBaseline,
        weekVariantFilter = weekVariantFilter,
        visiblePeriodAverage = visibleAverage,
        availableHistoryWeeks = availableHistoryWeeks,
        availableWorkouts = allWorkoutPoints.reversed(),
        snapshotSeries = snapshotSeriesList,
        selectedSnapshotSeriesKey = effectiveSnapshotSeries?.key,
    )
}

private fun buildProgressEvaluation(
    match: ExerciseSessionMatch,
    comparison: ExerciseWorkoutComparison?,
    matchBySessionId: Map<Long, ExerciseSessionMatch>,
): DynamicsExerciseProgressEvaluation {
    if (match.session.summary.isLightened) {
        return DynamicsExerciseProgressEvaluation(
            status = DynamicsExerciseProgressStatus.LIGHTENED,
        )
    }
    if (comparison != null && comparison.status == ExerciseComparisonStatus.COMPARED) {
        val baseMatch = comparison.baselineSessionId?.let(matchBySessionId::get)
        val isSameDay = baseMatch != null &&
            matchesTrainingDay(match.session.summary, baseMatch.session.summary)
        return DynamicsExerciseProgressEvaluation(
            status = DynamicsExerciseProgressStatus.COMPARED,
            baselineSessionId = comparison.baselineSessionId,
            baselineDate = baseMatch?.localDate,
            baselineDayName = baseMatch?.session?.summary?.dayName,
            isSameTrainingDay = isSameDay,
            peakTrend = comparison.peak.trend,
            totalTrend = comparison.total.trend,
            oneRmDeltaKg = comparison.peak.oneRmDeltaKg,
        )
    }
    return DynamicsExerciseProgressEvaluation(
        status = DynamicsExerciseProgressStatus.NO_COMPATIBLE_BASELINE,
    )
}

internal fun formatExerciseDynamicsMetricParts(
    metric: DynamicsExerciseMetric,
    value: Double?,
): Pair<String, String?> {
    if (value == null) return "—" to null
    return when (metric) {
        DynamicsExerciseMetric.E1RM,
        DynamicsExerciseMetric.MAX_WEIGHT,
        DynamicsExerciseMetric.MAX_ADDED_WEIGHT,
        DynamicsExerciseMetric.MIN_ASSISTANCE,
        DynamicsExerciseMetric.EXTERNAL_TONNAGE,
        -> formatHistoryGroupedNumber(value) to "кг"
        DynamicsExerciseMetric.MAX_REPS,
        DynamicsExerciseMetric.TOTAL_REPS,
        DynamicsExerciseMetric.WORKOUTS,
        DynamicsExerciseMetric.SETS,
        -> formatHistoryGroupedNumber(value) to null
        DynamicsExerciseMetric.MAX_DISTANCE,
        DynamicsExerciseMetric.TOTAL_DISTANCE,
        -> formatWeeklyDistance(value)
        DynamicsExerciseMetric.MAX_DURATION,
        DynamicsExerciseMetric.TOTAL_DURATION,
        -> formatMinSec(value.roundToLong().toInt()) to null
    }
}

internal fun formatExerciseDynamicsMetricValue(
    metric: DynamicsExerciseMetric,
    value: Double?,
): String {
    val (num, unit) = formatExerciseDynamicsMetricParts(metric, value)
    return if (unit == null) num else "$num $unit"
}

internal fun formatExerciseDynamicsDelta(
    metric: DynamicsExerciseMetric,
    current: Double?,
    baseline: Double?,
): DynamicsDelta {
    if (current == null || baseline == null) {
        return DynamicsDelta(
            status = DynamicsDeltaStatus.NO_DATA,
            formatted = DYNAMICS_NO_DATA_LABEL,
        )
    }
    val diff = current - baseline
    if (abs(diff) < DELTA_EPSILON) {
        return DynamicsDelta(
            status = DynamicsDeltaStatus.NO_CHANGE,
            formatted = DYNAMICS_NO_CHANGE_LABEL,
            absoluteDiff = 0.0,
            percentDiff = 0.0,
        )
    }

    val sign = if (diff > 0.0) "+" else "\u2212"
    val absDiffText = formatExerciseDynamicsMetricValue(metric, abs(diff))

    if (abs(baseline) < DELTA_EPSILON) {
        return DynamicsDelta(
            status = DynamicsDeltaStatus.CHANGE,
            formatted = "$sign$absDiffText",
            absoluteDiff = diff,
            percentDiff = null,
        )
    }

    val pct = (diff / baseline) * 100.0
    val absPctText = formatPercentNumber(abs(pct))
    return DynamicsDelta(
        status = DynamicsDeltaStatus.CHANGE,
        formatted = "$sign$absDiffText ($sign$absPctText%)",
        absoluteDiff = diff,
        percentDiff = pct,
    )
}
