package com.delaynore.fitty.platform.workout

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.delaynore.fitty.FittyApplication
import com.delaynore.fitty.domain.LiveExerciseNotification
import com.delaynore.fitty.domain.LiveRestNotification
import com.delaynore.fitty.domain.SetTimerSignal
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val NOTIFICATION_ID = 1
private const val SIGNAL_MILLIS = 750L
private const val PROGRESS_REFRESH_MILLIS = 5_000L

internal const val ACTION_STOP_EXERCISE_TIMER = "com.delaynore.fitty.action.STOP_EXERCISE_TIMER"
internal const val ACTION_REST_PLUS_30 = "com.delaynore.fitty.action.REST_PLUS_30"
internal const val ACTION_REST_RESET = "com.delaynore.fitty.action.REST_RESET"
internal const val EXTRA_TIMER_TOKEN = "extra_timer_token"
internal const val EXTRA_WORKOUT_ID = "extra_workout_id"
internal const val EXTRA_EXERCISE_ID = "extra_exercise_id"

internal class SetTimerSignals(
    private val context: Context,
    private val fallbackScope: CoroutineScope? = null,
    private val nowMillis: () -> Long = SystemClock::elapsedRealtime,
    private val awaitDeadline: suspend (Long) -> Unit = { deadline ->
        var remaining = deadline - nowMillis()
        while (remaining > 0L) {
            delay(remaining)
            remaining = deadline - nowMillis()
        }
    },
    private val playSignal: suspend () -> Unit = { playSetTimerCue(context) },
    private val startForegroundService: (Intent) -> Unit = { intent ->
        ContextCompat.startForegroundService(context, intent)
    },
) : SetTimerSignalScheduler {
    private val request = MutableStateFlow<SetTimerSignal?>(null)
    private val exerciseLive = MutableStateFlow<LiveExerciseNotification?>(null)
    private val restLive = MutableStateFlow<LiveRestNotification?>(null)
    private val failureEvents = MutableSharedFlow<SetTimerSignal>(extraBufferCapacity = 1)
    private var exerciseFallbackJob: Job? = null
    private var restFallbackJob: Job? = null

    val pending = request.asStateFlow()
    val exerciseNotification = exerciseLive.asStateFlow()
    val restNotification = restLive.asStateFlow()
    override val failures = failureEvents.asSharedFlow()

    override fun schedule(token: String, workoutId: Long, deadlineMillis: Long): Boolean {
        val signal = SetTimerSignal(token, workoutId, deadlineMillis)
        if (request.value == signal) return true
        request.value = signal
        exerciseFallbackJob?.cancel()
        val started = startServiceSafely(onFail = { scheduleExerciseFallback(signal) })
        return started || fallbackScope != null
    }

    override fun cancel(token: String) {
        clearPendingSignal(token)
        if (request.value == null) exerciseFallbackJob?.cancel()
    }

    fun clearPendingSignal(token: String) {
        val signal = request.value
        if (signal?.token == token) request.compareAndSet(signal, null)
    }

    override fun cancelWorkout(workoutId: Long) {
        val signal = request.value
        if (signal?.workoutId == workoutId) {
            request.compareAndSet(signal, null)
            exerciseFallbackJob?.cancel()
        }
        val live = exerciseLive.value
        if (live?.workoutId == workoutId) {
            exerciseLive.compareAndSet(live, null)
            exerciseFallbackJob?.cancel()
        }
        val rest = restLive.value
        if (rest?.workoutId == workoutId) {
            restLive.compareAndSet(rest, null)
            restFallbackJob?.cancel()
        }
    }

    override fun showExerciseNotification(info: LiveExerciseNotification): Boolean {
        exerciseLive.value = info
        restLive.value = null
        restFallbackJob?.cancel()
        return startServiceSafely(onFail = {
            val goalAt = info.goalAtMillis
            if (goalAt != null && nowMillis() < goalAt) {
                scheduleExerciseFallback(SetTimerSignal(info.token, info.workoutId, goalAt))
            }
        })
    }

    override fun clearExerciseNotification(token: String) {
        val live = exerciseLive.value ?: return
        if (live.token == token) {
            exerciseLive.compareAndSet(live, null)
            exerciseFallbackJob?.cancel()
        }
    }

    override fun showRestNotification(info: LiveRestNotification): Boolean {
        restLive.value = info
        restFallbackJob?.cancel()
        return startServiceSafely(onFail = { scheduleRestFallback(info) })
    }

    override fun clearRestNotification(workoutId: Long) {
        val rest = restLive.value ?: return
        if (rest.workoutId == workoutId) {
            restLive.compareAndSet(rest, null)
            restFallbackJob?.cancel()
        }
    }

    fun cancelAll() {
        request.value = null
        exerciseLive.value = null
        restLive.value = null
        cancelInMemoryFallbacks()
        context.stopService(Intent(context, SetTimerSignalService::class.java))
    }

    internal fun cancelInMemoryFallbacks() {
        exerciseFallbackJob?.cancel()
        restFallbackJob?.cancel()
    }

    internal fun activateInMemoryFallbacksForActiveTimers() {
        val liveExercise = exerciseLive.value
        val pendingSignal = request.value
        when {
            liveExercise?.goalAtMillis != null && nowMillis() < liveExercise.goalAtMillis ->
                scheduleExerciseFallback(SetTimerSignal(liveExercise.token, liveExercise.workoutId, liveExercise.goalAtMillis))
            pendingSignal != null && nowMillis() < pendingSignal.deadlineMillis ->
                scheduleExerciseFallback(pendingSignal)
        }
        restLive.value?.let { rest ->
            if (nowMillis() < rest.deadlineMillis) scheduleRestFallback(rest)
        }
    }

    fun reportFailure(signal: SetTimerSignal) {
        failureEvents.tryEmit(signal)
    }

    private fun scheduleExerciseFallback(signal: SetTimerSignal) {
        val scope = fallbackScope ?: return
        exerciseFallbackJob?.cancel()
        exerciseFallbackJob = scope.launch {
            try {
                awaitDeadline(signal.deadlineMillis)
                val stillValid = request.value?.token == signal.token ||
                    exerciseLive.value?.token == signal.token
                if (stillValid) {
                    playSignal()
                    clearPendingSignal(signal.token)
                }
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Throwable) {
                Log.w("SetTimerSignal", "Unable to play in-memory exercise timer signal", failure)
            }
        }
    }

    private fun scheduleRestFallback(info: LiveRestNotification) {
        val scope = fallbackScope ?: return
        restFallbackJob?.cancel()
        restFallbackJob = scope.launch {
            try {
                awaitDeadline(info.deadlineMillis)
                if (restLive.value == info) {
                    playSignal()
                    restLive.compareAndSet(info, null)
                }
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Throwable) {
                Log.w("SetTimerSignal", "Unable to play in-memory rest timer signal", failure)
            }
        }
    }

    private fun startServiceSafely(onFail: () -> Unit): Boolean = try {
        startForegroundService(Intent(context, SetTimerSignalService::class.java))
        true
    } catch (failure: RuntimeException) {
        if (failure !is IllegalStateException && failure !is SecurityException) throw failure
        onFail()
        Log.w("SetTimerSignal", "Unable to start set timer signal service", failure)
        false
    }
}

