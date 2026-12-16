package com.delaynore.fitty.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.Equipment
import com.delaynore.fitty.data.exercises.ExerciseCatalogRepository
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.MuscleGroup
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.data.exercises.UpdateCustomExerciseResult
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.StorageException
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.normalizeEquipmentSelection
import com.delaynore.fitty.domain.normalizeExerciseName
import com.delaynore.fitty.domain.normalizeSingleLineInput
import com.delaynore.fitty.domain.recommendedWeightRecordingMethod
import com.delaynore.fitty.domain.toggleEquipmentSelection
import com.delaynore.fitty.domain.validateExerciseName
import com.delaynore.fitty.domain.validateTechnique
import com.delaynore.fitty.ui.consumePendingEvent
import com.delaynore.fitty.ui.launchPersistenceSave
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal sealed interface CreateBasedOnChange {
    data class Type(val newType: ExerciseType) : CreateBasedOnChange
    data class PrimaryEquipmentChange(val newEquipment: PrimaryEquipment) : CreateBasedOnChange
    data class WeightRecordingMethodChange(val newMethod: WeightRecordingMethod?) : CreateBasedOnChange
    data class PrimaryMovementChange(val newMovement: MovementSelection?) : CreateBasedOnChange
}

internal data class ExerciseEditorSnapshot(
    val name: String,
    val type: ExerciseType?,
    val primaryMuscle: MuscleGroup?,
    val assistingMuscles: Set<MuscleGroup>,
    val equipment: Set<Equipment>,
    val difficulty: TechniqueDifficulty?,
    val technique: String,
)

internal data class ExerciseEditorState(
    val editingId: String? = null,
    val name: String,
    val type: ExerciseType? = null,
    val primaryMuscle: MuscleGroup? = null,
    val assistingMuscles: Set<MuscleGroup> = emptySet(),
    val equipment: Set<Equipment> = emptySet(),
    val difficulty: TechniqueDifficulty? = null,
    val technique: String = "",
    val primaryEquipment: PrimaryEquipment = PrimaryEquipment.Unspecified,
    val weightRecordingMethod: WeightRecordingMethod? = null,
    val primaryMovement: MovementSelection? = null,
    val typeLocked: Boolean = false,
    val createBasedOnPrompt: CreateBasedOnChange? = null,
    val duplicateName: String? = null,
    val initialSnapshot: ExerciseEditorSnapshot = ExerciseEditorSnapshot(
        name = name,
        type = type,
        primaryMuscle = primaryMuscle,
        assistingMuscles = assistingMuscles,
        equipment = equipment,
        difficulty = difficulty,
        technique = technique,
    ),
    val saving: Boolean = false,
    val error: String? = null,
    val showValidation: Boolean = false,
    val validationAttempt: Int = 0,
) {
    val isEditing: Boolean get() = editingId != null
    val canSave: Boolean get() = !saving

    val currentSnapshot: ExerciseEditorSnapshot
        get() = ExerciseEditorSnapshot(
            name = name,
            type = type,
            primaryMuscle = primaryMuscle,
            assistingMuscles = assistingMuscles,
            equipment = equipment,
            difficulty = difficulty,
            technique = technique,
        )

    val isDirty: Boolean get() = currentSnapshot != initialSnapshot
}

internal data class ExerciseEditorUiState(
    val draft: ExerciseEditorState? = null,
    val draftVersion: Long = 0,
    val pendingEvent: ExerciseEditorEvent? = null,
)

internal sealed interface ExerciseEditorEvent {
    data class Saved(val exercise: CatalogExercise) : ExerciseEditorEvent
}

internal class ExerciseEditorViewModel(private val catalog: ExerciseCatalogRepository) : ViewModel() {
    private val state = MutableStateFlow(ExerciseEditorUiState())
    val uiState = state.asStateFlow()

    private var catalogExercises: List<CatalogExercise> = emptyList()

    init {
        viewModelScope.launch {
            catalog.allExercises.collect { exercises ->
                catalogExercises = exercises
                state.update { current ->
                    val draft = current.draft ?: return@update current
                    val duplicate = findDuplicateName(exercises, draft.name, draft.editingId)
                    if (draft.duplicateName == duplicate) current
                    else current.copy(draft = draft.copy(duplicateName = duplicate))
                }
            }
        }
    }

