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
import com.delaynore.fitty.data.exercises.MergeExerciseResult
import com.delaynore.fitty.data.exercises.MergeVariantResult
import com.delaynore.fitty.data.exercises.SaveCustomVariantResult
import com.delaynore.fitty.data.exercises.toLegacyCatalogExercise
import com.delaynore.fitty.data.workouts.VariantMarkupUpdate
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.EffectiveExerciseVariant
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseMergeCompatibility
import com.delaynore.fitty.domain.ExerciseRemovalAction
import com.delaynore.fitty.domain.ExerciseVariant
import com.delaynore.fitty.domain.BodyMeasurementsRepository
import com.delaynore.fitty.domain.ExerciseVariantPrSummary
import com.delaynore.fitty.domain.MachineStartingResistanceMode
import com.delaynore.fitty.domain.MergeMappingValidationResult
import com.delaynore.fitty.domain.MilestonesSummary
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.OverridableProperty
import com.delaynore.fitty.domain.PersonalPropertyOverride
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.PropertyOrigin
import com.delaynore.fitty.domain.StorageException
import com.delaynore.fitty.domain.VariantMergeAction
import com.delaynore.fitty.domain.VariantPropertyOverride
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.calculateExerciseVariantPrs
import com.delaynore.fitty.domain.calculateVariantMilestones
import com.delaynore.fitty.domain.compatibleMergeTargets
import com.delaynore.fitty.domain.compatibleTargetVariantsForSameExercise
import com.delaynore.fitty.domain.defaultExerciseMergeMappings
import com.delaynore.fitty.domain.evaluateExerciseMergeCompatibility
import com.delaynore.fitty.domain.hasAnyPersonalOverrides
import com.delaynore.fitty.domain.isPerSideSetAllowed
import com.delaynore.fitty.domain.normalizeSingleLineInput
import com.delaynore.fitty.domain.resolveExerciseRemovalAction
import com.delaynore.fitty.domain.validateExerciseMergeMappings
import com.delaynore.fitty.ui.consumePendingEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class VariantEditorDraft(
    val editingVariantId: String? = null,
    val name: String = "",
    val isPerSideSet: Boolean = false,
    val perSideSupported: Boolean = true,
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

internal enum class ExerciseMergeStep {
    SELECT_TARGET,
    MAP_VARIANTS,
    CONFIRM,
}

internal sealed interface ExerciseMergeSheetState {
    data class BlockedByActiveWorkout(val variantName: String? = null) : ExerciseMergeSheetState

    data class ExerciseWizard(
        val step: ExerciseMergeStep,
        val compatibleTargets: List<Exercise>,
        val selectedTarget: Exercise? = null,
        val equipmentOptions: List<PrimaryEquipment> = emptyList(),
        val confirmedEquipment: PrimaryEquipment? = null,
        val equipmentConfirmed: Boolean = false,
        val variantMappings: Map<String, VariantMergeAction> = emptyMap(),
        val mappingError: String? = null,
        val merging: Boolean = false,
        val failed: Boolean = false,
    ) : ExerciseMergeSheetState {
        val requiresEquipmentConfirmation: Boolean
            get() = equipmentOptions.isNotEmpty()
    }

    data class VariantWizard(
        val sourceVariantId: String,
        val sourceVariantName: String,
        val compatibleTargets: List<ExerciseVariant>,
        val selectedTargetVariantId: String? = null,
        val confirming: Boolean = false,
        val merging: Boolean = false,
        val failed: Boolean = false,
    ) : ExerciseMergeSheetState
}

internal enum class HistoryRefreshTarget {
    MARKUP,
    BODY_WEIGHT_PARTICIPATION,
}

internal enum class HistoryMarkupRefreshScope {
    ALL_HISTORY,
    SELECTED_WORKOUTS,
}

internal data class HistoryMarkupRefreshSheetState(
    val variantId: String,
    val variantName: String?,
    val isBaseVariant: Boolean,
    val affectedWorkouts: List<WorkoutSummary>,
    val target: HistoryRefreshTarget = HistoryRefreshTarget.MARKUP,
    val scope: HistoryMarkupRefreshScope = HistoryMarkupRefreshScope.ALL_HISTORY,
    val selectedSessionIds: Set<Long> = emptySet(),
    val applying: Boolean = false,
    val failed: Boolean = false,
) {
    val selectedCount: Int
        get() = when (scope) {
            HistoryMarkupRefreshScope.ALL_HISTORY -> affectedWorkouts.size
            HistoryMarkupRefreshScope.SELECTED_WORKOUTS -> selectedSessionIds.size
        }

    val canConfirm: Boolean
        get() = !applying && selectedCount > 0
}

internal sealed interface ExerciseCardEvent {
    data object Deleted : ExerciseCardEvent
    data class VariantSaved(val variantId: String) : ExerciseCardEvent
}

internal data class ExerciseCardUiState(
    val loaded: Boolean = false,
    val exercise: CatalogExercise? = null,
    val domainExercise: Exercise? = null,
    val prSummaryByVariantId: Map<String, ExerciseVariantPrSummary> = emptyMap(),
    val milestonesByVariantId: Map<String, MilestonesSummary> = emptyMap(),
    val checkingUsage: Boolean = false,
    val deleteSheet: ExerciseDeleteSheet? = null,
    val mergeSheet: ExerciseMergeSheetState? = null,
    val historyMarkupRefreshSheet: HistoryMarkupRefreshSheetState? = null,
    val variantEditor: VariantEditorDraft? = null,
    val usageError: Boolean = false,
    val pendingEvent: ExerciseCardEvent? = null,
)

internal class ExerciseCardViewModel(
    private val exerciseId: String,
    private val catalog: ExerciseCatalogRepository,
    private val workouts: WorkoutsRepository,
    private val oneRmFormula: Flow<OneRmFormula> = flowOf(OneRmFormula.DEFAULT),
    bodyMeasurements: BodyMeasurementsRepository? = null,
) : ViewModel() {
    private val localState = MutableStateFlow(LocalState())

    val uiState: StateFlow<ExerciseCardUiState> = combine(
        catalog.observeExercise(exerciseId),
        catalog.allExercises,
        workouts.completedWorkouts,
        combine(oneRmFormula, bodyMeasurements?.entries ?: flowOf(emptyList()), ::Pair),
        localState,
    ) { domainExercise, legacyExercises, completedWorkouts, (formula, measurements), local ->
        val legacyExercise = domainExercise?.toLegacyCatalogExercise()
            ?: legacyExercises.find { it.id == exerciseId }
        val allVariants = domainExercise?.resolveAllVariants().orEmpty()
        val prSummaries = allVariants
            .associate { variant ->
                variant.variantId to calculateExerciseVariantPrs(
                    completed = completedWorkouts,
                    target = variant.toPrTarget(completedWorkouts),
                    oneRmFormula = formula,
                    measurements = measurements,
                )
            }
        val milestonesSummaries = allVariants
            .associate { variant ->
                variant.variantId to calculateVariantMilestones(
                    completed = completedWorkouts,
                    target = variant.toPrTarget(completedWorkouts),
                )
            }
        ExerciseCardUiState(
            loaded = true,
            exercise = legacyExercise,
            domainExercise = domainExercise,
            prSummaryByVariantId = prSummaries,
            milestonesByVariantId = milestonesSummaries,
            checkingUsage = local.checkingUsage,
            deleteSheet = local.deleteSheet,
            mergeSheet = local.mergeSheet,
            historyMarkupRefreshSheet = local.historyMarkupRefreshSheet,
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
        val exercise = uiState.value.domainExercise
        val perSideSupported = exercise == null || isPerSideSetAllowed(exercise.type)
        localState.update {
            it.copy(
                variantEditor = VariantEditorDraft(
                    perSideSupported = perSideSupported,
                ),
            )
        }
    }

    fun openEditVariant(variantId: String) {
        val exercise = uiState.value.domainExercise ?: return
        val variant = exercise
            .namedVariants
            .filterIsInstance<ExerciseVariant.Named.Custom>()
            .find { it.id == variantId }
            ?: return
        val perSideSupported = isPerSideSetAllowed(exercise.type)
        localState.update {
            it.copy(
                variantEditor = VariantEditorDraft(
                    editingVariantId = variant.id,
                    name = variant.name,
                    isPerSideSet = variant.isPerSideSet && perSideSupported,
                    perSideSupported = perSideSupported,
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
            if (!draft.perSideSupported || draft.perSideLocked) return@update current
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
        val exercise = uiState.value.domainExercise ?: return
        viewModelScope.launch {
            try {
                if (exercise is Exercise.BuiltIn && variantId == exercise.baseVariant.id) {
                    val updated = when (property) {
                        OverridableProperty.MUSCLES -> exercise.personalOverrides.copy(muscles = PersonalPropertyOverride.None)
                        OverridableProperty.ADDITIONAL_MOVEMENTS -> exercise.personalOverrides.copy(additionalMovements = PersonalPropertyOverride.None)
                        OverridableProperty.ADDITIONAL_EQUIPMENT -> exercise.personalOverrides.copy(additionalEquipment = PersonalPropertyOverride.None)
                        OverridableProperty.DIFFICULTY -> exercise.personalOverrides.copy(difficulty = PersonalPropertyOverride.None)
                        OverridableProperty.TECHNIQUE -> exercise.personalOverrides.copy(technique = PersonalPropertyOverride.None)
                        OverridableProperty.BODY_WEIGHT_PARTICIPATION ->
                            exercise.personalOverrides.copy(bodyWeightParticipation = PersonalPropertyOverride.None)
                    }
                    catalog.saveBuiltInExerciseOverrides(exerciseId, updated)
                } else {
                    when (val variant = exercise.namedVariants.find { it.id == variantId }) {
                        is ExerciseVariant.Named.BuiltIn -> {
                            val updated = when (property) {
                                OverridableProperty.MUSCLES -> variant.personalOverrides.copy(muscles = null)
                                OverridableProperty.ADDITIONAL_MOVEMENTS -> variant.personalOverrides.copy(additionalMovements = null)
                                OverridableProperty.ADDITIONAL_EQUIPMENT -> variant.personalOverrides.copy(additionalEquipment = null)
                                OverridableProperty.DIFFICULTY -> variant.personalOverrides.copy(difficulty = null)
                                OverridableProperty.TECHNIQUE -> variant.personalOverrides.copy(technique = null)
                                OverridableProperty.BODY_WEIGHT_PARTICIPATION ->
                                    variant.personalOverrides.copy(bodyWeightParticipation = null)
                            }
                            catalog.saveBuiltInVariantOverrides(exerciseId, variant.id, updated)
                        }
                        is ExerciseVariant.Named.Custom -> {
                            val updatedOverrides = when (property) {
                                OverridableProperty.MUSCLES -> variant.overrides.copy(muscles = VariantPropertyOverride.Inherited)
                                OverridableProperty.ADDITIONAL_MOVEMENTS -> variant.overrides.copy(additionalMovements = VariantPropertyOverride.Inherited)
                                OverridableProperty.ADDITIONAL_EQUIPMENT -> variant.overrides.copy(additionalEquipment = VariantPropertyOverride.Inherited)
                                OverridableProperty.DIFFICULTY -> variant.overrides.copy(difficulty = VariantPropertyOverride.Inherited)
                                OverridableProperty.TECHNIQUE -> variant.overrides.copy(technique = VariantPropertyOverride.Inherited)
                                OverridableProperty.BODY_WEIGHT_PARTICIPATION ->
                                    variant.overrides.copy(bodyWeightParticipation = VariantPropertyOverride.Inherited)
                            }
                            catalog.updateCustomVariant(exerciseId, variant.copy(overrides = updatedOverrides))
                        }
                        null -> return@launch
                    }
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

    fun requestMergeExercise() {
        val source = uiState.value.domainExercise as? Exercise.Custom ?: return
        if (source.isArchived) return
        if (localState.value.checkingUsage || localState.value.mergeSheet != null) return
        localState.update { it.copy(checkingUsage = true, usageError = false) }
        viewModelScope.launch {
            try {
                val usage = catalog.usage(source.id)
                if (usage.usedInActiveWorkout) {
                    localState.update {
                        it.copy(
                            checkingUsage = false,
                            mergeSheet = ExerciseMergeSheetState.BlockedByActiveWorkout(),
                        )
                    }
                    return@launch
                }
                val targets = compatibleMergeTargets(source, catalog.exercises.first())
                localState.update {
                    it.copy(
                        checkingUsage = false,
                        mergeSheet = ExerciseMergeSheetState.ExerciseWizard(
                            step = ExerciseMergeStep.SELECT_TARGET,
                            compatibleTargets = targets,
                        ),
                    )
                }
            } catch (_: StorageException) {
                localState.update { it.copy(checkingUsage = false, usageError = true) }
            }
        }
    }

    fun selectMergeTargetExercise(targetId: String) {
        val source = uiState.value.domainExercise as? Exercise.Custom ?: return
        localState.update { current ->
            val wizard = current.mergeSheet as? ExerciseMergeSheetState.ExerciseWizard ?: return@update current
            val target = wizard.compatibleTargets.find { it.id == targetId } ?: return@update current
            val compatibility = evaluateExerciseMergeCompatibility(source, target)
            val (options, defaultEquipment) = when (compatibility) {
                is ExerciseMergeCompatibility.RequiresEquipmentConfirmation -> {
                    compatibility.options to compatibility.defaultEquipment
                }
                else -> emptyList<PrimaryEquipment>() to null
            }
            current.copy(
                mergeSheet = wizard.copy(
                    step = ExerciseMergeStep.MAP_VARIANTS,
                    selectedTarget = target,
                    equipmentOptions = options,
                    confirmedEquipment = defaultEquipment,
                    equipmentConfirmed = options.isEmpty(),
                    variantMappings = defaultExerciseMergeMappings(source, target),
                    mappingError = null,
                    failed = false,
                ),
            )
        }
    }

    fun updateVariantMergeAction(sourceVariantId: String, action: VariantMergeAction) {
        localState.update { current ->
            val wizard = current.mergeSheet as? ExerciseMergeSheetState.ExerciseWizard ?: return@update current
            val updatedAction = when (action) {
                is VariantMergeAction.MergeInto -> action
                is VariantMergeAction.TransferAsNew -> VariantMergeAction.TransferAsNew(action.name.normalizeSingleLineInput())
            }
            current.copy(
                mergeSheet = wizard.copy(
                    variantMappings = wizard.variantMappings + (sourceVariantId to updatedAction),
                    mappingError = null,
                    failed = false,
                ),
            )
        }
    }

    fun proceedToMergeConfirm() {
        val source = uiState.value.domainExercise as? Exercise.Custom ?: return
        localState.update { current ->
            val wizard = current.mergeSheet as? ExerciseMergeSheetState.ExerciseWizard ?: return@update current
            val target = wizard.selectedTarget ?: return@update current
            when (val validation = validateExerciseMergeMappings(source, target, wizard.variantMappings)) {
                MergeMappingValidationResult.Valid -> current.copy(
                    mergeSheet = wizard.copy(
                        step = ExerciseMergeStep.CONFIRM,
                        mappingError = null,
                        failed = false,
                    ),
                )
                is MergeMappingValidationResult.BlankTransferName -> current.copy(
                    mergeSheet = wizard.copy(mappingError = "Введите название для переносимого варианта"),
                )
                is MergeMappingValidationResult.DuplicateTransferName -> current.copy(
                    mergeSheet = wizard.copy(mappingError = "Вариант «${validation.name}» уже существует в целевом упражнении"),
                )
                is MergeMappingValidationResult.IncompatibleTargetVariant,
                is MergeMappingValidationResult.MissingMapping,
                -> current.copy(
                    mergeSheet = wizard.copy(mappingError = "Проверьте сопоставление вариантов"),
                )
            }
        }
    }

    fun selectMergeConfirmedEquipment(equipment: PrimaryEquipment) {
        localState.update { current ->
            val wizard = current.mergeSheet as? ExerciseMergeSheetState.ExerciseWizard ?: return@update current
            if (equipment !in wizard.equipmentOptions) return@update current
            current.copy(mergeSheet = wizard.copy(confirmedEquipment = equipment, failed = false))
        }
    }

    fun toggleMergeEquipmentConfirmed(confirmed: Boolean) {
        localState.update { current ->
            val wizard = current.mergeSheet as? ExerciseMergeSheetState.ExerciseWizard ?: return@update current
            current.copy(mergeSheet = wizard.copy(equipmentConfirmed = confirmed, failed = false))
        }
    }

    fun confirmMergeExercise() {
        val source = uiState.value.domainExercise as? Exercise.Custom ?: return
        val wizard = localState.value.mergeSheet as? ExerciseMergeSheetState.ExerciseWizard ?: return
        val target = wizard.selectedTarget ?: return
        if (wizard.merging) return
        if (wizard.requiresEquipmentConfirmation && (!wizard.equipmentConfirmed || wizard.confirmedEquipment == null)) return
        localState.update { it.copy(mergeSheet = wizard.copy(merging = true, failed = false)) }
        viewModelScope.launch {
            try {
                when (
                    catalog.mergeExercise(
                        sourceExerciseId = source.id,
                        targetExerciseId = target.id,
                        variantMappings = wizard.variantMappings,
                        confirmedTargetPrimaryEquipment = if (wizard.requiresEquipmentConfirmation) {
                            wizard.confirmedEquipment
                        } else {
                            null
                        },
                    )
                ) {
                    is MergeExerciseResult.Merged -> localState.update {
                        it.copy(mergeSheet = null, pendingEvent = ExerciseCardEvent.Deleted)
                    }
                    MergeExerciseResult.BlockedByActiveWorkout -> localState.update {
                        it.copy(mergeSheet = ExerciseMergeSheetState.BlockedByActiveWorkout())
                    }
                    MergeExerciseResult.Incompatible,
                    MergeExerciseResult.InvalidMapping,
                    MergeExerciseResult.NotFound,
                    -> localState.update { current ->
                        val sheet = current.mergeSheet as? ExerciseMergeSheetState.ExerciseWizard
                        if (sheet != null) current.copy(mergeSheet = sheet.copy(merging = false, failed = true))
                        else current
                    }
                }
            } catch (_: StorageException) {
                localState.update { current ->
                    val sheet = current.mergeSheet as? ExerciseMergeSheetState.ExerciseWizard
                    if (sheet != null) current.copy(mergeSheet = sheet.copy(merging = false, failed = true))
                    else current
                }
            }
        }
    }

    fun requestMergeVariant(sourceVariantId: String) {
        val domainExercise = uiState.value.domainExercise ?: return
        val sourceVariant = domainExercise.namedVariants
            .filterIsInstance<ExerciseVariant.Named.Custom>()
            .find { it.id == sourceVariantId }
            ?: return
        if (sourceVariant.isArchived || domainExercise.isArchived) return
        if (localState.value.checkingUsage || localState.value.mergeSheet != null) return
        localState.update { it.copy(checkingUsage = true, usageError = false) }
        viewModelScope.launch {
            try {
                val usage = catalog.variantUsage(domainExercise.id, sourceVariant.id)
                if (usage.usedInActiveWorkout) {
                    localState.update {
                        it.copy(
                            checkingUsage = false,
                            mergeSheet = ExerciseMergeSheetState.BlockedByActiveWorkout(
                                variantName = sourceVariant.name,
                            ),
                        )
                    }
                    return@launch
                }
                val targets = compatibleTargetVariantsForSameExercise(sourceVariant, domainExercise)
                localState.update {
                    it.copy(
                        checkingUsage = false,
                        mergeSheet = ExerciseMergeSheetState.VariantWizard(
                            sourceVariantId = sourceVariant.id,
                            sourceVariantName = sourceVariant.name,
                            compatibleTargets = targets,
                            selectedTargetVariantId = targets.firstOrNull()?.id,
                        ),
                    )
                }
            } catch (_: StorageException) {
                localState.update { it.copy(checkingUsage = false, usageError = true) }
            }
        }
    }

    fun selectMergeTargetVariant(targetVariantId: String) {
        localState.update { current ->
            val wizard = current.mergeSheet as? ExerciseMergeSheetState.VariantWizard ?: return@update current
            if (wizard.compatibleTargets.none { it.id == targetVariantId }) return@update current
            current.copy(
                mergeSheet = wizard.copy(
                    selectedTargetVariantId = targetVariantId,
                    confirming = true,
                    failed = false,
                ),
            )
        }
    }

    fun confirmMergeVariant() {
        val wizard = localState.value.mergeSheet as? ExerciseMergeSheetState.VariantWizard ?: return
        val targetVariantId = wizard.selectedTargetVariantId ?: return
        if (wizard.merging) return
        localState.update { it.copy(mergeSheet = wizard.copy(merging = true, failed = false)) }
        viewModelScope.launch {
            try {
                when (catalog.mergeVariant(exerciseId, wizard.sourceVariantId, targetVariantId)) {
                    is MergeVariantResult.Merged -> localState.update {
                        it.copy(
                            mergeSheet = null,
                            pendingEvent = ExerciseCardEvent.VariantSaved(targetVariantId),
                        )
                    }
                    MergeVariantResult.BlockedByActiveWorkout -> localState.update {
                        it.copy(
                            mergeSheet = ExerciseMergeSheetState.BlockedByActiveWorkout(
                                variantName = wizard.sourceVariantName,
                            ),
                        )
                    }
                    MergeVariantResult.Incompatible,
                    MergeVariantResult.NotFound,
                    -> localState.update { current ->
                        val sheet = current.mergeSheet as? ExerciseMergeSheetState.VariantWizard
                        if (sheet != null) current.copy(mergeSheet = sheet.copy(merging = false, failed = true))
                        else current
                    }
                }
            } catch (_: StorageException) {
                localState.update { current ->
                    val sheet = current.mergeSheet as? ExerciseMergeSheetState.VariantWizard
                    if (sheet != null) current.copy(mergeSheet = sheet.copy(merging = false, failed = true))
                    else current
                }
            }
        }
    }

    fun stepBackMergeWizard() {
        localState.update { current ->
            when (val sheet = current.mergeSheet) {
                is ExerciseMergeSheetState.ExerciseWizard -> {
                    if (sheet.merging) current
                    else when (sheet.step) {
                        ExerciseMergeStep.SELECT_TARGET -> current.copy(mergeSheet = null)
                        ExerciseMergeStep.MAP_VARIANTS -> current.copy(
                            mergeSheet = sheet.copy(step = ExerciseMergeStep.SELECT_TARGET, mappingError = null, failed = false),
                        )
                        ExerciseMergeStep.CONFIRM -> current.copy(
                            mergeSheet = sheet.copy(step = ExerciseMergeStep.MAP_VARIANTS, failed = false),
                        )
                    }
                }
                is ExerciseMergeSheetState.VariantWizard -> {
                    if (sheet.merging) current
                    else if (sheet.confirming) current.copy(mergeSheet = sheet.copy(confirming = false, failed = false))
                    else current.copy(mergeSheet = null)
                }
                else -> current.copy(mergeSheet = null)
            }
        }
    }

    fun dismissMergeSheet() {
        localState.update { current ->
            val merging = when (val sheet = current.mergeSheet) {
                is ExerciseMergeSheetState.ExerciseWizard -> sheet.merging
                is ExerciseMergeSheetState.VariantWizard -> sheet.merging
                else -> false
            }
            if (merging) current else current.copy(mergeSheet = null)
        }
    }

    fun requestHistoryMarkupRefresh(variantId: String) {
        requestHistoryRefresh(variantId, HistoryRefreshTarget.MARKUP)
    }

    fun requestHistoryBodyWeightRefresh(variantId: String) {
        requestHistoryRefresh(variantId, HistoryRefreshTarget.BODY_WEIGHT_PARTICIPATION)
    }

    private fun requestHistoryRefresh(
        variantId: String,
        target: HistoryRefreshTarget,
    ) {
        val workoutsRepo = workouts
        val domainExercise = uiState.value.domainExercise ?: return
        val effective = domainExercise.resolveVariant(variantId) ?: return
        if (localState.value.checkingUsage || localState.value.historyMarkupRefreshSheet != null) return
        localState.update { it.copy(checkingUsage = true, usageError = false) }
        viewModelScope.launch {
            try {
                val affected = workoutsRepo.completedWorkoutsForVariant(
                    catalogExerciseId = domainExercise.id,
                    catalogVariantId = effective.variantId,
                    includeLegacyBaseWithoutVariantId = effective.isBaseVariant,
                    newParticipation = effective.bodyWeightParticipation.takeIf {
                        target == HistoryRefreshTarget.BODY_WEIGHT_PARTICIPATION
                    },
                )
                localState.update {
                    it.copy(
                        checkingUsage = false,
                        historyMarkupRefreshSheet = HistoryMarkupRefreshSheetState(
                            variantId = effective.variantId,
                            variantName = effective.variantName,
                            isBaseVariant = effective.isBaseVariant,
                            affectedWorkouts = affected,
                            target = target,
                        ),
                    )
                }
            } catch (_: StorageException) {
                localState.update { it.copy(checkingUsage = false, usageError = true) }
            }
        }
    }

    fun selectHistoryMarkupRefreshScope(scope: HistoryMarkupRefreshScope) {
        localState.update { current ->
            val sheet = current.historyMarkupRefreshSheet ?: return@update current
            if (sheet.applying) current
            else current.copy(historyMarkupRefreshSheet = sheet.copy(scope = scope, failed = false))
        }
    }

    fun toggleHistoryMarkupRefreshSession(sessionId: Long) {
        localState.update { current ->
            val sheet = current.historyMarkupRefreshSheet ?: return@update current
            if (sheet.applying) return@update current
            if (sheet.affectedWorkouts.none { it.id == sessionId }) return@update current
            val next = if (sessionId in sheet.selectedSessionIds) {
                sheet.selectedSessionIds - sessionId
            } else {
                sheet.selectedSessionIds + sessionId
            }
            current.copy(
                historyMarkupRefreshSheet = sheet.copy(
                    scope = HistoryMarkupRefreshScope.SELECTED_WORKOUTS,
                    selectedSessionIds = next,
                    failed = false,
                ),
            )
        }
    }

    fun confirmHistoryMarkupRefresh() {
        val workoutsRepo = workouts
        val sheet = localState.value.historyMarkupRefreshSheet ?: return
        if (!sheet.canConfirm) return
        val domainExercise = uiState.value.domainExercise ?: return
        val effective = domainExercise.resolveVariant(sheet.variantId) ?: return
        localState.update {
            it.copy(historyMarkupRefreshSheet = sheet.copy(applying = true, failed = false))
        }
        viewModelScope.launch {
            try {
                val sessionIds = when (sheet.scope) {
                    HistoryMarkupRefreshScope.ALL_HISTORY -> null
                    HistoryMarkupRefreshScope.SELECTED_WORKOUTS -> sheet.selectedSessionIds
                }
                when (sheet.target) {
                    HistoryRefreshTarget.MARKUP -> {
                        workoutsRepo.refreshHistoryMarkupForVariant(
                            catalogExerciseId = domainExercise.id,
                            catalogVariantId = effective.variantId,
                            includeLegacyBaseWithoutVariantId = effective.isBaseVariant,
                            markup = VariantMarkupUpdate(
                                primaryMovement = effective.movementClassification.primary,
                                additionalMovements = effective.movementClassification.additional,
                                muscles = effective.muscles,
                            ),
                            sessionIds = sessionIds,
                        )
                    }
                    HistoryRefreshTarget.BODY_WEIGHT_PARTICIPATION -> {
                        workoutsRepo.refreshHistoryBodyWeightParticipationForVariant(
                            catalogExerciseId = domainExercise.id,
                            catalogVariantId = effective.variantId,
                            includeLegacyBaseWithoutVariantId = effective.isBaseVariant,
                            bodyWeightParticipation = effective.bodyWeightParticipation,
                            sessionIds = sessionIds,
                        )
                    }
                }
                localState.update {
                    it.copy(
                        historyMarkupRefreshSheet = null,
                    )
                }
            } catch (_: StorageException) {
                localState.update { current ->
                    val active = current.historyMarkupRefreshSheet
                    if (active != null) {
                        current.copy(historyMarkupRefreshSheet = active.copy(applying = false, failed = true))
                    } else {
                        current
                    }
                }
            }
        }
    }

    fun dismissHistoryMarkupRefreshSheet() {
        localState.update { current ->
            if (current.historyMarkupRefreshSheet?.applying == true) current
            else current.copy(historyMarkupRefreshSheet = null)
        }
    }

    fun consumeEvent(event: ExerciseCardEvent) {
        localState.consumePendingEvent(event, { it.pendingEvent }, { it.copy(pendingEvent = null) })
    }

    private data class LocalState(
        val checkingUsage: Boolean = false,
        val deleteSheet: ExerciseDeleteSheet? = null,
        val mergeSheet: ExerciseMergeSheetState? = null,
        val historyMarkupRefreshSheet: HistoryMarkupRefreshSheetState? = null,
        val variantEditor: VariantEditorDraft? = null,
        val usageError: Boolean = false,
        val pendingEvent: ExerciseCardEvent? = null,
    )
}

private fun EffectiveExerciseVariant.toPrTarget(completedWorkouts: List<WorkoutSession>): WorkoutExercise {
    val resistanceMode = if (weightRecordingMethod == WeightRecordingMethod.MACHINE_LOAD) {
        completedWorkouts
            .asSequence()
            .filter { it.summary.finishedAtMillis != null }
            .sortedWith(
                compareByDescending<WorkoutSession> { it.summary.finishedAtMillis!! }
                    .thenByDescending { it.summary.id },
            )
            .flatMap { it.exercises.asSequence() }
            .firstOrNull { logged ->
                logged.catalogExerciseId == exerciseId &&
                    logged.catalogVariantId == variantId &&
                    logged.type == type &&
                    logged.sets.any { it.result.isValid() } &&
                    (logged.snapshot?.weightRecordingMethod ?: weightRecordingMethod) == weightRecordingMethod &&
                    (logged.snapshot?.isPerSideSet ?: false) == isPerSideSet
            }
            ?.snapshot?.machineStartingResistanceMode
            ?: MachineStartingResistanceMode.FULL_WEIGHT
    } else {
        MachineStartingResistanceMode.FULL_WEIGHT
    }
    return WorkoutExercise(
        id = 0L,
        name = displayName,
        sets = emptyList(),
        catalogExerciseId = exerciseId,
        catalogVariantId = variantId,
        type = type,
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = exerciseName,
            variantName = variantName,
            type = type,
            weightRecordingMethod = weightRecordingMethod,
            isPerSideSet = isPerSideSet,
            machineStartingResistanceMode = resistanceMode,
            bodyWeightParticipation = bodyWeightParticipation,
        ),
    )
}
