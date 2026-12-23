package com.delaynore.fitty.data.exercises

import com.delaynore.fitty.domain.BodyWeightParticipation
import com.delaynore.fitty.domain.ChestAccent
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.EquipmentRequirement
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.MovementAggregationMode
import com.delaynore.fitty.domain.MuscleCatalog
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.calculateMovementInvolvement
import com.delaynore.fitty.domain.calculateMuscleParticipation
import com.delaynore.fitty.domain.catalogExerciseComparator
import com.delaynore.fitty.domain.excludePrimaryFromAdditional
import com.delaynore.fitty.domain.exerciseComparator
import com.delaynore.fitty.domain.isPerSideSetAllowed
import com.delaynore.fitty.domain.isPrimaryEquipmentAllowed
import com.delaynore.fitty.domain.isWeightRecordingMethodValid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInExercisesTest {

    @Test
    fun builtInCatalogPreservesAllLegacyIdsUniquelyInCanonicalOrder() {
        val expectedLegacyIds = setOf(
            "plank",
            "running",
            "push-up",
            "incline-push-up",
            "barbell-bench-press",
            "dumbbell-bench-press",
            "chest-press",
            "dumbbell-fly",
            "pull-up",
            "weighted-pull-up",
            "lat-pulldown",
            "cable-row",
            "barbell-row",
            "dumbbell-row",
            "bodyweight-squat",
            "barbell-squat",
            "goblet-squat",
            "reverse-lunge",
            "dumbbell-split-squat",
            "leg-press",
            "leg-extension",
            "wall-sit",
            "deadlift",
            "romanian-deadlift",
            "glute-bridge",
            "barbell-hip-thrust",
            "leg-curl",
            "calf-raise",
            "dumbbell-curl",
            "barbell-curl",
            "band-curl",
            "triceps-pushdown",
            "dumbbell-shoulder-press",
            "dumbbell-lateral-raise",
            "dead-bug",
            "side-plank",
        )

        val exercises: List<Exercise.BuiltIn> = BuiltInExercises.exercises
        val ids = exercises.map(Exercise.BuiltIn::id)
        val allVariantIds = exercises.flatMap { exercise -> exercise.variants.map { it.id } }

        assertEquals(expectedLegacyIds.size, ids.size)
        assertEquals(ids.size, ids.distinct().size)
        assertEquals(allVariantIds.size, allVariantIds.distinct().size)
        assertEquals(expectedLegacyIds, ids.toSet())
        assertTrue(exercises.all { it.isBuiltIn && it.baseVariant.isBuiltIn })
        assertEquals(exercises.sortedWith(exerciseComparator), exercises)
        for (id in expectedLegacyIds) {
            assertEquals(id, BuiltInExercises.findById(id)?.id)
        }
        assertNull(BuiltInExercises.findById("non-existent-id"))
    }

    @Test
    fun allBuiltInExercisesHaveExplicitBodyWeightParticipation() {
        for (exercise in BuiltInExercises.exercises) {
            val participation = exercise.resolveBaseVariant().bodyWeightParticipation
            assertTrue(
                "Built-in exercise ${exercise.id} must have explicit bodyWeightParticipation",
                participation != BodyWeightParticipation.UNSPECIFIED,
            )
        }
        assertEquals(
            BodyWeightParticipation.FULL,
            BuiltInExercises.findById("pull-up")?.resolveBaseVariant()?.bodyWeightParticipation,
        )
        assertEquals(
            BodyWeightParticipation.FULL,
            BuiltInExercises.findById("weighted-pull-up")?.resolveBaseVariant()?.bodyWeightParticipation,
        )
        assertEquals(
            BodyWeightParticipation.PARTIAL,
            BuiltInExercises.findById("push-up")?.resolveBaseVariant()?.bodyWeightParticipation,
        )
        assertEquals(
            BodyWeightParticipation.NONE,
            BuiltInExercises.findById("barbell-bench-press")?.resolveBaseVariant()?.bodyWeightParticipation,
        )
    }

    @Test
    fun allBuiltInStrengthExercisesHaveCompleteMarkupAndSatisfyDomainInvariants() {
        for (exercise in BuiltInExercises.exercises) {
            val base = exercise.resolveBaseVariant()

            assertFalse(
                "Primary equipment must not be Unspecified for ${exercise.id}",
                exercise.primaryEquipment is PrimaryEquipment.Unspecified,
            )
            assertTrue(
                "Primary equipment ${exercise.primaryEquipment} must be allowed for ${exercise.type} (${exercise.id})",
                isPrimaryEquipmentAllowed(exercise.type, exercise.primaryEquipment),
            )
            assertTrue(
                "Weight recording method ${exercise.weightRecordingMethod} must be valid for ${exercise.type} (${exercise.id})",
                isWeightRecordingMethodValid(exercise.type, exercise.weightRecordingMethod),
            )
            assertNotNull("Difficulty must be set for ${exercise.id}", base.difficulty)
            assertFalse("Technique must not be blank for ${exercise.id}", base.technique.isNullOrBlank())

            if (exercise.type == ExerciseType.WEIGHT_AND_REPS) {
                assertFalse(
                    "WEIGHT_AND_REPS exercise ${exercise.id} must not be EquipmentFree",
                    exercise.primaryEquipment is PrimaryEquipment.EquipmentFree,
                )
                assertNotNull(
                    "WEIGHT_AND_REPS exercise ${exercise.id} must have a weightRecordingMethod",
                    exercise.weightRecordingMethod,
                )
            } else {
                assertNull(
                    "Non-WEIGHT_AND_REPS exercise ${exercise.id} must not have a weightRecordingMethod",
                    exercise.weightRecordingMethod,
                )
            }

            if (exercise.type == ExerciseType.DISTANCE) {
                for (variant in exercise.variants) {
                    assertFalse(
                        "DISTANCE exercise ${exercise.id} variant ${variant.id} must not be per-side",
                        variant.isPerSideSet,
                    )
                }
            } else {
                assertNotNull(
                    "Strength exercise ${exercise.id} must have a primaryMovement",
                    exercise.primaryMovement,
                )
                assertTrue(
                    "Strength exercise ${exercise.id} must have at least one primary muscle",
                    base.muscles.primary.isNotEmpty(),
                )
                assertTrue(
                    "Strength exercise ${exercise.id} must have at least one anatomical primary muscle",
                    base.muscles.primary.any { MuscleCatalog.node(it).isAnatomical },
                )
            }

            for (variant in exercise.resolveAllVariants()) {
                assertTrue(
                    "Per-side set must be allowed for ${exercise.type} (${exercise.id})",
                    !variant.isPerSideSet || isPerSideSetAllowed(exercise.type),
                )
                assertEquals(
                    "Additional equipment must not contain primary equipment for ${exercise.id}",
                    variant.additionalEquipment,
                    excludePrimaryFromAdditional(variant.primaryEquipment, variant.additionalEquipment),
                )
            }
        }
    }

    @Test
    fun singleDumbbellExercisesUseTotalWeightAndPairedDumbbellExercisesUseWeightPerImplement() {
        val singleDumbbellIds = setOf("goblet-squat", "dumbbell-row")
        val pairedDumbbellIds = setOf(
            "dumbbell-bench-press",
            "dumbbell-fly",
            "dumbbell-split-squat",
            "dumbbell-curl",
            "dumbbell-shoulder-press",
            "dumbbell-lateral-raise",
        )

        val allDumbbellWeightedIds = BuiltInExercises.exercises
            .filter {
                it.type == ExerciseType.WEIGHT_AND_REPS &&
                    it.primaryEquipment == PrimaryEquipment.Specific(EquipmentKind.DUMBBELLS)
            }
            .map(Exercise.BuiltIn::id)
            .toSet()

        assertEquals(singleDumbbellIds + pairedDumbbellIds, allDumbbellWeightedIds)

        for (id in singleDumbbellIds) {
            assertEquals(
                "Single-dumbbell exercise $id must use TOTAL_WEIGHT",
                WeightRecordingMethod.TOTAL_WEIGHT,
                requireNotNull(BuiltInExercises.findById(id)).weightRecordingMethod,
            )
        }

        for (id in pairedDumbbellIds) {
            assertEquals(
                "Paired-dumbbell exercise $id must use WEIGHT_PER_IMPLEMENT",
                WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                requireNotNull(BuiltInExercises.findById(id)).weightRecordingMethod,
            )
        }

        assertEquals(
            WeightRecordingMethod.ADDED_WEIGHT,
            requireNotNull(BuiltInExercises.findById("weighted-pull-up")).weightRecordingMethod,
        )
        assertEquals(
            WeightRecordingMethod.MACHINE_LOAD,
            requireNotNull(BuiltInExercises.findById("lat-pulldown")).weightRecordingMethod,
        )
        assertEquals(
            WeightRecordingMethod.MACHINE_LOAD,
            requireNotNull(BuiltInExercises.findById("leg-press")).weightRecordingMethod,
        )
    }

    @Test
    fun unilateralBuiltInExercisesMarkPerSideSetOnBaseVariant() {
        val perSideIds = BuiltInExercises.exercises
            .filter { it.baseVariant.isPerSideSet }
            .map(Exercise.BuiltIn::id)
            .toSet()

        assertEquals(
            setOf("dumbbell-row", "dumbbell-split-squat", "side-plank"),
            perSideIds,
        )
    }

    @Test
    fun builtInCatalogAggregatesWithZeroUnmarkedOrUnclassifiedStrengthSets() {
        val baseVariants = BuiltInExercises.exercises.map(Exercise.BuiltIn::resolveBaseVariant)

        val muscleSummary = calculateMuscleParticipation(baseVariants.map { it.toMuscleSetRecord() })
        assertEquals(35, muscleSummary.totalStrengthSets)
        assertEquals(0, muscleSummary.unmarkedSets)
        assertEquals(1, muscleSummary.excludedDistanceSets)
        assertTrue(muscleSummary.countForFunctionalGroup(MuscleId.CORE).totalSets > 0)
        assertTrue(muscleSummary.countForFunctionalGroup(MuscleId.ELBOW_FLEXORS).totalSets > 0)
        assertTrue(muscleSummary.countForFunctionalGroup(MuscleId.ELBOW_EXTENSORS).totalSets > 0)
        assertTrue(muscleSummary.countForFunctionalGroup(MuscleId.HIP_EXTENSORS).totalSets > 0)
        assertTrue(muscleSummary.countForChestAccent(ChestAccent.MIDDLE).primarySets > 0)
        assertTrue(muscleSummary.countForChestAccent(ChestAccent.LOWER).primarySets > 0)

        val movementSummary = calculateMovementInvolvement(
            sets = baseVariants.map { it.toMovementSetSample() },
            mode = MovementAggregationMode.PRIMARY_AND_ADDITIONAL,
        )
        assertEquals(35, movementSummary.totalStrengthSets)
        assertEquals(0, movementSummary.unclassifiedSets)
    }

    @Test
    fun legacyProjectionPreservesCatalogCompatibilityAndExcludesOptionalEquipment() {
        assertEquals(BuiltInExercises.exercises.size, BuiltInExercises.all.size)
        assertEquals(BuiltInExercises.all.sortedWith(catalogExerciseComparator), BuiltInExercises.all)
        assertEquals(
            BuiltInExercises.exercises.map(Exercise.BuiltIn::id),
            BuiltInExercises.all.map(CatalogExercise::id),
        )

        val benchPress = BuiltInExercises.all.single { it.id == "barbell-bench-press" }
        assertEquals(setOf(Equipment.BARBELL, Equipment.BENCH, Equipment.RACK), benchPress.equipment)
        assertEquals(MuscleGroup.CHEST, benchPress.primaryMuscle)
        assertEquals(setOf(MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS), benchPress.assistingMuscles)

        val shoulderPress = BuiltInExercises.all.single { it.id == "dumbbell-shoulder-press" }
        val shoulderPressDomain = requireNotNull(BuiltInExercises.findById("dumbbell-shoulder-press"))
        assertTrue(
            shoulderPressDomain.defaultProperties.additionalEquipment.any {
                it.equipment == EquipmentKind.BENCH && it.requirement == EquipmentRequirement.OPTIONAL
            },
        )
        assertEquals(setOf(Equipment.DUMBBELLS), shoulderPress.equipment)
        assertEquals(MuscleGroup.SHOULDERS, shoulderPress.primaryMuscle)
        assertEquals(setOf(MuscleGroup.TRICEPS, MuscleGroup.ABS), shoulderPress.assistingMuscles)

        val pullUp = BuiltInExercises.all.single { it.id == "pull-up" }
        assertEquals(setOf(Equipment.PULL_UP_BAR), pullUp.equipment)
        assertEquals(MuscleGroup.BACK, pullUp.primaryMuscle)
        assertEquals(setOf(MuscleGroup.BICEPS, MuscleGroup.FOREARMS), pullUp.assistingMuscles)

        val weightedPullUp = BuiltInExercises.all.single { it.id == "weighted-pull-up" }
        assertEquals(
            setOf(Equipment.PULL_UP_BAR, Equipment.WEIGHT_BELT, Equipment.PLATES),
            weightedPullUp.equipment,
        )

        val squat = BuiltInExercises.all.single { it.id == "barbell-squat" }
        assertEquals(setOf(Equipment.BARBELL, Equipment.RACK), squat.equipment)
        assertEquals(MuscleGroup.QUADRICEPS, squat.primaryMuscle)
        assertEquals(
            setOf(MuscleGroup.GLUTES, MuscleGroup.ABS, MuscleGroup.LOWER_BACK),
            squat.assistingMuscles,
        )

        val plank = BuiltInExercises.all.single { it.id == "plank" }
        assertEquals(setOf(Equipment.NONE), plank.equipment)
        assertEquals(MuscleGroup.ABS, plank.primaryMuscle)
        assertEquals(setOf(MuscleGroup.GLUTES, MuscleGroup.SHOULDERS), plank.assistingMuscles)

        val lateralRaise = BuiltInExercises.all.single { it.id == "dumbbell-lateral-raise" }
        assertEquals(MuscleGroup.SHOULDERS, lateralRaise.primaryMuscle)
        assertEquals(setOf(MuscleGroup.UPPER_TRAPS), lateralRaise.assistingMuscles)

        val deadBug = BuiltInExercises.all.single { it.id == "dead-bug" }
        assertEquals(MuscleGroup.ABS, deadBug.primaryMuscle)
        assertEquals(setOf(MuscleGroup.HIP_FLEXORS), deadBug.assistingMuscles)
    }
}
