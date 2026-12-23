package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

internal enum class WeeklyFactCategory(
    val label: String,
) {
    UNUSUAL_EVENT("Необычное событие"),
    TREND("Тенденция"),
    EXERCISE_FREQUENCY("Частота упражнений"),
    MUSCLES("Мышцы"),
    TIME("Время"),
    VARIETY("Разнообразие"),
    FUN_COMPARISON("Сравнение"),
}

internal enum class WeeklyFactKind {
    EXERCISE_RETURN,
    MUSCLE_RETURN,
    FIRST_TIME_EXERCISE,
    FIRST_EXERCISE_PAIR,
    UNUSUAL_DAY_OF_WEEK,
    UNUSUAL_TIME_OF_DAY,
    TREND_SEQUENTIAL,
    TREND_HABIT_SHIFT,
    MOST_FREQUENT_EXERCISE,
    PRIMARY_MUSCLES_DISTRIBUTION,
    LONGEST_WORKOUT,
    EXERCISE_VARIETY,
    FUN_COMPARISON,
}

internal sealed interface WeeklyFactAction {
    data class OpenWorkout(val sessionId: Long) : WeeklyFactAction
    data class OpenMuscleMap(val zone: MuscleMapZone?) : WeeklyFactAction
    data class OpenExercise(val exerciseId: String) : WeeklyFactAction
    data class OpenDynamicsWorkoutMetric(
        val metric: DynamicsWorkoutMetric,
        val period: DynamicsPeriod,
    ) : WeeklyFactAction
    data class OpenDynamicsMuscle(
        val zone: MuscleMapZone,
        val period: DynamicsPeriod,
    ) : WeeklyFactAction
}

internal data class WeeklyFactDetails(
    val summary: String,
    val lines: List<String>,
)

internal data class WeeklyFact(
    val id: String,
    val kind: WeeklyFactKind,
    val category: WeeklyFactCategory,
    val title: String,
    val body: String,
    val details: WeeklyFactDetails,
    val dedupKeys: Set<String>,
    val repeatKey: String,
    val isDemotedByRepeat: Boolean = false,
    val sortScore: Double = 0.0,
    val action: WeeklyFactAction? = null,
)

internal data class WeeklyFactsSelection(
    val summaryFacts: List<WeeklyFact>,
    val allFacts: List<WeeklyFact>,
)

internal data class WeeklyFactsSummary(
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val isCurrentWeek: Boolean,
    val isIncompleteCurrentWeek: Boolean,
    val summaryFacts: List<WeeklyFact>,
    val allFacts: List<WeeklyFact>,
) {
    val isEmpty: Boolean
        get() = summaryFacts.isEmpty()

    val hasMoreFacts: Boolean
        get() = allFacts.size > summaryFacts.size
}

internal object WeeklyFactsEngine {
    const val SUMMARY_LIMIT = 3
    private const val REPEAT_LOOKBACK_WEEKS = 2
    private const val COMPARISON_COOLDOWN_WEEKS = 4

    fun calculate(
        completedWorkouts: Iterable<WorkoutSession>,
        weekStart: LocalDate,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): WeeklyFactsSummary {
        val workoutsList = completedWorkouts.toList()
        return calculateInternal(
            completedWorkouts = workoutsList,
            weekStart = weekStart,
            today = today,
            zoneId = zoneId,
            repeatDepth = REPEAT_LOOKBACK_WEEKS,
            cooldownDepth = COMPARISON_COOLDOWN_WEEKS,
            memo = hashMapOf(),
        )
    }

