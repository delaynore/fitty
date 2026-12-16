package com.delaynore.fitty.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.exercises.ArchiveExerciseResult
import com.delaynore.fitty.data.exercises.ArchiveVariantResult
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.CreateCustomVariantDraft
import com.delaynore.fitty.data.exercises.DeleteCustomExerciseResult
import com.delaynore.fitty.data.exercises.DeleteCustomVariantResult
import com.delaynore.fitty.data.exercises.ExerciseCatalogRepository
import com.delaynore.fitty.data.exercises.ExerciseProgramUsage
import com.delaynore.fitty.data.exercises.SaveCustomVariantResult
import com.delaynore.fitty.data.exercises.toLegacyCatalogExercise
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseRemovalAction
import com.delaynore.fitty.domain.ExerciseVariant
import com.delaynore.fitty.domain.PersonalPropertyOverride
import com.delaynore.fitty.domain.StorageException
import com.delaynore.fitty.domain.VariantPropertyOverride
import com.delaynore.fitty.domain.normalizeSingleLineInput
import com.delaynore.fitty.domain.resolveExerciseRemovalAction
import com.delaynore.fitty.ui.consumePendingEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class OverridableProperty {
    MUSCLES,
    ADDITIONAL_MOVEMENTS,
    ADDITIONAL_EQUIPMENT,
    DIFFICULTY,
    TECHNIQUE,
}

internal enum class PropertyOrigin {
    DEFAULT,
    INHERITED,
    PERSONAL,
}

internal fun Exercise.BuiltIn.propertyOrigin(
    variantId: String,
    property: OverridableProperty,
): PropertyOrigin {
    if (variantId == baseVariant.id) {
        val overridden = when (property) {
            OverridableProperty.MUSCLES -> personalOverrides.muscles != PersonalPropertyOverride.None
            OverridableProperty.ADDITIONAL_MOVEMENTS -> personalOverrides.additionalMovements != PersonalPropertyOverride.None
            OverridableProperty.ADDITIONAL_EQUIPMENT -> personalOverrides.additionalEquipment != PersonalPropertyOverride.None
            OverridableProperty.DIFFICULTY -> personalOverrides.difficulty != PersonalPropertyOverride.None
            OverridableProperty.TECHNIQUE -> personalOverrides.technique != PersonalPropertyOverride.None
        }
        return if (overridden) PropertyOrigin.PERSONAL else PropertyOrigin.DEFAULT
    }
    return when (val variant = namedVariants.find { it.id == variantId }) {
        is ExerciseVariant.Named.BuiltIn -> {
            val personal = when (property) {
                OverridableProperty.MUSCLES -> variant.personalOverrides.muscles != null
                OverridableProperty.ADDITIONAL_MOVEMENTS -> variant.personalOverrides.additionalMovements != null
                OverridableProperty.ADDITIONAL_EQUIPMENT -> variant.personalOverrides.additionalEquipment != null
                OverridableProperty.DIFFICULTY -> variant.personalOverrides.difficulty != null
                OverridableProperty.TECHNIQUE -> variant.personalOverrides.technique != null
            }
            if (personal) {
                PropertyOrigin.PERSONAL
            } else {
                val inherited = when (property) {
                    OverridableProperty.MUSCLES -> variant.effectiveOverrides.muscles == VariantPropertyOverride.Inherited
                    OverridableProperty.ADDITIONAL_MOVEMENTS -> variant.effectiveOverrides.additionalMovements == VariantPropertyOverride.Inherited
                    OverridableProperty.ADDITIONAL_EQUIPMENT -> variant.effectiveOverrides.additionalEquipment == VariantPropertyOverride.Inherited
                    OverridableProperty.DIFFICULTY -> variant.effectiveOverrides.difficulty == VariantPropertyOverride.Inherited
                    OverridableProperty.TECHNIQUE -> variant.effectiveOverrides.technique == VariantPropertyOverride.Inherited
                }
                if (inherited) PropertyOrigin.INHERITED else PropertyOrigin.DEFAULT
            }
        }
        is ExerciseVariant.Named.Custom -> {
            val inherited = when (property) {
                OverridableProperty.MUSCLES -> variant.overrides.muscles == VariantPropertyOverride.Inherited
                OverridableProperty.ADDITIONAL_MOVEMENTS -> variant.overrides.additionalMovements == VariantPropertyOverride.Inherited
                OverridableProperty.ADDITIONAL_EQUIPMENT -> variant.overrides.additionalEquipment == VariantPropertyOverride.Inherited
                OverridableProperty.DIFFICULTY -> variant.overrides.difficulty == VariantPropertyOverride.Inherited
                OverridableProperty.TECHNIQUE -> variant.overrides.technique == VariantPropertyOverride.Inherited
            }
            if (inherited) PropertyOrigin.INHERITED else PropertyOrigin.PERSONAL
        }
        null -> PropertyOrigin.DEFAULT
    }
}

