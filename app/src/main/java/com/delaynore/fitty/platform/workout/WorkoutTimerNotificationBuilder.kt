package com.delaynore.fitty.platform.workout

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.delaynore.fitty.MainActivity
import com.delaynore.fitty.R
import com.delaynore.fitty.domain.LiveExerciseNotification
import com.delaynore.fitty.domain.LiveRestNotification
import com.delaynore.fitty.domain.SetTimer
import com.delaynore.fitty.domain.formatExerciseNotificationText
import com.delaynore.fitty.domain.formatRestNotificationText
import com.delaynore.fitty.domain.formatTimerNotificationTitle

internal const val WORKOUT_TIMER_NOTIFICATION_CHANNEL_ID = "workout_live_timers_v2"

internal fun ensureWorkoutTimerNotificationChannel(context: Context) {
    context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
        NotificationChannel(
            WORKOUT_TIMER_NOTIFICATION_CHANNEL_ID,
            "Таймеры тренировки",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        },
    )
}

internal fun buildWorkoutTimerNotification(
    context: Context,
    exercise: LiveExerciseNotification?,
    rest: LiveRestNotification?,
    nowMillis: Long,
    systemElapsedNow: Long = SystemClock.elapsedRealtime(),
    locked: Boolean = false,
): Notification {
    val publicBuilder = NotificationCompat.Builder(context, WORKOUT_TIMER_NOTIFICATION_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification_fitty)
        .setColor(ContextCompat.getColor(context, R.color.fitty_primary))
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setOngoing(true)
        .setSilent(true)

    val builder = NotificationCompat.Builder(context, WORKOUT_TIMER_NOTIFICATION_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification_fitty)
        .setColor(ContextCompat.getColor(context, R.color.fitty_primary))
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setOngoing(true)
        .setSilent(true)
        .setOnlyAlertOnce(true)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

    when {
        exercise != null -> {
            applyExerciseNotification(context, builder, exercise, nowMillis, systemElapsedNow, redacted = locked)
            applyExerciseNotification(context, publicBuilder, exercise, nowMillis, systemElapsedNow, redacted = true)
        }
        rest != null -> {
            applyRestNotification(context, builder, rest, nowMillis, systemElapsedNow, redacted = locked)
            applyRestNotification(context, publicBuilder, rest, nowMillis, systemElapsedNow, redacted = true)
        }
        else -> {
            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE,
            )
            publicBuilder.setContentTitle("Таймер тренировки").setContentIntent(open)
            builder
                .setContentTitle("Идёт замер подхода")
                .setContentIntent(open)
        }
    }
    return builder.setPublicVersion(publicBuilder.build()).build()
}

