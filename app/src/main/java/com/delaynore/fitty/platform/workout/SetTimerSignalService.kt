package com.delaynore.fitty.platform.workout

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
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
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.delaynore.fitty.FittyApplication
import com.delaynore.fitty.MainActivity
import com.delaynore.fitty.R
import com.delaynore.fitty.domain.LiveExerciseNotification
import com.delaynore.fitty.domain.LiveRestNotification
import com.delaynore.fitty.domain.SetTimer
import com.delaynore.fitty.domain.SetTimerSignal
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.formatExerciseNotificationText
import com.delaynore.fitty.domain.formatRestNotificationText
import com.delaynore.fitty.domain.formatTimerNotificationTitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

private const val NOTIFICATION_CHANNEL_ID = "workout_live_timers_v2"
private const val NOTIFICATION_ID = 1
private const val SIGNAL_MILLIS = 750L
private const val PROGRESS_REFRESH_MILLIS = 5_000L

internal const val ACTION_STOP_EXERCISE_TIMER = "com.delaynore.fitty.action.STOP_EXERCISE_TIMER"
internal const val ACTION_REST_PLUS_30 = "com.delaynore.fitty.action.REST_PLUS_30"
internal const val ACTION_REST_RESET = "com.delaynore.fitty.action.REST_RESET"
internal const val EXTRA_TIMER_TOKEN = "extra_timer_token"
internal const val EXTRA_WORKOUT_ID = "extra_workout_id"
internal const val EXTRA_EXERCISE_ID = "extra_exercise_id"

internal class SetTimerSignals(private val context: Context) : SetTimerSignalScheduler {
    private val request = MutableStateFlow<SetTimerSignal?>(null)
    private val exerciseLive = MutableStateFlow<LiveExerciseNotification?>(null)
    private val restLive = MutableStateFlow<LiveRestNotification?>(null)
    private val failureEvents = MutableSharedFlow<SetTimerSignal>(extraBufferCapacity = 1)

    val pending = request.asStateFlow()
    val exerciseNotification = exerciseLive.asStateFlow()
    val restNotification = restLive.asStateFlow()
    override val failures = failureEvents.asSharedFlow()

    override fun schedule(token: String, workoutId: Long, deadlineMillis: Long): Boolean {
        val signal = SetTimerSignal(token, workoutId, deadlineMillis)
        if (request.value == signal) return true
        request.value = signal
        return startServiceSafely(onFail = { cancel(token) })
    }

    override fun cancel(token: String) {
        clearPendingSignal(token)
        val live = exerciseLive.value
        if (live?.token == token) exerciseLive.compareAndSet(live, null)
    }

    fun clearPendingSignal(token: String) {
        val signal = request.value
        if (signal?.token == token) request.compareAndSet(signal, null)
    }

    override fun cancelWorkout(workoutId: Long) {
        val signal = request.value
        if (signal?.workoutId == workoutId) request.compareAndSet(signal, null)
        val live = exerciseLive.value
        if (live?.workoutId == workoutId) exerciseLive.compareAndSet(live, null)
        val rest = restLive.value
        if (rest?.workoutId == workoutId) restLive.compareAndSet(rest, null)
    }

    override fun showExerciseNotification(info: LiveExerciseNotification): Boolean {
        exerciseLive.value = info
        restLive.value = null
        return startServiceSafely(onFail = {})
    }

    override fun clearExerciseNotification(token: String) {
        val live = exerciseLive.value ?: return
        if (live.token == token) exerciseLive.compareAndSet(live, null)
    }

    override fun showRestNotification(info: LiveRestNotification): Boolean {
        restLive.value = info
        return startServiceSafely(onFail = {})
    }

    override fun clearRestNotification(workoutId: Long) {
        val rest = restLive.value ?: return
        if (rest.workoutId == workoutId) restLive.compareAndSet(rest, null)
    }

    fun reportFailure(signal: SetTimerSignal) {
        failureEvents.tryEmit(signal)
    }

    private fun startServiceSafely(onFail: () -> Unit): Boolean = try {
        ContextCompat.startForegroundService(context, Intent(context, SetTimerSignalService::class.java))
        true
    } catch (failure: RuntimeException) {
        if (failure !is IllegalStateException && failure !is SecurityException) throw failure
        onFail()
        Log.w("SetTimerSignal", "Unable to start set timer signal service", failure)
        false
    }
}

