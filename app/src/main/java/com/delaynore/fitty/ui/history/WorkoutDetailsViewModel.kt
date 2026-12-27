package com.delaynore.fitty.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseCatalogRepository
import com.delaynore.fitty.data.workouts.CompletedExerciseSnapshotEdit
import com.delaynore.fitty.data.workouts.CompletedPlatesOnlyEntry
import com.delaynore.fitty.data.workouts.CompletedSetDeletion
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.BodyMeasurementsRepository
import com.delaynore.fitty.domain.BodyWeightLoadIncrease
import com.delaynore.fitty.domain.TonnageComparison
import com.delaynore.fitty.domain.TonnageDisplayMode
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.domain.WorkoutSummaryAchievements
import com.delaynore.fitty.domain.buildWorkoutSummaryAchievements
import com.delaynore.fitty.domain.WorkoutPreferencesStore
import com.delaynore.fitty.domain.calculateTonnageTotals
import com.delaynore.fitty.domain.compareBodyWeightLoad
import com.delaynore.fitty.domain.EffectiveExerciseVariant
import com.delaynore.fitty.domain.HistorySetDraft
import com.delaynore.fitty.ui.UNDO_SNACKBAR_DURATION_MS
import com.delaynore.fitty.ui.launchPersistenceSave
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class WorkoutDetails(
    val workout: WorkoutSession?,
    val tonnage: TonnageComparison? = null,
    val bodyWeightLoadIncreases: Map<Long, BodyWeightLoadIncrease> = emptyMap(),
    val achievements: WorkoutSummaryAchievements = WorkoutSummaryAchievements.EMPTY,
)

internal class PendingHistorySetUndo(val exerciseName: String, val deletion: CompletedSetDeletion)

internal sealed interface WorkoutDetailsSheet {
    data class EditSet(val setId: Long) : WorkoutDetailsSheet
    data class EditSnapshot(val exerciseId: Long) : WorkoutDetailsSheet
    data class ChangeVariant(val exerciseId: Long) : WorkoutDetailsSheet
    data class ConvertPlatesOnly(
        val exerciseId: Long,
        val entries: List<CompletedPlatesOnlyEntry> = emptyList(),
    ) : WorkoutDetailsSheet
    data object DeleteWorkout : WorkoutDetailsSheet
}

internal data class WorkoutDetailsUiState(
    val workoutId: Long? = null,
    val details: WorkoutDetails? = null,
    val saving: Boolean = false,
    val error: String? = null,
    val activeSheet: WorkoutDetailsSheet? = null,
    val catalogVariants: List<EffectiveExerciseVariant> = emptyList(),
    val pendingSetUndo: PendingHistorySetUndo? = null,
    val tonnageMode: TonnageDisplayMode = TonnageDisplayMode.BOTH,
)

