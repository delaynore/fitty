package com.delaynore.fitty.platform.workout

import com.delaynore.fitty.domain.TimerSound
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

internal object TimerSoundSynthesizer {
    const val SAMPLE_RATE_HZ = 44_100
    private const val ATTACK_SECONDS = 0.012
    private const val MIN_GAIN = 0.0001
    private const val MASTER_GAIN = 3.0

    internal enum class Waveform {
        SINE,
        TRIANGLE,
    }

    internal data class ToneSpec(
        val startFreqHz: Double,
        val startSeconds: Double,
        val durationSeconds: Double,
        val waveform: Waveform,
        val peak: Double,
        val endFreqHz: Double? = null,
    )

    internal fun toneSpecsFor(sound: TimerSound): List<ToneSpec> = when (sound) {
        TimerSound.SOFT_CHIME -> listOf(
            ToneSpec(880.0, 0.0, 0.52, Waveform.SINE, 0.14),
            ToneSpec(1318.5, 0.04, 0.48, Waveform.SINE, 0.07),
        )
        TimerSound.DOUBLE_BEEP -> listOf(
            ToneSpec(960.0, 0.0, 0.14, Waveform.TRIANGLE, 0.13),
            ToneSpec(1180.0, 0.19, 0.18, Waveform.TRIANGLE, 0.14),
        )
        TimerSound.GONG -> listOf(
            ToneSpec(220.0, 0.0, 0.82, Waveform.SINE, 0.18, endFreqHz = 212.0),
            ToneSpec(440.0, 0.0, 0.56, Waveform.TRIANGLE, 0.06, endFreqHz = 430.0),
            ToneSpec(659.0, 0.0, 0.35, Waveform.SINE, 0.03),
        )
        TimerSound.CLICK -> listOf(
            ToneSpec(1600.0, 0.0, 0.055, Waveform.TRIANGLE, 0.16, endFreqHz = 420.0),
            ToneSpec(900.0, 0.06, 0.06, Waveform.SINE, 0.09, endFreqHz = 320.0),
        )
        TimerSound.BRIGHT_CHORD -> listOf(
            ToneSpec(587.3, 0.0, 0.42, Waveform.SINE, 0.10),
            ToneSpec(740.0, 0.07, 0.44, Waveform.SINE, 0.10),
            ToneSpec(880.0, 0.14, 0.48, Waveform.SINE, 0.11),
        )
        TimerSound.NONE -> emptyList()
    }

    fun synthesizePcm16(sound: TimerSound): ShortArray {
        val totalSamples = (sound.durationMillis * SAMPLE_RATE_HZ) / 1_000
        if (totalSamples <= 0) return ShortArray(0)
        val specs = toneSpecsFor(sound)
        if (specs.isEmpty()) return ShortArray(0)

        val mix = DoubleArray(totalSamples)
        for (spec in specs) {
            renderTone(mix, spec)
        }

        return ShortArray(totalSamples) { index ->
            val scaled = (mix[index] * MASTER_GAIN).coerceIn(-1.0, 1.0)
            (scaled * Short.MAX_VALUE).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun renderTone(mix: DoubleArray, spec: ToneSpec) {
        val startSample = (spec.startSeconds * SAMPLE_RATE_HZ).roundToInt().coerceAtLeast(0)
        val durationSamples = (spec.durationSeconds * SAMPLE_RATE_HZ).roundToInt().coerceAtLeast(1)
        val endSample = (startSample + durationSamples).coerceAtMost(mix.size)
        val attackSamples = (ATTACK_SECONDS * SAMPLE_RATE_HZ).roundToInt().coerceAtLeast(1)
        val decaySamples = (durationSamples - attackSamples).coerceAtLeast(1)
        val freqRatio = if (spec.endFreqHz != null) spec.endFreqHz / spec.startFreqHz else 1.0

        var phase = 0.0
        for (sample in startSample until endSample) {
            val local = sample - startSample
            val progress = local.toDouble() / durationSamples.toDouble()
            val freq = if (spec.endFreqHz != null) {
                spec.startFreqHz * freqRatio.pow(progress)
            } else {
                spec.startFreqHz
            }
            val env = if (local < attackSamples) {
                MIN_GAIN + (spec.peak - MIN_GAIN) * (local.toDouble() / attackSamples.toDouble())
            } else {
                val decayProgress = ((local - attackSamples).toDouble() / decaySamples.toDouble()).coerceIn(0.0, 1.0)
                spec.peak * (MIN_GAIN / spec.peak).pow(decayProgress)
            }
            val wave = when (spec.waveform) {
                Waveform.SINE -> sin(2.0 * PI * phase)
                Waveform.TRIANGLE -> 4.0 * abs(phase - floor(phase + 0.5)) - 1.0
            }
            mix[sample] += wave * env
            phase += freq / SAMPLE_RATE_HZ
            if (phase >= 1.0) phase -= floor(phase)
        }
    }
}
