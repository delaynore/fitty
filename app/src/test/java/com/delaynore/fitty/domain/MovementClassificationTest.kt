package com.delaynore.fitty.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementClassificationTest {

    @Test
    fun `unclassified exercise has no primary or additional movements`() {
        val classification = ExerciseMovementClassification.UNCLASSIFIED
        assertNull(classification.primary)
        assertTrue(classification.additional.isEmpty())
        assertTrue(classification.isUnclassified)
    }

    @Test
    fun `exercise can specify family-only or specific primary movement with optional additional movements`() {
        val familyOnly = ExerciseMovementClassification(
            primary = MovementSelection.FamilyOnly(MovementFamily.PRESS),
        )
        assertFalse(familyOnly.isUnclassified)
        assertEquals(MovementFamily.PRESS, familyOnly.primary?.family)

        val thruster = ExerciseMovementClassification(
            primary = MovementSelection.Specific(Movement.SQUAT),
            additional = setOf(MovementSelection.Specific(Movement.VERTICAL_PRESS)),
        )
        assertEquals(MovementSelection.Specific(Movement.SQUAT), thruster.primary)
        assertEquals(setOf(MovementSelection.Specific(Movement.VERTICAL_PRESS)), thruster.additional)
    }

    @Test
    fun `additional movements without primary movement are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            ExerciseMovementClassification(
                primary = null,
                additional = setOf(MovementSelection.Specific(Movement.VERTICAL_PRESS)),
            )
        }
    }

    @Test
    fun `normalized drops additional movements when primary is null and deduplicates primary`() {
        val dropped = ExerciseMovementClassification.normalized(
            primary = null,
            additional = setOf(MovementSelection.Specific(Movement.JUMP)),
        )
        assertEquals(ExerciseMovementClassification.UNCLASSIFIED, dropped)

        val deduplicated = ExerciseMovementClassification.normalized(
            primary = MovementSelection.Specific(Movement.BURPEE),
            additional = setOf(
                MovementSelection.Specific(Movement.BURPEE),
                MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
                MovementSelection.Specific(Movement.JUMP),
            ),
        )
        assertEquals(MovementSelection.Specific(Movement.BURPEE), deduplicated.primary)
        assertEquals(
            setOf(
                MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
                MovementSelection.Specific(Movement.JUMP),
            ),
            deduplicated.additional,
        )
    }
}
