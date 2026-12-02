package com.delaynore.fitty.data.exercises

import androidx.room.withTransaction
import com.delaynore.fitty.data.local.CustomExerciseEntity
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.local.StoredExerciseProgramUsage
import com.delaynore.fitty.data.local.runStorageOperation
import com.delaynore.fitty.domain.catalogExerciseComparator
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomExerciseCatalogRepository(private val database: FittyDatabase) : ExerciseCatalogRepository {
    private val custom = database.customExercises()
    private val programs = database.programs()
    private val workouts = database.workouts()

    override val allExercises: Flow<List<CatalogExercise>> = custom.observeAll().map { exercises ->
        (BuiltInExercises.all + exercises.map { it.toExercise() }).sortedWith(catalogExerciseComparator)
    }

    override suspend fun create(
        name: String,
        type: ExerciseType,
        equipment: Set<Equipment>,
        primaryMuscle: MuscleGroup?,
        assistingMuscles: Set<MuscleGroup>,
        difficulty: TechniqueDifficulty?,
        technique: String?,
    ): CatalogExercise = runStorageOperation {
        val trimmedName = name.trim()
        require(trimmedName.isNotEmpty())
        val exercise = CatalogExercise(
            id = "$CUSTOM_EXERCISE_ID_PREFIX${UUID.randomUUID()}",
            name = trimmedName,
            type = type,
            equipment = normalizeEquipment(equipment),
            primaryMuscle = primaryMuscle,
            assistingMuscles = primaryMuscle?.let { assistingMuscles - it } ?: assistingMuscles,
            difficulty = difficulty,
            technique = technique?.trim()?.takeIf(String::isNotEmpty),
        )
        custom.insert(exercise.toEntity())
        return exercise
    }

    override suspend fun updateCustom(exercise: CatalogExercise): UpdateCustomExerciseResult = runStorageOperation {
        require(exercise.isCustom)
        val trimmedName = exercise.name.trim()
        require(trimmedName.isNotEmpty())
        database.withTransaction {
            val existing = custom.findById(exercise.id) ?: return@withTransaction UpdateCustomExerciseResult.NotFound
            val existingType = ExerciseType.valueOf(existing.type)
            if (exercise.type != existingType) {
                val typeLocked = programs.exerciseProgramUsages(exercise.id).isNotEmpty() ||
                    workouts.isExerciseUsedInActiveWorkout(exercise.id) ||
                    workouts.isExerciseUsedInHistory(exercise.id)
                if (typeLocked) return@withTransaction UpdateCustomExerciseResult.TypeLocked
            }
            val normalized = exercise.copy(
                name = trimmedName,
                equipment = normalizeEquipment(exercise.equipment),
                assistingMuscles = exercise.primaryMuscle?.let { exercise.assistingMuscles - it }
                    ?: exercise.assistingMuscles,
                technique = exercise.technique?.trim()?.takeIf(String::isNotEmpty),
            )
            custom.update(normalized.toEntity())
            if (existing.name != trimmedName) {
                programs.renameCatalogExercise(exercise.id, trimmedName)
            }
            UpdateCustomExerciseResult.Updated(normalized)
        }
    }

    override suspend fun usage(exerciseId: String): ExerciseUsage = runStorageOperation {
        database.withTransaction {
            ExerciseUsage(
                programDays = programs.exerciseProgramUsages(exerciseId).map { it.toUsage() },
                usedInActiveWorkout = workouts.isExerciseUsedInActiveWorkout(exerciseId),
                usedInHistory = workouts.isExerciseUsedInHistory(exerciseId),
            )
        }
    }

    override suspend fun deleteCustom(exerciseId: String): DeleteCustomExerciseResult = runStorageOperation {
        require(exerciseId.startsWith(CUSTOM_EXERCISE_ID_PREFIX))
        database.withTransaction {
            val usages = programs.exerciseProgramUsages(exerciseId).map { it.toUsage() }
            if (usages.isNotEmpty()) {
                DeleteCustomExerciseResult.BlockedByPrograms(usages)
            } else if (custom.deleteById(exerciseId) > 0) {
                DeleteCustomExerciseResult.Deleted
            } else {
                DeleteCustomExerciseResult.NotFound
            }
        }
    }
}

private fun normalizeEquipment(equipment: Set<Equipment>): Set<Equipment> =
    if (Equipment.NONE in equipment && equipment.size > 1) {
        equipment - Equipment.NONE
    } else {
        equipment
    }

private fun StoredExerciseProgramUsage.toUsage() = ExerciseProgramUsage(
    programId = programId,
    programName = programName,
    dayId = dayId,
    dayName = dayName,
)

private fun CustomExerciseEntity.toExercise() = CatalogExercise(
    id = id,
    name = name,
    type = ExerciseType.valueOf(type),
    equipment = equipment.toEnumSet<Equipment>(),
    primaryMuscle = primaryMuscle?.let(MuscleGroup::valueOf),
    assistingMuscles = assistingMuscles.toEnumSet<MuscleGroup>(),
    difficulty = difficulty?.let(TechniqueDifficulty::valueOf),
    technique = technique,
)

private inline fun <reified E : Enum<E>> String.toEnumSet(): Set<E> =
    if (isEmpty()) emptySet() else split(',').map { enumValueOf<E>(it) }.toSet()

private fun CatalogExercise.toEntity() = CustomExerciseEntity(
    id = id,
    name = name,
    type = type.name,
    equipment = equipment.joinToString(",") { it.name },
    primaryMuscle = primaryMuscle?.name,
    assistingMuscles = assistingMuscles.joinToString(",") { it.name },
    difficulty = difficulty?.name,
    technique = technique,
)
