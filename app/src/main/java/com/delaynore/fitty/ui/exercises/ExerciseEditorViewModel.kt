package com.delaynore.fitty.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseCatalogRepository
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.domain.EXERCISE_NAME_MAX_GRAPHEMES
import com.delaynore.fitty.domain.TECHNIQUE_MAX_GRAPHEMES
import com.delaynore.fitty.domain.normalizeSingleLineInput
import com.delaynore.fitty.domain.trimmedGraphemeCount
import com.delaynore.fitty.ui.launchPersistenceSave
import com.delaynore.fitty.ui.consumePendingEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal data class ExerciseEditorState(
    val name: String,
    val type: ExerciseType? = null,
    val details: CatalogExercise? = null,
    val saving: Boolean = false,
    val error: String? = null,
    val showValidation: Boolean = false,
) {
    val canSave: Boolean get() = !saving
}

internal data class ExerciseEditorUiState(
    val draft: ExerciseEditorState? = null,
    val draftVersion: Long = 0,
    val pendingEvent: ExerciseEditorEvent? = null,
)
internal sealed interface ExerciseEditorEvent { data class Saved(val exercise: CatalogExercise) : ExerciseEditorEvent }

internal class ExerciseEditorViewModel(private val catalog: ExerciseCatalogRepository) : ViewModel() {
    private val state = MutableStateFlow(ExerciseEditorUiState())
    val uiState = state.asStateFlow()

    fun open(name: String) {
        openDraft(ExerciseEditorState(name))
    }

    fun open(exercise: CatalogExercise) {
        openDraft(ExerciseEditorState(exercise.name, exercise.type, details = exercise))
    }

    private fun openDraft(draft: ExerciseEditorState?) {
        state.update { ExerciseEditorUiState(draft = draft, draftVersion = it.draftVersion + 1) }
    }

    fun close() {
        openDraft(null)
    }

    fun changeName(name: String) {
        val normalized = name.normalizeSingleLineInput()
        state.update { it.copy(draft = it.draft?.copy(name = normalized, error = null)) }
    }

    fun selectType(type: ExerciseType) {
        state.update { it.copy(draft = it.draft?.copy(type = type, error = null)) }
    }

    fun changeDetails(change: (CatalogExercise) -> CatalogExercise) {
        state.update { current ->
            val draft = current.draft ?: return@update current
            val details = draft.details ?: return@update current
            current.copy(draft = draft.copy(details = change(details), error = null))
        }
    }

    fun save() {
        val version = state.value.draftVersion
        val current = state.value.draft ?: return
        if (current.saving) return
        val details = current.details
        if (details != null) {
            val techniqueCount = details.technique.orEmpty().trimmedGraphemeCount()
            if (techniqueCount > TECHNIQUE_MAX_GRAPHEMES) {
                state.update {
                    it.copy(draft = current.copy(showValidation = true, error = "Техника не длиннее $TECHNIQUE_MAX_GRAPHEMES символов"))
                }
                return
            }
        } else {
            val validationError = when {
                current.name.isBlank() -> "Введи название упражнения"
                current.name.trimmedGraphemeCount() > EXERCISE_NAME_MAX_GRAPHEMES ->
                    "Название не длиннее $EXERCISE_NAME_MAX_GRAPHEMES символов"
                current.type == null -> "Выбери тип записи"
                else -> null
            }
            if (validationError != null) {
                state.update { it.copy(draft = current.copy(showValidation = true, error = validationError)) }
                return
            }
        }
        val type = current.type ?: return
        val normalizedDetails = details?.let {
            it.copy(technique = it.technique?.trim()?.takeIf(String::isNotEmpty))
        }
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
            val saved = normalizedDetails?.also { catalog.saveDetails(it) }
                ?: catalog.create(current.name.trim(), type)
            state.update {
                if (it.draftVersion == version) it.copy(pendingEvent = ExerciseEditorEvent.Saved(saved)) else it
            }
            true
        }
    }

    fun consumeEvent(event: ExerciseEditorEvent) {
        state.consumePendingEvent(event, ExerciseEditorUiState::pendingEvent) { it.copy(pendingEvent = null) }
    }
}
