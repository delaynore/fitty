package com.delaynore.fitty.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class InMemoryAchievementCelebrationStore(
    initial: AchievementCelebrationMarkers = AchievementCelebrationMarkers(historyCutoffMillis = 0L),
) : AchievementCelebrationStore {
    private val state = MutableStateFlow(initial)
    override val markers: StateFlow<AchievementCelebrationMarkers> = state.asStateFlow()

    override fun ensureHistoryCutoffInitialized(existingLatestFinishedAtMillis: Long?) {
        val current = state.value
        if (current.isCutoffInitialized) return
        state.value = current.copy(
            historyCutoffMillis = (existingLatestFinishedAtMillis ?: 0L).coerceAtLeast(0L),
        )
    }

    override fun markAnniversaryShown(yearNumber: Int) {
        if (yearNumber <= 0) return
        val current = state.value
        if (yearNumber in current.shownAnniversaryYears) return
        state.value = current.copy(shownAnniversaryYears = current.shownAnniversaryYears + yearNumber)
    }
}
