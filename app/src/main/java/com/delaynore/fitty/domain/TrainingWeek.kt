package com.delaynore.fitty.domain

internal enum class WeekVariant {
    REGULAR,
    HEAVY,
    LIGHT,
}

internal enum class TrainingWeekVariant {
    HEAVY,
    LIGHT,
}

internal fun TrainingWeekVariant.opposite(): TrainingWeekVariant = when (this) {
    TrainingWeekVariant.HEAVY -> TrainingWeekVariant.LIGHT
    TrainingWeekVariant.LIGHT -> TrainingWeekVariant.HEAVY
}

internal fun TrainingWeekVariant.toWeekVariant(): WeekVariant = when (this) {
    TrainingWeekVariant.HEAVY -> WeekVariant.HEAVY
    TrainingWeekVariant.LIGHT -> WeekVariant.LIGHT
}

internal fun WeekVariant.toTrainingWeekVariant(): TrainingWeekVariant? = when (this) {
    WeekVariant.REGULAR -> null
    WeekVariant.HEAVY -> TrainingWeekVariant.HEAVY
    WeekVariant.LIGHT -> TrainingWeekVariant.LIGHT
}

internal enum class TrainingWeekDayStatus {
    TODO,
    COMPLETED,
    SKIPPED,
}

internal data class TrainingWeekPassSnapshot(
    val variant: TrainingWeekVariant,
    val proposedVariant: TrainingWeekVariant,
    val dayStatuses: Map<Long, TrainingWeekDayStatus>,
    val lastResolvedDayId: Long? = null,
)

internal data class TrainingWeekTransition(
    val pass: TrainingWeekPass,
    val rolledOver: Boolean,
)

internal data class TrainingWeekUndoableTransition(
    val pass: TrainingWeekPass,
    val undoSnapshot: TrainingWeekPassSnapshot,
    val rolledOver: Boolean,
)

