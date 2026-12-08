package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession

internal enum class ProgressionDirection {
    INCREASE,
    DECREASE,
}

internal data class ProgressionPrompt(
    val direction: ProgressionDirection,
    val title: String,
    val reason: String,
)

internal fun selectComparableNormalSessions(
    current: WorkoutSession,
    completed: List<WorkoutSession>,
    limit: Int = 2,
): List<WorkoutSession> = completed
    .asSequence()
    .filter { past ->
        past.summary.id != current.summary.id &&
            past.summary.finishedAtMillis != null &&
            !past.summary.isLightened &&
            past.summary.weekVariant == current.summary.weekVariant &&
            matchesTrainingDay(current.summary, past.summary)
    }
    .sortedWith(
        compareByDescending<WorkoutSession> { it.summary.finishedAtMillis }
            .thenByDescending { it.summary.id },
    )
    .take(limit)
    .toList()

internal fun resolveProgressionPrompts(
    current: WorkoutSession,
    completed: List<WorkoutSession>,
    loadPromptsEnabled: Boolean = true,
): Map<Long, ProgressionPrompt> {
    if (!loadPromptsEnabled) return emptyMap()
    if (current.summary.weekVariant == WeekVariant.LIGHT) return emptyMap()
    if (current.summary.isLightened || current.summary.activeLighteningMode != null) return emptyMap()
    if (completed.isEmpty() || current.exercises.isEmpty()) return emptyMap()

    val comparable = selectComparableNormalSessions(current, completed, limit = 2)
    if (comparable.isEmpty()) return emptyMap()

    val lastSession = comparable[0]
    val prevSession = comparable.getOrNull(1)

    return buildMap {
        current.exercises.forEach { exercise ->
            if (!exercise.progressionEnabled || exercise.originalExercise != null || exercise.sets.isNotEmpty()) {
                return@forEach
            }
            val normalizedName = exercise.normalizedNameForMatch()
            val lastMatch = lastSession.exercises.firstOrNull { candidate ->
                candidate.matchesExerciseHistoryFor(exercise, normalizedName)
            } ?: return@forEach
            val prevMatch = prevSession?.exercises?.firstOrNull { candidate ->
                candidate.matchesExerciseHistoryFor(exercise, normalizedName)
            }

            evaluateProgressionPrompt(exercise, lastMatch, prevMatch)?.let { prompt ->
                put(exercise.id, prompt)
            }
        }
    }
}

private fun evaluateProgressionPrompt(
    exercise: WorkoutExercise,
    lastMatch: WorkoutExercise,
    prevMatch: WorkoutExercise?,
): ProgressionPrompt? {
    val goal = exercise.goal
    if (goal != null) {
        evaluateTargetedIncrease(exercise, goal, lastMatch)?.let { return it }
        evaluateRangeDecrease(exercise, goal, lastMatch, prevMatch)?.let { return it }
        return null
    }
    return evaluateUnsetGoalIncrease(exercise, lastMatch, prevMatch)
}

private fun evaluateTargetedIncrease(
    exercise: WorkoutExercise,
    goal: ExerciseGoal,
    lastMatch: WorkoutExercise,
): ProgressionPrompt? {
    val requiredSets = exercise.recommendedSets ?: 1
    if (lastMatch.sets.size < requiredSets) return null

    return when (exercise.type) {
        ExerciseType.WEIGHT_AND_REPS -> {
            val repGoal = goal as? ExerciseGoal.Repetitions ?: return null
            val upperBound = repGoal.maxRepetitions ?: repGoal.repetitions
            val results = lastMatch.sets.map { it.result as? SetResult.WeightAndReps ?: return null }
            val weights = results.map(SetResult.WeightAndReps::weightKg).distinct()
            if (weights.size != 1) return null
            if (!results.all { it.repetitions >= upperBound }) return null
            val weightText = "${formatDecimal(weights.single())} кг"
            val setsText = formatSetCount(results.size)
            val reason = if (repGoal.maxRepetitions != null) {
                "В прошлый раз все $setsText на $weightText закрыты по верху $upperBound повт."
            } else {
                "В прошлый раз все $setsText на $weightText закрыты на $upperBound повт."
            }
            ProgressionPrompt(
                direction = ProgressionDirection.INCREASE,
                title = "Можно попробовать вес потяжелее",
                reason = reason,
            )
        }
        ExerciseType.REPS -> {
            val repGoal = goal as? ExerciseGoal.Repetitions ?: return null
            val upperBound = repGoal.maxRepetitions ?: repGoal.repetitions
            val results = lastMatch.sets.map { it.result as? SetResult.Reps ?: return null }
            if (!results.all { it.repetitions >= upperBound }) return null
            val reason = if (repGoal.maxRepetitions != null) {
                "В прошлый раз закрыли верх диапазона ${repGoal.repetitions}–$upperBound во всех подходах."
            } else {
                "В прошлый раз все ${formatSetCount(results.size)} закрыты на $upperBound повт."
            }
            ProgressionPrompt(
                direction = ProgressionDirection.INCREASE,
                title = "Можно увеличить цель по повторениям",
                reason = reason,
            )
        }
        ExerciseType.DURATION -> {
            val durationGoal = goal as? ExerciseGoal.Duration ?: return null
            val results = lastMatch.sets.map { it.result as? SetResult.Duration ?: return null }
            if (!results.all { it.seconds >= durationGoal.seconds }) return null
            ProgressionPrompt(
                direction = ProgressionDirection.INCREASE,
                title = "Можно увеличить длительность",
                reason = "В прошлый раз все ${formatSetCount(results.size)} закрыты по ${formatMinSec(durationGoal.seconds)}.",
            )
        }
        ExerciseType.DISTANCE -> {
            val distanceGoal = goal as? ExerciseGoal.Distance ?: return null
            val results = lastMatch.sets.map { it.result as? SetResult.Distance ?: return null }
            if (!results.all { it.meters >= distanceGoal.meters }) return null
            ProgressionPrompt(
                direction = ProgressionDirection.INCREASE,
                title = "Можно увеличить дистанцию",
                reason = "В прошлый раз все ${formatSetCount(results.size)} закрыты по ${formatDistanceLabel(distanceGoal.meters)}.",
            )
        }
    }
}