    private fun calculateInternal(
        completedWorkouts: List<WorkoutSession>,
        weekStart: LocalDate,
        today: LocalDate,
        zoneId: ZoneId,
        repeatDepth: Int,
        cooldownDepth: Int,
        memo: MutableMap<Triple<LocalDate, Int, Int>, WeeklyFactsSummary>,
    ): WeeklyFactsSummary {
        val normalizedStart = calendarWeekStart(weekStart)
        val cacheKey = Triple(normalizedStart, repeatDepth, cooldownDepth)
        memo[cacheKey]?.let { return it }

        val weekEnd = normalizedStart.plusDays(6)
        val currentWeekStart = calendarWeekStart(today)
        val isCurrentWeek = normalizedStart == currentWeekStart
        val isIncompleteCurrentWeek = isCurrentWeek && today.isBefore(weekEnd)
        val effectiveEnd = if (isIncompleteCurrentWeek) today else weekEnd

        val weekSessions = completedWorkouts
            .mapNotNull { session ->
                val finishedAt = session.summary.finishedAtMillis ?: return@mapNotNull null
                val localDate = Instant.ofEpochMilli(finishedAt).atZone(zoneId).toLocalDate()
                if (localDate.isBefore(normalizedStart) || localDate.isAfter(effectiveEnd)) {
                    null
                } else {
                    IndexedWeekSession(
                        session = session,
                        finishedAtMillis = finishedAt,
                        localDate = localDate,
                    )
                }
            }
            .sortedWith(
                compareBy<IndexedWeekSession> { it.finishedAtMillis }
                    .thenBy { it.session.summary.id },
            )

        if (weekSessions.isEmpty()) {
            return WeeklyFactsSummary(
                weekStart = normalizedStart,
                weekEnd = weekEnd,
                isCurrentWeek = isCurrentWeek,
                isIncompleteCurrentWeek = isIncompleteCurrentWeek,
                summaryFacts = emptyList(),
                allFacts = emptyList(),
            )
        }

        val priorSessions = completedWorkouts
            .mapNotNull { session ->
                val finishedAt = session.summary.finishedAtMillis ?: return@mapNotNull null
                val localDate = Instant.ofEpochMilli(finishedAt).atZone(zoneId).toLocalDate()
                if (localDate.isBefore(normalizedStart)) {
                    IndexedWeekSession(
                        session = session,
                        finishedAtMillis = finishedAt,
                        localDate = localDate,
                    )
                } else {
                    null
                }
            }
            .sortedWith(
                compareBy<IndexedWeekSession> { it.finishedAtMillis }
                    .thenBy { it.session.summary.id },
            )

        val recentSummaryRepeatKeys = linkedSetOf<String>()
        val cooldownEquivalentIds = linkedSetOf<String>()
        val maxLookback = maxOf(
            if (repeatDepth > 0) REPEAT_LOOKBACK_WEEKS else 0,
            if (cooldownDepth > 0) COMPARISON_COOLDOWN_WEEKS else 0,
        )
        for (offset in 1..maxLookback) {
            val priorWeekStart = normalizedStart.minusWeeks(offset.toLong())
            val priorSummary = calculateInternal(
                completedWorkouts = completedWorkouts,
                weekStart = priorWeekStart,
                today = today,
                zoneId = zoneId,
                repeatDepth = (repeatDepth - 1).coerceAtLeast(0),
                cooldownDepth = (cooldownDepth - 1).coerceAtLeast(0),
                memo = memo,
            )
            if (repeatDepth > 0 && offset <= REPEAT_LOOKBACK_WEEKS) {
                priorSummary.summaryFacts.forEach { recentSummaryRepeatKeys.add(it.repeatKey) }
            }
            if (cooldownDepth > 0 && offset <= COMPARISON_COOLDOWN_WEEKS) {
                priorSummary.allFacts
                    .filter { it.category == WeeklyFactCategory.FUN_COMPARISON }
                    .forEach { fact ->
                        if (fact.repeatKey.startsWith(FUN_COMPARISON_REPEAT_PREFIX)) {
                            cooldownEquivalentIds.add(fact.repeatKey.removePrefix(FUN_COMPARISON_REPEAT_PREFIX))
                        }
                    }
            }
        }

        val candidates = buildList {
            addAll(
                buildUnusualEventCandidates(
                    weekSessions = weekSessions,
                    priorSessions = priorSessions,
                    weekStart = normalizedStart,
                    isIncompleteCurrentWeek = isIncompleteCurrentWeek,
                    zoneId = zoneId,
                ),
            )
            addAll(
                buildTrendCandidates(
                    completedWorkouts = completedWorkouts,
                    weekStart = normalizedStart,
                    today = today,
                    isIncompleteCurrentWeek = isIncompleteCurrentWeek,
                    zoneId = zoneId,
                ),
            )
            addAll(
                buildWithinWeekCandidates(
                    weekSessions = weekSessions,
                    isIncompleteCurrentWeek = isIncompleteCurrentWeek,
                ),
            )
            addAll(
                buildFunComparisonCandidates(
                    weekSessions = weekSessions,
                    isIncompleteCurrentWeek = isIncompleteCurrentWeek,
                    cooldownEquivalentIds = cooldownEquivalentIds,
                ),
            )
        }

        val selection = selectWeeklyFacts(
            candidates = candidates,
            recentSummaryRepeatKeys = recentSummaryRepeatKeys,
            summaryLimit = SUMMARY_LIMIT,
        )

        return WeeklyFactsSummary(
            weekStart = normalizedStart,
            weekEnd = weekEnd,
            isCurrentWeek = isCurrentWeek,
            isIncompleteCurrentWeek = isIncompleteCurrentWeek,
            summaryFacts = selection.summaryFacts,
            allFacts = selection.allFacts,
        ).also { memo[cacheKey] = it }
    }
}

internal fun calculateWeeklyFacts(
    completedWorkouts: Iterable<WorkoutSession>,
    weekStart: LocalDate,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): WeeklyFactsSummary = WeeklyFactsEngine.calculate(
    completedWorkouts = completedWorkouts,
    weekStart = weekStart,
    today = today,
    zoneId = zoneId,
)

internal fun selectWeeklyFacts(
    candidates: List<WeeklyFact>,
    recentSummaryRepeatKeys: Set<String>,
    summaryLimit: Int = WeeklyFactsEngine.SUMMARY_LIMIT,
): WeeklyFactsSelection {
    if (candidates.isEmpty()) {
        return WeeklyFactsSelection(summaryFacts = emptyList(), allFacts = emptyList())
    }

    val ranked = candidates
        .map { fact ->
            val demoted = fact.repeatKey in recentSummaryRepeatKeys
            if (fact.isDemotedByRepeat == demoted) fact else fact.copy(isDemotedByRepeat = demoted)
        }
        .sortedWith(
            compareBy<WeeklyFact> { it.isDemotedByRepeat }
                .thenBy { it.category.ordinal }
                .thenByDescending { it.sortScore }
                .thenBy { it.id },
        )

    // Semantic deduplication: keep the highest-priority fact for any overlapping dedupKey.
    val usedDedupKeys = mutableSetOf<String>()
    val dedupedAll = mutableListOf<WeeklyFact>()
    for (fact in ranked) {
        if (fact.dedupKeys.any { it in usedDedupKeys }) continue
        dedupedAll.add(fact)
        usedDedupKeys.addAll(fact.dedupKeys)
    }

    // Summary: up to summaryLimit facts from distinct categories.
    val usedCategories = mutableSetOf<WeeklyFactCategory>()
    val summary = mutableListOf<WeeklyFact>()
    for (fact in dedupedAll) {
        if (summary.size >= summaryLimit) break
        if (fact.category in usedCategories) continue
        summary.add(fact)
        usedCategories.add(fact.category)
    }

    return WeeklyFactsSelection(
        summaryFacts = summary,
        allFacts = dedupedAll,
    )
}

internal data class IndexedWeekSession(
    val session: WorkoutSession,
    val finishedAtMillis: Long,
    val localDate: LocalDate,
)

private data class CanonicalExerciseStats(
    val canonicalKey: String,
    val displayName: String,
    val catalogExerciseId: String?,
    val workoutCount: Int,
)

private fun buildWithinWeekCandidates(
    weekSessions: List<IndexedWeekSession>,
    isIncompleteCurrentWeek: Boolean,
): List<WeeklyFact> {
    val candidates = mutableListOf<WeeklyFact>()

    buildMostFrequentExerciseFact(weekSessions, isIncompleteCurrentWeek)?.let(candidates::add)
    buildPrimaryMusclesFact(weekSessions, isIncompleteCurrentWeek)?.let(candidates::add)
    buildLongestWorkoutFact(weekSessions, isIncompleteCurrentWeek)?.let(candidates::add)
    buildExerciseVarietyFact(weekSessions, isIncompleteCurrentWeek)?.let(candidates::add)

    return candidates
}

