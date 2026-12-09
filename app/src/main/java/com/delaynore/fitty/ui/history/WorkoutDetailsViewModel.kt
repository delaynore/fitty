package com.delaynore.fitty.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.HistorySetDraft
import com.delaynore.fitty.ui.launchPersistenceSave
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

internal data class WorkoutDetails(val workout: WorkoutSession?)

internal data class WorkoutDetailsUiState(
    val workoutId: Long? = null,
    val details: WorkoutDetails? = null,
    val saving: Boolean = false,
    val error: String? = null,
    val editingSetId: Long? = null,
    val confirmingDeleteWorkout: Boolean = false,
)

internal class WorkoutDetailsViewModel(
    private val workoutId: Long,
    private val workouts: WorkoutsRepository,
) : ViewModel() {
    private val localState = MutableStateFlow(WorkoutDetailsUiState(workoutId = workoutId))
    val uiState = combine(workouts.observeWorkout(workoutId), localState) { session, local ->
        local.copy(details = WorkoutDetails(session?.takeIf { it.summary.finishedAtMillis != null }))
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        WorkoutDetailsUiState(workoutId = workoutId),
    )

    fun clearError() {
        localState.update { it.copy(error = null) }
    }

    fun openSetEditor(id: Long) {
        localState.update { it.copy(editingSetId = id, confirmingDeleteWorkout = false, error = null) }
    }

    fun closeSetEditor() {
        localState.update { it.copy(editingSetId = null, error = null) }
    }

    fun openDeleteWorkoutConfirmation() {
        localState.update { it.copy(editingSetId = null, confirmingDeleteWorkout = true, error = null) }
    }

    fun closeDeleteWorkoutConfirmation() {
        localState.update { state ->
            if (state.saving) state else state.copy(confirmingDeleteWorkout = false, error = null)
        }
    }

    fun saveSet(set: LoggedSet, draft: HistorySetDraft) {
        val result = draft.result() ?: return
        changeHistory("Не удалось сохранить подход") {
            workouts.updateCompletedSet(workoutId, set.id, result)
        }
    }

    fun deleteSet(setId: Long) {
        changeHistory("Не удалось удалить подход") { workouts.deleteCompletedSet(workoutId, setId) }
    }

    fun deleteWorkout() {
        changeHistory("Не удалось удалить тренировку") { workouts.deleteCompletedWorkout(workoutId) }
    }

    private fun changeHistory(failureMessage: String, change: suspend () -> Boolean) {
        viewModelScope.launchPersistenceSave(
            state = localState,
            isBusy = { it.saving },
            onStart = { it.copy(saving = true, error = null) },
            onFailure = { it.copy(error = failureMessage) },
            onFinish = { it.copy(saving = false) },
        ) {
            change().also { success ->
                if (success) localState.update { it.copy(editingSetId = null, confirmingDeleteWorkout = false) }
            }
        }
    }
}
