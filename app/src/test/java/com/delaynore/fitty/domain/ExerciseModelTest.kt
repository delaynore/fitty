package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.data.workouts.SetResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseModelTest {

    @Test
    fun `exercise always has one base variant and zero or more named variants inheriting non-overridable properties`() {
        val benchPress = Exercise.Custom(
            id = "custom:bench",
            name = "Жим штанги лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
            properties = ExerciseOverridableProperties(
                muscles = MuscleMarkup(
                    primary = setOf(MuscleId.PECTORALIS_MAJOR),
                    assisting = setOf(MuscleId.TRICEPS, MuscleId.DELTOID_ANTERIOR),
                ),
                additionalEquipment = setOf(
                    AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                    AdditionalEquipment(EquipmentKind.RACK, EquipmentRequirement.REQUIRED),
                ),
                difficulty = TechniqueDifficulty.INTERMEDIATE,
                technique = "Сведи лопатки и опусти гриф к нижней части груди.",
            ),
            baseVariant = ExerciseVariant.Base(id = "custom:bench:base", isBuiltIn = false),
            namedVariants = listOf(
                ExerciseVariant.Named.Custom(
                    id = "custom:bench:pause",
                    name = "Жим с паузой",
                ),
            ),
        )

        assertEquals(2, benchPress.variants.size)
        assertTrue(benchPress.baseVariant.isBase)
        assertNull(benchPress.baseVariant.name)
        assertFalse(benchPress.namedVariants.single().isBase)
        assertEquals("Жим с паузой", benchPress.namedVariants.single().name)

        val baseEffective = benchPress.resolveBaseVariant()
        val pauseEffective = benchPress.resolveVariant("custom:bench:pause")
        assertEquals(benchPress.baseVariant.id, baseEffective.variantId)
        assertEquals(ExerciseType.WEIGHT_AND_REPS, pauseEffective?.type)
        assertEquals(PrimaryEquipment.Specific(EquipmentKind.BARBELL), pauseEffective?.primaryEquipment)
        assertEquals(WeightRecordingMethod.TOTAL_WEIGHT, pauseEffective?.weightRecordingMethod)
        assertEquals(
            MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
            pauseEffective?.movementClassification?.primary,
        )
    }

    @Test
    fun `per-side set is allowed for strength types and forbidden for Distance`() {
        val singleLegPress = Exercise.Custom(
            id = "custom:leg-press",
            name = "Жим ногами",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.MACHINE),
            weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
            namedVariants = listOf(
                ExerciseVariant.Named.Custom(
                    id = "custom:leg-press:single",
                    name = "Одной ногой",
                    isPerSideSet = true,
                ),
            ),
        )
        assertTrue(singleLegPress.resolveVariant("custom:leg-press:single")!!.isPerSideSet)

        val singleLegPlank = Exercise.Custom(
            id = "custom:side-plank",
            name = "Боковая планка",
            type = ExerciseType.DURATION,
            primaryEquipment = PrimaryEquipment.EquipmentFree,
            baseVariant = ExerciseVariant.Base(
                id = "custom:side-plank:base",
                isBuiltIn = false,
                isPerSideSet = true,
            ),
        )
        assertTrue(singleLegPlank.resolveBaseVariant().isPerSideSet)

        assertThrows(IllegalArgumentException::class.java) {
            Exercise.Custom(
                id = "custom:run",
                name = "Бег",
                type = ExerciseType.DISTANCE,
                primaryEquipment = PrimaryEquipment.EquipmentFree,
                baseVariant = ExerciseVariant.Base(
                    id = "custom:run:base",
                    isBuiltIn = false,
                    isPerSideSet = true,
                ),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            Exercise.Custom(
                id = "custom:run",
                name = "Бег",
                type = ExerciseType.DISTANCE,
                primaryEquipment = PrimaryEquipment.EquipmentFree,
                namedVariants = listOf(
                    ExerciseVariant.Named.Custom(
                        id = "custom:run:one-leg",
                        name = "На одной ноге",
                        isPerSideSet = true,
                    ),
                ),
            )
        }
    }

    @Test
    fun `variant names must be non-blank and unique per exercise ignoring case trim and yo-vs-e, but can repeat across exercises`() {
        assertThrows(IllegalArgumentException::class.java) {
            Exercise.Custom(
                id = "custom:row",
                name = "Тяга",
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                namedVariants = listOf(
                    ExerciseVariant.Named.Custom(id = "v1", name = "   "),
                ),
            )
        }

        assertThrows(IllegalArgumentException::class.java) {
            Exercise.Custom(
                id = "custom:press",
                name = "Жим",
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                namedVariants = listOf(
                    ExerciseVariant.Named.Custom(id = "v1", name = "Подъём с паузой"),
                    ExerciseVariant.Named.Custom(id = "v2", name = "  подъем с паузой "),
                ),
            )
        }

        val otherExercise = Exercise.Custom(
            id = "custom:squat",
            name = "Приседания",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            namedVariants = listOf(
                ExerciseVariant.Named.Custom(id = "v1", name = "С паузой"),
            ),
        )
        val secondExercise = Exercise.Custom(
            id = "custom:bench",
            name = "Жим лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            namedVariants = listOf(
                ExerciseVariant.Named.Custom(id = "v2", name = "С паузой"),
            ),
        )
        assertEquals("С паузой", otherExercise.namedVariants.single().name)
        assertEquals("С паузой", secondExercise.namedVariants.single().name)
    }

    @Test
    fun `variant supports inherited, overridden, and cleared states across all five overridable properties`() {
        val parentProperties = ExerciseOverridableProperties(
            muscles = MuscleMarkup(
                primary = setOf(MuscleId.PECTORALIS_MAJOR),
                assisting = setOf(MuscleId.TRICEPS, MuscleId.DELTOID_ANTERIOR),
                chestAccents = setOf(ChestAccent.MIDDLE),
            ),
            additionalMovements = setOf(MovementSelection.Specific(Movement.SHOULDER_HORIZONTAL_ADDUCTION)),
            additionalEquipment = setOf(
                AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                AdditionalEquipment(EquipmentKind.RACK, EquipmentRequirement.REQUIRED),
            ),
            difficulty = TechniqueDifficulty.INTERMEDIATE,
            technique = "Классический жим на горизонтальной скамье.",
        )
        val inheriting = ExerciseVariant.Named.Custom(
            id = "v-inherit",
            name = "С паузой",
            overrides = VariantOverrides.ALL_INHERITED,
        )
        val overridden = ExerciseVariant.Named.Custom(
            id = "v-override",
            name = "Узким хватом",
            overrides = VariantOverrides(
                muscles = VariantPropertyOverride.Overridden(
                    MuscleMarkup(
                        primary = setOf(MuscleId.TRICEPS),
                        assisting = setOf(MuscleId.PECTORALIS_MAJOR, MuscleId.DELTOID_ANTERIOR),
                        chestAccents = setOf(ChestAccent.LOWER),
                    ),
                ),
                additionalMovements = VariantPropertyOverride.Overridden(
                    setOf(MovementSelection.Specific(Movement.ELBOW_EXTENSION)),
                ),
                additionalEquipment = VariantPropertyOverride.Overridden(
                    setOf(AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED)),
                ),
                difficulty = VariantPropertyOverride.Overridden(TechniqueDifficulty.ADVANCED),
                technique = VariantPropertyOverride.Overridden("Локти ближе к корпусу."),
            ),
        )
        val cleared = ExerciseVariant.Named.Custom(
            id = "v-clear",
            name = "На полу без разметки",
            overrides = VariantOverrides(
                muscles = VariantPropertyOverride.Cleared,
                additionalMovements = VariantPropertyOverride.Cleared,
                additionalEquipment = VariantPropertyOverride.Cleared,
                difficulty = VariantPropertyOverride.Cleared,
                technique = VariantPropertyOverride.Cleared,
            ),
        )

        val exercise = Exercise.Custom(
            id = "custom:bench",
            name = "Жим штанги лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
            properties = parentProperties,
            namedVariants = listOf(inheriting, overridden, cleared),
        )

        val resolvedInherit = exercise.resolveVariant("v-inherit")!!
        assertEquals(parentProperties.muscles, resolvedInherit.muscles)
        assertEquals(parentProperties.additionalMovements, resolvedInherit.movementClassification.additional)
        assertEquals(parentProperties.additionalEquipment, resolvedInherit.additionalEquipment)
        assertEquals(TechniqueDifficulty.INTERMEDIATE, resolvedInherit.difficulty)
        assertEquals(parentProperties.technique, resolvedInherit.technique)

        val resolvedOverride = exercise.resolveVariant("v-override")!!
        assertEquals(
            MuscleMarkup(
                primary = setOf(MuscleId.TRICEPS),
                assisting = setOf(MuscleId.PECTORALIS_MAJOR, MuscleId.DELTOID_ANTERIOR),
                chestAccents = setOf(ChestAccent.LOWER),
            ),
            resolvedOverride.muscles,
        )
        assertEquals(
            setOf(MovementSelection.Specific(Movement.ELBOW_EXTENSION)),
            resolvedOverride.movementClassification.additional,
        )
        assertEquals(
            setOf(AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED)),
            resolvedOverride.additionalEquipment,
        )
        assertEquals(TechniqueDifficulty.ADVANCED, resolvedOverride.difficulty)
        assertEquals("Локти ближе к корпусу.", resolvedOverride.technique)

        val resolvedCleared = exercise.resolveVariant("v-clear")!!
        assertEquals(MuscleMarkup.EMPTY, resolvedCleared.muscles)
        assertEquals(emptySet<MovementSelection>(), resolvedCleared.movementClassification.additional)
        assertEquals(emptySet<AdditionalEquipment>(), resolvedCleared.additionalEquipment)
        assertNull(resolvedCleared.difficulty)
        assertNull(resolvedCleared.technique)

        val updatedExercise = exercise.withProperties(
            ExerciseOverridableProperties(
                muscles = MuscleMarkup(
                    primary = setOf(MuscleId.PECTORALIS_MAJOR),
                    chestAccents = setOf(ChestAccent.UPPER),
                ),
                additionalMovements = setOf(MovementSelection.Specific(Movement.SCAPULAR_RETRACTION)),
                additionalEquipment = setOf(
                    AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                    AdditionalEquipment(EquipmentKind.LIFTING_BELT, EquipmentRequirement.OPTIONAL),
                ),
                difficulty = TechniqueDifficulty.BEGINNER,
                technique = "Обновлённая техника.",
            ),
        )

        val updatedInherit = updatedExercise.resolveVariant("v-inherit")!!
        assertEquals(setOf(ChestAccent.UPPER), updatedInherit.muscles.chestAccents)
        assertEquals(
            setOf(MovementSelection.Specific(Movement.SCAPULAR_RETRACTION)),
            updatedInherit.movementClassification.additional,
        )
        assertEquals(
            setOf(
                AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                AdditionalEquipment(EquipmentKind.LIFTING_BELT, EquipmentRequirement.OPTIONAL),
            ),
            updatedInherit.additionalEquipment,
        )
        assertEquals(TechniqueDifficulty.BEGINNER, updatedInherit.difficulty)
        assertEquals("Обновлённая техника.", updatedInherit.technique)

        val updatedOverride = updatedExercise.resolveVariant("v-override")!!
        assertEquals(setOf(MuscleId.TRICEPS), updatedOverride.muscles.primary)
        assertEquals(TechniqueDifficulty.ADVANCED, updatedOverride.difficulty)

        val updatedCleared = updatedExercise.resolveVariant("v-clear")!!
        assertEquals(MuscleMarkup.EMPTY, updatedCleared.muscles)
        assertEquals(emptySet<MovementSelection>(), updatedCleared.movementClassification.additional)
        assertEquals(emptySet<AdditionalEquipment>(), updatedCleared.additionalEquipment)
        assertNull(updatedCleared.difficulty)
        assertNull(updatedCleared.technique)
    }

    @Test
    fun `empty overridden values and invalid equipment or movement combinations are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            VariantOverrides(muscles = VariantPropertyOverride.Overridden(MuscleMarkup.EMPTY))
        }
        assertThrows(IllegalArgumentException::class.java) {
            VariantOverrides(additionalMovements = VariantPropertyOverride.Overridden(emptySet()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            VariantOverrides(additionalEquipment = VariantPropertyOverride.Overridden(emptySet()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            VariantOverrides(technique = VariantPropertyOverride.Overridden("   "))
        }
        assertThrows(IllegalArgumentException::class.java) {
            Exercise.Custom(
                id = "custom:unclassified",
                name = "Неизвестное движение",
                type = ExerciseType.REPS,
                primaryEquipment = PrimaryEquipment.EquipmentFree,
                primaryMovement = null,
                namedVariants = listOf(
                    ExerciseVariant.Named.Custom(
                        id = "v1",
                        name = "С доп. движением",
                        overrides = VariantOverrides(
                            additionalMovements = VariantPropertyOverride.Overridden(
                                setOf(MovementSelection.Specific(Movement.HORIZONTAL_PRESS)),
                            ),
                        ),
                    ),
                ),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            Exercise.Custom(
                id = "custom:free-weight",
                name = "Жим без инвентаря",
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = PrimaryEquipment.EquipmentFree,
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            )
        }
    }

    @Test
    fun `built-in exercise and built-in variants support personal overrides and reset preserving inheritance chain`() {
        val builtInDefaultProps = ExerciseOverridableProperties(
            muscles = MuscleMarkup(
                primary = setOf(MuscleId.PECTORALIS_MAJOR),
                assisting = setOf(MuscleId.TRICEPS, MuscleId.DELTOID_ANTERIOR),
                chestAccents = setOf(ChestAccent.MIDDLE),
            ),
            additionalMovements = setOf(MovementSelection.Specific(Movement.SHOULDER_HORIZONTAL_ADDUCTION)),
            additionalEquipment = setOf(
                AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                AdditionalEquipment(EquipmentKind.RACK, EquipmentRequirement.REQUIRED),
            ),
            difficulty = TechniqueDifficulty.INTERMEDIATE,
            technique = "Встроенная техника жима.",
        )

        val closeGripBuiltIn = ExerciseVariant.Named.BuiltIn(
            id = "barbell-bench-press:close-grip",
            name = "Узкий хват",
            defaultOverrides = VariantOverrides(
                muscles = VariantPropertyOverride.Overridden(
                    MuscleMarkup(
                        primary = setOf(MuscleId.TRICEPS),
                        assisting = setOf(MuscleId.PECTORALIS_MAJOR, MuscleId.DELTOID_ANTERIOR),
                    ),
                ),
                additionalMovements = VariantPropertyOverride.Inherited,
                additionalEquipment = VariantPropertyOverride.Inherited,
                difficulty = VariantPropertyOverride.Inherited,
                technique = VariantPropertyOverride.Overridden("Хват на ширине плеч."),
            ),
        )

        val customPauseVariant = ExerciseVariant.Named.Custom(
            id = "custom:pause",
            name = "Моя пауза",
            overrides = VariantOverrides(
                difficulty = VariantPropertyOverride.Overridden(TechniqueDifficulty.ADVANCED),
            ),
        )

        val builtInExercise = Exercise.BuiltIn(
            id = "barbell-bench-press",
            name = "Жим штанги лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
            defaultProperties = builtInDefaultProps,
            namedVariants = listOf(closeGripBuiltIn, customPauseVariant),
        )

        // Personal override on built-in exercise: override technique & additionalEquipment, clear difficulty
        val withExerciseOverrides = builtInExercise.withExercisePersonalOverrides(
            ExercisePersonalOverrides(
                muscles = PersonalPropertyOverride.Overridden(
                    MuscleMarkup(
                        primary = setOf(MuscleId.PECTORALIS_MAJOR),
                        assisting = setOf(MuscleId.TRICEPS),
                        chestAccents = setOf(ChestAccent.UPPER),
                    ),
                ),
                additionalMovements = PersonalPropertyOverride.Cleared,
                additionalEquipment = PersonalPropertyOverride.Overridden(
                    setOf(
                        AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                        AdditionalEquipment(EquipmentKind.LIFTING_BELT, EquipmentRequirement.OPTIONAL),
                    ),
                ),
                difficulty = PersonalPropertyOverride.Cleared,
                technique = PersonalPropertyOverride.Overridden("Личная заметка к жиму."),
            ),
        )

        // Base variant and inheriting properties on close-grip and custom variant follow exercise's effective state
        val resolvedBase = withExerciseOverrides.resolveBaseVariant()
        assertEquals(setOf(ChestAccent.UPPER), resolvedBase.muscles.chestAccents)
        assertEquals(emptySet<MovementSelection>(), resolvedBase.movementClassification.additional)
        assertEquals(
            setOf(
                AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                AdditionalEquipment(EquipmentKind.LIFTING_BELT, EquipmentRequirement.OPTIONAL),
            ),
            resolvedBase.additionalEquipment,
        )
        assertNull(resolvedBase.difficulty)
        assertEquals("Личная заметка к жиму.", resolvedBase.technique)

        val resolvedCloseGrip = withExerciseOverrides.resolveVariant(closeGripBuiltIn.id)!!
        assertEquals(setOf(MuscleId.TRICEPS), resolvedCloseGrip.muscles.primary)
        assertEquals(emptySet<MovementSelection>(), resolvedCloseGrip.movementClassification.additional)
        assertEquals(
            setOf(
                AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                AdditionalEquipment(EquipmentKind.LIFTING_BELT, EquipmentRequirement.OPTIONAL),
            ),
            resolvedCloseGrip.additionalEquipment,
        )
        assertNull(resolvedCloseGrip.difficulty)
        assertEquals("Хват на ширине плеч.", resolvedCloseGrip.technique)

        val resolvedCustomPause = withExerciseOverrides.resolveVariant(customPauseVariant.id)!!
        assertEquals(TechniqueDifficulty.ADVANCED, resolvedCustomPause.difficulty)
        assertEquals("Личная заметка к жиму.", resolvedCustomPause.technique)

        // Personal override on built-in variant: switch muscles to Inherited, clear technique, override equipment
        val withVariantOverrides = withExerciseOverrides.withVariantPersonalOverrides(
            variantId = closeGripBuiltIn.id,
            overrides = VariantPersonalOverrides(
                muscles = VariantPropertyOverride.Inherited,
                additionalEquipment = VariantPropertyOverride.Overridden(
                    setOf(AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED)),
                ),
                technique = VariantPropertyOverride.Cleared,
            ),
        )

        val overriddenCloseGrip = withVariantOverrides.resolveVariant(closeGripBuiltIn.id)!!
        assertEquals(setOf(ChestAccent.UPPER), overriddenCloseGrip.muscles.chestAccents)
        assertEquals(
            setOf(AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED)),
            overriddenCloseGrip.additionalEquipment,
        )
        assertNull(overriddenCloseGrip.technique)

        // Reset built-in variant: restores its built-in defaults, keeping inheritance from exercise's effective state
        val afterVariantReset = withVariantOverrides.resetVariantPersonalOverrides(closeGripBuiltIn.id)
        val resetCloseGrip = afterVariantReset.resolveVariant(closeGripBuiltIn.id)!!
        assertEquals(setOf(MuscleId.TRICEPS), resetCloseGrip.muscles.primary)
        assertEquals("Хват на ширине плеч.", resetCloseGrip.technique)
        assertEquals(
            setOf(
                AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                AdditionalEquipment(EquipmentKind.LIFTING_BELT, EquipmentRequirement.OPTIONAL),
            ),
            resetCloseGrip.additionalEquipment,
        )
        assertNull(resetCloseGrip.difficulty)

        // Targeted reset on exercise (only technique)
        val afterTargetedExerciseReset = afterVariantReset.withExercisePersonalOverrides(
            afterVariantReset.personalOverrides.copy(technique = PersonalPropertyOverride.None),
        )
        assertEquals("Встроенная техника жима.", afterTargetedExerciseReset.resolveBaseVariant().technique)
        assertEquals("Встроенная техника жима.", afterTargetedExerciseReset.resolveVariant(customPauseVariant.id)!!.technique)
        assertEquals("Хват на ширине плеч.", afterTargetedExerciseReset.resolveVariant(closeGripBuiltIn.id)!!.technique)

        // Full reset of exercise returns everything to built-in defaults while preserving detached custom/built-in variant overrides
        val afterFullReset = withVariantOverrides.resetAllPersonalOverrides()
        val fullResetBase = afterFullReset.resolveBaseVariant()
        assertEquals(builtInDefaultProps.muscles, fullResetBase.muscles)
        assertEquals(builtInDefaultProps.additionalMovements, fullResetBase.movementClassification.additional)
        assertEquals(builtInDefaultProps.additionalEquipment, fullResetBase.additionalEquipment)
        assertEquals(TechniqueDifficulty.INTERMEDIATE, fullResetBase.difficulty)
        assertEquals("Встроенная техника жима.", fullResetBase.technique)

        val fullResetCloseGrip = afterFullReset.resolveVariant(closeGripBuiltIn.id)!!
        assertEquals(setOf(MuscleId.TRICEPS), fullResetCloseGrip.muscles.primary)
        assertEquals(builtInDefaultProps.additionalEquipment, fullResetCloseGrip.additionalEquipment)
        assertEquals(TechniqueDifficulty.INTERMEDIATE, fullResetCloseGrip.difficulty)
        assertEquals("Хват на ширине плеч.", fullResetCloseGrip.technique)
        assertEquals(TechniqueDifficulty.ADVANCED, afterFullReset.resolveVariant(customPauseVariant.id)!!.difficulty)
    }

    @Test
    fun `filling unspecified primary equipment excludes it from additional equipment of exercise and all variants`() {
        val exercise = Exercise.Custom(
            id = "custom:press",
            name = "Жим",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            properties = ExerciseOverridableProperties(
                additionalEquipment = setOf(
                    AdditionalEquipment(EquipmentKind.BARBELL, EquipmentRequirement.REQUIRED),
                    AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                ),
            ),
            namedVariants = listOf(
                ExerciseVariant.Named.Custom(
                    id = "v-inherit",
                    name = "Базовый с паузой",
                    overrides = VariantOverrides(
                        additionalEquipment = VariantPropertyOverride.Inherited,
                    ),
                ),
                ExerciseVariant.Named.Custom(
                    id = "v-mixed",
                    name = "В стойке",
                    overrides = VariantOverrides(
                        additionalEquipment = VariantPropertyOverride.Overridden(
                            setOf(
                                AdditionalEquipment(EquipmentKind.BARBELL, EquipmentRequirement.REQUIRED),
                                AdditionalEquipment(EquipmentKind.RACK, EquipmentRequirement.OPTIONAL),
                            ),
                        ),
                    ),
                ),
                ExerciseVariant.Named.Custom(
                    id = "v-only-barbell",
                    name = "Только штанга",
                    overrides = VariantOverrides(
                        additionalEquipment = VariantPropertyOverride.Overridden(
                            setOf(AdditionalEquipment(EquipmentKind.BARBELL, EquipmentRequirement.REQUIRED)),
                        ),
                    ),
                ),
                ExerciseVariant.Named.Custom(
                    id = "v-cleared",
                    name = "Очищенный",
                    overrides = VariantOverrides(
                        additionalEquipment = VariantPropertyOverride.Cleared,
                    ),
                ),
            ),
        )

        val filled = exercise.withPrimaryEquipment(PrimaryEquipment.Specific(EquipmentKind.BARBELL))

        assertEquals(PrimaryEquipment.Specific(EquipmentKind.BARBELL), filled.primaryEquipment)
        assertEquals(
            setOf(AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED)),
            filled.effectiveProperties.additionalEquipment,
        )

        val inheritVariant = filled.namedVariants.first { it.id == "v-inherit" }
        assertEquals(VariantPropertyOverride.Inherited, inheritVariant.overrides.additionalEquipment)
        assertEquals(
            setOf(AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED)),
            filled.resolveVariant("v-inherit")!!.additionalEquipment,
        )

        val mixedVariant = filled.namedVariants.first { it.id == "v-mixed" }
        assertEquals(
            VariantPropertyOverride.Overridden(
                setOf(AdditionalEquipment(EquipmentKind.RACK, EquipmentRequirement.OPTIONAL)),
            ),
            mixedVariant.overrides.additionalEquipment,
        )
        assertEquals(
            setOf(AdditionalEquipment(EquipmentKind.RACK, EquipmentRequirement.OPTIONAL)),
            filled.resolveVariant("v-mixed")!!.additionalEquipment,
        )

        // When excluding primary leaves an overridden variant with no additional equipment,
        // it transitions to Cleared rather than falling back to Inherited.
        val onlyBarbellVariant = filled.namedVariants.first { it.id == "v-only-barbell" }
        assertEquals(VariantPropertyOverride.Cleared, onlyBarbellVariant.overrides.additionalEquipment)
        assertEquals(emptySet<AdditionalEquipment>(), filled.resolveVariant("v-only-barbell")!!.additionalEquipment)

        val clearedVariant = filled.namedVariants.first { it.id == "v-cleared" }
        assertEquals(VariantPropertyOverride.Cleared, clearedVariant.overrides.additionalEquipment)

        // Filling EquipmentFree on non-WeightAndReps clears additional equipment everywhere
        val bodyweight = Exercise.Custom(
            id = "custom:pushup",
            name = "Отжимания",
            type = ExerciseType.REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
            properties = ExerciseOverridableProperties(
                additionalEquipment = setOf(
                    AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.OPTIONAL),
                ),
            ),
            namedVariants = listOf(
                ExerciseVariant.Named.Custom(
                    id = "v-incline",
                    name = "От скамьи",
                    overrides = VariantOverrides(
                        additionalEquipment = VariantPropertyOverride.Overridden(
                            setOf(AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED)),
                        ),
                    ),
                ),
            ),
        )
        val filledFree = bodyweight.withPrimaryEquipment(PrimaryEquipment.EquipmentFree)
        assertEquals(emptySet<AdditionalEquipment>(), filledFree.effectiveProperties.additionalEquipment)
        assertEquals(
            VariantPropertyOverride.Cleared,
            filledFree.namedVariants.single().overrides.additionalEquipment,
        )
    }

    @Test
    fun `effective variant feeds muscle, movement, equipment, and tonnage calculations with single-set muscle count for per-side sets`() {
        val legPress = Exercise.BuiltIn(
            id = "leg-press",
            name = "Жим ногами",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.MACHINE),
            weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
            primaryMovement = MovementSelection.Specific(Movement.LEG_PRESS),
            defaultProperties = ExerciseOverridableProperties(
                muscles = MuscleMarkup(
                    primary = setOf(MuscleId.QUADRICEPS),
                    assisting = setOf(MuscleId.GLUTEUS_MAXIMUS, MuscleId.HAMSTRINGS),
                ),
                additionalMovements = setOf(MovementSelection.Specific(Movement.KNEE_EXTENSION)),
                additionalEquipment = setOf(
                    AdditionalEquipment(EquipmentKind.LIFTING_BELT, EquipmentRequirement.OPTIONAL),
                ),
            ),
            namedVariants = listOf(
                ExerciseVariant.Named.BuiltIn(
                    id = "leg-press:single-leg",
                    name = "Одной ногой",
                    isPerSideSet = true,
                    defaultOverrides = VariantOverrides(
                        muscles = VariantPropertyOverride.Overridden(
                            MuscleMarkup(
                                primary = setOf(MuscleId.QUADRICEPS, MuscleId.GLUTEUS_MAXIMUS),
                                assisting = setOf(MuscleId.HIP_ADDUCTORS),
                            ),
                        ),
                        additionalMovements = VariantPropertyOverride.Cleared,
                    ),
                ),
            ),
        )

        val singleLeg = legPress.resolveVariant("leg-press:single-leg")!!
        val setResult = SetResult.WeightAndReps(weightKg = 50.0, repetitions = 10)

        // Equipment availability ignores optional belt
        assertTrue(singleLeg.isEquipmentAvailable(setOf(EquipmentKind.MACHINE)))
        assertFalse(singleLeg.isEquipmentAvailable(emptySet()))

        // Volume and tonnage double for per-side set while counting as 1 set
        assertEquals(1000.0, singleLeg.calculateExternalTonnageKg(setResult), 1e-6)
        assertEquals(
            SetVolume(setCount = 1, externalTonnageKg = 1000.0, repetitions = 20),
            singleLeg.calculateSetVolume(setResult),
        )

        // Muscle participation counts the per-side set once and reflects variant's overridden muscles
        val muscleSummary = calculateMuscleParticipation(listOf(singleLeg.toMuscleSetRecord()))
        assertEquals(1, muscleSummary.totalStrengthSets)
        assertEquals(
            MuscleParticipationCounts(primarySets = 1, unspecifiedPrimarySets = 1),
            muscleSummary.countForAnatomical(MuscleId.QUADRICEPS),
        )
        assertEquals(
            MuscleParticipationCounts(primarySets = 1),
            muscleSummary.countForAnatomical(MuscleId.GLUTEUS_MAXIMUS),
        )
        assertEquals(
            MuscleParticipationCounts(assistingSets = 1),
            muscleSummary.countForAnatomical(MuscleId.HIP_ADDUCTORS),
        )
        assertEquals(MuscleParticipationCounts(), muscleSummary.countForAnatomical(MuscleId.HAMSTRINGS))

        // Movement involvement counts the per-side set once and reflects cleared additional movements
        val movementSummary = calculateMovementInvolvement(
            sets = listOf(singleLeg.toMovementSetSample()),
            mode = MovementAggregationMode.PRIMARY_AND_ADDITIONAL,
        )
        assertEquals(1, movementSummary.totalStrengthSets)
        assertEquals(mapOf(Movement.LEG_PRESS to 1), movementSummary.movementSets)
        assertEquals(mapOf(MovementFamily.SQUAT to 1), movementSummary.familySets)

        // Pair-implement custom exercise (dumbbells) combines WeightPerImplement with Per-side set
        val splitSquat = Exercise.Custom(
            id = "custom:split-squat",
            name = "Болгарские выпады с гантелями",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.DUMBBELLS),
            weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
            primaryMovement = MovementSelection.Specific(Movement.LUNGE),
            properties = ExerciseOverridableProperties(
                additionalEquipment = setOf(
                    AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                ),
            ),
            baseVariant = ExerciseVariant.Base(
                id = "custom:split-squat:base",
                isBuiltIn = false,
                isPerSideSet = true,
            ),
        ).resolveBaseVariant()

        assertFalse(splitSquat.isEquipmentAvailable(setOf(EquipmentKind.DUMBBELLS)))
        assertTrue(splitSquat.isEquipmentAvailable(setOf(EquipmentKind.DUMBBELLS, EquipmentKind.BENCH)))
        assertEquals(
            SetVolume(setCount = 1, externalTonnageKg = 800.0, repetitions = 20),
            splitSquat.calculateSetVolume(SetResult.WeightAndReps(weightKg = 20.0, repetitions = 10)),
        )
    }
}
