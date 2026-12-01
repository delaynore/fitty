package com.delaynore.fitty.domain

internal class FakeTimerSignalPlayer(
    var systemSoundMode: SystemSoundMode = SystemSoundMode.NORMAL,
) : TimerSignalPlayer {
    val playedSignals = mutableListOf<WorkoutPreferences>()
    val previewedSounds = mutableListOf<TimerSound>()
    var testVibrationCount = 0
        private set
    var stopCount = 0
        private set

    override fun currentSystemSoundMode(): SystemSoundMode = systemSoundMode

    override fun playTimerSignal(preferences: WorkoutPreferences) {
        playedSignals += preferences
    }

    override fun previewSound(sound: TimerSound) {
        previewedSounds += sound
    }

    override fun testVibration() {
        testVibrationCount += 1
    }

    override fun stop() {
        stopCount += 1
    }
}
