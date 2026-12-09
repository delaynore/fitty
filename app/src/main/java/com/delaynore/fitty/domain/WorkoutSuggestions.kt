package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary

internal fun resolveFirstSetSuggestions(
    current: WorkoutSession,
    completed: List<WorkoutSession>,
): Map<Long, SetResult> {
    if (completed.isEmpty()) return emptyMap()

    val sameVariantSessions = completed.filter { past ->
        past.summary.finishedAtMillis != null &&
            !past.summary.isLightened &&
            past.summary.weekVariant == current.summary.weekVariant
    }
    if (sameVariantSessions.isEmpty()) return emptyMap()

    val (sameDaySessions, otherDaySessions) = sameVariantSessions.partition { past ->
        matchesTrainingDay(current.summary, past.summary)
    }

    fun findFirstSet(sessions: List<WorkoutSession>, target: WorkoutExercise): SetResult? {
        val targetNormalizedName = target.normalizedNameForMatch()
        for (past in sessions) {
            val match = past.exercises.firstOrNull { candidate ->
                candidate.matchesExerciseHistoryFor(target, targetNormalizedName)
            } ?: continue
            return match.sets.minByOrNull { it.position }?.result
        }
        return null
    }

    val allowOtherDaysByDefault = current.summary.weekVariant == WeekVariant.REGULAR
    return buildMap {
        current.exercises.forEach { slot ->
            val allowOtherDays = allowOtherDaysByDefault || slot.originalExercise != null
            val result = findFirstSet(sameDaySessions, slot)
                ?: if (allowOtherDays) findFirstSet(otherDaySessions, slot) else null
            if (result != null) put(slot.id, result)
        }
    }
}

internal fun resolveExercisesWithNormalHistory(
    current: WorkoutSession,
    completed: List<WorkoutSession>,
): Set<Long> {
    if (completed.isEmpty() || current.exercises.isEmpty()) return emptySet()

    val normalCompleted = completed.filter { past ->
        past.summary.finishedAtMillis != null && !past.summary.isLightened
    }
    if (normalCompleted.isEmpty()) return emptySet()

    return buildSet {
        current.exercises.forEach { slot ->
            val targetNormalizedName = slot.normalizedNameForMatch()
            val hasHistory = normalCompleted.any { past ->
                past.exercises.any { candidate ->
                    candidate.matchesExerciseHistoryFor(slot, targetNormalizedName)
                }
            }
            if (hasHistory) add(slot.id)
        }
    }
}

internal fun WorkoutExercise.normalizedNameForMatch(): String? =
    if (catalogExerciseId == null) normalizeExerciseName(name) else null

internal fun WorkoutExercise.matchesExerciseHistoryFor(
    target: WorkoutExercise,
    targetNormalizedName: String?,
): Boolean = type == target.type &&
    sets.isNotEmpty() &&
    if (target.catalogExerciseId != null) {
        catalogExerciseId == target.catalogExerciseId
    } else {
        normalizeExerciseName(name) == targetNormalizedName
    }

internal fun matchesTrainingDay(current: WorkoutSummary, past: WorkoutSummary): Boolean {
    val currentDayId = current.trainingDayId
    val pastDayId = past.trainingDayId
    if (currentDayId != null && pastDayId != null) return pastDayId == currentDayId
    if (current.weekVariant != WeekVariant.REGULAR && (currentDayId != null || pastDayId != null)) {
        return false
    }
    return past.dayName == current.dayName &&
        (current.programId == null ||
            past.programId == current.programId ||
            (past.programId == null && past.programName == current.programName))
}
