package com.delaynore.fitty.ui.exercises

import com.delaynore.fitty.data.exercises.BuiltInExercises
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.Equipment
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.MuscleGroup
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.domain.CatalogFilters
import com.delaynore.fitty.domain.MuscleRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogFiltersTest {
    private val benchPress = exercise("dumbbell-bench-press")
    private val shoulderPress = exercise("dumbbell-shoulder-press")
    private val row = exercise("dumbbell-row")
    private val curl = exercise("dumbbell-curl")
    private val pulldown = exercise("lat-pulldown")
    private val plank = exercise("plank")

    @Test
    fun allRequiredEquipmentMustBeAvailable() {
        val exercises = listOf(benchPress, shoulderPress)
        val dumbbells = CatalogFilters().toggleEquipment(Equipment.DUMBBELLS)
        assertEquals(listOf(shoulderPress), dumbbells.applyTo(exercises, ""))
        assertEquals(exercises, dumbbells.toggleEquipment(Equipment.BENCH).applyTo(exercises, ""))
    }

    @Test
    fun muscleRoleSelectsPrimaryOrAssistingMuscles() {
        val exercises = listOf(curl, pulldown)
        val biceps = CatalogFilters().selectMuscle(MuscleGroup.BICEPS)
        assertEquals(listOf(curl), biceps.applyTo(exercises, ""))
        assertEquals(listOf(pulldown), biceps.selectMuscleRole(MuscleRole.ASSISTING).applyTo(exercises, ""))
    }

    @Test
    fun clearingMuscleResetsRoleToPrimary() {
        val assistingBiceps = CatalogFilters()
            .selectMuscle(MuscleGroup.BICEPS)
            .selectMuscleRole(MuscleRole.ASSISTING)
        val cleared = assistingBiceps.selectMuscle(null)
        assertEquals(null, cleared.muscle)
        assertEquals(MuscleRole.PRIMARY, cleared.role)
    }

    @Test
    fun searchMatchesWordsInAnyOrderIgnoringCaseWhitespaceAndYo() {
        val exercises = listOf(benchPress, shoulderPress, row)
        assertEquals(listOf(benchPress), CatalogFilters().applyTo(exercises, "  ГАНТЕЛЕЙ ЛЕЖА  "))
        assertEquals(listOf(benchPress), CatalogFilters().applyTo(exercises, "лежа гантелей жим"))
        assertEquals(listOf(benchPress, shoulderPress), CatalogFilters().applyTo(exercises, "гантелей   жим"))
    }

    @Test
    fun applyToSortsResultsAlphabeticallyWithBuiltInBeforeCustomOnNameCollision() {
        val customBench = CatalogExercise(
            id = "custom:bench",
            name = "жим гантелей лежа",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val customAlpha = CatalogExercise(
            id = "custom:alpha",
            name = "Армейский жим",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val result = CatalogFilters().applyTo(listOf(customBench, plank, benchPress, customAlpha), "")
        assertEquals(
            listOf("custom:alpha", "dumbbell-bench-press", "custom:bench", "plank"),
            result.map(CatalogExercise::id),
        )
    }

    @Test
    fun customOnlyFiltersToCustomExercises() {
        val custom = CatalogExercise(
            id = "custom:1",
            name = "Моё упражнение",
            type = ExerciseType.REPS,
        )
        val exercises = listOf(benchPress, custom, plank)
        val onlyCustom = CatalogFilters(customOnly = true)
        assertEquals(listOf(custom), onlyCustom.applyTo(exercises, ""))
        assertEquals(1, onlyCustom.activeCount)
    }

    @Test
    fun difficultyRangeFiltersInclusiveAndSupportsSingleLevelAndReset() {
        val beginner = CatalogExercise("b", "База", ExerciseType.REPS, difficulty = TechniqueDifficulty.BEGINNER)
        val intermediate = CatalogExercise("i", "Среднее", ExerciseType.REPS, difficulty = TechniqueDifficulty.INTERMEDIATE)
        val advanced = CatalogExercise("a", "Сложное", ExerciseType.REPS, difficulty = TechniqueDifficulty.ADVANCED)
        val unset = CatalogExercise("custom:u", "Без сложности", ExerciseType.REPS, difficulty = null)
        val all = listOf(beginner, intermediate, advanced, unset)

        val defaultFilters = CatalogFilters()
        assertFalse(defaultFilters.isDifficultyFiltered)
        assertEquals(4, defaultFilters.applyTo(all, "").size)

        val singleIntermediate = defaultFilters.withDifficultyRange(
            TechniqueDifficulty.INTERMEDIATE,
            TechniqueDifficulty.INTERMEDIATE,
        )
        assertTrue(singleIntermediate.isDifficultyFiltered)
        assertEquals(listOf(intermediate), singleIntermediate.applyTo(all, ""))

        val mediumToHard = defaultFilters.withDifficultyRange(
            TechniqueDifficulty.INTERMEDIATE,
            TechniqueDifficulty.ADVANCED,
        )
        assertEquals(listOf(advanced, intermediate), mediumToHard.applyTo(all, ""))

        val reset = mediumToHard.resetDifficulty()
        assertFalse(reset.isDifficultyFiltered)
        assertEquals(4, reset.applyTo(all, "").size)
    }

    @Test
    fun customExercisesWithUnsetAttributesAreHiddenWhenFilteringByThatAttribute() {
        val unsetCustom = CatalogExercise(
            id = "custom:unset",
            name = "Своё без атрибутов",
            type = ExerciseType.REPS,
            equipment = emptySet(),
            primaryMuscle = null,
            assistingMuscles = emptySet(),
            difficulty = null,
        )
        val list = listOf(unsetCustom)

        assertTrue(CatalogFilters().selectMuscle(MuscleGroup.CHEST).applyTo(list, "").isEmpty())
        assertTrue(
            CatalogFilters()
                .selectMuscle(MuscleGroup.CHEST)
                .selectMuscleRole(MuscleRole.ASSISTING)
                .applyTo(list, "")
                .isEmpty(),
        )
        assertTrue(CatalogFilters().toggleEquipment(Equipment.NONE).applyTo(list, "").isEmpty())
        assertTrue(CatalogFilters().toggleEquipment(Equipment.DUMBBELLS).applyTo(list, "").isEmpty())
        assertTrue(
            CatalogFilters()
                .withDifficultyRange(TechniqueDifficulty.BEGINNER, TechniqueDifficulty.INTERMEDIATE)
                .applyTo(list, "")
                .isEmpty(),
        )
        assertEquals(list, CatalogFilters(customOnly = true).applyTo(list, ""))
    }

    @Test
    fun resultsMustMatchAllFourDimensionsAndQueryTogether() {
        val customMatching = CatalogExercise(
            id = "custom:match",
            name = "Жим гантелей лёжа (своё)",
            type = ExerciseType.WEIGHT_AND_REPS,
            equipment = setOf(Equipment.DUMBBELLS, Equipment.BENCH),
            primaryMuscle = MuscleGroup.CHEST,
            assistingMuscles = setOf(MuscleGroup.SHOULDERS),
            difficulty = TechniqueDifficulty.INTERMEDIATE,
        )
        val exercises = listOf(benchPress, shoulderPress, row, customMatching)
        val filters = CatalogFilters(customOnly = true)
            .withDifficultyRange(TechniqueDifficulty.INTERMEDIATE, TechniqueDifficulty.ADVANCED)
            .selectMuscle(MuscleGroup.SHOULDERS)
            .selectMuscleRole(MuscleRole.ASSISTING)
            .toggleEquipment(Equipment.DUMBBELLS)

        assertEquals(4, filters.activeCount)
        assertTrue(filters.applyTo(exercises, "гантелей жим").isEmpty())

        val withBench = filters.toggleEquipment(Equipment.BENCH)
        assertEquals(5, withBench.activeCount)
        assertEquals(listOf(customMatching), withBench.applyTo(exercises, "гантелей жим"))
        assertTrue(withBench.applyTo(exercises, "тяга").isEmpty())
    }

    @Test
    fun selectingNoEquipmentReplacesTheEquipmentSelection() {
        val exercises = listOf(plank, shoulderPress)
        val dumbbells = CatalogFilters().toggleEquipment(Equipment.DUMBBELLS)
        val noEquipment = dumbbells.toggleEquipment(Equipment.NONE)
        assertEquals(listOf(plank), noEquipment.applyTo(exercises, ""))
        assertEquals(listOf(shoulderPress, plank), noEquipment.toggleEquipment(Equipment.NONE).applyTo(exercises, ""))
        assertEquals(dumbbells, noEquipment.toggleEquipment(Equipment.DUMBBELLS))
    }

    private fun exercise(id: String) = BuiltInExercises.all.single { it.id == id }
}
