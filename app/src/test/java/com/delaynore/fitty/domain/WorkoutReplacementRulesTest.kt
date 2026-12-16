package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutReplacementRulesTest {
    @Test
    fun compatibilityGroupsMatchSpecRules() {
        assertTrue(ExerciseType.WEIGHT_AND_REPS.isCompatibleForWorkoutReplacement(ExerciseType.WEIGHT_AND_REPS))
        assertTrue(ExerciseType.WEIGHT_AND_REPS.isCompatibleForWorkoutReplacement(ExerciseType.REPS))
        assertTrue(ExerciseType.REPS.isCompatibleForWorkoutReplacement(ExerciseType.WEIGHT_AND_REPS))
        assertTrue(ExerciseType.REPS.isCompatibleForWorkoutReplacement(ExerciseType.REPS))

        assertTrue(ExerciseType.DURATION.isCompatibleForWorkoutReplacement(ExerciseType.DURATION))
        assertTrue(ExerciseType.DISTANCE.isCompatibleForWorkoutReplacement(ExerciseType.DISTANCE))

        assertFalse(ExerciseType.WEIGHT_AND_REPS.isCompatibleForWorkoutReplacement(ExerciseType.DURATION))
        assertFalse(ExerciseType.WEIGHT_AND_REPS.isCompatibleForWorkoutReplacement(ExerciseType.DISTANCE))
        assertFalse(ExerciseType.REPS.isCompatibleForWorkoutReplacement(ExerciseType.DURATION))
        assertFalse(ExerciseType.REPS.isCompatibleForWorkoutReplacement(ExerciseType.DISTANCE))
        assertFalse(ExerciseType.DURATION.isCompatibleForWorkoutReplacement(ExerciseType.WEIGHT_AND_REPS))
        assertFalse(ExerciseType.DURATION.isCompatibleForWorkoutReplacement(ExerciseType.REPS))
        assertFalse(ExerciseType.DURATION.isCompatibleForWorkoutReplacement(ExerciseType.DISTANCE))
        assertFalse(ExerciseType.DISTANCE.isCompatibleForWorkoutReplacement(ExerciseType.WEIGHT_AND_REPS))
        assertFalse(ExerciseType.DISTANCE.isCompatibleForWorkoutReplacement(ExerciseType.REPS))
        assertFalse(ExerciseType.DISTANCE.isCompatibleForWorkoutReplacement(ExerciseType.DURATION))

        assertEquals(
            setOf(ExerciseType.WEIGHT_AND_REPS, ExerciseType.REPS),
            ExerciseType.WEIGHT_AND_REPS.compatibleWorkoutReplacementTypes(),
        )
        assertEquals(
            setOf(ExerciseType.WEIGHT_AND_REPS, ExerciseType.REPS),
            ExerciseType.REPS.compatibleWorkoutReplacementTypes(),
        )
        assertEquals(setOf(ExerciseType.DURATION), ExerciseType.DURATION.compatibleWorkoutReplacementTypes())
        assertEquals(setOf(ExerciseType.DISTANCE), ExerciseType.DISTANCE.compatibleWorkoutReplacementTypes())
    }

    @Test
    fun candidateFilterExcludesCurrentExerciseAndIncompatibleTypes() {
        val bench = CatalogExercise("bench", "Жим штанги", ExerciseType.WEIGHT_AND_REPS)
        val dumbbellBench = CatalogExercise("dumbbell-bench", "Жим гантелей", ExerciseType.WEIGHT_AND_REPS)
        val pushup = CatalogExercise("push-up", "Отжимания", ExerciseType.REPS)
        val plank = CatalogExercise("plank", "Планка", ExerciseType.DURATION)
        val run = CatalogExercise("run", "Бег", ExerciseType.DISTANCE)
        val catalog = listOf(bench, dumbbellBench, pushup, plank, run)

        assertEquals(
            listOf(dumbbellBench, pushup),
            catalog.workoutReplacementCandidatesFor(ExerciseType.WEIGHT_AND_REPS, currentCatalogExerciseId = "bench"),
        )
        assertEquals(
            listOf(bench, dumbbellBench, pushup),
            catalog.workoutReplacementCandidatesFor(ExerciseType.WEIGHT_AND_REPS, currentCatalogExerciseId = null),
        )
        assertEquals(
            emptyList<CatalogExercise>(),
            catalog.workoutReplacementCandidatesFor(ExerciseType.DURATION, currentCatalogExerciseId = "plank"),
        )
        assertEquals(
            listOf(run),
            catalog.workoutReplacementCandidatesFor(ExerciseType.DISTANCE, currentCatalogExerciseId = "other-run"),
        )
    }

    @Test
    fun candidateFilterExcludesOnlyCurrentVariantAndAllowsOtherVariantOfSameExercise() {
        val benchBase = CatalogExercise(
            id = "bench",
            name = "Жим лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            variantId = "bench:base",
        )
        val benchIncline = CatalogExercise(
            id = "bench",
            name = "Жим лёжа (наклонная)",
            type = ExerciseType.WEIGHT_AND_REPS,
            variantId = "bench:incline",
        )
        val benchPerSide = CatalogExercise(
            id = "bench",
            name = "Жим лёжа одной рукой",
            type = ExerciseType.WEIGHT_AND_REPS,
            variantId = "bench:one-arm",
        )
        val pushup = CatalogExercise(
            id = "push-up",
            name = "Отжимания",
            type = ExerciseType.REPS,
            variantId = "push-up:base",
        )
        val plank = CatalogExercise(
            id = "plank",
            name = "Планка",
            type = ExerciseType.DURATION,
            variantId = "plank:base",
        )
        val catalog = listOf(benchBase, benchIncline, benchPerSide, pushup, plank)

        assertEquals(
            listOf(benchIncline, benchPerSide, pushup),
            catalog.workoutReplacementCandidatesFor(
                currentType = ExerciseType.WEIGHT_AND_REPS,
                currentCatalogExerciseId = "bench",
                currentCatalogVariantId = "bench:base",
            ),
        )
        assertEquals(
            listOf(benchBase, benchPerSide, pushup),
            catalog.workoutReplacementCandidatesFor(
                currentType = ExerciseType.WEIGHT_AND_REPS,
                currentCatalogExerciseId = "bench",
                currentCatalogVariantId = "bench:incline",
            ),
        )
    }

    @Test
    fun transferGoalPreservesRepetitionRangeAcrossCompatibleTypesAndDropsIncompatible() {
        val rangeGoal = ExerciseGoal.Repetitions(repetitions = 8, maxRepetitions = 12)
        val durationGoal = ExerciseGoal.Duration(seconds = 60)
        val distanceGoal = ExerciseGoal.Distance(meters = 1000.0)

        assertEquals(
            rangeGoal,
            transferWorkoutGoal(rangeGoal, ExerciseType.WEIGHT_AND_REPS, ExerciseType.REPS),
        )
        assertEquals(
            rangeGoal,
            transferWorkoutGoal(rangeGoal, ExerciseType.REPS, ExerciseType.WEIGHT_AND_REPS),
        )
        assertEquals(
            durationGoal,
            transferWorkoutGoal(durationGoal, ExerciseType.DURATION, ExerciseType.DURATION),
        )
        assertEquals(
            distanceGoal,
            transferWorkoutGoal(distanceGoal, ExerciseType.DISTANCE, ExerciseType.DISTANCE),
        )
        assertNull(transferWorkoutGoal(rangeGoal, ExerciseType.WEIGHT_AND_REPS, ExerciseType.DURATION))
        assertNull(transferWorkoutGoal(durationGoal, ExerciseType.DURATION, ExerciseType.DISTANCE))
        assertNull(transferWorkoutGoal(null, ExerciseType.WEIGHT_AND_REPS, ExerciseType.REPS))
    }
}