internal data class TrainingWeekPass(
    val variant: TrainingWeekVariant = TrainingWeekVariant.HEAVY,
    val proposedVariant: TrainingWeekVariant = TrainingWeekVariant.HEAVY,
    val dayStatuses: Map<Long, TrainingWeekDayStatus> = emptyMap(),
    val lastResolvedDayId: Long? = null,
) {
    fun statusOf(dayId: Long): TrainingWeekDayStatus = dayStatuses[dayId] ?: TrainingWeekDayStatus.TODO

    fun resolvedCount(dayIds: List<Long>): Int = dayIds.count { statusOf(it) != TrainingWeekDayStatus.TODO }

    fun todoCount(dayIds: List<Long>): Int = dayIds.count { statusOf(it) == TrainingWeekDayStatus.TODO }

    fun isLocked(dayIds: List<Long>, hasActiveWorkout: Boolean): Boolean =
        hasActiveWorkout || resolvedCount(dayIds) > 0

    fun toSnapshot(): TrainingWeekPassSnapshot = TrainingWeekPassSnapshot(
        variant = variant,
        proposedVariant = proposedVariant,
        dayStatuses = normalizedResolvedStatuses(),
        lastResolvedDayId = lastResolvedDayId,
    )

    fun selectVariant(
        newVariant: TrainingWeekVariant,
        dayIds: List<Long>,
        hasActiveWorkout: Boolean = false,
    ): TrainingWeekPass {
        if (isLocked(dayIds, hasActiveWorkout)) return this
        return copy(variant = newVariant)
    }

    fun completeDay(dayId: Long, dayIds: List<Long>): TrainingWeekTransition {
        if (dayId !in dayIds) return TrainingWeekTransition(pass = this, rolledOver = false)
        val normalized = normalizedResolvedStatuses()
        val updatedStatuses = normalized + (dayId to TrainingWeekDayStatus.COMPLETED)
        val updated = copy(
            dayStatuses = updatedStatuses,
            lastResolvedDayId = dayId,
        )
        return if (dayIds.isNotEmpty() && dayIds.all { updated.statusOf(it) != TrainingWeekDayStatus.TODO }) {
            TrainingWeekTransition(
                pass = freshPassProposing(variant.opposite()),
                rolledOver = true,
            )
        } else {
            TrainingWeekTransition(pass = updated, rolledOver = false)
        }
    }

    fun skipDay(
        dayId: Long,
        dayIds: List<Long>,
        hasActiveWorkout: Boolean = false,
    ): TrainingWeekUndoableTransition? {
        if (hasActiveWorkout || dayId !in dayIds || statusOf(dayId) != TrainingWeekDayStatus.TODO) {
            return null
        }
        val snapshot = toSnapshot()
        val updatedStatuses = normalizedResolvedStatuses() + (dayId to TrainingWeekDayStatus.SKIPPED)
        val updated = copy(
            dayStatuses = updatedStatuses,
            lastResolvedDayId = dayId,
        )
        return if (dayIds.isNotEmpty() && dayIds.all { updated.statusOf(it) != TrainingWeekDayStatus.TODO }) {
            TrainingWeekUndoableTransition(
                pass = freshPassProposing(variant.opposite()),
                undoSnapshot = snapshot,
                rolledOver = true,
            )
        } else {
            TrainingWeekUndoableTransition(
                pass = updated,
                undoSnapshot = snapshot,
                rolledOver = false,
            )
        }
    }

    fun restoreSkippedDay(
        dayId: Long,
        dayIds: List<Long>,
        hasActiveWorkout: Boolean = false,
    ): TrainingWeekPass {
        if (hasActiveWorkout || dayId !in dayIds || statusOf(dayId) != TrainingWeekDayStatus.SKIPPED) {
            return this
        }
        val updatedStatuses = normalizedResolvedStatuses() - dayId
        return copy(
            dayStatuses = updatedStatuses,
            lastResolvedDayId = lastResolvedDayId?.takeUnless { it == dayId },
        )
    }

    fun endEarly(
        dayIds: List<Long>,
        hasActiveWorkout: Boolean = false,
    ): TrainingWeekUndoableTransition? {
        if (hasActiveWorkout || resolvedCount(dayIds) == 0) return null
        return TrainingWeekUndoableTransition(
            pass = freshPassProposing(variant.opposite()),
            undoSnapshot = toSnapshot(),
            rolledOver = true,
        )
    }

    fun reconcileWithProgram(
        dayIds: List<Long>,
        alternatingWeeks: Boolean,
    ): TrainingWeekPass {
        if (!alternatingWeeks || dayIds.isEmpty()) return initial()
        val currentResolved = normalizedResolvedStatuses()
        val dayIdSet = dayIds.toSet()
        val surviving = currentResolved.filterKeys { it in dayIdSet }
        if (surviving.isEmpty()) {
            return if (currentResolved.isEmpty()) {
                copy(dayStatuses = emptyMap(), lastResolvedDayId = null)
            } else {
                freshPassProposing(proposedVariant)
            }
        }
        if (dayIds.all { it in surviving }) {
            return freshPassProposing(variant.opposite())
        }
        return copy(
            dayStatuses = surviving,
            lastResolvedDayId = lastResolvedDayId?.takeIf { it in surviving },
        )
    }

    private fun normalizedResolvedStatuses(): Map<Long, TrainingWeekDayStatus> =
        dayStatuses.filterValues { it != TrainingWeekDayStatus.TODO }

    companion object {
        fun initial(): TrainingWeekPass = freshPassProposing(TrainingWeekVariant.HEAVY)

        fun freshPassProposing(variant: TrainingWeekVariant): TrainingWeekPass = TrainingWeekPass(
            variant = variant,
            proposedVariant = variant,
            dayStatuses = emptyMap(),
            lastResolvedDayId = null,
        )
    }
}

internal fun restoreTrainingWeekPass(
    snapshot: TrainingWeekPassSnapshot,
    currentDayIds: List<Long>,
): TrainingWeekPass {
    val dayIdSet = currentDayIds.toSet()
    val surviving = snapshot.dayStatuses.filter { (dayId, status) ->
        dayId in dayIdSet && status != TrainingWeekDayStatus.TODO
    }
    return TrainingWeekPass(
        variant = snapshot.variant,
        proposedVariant = snapshot.proposedVariant,
        dayStatuses = surviving,
        lastResolvedDayId = snapshot.lastResolvedDayId?.takeIf { it in dayIdSet },
    )
}

internal fun suggestNextDayId(
    dayIds: List<Long>,
    pass: TrainingWeekPass,
    anchorDayId: Long? = pass.lastResolvedDayId,
): Long? {
    if (dayIds.isEmpty()) return null
    val anchorIndex = anchorDayId?.let { dayIds.indexOf(it) }?.takeIf { it >= 0 }
    val orderedCandidates = if (anchorIndex != null) {
        (1..dayIds.size).map { offset -> dayIds[(anchorIndex + offset) % dayIds.size] }
    } else {
        dayIds
    }
    return orderedCandidates.firstOrNull { pass.statusOf(it) == TrainingWeekDayStatus.TODO }
        ?: dayIds.first()
}

internal fun suggestNextDayAfter(
    dayIds: List<Long>,
    lastCompletedDayId: Long?,
): Long? {
    if (dayIds.isEmpty()) return null
    val index = lastCompletedDayId?.let { dayIds.indexOf(it) } ?: -1
    if (index < 0) return dayIds.first()
    return dayIds[(index + 1) % dayIds.size]
}
