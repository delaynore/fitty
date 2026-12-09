package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.WorkoutExercise
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

internal const val SESSION_DURATION_STEP_SECONDS = 5
internal const val SESSION_DURATION_INITIAL_FROM_NONE_SECONDS = 15
internal const val SESSION_DURATION_MAX_SECONDS = 3_600
internal const val MIN_LOGGABLE_SET_TIMER_MILLIS = 1_000L

internal fun adjustSessionDurationTarget(currentSeconds: Int?, deltaSteps: Int): Int? {
    if (deltaSteps == 0) return currentSeconds
    if (currentSeconds == null) {
        return if (deltaSteps > 0) SESSION_DURATION_INITIAL_FROM_NONE_SECONDS else null
    }
    val next = currentSeconds + deltaSteps * SESSION_DURATION_STEP_SECONDS
    return if (next < SESSION_DURATION_STEP_SECONDS) null else next.coerceAtMost(SESSION_DURATION_MAX_SECONDS)
}

internal fun shouldDiscardAccidentalStop(elapsedMillis: Long): Boolean =
    elapsedMillis < MIN_LOGGABLE_SET_TIMER_MILLIS

internal fun formatMinSec(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    return "${safe / 60}:${(safe % 60).toString().padStart(2, '0')}"
}

internal fun formatTimerNotificationTitle(
    exerciseName: String,
    setNumber: Int,
    totalSets: Int?,
    maxChars: Int = 42,
): String {
    val suffix = if (totalSets != null && totalSets > 0) {
        " · подход $setNumber из $totalSets"
    } else {
        " · подход $setNumber"
    }
    val trimmed = exerciseName.trim()
    if (trimmed.length + suffix.length <= maxChars) return "$trimmed$suffix"
    val availableForName = (maxChars - suffix.length - 1).coerceAtLeast(1)
    return "${trimmed.take(availableForName).trimEnd()}…$suffix"
}

internal fun formatExerciseNotificationText(readout: ExerciseTimerReadout): String =
    if (readout.isOvertime) "Цель ✓ · ${readout.displayText}" else readout.displayText

internal fun formatRestNotificationText(remainingSeconds: Int): String =
    "Отдых · ${formatMinSec(remainingSeconds)}"

internal data class ExerciseTimerReadout(
    val displayText: String,
    val isOvertime: Boolean,
    val progress: Float,
    val elapsedSeconds: Int,
)

internal data class SetTimer(
    val token: String,
    val workoutId: Long,
    val exerciseId: Long,
    val catalogExerciseId: String?,
    val position: Int,
    val startedAtMillis: Long,
    val goalAtMillis: Long?,
    val stoppedAtMillis: Long? = null,
) {
    fun matches(exercise: WorkoutExercise): Boolean =
        exerciseId == exercise.id && catalogExerciseId == exercise.catalogExerciseId && exercise.type == ExerciseType.DURATION
    fun elapsedMillis(now: Long): Long = ((stoppedAtMillis ?: now) - startedAtMillis).coerceAtLeast(0L)

    fun readout(now: Long): ExerciseTimerReadout {
        val elapsed = elapsedMillis(now)
        val elapsedSec = (elapsed / 1_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val goal = goalAtMillis
        if (goal == null) {
            return ExerciseTimerReadout(
                displayText = formatMinSec(elapsedSec),
                isOvertime = false,
                progress = ((elapsed % 60_000L).toFloat() / 60_000f).coerceIn(0f, 1f),
                elapsedSeconds = elapsedSec,
            )
        }
        val effectiveNow = stoppedAtMillis ?: now
        val remaining = goal - effectiveNow
        val totalGoal = (goal - startedAtMillis).coerceAtLeast(1_000L)
        return if (remaining > 0L) {
            val remainingSec = ((remaining + 999L) / 1_000L).toInt()
            ExerciseTimerReadout(
                displayText = formatMinSec(remainingSec),
                isOvertime = false,
                progress = (elapsed.toFloat() / totalGoal.toFloat()).coerceIn(0f, 1f),
                elapsedSeconds = elapsedSec,
            )
        } else {
            val overtimeSec = ((-remaining) / 1_000L).toInt()
            ExerciseTimerReadout(
                displayText = if (overtimeSec == 0) "0:00" else "+${formatMinSec(overtimeSec)}",
                isOvertime = true,
                progress = 1f,
                elapsedSeconds = elapsedSec,
            )
        }
    }
}

internal fun SetTimer.saved(bootCount: Int) = SavedSetTimer(
    token, workoutId, exerciseId, catalogExerciseId, position, startedAtMillis, goalAtMillis, stoppedAtMillis, bootCount,
)

internal fun restoreSetTimer(state: SavedSetTimer?, workoutId: Long, bootCount: Int, now: Long): SetTimer? {
    if (state == null || bootCount < 0 || state.bootCount != bootCount ||
        state.workoutId != workoutId || state.startedAtMillis > now
    ) return null
    return SetTimer(
        token = state.token,
        workoutId = workoutId,
        exerciseId = state.exerciseId,
        catalogExerciseId = state.catalogExerciseId,
        position = state.position,
        startedAtMillis = state.startedAtMillis,
        goalAtMillis = state.goalAtMillis,
        stoppedAtMillis = state.stoppedAtMillis,
    )
}

internal data class SetTimerSignal(val token: String, val workoutId: Long, val deadlineMillis: Long)

internal data class LiveExerciseNotification(
    val token: String,
    val workoutId: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val setNumber: Int,
    val totalSets: Int?,
    val startedAtMillis: Long,
    val goalAtMillis: Long?,
)

internal data class LiveRestNotification(
    val workoutId: Long,
    val deadlineMillis: Long,
    val totalDurationMillis: Long = 90_000L,
    val exerciseName: String? = null,
    val setNumber: Int? = null,
    val totalSets: Int? = null,
)

internal interface SetTimerSignalScheduler {
    val failures: Flow<SetTimerSignal> get() = emptyFlow()
    fun schedule(token: String, workoutId: Long, deadlineMillis: Long): Boolean
    fun cancel(token: String)
    fun cancelWorkout(workoutId: Long)
    fun showExerciseNotification(info: LiveExerciseNotification): Boolean = true
    fun clearExerciseNotification(token: String) = Unit
    fun showRestNotification(info: LiveRestNotification): Boolean = true
    fun clearRestNotification(workoutId: Long) = Unit
}
