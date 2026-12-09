package com.delaynore.fitty.platform.workout

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.delaynore.fitty.domain.SystemSoundMode
import com.delaynore.fitty.domain.TimerSignalPlayer
import com.delaynore.fitty.domain.TimerSound
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.domain.resolveEffectiveTimerSignal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class AndroidTimerSignalPlayer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val trackFactory: (AudioAttributes, ShortArray) -> ActiveAudioTrack? = ::createStaticAudioTrack,
) : TimerSignalPlayer {

    internal interface ActiveAudioTrack {
        fun play()
        fun stopAndRelease()
    }

    private val audioManager: AudioManager?
        get() = context.getSystemService(AudioManager::class.java)

    private val notificationManager: NotificationManager?
        get() = context.getSystemService(NotificationManager::class.java)

    private var activeTrack: ActiveAudioTrack? = null
    private var activeFocusRequest: AudioFocusRequest? = null
    private var releaseJob: Job? = null

    override fun currentSystemSoundMode(): SystemSoundMode {
        val filter = notificationManager?.currentInterruptionFilter
            ?: NotificationManager.INTERRUPTION_FILTER_ALL
        if (filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        ) {
            return SystemSoundMode.SILENT_OR_DND
        }
        return when (audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL) {
            AudioManager.RINGER_MODE_SILENT -> SystemSoundMode.SILENT_OR_DND
            AudioManager.RINGER_MODE_VIBRATE -> SystemSoundMode.VIBRATE
            else -> SystemSoundMode.NORMAL
        }
    }

    override fun playTimerSignal(preferences: WorkoutPreferences) {
        val effective = resolveEffectiveTimerSignal(preferences, currentSystemSoundMode())
        if (effective.vibrate) {
            vibrate(SIGNAL_VIBRATION_MS)
        }
        if (effective.sound != TimerSound.NONE) {
            playSoundInternal(effective.sound)
        }
    }

    override fun previewSound(sound: TimerSound) {
        stop()
        if (sound == TimerSound.NONE) return
        playSoundInternal(sound)
    }

    override fun testVibration() {
        vibrate(TEST_VIBRATION_MS)
    }

    override fun stop() {
        releaseJob?.cancel()
        releaseJob = null
        releaseActiveAudio()
    }

    private fun playSoundInternal(sound: TimerSound) {
        stop()
        val pcm = TimerSoundSynthesizer.synthesizePcm16(sound)
        if (pcm.isEmpty()) return

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { /* short transient cue */ }
            .build()

        val manager = audioManager
        if (manager != null) {
            try {
                manager.requestAudioFocus(focusRequest)
                activeFocusRequest = focusRequest
            } catch (failure: RuntimeException) {
                Log.w(TAG, "Unable to request audio focus for timer signal", failure)
            }
        }

        val track = try {
            trackFactory(attributes, pcm)
        } catch (failure: RuntimeException) {
            Log.w(TAG, "Unable to create AudioTrack for timer signal", failure)
            null
        }

        if (track == null) {
            releaseActiveAudio()
            return
        }

        activeTrack = track
        try {
            track.play()
        } catch (failure: RuntimeException) {
            Log.w(TAG, "Unable to start AudioTrack for timer signal", failure)
            releaseActiveAudio()
            return
        }

        releaseJob = scope.launch {
            delay(sound.durationMillis.toLong() + RELEASE_TAIL_MS)
            releaseActiveAudio()
        }
    }

    private fun releaseActiveAudio() {
        val track = activeTrack
        activeTrack = null
        if (track != null) {
            try {
                track.stopAndRelease()
            } catch (failure: RuntimeException) {
                Log.w(TAG, "Unable to release AudioTrack", failure)
            }
        }
        val focusRequest = activeFocusRequest
        activeFocusRequest = null
        if (focusRequest != null) {
            try {
                audioManager?.abandonAudioFocusRequest(focusRequest)
            } catch (failure: RuntimeException) {
                Log.w(TAG, "Unable to abandon audio focus", failure)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrate(durationMs: Long) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= 31) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                context.getSystemService(Vibrator::class.java)
            }
            if (vibrator == null || !vibrator.hasVibrator()) return
            vibrator.vibrate(
                VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE),
            )
        } catch (failure: RuntimeException) {
            Log.w(TAG, "Unable to vibrate for timer signal", failure)
        }
    }

    companion object {
        private const val TAG = "TimerSignalPlayer"
        private const val SIGNAL_VIBRATION_MS = 250L
        private const val TEST_VIBRATION_MS = 45L
        private const val RELEASE_TAIL_MS = 350L

        private fun createStaticAudioTrack(
            attributes: AudioAttributes,
            pcm: ShortArray,
        ): ActiveAudioTrack? {
            val minBufferSize = AudioTrack.getMinBufferSize(
                TimerSoundSynthesizer.SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(0)
            val rawBytes = pcm.size * Short.SIZE_BYTES
            val bufferSizeBytes = maxOf(rawBytes, minBufferSize)
            val paddedPcm = if (bufferSizeBytes > rawBytes) {
                pcm.copyOf((bufferSizeBytes + Short.SIZE_BYTES - 1) / Short.SIZE_BYTES)
            } else {
                pcm
            }
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(TimerSoundSynthesizer.SAMPLE_RATE_HZ)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            val track = AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setBufferSizeInBytes(paddedPcm.size * Short.SIZE_BYTES)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            if (track.state == AudioTrack.STATE_UNINITIALIZED) {
                track.release()
                return null
            }
            val written = track.write(paddedPcm, 0, paddedPcm.size)
            if (written <= 0 || track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                return null
            }
            return object : ActiveAudioTrack {
                override fun play() {
                    track.play()
                }

                override fun stopAndRelease() {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.stop()
                    }
                    track.release()
                }
            }
        }
    }
}
