package com.delaynore.fitty.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

internal enum class AnalyticsMode {
    WEEK,
    DYNAMICS,
}

internal data class AnalyticsUiState(
    val isLoading: Boolean = true,
    val hasCompletedWorkouts: Boolean = false,
    val mode: AnalyticsMode = AnalyticsMode.WEEK,
)

internal class AnalyticsViewModel(
    workouts: WorkoutsRepository,
) : ViewModel() {
    private val selectedMode = MutableStateFlow(AnalyticsMode.WEEK)

    private val hasCompletedWorkouts = workouts.history
        .map { history -> history.any { it.finishedAtMillis != null } }
        .distinctUntilChanged()

    val uiState: StateFlow<AnalyticsUiState> = combine(
        hasCompletedWorkouts,
        selectedMode,
    ) { hasCompleted, mode ->
        AnalyticsUiState(
            isLoading = false,
            hasCompletedWorkouts = hasCompleted,
            mode = mode,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AnalyticsUiState(),
    )

    fun selectMode(mode: AnalyticsMode) {
        selectedMode.value = mode
    }
}
