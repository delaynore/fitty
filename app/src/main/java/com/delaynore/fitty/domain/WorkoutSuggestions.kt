package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession

internal fun resolveFirstSetSuggestions(
    current: WorkoutSession,
    completed: List<WorkoutSession>,
): Map<Long, SetResult> {
    if (completed.isEmpty()) return emptyMap()

    val sameDaySessions = completed.filter { past ->
        past.summary.dayName == current.summary.dayName &&
            (current.summary.programId == null ||
                past.summary.programId == current.summary.programId ||
                (past.summary.programId == null && past.summary.programName == current.summary.programName))
    }
    val otherDaySessions = completed.filterNot { it in sameDaySessions }

    fun findFirstSet(sessions: List<WorkoutSession>, target: WorkoutExercise): SetResult? {
        for (past in sessions) {
            val match = past.exercises.firstOrNull { candidate ->
                candidate.type == target.type &&
                    candidate.sets.isNotEmpty() &&
                    if (target.catalogExerciseId != null) {
                        candidate.catalogExerciseId == target.catalogExerciseId
                    } else {
                        candidate.name == target.name
                    }
            } ?: continue
            return match.sets.minByOrNull { it.position }?.result
        }
        return null
    }

    return buildMap {
        current.exercises.forEach { slot ->
            val result = findFirstSet(sameDaySessions, slot)
                ?: findFirstSet(otherDaySessions, slot)
            if (result != null) put(slot.id, result)
        }
    }
}
