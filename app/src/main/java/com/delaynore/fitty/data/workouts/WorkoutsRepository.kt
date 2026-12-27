package com.delaynore.fitty.data.workouts

import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.domain.AdditionalEquipment
import com.delaynore.fitty.domain.BodyWeightParticipation
import com.delaynore.fitty.domain.MachineStartingResistanceMode
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.MuscleMarkup
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.ProgressionPrompt
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.VariantReferenceHint
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WeightRecordingMethod
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

internal data class WorkoutSummary(
    val id: Long,
    val programName: String,
    val dayName: String,
    val finishedAtMillis: Long?,
    val programId: Long? = null,
    val trainingDayId: Long? = null,
    val weekVariant: WeekVariant = WeekVariant.REGULAR,
    val isLightened: Boolean = false,
    val activeLighteningMode: SessionLighteningMode? = null,
    val startedAtMillis: Long? = null,
    val tonnageKg: Double? = null,
) {
    fun matchesProgram(programId: Long, programName: String): Boolean =
        matchesProgramIdentity(this.programId, this.programName, programId, programName)
}

internal data class LoggedSet(
    val position: Int,
    val result: SetResult,
    val id: Long = 0,
    val calculatorBaseKg: Double? = null,
    val calculatorPerSideKg: Double? = null,
)

internal data class WorkoutExerciseSnapshot(
    val exerciseName: String,
    val variantName: String? = null,
    val type: ExerciseType = ExerciseType.WEIGHT_AND_REPS,
    val primaryEquipment: PrimaryEquipment = PrimaryEquipment.Unspecified,
    val additionalEquipment: Set<AdditionalEquipment> = emptySet(),
    val weightRecordingMethod: WeightRecordingMethod? = null,
    val primaryMovement: MovementSelection? = null,
    val additionalMovements: Set<MovementSelection> = emptySet(),
    val muscles: MuscleMarkup = MuscleMarkup.EMPTY,
    val difficulty: TechniqueDifficulty? = null,
    val technique: String? = null,
    val isPerSideSet: Boolean = false,
    val machineStartingResistanceMode: MachineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
    val bodyWeightParticipation: BodyWeightParticipation = BodyWeightParticipation.UNSPECIFIED,
)

internal data class OriginalWorkoutExercise(
    val catalogExerciseId: String?,
    val name: String,
    val type: ExerciseType,
    val recommendedSets: Int? = null,
    val goal: ExerciseGoal? = null,
    val catalogVariantId: String? = null,
    val snapshot: WorkoutExerciseSnapshot? = null,
)

internal data class WorkoutExercise(
    val id: Long,
    val name: String,
    val sets: List<LoggedSet>,
    val recommendedSets: Int? = null,
    val goal: ExerciseGoal? = null,
    val removedPositions: Set<Int> = emptySet(),
    val catalogExerciseId: String? = null,
    val type: ExerciseType = ExerciseType.WEIGHT_AND_REPS,
    val hasEverLoggedSet: Boolean = false,
    val originalExercise: OriginalWorkoutExercise? = null,
    val progressionEnabled: Boolean = true,
    val catalogVariantId: String? = null,
    val snapshot: WorkoutExerciseSnapshot? = null,
)

internal data class RemovedWorkoutSet(val set: LoggedSet?)

internal data class CompletedExerciseSnapshotEdit(
    val exerciseName: String,
    val variantName: String? = null,
    val primaryEquipment: PrimaryEquipment,
    val additionalEquipment: Set<AdditionalEquipment> = emptySet(),
    val weightRecordingMethod: WeightRecordingMethod?,
    val technique: String? = null,
    val machineStartingResistanceMode: MachineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
    val bodyWeightParticipation: BodyWeightParticipation = BodyWeightParticipation.UNSPECIFIED,
)

internal data class CompletedPlatesOnlyEntry(
    val sessionId: Long,
    val exerciseId: Long,
    val dayName: String,
    val programName: String,
    val finishedAtMillis: Long,
    val exerciseName: String,
    val setCount: Int,
)

internal interface CompletedSetDeletion

internal data class WorkoutSession(val summary: WorkoutSummary, val exercises: List<WorkoutExercise>)

internal data class InProgressWorkout(
    val id: Long,
    val dayName: String,
    val setCount: Int,
    val programId: Long? = null,
    val programName: String = "",
    val trainingDayId: Long? = null,
    val weekVariant: WeekVariant = WeekVariant.REGULAR,
    val isLightened: Boolean = false,
    val activeLighteningMode: SessionLighteningMode? = null,
) {
    fun matchesProgram(programId: Long, programName: String): Boolean =
        matchesProgramIdentity(this.programId, this.programName, programId, programName)
}

private fun matchesProgramIdentity(
    recordedProgramId: Long?,
    recordedProgramName: String,
    programId: Long,
    programName: String,
): Boolean = if (recordedProgramId != null) recordedProgramId == programId else recordedProgramName == programName

internal data class VariantMarkupUpdate(
    val primaryMovement: MovementSelection?,
    val additionalMovements: Set<MovementSelection>,
    val muscles: MuscleMarkup,
)

