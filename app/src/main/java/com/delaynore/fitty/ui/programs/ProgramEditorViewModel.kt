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
import com.delaynore.fitty.data.workouts.InProgressWorkout
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.DAY_NAME_MAX_GRAPHEMES
import com.delaynore.fitty.domain.DayReplaceTargetState
import com.delaynore.fitty.domain.DistanceDisplayUnit
import com.delaynore.fitty.domain.ExerciseTargetValidation
import com.delaynore.fitty.domain.LightTargetResult
import com.delaynore.fitty.domain.LightWeekHint
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.TargetValidationError
import com.delaynore.fitty.domain.TargetValidationResult
import com.delaynore.fitty.domain.autoDistanceDisplayUnit
import com.delaynore.fitty.domain.calculateLightTargetFromValidated
import com.delaynore.fitty.domain.formatCopyDayName
import com.delaynore.fitty.domain.formatDecimal
import com.delaynore.fitty.domain.normalizeSingleLineInput
import com.delaynore.fitty.domain.transferDayReplaceTarget
import com.delaynore.fitty.domain.trimmedGraphemeCount
import com.delaynore.fitty.domain.validateDayName
import com.delaynore.fitty.domain.validateDistanceInput
import com.delaynore.fitty.domain.validateDurationInput
import com.delaynore.fitty.domain.validateExactRepetitions
import com.delaynore.fitty.domain.validateProgramName
import com.delaynore.fitty.domain.validateRepetitionsRange
import com.delaynore.fitty.domain.validateSets
import com.delaynore.fitty.ui.UNDO_SNACKBAR_DURATION_MS
import com.delaynore.fitty.ui.consumePendingEvent
import com.delaynore.fitty.ui.launchPersistenceSave
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class RepsTargetMode {
    EXACT,
    RANGE,
    NONE,
}

internal data class ExerciseDraft(
    val id: Long,
    val name: String,
    val sets: String = "",
    val target: String = "",
    val targetMax: String = "",
    val repsMode: RepsTargetMode = RepsTargetMode.EXACT,
    val distanceUnit: DistanceDisplayUnit = DistanceDisplayUnit.METERS,
    val catalogExerciseId: String? = null,
    val catalogVariantId: String? = null,
    val type: ExerciseType = ExerciseType.WEIGHT_AND_REPS,
    val progressionEnabled: Boolean = type.usesRepetitions,
    val lightManualOverride: Boolean = false,
    val lightRecommendedSets: Int? = null,
    val lightGoal: ExerciseGoal? = null,
    val lightSets: String = "",
    val lightTarget: String = "",
    val lightTargetMax: String = "",
    val lightRepsMode: RepsTargetMode = RepsTargetMode.EXACT,
    val lightDistanceUnit: DistanceDisplayUnit = DistanceDisplayUnit.METERS,
    val lightHint: LightWeekHint? = null,
    val lightAutoPaused: Boolean = false,
) {
    val heavyValidation: ExerciseTargetValidation
        get() = validateTargetSide(type, sets, target, targetMax, repsMode, distanceUnit)

    val lightValidation: ExerciseTargetValidation
        get() = if (lightManualOverride) {
            validateTargetSide(type, lightSets, lightTarget, lightTargetMax, lightRepsMode, lightDistanceUnit)
        } else {
            ExerciseTargetValidation(
                sets = TargetValidationResult(value = lightRecommendedSets),
                goal = TargetValidationResult(value = lightGoal),
            )
        }

    val valid: Boolean
        get() = name.isNotBlank() && heavyValidation.isValid && (!lightManualOverride || lightValidation.isValid)

    val goal: ExerciseGoal? get() = heavyValidation.goal.value
    val validTarget: Boolean get() = heavyValidation.goal.isValid

    val effectiveLightSets: Int?
        get() = if (lightManualOverride) lightValidation.sets.value else lightRecommendedSets

    val effectiveLightGoal: ExerciseGoal?
        get() = if (lightManualOverride) lightValidation.goal.value else lightGoal

    fun withRecalculatedLight(rule: LightWeekRule): ExerciseDraft {
        if (lightManualOverride) return this
        val result = calculateLightTargetFromValidated(
            type = type,
            heavy = heavyValidation,
            rule = rule,
            progressionEnabled = progressionEnabled,
        )
        return when (result) {
            is LightTargetResult.Computed -> {
                val unit = (result.goal as? ExerciseGoal.Distance)?.let { autoDistanceDisplayUnit(it.meters) }
                    ?: DistanceDisplayUnit.METERS
                copy(
                    lightRecommendedSets = result.sets,
                    lightGoal = result.goal,
                    lightSets = result.sets?.toString().orEmpty(),
                    lightTarget = formatGoalPrimaryInput(result.goal, unit),
                    lightTargetMax = (result.goal as? ExerciseGoal.Repetitions)?.maxRepetitions?.toString().orEmpty(),
                    lightRepsMode = repsModeFor(result.goal),
                    lightDistanceUnit = unit,
                    lightHint = result.hint,
                    lightAutoPaused = false,
                )
            }
            LightTargetResult.PausedInvalidHeavy -> copy(
                lightHint = null,
                lightAutoPaused = true,
            )
        }
    }

    fun withoutAutoLight(): ExerciseDraft =
        if (lightManualOverride) this else copy(
            lightRecommendedSets = null,
            lightGoal = null,
            lightSets = "",
            lightTarget = "",
            lightTargetMax = "",
            lightRepsMode = RepsTargetMode.EXACT,
            lightDistanceUnit = DistanceDisplayUnit.METERS,
            lightHint = null,
            lightAutoPaused = false,
        )

    fun toExercise() = TrainingExercise(
        id = id,
        name = name,
        recommendedSets = heavyValidation.sets.value,
        goal = heavyValidation.goal.value,
        catalogExerciseId = catalogExerciseId,
        catalogVariantId = catalogVariantId,
        type = type,
        progressionEnabled = progressionEnabled,
        lightManualOverride = lightManualOverride,
        lightRecommendedSets = effectiveLightSets,
        lightGoal = effectiveLightGoal,
    )
}