private const val RETURN_GAP_MIN_DAYS = 28L
private const val FIRST_TIME_MIN_PRIOR_WORKOUTS = 4
private const val PAIR_MIN_PRIOR_EXERCISE_WORKOUTS = 3
private const val UNUSUAL_SCHEDULE_WINDOW_WEEKS = 8L
private const val UNUSUAL_SCHEDULE_MIN_ACTIVE_WEEKS = 4
internal val SHORT_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")

internal enum class TimeOfDayBucket(
    val noun: String,
    val adverb: String,
    val rangeLabel: String,
) {
    MORNING("утро", "утром", "05:00–11:59"),
    DAY("день", "днём", "12:00–16:59"),
    EVENING("вечер", "вечером", "17:00–22:59"),
    NIGHT("ночь", "ночью", "23:00–04:59"),
}

private data class TargetExerciseOccurrence(
    val canonicalKey: String,
    val displayName: String,
    val catalogExerciseId: String?,
    val firstDate: LocalDate,
    val firstSessionId: Long,
)

private fun buildUnusualEventCandidates(
    weekSessions: List<IndexedWeekSession>,
    priorSessions: List<IndexedWeekSession>,
    weekStart: LocalDate,
    isIncompleteCurrentWeek: Boolean,
    zoneId: ZoneId,
): List<WeeklyFact> {
    if (priorSessions.isEmpty()) return emptyList()

    val candidates = mutableListOf<WeeklyFact>()
    candidates.addAll(buildExerciseReturnFacts(weekSessions, priorSessions, isIncompleteCurrentWeek))
    candidates.addAll(buildMuscleReturnFacts(weekSessions, priorSessions, isIncompleteCurrentWeek))
    candidates.addAll(buildFirstTimeExerciseFacts(weekSessions, priorSessions, isIncompleteCurrentWeek))
    candidates.addAll(buildFirstExercisePairFacts(weekSessions, priorSessions, isIncompleteCurrentWeek))
    candidates.addAll(buildUnusualScheduleFacts(weekSessions, priorSessions, weekStart, isIncompleteCurrentWeek, zoneId))
    return candidates
}

private fun buildExerciseReturnFacts(
    weekSessions: List<IndexedWeekSession>,
    priorSessions: List<IndexedWeekSession>,
    isIncompleteCurrentWeek: Boolean,
): List<WeeklyFact> {
    val lastPriorDateByKey = linkedMapOf<String, LocalDate>()
    for (indexed in priorSessions) {
        for (exercise in indexed.session.exercises) {
            if (exercise.sets.none { it.result.isValid() }) continue
            val key = canonicalExerciseKey(exercise)
            val prev = lastPriorDateByKey[key]
            if (prev == null || indexed.localDate.isAfter(prev)) {
                lastPriorDateByKey[key] = indexed.localDate
            }
        }
    }

    val targetOccurrences = collectTargetExerciseOccurrences(weekSessions)
    val periodPrefix = if (isIncompleteCurrentWeek) "На этой неделе" else "За неделю"

    return targetOccurrences.values.mapNotNull { occ ->
        val lastPriorDate = lastPriorDateByKey[occ.canonicalKey] ?: return@mapNotNull null
        val gapDays = ChronoUnit.DAYS.between(lastPriorDate, occ.firstDate)
        if (gapDays < RETURN_GAP_MIN_DAYS) return@mapNotNull null
        val gapWeeks = (gapDays / 7L).toInt()
        val gapLabel = formatRussianWeeks(gapWeeks)

        WeeklyFact(
            id = "unusual:exercise_return:${occ.canonicalKey}",
            kind = WeeklyFactKind.EXERCISE_RETURN,
            category = WeeklyFactCategory.UNUSUAL_EVENT,
            title = "Возвращение — ${occ.displayName}",
            body = "$periodPrefix ты вернулся к «${occ.displayName}» после перерыва в $gapLabel.",
            details = WeeklyFactDetails(
                summary = "Возвращение к упражнению после перерыва",
                lines = listOf(
                    "Перерыв: $gapLabel ($gapDays дн.)",
                    "Предыдущее выполнение: ${lastPriorDate.format(SHORT_DATE_FORMATTER)}",
                    "Возвращение: ${occ.firstDate.format(SHORT_DATE_FORMATTER)}",
                    "Правило: факт появляется, если упражнения не было в истории минимум 4 полные недели при наличии более ранней записи.",
                ),
            ),
            dedupKeys = setOf("exercise:${occ.canonicalKey}"),
            repeatKey = "EXERCISE_RETURN:${occ.canonicalKey}",
            sortScore = 1000.0 + gapDays.toDouble(),
            action = occ.catalogExerciseId?.let(WeeklyFactAction::OpenExercise)
                ?: WeeklyFactAction.OpenWorkout(occ.firstSessionId),
        )
    }
}