    fun open(name: String) {
        val normalized = name.normalizeSingleLineInput()
        openDraft(
            ExerciseEditorState(
                name = normalized,
                duplicateName = findDuplicateName(catalogExercises, normalized, editingId = null),
            ),
        )
    }

    fun open(exercise: CatalogExercise) {
        val version = openDraft(
            ExerciseEditorState(
                editingId = exercise.id,
                name = exercise.name,
                type = exercise.type,
                primaryMuscle = exercise.primaryMuscle,
                assistingMuscles = exercise.primaryMuscle?.let { exercise.assistingMuscles - it }
                    ?: exercise.assistingMuscles,
                equipment = exercise.equipment,
                difficulty = exercise.difficulty,
                technique = exercise.technique.orEmpty(),
                typeLocked = false,
                duplicateName = findDuplicateName(catalogExercises, exercise.name, editingId = exercise.id),
            ),
        )
        viewModelScope.launch {
            val locked = try {
                catalog.usage(exercise.id).isTypeLocked
            } catch (_: StorageException) {
                false
            }
            state.update { current ->
                if (current.draftVersion != version) return@update current
                val draft = current.draft ?: return@update current
                if (draft.typeLocked == locked) current
                else current.copy(
                    draft = draft.copy(
                        typeLocked = locked,
                        type = if (locked) draft.initialSnapshot.type else draft.type,
                    ),
                )
            }
        }
    }

    private fun openDraft(draft: ExerciseEditorState?): Long {
        var nextVersion = 0L
        state.update {
            nextVersion = it.draftVersion + 1
            ExerciseEditorUiState(draft = draft, draftVersion = nextVersion)
        }
        return nextVersion
    }

    fun close() {
        openDraft(null)
    }

    fun changeName(name: String) {
        val normalized = name.normalizeSingleLineInput()
        state.update { current ->
            val draft = current.draft ?: return@update current
            current.copy(
                draft = draft.copy(
                    name = normalized,
                    duplicateName = findDuplicateName(catalogExercises, normalized, draft.editingId),
                    error = null,
                ),
            )
        }
    }

    fun selectType(type: ExerciseType) {
        state.update { current ->
            val draft = current.draft ?: return@update current
            if (draft.typeLocked) {
                if (draft.isEditing && type != draft.type) {
                    return@update current.copy(
                        draft = draft.copy(createBasedOnPrompt = CreateBasedOnChange.Type(type)),
                    )
                }
                return@update current
            }
            current.copy(
                draft = draft.copy(
                    type = type,
                    weightRecordingMethod = recommendedWeightRecordingMethod(type, draft.primaryEquipment),
                    error = null,
                ),
            )
        }
    }

    fun selectPrimaryEquipment(equipment: PrimaryEquipment) {
        state.update { current ->
            val draft = current.draft ?: return@update current
            if (draft.isEditing && equipment != draft.primaryEquipment) {
                return@update current.copy(
                    draft = draft.copy(createBasedOnPrompt = CreateBasedOnChange.PrimaryEquipmentChange(equipment)),
                )
            }
            current.copy(
                draft = draft.copy(
                    primaryEquipment = equipment,
                    weightRecordingMethod = draft.type?.let { recommendedWeightRecordingMethod(it, equipment) },
                    error = null,
                ),
            )
        }
    }

    fun selectWeightRecordingMethod(method: WeightRecordingMethod?) {
        state.update { current ->
            val draft = current.draft ?: return@update current
            if (draft.isEditing && method != draft.weightRecordingMethod) {
                return@update current.copy(
                    draft = draft.copy(createBasedOnPrompt = CreateBasedOnChange.WeightRecordingMethodChange(method)),
                )
            }
            current.copy(draft = draft.copy(weightRecordingMethod = method, error = null))
        }
    }

