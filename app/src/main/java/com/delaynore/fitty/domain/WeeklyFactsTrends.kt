package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val SEQUENTIAL_WEEKS_COUNT = 4
private const val HABIT_BLOCK_WEEKS = 4
private const val HABIT_MIN_ACTIVE_WEEKS = 3
private const val HABIT_MIN_WORKOUTS = 6
private const val TREND_EPSILON = 1e-6

private const val THRESHOLD_WORKOUTS_PER_WEEK = 1.0
private const val THRESHOLD_AVG_DURATION_MIN = 10.0
private const val THRESHOLD_PERCENT = 0.20
private const val THRESHOLD_SETS_PER_WEEK = 5.0
private const val THRESHOLD_DISTANCE_KM_PER_WEEK = 1.0
private const val THRESHOLD_REPS_PER_WEEK = 20.0
private const val THRESHOLD_DURATION_EXERCISE_MIN_PER_WEEK = 2.0
private const val THRESHOLD_UNIQUE_EXERCISES_PER_WEEK = 3.0
private const val THRESHOLD_MUSCLE_SHARE_PP = 10.0
private const val THRESHOLD_EQUIPMENT_SHARE_PP = 20.0
private const val THRESHOLD_TIME_OF_DAY_SHARE_PP = 25.0

private enum class TrendDirection(val key: String) {
    UP("up"),
    DOWN("down"),
}

private enum class TrendMetricFormat {
    WORKOUTS_PER_WEEK,
    MINUTES,
    SETS_PER_WEEK,
    TONNAGE_KG,
    DISTANCE_KM,
    REPS_PER_WEEK,
    DURATION_EXERCISE_MIN,
    UNIQUE_EXERCISES,
    PERCENT_POINTS,
}

private data class TrendMetricSpec(
    val key: String,
    val dedupKey: String,
    val titleSubject: String,
    val bodySubjectNominative: String,
    val format: TrendMetricFormat,
    val actionForPeriod: (DynamicsPeriod) -> WeeklyFactAction,
    val thresholdCheck: (base: Double, current: Double) -> Double?,
)

private data class PeriodMetricsSnapshot(
    val workoutsCount: Int,
    val activeWeeksCount: Int,
    val weeksDivisor: Double,
    val totalDurationMinutes: Double,
    val workoutsWithDurationCount: Int,
    val totalSets: Int,
    val externalTonnageKg: Double,
    val distanceKm: Double,
    val totalReps: Int,
    val durationExerciseMinutes: Double,
    val uniqueExercisesSumAcrossWeeks: Int,
    val directSetsByMuscle: Map<MuscleMapZone, Int>,
    val totalDirectMuscleSets: Int,
    val setsByEquipmentKey: Map<String, Int>,
    val equipmentLabelByKey: Map<String, String>,
    val totalKnownEquipmentSets: Int,
    val workoutsByTimeOfDay: Map<TimeOfDayBucket, Int>,
    val totalTimedWorkouts: Int,
) {
    val workoutsPerWeek: Double
        get() = workoutsCount / weeksDivisor

    val avgDurationMinutes: Double?
        get() = if (workoutsWithDurationCount > 0) totalDurationMinutes / workoutsWithDurationCount else null

    val setsPerWeek: Double
        get() = totalSets / weeksDivisor

    val externalTonnagePerWeek: Double
        get() = externalTonnageKg / weeksDivisor

    val distanceKmPerWeek: Double
        get() = distanceKm / weeksDivisor

    val repsPerWeek: Double
        get() = totalReps / weeksDivisor

    val durationExerciseMinPerWeek: Double
        get() = durationExerciseMinutes / weeksDivisor

    val uniqueExercisesPerWeek: Double
        get() = uniqueExercisesSumAcrossWeeks / weeksDivisor

    fun muscleSharePercent(zone: MuscleMapZone): Double? =
        if (totalDirectMuscleSets > 0) {
            ((directSetsByMuscle[zone] ?: 0).toDouble() / totalDirectMuscleSets.toDouble()) * 100.0
        } else {
            null
        }

    fun equipmentSharePercent(equipmentKey: String): Double? =
        if (totalKnownEquipmentSets > 0) {
            ((setsByEquipmentKey[equipmentKey] ?: 0).toDouble() / totalKnownEquipmentSets.toDouble()) * 100.0
        } else {
            null
        }

    fun timeOfDaySharePercent(bucket: TimeOfDayBucket): Double? =
        if (totalTimedWorkouts > 0) {
            ((workoutsByTimeOfDay[bucket] ?: 0).toDouble() / totalTimedWorkouts.toDouble()) * 100.0
        } else {
            null
        }
}

