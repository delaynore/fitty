package com.delaynore.fitty.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.SystemSoundMode
import com.delaynore.fitty.domain.TimerSignalPlayer
import com.delaynore.fitty.domain.TonnageDisplayMode
import com.delaynore.fitty.domain.TimerSound
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.domain.WorkoutPreferencesStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
internal data class SettingsUiState(
    val restDefaultSeconds: Int = WorkoutPreferences.DEFAULT_REST_SECONDS,
    val restAutoStart: Boolean = true,
    val oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
    val timerSound: TimerSound = TimerSound.SOFT_CHIME,
    val timerVibrationEnabled: Boolean = true,
    val previewingSound: TimerSound? = null,
    val systemSoundMode: SystemSoundMode = SystemSoundMode.NORMAL,
    val readinessCheckInEnabled: Boolean = true,
    val loadPromptsEnabled: Boolean = true,
    val celebrateAchievementsEnabled: Boolean = true,
    val installedApp: InstalledApp = InstalledApp("", 0),
    val updateCheck: UpdateCheckState = UpdateCheckState.Idle,
    val updateInstall: UpdateInstallState = UpdateInstallState.Idle,
    val tonnageDisplayMode: TonnageDisplayMode = TonnageDisplayMode.BOTH,
)

internal class SettingsViewModel(
    private val preferencesStore: WorkoutPreferencesStore,
    private val updates: UpdateCoordinator,
    private val timerSignalPlayer: TimerSignalPlayer,
) : ViewModel() {
    private val previewingSound = MutableStateFlow<TimerSound?>(null)
    private val systemSoundMode = MutableStateFlow(timerSignalPlayer.currentSystemSoundMode())
    private var previewJob: Job? = null

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesStore.preferences,
        updates.uiState,
        previewingSound,
        systemSoundMode,
        ::buildUiState,
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = buildUiState(
            preferences = preferencesStore.preferences.value,
            updateState = updates.uiState.value,
            previewingSound = previewingSound.value,
            systemSoundMode = systemSoundMode.value,
        ),
    )

    fun setRestDefaultSeconds(seconds: Int) {
        preferencesStore.update {
            it.copy(restDefaultSeconds = WorkoutPreferences.normalizeRestSeconds(seconds))
        }
    }

    fun stepRestDefaultSeconds(deltaSteps: Int) {
        preferencesStore.update {
            it.copy(restDefaultSeconds = WorkoutPreferences.stepRestSeconds(it.restDefaultSeconds, deltaSteps))
        }
    }

    fun setRestAutoStart(enabled: Boolean) {
        preferencesStore.update { it.copy(restAutoStart = enabled) }
    }

    fun setTonnageDisplayMode(mode: TonnageDisplayMode) {
        preferencesStore.update { it.copy(tonnageDisplayMode = mode) }
    }

    fun setOneRmFormula(formula: OneRmFormula) {
        preferencesStore.update { it.copy(oneRmFormula = formula) }
    }

    fun selectTimerSound(sound: TimerSound) {
        preferencesStore.update { it.copy(timerSound = sound) }
        if (sound == TimerSound.NONE) {
            stopTimerSoundPreview()
            return
        }
        previewJob?.cancel()
        previewingSound.value = sound
        timerSignalPlayer.previewSound(sound)
        previewJob = viewModelScope.launch {
            delay(sound.durationMillis.toLong())
            previewingSound.value = null
        }
    }

    fun setTimerVibrationEnabled(enabled: Boolean) {
        preferencesStore.update { it.copy(timerVibrationEnabled = enabled) }
        if (enabled) {
            timerSignalPlayer.testVibration()
        }
    }

    fun refreshSystemSoundMode() {
        systemSoundMode.value = timerSignalPlayer.currentSystemSoundMode()
    }

    fun stopTimerSoundPreview() {
        previewJob?.cancel()
        previewJob = null
        previewingSound.value = null
        timerSignalPlayer.stop()
    }

    fun setReadinessCheckInEnabled(enabled: Boolean) {
        preferencesStore.update { it.copy(readinessCheckInEnabled = enabled) }
    }

    fun setLoadPromptsEnabled(enabled: Boolean) {
        preferencesStore.update { it.copy(loadPromptsEnabled = enabled) }
    }

    fun setCelebrateAchievementsEnabled(enabled: Boolean) {
        preferencesStore.update { it.copy(celebrateAchievementsEnabled = enabled) }
    }

    fun checkForUpdate() = updates.checkForUpdate()
    fun startUpdate() = updates.startUpdate()
    fun confirmDownload() = updates.confirmDownload()
    fun dismissWarning() = updates.dismissWarning()
    fun cancelDownload() = updates.cancelDownload()
    fun continueInstallation() = updates.continueInstallation()

    override fun onCleared() {
        stopTimerSoundPreview()
    }

    private fun buildUiState(
        preferences: WorkoutPreferences,
        updateState: UpdateUiState,
        previewingSound: TimerSound?,
        systemSoundMode: SystemSoundMode,
    ) = SettingsUiState(
        restDefaultSeconds = preferences.restDefaultSeconds,
        restAutoStart = preferences.restAutoStart,
        oneRmFormula = preferences.oneRmFormula,
        tonnageDisplayMode = preferences.tonnageDisplayMode,
        timerSound = preferences.timerSound,
        timerVibrationEnabled = preferences.timerVibrationEnabled,
        previewingSound = previewingSound,
        systemSoundMode = systemSoundMode,
        readinessCheckInEnabled = preferences.readinessCheckInEnabled,
        loadPromptsEnabled = preferences.loadPromptsEnabled,
        celebrateAchievementsEnabled = preferences.celebrateAchievementsEnabled,
        installedApp = updateState.installedApp,
        updateCheck = updateState.updateCheck,
        updateInstall = updateState.updateInstall,
    )
}