internal class SetTimerSignalService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val fitty get() = application as FittyApplication
    private var latestStartId = 0
    private var observing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        when (intent?.action) {
            ACTION_STOP_EXERCISE_TIMER -> {
                val token = intent.getStringExtra(EXTRA_TIMER_TOKEN)
                if (!token.isNullOrBlank()) {
                    fitty.appContainer(null).activeWorkout.stopSetTimer(token)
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
        } catch (failure: RuntimeException) {
            if (failure !is IllegalStateException && failure !is SecurityException) throw failure
            Log.w("SetTimerSignal", "Unable to start foreground set timer service", failure)
            fitty.setTimerSignals.pending.value?.let { signal ->
                fitty.setTimerSignals.reportFailure(signal)
                fitty.setTimerSignals.cancel(signal.token)
            }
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
                ) { signal, exercise, rest -> Triple(signal, exercise, rest) }
                    .collectLatest { (signal, exercise, rest) ->
                        if (signal == null && exercise == null && rest == null) {
                            stopSelfResult(latestStartId)
                            return@collectLatest
                        }
                        updateNotificationSafe()
                        when {
                            exercise != null -> handleExerciseTimer(exercise, signal)
                            rest != null -> handleRestTimer(rest)
                            signal != null -> handleLegacySignal(signal)
                        }
                    }
            }
        } else if (!hasAnyActiveTimer()) {
            stopSelfResult(startId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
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

    private suspend fun handleExerciseTimer(info: LiveExerciseNotification, signal: SetTimerSignal?) {
        val goalAt = info.goalAtMillis
        var signalled = goalAt == null || fitty.workoutTimerElapsedRealtime() >= goalAt
        if (!signalled && goalAt != null) {
            val wakeLock = acquireWakeLock((goalAt - fitty.workoutTimerElapsedRealtime()).coerceAtLeast(0L))
            try {
                while (fitty.setTimerSignals.exerciseNotification.value == info) {
                    val now = fitty.workoutTimerElapsedRealtime()
                    if (now >= goalAt) {
                        signalled = true
                        if (signal != null) fitty.setTimerSignals.clearPendingSignal(signal.token)
                        fitty.playSetTimerSignal()
                        updateNotificationSafe()
                        break
                    }
                    updateNotificationSafe()
                    val step = minOf(PROGRESS_REFRESH_MILLIS, goalAt - now)
                    delay(step)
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
                delay(minOf(PROGRESS_REFRESH_MILLIS, remaining))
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
        ensureNotificationChannel()
        val notification = buildNotification()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun updateNotificationSafe() {
        try {
            ensureNotificationChannel()
            getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, buildNotification())
        } catch (failure: RuntimeException) {
            Log.w("SetTimerSignal", "Unable to update timer notification", failure)
        }
    }

    private fun ensureNotificationChannel() {
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(NOTIFICATION_CHANNEL_ID, "Таймеры тренировки", NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
    }

    internal fun buildNotification(): Notification {
        val signals = fitty.setTimerSignals
        val exercise = signals.exerciseNotification.value
        val rest = signals.restNotification.value
        val now = fitty.workoutTimerElapsedRealtime()
        val systemElapsedNow = SystemClock.elapsedRealtime()

        val builder = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_fitty)
            .setColor(ContextCompat.getColor(this, R.color.fitty_primary))
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        when {
            exercise != null -> {
                val timer = SetTimer(
                    token = exercise.token,
                    workoutId = exercise.workoutId,
                    exerciseId = exercise.exerciseId,
                    catalogExerciseId = null,
                    position = exercise.setNumber,
                    startedAtMillis = exercise.startedAtMillis,
                    goalAtMillis = exercise.goalAtMillis,
                )
                val readout = timer.readout(now)
                val openIntent = Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(EXTRA_WORKOUT_ID, exercise.workoutId)
                    .putExtra(EXTRA_EXERCISE_ID, exercise.exerciseId)
                val openPending = PendingIntent.getActivity(
                    this,
                    10,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val stopIntent = Intent(this, SetTimerSignalService::class.java)
                    .setAction(ACTION_STOP_EXERCISE_TIMER)
                    .putExtra(EXTRA_TIMER_TOKEN, exercise.token)
                val stopPending = PendingIntent.getService(
                    this,
                    11,
                    stopIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val subtitle = formatTimerNotificationTitle(exercise.exerciseName, exercise.setNumber, exercise.totalSets)
                val bindExerciseViews: (Int, Boolean) -> RemoteViews = { layoutId, includeProgress ->
                    RemoteViews(packageName, layoutId).apply {
                        setTextViewText(R.id.notif_kind_label, "ТАЙМЕР")
                        setTextViewText(R.id.notif_subtitle, subtitle)
                        setOnClickPendingIntent(R.id.notif_action_stop, stopPending)
                        setViewVisibility(R.id.notif_goal_pill, if (readout.isOvertime) View.VISIBLE else View.GONE)
                        val goalAt = exercise.goalAtMillis
                        when {
                            goalAt == null -> {
                                val base = systemElapsedNow + (exercise.startedAtMillis - now)
                                setChronometer(R.id.notif_chronometer, base, null, true)
                                setChronometerCountDown(R.id.notif_chronometer, false)
                                if (includeProgress) {
                                    setProgressBar(R.id.notif_progress, 100, (readout.progress * 100).toInt().coerceIn(5, 100), false)
                                }
                            }
                            readout.isOvertime -> {
                                val base = systemElapsedNow + (goalAt - now)
                                setChronometer(R.id.notif_chronometer, base, "+%s", true)
                                setChronometerCountDown(R.id.notif_chronometer, false)
                                if (includeProgress) {
                                    setProgressBar(R.id.notif_progress, 100, 100, false)
                                }
                            }
                            else -> {
                                val base = systemElapsedNow + (goalAt - now)
                                setChronometer(R.id.notif_chronometer, base, null, true)
                                setChronometerCountDown(R.id.notif_chronometer, true)
                                if (includeProgress) {
                                    val remainingPct = ((1f - readout.progress) * 100f).toInt().coerceIn(3, 100)
                                    setProgressBar(R.id.notif_progress, 100, remainingPct, false)
                                }
                            }
                        }
                    }
                }
                val collapsedViews = bindExerciseViews(R.layout.notification_live_exercise_collapsed, false)
                val expandedViews = bindExerciseViews(R.layout.notification_live_exercise, true)
                builder
                    .setContentTitle(subtitle)
                    .setContentText(formatExerciseNotificationText(readout))
                    .setContentIntent(openPending)
                    .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                    .setCustomContentView(collapsedViews)
                    .setCustomBigContentView(expandedViews)
            }
            rest != null -> {
                val remainingMillis = (rest.deadlineMillis - now).coerceAtLeast(0L)
                val remainingSec = ((remainingMillis + 999L) / 1_000L).toInt()
                val openIntent = Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(EXTRA_WORKOUT_ID, rest.workoutId)
                val openPending = PendingIntent.getActivity(
                    this,
                    20,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val plus30Pending = PendingIntent.getService(
                    this,
                    21,
                    Intent(this, SetTimerSignalService::class.java).setAction(ACTION_REST_PLUS_30),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val resetPending = PendingIntent.getService(
                    this,
                    22,
                    Intent(this, SetTimerSignalService::class.java).setAction(ACTION_REST_RESET),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val restSubtitle = rest.exerciseName?.let { name ->
                    if (rest.setNumber != null) {
                        formatTimerNotificationTitle(name, rest.setNumber, rest.totalSets)
                    } else {
                        name
                    }
                } ?: "Активная тренировка"
                val total = rest.totalDurationMillis.coerceAtLeast(1_000L)
                val restPct = ((remainingMillis.toFloat() / total.toFloat()) * 100f).toInt().coerceIn(0, 100)
                val base = systemElapsedNow + (rest.deadlineMillis - now)
                val bindRestViews: (Int, Boolean) -> RemoteViews = { layoutId, includeProgress ->
                    RemoteViews(packageName, layoutId).apply {
                        setTextViewText(R.id.notif_kind_label, "ОТДЫХ")
                        setChronometer(R.id.notif_chronometer, base, null, true)
                        setChronometerCountDown(R.id.notif_chronometer, true)
                        setTextViewText(R.id.notif_subtitle, restSubtitle)
                        setOnClickPendingIntent(R.id.notif_action_plus30, plus30Pending)
                        setOnClickPendingIntent(R.id.notif_action_reset, resetPending)
                        if (includeProgress) {
                            setProgressBar(R.id.notif_progress, 100, restPct, false)
                        }
                    }
                }
                val collapsedViews = bindRestViews(R.layout.notification_live_rest_collapsed, false)
                val expandedViews = bindRestViews(R.layout.notification_live_rest, true)
                builder
                    .setContentTitle("Таймер отдыха")
                    .setContentText(formatRestNotificationText(remainingSec))
                    .setContentIntent(openPending)
                    .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                    .setCustomContentView(collapsedViews)
                    .setCustomBigContentView(expandedViews)
            }
            else -> {
                val open = PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE,
                )
                builder
                    .setContentTitle("Идёт замер подхода")
                    .setContentIntent(open)
            }
        }
        return builder.build()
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
