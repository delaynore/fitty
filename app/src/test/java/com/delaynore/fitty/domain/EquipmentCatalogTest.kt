package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EquipmentCatalogTest {

    @Test
    fun `system equipment catalog defines 16 unique kinds across 5 groups`() {
        val allKinds = EquipmentKind.entries
        assertEquals(16, allKinds.size)
        assertEquals(16, allKinds.map { it.id }.toSet().size)

        val byGroup = allKinds.groupBy { it.group }
        assertEquals(
            setOf(
                EquipmentKind.BARBELL,
                EquipmentKind.DUMBBELLS,
                EquipmentKind.KETTLEBELL,
                EquipmentKind.PLATES,
            ),
            byGroup[EquipmentGroup.FREE_WEIGHTS]?.toSet(),
        )
        assertEquals(
            setOf(
                EquipmentKind.MACHINE,
                EquipmentKind.CABLE,
                EquipmentKind.SMITH_MACHINE,
                EquipmentKind.GRAVITRON,
            ),
            byGroup[EquipmentGroup.MACHINES]?.toSet(),
        )
        assertEquals(
            setOf(
                EquipmentKind.BENCH,
                EquipmentKind.RACK,
                EquipmentKind.PULL_UP_BAR,
                EquipmentKind.DIP_BARS,
            ),
            byGroup[EquipmentGroup.SUPPORTS]?.toSet(),
        )
        assertEquals(
            setOf(EquipmentKind.BAND),
            byGroup[EquipmentGroup.ELASTIC_RESISTANCE]?.toSet(),
        )
        assertEquals(
            setOf(
                EquipmentKind.WEIGHT_BELT,
                EquipmentKind.LIFTING_BELT,
                EquipmentKind.STRAPS,
            ),
            byGroup[EquipmentGroup.ACCESSORIES]?.toSet(),
        )
    }

    @Test
    fun `primary equipment forbids EquipmentFree for WeightAndReps and allows it for other types`() {
        assertFalse(isPrimaryEquipmentAllowed(ExerciseType.WEIGHT_AND_REPS, PrimaryEquipment.EquipmentFree))
        assertTrue(isPrimaryEquipmentAllowed(ExerciseType.REPS, PrimaryEquipment.EquipmentFree))
        assertTrue(isPrimaryEquipmentAllowed(ExerciseType.DURATION, PrimaryEquipment.EquipmentFree))
        assertTrue(isPrimaryEquipmentAllowed(ExerciseType.DISTANCE, PrimaryEquipment.EquipmentFree))

        for (type in ExerciseType.entries) {
            assertTrue(isPrimaryEquipmentAllowed(type, PrimaryEquipment.Unspecified))
            assertTrue(isPrimaryEquipmentAllowed(type, PrimaryEquipment.Specific(EquipmentKind.BARBELL)))
        }
    }

    @Test
    fun `additional equipment distinguishes required and optional items in availability checks`() {
        val benchPressPrimary = PrimaryEquipment.Specific(EquipmentKind.BARBELL)
        val benchPressAdditional = setOf(
            AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
            AdditionalEquipment(EquipmentKind.RACK, EquipmentRequirement.REQUIRED),
            AdditionalEquipment(EquipmentKind.LIFTING_BELT, EquipmentRequirement.OPTIONAL),
        )

        assertTrue(
            isEquipmentAvailable(
                primary = benchPressPrimary,
                additional = benchPressAdditional,
                availableEquipment = setOf(EquipmentKind.BARBELL, EquipmentKind.BENCH, EquipmentKind.RACK),
            ),
        )
        assertFalse(
            isEquipmentAvailable(
                primary = benchPressPrimary,
                additional = benchPressAdditional,
                availableEquipment = setOf(EquipmentKind.BARBELL, EquipmentKind.BENCH),
            ),
        )
        assertFalse(
            isEquipmentAvailable(
                primary = benchPressPrimary,
                additional = benchPressAdditional,
                availableEquipment = setOf(EquipmentKind.BENCH, EquipmentKind.RACK),
            ),
        )
    }

    @Test
    fun `EquipmentFree always passes availability filter while Unspecified never does`() {
        assertTrue(
            isEquipmentAvailable(
                primary = PrimaryEquipment.EquipmentFree,
                additional = emptySet(),
                availableEquipment = emptySet(),
            ),
        )
        assertFalse(
            isEquipmentAvailable(
                primary = PrimaryEquipment.Unspecified,
                additional = emptySet(),
                availableEquipment = EquipmentKind.entries.toSet(),
            ),
        )
    }

    @Test
    fun `excludePrimaryFromAdditional removes matching equipment and clears all for EquipmentFree`() {
        val additional = setOf(
            AdditionalEquipment(EquipmentKind.BARBELL, EquipmentRequirement.REQUIRED),
            AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
            AdditionalEquipment(EquipmentKind.LIFTING_BELT, EquipmentRequirement.OPTIONAL),
        )

        assertEquals(
            setOf(
                AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                AdditionalEquipment(EquipmentKind.LIFTING_BELT, EquipmentRequirement.OPTIONAL),
            ),
            excludePrimaryFromAdditional(PrimaryEquipment.Specific(EquipmentKind.BARBELL), additional),
        )
        assertEquals(
            additional,
            excludePrimaryFromAdditional(PrimaryEquipment.Unspecified, additional),
        )
        assertEquals(
            emptySet<AdditionalEquipment>(),
            excludePrimaryFromAdditional(PrimaryEquipment.EquipmentFree, additional),
        )
    }
}
