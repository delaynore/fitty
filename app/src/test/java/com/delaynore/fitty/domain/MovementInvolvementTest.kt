package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Test

class MovementInvolvementTest {

    @Test
    fun `aggregates primary-only and primary-plus-additional sets without double-counting totals`() {
        val thruster = ExerciseMovementClassification(
            primary = MovementSelection.Specific(Movement.SQUAT),
            additional = setOf(MovementSelection.Specific(Movement.VERTICAL_PRESS)),
        )
        val verticalPress = ExerciseMovementClassification(
            primary = MovementSelection.Specific(Movement.VERTICAL_PRESS),
        )
        val sets = List(3) { MovementSetSample(ExerciseType.WEIGHT_AND_REPS, thruster) } +
            List(4) { MovementSetSample(ExerciseType.WEIGHT_AND_REPS, verticalPress) }

        val primaryOnly = calculateMovementInvolvement(sets, MovementAggregationMode.PRIMARY_ONLY)
        assertEquals(7, primaryOnly.totalStrengthSets)
        assertEquals(0, primaryOnly.unclassifiedSets)
        assertEquals(
            mapOf(MovementFamily.SQUAT to 3, MovementFamily.PRESS to 4),
            primaryOnly.familySets,
        )
        assertEquals(
            mapOf(Movement.SQUAT to 3, Movement.VERTICAL_PRESS to 4),
            primaryOnly.movementSets,
        )

        val withAdditional = calculateMovementInvolvement(
            sets,
            MovementAggregationMode.PRIMARY_AND_ADDITIONAL,
        )
        assertEquals(7, withAdditional.totalStrengthSets)
        assertEquals(0, withAdditional.unclassifiedSets)
        assertEquals(
            mapOf(MovementFamily.SQUAT to 3, MovementFamily.PRESS to 7),
            withAdditional.familySets,
        )
        assertEquals(
            mapOf(Movement.SQUAT to 3, Movement.VERTICAL_PRESS to 7),
            withAdditional.movementSets,
        )
    }

    @Test
    fun `counts unique sets per family when primary and additional belong to the same family`() {
        val comboPress = ExerciseMovementClassification(
            primary = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
            additional = setOf(MovementSelection.Specific(Movement.VERTICAL_PRESS)),
        )
        val sets = List(2) { MovementSetSample(ExerciseType.WEIGHT_AND_REPS, comboPress) }

        val summary = calculateMovementInvolvement(
            sets,
            MovementAggregationMode.PRIMARY_AND_ADDITIONAL,
        )
        assertEquals(2, summary.totalStrengthSets)
        assertEquals(mapOf(MovementFamily.PRESS to 2), summary.familySets)
        assertEquals(
            mapOf(Movement.HORIZONTAL_PRESS to 2, Movement.VERTICAL_PRESS to 2),
            summary.movementSets,
        )
    }

    @Test
    fun `tracks family-only classifications in familySets and unspecifiedFamilySets`() {
        val pressFamilyOnly = ExerciseMovementClassification(
            primary = MovementSelection.FamilyOnly(MovementFamily.PRESS),
        )
        val sets = List(3) { MovementSetSample(ExerciseType.REPS, pressFamilyOnly) }

        val summary = calculateMovementInvolvement(sets, MovementAggregationMode.PRIMARY_ONLY)
        assertEquals(3, summary.totalStrengthSets)
        assertEquals(mapOf(MovementFamily.PRESS to 3), summary.familySets)
        assertEquals(mapOf(MovementFamily.PRESS to 3), summary.unspecifiedFamilySets)
        assertEquals(emptyMap<Movement, Int>(), summary.movementSets)
    }

    @Test
    fun `counts unclassified strength sets in unclassifiedSets and totalStrengthSets`() {
        val sets = listOf(
            MovementSetSample(ExerciseType.REPS, ExerciseMovementClassification.UNCLASSIFIED),
            MovementSetSample(ExerciseType.DURATION, ExerciseMovementClassification.UNCLASSIFIED),
        )

        val summary = calculateMovementInvolvement(sets, MovementAggregationMode.PRIMARY_ONLY)
        assertEquals(2, summary.totalStrengthSets)
        assertEquals(2, summary.unclassifiedSets)
        assertEquals(emptyMap<MovementFamily, Int>(), summary.familySets)
        assertEquals(emptyMap<Movement, Int>(), summary.movementSets)
    }

    @Test
    fun `excludes Distance exercises from strength movement set counts`() {
        val running = ExerciseMovementClassification(
            primary = MovementSelection.Specific(Movement.RUNNING),
        )
        val plank = ExerciseMovementClassification(
            primary = MovementSelection.Specific(Movement.ANTI_EXTENSION),
        )
        val sets = listOf(
            MovementSetSample(ExerciseType.DISTANCE, running),
            MovementSetSample(ExerciseType.DISTANCE, ExerciseMovementClassification.UNCLASSIFIED),
            MovementSetSample(ExerciseType.DURATION, plank),
        )

        val summary = calculateMovementInvolvement(
            sets,
            MovementAggregationMode.PRIMARY_AND_ADDITIONAL,
        )
        assertEquals(1, summary.totalStrengthSets)
        assertEquals(0, summary.unclassifiedSets)
        assertEquals(mapOf(MovementFamily.TRUNK to 1), summary.familySets)
        assertEquals(mapOf(Movement.ANTI_EXTENSION to 1), summary.movementSets)
    }
}