private fun evaluateUnsetGoalIncrease(
    exercise: WorkoutExercise,
    lastMatch: WorkoutExercise,
    prevMatch: WorkoutExercise?,
): ProgressionPrompt? {
    if (exercise.type != ExerciseType.WEIGHT_AND_REPS || prevMatch == null) return null
    val lastResults = lastMatch.sets.map { it.result as? SetResult.WeightAndReps ?: return null }
    val prevResults = prevMatch.sets.map { it.result as? SetResult.WeightAndReps ?: return null }
    if (lastResults.isEmpty() || lastResults.size != prevResults.size) return null

    val lastWeights = lastResults.map(SetResult.WeightAndReps::weightKg).distinct()
    val prevWeights = prevResults.map(SetResult.WeightAndReps::weightKg).distinct()
    if (lastWeights.size != 1 || prevWeights.size != 1 || lastWeights.single() != prevWeights.single()) return null

    val lastTotalReps = lastResults.sumOf(SetResult.WeightAndReps::repetitions)
    val prevTotalReps = prevResults.sumOf(SetResult.WeightAndReps::repetitions)
    if (lastTotalReps <= prevTotalReps) return null

    return ProgressionPrompt(
        direction = ProgressionDirection.INCREASE,
        title = "Можно попробовать вес потяжелее",
        reason = "Сумма повторений на ${formatDecimal(lastWeights.single())} кг выросла с $prevTotalReps до $lastTotalReps.",
    )
}

private fun evaluateRangeDecrease(
    exercise: WorkoutExercise,
    goal: ExerciseGoal,
    lastMatch: WorkoutExercise,
    prevMatch: WorkoutExercise?,
): ProgressionPrompt? {
    if (exercise.type != ExerciseType.WEIGHT_AND_REPS && exercise.type != ExerciseType.REPS) return null
    val repGoal = goal as? ExerciseGoal.Repetitions ?: return null
    val maxReps = repGoal.maxRepetitions ?: return null
    if (prevMatch == null) return null

    val lastReps = lastMatch.extractRepetitions() ?: return null
    val prevReps = prevMatch.extractRepetitions() ?: return null
    if (lastReps.isEmpty() || prevReps.isEmpty()) return null

    val lowerBound = repGoal.repetitions
    if (!lastReps.all { it < lowerBound } || !prevReps.all { it < lowerBound }) return null
    if (lastReps.sum() > prevReps.sum()) return null

    val title = if (exercise.type == ExerciseType.WEIGHT_AND_REPS) {
        "Возможно, вес сейчас тяжеловат"
    } else {
        "Возможно, нагрузка сейчас высоковата"
    }
    return ProgressionPrompt(
        direction = ProgressionDirection.DECREASE,
        title = title,
        reason = "Две тренировки подряд все подходы ниже цели $lowerBound–$maxReps повт. без роста суммы.",
    )
}

private fun WorkoutExercise.extractRepetitions(): List<Int>? = sets.map { set ->
    when (val result = set.result) {
        is SetResult.WeightAndReps -> result.repetitions
        is SetResult.Reps -> result.repetitions
        is SetResult.Duration, is SetResult.Distance -> return null
    }
}

private fun formatSetCount(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val noun = when {
        mod100 in 11..14 -> "подходов"
        mod10 == 1 -> "подход"
        mod10 in 2..4 -> "подхода"
        else -> "подходов"
    }
    return "$count $noun"
}

private fun formatDistanceLabel(meters: Double): String =
    if (meters >= 1_000.0) {
        "${formatDecimal(meters / 1_000.0)} км"
    } else {
        "${formatDecimal(meters)} м"
    }
