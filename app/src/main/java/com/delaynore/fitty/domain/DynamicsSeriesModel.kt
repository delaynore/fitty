package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToLong

internal enum class DynamicsPeriod(val weeks: Int, val label: String) {
    WEEKS_4(4, "4 нед"),
    WEEKS_8(8, "8 нед"),
    WEEKS_12(12, "12 нед"),
    WEEKS_26(26, "26 нед"),
    WEEKS_52(52, "52 нед"),
    ;

    companion object {
        val DEFAULT: DynamicsPeriod = WEEKS_8
    }
}

internal enum class DynamicsSlice(val label: String) {
    WORKOUTS("Тренировки"),
    MUSCLES("Мышцы"),
    EXERCISES("Упражнения"),
}

internal enum class DynamicsChartType {
    BAR,
    PAIRED_BAR,
    LINE,
}

internal enum class DynamicsMetricAggregation {
    SUM,
    AVERAGE_OR_PEAK,
}

internal sealed interface DynamicsComparisonBaseline {
    data object PreviousWeek : DynamicsComparisonBaseline
    data object FourWeekAverage : DynamicsComparisonBaseline
    data class ManualWeek(val weekStart: LocalDate) : DynamicsComparisonBaseline
}

internal enum class DynamicsWorkoutMetric(
    val label: String,
    val chartType: DynamicsChartType,
    val aggregation: DynamicsMetricAggregation = DynamicsMetricAggregation.SUM,
) {
    SETS("Подходы", DynamicsChartType.BAR),
    WORKOUTS("Тренировки", DynamicsChartType.BAR),
    UNIQUE_DATES("Уникальные даты", DynamicsChartType.BAR),
    UNIQUE_EXERCISES("Уникальные упражнения", DynamicsChartType.BAR),
    TOTAL_DURATION("Суммарная длительность", DynamicsChartType.BAR),
    AVERAGE_DURATION(
        "Средняя длительность",
        DynamicsChartType.LINE,
        DynamicsMetricAggregation.AVERAGE_OR_PEAK,
    ),
    WEIGHTED_REPS("Повторения с весом", DynamicsChartType.BAR),
    BODYWEIGHT_REPS("Повторения без веса", DynamicsChartType.BAR),
    EXTERNAL_TONNAGE("Внешний тоннаж", DynamicsChartType.BAR),
    DISTANCE("Дистанция", DynamicsChartType.BAR),
    EXERCISE_DURATION("Время упражнений", DynamicsChartType.BAR),
    ;

    companion object {
        val DEFAULT: DynamicsWorkoutMetric = SETS
    }
}

internal enum class DynamicsDeltaStatus {
    CHANGE,
    NO_CHANGE,
    NO_DATA,
}

internal data class DynamicsDelta(
    val status: DynamicsDeltaStatus,
    val formatted: String,
    val absoluteDiff: Double? = null,
    val percentDiff: Double? = null,
)

internal data class DynamicsWeekComparison(
    val currentValue: Double?,
    val baselineValue: Double?,
    val fullPreviousWeekValue: Double?,
    val isSameDaysToDate: Boolean,
    val deltaStatus: DynamicsDeltaStatus,
    val formattedDelta: String,
    val baselineSampleSize: Int? = null,
)

internal data class DynamicsWeekMetrics(
    val sets: Int = 0,
    val workouts: Int = 0,
    val uniqueDates: Int = 0,
    val uniqueExercises: Int = 0,
    val totalDurationMillis: Long = 0L,
    val workoutsWithDurationCount: Int = 0,
    val weightedReps: Int = 0,
    val bodyweightReps: Int = 0,
    val externalTonnageKg: Double = 0.0,
    val distanceMeters: Double = 0.0,
    val exerciseDurationSeconds: Int = 0,
) {
    fun valueOf(metric: DynamicsWorkoutMetric): Double? = when (metric) {
        DynamicsWorkoutMetric.SETS -> sets.toDouble()
        DynamicsWorkoutMetric.WORKOUTS -> workouts.toDouble()
        DynamicsWorkoutMetric.UNIQUE_DATES -> uniqueDates.toDouble()
        DynamicsWorkoutMetric.UNIQUE_EXERCISES -> uniqueExercises.toDouble()
        DynamicsWorkoutMetric.TOTAL_DURATION -> totalDurationMillis.toDouble()
        DynamicsWorkoutMetric.AVERAGE_DURATION ->
            if (workoutsWithDurationCount > 0) {
                totalDurationMillis.toDouble() / workoutsWithDurationCount
            } else {
                null
            }
        DynamicsWorkoutMetric.WEIGHTED_REPS -> weightedReps.toDouble()
        DynamicsWorkoutMetric.BODYWEIGHT_REPS -> bodyweightReps.toDouble()
        DynamicsWorkoutMetric.EXTERNAL_TONNAGE -> externalTonnageKg
        DynamicsWorkoutMetric.DISTANCE -> distanceMeters
        DynamicsWorkoutMetric.EXERCISE_DURATION -> exerciseDurationSeconds.toDouble()
    }
}

internal data class DynamicsWeekPoint(
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val isCurrentWeek: Boolean,
    val isIncompleteCurrentWeek: Boolean,
    val isFirstHistoryWeek: Boolean,
    val metrics: DynamicsWeekMetrics,
    val value: Double?,
    val workouts: List<WeeklyWorkoutEntry>,
    val comparisonByMetric: Map<DynamicsWorkoutMetric, DynamicsWeekComparison>,
    val programNames: List<String> = emptyList(),
    val hasProgramSwitch: Boolean = false,
    val weekVariants: Set<WeekVariant> = emptySet(),
    val hasMixedWeekVariants: Boolean = false,
    val hasLightenedSession: Boolean = false,
) {
    fun metricValue(metric: DynamicsWorkoutMetric): Double? = metrics.valueOf(metric)
}

