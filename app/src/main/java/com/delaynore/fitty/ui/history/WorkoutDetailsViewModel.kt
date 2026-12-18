package com.delaynore.fitty.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseCatalogRepository
import com.delaynore.fitty.data.workouts.CompletedExerciseSnapshotEdit
import com.delaynore.fitty.data.workouts.CompletedPlatesOnlyEntry
import com.delaynore.fitty.data.workouts.CompletedSetDeletion
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.HistorySetDraft
import com.delaynore.fitty.ui.UNDO_SNACKBAR_DURATION_MS
import com.delaynore.fitty.ui.launchPersistenceSave
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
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
    val editingSnapshotExerciseId: Long? = null,
    val changingVariantExerciseId: Long? = null,
    val convertingPlatesOnlyExerciseId: Long? = null,
    val platesOnlyEntries: List<CompletedPlatesOnlyEntry> = emptyList(),
    val catalogExercises: List<CatalogExercise> = emptyList(),
    val confirmingDeleteWorkout: Boolean = false,
    val pendingSetUndo: PendingHistorySetUndo? = null,
)

internal class WorkoutDetailsViewModel(
    private val workoutId: Long,
    private val workouts: WorkoutsRepository,
    private val exerciseCatalog: ExerciseCatalogRepository? = null,
) : ViewModel() {
    private val localState = MutableStateFlow(WorkoutDetailsUiState(workoutId = workoutId))
    val uiState = combine(
        workouts.observeWorkout(workoutId),
        exerciseCatalog?.allExercises ?: flowOf(emptyList()),
        localState,
    ) { session, catalog, local ->
        local.copy(
            details = WorkoutDetails(session?.takeIf { it.summary.finishedAtMillis != null }),
            catalogExercises = catalog,
        )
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
            it.copy(
                editingSetId = id,
                editingSnapshotExerciseId = null,
                changingVariantExerciseId = null,
                convertingPlatesOnlyExerciseId = null,
                confirmingDeleteWorkout = false,
                error = null,
                pendingSetUndo = null,
            )
        }
    }

    fun closeSetEditor() {
        localState.update { it.copy(editingSetId = null, error = null) }
    }

    fun openSnapshotEditor(exerciseId: Long) {
        localState.update {
            it.copy(
                editingSetId = null,
                editingSnapshotExerciseId = exerciseId,
                changingVariantExerciseId = null,
                convertingPlatesOnlyExerciseId = null,
                confirmingDeleteWorkout = false,
                error = null,
                pendingSetUndo = null,
            )
        }
    }

    fun closeSnapshotEditor() {
        localState.update { it.copy(editingSnapshotExerciseId = null, error = null) }
    }

    fun saveSnapshotEdit(exerciseId: Long, edit: CompletedExerciseSnapshotEdit) {
        changeHistory("Не удалось обновить снимок упражнения") {
            workouts.updateCompletedExerciseSnapshot(workoutId, exerciseId, edit)
        }
    }

    fun openVariantChange(exerciseId: Long) {
        localState.update {
            it.copy(
                editingSetId = null,
                editingSnapshotExerciseId = null,
                changingVariantExerciseId = exerciseId,
                convertingPlatesOnlyExerciseId = null,
                confirmingDeleteWorkout = false,
                error = null,
                pendingSetUndo = null,
            )
        }
    }

    fun closeVariantChange() {
        localState.update { it.copy(changingVariantExerciseId = null, error = null) }
    }

    fun changeExerciseVariant(
        exerciseId: Long,
        replacement: CatalogExercise,
        updatedSets: Map<Long, SetResult> = emptyMap(),
    ) {
        changeHistory("Не удалось сменить вариант упражнения") {
            workouts.changeCompletedExerciseVariant(workoutId, exerciseId, replacement, updatedSets)
        }
    }

    fun openPlatesOnlyConversion(exerciseId: Long) {
        val exercise = uiState.value.details?.workout?.exercises?.find { it.id == exerciseId } ?: return
        localState.update {
            it.copy(
                editingSetId = null,
                editingSnapshotExerciseId = null,
                changingVariantExerciseId = null,
                convertingPlatesOnlyExerciseId = exerciseId,
                platesOnlyEntries = emptyList(),
                confirmingDeleteWorkout = false,
                error = null,
                pendingSetUndo = null,
            )
        }
        viewModelScope.launch {
            val entries = workouts.completedPlatesOnlyEntriesForVariant(
                catalogExerciseId = exercise.catalogExerciseId,
                catalogVariantId = exercise.catalogVariantId,
            )
            localState.update { state ->
                if (state.convertingPlatesOnlyExerciseId == exerciseId) {
                    state.copy(platesOnlyEntries = entries)
                } else {
                    state
                }
            }
        }
    }

    fun closePlatesOnlyConversion() {
        localState.update {
            it.copy(convertingPlatesOnlyExerciseId = null, platesOnlyEntries = emptyList(), error = null)
        }
    }

    fun convertPlatesOnlyEntries(exerciseIds: Set<Long>, startingResistanceKg: Double) {
        changeHistory("Не удалось пересчитать записи в полный вес") {
            workouts.convertPlatesOnlyExercisesToFullWeight(exerciseIds, startingResistanceKg) > 0
        }
    }

    fun openDeleteWorkoutConfirmation() {
        localState.update {
            it.copy(
                editingSetId = null,
                editingSnapshotExerciseId = null,
                changingVariantExerciseId = null,
                convertingPlatesOnlyExerciseId = null,
                confirmingDeleteWorkout = true,
                error = null,
                pendingSetUndo = null,
            )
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
                if (success) {
                    localState.update {
                        it.copy(
                            editingSetId = null,
                            editingSnapshotExerciseId = null,
                            changingVariantExerciseId = null,
                            convertingPlatesOnlyExerciseId = null,
                            platesOnlyEntries = emptyList(),
                            confirmingDeleteWorkout = false,
                        )
                    }
                }
            }
        }
    }
}
