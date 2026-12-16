package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseMergeRulesTest {
    private fun customExercise(
        id: String,
        name: String = "Упражнение $id",
        type: ExerciseType = ExerciseType.WEIGHT_AND_REPS,
        primaryEquipment: PrimaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
        weightRecordingMethod: WeightRecordingMethod? = WeightRecordingMethod.TOTAL_WEIGHT,
        baseIsPerSideSet: Boolean = false,
        namedVariants: List<ExerciseVariant.Named.Custom> = emptyList(),
        isArchived: Boolean = false,
    ): Exercise.Custom = Exercise.Custom(
        id = id,
        name = name,
        type = type,
        primaryEquipment = primaryEquipment,
        weightRecordingMethod = weightRecordingMethod,
        primaryMovement = null,
        properties = ExerciseOverridableProperties.EMPTY,
        baseVariant = ExerciseVariant.Base(
            id = "$id:base",
            isBuiltIn = false,
            isPerSideSet = baseIsPerSideSet,
        ),
        namedVariants = namedVariants,
        isArchived = isArchived,
    )

    private fun builtInExercise(
        id: String,
        name: String = "Встроенное $id",
        type: ExerciseType = ExerciseType.WEIGHT_AND_REPS,
        primaryEquipment: PrimaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
        weightRecordingMethod: WeightRecordingMethod? = WeightRecordingMethod.TOTAL_WEIGHT,
        baseIsPerSideSet: Boolean = false,
        namedVariants: List<ExerciseVariant.Named> = emptyList(),
        isArchived: Boolean = false,
    ): Exercise.BuiltIn = Exercise.BuiltIn(
        id = id,
        name = name,
        type = type,
        primaryEquipment = primaryEquipment,
        weightRecordingMethod = weightRecordingMethod,
        primaryMovement = null,
        defaultProperties = ExerciseOverridableProperties.EMPTY,
        baseVariant = ExerciseVariant.Base(
            id = "$id:base",
            isBuiltIn = true,
            isPerSideSet = baseIsPerSideSet,
        ),
        namedVariants = namedVariants,
        isArchived = isArchived,
    )

    @Test
    fun `same type, weight recording method, and equipment is compatible without confirmation`() {
        val source = customExercise("custom-1")
        val target = builtInExercise("builtin-1")

        assertEquals(
            ExerciseMergeCompatibility.Compatible,
            evaluateExerciseMergeCompatibility(source, target),
        )
    }

    @Test
    fun `different exercise type or weight recording method is incompatible`() {
        val source = customExercise("custom-1", type = ExerciseType.WEIGHT_AND_REPS)
        val diffType = builtInExercise("builtin-1", type = ExerciseType.REPS, weightRecordingMethod = null)
        val diffMethod = builtInExercise("builtin-2", weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT)

        assertEquals(ExerciseMergeCompatibility.Incompatible, evaluateExerciseMergeCompatibility(source, diffType))
        assertEquals(ExerciseMergeCompatibility.Incompatible, evaluateExerciseMergeCompatibility(source, diffMethod))
    }

    @Test
    fun `two different known primary equipment values are incompatible`() {
        val source = customExercise("custom-1", primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL))
        val targetDumbbell = builtInExercise("builtin-1", primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.DUMBBELLS))
        val targetFree = customExercise(
            "custom-2",
            type = ExerciseType.REPS,
            primaryEquipment = PrimaryEquipment.EquipmentFree,
            weightRecordingMethod = null,
        )
        val sourceRepsWithBar = customExercise(
            "custom-3",
            type = ExerciseType.REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.PULL_UP_BAR),
            weightRecordingMethod = null,
        )

        assertEquals(ExerciseMergeCompatibility.Incompatible, evaluateExerciseMergeCompatibility(source, targetDumbbell))
        assertEquals(ExerciseMergeCompatibility.Incompatible, evaluateExerciseMergeCompatibility(sourceRepsWithBar, targetFree))
    }

    @Test
    fun `unspecified paired with specific or equipment free requires explicit equipment confirmation`() {
        val sourceUnspecified = customExercise("custom-1", primaryEquipment = PrimaryEquipment.Unspecified)
        val targetBarbell = builtInExercise("builtin-1", primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL))

        val compat1 = evaluateExerciseMergeCompatibility(sourceUnspecified, targetBarbell)
        assertEquals(
            ExerciseMergeCompatibility.RequiresEquipmentConfirmation(
                options = listOf(PrimaryEquipment.Specific(EquipmentKind.BARBELL)),
                defaultEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            ),
            compat1,
        )

        val sourceFree = customExercise(
            "custom-2",
            type = ExerciseType.REPS,
            primaryEquipment = PrimaryEquipment.EquipmentFree,
            weightRecordingMethod = null,
        )
        val targetUnspecified = customExercise(
            "custom-3",
            type = ExerciseType.REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
            weightRecordingMethod = null,
        )

        val compat2 = evaluateExerciseMergeCompatibility(sourceFree, targetUnspecified)
        assertEquals(
            ExerciseMergeCompatibility.RequiresEquipmentConfirmation(
                options = listOf(PrimaryEquipment.EquipmentFree, PrimaryEquipment.Unspecified),
                defaultEquipment = PrimaryEquipment.EquipmentFree,
            ),
            compat2,
        )
    }

    @Test
    fun `archived target or self target is incompatible`() {
        val source = customExercise("custom-1")
        val archived = builtInExercise("builtin-1", isArchived = true)

        assertEquals(ExerciseMergeCompatibility.Incompatible, evaluateExerciseMergeCompatibility(source, source))
        assertEquals(ExerciseMergeCompatibility.Incompatible, evaluateExerciseMergeCompatibility(source, archived))
    }

    @Test
    fun `same exercise variant merge forbids base variant as source and requires matching per-side flag`() {
        val customSameSide = ExerciseVariant.Named.Custom(id = "v-same", name = "Узким", isPerSideSet = false)
        val customPerSide = ExerciseVariant.Named.Custom(id = "v-side", name = "По одной руке", isPerSideSet = true)
        val exercise = customExercise(
            id = "custom-1",
            baseIsPerSideSet = false,
            namedVariants = listOf(customSameSide, customPerSide),
        )

        assertTrue(compatibleTargetVariantsForSameExercise(exercise.baseVariant, exercise).isEmpty())
        assertEquals(
            listOf(exercise.baseVariant),
            compatibleTargetVariantsForSameExercise(customSameSide, exercise),
        )
        assertTrue(compatibleTargetVariantsForSameExercise(customPerSide, exercise).isEmpty())
    }

    @Test
    fun `variant mapping rejects merging different per-side flags but allows transfer as named variant`() {
        val sourcePerSide = ExerciseVariant.Named.Custom(id = "s-side", name = "Одной рукой", isPerSideSet = true)
        val source = customExercise("custom-1", baseIsPerSideSet = false, namedVariants = listOf(sourcePerSide))
        val target = builtInExercise("builtin-1", baseIsPerSideSet = false)

        val invalidResult = validateExerciseMergeMappings(
            source = source,
            target = target,
            mappings = mapOf(
                source.baseVariant.id to VariantMergeAction.MergeInto(target.baseVariant.id),
                sourcePerSide.id to VariantMergeAction.MergeInto(target.baseVariant.id),
            ),
        )
        assertFalse(invalidResult is MergeMappingValidationResult.Valid)

        val validResult = validateExerciseMergeMappings(
            source = source,
            target = target,
            mappings = mapOf(
                source.baseVariant.id to VariantMergeAction.MergeInto(target.baseVariant.id),
                sourcePerSide.id to VariantMergeAction.TransferAsNew("Одной рукой"),
            ),
        )
        assertEquals(MergeMappingValidationResult.Valid, validResult)
    }

    @Test
    fun `variant mapping rejects duplicate transferred variant names ignoring case and yo`() {
        val existingTargetVariant = ExerciseVariant.Named.Custom(id = "t-v1", name = "С лёжа", isPerSideSet = true)
        val sourcePerSide = ExerciseVariant.Named.Custom(id = "s-side", name = "С лежа", isPerSideSet = true)
        val source = customExercise("custom-1", baseIsPerSideSet = false, namedVariants = listOf(sourcePerSide))
        val target = customExercise("custom-2", baseIsPerSideSet = false, namedVariants = listOf(existingTargetVariant))

        val result = validateExerciseMergeMappings(
            source = source,
            target = target,
            mappings = mapOf(
                source.baseVariant.id to VariantMergeAction.MergeInto(target.baseVariant.id),
                sourcePerSide.id to VariantMergeAction.TransferAsNew("  с лежа  "),
            ),
        )
        assertTrue(result is MergeMappingValidationResult.DuplicateTransferName)
    }
}
