package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import kotlin.math.abs

private const val COMPARISON_EPSILON = 1e-6
private const val MINUS_SIGN = "−"

internal enum class SummarySetTone {
    NEUTRAL,
    GREW,
    TONAL_UP,
    DIPPED,
}

internal enum class SummaryPillKind {
    NEUTRAL,
    UP,
    DOWN,
    FIRST,
}

internal data class SummaryPill(
    val text: String,
    val kind: SummaryPillKind = SummaryPillKind.NEUTRAL,
)

internal data class SummaryWeightLabel(
    val text: String,
    val tone: SummarySetTone = SummarySetTone.NEUTRAL,
)

internal data class SummarySetCapsule(
    val text: String,
    val tone: SummarySetTone = SummarySetTone.NEUTRAL,
)

internal data class SummaryExerciseCard(
    val exerciseId: Long,
    val name: String,
    val type: ExerciseType,
    val totalLine: String? = null,
    val badge: SummaryPill? = null,
    val weightLabel: SummaryWeightLabel? = null,
    val setCapsules: List<SummarySetCapsule>,
    val previousLine: String? = null,
    val isProgress: Boolean = false,
)

internal data class SummaryHero(
    val isLightened: Boolean,
    val eyebrow: String,
    val primaryMetricValue: String,
    val primaryMetricUnit: String,
    val secondaryMetricValue: String? = null,
    val secondaryMetricUnit: String? = null,
    val note: String? = null,
)

internal data class SummarySection(
    val title: String,
    val exercises: List<SummaryExerciseCard>,
)

internal data class WorkoutSummaryDisplay(
    val workoutId: Long,
    val dayName: String,
    val weekVariant: WeekVariant,
    val isLightened: Boolean,
    val loadLabel: String,
    val durationLabel: String?,
    val hero: SummaryHero,
    val sections: List<SummarySection>,
)

private data class ExerciseComparisonOutcome(
    val card: SummaryExerciseCard,
    val repsGain: Int = 0,
    val weightGainKg: Double = 0.0,
    val durationGainSeconds: Int = 0,
    val distanceGainMeters: Double = 0.0,
)

internal fun buildWorkoutSummaryDisplay(
    session: WorkoutSession,
    previousComparable: WorkoutSession? = null,
): WorkoutSummaryDisplay {
    val summary = session.summary
    val performedExercises = session.exercises.filter { it.sets.isNotEmpty() }
    val totalSets = performedExercises.sumOf { it.sets.size }
    val isLightened = summary.isLightened
    val effectivePrevious = if (isLightened) null else previousComparable

    if (isLightened) {
        val cards = performedExercises.map { buildUncomparedExerciseCard(it, firstTime = false) }
        val sections = if (cards.isEmpty()) {
            emptyList()
        } else {
            listOf(SummarySection(title = "Выполнено сегодня", exercises = cards))
        }
        return WorkoutSummaryDisplay(
            workoutId = summary.id,
            dayName = summary.dayName,
            weekVariant = summary.weekVariant,
            isLightened = true,
            loadLabel = formatSummaryLoadLabel(summary.weekVariant, isLightened = true),
            durationLabel = formatWorkoutDuration(summary.startedAtMillis, summary.finishedAtMillis),
            hero = SummaryHero(
                isLightened = true,
                eyebrow = "Облегчённая тренировка · без сравнения с нормой",
                primaryMetricValue = totalSets.toString(),
                primaryMetricUnit = formatCompletedSetsUnit(totalSets),
                note = "День засчитан в проход недели. Будущие подсказки веса остались прежними.",
            ),
            sections = sections,
        )
    }

    val outcomes = performedExercises.map { exercise ->
        val normalizedName = exercise.normalizedNameForMatch()
        val previousExercise = effectivePrevious?.exercises?.firstOrNull { candidate ->
            candidate.matchesExerciseHistoryFor(exercise, normalizedName)
        }
        if (previousExercise == null) {
            ExerciseComparisonOutcome(card = buildUncomparedExerciseCard(exercise, firstTime = true))
        } else {
            compareExercise(exercise, previousExercise)
        }
    }

    val hero = buildNormalSummaryHero(
        dayName = summary.dayName,
        weekVariant = summary.weekVariant,
        totalSets = totalSets,
        exerciseCount = performedExercises.size,
        hasPreviousComparable = effectivePrevious != null,
        outcomes = outcomes,
    )

    val cards = outcomes.map { it.card }
    val (progressCards, otherCards) = cards.partition { it.isProgress }
    val sections = when {
        progressCards.isNotEmpty() -> buildList {
            add(SummarySection(title = "Есть прогресс", exercises = progressCards))
            if (otherCards.isNotEmpty()) {
                add(SummarySection(title = "Остальные упражнения", exercises = otherCards))
            }
        }
        otherCards.isNotEmpty() -> listOf(SummarySection(title = "Выполнено сегодня", exercises = otherCards))
        else -> emptyList()
    }

    return WorkoutSummaryDisplay(
        workoutId = summary.id,
        dayName = summary.dayName,
        weekVariant = summary.weekVariant,
        isLightened = false,
        loadLabel = formatSummaryLoadLabel(summary.weekVariant, isLightened = false),
        durationLabel = formatWorkoutDuration(summary.startedAtMillis, summary.finishedAtMillis),
        hero = hero,
        sections = sections,
    )
}