private fun buildMuscleReturnFacts(
    weekSessions: List<IndexedWeekSession>,
    priorSessions: List<IndexedWeekSession>,
    isIncompleteCurrentWeek: Boolean,
): List<WeeklyFact> {
    val lastPriorDateByZone = linkedMapOf<MuscleMapZone, LocalDate>()
    for (indexed in priorSessions) {
        for (zone in directMuscleZonesInSession(indexed.session)) {
            val prev = lastPriorDateByZone[zone]
            if (prev == null || indexed.localDate.isAfter(prev)) {
                lastPriorDateByZone[zone] = indexed.localDate
            }
        }
    }

    val firstTargetDateByZone = linkedMapOf<MuscleMapZone, LocalDate>()
    for (indexed in weekSessions) {
        for (zone in directMuscleZonesInSession(indexed.session)) {
            if (zone !in firstTargetDateByZone) {
                firstTargetDateByZone[zone] = indexed.localDate
            }
        }
    }

    val periodPrefix = if (isIncompleteCurrentWeek) "На этой неделе" else "За неделю"

    return firstTargetDateByZone.entries.mapNotNull { (zone, firstDate) ->
        val lastPriorDate = lastPriorDateByZone[zone] ?: return@mapNotNull null
        val gapDays = ChronoUnit.DAYS.between(lastPriorDate, firstDate)
        if (gapDays < RETURN_GAP_MIN_DAYS) return@mapNotNull null
        val gapWeeks = (gapDays / 7L).toInt()
        val gapLabel = formatRussianWeeks(gapWeeks)
        val zoneLabel = zone.russianLabel()

        WeeklyFact(
            id = "unusual:muscle_return:${zone.name}",
            kind = WeeklyFactKind.MUSCLE_RETURN,
            category = WeeklyFactCategory.UNUSUAL_EVENT,
            title = "Возвращение нагрузки — $zoneLabel",
            body = "$periodPrefix ты вернул прямую нагрузку на «$zoneLabel» после перерыва в $gapLabel.",
            details = WeeklyFactDetails(
                summary = "Возвращение прямой нагрузки на группу мышц",
                lines = listOf(
                    "Перерыв: $gapLabel ($gapDays дн.)",
                    "Предыдущая прямая нагрузка: ${lastPriorDate.format(SHORT_DATE_FORMATTER)}",
                    "Возвращение: ${firstDate.format(SHORT_DATE_FORMATTER)}",
                    "Правило: учитывается прямая (основная) нагрузка на группу мышц при перерыве минимум 4 полные недели.",
                ),
            ),
            dedupKeys = setOf("muscle:${zone.name}"),
            repeatKey = "MUSCLE_RETURN:${zone.name}",
            sortScore = 900.0 + gapDays.toDouble(),
            action = WeeklyFactAction.OpenMuscleMap(zone),
        )
    }
}

private fun buildFirstTimeExerciseFacts(
    weekSessions: List<IndexedWeekSession>,
    priorSessions: List<IndexedWeekSession>,
    isIncompleteCurrentWeek: Boolean,
): List<WeeklyFact> {
    if (priorSessions.size < FIRST_TIME_MIN_PRIOR_WORKOUTS) return emptyList()

    val priorExerciseKeys = buildSet {
        for (indexed in priorSessions) {
            for (exercise in indexed.session.exercises) {
                if (exercise.sets.none { it.result.isValid() }) continue
                add(canonicalExerciseKey(exercise))
            }
        }
    }

    val targetOccurrences = collectTargetExerciseOccurrences(weekSessions)
    val periodPrefix = if (isIncompleteCurrentWeek) "На этой неделе" else "За неделю"

    return targetOccurrences.values.mapNotNull { occ ->
        if (occ.canonicalKey in priorExerciseKeys) return@mapNotNull null

        WeeklyFact(
            id = "unusual:first_exercise:${occ.canonicalKey}",
            kind = WeeklyFactKind.FIRST_TIME_EXERCISE,
            category = WeeklyFactCategory.UNUSUAL_EVENT,
            title = "Впервые — ${occ.displayName}",
            body = "$periodPrefix ты впервые выполнил «${occ.displayName}» за всю историю тренировок.",
            details = WeeklyFactDetails(
                summary = "Первое появление упражнения в истории",
                lines = listOf(
                    "Предыдущих завершённых тренировок в истории: ${priorSessions.size}",
                    "Первое выполнение: ${occ.firstDate.format(SHORT_DATE_FORMATTER)}",
                    "Правило: факт появляется при наличии минимум $FIRST_TIME_MIN_PRIOR_WORKOUTS предыдущих завершённых тренировок.",
                ),
            ),
            dedupKeys = setOf("exercise:${occ.canonicalKey}"),
            repeatKey = "FIRST_TIME_EXERCISE:${occ.canonicalKey}",
            sortScore = 800.0,
            action = occ.catalogExerciseId?.let(WeeklyFactAction::OpenExercise)
                ?: WeeklyFactAction.OpenWorkout(occ.firstSessionId),
        )
    }
}

