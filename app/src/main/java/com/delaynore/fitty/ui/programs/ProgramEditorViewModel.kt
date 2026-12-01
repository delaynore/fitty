package com.delaynore.fitty.ui.programs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.usesRepetitions
import com.delaynore.fitty.data.programs.ProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.domain.DAY_NAME_MAX_GRAPHEMES
import com.delaynore.fitty.domain.LightTargetResult
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.calculateLightTarget
import com.delaynore.fitty.domain.inputText
import com.delaynore.fitty.domain.normalizeSingleLineInput
import com.delaynore.fitty.domain.trimmedGraphemeCount
import com.delaynore.fitty.domain.validateProgramName
import com.delaynore.fitty.ui.launchPersistenceSave
import com.delaynore.fitty.domain.parseGoal
import com.delaynore.fitty.ui.consumePendingEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class ExerciseDraft(
    val id: Long,
    val name: String,
    val sets: String = "",
    val target: String = "",
    val catalogExerciseId: String? = null,
    val type: ExerciseType = ExerciseType.WEIGHT_AND_REPS,
    val progressionEnabled: Boolean = type.usesRepetitions,
    val lightManualOverride: Boolean = false,
    val lightRecommendedSets: Int? = null,
    val lightGoal: ExerciseGoal? = null,
) {
    val valid: Boolean
        get() = name.isNotBlank() && sets.validRecommendation() && validTarget

    val goal get() = type.parseGoal(target)
    val validTarget get() = target.isBlank() || goal != null

    fun withRecalculatedLight(rule: LightWeekRule): ExerciseDraft {
        if (lightManualOverride) return this
        val result = calculateLightTarget(
            type = type,
            heavySets = sets.trim().toIntOrNull(),
            heavyGoal = goal,
            rule = rule,
            progressionEnabled = progressionEnabled,
            heavyValid = sets.validRecommendation() && validTarget,
        )
        return when (result) {
            is LightTargetResult.Computed -> copy(
                lightRecommendedSets = result.sets,
                lightGoal = result.goal,
            )
            LightTargetResult.PausedInvalidHeavy -> this
        }
    }

    fun withoutAutoLight(): ExerciseDraft =
        if (lightManualOverride) this else copy(lightRecommendedSets = null, lightGoal = null)

    fun toExercise() = TrainingExercise(
        id = id,
        name = name,
        recommendedSets = sets.trim().toIntOrNull(),
        goal = goal,
        catalogExerciseId = catalogExerciseId,
        type = type,
        progressionEnabled = progressionEnabled,
        lightManualOverride = lightManualOverride,
        lightRecommendedSets = lightRecommendedSets,
        lightGoal = lightGoal,
    )
}

internal fun String.validRecommendation() = isBlank() || (trim().toIntOrNull() ?: 0) > 0

internal data class TrainingDayDraft(val id: Long, val name: String, val exercises: List<ExerciseDraft>) {
    val valid: Boolean
        get() = name.isNotBlank() &&
            name.trimmedGraphemeCount() <= DAY_NAME_MAX_GRAPHEMES &&
            exercises.isNotEmpty() &&
            exercises.all { it.valid }

    fun toDay() = TrainingDay(id, name.trim(), exercises.map { it.toExercise() })
}

private const val UNDO_MILLIS = 5_000L

internal data class ProgramEditorUiState(
    val draftVersion: Long = 0,
    val editing: Boolean = false,
    val programId: Long = 0,
    val name: String = "",
    val days: List<TrainingDayDraft> = emptyList(),
    val alternatingWeeks: Boolean = false,
    val lightWeekRule: LightWeekRule = LightWeekRule.EASIER_SETS,
    val initialName: String = "",
    val initialDays: List<TrainingDayDraft> = emptyList(),
    val initialAlternatingWeeks: Boolean = false,
    val initialLightWeekRule: LightWeekRule = LightWeekRule.EASIER_SETS,
    val undoDeadlines: Map<Long, Long> = emptyMap(),
    val editingDayId: Long? = null,
    val saving: Boolean = false,
    val error: String? = null,
    val showProgramErrors: Boolean = false,
    val showDayErrors: Boolean = false,
    val pendingEvent: ProgramEditorEvent? = null,
) {
    val visibleDays get() = days.filterNot { it.id in undoDeadlines }
    val removedDays get() = undoDeadlines.keys.mapNotNull { id -> days.find { it.id == id } }
    val editingDay get() = days.find { it.id == editingDayId }
    val manualLightOverridesCount: Int
        get() = visibleDays.sumOf { day -> day.exercises.count { it.lightManualOverride } }
    val hasChanges
        get() = name != initialName ||
            visibleDays != initialDays ||
            alternatingWeeks != initialAlternatingWeeks ||
            lightWeekRule != initialLightWeekRule
    val editingExistingProgram get() = programId > 0
}

