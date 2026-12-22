package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import kotlin.math.abs

private const val COMPARISON_EPSILON = 1e-6
private const val MINUS_SIGN = "−"
internal const val MAX_WORKOUT_DURATION_MILLIS = 8L * 60L * 60L * 1_000L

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
    val value: String,
    val unit: String = "кг",
    val tone: SummarySetTone = SummarySetTone.NEUTRAL,
) {
    val text: String get() = if (unit.isEmpty()) value else "$value $unit"
}

internal data class SummarySetCapsule(
    val value: String,
    val unit: String? = null,
    val tone: SummarySetTone = SummarySetTone.NEUTRAL,
) {
    val text: String get() = if (unit == null) value else "$value $unit"
}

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
    val hasNewPr: Boolean = false,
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
    val externalTonnageLabel: String? = null,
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
    prExerciseIds: Set<Long> = emptySet(),
): WorkoutSummaryDisplay {
    val summary = session.summary
    val performedExercises = session.exercises.filter { it.sets.isNotEmpty() }
    val totalSets = performedExercises.sumOf { it.sets.size }
    val externalTonnageLabel = calculateWorkoutExternalTonnageKg(performedExercises)
        ?.let { "${formatHistoryGroupedNumber(it)} кг" }
    val isLightened = summary.isLightened
    val effectivePrevious = if (isLightened) null else previousComparable

    if (isLightened) {
        val cards = performedExercises.map { exercise ->
            buildUncomparedExerciseCard(exercise, firstTime = false)
                .copy(hasNewPr = exercise.id in prExerciseIds)
        }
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
            externalTonnageLabel = externalTonnageLabel,
        )
    }

    val outcomes = performedExercises.map { exercise ->
        val normalizedName = exercise.normalizedNameForMatch()
        val previousExercise = effectivePrevious?.exercises?.lastOrNull { candidate ->
            candidate.matchesExerciseHistoryFor(exercise, normalizedName)
        }
        val outcome = if (previousExercise == null) {
            ExerciseComparisonOutcome(card = buildUncomparedExerciseCard(exercise, firstTime = true))
        } else {
            compareExercise(exercise, previousExercise)
        }
        if (exercise.id in prExerciseIds) {
            outcome.copy(card = outcome.card.copy(hasNewPr = true))
        } else {
            outcome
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
        externalTonnageLabel = externalTonnageLabel,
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
    if (elapsedMillis < 0L || elapsedMillis > MAX_WORKOUT_DURATION_MILLIS) return null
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

private fun distanceValueAndUnit(meters: Double): Pair<String, String> = when (autoDistanceDisplayUnit(meters)) {
    DistanceDisplayUnit.METERS -> formatDecimal(meters) to "м"
    DistanceDisplayUnit.KILOMETERS -> formatDecimal(meters / 1000.0) to "км"
}

private fun distanceCapsule(meters: Double, tone: SummarySetTone): SummarySetCapsule {
    val (value, unit) = distanceValueAndUnit(meters)
    return SummarySetCapsule(value = value, unit = unit, tone = tone)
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
                add("+${formatMinSec(totalDurationGainSeconds)}" to "к времени")
            }
        }
        if (totalDistanceGainMeters > COMPARISON_EPSILON) {
            val (value, unit) = distanceValueAndUnit(totalDistanceGainMeters)
            add("+$value" to unit)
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
        ExerciseType.WEIGHT_AND_REPS -> compareWeightAndRepsExercise(
            current = current,
            currentSets = currentSorted.mapNotNull { it.result as? SetResult.WeightAndReps },
            prevSets = prevSorted.mapNotNull { it.result as? SetResult.WeightAndReps },
        )

        ExerciseType.REPS -> compareScalarExercise(
            current = current,
            currentSets = currentSorted.mapNotNull { it.result as? SetResult.Reps },
            prevSets = prevSorted.mapNotNull { it.result as? SetResult.Reps },
            valueOf = { it.repetitions.toDouble() },
            epsilon = 0.0,
            formatTotal = { "${it.toInt()} повт." },
            formatDelta = { "${it.toInt()} повт." },
            formatCapsule = { set, tone -> SummarySetCapsule(value = set.repetitions.toString(), tone = tone) },
            formatPreviousLine = { prev, total ->
                "Было: ${prev.joinToString(", ") { it.repetitions.toString() }} (${total.toInt()} повт.)"
            },
            toOutcome = { card, gain -> ExerciseComparisonOutcome(card = card, repsGain = gain.toInt()) },
        )

        ExerciseType.DISTANCE -> compareScalarExercise(
            current = current,
            currentSets = currentSorted.mapNotNull { it.result as? SetResult.Distance },
            prevSets = prevSorted.mapNotNull { it.result as? SetResult.Distance },
            valueOf = { it.meters },
            epsilon = COMPARISON_EPSILON,
            formatTotal = ::formatAutoDistance,
            formatDelta = ::formatAutoDistance,
            formatCapsule = { set, tone -> distanceCapsule(set.meters, tone) },
            formatPreviousLine = { prev, total ->
                "Было: ${prev.joinToString(", ") { formatAutoDistance(it.meters) }} (${formatAutoDistance(total)})"
            },
            toOutcome = { card, gain -> ExerciseComparisonOutcome(card = card, distanceGainMeters = gain) },
        )

        ExerciseType.DURATION -> compareScalarExercise(
            current = current,
            currentSets = currentSorted.mapNotNull { it.result as? SetResult.Duration },
            prevSets = prevSorted.mapNotNull { it.result as? SetResult.Duration },
            valueOf = { it.seconds.toDouble() },
            epsilon = 0.0,
            formatTotal = { formatMinSec(it.toInt()) },
            formatDelta = { formatDurationDelta(it.toInt()) },
            formatCapsule = { set, tone -> SummarySetCapsule(value = formatMinSec(set.seconds), tone = tone) },
            formatPreviousLine = { prev, _ ->
                "Было: ${prev.joinToString(", ") { formatMinSec(it.seconds) }}"
            },
            toOutcome = { card, gain -> ExerciseComparisonOutcome(card = card, durationGainSeconds = gain.toInt()) },
        )
    }
}

