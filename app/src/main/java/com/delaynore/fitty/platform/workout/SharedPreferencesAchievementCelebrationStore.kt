package com.delaynore.fitty.platform.workout

import android.content.Context
import com.delaynore.fitty.domain.AchievementCelebrationMarkers
import com.delaynore.fitty.domain.AchievementCelebrationStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class SharedPreferencesAchievementCelebrationStore(
    context: Context,
    databaseName: String,
) : AchievementCelebrationStore {
    private val sharedPreferences = context.getSharedPreferences(fileName(databaseName), Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())

    override val markers: StateFlow<AchievementCelebrationMarkers> = state.asStateFlow()

    override fun ensureHistoryCutoffInitialized(existingLatestFinishedAtMillis: Long?) {
        val current = state.value
        if (current.isCutoffInitialized) return
        val cutoff = (existingLatestFinishedAtMillis ?: 0L).coerceAtLeast(0L)
        sharedPreferences.edit()
            .putLong(KEY_HISTORY_CUTOFF_MILLIS, cutoff)
            .apply()
        state.value = current.copy(historyCutoffMillis = cutoff)
    }

    override fun markAnniversaryShown(yearNumber: Int) {
        if (yearNumber <= 0) return
        val current = state.value
        if (yearNumber in current.shownAnniversaryYears) return
        val updatedYears = current.shownAnniversaryYears + yearNumber
        sharedPreferences.edit()
            .putStringSet(KEY_SHOWN_ANNIVERSARY_YEARS, updatedYears.map(Int::toString).toSet())
            .apply()
        state.value = current.copy(shownAnniversaryYears = updatedYears)
    }

    private fun read(): AchievementCelebrationMarkers {
        val cutoff = runCatching {
            if (sharedPreferences.contains(KEY_HISTORY_CUTOFF_MILLIS)) {
                sharedPreferences.getLong(KEY_HISTORY_CUTOFF_MILLIS, 0L).coerceAtLeast(0L)
            } else {
                null
            }
        }.getOrNull()

        val shownYears = runCatching {
            sharedPreferences.getStringSet(KEY_SHOWN_ANNIVERSARY_YEARS, emptySet())
                .orEmpty()
                .mapNotNull { it.toIntOrNull()?.takeIf { year -> year > 0 } }
                .toSet()
        }.getOrDefault(emptySet())

        return AchievementCelebrationMarkers(
            historyCutoffMillis = cutoff,
            shownAnniversaryYears = shownYears,
        )
    }

    companion object {
        private const val KEY_HISTORY_CUTOFF_MILLIS = "history.cutoffMillis"
        private const val KEY_SHOWN_ANNIVERSARY_YEARS = "anniversary.shownYears"

        private fun fileName(databaseName: String) = "$databaseName.achievements"

        fun clear(context: Context, databaseName: String) =
            context.deleteSharedPreferences(fileName(databaseName))
    }
}
