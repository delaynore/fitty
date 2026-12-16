package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CatalogFiltersDomainTest {

    @Test
    fun jointEvaluationRequiresSingleVariantToSatisfyAllActiveFilters() {
        val exercise = Exercise.BuiltIn(
            id = "bench-press",
            name = "Жим лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
            defaultProperties = ExerciseOverridableProperties(
                muscles = MuscleMarkup(primary = setOf(MuscleId.PECTORALIS_MAJOR_STERNOCOSTAL)),
                difficulty = TechniqueDifficulty.BEGINNER,
            ),
            namedVariants = listOf(
                ExerciseVariant.Named.BuiltIn(
                    id = "bench-press:incline",
                    name = "На наклонной скамье",
                    defaultOverrides = VariantOverrides(
                        muscles = VariantPropertyOverride.Overridden(
                            MuscleMarkup(primary = setOf(MuscleId.PECTORALIS_MAJOR_CLAVICULAR)),
                        ),
                        difficulty = VariantPropertyOverride.Overridden(TechniqueDifficulty.ADVANCED),
                    ),
                ),
            ),
        )

        // Base is BEGINNER + STERNOCOSTAL; Incline is ADVANCED + CLAVICULAR.
        // Filter: BEGINNER + CLAVICULAR -> neither variant satisfies both!
        val mismatching = CatalogFilters(
            minDifficulty = TechniqueDifficulty.BEGINNER,
            maxDifficulty = TechniqueDifficulty.BEGINNER,
            muscles = setOf(MuscleId.PECTORALIS_MAJOR_CLAVICULAR),
            muscleRole = MuscleRole.PRIMARY,
        )
        assertEquals(emptyList<CatalogFilterMatch>(), mismatching.applyTo(listOf(exercise), ""))

        // Filter: ADVANCED + CLAVICULAR -> incline variant satisfies both!
        val matching = CatalogFilters(
            minDifficulty = TechniqueDifficulty.ADVANCED,
            maxDifficulty = TechniqueDifficulty.ADVANCED,
            muscles = setOf(MuscleId.PECTORALIS_MAJOR_CLAVICULAR),
            muscleRole = MuscleRole.PRIMARY,
        )
        val results = matching.applyTo(listOf(exercise), "")
        assertEquals(1, results.size)
        assertEquals(listOf("bench-press:incline"), results.single().matchingVariants.map { it.variantId })
    }

    @Test
    fun muscleHierarchyRoleAndMatchModeFilterCorrectly() {
        val chestAndTriceps = Exercise.Custom(
            id = "custom:1",
            name = "Жим узким хватом",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            properties = ExerciseOverridableProperties(
                muscles = MuscleMarkup(
                    primary = setOf(MuscleId.PECTORALIS_MAJOR_CLAVICULAR, MuscleId.TRICEPS_LONG_HEAD),
                    assisting = setOf(MuscleId.DELTOID_ANTERIOR),
                ),
            ),
        )
        val chestOnly = Exercise.Custom(
            id = "custom:2",
            name = "Сведение рук",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.DUMBBELLS),
            weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
            properties = ExerciseOverridableProperties(
                muscles = MuscleMarkup(
                    primary = setOf(MuscleId.PECTORALIS_MAJOR),
                ),
            ),
        )
        val all = listOf(chestAndTriceps, chestOnly)

        // Ancestor CHEST matches PECTORALIS_MAJOR_CLAVICULAR and PECTORALIS_MAJOR
        val chestPrimary = CatalogFilters(
            muscles = setOf(MuscleId.CHEST),
            muscleRole = MuscleRole.PRIMARY,
        )
        assertEquals(listOf("custom:1", "custom:2"), chestPrimary.applyTo(all, "").map { it.exercise.id })

        // ALL mode: CHEST + TRICEPS -> only chestAndTriceps
        val chestAndTricepsAll = CatalogFilters(
            muscles = setOf(MuscleId.CHEST, MuscleId.TRICEPS),
            muscleRole = MuscleRole.PRIMARY,
            muscleMatchMode = MuscleMatchMode.ALL,
        )
        assertEquals(listOf("custom:1"), chestAndTricepsAll.applyTo(all, "").map { it.exercise.id })

        // ANY role: DELTOID_ANTERIOR (assisting) matches chestAndTriceps
        val shouldersAnyRole = CatalogFilters(
            muscles = setOf(MuscleId.SHOULDERS),
            muscleRole = MuscleRole.ANY,
        )
        assertEquals(listOf("custom:1"), shouldersAnyRole.applyTo(all, "").map { it.exercise.id })

        // ASSISTING role: SHOULDERS matches chestAndTriceps, PRIMARY does not
        assertEquals(
            listOf("custom:1"),
            CatalogFilters(muscles = setOf(MuscleId.SHOULDERS), muscleRole = MuscleRole.ASSISTING)
                .applyTo(all, "").map { it.exercise.id },
        )
        assertEquals(
            emptyList<String>(),
            CatalogFilters(muscles = setOf(MuscleId.SHOULDERS), muscleRole = MuscleRole.PRIMARY)
                .applyTo(all, "").map { it.exercise.id },
        )
    }

    @Test
    fun movementFilterChecksRolesAndFamilies() {
        val pressWithTriceps = Exercise.Custom(
            id = "custom:press",
            name = "Жим",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
            properties = ExerciseOverridableProperties(
                additionalMovements = setOf(MovementSelection.Specific(Movement.ELBOW_EXTENSION)),
            ),
        )

        // Family PRESS matches HORIZONTAL_PRESS in PRIMARY role
        assertEquals(
            listOf("custom:press"),
            CatalogFilters(
                movements = setOf(MovementSelection.FamilyOnly(MovementFamily.PRESS)),
                movementRole = MovementRole.PRIMARY,
            ).applyTo(listOf(pressWithTriceps), "").map { it.exercise.id },
        )

        // ELBOW_EXTENSION matches in ADDITIONAL and ANY roles, not PRIMARY
        assertEquals(
            listOf("custom:press"),
            CatalogFilters(
                movements = setOf(MovementSelection.Specific(Movement.ELBOW_EXTENSION)),
                movementRole = MovementRole.ADDITIONAL,
            ).applyTo(listOf(pressWithTriceps), "").map { it.exercise.id },
        )
        assertEquals(
            emptyList<String>(),
            CatalogFilters(
                movements = setOf(MovementSelection.Specific(Movement.ELBOW_EXTENSION)),
                movementRole = MovementRole.PRIMARY,
            ).applyTo(listOf(pressWithTriceps), "").map { it.exercise.id },
        )
    }

    @Test
    fun equipmentFilterChecksPrimaryAndRequiredAdditionalIgnoringOptionalAndRejectingUnspecified() {
        val withOptionalBelt = Exercise.Custom(
            id = "custom:squat",
            name = "Приседания",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            properties = ExerciseOverridableProperties(
                additionalEquipment = setOf(
                    AdditionalEquipment(EquipmentKind.RACK, EquipmentRequirement.REQUIRED),
                    AdditionalEquipment(EquipmentKind.LIFTING_BELT, EquipmentRequirement.OPTIONAL),
                ),
            ),
        )
        val equipmentFree = Exercise.Custom(
            id = "custom:pushup",
            name = "Отжимания",
            type = ExerciseType.REPS,
            primaryEquipment = PrimaryEquipment.EquipmentFree,
        )
        val unspecified = Exercise.Custom(
            id = "custom:unspecified",
            name = "Неразмеченное",
            type = ExerciseType.REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
        )
        val all = listOf(withOptionalBelt, equipmentFree, unspecified)

        // Without equipment filter, all 3 are visible
        assertEquals(3, CatalogFilters().applyTo(all, "").size)

        // With BARBELL + RACK (no belt): withOptionalBelt and equipmentFree pass, unspecified does not
        val barbellAndRack = CatalogFilters(availableEquipment = setOf(EquipmentKind.BARBELL, EquipmentKind.RACK))
        assertEquals(
            listOf("custom:pushup", "custom:squat"),
            barbellAndRack.applyTo(all, "").map { it.exercise.id },
        )

        // With only BARBELL (missing required RACK): only equipmentFree passes
        val barbellOnly = CatalogFilters(availableEquipment = setOf(EquipmentKind.BARBELL))
        assertEquals(
            listOf("custom:pushup"),
            barbellOnly.applyTo(all, "").map { it.exercise.id },
        )

        // With equipmentFreeOnly ("Без инвентаря"): only equipmentFree passes, unspecified does NOT
        val freeOnly = CatalogFilters(equipmentFreeOnly = true)
        assertEquals(
            listOf("custom:pushup"),
            freeOnly.applyTo(all, "").map { it.exercise.id },
        )
    }

    @Test
    fun customOnlyIncludesCustomExercisesAndBuiltInWithCustomVariantsShowingOnlyCustomVariants() {
        val builtInNoCustom = Exercise.BuiltIn(
            id = "plank",
            name = "Планка",
            type = ExerciseType.DURATION,
            primaryEquipment = PrimaryEquipment.EquipmentFree,
        )
        val builtInWithCustomVariant = Exercise.BuiltIn(
            id = "bench",
            name = "Жим лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            namedVariants = listOf(
                ExerciseVariant.Named.BuiltIn(id = "bench:wide", name = "Широким хватом"),
                ExerciseVariant.Named.Custom(id = "bench:custom1", name = "С паузой"),
            ),
        )
        val customExercise = Exercise.Custom(
            id = "custom:1",
            name = "Моё упражнение",
            type = ExerciseType.REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
        )

        val results = CatalogFilters(customOnly = true).applyTo(
            listOf(builtInNoCustom, builtInWithCustomVariant, customExercise),
            "",
        )
        assertEquals(listOf("bench", "custom:1"), results.map { it.exercise.id })
        assertEquals(
            listOf("bench:custom1"),
            results.first { it.exercise.id == "bench" }.matchingVariants.map { it.variantId },
        )
    }

    @Test
    fun textSearchRanksExerciseNameAboveMarkupAndSynonymsAndAdmitsAllFilteredVariantsOnNameMatch() {
        val namedMatch = Exercise.BuiltIn(
            id = "biceps-curl",
            name = "Сгибания на бицепс",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.DUMBBELLS),
            weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
            namedVariants = listOf(
                ExerciseVariant.Named.BuiltIn(id = "biceps-curl:seated", name = "Сидя"),
            ),
        )
        val synonymMatch = Exercise.BuiltIn(
            id = "pullup",
            name = "Подтягивания",
            type = ExerciseType.REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.PULL_UP_BAR),
            defaultProperties = ExerciseOverridableProperties(
                muscles = MuscleMarkup(assisting = setOf(MuscleId.BICEPS)),
            ),
        )

        // Query "бицепс": namedMatch ranks before synonymMatch even though "Подтягивания" < "Сгибания" alphabetically
        val results = CatalogFilters().applyTo(listOf(synonymMatch, namedMatch), "бицепс")
        assertEquals(listOf("biceps-curl", "pullup"), results.map { it.exercise.id })
        // Name match admits all active variants (both base and seated)
        assertEquals(
            listOf("biceps-curl:base", "biceps-curl:seated"),
            results.first().matchingVariants.map { it.variantId },
        )
    }

    @Test
    fun resolveQuickSelectHandlesSingleBaseAndMultipleNamedVariants() {
        val exercise = Exercise.BuiltIn(
            id = "bench",
            name = "Жим лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            namedVariants = listOf(
                ExerciseVariant.Named.BuiltIn(id = "bench:v1", name = "Вариант 1"),
                ExerciseVariant.Named.BuiltIn(id = "bench:v2", name = "Вариант 2"),
            ),
        )
        val resolved = exercise.resolveAllVariants()
        val base = resolved[0]
        val v1 = resolved[1]
        val v2 = resolved[2]

        assertNull(resolveQuickSelect(emptyList()))
        assertEquals(QuickSelectOutcome.SelectVariant(v1), resolveQuickSelect(listOf(v1)))
        assertEquals(QuickSelectOutcome.SelectVariant(base), resolveQuickSelect(listOf(base, v1)))
        assertEquals(QuickSelectOutcome.OpenVariantPicker(listOf(v1, v2)), resolveQuickSelect(listOf(v1, v2)))
    }
}
