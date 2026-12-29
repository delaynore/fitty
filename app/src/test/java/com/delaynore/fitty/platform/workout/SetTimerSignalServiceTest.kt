package com.delaynore.fitty.platform.workout

import android.Manifest
import android.app.Notification
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.media.ToneGenerator
import android.os.Looper
import android.view.View
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.ConsentedTestApplication
import com.delaynore.fitty.FittyApplication
import com.delaynore.fitty.R
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.domain.FakeTimerSignalPlayer
import com.delaynore.fitty.domain.LiveExerciseNotification
import com.delaynore.fitty.domain.LiveRestNotification
import com.delaynore.fitty.domain.TimerSignalPlayer
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
    private val application get() = ApplicationProvider.getApplicationContext<SignalServiceTestApplication>()

    @After
    fun tearDown() {
        application.resetTestState()
    }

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
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(firstCueStarted.isCompleted)

            assertTrue(application.setTimerSignals.schedule("second", workoutId = 1, deadlineMillis = 20_000L))
            service.onStartCommand(null, 0, 2)
            shadowOf(Looper.getMainLooper()).idle()

            assertTrue(firstCueCancelled.isCompleted)
            assertFalse(shadowOf(service).isStoppedBySelf)
            assertEquals("second", application.setTimerSignals.pending.value?.token)

            application.nowMillis = 20_000L
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(secondCuePlayed.isCompleted)
            assertNull(application.setTimerSignals.pending.value)
            assertTrue(shadowOf(service).isStoppedBySelf)
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun notificationUsesKineticFIcon() {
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
        val packageInfo = application.packageManager.getPackageInfo(
            application.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        assertTrue(
            packageInfo.requestedPermissions?.contains(Manifest.permission.POST_NOTIFICATIONS) == true,
        )
        val component = ComponentName(application, SetTimerSignalService::class.java)
        val serviceInfo = application.packageManager.getServiceInfo(component, PackageManager.GET_META_DATA)
        assertEquals(
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            serviceInfo.foregroundServiceType,
        )
        val manifestFile = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml"))
            .first(File::isFile)
        val manifestXml = manifestFile.readText()
        assertTrue(manifestXml.contains("""android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE""""))
        assertTrue(
            manifestXml.contains(
                """android:value="Show live exercise and rest timer notifications on the lock screen and play the timer goal cue"""",
            ),
        )
    }

    @Test
    fun exerciseAndRestLiveNotificationsExposeExpectedActionsAndWorkWithoutNotificationPermission() {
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
            assertEquals("Планка · подход 2 из 3", exerciseNotification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
            assertEquals("Цель ✓ · +0:05", exerciseNotification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
            assertTimerActions(exerciseNotification, R.id.notif_action_stop)
            assertEquals(Notification.VISIBILITY_PRIVATE, exerciseNotification.visibility)
            val publicExercise = requireNotNull(exerciseNotification.publicVersion)
            assertEquals("Таймер упражнения", publicExercise.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
            assertEquals("Цель ✓ · +0:05", publicExercise.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
            val exerciseView = publicExercise.renderContent()
            assertEquals("Таймер упражнения", exerciseView.findViewById<android.widget.TextView>(R.id.notif_subtitle).text.toString())
            val lockedExercise = buildWorkoutTimerNotification(
                application, application.setTimerSignals.exerciseNotification.value, null, 35_000L, locked = true,
            )
            assertEquals("Таймер упражнения", lockedExercise.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())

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
            assertEquals("Таймер отдыха", restNotification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
            assertEquals("Отдых · 1:30", restNotification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
            assertTimerActions(restNotification, R.id.notif_action_plus30, R.id.notif_action_reset)
            assertEquals(Notification.VISIBILITY_PRIVATE, restNotification.visibility)
            val publicRest = requireNotNull(restNotification.publicVersion)
            assertEquals("Отдых · 1:30", publicRest.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
            val restView = publicRest.renderContent()
            assertEquals("Таймер отдыха", restView.findViewById<android.widget.TextView>(R.id.notif_subtitle).text.toString())
            val lockedRest = buildWorkoutTimerNotification(
                application, null, application.setTimerSignals.restNotification.value, 10_000L, locked = true,
            )
            val lockedRestView = lockedRest.renderContent()
            assertEquals("Таймер отдыха", lockedRestView.findViewById<android.widget.TextView>(R.id.notif_subtitle).text.toString())
        } finally {
            application.setTimerSignals.cancelWorkout(42L)
            controller.destroy()
        }
    }

    @Test
    fun exerciseAndRestTimersPlaySingleSignalAtZeroViaTimerSignalPlayer() {
        application.delegateToRealPlaySignal = true
        val container = application.appContainer(null)
        val fakePlayer = application.fakeTimerSignalPlayer

        val controller = Robolectric.buildService(SetTimerSignalService::class.java).create()
        val service = controller.get()
        try {
            // Exercise timer with 30s goal -> plays signal once at 30s and does not loop in overtime
            application.nowMillis = 0L
            val exerciseInfo = LiveExerciseNotification(
                token = "ex-goal",
                workoutId = 10L,
                exerciseId = 1L,
                exerciseName = "Планка",
                setNumber = 1,
                totalSets = 3,
                startedAtMillis = 0L,
                goalAtMillis = 30_000L,
            )
            application.setTimerSignals.schedule("ex-goal", workoutId = 10L, deadlineMillis = 30_000L)
            application.setTimerSignals.showExerciseNotification(exerciseInfo)
            service.onStartCommand(null, 0, 1)
            shadowOf(Looper.getMainLooper()).idle()

            application.nowMillis = 29_999L
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(0, fakePlayer.playedSignals.size)

            application.nowMillis = 30_000L
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, fakePlayer.playedSignals.size)
            assertNull(application.setTimerSignals.pending.value)

            // Overtime continues without re-signalling
            application.nowMillis = 45_000L
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, fakePlayer.playedSignals.size)
            val overtimeNotification = service.buildNotification()
            assertEquals("Цель ✓ · +0:15", overtimeNotification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())

            // Rest timer -> plays signal once at 0:00 and auto-dismisses even when UI expires simultaneously
            application.setTimerSignals.clearExerciseNotification("ex-goal")
            application.setTimerSignals.showRestNotification(
                LiveRestNotification(
                    workoutId = 10L,
                    deadlineMillis = 105_000L,
                    totalDurationMillis = 60_000L,
                    exerciseName = "Планка",
                    setNumber = 1,
                    totalSets = 3,
                ),
            )
            service.onStartCommand(null, 0, 2)
            shadowOf(Looper.getMainLooper()).idle()

            application.nowMillis = 104_999L
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, fakePlayer.playedSignals.size)

            application.nowMillis = 105_000L
            container.activeWorkout.expireRestTimer(105_000L)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(2, fakePlayer.playedSignals.size)
            assertNull(application.setTimerSignals.restNotification.value)
            assertTrue(shadowOf(service).isStoppedBySelf)
        } finally {
            application.setTimerSignals.cancelWorkout(10L)
            controller.destroy()
        }
    }

    @Test
    fun serviceActionsStopExerciseTimerAdjustRestAndResetRest() {
        application.delegateToRealPlaySignal = true
        val container = application.appContainer(null)
        container.workoutPreferences.update { it.copy(restDefaultSeconds = 90, restAutoStart = true) }

        val (workoutId, exerciseId) = runBlocking {
            container.programs.saveProgram(
                TrainingProgram(
                    id = 0,
                    name = "Core",
                    days = listOf(
                        TrainingDay(
                            id = 0,
                            name = "Day A",
                            exercises = listOf(
                                TrainingExercise(0, "Планка", 3, ExerciseGoal.Duration(60), type = ExerciseType.DURATION),
                            ),
                        ),
                    ),
                ),
            )
            val dayId = requireNotNull(container.programs.homeProgram.first()).days.single().id
            val sessionId = requireNotNull(container.workouts.startWorkout(dayId))
            val exId = requireNotNull(container.workouts.observeWorkout(sessionId).first()).exercises.single().id
            sessionId to exId
        }

        container.activeWorkout.open(workoutId)
        waitUntilIdle { container.activeWorkout.uiState.value.session != null }

        val controller = Robolectric.buildService(SetTimerSignalService::class.java).create()
        val service = controller.get()
        try {
            application.nowMillis = 10_000L
            container.activeWorkout.startSetTimer(workoutId, exerciseId, 1)
            val token = requireNotNull(container.activeWorkout.uiState.value.setTimer?.token)
            service.onStartCommand(null, 0, 1)
            shadowOf(Looper.getMainLooper()).idle()
            assertNotNull(application.setTimerSignals.exerciseNotification.value)

            // ACTION_STOP_EXERCISE_TIMER at +25s logs set and seamlessly transitions FGS to Rest timer
            application.nowMillis = 35_000L
            val stopIntent = Intent(application, SetTimerSignalService::class.java)
                .setAction(ACTION_STOP_EXERCISE_TIMER)
                .putExtra(EXTRA_TIMER_TOKEN, token)
            service.onStartCommand(stopIntent, 0, 2)
            waitUntilIdle {
                container.activeWorkout.uiState.value.session?.exercises?.single()?.sets?.isNotEmpty() == true &&
                    application.setTimerSignals.exerciseNotification.value == null
            }

            assertFalse(shadowOf(service).isStoppedBySelf)
            assertEquals(
                listOf(SetResult.Duration(25)),
                container.activeWorkout.uiState.value.session?.exercises?.single()?.sets?.map { it.result },
            )
            val restAfterStop = requireNotNull(application.setTimerSignals.restNotification.value)
            assertEquals(125_000L, restAfterStop.deadlineMillis)

            // ACTION_REST_PLUS_30 extends deadline by 30s
            val plus30Intent = Intent(application, SetTimerSignalService::class.java)
                .setAction(ACTION_REST_PLUS_30)
            service.onStartCommand(plus30Intent, 0, 3)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(155_000L, application.setTimerSignals.restNotification.value?.deadlineMillis)

            // ACTION_REST_RESET clears rest and stops service without playing signal
            val resetIntent = Intent(application, SetTimerSignalService::class.java)
                .setAction(ACTION_REST_RESET)
            service.onStartCommand(resetIntent, 0, 4)
            shadowOf(Looper.getMainLooper()).idle()
            assertNull(application.setTimerSignals.restNotification.value)
            assertNull(container.activeWorkout.uiState.value.restDeadlineMillis)
            assertTrue(shadowOf(service).isStoppedBySelf)
            assertEquals(0, application.fakeTimerSignalPlayer.playedSignals.size)
        } finally {
            application.setTimerSignals.cancelWorkout(workoutId)
            controller.destroy()
        }
    }

    @Test
    fun inMemoryFallbackPlaysSignalWhenForegroundServiceStartFails() = runTest {
        val clock = MutableStateFlow(0L)
        var played = 0
        val signals = SetTimerSignals(
            context = application,
            fallbackScope = backgroundScope,
            nowMillis = { clock.value },
            awaitDeadline = { deadline -> clock.first { it >= deadline } },
            playSignal = { played++ },
            startForegroundService = { throw IllegalStateException("Background FGS start denied") },
        )

        // Rest timer fallback plays once at deadline when FGS start fails
        assertFalse(signals.showRestNotification(LiveRestNotification(workoutId = 5L, deadlineMillis = 30_000L)))
        runCurrent()
        assertEquals(0, played)

        clock.value = 30_000L
        runCurrent()
        assertEquals(1, played)
        assertNull(signals.restNotification.value)

        // Exercise timer fallback cancels cleanly if stopped before deadline
        assertTrue(signals.schedule("tok-1", workoutId = 5L, deadlineMillis = 60_000L))
        runCurrent()
        signals.cancel("tok-1")
        clock.value = 60_000L
        runCurrent()
        assertEquals(1, played)
    }

    // Robolectric API 36 can render the app's custom content here. We don't assert System UI styling.
    @Suppress("DEPRECATION")
    private fun Notification.renderContent(expanded: Boolean = false): View {
        val builder = Notification.Builder.recoverBuilder(application, this)
        val views = if (expanded) builder.createBigContentView() else builder.createContentView()
        return requireNotNull(views).apply(application, null)
    }

    private fun assertTimerActions(notification: Notification, vararg actionIds: Int) {
        val collapsed = notification.renderContent()
        val expanded = notification.renderContent(expanded = true)
        for (id in actionIds) {
            assertNotNull(collapsed.findViewById<View>(id))
            assertNotNull(expanded.findViewById<View>(id))
        }
        assertNull(collapsed.findViewById<View>(R.id.notif_progress))
        assertNotNull(expanded.findViewById<View>(R.id.notif_progress))
    }

    private fun waitUntilIdle(timeoutMillis: Long = 5_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition not met within ${timeoutMillis}ms", predicate())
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

class SignalServiceTestApplication : ConsentedTestApplication() {
    override val databaseName = "signal-service-test.db"
    private val clock = MutableStateFlow(0L)
    private var playCount = 0
    var onPlaySignal: suspend (Int) -> Unit = {}
    var delegateToRealPlaySignal: Boolean = false
    internal var fakeTimerSignalPlayer = FakeTimerSignalPlayer()
        private set

    var nowMillis: Long
        get() = clock.value
        set(value) { clock.value = value }

    override fun buildDatabase(): FittyDatabase =
        Room.inMemoryDatabaseBuilder(this, FittyDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    override fun createTimerSignalPlayer(scope: CoroutineScope): TimerSignalPlayer =
        FakeTimerSignalPlayer().also { fakeTimerSignalPlayer = it }

    override fun workoutTimerElapsedRealtime() = nowMillis

    override suspend fun awaitSetTimerDeadline(deadlineMillis: Long) {
        clock.first { it >= deadlineMillis }
    }

    override suspend fun playSetTimerSignal() {
        if (delegateToRealPlaySignal) {
            super.playSetTimerSignal()
        } else {
            onPlaySignal(++playCount)
        }
    }

    fun resetTestState() {
        setTimerSignals.cancelInMemoryFallbacks()
        closeDatabase()
        clock.value = 0L
        playCount = 0
        onPlaySignal = {}
        delegateToRealPlaySignal = false
        fakeTimerSignalPlayer = FakeTimerSignalPlayer()
    }
}