private data class PeriodContextFlags(
    val hasProgramSwitch: Boolean,
    val hasLightenedSession: Boolean,
) {
    fun bodyNote(): String? = when {
        hasProgramSwitch && hasLightenedSession ->
            "За этот период менялась программа и были облегчённые тренировки."
        hasProgramSwitch ->
            "За этот период менялась программа."
        hasLightenedSession ->
            "В этом периоде были облегчённые тренировки."
        else -> null
    }

    fun detailLines(): List<String> = buildList {
        if (hasProgramSwitch) {
            add("Контекст периода: за период менялась программа тренировок.")
        }
        if (hasLightenedSession) {
            add("Контекст периода: в периоде были облегчённые тренировки (Lightened session).")
        }
    }
}

internal fun buildTrendCandidates(
    completedWorkouts: List<WorkoutSession>,
    weekStart: LocalDate,
    today: LocalDate,
    isIncompleteCurrentWeek: Boolean,
    zoneId: ZoneId,
): List<WeeklyFact> {
    if (completedWorkouts.isEmpty()) return emptyList()

    val indexedAll = completedWorkouts
        .mapNotNull { session ->
            val finishedAt = session.summary.finishedAtMillis ?: return@mapNotNull null
            val localDate = Instant.ofEpochMilli(finishedAt).atZone(zoneId).toLocalDate()
            IndexedWeekSession(
                session = session,
                finishedAtMillis = finishedAt,
                localDate = localDate,
            )
        }
        .sortedWith(
            compareBy<IndexedWeekSession> { it.finishedAtMillis }
                .thenBy { it.session.summary.id },
        )

    val candidates = mutableListOf<WeeklyFact>()
    candidates.addAll(
        buildSequentialTrendCandidates(
            indexedAll = indexedAll,
            weekStart = weekStart,
            today = today,
            isIncompleteCurrentWeek = isIncompleteCurrentWeek,
            zoneId = zoneId,
        ),
    )
    candidates.addAll(
        buildHabitShiftTrendCandidates(
            indexedAll = indexedAll,
            weekStart = weekStart,
            isIncompleteCurrentWeek = isIncompleteCurrentWeek,
            zoneId = zoneId,
        ),
    )
    return candidates
}

