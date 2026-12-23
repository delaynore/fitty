package com.delaynore.fitty.ui.settings

import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.updates.InstallSession
import com.delaynore.fitty.data.updates.UpdateAttempt
import com.delaynore.fitty.data.updates.UpdateAttemptStore
import com.delaynore.fitty.data.updates.UpdateCheckResult
import com.delaynore.fitty.data.updates.UpdateDownloadResult
import com.delaynore.fitty.data.updates.UpdateService
import com.delaynore.fitty.data.updates.UpdateSessionManager
import com.delaynore.fitty.data.workouts.CompletedSetDeletion
import com.delaynore.fitty.data.workouts.InProgressWorkout
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.RemovedWorkoutSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.FakeTimerSignalPlayer
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.SystemSoundMode
import com.delaynore.fitty.domain.TimerSound
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.ui.formatTimerSignalSummary
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialStateReflectsDefaultPreferencesAndInstalledApp() = runTest(testDispatcher) {
        val store = InMemoryWorkoutPreferencesStore()
        val viewModel = createViewModel(store, this)

        assertEquals(120, viewModel.uiState.value.restDefaultSeconds)
        assertTrue(viewModel.uiState.value.restAutoStart)
        assertEquals(OneRmFormula.EPLEY, viewModel.uiState.value.oneRmFormula)
        assertEquals(TimerSound.SOFT_CHIME, viewModel.uiState.value.timerSound)
        assertTrue(viewModel.uiState.value.timerVibrationEnabled)
        assertNull(viewModel.uiState.value.previewingSound)
        assertEquals(SystemSoundMode.NORMAL, viewModel.uiState.value.systemSoundMode)
        assertTrue(viewModel.uiState.value.readinessCheckInEnabled)
        assertTrue(viewModel.uiState.value.loadPromptsEnabled)
        assertTrue(viewModel.uiState.value.celebrateAchievementsEnabled)
        assertEquals(InstalledApp("2.0", 20), viewModel.uiState.value.installedApp)
    }

    @Test
    fun updatingRestTimerClampsStepsAndPersistsAutoStart() = runTest(testDispatcher) {
        val store = InMemoryWorkoutPreferencesStore()
        val viewModel = createViewModel(store, this)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.stepRestDefaultSeconds(1)
        advanceUntilIdle()
        assertEquals(135, store.preferences.value.restDefaultSeconds)
        assertEquals(135, viewModel.uiState.value.restDefaultSeconds)

        viewModel.setRestDefaultSeconds(60)
        advanceUntilIdle()
        assertEquals(60, viewModel.uiState.value.restDefaultSeconds)

        viewModel.setRestDefaultSeconds(15)
        viewModel.stepRestDefaultSeconds(-1)
        advanceUntilIdle()
        assertEquals(15, viewModel.uiState.value.restDefaultSeconds)

        viewModel.setRestDefaultSeconds(600)
        viewModel.stepRestDefaultSeconds(1)
        advanceUntilIdle()
        assertEquals(600, viewModel.uiState.value.restDefaultSeconds)

        viewModel.setRestAutoStart(false)
        advanceUntilIdle()
        assertFalse(store.preferences.value.restAutoStart)
        assertFalse(viewModel.uiState.value.restAutoStart)

        collectJob.cancel()
    }

    @Test
    fun selectingOneRmFormulaUpdatesStoreAndUiState() = runTest(testDispatcher) {
        val store = InMemoryWorkoutPreferencesStore()
        val viewModel = createViewModel(store, this)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.setOneRmFormula(OneRmFormula.WATHAN)
        advanceUntilIdle()
        assertEquals(OneRmFormula.WATHAN, store.preferences.value.oneRmFormula)
        assertEquals(OneRmFormula.WATHAN, viewModel.uiState.value.oneRmFormula)

        viewModel.setOneRmFormula(OneRmFormula.BRZYCKI)
        advanceUntilIdle()
        assertEquals(OneRmFormula.BRZYCKI, store.preferences.value.oneRmFormula)
        assertEquals(OneRmFormula.BRZYCKI, viewModel.uiState.value.oneRmFormula)

        collectJob.cancel()
    }

    @Test
    fun togglingPreferencesUpdatesStoreAndUiState() = runTest(testDispatcher) {
        val store = InMemoryWorkoutPreferencesStore()
        val viewModel = createViewModel(store, this)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.setReadinessCheckInEnabled(false)
        viewModel.setLoadPromptsEnabled(false)
        viewModel.setCelebrateAchievementsEnabled(false)
        advanceUntilIdle()

        assertFalse(store.preferences.value.readinessCheckInEnabled)
        assertFalse(store.preferences.value.loadPromptsEnabled)
        assertFalse(store.preferences.value.celebrateAchievementsEnabled)
        assertFalse(viewModel.uiState.value.readinessCheckInEnabled)
        assertFalse(viewModel.uiState.value.loadPromptsEnabled)
        assertFalse(viewModel.uiState.value.celebrateAchievementsEnabled)

        viewModel.setReadinessCheckInEnabled(true)
        viewModel.setCelebrateAchievementsEnabled(true)
        advanceUntilIdle()

        assertTrue(store.preferences.value.readinessCheckInEnabled)
        assertTrue(viewModel.uiState.value.readinessCheckInEnabled)
        assertFalse(viewModel.uiState.value.loadPromptsEnabled)
        assertTrue(store.preferences.value.celebrateAchievementsEnabled)
        assertTrue(viewModel.uiState.value.celebrateAchievementsEnabled)

        collectJob.cancel()
    }

    @Test
    fun externalPreferenceChangesPropagateToUiState() = runTest(testDispatcher) {
        val store = InMemoryWorkoutPreferencesStore(
            WorkoutPreferences(readinessCheckInEnabled = false, loadPromptsEnabled = true),
        )
        val viewModel = createViewModel(store, this)
        val collectJob = launch { viewModel.uiState.collect {} }

        assertFalse(viewModel.uiState.value.readinessCheckInEnabled)
        assertTrue(viewModel.uiState.value.loadPromptsEnabled)

        store.update { it.copy(loadPromptsEnabled = false) }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.loadPromptsEnabled)
        collectJob.cancel()
    }

    @Test
    fun checkForUpdateDelegatesToCoordinatorAndReflectsResult() = runTest(testDispatcher) {
        val store = InMemoryWorkoutPreferencesStore()
        val viewModel = createViewModel(store, this)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.checkForUpdate()
        advanceUntilIdle()

        assertEquals(UpdateCheckState.Checked(UpdateCheckResult.UpToDate), viewModel.uiState.value.updateCheck)
        collectJob.cancel()
    }

    @Test
    fun selectingTimerSoundPersistsAndPreviewsForSoundDuration() = runTest(testDispatcher) {
        val store = InMemoryWorkoutPreferencesStore()
        val player = FakeTimerSignalPlayer()
        val viewModel = createViewModel(store, this, player)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.selectTimerSound(TimerSound.GONG)
        runCurrent()

        assertEquals(TimerSound.GONG, store.preferences.value.timerSound)
        assertEquals(TimerSound.GONG, viewModel.uiState.value.timerSound)
        assertEquals(TimerSound.GONG, viewModel.uiState.value.previewingSound)
        assertEquals(listOf(TimerSound.GONG), player.previewedSounds)

        advanceTimeBy(TimerSound.GONG.durationMillis.toLong() - 1)
        runCurrent()
        assertEquals(TimerSound.GONG, viewModel.uiState.value.previewingSound)

        advanceTimeBy(1)
        runCurrent()
        assertNull(viewModel.uiState.value.previewingSound)

        collectJob.cancel()
    }

    @Test
    fun selectingNoneStopsPreviewWithoutPlayingSound() = runTest(testDispatcher) {
        val store = InMemoryWorkoutPreferencesStore()
        val player = FakeTimerSignalPlayer()
        val viewModel = createViewModel(store, this, player)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.selectTimerSound(TimerSound.DOUBLE_BEEP)
        runCurrent()
        assertEquals(TimerSound.DOUBLE_BEEP, viewModel.uiState.value.previewingSound)

        viewModel.selectTimerSound(TimerSound.NONE)
        runCurrent()

        assertEquals(TimerSound.NONE, store.preferences.value.timerSound)
        assertEquals(TimerSound.NONE, viewModel.uiState.value.timerSound)
        assertNull(viewModel.uiState.value.previewingSound)
        assertEquals(listOf(TimerSound.DOUBLE_BEEP), player.previewedSounds)
        assertEquals(1, player.stopCount)

        collectJob.cancel()
    }

    @Test
    fun togglingTimerVibrationRunsTestVibrationOnlyWhenEnabled() = runTest(testDispatcher) {
        val store = InMemoryWorkoutPreferencesStore()
        val player = FakeTimerSignalPlayer()
        val viewModel = createViewModel(store, this, player)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.setTimerVibrationEnabled(false)
        runCurrent()
        assertFalse(store.preferences.value.timerVibrationEnabled)
        assertFalse(viewModel.uiState.value.timerVibrationEnabled)
        assertEquals(0, player.testVibrationCount)

        viewModel.setTimerVibrationEnabled(true)
        runCurrent()
        assertTrue(store.preferences.value.timerVibrationEnabled)
        assertTrue(viewModel.uiState.value.timerVibrationEnabled)
        assertEquals(1, player.testVibrationCount)

        collectJob.cancel()
    }

    @Test
    fun refreshSystemSoundModeAndStopPreviewUpdateUiState() = runTest(testDispatcher) {
        val store = InMemoryWorkoutPreferencesStore()
        val player = FakeTimerSignalPlayer(SystemSoundMode.NORMAL)
        val viewModel = createViewModel(store, this, player)
        val collectJob = launch { viewModel.uiState.collect {} }

        player.systemSoundMode = SystemSoundMode.VIBRATE
        viewModel.refreshSystemSoundMode()
        runCurrent()
        assertEquals(SystemSoundMode.VIBRATE, viewModel.uiState.value.systemSoundMode)

        viewModel.selectTimerSound(TimerSound.BRIGHT_CHORD)
        runCurrent()
        assertEquals(TimerSound.BRIGHT_CHORD, viewModel.uiState.value.previewingSound)

        viewModel.stopTimerSoundPreview()
        runCurrent()
        assertNull(viewModel.uiState.value.previewingSound)
        assertEquals(1, player.stopCount)

        collectJob.cancel()
    }

    @Test
    fun formatTimerSignalSummaryCoversAllModes() {
        assertEquals("Мягкий звон · вибро", formatTimerSignalSummary(TimerSound.SOFT_CHIME, true))
        assertEquals("Гонг · вибро", formatTimerSignalSummary(TimerSound.GONG, true))
        assertEquals("Гонг", formatTimerSignalSummary(TimerSound.GONG, false))
        assertEquals("Только вибрация", formatTimerSignalSummary(TimerSound.NONE, true))
        assertEquals("Без сигнала", formatTimerSignalSummary(TimerSound.NONE, false))
    }

    private fun createViewModel(
        store: InMemoryWorkoutPreferencesStore,
        scope: TestScope,
        timerSignalPlayer: FakeTimerSignalPlayer = FakeTimerSignalPlayer(),
    ): SettingsViewModel {
        val coordinator = UpdateCoordinator(
            installedApp = InstalledApp("2.0", 20),
            updateService = StubUpdateService(),
            installer = StubSessionManager(),
            attempts = StubAttemptStore(),
            workouts = StubWorkoutsRepository(),
            scope = scope.backgroundScope,
        )
        return SettingsViewModel(store, coordinator, timerSignalPlayer)
    }
}

