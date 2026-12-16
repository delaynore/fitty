package com.delaynore.fitty.ui.exercises

import com.delaynore.fitty.data.exercises.BuiltInExercises
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.domain.AdditionalEquipment
import com.delaynore.fitty.domain.CatalogFilters
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.EquipmentRequirement
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseOverridableProperties
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleMarkup
import com.delaynore.fitty.domain.MuscleRole
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.WeightRecordingMethod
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
        val dumbbells = CatalogFilters().toggleEquipment(EquipmentKind.DUMBBELLS)
        assertEquals(listOf(shoulderPress), dumbbells.applyTo(exercises, "").map { it.exercise })
        assertEquals(exercises, dumbbells.toggleEquipment(EquipmentKind.BENCH).applyTo(exercises, "").map { it.exercise })
    }

    @Test
    fun muscleRoleSelectsPrimaryOrAssistingMuscles() {
        val exercises = listOf(curl, pulldown)
        val biceps = CatalogFilters().toggleMuscle(MuscleId.BICEPS)
        assertEquals(listOf(curl), biceps.applyTo(exercises, "").map { it.exercise })
        assertEquals(listOf(pulldown), biceps.selectMuscleRole(MuscleRole.ASSISTING).applyTo(exercises, "").map { it.exercise })
    }

    @Test
    fun clearingMusclesResetsRoleToPrimary() {
        val assistingBiceps = CatalogFilters()
            .toggleMuscle(MuscleId.BICEPS)
            .selectMuscleRole(MuscleRole.ASSISTING)
        val cleared = assistingBiceps.clearMuscles()
        assertTrue(cleared.muscles.isEmpty())
        assertEquals(MuscleRole.PRIMARY, cleared.muscleRole)
    }

    @Test
    fun searchMatchesWordsInAnyOrderIgnoringCaseWhitespaceAndYo() {
        val exercises = listOf(benchPress, shoulderPress, row)
        assertEquals(listOf(benchPress), CatalogFilters().applyTo(exercises, "  ГАНТЕЛЕЙ ЛЕЖА  ").map { it.exercise })
        assertEquals(listOf(benchPress), CatalogFilters().applyTo(exercises, "лежа гантелей жим").map { it.exercise })
        assertEquals(listOf(benchPress, shoulderPress), CatalogFilters().applyTo(exercises, "гантелей   жим").map { it.exercise })
    }

    @Test
    fun applyToSortsResultsAlphabeticallyWithBuiltInBeforeCustomOnNameCollision() {
        val customBench = Exercise.Custom(
            id = "custom:bench",
            name = "жим гантелей лежа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        )
        val customAlpha = Exercise.Custom(
            id = "custom:alpha",
            name = "Армейский жим",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        )
        val result = CatalogFilters().applyTo(listOf(customBench, plank, benchPress, customAlpha), "")
        assertEquals(
            listOf("custom:alpha", "dumbbell-bench-press", "custom:bench", "plank"),
            result.map { it.exercise.id },
        )
    }

    @Test
    fun customOnlyFiltersToCustomExercises() {
        val custom = Exercise.Custom(
            id = "custom:1",
            name = "Моё упражнение",
            type = ExerciseType.REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
        )
        val exercises = listOf(benchPress, custom, plank)
        val onlyCustom = CatalogFilters(customOnly = true)
        assertEquals(listOf(custom), onlyCustom.applyTo(exercises, "").map { it.exercise })
        assertEquals(1, onlyCustom.activeCount)
    }

    @Test
    fun difficultyRangeFiltersInclusiveAndSupportsSingleLevelAndReset() {
        val beginner = Exercise.Custom(
            id = "b",
            name = "База",
            type = ExerciseType.REPS,
            primaryEquipment = PrimaryEquipment.EquipmentFree,
            properties = ExerciseOverridableProperties(difficulty = TechniqueDifficulty.BEGINNER),
        )
        val intermediate = Exercise.Custom(
            id = "i",
            name = "Среднее",
            type = ExerciseType.REPS,
            primaryEquipment = PrimaryEquipment.EquipmentFree,
            properties = ExerciseOverridableProperties(difficulty = TechniqueDifficulty.INTERMEDIATE),
        )
        val advanced = Exercise.Custom(
            id = "a",
            name = "Сложное",
            type = ExerciseType.REPS,
            primaryEquipment = PrimaryEquipment.EquipmentFree,
            properties = ExerciseOverridableProperties(difficulty = TechniqueDifficulty.ADVANCED),
        )
        val unset = Exercise.Custom(
            id = "custom:u",
            name = "Без сложности",
            type = ExerciseType.REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
        )
        val all = listOf(beginner, intermediate, advanced, unset)

        val defaultFilters = CatalogFilters()
        assertFalse(defaultFilters.isDifficultyFiltered)
        assertEquals(4, defaultFilters.applyTo(all, "").size)

        val singleIntermediate = defaultFilters.withDifficultyRange(
            TechniqueDifficulty.INTERMEDIATE,
            TechniqueDifficulty.INTERMEDIATE,
        )
        assertTrue(singleIntermediate.isDifficultyFiltered)
        assertEquals(listOf(intermediate), singleIntermediate.applyTo(all, "").map { it.exercise })

        val mediumToHard = defaultFilters.withDifficultyRange(
            TechniqueDifficulty.INTERMEDIATE,
            TechniqueDifficulty.ADVANCED,
        )
        assertEquals(listOf(advanced, intermediate), mediumToHard.applyTo(all, "").map { it.exercise })

        val reset = mediumToHard.resetDifficulty()
        assertFalse(reset.isDifficultyFiltered)
        assertEquals(4, reset.applyTo(all, "").size)
    }

    @Test
    fun customExercisesWithUnsetAttributesAreHiddenWhenFilteringByThatAttribute() {
        val unsetCustom = Exercise.Custom(
            id = "custom:unset",
            name = "Своё без атрибутов",
            type = ExerciseType.REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
        )
        val list = listOf(unsetCustom)

        assertTrue(CatalogFilters().toggleMuscle(MuscleId.CHEST).applyTo(list, "").isEmpty())
        assertTrue(
            CatalogFilters()
                .toggleMuscle(MuscleId.CHEST)
                .selectMuscleRole(MuscleRole.ASSISTING)
                .applyTo(list, "")
                .isEmpty(),
        )
        assertTrue(CatalogFilters().toggleEquipmentFree().applyTo(list, "").isEmpty())
        assertTrue(CatalogFilters().toggleEquipment(EquipmentKind.DUMBBELLS).applyTo(list, "").isEmpty())
        assertTrue(
            CatalogFilters()
                .withDifficultyRange(TechniqueDifficulty.BEGINNER, TechniqueDifficulty.INTERMEDIATE)
                .applyTo(list, "")
                .isEmpty(),
        )
        assertEquals(list, CatalogFilters(customOnly = true).applyTo(list, "").map { it.exercise })
    }

    @Test
    fun resultsMustMatchAllFourDimensionsAndQueryTogether() {
        val customMatching = Exercise.Custom(
            id = "custom:match",
            name = "Жим гантелей лёжа (своё)",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.DUMBBELLS),
            weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
            properties = ExerciseOverridableProperties(
                muscles = MuscleMarkup(
                    primary = setOf(MuscleId.CHEST),
                    assisting = setOf(MuscleId.SHOULDERS),
                ),
                additionalEquipment = setOf(
                    AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                ),
                difficulty = TechniqueDifficulty.INTERMEDIATE,
            ),
        )
        val exercises = listOf(benchPress, shoulderPress, row, customMatching)
        val filters = CatalogFilters(customOnly = true)
            .withDifficultyRange(TechniqueDifficulty.INTERMEDIATE, TechniqueDifficulty.ADVANCED)
            .toggleMuscle(MuscleId.SHOULDERS)
            .selectMuscleRole(MuscleRole.ASSISTING)
            .toggleEquipment(EquipmentKind.DUMBBELLS)

        assertEquals(4, filters.activeCount)
        assertTrue(filters.applyTo(exercises, "гантелей жим").isEmpty())

        val withBench = filters.toggleEquipment(EquipmentKind.BENCH)
        assertEquals(5, withBench.activeCount)
        assertEquals(listOf(customMatching), withBench.applyTo(exercises, "гантелей жим").map { it.exercise })
        assertTrue(withBench.applyTo(exercises, "тяга").isEmpty())
    }

    @Test
    fun selectingNoEquipmentReplacesTheEquipmentSelection() {
        val exercises = listOf(plank, shoulderPress)
        val dumbbells = CatalogFilters().toggleEquipment(EquipmentKind.DUMBBELLS)
        val noEquipment = dumbbells.toggleEquipmentFree()
        assertEquals(listOf(plank), noEquipment.applyTo(exercises, "").map { it.exercise })
        assertEquals(listOf(shoulderPress, plank), noEquipment.toggleEquipmentFree().applyTo(exercises, "").map { it.exercise })
        assertEquals(dumbbells, noEquipment.toggleEquipment(EquipmentKind.DUMBBELLS))
    }

    private fun exercise(id: String) = BuiltInExercises.exercises.single { it.id == id }
}