private fun buildSequentialTrendCandidates(
    indexedAll: List<IndexedWeekSession>,
    weekStart: LocalDate,
    today: LocalDate,
    isIncompleteCurrentWeek: Boolean,
    zoneId: ZoneId,
): List<WeeklyFact> {
    val weekStarts = (SEQUENTIAL_WEEKS_COUNT - 1 downTo 0).map { offset ->
        weekStart.minusWeeks(offset.toLong())
    }
    val maxDayOffset = if (isIncompleteCurrentWeek) {
        ChronoUnit.DAYS.between(weekStart, today).coerceIn(0L, 6L)
    } else {
        6L
    }

    val sessionsByWeek = weekStarts.map { start ->
        val end = start.plusDays(maxDayOffset)
        indexedAll.filter { !it.localDate.isBefore(start) && !it.localDate.isAfter(end) }
    }
    val allPeriodSessions = sessionsByWeek.flatten()
    if (allPeriodSessions.isEmpty()) return emptyList()

    val snapshots = sessionsByWeek.map { sessions ->
        computePeriodSnapshot(sessions = sessions, weeksDivisor = 1.0, zoneId = zoneId)
    }
    val contextFlags = computeContextFlags(allPeriodSessions)

    val firstWeekRange = formatDateRange(weekStarts.first(), weekStarts.first().plusDays(maxDayOffset))
    val lastWeekRange = formatDateRange(weekStarts.last(), weekStarts.last().plusDays(maxDayOffset))
    val alignmentNote = if (isIncompleteCurrentWeek) {
        "Сравнение по одинаковым дням недели (${maxDayOffset + 1} дн. в каждой из 4 недель)."
    } else {
        null
    }

    val facts = mutableListOf<WeeklyFact>()
    val allSpecs = buildMetricSpecs(snapshots)

    for ((spec, valueExtractor) in allSpecs) {
        val values = snapshots.map(valueExtractor)
        if (values.any { it == null }) continue
        val nums = values.map { it!! }

        val isStrictlyUp = (0 until nums.lastIndex).all { i -> nums[i + 1] > nums[i] + TREND_EPSILON }
        val isStrictlyDown = (0 until nums.lastIndex).all { i -> nums[i + 1] < nums[i] - TREND_EPSILON }
        if (!isStrictlyUp && !isStrictlyDown) continue

        val firstValue = nums.first()
        val lastValue = nums.last()
        val multiple = spec.thresholdCheck(firstValue, lastValue) ?: continue
        val direction = if (isStrictlyUp) TrendDirection.UP else TrendDirection.DOWN

        val formattedFirst = formatTrendValue(firstValue, spec.format)
        val formattedLast = formatTrendValue(lastValue, spec.format)
        val formattedDelta = formatTrendDelta(firstValue, lastValue, spec.format)
        val directionVerb = if (direction == TrendDirection.UP) "растёт" else "снижается"
        val directionNoun = if (direction == TrendDirection.UP) "рост" else "снижение"

        val title = "${spec.titleSubject}: $directionNoun 3 недели подряд"
        val baseBody = "${spec.bodySubjectNominative} у тебя $directionVerb уже 3 шага подряд: с $formattedFirst до $formattedLast ($formattedDelta)."
        val body = listOfNotNull(baseBody, contextFlags.bodyNote()).joinToString(" ")

        val seriesLine = weekStarts.zip(nums).joinToString(" → ") { (ws, v) ->
            "${ws.format(SHORT_DATE_FORMATTER)}: ${formatTrendValue(v, spec.format)}"
        }

        val detailsLines = buildList {
            add("Сравниваемые периоды: $firstWeekRange и $lastWeekRange")
            add("Исходные значения: $formattedFirst → $formattedLast")
            add("Разница: $formattedDelta")
            add("По неделям: $seriesLine")
            if (alignmentNote != null) add(alignmentNote)
            addAll(contextFlags.detailLines())
            add("Правило: 3 последовательных шага в одну сторону за 4 смежные недели с достижением минимального порога.")
        }

        facts.add(
            WeeklyFact(
                id = "trend:sequential:${spec.key}:${direction.key}",
                kind = WeeklyFactKind.TREND_SEQUENTIAL,
                category = WeeklyFactCategory.TREND,
                title = title,
                body = body,
                details = WeeklyFactDetails(
                    summary = "Последовательное изменение за 4 недели",
                    lines = detailsLines,
                ),
                dedupKeys = setOf(spec.dedupKey),
                repeatKey = "TREND_SEQUENTIAL:${spec.key}:${direction.key}",
                sortScore = multiple,
                action = spec.actionForPeriod(DynamicsPeriod.WEEKS_4),
            ),
        )
    }

    return facts
}

