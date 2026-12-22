package com.delaynore.fitty

import android.app.Application
import android.os.Bundle
import android.os.SystemClock
import androidx.room.Room
import com.delaynore.fitty.data.documents.readConsentRequirements
import com.delaynore.fitty.data.local.DemoDatasetSeeder
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.updates.GitHubUpdateService
import com.delaynore.fitty.data.updates.ReleaseHistoryCache
import com.delaynore.fitty.data.updates.ReleaseHistoryRepository
import com.delaynore.fitty.data.updates.UpdateService
import com.delaynore.fitty.domain.TimerSignalPlayer
import com.delaynore.fitty.platform.ConsentAccess
import com.delaynore.fitty.platform.DemoModeStore
import com.delaynore.fitty.platform.achievements.SharedPreferencesAchievementCelebrationMarkersStore
import com.delaynore.fitty.platform.updates.AndroidUpdateInstaller
import com.delaynore.fitty.platform.updates.SharedPreferencesUpdateAttemptStore
import com.delaynore.fitty.platform.updates.UpdateInstaller
import com.delaynore.fitty.platform.workout.AndroidTimerSignalPlayer
import com.delaynore.fitty.platform.workout.SetTimerSignals
import com.delaynore.fitty.platform.workout.SharedPreferencesWorkoutPreferencesStore
import com.delaynore.fitty.platform.workout.SharedPreferencesWorkoutTimerStore
import com.delaynore.fitty.ui.analytics.InteractiveMuscleMapViewportSlot
import com.delaynore.fitty.ui.analytics.MuscleMapViewport
import com.delaynore.fitty.ui.analytics.MuscleMapViewportSlot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.IOException

open class FittyApplication : Application() {
    internal open val databaseName = DATABASE_NAME
    internal val consentAccess by lazy {
        val requirements = try {
            assets.readConsentRequirements()
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        }
        ConsentAccess(this, requirements)
    }

    private val demoModeStore by lazy { DemoModeStore(this, databaseName) }
    internal val isDemoModeEnabled: Boolean
        get() = demoModeStore.isEnabled
    internal val activeDatabaseName: String
        get() = if (isDemoModeEnabled) demoDatabaseName else databaseName
    private val demoDatabaseName: String
        get() = "$databaseName.demo"

    private val signalScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var fallbackTimerSignalPlayer: TimerSignalPlayer? = null
    private var container: AppContainer? = null

    internal fun appContainer(restoredState: Bundle?): AppContainer =
        container ?: AppContainer(this, restoredState).also { container = it }

    private var room: FittyDatabase? = null

    internal val database: FittyDatabase
        get() = room ?: buildDatabase().also { room = it }

    internal open fun buildDatabase(): FittyDatabase =
        FittyDatabase.configureBuilder(
            Room.databaseBuilder(this, FittyDatabase::class.java, activeDatabaseName),
        ).build()

    internal suspend fun setDemoModeEnabled(enabled: Boolean) {
        if (isDemoModeEnabled == enabled) return
        closeDatabase()
        clearDemoStorage()
        demoModeStore.isEnabled = enabled
        if (enabled) {
            withContext(Dispatchers.IO) {
                DemoDatasetSeeder.seed(database)
            }
        }
    }

    internal suspend fun resetDemoData() {
        if (!isDemoModeEnabled) return
        closeDatabase()
        clearDemoStorage()
        withContext(Dispatchers.IO) {
            DemoDatasetSeeder.seed(database)
        }
    }

    private fun clearDemoStorage() {
        SharedPreferencesWorkoutPreferencesStore.clear(this, demoDatabaseName)
        SharedPreferencesWorkoutTimerStore.clear(this, demoDatabaseName)
        SharedPreferencesAchievementCelebrationMarkersStore.clear(this, demoDatabaseName)
        deleteDatabase(demoDatabaseName)
    }

    internal open fun workoutTimerElapsedRealtime(): Long = SystemClock.elapsedRealtime()

    internal val setTimerSignals by lazy {
        SetTimerSignals(
            context = this,
            fallbackScope = signalScope,
            nowMillis = ::workoutTimerElapsedRealtime,
            awaitDeadline = ::awaitSetTimerDeadline,
            playSignal = ::playSetTimerSignal,
        )
    }

    internal open suspend fun awaitSetTimerDeadline(deadlineMillis: Long) {
        var remainingMillis = deadlineMillis - workoutTimerElapsedRealtime()
        while (remainingMillis > 0L) {
            delay(remainingMillis)
            remainingMillis = deadlineMillis - workoutTimerElapsedRealtime()
        }
    }

    internal open suspend fun playSetTimerSignal() {
        val currentContainer = container
        if (currentContainer != null) {
            currentContainer.timerSignalPlayer.playTimerSignal(currentContainer.workoutPreferences.preferences.value)
        } else {
            val prefs = SharedPreferencesWorkoutPreferencesStore(this, activeDatabaseName).preferences.value
            val player = fallbackTimerSignalPlayer ?: createTimerSignalPlayer(signalScope).also {
                fallbackTimerSignalPlayer = it
            }
            player.playTimerSignal(prefs)
        }
    }

    internal open fun createTimerSignalPlayer(scope: CoroutineScope): TimerSignalPlayer =
        AndroidTimerSignalPlayer(this, scope)

    internal open val updateService: UpdateService by lazy { GitHubUpdateService(this) }
    internal open val releaseHistoryRepository: ReleaseHistoryRepository by lazy {
        ReleaseHistoryRepository(
            readBundled = { channel ->
                assets.open("${channel.historyFileStem}.json").bufferedReader().use { it.readText() }
            },
            cache = ReleaseHistoryCache(filesDir.resolve("release-history")),
        )
    }
    internal val updateAttemptStore by lazy { SharedPreferencesUpdateAttemptStore(this, databaseName) }
    internal open val updateInstaller: UpdateInstaller by lazy { AndroidUpdateInstaller(this, updateAttemptStore) }

    internal open val muscleMapPreviewViewport: MuscleMapViewportSlot = { zoneLoads, facing, modifier ->
        MuscleMapViewport(zoneLoads = zoneLoads, facing = facing, modifier = modifier)
    }

    internal open val muscleMapInteractiveViewport: InteractiveMuscleMapViewportSlot =
        { zoneLoads, facing, cameraState, selectedZone, onNodePicked, modifier ->
            MuscleMapViewport(
                zoneLoads = zoneLoads,
                facing = facing,
                modifier = modifier,
                cameraState = cameraState,
                selectedZone = selectedZone,
                onNodePicked = onNodePicked,
            )
        }

    internal fun clearAppContainer() {
        fallbackTimerSignalPlayer?.stop()
        container?.close()
        container = null
    }

    internal fun closeDatabase() {
        clearAppContainer()
        room?.close()
        room = null
    }

    internal fun deleteDatabase() {
        closeDatabase()
        clearDemoStorage()
        DemoModeStore.clear(this, databaseName)
        SharedPreferencesUpdateAttemptStore.clear(this, databaseName)
        SharedPreferencesWorkoutPreferencesStore.clear(this, databaseName)
        SharedPreferencesWorkoutTimerStore.clear(this, databaseName)
        SharedPreferencesAchievementCelebrationMarkersStore.clear(this, databaseName)
        deleteDatabase(databaseName)
    }

    companion object { internal const val DATABASE_NAME = "fitty.db" }
}
