package com.delaynore.fitty.platform.workout

import com.delaynore.fitty.domain.TimerSound
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerSoundSynthesizerTest {
    @Test
    fun allFiveBuiltInPresetsSynthesizeNonSilentPcmUnderOneSecond() {
        val builtIn = TimerSound.entries.filter { it != TimerSound.NONE }
        assertEquals(5, builtIn.size)

        for (sound in builtIn) {
            val pcm = TimerSoundSynthesizer.synthesizePcm16(sound)
            val expectedSamples = (sound.durationMillis * TimerSoundSynthesizer.SAMPLE_RATE_HZ) / 1_000
            assertEquals("Sample count for $sound", expectedSamples, pcm.size)
            assertTrue("Duration for $sound must be < 1s", pcm.size < TimerSoundSynthesizer.SAMPLE_RATE_HZ)

            val peak = pcm.maxOf { abs(it.toInt()) }
            assertTrue("Preset $sound should have audible signal (peak=$peak)", peak > 1_000)
            assertTrue("Preset $sound should not clip (peak=$peak)", peak < Short.MAX_VALUE)

            val maxToneEndSec = TimerSoundSynthesizer.toneSpecsFor(sound).maxOf { it.startSeconds + it.durationSeconds }
            assertTrue(
                "Tones for $sound must fit within durationMillis (${sound.durationMillis}ms, end=${maxToneEndSec}s)",
                maxToneEndSec <= sound.durationMillis / 1_000.0,
            )
        }
    }

    @Test
    fun noneSoundSynthesizesEmptyPcm() {
        assertEquals(0, TimerSoundSynthesizer.synthesizePcm16(TimerSound.NONE).size)
    }

    @Test
    fun presetsMatchPrototypeToneCountsAndDurations() {
        assertEquals(2, TimerSoundSynthesizer.toneSpecsFor(TimerSound.SOFT_CHIME).size)
        assertEquals(650, TimerSound.SOFT_CHIME.durationMillis)

        assertEquals(2, TimerSoundSynthesizer.toneSpecsFor(TimerSound.DOUBLE_BEEP).size)
        assertEquals(520, TimerSound.DOUBLE_BEEP.durationMillis)

        assertEquals(3, TimerSoundSynthesizer.toneSpecsFor(TimerSound.GONG).size)
        assertEquals(880, TimerSound.GONG.durationMillis)

        assertEquals(2, TimerSoundSynthesizer.toneSpecsFor(TimerSound.CLICK).size)
        assertEquals(260, TimerSound.CLICK.durationMillis)

        assertEquals(3, TimerSoundSynthesizer.toneSpecsFor(TimerSound.BRIGHT_CHORD).size)
        assertEquals(680, TimerSound.BRIGHT_CHORD.durationMillis)
    }
}
