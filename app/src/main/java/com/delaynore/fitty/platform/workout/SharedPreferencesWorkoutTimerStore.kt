package com.delaynore.fitty.platform.workout

import android.content.Context
import com.delaynore.fitty.domain.SavedRestTimer
import com.delaynore.fitty.domain.SavedSessionState
import com.delaynore.fitty.domain.SavedSetTimer
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.domain.WorkoutTimerStore
import com.delaynore.fitty.domain.WorkoutTimersSnapshot

internal class SharedPreferencesWorkoutTimerStore(context: Context, databaseName: String) : WorkoutTimerStore {
    private val preferences = context.getSharedPreferences(fileName(databaseName), Context.MODE_PRIVATE)

    override fun read() = WorkoutTimersSnapshot(readRestTimer(), readSetTimer(), readSessionState())

    override fun save(snapshot: WorkoutTimersSnapshot) {
        preferences.edit().clear().apply {
            snapshot.restTimer?.let {
                putLong("rest.workoutId", it.workoutId)
                putLong("rest.deadline", it.deadlineMillis)
                putInt("rest.boot", it.bootCount)
                putLong("rest.totalDuration", it.totalDurationMillis)
                it.ownerExerciseId?.let { owner -> putLong("rest.ownerExerciseId", owner) }
            }
            snapshot.setTimer?.let {
                putString("set.token", it.token)
                putLong("set.workoutId", it.workoutId)
                putLong("set.exerciseId", it.exerciseId)
                putString("set.catalogExerciseId", it.catalogExerciseId)
                putInt("set.position", it.position)
                putLong("set.startedAt", it.startedAtMillis)
                it.goalAtMillis?.let { value -> putLong("set.goalAt", value) }
                it.stoppedAtMillis?.let { value -> putLong("set.stoppedAt", value) }
                putInt("set.boot", it.bootCount)
            }
            snapshot.sessionState?.let {
                putLong("session.workoutId", it.workoutId)
                putInt("session.activeExerciseIndex", it.activeExerciseIndex)
                if (it.durationTargets.isNotEmpty()) {
                    val encoded = it.durationTargets.entries.joinToString(",") { (exerciseId, seconds) ->
                        "$exerciseId:${seconds ?: "none"}"
                    }
                    putString("session.durationTargets", encoded)
                }
            }
        }.apply()
    }

    private fun readRestTimer(): SavedRestTimer? = runCatching {
        if (!preferences.contains("rest.workoutId") || !preferences.contains("rest.deadline") ||
            !preferences.contains("rest.boot")
        ) return null
        val defaultDuration = WorkoutPreferences.DEFAULT_REST_SECONDS * 1_000L
        SavedRestTimer(
            workoutId = preferences.getLong("rest.workoutId", 0),
            deadlineMillis = preferences.getLong("rest.deadline", 0),
            bootCount = preferences.getInt("rest.boot", -1),
            totalDurationMillis = preferences.getLong("rest.totalDuration", defaultDuration)
                .takeIf { it > 0L } ?: defaultDuration,
            ownerExerciseId = preferences.getLong("rest.ownerExerciseId", -1L)
                .takeIf { preferences.contains("rest.ownerExerciseId") },
        )
    }.getOrNull()

    private fun readSetTimer(): SavedSetTimer? = runCatching {
        if (!preferences.contains("set.token") || !preferences.contains("set.workoutId") ||
            !preferences.contains("set.exerciseId") || !preferences.contains("set.position") ||
            !preferences.contains("set.startedAt") || !preferences.contains("set.boot")
        ) return null
        SavedSetTimer(
            preferences.getString("set.token", null) ?: return null,
            preferences.getLong("set.workoutId", 0),
            preferences.getLong("set.exerciseId", 0),
            preferences.getString("set.catalogExerciseId", null),
            preferences.getInt("set.position", 0),
            preferences.getLong("set.startedAt", 0),
            preferences.getLong("set.goalAt", -1).takeIf { preferences.contains("set.goalAt") },
            preferences.getLong("set.stoppedAt", -1).takeIf { preferences.contains("set.stoppedAt") },
            preferences.getInt("set.boot", -1),
        )
    }.getOrNull()

    private fun readSessionState(): SavedSessionState? = runCatching {
        if (!preferences.contains("session.workoutId")) return null
        val workoutId = preferences.getLong("session.workoutId", 0)
        val activeExerciseIndex = preferences.getInt("session.activeExerciseIndex", 0).coerceAtLeast(0)
        val targets = mutableMapOf<Long, Int?>()
        val rawTargets = preferences.getString("session.durationTargets", null)
        if (!rawTargets.isNullOrBlank()) {
            rawTargets.split(",").forEach { entry ->
                val parts = entry.split(":")
                if (parts.size == 2) {
                    val exerciseId = parts[0].toLongOrNull() ?: return@forEach
                    val target = if (parts[1] == "none") null else parts[1].toIntOrNull()?.takeIf { it > 0 } ?: return@forEach
                    targets[exerciseId] = target
                }
            }
        }
        SavedSessionState(
            workoutId = workoutId,
            activeExerciseIndex = activeExerciseIndex,
            durationTargets = targets,
        )
    }.getOrNull()

    companion object {
        private fun fileName(databaseName: String) = "$databaseName.timers"
        fun clear(context: Context, databaseName: String) = context.deleteSharedPreferences(fileName(databaseName))
    }
}
