package com.delaynore.fitty.platform.achievements

import android.content.Context
import androidx.core.content.edit
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.domain.AchievementCelebrationMarkersStore
import com.delaynore.fitty.domain.AchievementCutoff
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class SharedPreferencesAchievementCelebrationMarkersStore(
    context: Context,
    databaseName: String,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : AchievementCelebrationMarkersStore {
    private val sharedPreferences = context.getSharedPreferences(fileName(databaseName), Context.MODE_PRIVATE)
    private val cutoffState = MutableStateFlow(readCutoff())
    private val shownAnniversaryState = MutableStateFlow(readShownAnniversaries())

    override val historyCutoff: StateFlow<AchievementCutoff?> = cutoffState.asStateFlow()
    override val shownAnniversaryYears: StateFlow<Set<Int>> = shownAnniversaryState.asStateFlow()

    override fun ensureHistoryCutoffInitialized(completed: List<WorkoutSession>) {
        if (sharedPreferences.getBoolean(KEY_CUTOFF_INITIALIZED, false)) return
        val maxSession = completed
            .asSequence()
            .filter { it.summary.finishedAtMillis != null }
            .maxWithOrNull(
                compareBy<WorkoutSession> { it.summary.finishedAtMillis!! }
                    .thenBy { it.summary.id },
            )
        val initializedAt = nowMillis()
        val cutoff = maxSession?.let {
            AchievementCutoff(
                finishedAtMillis = it.summary.finishedAtMillis!!,
                sessionId = it.summary.id,
                initializedAtMillis = initializedAt,
            )
        }
        sharedPreferences.edit {
            putBoolean(KEY_CUTOFF_INITIALIZED, true)
            putLong(KEY_CUTOFF_INITIALIZED_AT_MILLIS, initializedAt)
            if (cutoff != null) {
                putLong(KEY_CUTOFF_FINISHED_AT_MILLIS, cutoff.finishedAtMillis)
                putLong(KEY_CUTOFF_SESSION_ID, cutoff.sessionId)
            } else {
                remove(KEY_CUTOFF_FINISHED_AT_MILLIS)
                remove(KEY_CUTOFF_SESSION_ID)
            }
        }
        cutoffState.value = cutoff
    }

    override fun markAnniversaryShown(year: Int) {
        if (year <= 0) return
        val updated = shownAnniversaryState.value + year
        if (updated == shownAnniversaryState.value) return
        sharedPreferences.edit {
            putStringSet(KEY_SHOWN_ANNIVERSARIES, updated.mapTo(linkedSetOf()) { it.toString() })
        }
        shownAnniversaryState.value = updated
    }

    private fun readCutoff(): AchievementCutoff? {
        if (!sharedPreferences.getBoolean(KEY_CUTOFF_INITIALIZED, false)) return null
        if (!sharedPreferences.contains(KEY_CUTOFF_FINISHED_AT_MILLIS)) return null
        val finishedAt = runCatching {
            sharedPreferences.getLong(KEY_CUTOFF_FINISHED_AT_MILLIS, Long.MIN_VALUE)
        }.getOrDefault(Long.MIN_VALUE)
        if (finishedAt == Long.MIN_VALUE) return null
        val sessionId = runCatching {
            sharedPreferences.getLong(KEY_CUTOFF_SESSION_ID, Long.MIN_VALUE)
        }.getOrDefault(Long.MIN_VALUE)
        if (sessionId == Long.MIN_VALUE) return null
        val initializedAt = if (sharedPreferences.contains(KEY_CUTOFF_INITIALIZED_AT_MILLIS)) {
            runCatching {
                sharedPreferences.getLong(KEY_CUTOFF_INITIALIZED_AT_MILLIS, Long.MIN_VALUE)
            }.getOrDefault(Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }
        } else {
            null
        }
        return AchievementCutoff(
            finishedAtMillis = finishedAt,
            sessionId = sessionId,
            initializedAtMillis = initializedAt,
        )
    }

    private fun readShownAnniversaries(): Set<Int> =
        runCatching {
            sharedPreferences.getStringSet(KEY_SHOWN_ANNIVERSARIES, emptySet())
                ?.mapNotNull { it.toIntOrNull() }
                ?.filter { it > 0 }
                ?.toSet()
                .orEmpty()
        }.getOrDefault(emptySet())

    companion object {
        private const val KEY_CUTOFF_INITIALIZED = "history.cutoffInitialized"
        private const val KEY_CUTOFF_INITIALIZED_AT_MILLIS = "history.cutoffInitializedAtMillis"
        private const val KEY_CUTOFF_FINISHED_AT_MILLIS = "history.cutoffFinishedAtMillis"
        private const val KEY_CUTOFF_SESSION_ID = "history.cutoffSessionId"
        private const val KEY_SHOWN_ANNIVERSARIES = "anniversary.shownYears"

        private fun fileName(databaseName: String) = "$databaseName.achievements"

        fun clear(context: Context, databaseName: String) =
            context.deleteSharedPreferences(fileName(databaseName))
    }
}
