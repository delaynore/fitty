package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import kotlin.math.floor
import kotlin.math.round

internal enum class LightWeekHint {
    LOWER_WEIGHT_BY_FEEL,
    EASIER_BY_FEEL,
}

internal enum class DistanceDisplayUnit {
    METERS,
    KILOMETERS,
}

internal sealed interface LightTargetResult {
    data class Computed(
        val sets: Int?,
        val goal: ExerciseGoal?,
        val hint: LightWeekHint? = null,
    ) : LightTargetResult

    data object PausedInvalidHeavy : LightTargetResult
}

internal data class ResolvedExerciseTarget(
    val sets: Int?,
    val goal: ExerciseGoal?,
)

internal fun resolveEffectiveLightTarget(
    type: ExerciseType,
    heavySets: Int?,
    heavyGoal: ExerciseGoal?,
    lightWeekRule: LightWeekRule,
    progressionEnabled: Boolean,
    lightManualOverride: Boolean,
    lightSets: Int?,
    lightGoal: ExerciseGoal?,
): ResolvedExerciseTarget {
    if (lightManualOverride) {
        return ResolvedExerciseTarget(sets = lightSets, goal = lightGoal)
    }
    if (lightSets != null || lightGoal != null) {
        return ResolvedExerciseTarget(sets = lightSets, goal = lightGoal)
    }
    return when (
        val result = calculateLightTarget(
            type = type,
            heavySets = heavySets,
            heavyGoal = heavyGoal,
            rule = lightWeekRule,
            progressionEnabled = progressionEnabled,
        )
    ) {
        is LightTargetResult.Computed -> ResolvedExerciseTarget(sets = result.sets, goal = result.goal)
        LightTargetResult.PausedInvalidHeavy -> ResolvedExerciseTarget(sets = heavySets, goal = heavyGoal)
    }
}

internal fun autoDistanceDisplayUnit(meters: Double): DistanceDisplayUnit =
    if (meters < 1000.0) DistanceDisplayUnit.METERS else DistanceDisplayUnit.KILOMETERS

internal fun formatAutoDistance(meters: Double): String = when (autoDistanceDisplayUnit(meters)) {
    DistanceDisplayUnit.METERS -> "${formatDecimal(meters)} м"
    DistanceDisplayUnit.KILOMETERS -> "${formatDecimal(meters / 1000.0)} км"
}

internal fun calculateLightTarget(
    type: ExerciseType,
    heavySets: Int?,
    heavyGoal: ExerciseGoal?,
    rule: LightWeekRule,
    progressionEnabled: Boolean,
    heavyValid: Boolean = true,
): LightTargetResult {
    if (!heavyValid) return LightTargetResult.PausedInvalidHeavy
    if (!progressionEnabled || rule == LightWeekRule.MANUAL) {
        return LightTargetResult.Computed(sets = heavySets, goal = heavyGoal, hint = null)
    }

    return when (rule) {
        LightWeekRule.MANUAL -> LightTargetResult.Computed(sets = heavySets, goal = heavyGoal, hint = null)
        LightWeekRule.FEWER_SETS -> calculateFewerSets(heavySets, heavyGoal)
        LightWeekRule.EASIER_SETS -> calculateEasierSets(type, heavySets, heavyGoal)
    }
}

internal fun calculateFewerSets(
    heavySets: Int?,
    heavyGoal: ExerciseGoal?,
): LightTargetResult.Computed = when {
    heavySets == null -> LightTargetResult.Computed(sets = null, goal = heavyGoal, hint = null)
    heavySets >= 2 -> LightTargetResult.Computed(sets = heavySets - 1, goal = heavyGoal, hint = null)
    else -> LightTargetResult.Computed(sets = 1, goal = heavyGoal, hint = LightWeekHint.EASIER_BY_FEEL)
}

