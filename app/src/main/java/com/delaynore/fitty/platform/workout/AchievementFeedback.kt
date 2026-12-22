package com.delaynore.fitty.platform.workout

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings

private const val ACHIEVEMENT_VIBRATION_DURATION_MS = 40L

internal fun isSystemAnimationEnabled(context: Context): Boolean =
    try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) > 0f
    } catch (_: Exception) {
        true
    }

internal fun triggerAchievementVibration(context: Context) {
    val appContext = context.applicationContext ?: context
    try {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Vibrator::class.java)
        } ?: return
        if (!vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(
                VibrationEffect.createOneShot(
                    ACHIEVEMENT_VIBRATION_DURATION_MS,
                    VibrationEffect.DEFAULT_AMPLITUDE,
                ),
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(ACHIEVEMENT_VIBRATION_DURATION_MS)
        }
    } catch (_: Exception) {
    }
}