internal interface WorkoutsRepository {
    val inProgressWorkout: Flow<InProgressWorkout?>
    val history: Flow<List<WorkoutSummary>>
    val completedWorkouts: Flow<List<WorkoutSession>>
        get() = emptyFlow()
    val completedHistoryChanges: Flow<Unit>
        get() = emptyFlow()
    suspend fun hasInProgressWorkout(): Boolean
    fun observeWorkout(id: Long): Flow<WorkoutSession?>
    suspend fun firstSetSuggestions(sessionId: Long): Map<Long, SetResult> = emptyMap()
    suspend fun variantReferenceHints(sessionId: Long): Map<Long, VariantReferenceHint> = emptyMap()
    suspend fun exercisesWithNormalHistory(sessionId: Long): Set<Long> = emptySet()
    suspend fun recentComparableNormalWorkouts(sessionId: Long, limit: Int = 2): List<WorkoutSession> = emptyList()
    suspend fun progressionPrompts(sessionId: Long): Map<Long, ProgressionPrompt> = emptyMap()
    suspend fun startWorkout(
        dayId: Long,
        weekVariant: TrainingWeekVariant? = null,
        activeLighteningMode: SessionLighteningMode? = null,
    ): Long?
    suspend fun setSessionLighteningMode(sessionId: Long, mode: SessionLighteningMode?): Boolean = false
    suspend fun replaceExercise(
        sessionId: Long,
        exerciseId: Long,
        replacement: CatalogExercise,
    ): Boolean
    suspend fun revertWorkoutExercise(sessionId: Long, exerciseId: Long): Boolean
    suspend fun logSet(sessionId: Long, expectedExercise: WorkoutExercise, set: LoggedSet): Boolean
    suspend fun updateInProgressSet(sessionId: Long, exerciseId: Long, set: LoggedSet): Boolean
    suspend fun clearInProgressSet(
        sessionId: Long,
        expectedExercise: WorkoutExercise,
        position: Int,
    ): Boolean
    suspend fun removeSetPosition(
        sessionId: Long,
        expectedExercise: WorkoutExercise,
        position: Int,
        isRecorded: Boolean,
    ): RemovedWorkoutSet?
    suspend fun restoreSetPosition(sessionId: Long, exerciseId: Long, position: Int, set: LoggedSet?): Boolean
    suspend fun finishWorkout(sessionId: Long): Boolean
    suspend fun cancelWorkout(sessionId: Long): Boolean
    suspend fun updateCompletedSet(
        sessionId: Long,
        setId: Long,
        result: SetResult,
        calculatorBaseKg: Double? = null,
        calculatorPerSideKg: Double? = null,
    ): Boolean
    suspend fun deleteCompletedSet(sessionId: Long, setId: Long): Boolean =
        deleteCompletedSetWithUndo(sessionId, setId) != null
    suspend fun deleteCompletedSetWithUndo(sessionId: Long, setId: Long): CompletedSetDeletion?
    suspend fun restoreCompletedSet(deletion: CompletedSetDeletion): Boolean
    suspend fun deleteCompletedWorkout(sessionId: Long): Boolean
    suspend fun variantCalculatorBaseKg(catalogVariantId: String): Double?
    suspend fun saveVariantCalculatorBaseKg(catalogVariantId: String, baseKg: Double)
    suspend fun completedWorkoutsForVariant(
        catalogExerciseId: String,
        catalogVariantId: String,
        includeLegacyBaseWithoutVariantId: Boolean = false,
        newParticipation: BodyWeightParticipation? = null,
    ): List<WorkoutSummary>
    suspend fun refreshHistoryMarkupForVariant(
        catalogExerciseId: String,
        catalogVariantId: String,
        includeLegacyBaseWithoutVariantId: Boolean = false,
        markup: VariantMarkupUpdate,
        sessionIds: Set<Long>? = null,
    ): Int
    suspend fun refreshHistoryBodyWeightParticipationForVariant(
        catalogExerciseId: String,
        catalogVariantId: String,
        includeLegacyBaseWithoutVariantId: Boolean = false,
        bodyWeightParticipation: BodyWeightParticipation,
        sessionIds: Set<Long>? = null,
    ): Int = 0
    suspend fun updateExerciseStartingResistanceMode(
        sessionId: Long,
        exerciseId: Long,
        mode: MachineStartingResistanceMode,
    ): Boolean
    suspend fun updateCompletedExerciseSnapshot(
        sessionId: Long,
        exerciseId: Long,
        edit: CompletedExerciseSnapshotEdit,
    ): Boolean
    suspend fun changeCompletedExerciseVariant(
        sessionId: Long,
        exerciseId: Long,
        replacement: CatalogExercise,
        updatedSets: Map<Long, SetResult> = emptyMap(),
    ): Boolean
    suspend fun completedPlatesOnlyEntriesForVariant(
        catalogExerciseId: String?,
        catalogVariantId: String?,
    ): List<CompletedPlatesOnlyEntry>
    suspend fun convertPlatesOnlyExercisesToFullWeight(
        exerciseIds: Set<Long>,
        startingResistanceKg: Double,
    ): Int
}