private class StubUpdateService : UpdateService {
    override suspend fun checkForUpdate(installedVersionCode: Long) = UpdateCheckResult.UpToDate
    override suspend fun download(
        update: com.delaynore.fitty.data.updates.FittyUpdate,
        installedVersionCode: Long,
        onProgress: (Int) -> Unit,
    ): UpdateDownloadResult = UpdateDownloadResult.Downloaded(File("stub.apk"))
    override suspend fun pruneAbandonedDownloads(pendingPermissionApk: File?) = Unit
}

private class StubSessionManager : UpdateSessionManager {
    override val sessionUpdates = MutableSharedFlow<Unit>()
    override fun canRequestInstall() = true
    override suspend fun commitInstall(apk: File, expectedVersionCode: Long) = InstallSession(1, 1)
    override suspend fun abandonSession(sessionId: Int) = Unit
    override fun hasSession(sessionId: Int) = false
    override fun hasConfirmation(sessionId: Int, requestId: Long) = false
}

private class StubAttemptStore : UpdateAttemptStore {
    override fun read() = null
    override fun write(attempt: UpdateAttempt) = Unit
    override fun clear() = Unit
}

private class StubWorkoutsRepository : WorkoutsRepository {
    override val inProgressWorkout: Flow<InProgressWorkout?> = flowOf(null)
    override val history: Flow<List<WorkoutSummary>> = flowOf(emptyList())
    override suspend fun hasInProgressWorkout() = false
    override suspend fun startWorkout(
        dayId: Long,
        weekVariant: TrainingWeekVariant?,
        activeLighteningMode: SessionLighteningMode?,
    ): Long? = null
    override fun observeWorkout(id: Long): Flow<WorkoutSession?> = emptyFlow()
    override suspend fun logSet(sessionId: Long, expectedExercise: WorkoutExercise, set: LoggedSet) = false
    override suspend fun replaceExercise(
        sessionId: Long,
        exerciseId: Long,
        replacement: CatalogExercise,
    ) = false
    override suspend fun revertWorkoutExercise(sessionId: Long, exerciseId: Long) = false
    override suspend fun updateInProgressSet(sessionId: Long, exerciseId: Long, set: LoggedSet) = false
    override suspend fun clearInProgressSet(sessionId: Long, expectedExercise: WorkoutExercise, position: Int) = false
    override suspend fun removeSetPosition(
        sessionId: Long,
        expectedExercise: WorkoutExercise,
        position: Int,
        isRecorded: Boolean,
    ): RemovedWorkoutSet? = null
    override suspend fun restoreSetPosition(
        sessionId: Long,
        exerciseId: Long,
        position: Int,
        set: LoggedSet?,
    ) = false
    override suspend fun finishWorkout(sessionId: Long) = false
    override suspend fun cancelWorkout(sessionId: Long) = false
    override suspend fun updateCompletedSet(
        sessionId: Long,
        setId: Long,
        result: SetResult,
        calculatorBaseKg: Double?,
        calculatorPerSideKg: Double?,
    ) = false
    override suspend fun deleteCompletedSetWithUndo(sessionId: Long, setId: Long): CompletedSetDeletion? = null
    override suspend fun restoreCompletedSet(deletion: CompletedSetDeletion) = false
    override suspend fun deleteCompletedWorkout(sessionId: Long) = false
    override suspend fun variantCalculatorBaseKg(catalogVariantId: String): Double? = null
    override suspend fun saveVariantCalculatorBaseKg(catalogVariantId: String, baseKg: Double) = Unit
    override suspend fun completedWorkoutsForVariant(
        catalogExerciseId: String,
        catalogVariantId: String,
        includeLegacyBaseWithoutVariantId: Boolean,
        newParticipation: com.delaynore.fitty.domain.BodyWeightParticipation?,
    ): List<WorkoutSummary> = emptyList()
    override suspend fun refreshHistoryMarkupForVariant(
        catalogExerciseId: String,
        catalogVariantId: String,
        includeLegacyBaseWithoutVariantId: Boolean,
        markup: com.delaynore.fitty.data.workouts.VariantMarkupUpdate,
        sessionIds: Set<Long>?,
    ): Int = 0
    override suspend fun updateExerciseStartingResistanceMode(
        sessionId: Long,
        exerciseId: Long,
        mode: com.delaynore.fitty.domain.MachineStartingResistanceMode,
    ): Boolean = false
    override suspend fun updateCompletedExerciseSnapshot(
        sessionId: Long,
        exerciseId: Long,
        edit: com.delaynore.fitty.data.workouts.CompletedExerciseSnapshotEdit,
    ): Boolean = false
    override suspend fun changeCompletedExerciseVariant(
        sessionId: Long,
        exerciseId: Long,
        replacement: CatalogExercise,
        updatedSets: Map<Long, SetResult>,
    ): Boolean = false
    override suspend fun completedPlatesOnlyEntriesForVariant(
        catalogExerciseId: String?,
        catalogVariantId: String?,
    ): List<com.delaynore.fitty.data.workouts.CompletedPlatesOnlyEntry> = emptyList()
    override suspend fun convertPlatesOnlyExercisesToFullWeight(
        exerciseIds: Set<Long>,
        startingResistanceKg: Double,
    ): Int = 0
}