private fun buildFirstExercisePairFacts(
    weekSessions: List<IndexedWeekSession>,
    priorSessions: List<IndexedWeekSession>,
    isIncompleteCurrentWeek: Boolean,
): List<WeeklyFact> {
    if (priorSessions.size < FIRST_TIME_MIN_PRIOR_WORKOUTS) return emptyList()

    val priorCountByKey = linkedMapOf<String, Int>()
    val priorPairs = hashSetOf<String>()

    for (indexed in priorSessions) {
        val keysInWorkout = indexed.session.exercises
            .filter { it.sets.any { set -> set.result.isValid() } }
            .map(::canonicalExerciseKey)
            .distinct()
            .sorted()
        for (key in keysInWorkout) {
            priorCountByKey[key] = (priorCountByKey[key] ?: 0) + 1
        }
        for (i in keysInWorkout.indices) {
            for (j in i + 1 until keysInWorkout.size) {
                priorPairs.add("${keysInWorkout[i]}+${keysInWorkout[j]}")
            }
        }
    }

    val seenTargetPairs = linkedSetOf<String>()
    val facts = mutableListOf<WeeklyFact>()
    val periodPrefix = if (isIncompleteCurrentWeek) "На этой неделе" else "За неделю"

    for (indexed in weekSessions) {
        val uniqueInWorkout = linkedMapOf<String, String>()
        for (exercise in indexed.session.exercises) {
            if (exercise.sets.none { it.result.isValid() }) continue
            val key = canonicalExerciseKey(exercise)
            uniqueInWorkout.putIfAbsent(key, canonicalExerciseDisplayName(exercise))
        }
        val ordered = uniqueInWorkout.entries
            .sortedWith(compareBy<Map.Entry<String, String>> { it.value.lowercase() }.thenBy { it.key })

        for (i in ordered.indices) {
            for (j in i + 1 until ordered.size) {
                val (keyA, nameA) = ordered[i]
                val (keyB, nameB) = ordered[j]
                val canonicalPairKey = if (keyA <= keyB) "$keyA+$keyB" else "$keyB+$keyA"
                if (canonicalPairKey in priorPairs) continue
                val countA = priorCountByKey[keyA] ?: 0
                val countB = priorCountByKey[keyB] ?: 0
                if (countA < PAIR_MIN_PRIOR_EXERCISE_WORKOUTS || countB < PAIR_MIN_PRIOR_EXERCISE_WORKOUTS) {
                    continue
                }
                if (!seenTargetPairs.add(canonicalPairKey)) continue

                facts.add(
                    WeeklyFact(
                        id = "unusual:first_pair:$canonicalPairKey",
                        kind = WeeklyFactKind.FIRST_EXERCISE_PAIR,
                        category = WeeklyFactCategory.UNUSUAL_EVENT,
                        title = "Новое сочетание — $nameA и $nameB",
                        body = "$periodPrefix ты впервые объединил «$nameA» и «$nameB» в одной тренировке.",
                        details = WeeklyFactDetails(
                            summary = "Первое сочетание двух упражнений в одной тренировке",
                            lines = listOf(
                                "$nameA: $countA предыдущих тренировок",
                                "$nameB: $countB предыдущих тренировок",
                                "Всего предыдущих завершённых тренировок: ${priorSessions.size}",
                                "Тренировка: ${indexed.session.summary.dayName} (${indexed.localDate.format(SHORT_DATE_FORMATTER)})",
                                "Правило: минимум $FIRST_TIME_MIN_PRIOR_WORKOUTS предыдущих тренировок и минимум $PAIR_MIN_PRIOR_EXERCISE_WORKOUTS отдельных тренировок для каждого упражнения.",
                            ),
                        ),
                        dedupKeys = setOf("exercise_pair:$canonicalPairKey"),
                        repeatKey = "FIRST_EXERCISE_PAIR:$canonicalPairKey",
                        sortScore = 700.0 + (countA + countB).toDouble(),
                        action = WeeklyFactAction.OpenWorkout(indexed.session.summary.id),
                    ),
                )
            }
        }
    }

    return facts
}

private fun buildUnusualScheduleFacts(
    weekSessions: List<IndexedWeekSession>,
    priorSessions: List<IndexedWeekSession>,
    weekStart: LocalDate,
    isIncompleteCurrentWeek: Boolean,
    zoneId: ZoneId,
): List<WeeklyFact> {
    val windowStart = weekStart.minusWeeks(UNUSUAL_SCHEDULE_WINDOW_WEEKS)
    val windowEnd = weekStart.minusDays(1)
    val earliestPriorWeekStart = priorSessions.firstOrNull()?.let { calendarWeekStart(it.localDate) }
        ?: return emptyList()
    if (earliestPriorWeekStart.isAfter(windowStart)) return emptyList()

    val windowSessions = priorSessions.filter {
        !it.localDate.isBefore(windowStart) && !it.localDate.isAfter(windowEnd)
    }
    val activeWeeksInWindow = windowSessions
        .map { calendarWeekStart(it.localDate) }
        .distinct()
        .size
    if (activeWeeksInWindow < UNUSUAL_SCHEDULE_MIN_ACTIVE_WEEKS) return emptyList()

    val windowDays = windowSessions
        .map { it.startLocalDate(zoneId).dayOfWeek }
        .toSet()
    val windowBuckets = windowSessions
        .mapNotNull { it.startTimeBucket(zoneId) }
        .toSet()

    val facts = mutableListOf<WeeklyFact>()
    val seenUnusualDays = linkedSetOf<DayOfWeek>()
    val seenUnusualBuckets = linkedSetOf<TimeOfDayBucket>()
    val periodPrefix = if (isIncompleteCurrentWeek) "На этой неделе" else "За неделю"
    val windowRangeText = "${windowStart.format(SHORT_DATE_FORMATTER)}–${windowEnd.format(SHORT_DATE_FORMATTER)}"

    for (indexed in weekSessions) {
        val day = indexed.startLocalDate(zoneId).dayOfWeek
        if (day !in windowDays && seenUnusualDays.add(day)) {
            facts.add(
                WeeklyFact(
                    id = "unusual:day:${day.name}",
                    kind = WeeklyFactKind.UNUSUAL_DAY_OF_WEEK,
                    category = WeeklyFactCategory.UNUSUAL_EVENT,
                    title = "Необычный день — ${day.russianNominative()}",
                    body = "$periodPrefix ты провёл тренировку ${day.russianAccusative()} — за 8 предыдущих недель в этот день тренировок не было.",
                    details = WeeklyFactDetails(
                        summary = "Необычный день недели за 8 предыдущих недель",
                        lines = listOf(
                            "Окно сравнения: 8 предыдущих недель ($windowRangeText)",
                            "Активных недель в окне: $activeWeeksInWindow из 8",
                            "Тренировка: ${indexed.session.summary.dayName} (${indexed.localDate.format(SHORT_DATE_FORMATTER)})",
                            "Правило: требуется покрытие истории минимум 8 предыдущих недель и не менее $UNUSUAL_SCHEDULE_MIN_ACTIVE_WEEKS активных недель в этом окне.",
                        ),
                    ),
                    dedupKeys = setOf("unusual_day:${day.name}"),
                    repeatKey = "UNUSUAL_DAY_OF_WEEK:${day.name}",
                    sortScore = 600.0,
                    action = WeeklyFactAction.OpenWorkout(indexed.session.summary.id),
                ),
            )
        }

        val bucket = indexed.startTimeBucket(zoneId)
        if (bucket != null && windowBuckets.isNotEmpty() && bucket !in windowBuckets && seenUnusualBuckets.add(bucket)) {
            facts.add(
                WeeklyFact(
                    id = "unusual:time:${bucket.name}",
                    kind = WeeklyFactKind.UNUSUAL_TIME_OF_DAY,
                    category = WeeklyFactCategory.UNUSUAL_EVENT,
                    title = "Необычное время — ${bucket.adverb}",
                    body = "$periodPrefix ты потренировался ${bucket.adverb} (${bucket.rangeLabel}) — за 8 предыдущих недель такого времени начала не было.",
                    details = WeeklyFactDetails(
                        summary = "Необычное время суток за 8 предыдущих недель",
                        lines = listOf(
                            "Период: ${bucket.noun} (${bucket.rangeLabel})",
                            "Окно сравнения: 8 предыдущих недель ($windowRangeText)",
                            "Активных недель в окне: $activeWeeksInWindow из 8",
                            "Тренировка: ${indexed.session.summary.dayName} (${indexed.localDate.format(SHORT_DATE_FORMATTER)})",
                            "Правило: время определяется по местному времени начала тренировки при покрытии минимум 8 недель и не менее $UNUSUAL_SCHEDULE_MIN_ACTIVE_WEEKS активных недель.",
                        ),
                    ),
                    dedupKeys = setOf("unusual_time:${bucket.name}"),
                    repeatKey = "UNUSUAL_TIME_OF_DAY:${bucket.name}",
                    sortScore = 550.0,
                    action = WeeklyFactAction.OpenWorkout(indexed.session.summary.id),
                ),
            )
        }
    }

    return facts
}

