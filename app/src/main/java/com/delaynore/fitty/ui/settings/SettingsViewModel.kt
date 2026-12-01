package com.delaynore.fitty.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.domain.WorkoutPreferencesStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

@Immutable
internal data class SettingsUiState(
    val restDefaultSeconds: Int = WorkoutPreferences.DEFAULT_REST_SECONDS,
    val restAutoStart: Boolean = true,
    val oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
    val readinessCheckInEnabled: Boolean = true,
    val loadPromptsEnabled: Boolean = true,
    val installedApp: InstalledApp = InstalledApp("", 0),
    val updateCheck: UpdateCheckState = UpdateCheckState.Idle,
    val updateInstall: UpdateInstallState = UpdateInstallState.Idle,
)

internal class SettingsViewModel(
    private val preferencesStore: WorkoutPreferencesStore,
    private val updates: UpdateCoordinator,
) : ViewModel() {
    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesStore.preferences,
        updates.uiState,
        ::buildUiState,
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = buildUiState(preferencesStore.preferences.value, updates.uiState.value),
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

    fun setOneRmFormula(formula: OneRmFormula) {
        preferencesStore.update { it.copy(oneRmFormula = formula) }
    }

    fun setReadinessCheckInEnabled(enabled: Boolean) {
        preferencesStore.update { it.copy(readinessCheckInEnabled = enabled) }
    }

    fun setLoadPromptsEnabled(enabled: Boolean) {
        preferencesStore.update { it.copy(loadPromptsEnabled = enabled) }
    }

    fun checkForUpdate() = updates.checkForUpdate()
    fun startUpdate(hasUnsavedInput: Boolean = false) = updates.startUpdate(hasUnsavedInput)
    fun confirmDownload() = updates.confirmDownload()
    fun dismissWarning() = updates.dismissWarning()
    fun cancelDownload() = updates.cancelDownload()
    fun continueInstallation() = updates.continueInstallation()

    private fun buildUiState(
        preferences: WorkoutPreferences,
        updateState: UpdateUiState,
    ) = SettingsUiState(
        restDefaultSeconds = preferences.restDefaultSeconds,
        restAutoStart = preferences.restAutoStart,
        oneRmFormula = preferences.oneRmFormula,
        readinessCheckInEnabled = preferences.readinessCheckInEnabled,
        loadPromptsEnabled = preferences.loadPromptsEnabled,
        installedApp = updateState.installedApp,
        updateCheck = updateState.updateCheck,
        updateInstall = updateState.updateInstall,
    )
}
