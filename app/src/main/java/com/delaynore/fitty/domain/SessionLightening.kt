package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise

internal enum class SessionLighteningMode {
    FEWER_SETS,
    EASIER_SETS,
}

internal const val DEFAULT_WORKOUT_SET_ROWS = 4
internal const val FEWER_SETS_DEFAULT_WORKOUT_SET_ROWS = 3

internal data class LightenedSessionTarget(
    val sets: Int?,
    val goal: ExerciseGoal?,
    val hint: LightWeekHint? = null,
    val defaultRowCount: Int = sets ?: DEFAULT_WORKOUT_SET_ROWS,
)

internal fun calculateLightenedSessionTarget(
    exercise: WorkoutExercise,
    mode: SessionLighteningMode?,
    lastNormalSet: SetResult? = null,
): LightenedSessionTarget = calculateLightenedSessionTarget(
    type = exercise.type,
    plannedSets = exercise.recommendedSets,
    plannedGoal = exercise.goal,
    mode = mode,
    lastNormalSet = lastNormalSet,
)

internal fun calculateLightenedSessionTarget(
    type: ExerciseType,
    plannedSets: Int?,
    plannedGoal: ExerciseGoal?,
    mode: SessionLighteningMode?,
    lastNormalSet: SetResult? = null,
): LightenedSessionTarget = when (mode) {
    null -> LightenedSessionTarget(
        sets = plannedSets,
        goal = plannedGoal,
        hint = null,
        defaultRowCount = plannedSets ?: DEFAULT_WORKOUT_SET_ROWS,
    )

    SessionLighteningMode.FEWER_SETS -> {
        val computed = calculateFewerSets(plannedSets, plannedGoal)
        LightenedSessionTarget(
            sets = computed.sets,
            goal = computed.goal,
            hint = computed.hint,
            defaultRowCount = computed.sets ?: FEWER_SETS_DEFAULT_WORKOUT_SET_ROWS,
        )
    }

    SessionLighteningMode.EASIER_SETS -> {
        val baseGoal = plannedGoal ?: lastNormalSet?.takeIf { it.type == type }?.toExerciseGoal()
        if (baseGoal == null) {
            LightenedSessionTarget(
                sets = plannedSets,
                goal = null,
                hint = LightWeekHint.EASIER_BY_FEEL,
                defaultRowCount = plannedSets ?: DEFAULT_WORKOUT_SET_ROWS,
            )
        } else {
            val computed = calculateEasierSets(type, plannedSets, baseGoal)
            LightenedSessionTarget(
                sets = computed.sets,
                goal = computed.goal,
                hint = computed.hint,
                defaultRowCount = computed.sets ?: DEFAULT_WORKOUT_SET_ROWS,
            )
        }
    }
}

internal fun calculateLightenedFirstSetSuggestion(
    type: ExerciseType,
    plannedGoal: ExerciseGoal?,
    mode: SessionLighteningMode?,
    lastNormalSet: SetResult?,
): SetResult? {
    val matchingLast = lastNormalSet?.takeIf { it.type == type }
    if (mode != SessionLighteningMode.EASIER_SETS) return matchingLast

    val easedGoal = calculateLightenedSessionTarget(
        type = type,
        plannedSets = null,
        plannedGoal = plannedGoal,
        mode = mode,
        lastNormalSet = matchingLast,
    ).goal

    return when (type) {
        ExerciseType.WEIGHT_AND_REPS -> {
            val last = matchingLast as? SetResult.WeightAndReps ?: return null
            val targetReps = (easedGoal as? ExerciseGoal.Repetitions)?.let { it.maxRepetitions ?: it.repetitions }
                ?: last.repetitions
            SetResult.WeightAndReps(last.weightKg, targetReps)
        }

        ExerciseType.REPS -> {
            val targetReps = (easedGoal as? ExerciseGoal.Repetitions)?.let { it.maxRepetitions ?: it.repetitions }
                ?: return null
            SetResult.Reps(targetReps)
        }

        ExerciseType.DURATION -> {
            val targetSeconds = (easedGoal as? ExerciseGoal.Duration)?.seconds ?: return null
            SetResult.Duration(targetSeconds)
        }

        ExerciseType.DISTANCE -> {
            val targetMeters = (easedGoal as? ExerciseGoal.Distance)?.meters ?: return null
            SetResult.Distance(targetMeters)
        }
    }
}

private fun SetResult.toExerciseGoal(): ExerciseGoal = when (this) {
    is SetResult.WeightAndReps -> ExerciseGoal.Repetitions(repetitions)
    is SetResult.Reps -> ExerciseGoal.Repetitions(repetitions)
    is SetResult.Duration -> ExerciseGoal.Duration(seconds)
    is SetResult.Distance -> ExerciseGoal.Distance(meters)
}

internal fun formatLightenedSessionTarget(
    target: LightenedSessionTarget,
    includeHint: Boolean = true,
): String? {
    val base = formatRecommendation(target.sets, target.goal)
    if (!includeHint) return base
    return when (target.hint) {
        LightWeekHint.LOWER_WEIGHT_BY_FEEL -> if (base != null) "$base · легче вес" else "Легче вес"
        LightWeekHint.EASIER_BY_FEEL -> if (base != null) "$base · по ощущениям" else "Легче по ощущениям"
        null -> base
    }
}