private sealed interface ActiveTimerMode {
    data object None : ActiveTimerMode
    data class Exercise(val info: LiveExerciseNotification) : ActiveTimerMode
    data class Rest(val info: LiveRestNotification) : ActiveTimerMode
    data class Legacy(val signal: SetTimerSignal) : ActiveTimerMode
}

internal class SetTimerSignalService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val fitty get() = application as FittyApplication
    private var latestStartId = 0
    private var observing = false
    private var unlockCheck: Job? = null
    private val lockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!hasAnyActiveTimer()) return
            unlockCheck?.cancel()
            val locked = intent.action == Intent.ACTION_SCREEN_OFF || isScreenLocked()
            updateNotificationSafe(locked)
            if (locked && intent.action != Intent.ACTION_SCREEN_OFF) {
                unlockCheck = scope.launch {
                    while (isScreenLocked()) delay(500)
                    if (hasAnyActiveTimer()) updateNotificationSafe()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(
            this,
            lockReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!fitty.consentAccess.canUseFitty.value) {
            stopSelfResult(startId)
            return START_NOT_STICKY
        }
        latestStartId = startId
        when (intent?.action) {
            ACTION_STOP_EXERCISE_TIMER -> {
                val token = intent.getStringExtra(EXTRA_TIMER_TOKEN)
                if (!token.isNullOrBlank()) {
                    val activeWorkout = fitty.appContainer(null).activeWorkout
                    activeWorkout.stopSetTimer(token)
                    if (activeWorkout.uiState.value.setTimer == null) {
                        fitty.setTimerSignals.clearExerciseNotification(token)
                    }
                }
                if (!hasAnyActiveTimer()) {
                    stopSelfResult(startId)
                    return START_NOT_STICKY
                }
            }
            ACTION_REST_PLUS_30 -> {
                fitty.appContainer(null).activeWorkout.adjustRestTimer(30)
            }
            ACTION_REST_RESET -> {
                fitty.appContainer(null).activeWorkout.resetRestTimer()
                if (!hasAnyActiveTimer()) {
                    stopSelfResult(startId)
                    return START_NOT_STICKY
                }
            }
        }

        try {
            showForegroundNotification()
            fitty.setTimerSignals.cancelInMemoryFallbacks()
        } catch (failure: RuntimeException) {
            if (failure !is IllegalStateException && failure !is SecurityException) throw failure
            Log.w("SetTimerSignal", "Unable to start foreground set timer service", failure)
            fitty.setTimerSignals.activateInMemoryFallbacksForActiveTimers()
            stopSelfResult(startId)
            return START_NOT_STICKY
        }

        if (!observing) {
            observing = true
            scope.launch {
                combine(
                    fitty.setTimerSignals.pending,
                    fitty.setTimerSignals.exerciseNotification,
                    fitty.setTimerSignals.restNotification,
                ) { signal, exercise, rest ->
                    when {
                        exercise != null -> ActiveTimerMode.Exercise(exercise)
                        rest != null -> ActiveTimerMode.Rest(rest)
                        signal != null -> ActiveTimerMode.Legacy(signal)
                        else -> ActiveTimerMode.None
                    }
                }
                    .distinctUntilChanged()
                    .collectLatest { mode ->
                        if (mode is ActiveTimerMode.None) {
                            stopSelfResult(latestStartId)
                            return@collectLatest
                        }
                        updateNotificationSafe()
                        when (mode) {
                            is ActiveTimerMode.Exercise -> handleExerciseTimer(mode.info)
                            is ActiveTimerMode.Rest -> handleRestTimer(mode.info)
                            is ActiveTimerMode.Legacy -> handleLegacySignal(mode.signal)
                            ActiveTimerMode.None -> Unit
                        }
                    }
            }
        } else if (!hasAnyActiveTimer()) {
            stopSelfResult(startId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        unregisterReceiver(lockReceiver)
        scope.cancel()
        super.onDestroy()
    }

    private fun hasAnyActiveTimer(): Boolean {
        val signals = fitty.setTimerSignals
        return signals.pending.value != null ||
            signals.exerciseNotification.value != null ||
            signals.restNotification.value != null
    }

    private suspend fun handleLegacySignal(signal: SetTimerSignal) {
        var cancelled = false
        try {
            signalAtDeadline(signal.deadlineMillis) {
                fitty.setTimerSignals.pending.value == signal
            }
        } catch (failure: CancellationException) {
            cancelled = true
            throw failure
        } catch (failure: Throwable) {
            Log.w("SetTimerSignal", "Unable to signal set timer deadline", failure)
        } finally {
            if (!cancelled) {
                fitty.setTimerSignals.cancel(signal.token)
                if (!hasAnyActiveTimer()) stopSelfResult(latestStartId)
            }
        }
    }

    private suspend fun handleExerciseTimer(info: LiveExerciseNotification) {
        val goalAt = info.goalAtMillis
        if (goalAt != null && fitty.workoutTimerElapsedRealtime() < goalAt) {
            val wakeLock = acquireWakeLock((goalAt - fitty.workoutTimerElapsedRealtime()).coerceAtLeast(0L))
            try {
                while (fitty.setTimerSignals.exerciseNotification.value == info) {
                    val now = fitty.workoutTimerElapsedRealtime()
                    if (now >= goalAt) {
                        fitty.playSetTimerSignal()
                        fitty.setTimerSignals.clearPendingSignal(info.token)
                        updateNotificationSafe()
                        break
                    }
                    updateNotificationSafe()
                    withTimeoutOrNull(minOf(PROGRESS_REFRESH_MILLIS, goalAt - now)) {
                        fitty.awaitSetTimerDeadline(goalAt)
                    }
                }
            } finally {
                releaseWakeLock(wakeLock)
            }
        }
        // Chronometer ticks every second natively in SystemUI; only refresh progress periodically.
        while (fitty.setTimerSignals.exerciseNotification.value == info) {
            delay(PROGRESS_REFRESH_MILLIS)
            if (fitty.setTimerSignals.exerciseNotification.value == info) {
                updateNotificationSafe()
            }
        }
    }

    private suspend fun handleRestTimer(info: LiveRestNotification) {
        val wakeLock = acquireWakeLock((info.deadlineMillis - fitty.workoutTimerElapsedRealtime()).coerceAtLeast(0L))
        var cancelled = false
        try {
            while (fitty.setTimerSignals.restNotification.value == info) {
                val now = fitty.workoutTimerElapsedRealtime()
                val remaining = info.deadlineMillis - now
                if (remaining <= 0L) {
                    fitty.playSetTimerSignal()
                    break
                }
                updateNotificationSafe()
                withTimeoutOrNull(minOf(PROGRESS_REFRESH_MILLIS, remaining)) {
                    fitty.awaitSetTimerDeadline(info.deadlineMillis)
                }
            }
        } catch (failure: CancellationException) {
            cancelled = true
            throw failure
        } catch (failure: Throwable) {
            Log.w("SetTimerSignal", "Unable to signal rest timer deadline", failure)
        } finally {
            releaseWakeLock(wakeLock)
            if (!cancelled && fitty.setTimerSignals.restNotification.value == info) {
                fitty.setTimerSignals.clearRestNotification(info.workoutId)
                if (!hasAnyActiveTimer()) stopSelfResult(latestStartId)
            }
        }
    }

    private suspend fun signalAtDeadline(deadlineMillis: Long, stillValid: () -> Boolean) {
        val remainingMillis = (deadlineMillis - fitty.workoutTimerElapsedRealtime()).coerceAtLeast(0L)
        val wakeLock = acquireWakeLock(remainingMillis)
        try {
            fitty.awaitSetTimerDeadline(deadlineMillis)
            if (stillValid()) fitty.playSetTimerSignal()
        } finally {
            releaseWakeLock(wakeLock)
        }
    }

    private fun acquireWakeLock(durationMillis: Long): PowerManager.WakeLock? {
        val wakeLock = try {
            getSystemService(PowerManager::class.java)?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "$packageName:SetTimerSignal",
            )
        } catch (failure: RuntimeException) {
            Log.w("SetTimerSignal", "Unable to acquire wake lock", failure)
            null
        }
        try {
            wakeLock?.acquire(durationMillis + SIGNAL_MILLIS + 1_000L)
        } catch (failure: RuntimeException) {
            Log.w("SetTimerSignal", "Unable to acquire wake lock", failure)
        }
        return wakeLock
    }

    private fun releaseWakeLock(wakeLock: PowerManager.WakeLock?) {
        try {
            if (wakeLock?.isHeld == true) wakeLock.release()
        } catch (failure: RuntimeException) {
            Log.w("SetTimerSignal", "Unable to release wake lock", failure)
        }
    }

    private fun showForegroundNotification() {
        ensureWorkoutTimerNotificationChannel(this)
        val notification = buildNotification()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun updateNotificationSafe(locked: Boolean = isScreenLocked()) {
        try {
            ensureWorkoutTimerNotificationChannel(this)
            getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, buildNotification(locked))
        } catch (failure: RuntimeException) {
            Log.w("SetTimerSignal", "Unable to update timer notification", failure)
        }
    }

    private fun isScreenLocked() =
        !getSystemService(PowerManager::class.java).isInteractive ||
            getSystemService(KeyguardManager::class.java).isKeyguardLocked

    internal fun buildNotification(locked: Boolean = isScreenLocked()): Notification {
        val signals = fitty.setTimerSignals
        return buildWorkoutTimerNotification(
            context = this,
            exercise = signals.exerciseNotification.value,
            rest = signals.restNotification.value,
            nowMillis = fitty.workoutTimerElapsedRealtime(),
            locked = locked,
        )
    }
}

internal suspend fun playSetTimerCue(context: Context) {
    try {
        vibrateSetTimerCue(context)
    } catch (failure: RuntimeException) {
        Log.w("SetTimerSignal", "Unable to vibrate for set timer", failure)
    }
    val tone = try {
        ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME)
    } catch (failure: RuntimeException) {
        Log.w("SetTimerSignal", "Unable to play the set timer tone", failure)
        null
    }
    try {
        if (tone?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, SIGNAL_MILLIS.toInt()) == true) {
            delay(SIGNAL_MILLIS)
        } else if (tone != null) {
            Log.w("SetTimerSignal", "ToneGenerator rejected the set timer tone")
        }
    } catch (failure: CancellationException) {
        throw failure
    } catch (failure: RuntimeException) {
        Log.w("SetTimerSignal", "Unable to play the set timer tone", failure)
    } finally {
        try {
            tone?.release()
        } catch (failure: RuntimeException) {
            Log.w("SetTimerSignal", "Unable to release set timer tone", failure)
        }
    }
}

@Suppress("DEPRECATION")
private fun vibrateSetTimerCue(context: Context) {
    val vibrator = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        context.getSystemService(Vibrator::class.java)
    }
    val effect = VibrationEffect.createOneShot(450L, VibrationEffect.DEFAULT_AMPLITUDE)
    if (Build.VERSION.SDK_INT >= 33) {
        vibrator?.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
    } else {
        vibrator?.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
    }
}
