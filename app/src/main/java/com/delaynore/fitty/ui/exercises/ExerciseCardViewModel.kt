package com.delaynore.fitty.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.DeleteCustomExerciseResult
import com.delaynore.fitty.data.exercises.ExerciseCatalogRepository
import com.delaynore.fitty.data.exercises.ExerciseProgramUsage
import com.delaynore.fitty.data.exercises.toLegacyCatalogExercise
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.StorageException
import com.delaynore.fitty.ui.consumePendingEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal sealed interface ExerciseDeleteSheet {
    data class Blocked(val usages: List<ExerciseProgramUsage>) : ExerciseDeleteSheet
    data class Confirm(val deleting: Boolean = false, val failed: Boolean = false) : ExerciseDeleteSheet
}

internal sealed interface ExerciseCardEvent {
    data object Deleted : ExerciseCardEvent
}

internal data class ExerciseCardUiState(
    val loaded: Boolean = false,
    val exercise: CatalogExercise? = null,
    val domainExercise: Exercise? = null,
    val checkingUsage: Boolean = false,
    val deleteSheet: ExerciseDeleteSheet? = null,
    val usageError: Boolean = false,
    val pendingEvent: ExerciseCardEvent? = null,
)

internal class ExerciseCardViewModel(
    private val exerciseId: String,
    private val catalog: ExerciseCatalogRepository,
) : ViewModel() {
    private val localState = MutableStateFlow(LocalState())

    val uiState: StateFlow<ExerciseCardUiState> = combine(
        catalog.exercises,
        catalog.allExercises,
        localState,
    ) { domainExercises, legacyExercises, local ->
        val domainExercise = domainExercises.find { it.id == exerciseId }
        val legacyExercise = domainExercise?.toLegacyCatalogExercise()
            ?: legacyExercises.find { it.id == exerciseId }
        ExerciseCardUiState(
            loaded = true,
            exercise = legacyExercise,
            domainExercise = domainExercise,
            checkingUsage = local.checkingUsage,
            deleteSheet = local.deleteSheet,
            usageError = local.usageError,
            pendingEvent = local.pendingEvent,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        initialValue = ExerciseCardUiState(),
    )

    fun requestDelete() {
        val current = uiState.value
        if (current.exercise?.isCustom != true) return
        if (localState.value.checkingUsage || localState.value.deleteSheet != null) return
        localState.update { it.copy(checkingUsage = true, usageError = false) }
        viewModelScope.launch {
            try {
                val usage = catalog.usage(exerciseId)
                val sheet = if (usage.usedInPrograms) {
                    ExerciseDeleteSheet.Blocked(usage.programDays)
                } else {
                    ExerciseDeleteSheet.Confirm()
                }
                localState.update { it.copy(checkingUsage = false, deleteSheet = sheet) }
            } catch (_: StorageException) {
                localState.update { it.copy(checkingUsage = false, usageError = true) }
            }
        }
    }

    fun dismissDeleteSheet() {
        localState.update { current ->
            val confirm = current.deleteSheet as? ExerciseDeleteSheet.Confirm
            if (confirm?.deleting == true) current else current.copy(deleteSheet = null)
        }
    }

    fun confirmDelete() {
        val currentSheet = localState.value.deleteSheet as? ExerciseDeleteSheet.Confirm ?: return
        if (currentSheet.deleting) return
        localState.update { it.copy(deleteSheet = currentSheet.copy(deleting = true, failed = false)) }
        viewModelScope.launch {
            try {
                when (val result = catalog.deleteCustom(exerciseId)) {
                    DeleteCustomExerciseResult.Deleted,
                    DeleteCustomExerciseResult.NotFound,
                    -> localState.update {
                        it.copy(deleteSheet = null, pendingEvent = ExerciseCardEvent.Deleted)
                    }
                    is DeleteCustomExerciseResult.BlockedByPrograms -> localState.update {
                        it.copy(deleteSheet = ExerciseDeleteSheet.Blocked(result.usages))
                    }
                }
            } catch (_: StorageException) {
                localState.update { current ->
                    val sheet = current.deleteSheet as? ExerciseDeleteSheet.Confirm
                    if (sheet != null) {
                        current.copy(deleteSheet = sheet.copy(deleting = false, failed = true))
                    } else {
                        current
                    }
                }
            }
        }
    }

    fun consumeEvent(event: ExerciseCardEvent) {
        localState.consumePendingEvent(event, { it.pendingEvent }, { it.copy(pendingEvent = null) })
    }

    private data class LocalState(
        val checkingUsage: Boolean = false,
        val deleteSheet: ExerciseDeleteSheet? = null,
        val usageError: Boolean = false,
        val pendingEvent: ExerciseCardEvent? = null,
    )
}
