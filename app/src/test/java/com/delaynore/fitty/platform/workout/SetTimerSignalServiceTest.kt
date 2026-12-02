package com.delaynore.fitty.platform.workout

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.media.ToneGenerator
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.FittyApplication
import com.delaynore.fitty.R
import com.delaynore.fitty.domain.LiveExerciseNotification
import com.delaynore.fitty.domain.LiveRestNotification
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = SignalServiceTestApplication::class, shadows = [ShadowStartedToneGenerator::class])
class SetTimerSignalServiceTest {
    @Test
    fun playSetTimerCuePropagatesCancellationAndReleasesToneGenerator() = runTest {
        ShadowStartedToneGenerator.reset()
        val context = ApplicationProvider.getApplicationContext<FittyApplication>()
        var caught: Throwable? = null
        val job = async {
            try {
                playSetTimerCue(context)
            } catch (failure: Throwable) {
                caught = failure
                throw failure
            }
        }
        advanceTimeBy(100)
        runCurrent()
        assertEquals(1, ShadowStartedToneGenerator.startedCount)

        job.cancel()
        runCurrent()

        assertTrue(caught is CancellationException)
        assertEquals(1, ShadowStartedToneGenerator.releasedCount)
    }

    @Test
    fun cancellingAnOlderSignalInCollectLatestDoesNotStopServiceForTheNewSignal() {
        val application = ApplicationProvider.getApplicationContext<SignalServiceTestApplication>()
        val firstCueStarted = CompletableDeferred<Unit>()
        val firstCueCancelled = CompletableDeferred<Unit>()
        val secondCuePlayed = CompletableDeferred<Unit>()
        application.onPlaySignal = { callIndex ->
            if (callIndex == 1) {
                firstCueStarted.complete(Unit)
                try {
                    awaitCancellation()
                } finally {
                    firstCueCancelled.complete(Unit)
                }
            } else {
                secondCuePlayed.complete(Unit)
            }
        }

        val controller = Robolectric.buildService(SetTimerSignalService::class.java).create()
        val service = controller.get()
        try {
            assertTrue(application.setTimerSignals.schedule("first", workoutId = 1, deadlineMillis = 10_000L))
            service.onStartCommand(null, 0, 1)
            application.nowMillis = 10_000L
            shadowOf(android.os.Looper.getMainLooper()).idle()
            assertTrue(firstCueStarted.isCompleted)

            assertTrue(application.setTimerSignals.schedule("second", workoutId = 1, deadlineMillis = 20_000L))
            service.onStartCommand(null, 0, 2)
            shadowOf(android.os.Looper.getMainLooper()).idle()

            assertTrue(firstCueCancelled.isCompleted)
            assertFalse(shadowOf(service).isStoppedBySelf)
            assertEquals("second", application.setTimerSignals.pending.value?.token)

            application.nowMillis = 20_000L
            shadowOf(android.os.Looper.getMainLooper()).idle()
            assertTrue(secondCuePlayed.isCompleted)
            assertNull(application.setTimerSignals.pending.value)
            assertTrue(shadowOf(service).isStoppedBySelf)
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun notificationUsesKineticFIcon() {
        val application = ApplicationProvider.getApplicationContext<SignalServiceTestApplication>()
        val controller = Robolectric.buildService(SetTimerSignalService::class.java).create()
        val service = controller.get()
        try {
            assertTrue(application.setTimerSignals.schedule("icon-check", workoutId = 1, deadlineMillis = 10_000L))
            service.onStartCommand(null, 0, 1)
            val notification = shadowOf(service).lastForegroundNotification
            assertEquals(R.drawable.ic_notification_fitty, notification.smallIcon.resId)
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun manifestDeclaresPostNotificationsAndUpdatedSpecialUseSubtype() {
        val application = ApplicationProvider.getApplicationContext<SignalServiceTestApplication>()
        val packageInfo = application.packageManager.getPackageInfo(
            application.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        assertTrue(
            packageInfo.requestedPermissions?.contains(Manifest.permission.POST_NOTIFICATIONS) == true,
        )
        val serviceInfo = application.packageManager.getServiceInfo(
            ComponentName(application, SetTimerSignalService::class.java),
            PackageManager.GET_META_DATA,
        )
        assertEquals(
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            serviceInfo.foregroundServiceType,
        )
    }

    @Test
    fun exerciseAndRestLiveNotificationsExposeExpectedActionsAndWorkWithoutNotificationPermission() {
        val application = ApplicationProvider.getApplicationContext<SignalServiceTestApplication>()
        shadowOf(application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val controller = Robolectric.buildService(SetTimerSignalService::class.java).create()
        val service = controller.get()
        try {
            application.nowMillis = 35_000L
            application.setTimerSignals.showExerciseNotification(
                LiveExerciseNotification(
                    token = "ex-1",
                    workoutId = 42L,
                    exerciseId = 7L,
                    exerciseName = "Планка",
                    setNumber = 2,
                    totalSets = 3,
                    startedAtMillis = 0L,
                    goalAtMillis = 30_000L,
                ),
            )
            val exerciseNotification = service.buildNotification()
            assertEquals(R.drawable.ic_notification_fitty, exerciseNotification.smallIcon.resId)
            assertEquals("Планка · подход 2 из 3", exerciseNotification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString())
            assertEquals("Цель ✓ · +0:05", exerciseNotification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString())
            assertEquals(R.layout.notification_live_exercise_collapsed, exerciseNotification.contentView?.layoutId)
            assertEquals(R.layout.notification_live_exercise, exerciseNotification.bigContentView?.layoutId)

            application.setTimerSignals.clearExerciseNotification("ex-1")
            application.nowMillis = 10_000L
            application.setTimerSignals.showRestNotification(
                LiveRestNotification(
                    workoutId = 42L,
                    deadlineMillis = 100_000L,
                    totalDurationMillis = 90_000L,
                    exerciseName = "Жим лёжа",
                    setNumber = 2,
                    totalSets = 3,
                ),
            )
            val restNotification = service.buildNotification()
            assertEquals("Таймер отдыха", restNotification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString())
            assertEquals("Отдых · 1:30", restNotification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString())
            assertEquals(R.layout.notification_live_rest_collapsed, restNotification.contentView?.layoutId)
            assertEquals(R.layout.notification_live_rest, restNotification.bigContentView?.layoutId)
        } finally {
            application.setTimerSignals.cancelWorkout(42L)
            controller.destroy()
        }
    }
}

@Implements(ToneGenerator::class)
class ShadowStartedToneGenerator {
    @Implementation
    fun __constructor__(streamType: Int, volume: Int) = Unit

    @Implementation
    fun startTone(toneType: Int, durationMs: Int): Boolean {
        startedCount++
        return true
    }

    @Implementation
    fun release() {
        releasedCount++
    }

    companion object {
        var startedCount = 0
            private set
        var releasedCount = 0
            private set

        fun reset() {
            startedCount = 0
            releasedCount = 0
        }
    }
}

class SignalServiceTestApplication : FittyApplication() {
    override val databaseName = "signal-service-test.db"
    private val clock = MutableStateFlow(0L)
    private var playCount = 0
    var onPlaySignal: suspend (Int) -> Unit = {}

    var nowMillis: Long
        get() = clock.value
        set(value) { clock.value = value }

    override fun workoutTimerElapsedRealtime() = nowMillis

    override suspend fun awaitSetTimerDeadline(deadlineMillis: Long) {
        clock.first { it >= deadlineMillis }
    }

    override suspend fun playSetTimerSignal() {
        onPlaySignal(++playCount)
    }
}
