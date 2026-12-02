package com.delaynore.fitty.domain

internal data class SavedRestTimer(
    val workoutId: Long,
    val deadlineMillis: Long,
    val bootCount: Int,
    val totalDurationMillis: Long = WorkoutPreferences.DEFAULT_REST_SECONDS * 1_000L,
    val ownerExerciseId: Long? = null,
)

internal data class SavedSetTimer(
    val token: String,
    val workoutId: Long,
    val exerciseId: Long,
    val catalogExerciseId: String?,
    val position: Int,
    val startedAtMillis: Long,
    val goalAtMillis: Long?,
    val stoppedAtMillis: Long?,
    val bootCount: Int,
)

internal data class SavedSessionState(
    val workoutId: Long,
    val activeExerciseIndex: Int = 0,
    val durationTargets: Map<Long, Int?> = emptyMap(),
)

internal data class WorkoutTimersSnapshot(
    val restTimer: SavedRestTimer? = null,
    val setTimer: SavedSetTimer? = null,
    val sessionState: SavedSessionState? = null,
)

internal interface WorkoutTimerStore {
    fun read(): WorkoutTimersSnapshot
    fun save(snapshot: WorkoutTimersSnapshot)
}
