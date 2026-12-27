package com.delaynore.fitty.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.exercises.BuiltInOverrideResult
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.CreateCustomExerciseDraft
import com.delaynore.fitty.data.exercises.Equipment
import com.delaynore.fitty.data.exercises.ExerciseCatalogRepository
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.MuscleGroup
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.data.exercises.UpdateCustomExerciseResult
import com.delaynore.fitty.data.exercises.UpdateExerciseResult
import com.delaynore.fitty.data.exercises.toEquipmentKind
import com.delaynore.fitty.data.exercises.toLegacyCatalogExercise
import com.delaynore.fitty.domain.AdditionalEquipment
import com.delaynore.fitty.domain.BodyWeightParticipation
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.EquipmentRequirement
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseOverridableProperties
import com.delaynore.fitty.domain.ExercisePersonalOverrides
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.MuscleCatalog
import com.delaynore.fitty.domain.MuscleMarkup
import com.delaynore.fitty.domain.PersonalPropertyOverride
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.StorageException
import com.delaynore.fitty.domain.isPerSideSetAllowed
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.excludePrimaryFromAdditional
import com.delaynore.fitty.domain.isPrimaryEquipmentAllowed
import com.delaynore.fitty.domain.isWeightRecordingMethodValid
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
    val primaryEquipment: PrimaryEquipment = PrimaryEquipment.Unspecified,
    val weightRecordingMethod: WeightRecordingMethod? = null,
    val primaryMovement: MovementSelection? = null,
    val bodyWeightParticipation: BodyWeightParticipation = BodyWeightParticipation.UNSPECIFIED,
)

