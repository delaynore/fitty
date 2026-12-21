package com.delaynore.fitty.domain

import kotlinx.coroutines.flow.StateFlow

internal enum class TimerSound(val durationMillis: Int) {
    SOFT_CHIME(650),
    DOUBLE_BEEP(520),
    GONG(880),
    CLICK(260),
    BRIGHT_CHORD(680),
    NONE(0),
}

internal enum class HistoryViewMode {
    CALENDAR,
    LIST,
}

internal data class WorkoutPreferences(
    val restDefaultSeconds: Int = DEFAULT_REST_SECONDS,
    val restAutoStart: Boolean = true,
    val oneRmFormula: OneRmFormula = OneRmFormula.EPLEY,
    val timerSound: TimerSound = TimerSound.SOFT_CHIME,
    val timerVibrationEnabled: Boolean = true,
    val readinessCheckInEnabled: Boolean = true,
    val loadPromptsEnabled: Boolean = true,
    val celebrateAchievementsEnabled: Boolean = true,
    val durationManualMode: Boolean = false,
    val historyViewMode: HistoryViewMode = HistoryViewMode.CALENDAR,
    val chartPeriodSelection: ChartPeriodSelection = ChartPeriodSelection(),
) {
    fun normalized(): WorkoutPreferences = copy(
        restDefaultSeconds = normalizeRestSeconds(restDefaultSeconds),
        chartPeriodSelection = chartPeriodSelection.normalized(),
    )

    companion object {
        const val DEFAULT_REST_SECONDS = 120
        const val MIN_REST_SECONDS = 15
        const val MAX_REST_SECONDS = 600
        const val REST_STEP_SECONDS = 15
        val REST_PRESET_SECONDS: List<Int> = listOf(60, 90, 120, 180)

        fun normalizeRestSeconds(seconds: Int): Int {
            val clamped = seconds.coerceIn(MIN_REST_SECONDS, MAX_REST_SECONDS)
            return ((clamped + REST_STEP_SECONDS / 2) / REST_STEP_SECONDS) * REST_STEP_SECONDS
        }

        fun stepRestSeconds(currentSeconds: Int, deltaSteps: Int): Int =
            normalizeRestSeconds(normalizeRestSeconds(currentSeconds) + deltaSteps * REST_STEP_SECONDS)

        fun canDecrementRestSeconds(seconds: Int): Boolean =
            normalizeRestSeconds(seconds) > MIN_REST_SECONDS

        fun canIncrementRestSeconds(seconds: Int): Boolean =
            normalizeRestSeconds(seconds) < MAX_REST_SECONDS
    }
}

internal interface WorkoutPreferencesStore {
    val preferences: StateFlow<WorkoutPreferences>
    fun update(transform: (WorkoutPreferences) -> WorkoutPreferences)
}