private fun buildHabitShiftTrendCandidates(
    indexedAll: List<IndexedWeekSession>,
    weekStart: LocalDate,
    isIncompleteCurrentWeek: Boolean,
    zoneId: ZoneId,
): List<WeeklyFact> {
    val lastCompletedWeekStart = if (isIncompleteCurrentWeek) {
        weekStart.minusWeeks(1)
    } else {
        weekStart
    }
    val recentStart = lastCompletedWeekStart.minusWeeks((HABIT_BLOCK_WEEKS - 1).toLong())
    val recentEnd = lastCompletedWeekStart.plusDays(6)
    val previousStart = recentStart.minusWeeks(HABIT_BLOCK_WEEKS.toLong())
    val previousEnd = recentStart.minusDays(1)

    val previousSessions = indexedAll.filter {
        !it.localDate.isBefore(previousStart) && !it.localDate.isAfter(previousEnd)
    }
    val recentSessions = indexedAll.filter {
        !it.localDate.isBefore(recentStart) && !it.localDate.isAfter(recentEnd)
    }

    val previousSnapshot = computePeriodSnapshot(
        sessions = previousSessions,
        weeksDivisor = HABIT_BLOCK_WEEKS.toDouble(),
        zoneId = zoneId,
    )
    val recentSnapshot = computePeriodSnapshot(
        sessions = recentSessions,
        weeksDivisor = HABIT_BLOCK_WEEKS.toDouble(),
        zoneId = zoneId,
    )

    if (previousSnapshot.activeWeeksCount < HABIT_MIN_ACTIVE_WEEKS ||
        previousSnapshot.workoutsCount < HABIT_MIN_WORKOUTS ||
        recentSnapshot.activeWeeksCount < HABIT_MIN_ACTIVE_WEEKS ||
        recentSnapshot.workoutsCount < HABIT_MIN_WORKOUTS
    ) {
        return emptyList()
    }

    val contextFlags = computeContextFlags(previousSessions + recentSessions)
    val previousRange = formatDateRange(previousStart, previousEnd)
    val recentRange = formatDateRange(recentStart, recentEnd)

    val facts = mutableListOf<WeeklyFact>()
    val allSpecs = buildMetricSpecs(listOf(previousSnapshot, recentSnapshot))

    for ((spec, valueExtractor) in allSpecs) {
        val prevValue = valueExtractor(previousSnapshot) ?: continue
        val recentValue = valueExtractor(recentSnapshot) ?: continue
        val multiple = spec.thresholdCheck(prevValue, recentValue) ?: continue
        val direction = if (recentValue > prevValue) TrendDirection.UP else TrendDirection.DOWN

        val formattedPrev = formatTrendValue(prevValue, spec.format)
        val formattedRecent = formatTrendValue(recentValue, spec.format)
        val formattedDelta = formatTrendDelta(prevValue, recentValue, spec.format)
        val directionWord = if (direction == TrendDirection.UP) "выше" else "ниже"
        val directionVerb = if (direction == TrendDirection.UP) "выросла" else "снизилась"

        val title = "${spec.titleSubject}: $directionWord за последние 4 недели"
        val baseBody = "За последние 4 завершённые недели ${spec.bodySubjectNominative.lowercase(Locale.ROOT)} у тебя $directionVerb с $formattedPrev до $formattedRecent ($formattedDelta)."
        val body = listOfNotNull(baseBody, contextFlags.bodyNote()).joinToString(" ")

        val detailsLines = buildList {
            add("Предыдущие 4 недели ($previousRange): $formattedPrev")
            add("Последние 4 недели ($recentRange): $formattedRecent")
            add("Разница: $formattedDelta")
            add("Активность блоков: ${previousSnapshot.activeWeeksCount} нед. / ${previousSnapshot.workoutsCount} тр. и ${recentSnapshot.activeWeeksCount} нед. / ${recentSnapshot.workoutsCount} тр.")
            addAll(contextFlags.detailLines())
            add("Правило: сравнение двух смежных блоков по 4 завершённые недели (минимум $HABIT_MIN_ACTIVE_WEEKS активные недели и $HABIT_MIN_WORKOUTS тренировок в каждом блоке).")
        }

        facts.add(
            WeeklyFact(
                id = "trend:habit:${spec.key}:${direction.key}",
                kind = WeeklyFactKind.TREND_HABIT_SHIFT,
                category = WeeklyFactCategory.TREND,
                title = title,
                body = body,
                details = WeeklyFactDetails(
                    summary = "Смена привычки: 4 недели к предыдущим 4 неделям",
                    lines = detailsLines,
                ),
                dedupKeys = setOf(spec.dedupKey),
                repeatKey = "TREND_HABIT_SHIFT:${spec.key}:${direction.key}",
                sortScore = multiple,
                action = spec.actionForPeriod(DynamicsPeriod.WEEKS_8),
            ),
        )
    }

    return facts
}

