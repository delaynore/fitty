package com.delaynore.fitty.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.exercises.ArchiveExerciseResult
import com.delaynore.fitty.data.exercises.ArchiveVariantResult
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.DeleteCustomExerciseResult
import com.delaynore.fitty.data.exercises.DeleteCustomVariantResult
import com.delaynore.fitty.data.exercises.ExerciseCatalogRepository
import com.delaynore.fitty.data.exercises.ExerciseProgramUsage
import com.delaynore.fitty.data.exercises.toLegacyCatalogExercise
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseRemovalAction
import com.delaynore.fitty.domain.StorageException
import com.delaynore.fitty.domain.resolveExerciseRemovalAction
import com.delaynore.fitty.ui.consumePendingEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal sealed interface ExerciseDeleteSheet {
    data class Blocked(
        val usages: List<ExerciseProgramUsage>,
        val variantName: String? = null,
    ) : ExerciseDeleteSheet

    data class Confirm(
        val action: ExerciseRemovalAction = ExerciseRemovalAction.DELETE,
        val variantId: String? = null,
        val variantName: String? = null,
        val deleting: Boolean = false,
        val failed: Boolean = false,
    ) : ExerciseDeleteSheet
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
        catalog.observeExercise(exerciseId),
        catalog.allExercises,
        localState,
    ) { domainExercise, legacyExercises, local ->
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
        val isBuiltIn = current.domainExercise?.isBuiltIn
            ?: (current.exercise?.isCustom == false)
        if (current.exercise == null && current.domainExercise == null) return
        if (current.domainExercise?.isArchived == true) return
        if (localState.value.checkingUsage || localState.value.deleteSheet != null) return
        localState.update { it.copy(checkingUsage = true, usageError = false) }
        viewModelScope.launch {
            try {
                val usage = catalog.usage(exerciseId)
                val sheet = if (usage.usedInPrograms) {
                    ExerciseDeleteSheet.Blocked(usage.programDays)
                } else {
                    ExerciseDeleteSheet.Confirm(
                        action = resolveExerciseRemovalAction(
                            isBuiltIn = isBuiltIn,
                            usedInHistory = usage.usedInHistory,
                        ),
                    )
                }
                localState.update { it.copy(checkingUsage = false, deleteSheet = sheet) }
            } catch (_: StorageException) {
                localState.update { it.copy(checkingUsage = false, usageError = true) }
            }
        }
    }

    fun requestRemoveVariant(variantId: String) {
        val domainExercise = uiState.value.domainExercise ?: return
        val variant = domainExercise.namedVariants.find { it.id == variantId } ?: return
        if (variant.isArchived) return
        if (localState.value.checkingUsage || localState.value.deleteSheet != null) return
        localState.update { it.copy(checkingUsage = true, usageError = false) }
        viewModelScope.launch {
            try {
                val usage = catalog.variantUsage(exerciseId, variantId)
                val sheet = if (usage.usedInPrograms) {
                    ExerciseDeleteSheet.Blocked(usage.programDays, variantName = variant.name)
                } else {
                    ExerciseDeleteSheet.Confirm(
                        action = resolveExerciseRemovalAction(
                            isBuiltIn = variant.isBuiltIn,
                            usedInHistory = usage.usedInHistory,
                        ),
                        variantId = variant.id,
                        variantName = variant.name,
                    )
                }
                localState.update { it.copy(checkingUsage = false, deleteSheet = sheet) }
            } catch (_: StorageException) {
                localState.update { it.copy(checkingUsage = false, usageError = true) }
            }
        }
    }

    fun restoreExercise() {
        viewModelScope.launch {
            try {
                catalog.restoreExercise(exerciseId)
            } catch (_: StorageException) {
                localState.update { it.copy(usageError = true) }
            }
        }
    }

    fun restoreVariant(variantId: String) {
        viewModelScope.launch {
            try {
                catalog.restoreVariant(exerciseId, variantId)
            } catch (_: StorageException) {
                localState.update { it.copy(usageError = true) }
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
                val variantId = currentSheet.variantId
                if (variantId != null) {
                    handleVariantRemoval(currentSheet, variantId)
                } else {
                    handleExerciseRemoval(currentSheet)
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

    private suspend fun handleExerciseRemoval(sheet: ExerciseDeleteSheet.Confirm) {
        when (sheet.action) {
            ExerciseRemovalAction.ARCHIVE -> when (val result = catalog.archiveExercise(exerciseId)) {
                ArchiveExerciseResult.Archived,
                ArchiveExerciseResult.NotFound,
                -> localState.update {
                    it.copy(deleteSheet = null, pendingEvent = ExerciseCardEvent.Deleted)
                }
                is ArchiveExerciseResult.BlockedByPrograms -> localState.update {
                    it.copy(deleteSheet = ExerciseDeleteSheet.Blocked(result.usages))
                }
            }
            ExerciseRemovalAction.DELETE -> when (val result = catalog.deleteCustom(exerciseId)) {
                DeleteCustomExerciseResult.Deleted,
                DeleteCustomExerciseResult.NotFound,
                -> localState.update {
                    it.copy(deleteSheet = null, pendingEvent = ExerciseCardEvent.Deleted)
                }
                is DeleteCustomExerciseResult.BlockedByPrograms -> localState.update {
                    it.copy(deleteSheet = ExerciseDeleteSheet.Blocked(result.usages))
                }
                DeleteCustomExerciseResult.BlockedByHistory -> localState.update {
                    it.copy(
                        deleteSheet = sheet.copy(
                            action = ExerciseRemovalAction.ARCHIVE,
                            deleting = false,
                            failed = false,
                        ),
                    )
                }
            }
        }
    }

    private suspend fun handleVariantRemoval(sheet: ExerciseDeleteSheet.Confirm, variantId: String) {
        when (sheet.action) {
            ExerciseRemovalAction.ARCHIVE -> when (val result = catalog.archiveVariant(exerciseId, variantId)) {
                is ArchiveVariantResult.Archived,
                ArchiveVariantResult.NotFound,
                -> localState.update { it.copy(deleteSheet = null) }
                is ArchiveVariantResult.BlockedByPrograms -> localState.update {
                    it.copy(deleteSheet = ExerciseDeleteSheet.Blocked(result.usages, variantName = sheet.variantName))
                }
            }
            ExerciseRemovalAction.DELETE -> when (val result = catalog.deleteCustomVariant(exerciseId, variantId)) {
                is DeleteCustomVariantResult.Deleted,
                DeleteCustomVariantResult.NotFound,
                -> localState.update { it.copy(deleteSheet = null) }
                is DeleteCustomVariantResult.BlockedByPrograms -> localState.update {
                    it.copy(deleteSheet = ExerciseDeleteSheet.Blocked(result.usages, variantName = sheet.variantName))
                }
                DeleteCustomVariantResult.BlockedByHistory -> localState.update {
                    it.copy(
                        deleteSheet = sheet.copy(
                            action = ExerciseRemovalAction.ARCHIVE,
                            deleting = false,
                            failed = false,
                        ),
                    )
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