private fun collectTargetExerciseOccurrences(
    weekSessions: List<IndexedWeekSession>,
): Map<String, TargetExerciseOccurrence> {
    val result = linkedMapOf<String, TargetExerciseOccurrence>()
    for (indexed in weekSessions) {
        for (exercise in indexed.session.exercises) {
            if (exercise.sets.none { it.result.isValid() }) continue
            val key = canonicalExerciseKey(exercise)
            result.putIfAbsent(
                key,
                TargetExerciseOccurrence(
                    canonicalKey = key,
                    displayName = canonicalExerciseDisplayName(exercise),
                    catalogExerciseId = exercise.catalogExerciseId?.trim()?.takeIf(String::isNotEmpty),
                    firstDate = indexed.localDate,
                    firstSessionId = indexed.session.summary.id,
                ),
            )
        }
    }
    return result
}

private fun directMuscleZonesInSession(session: WorkoutSession): Set<MuscleMapZone> {
    val zones = linkedSetOf<MuscleMapZone>()
    for (exercise in session.exercises) {
        if (exercise.type == ExerciseType.DISTANCE) continue
        if (exercise.sets.none { it.result.isValid() }) continue
        val primaryZones = exercise.snapshot?.muscles?.primary
            ?.mapNotNull { it.toMuscleMapZone() }
            .orEmpty()
        zones.addAll(primaryZones)
    }
    return zones
}

private fun IndexedWeekSession.startLocalDate(zoneId: ZoneId): LocalDate {
    val millis = session.summary.startedAtMillis ?: finishedAtMillis
    return Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()
}

internal fun IndexedWeekSession.startTimeBucket(zoneId: ZoneId): TimeOfDayBucket? {
    val startedAt = session.summary.startedAtMillis ?: return null
    val hour = Instant.ofEpochMilli(startedAt).atZone(zoneId).hour
    return when (hour) {
        in 5..11 -> TimeOfDayBucket.MORNING
        in 12..16 -> TimeOfDayBucket.DAY
        in 17..22 -> TimeOfDayBucket.EVENING
        else -> TimeOfDayBucket.NIGHT
    }
}

private fun formatRussianWeeks(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val word = when {
        mod100 in 11..14 -> "недель"
        mod10 == 1 -> "неделю"
        mod10 in 2..4 -> "недели"
        else -> "недель"
    }
    return "$count $word"
}

internal fun canonicalExerciseKey(exercise: WorkoutExercise): String =
    exercise.catalogExerciseId
        ?.trim()
        ?.takeIf(String::isNotEmpty)
        ?.let { "id:$it" }
        ?: "name:${normalizeExerciseName(exercise.name)}"

private fun canonicalExerciseDisplayName(exercise: WorkoutExercise): String =
    exercise.snapshot?.exerciseName?.trim()?.takeIf(String::isNotEmpty)
        ?: exercise.name.trim()

private fun buildMostFrequentExerciseFact(
    weekSessions: List<IndexedWeekSession>,
    isIncompleteCurrentWeek: Boolean,
): WeeklyFact? {
    val workoutCountByKey = linkedMapOf<String, Int>()
    val displayNameByKey = linkedMapOf<String, String>()
    val catalogIdByKey = linkedMapOf<String, String?>()

    for (indexed in weekSessions) {
        val seenInWorkout = linkedSetOf<String>()
        for (exercise in indexed.session.exercises) {
            if (exercise.sets.none { it.result.isValid() }) continue
            val key = canonicalExerciseKey(exercise)
            displayNameByKey[key] = canonicalExerciseDisplayName(exercise)
            catalogIdByKey[key] = exercise.catalogExerciseId?.trim()?.takeIf(String::isNotEmpty)
            if (seenInWorkout.add(key)) {
                workoutCountByKey[key] = (workoutCountByKey[key] ?: 0) + 1
            }
        }
    }

    val maxCount = workoutCountByKey.values.maxOrNull() ?: return null
    if (maxCount < 2) return null

    val leaders = workoutCountByKey
        .filterValues { it == maxCount }
        .keys
        .map { key ->
            CanonicalExerciseStats(
                canonicalKey = key,
                displayName = displayNameByKey[key].orEmpty(),
                catalogExerciseId = catalogIdByKey[key],
                workoutCount = maxCount,
            )
        }
        .sortedWith(compareBy<CanonicalExerciseStats> { it.displayName.lowercase() }.thenBy { it.canonicalKey })

    if (leaders.size >= 3) return null

    val totalWorkouts = weekSessions.size
    val periodPrefix = if (isIncompleteCurrentWeek) "Пока на этой неделе" else "За неделю"
    val workoutsWord = formatRussianWorkoutCountPrepositional(maxCount)

    val (title, body) = if (leaders.size == 1) {
        val leader = leaders.first()
        "Чаще всего — ${leader.displayName}" to
            "$periodPrefix ты делал «${leader.displayName}» на $workoutsWord из $totalWorkouts."
    } else {
        val first = leaders[0]
        val second = leaders[1]
        "Лидеры по частоте — ${first.displayName} и ${second.displayName}" to
            "$periodPrefix оба упражнения встретились на $workoutsWord из $totalWorkouts."
    }

    val leaderKeysSorted = leaders.map { it.canonicalKey }.sorted()
    val detailsLines = buildList {
        leaders.forEach { leader ->
            add("${leader.displayName}: ${leader.workoutCount} из $totalWorkouts тренировок")
        }
        add("Правило: учитывается по одному появлению канонического упражнения за тренировку (варианты объединяются).")
    }

    return WeeklyFact(
        id = "within_week:frequent_exercise:${leaderKeysSorted.joinToString("+")}",
        kind = WeeklyFactKind.MOST_FREQUENT_EXERCISE,
        category = WeeklyFactCategory.EXERCISE_FREQUENCY,
        title = title,
        body = body,
        details = WeeklyFactDetails(
            summary = "Подсчёт частоты упражнений по тренировкам недели",
            lines = detailsLines,
        ),
        dedupKeys = leaderKeysSorted.map { "exercise:$it" }.toSet(),
        repeatKey = "MOST_FREQUENT_EXERCISE:${leaderKeysSorted.joinToString("+")}",
        sortScore = maxCount.toDouble(),
        action = leaders.singleOrNull()?.catalogExerciseId?.let(WeeklyFactAction::OpenExercise),
    )
}

