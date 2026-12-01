package com.delaynore.fitty.domain

internal enum class SystemSoundMode {
    NORMAL,
    VIBRATE,
    SILENT_OR_DND,
}

internal data class EffectiveTimerSignal(
    val sound: TimerSound,
    val vibrate: Boolean,
)

internal fun resolveEffectiveTimerSignal(
    preferences: WorkoutPreferences,
    systemSoundMode: SystemSoundMode,
): EffectiveTimerSignal = when (systemSoundMode) {
    SystemSoundMode.NORMAL -> EffectiveTimerSignal(
        sound = preferences.timerSound,
        vibrate = preferences.timerVibrationEnabled,
    )
    SystemSoundMode.VIBRATE -> EffectiveTimerSignal(
        sound = TimerSound.NONE,
        vibrate = preferences.timerVibrationEnabled,
    )
    SystemSoundMode.SILENT_OR_DND -> EffectiveTimerSignal(
        sound = TimerSound.NONE,
        vibrate = false,
    )
}

internal interface TimerSignalPlayer {
    fun currentSystemSoundMode(): SystemSoundMode
    fun playTimerSignal(preferences: WorkoutPreferences)
    fun previewSound(sound: TimerSound)
    fun testVibration()
    fun stop()
}
