package com.delaynore.fitty.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.workouts.CompletedSetDeletion
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.HistorySetDraft
import com.delaynore.fitty.ui.UNDO_SNACKBAR_DURATION_MS
import com.delaynore.fitty.ui.launchPersistenceSave
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class WorkoutDetails(val workout: WorkoutSession?)

internal class PendingHistorySetUndo(val exerciseName: String, val deletion: CompletedSetDeletion)

internal data class WorkoutDetailsUiState(
    val workoutId: Long? = null,
    val details: WorkoutDetails? = null,
    val saving: Boolean = false,
    val error: String? = null,
    val editingSetId: Long? = null,
    val confirmingDeleteWorkout: Boolean = false,
    val pendingSetUndo: PendingHistorySetUndo? = null,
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
        localState.update {
            it.copy(editingSetId = id, confirmingDeleteWorkout = false, error = null, pendingSetUndo = null)
        }
    }

    fun closeSetEditor() {
        localState.update { it.copy(editingSetId = null, error = null) }
    }

    fun openDeleteWorkoutConfirmation() {
        localState.update {
            it.copy(editingSetId = null, confirmingDeleteWorkout = true, error = null, pendingSetUndo = null)
        }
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

    fun deleteSet(setId: Long, exerciseName: String) {
        changeHistory(
            failureMessage = "Не удалось удалить подход",
            onStart = { it.copy(editingSetId = null) },
        ) {
            val deletion = workouts.deleteCompletedSetWithUndo(workoutId, setId) ?: return@changeHistory false
            val undo = PendingHistorySetUndo(exerciseName, deletion)
            localState.update { it.copy(pendingSetUndo = undo) }
            viewModelScope.launch {
                delay(UNDO_SNACKBAR_DURATION_MS)
                localState.update { if (it.pendingSetUndo === undo) it.copy(pendingSetUndo = null) else it }
            }
            true
        }
    }

    fun restoreSet(undo: PendingHistorySetUndo) {
        if (localState.value.pendingSetUndo !== undo) return
        changeHistory("Не удалось восстановить подход") { workouts.restoreCompletedSet(undo.deletion) }
    }

    fun dismissSetUndo() {
        localState.update { it.copy(pendingSetUndo = null) }
    }

    fun deleteWorkout() {
        changeHistory("Не удалось удалить тренировку") { workouts.deleteCompletedWorkout(workoutId) }
    }

    private fun changeHistory(
        failureMessage: String,
        onStart: (WorkoutDetailsUiState) -> WorkoutDetailsUiState = { it },
        change: suspend () -> Boolean,
    ) {
        viewModelScope.launchPersistenceSave(
            state = localState,
            isBusy = { it.saving },
            onStart = { onStart(it.copy(saving = true, error = null, pendingSetUndo = null)) },
            onFailure = { it.copy(error = failureMessage) },
            onFinish = { it.copy(saving = false) },
        ) {
            change().also { success ->
                if (success) localState.update { it.copy(editingSetId = null, confirmingDeleteWorkout = false) }
            }
        }
    }
}