private fun buildPrimaryMusclesFact(
    weekSessions: List<IndexedWeekSession>,
    isIncompleteCurrentWeek: Boolean,
): WeeklyFact? {
    val directSetsByZone = linkedMapOf<MuscleMapZone, Int>()
    var totalDirectZoneSets = 0

    for (indexed in weekSessions) {
        for (exercise in indexed.session.exercises) {
            if (exercise.type == ExerciseType.DISTANCE) continue
            val validCount = exercise.sets.count { it.result.isValid() }
            if (validCount == 0) continue
            val primaryZones = exercise.snapshot?.muscles?.primary
                ?.mapNotNull { it.toMuscleMapZone() }
                ?.toSet()
                .orEmpty()
            if (primaryZones.isEmpty()) continue
            for (zone in primaryZones) {
                directSetsByZone[zone] = (directSetsByZone[zone] ?: 0) + validCount
                totalDirectZoneSets += validCount
            }
        }
    }

    if (directSetsByZone.size < 2 || totalDirectZoneSets == 0) return null

    val maxSets = directSetsByZone.values.maxOrNull() ?: return null
    val leaders = directSetsByZone
        .filterValues { it == maxSets }
        .keys
        .sortedBy { it.russianLabel().lowercase() }

    if (leaders.size >= 3) return null

    val sharePercent = ((maxSets.toDouble() / totalDirectZoneSets.toDouble()) * 100.0).roundToInt()
    val periodPrefix = if (isIncompleteCurrentWeek) "Пока на этой неделе" else "За неделю"

    val (title, body) = if (leaders.size == 1) {
        val leader = leaders.first()
        "Больше всего подходов — ${leader.russianLabel()}" to
            "$periodPrefix на «${leader.russianLabel()}» пришлось ${formatRussianSetCount(maxSets)} ($sharePercent% всех прямых подходов)."
    } else {
        val first = leaders[0]
        val second = leaders[1]
        "Лидеры по подходам — ${first.russianLabel()} и ${second.russianLabel()}" to
            "$periodPrefix обе группы набрали по ${formatRussianSetCount(maxSets)} (по $sharePercent% всех прямых подходов)."
    }

    val topBreakdown = directSetsByZone.entries
        .sortedWith(compareByDescending<Map.Entry<MuscleMapZone, Int>> { it.value }.thenBy { it.key.russianLabel().lowercase() })
        .take(5)
        .map { (zone, count) ->
            val pct = ((count.toDouble() / totalDirectZoneSets.toDouble()) * 100.0).roundToInt()
            "${zone.russianLabel()}: ${formatRussianSetCount(count)} ($pct%)"
        }

    val detailsLines = buildList {
        addAll(topBreakdown)
        add("Всего прямых подходов по группам: $totalDirectZoneSets (групп с нагрузкой: ${directSetsByZone.size}).")
        add("Правило: учитываются только прямые (основные) подходы; при 3 и более равных лидерах факт пропускается.")
    }

    val leaderNames = leaders.map { it.name }.sorted()
    return WeeklyFact(
        id = "within_week:primary_muscles:${leaderNames.joinToString("+")}",
        kind = WeeklyFactKind.PRIMARY_MUSCLES_DISTRIBUTION,
        category = WeeklyFactCategory.MUSCLES,
        title = title,
        body = body,
        details = WeeklyFactDetails(
            summary = "Распределение прямых подходов по группам мышц",
            lines = detailsLines,
        ),
        dedupKeys = leaderNames.map { "muscle:$it" }.toSet(),
        repeatKey = "PRIMARY_MUSCLES_DISTRIBUTION:${leaderNames.joinToString("+")}",
        sortScore = sharePercent.toDouble(),
        action = WeeklyFactAction.OpenMuscleMap(leaders.singleOrNull()),
    )
}