private fun compareWeightAndRepsExercise(
    current: WorkoutExercise,
    currentSets: List<SetResult.WeightAndReps>,
    prevSets: List<SetResult.WeightAndReps>,
): ExerciseComparisonOutcome {
    if (currentSets.isEmpty() || prevSets.isEmpty()) {
        return ExerciseComparisonOutcome(card = buildUncomparedExerciseCard(current, firstTime = true))
    }
    val isPerSideSet = current.snapshot?.isPerSideSet == true
    val method = current.effectiveWeightRecordingMethod() ?: WeightRecordingMethod.TOTAL_WEIGHT
    val isAssistance = method == WeightRecordingMethod.ASSISTANCE
    val weightDelta = if (isAssistance) {
        currentSets.minOf { it.weightKg } - prevSets.minOf { it.weightKg }
    } else {
        currentSets.maxOf { it.weightKg } - prevSets.maxOf { it.weightKg }
    }
    val weightCmp = compareWithEpsilon(weightDelta)
    val currentReps = currentSets.sumOf {
        calculateSetVolume(it, weightRecordingMethod = method, isPerSideSet = isPerSideSet).repetitions
    }
    val prevReps = prevSets.sumOf {
        calculateSetVolume(it, weightRecordingMethod = method, isPerSideSet = isPerSideSet).repetitions
    }
    val repsDelta = currentReps - prevReps

    val isProgress = if (isAssistance) {
        (weightCmp < 0 && repsDelta >= 0) || (weightCmp == 0 && repsDelta > 0)
    } else {
        weightCmp > 0 || (weightCmp == 0 && repsDelta > 0)
    }
    val badge = if (weightCmp != 0) {
        if (isAssistance) {
            when {
                weightCmp < 0 -> SummaryPill(
                    text = "$MINUS_SIGN${formatDecimal(abs(weightDelta))} кг",
                    kind = if (repsDelta >= 0) SummaryPillKind.UP else SummaryPillKind.NEUTRAL,
                )
                else -> SummaryPill(
                    text = "+${formatDecimal(abs(weightDelta))} кг",
                    kind = SummaryPillKind.DOWN,
                )
            }
        } else {
            deltaBadge(weightCmp) { "${formatDecimal(abs(weightDelta))} кг" }
        }
    } else {
        deltaBadge(repsDelta.compareTo(0)) { "${abs(repsDelta)} повт." }
    }

    val singleWeight = currentSets.map { it.weightKg }.distinct().singleOrNull()
    val weightGrew = if (isAssistance) weightCmp < 0 && repsDelta >= 0 else weightCmp > 0
    val weightLabel = singleWeight?.let {
        SummaryWeightLabel(
            value = formatDecimal(it),
            unit = "кг",
            tone = if (weightGrew) SummarySetTone.GREW else SummarySetTone.NEUTRAL,
        )
    }
    val capsules = currentSets.mapIndexed { index, set ->
        val prevSet = prevSets.getOrNull(index)
        val tone = when {
            prevSet == null -> SummarySetTone.GREW
            isAssistance && compareWithEpsilon(set.weightKg - prevSet.weightKg) < 0 -> {
                if (set.repetitions >= prevSet.repetitions) SummarySetTone.GREW else SummarySetTone.TONAL_UP
            }
            isAssistance && compareWithEpsilon(set.weightKg - prevSet.weightKg) > 0 -> SummarySetTone.DIPPED
            !isAssistance && compareWithEpsilon(set.weightKg - prevSet.weightKg) > 0 -> {
                if (set.repetitions >= prevSet.repetitions) SummarySetTone.GREW else SummarySetTone.TONAL_UP
            }
            !isAssistance && compareWithEpsilon(set.weightKg - prevSet.weightKg) < 0 -> SummarySetTone.DIPPED
            else -> singleMetricCapsuleTone(set.repetitions.compareTo(prevSet.repetitions), isProgress)
        }
        SummarySetCapsule(value = weightSetCapsuleValue(set, singleWeight), tone = tone)
    }

    val changed = currentSets.size != prevSets.size || currentSets.zip(prevSets).any { (c, p) ->
        compareWithEpsilon(c.weightKg - p.weightKg) != 0 || c.repetitions != p.repetitions
    }
    val previousLine = if (changed) formatPreviousWeightSets(prevSets) else null

    return ExerciseComparisonOutcome(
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
        repsGain = if (weightCmp == 0 && repsDelta > 0) repsDelta else 0,
        weightGainKg = if (!isAssistance && weightCmp > 0) weightDelta else 0.0,
    )
}

