package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary

internal data class VariantReferenceHint(
    val sourceName: String,
    val isFromBaseVariant: Boolean,
    val result: SetResult,
)

internal fun resolveFirstSetSuggestions(
    current: WorkoutSession,
    completed: List<WorkoutSession>,
): Map<Long, SetResult> {
    if (completed.isEmpty()) return emptyMap()

    val sameVariantSessions = completed
        .filter { past ->
            past.summary.finishedAtMillis != null &&
                !past.summary.isLightened &&
                past.summary.weekVariant == current.summary.weekVariant
        }
        .sortedWith(
            compareByDescending<WorkoutSession> { it.summary.finishedAtMillis ?: Long.MIN_VALUE }
                .thenByDescending { it.summary.id },
        )
    if (sameVariantSessions.isEmpty()) return emptyMap()

    val (sameDaySessions, otherDaySessions) = sameVariantSessions.partition { past ->
        matchesTrainingDay(current.summary, past.summary)
    }

    fun findFirstSet(sessions: List<WorkoutSession>, target: WorkoutExercise): SetResult? {
        val targetNormalizedName = target.normalizedNameForMatch()
        for (past in sessions) {
            val match = past.exercises.lastOrNull { candidate ->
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

internal fun resolveVariantReferenceHints(
    current: WorkoutSession,
    completed: List<WorkoutSession>,
): Map<Long, VariantReferenceHint> {
    if (completed.isEmpty() || current.exercises.isEmpty()) return emptyMap()

    val normalCompleted = completed
        .filter { past -> past.summary.finishedAtMillis != null && !past.summary.isLightened }
        .sortedWith(
            compareByDescending<WorkoutSession> { it.summary.finishedAtMillis ?: Long.MIN_VALUE }
                .thenByDescending { it.summary.id },
        )
    if (normalCompleted.isEmpty()) return emptyMap()

    val ownHistoryIds = resolveExercisesWithNormalHistory(current, normalCompleted)

    fun findReference(slot: WorkoutExercise, requireBase: Boolean): VariantReferenceHint? {
        val exerciseId = slot.catalogExerciseId ?: return null
        val targetVariantId = slot.effectiveVariantId()
        for (past in normalCompleted) {
            val match = past.exercises.lastOrNull { candidate ->
                candidate.isSnapshotCompatibleWith(slot) &&
                    candidate.sets.isNotEmpty() &&
                    candidate.catalogExerciseId == exerciseId &&
                    candidate.effectiveVariantId() != targetVariantId &&
                    (!requireBase || candidate.isBaseVariant())
            } ?: continue
            val firstResult = match.sets.minByOrNull { it.position }?.result ?: continue
            return VariantReferenceHint(
                sourceName = match.name,
                isFromBaseVariant = match.isBaseVariant(),
                result = firstResult,
            )
        }
        return null
    }

    return buildMap {
        current.exercises.forEach { slot ->
            if (slot.catalogExerciseId == null || slot.id in ownHistoryIds) return@forEach
            val hint = findReference(slot, requireBase = true)
                ?: findReference(slot, requireBase = false)
            if (hint != null) put(slot.id, hint)
        }
    }
}

internal fun WorkoutExercise.effectiveVariantId(): String? =
    resolveEffectiveVariantId(catalogExerciseId, catalogVariantId)

internal fun WorkoutExercise.isBaseVariant(): Boolean {
    val exerciseId = catalogExerciseId ?: return false
    return effectiveVariantId() == "$exerciseId:base"
}

internal fun WorkoutExercise.normalizedNameForMatch(): String? =
    if (catalogExerciseId == null) normalizeExerciseName(name) else null

internal fun WorkoutExercise.effectiveWeightRecordingMethod(): WeightRecordingMethod? =
    snapshot?.weightRecordingMethod
        ?: if (type == ExerciseType.WEIGHT_AND_REPS) WeightRecordingMethod.TOTAL_WEIGHT else null

internal fun WorkoutExercise.isSnapshotCompatibleWith(target: WorkoutExercise): Boolean =
    type == target.type &&
        effectiveWeightRecordingMethod() == target.effectiveWeightRecordingMethod() &&
        (snapshot?.isPerSideSet ?: false) == (target.snapshot?.isPerSideSet ?: false) &&
        (snapshot?.machineStartingResistanceMode ?: MachineStartingResistanceMode.FULL_WEIGHT) ==
            (target.snapshot?.machineStartingResistanceMode ?: MachineStartingResistanceMode.FULL_WEIGHT)

internal fun WorkoutExercise.matchesExerciseHistoryFor(
    target: WorkoutExercise,
    targetNormalizedName: String?,
): Boolean = isSnapshotCompatibleWith(target) &&
    sets.isNotEmpty() &&
    if (target.catalogExerciseId != null) {
        catalogExerciseId == target.catalogExerciseId &&
            effectiveVariantId() == target.effectiveVariantId()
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