internal fun String.validRecommendation() = validateSets(this).isValid

internal fun TargetValidationError.message(): String = when (this) {
    TargetValidationError.SETS_INVALID_FORMAT,
    TargetValidationError.SETS_OUT_OF_RANGE,
    -> "От 1 до 99 подходов"
    TargetValidationError.REPS_INVALID -> "Укажи целое число повторений ≥ 1"
    TargetValidationError.REPS_RANGE_INCOMPLETE -> "Заполни оба поля диапазона"
    TargetValidationError.REPS_RANGE_ORDER -> "«От» должно быть меньше «до»"
    TargetValidationError.DURATION_INVALID_FORMAT -> "Укажи время в секундах"
    TargetValidationError.DURATION_TOO_SHORT -> "Минимум 5 с (0:05)"
    TargetValidationError.DURATION_INVALID_STEP -> "Время должно быть кратно 5 с"
    TargetValidationError.DISTANCE_INVALID_FORMAT -> "Укажи корректную дистанцию"
    TargetValidationError.DISTANCE_TOO_SHORT -> "Минимум 1 м"
}

private fun validateTargetSide(
    type: ExerciseType,
    setsRaw: String,
    targetRaw: String,
    targetMaxRaw: String,
    repsMode: RepsTargetMode,
    distanceUnit: DistanceDisplayUnit,
): ExerciseTargetValidation {
    val sets = validateSets(setsRaw)
    val goal: TargetValidationResult<ExerciseGoal> = when (type) {
        ExerciseType.WEIGHT_AND_REPS, ExerciseType.REPS -> when (repsMode) {
            RepsTargetMode.NONE -> TargetValidationResult()
            RepsTargetMode.EXACT -> validateExactRepetitions(targetRaw)
            RepsTargetMode.RANGE -> validateRepetitionsRange(targetRaw, targetMaxRaw)
        }
        ExerciseType.DURATION -> validateDurationInput(targetRaw)
        ExerciseType.DISTANCE -> validateDistanceInput(targetRaw, distanceUnit)
    }
    return ExerciseTargetValidation(sets = sets, goal = goal)
}

private fun repsModeFor(goal: ExerciseGoal?): RepsTargetMode = when (goal) {
    is ExerciseGoal.Repetitions -> if (goal.maxRepetitions != null) RepsTargetMode.RANGE else RepsTargetMode.EXACT
    else -> RepsTargetMode.EXACT
}

