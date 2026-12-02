package com.delaynore.fitty.data.exercises

import kotlinx.coroutines.flow.Flow

internal data class ExerciseProgramUsage(
    val programId: Long,
    val programName: String,
    val dayId: Long,
    val dayName: String,
)

internal data class ExerciseUsage(
    val programDays: List<ExerciseProgramUsage> = emptyList(),
    val usedInActiveWorkout: Boolean = false,
    val usedInHistory: Boolean = false,
) {
    val usedInPrograms: Boolean
        get() = programDays.isNotEmpty()

    val isTypeLocked: Boolean
        get() = usedInPrograms || usedInActiveWorkout || usedInHistory
}

internal sealed interface DeleteCustomExerciseResult {
    data object Deleted : DeleteCustomExerciseResult
    data class BlockedByPrograms(val usages: List<ExerciseProgramUsage>) : DeleteCustomExerciseResult
    data object NotFound : DeleteCustomExerciseResult
}

internal interface ExerciseCatalogRepository {
    val allExercises: Flow<List<CatalogExercise>>
    suspend fun create(name: String, type: ExerciseType): CatalogExercise
    suspend fun saveDetails(exercise: CatalogExercise)
    suspend fun usage(exerciseId: String): ExerciseUsage
    suspend fun deleteCustom(exerciseId: String): DeleteCustomExerciseResult
}
