package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession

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

internal fun buildWorkoutSummaryDisplay(session: WorkoutSession): WorkoutSummaryDisplay {
    val summary = session.summary
    val performedExercises = session.exercises.filter { it.sets.isNotEmpty() }
    val totalSets = performedExercises.sumOf { it.sets.size }
    val isLightened = summary.isLightened

    val hero = if (isLightened) {
        SummaryHero(
            isLightened = true,
            eyebrow = "Облегчённая тренировка · без сравнения с нормой",
            primaryMetricValue = totalSets.toString(),
            primaryMetricUnit = formatCompletedSetsUnit(totalSets),
            note = "День засчитан в проход недели. Будущие подсказки веса остались прежними.",
        )
    } else {
        SummaryHero(
            isLightened = false,
            eyebrow = "Выполнено за тренировку",
            primaryMetricValue = totalSets.toString(),
            primaryMetricUnit = formatCompletedSetsUnit(totalSets),
            secondaryMetricValue = performedExercises.size.toString(),
            secondaryMetricUnit = formatExerciseCountUnit(performedExercises.size),
        )
    }

    val cards = performedExercises.map(::buildNeutralExerciseCard)
    val sections = if (cards.isEmpty()) {
        emptyList()
    } else {
        listOf(SummarySection(title = "Выполнено сегодня", exercises = cards))
    }

    return WorkoutSummaryDisplay(
        workoutId = summary.id,
        dayName = summary.dayName,
        weekVariant = summary.weekVariant,
        isLightened = isLightened,
        loadLabel = formatSummaryLoadLabel(summary.weekVariant, isLightened),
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

private fun buildNeutralExerciseCard(exercise: WorkoutExercise): SummaryExerciseCard {
    val sortedSets = exercise.sets.sortedBy { it.position }
    val badge = SummaryPill(text = "${sortedSets.size} подх.", kind = SummaryPillKind.NEUTRAL)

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