private fun <T> compareScalarExercise(
    current: WorkoutExercise,
    currentSets: List<T>,
    prevSets: List<T>,
    valueOf: (T) -> Double,
    epsilon: Double,
    formatTotal: (Double) -> String,
    formatDelta: (Double) -> String,
    formatCapsule: (T, SummarySetTone) -> SummarySetCapsule,
    formatPreviousLine: (List<T>, Double) -> String,
    toOutcome: (SummaryExerciseCard, Double) -> ExerciseComparisonOutcome,
): ExerciseComparisonOutcome {
    if (currentSets.isEmpty() || prevSets.isEmpty()) {
        return ExerciseComparisonOutcome(card = buildUncomparedExerciseCard(current, firstTime = true))
    }
    val isPerSideSet = current.snapshot?.isPerSideSet == true && isPerSideSetAllowed(current.type)
    val currentTotal = currentSets.sumOf { set ->
        scalarVolumeValue(set, valueOf, isPerSideSet)
    }
    val prevTotal = prevSets.sumOf { set ->
        scalarVolumeValue(set, valueOf, isPerSideSet)
    }
    val delta = currentTotal - prevTotal
    val totalCmp = compareWithEpsilon(delta, epsilon)
    val isProgress = totalCmp > 0
    val badge = deltaBadge(totalCmp) { formatDelta(abs(delta)) }
    val capsules = currentSets.mapIndexed { index, set ->
        val prevSet = prevSets.getOrNull(index)
        val cmp = prevSet?.let { compareWithEpsilon(valueOf(set) - valueOf(it), epsilon) }
        formatCapsule(set, singleMetricCapsuleTone(cmp, isProgress))
    }
    val changed = currentSets.size != prevSets.size || currentSets.zip(prevSets).any { (c, p) ->
        compareWithEpsilon(valueOf(c) - valueOf(p), epsilon) != 0
    }
    val previousLine = if (changed) formatPreviousLine(prevSets, prevTotal) else null
    val card = SummaryExerciseCard(
        exerciseId = current.id,
        name = current.name,
        type = current.type,
        totalLine = "Всего: ${formatTotal(currentTotal)}",
        badge = badge,
        setCapsules = capsules,
        previousLine = previousLine,
        isProgress = isProgress,
    )
    return toOutcome(card, if (isProgress) delta else 0.0)
}