internal sealed interface ProgramEditorEvent {
    data class OpenDay(val id: Long) : ProgramEditorEvent
    data object Saved : ProgramEditorEvent
    data object DayFinished : ProgramEditorEvent
}

internal class ProgramEditorViewModel(
    private val programs: ProgramsRepository,
    private val clock: () -> Long,
) : ViewModel() {
    private val state = MutableStateFlow(ProgramEditorUiState())
    val uiState = state.asStateFlow()
    private var nextDraftId = -1L

    fun openEditor(program: TrainingProgram? = null) {
        val name = program?.name.orEmpty()
        val alternatingWeeks = program?.alternatingWeeks ?: false
        val lightWeekRule = program?.lightWeekRule ?: LightWeekRule.EASIER_SETS
        val days = program?.days.orEmpty().map { day ->
            TrainingDayDraft(day.id, day.name, day.exercises.map { exercise ->
                ExerciseDraft(
                    id = exercise.id,
                    name = exercise.name,
                    sets = exercise.recommendedSets?.toString().orEmpty(),
                    target = exercise.goal?.inputText().orEmpty(),
                    catalogExerciseId = exercise.catalogExerciseId,
                    type = exercise.type,
                    progressionEnabled = exercise.progressionEnabled,
                    lightManualOverride = exercise.lightManualOverride,
                    lightRecommendedSets = exercise.lightRecommendedSets,
                    lightGoal = exercise.lightGoal,
                )
            })
        }
        state.update {
            it.copy(
                draftVersion = it.draftVersion + 1,
                editing = true,
                programId = program?.id ?: 0,
                name = name,
                days = days,
                alternatingWeeks = alternatingWeeks,
                lightWeekRule = lightWeekRule,
                initialName = name,
                initialDays = days,
                initialAlternatingWeeks = alternatingWeeks,
                initialLightWeekRule = lightWeekRule,
                undoDeadlines = emptyMap(),
                editingDayId = null,
                error = null,
                showProgramErrors = false,
                showDayErrors = false,
            )
        }
    }

    fun setAlternatingWeeks(enabled: Boolean) {
        state.update { current ->
            if (current.alternatingWeeks == enabled) return@update current
            val nextRule = if (enabled && !current.initialAlternatingWeeks && current.days == current.initialDays) {
                LightWeekRule.EASIER_SETS
            } else {
                current.lightWeekRule
            }
            val updatedDays = current.days.map { day ->
                day.copy(
                    exercises = day.exercises.map { exercise ->
                        if (enabled) exercise.withRecalculatedLight(nextRule)
                        else exercise.withoutAutoLight()
                    },
                )
            }
            current.copy(
                alternatingWeeks = enabled,
                lightWeekRule = nextRule,
                days = updatedDays,
                error = null,
            )
        }
    }

    fun changeLightWeekRule(rule: LightWeekRule) {
        state.update { current ->
            if (current.lightWeekRule == rule) return@update current
            val updatedDays = if (current.alternatingWeeks) {
                current.days.map { day ->
                    day.copy(exercises = day.exercises.map { it.withRecalculatedLight(rule) })
                }
            } else {
                current.days
            }
            current.copy(
                lightWeekRule = rule,
                days = updatedDays,
                error = null,
            )
        }
    }

    fun changeName(value: String) {
        val normalized = value.normalizeSingleLineInput()
        state.update { it.copy(name = normalized, error = null) }
    }

    fun addDay() {
        val day = TrainingDayDraft(nextDraftId--, "", emptyList())
        state.update { it.copy(days = it.days + day, editingDayId = day.id, showDayErrors = false, error = null, pendingEvent = ProgramEditorEvent.OpenDay(day.id)) }
    }

    fun openDay(id: Long) {
        state.update {
            it.withEditingDay(id).copy(pendingEvent = ProgramEditorEvent.OpenDay(id))
        }
    }

    fun selectEditingDay(id: Long) {
        state.update { it.withEditingDay(id) }
    }

    private fun ProgramEditorUiState.withEditingDay(id: Long) =
        copy(editingDayId = id, showDayErrors = false, error = null)

    fun changeDayName(value: String) = updateDay { it.copy(name = value.normalizeSingleLineInput()) }

    fun selectExercise(exercise: CatalogExercise, legacyId: Long?) {
        val newId = if (legacyId == null) nextDraftId-- else null
        updateDay { day ->
            if (newId != null) {
                day.copy(exercises = day.exercises + ExerciseDraft(
                    id = newId,
                    name = exercise.name,
                    catalogExerciseId = exercise.id,
                    type = exercise.type,
                ))
            } else {
                day.copy(exercises = day.exercises.map { draft ->
                    if (draft.id != legacyId || draft.catalogExerciseId != null) draft else draft.copy(
                        name = exercise.name,
                        target = if (draft.type == exercise.type) draft.target else "",
                        catalogExerciseId = exercise.id,
                        type = exercise.type,
                    )
                })
            }
        }
    }

    fun deleteExercise(id: Long) = updateDay { day -> day.copy(exercises = day.exercises.filterNot { it.id == id }) }

    fun changeExercise(id: Long, change: (ExerciseDraft) -> ExerciseDraft) = updateDay { day ->
        day.copy(exercises = day.exercises.map { if (it.id == id) change(it) else it })
    }

    fun moveExercise(id: Long, destination: Int) = updateDay { day ->
        val source = day.exercises.indexOfFirst { it.id == id }
        if (source == -1 || destination !in day.exercises.indices || source == destination) {
            day
        } else {
            val exercises = day.exercises.toMutableList()
            exercises.add(destination, exercises.removeAt(source))
            day.copy(exercises = exercises)
        }
    }

    fun finishDay() {
        if (state.value.editingDay?.valid == true) state.update { it.copy(pendingEvent = ProgramEditorEvent.DayFinished) }
        else state.update { it.copy(showDayErrors = true) }
    }

    private fun updateDay(change: (TrainingDayDraft) -> TrainingDayDraft) {
        state.update { current ->
            current.copy(days = current.days.map { if (it.id == current.editingDayId) change(it) else it })
        }
    }

    fun removeDay(id: Long) {
        val current = state.value
        if (id in current.undoDeadlines || current.days.none { it.id == id }) return
        val deadline = clock() + UNDO_MILLIS
        state.update { it.copy(undoDeadlines = it.undoDeadlines + (id to deadline)) }
        viewModelScope.launch {
            delay(UNDO_MILLIS)
            state.update {
                if (it.draftVersion == current.draftVersion && it.undoDeadlines[id] == deadline) {
                    it.copy(days = it.days.filterNot { day -> day.id == id }, undoDeadlines = it.undoDeadlines - id)
                } else {
                    it
                }
            }
        }
    }

    fun restoreDay(id: Long) {
        val deadline = state.value.undoDeadlines[id] ?: return
        if (clock() < deadline) state.update { it.copy(undoDeadlines = it.undoDeadlines - id) }
    }

    fun saveProgram() {
        val current = state.value
        if (current.saving) return
        val days = current.visibleDays
        val nameError = validateProgramName(current.name)
        if (nameError != null) {
            state.update { it.copy(showProgramErrors = true, error = null) }
            return
        }
        if (days.isEmpty()) {
            state.update { it.copy(showProgramErrors = true, error = "Добавь хотя бы один тренировочный день") }
            return
        }
        val invalidDay = days.firstOrNull { !it.valid }
        if (invalidDay != null) {
            state.update { it.copy(editingDayId = invalidDay.id, showDayErrors = true, error = null) }
            state.update { it.copy(pendingEvent = ProgramEditorEvent.OpenDay(invalidDay.id)) }
            return
        }
        val program = TrainingProgram(
            id = current.programId,
            name = current.name.trim(),
            days = days.map { it.toDay() },
            alternatingWeeks = current.alternatingWeeks,
            lightWeekRule = current.lightWeekRule,
        )
        viewModelScope.launchPersistenceSave(
            state = state,
            isBusy = { it.saving },
            onStart = { it.copy(saving = true, error = null) },
            onFailure = { it.copy(error = "Не удалось сохранить программу") },
            onFinish = { it.copy(saving = false) },
        ) {
            programs.saveProgram(program)
            state.update { it.copy(pendingEvent = ProgramEditorEvent.Saved) }
            true
        }
    }

    fun consumeEvent(event: ProgramEditorEvent) {
        state.consumePendingEvent(event, ProgramEditorUiState::pendingEvent) { it.copy(pendingEvent = null) }
    }
}
