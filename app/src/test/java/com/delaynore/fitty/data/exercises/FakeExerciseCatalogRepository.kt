package com.delaynore.fitty.data.exercises

import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeExerciseCatalogRepository : ExerciseCatalogRepository {
    override val allExercises = MutableStateFlow(emptyList<CatalogExercise>())
    val usageByExerciseId = mutableMapOf<String, ExerciseUsage>()
    var failUsage: Boolean = false
    var failDelete: Boolean = false
    private var nextId = 1

    override suspend fun create(name: String, type: ExerciseType): CatalogExercise {
        val exercise = CatalogExercise("custom:${nextId++}", name.trim(), type)
        allExercises.value += exercise
        return exercise
    }

    override suspend fun saveDetails(exercise: CatalogExercise) {
        allExercises.value = allExercises.value.map { if (it.id == exercise.id) exercise else it }
    }

    override suspend fun usage(exerciseId: String): ExerciseUsage {
        if (failUsage) throw com.delaynore.fitty.domain.StorageException(RuntimeException("Simulated usage failure"))
        return usageByExerciseId[exerciseId] ?: ExerciseUsage()
    }

    override suspend fun deleteCustom(exerciseId: String): DeleteCustomExerciseResult {
        if (failDelete) throw com.delaynore.fitty.domain.StorageException(RuntimeException("Simulated delete failure"))
        val usages = usageByExerciseId[exerciseId]?.programDays.orEmpty()
        if (usages.isNotEmpty()) return DeleteCustomExerciseResult.BlockedByPrograms(usages)
        val existed = allExercises.value.any { it.id == exerciseId }
        if (!existed) return DeleteCustomExerciseResult.NotFound
        allExercises.value = allExercises.value.filterNot { it.id == exerciseId }
        return DeleteCustomExerciseResult.Deleted
    }
}