    fun selectPrimaryMovement(movement: MovementSelection?) {
        state.update { current ->
            val draft = current.draft ?: return@update current
            if (draft.isEditing && movement != draft.primaryMovement) {
                return@update current.copy(
                    draft = draft.copy(createBasedOnPrompt = CreateBasedOnChange.PrimaryMovementChange(movement)),
                )
            }
            current.copy(draft = draft.copy(primaryMovement = movement, error = null))
        }
    }

    fun dismissCreateBasedOn() {
        state.update { current ->
            val draft = current.draft ?: return@update current
            current.copy(draft = draft.copy(createBasedOnPrompt = null))
        }
    }

    fun confirmCreateBasedOn() {
        state.update { current ->
            val draft = current.draft ?: return@update current
            val prompt = draft.createBasedOnPrompt ?: return@update current
            val nextType = when (prompt) {
                is CreateBasedOnChange.Type -> prompt.newType
                else -> draft.type
            }
            val nextPrimaryEquipment = when (prompt) {
                is CreateBasedOnChange.PrimaryEquipmentChange -> prompt.newEquipment
                else -> draft.primaryEquipment
            }
            val nextWeightMethod = when (prompt) {
                is CreateBasedOnChange.WeightRecordingMethodChange -> prompt.newMethod
                is CreateBasedOnChange.Type -> recommendedWeightRecordingMethod(prompt.newType, nextPrimaryEquipment)
                is CreateBasedOnChange.PrimaryEquipmentChange -> nextType?.let {
                    recommendedWeightRecordingMethod(it, prompt.newEquipment)
                }
                is CreateBasedOnChange.PrimaryMovementChange -> draft.weightRecordingMethod
            }
            val nextPrimaryMovement = when (prompt) {
                is CreateBasedOnChange.PrimaryMovementChange -> prompt.newMovement
                else -> draft.primaryMovement
            }
            current.copy(
                draft = draft.copy(
                    editingId = null,
                    type = nextType,
                    primaryEquipment = nextPrimaryEquipment,
                    weightRecordingMethod = nextWeightMethod,
                    primaryMovement = nextPrimaryMovement,
                    typeLocked = false,
                    createBasedOnPrompt = null,
                    duplicateName = findDuplicateName(catalogExercises, draft.name, editingId = null),
                    error = null,
                ),
            )
        }
    }

    fun selectPrimaryMuscle(muscle: MuscleGroup?) {
        state.update { current ->
            val draft = current.draft ?: return@update current
            val assisting = if (muscle == null) draft.assistingMuscles else draft.assistingMuscles - muscle
            current.copy(
                draft = draft.copy(
                    primaryMuscle = muscle,
                    assistingMuscles = assisting,
                    error = null,
                ),
            )
        }
    }

    fun toggleAssistingMuscle(muscle: MuscleGroup) {
        state.update { current ->
            val draft = current.draft ?: return@update current
            if (muscle == draft.primaryMuscle) return@update current
            val next = if (muscle in draft.assistingMuscles) {
                draft.assistingMuscles - muscle
            } else {
                draft.assistingMuscles + muscle
            }
            current.copy(draft = draft.copy(assistingMuscles = next, error = null))
        }
    }

    fun setAssistingMuscles(muscles: Set<MuscleGroup>) {
        state.update { current ->
            val draft = current.draft ?: return@update current
            val filtered = draft.primaryMuscle?.let { muscles - it } ?: muscles
            current.copy(draft = draft.copy(assistingMuscles = filtered, error = null))
        }
    }

    fun toggleEquipment(equipment: Equipment) {
        state.update { current ->
            val draft = current.draft ?: return@update current
            val next = toggleEquipmentSelection(draft.equipment, equipment)
            current.copy(draft = draft.copy(equipment = next, error = null))
        }
    }

    fun setEquipment(equipment: Set<Equipment>) {
        state.update { current ->
            val draft = current.draft ?: return@update current
            current.copy(draft = draft.copy(equipment = normalizeEquipmentSelection(equipment), error = null))
        }
    }

    fun selectDifficulty(difficulty: TechniqueDifficulty?) {
        state.update { current ->
            val draft = current.draft ?: return@update current
            current.copy(draft = draft.copy(difficulty = difficulty, error = null))
        }
    }