internal data class ExerciseEditorState(
    val editingId: String? = null,
    val isEditingBuiltIn: Boolean = false,
    val defaultBodyWeightParticipation: BodyWeightParticipation? = null,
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
    val bodyWeightParticipation: BodyWeightParticipation = BodyWeightParticipation.UNSPECIFIED,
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
        primaryEquipment = primaryEquipment,
        weightRecordingMethod = weightRecordingMethod,
        primaryMovement = primaryMovement,
        bodyWeightParticipation = bodyWeightParticipation,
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
            primaryEquipment = primaryEquipment,
            weightRecordingMethod = weightRecordingMethod,
            primaryMovement = primaryMovement,
            bodyWeightParticipation = bodyWeightParticipation,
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
    private var domainExercises: List<Exercise> = emptyList()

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
        viewModelScope.launch {
            catalog.exercises.collect { exercises ->
                domainExercises = exercises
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
        val domain = domainExercises.find { it.id == exercise.id }
        val isBuiltIn = domain is Exercise.BuiltIn || !exercise.isCustom
        val primaryEquipment = domain?.primaryEquipment ?: PrimaryEquipment.Unspecified
        val weightRecordingMethod = domain?.weightRecordingMethod
            ?: recommendedWeightRecordingMethod(exercise.type, primaryEquipment)
        val primaryMovement = domain?.primaryMovement
        val bodyWeightParticipation = domain?.effectiveProperties?.bodyWeightParticipation
            ?: BodyWeightParticipation.UNSPECIFIED
        val version = openDraft(
            ExerciseEditorState(
                editingId = exercise.id,
                isEditingBuiltIn = isBuiltIn,
                defaultBodyWeightParticipation = (domain as? Exercise.BuiltIn)?.defaultProperties?.bodyWeightParticipation,
                name = exercise.name,
                type = exercise.type,
                primaryMuscle = exercise.primaryMuscle,
                assistingMuscles = exercise.primaryMuscle?.let { exercise.assistingMuscles - it }
                    ?: exercise.assistingMuscles,
                equipment = exercise.equipment,
                difficulty = exercise.difficulty,
                technique = exercise.technique.orEmpty(),
                primaryEquipment = primaryEquipment,
                weightRecordingMethod = weightRecordingMethod,
                primaryMovement = primaryMovement,
                bodyWeightParticipation = bodyWeightParticipation,
                typeLocked = isBuiltIn,
                duplicateName = findDuplicateName(catalogExercises, exercise.name, editingId = exercise.id),
            ),
        )
        viewModelScope.launch {
            val loadedDomain = domain ?: try {
                catalog.findExercise(exercise.id)
            } catch (_: StorageException) {
                null
            }
            val locked = if (isBuiltIn || loadedDomain is Exercise.BuiltIn) {
                true
            } else {
                try {
                    catalog.usage(exercise.id).isTypeLocked
                } catch (_: StorageException) {
                    false
                }
            }
            state.update { current ->
                if (current.draftVersion != version) return@update current
                val draft = current.draft ?: return@update current
                val updatedPrimaryEquipment = loadedDomain?.primaryEquipment ?: draft.primaryEquipment
                val updatedWeightMethod = loadedDomain?.weightRecordingMethod ?: draft.weightRecordingMethod
                val updatedPrimaryMovement = loadedDomain?.primaryMovement ?: draft.primaryMovement
                val updatedBodyWeightParticipation = loadedDomain?.effectiveProperties?.bodyWeightParticipation
                    ?: draft.bodyWeightParticipation
                val updatedIsBuiltIn = loadedDomain is Exercise.BuiltIn || draft.isEditingBuiltIn
                val updatedSnapshot = draft.initialSnapshot.copy(
                    primaryEquipment = updatedPrimaryEquipment,
                    weightRecordingMethod = updatedWeightMethod,
                    primaryMovement = updatedPrimaryMovement,
                    bodyWeightParticipation = updatedBodyWeightParticipation,
                )
                current.copy(
                    draft = draft.copy(
                        isEditingBuiltIn = updatedIsBuiltIn,
                        defaultBodyWeightParticipation = (loadedDomain as? Exercise.BuiltIn)
                            ?.defaultProperties?.bodyWeightParticipation,
                        primaryEquipment = updatedPrimaryEquipment,
                        weightRecordingMethod = updatedWeightMethod,
                        primaryMovement = updatedPrimaryMovement,
                        bodyWeightParticipation = updatedBodyWeightParticipation,
                        initialSnapshot = updatedSnapshot,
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
                    isEditingBuiltIn = false,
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

    fun selectBodyWeightParticipation(participation: BodyWeightParticipation) {
        state.update { current ->
            val draft = current.draft ?: return@update current
            current.copy(draft = draft.copy(bodyWeightParticipation = participation, error = null))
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
            if (editingId != null && current.isEditingBuiltIn) {
                val builtIn = catalog.findExercise(editingId) as? Exercise.BuiltIn
                if (builtIn == null) {
                    state.update {
                        if (it.draftVersion == version) {
                            it.copy(draft = it.draft?.copy(error = "Не удалось сохранить упражнение"))
                        } else {
                            it
                        }
                    }
                } else {
                    val primaryMuscleId = current.primaryMuscle?.let(MuscleCatalog::fromLegacy)
                    val cleanedAssisting = current.primaryMuscle?.let { current.assistingMuscles - it }
                        ?: current.assistingMuscles
                    val editedMuscles = MuscleMarkup(
                        primary = setOfNotNull(primaryMuscleId),
                        assisting = cleanedAssisting.mapTo(LinkedHashSet(), MuscleCatalog::fromLegacy),
                    )
                    val editedAdditionalEquipment = excludePrimaryFromAdditional(
                        builtIn.primaryEquipment,
                        current.equipment.toAdditionalEquipmentSet(),
                    )
                    val overrides = ExercisePersonalOverrides(
                        muscles = toPersonalOverride(editedMuscles, builtIn.defaultProperties.muscles, MuscleMarkup.EMPTY),
                        additionalMovements = builtIn.personalOverrides.additionalMovements,
                        additionalEquipment = toPersonalOverride(
                            editedAdditionalEquipment,
                            builtIn.defaultProperties.additionalEquipment,
                            emptySet(),
                        ),
                        difficulty = toNullablePersonalOverride(current.difficulty, builtIn.defaultProperties.difficulty),
                        technique = toNullablePersonalOverride(normalizedTechnique, builtIn.defaultProperties.technique),
                        bodyWeightParticipation = toPersonalOverride(
                            edited = current.bodyWeightParticipation,
                            defaultValue = builtIn.defaultProperties.bodyWeightParticipation,
                            emptyValue = BodyWeightParticipation.UNSPECIFIED,
                        ),
                    )
                    when (val result = catalog.saveBuiltInExerciseOverrides(editingId, overrides)) {
                        is BuiltInOverrideResult.Updated -> {
                            state.update {
                                if (it.draftVersion == version) {
                                    it.copy(
                                        pendingEvent = ExerciseEditorEvent.Saved(
                                            result.exercise.resolveBaseVariant().toLegacyCatalogExercise(),
                                        ),
                                    )
                                } else {
                                    it
                                }
                            }
                        }
                        BuiltInOverrideResult.NotFound -> {
                            state.update {
                                if (it.draftVersion == version) {
                                    it.copy(draft = it.draft?.copy(error = "Не удалось сохранить упражнение"))
                                } else {
                                    it
                                }
                            }
                        }
                    }
                }
            } else if (editingId != null) {
                val existingCustom = catalog.findExercise(editingId) as? Exercise.Custom
                val updatedResult = if (existingCustom != null) {
                    val primaryMuscleId = current.primaryMuscle?.let(MuscleCatalog::fromLegacy)
                    val cleanedAssisting = current.primaryMuscle?.let { current.assistingMuscles - it }
                        ?: current.assistingMuscles
                    val updatedPrimaryEquipment = if (isPrimaryEquipmentAllowed(type, current.primaryEquipment)) {
                        current.primaryEquipment
                    } else {
                        PrimaryEquipment.Unspecified
                    }
                    val updatedWeightMethod = current.weightRecordingMethod?.takeIf {
                        isWeightRecordingMethodValid(type, it)
                    } ?: recommendedWeightRecordingMethod(type, updatedPrimaryEquipment)
                    val updatedAdditionalEquipment = excludePrimaryFromAdditional(
                        updatedPrimaryEquipment,
                        current.equipment.toAdditionalEquipmentSet(),
                    )
                    when (
                        val res = catalog.updateCustomExercise(
                            existingCustom.copy(
                                name = current.name.trim(),
                                type = type,
                                baseVariant = existingCustom.baseVariant.let { variant ->
                                    if (isPerSideSetAllowed(type)) variant else variant.copy(isPerSideSet = false)
                                },
                                namedVariants = existingCustom.namedVariants.map { variant ->
                                    if (isPerSideSetAllowed(type)) variant else variant.copy(isPerSideSet = false)
                                },
                                primaryEquipment = updatedPrimaryEquipment,
                                weightRecordingMethod = updatedWeightMethod,
                                primaryMovement = current.primaryMovement,
                                properties = existingCustom.properties.copy(
                                    muscles = MuscleMarkup(
                                        primary = setOfNotNull(primaryMuscleId),
                                        assisting = cleanedAssisting.mapTo(LinkedHashSet(), MuscleCatalog::fromLegacy),
                                    ),
                                    additionalEquipment = updatedAdditionalEquipment,
                                    difficulty = current.difficulty,
                                    technique = normalizedTechnique,
                                    bodyWeightParticipation = current.bodyWeightParticipation,
                                ),
                            ),
                        )
                    ) {
                        is UpdateExerciseResult.Updated -> UpdateCustomExerciseResult.Updated(
                            res.exercise.resolveBaseVariant().toLegacyCatalogExercise(),
                        )
                        UpdateExerciseResult.TypeLocked -> UpdateCustomExerciseResult.TypeLocked
                        UpdateExerciseResult.NotFound -> UpdateCustomExerciseResult.NotFound
                    }
                } else {
                    catalog.updateCustom(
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
                }
                when (updatedResult) {
                    is UpdateCustomExerciseResult.Updated -> {
                        state.update {
                            if (it.draftVersion == version) {
                                it.copy(pendingEvent = ExerciseEditorEvent.Saved(updatedResult.exercise))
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
                val primaryEquipment = if (isPrimaryEquipmentAllowed(type, current.primaryEquipment)) {
                    current.primaryEquipment
                } else {
                    PrimaryEquipment.Unspecified
                }
                val weightMethod = current.weightRecordingMethod?.takeIf {
                    isWeightRecordingMethodValid(type, it)
                } ?: recommendedWeightRecordingMethod(type, primaryEquipment)
                val additionalEquipment = excludePrimaryFromAdditional(
                    primaryEquipment,
                    current.equipment.toAdditionalEquipmentSet(),
                )
                val primaryMuscleId = current.primaryMuscle?.let(MuscleCatalog::fromLegacy)
                val cleanedAssisting = current.primaryMuscle?.let { current.assistingMuscles - it }
                    ?: current.assistingMuscles
                val saved = catalog.createCustomExercise(
                    CreateCustomExerciseDraft(
                        name = current.name.trim(),
                        type = type,
                        primaryEquipment = primaryEquipment,
                        weightRecordingMethod = weightMethod,
                        primaryMovement = current.primaryMovement,
                        properties = ExerciseOverridableProperties(
                            muscles = MuscleMarkup(
                                primary = setOfNotNull(primaryMuscleId),
                                assisting = cleanedAssisting.mapTo(LinkedHashSet(), MuscleCatalog::fromLegacy),
                            ),
                            additionalEquipment = additionalEquipment,
                            difficulty = current.difficulty,
                            technique = normalizedTechnique,
                            bodyWeightParticipation = current.bodyWeightParticipation,
                        ),
                    ),
                ).resolveBaseVariant().toLegacyCatalogExercise()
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

private fun <T> toPersonalOverride(
    edited: T,
    defaultValue: T,
    emptyValue: T,
): PersonalPropertyOverride<T> = when {
    edited == defaultValue -> PersonalPropertyOverride.None
    edited == emptyValue -> PersonalPropertyOverride.Cleared
    else -> PersonalPropertyOverride.Overridden(edited)
}

private fun <T : Any> toNullablePersonalOverride(
    edited: T?,
    defaultValue: T?,
): PersonalPropertyOverride<T> = when {
    edited == defaultValue -> PersonalPropertyOverride.None
    edited == null -> PersonalPropertyOverride.Cleared
    else -> PersonalPropertyOverride.Overridden(edited)
}

private fun Set<Equipment>.toAdditionalEquipmentSet(): Set<AdditionalEquipment> =
    mapNotNullTo(LinkedHashSet()) { it.toEquipmentKind()?.let { kind -> AdditionalEquipment(kind, EquipmentRequirement.REQUIRED) } }
