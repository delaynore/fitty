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
import com.delaynore.fitty.domain.DistanceDisplayUnit
import com.delaynore.fitty.domain.ExerciseTargetValidation
import com.delaynore.fitty.domain.LightTargetResult
import com.delaynore.fitty.domain.LightWeekHint
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.TargetValidationError
import com.delaynore.fitty.domain.TargetValidationResult
import com.delaynore.fitty.domain.autoDistanceDisplayUnit
import com.delaynore.fitty.domain.calculateLightTarget
import com.delaynore.fitty.domain.formatDecimal
import com.delaynore.fitty.domain.inputText
import com.delaynore.fitty.domain.normalizeSingleLineInput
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
import java.text.BreakIterator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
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
        val heavy = heavyValidation
        val result = calculateLightTarget(
            type = type,
            heavySets = heavy.sets.value,
            heavyGoal = heavy.goal.value,
            rule = rule,
            progressionEnabled = progressionEnabled,
            heavyValid = heavy.isValid,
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
            lightHint = null,
            lightAutoPaused = false,
        )

    fun toExercise() = TrainingExercise(
        id = id,
        name = name,
        recommendedSets = heavyValidation.sets.value,
        goal = heavyValidation.goal.value,
        catalogExerciseId = catalogExerciseId,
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
    val expandedExerciseId: Long? = null,
    val isNewDaySession: Boolean = false,
    val isCopyDaySession: Boolean = false,
    val copyDayInitialDraft: TrainingDayDraft? = null,
    val saving: Boolean = false,
    val error: String? = null,
    val showProgramErrors: Boolean = false,
    val showDayErrors: Boolean = false,
    val pendingEvent: ProgramEditorEvent? = null,
) {
    val visibleDays get() = days
    val removedDays get() = listOfNotNull(pendingDayUndo?.day)
    val editingDay get() = days.find { it.id == editingDayId }
    val manualLightOverridesCount: Int
        get() = days.sumOf { it.manualLightOverridesCount }
    val hasChanges
        get() = name != initialName ||
            days != initialDays ||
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
    private val workouts: WorkoutsRepository?,
) : ViewModel() {
    constructor(programs: ProgramsRepository, clock: () -> Long) : this(programs, clock, null)

    private val state = MutableStateFlow(ProgramEditorUiState())
    val uiState = state.asStateFlow()
    private var nextDraftId = -1L
    private var nextUndoToken = 1L
    private var latestInProgress: InProgressWorkout? = null

    init {
        if (workouts != null) {
            viewModelScope.launch {
                workouts.inProgressWorkout.collect { running ->
                    latestInProgress = running
                    state.update { current ->
                        current.copy(hasRunningWorkout = current.matchesRunningWorkout(running))
                    }
                }
            }
        }
    }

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
                hasRunningWorkout = programId > 0 && latestInProgress?.matchesProgram(programId, name) == true,
                pendingDayUndo = null,
                pendingExerciseUndo = null,
                editingDayId = null,
                expandedExerciseId = null,
                isNewDaySession = false,
                isCopyDaySession = false,
                copyDayInitialDraft = null,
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
        state.update {
            it.copy(
                days = it.days + day,
                pendingDayUndo = null,
                editingDayId = day.id,
                expandedExerciseId = null,
                isNewDaySession = true,
                isCopyDaySession = false,
                copyDayInitialDraft = null,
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
        state.update {
            it.copy(
                days = it.days + copy,
                pendingDayUndo = null,
                editingDayId = copy.id,
                expandedExerciseId = null,
                isNewDaySession = false,
                isCopyDaySession = true,
                copyDayInitialDraft = copy,
                showDayErrors = false,
                error = null,
                pendingEvent = ProgramEditorEvent.OpenDay(copy.id),
            )
        }
    }

    fun openDay(id: Long) {
        state.update {
            it.withEditingDay(id).copy(
                pendingDayUndo = null,
                pendingEvent = ProgramEditorEvent.OpenDay(id),
            )
        }
    }

    fun selectEditingDay(id: Long) {
        state.update { it.withEditingDay(id) }
    }

    private fun ProgramEditorUiState.withEditingDay(id: Long) = copy(
        editingDayId = id,
        expandedExerciseId = null,
        pendingExerciseUndo = null,
        isNewDaySession = false,
        isCopyDaySession = false,
        copyDayInitialDraft = null,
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
        state.update { current ->
            val day = current.editingDay
            val shouldDiscard = when {
                day == null -> false
                current.isCopyDaySession && day == current.copyDayInitialDraft -> true
                current.isNewDaySession && day.name.isBlank() && day.exercises.isEmpty() -> true
                else -> false
            }
            current.copy(
                days = if (shouldDiscard) current.days.filterNot { it.id == day!!.id } else current.days,
                editingDayId = null,
                expandedExerciseId = null,
                pendingExerciseUndo = null,
                isNewDaySession = false,
                isCopyDaySession = false,
                copyDayInitialDraft = null,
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
                        type = exercise.type,
                    )
                    val added = if (current.alternatingWeeks) base.withRecalculatedLight(current.lightWeekRule) else base
                    day.copy(exercises = day.exercises + added)
                } else {
                    day.copy(exercises = day.exercises.map { draft ->
                        if (draft.id != replaceId) draft else {
                            val sameType = draft.type == exercise.type
                            val replaced = draft.copy(
                                name = exercise.name,
                                target = if (sameType) draft.target else "",
                                targetMax = if (sameType) draft.targetMax else "",
                                repsMode = if (sameType) draft.repsMode else RepsTargetMode.EXACT,
                                catalogExerciseId = exercise.id,
                                type = exercise.type,
                                progressionEnabled = if (sameType) draft.progressionEnabled else exercise.type.usesRepetitions,
                                lightManualOverride = if (sameType) draft.lightManualOverride else false,
                                lightGoal = if (sameType) draft.lightGoal else null,
                                lightTarget = if (sameType) draft.lightTarget else "",
                                lightTargetMax = if (sameType) draft.lightTargetMax else "",
                            )
                            if (current.alternatingWeeks && !replaced.lightManualOverride) {
                                replaced.withRecalculatedLight(current.lightWeekRule)
                            } else {
                                replaced
                            }
                        }
                    })
                }
            }
            current.copy(
                days = updatedDays,
                expandedExerciseId = newId ?: current.expandedExerciseId,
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
        viewModelScope.launch {
            delay(UNDO_SNACKBAR_DURATION_MS)
            state.update {
                if (it.draftVersion == draftVersion && it.pendingExerciseUndo?.token == token) {
                    it.copy(pendingExerciseUndo = null)
                } else {
                    it
                }
            }
        }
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
            state.update {
                it.copy(
                    expandedExerciseId = null,
                    pendingExerciseUndo = null,
                    isNewDaySession = false,
                    isCopyDaySession = false,
                    copyDayInitialDraft = null,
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
        viewModelScope.launch {
            delay(UNDO_SNACKBAR_DURATION_MS)
            state.update {
                if (it.draftVersion == draftVersion && it.pendingDayUndo?.token == token) {
                    it.copy(pendingDayUndo = null)
                } else {
                    it
                }
            }
        }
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
        val days = current.days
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
            state.update {
                it.copy(
                    editingDayId = invalidDay.id,
                    expandedExerciseId = firstInvalidExerciseId,
                    isNewDaySession = false,
                    isCopyDaySession = false,
                    copyDayInitialDraft = null,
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

    private fun ProgramEditorUiState.matchesRunningWorkout(running: InProgressWorkout?): Boolean =
        programId > 0 && running?.matchesProgram(programId, initialName) == true
}

internal fun formatCopyDayName(sourceName: String): String {
    val suffix = " (копия)"
    val trimmed = sourceName.trim()
    if (trimmed.isEmpty()) return "Копия дня"
    val maxBaseGraphemes = (DAY_NAME_MAX_GRAPHEMES - suffix.length).coerceAtLeast(1)
    val base = takeGraphemes(trimmed, maxBaseGraphemes).trimEnd()
    return "$base$suffix"
}

private fun takeGraphemes(text: String, maxGraphemes: Int): String {
    val iterator = BreakIterator.getCharacterInstance()
    iterator.setText(text)
    var count = 0
    var end = 0
    var boundary = iterator.next()
    while (boundary != BreakIterator.DONE && count < maxGraphemes) {
        end = boundary
        count += 1
        boundary = iterator.next()
    }
    return text.substring(0, end)
}