    fun changeTechnique(technique: String) {
        state.update { current ->
            val draft = current.draft ?: return@update current
            current.copy(draft = draft.copy(technique = technique, error = null))
        }
    }

    fun save() {
        val version = state.value.draftVersion
        val current = state.value.draft ?: return
        if (current.saving) return
        val nameError = validateExerciseName(current.name)
        val techniqueError = validateTechnique(current.technique)
        if (nameError != null || current.type == null || techniqueError != null) {
            state.update {
                if (it.draftVersion != version) it
                else it.copy(
                    draft = current.copy(
                        showValidation = true,
                        validationAttempt = current.validationAttempt + 1,
                        error = null,
                    ),
                )
            }
            return
        }
        val type = current.type
        val normalizedTechnique = current.technique.trim().takeIf(String::isNotEmpty)
        val editingId = current.editingId
        viewModelScope.launchPersistenceSave(
            state = state,
            isBusy = { it.draft?.saving == true || it.pendingEvent != null },
            onStart = { it.copy(draft = current.copy(saving = true, error = null)) },
            onFailure = {
                if (it.draftVersion == version) {
                    it.copy(draft = it.draft?.copy(error = "Не удалось сохранить упражнение"))
                } else {
                    it
                }
            },
            onFinish = {
                if (it.draftVersion == version) it.copy(draft = it.draft?.copy(saving = false)) else it
            },
        ) {
            if (editingId != null) {
                val result = catalog.updateCustom(
                    CatalogExercise(
                        id = editingId,
                        name = current.name.trim(),
                        type = type,
                        equipment = current.equipment,
                        primaryMuscle = current.primaryMuscle,
                        assistingMuscles = current.primaryMuscle?.let { current.assistingMuscles - it }
                            ?: current.assistingMuscles,
                        difficulty = current.difficulty,
                        technique = normalizedTechnique,
                    ),
                )
                when (result) {
                    is UpdateCustomExerciseResult.Updated -> {
                        state.update {
                            if (it.draftVersion == version) {
                                it.copy(pendingEvent = ExerciseEditorEvent.Saved(result.exercise))
                            } else {
                                it
                            }
                        }
                    }
                    UpdateCustomExerciseResult.TypeLocked -> {
                        state.update {
                            if (it.draftVersion == version) {
                                it.copy(
                                    draft = it.draft?.copy(
                                        typeLocked = true,
                                        type = it.draft.initialSnapshot.type,
                                        error = "Тип записи нельзя изменить — упражнение уже используется в программе или истории.",
                                    ),
                                )
                            } else {
                                it
                            }
                        }
                    }
                    UpdateCustomExerciseResult.NotFound -> {
                        state.update {
                            if (it.draftVersion == version) {
                                it.copy(draft = it.draft?.copy(error = "Не удалось сохранить упражнение"))
                            } else {
                                it
                            }
                        }
                    }
                }
            } else {
                val saved = catalog.create(
                    name = current.name.trim(),
                    type = type,
                    equipment = current.equipment,
                    primaryMuscle = current.primaryMuscle,
                    assistingMuscles = current.primaryMuscle?.let { current.assistingMuscles - it }
                        ?: current.assistingMuscles,
                    difficulty = current.difficulty,
                    technique = normalizedTechnique,
                )
                state.update {
                    if (it.draftVersion == version) {
                        it.copy(pendingEvent = ExerciseEditorEvent.Saved(saved))
                    } else {
                        it
                    }
                }
            }
            true
        }
    }

    fun consumeEvent(event: ExerciseEditorEvent) {
        state.consumePendingEvent(event, ExerciseEditorUiState::pendingEvent) { it.copy(pendingEvent = null) }
    }
}

private fun findDuplicateName(
    exercises: List<CatalogExercise>,
    name: String,
    editingId: String?,
): String? {
    val normalized = normalizeExerciseName(name)
    if (normalized.isEmpty()) return null
    return exercises.firstOrNull {
        it.id != editingId && normalizeExerciseName(it.name) == normalized
    }?.name
}
