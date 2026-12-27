package com.delaynore.fitty

import android.os.Bundle
import android.provider.Settings
import androidx.core.content.pm.PackageInfoCompat
import com.delaynore.fitty.data.exercises.RoomExerciseCatalogRepository
import com.delaynore.fitty.data.measurements.RoomBodyMeasurementsRepository
import com.delaynore.fitty.data.programs.RoomProgramsRepository
import com.delaynore.fitty.data.workouts.RoomWorkoutsRepository
import com.delaynore.fitty.ui.analytics.AnalyticsDynamicsHandoff
import com.delaynore.fitty.ui.analytics.AnalyticsWeekSelection
import com.delaynore.fitty.ui.settings.InstalledApp
import com.delaynore.fitty.ui.settings.UpdateCoordinator
import com.delaynore.fitty.ui.workout.ActiveWorkoutState
import com.delaynore.fitty.domain.AchievementCelebrationMarkersStore
import com.delaynore.fitty.domain.TimerSignalPlayer
import com.delaynore.fitty.domain.WorkoutPreferencesStore
import com.delaynore.fitty.platform.achievements.SharedPreferencesAchievementCelebrationMarkersStore
import com.delaynore.fitty.platform.updates.PostUpdateNotesStore
import com.delaynore.fitty.platform.updates.getPackageInfoCompat
import com.delaynore.fitty.platform.workout.SharedPreferencesWorkoutPreferencesStore
import com.delaynore.fitty.platform.workout.SharedPreferencesWorkoutTimerStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

internal class AppContainer(application: FittyApplication, restoredState: Bundle?) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val exporter = com.delaynore.fitty.data.export.TrainingDataExporter(application.database, application.contentResolver)
    val programs = RoomProgramsRepository(application.database)
    val workouts = RoomWorkoutsRepository(application.database)
    val catalog = RoomExerciseCatalogRepository(application.database)
    val bodyMeasurements = RoomBodyMeasurementsRepository(application.database)
    val analyticsWeekSelection = AnalyticsWeekSelection()
    val analyticsDynamicsHandoff = AnalyticsDynamicsHandoff()
    val workoutPreferences: WorkoutPreferencesStore =
        SharedPreferencesWorkoutPreferencesStore(application, application.activeDatabaseName)
    val achievementMarkers: AchievementCelebrationMarkersStore =
        SharedPreferencesAchievementCelebrationMarkersStore(application, application.activeDatabaseName)
    val timerSignalPlayer: TimerSignalPlayer = application.createTimerSignalPlayer(scope)
    val updateInstaller = application.updateInstaller
    val releaseHistory by lazy { application.releaseHistoryRepository }
    private val packageInfo by lazy { application.packageManager.getPackageInfoCompat(application.packageName) }
    val postUpdateNotes by lazy { PostUpdateNotesStore(application, packageInfo) }

    val updates by lazy {
        UpdateCoordinator(
            InstalledApp(packageInfo.versionName.orEmpty(), PackageInfoCompat.getLongVersionCode(packageInfo)),
            application.updateService,
            application.updateInstaller,
            application.updateAttemptStore,
            workouts,
            scope,
            restoredState?.getString("pendingUpdatePermission"),
            restoredState?.getLong("pendingUpdatePermissionVersion")?.takeIf { it > 0 },
        )
    }

    val activeWorkout = ActiveWorkoutState(
        workouts = workouts,
        bootCount = Settings.Global.getInt(application.contentResolver, Settings.Global.BOOT_COUNT, -1),
        timerClock = application::workoutTimerElapsedRealtime,
        setTimerSignals = application.setTimerSignals,
        scope = scope,
        timerStore = SharedPreferencesWorkoutTimerStore(application, application.activeDatabaseName),
        preferencesStore = workoutPreferences,
        onWorkoutFinished = analyticsWeekSelection::resetToCurrent,
        bodyMeasurements = bodyMeasurements,
    )

    fun saveState() = Bundle().apply {
        putString("pendingUpdatePermission", updates.pendingPermissionPath)
        updates.pendingPermissionVersionCode?.let { putLong("pendingUpdatePermissionVersion", it) }
    }

    fun close() {
        timerSignalPlayer.stop()
        scope.cancel()
    }
}