internal fun calculateEasierSets(
    type: ExerciseType,
    heavySets: Int?,
    heavyGoal: ExerciseGoal?,
): LightTargetResult.Computed {
    if (heavyGoal == null) {
        return LightTargetResult.Computed(sets = heavySets, goal = null, hint = null)
    }
    return when (type) {
        ExerciseType.WEIGHT_AND_REPS -> {
            val reps = heavyGoal as? ExerciseGoal.Repetitions
                ?: return LightTargetResult.Computed(heavySets, heavyGoal, null)
            if (reps.repetitions >= 5) {
                LightTargetResult.Computed(
                    sets = heavySets,
                    goal = ExerciseGoal.Repetitions(
                        repetitions = reps.repetitions - 2,
                        maxRepetitions = reps.maxRepetitions?.let { it - 2 },
                    ),
                    hint = null,
                )
            } else {
                LightTargetResult.Computed(
                    sets = heavySets,
                    goal = reps,
                    hint = LightWeekHint.LOWER_WEIGHT_BY_FEEL,
                )
            }
        }

        ExerciseType.REPS -> {
            val reps = heavyGoal as? ExerciseGoal.Repetitions
                ?: return LightTargetResult.Computed(heavySets, heavyGoal, null)
            when {
                reps.repetitions >= 5 -> LightTargetResult.Computed(
                    sets = heavySets,
                    goal = ExerciseGoal.Repetitions(
                        repetitions = reps.repetitions - 2,
                        maxRepetitions = reps.maxRepetitions?.let { it - 2 },
                    ),
                    hint = null,
                )
                reps.repetitions >= 2 -> LightTargetResult.Computed(
                    sets = heavySets,
                    goal = ExerciseGoal.Repetitions(
                        repetitions = reps.repetitions - 1,
                        maxRepetitions = reps.maxRepetitions?.let { it - 1 },
                    ),
                    hint = null,
                )
                else -> LightTargetResult.Computed(
                    sets = heavySets,
                    goal = reps,
                    hint = LightWeekHint.EASIER_BY_FEEL,
                )
            }
        }

        ExerciseType.DURATION -> {
            val duration = heavyGoal as? ExerciseGoal.Duration
                ?: return LightTargetResult.Computed(heavySets, heavyGoal, null)
            if (duration.seconds <= 5) {
                LightTargetResult.Computed(
                    sets = heavySets,
                    goal = duration,
                    hint = LightWeekHint.EASIER_BY_FEEL,
                )
            } else {
                val rounded = (round(duration.seconds * 0.8 / 5.0) * 5.0).toInt()
                val adjusted = rounded.coerceAtMost(duration.seconds - 5).coerceAtLeast(5)
                LightTargetResult.Computed(
                    sets = heavySets,
                    goal = ExerciseGoal.Duration(adjusted),
                    hint = null,
                )
            }
        }

        ExerciseType.DISTANCE -> {
            val distance = heavyGoal as? ExerciseGoal.Distance
                ?: return LightTargetResult.Computed(heavySets, heavyGoal, null)
            if (distance.meters <= 1.0) {
                LightTargetResult.Computed(
                    sets = heavySets,
                    goal = ExerciseGoal.Distance(1.0),
                    hint = LightWeekHint.EASIER_BY_FEEL,
                )
            } else {
                val step = when {
                    distance.meters >= 1000.0 -> 100.0
                    distance.meters >= 100.0 -> 50.0
                    distance.meters >= 10.0 -> 5.0
                    else -> 1.0
                }
                var adjusted = round(distance.meters * 0.8 / step) * step
                if (adjusted >= distance.meters) {
                    val steppedDown = floor(distance.meters / step) * step
                    adjusted = if (steppedDown < distance.meters) steppedDown else steppedDown - step
                }
                adjusted = adjusted.coerceAtLeast(1.0)
                if (adjusted >= distance.meters) {
                    adjusted = (distance.meters - 1.0).coerceAtLeast(1.0)
                }
                LightTargetResult.Computed(
                    sets = heavySets,
                    goal = ExerciseGoal.Distance(adjusted),
                    hint = null,
                )
            }
        }
    }
}
