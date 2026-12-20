package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary

internal enum class ProgressionDirection {
    INCREASE,
    DECREASE,
}

internal data class ProgressionPrompt(
    val direction: ProgressionDirection,
    val title: String,
    val reason: String,
)

internal fun isSessionEligibleForProgressionPrompts(
    summary: WorkoutSummary,
    loadPromptsEnabled: Boolean = true,
): Boolean = loadPromptsEnabled &&
    summary.weekVariant != WeekVariant.LIGHT &&
    !summary.isLightened &&
    summary.activeLighteningMode == null

internal fun isExerciseEligibleForProgressionPrompt(
    summary: WorkoutSummary,
    exercise: WorkoutExercise,
    loadPromptsEnabled: Boolean = true,
): Boolean = isSessionEligibleForProgressionPrompts(summary, loadPromptsEnabled) &&
    exercise.progressionEnabled &&
    exercise.originalExercise == null &&
    exercise.sets.isEmpty()

internal fun selectComparableNormalSessions(
    current: WorkoutSession,
    completed: List<WorkoutSession>,
    limit: Int = 2,
): List<WorkoutSession> {
    val upperBoundMillis = current.summary.finishedAtMillis
    return completed
        .asSequence()
        .filter { past ->
            val pastFinishedAt = past.summary.finishedAtMillis ?: return@filter false
            past.summary.id != current.summary.id &&
                (upperBoundMillis == null || pastFinishedAt <= upperBoundMillis) &&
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
}

internal fun resolveProgressionPrompts(
    current: WorkoutSession,
    completed: List<WorkoutSession>,
    loadPromptsEnabled: Boolean = true,
): Map<Long, ProgressionPrompt> {
    if (!isSessionEligibleForProgressionPrompts(current.summary, loadPromptsEnabled)) return emptyMap()
    if (completed.isEmpty() || current.exercises.isEmpty()) return emptyMap()

    val comparable = selectComparableNormalSessions(current, completed, limit = Int.MAX_VALUE)
    if (comparable.isEmpty()) return emptyMap()

    return buildMap {
        current.exercises.forEach { exercise ->
            if (!isExerciseEligibleForProgressionPrompt(current.summary, exercise, loadPromptsEnabled)) {
                return@forEach
            }
            val normalizedName = exercise.normalizedNameForMatch()
            val compatibleMatches = comparable.asSequence()
                .mapNotNull { past ->
                    past.exercises.lastOrNull { candidate ->
                        candidate.matchesExerciseHistoryFor(exercise, normalizedName)
                    }
                }
                .take(2)
                .toList()
            val lastMatch = compatibleMatches.firstOrNull() ?: return@forEach
            val prevMatch = compatibleMatches.getOrNull(1)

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
            val setsText = formatRussianSetCount(results.size)
            val isAssistance = exercise.snapshot?.weightRecordingMethod == WeightRecordingMethod.ASSISTANCE
            val reason = when {
                isAssistance && repGoal.maxRepetitions != null ->
                    "В прошлый раз все $setsText с помощью $weightText закрыты по верху $upperBound повт."
                isAssistance ->
                    "В прошлый раз все $setsText с помощью $weightText закрыты на $upperBound повт."
                repGoal.maxRepetitions != null ->
                    "В прошлый раз все $setsText на $weightText закрыты по верху $upperBound повт."
                else ->
                    "В прошлый раз все $setsText на $weightText закрыты на $upperBound повт."
            }
            ProgressionPrompt(
                direction = ProgressionDirection.INCREASE,
                title = if (isAssistance) "Можно уменьшить помощь" else "Можно попробовать вес потяжелее",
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
                "В прошлый раз все ${formatRussianSetCount(results.size)} закрыты на $upperBound повт."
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
                reason = "В прошлый раз все ${formatRussianSetCount(results.size)} закрыты по ${formatMinSec(durationGoal.seconds)}.",
            )
        }
        ExerciseType.DISTANCE -> {
            val distanceGoal = goal as? ExerciseGoal.Distance ?: return null
            val results = lastMatch.sets.map { it.result as? SetResult.Distance ?: return null }
            if (!results.all { it.meters >= distanceGoal.meters }) return null
            ProgressionPrompt(
                direction = ProgressionDirection.INCREASE,
                title = "Можно увеличить дистанцию",
                reason = "В прошлый раз все ${formatRussianSetCount(results.size)} закрыты по ${formatAutoDistance(distanceGoal.meters)}.",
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

    val isAssistance = exercise.snapshot?.weightRecordingMethod == WeightRecordingMethod.ASSISTANCE
    val weightText = "${formatDecimal(lastWeights.single())} кг"
    return ProgressionPrompt(
        direction = ProgressionDirection.INCREASE,
        title = if (isAssistance) "Можно уменьшить помощь" else "Можно попробовать вес потяжелее",
        reason = if (isAssistance) {
            "Сумма повторений с помощью $weightText выросла с $prevTotalReps до $lastTotalReps."
        } else {
            "Сумма повторений на $weightText выросла с $prevTotalReps до $lastTotalReps."
        },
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

    val isAssistance = exercise.snapshot?.weightRecordingMethod == WeightRecordingMethod.ASSISTANCE
    val title = when {
        isAssistance -> "Возможно, стоит увеличить помощь"
        exercise.type == ExerciseType.WEIGHT_AND_REPS -> "Возможно, вес сейчас тяжеловат"
        else -> "Возможно, нагрузка сейчас высоковата"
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