private fun buildMetricSpecs(
    snapshots: List<PeriodMetricsSnapshot>,
): List<Pair<TrendMetricSpec, (PeriodMetricsSnapshot) -> Double?>> {
    val specs = mutableListOf<Pair<TrendMetricSpec, (PeriodMetricsSnapshot) -> Double?>>()

    // 1. Workout frequency (>= 1 workout/week)
    specs.add(
        TrendMetricSpec(
            key = "workout_frequency",
            dedupKey = "metric:workout_frequency",
            titleSubject = "Частота тренировок",
            bodySubjectNominative = "Частота тренировок",
            format = TrendMetricFormat.WORKOUTS_PER_WEEK,
            actionForPeriod = { period -> WeeklyFactAction.OpenDynamicsWorkoutMetric(DynamicsWorkoutMetric.WORKOUTS, period) },
            thresholdCheck = { base, current -> absoluteThresholdMultiple(base, current, THRESHOLD_WORKOUTS_PER_WEEK) },
        ) to { it.workoutsPerWeek },
    )

    // 2. Average workout duration (>= 10 min)
    specs.add(
        TrendMetricSpec(
            key = "average_duration",
            dedupKey = "metric:average_duration",
            titleSubject = "Средняя длительность",
            bodySubjectNominative = "Средняя длительность тренировок",
            format = TrendMetricFormat.MINUTES,
            actionForPeriod = { period -> WeeklyFactAction.OpenDynamicsWorkoutMetric(DynamicsWorkoutMetric.AVERAGE_DURATION, period) },
            thresholdCheck = { base, current -> absoluteThresholdMultiple(base, current, THRESHOLD_AVG_DURATION_MIN) },
        ) to { it.avgDurationMinutes },
    )

    // 3. Sets (>= 20% and >= 5/week)
    specs.add(
        TrendMetricSpec(
            key = "sets",
            dedupKey = "metric:sets",
            titleSubject = "Подходы",
            bodySubjectNominative = "Количество подходов",
            format = TrendMetricFormat.SETS_PER_WEEK,
            actionForPeriod = { period -> WeeklyFactAction.OpenDynamicsWorkoutMetric(DynamicsWorkoutMetric.SETS, period) },
            thresholdCheck = { base, current -> percentAndAbsoluteThresholdMultiple(base, current, THRESHOLD_PERCENT, THRESHOLD_SETS_PER_WEEK) },
        ) to { it.setsPerWeek },
    )

    // 4. External tonnage (>= 20%)
    specs.add(
        TrendMetricSpec(
            key = "external_tonnage",
            dedupKey = "metric:external_tonnage",
            titleSubject = "Внешний тоннаж",
            bodySubjectNominative = "Внешний тоннаж",
            format = TrendMetricFormat.TONNAGE_KG,
            actionForPeriod = { period -> WeeklyFactAction.OpenDynamicsWorkoutMetric(DynamicsWorkoutMetric.EXTERNAL_TONNAGE, period) },
            thresholdCheck = { base, current -> percentThresholdMultiple(base, current, THRESHOLD_PERCENT) },
        ) to { it.externalTonnagePerWeek },
    )

    // 5. Distance (>= 20% and >= 1 km/week)
    specs.add(
        TrendMetricSpec(
            key = "distance",
            dedupKey = "metric:distance",
            titleSubject = "Дистанция",
            bodySubjectNominative = "Дистанция",
            format = TrendMetricFormat.DISTANCE_KM,
            actionForPeriod = { period -> WeeklyFactAction.OpenDynamicsWorkoutMetric(DynamicsWorkoutMetric.DISTANCE, period) },
            thresholdCheck = { base, current -> percentAndAbsoluteThresholdMultiple(base, current, THRESHOLD_PERCENT, THRESHOLD_DISTANCE_KM_PER_WEEK) },
        ) to { it.distanceKmPerWeek },
    )

    // 6. Reps (>= 20% and >= 20/week)
    specs.add(
        TrendMetricSpec(
            key = "reps",
            dedupKey = "metric:reps",
            titleSubject = "Повторения",
            bodySubjectNominative = "Количество повторений",
            format = TrendMetricFormat.REPS_PER_WEEK,
            actionForPeriod = { period -> WeeklyFactAction.OpenDynamicsWorkoutMetric(DynamicsWorkoutMetric.WEIGHTED_REPS, period) },
            thresholdCheck = { base, current -> percentAndAbsoluteThresholdMultiple(base, current, THRESHOLD_PERCENT, THRESHOLD_REPS_PER_WEEK) },
        ) to { it.repsPerWeek },
    )

    // 7. Duration exercises (>= 20% and >= 2 min/week)
    specs.add(
        TrendMetricSpec(
            key = "duration_exercise",
            dedupKey = "metric:duration_exercise",
            titleSubject = "Время упражнений",
            bodySubjectNominative = "Время упражнений на удержание",
            format = TrendMetricFormat.DURATION_EXERCISE_MIN,
            actionForPeriod = { period -> WeeklyFactAction.OpenDynamicsWorkoutMetric(DynamicsWorkoutMetric.EXERCISE_DURATION, period) },
            thresholdCheck = { base, current -> percentAndAbsoluteThresholdMultiple(base, current, THRESHOLD_PERCENT, THRESHOLD_DURATION_EXERCISE_MIN_PER_WEEK) },
        ) to { it.durationExerciseMinPerWeek },
    )

    // 8. Unique exercises (>= 3/week)
    specs.add(
        TrendMetricSpec(
            key = "unique_exercises",
            dedupKey = "metric:unique_exercises",
            titleSubject = "Разнообразие упражнений",
            bodySubjectNominative = "Количество уникальных упражнений",
            format = TrendMetricFormat.UNIQUE_EXERCISES,
            actionForPeriod = { period -> WeeklyFactAction.OpenDynamicsWorkoutMetric(DynamicsWorkoutMetric.UNIQUE_EXERCISES, period) },
            thresholdCheck = { base, current -> absoluteThresholdMultiple(base, current, THRESHOLD_UNIQUE_EXERCISES_PER_WEEK) },
        ) to { it.uniqueExercisesPerWeek },
    )

    // 9. Muscle group share (>= 10 pp)
    val allZones = snapshots
        .flatMap { it.directSetsByMuscle.keys }
        .distinct()
        .sortedBy { it.name }
    for (zone in allZones) {
        val label = zone.russianLabel()
        specs.add(
            TrendMetricSpec(
                key = "muscle_share:${zone.name}",
                dedupKey = "metric:muscle_share:${zone.name}",
                titleSubject = "Доля мышц — $label",
                bodySubjectNominative = "Доля подходов на «$label»",
                format = TrendMetricFormat.PERCENT_POINTS,
                actionForPeriod = { period -> WeeklyFactAction.OpenDynamicsMuscle(zone, period) },
                thresholdCheck = { base, current -> absoluteThresholdMultiple(base, current, THRESHOLD_MUSCLE_SHARE_PP) },
            ) to { it.muscleSharePercent(zone) },
        )
    }

    // 10. Primary equipment share (>= 20 pp), snapshot-only
    val equipmentLabels = linkedMapOf<String, String>()
    for (snapshot in snapshots) {
        equipmentLabels.putAll(snapshot.equipmentLabelByKey)
    }
    for (equipmentKey in equipmentLabels.keys.sorted()) {
        val label = equipmentLabels[equipmentKey].orEmpty()
        specs.add(
            TrendMetricSpec(
                key = "equipment_share:$equipmentKey",
                dedupKey = "metric:equipment_share:$equipmentKey",
                titleSubject = "Оборудование — $label",
                bodySubjectNominative = "Доля подходов с оборудованием «$label»",
                format = TrendMetricFormat.PERCENT_POINTS,
                actionForPeriod = { period -> WeeklyFactAction.OpenDynamicsWorkoutMetric(DynamicsWorkoutMetric.WORKOUTS, period) },
                thresholdCheck = { base, current -> absoluteThresholdMultiple(base, current, THRESHOLD_EQUIPMENT_SHARE_PP) },
            ) to { it.equipmentSharePercent(equipmentKey) },
        )
    }

    // 11. Time of day share (>= 25 pp)
    val allBuckets = snapshots
        .flatMap { it.workoutsByTimeOfDay.keys }
        .distinct()
        .sortedBy { it.ordinal }
    for (bucket in allBuckets) {
        specs.add(
            TrendMetricSpec(
                key = "time_of_day_share:${bucket.name}",
                dedupKey = "metric:time_of_day_share:${bucket.name}",
                titleSubject = "Время суток — ${bucket.noun}",
                bodySubjectNominative = "Доля тренировок ${bucket.adverb}",
                format = TrendMetricFormat.PERCENT_POINTS,
                actionForPeriod = { period -> WeeklyFactAction.OpenDynamicsWorkoutMetric(DynamicsWorkoutMetric.WORKOUTS, period) },
                thresholdCheck = { base, current -> absoluteThresholdMultiple(base, current, THRESHOLD_TIME_OF_DAY_SHARE_PP) },
            ) to { it.timeOfDaySharePercent(bucket) },
        )
    }

    return specs
}