internal class WorkoutDetailsViewModel(
    private val workoutId: Long,
    private val workouts: WorkoutsRepository,
    private val exerciseCatalog: ExerciseCatalogRepository,
    preferencesStore: WorkoutPreferencesStore? = null,
    bodyMeasurements: BodyMeasurementsRepository? = null,
) : ViewModel() {
    private val localState = MutableStateFlow(WorkoutDetailsUiState(workoutId = workoutId))
    private val catalogVariants = exerciseCatalog.exercises.map { exercises ->
        exercises.flatMap { it.resolveActiveVariants() }
    }

    private val details = combine(
        workouts.observeWorkout(workoutId),
        bodyMeasurements?.entries ?: flowOf(emptyList()),
        workouts.completedWorkouts,
    ) { session, measurements, completed ->
        val finished = session?.takeIf { it.summary.finishedAtMillis != null }
        if (finished == null || bodyMeasurements == null) {
            WorkoutDetails(finished)
        } else {
            val previous = if (finished.summary.isLightened) null else {
                workouts.recentComparableNormalWorkouts(workoutId, limit = 1).firstOrNull()
            }
            WorkoutDetails(
                workout = finished,
                tonnage = TonnageComparison(
                    current = calculateTonnageTotals(listOf(finished), measurements),
                    previous = previous?.let { calculateTonnageTotals(listOf(it), measurements) },
                ),
                bodyWeightLoadIncreases = compareBodyWeightLoad(finished, previous, measurements),
                achievements = WorkoutSummaryAchievements(
                    cards = buildWorkoutSummaryAchievements(
                        completed = completed,
                        target = finished,
                        celebrateAchievementsEnabled = false,
                        measurements = measurements,
                    ).cards.filter { it.isEstimatedRecord },
                ),
            )
        }
    }

    val uiState = combine(
        details,
        preferencesStore?.preferences ?: flowOf(WorkoutPreferences()),
        catalogVariants,
        localState,
    ) { details, prefs, catalog, local ->
        local.copy(
            details = details,
            tonnageMode = prefs.tonnageDisplayMode,
            catalogVariants = catalog,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        WorkoutDetailsUiState(workoutId = workoutId),
    )

    fun clearError() {
        localState.update { it.copy(error = null) }
    }

    fun openSetEditor(id: Long) {
        openSheet(WorkoutDetailsSheet.EditSet(id))
    }

    fun closeSetEditor() {
        closeSheet<WorkoutDetailsSheet.EditSet>()
    }

    fun openSnapshotEditor(exerciseId: Long) {
        openSheet(WorkoutDetailsSheet.EditSnapshot(exerciseId))
    }

    fun closeSnapshotEditor() {
        closeSheet<WorkoutDetailsSheet.EditSnapshot>()
    }

    fun saveSnapshotEdit(exerciseId: Long, edit: CompletedExerciseSnapshotEdit) {
        changeHistory("Не удалось обновить снимок упражнения") {
            workouts.updateCompletedExerciseSnapshot(workoutId, exerciseId, edit)
        }
    }

    fun openVariantChange(exerciseId: Long) {
        openSheet(WorkoutDetailsSheet.ChangeVariant(exerciseId))
    }

    fun closeVariantChange() {
        closeSheet<WorkoutDetailsSheet.ChangeVariant>()
    }

    fun changeExerciseVariant(
        exerciseId: Long,
        replacement: CatalogExercise,
        updatedSets: Map<Long, SetResult> = emptyMap(),
    ) {
        changeHistory("Не удалось сменить вариант упражнения") {
            workouts.changeCompletedExerciseVariant(workoutId, exerciseId, replacement, updatedSets)
        }
    }

    fun openPlatesOnlyConversion(exerciseId: Long) {
        val exercise = uiState.value.details?.workout?.exercises?.find { it.id == exerciseId } ?: return
        openSheet(WorkoutDetailsSheet.ConvertPlatesOnly(exerciseId))
        viewModelScope.launch {
            val entries = workouts.completedPlatesOnlyEntriesForVariant(
                catalogExerciseId = exercise.catalogExerciseId,
                catalogVariantId = exercise.catalogVariantId,
            )
            localState.update { state ->
                val active = state.activeSheet as? WorkoutDetailsSheet.ConvertPlatesOnly
                if (active?.exerciseId == exerciseId) {
                    state.copy(activeSheet = active.copy(entries = entries))
                } else {
                    state
                }
            }
        }
    }

    fun closePlatesOnlyConversion() {
        closeSheet<WorkoutDetailsSheet.ConvertPlatesOnly>()
    }

    fun convertPlatesOnlyEntries(exerciseIds: Set<Long>, startingResistanceKg: Double) {
        changeHistory("Не удалось пересчитать записи в полный вес") {
            workouts.convertPlatesOnlyExercisesToFullWeight(exerciseIds, startingResistanceKg) > 0
        }
    }

    fun openDeleteWorkoutConfirmation() {
        openSheet(WorkoutDetailsSheet.DeleteWorkout)
    }

    fun closeDeleteWorkoutConfirmation() {
        localState.update { state ->
            if (state.saving || state.activeSheet !is WorkoutDetailsSheet.DeleteWorkout) {
                state
            } else {
                state.copy(activeSheet = null, error = null)
            }
        }
    }

    fun saveSet(
        set: LoggedSet,
        draft: HistorySetDraft,
        calculatorBaseKg: Double? = null,
        calculatorPerSideKg: Double? = null,
    ) {
        val result = draft.result() ?: return
        changeHistory("Не удалось сохранить подход") {
            workouts.updateCompletedSet(
                sessionId = workoutId,
                setId = set.id,
                result = result,
                calculatorBaseKg = calculatorBaseKg,
                calculatorPerSideKg = calculatorPerSideKg,
            )
        }
    }

    fun deleteSet(setId: Long, exerciseName: String) {
        changeHistory(
            failureMessage = "Не удалось удалить подход",
            onStart = { it.copy(activeSheet = null) },
        ) {
            val deletion = workouts.deleteCompletedSetWithUndo(workoutId, setId) ?: return@changeHistory false
            val undo = PendingHistorySetUndo(exerciseName, deletion)
            localState.update { it.copy(pendingSetUndo = undo) }
            viewModelScope.launch {
                delay(UNDO_SNACKBAR_DURATION_MS)
                localState.update { if (it.pendingSetUndo === undo) it.copy(pendingSetUndo = null) else it }
            }
            true
        }
    }

    fun restoreSet(undo: PendingHistorySetUndo) {
        if (localState.value.pendingSetUndo !== undo) return
        changeHistory("Не удалось восстановить подход") { workouts.restoreCompletedSet(undo.deletion) }
    }

    fun dismissSetUndo() {
        localState.update { it.copy(pendingSetUndo = null) }
    }

    fun deleteWorkout() {
        changeHistory("Не удалось удалить тренировку") { workouts.deleteCompletedWorkout(workoutId) }
    }

    private fun openSheet(sheet: WorkoutDetailsSheet) {
        localState.update {
            it.copy(
                activeSheet = sheet,
                error = null,
                pendingSetUndo = null,
            )
        }
    }

    private inline fun <reified T : WorkoutDetailsSheet> closeSheet() {
        localState.update { state ->
            if (state.activeSheet is T) state.copy(activeSheet = null, error = null) else state
        }
    }

    private fun changeHistory(
        failureMessage: String,
        onStart: (WorkoutDetailsUiState) -> WorkoutDetailsUiState = { it },
        change: suspend () -> Boolean,
    ) {
        viewModelScope.launchPersistenceSave(
            state = localState,
            isBusy = { it.saving },
            onStart = { onStart(it.copy(saving = true, error = null, pendingSetUndo = null)) },
            onFailure = { it.copy(error = failureMessage) },
            onFinish = { it.copy(saving = false) },
        ) {
            change().also { success ->
                if (success) {
                    localState.update { it.copy(activeSheet = null) }
                }
            }
        }
    }
}