internal fun formatSummaryLoadLabel(weekVariant: WeekVariant, isLightened: Boolean): String {
    val base = when (weekVariant) {
        WeekVariant.HEAVY -> "Тяжёлая неделя"
        WeekVariant.LIGHT -> "Лёгкая неделя"
        WeekVariant.REGULAR -> "Обычный план"
    }
    return if (isLightened) "$base · Облегчена" else base
}

internal fun formatWorkoutDuration(startedAtMillis: Long?, finishedAtMillis: Long?): String? {
    if (startedAtMillis == null || finishedAtMillis == null) return null
    val elapsedMillis = finishedAtMillis - startedAtMillis
    if (elapsedMillis < 0L) return null
    val totalMinutes = (elapsedMillis / 60_000L).toInt()
    if (totalMinutes < 1) return "< 1 мин"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours == 0 -> "$minutes мин"
        minutes == 0 -> "$hours ч"
        else -> "$hours ч $minutes мин"
    }
}

internal fun formatSummaryDuration(totalSeconds: Int): String {
    val safeSeconds = totalSeconds.coerceAtLeast(0)
    val minutes = safeSeconds / 60
    val remainder = safeSeconds % 60
    return "$minutes:${remainder.toString().padStart(2, '0')}"
}

internal fun formatSummaryDistance(meters: Double): String =
    if (meters >= 1000.0) {
        "${formatDecimal(meters / 1000.0)} км"
    } else {
        "${formatDecimal(meters)} м"
    }

private fun buildNormalSummaryHero(
    dayName: String,
    weekVariant: WeekVariant,
    totalSets: Int,
    exerciseCount: Int,
    hasPreviousComparable: Boolean,
    outcomes: List<ExerciseComparisonOutcome>,
): SummaryHero {
    if (!hasPreviousComparable) {
        return SummaryHero(
            isLightened = false,
            eyebrow = "Выполнено за тренировку",
            primaryMetricValue = totalSets.toString(),
            primaryMetricUnit = formatCompletedSetsUnit(totalSets),
            secondaryMetricValue = exerciseCount.toString(),
            secondaryMetricUnit = formatExerciseCountUnit(exerciseCount),
        )
    }

    val eyebrow = when (weekVariant) {
        WeekVariant.HEAVY -> "К прошлой тяжёлой тренировке · $dayName"
        WeekVariant.LIGHT -> "К прошлой лёгкой тренировке · $dayName"
        WeekVariant.REGULAR -> "К прошлой тренировке · $dayName"
    }

    val totalRepsGain = outcomes.sumOf { it.repsGain }
    val maxWeightGainKg = outcomes.maxOfOrNull { it.weightGainKg } ?: 0.0
    val totalDurationGainSeconds = outcomes.sumOf { it.durationGainSeconds }
    val totalDistanceGainMeters = outcomes.sumOf { it.distanceGainMeters }

    val gainMetrics = buildList {
        if (totalRepsGain > 0) {
            add("+$totalRepsGain" to "повт.")
        }
        if (maxWeightGainKg > COMPARISON_EPSILON) {
            add("+${formatDecimal(maxWeightGainKg)}" to "кг к весу")
        }
        if (totalDurationGainSeconds > 0) {
            if (totalDurationGainSeconds < 60) {
                add("+$totalDurationGainSeconds" to "с")
            } else {
                add("+${formatSummaryDuration(totalDurationGainSeconds)}" to "к времени")
            }
        }
        if (totalDistanceGainMeters > COMPARISON_EPSILON) {
            if (totalDistanceGainMeters >= 1000.0) {
                add("+${formatDecimal(totalDistanceGainMeters / 1000.0)}" to "км")
            } else {
                add("+${formatDecimal(totalDistanceGainMeters)}" to "м")
            }
        }
    }

    return if (gainMetrics.isNotEmpty()) {
        val primary = gainMetrics[0]
        val secondary = gainMetrics.getOrNull(1)
        SummaryHero(
            isLightened = false,
            eyebrow = eyebrow,
            primaryMetricValue = primary.first,
            primaryMetricUnit = primary.second,
            secondaryMetricValue = secondary?.first,
            secondaryMetricUnit = secondary?.second,
        )
    } else {
        SummaryHero(
            isLightened = false,
            eyebrow = eyebrow,
            primaryMetricValue = totalSets.toString(),
            primaryMetricUnit = formatCompletedSetsUnit(totalSets),
            secondaryMetricValue = exerciseCount.toString(),
            secondaryMetricUnit = formatExerciseCountUnit(exerciseCount),
        )
    }
}