private fun computePeriodSnapshot(
    sessions: List<IndexedWeekSession>,
    weeksDivisor: Double,
    zoneId: ZoneId,
): PeriodMetricsSnapshot {
    val activeWeeks = hashSetOf<LocalDate>()
    val uniqueExercisesByWeek = linkedMapOf<LocalDate, MutableSet<String>>()

    var totalDurationMinutes = 0.0
    var workoutsWithDurationCount = 0
    var totalSets = 0
    var externalTonnageKg = 0.0
    var distanceMeters = 0.0
    var totalReps = 0
    var durationExerciseSeconds = 0

    val directSetsByMuscle = linkedMapOf<MuscleMapZone, Int>()
    var totalDirectMuscleSets = 0

    val setsByEquipmentKey = linkedMapOf<String, Int>()
    val equipmentLabelByKey = linkedMapOf<String, String>()
    var totalKnownEquipmentSets = 0

    val workoutsByTimeOfDay = linkedMapOf<TimeOfDayBucket, Int>()
    var totalTimedWorkouts = 0

    for (indexed in sessions) {
        val weekKey = calendarWeekStart(indexed.localDate)
        activeWeeks.add(weekKey)

        val startedAt = indexed.session.summary.startedAtMillis
        if (startedAt != null && indexed.finishedAtMillis > startedAt) {
            totalDurationMinutes += (indexed.finishedAtMillis - startedAt).toDouble() / 60_000.0
            workoutsWithDurationCount += 1
        }

        val bucket = indexed.startTimeBucket(zoneId)
        if (bucket != null) {
            workoutsByTimeOfDay[bucket] = (workoutsByTimeOfDay[bucket] ?: 0) + 1
            totalTimedWorkouts += 1
        }

        val weekExerciseKeys = uniqueExercisesByWeek.getOrPut(weekKey) { linkedSetOf() }

        for (exercise in indexed.session.exercises) {
            val validSets = exercise.sets.filter { it.result.isValid() }
            if (validSets.isEmpty()) continue

            weekExerciseKeys.add(canonicalExerciseKey(exercise))
            val setCount = validSets.size
            totalSets += setCount

            val weightMethod = exercise.effectiveWeightRecordingMethod()
            val isPerSideSet = exercise.snapshot?.isPerSideSet == true && isPerSideSetAllowed(exercise.type)

            for (set in validSets) {
                val volume = calculateSetVolume(
                    result = set.result,
                    weightRecordingMethod = weightMethod,
                    isPerSideSet = isPerSideSet,
                )
                when (set.result) {
                    is SetResult.WeightAndReps -> {
                        totalReps += volume.repetitions
                        externalTonnageKg += volume.externalTonnageKg
                    }
                    is SetResult.Reps -> {
                        totalReps += volume.repetitions
                    }
                    is SetResult.Duration -> {
                        durationExerciseSeconds += volume.durationSeconds
                    }
                    is SetResult.Distance -> {
                        distanceMeters += volume.distanceMeters
                    }
                }
            }

            if (exercise.type != ExerciseType.DISTANCE) {
                val primaryZones = exercise.snapshot?.muscles?.primary
                    ?.mapNotNull { it.toMuscleMapZone() }
                    ?.toSet()
                    .orEmpty()
                for (zone in primaryZones) {
                    directSetsByMuscle[zone] = (directSetsByMuscle[zone] ?: 0) + setCount
                    totalDirectMuscleSets += setCount
                }
            }

            // Snapshot-only Primary equipment: ignore null snapshot or Unspecified.
            when (val primary = exercise.snapshot?.primaryEquipment) {
                is PrimaryEquipment.Specific -> {
                    val key = primary.equipment.id
                    setsByEquipmentKey[key] = (setsByEquipmentKey[key] ?: 0) + setCount
                    equipmentLabelByKey[key] = primary.equipment.label
                    totalKnownEquipmentSets += setCount
                }
                PrimaryEquipment.EquipmentFree -> {
                    val key = "equipment_free"
                    setsByEquipmentKey[key] = (setsByEquipmentKey[key] ?: 0) + setCount
                    equipmentLabelByKey[key] = "Без оборудования"
                    totalKnownEquipmentSets += setCount
                }
                PrimaryEquipment.Unspecified, null -> Unit
            }
        }
    }

    val uniqueExercisesSumAcrossWeeks = uniqueExercisesByWeek.values.sumOf { it.size }

    return PeriodMetricsSnapshot(
        workoutsCount = sessions.size,
        activeWeeksCount = activeWeeks.size,
        weeksDivisor = weeksDivisor,
        totalDurationMinutes = totalDurationMinutes,
        workoutsWithDurationCount = workoutsWithDurationCount,
        totalSets = totalSets,
        externalTonnageKg = externalTonnageKg,
        distanceKm = distanceMeters / 1000.0,
        totalReps = totalReps,
        durationExerciseMinutes = durationExerciseSeconds / 60.0,
        uniqueExercisesSumAcrossWeeks = uniqueExercisesSumAcrossWeeks,
        directSetsByMuscle = directSetsByMuscle,
        totalDirectMuscleSets = totalDirectMuscleSets,
        setsByEquipmentKey = setsByEquipmentKey,
        equipmentLabelByKey = equipmentLabelByKey,
        totalKnownEquipmentSets = totalKnownEquipmentSets,
        workoutsByTimeOfDay = workoutsByTimeOfDay,
        totalTimedWorkouts = totalTimedWorkouts,
    )
}

