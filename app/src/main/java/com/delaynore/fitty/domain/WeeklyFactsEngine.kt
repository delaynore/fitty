package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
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
    MOST_FREQUENT_EXERCISE,
    PRIMARY_MUSCLES_DISTRIBUTION,
    LONGEST_WORKOUT,
    EXERCISE_VARIETY,
}

internal sealed interface WeeklyFactAction {
    data class OpenWorkout(val sessionId: Long) : WeeklyFactAction
    data class OpenMuscleMap(val zone: MuscleMapZone?) : WeeklyFactAction
    data class OpenExercise(val exerciseId: String) : WeeklyFactAction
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
        )
    }

    private fun calculateInternal(
        completedWorkouts: List<WorkoutSession>,
        weekStart: LocalDate,
        today: LocalDate,
        zoneId: ZoneId,
        repeatDepth: Int,
    ): WeeklyFactsSummary {
        val normalizedStart = calendarWeekStart(weekStart)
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

        val candidates = buildWithinWeekCandidates(
            weekSessions = weekSessions,
            isIncompleteCurrentWeek = isIncompleteCurrentWeek,
        )

        val recentSummaryRepeatKeys = if (repeatDepth > 0) {
            buildSet {
                for (offset in 1..REPEAT_LOOKBACK_WEEKS) {
                    val priorWeekStart = normalizedStart.minusWeeks(offset.toLong())
                    val priorSummary = calculateInternal(
                        completedWorkouts = completedWorkouts,
                        weekStart = priorWeekStart,
                        today = today,
                        zoneId = zoneId,
                        repeatDepth = repeatDepth - 1,
                    )
                    priorSummary.summaryFacts.forEach { add(it.repeatKey) }
                }
            }
        } else {
            emptySet()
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
        )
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

private data class IndexedWeekSession(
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

private fun canonicalExerciseKey(exercise: WorkoutExercise): String =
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
