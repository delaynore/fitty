package com.delaynore.fitty.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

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

    override fun markAnniversaryShown(yearNumber: Int, anniversaryDate: LocalDate) {
        if (yearNumber <= 0) return
        val key = anniversaryShownKey(yearNumber, anniversaryDate)
        val current = state.value
        if (key in current.shownAnniversaryKeys) return
        state.value = current.copy(shownAnniversaryKeys = current.shownAnniversaryKeys + key)
    }
}