private fun computeContextFlags(sessions: List<IndexedWeekSession>): PeriodContextFlags {
    val programIds = sessions.mapNotNull { it.session.summary.programId }.distinct()
    val programNames = sessions.map { it.session.summary.programName.trim() }.filter(String::isNotEmpty).distinct()
    val hasProgramSwitch = programIds.size > 1 || programNames.size > 1
    val hasLightenedSession = sessions.any { it.session.summary.isLightened }
    return PeriodContextFlags(
        hasProgramSwitch = hasProgramSwitch,
        hasLightenedSession = hasLightenedSession,
    )
}

private fun absoluteThresholdMultiple(base: Double, current: Double, threshold: Double): Double? {
    val diff = abs(current - base)
    return if (diff + TREND_EPSILON >= threshold) diff / threshold else null
}

private fun percentThresholdMultiple(base: Double, current: Double, percentThreshold: Double): Double? {
    if (base <= TREND_EPSILON) return null
    val ratio = abs(current - base) / base
    return if (ratio + TREND_EPSILON >= percentThreshold) ratio / percentThreshold else null
}

private fun percentAndAbsoluteThresholdMultiple(
    base: Double,
    current: Double,
    percentThreshold: Double,
    absoluteThreshold: Double,
): Double? {
    if (base <= TREND_EPSILON) return null
    val diff = abs(current - base)
    val ratio = diff / base
    return if (ratio + TREND_EPSILON >= percentThreshold && diff + TREND_EPSILON >= absoluteThreshold) {
        ratio / percentThreshold
    } else {
        null
    }
}

