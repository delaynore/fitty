package com.delaynore.fitty.data.exercises

import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeExerciseCatalogRepository : ExerciseCatalogRepository {
    override val allExercises = MutableStateFlow(emptyList<CatalogExercise>())
    val usageByExerciseId = mutableMapOf<String, ExerciseUsage>()
    var failUsage: Boolean = false
    var failDelete: Boolean = false
    private var nextId = 1

    override suspend fun create(
        name: String,
        type: ExerciseType,
        equipment: Set<Equipment>,
        primaryMuscle: MuscleGroup?,
        assistingMuscles: Set<MuscleGroup>,
        difficulty: TechniqueDifficulty?,
        technique: String?,
    ): CatalogExercise {
        val normalizedEquipment = if (Equipment.NONE in equipment && equipment.size > 1) {
            equipment - Equipment.NONE
        } else {
            equipment
        }
        val exercise = CatalogExercise(
            id = "custom:${nextId++}",
            name = name.trim(),
            type = type,
            equipment = normalizedEquipment,
            primaryMuscle = primaryMuscle,
            assistingMuscles = primaryMuscle?.let { assistingMuscles - it } ?: assistingMuscles,
            difficulty = difficulty,
            technique = technique?.trim()?.takeIf(String::isNotEmpty),
        )
        allExercises.value += exercise
        return exercise
    }

    override suspend fun updateCustom(exercise: CatalogExercise): UpdateCustomExerciseResult {
        val existing = allExercises.value.find { it.id == exercise.id } ?: return UpdateCustomExerciseResult.NotFound
        if (exercise.type != existing.type && usageByExerciseId[exercise.id]?.isTypeLocked == true) {
            return UpdateCustomExerciseResult.TypeLocked
        }
        val normalizedEquipment = if (Equipment.NONE in exercise.equipment && exercise.equipment.size > 1) {
            exercise.equipment - Equipment.NONE
        } else {
            exercise.equipment
        }
        val normalized = exercise.copy(
            name = exercise.name.trim(),
            equipment = normalizedEquipment,
            assistingMuscles = exercise.primaryMuscle?.let { exercise.assistingMuscles - it }
                ?: exercise.assistingMuscles,
            technique = exercise.technique?.trim()?.takeIf(String::isNotEmpty),
        )
        allExercises.value = allExercises.value.map { if (it.id == normalized.id) normalized else it }
        return UpdateCustomExerciseResult.Updated(normalized)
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
