package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.usesRepetitions

internal data class DayReplaceTargetState(
    val type: ExerciseType,
    val heavySets: Int?,
    val heavyGoal: ExerciseGoal?,
    val progressionEnabled: Boolean,
    val lightManualOverride: Boolean,
    val lightSets: Int?,
    val lightGoal: ExerciseGoal?,
    val lightHint: LightWeekHint? = null,
    val lightAutoPaused: Boolean = false,
)

internal data class DayReplaceTransferResult(
    val compatible: Boolean,
    val state: DayReplaceTargetState,
)

internal data class DayReplacePreview(
    val sourceType: ExerciseType,
    val sourceSummary: String?,
    val sourceHeavySets: Int?,
    val alternatingWeeks: Boolean,
    val lightWeekRule: LightWeekRule,
)

internal fun ExerciseType.isCompatibleForDayReplacement(other: ExerciseType): Boolean =
    this == other || (usesRepetitions && other.usesRepetitions)

internal fun ExerciseType.defaultProgressionEnabled(): Boolean = usesRepetitions

internal fun List<CatalogExercise>.dayReplacementCandidatesExcluding(
    currentCatalogExerciseId: String?,
): List<CatalogExercise> =
    if (currentCatalogExerciseId == null) this else filterNot { it.id == currentCatalogExerciseId }

internal fun transferDayReplaceTarget(
    current: DayReplaceTargetState,
    toType: ExerciseType,
    alternatingWeeks: Boolean,
    lightWeekRule: LightWeekRule,
    heavySetsValid: Boolean = true,
    heavyValid: Boolean = true,
): DayReplaceTransferResult {
    val compatible = current.type.isCompatibleForDayReplacement(toType)
    if (compatible) {
        val next = when {
            current.lightManualOverride -> current.copy(
                type = toType,
                lightHint = null,
                lightAutoPaused = false,
            )
            alternatingWeeks -> {
                when (
                    val light = calculateLightTarget(
                        type = toType,
                        heavySets = current.heavySets,
                        heavyGoal = current.heavyGoal,
                        rule = lightWeekRule,
                        progressionEnabled = current.progressionEnabled,
                        heavyValid = heavyValid,
                    )
                ) {
                    is LightTargetResult.Computed -> current.copy(
                        type = toType,
                        lightSets = light.sets,
                        lightGoal = light.goal,
                        lightHint = light.hint,
                        lightAutoPaused = false,
                    )
                    LightTargetResult.PausedInvalidHeavy -> current.copy(
                        type = toType,
                        lightHint = null,
                        lightAutoPaused = true,
                    )
                }
            }
            else -> current.copy(
                type = toType,
                lightSets = null,
                lightGoal = null,
                lightHint = null,
                lightAutoPaused = false,
            )
        }
        return DayReplaceTransferResult(compatible = true, state = next)
    }

    val nextProgression = toType.defaultProgressionEnabled()
    val next = when {
        !alternatingWeeks -> DayReplaceTargetState(
            type = toType,
            heavySets = current.heavySets,
            heavyGoal = null,
            progressionEnabled = nextProgression,
            lightManualOverride = false,
            lightSets = null,
            lightGoal = null,
            lightHint = null,
            lightAutoPaused = false,
        )
        lightWeekRule == LightWeekRule.MANUAL -> DayReplaceTargetState(
            type = toType,
            heavySets = current.heavySets,
            heavyGoal = null,
            progressionEnabled = nextProgression,
            lightManualOverride = current.lightManualOverride,
            lightSets = if (current.lightManualOverride) current.lightSets else current.heavySets,
            lightGoal = null,
            lightHint = null,
            lightAutoPaused = false,
        )
        else -> when (
            val light = calculateLightTarget(
                type = toType,
                heavySets = current.heavySets,
                heavyGoal = null,
                rule = lightWeekRule,
                progressionEnabled = nextProgression,
                heavyValid = heavySetsValid,
            )
        ) {
            is LightTargetResult.Computed -> DayReplaceTargetState(
                type = toType,
                heavySets = current.heavySets,
                heavyGoal = null,
                progressionEnabled = nextProgression,
                lightManualOverride = false,
                lightSets = light.sets,
                lightGoal = null,
                lightHint = light.hint,
                lightAutoPaused = false,
            )
            LightTargetResult.PausedInvalidHeavy -> DayReplaceTargetState(
                type = toType,
                heavySets = current.heavySets,
                heavyGoal = null,
                progressionEnabled = nextProgression,
                lightManualOverride = false,
                lightSets = null,
                lightGoal = null,
                lightHint = null,
                lightAutoPaused = true,
            )
        }
    }
    return DayReplaceTransferResult(compatible = false, state = next)
}
