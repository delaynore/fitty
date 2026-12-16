package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Test

class ReplacementRankingTest {

    private fun customExercise(
        id: String,
        name: String,
        type: ExerciseType = ExerciseType.WEIGHT_AND_REPS,
        movement: ExerciseMovementClassification = ExerciseMovementClassification.UNCLASSIFIED,
        muscles: MuscleMarkup = MuscleMarkup.EMPTY,
        namedVariants: List<ExerciseVariant.Named.Custom> = emptyList(),
    ): Exercise.Custom = Exercise.Custom(
        id = id,
        name = name,
        type = type,
        primaryEquipment = PrimaryEquipment.Unspecified,
        weightRecordingMethod = if (type == ExerciseType.WEIGHT_AND_REPS) {
            WeightRecordingMethod.TOTAL_WEIGHT
        } else {
            null
        },
        primaryMovement = movement.primary,
        properties = ExerciseOverridableProperties(
            muscles = muscles,
            additionalMovements = movement.additional,
        ),
        namedVariants = namedVariants,
    )

    @Test
    fun `excludeCurrentVariant removes only current variant and drops exercise when none remain`() {
        val singleVariant = customExercise(id = "single", name = "Планка", type = ExerciseType.DURATION)
        val multiVariant = customExercise(
            id = "bench",
            name = "Жим лёжа",
            namedVariants = listOf(
                ExerciseVariant.Named.Custom(
                    id = "bench:incline",
                    name = "На наклонной",
                    isPerSideSet = false,
                ),
            ),
        )

        val matches = CatalogFilters().applyTo(listOf(singleVariant, multiVariant), query = "")
        val excludedBase = matches.excludingVariant("bench:base")
        assertEquals(listOf("bench", "single"), excludedBase.map { it.exercise.id })
        assertEquals(
            listOf("bench:incline"),
            excludedBase.first { it.exercise.id == "bench" }.matchingVariants.map { it.variantId },
        )

        val excludedSingle = matches.excludingVariant("single:base")
        assertEquals(listOf("bench"), excludedSingle.map { it.exercise.id })
    }

    @Test
    fun `marked source ranks candidates by proximity tiers`() {
        val horizontalPress = MovementSelection.Specific(Movement.HORIZONTAL_PRESS)
        val verticalPress = MovementSelection.Specific(Movement.VERTICAL_PRESS)
        val squat = MovementSelection.Specific(Movement.SQUAT)

        val sourceExercise = customExercise(
            id = "bench",
            name = "Жим штанги лёжа",
            movement = ExerciseMovementClassification(primary = horizontalPress),
            muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
            namedVariants = listOf(
                ExerciseVariant.Named.Custom(
                    id = "bench:pause",
                    name = "С паузой",
                    isPerSideSet = false,
                ),
            ),
        )
        val samePrimary = customExercise(
            id = "db-bench",
            name = "Я-жим гантелей",
            movement = ExerciseMovementClassification(primary = horizontalPress),
            muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
        )
        val sameFamily = customExercise(
            id = "ohp",
            name = "Армейский жим",
            movement = ExerciseMovementClassification(primary = verticalPress),
            muscles = MuscleMarkup(primary = setOf(MuscleId.TRICEPS)),
        )
        val sameInAdditional = customExercise(
            id = "thruster",
            name = "Трастер",
            movement = ExerciseMovementClassification(
                primary = squat,
                additional = setOf(horizontalPress),
            ),
            muscles = MuscleMarkup(primary = setOf(MuscleId.GLUTES)),
        )
        val sameMuscles = customExercise(
            id = "fly",
            name = "Разводка",
            movement = ExerciseMovementClassification.UNCLASSIFIED,
            muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
        )
        val unrelated = customExercise(
            id = "calf",
            name = "А-подъём на носки",
            movement = ExerciseMovementClassification.UNCLASSIFIED,
            muscles = MuscleMarkup(primary = setOf(MuscleId.CALVES)),
        )

        val all = listOf(unrelated, sameMuscles, sameInAdditional, sameFamily, samePrimary, sourceExercise)
        val sourceVariant = sourceExercise.resolveVariant("bench:base")!!
        val candidates = CatalogFilters().applyTo(all, query = "").excludingVariant("bench:base")
        val ranked = rankReplacementMatches(candidates, source = sourceVariant, queryHasText = false)

        assertEquals(
            listOf("bench", "db-bench", "ohp", "thruster", "fly", "calf"),
            ranked.map { it.exercise.id },
        )
    }

    @Test
    fun `unmarked source keeps ordinary catalog order`() {
        val sourceExercise = customExercise(id = "unmarked", name = "Своё упражнение")
        val alpha = customExercise(id = "a", name = "Альфа")
        val beta = customExercise(id = "b", name = "Бета")

        val all = listOf(beta, alpha, sourceExercise)
        val sourceVariant = sourceExercise.resolveVariant("unmarked:base")!!
        val candidates = CatalogFilters().applyTo(all, query = "").excludingVariant("unmarked:base")
        val ranked = rankReplacementMatches(candidates, source = sourceVariant, queryHasText = false)

        assertEquals(candidates.map { it.exercise.id }, ranked.map { it.exercise.id })
    }
}
