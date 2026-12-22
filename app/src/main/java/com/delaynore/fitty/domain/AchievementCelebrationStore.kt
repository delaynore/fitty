package com.delaynore.fitty.domain

import kotlinx.coroutines.flow.StateFlow

/**
 * Minimal local markers for one-time achievement celebrations.
 *
 * Never caches computed records, streaks, or milestones — those are always recomputed dynamically
 * from workout history.
 */
internal data class AchievementCelebrationMarkers(
    /**
     * Latest completed workout timestamp that already existed on first launch after update,
     * or `0L` when initialized on an empty history. `null` means not initialized yet.
     */
    val historyCutoffMillis: Long? = null,
    /**
     * Full training years already shown to the lifter (used by Training anniversary, #379).
     */
    val shownAnniversaryYears: Set<Int> = emptySet(),
) {
    val isCutoffInitialized: Boolean
        get() = historyCutoffMillis != null

    fun isEligibleForCelebration(finishedAtMillis: Long?): Boolean {
        val cutoff = historyCutoffMillis ?: return false
        val finishedAt = finishedAtMillis ?: return false
        return finishedAt > cutoff
    }
}

internal interface AchievementCelebrationStore {
    val markers: StateFlow<AchievementCelebrationMarkers>

    /**
     * Records the pre-update history cutoff exactly once on first launch after update.
     * Subsequent calls are no-ops so later history edits or new workouts never move the cutoff.
     */
    fun ensureHistoryCutoffInitialized(existingLatestFinishedAtMillis: Long?)

    /**
     * Marks a training anniversary year as shown (reused by #379).
     */
    fun markAnniversaryShown(yearNumber: Int)
}