private fun formatDateRange(start: LocalDate, end: LocalDate): String =
    "${start.format(SHORT_DATE_FORMATTER)}–${end.format(SHORT_DATE_FORMATTER)}"

private fun formatCompactDecimal(value: Double): String {
    val roundedInt = value.roundToInt().toDouble()
    return if (abs(value - roundedInt) < 0.05) {
        roundedInt.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", value).replace('.', ',')
    }
}

private fun formatTrendValue(value: Double, format: TrendMetricFormat): String = when (format) {
    TrendMetricFormat.WORKOUTS_PER_WEEK -> "${formatCompactDecimal(value)} тр./нед."
    TrendMetricFormat.MINUTES -> "${formatCompactDecimal(value)} мин"
    TrendMetricFormat.SETS_PER_WEEK -> "${formatCompactDecimal(value)} подх./нед."
    TrendMetricFormat.TONNAGE_KG -> "${formatCompactDecimal(value)} кг/нед."
    TrendMetricFormat.DISTANCE_KM -> "${formatCompactDecimal(value)} км/нед."
    TrendMetricFormat.REPS_PER_WEEK -> "${formatCompactDecimal(value)} повт./нед."
    TrendMetricFormat.DURATION_EXERCISE_MIN -> "${formatCompactDecimal(value)} мин/нед."
    TrendMetricFormat.UNIQUE_EXERCISES -> "${formatCompactDecimal(value)} упр./нед."
    TrendMetricFormat.PERCENT_POINTS -> "${formatCompactDecimal(value)}%"
}

private fun formatTrendDelta(base: Double, current: Double, format: TrendMetricFormat): String {
    val diff = current - base
    val sign = if (diff >= 0) "+" else "−"
    val absDiff = abs(diff)
    return when (format) {
        TrendMetricFormat.WORKOUTS_PER_WEEK -> "$sign${formatCompactDecimal(absDiff)} тр./нед."
        TrendMetricFormat.MINUTES -> "$sign${formatCompactDecimal(absDiff)} мин"
        TrendMetricFormat.SETS_PER_WEEK -> formatPercentAndAbsDelta(base, diff, "${formatCompactDecimal(absDiff)} подх./нед.")
        TrendMetricFormat.TONNAGE_KG -> formatPercentAndAbsDelta(base, diff, "${formatCompactDecimal(absDiff)} кг/нед.")
        TrendMetricFormat.DISTANCE_KM -> formatPercentAndAbsDelta(base, diff, "${formatCompactDecimal(absDiff)} км/нед.")
        TrendMetricFormat.REPS_PER_WEEK -> formatPercentAndAbsDelta(base, diff, "${formatCompactDecimal(absDiff)} повт./нед.")
        TrendMetricFormat.DURATION_EXERCISE_MIN -> formatPercentAndAbsDelta(base, diff, "${formatCompactDecimal(absDiff)} мин/нед.")
        TrendMetricFormat.UNIQUE_EXERCISES -> "$sign${formatCompactDecimal(absDiff)} упр./нед."
        TrendMetricFormat.PERCENT_POINTS -> "$sign${formatCompactDecimal(absDiff)} п. п."
    }
}

private fun formatPercentAndAbsDelta(base: Double, diff: Double, absFormatted: String): String {
    val sign = if (diff >= 0) "+" else "−"
    return if (base > TREND_EPSILON) {
        val pct = ((abs(diff) / base) * 100.0).roundToInt()
        "$sign$pct% ($sign$absFormatted)"
    } else {
        "$sign$absFormatted"
    }
}