internal data class WorkoutDynamicsSeries(
    val hasCompletedWorkouts: Boolean,
    val period: DynamicsPeriod,
    val selectedMetric: DynamicsWorkoutMetric,
    val today: LocalDate,
    val currentWeekStart: LocalDate,
    val firstHistoryWeekStart: LocalDate?,
    val weeks: List<DynamicsWeekPoint>,
    val windowEndWeekStart: LocalDate = currentWeekStart,
    val isFirstHistoryWeekIncomplete: Boolean = false,
    val comparisonBaseline: DynamicsComparisonBaseline = DynamicsComparisonBaseline.PreviousWeek,
    val weekVariantFilter: WeekVariant? = null,
    val visiblePeriodAverage: Double? = null,
    val availableHistoryWeeks: List<LocalDate> = emptyList(),
) {
    val isViewingCurrentPeriod: Boolean
        get() = !windowEndWeekStart.isBefore(currentWeekStart)

    val canShiftBackward: Boolean
        get() {
            val first = firstHistoryWeekStart ?: return false
            val windowStart = weeks.firstOrNull()?.weekStart ?: return false
            return windowStart.isAfter(first)
        }

    fun comparisonFor(weekStart: LocalDate, metric: DynamicsWorkoutMetric): DynamicsWeekComparison {
        val point = weeks.firstOrNull { it.weekStart == weekStart }
            ?: return DynamicsWeekComparison(
                currentValue = null,
                baselineValue = null,
                fullPreviousWeekValue = null,
                isSameDaysToDate = false,
                deltaStatus = DynamicsDeltaStatus.NO_DATA,
                formattedDelta = DYNAMICS_NO_DATA_LABEL,
            )
        return point.comparisonByMetric[metric]
            ?: DynamicsWeekComparison(
                currentValue = point.metricValue(metric),
                baselineValue = null,
                fullPreviousWeekValue = null,
                isSameDaysToDate = point.isIncompleteCurrentWeek,
                deltaStatus = DynamicsDeltaStatus.NO_DATA,
                formattedDelta = DYNAMICS_NO_DATA_LABEL,
            )
    }
}

internal data class DynamicsAverageResult(
    val value: Double?,
    val sampleSize: Int,
)

internal fun calculateDynamicsFourWeekAverage(
    targetWeekStart: LocalDate,
    firstHistoryWeekStart: LocalDate?,
    isFirstHistoryWeekIncomplete: Boolean,
    aggregation: DynamicsMetricAggregation,
    valueForWeek: (LocalDate) -> Double?,
): DynamicsAverageResult {
    if (firstHistoryWeekStart == null) {
        return DynamicsAverageResult(value = null, sampleSize = 0)
    }
    val eligibleWeeks = (1L..4L)
        .map { targetWeekStart.minusWeeks(it) }
        .filter { candidate ->
            !candidate.isBefore(firstHistoryWeekStart) &&
                !(isFirstHistoryWeekIncomplete && candidate == firstHistoryWeekStart)
        }
    if (eligibleWeeks.isEmpty()) {
        return DynamicsAverageResult(value = null, sampleSize = 0)
    }
    return when (aggregation) {
        DynamicsMetricAggregation.SUM -> {
            val sum = eligibleWeeks.sumOf { valueForWeek(it) ?: 0.0 }
            DynamicsAverageResult(value = sum / eligibleWeeks.size, sampleSize = eligibleWeeks.size)
        }
        DynamicsMetricAggregation.AVERAGE_OR_PEAK -> {
            val nonNullValues = eligibleWeeks.mapNotNull { valueForWeek(it) }
            if (nonNullValues.isEmpty()) {
                DynamicsAverageResult(value = null, sampleSize = 0)
            } else {
                DynamicsAverageResult(
                    value = nonNullValues.sum() / nonNullValues.size,
                    sampleSize = nonNullValues.size,
                )
            }
        }
    }
}

internal fun calculateVisiblePeriodAverage(
    weekStarts: List<LocalDate>,
    currentWeekStart: LocalDate,
    today: LocalDate,
    firstHistoryWeekStart: LocalDate?,
    isFirstHistoryWeekIncomplete: Boolean,
    aggregation: DynamicsMetricAggregation,
    valueForWeek: (LocalDate) -> Double?,
): Double? {
    if (firstHistoryWeekStart == null) return null
    val isCurrentWeekIncomplete = today.isBefore(currentWeekStart.plusDays(6))
    val eligibleWeeks = weekStarts.filter { weekStart ->
        val isIncompleteCurrent = weekStart == currentWeekStart && isCurrentWeekIncomplete
        !isIncompleteCurrent &&
            !weekStart.isBefore(firstHistoryWeekStart) &&
            !(isFirstHistoryWeekIncomplete && weekStart == firstHistoryWeekStart)
    }
    if (eligibleWeeks.isEmpty()) return null
    return when (aggregation) {
        DynamicsMetricAggregation.SUM ->
            eligibleWeeks.sumOf { valueForWeek(it) ?: 0.0 } / eligibleWeeks.size
        DynamicsMetricAggregation.AVERAGE_OR_PEAK -> {
            val nonNullValues = eligibleWeeks.mapNotNull { valueForWeek(it) }
            if (nonNullValues.isEmpty()) null else nonNullValues.sum() / nonNullValues.size
        }
    }
}

internal fun formatFourWeekAverageLabel(sampleSize: Int): String = when (sampleSize) {
    1 -> "Среднее за 1 неделю"
    else -> "Среднее за $sampleSize недели"
}

internal fun formatWeekVariantLabel(variant: WeekVariant): String = when (variant) {
    WeekVariant.REGULAR -> "Обычная"
    WeekVariant.HEAVY -> "Тяжёлая"
    WeekVariant.LIGHT -> "Лёгкая"
}

internal const val DYNAMICS_NO_CHANGE_LABEL = "Без изменений"
internal const val DYNAMICS_NO_DATA_LABEL = "Нет данных для сравнения"
internal const val DYNAMICS_FIRST_WEEK_LABEL = "Начало истории"
private const val MINUS_SIGN = "\u2212"
internal const val DELTA_EPSILON = 1e-6

private data class ValidatedSession(
    val session: WorkoutSession,
    val finishedAtMillis: Long,
    val localDate: LocalDate,
    val weekStart: LocalDate,
)

