package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.WorkoutSession
import kotlinx.coroutines.flow.StateFlow

internal data class AchievementCutoff(
    val finishedAtMillis: Long,
    val sessionId: Long,
    val initializedAtMillis: Long? = null,
)

internal fun isSessionAfterCutoff(
    finishedAtMillis: Long?,
    sessionId: Long,
    cutoff: AchievementCutoff?,
): Boolean {
    if (finishedAtMillis == null) return false
    if (cutoff == null) return true
    return finishedAtMillis > cutoff.finishedAtMillis ||
        (finishedAtMillis == cutoff.finishedAtMillis && sessionId > cutoff.sessionId)
}

internal interface AchievementCelebrationMarkersStore {
    val historyCutoff: StateFlow<AchievementCutoff?>
    val shownAnniversaryYears: StateFlow<Set<Int>>

    fun ensureHistoryCutoffInitialized(completed: List<WorkoutSession>)

    fun markAnniversaryShown(year: Int)

    fun isSessionAfterCutoff(session: WorkoutSession): Boolean =
        isSessionAfterCutoff(
            finishedAtMillis = session.summary.finishedAtMillis,
            sessionId = session.summary.id,
            cutoff = historyCutoff.value,
        )
}
