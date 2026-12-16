package com.delaynore.fitty.data.programs

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.usesRepetitions
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.TrainingWeekPass
import com.delaynore.fitty.domain.TrainingWeekPassSnapshot
import com.delaynore.fitty.domain.TrainingWeekVariant
import kotlinx.coroutines.flow.Flow

internal data class TrainingExercise(
    val id: Long,
    val name: String,
    val recommendedSets: Int?,
    val goal: ExerciseGoal?,
    val catalogExerciseId: String? = null,
    val type: ExerciseType = ExerciseType.WEIGHT_AND_REPS,
    val progressionEnabled: Boolean = type.usesRepetitions,
    val lightManualOverride: Boolean = false,
    val lightRecommendedSets: Int? = null,
    val lightGoal: ExerciseGoal? = null,
    val catalogVariantId: String? = null,
)

internal data class TrainingDay(val id: Long, val name: String, val exercises: List<TrainingExercise>)

internal data class TrainingProgram(
    val id: Long,
    val name: String,
    val days: List<TrainingDay>,
    val alternatingWeeks: Boolean = false,
    val lightWeekRule: LightWeekRule = LightWeekRule.EASIER_SETS,
)

internal data class ProgramSelection(
    val id: Long,
    val name: String,
    val selected: Boolean,
    val days: List<TrainingDay> = emptyList(),
    val alternatingWeeks: Boolean = false,
    val lightWeekRule: LightWeekRule = LightWeekRule.EASIER_SETS,
) {
    fun toProgram() = TrainingProgram(id, name, days, alternatingWeeks, lightWeekRule)
}

internal interface ProgramsRepository {
    val homeProgram: Flow<TrainingProgram?>
    val allPrograms: Flow<List<ProgramSelection>>
    fun observeProgram(id: Long): Flow<TrainingProgram?>
    fun observeTrainingWeekPass(programId: Long): Flow<TrainingWeekPass>
    suspend fun selectProgram(id: Long)
    suspend fun saveProgram(program: TrainingProgram)
    suspend fun deleteProgram(id: Long)
    suspend fun selectWeekVariant(programId: Long, variant: TrainingWeekVariant): Boolean
    suspend fun skipTrainingDay(programId: Long, dayId: Long): TrainingWeekPassSnapshot?
    suspend fun restoreSkippedTrainingDay(programId: Long, dayId: Long): Boolean
    suspend fun endTrainingWeekEarly(programId: Long): TrainingWeekPassSnapshot?
    suspend fun restoreTrainingWeekPass(programId: Long, snapshot: TrainingWeekPassSnapshot): Boolean
}