internal fun calculateWorkoutDynamicsSeries(
    completedWorkouts: Iterable<WorkoutSession>,
    period: DynamicsPeriod = DynamicsPeriod.DEFAULT,
    selectedMetric: DynamicsWorkoutMetric = DynamicsWorkoutMetric.DEFAULT,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
    windowEndWeekStart: LocalDate = calendarWeekStart(today),
    comparisonBaseline: DynamicsComparisonBaseline = DynamicsComparisonBaseline.PreviousWeek,
    weekVariantFilter: WeekVariant? = null,
): WorkoutDynamicsSeries {
    val currentWeekStart = calendarWeekStart(today)
    val normalizedEndWeek = calendarWeekStart(windowEndWeekStart)
        .let { if (it.isAfter(currentWeekStart)) currentWeekStart else it }

    val allValidatedSessions = completedWorkouts.mapNotNull { session ->
        val finishedAt = session.summary.finishedAtMillis ?: return@mapNotNull null
        val hasValidSet = session.exercises.any { exercise ->
            exercise.sets.any { it.result.isValid() }
        }
        if (!hasValidSet) return@mapNotNull null
        val localDate = Instant.ofEpochMilli(finishedAt).atZone(zoneId).toLocalDate()
        ValidatedSession(
            session = session,
            finishedAtMillis = finishedAt,
            localDate = localDate,
            weekStart = calendarWeekStart(localDate),
        )
    }

    val hasCompleted = allValidatedSessions.isNotEmpty()
    val firstHistoryDate = allValidatedSessions.minOfOrNull { it.localDate }
    val firstHistoryWeekStart = firstHistoryDate?.let(::calendarWeekStart)
    val isFirstHistoryWeekIncomplete = firstHistoryDate != null && firstHistoryDate.dayOfWeek != DayOfWeek.MONDAY

    val filteredSessions = if (weekVariantFilter == null) {
        allValidatedSessions
    } else {
        allValidatedSessions.filter { it.session.summary.weekVariant == weekVariantFilter }
    }
    val sessionsByWeek = filteredSessions.groupBy { it.weekStart }

    val availableHistoryWeeks = if (firstHistoryWeekStart == null) {
        emptyList()
    } else {
        buildList {
            var cursor = currentWeekStart
            while (!cursor.isBefore(firstHistoryWeekStart)) {
                add(cursor)
                cursor = cursor.minusWeeks(1)
            }
        }
    }

    val weekStarts = List(period.weeks) { index ->
        normalizedEndWeek.minusWeeks((period.weeks - 1 - index).toLong())
    }

    // Program switch detection across chronological non-empty weeks
    val orderedNonEmptyWeeks = sessionsByWeek.keys.sorted()
    val programSwitchWeeks = mutableSetOf<LocalDate>()
    var previousWeekLastProgram: String? = null
    for (week in orderedNonEmptyWeeks) {
        val sortedInWeek = sessionsByWeek[week].orEmpty()
            .sortedWith(compareBy<ValidatedSession> { it.finishedAtMillis }.thenBy { it.session.summary.id })
        val distinctPrograms = sortedInWeek.mapNotNull {
            it.session.summary.programName.trim().takeIf(String::isNotEmpty)
        }.distinct()
        if (distinctPrograms.isNotEmpty()) {
            val switchedFromPrev = previousWeekLastProgram != null && distinctPrograms.first() != previousWeekLastProgram
            val switchedWithinWeek = distinctPrograms.size > 1
            if (switchedFromPrev || switchedWithinWeek) {
                programSwitchWeeks.add(week)
            }
            previousWeekLastProgram = distinctPrograms.last()
        }
    }

    val metricsCache = mutableMapOf<LocalDate, Pair<DynamicsWeekMetrics, List<WeeklyWorkoutEntry>>>()
    fun fullWeekData(weekStart: LocalDate): Pair<DynamicsWeekMetrics, List<WeeklyWorkoutEntry>> =
        metricsCache.getOrPut(weekStart) {
            val weekEnd = weekStart.plusDays(6)
            val effectiveEnd = if (weekStart == currentWeekStart && today.isBefore(weekEnd)) today else weekEnd
            aggregateSessions(
                sessions = sessionsByWeek[weekStart].orEmpty().filter { !it.localDate.isAfter(effectiveEnd) },
            )
        }

    val daysElapsedInCurrentWeek = ChronoUnit.DAYS.between(currentWeekStart, today).toInt().coerceIn(0, 6)
    val sameDaysCache = mutableMapOf<LocalDate, DynamicsWeekMetrics>()
    fun sameDaysWeekMetrics(weekStart: LocalDate): DynamicsWeekMetrics =
        sameDaysCache.getOrPut(weekStart) {
            val cutoff = weekStart.plusDays(daysElapsedInCurrentWeek.toLong())
            aggregateSessions(
                sessions = sessionsByWeek[weekStart].orEmpty().filter { !it.localDate.isAfter(cutoff) },
            ).first
        }

    val points = weekStarts.map { weekStart ->
        val weekEnd = weekStart.plusDays(6)
        val isCurrentWeek = weekStart == currentWeekStart
        val isIncompleteCurrentWeek = isCurrentWeek && today.isBefore(weekEnd)
        val isFirstHistoryWeek = firstHistoryWeekStart != null && weekStart == firstHistoryWeekStart
        val (metrics, workouts) = fullWeekData(weekStart)

        val weekSessions = sessionsByWeek[weekStart].orEmpty()
            .sortedWith(compareBy<ValidatedSession> { it.finishedAtMillis }.thenBy { it.session.summary.id })
        val programNames = weekSessions.mapNotNull {
            it.session.summary.programName.trim().takeIf(String::isNotEmpty)
        }.distinct()
        val weekVariants = weekSessions.map { it.session.summary.weekVariant }.toSet()
        val hasLightened = weekSessions.any { it.session.summary.isLightened }

        val comparisons = DynamicsWorkoutMetric.entries.associateWith { metric ->
            val currentVal = metrics.valueOf(metric)
            when (comparisonBaseline) {
                DynamicsComparisonBaseline.PreviousWeek -> {
                    val previousWeekStart = weekStart.minusWeeks(1)
                    val hasPreviousHistory = firstHistoryWeekStart != null &&
                        !previousWeekStart.isBefore(firstHistoryWeekStart)
                    val fullPrevVal = if (hasPreviousHistory) {
                        fullWeekData(previousWeekStart).first.valueOf(metric)
                    } else {
                        null
                    }
                    val baselineVal = when {
                        !hasPreviousHistory -> null
                        isIncompleteCurrentWeek -> sameDaysWeekMetrics(previousWeekStart).valueOf(metric)
                        else -> fullPrevVal
                    }
                    val delta = formatDynamicsDelta(
                        metric = metric,
                        current = currentVal,
                        baseline = baselineVal,
                    )
                    DynamicsWeekComparison(
                        currentValue = currentVal,
                        baselineValue = baselineVal,
                        fullPreviousWeekValue = fullPrevVal,
                        isSameDaysToDate = isIncompleteCurrentWeek,
                        deltaStatus = delta.status,
                        formattedDelta = delta.formatted,
                    )
                }

                is DynamicsComparisonBaseline.ManualWeek -> {
                    val manualWeekStart = calendarWeekStart(comparisonBaseline.weekStart)
                    val fullManualVal = fullWeekData(manualWeekStart).first.valueOf(metric)
                    val baselineVal = if (isIncompleteCurrentWeek) {
                        sameDaysWeekMetrics(manualWeekStart).valueOf(metric)
                    } else {
                        fullManualVal
                    }
                    val delta = formatDynamicsDelta(
                        metric = metric,
                        current = currentVal,
                        baseline = baselineVal,
                    )
                    DynamicsWeekComparison(
                        currentValue = currentVal,
                        baselineValue = baselineVal,
                        fullPreviousWeekValue = fullManualVal,
                        isSameDaysToDate = isIncompleteCurrentWeek,
                        deltaStatus = delta.status,
                        formattedDelta = delta.formatted,
                    )
                }

                DynamicsComparisonBaseline.FourWeekAverage -> {
                    val avgResult = calculateDynamicsFourWeekAverage(
                        targetWeekStart = weekStart,
                        firstHistoryWeekStart = firstHistoryWeekStart,
                        isFirstHistoryWeekIncomplete = isFirstHistoryWeekIncomplete,
                        aggregation = metric.aggregation,
                        valueForWeek = { candidateWeek ->
                            if (isIncompleteCurrentWeek) {
                                sameDaysWeekMetrics(candidateWeek).valueOf(metric)
                            } else {
                                fullWeekData(candidateWeek).first.valueOf(metric)
                            }
                        },
                    )
                    val delta = formatDynamicsDelta(
                        metric = metric,
                        current = currentVal,
                        baseline = avgResult.value,
                    )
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
            }
        }

        DynamicsWeekPoint(
            weekStart = weekStart,
            weekEnd = weekEnd,
            isCurrentWeek = isCurrentWeek,
            isIncompleteCurrentWeek = isIncompleteCurrentWeek,
            isFirstHistoryWeek = isFirstHistoryWeek,
            metrics = metrics,
            value = metrics.valueOf(selectedMetric),
            workouts = workouts,
            comparisonByMetric = comparisons,
            programNames = programNames,
            hasProgramSwitch = weekStart in programSwitchWeeks,
            weekVariants = weekVariants,
            hasMixedWeekVariants = weekVariants.size > 1,
            hasLightenedSession = hasLightened,
        )
    }

    val visiblePeriodAverage = calculateVisiblePeriodAverage(
        weekStarts = weekStarts,
        currentWeekStart = currentWeekStart,
        today = today,
        firstHistoryWeekStart = firstHistoryWeekStart,
        isFirstHistoryWeekIncomplete = isFirstHistoryWeekIncomplete,
        aggregation = selectedMetric.aggregation,
        valueForWeek = { weekStart -> fullWeekData(weekStart).first.valueOf(selectedMetric) },
    )

    return WorkoutDynamicsSeries(
        hasCompletedWorkouts = hasCompleted,
        period = period,
        selectedMetric = selectedMetric,
        today = today,
        currentWeekStart = currentWeekStart,
        firstHistoryWeekStart = firstHistoryWeekStart,
        weeks = points,
        windowEndWeekStart = normalizedEndWeek,
        isFirstHistoryWeekIncomplete = isFirstHistoryWeekIncomplete,
        comparisonBaseline = comparisonBaseline,
        weekVariantFilter = weekVariantFilter,
        visiblePeriodAverage = visiblePeriodAverage,
        availableHistoryWeeks = availableHistoryWeeks,
    )
}

private fun aggregateSessions(
    sessions: List<ValidatedSession>,
): Pair<DynamicsWeekMetrics, List<WeeklyWorkoutEntry>> {
    if (sessions.isEmpty()) {
        return DynamicsWeekMetrics() to emptyList()
    }

    var workoutsCount = 0
    var totalDurationMillis = 0L
    var workoutsWithDurationCount = 0
    var totalSets = 0
    var weightedReps = 0
    var bodyweightReps = 0
    var externalTonnageKg = 0.0
    var distanceMeters = 0.0
    var exerciseDurationSeconds = 0
    val uniqueDates = linkedSetOf<LocalDate>()
    val uniqueExercises = linkedSetOf<String>()
    val entries = mutableListOf<WeeklyWorkoutEntry>()

    for (item in sessions) {
        val session = item.session
        var sessionSets = 0
        var sessionTonnage = 0.0

        for (exercise in session.exercises) {
            val validSets = exercise.sets.filter { it.result.isValid() }
            if (validSets.isEmpty()) continue

            val type = exercise.type
            val isPerSideSet = exercise.snapshot?.isPerSideSet == true && isPerSideSetAllowed(type)
            val weightMethod = exercise.effectiveWeightRecordingMethod()
            val canonicalKey = exercise.catalogExerciseId
                ?.trim()
                ?.takeIf(String::isNotEmpty)
                ?.let { "id:$it" }
                ?: "name:${normalizeExerciseName(exercise.name)}"
            uniqueExercises.add(canonicalKey)

            for (loggedSet in validSets) {
                val volume = calculateSetVolume(
                    result = loggedSet.result,
                    weightRecordingMethod = weightMethod,
                    isPerSideSet = isPerSideSet,
                )
                sessionSets += volume.setCount
                totalSets += volume.setCount
                when (loggedSet.result) {
                    is SetResult.WeightAndReps -> {
                        weightedReps += volume.repetitions
                        externalTonnageKg += volume.externalTonnageKg
                        sessionTonnage += volume.externalTonnageKg
                    }
                    is SetResult.Reps -> bodyweightReps += volume.repetitions
                    is SetResult.Duration -> exerciseDurationSeconds += volume.durationSeconds
                    is SetResult.Distance -> distanceMeters += volume.distanceMeters
                }
            }
        }

        if (sessionSets == 0) continue

        workoutsCount++
        uniqueDates.add(item.localDate)
        val durationMillis = session.summary.startedAtMillis?.let { startedAt ->
            val elapsed = item.finishedAtMillis - startedAt
            if (elapsed in 0L..MAX_WORKOUT_DURATION_MILLIS) elapsed else null
        }
        if (durationMillis != null) {
            totalDurationMillis += durationMillis
            workoutsWithDurationCount++
        }

        entries.add(
            WeeklyWorkoutEntry(
                sessionId = session.summary.id,
                dayName = session.summary.dayName,
                programName = session.summary.programName,
                finishedAtMillis = item.finishedAtMillis,
                durationMillis = durationMillis,
                weekVariant = session.summary.weekVariant,
                isLightened = session.summary.isLightened,
                loggedSetCount = sessionSets,
                externalTonnageKg = sessionTonnage,
            ),
        )
    }

    val metrics = DynamicsWeekMetrics(
        sets = totalSets,
        workouts = workoutsCount,
        uniqueDates = uniqueDates.size,
        uniqueExercises = uniqueExercises.size,
        totalDurationMillis = totalDurationMillis,
        workoutsWithDurationCount = workoutsWithDurationCount,
        weightedReps = weightedReps,
        bodyweightReps = bodyweightReps,
        externalTonnageKg = externalTonnageKg,
        distanceMeters = distanceMeters,
        exerciseDurationSeconds = exerciseDurationSeconds,
    )
    val sortedEntries = entries.sortedWith(
        compareByDescending<WeeklyWorkoutEntry> { it.finishedAtMillis }.thenByDescending { it.sessionId },
    )
    return metrics to sortedEntries
}

internal fun formatDynamicsMetricValue(
    metric: DynamicsWorkoutMetric,
    value: Double?,
): String {
    if (value == null) return "—"
    return when (metric) {
        DynamicsWorkoutMetric.SETS,
        DynamicsWorkoutMetric.WORKOUTS,
        DynamicsWorkoutMetric.UNIQUE_DATES,
        DynamicsWorkoutMetric.UNIQUE_EXERCISES,
        DynamicsWorkoutMetric.WEIGHTED_REPS,
        DynamicsWorkoutMetric.BODYWEIGHT_REPS,
        -> formatHistoryGroupedNumber(value)
        DynamicsWorkoutMetric.TOTAL_DURATION,
        DynamicsWorkoutMetric.AVERAGE_DURATION,
        -> if (value <= 0.0) "0 мин" else formatTotalWorkoutDuration(value.roundToLong())
        DynamicsWorkoutMetric.EXTERNAL_TONNAGE -> "${formatHistoryGroupedNumber(value)} кг"
        DynamicsWorkoutMetric.DISTANCE -> {
            if (value <= 0.0) {
                "0 м"
            } else {
                val (num, unit) = formatWeeklyDistance(value)
                "$num $unit"
            }
        }
        DynamicsWorkoutMetric.EXERCISE_DURATION -> {
            val seconds = value.roundToLong().toInt()
            if (seconds <= 0) "0:00" else formatMinSec(seconds)
        }
    }
}

internal fun formatDynamicsDelta(
    metric: DynamicsWorkoutMetric,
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

    val sign = if (diff > 0.0) "+" else MINUS_SIGN
    val absDiffText = formatUnsignedDeltaAmount(metric, abs(diff))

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

private fun formatUnsignedDeltaAmount(
    metric: DynamicsWorkoutMetric,
    absDiff: Double,
): String = when (metric) {
    DynamicsWorkoutMetric.SETS,
    DynamicsWorkoutMetric.WORKOUTS,
    DynamicsWorkoutMetric.UNIQUE_DATES,
    DynamicsWorkoutMetric.UNIQUE_EXERCISES,
    DynamicsWorkoutMetric.WEIGHTED_REPS,
    DynamicsWorkoutMetric.BODYWEIGHT_REPS,
    -> formatHistoryGroupedNumber(absDiff)
    DynamicsWorkoutMetric.TOTAL_DURATION,
    DynamicsWorkoutMetric.AVERAGE_DURATION,
    -> formatTotalWorkoutDuration(absDiff.roundToLong())
    DynamicsWorkoutMetric.EXTERNAL_TONNAGE -> "${formatHistoryGroupedNumber(absDiff)} кг"
    DynamicsWorkoutMetric.DISTANCE -> {
        val (num, unit) = formatWeeklyDistance(absDiff)
        "$num $unit"
    }
    DynamicsWorkoutMetric.EXERCISE_DURATION -> formatMinSec(absDiff.roundToLong().toInt())
}

internal fun formatPercentNumber(absPercent: Double): String {
    val roundedTenths = (absPercent * 10.0).roundToLong()
    val whole = roundedTenths / 10L
    val tenth = roundedTenths % 10L
    return if (tenth == 0L) {
        whole.toString()
    } else {
        "$whole,$tenth"
    }
}

internal fun formatSameDaysRangeLabel(today: LocalDate): String {
    val endDay = shortDayOfWeekLabel(today.dayOfWeek)
    return if (today.dayOfWeek == DayOfWeek.MONDAY) {
        "Пн"
    } else {
        "Пн–$endDay"
    }
}

private fun shortDayOfWeekLabel(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
    DayOfWeek.MONDAY -> "Пн"
    DayOfWeek.TUESDAY -> "Вт"
    DayOfWeek.WEDNESDAY -> "Ср"
    DayOfWeek.THURSDAY -> "Чт"
    DayOfWeek.FRIDAY -> "Пт"
    DayOfWeek.SATURDAY -> "Сб"
    DayOfWeek.SUNDAY -> "Вс"
}

internal enum class DynamicsMuscleMetric(
    val label: String,
    val chartType: DynamicsChartType,
    val aggregation: DynamicsMetricAggregation = DynamicsMetricAggregation.SUM,
) {
    PRIMARY_SETS("Прямые подходы", DynamicsChartType.BAR),
    ASSISTING_SETS("Вспомогательные подходы", DynamicsChartType.BAR),
    PRIMARY_DAYS("Дни с прямой нагрузкой", DynamicsChartType.BAR),
    PRIMARY_EXERCISES("Упражнения с прямой нагрузкой", DynamicsChartType.BAR),
    PRIMARY_SHARE(
        "Доля во всех прямых подходах",
        DynamicsChartType.LINE,
        DynamicsMetricAggregation.AVERAGE_OR_PEAK,
    ),
    ;

    companion object {
        val DEFAULT: DynamicsMuscleMetric = PRIMARY_SETS
    }
}

internal data class DynamicsMuscleWeekMetrics(
    val primarySets: Int = 0,
    val assistingSets: Int = 0,
    val primaryDays: Int = 0,
    val primaryExercises: Int = 0,
    val primarySharePercent: Double? = null,
) {
    fun valueOf(metric: DynamicsMuscleMetric): Double? = when (metric) {
        DynamicsMuscleMetric.PRIMARY_SETS -> primarySets.toDouble()
        DynamicsMuscleMetric.ASSISTING_SETS -> assistingSets.toDouble()
        DynamicsMuscleMetric.PRIMARY_DAYS -> primaryDays.toDouble()
        DynamicsMuscleMetric.PRIMARY_EXERCISES -> primaryExercises.toDouble()
        DynamicsMuscleMetric.PRIMARY_SHARE -> primarySharePercent
    }
}

internal data class DynamicsMuscleWeekPoint(
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val isCurrentWeek: Boolean,
    val isIncompleteCurrentWeek: Boolean,
    val isFirstHistoryWeek: Boolean,
    val metrics: DynamicsMuscleWeekMetrics,
    val value: Double?,
    val workouts: List<WeeklyWorkoutEntry>,
    val comparisonByMetric: Map<DynamicsMuscleMetric, DynamicsWeekComparison>,
    val programNames: List<String> = emptyList(),
    val hasProgramSwitch: Boolean = false,
    val weekVariants: Set<WeekVariant> = emptySet(),
    val hasMixedWeekVariants: Boolean = false,
    val hasLightenedSession: Boolean = false,
) {
    fun metricValue(metric: DynamicsMuscleMetric): Double? = metrics.valueOf(metric)
}

internal data class MuscleDynamicsSeries(
    val hasCompletedWorkouts: Boolean,
    val muscleId: MuscleId,
    val muscleLabel: String,
    val period: DynamicsPeriod,
    val selectedMetric: DynamicsMuscleMetric,
    val today: LocalDate,
    val currentWeekStart: LocalDate,
    val firstHistoryWeekStart: LocalDate?,
    val weeks: List<DynamicsMuscleWeekPoint>,
    val windowEndWeekStart: LocalDate = currentWeekStart,
    val isFirstHistoryWeekIncomplete: Boolean = false,
    val comparisonBaseline: DynamicsComparisonBaseline = DynamicsComparisonBaseline.PreviousWeek,
    val weekVariantFilter: WeekVariant? = null,
    val visiblePeriodAverage: Double? = null,
    val availableHistoryWeeks: List<LocalDate> = emptyList(),
) {
    val isViewingCurrentPeriod: Boolean
        get() = !windowEndWeekStart.isBefore(currentWeekStart)

    val canShiftBackward: Boolean
        get() {
            val first = firstHistoryWeekStart ?: return false
            val windowStart = weeks.firstOrNull()?.weekStart ?: return false
            return windowStart.isAfter(first)
        }

    fun comparisonFor(weekStart: LocalDate, metric: DynamicsMuscleMetric): DynamicsWeekComparison {
        val point = weeks.firstOrNull { it.weekStart == weekStart }
            ?: return DynamicsWeekComparison(
                currentValue = null,
                baselineValue = null,
                fullPreviousWeekValue = null,
                isSameDaysToDate = false,
                deltaStatus = DynamicsDeltaStatus.NO_DATA,
                formattedDelta = DYNAMICS_NO_DATA_LABEL,
            )
        return point.comparisonByMetric[metric]
            ?: DynamicsWeekComparison(
                currentValue = point.metricValue(metric),
                baselineValue = null,
                fullPreviousWeekValue = null,
                isSameDaysToDate = point.isIncompleteCurrentWeek,
                deltaStatus = DynamicsDeltaStatus.NO_DATA,
                formattedDelta = DYNAMICS_NO_DATA_LABEL,
            )
    }
}

internal fun calculateMuscleDynamicsSeries(
    completedWorkouts: Iterable<WorkoutSession>,
    muscleId: MuscleId,
    period: DynamicsPeriod = DynamicsPeriod.DEFAULT,
    selectedMetric: DynamicsMuscleMetric = DynamicsMuscleMetric.DEFAULT,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
    windowEndWeekStart: LocalDate = calendarWeekStart(today),
    comparisonBaseline: DynamicsComparisonBaseline = DynamicsComparisonBaseline.PreviousWeek,
    weekVariantFilter: WeekVariant? = null,
): MuscleDynamicsSeries {
    val currentWeekStart = calendarWeekStart(today)
    val normalizedEndWeek = calendarWeekStart(windowEndWeekStart)
        .let { if (it.isAfter(currentWeekStart)) currentWeekStart else it }

    val allValidatedSessions = completedWorkouts.mapNotNull { session ->
        val finishedAt = session.summary.finishedAtMillis ?: return@mapNotNull null
        val hasValidSet = session.exercises.any { exercise ->
            exercise.sets.any { it.result.isValid() }
        }
        if (!hasValidSet) return@mapNotNull null
        val localDate = Instant.ofEpochMilli(finishedAt).atZone(zoneId).toLocalDate()
        ValidatedSession(
            session = session,
            finishedAtMillis = finishedAt,
            localDate = localDate,
            weekStart = calendarWeekStart(localDate),
        )
    }

    val hasCompleted = allValidatedSessions.isNotEmpty()
    val firstHistoryDate = allValidatedSessions.minOfOrNull { it.localDate }
    val firstHistoryWeekStart = firstHistoryDate?.let(::calendarWeekStart)
    val isFirstHistoryWeekIncomplete = firstHistoryDate != null && firstHistoryDate.dayOfWeek != DayOfWeek.MONDAY

    val filteredSessions = if (weekVariantFilter == null) {
        allValidatedSessions
    } else {
        allValidatedSessions.filter { it.session.summary.weekVariant == weekVariantFilter }
    }
    val sessionsByWeek = filteredSessions.groupBy { it.weekStart }

    val availableHistoryWeeks = if (firstHistoryWeekStart == null) {
        emptyList()
    } else {
        buildList {
            var cursor = currentWeekStart
            while (!cursor.isBefore(firstHistoryWeekStart)) {
                add(cursor)
                cursor = cursor.minusWeeks(1)
            }
        }
    }

    val weekStarts = List(period.weeks) { index ->
        normalizedEndWeek.minusWeeks((period.weeks - 1 - index).toLong())
    }

    val orderedNonEmptyWeeks = sessionsByWeek.keys.sorted()
    val programSwitchWeeks = mutableSetOf<LocalDate>()
    var previousWeekLastProgram: String? = null
    for (week in orderedNonEmptyWeeks) {
        val sortedInWeek = sessionsByWeek[week].orEmpty()
            .sortedWith(compareBy<ValidatedSession> { it.finishedAtMillis }.thenBy { it.session.summary.id })
        val distinctPrograms = sortedInWeek.mapNotNull {
            it.session.summary.programName.trim().takeIf(String::isNotEmpty)
        }.distinct()
        if (distinctPrograms.isNotEmpty()) {
            val switchedFromPrev = previousWeekLastProgram != null && distinctPrograms.first() != previousWeekLastProgram
            val switchedWithinWeek = distinctPrograms.size > 1
            if (switchedFromPrev || switchedWithinWeek) {
                programSwitchWeeks.add(week)
            }
            previousWeekLastProgram = distinctPrograms.last()
        }
    }

    val metricsCache = mutableMapOf<LocalDate, Pair<DynamicsMuscleWeekMetrics, List<WeeklyWorkoutEntry>>>()
    fun fullWeekData(weekStart: LocalDate): Pair<DynamicsMuscleWeekMetrics, List<WeeklyWorkoutEntry>> =
        metricsCache.getOrPut(weekStart) {
            val weekEnd = weekStart.plusDays(6)
            val effectiveEnd = if (weekStart == currentWeekStart && today.isBefore(weekEnd)) today else weekEnd
            aggregateMuscleSessions(
                sessions = sessionsByWeek[weekStart].orEmpty().filter { !it.localDate.isAfter(effectiveEnd) },
                muscleId = muscleId,
            )
        }

    val daysElapsedInCurrentWeek = ChronoUnit.DAYS.between(currentWeekStart, today).toInt().coerceIn(0, 6)
    val sameDaysCache = mutableMapOf<LocalDate, DynamicsMuscleWeekMetrics>()
    fun sameDaysWeekMetrics(weekStart: LocalDate): DynamicsMuscleWeekMetrics =
        sameDaysCache.getOrPut(weekStart) {
            val cutoff = weekStart.plusDays(daysElapsedInCurrentWeek.toLong())
            aggregateMuscleSessions(
                sessions = sessionsByWeek[weekStart].orEmpty().filter { !it.localDate.isAfter(cutoff) },
                muscleId = muscleId,
            ).first
        }

    val points = weekStarts.map { weekStart ->
        val weekEnd = weekStart.plusDays(6)
        val isCurrentWeek = weekStart == currentWeekStart
        val isIncompleteCurrentWeek = isCurrentWeek && today.isBefore(weekEnd)
        val isFirstHistoryWeek = firstHistoryWeekStart != null && weekStart == firstHistoryWeekStart
        val (metrics, workouts) = fullWeekData(weekStart)

        val weekSessions = sessionsByWeek[weekStart].orEmpty()
            .sortedWith(compareBy<ValidatedSession> { it.finishedAtMillis }.thenBy { it.session.summary.id })
        val programNames = weekSessions.mapNotNull {
            it.session.summary.programName.trim().takeIf(String::isNotEmpty)
        }.distinct()
        val weekVariants = weekSessions.map { it.session.summary.weekVariant }.toSet()
        val hasLightened = weekSessions.any { it.session.summary.isLightened }

        val comparisons = DynamicsMuscleMetric.entries.associateWith { metric ->
            val currentVal = metrics.valueOf(metric)
            when (comparisonBaseline) {
                DynamicsComparisonBaseline.PreviousWeek -> {
                    val previousWeekStart = weekStart.minusWeeks(1)
                    val hasPreviousHistory = firstHistoryWeekStart != null &&
                        !previousWeekStart.isBefore(firstHistoryWeekStart)
                    val fullPrevVal = if (hasPreviousHistory) {
                        fullWeekData(previousWeekStart).first.valueOf(metric)
                    } else {
                        null
                    }
                    val baselineVal = when {
                        !hasPreviousHistory -> null
                        isIncompleteCurrentWeek -> sameDaysWeekMetrics(previousWeekStart).valueOf(metric)
                        else -> fullPrevVal
                    }
                    val delta = formatMuscleDynamicsDelta(
                        metric = metric,
                        current = currentVal,
                        baseline = baselineVal,
                    )
                    DynamicsWeekComparison(
                        currentValue = currentVal,
                        baselineValue = baselineVal,
                        fullPreviousWeekValue = fullPrevVal,
                        isSameDaysToDate = isIncompleteCurrentWeek,
                        deltaStatus = delta.status,
                        formattedDelta = delta.formatted,
                    )
                }

                is DynamicsComparisonBaseline.ManualWeek -> {
                    val manualWeekStart = calendarWeekStart(comparisonBaseline.weekStart)
                    val fullManualVal = fullWeekData(manualWeekStart).first.valueOf(metric)
                    val baselineVal = if (isIncompleteCurrentWeek) {
                        sameDaysWeekMetrics(manualWeekStart).valueOf(metric)
                    } else {
                        fullManualVal
                    }
                    val delta = formatMuscleDynamicsDelta(
                        metric = metric,
                        current = currentVal,
                        baseline = baselineVal,
                    )
                    DynamicsWeekComparison(
                        currentValue = currentVal,
                        baselineValue = baselineVal,
                        fullPreviousWeekValue = fullManualVal,
                        isSameDaysToDate = isIncompleteCurrentWeek,
                        deltaStatus = delta.status,
                        formattedDelta = delta.formatted,
                    )
                }

                DynamicsComparisonBaseline.FourWeekAverage -> {
                    val avgResult = calculateDynamicsFourWeekAverage(
                        targetWeekStart = weekStart,
                        firstHistoryWeekStart = firstHistoryWeekStart,
                        isFirstHistoryWeekIncomplete = isFirstHistoryWeekIncomplete,
                        aggregation = metric.aggregation,
                        valueForWeek = { candidateWeek ->
                            if (isIncompleteCurrentWeek) {
                                sameDaysWeekMetrics(candidateWeek).valueOf(metric)
                            } else {
                                fullWeekData(candidateWeek).first.valueOf(metric)
                            }
                        },
                    )
                    val delta = formatMuscleDynamicsDelta(
                        metric = metric,
                        current = currentVal,
                        baseline = avgResult.value,
                    )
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
            }
        }

        DynamicsMuscleWeekPoint(
            weekStart = weekStart,
            weekEnd = weekEnd,
            isCurrentWeek = isCurrentWeek,
            isIncompleteCurrentWeek = isIncompleteCurrentWeek,
            isFirstHistoryWeek = isFirstHistoryWeek,
            metrics = metrics,
            value = metrics.valueOf(selectedMetric),
            workouts = workouts,
            comparisonByMetric = comparisons,
            programNames = programNames,
            hasProgramSwitch = weekStart in programSwitchWeeks,
            weekVariants = weekVariants,
            hasMixedWeekVariants = weekVariants.size > 1,
            hasLightenedSession = hasLightened,
        )
    }

    val visiblePeriodAverage = calculateVisiblePeriodAverage(
        weekStarts = weekStarts,
        currentWeekStart = currentWeekStart,
        today = today,
        firstHistoryWeekStart = firstHistoryWeekStart,
        isFirstHistoryWeekIncomplete = isFirstHistoryWeekIncomplete,
        aggregation = selectedMetric.aggregation,
        valueForWeek = { weekStart -> fullWeekData(weekStart).first.valueOf(selectedMetric) },
    )

    return MuscleDynamicsSeries(
        hasCompletedWorkouts = hasCompleted,
        muscleId = muscleId,
        muscleLabel = MuscleCatalog.node(muscleId).label,
        period = period,
        selectedMetric = selectedMetric,
        today = today,
        currentWeekStart = currentWeekStart,
        firstHistoryWeekStart = firstHistoryWeekStart,
        weeks = points,
        windowEndWeekStart = normalizedEndWeek,
        isFirstHistoryWeekIncomplete = isFirstHistoryWeekIncomplete,
        comparisonBaseline = comparisonBaseline,
        weekVariantFilter = weekVariantFilter,
        visiblePeriodAverage = visiblePeriodAverage,
        availableHistoryWeeks = availableHistoryWeeks,
    )
}

private fun aggregateMuscleSessions(
    sessions: List<ValidatedSession>,
    muscleId: MuscleId,
): Pair<DynamicsMuscleWeekMetrics, List<WeeklyWorkoutEntry>> {
    if (sessions.isEmpty()) {
        return DynamicsMuscleWeekMetrics() to emptyList()
    }

    val node = MuscleCatalog.node(muscleId)
    val allSetRecords = mutableListOf<MuscleSetRecord>()
    var totalWeeklyDirectSets = 0
    val primaryDays = linkedSetOf<LocalDate>()
    val primaryExercises = linkedSetOf<String>()

    for (item in sessions) {
        for (exercise in item.session.exercises) {
            val validSets = exercise.sets.filter { it.result.isValid() }
            if (validSets.isEmpty()) continue
            val markup = exercise.snapshot?.muscles ?: MuscleMarkup.EMPTY
            val exerciseRecords = validSets.map {
                MuscleSetRecord(exerciseType = exercise.type, markup = markup)
            }
            allSetRecords.addAll(exerciseRecords)

            if (exercise.type != ExerciseType.DISTANCE && markup.primary.isNotEmpty()) {
                totalWeeklyDirectSets += validSets.size
                val exerciseParticipation = calculateMuscleParticipation(exerciseRecords)
                val counts = if (node.isAnatomical) {
                    exerciseParticipation.countForAnatomical(muscleId)
                } else {
                    exerciseParticipation.countForFunctionalGroup(muscleId)
                }
                if (counts.primarySets > 0) {
                    primaryDays.add(item.localDate)
                    val canonicalKey = exercise.catalogExerciseId
                        ?.trim()
                        ?.takeIf(String::isNotEmpty)
                        ?.let { "id:$it" }
                        ?: "name:${normalizeExerciseName(exercise.name)}"
                    primaryExercises.add(canonicalKey)
                }
            }
        }
    }

    val summary = calculateMuscleParticipation(allSetRecords)
    val counts = if (node.isAnatomical) {
        summary.countForAnatomical(muscleId)
    } else {
        summary.countForFunctionalGroup(muscleId)
    }
    val sharePercent = if (totalWeeklyDirectSets > 0) {
        (counts.primarySets.toDouble() / totalWeeklyDirectSets.toDouble()) * 100.0
    } else {
        null
    }

    val (_, entries) = aggregateSessions(sessions)
    return DynamicsMuscleWeekMetrics(
        primarySets = counts.primarySets,
        assistingSets = counts.assistingSets,
        primaryDays = primaryDays.size,
        primaryExercises = primaryExercises.size,
        primarySharePercent = sharePercent,
    ) to entries
}

internal fun formatMuscleDynamicsMetricValue(
    metric: DynamicsMuscleMetric,
    value: Double?,
): String {
    if (value == null) return "—"
    return when (metric) {
        DynamicsMuscleMetric.PRIMARY_SETS,
        DynamicsMuscleMetric.ASSISTING_SETS,
        DynamicsMuscleMetric.PRIMARY_DAYS,
        DynamicsMuscleMetric.PRIMARY_EXERCISES,
        -> formatHistoryGroupedNumber(value)
        DynamicsMuscleMetric.PRIMARY_SHARE -> "${formatPercentNumber(value)}%"
    }
}

internal fun formatMuscleDynamicsDelta(
    metric: DynamicsMuscleMetric,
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

    val sign = if (diff > 0.0) "+" else MINUS_SIGN

    if (metric == DynamicsMuscleMetric.PRIMARY_SHARE) {
        val ppText = formatPercentNumber(abs(diff))
        return DynamicsDelta(
            status = DynamicsDeltaStatus.CHANGE,
            formatted = "$sign$ppText п. п.",
            absoluteDiff = diff,
            percentDiff = null,
        )
    }

    val absDiffText = formatHistoryGroupedNumber(abs(diff))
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
