package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.Equipment
import com.delaynore.fitty.data.exercises.MuscleGroup
import com.delaynore.fitty.data.exercises.TechniqueDifficulty

internal enum class MuscleRole(val label: String) {
    PRIMARY("Основная"),
    ASSISTING("Вспомогательная"),
}

internal data class CatalogFilters(
    val customOnly: Boolean = false,
    val minDifficulty: TechniqueDifficulty = TechniqueDifficulty.BEGINNER,
    val maxDifficulty: TechniqueDifficulty = TechniqueDifficulty.ADVANCED,
    val muscle: MuscleGroup? = null,
    val role: MuscleRole = MuscleRole.PRIMARY,
    val availableEquipment: Set<Equipment> = emptySet(),
) {
    init {
        require(minDifficulty.ordinal <= maxDifficulty.ordinal) {
            "minDifficulty ($minDifficulty) must not exceed maxDifficulty ($maxDifficulty)"
        }
    }

    val isDifficultyFiltered: Boolean
        get() = minDifficulty != TechniqueDifficulty.BEGINNER || maxDifficulty != TechniqueDifficulty.ADVANCED

    val activeCount: Int
        get() = (if (customOnly) 1 else 0) +
            (if (isDifficultyFiltered) 1 else 0) +
            (if (muscle != null) 1 else 0) +
            availableEquipment.size

    fun applyTo(exercises: List<CatalogExercise>, query: String): List<CatalogExercise> {
        val words = normalizedQueryWords(query)
        return exercises
            .filter { exercise ->
                val matchesQuery = if (words.isEmpty()) {
                    true
                } else {
                    val normalized = normalizeExerciseName(exercise.name)
                    words.all { it in normalized }
                }
                matchesQuery && matches(exercise)
            }
            .sortedWith(catalogExerciseComparator)
    }

    private fun matches(exercise: CatalogExercise): Boolean {
        if (customOnly && !exercise.isCustom) return false
        if (isDifficultyFiltered) {
            val diff = exercise.difficulty ?: return false
            if (diff.ordinal !in minDifficulty.ordinal..maxDifficulty.ordinal) return false
        }
        val matchesMuscle = muscle == null || when (role) {
            MuscleRole.PRIMARY -> exercise.primaryMuscle == muscle
            MuscleRole.ASSISTING -> muscle in exercise.assistingMuscles
        }
        if (!matchesMuscle) return false
        if (availableEquipment.isEmpty()) return true
        return exercise.equipment.isNotEmpty() &&
            exercise.equipment.all { it == Equipment.NONE || it in availableEquipment }
    }

    fun withDifficultyRange(min: TechniqueDifficulty, max: TechniqueDifficulty): CatalogFilters {
        val low = if (min.ordinal <= max.ordinal) min else max
        val high = if (min.ordinal <= max.ordinal) max else min
        return copy(minDifficulty = low, maxDifficulty = high)
    }

    fun resetDifficulty(): CatalogFilters = copy(
        minDifficulty = TechniqueDifficulty.BEGINNER,
        maxDifficulty = TechniqueDifficulty.ADVANCED,
    )

    fun selectMuscle(muscle: MuscleGroup?): CatalogFilters = copy(
        muscle = muscle,
        role = if (muscle == null) MuscleRole.PRIMARY else role,
    )

    fun selectMuscleRole(role: MuscleRole): CatalogFilters =
        if (muscle == null) this else copy(role = role)

    fun toggleEquipment(equipment: Equipment): CatalogFilters = copy(
        availableEquipment = when {
            equipment in availableEquipment -> availableEquipment - equipment
            equipment == Equipment.NONE -> setOf(equipment)
            else -> availableEquipment - Equipment.NONE + equipment
        },
    )
}
