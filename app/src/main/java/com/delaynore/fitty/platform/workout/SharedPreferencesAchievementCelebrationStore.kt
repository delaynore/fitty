package com.delaynore.fitty.platform.workout

import android.content.Context
import com.delaynore.fitty.domain.AchievementCelebrationMarkers
import com.delaynore.fitty.domain.AchievementCelebrationStore
import com.delaynore.fitty.domain.anniversaryShownKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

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

    override fun markAnniversaryShown(yearNumber: Int, anniversaryDate: LocalDate) {
        if (yearNumber <= 0) return
        val key = anniversaryShownKey(yearNumber, anniversaryDate)
        val current = state.value
        if (key in current.shownAnniversaryKeys) return
        val updatedKeys = current.shownAnniversaryKeys + key
        sharedPreferences.edit()
            .putStringSet(KEY_SHOWN_ANNIVERSARY_KEYS, updatedKeys)
            .apply()
        state.value = current.copy(shownAnniversaryKeys = updatedKeys)
    }

    private fun read(): AchievementCelebrationMarkers {
        val cutoff = runCatching {
            if (sharedPreferences.contains(KEY_HISTORY_CUTOFF_MILLIS)) {
                sharedPreferences.getLong(KEY_HISTORY_CUTOFF_MILLIS, 0L).coerceAtLeast(0L)
            } else {
                null
            }
        }.getOrNull()

        val shownKeys = runCatching {
            sharedPreferences.getStringSet(KEY_SHOWN_ANNIVERSARY_KEYS, emptySet())
                .orEmpty()
                .mapNotNull(::parseValidAnniversaryKey)
                .toSet()
        }.getOrDefault(emptySet())

        return AchievementCelebrationMarkers(
            historyCutoffMillis = cutoff,
            shownAnniversaryKeys = shownKeys,
        )
    }

    private fun parseValidAnniversaryKey(raw: String): String? {
        val separatorIndex = raw.indexOf(':')
        if (separatorIndex <= 0 || separatorIndex >= raw.lastIndex) return null
        val year = raw.substring(0, separatorIndex).toIntOrNull()?.takeIf { it > 0 } ?: return null
        val date = runCatching { LocalDate.parse(raw.substring(separatorIndex + 1)) }.getOrNull()
            ?: return null
        return anniversaryShownKey(year, date)
    }

    companion object {
        private const val KEY_HISTORY_CUTOFF_MILLIS = "history.cutoffMillis"
        private const val KEY_SHOWN_ANNIVERSARY_KEYS = "anniversary.shownKeys"

        private fun fileName(databaseName: String) = "$databaseName.achievements"

        fun clear(context: Context, databaseName: String) =
            context.deleteSharedPreferences(fileName(databaseName))
    }
}