private fun formatGoalPrimaryInput(goal: ExerciseGoal?, distanceUnit: DistanceDisplayUnit): String = when (goal) {
    is ExerciseGoal.Repetitions -> goal.repetitions.toString()
    is ExerciseGoal.Duration -> goal.seconds.toString()
    is ExerciseGoal.Distance -> when (distanceUnit) {
        DistanceDisplayUnit.METERS -> formatDecimal(goal.meters)
        DistanceDisplayUnit.KILOMETERS -> formatDecimal(goal.meters / 1000.0)
    }
    null -> ""
}

internal data class TrainingDayDraft(val id: Long, val name: String, val exercises: List<ExerciseDraft>) {
    val valid: Boolean
        get() = name.isNotBlank() &&
            name.trimmedGraphemeCount() <= DAY_NAME_MAX_GRAPHEMES &&
            exercises.isNotEmpty() &&
            exercises.all { it.valid }

    val validationMessage: String?
        get() = validateDayName(name)
            ?: if (exercises.isEmpty()) "Добавь хотя бы одно упражнение"
            else if (exercises.any { !it.valid }) "Проверь параметры упражнений"
            else null

    val manualLightOverridesCount: Int
        get() = exercises.count { it.lightManualOverride }

    fun toDay() = TrainingDay(id, name.trim(), exercises.map { it.toExercise() })
}

internal data class PendingDayUndo(
    val day: TrainingDayDraft,
    val index: Int,
    val token: Long,
    val deadlineMillis: Long,
)

