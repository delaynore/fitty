package com.delaynore.fitty.domain

import kotlinx.coroutines.flow.StateFlow

internal enum class OneRmFormula {
    EPLEY,
    BRZYCKI,
    LOMBARDI,
}

internal enum class TimerSound {
    SOFT_CHIME,
    BEEP,
    SILENT,
}

internal data class WorkoutPreferences(
    val restDefaultSeconds: Int = DEFAULT_REST_SECONDS,
    val restAutoStart: Boolean = true,
    val oneRmFormula: OneRmFormula = OneRmFormula.EPLEY,
    val timerSound: TimerSound = TimerSound.SOFT_CHIME,
    val timerVibrationEnabled: Boolean = true,
    val readinessCheckInEnabled: Boolean = true,
    val loadPromptsEnabled: Boolean = true,
) {
    fun normalized(): WorkoutPreferences = copy(
        restDefaultSeconds = normalizeRestSeconds(restDefaultSeconds),
    )

    companion object {
        const val DEFAULT_REST_SECONDS = 120
        const val MIN_REST_SECONDS = 15
        const val MAX_REST_SECONDS = 600
        const val REST_STEP_SECONDS = 15

        fun normalizeRestSeconds(seconds: Int): Int {
            val clamped = seconds.coerceIn(MIN_REST_SECONDS, MAX_REST_SECONDS)
            return ((clamped + REST_STEP_SECONDS / 2) / REST_STEP_SECONDS) * REST_STEP_SECONDS
        }
    }
}

internal interface WorkoutPreferencesStore {
    val preferences: StateFlow<WorkoutPreferences>
    fun update(transform: (WorkoutPreferences) -> WorkoutPreferences)
}