private fun applyExerciseNotification(
    context: Context,
    builder: NotificationCompat.Builder,
    exercise: LiveExerciseNotification,
    nowMillis: Long,
    systemElapsedNow: Long,
    redacted: Boolean = false,
) {
    val timer = SetTimer(
        token = exercise.token,
        workoutId = exercise.workoutId,
        exerciseId = exercise.exerciseId,
        catalogExerciseId = null,
        position = exercise.setNumber,
        startedAtMillis = exercise.startedAtMillis,
        goalAtMillis = exercise.goalAtMillis,
    )
    val readout = timer.readout(nowMillis)
    val openIntent = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .putExtra(EXTRA_WORKOUT_ID, exercise.workoutId)
        .putExtra(EXTRA_EXERCISE_ID, exercise.exerciseId)
    val openPending = PendingIntent.getActivity(
        context,
        10,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val stopIntent = Intent(context, SetTimerSignalService::class.java)
        .setAction(ACTION_STOP_EXERCISE_TIMER)
        .putExtra(EXTRA_TIMER_TOKEN, exercise.token)
    val stopPending = PendingIntent.getService(
        context,
        11,
        stopIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val subtitle = if (redacted) "Таймер упражнения" else
        formatTimerNotificationTitle(exercise.exerciseName, exercise.setNumber, exercise.totalSets)
    val bindViews: (Int, Boolean) -> RemoteViews = { layoutId, includeProgress ->
        RemoteViews(context.packageName, layoutId).apply {
            setTextViewText(R.id.notif_kind_label, "ТАЙМЕР")
            setTextViewText(R.id.notif_subtitle, subtitle)
            setOnClickPendingIntent(R.id.notif_action_stop, stopPending)
            setViewVisibility(R.id.notif_goal_pill, if (readout.isOvertime) View.VISIBLE else View.GONE)
            val goalAt = exercise.goalAtMillis
            when {
                goalAt == null -> {
                    val base = systemElapsedNow + (exercise.startedAtMillis - nowMillis)
                    setChronometer(R.id.notif_chronometer, base, null, true)
                    setChronometerCountDown(R.id.notif_chronometer, false)
                    if (includeProgress) {
                        setProgressBar(R.id.notif_progress, 100, (readout.progress * 100).toInt().coerceIn(5, 100), false)
                    }
                }
                readout.isOvertime -> {
                    val base = systemElapsedNow + (goalAt - nowMillis)
                    setChronometer(R.id.notif_chronometer, base, "+%s", true)
                    setChronometerCountDown(R.id.notif_chronometer, false)
                    if (includeProgress) {
                        setProgressBar(R.id.notif_progress, 100, 100, false)
                    }
                }
                else -> {
                    val base = systemElapsedNow + (goalAt - nowMillis)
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
    builder
        .setContentTitle(subtitle)
        .setContentText(formatExerciseNotificationText(readout))
        .setContentIntent(openPending)
        .setStyle(NotificationCompat.DecoratedCustomViewStyle())
        .setCustomContentView(bindViews(R.layout.notification_live_exercise_collapsed, false))
        .setCustomBigContentView(bindViews(R.layout.notification_live_exercise, true))
}

private fun applyRestNotification(
    context: Context,
    builder: NotificationCompat.Builder,
    rest: LiveRestNotification,
    nowMillis: Long,
    systemElapsedNow: Long,
    redacted: Boolean = false,
) {
    val remainingMillis = (rest.deadlineMillis - nowMillis).coerceAtLeast(0L)
    val remainingSec = ((remainingMillis + 999L) / 1_000L).toInt()
    val openIntent = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .putExtra(EXTRA_WORKOUT_ID, rest.workoutId)
    val openPending = PendingIntent.getActivity(
        context,
        20,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val plus30Pending = PendingIntent.getService(
        context,
        21,
        Intent(context, SetTimerSignalService::class.java).setAction(ACTION_REST_PLUS_30),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val resetPending = PendingIntent.getService(
        context,
        22,
        Intent(context, SetTimerSignalService::class.java).setAction(ACTION_REST_RESET),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val restSubtitle = if (redacted) "Таймер отдыха" else rest.exerciseName?.let { name ->
        if (rest.setNumber != null) {
            formatTimerNotificationTitle(name, rest.setNumber, rest.totalSets)
        } else {
            name
        }
    } ?: "Активная тренировка"
    val total = rest.totalDurationMillis.coerceAtLeast(1_000L)
    val restPct = ((remainingMillis.toFloat() / total.toFloat()) * 100f).toInt().coerceIn(0, 100)
    val base = systemElapsedNow + (rest.deadlineMillis - nowMillis)
    val bindViews: (Int, Boolean) -> RemoteViews = { layoutId, includeProgress ->
        RemoteViews(context.packageName, layoutId).apply {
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
    builder
        .setContentTitle("Таймер отдыха")
        .setContentText(formatRestNotificationText(remainingSec))
        .setContentIntent(openPending)
        .setStyle(NotificationCompat.DecoratedCustomViewStyle())
        .setCustomContentView(bindViews(R.layout.notification_live_rest_collapsed, false))
        .setCustomBigContentView(bindViews(R.layout.notification_live_rest, true))
}