private fun <T> scalarVolumeValue(
    set: T,
    valueOf: (T) -> Double,
    isPerSideSet: Boolean,
): Double = when (set) {
    is SetResult.Reps -> calculateSetVolume(set, isPerSideSet = isPerSideSet).repetitions.toDouble()
    is SetResult.Duration -> calculateSetVolume(set, isPerSideSet = isPerSideSet).durationSeconds.toDouble()
    is SetResult.Distance -> calculateSetVolume(set, isPerSideSet = false).distanceMeters
    else -> valueOf(set)
}

private fun compareWithEpsilon(diff: Double, epsilon: Double = COMPARISON_EPSILON): Int = when {
    diff > epsilon -> 1
    diff < -epsilon -> -1
    else -> 0
}

private fun deltaBadge(
    comparison: Int,
    formatAbsDelta: () -> String,
): SummaryPill = when {
    comparison > 0 -> SummaryPill("+${formatAbsDelta()}", SummaryPillKind.UP)
    comparison < 0 -> SummaryPill("$MINUS_SIGN${formatAbsDelta()}", SummaryPillKind.DOWN)
    else -> SummaryPill("=", SummaryPillKind.NEUTRAL)
}

private fun singleMetricCapsuleTone(
    comparisonToPrev: Int?,
    isProgress: Boolean,
): SummarySetTone = when {
    comparisonToPrev == null -> SummarySetTone.GREW
    comparisonToPrev > 0 -> SummarySetTone.GREW
    comparisonToPrev < 0 -> SummarySetTone.DIPPED
    isProgress -> SummarySetTone.TONAL_UP
    else -> SummarySetTone.NEUTRAL
}

private fun weightSetCapsuleValue(set: SetResult.WeightAndReps, singleWeight: Double?): String =
    if (singleWeight != null) {
        set.repetitions.toString()
    } else {
        "${formatDecimal(set.weightKg)}×${set.repetitions}"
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
    if (absSeconds < 60) "$absSeconds с" else formatMinSec(absSeconds)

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

    var totalLine: String? = null
    var weightLabel: SummaryWeightLabel? = null
    val capsules: List<SummarySetCapsule> = when (exercise.type) {
        ExerciseType.WEIGHT_AND_REPS -> {
            val weightSets = sortedSets.mapNotNull { it.result as? SetResult.WeightAndReps }
            val singleWeight = weightSets.map { it.weightKg }.distinct().singleOrNull()
            weightLabel = singleWeight?.let {
                SummaryWeightLabel(value = formatDecimal(it), unit = "кг", tone = SummarySetTone.NEUTRAL)
            }
            weightSets.map { result ->
                SummarySetCapsule(value = weightSetCapsuleValue(result, singleWeight), tone = SummarySetTone.NEUTRAL)
            }
        }

        ExerciseType.REPS -> {
            val repsSets = sortedSets.mapNotNull { it.result as? SetResult.Reps }
            val isPerSideSet = exercise.snapshot?.isPerSideSet == true
            val totalReps = repsSets.sumOf { calculateSetVolume(it, isPerSideSet = isPerSideSet).repetitions }
            totalLine = "Всего: $totalReps повт."
            repsSets.map { SummarySetCapsule(value = it.repetitions.toString(), tone = SummarySetTone.NEUTRAL) }
        }

        ExerciseType.DISTANCE -> {
            val distanceSets = sortedSets.mapNotNull { it.result as? SetResult.Distance }
            totalLine = "Всего: ${formatAutoDistance(distanceSets.sumOf { it.meters })}"
            distanceSets.map { distanceCapsule(it.meters, SummarySetTone.NEUTRAL) }
        }

        ExerciseType.DURATION -> {
            val durationSets = sortedSets.mapNotNull { it.result as? SetResult.Duration }
            val isPerSideSet = exercise.snapshot?.isPerSideSet == true
            val totalSeconds = durationSets.sumOf { calculateSetVolume(it, isPerSideSet = isPerSideSet).durationSeconds }
            totalLine = "Всего: ${formatMinSec(totalSeconds)}"
            durationSets.map { SummarySetCapsule(value = formatMinSec(it.seconds), tone = SummarySetTone.NEUTRAL) }
        }
    }

    return SummaryExerciseCard(
        exerciseId = exercise.id,
        name = exercise.name,
        type = exercise.type,
        totalLine = totalLine,
        badge = badge,
        weightLabel = weightLabel,
        setCapsules = capsules,
    )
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
