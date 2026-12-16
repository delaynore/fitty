package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgramMovementCoverageTest {
    @Test
    fun calculatesPrimaryAndAdditionalCoverageFromEffectiveVariants() {
        val benchPress = Exercise.BuiltIn(
            id = "bench",
            name = "Жим лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
            defaultProperties = ExerciseOverridableProperties(
                additionalMovements = setOf(MovementSelection.Specific(Movement.ELBOW_EXTENSION)),
            ),
            namedVariants = listOf(
                ExerciseVariant.Named.BuiltIn(
                    id = "bench:incline",
                    name = "На наклонной",
                    defaultOverrides = VariantOverrides(
                        additionalMovements = VariantPropertyOverride.Overridden(
                            setOf(
                                MovementSelection.Specific(Movement.SHOULDER_FLEXION),
                                MovementSelection.Specific(Movement.TRUNK_EXTENSION),
                            ),
                        ),
                    ),
                ),
            ),
        )
        val row = Exercise.BuiltIn(
            id = "row",
            name = "Тяга в наклоне",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PULL),
        )

        val program = TrainingProgram(
            id = 1L,
            name = "Верх",
            days = listOf(
                TrainingDay(
                    id = 10L,
                    name = "День 1",
                    exercises = listOf(
                        TrainingExercise(
                            id = 100L,
                            name = "Жим лёжа — На наклонной",
                            recommendedSets = 4,
                            goal = null,
                            catalogExerciseId = "bench",
                            catalogVariantId = "bench:incline",
                        ),
                        TrainingExercise(
                            id = 101L,
                            name = "Тяга в наклоне",
                            recommendedSets = 4,
                            goal = null,
                            catalogExerciseId = "row",
                            catalogVariantId = "row:base",
                        ),
                    ),
                ),
            ),
        )

        val coverage = calculateProgramMovementCoverage(program.days, listOf(benchPress, row))

        assertEquals(0, coverage.unclassifiedExerciseCount)
        assertEquals(
            listOf(
                ProgramMovementCoverageItem(
                    family = MovementFamily.PRESS,
                    primaryExerciseCount = 1,
                    additionalExerciseCount = 0,
                ),
                ProgramMovementCoverageItem(
                    family = MovementFamily.PULL,
                    primaryExerciseCount = 1,
                    additionalExerciseCount = 0,
                ),
                ProgramMovementCoverageItem(
                    family = MovementFamily.ISOLATION,
                    primaryExerciseCount = 0,
                    additionalExerciseCount = 1,
                ),
                ProgramMovementCoverageItem(
                    family = MovementFamily.TRUNK,
                    primaryExerciseCount = 0,
                    additionalExerciseCount = 1,
                ),
            ),
            coverage.items,
        )
        assertEquals(ProgramMovementRole.PRIMARY, coverage.items[0].role)
        assertEquals(ProgramMovementRole.ADDITIONAL, coverage.items[2].role)
    }

    @Test
    fun marksFamilyAsPrimaryAndAdditionalWhenCoveredInBothRolesAcrossExercises() {
        val dip = Exercise.BuiltIn(
            id = "dip",
            name = "Отжимания на брусьях",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
            defaultProperties = ExerciseOverridableProperties(
                additionalMovements = setOf(MovementSelection.Specific(Movement.ELBOW_EXTENSION)),
            ),
        )
        val pushdown = Exercise.BuiltIn(
            id = "pushdown",
            name = "Разгибания на блоке",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            primaryMovement = MovementSelection.Specific(Movement.ELBOW_EXTENSION),
        )

        val days = listOf(
            TrainingDay(
                id = 10L,
                name = "День 1",
                exercises = listOf(
                    TrainingExercise(
                        id = 100L,
                        name = dip.name,
                        recommendedSets = 3,
                        goal = null,
                        catalogExerciseId = dip.id,
                        catalogVariantId = dip.baseVariant.id,
                    ),
                    TrainingExercise(
                        id = 101L,
                        name = pushdown.name,
                        recommendedSets = 3,
                        goal = null,
                        catalogExerciseId = pushdown.id,
                        catalogVariantId = pushdown.baseVariant.id,
                    ),
                ),
            ),
        )

        val coverage = calculateProgramMovementCoverage(days, listOf(dip, pushdown))

        val isolation = coverage.items.first { it.family == MovementFamily.ISOLATION }
        assertEquals(1, isolation.primaryExerciseCount)
        assertEquals(1, isolation.additionalExerciseCount)
        assertEquals(ProgramMovementRole.PRIMARY_AND_ADDITIONAL, isolation.role)
    }

    @Test
    fun returnsEmptyCoverageForUnclassifiedExercisesOnly() {
        val unclassified = Exercise.Custom(
            id = "custom:1",
            name = "Своё упражнение",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        )

        val days = listOf(
            TrainingDay(
                id = 10L,
                name = "День 1",
                exercises = listOf(
                    TrainingExercise(
                        id = 100L,
                        name = "Своё упражнение",
                        recommendedSets = 3,
                        goal = null,
                        catalogExerciseId = "custom:1",
                        catalogVariantId = "custom:1:base",
                    ),
                    TrainingExercise(
                        id = 101L,
                        name = "Без привязки",
                        recommendedSets = 3,
                        goal = null,
                    ),
                ),
            ),
        )

        val coverage = calculateProgramMovementCoverage(days, listOf(unclassified))

        assertTrue(coverage.isEmpty)
        assertEquals(2, coverage.unclassifiedExerciseCount)
    }
}