internal data class PendingExerciseUndo(
    val dayId: Long,
    val exercise: ExerciseDraft,
    val index: Int,
    val token: Long,
    val deadlineMillis: Long,
)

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
    val hasRunningWorkout: Boolean = false,
    val pendingDayUndo: PendingDayUndo? = null,
    val pendingExerciseUndo: PendingExerciseUndo? = null,
    val editingDayId: Long? = null,
    val newDayId: Long? = null,
    val expandedExerciseId: Long? = null,
    val isCopyDaySession: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
    val showProgramErrors: Boolean = false,
    val showDayErrors: Boolean = false,
    val pendingEvent: ProgramEditorEvent? = null,
) {
    val programDays get() = if (newDayId == null) days else days.filterNot { it.id == newDayId }
    val editingDay get() = days.find { it.id == editingDayId }
    val manualLightOverridesCount: Int
        get() = programDays.sumOf { it.manualLightOverridesCount }
    val hasChanges
        get() = name != initialName ||
            programDays != initialDays ||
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
    private val workouts: WorkoutsRepository,
) : ViewModel() {
    private val state = MutableStateFlow(ProgramEditorUiState())
    val isEditing: Boolean get() = state.value.editing
    val uiState = combine(state, workouts.inProgressWorkout) { local, running ->
        local.copy(hasRunningWorkout = local.matchesRunningWorkout(running))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgramEditorUiState())

    private var nextDraftId = -1L
    private var nextUndoToken = 1L
    private var copyDayInitialDraft: TrainingDayDraft? = null

    fun openEditor(program: TrainingProgram? = null) {
        val name = program?.name.orEmpty()
        val alternatingWeeks = program?.alternatingWeeks ?: false
        val lightWeekRule = program?.lightWeekRule ?: LightWeekRule.EASIER_SETS
        val days = program?.days.orEmpty().map { day ->
            TrainingDayDraft(day.id, day.name, day.exercises.map { exercise ->
                val heavyUnit = (exercise.goal as? ExerciseGoal.Distance)?.let { autoDistanceDisplayUnit(it.meters) }
                    ?: DistanceDisplayUnit.METERS
                val lightUnit = (exercise.lightGoal as? ExerciseGoal.Distance)?.let { autoDistanceDisplayUnit(it.meters) }
                    ?: DistanceDisplayUnit.METERS
                val draft = ExerciseDraft(
                    id = exercise.id,
                    name = exercise.name,
                    sets = exercise.recommendedSets?.toString().orEmpty(),
                    target = formatGoalPrimaryInput(exercise.goal, heavyUnit),
                    targetMax = (exercise.goal as? ExerciseGoal.Repetitions)?.maxRepetitions?.toString().orEmpty(),
                    repsMode = repsModeFor(exercise.goal),
                    distanceUnit = heavyUnit,
                    catalogExerciseId = exercise.catalogExerciseId,
                    catalogVariantId = exercise.catalogVariantId,
                    type = exercise.type,
                    progressionEnabled = exercise.progressionEnabled,
                    lightManualOverride = exercise.lightManualOverride,
                    lightRecommendedSets = exercise.lightRecommendedSets,
                    lightGoal = exercise.lightGoal,
                    lightSets = exercise.lightRecommendedSets?.toString().orEmpty(),
                    lightTarget = formatGoalPrimaryInput(exercise.lightGoal, lightUnit),
                    lightTargetMax = (exercise.lightGoal as? ExerciseGoal.Repetitions)?.maxRepetitions?.toString().orEmpty(),
                    lightRepsMode = repsModeFor(exercise.lightGoal),
                    lightDistanceUnit = lightUnit,
                )
                if (alternatingWeeks && !draft.lightManualOverride) draft.withRecalculatedLight(lightWeekRule) else draft
            })
        }
        val programId = program?.id ?: 0L
        copyDayInitialDraft = null
        state.update {
            it.copy(
                draftVersion = it.draftVersion + 1,
                editing = true,
                programId = programId,
                name = name,
                days = days,
                alternatingWeeks = alternatingWeeks,
                lightWeekRule = lightWeekRule,
                initialName = name,
                initialDays = days,
                initialAlternatingWeeks = alternatingWeeks,
                initialLightWeekRule = lightWeekRule,
                pendingDayUndo = null,
                pendingExerciseUndo = null,
                editingDayId = null,
                newDayId = null,
                expandedExerciseId = null,
                isCopyDaySession = false,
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
        if (state.value.newDayId != null) return
        val day = TrainingDayDraft(nextDraftId--, "", emptyList())
        copyDayInitialDraft = null
        state.update {
            it.copy(
                days = it.days + day,
                pendingDayUndo = null,
                editingDayId = day.id,
                newDayId = day.id,
                expandedExerciseId = null,
                isCopyDaySession = false,
                showDayErrors = false,
                error = null,
                pendingEvent = ProgramEditorEvent.OpenDay(day.id),
            )
        }
    }

    fun duplicateDay(id: Long) {
        val source = state.value.days.firstOrNull { it.id == id } ?: return
        val copy = TrainingDayDraft(
            id = nextDraftId--,
            name = formatCopyDayName(source.name),
            exercises = source.exercises.map { it.copy(id = nextDraftId--) },
        )
        copyDayInitialDraft = copy
        state.update {
            it.copy(
                days = it.days + copy,
                pendingDayUndo = null,
                editingDayId = copy.id,
                expandedExerciseId = null,
                isCopyDaySession = true,
                showDayErrors = false,
                error = null,
                pendingEvent = ProgramEditorEvent.OpenDay(copy.id),
            )
        }
    }

    fun openDay(id: Long) {
        copyDayInitialDraft = null
        state.update {
            it.withEditingDay(id).copy(
                pendingDayUndo = null,
                pendingEvent = ProgramEditorEvent.OpenDay(id),
            )
        }
    }

    fun selectEditingDay(id: Long) {
        copyDayInitialDraft = null
        state.update { it.withEditingDay(id) }
    }

    private fun ProgramEditorUiState.withEditingDay(id: Long) = copy(
        editingDayId = id,
        expandedExerciseId = null,
        pendingExerciseUndo = null,
        isCopyDaySession = false,
        showDayErrors = false,
        error = null,
    )

    fun toggleExerciseExpanded(id: Long) {
        state.update { current ->
            current.copy(expandedExerciseId = if (current.expandedExerciseId == id) null else id)
        }
    }

    fun collapseExercise() {
        state.update { it.copy(expandedExerciseId = null) }
    }

    fun leaveDayEditor() {
        val initialCopy = copyDayInitialDraft
        copyDayInitialDraft = null
        state.update { current ->
            val day = current.editingDay
            val shouldDiscard = when {
                day == null -> false
                current.isCopyDaySession && day == initialCopy -> true
                day.id == current.newDayId && day.name.isBlank() && day.exercises.isEmpty() -> true
                else -> false
            }
            current.copy(
                days = if (shouldDiscard) current.days.filterNot { it.id == day!!.id } else current.days,
                editingDayId = null,
                newDayId = null,
                expandedExerciseId = null,
                pendingExerciseUndo = null,
                isCopyDaySession = false,
                showDayErrors = false,
            )
        }
    }

    fun moveDay(id: Long, destination: Int) {
        state.update { current ->
            val source = current.days.indexOfFirst { it.id == id }
            if (source == -1 || destination !in current.days.indices || source == destination) {
                current
            } else {
                val updated = current.days.toMutableList()
                updated.add(destination, updated.removeAt(source))
                current.copy(days = updated, error = null)
            }
        }
    }

    fun changeDayName(value: String) = updateDay { it.copy(name = value.normalizeSingleLineInput()) }

    fun selectExercise(exercise: CatalogExercise, replaceId: Long?) {
        val newId = if (replaceId == null) nextDraftId-- else null
        state.update { current ->
            val updatedDays = current.days.map { day ->
                if (day.id != current.editingDayId) day
                else if (newId != null) {
                    val base = ExerciseDraft(
                        id = newId,
                        name = exercise.name,
                        catalogExerciseId = exercise.id,
                        catalogVariantId = exercise.effectiveVariantId,
                        type = exercise.type,
                    )
                    val added = if (current.alternatingWeeks) base.withRecalculatedLight(current.lightWeekRule) else base
                    day.copy(exercises = day.exercises + added)
                } else {
                    day.copy(exercises = day.exercises.map { draft ->
                        if (draft.id != replaceId) draft else {
                            val heavyValidation = draft.heavyValidation
                            val transfer = transferDayReplaceTarget(
                                current = DayReplaceTargetState(
                                    type = draft.type,
                                    heavySets = heavyValidation.sets.value,
                                    heavyGoal = heavyValidation.goal.value,
                                    progressionEnabled = draft.progressionEnabled,
                                    lightManualOverride = draft.lightManualOverride,
                                    lightSets = draft.effectiveLightSets,
                                    lightGoal = draft.effectiveLightGoal,
                                    lightHint = draft.lightHint,
                                    lightAutoPaused = draft.lightAutoPaused,
                                ),
                                toType = exercise.type,
                                alternatingWeeks = current.alternatingWeeks,
                                lightWeekRule = current.lightWeekRule,
                                heavySetsValid = heavyValidation.sets.isValid,
                                heavyValid = heavyValidation.isValid,
                            )
                            val transferred = transfer.state
                            if (transfer.compatible) {
                                val updated = draft.copy(
                                    name = exercise.name,
                                    catalogExerciseId = exercise.id,
                                    catalogVariantId = exercise.effectiveVariantId,
                                    type = exercise.type,
                                    progressionEnabled = transferred.progressionEnabled,
                                    lightManualOverride = transferred.lightManualOverride,
                                )
                                if (updated.lightManualOverride) {
                                    updated
                                } else {
                                    val lightUnit = (transferred.lightGoal as? ExerciseGoal.Distance)
                                        ?.let { autoDistanceDisplayUnit(it.meters) }
                                        ?: DistanceDisplayUnit.METERS
                                    updated.copy(
                                        lightRecommendedSets = transferred.lightSets,
                                        lightGoal = transferred.lightGoal,
                                        lightSets = transferred.lightSets?.toString().orEmpty(),
                                        lightTarget = formatGoalPrimaryInput(transferred.lightGoal, lightUnit),
                                        lightTargetMax = (transferred.lightGoal as? ExerciseGoal.Repetitions)
                                            ?.maxRepetitions?.toString().orEmpty(),
                                        lightRepsMode = repsModeFor(transferred.lightGoal),
                                        lightDistanceUnit = lightUnit,
                                        lightHint = transferred.lightHint,
                                        lightAutoPaused = transferred.lightAutoPaused,
                                    )
                                }
                            } else {
                                val resetRepsMode = if (exercise.type.usesRepetitions) {
                                    RepsTargetMode.NONE
                                } else {
                                    RepsTargetMode.EXACT
                                }
                                draft.copy(
                                    name = exercise.name,
                                    target = "",
                                    targetMax = "",
                                    repsMode = resetRepsMode,
                                    distanceUnit = DistanceDisplayUnit.METERS,
                                    catalogExerciseId = exercise.id,
                                    catalogVariantId = exercise.effectiveVariantId,
                                    type = exercise.type,
                                    progressionEnabled = transferred.progressionEnabled,
                                    lightManualOverride = transferred.lightManualOverride,
                                    lightRecommendedSets = transferred.lightSets,
                                    lightGoal = null,
                                    lightSets = transferred.lightSets?.toString().orEmpty(),
                                    lightTarget = "",
                                    lightTargetMax = "",
                                    lightRepsMode = resetRepsMode,
                                    lightDistanceUnit = DistanceDisplayUnit.METERS,
                                    lightHint = transferred.lightHint,
                                    lightAutoPaused = transferred.lightAutoPaused,
                                )
                            }
                        }
                    })
                }
            }
            current.copy(
                days = updatedDays,
                expandedExerciseId = newId ?: replaceId,
            )
        }
    }

    fun deleteExercise(id: Long) {
        val current = state.value
        val dayId = current.editingDayId ?: return
        val day = current.days.firstOrNull { it.id == dayId } ?: return
        val index = day.exercises.indexOfFirst { it.id == id }
        if (index == -1) return
        val removed = day.exercises[index]
        val token = nextUndoToken++
        val deadline = clock() + UNDO_SNACKBAR_DURATION_MS
        val draftVersion = current.draftVersion
        state.update { state ->
            state.copy(
                days = state.days.map { d ->
                    if (d.id == dayId) d.copy(exercises = d.exercises.filterNot { it.id == id }) else d
                },
                expandedExerciseId = if (state.expandedExerciseId == id) null else state.expandedExerciseId,
                pendingExerciseUndo = PendingExerciseUndo(
                    dayId = dayId,
                    exercise = removed,
                    index = index,
                    token = token,
                    deadlineMillis = deadline,
                ),
            )
        }
        scheduleUndoExpiry(
            draftVersion = draftVersion,
            isActive = { it.pendingExerciseUndo?.token == token },
            clear = { it.copy(pendingExerciseUndo = null) },
        )
    }

    fun restoreExercise() {
        val pending = state.value.pendingExerciseUndo ?: return
        if (clock() >= pending.deadlineMillis) {
            state.update { it.copy(pendingExerciseUndo = null) }
            return
        }
        state.update { current ->
            if (current.pendingExerciseUndo?.token != pending.token) return@update current
            current.copy(
                days = current.days.map { day ->
                    if (day.id != pending.dayId) day else {
                        val updated = day.exercises.toMutableList()
                        updated.add(pending.index.coerceIn(0, updated.size), pending.exercise)
                        day.copy(exercises = updated)
                    }
                },
                pendingExerciseUndo = null,
            )
        }
    }

    fun changeExercise(id: Long, change: (ExerciseDraft) -> ExerciseDraft) {
        state.update { current ->
            current.copy(
                days = current.days.map { day ->
                    if (day.id != current.editingDayId) day else {
                        day.copy(
                            exercises = day.exercises.map { ex ->
                                if (ex.id != id) ex else {
                                    val updated = change(ex)
                                    if (current.alternatingWeeks && !updated.lightManualOverride) {
                                        updated.withRecalculatedLight(current.lightWeekRule)
                                    } else {
                                        updated
                                    }
                                }
                            },
                        )
                    }
                },
            )
        }
    }

    fun changeLightDistanceUnit(id: Long, unit: DistanceDisplayUnit) {
        updateDay { day ->
            day.copy(
                exercises = day.exercises.map { ex ->
                    if (ex.id != id) ex else {
                        val formatted = (ex.effectiveLightGoal as? ExerciseGoal.Distance)?.let { distance ->
                            formatGoalPrimaryInput(distance, unit)
                        } ?: ex.lightTarget
                        ex.copy(
                            lightDistanceUnit = unit,
                            lightTarget = formatted,
                        )
                    }
                },
            )
        }
    }

    fun resetExerciseLightToRule(id: Long) {
        state.update { current ->
            current.copy(
                days = current.days.map { day ->
                    if (day.id != current.editingDayId) day else {
                        day.copy(
                            exercises = day.exercises.map { ex ->
                                if (ex.id != id) ex else {
                                    ex.copy(lightManualOverride = false)
                                        .withRecalculatedLight(current.lightWeekRule)
                                }
                            },
                        )
                    }
                },
            )
        }
    }

    fun enableManualLightForExercise(id: Long) {
        changeExercise(id) { ex ->
            ex.copy(
                lightManualOverride = true,
                lightSets = ex.sets,
                lightTarget = ex.target,
                lightTargetMax = ex.targetMax,
                lightRepsMode = ex.repsMode,
                lightDistanceUnit = ex.distanceUnit,
                lightHint = null,
                lightAutoPaused = false,
            )
        }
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
        val day = state.value.editingDay
        if (day?.valid == true) {
            copyDayInitialDraft = null
            state.update {
                it.copy(
                    expandedExerciseId = null,
                    pendingExerciseUndo = null,
                    isCopyDaySession = false,
                    newDayId = null,
                    pendingEvent = ProgramEditorEvent.DayFinished,
                )
            }
        } else {
            val firstInvalidId = day?.exercises?.firstOrNull { !it.valid }?.id
            state.update {
                it.copy(
                    showDayErrors = true,
                    expandedExerciseId = firstInvalidId ?: it.expandedExerciseId,
                    pendingExerciseUndo = null,
                )
            }
        }
    }

    private fun updateDay(change: (TrainingDayDraft) -> TrainingDayDraft) {
        state.update { current ->
            current.copy(days = current.days.map { if (it.id == current.editingDayId) change(it) else it })
        }
    }

    fun removeDay(id: Long) {
        val current = state.value
        val index = current.days.indexOfFirst { it.id == id }
        if (index == -1) return
        val removed = current.days[index]
        val token = nextUndoToken++
        val deadline = clock() + UNDO_SNACKBAR_DURATION_MS
        val draftVersion = current.draftVersion
        state.update {
            it.copy(
                days = it.days.filterNot { day -> day.id == id },
                pendingDayUndo = PendingDayUndo(
                    day = removed,
                    index = index,
                    token = token,
                    deadlineMillis = deadline,
                ),
                error = null,
            )
        }
        scheduleUndoExpiry(
            draftVersion = draftVersion,
            isActive = { it.pendingDayUndo?.token == token },
            clear = { it.copy(pendingDayUndo = null) },
        )
    }

    fun restoreDay(id: Long? = null) {
        val pending = state.value.pendingDayUndo ?: return
        if (id != null && pending.day.id != id) return
        if (clock() >= pending.deadlineMillis) {
            state.update { it.copy(pendingDayUndo = null) }
            return
        }
        state.update { current ->
            if (current.pendingDayUndo?.token != pending.token) return@update current
            val updated = current.days.toMutableList()
            val targetIndex = pending.index.coerceIn(0, updated.size)
            updated.add(targetIndex, pending.day)
            current.copy(days = updated, pendingDayUndo = null)
        }
    }

    fun dismissDayUndo() {
        state.update { it.copy(pendingDayUndo = null) }
    }

    fun saveProgram() {
        val current = state.value
        if (current.saving) return
        val days = current.programDays
        val nameError = validateProgramName(current.name)
        if (nameError != null) {
            state.update { it.copy(showProgramErrors = true, pendingDayUndo = null, error = null) }
            return
        }
        if (days.isEmpty()) {
            state.update {
                it.copy(
                    showProgramErrors = true,
                    pendingDayUndo = null,
                    error = "Добавь хотя бы один тренировочный день",
                )
            }
            return
        }
        val invalidDay = days.firstOrNull { !it.valid }
        if (invalidDay != null) {
            val firstInvalidExerciseId = invalidDay.exercises.firstOrNull { !it.valid }?.id
            copyDayInitialDraft = null
            state.update {
                it.copy(
                    editingDayId = invalidDay.id,
                    expandedExerciseId = firstInvalidExerciseId,
                    isCopyDaySession = false,
                    pendingDayUndo = null,
                    showProgramErrors = true,
                    showDayErrors = true,
                    error = null,
                    pendingEvent = ProgramEditorEvent.OpenDay(invalidDay.id),
                )
            }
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
            onStart = { it.copy(saving = true, pendingDayUndo = null, error = null) },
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

    private fun scheduleUndoExpiry(
        draftVersion: Long,
        isActive: (ProgramEditorUiState) -> Boolean,
        clear: (ProgramEditorUiState) -> ProgramEditorUiState,
    ) {
        viewModelScope.launch {
            delay(UNDO_SNACKBAR_DURATION_MS)
            state.update { current ->
                if (current.draftVersion == draftVersion && isActive(current)) clear(current) else current
            }
        }
    }

    private fun ProgramEditorUiState.matchesRunningWorkout(running: InProgressWorkout?): Boolean =
        programId > 0 && running?.matchesProgram(programId, initialName) == true
}