internal fun Exercise.BuiltIn.hasAnyPersonalOverrides(): Boolean =
    !personalOverrides.isEmpty ||
        namedVariants.filterIsInstance<ExerciseVariant.Named.BuiltIn>().any { !it.personalOverrides.isEmpty }

internal data class VariantEditorDraft(
    val editingVariantId: String? = null,
    val name: String = "",
    val isPerSideSet: Boolean = false,
    val perSideLocked: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
) {
    val isEditing: Boolean get() = editingVariantId != null
}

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
    data class VariantSaved(val variantId: String) : ExerciseCardEvent
}

internal data class ExerciseCardUiState(
    val loaded: Boolean = false,
    val exercise: CatalogExercise? = null,
    val domainExercise: Exercise? = null,
    val checkingUsage: Boolean = false,
    val deleteSheet: ExerciseDeleteSheet? = null,
    val variantEditor: VariantEditorDraft? = null,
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
            variantEditor = local.variantEditor,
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

    fun openCreateVariant() {
        localState.update { it.copy(variantEditor = VariantEditorDraft()) }
    }

    fun openEditVariant(variantId: String) {
        val variant = uiState.value.domainExercise
            ?.namedVariants
            ?.filterIsInstance<ExerciseVariant.Named.Custom>()
            ?.find { it.id == variantId }
            ?: return
        localState.update {
            it.copy(
                variantEditor = VariantEditorDraft(
                    editingVariantId = variant.id,
                    name = variant.name,
                    isPerSideSet = variant.isPerSideSet,
                    perSideLocked = false,
                ),
            )
        }
        viewModelScope.launch {
            val locked = try {
                catalog.variantUsage(variant.id).isPerSideLocked
            } catch (_: StorageException) {
                false
            }
            localState.update { current ->
                val draft = current.variantEditor
                if (draft?.editingVariantId != variant.id) current
                else current.copy(variantEditor = draft.copy(perSideLocked = locked))
            }
        }
    }

    fun changeVariantName(name: String) {
        val normalized = name.normalizeSingleLineInput()
        localState.update { current ->
            val draft = current.variantEditor ?: return@update current
            current.copy(variantEditor = draft.copy(name = normalized, error = null))
        }
    }

    fun toggleVariantPerSide(enabled: Boolean) {
        localState.update { current ->
            val draft = current.variantEditor ?: return@update current
            if (draft.perSideLocked) return@update current
            current.copy(variantEditor = draft.copy(isPerSideSet = enabled, error = null))
        }
    }

    fun dismissVariantEditor() {
        localState.update { current ->
            if (current.variantEditor?.saving == true) current else current.copy(variantEditor = null)
        }
    }

    fun saveVariant() {
        val draft = localState.value.variantEditor ?: return
        if (draft.saving) return
        val trimmedName = draft.name.trim()
        if (trimmedName.isEmpty()) {
            localState.update { current ->
                current.copy(variantEditor = current.variantEditor?.copy(error = "Введите название варианта"))
            }
            return
        }
        localState.update { current ->
            current.copy(variantEditor = current.variantEditor?.copy(saving = true, error = null))
        }
        viewModelScope.launch {
            try {
                val result = if (draft.editingVariantId == null) {
                    catalog.createCustomVariant(
                        exerciseId = exerciseId,
                        draft = CreateCustomVariantDraft(
                            name = trimmedName,
                            isPerSideSet = draft.isPerSideSet,
                        ),
                    )
                } else {
                    val existing = uiState.value.domainExercise
                        ?.namedVariants
                        ?.filterIsInstance<ExerciseVariant.Named.Custom>()
                        ?.find { it.id == draft.editingVariantId }
                    if (existing == null) {
                        SaveCustomVariantResult.VariantNotFound
                    } else {
                        catalog.updateCustomVariant(
                            exerciseId = exerciseId,
                            variant = existing.copy(
                                name = trimmedName,
                                isPerSideSet = draft.isPerSideSet,
                            ),
                        )
                    }
                }
                when (result) {
                    is SaveCustomVariantResult.Saved -> localState.update {
                        it.copy(
                            variantEditor = null,
                            pendingEvent = ExerciseCardEvent.VariantSaved(result.variant.id),
                        )
                    }
                    SaveCustomVariantResult.DuplicateName -> localState.update { current ->
                        current.copy(
                            variantEditor = current.variantEditor?.copy(
                                saving = false,
                                error = "Вариант с таким названием уже существует",
                            ),
                        )
                    }
                    SaveCustomVariantResult.PerSideLocked -> localState.update { current ->
                        current.copy(
                            variantEditor = current.variantEditor?.copy(
                                saving = false,
                                perSideLocked = true,
                                error = "Нельзя изменить после использования в программе или истории",
                            ),
                        )
                    }
                    SaveCustomVariantResult.ExerciseNotFound,
                    SaveCustomVariantResult.VariantNotFound,
                    -> localState.update { current ->
                        current.copy(
                            variantEditor = current.variantEditor?.copy(
                                saving = false,
                                error = "Не удалось сохранить вариант",
                            ),
                        )
                    }
                }
            } catch (_: StorageException) {
                localState.update { current ->
                    current.copy(
                        variantEditor = current.variantEditor?.copy(
                            saving = false,
                            error = "Не удалось сохранить вариант",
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

    fun resetBuiltInProperty(variantId: String, property: OverridableProperty) {
        val builtIn = uiState.value.domainExercise as? Exercise.BuiltIn ?: return
        viewModelScope.launch {
            try {
                if (variantId == builtIn.baseVariant.id) {
                    val updated = when (property) {
                        OverridableProperty.MUSCLES -> builtIn.personalOverrides.copy(muscles = PersonalPropertyOverride.None)
                        OverridableProperty.ADDITIONAL_MOVEMENTS -> builtIn.personalOverrides.copy(additionalMovements = PersonalPropertyOverride.None)
                        OverridableProperty.ADDITIONAL_EQUIPMENT -> builtIn.personalOverrides.copy(additionalEquipment = PersonalPropertyOverride.None)
                        OverridableProperty.DIFFICULTY -> builtIn.personalOverrides.copy(difficulty = PersonalPropertyOverride.None)
                        OverridableProperty.TECHNIQUE -> builtIn.personalOverrides.copy(technique = PersonalPropertyOverride.None)
                    }
                    catalog.saveBuiltInExerciseOverrides(exerciseId, updated)
                } else {
                    val variant = builtIn.namedVariants
                        .filterIsInstance<ExerciseVariant.Named.BuiltIn>()
                        .find { it.id == variantId }
                        ?: return@launch
                    val updated = when (property) {
                        OverridableProperty.MUSCLES -> variant.personalOverrides.copy(muscles = null)
                        OverridableProperty.ADDITIONAL_MOVEMENTS -> variant.personalOverrides.copy(additionalMovements = null)
                        OverridableProperty.ADDITIONAL_EQUIPMENT -> variant.personalOverrides.copy(additionalEquipment = null)
                        OverridableProperty.DIFFICULTY -> variant.personalOverrides.copy(difficulty = null)
                        OverridableProperty.TECHNIQUE -> variant.personalOverrides.copy(technique = null)
                    }
                    catalog.saveBuiltInVariantOverrides(exerciseId, variant.id, updated)
                }
            } catch (_: StorageException) {
                localState.update { it.copy(usageError = true) }
            }
        }
    }

    fun resetAllBuiltInOverrides() {
        val builtIn = uiState.value.domainExercise as? Exercise.BuiltIn ?: return
        if (!builtIn.hasAnyPersonalOverrides()) return
        viewModelScope.launch {
            try {
                catalog.resetAllBuiltInOverrides(exerciseId)
            } catch (_: StorageException) {
                localState.update { it.copy(usageError = true) }
            }
        }
    }

    fun consumeEvent(event: ExerciseCardEvent) {
        localState.consumePendingEvent(event, { it.pendingEvent }, { it.copy(pendingEvent = null) })
    }

    private data class LocalState(
        val checkingUsage: Boolean = false,
        val deleteSheet: ExerciseDeleteSheet? = null,
        val variantEditor: VariantEditorDraft? = null,
        val usageError: Boolean = false,
        val pendingEvent: ExerciseCardEvent? = null,
    )
}
