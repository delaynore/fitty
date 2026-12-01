package com.delaynore.fitty.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerSignalPolicyTest {
    @Test
    fun normalModePreservesSelectedSoundAndVibrationForAllCombinations() {
        for (sound in TimerSound.entries) {
            for (vibration in listOf(false, true)) {
                val prefs = WorkoutPreferences(
                    timerSound = sound,
                    timerVibrationEnabled = vibration,
                )

                val effective = resolveEffectiveTimerSignal(prefs, SystemSoundMode.NORMAL)

                assertEquals("NORMAL sound for $sound/$vibration", sound, effective.sound)
                assertEquals("NORMAL vibrate for $sound/$vibration", vibration, effective.vibrate)
            }
        }
    }

    @Test
    fun vibrateModeAlwaysSuppressesSoundAndRespectsVibrationToggle() {
        for (sound in TimerSound.entries) {
            for (vibration in listOf(false, true)) {
                val prefs = WorkoutPreferences(
                    timerSound = sound,
                    timerVibrationEnabled = vibration,
                )

                val effective = resolveEffectiveTimerSignal(prefs, SystemSoundMode.VIBRATE)

                assertEquals("VIBRATE sound for $sound/$vibration", TimerSound.NONE, effective.sound)
                assertEquals("VIBRATE vibrate for $sound/$vibration", vibration, effective.vibrate)
            }
        }
    }

    @Test
    fun silentOrDndModeSuppressesBothSoundAndVibrationForAllCombinations() {
        for (sound in TimerSound.entries) {
            for (vibration in listOf(false, true)) {
                val prefs = WorkoutPreferences(
                    timerSound = sound,
                    timerVibrationEnabled = vibration,
                )

                val effective = resolveEffectiveTimerSignal(prefs, SystemSoundMode.SILENT_OR_DND)

                assertEquals("SILENT_OR_DND sound for $sound/$vibration", TimerSound.NONE, effective.sound)
                assertFalse("SILENT_OR_DND vibrate for $sound/$vibration", effective.vibrate)
            }
        }
    }

    @Test
    fun timerSoundEnumHasFiveBuiltInPresetsUnderOneSecondPlusNone() {
        assertEquals(
            listOf(
                TimerSound.SOFT_CHIME,
                TimerSound.DOUBLE_BEEP,
                TimerSound.GONG,
                TimerSound.CLICK,
                TimerSound.BRIGHT_CHORD,
                TimerSound.NONE,
            ),
            TimerSound.entries,
        )
        val builtIn = TimerSound.entries.filter { it != TimerSound.NONE }
        assertEquals(5, builtIn.size)
        for (sound in builtIn) {
            assertTrue("${sound.name} duration must be > 0", sound.durationMillis > 0)
            assertTrue("${sound.name} duration must be < 1000ms", sound.durationMillis < 1_000)
        }
        assertEquals(0, TimerSound.NONE.durationMillis)
    }
}