private fun compareExercise(
    current: WorkoutExercise,
    previous: WorkoutExercise,
): ExerciseComparisonOutcome {
    val currentSorted = current.sets.sortedBy { it.position }
    val prevSorted = previous.sets.sortedBy { it.position }

    return when (current.type) {
        ExerciseType.WEIGHT_AND_REPS -> {
            val currentSets = currentSorted.mapNotNull { it.result as? SetResult.WeightAndReps }
            val prevSets = prevSorted.mapNotNull { it.result as? SetResult.WeightAndReps }
            if (currentSets.isEmpty() || prevSets.isEmpty()) {
                return ExerciseComparisonOutcome(card = buildUncomparedExerciseCard(current, firstTime = true))
            }
            val currentMaxWeight = currentSets.maxOf { it.weightKg }
            val prevMaxWeight = prevSets.maxOf { it.weightKg }
            val weightDelta = currentMaxWeight - prevMaxWeight
            val currentTotalReps = currentSets.sumOf { it.repetitions }
            val prevTotalReps = prevSets.sumOf { it.repetitions }
            val repsDelta = currentTotalReps - prevTotalReps

            val isProgress: Boolean
            val badge: SummaryPill
            var repsGain = 0
            var weightGainKg = 0.0
            when {
                weightDelta > COMPARISON_EPSILON -> {
                    isProgress = true
                    weightGainKg = weightDelta
                    badge = SummaryPill("+${formatDecimal(weightDelta)} кг", SummaryPillKind.UP)
                }
                weightDelta < -COMPARISON_EPSILON -> {
                    isProgress = false
                    badge = SummaryPill("$MINUS_SIGN${formatDecimal(-weightDelta)} кг", SummaryPillKind.DOWN)
                }
                repsDelta > 0 -> {
                    isProgress = true
                    repsGain = repsDelta
                    badge = SummaryPill("+$repsDelta повт.", SummaryPillKind.UP)
                }
                repsDelta < 0 -> {
                    isProgress = false
                    badge = SummaryPill("$MINUS_SIGN${-repsDelta} повт.", SummaryPillKind.DOWN)
                }
                else -> {
                    isProgress = false
                    badge = SummaryPill("=", SummaryPillKind.NEUTRAL)
                }
            }

            val singleWeight = currentSets.map { it.weightKg }.distinct().singleOrNull()
            val weightLabel = singleWeight?.let {
                SummaryWeightLabel(
                    text = "${formatDecimal(it)} кг",
                    tone = if (weightDelta > COMPARISON_EPSILON) SummarySetTone.GREW else SummarySetTone.NEUTRAL,
                )
            }
            val capsules = currentSets.mapIndexed { index, set ->
                val text = if (singleWeight != null) {
                    set.repetitions.toString()
                } else {
                    "${formatDecimal(set.weightKg)}×${set.repetitions}"
                }
                val prevSet = prevSets.getOrNull(index)
                val tone = when {
                    prevSet == null -> SummarySetTone.GREW
                    set.weightKg > prevSet.weightKg + COMPARISON_EPSILON -> {
                        if (set.repetitions >= prevSet.repetitions) SummarySetTone.GREW else SummarySetTone.TONAL_UP
                    }
                    set.weightKg < prevSet.weightKg - COMPARISON_EPSILON -> SummarySetTone.DIPPED
                    set.repetitions > prevSet.repetitions -> SummarySetTone.GREW
                    set.repetitions < prevSet.repetitions -> SummarySetTone.DIPPED
                    isProgress -> SummarySetTone.TONAL_UP
                    else -> SummarySetTone.NEUTRAL
                }
                SummarySetCapsule(text = text, tone = tone)
            }

            val changed = currentSets.size != prevSets.size || currentSets.zip(prevSets).any { (c, p) ->
                abs(c.weightKg - p.weightKg) > COMPARISON_EPSILON || c.repetitions != p.repetitions
            }
            val previousLine = if (changed) formatPreviousWeightSets(prevSets) else null

            ExerciseComparisonOutcome(
                card = SummaryExerciseCard(
                    exerciseId = current.id,
                    name = current.name,
                    type = current.type,
                    totalLine = null,
                    badge = badge,
                    weightLabel = weightLabel,
                    setCapsules = capsules,
                    previousLine = previousLine,
                    isProgress = isProgress,
                ),
                repsGain = repsGain,
                weightGainKg = weightGainKg,
            )
        }

        ExerciseType.REPS -> {
            val currentSets = currentSorted.mapNotNull { it.result as? SetResult.Reps }
            val prevSets = prevSorted.mapNotNull { it.result as? SetResult.Reps }
            if (currentSets.isEmpty() || prevSets.isEmpty()) {
                return ExerciseComparisonOutcome(card = buildUncomparedExerciseCard(current, firstTime = true))
            }
            val currentTotal = currentSets.sumOf { it.repetitions }
            val prevTotal = prevSets.sumOf { it.repetitions }
            val delta = currentTotal - prevTotal
            val isProgress = delta > 0
            val badge = when {
                delta > 0 -> SummaryPill("+$delta повт.", SummaryPillKind.UP)
                delta < 0 -> SummaryPill("$MINUS_SIGN${-delta} повт.", SummaryPillKind.DOWN)
                else -> SummaryPill("=", SummaryPillKind.NEUTRAL)
            }
            val capsules = currentSets.mapIndexed { index, set ->
                val prevSet = prevSets.getOrNull(index)
                val tone = when {
                    prevSet == null -> SummarySetTone.GREW
                    set.repetitions > prevSet.repetitions -> SummarySetTone.GREW
                    set.repetitions < prevSet.repetitions -> SummarySetTone.DIPPED
                    isProgress -> SummarySetTone.TONAL_UP
                    else -> SummarySetTone.NEUTRAL
                }
                SummarySetCapsule(text = set.repetitions.toString(), tone = tone)
            }
            val changed = currentSets != prevSets
            val previousLine = if (changed) {
                "Было: ${prevSets.joinToString(", ") { it.repetitions.toString() }} ($prevTotal повт.)"
            } else {
                null
            }
            ExerciseComparisonOutcome(
                card = SummaryExerciseCard(
                    exerciseId = current.id,
                    name = current.name,
                    type = current.type,
                    totalLine = "Всего: $currentTotal повт.",
                    badge = badge,
                    setCapsules = capsules,
                    previousLine = previousLine,
                    isProgress = isProgress,
                ),
                repsGain = delta.coerceAtLeast(0),
            )
        }

        ExerciseType.DISTANCE -> {
            val currentSets = currentSorted.mapNotNull { it.result as? SetResult.Distance }
            val prevSets = prevSorted.mapNotNull { it.result as? SetResult.Distance }
            if (currentSets.isEmpty() || prevSets.isEmpty()) {
                return ExerciseComparisonOutcome(card = buildUncomparedExerciseCard(current, firstTime = true))
            }
            val currentTotal = currentSets.sumOf { it.meters }
            val prevTotal = prevSets.sumOf { it.meters }
            val delta = currentTotal - prevTotal
            val isProgress = delta > COMPARISON_EPSILON
            val badge = when {
                delta > COMPARISON_EPSILON -> SummaryPill("+${formatSummaryDistance(delta)}", SummaryPillKind.UP)
                delta < -COMPARISON_EPSILON -> SummaryPill("$MINUS_SIGN${formatSummaryDistance(-delta)}", SummaryPillKind.DOWN)
                else -> SummaryPill("=", SummaryPillKind.NEUTRAL)
            }
            val capsules = currentSets.mapIndexed { index, set ->
                val prevSet = prevSets.getOrNull(index)
                val tone = when {
                    prevSet == null -> SummarySetTone.GREW
                    set.meters > prevSet.meters + COMPARISON_EPSILON -> SummarySetTone.GREW
                    set.meters < prevSet.meters - COMPARISON_EPSILON -> SummarySetTone.DIPPED
                    isProgress -> SummarySetTone.TONAL_UP
                    else -> SummarySetTone.NEUTRAL
                }
                SummarySetCapsule(text = formatSummaryDistance(set.meters), tone = tone)
            }
            val changed = currentSets.size != prevSets.size || currentSets.zip(prevSets).any { (c, p) ->
                abs(c.meters - p.meters) > COMPARISON_EPSILON
            }
            val previousLine = if (changed) {
                "Было: ${prevSets.joinToString(", ") { formatSummaryDistance(it.meters) }} (${formatSummaryDistance(prevTotal)})"
            } else {
                null
            }
            ExerciseComparisonOutcome(
                card = SummaryExerciseCard(
                    exerciseId = current.id,
                    name = current.name,
                    type = current.type,
                    totalLine = "Всего: ${formatSummaryDistance(currentTotal)}",
                    badge = badge,
                    setCapsules = capsules,
                    previousLine = previousLine,
                    isProgress = isProgress,
                ),
                distanceGainMeters = if (delta > COMPARISON_EPSILON) delta else 0.0,
            )
        }

        ExerciseType.DURATION -> {
            val currentSets = currentSorted.mapNotNull { it.result as? SetResult.Duration }
            val prevSets = prevSorted.mapNotNull { it.result as? SetResult.Duration }
            if (currentSets.isEmpty() || prevSets.isEmpty()) {
                return ExerciseComparisonOutcome(card = buildUncomparedExerciseCard(current, firstTime = true))
            }
            val currentTotal = currentSets.sumOf { it.seconds }
            val prevTotal = prevSets.sumOf { it.seconds }
            val delta = currentTotal - prevTotal
            val isProgress = delta > 0
            val badge = when {
                delta > 0 -> SummaryPill("+${formatDurationDelta(delta)}", SummaryPillKind.UP)
                delta < 0 -> SummaryPill("$MINUS_SIGN${formatDurationDelta(-delta)}", SummaryPillKind.DOWN)
                else -> SummaryPill("=", SummaryPillKind.NEUTRAL)
            }
            val capsules = currentSets.mapIndexed { index, set ->
                val prevSet = prevSets.getOrNull(index)
                val tone = when {
                    prevSet == null -> SummarySetTone.GREW
                    set.seconds > prevSet.seconds -> SummarySetTone.GREW
                    set.seconds < prevSet.seconds -> SummarySetTone.DIPPED
                    isProgress -> SummarySetTone.TONAL_UP
                    else -> SummarySetTone.NEUTRAL
                }
                SummarySetCapsule(text = formatSummaryDuration(set.seconds), tone = tone)
            }
            val changed = currentSets != prevSets
            val previousLine = if (changed) {
                "Было: ${prevSets.joinToString(", ") { formatSummaryDuration(it.seconds) }}"
            } else {
                null
            }
            ExerciseComparisonOutcome(
                card = SummaryExerciseCard(
                    exerciseId = current.id,
                    name = current.name,
                    type = current.type,
                    totalLine = "Всего: ${formatSummaryDuration(currentTotal)}",
                    badge = badge,
                    setCapsules = capsules,
                    previousLine = previousLine,
                    isProgress = isProgress,
                ),
                durationGainSeconds = delta.coerceAtLeast(0),
            )
        }
    }
}

