package com.delaynore.fitty.platform.workout

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Build
import android.os.Vibrator
import android.os.VibratorManager
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.domain.SystemSoundMode
import com.delaynore.fitty.domain.TimerSound
import com.delaynore.fitty.domain.WorkoutPreferences
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAudioManager
import org.robolectric.shadows.ShadowNotificationManager
import org.robolectric.shadows.ShadowVibrator

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AndroidTimerSignalPlayerTest {
    private lateinit var context: Context
    private lateinit var audioManager: AudioManager
    private lateinit var shadowAudioManager: ShadowAudioManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var shadowNotificationManager: ShadowNotificationManager
    private lateinit var vibrator: Vibrator
    private lateinit var shadowVibrator: ShadowVibrator

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        audioManager = context.getSystemService(AudioManager::class.java)
        shadowAudioManager = shadowOf(audioManager)
        notificationManager = context.getSystemService(NotificationManager::class.java)
        shadowNotificationManager = shadowOf(notificationManager)
        shadowNotificationManager.setNotificationPolicyAccessGranted(true)
        @Suppress("DEPRECATION")
        vibrator = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            context.getSystemService(Vibrator::class.java)
        }
        shadowVibrator = shadowOf(vibrator)
        shadowVibrator.setHasVibrator(true)
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
    }

    @Test
    fun detectsSystemSoundModeFromRingerModeAndDnd() {
        val player = AndroidTimerSignalPlayer(context, TestScope())

        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        assertEquals(SystemSoundMode.NORMAL, player.currentSystemSoundMode())

        audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        assertEquals(SystemSoundMode.VIBRATE, player.currentSystemSoundMode())

        audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
        assertEquals(SystemSoundMode.SILENT_OR_DND, player.currentSystemSoundMode())

        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        assertEquals(SystemSoundMode.SILENT_OR_DND, player.currentSystemSoundMode())

        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
        assertEquals(SystemSoundMode.SILENT_OR_DND, player.currentSystemSoundMode())

        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
        assertEquals(SystemSoundMode.SILENT_OR_DND, player.currentSystemSoundMode())
    }

    @Test
    fun playTimerSignalUsesUsageMediaAndTransientMayDuckAndReleasesFocusAfterSignal() {
        val dispatcher = StandardTestDispatcher()
        val scope = TestScope(dispatcher)
        val recordedTracks = mutableListOf<FakeTrack>()
        val player = AndroidTimerSignalPlayer(context, scope) { attributes, pcm ->
            FakeTrack(attributes, pcm).also { recordedTracks += it }
        }

        player.playTimerSignal(
            WorkoutPreferences(
                timerSound = TimerSound.SOFT_CHIME,
                timerVibrationEnabled = true,
            ),
        )

        assertEquals(1, recordedTracks.size)
        val track = recordedTracks.single()
        assertEquals(AudioAttributes.USAGE_MEDIA, track.attributes.usage)
        assertTrue(track.played)
        assertFalse(track.released)
        assertTrue(shadowVibrator.isVibrating)

        val focusRequest = shadowAudioManager.lastAudioFocusRequest
        assertNotNull(focusRequest)
        assertEquals(
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
            focusRequest.audioFocusRequest.focusGain,
        )
        assertEquals(
            AudioAttributes.USAGE_MEDIA,
            focusRequest.audioFocusRequest.audioAttributes.usage,
        )
        assertNull(shadowAudioManager.lastAbandonedAudioFocusRequest)

        scope.advanceTimeBy(TimerSound.SOFT_CHIME.durationMillis.toLong() + 100L)
        scope.runCurrent()

        assertTrue(track.released)
        assertEquals(focusRequest.audioFocusRequest, shadowAudioManager.lastAbandonedAudioFocusRequest)
    }

    @Test
    fun playTimerSignalSuppressesSoundInVibrateModeAndSilencesAllInDnd() {
        val scope = TestScope(StandardTestDispatcher())
        val recordedTracks = mutableListOf<FakeTrack>()
        val player = AndroidTimerSignalPlayer(context, scope) { attributes, pcm ->
            FakeTrack(attributes, pcm).also { recordedTracks += it }
        }
        val prefs = WorkoutPreferences(
            timerSound = TimerSound.GONG,
            timerVibrationEnabled = true,
        )

        audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        player.playTimerSignal(prefs)

        assertTrue("No sound should play in VIBRATE mode", recordedTracks.isEmpty())
        assertNull(shadowAudioManager.lastAudioFocusRequest)
        assertTrue("Vibration should still fire in VIBRATE mode", shadowVibrator.isVibrating)

        vibrator.cancel()
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
        player.playTimerSignal(prefs)

        assertTrue("No sound should play in DND", recordedTracks.isEmpty())
        assertFalse("No vibration should fire in DND", shadowVibrator.isVibrating)
    }

    @Test
    fun previewSoundPlaysImmediatelyEvenInVibrateModeAndInterruptsPreviousPreview() {
        val scope = TestScope(StandardTestDispatcher())
        val recordedTracks = mutableListOf<FakeTrack>()
        val player = AndroidTimerSignalPlayer(context, scope) { attributes, pcm ->
            FakeTrack(attributes, pcm).also { recordedTracks += it }
        }

        audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        player.previewSound(TimerSound.CLICK)

        assertEquals(1, recordedTracks.size)
        assertTrue(recordedTracks[0].played)
        assertFalse(recordedTracks[0].released)

        player.previewSound(TimerSound.BRIGHT_CHORD)

        assertEquals(2, recordedTracks.size)
        assertTrue("Previous preview must be interrupted", recordedTracks[0].released)
        assertTrue(recordedTracks[1].played)
        assertFalse(recordedTracks[1].released)

        player.previewSound(TimerSound.NONE)
        assertEquals(2, recordedTracks.size)
        assertTrue("NONE preview must stop active playback", recordedTracks[1].released)
    }

    @Test
    fun testVibrationTriggersShortPulseAndDoesNotCrashWithoutVibrator() {
        val player = AndroidTimerSignalPlayer(context, TestScope())

        player.testVibration()
        assertTrue(shadowVibrator.isVibrating)

        vibrator.cancel()
        shadowVibrator.setHasVibrator(false)
        player.testVibration()
        assertFalse(shadowVibrator.isVibrating)
    }

    private class FakeTrack(
        val attributes: AudioAttributes,
        val pcm: ShortArray,
    ) : AndroidTimerSignalPlayer.ActiveAudioTrack {
        var played = false
            private set
        var released = false
            private set

        override fun play() {
            played = true
        }

        override fun stopAndRelease() {
            released = true
        }
    }
}