private fun buildLongestWorkoutFact(
    weekSessions: List<IndexedWeekSession>,
    isIncompleteCurrentWeek: Boolean,
): WeeklyFact? {
    val withDuration = weekSessions.mapNotNull { indexed ->
        val startedAt = indexed.session.summary.startedAtMillis ?: return@mapNotNull null
        val durationMillis = indexed.finishedAtMillis - startedAt
        if (durationMillis <= 0L) return@mapNotNull null
        indexed to durationMillis
    }

    if (withDuration.size < 2) return null

    val (longestIndexed, longestDuration) = withDuration.maxWith(
        compareBy<Pair<IndexedWeekSession, Long>> { it.second }
            .thenByDescending { -it.first.finishedAtMillis }
            .thenByDescending { -it.first.session.summary.id },
    )

    val dayOfWeekLabel = longestIndexed.localDate.dayOfWeek.russianAccusative()
    val dayOfWeekNom = longestIndexed.localDate.dayOfWeek.russianNominative()
    val durationText = formatTotalWorkoutDuration(longestDuration)
    val periodPrefix = if (isIncompleteCurrentWeek) "Пока самая долгая тренировка недели" else "Самая долгая тренировка недели"

    val title = "Самая долгая — $durationText"
    val body = "$periodPrefix прошла $dayOfWeekLabel (${longestIndexed.session.summary.dayName}) и заняла $durationText."

    val detailsLines = buildList {
        add("Лидер: $dayOfWeekNom · ${longestIndexed.session.summary.dayName} — $durationText")
        add("Всего тренировок с известной длительностью за неделю: ${withDuration.size}")
        add("Правило: факт появляется, если за неделю есть минимум 2 тренировки с известной длительностью.")
    }

    return WeeklyFact(
        id = "within_week:longest_workout:${longestIndexed.session.summary.id}",
        kind = WeeklyFactKind.LONGEST_WORKOUT,
        category = WeeklyFactCategory.TIME,
        title = title,
        body = body,
        details = WeeklyFactDetails(
            summary = "Сравнение длительности тренировок недели",
            lines = detailsLines,
        ),
        dedupKeys = setOf("metric:longest_workout", "workout:${longestIndexed.session.summary.id}"),
        repeatKey = "LONGEST_WORKOUT",
        sortScore = longestDuration.toDouble(),
        action = WeeklyFactAction.OpenWorkout(longestIndexed.session.summary.id),
    )
}

private fun buildExerciseVarietyFact(
    weekSessions: List<IndexedWeekSession>,
    isIncompleteCurrentWeek: Boolean,
): WeeklyFact? {
    val uniqueExercises = linkedMapOf<String, String>()
    for (indexed in weekSessions) {
        for (exercise in indexed.session.exercises) {
            if (exercise.sets.none { it.result.isValid() }) continue
            val key = canonicalExerciseKey(exercise)
            uniqueExercises[key] = canonicalExerciseDisplayName(exercise)
        }
    }

    val count = uniqueExercises.size
    if (count < 5) return null

    val periodPrefix = if (isIncompleteCurrentWeek) "Пока на этой неделе" else "За неделю"
    val title = "$count ${formatRussianDifferentExercises(count)}"
    val body = "$periodPrefix ты выполнил $count ${formatRussianDifferentExercises(count)}."

    val namesPreview = uniqueExercises.values
        .sortedBy { it.lowercase() }
        .take(8)
        .joinToString(", ")

    val detailsLines = buildList {
        add("Уникальных канонических упражнений: $count")
        add("Тренировок за неделю: ${weekSessions.size}")
        if (namesPreview.isNotEmpty()) {
            val suffix = if (uniqueExercises.size > 8) " и ещё ${uniqueExercises.size - 8}" else ""
            add("Упражнения: $namesPreview$suffix")
        }
        add("Правило: факт появляется при 5 и более разных упражнениях за неделю (варианты одного упражнения объединяются).")
    }

    return WeeklyFact(
        id = "within_week:exercise_variety:$count",
        kind = WeeklyFactKind.EXERCISE_VARIETY,
        category = WeeklyFactCategory.VARIETY,
        title = title,
        body = body,
        details = WeeklyFactDetails(
            summary = "Подсчёт уникальных упражнений недели",
            lines = detailsLines,
        ),
        dedupKeys = setOf("metric:unique_exercises"),
        repeatKey = "EXERCISE_VARIETY",
        sortScore = count.toDouble(),
    )
}

internal fun MuscleMapZone.russianLabel(): String = when (this) {
    MuscleMapZone.ABS -> "Пресс"
    MuscleMapZone.BACK -> "Спина"
    MuscleMapZone.BICEPS -> "Бицепсы"
    MuscleMapZone.CALVES -> "Икры"
    MuscleMapZone.CHEST -> "Грудь"
    MuscleMapZone.FOREARMS -> "Предплечья"
    MuscleMapZone.GLUTES -> "Ягодицы"
    MuscleMapZone.HAMSTRINGS -> "Задняя поверхность бедра"
    MuscleMapZone.HIP_FLEXORS -> "Сгибатели бедра"
    MuscleMapZone.LOWER_BACK -> "Поясница"
    MuscleMapZone.QUADRICEPS -> "Квадрицепсы"
    MuscleMapZone.SHOULDERS -> "Плечи"
    MuscleMapZone.TRICEPS -> "Трицепсы"
    MuscleMapZone.UPPER_TRAPS -> "Верх трапеции"
}

private fun DayOfWeek.russianNominative(): String = when (this) {
    DayOfWeek.MONDAY -> "Понедельник"
    DayOfWeek.TUESDAY -> "Вторник"
    DayOfWeek.WEDNESDAY -> "Среда"
    DayOfWeek.THURSDAY -> "Четверг"
    DayOfWeek.FRIDAY -> "Пятница"
    DayOfWeek.SATURDAY -> "Суббота"
    DayOfWeek.SUNDAY -> "Воскресенье"
}

private fun DayOfWeek.russianAccusative(): String = when (this) {
    DayOfWeek.MONDAY -> "в понедельник"
    DayOfWeek.TUESDAY -> "во вторник"
    DayOfWeek.WEDNESDAY -> "в среду"
    DayOfWeek.THURSDAY -> "в четверг"
    DayOfWeek.FRIDAY -> "в пятницу"
    DayOfWeek.SATURDAY -> "в субботу"
    DayOfWeek.SUNDAY -> "в воскресенье"
}

private fun formatRussianWorkoutCountPrepositional(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val word = when {
        mod100 in 11..14 -> "тренировках"
        mod10 == 1 -> "тренировке"
        else -> "тренировках"
    }
    return "$count $word"
}

private fun formatRussianDifferentExercises(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    return when {
        mod100 in 11..14 -> "разных упражнений"
        mod10 == 1 -> "разное упражнение"
        mod10 in 2..4 -> "разных упражнения"
        else -> "разных упражнений"
    }
}