private fun formatPreviousWeightSets(sets: List<SetResult.WeightAndReps>): String {
    val singleWeight = sets.map { it.weightKg }.distinct().singleOrNull()
    return if (singleWeight != null) {
        "Было: ${formatDecimal(singleWeight)} кг · ${sets.joinToString(", ") { it.repetitions.toString() }}"
    } else {
        "Было: ${sets.joinToString(", ") { "${formatDecimal(it.weightKg)}×${it.repetitions}" }}"
    }
}

private fun formatDurationDelta(absSeconds: Int): String =
    if (absSeconds < 60) "$absSeconds с" else formatSummaryDuration(absSeconds)

private fun buildUncomparedExerciseCard(
    exercise: WorkoutExercise,
    firstTime: Boolean,
): SummaryExerciseCard {
    val sortedSets = exercise.sets.sortedBy { it.position }
    val badge = if (firstTime) {
        SummaryPill(text = "Впервые", kind = SummaryPillKind.FIRST)
    } else {
        SummaryPill(text = "${sortedSets.size} подх.", kind = SummaryPillKind.NEUTRAL)
    }

    return when (exercise.type) {
        ExerciseType.WEIGHT_AND_REPS -> {
            val weightSets = sortedSets.mapNotNull { it.result as? SetResult.WeightAndReps }
            val distinctWeights = weightSets.map { it.weightKg }.distinct()
            val singleWeight = distinctWeights.singleOrNull()
            val weightLabel = singleWeight?.let {
                SummaryWeightLabel("${formatDecimal(it)} кг", SummarySetTone.NEUTRAL)
            }
            val capsules = weightSets.map { result ->
                val text = if (singleWeight != null) {
                    result.repetitions.toString()
                } else {
                    "${formatDecimal(result.weightKg)}×${result.repetitions}"
                }
                SummarySetCapsule(text = text, tone = SummarySetTone.NEUTRAL)
            }
            SummaryExerciseCard(
                exerciseId = exercise.id,
                name = exercise.name,
                type = exercise.type,
                totalLine = null,
                badge = badge,
                weightLabel = weightLabel,
                setCapsules = capsules,
            )
        }

        ExerciseType.REPS -> {
            val repsSets = sortedSets.mapNotNull { it.result as? SetResult.Reps }
            val totalReps = repsSets.sumOf { it.repetitions }
            SummaryExerciseCard(
                exerciseId = exercise.id,
                name = exercise.name,
                type = exercise.type,
                totalLine = "Всего: $totalReps повт.",
                badge = badge,
                setCapsules = repsSets.map { SummarySetCapsule(it.repetitions.toString(), SummarySetTone.NEUTRAL) },
            )
        }

        ExerciseType.DISTANCE -> {
            val distanceSets = sortedSets.mapNotNull { it.result as? SetResult.Distance }
            val totalMeters = distanceSets.sumOf { it.meters }
            SummaryExerciseCard(
                exerciseId = exercise.id,
                name = exercise.name,
                type = exercise.type,
                totalLine = "Всего: ${formatSummaryDistance(totalMeters)}",
                badge = badge,
                setCapsules = distanceSets.map {
                    SummarySetCapsule(formatSummaryDistance(it.meters), SummarySetTone.NEUTRAL)
                },
            )
        }

        ExerciseType.DURATION -> {
            val durationSets = sortedSets.mapNotNull { it.result as? SetResult.Duration }
            val totalSeconds = durationSets.sumOf { it.seconds }
            SummaryExerciseCard(
                exerciseId = exercise.id,
                name = exercise.name,
                type = exercise.type,
                totalLine = "Всего: ${formatSummaryDuration(totalSeconds)}",
                badge = badge,
                setCapsules = durationSets.map {
                    SummarySetCapsule(formatSummaryDuration(it.seconds), SummarySetTone.NEUTRAL)
                },
            )
        }
    }
}

private fun formatCompletedSetsUnit(count: Int): String = when (pluralForm(count)) {
    1 -> "подход выполнен"
    2 -> "подхода выполнено"
    else -> "подходов выполнено"
}

private fun formatExerciseCountUnit(count: Int): String = when (pluralForm(count)) {
    1 -> "упражнение"
    2 -> "упражнения"
    else -> "упражнений"
}

private fun pluralForm(count: Int): Int {
    val mod100 = count % 100
    val mod10 = count % 10
    return when {
        mod100 in 11..14 -> 5
        mod10 == 1 -> 1
        mod10 in 2..4 -> 2
        else -> 5
    }
}
