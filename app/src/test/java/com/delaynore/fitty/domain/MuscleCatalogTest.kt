package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.MuscleGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MuscleCatalogTest {

    @Test
    fun `catalog exposes 9 body regions as anatomical roots`() {
        assertEquals(
            listOf(
                MuscleId.CHEST,
                MuscleId.SHOULDERS,
                MuscleId.BACK,
                MuscleId.ARMS,
                MuscleId.ABS,
                MuscleId.GLUTES,
                MuscleId.THIGH,
                MuscleId.LOWER_LEG,
                MuscleId.NECK,
            ),
            MuscleCatalog.regions.map(MuscleNode::id),
        )
        assertTrue(MuscleCatalog.regions.all { it.isAnatomical && it.parentId == null })
    }

    @Test
    fun `anatomical tree has valid parent links, no cycles, and expected nesting`() {
        val anatomicalNodes = MuscleCatalog.allNodes.filter(MuscleNode::isAnatomical)
        assertEquals(anatomicalNodes.size, anatomicalNodes.map(MuscleNode::id).distinct().size)

        anatomicalNodes.forEach { node ->
            val ancestors = MuscleCatalog.ancestorsOf(node.id)
            assertFalse(node.id in ancestors.map(MuscleNode::id))
            if (node.parentId == null) {
                assertEquals(MuscleNodeKind.REGION, node.kind)
                assertTrue(ancestors.isEmpty())
            } else {
                assertEquals(node.parentId, ancestors.first().id)
                assertEquals(MuscleNodeKind.REGION, ancestors.last().kind)
            }
        }

        assertEquals(
            listOf(MuscleId.DELTOID, MuscleId.SHOULDERS),
            MuscleCatalog.ancestorsOf(MuscleId.DELTOID_POSTERIOR).map(MuscleNode::id),
        )
        assertEquals(
            listOf(MuscleId.QUADRICEPS, MuscleId.THIGH),
            MuscleCatalog.ancestorsOf(MuscleId.RECTUS_FEMORIS).map(MuscleNode::id),
        )
        assertEquals(
            listOf(MuscleId.TRAPEZIUS, MuscleId.BACK),
            MuscleCatalog.ancestorsOf(MuscleId.TRAPEZIUS_UPPER).map(MuscleNode::id),
        )
        assertEquals(
            listOf(MuscleId.BACK),
            MuscleCatalog.ancestorsOf(MuscleId.LOWER_BACK).map(MuscleNode::id),
        )
        assertTrue(MuscleId.ERECTOR_SPINAE in MuscleCatalog.node(MuscleId.LOWER_BACK).relatedNodeIds)
        assertTrue(MuscleId.LOWER_BACK in MuscleCatalog.node(MuscleId.ERECTOR_SPINAE).relatedNodeIds)
        assertTrue(MuscleCatalog.childrenOf(MuscleId.RECTUS_ABDOMINIS).isEmpty())
    }

    @Test
    fun `functional groups list contains all 11 groups without duplicating shared anatomical nodes`() {
        val functionalIds = MuscleCatalog.functionalGroups.map(MuscleNode::id)
        assertEquals(
            listOf(
                MuscleId.CORE,
                MuscleId.HIP_FLEXORS,
                MuscleId.HIP_EXTENSORS,
                MuscleId.HIP_ADDUCTORS,
                MuscleId.HIP_ABDUCTORS,
                MuscleId.ELBOW_FLEXORS,
                MuscleId.ELBOW_EXTENSORS,
                MuscleId.ROTATOR_CUFF,
                MuscleId.NECK_FLEXORS,
                MuscleId.NECK_EXTENSORS,
                MuscleId.NECK_LATERAL_FLEXORS,
            ),
            functionalIds,
        )
        assertEquals(functionalIds.size, functionalIds.distinct().size)

        // Shared nodes exist once in allNodes with both anatomical and functional flags
        val sharedIds = setOf(
            MuscleId.ROTATOR_CUFF,
            MuscleId.HIP_ADDUCTORS,
            MuscleId.NECK_FLEXORS,
            MuscleId.NECK_EXTENSORS,
            MuscleId.NECK_LATERAL_FLEXORS,
        )
        sharedIds.forEach { id ->
            assertEquals(1, MuscleCatalog.allNodes.count { it.id == id })
            val node = MuscleCatalog.node(id)
            assertTrue(node.isAnatomical)
            assertTrue(node.isFunctionalGroup)
            assertTrue(node.parentId != null)
        }

        // Pure functional groups are not placed inside the anatomical tree
        val pureFunctionalIds = functionalIds.toSet() - sharedIds
        pureFunctionalIds.forEach { id ->
            val node = MuscleCatalog.node(id)
            assertFalse(node.isAnatomical)
            assertTrue(node.isFunctionalGroup)
            assertNull(node.parentId)
            assertTrue(MuscleCatalog.ancestorsOf(id).isEmpty())
            assertTrue(MuscleCatalog.descendantsOf(id).isEmpty())
        }
    }

    @Test
    fun `chest accents expose upper, middle, and lower separately from anatomical tree`() {
        assertEquals(
            listOf(ChestAccent.UPPER, ChestAccent.MIDDLE, ChestAccent.LOWER),
            MuscleCatalog.chestAccents,
        )
        assertTrue(MuscleCatalog.isInChestSubtree(MuscleId.CHEST))
        assertTrue(MuscleCatalog.isInChestSubtree(MuscleId.PECTORALIS_MAJOR))
        assertTrue(MuscleCatalog.isInChestSubtree(MuscleId.PECTORALIS_MAJOR_CLAVICULAR))
        assertFalse(MuscleCatalog.isInChestSubtree(MuscleId.DELTOID_ANTERIOR))
        assertFalse(MuscleCatalog.isInChestSubtree(MuscleId.CORE))
    }

    @Test
    fun `search finds muscles and chest accents by habitual names and anatomical synonyms`() {
        assertTrue(MuscleId.DELTOID_ANTERIOR in MuscleCatalog.searchNodes("передняя дельта").map(MuscleNode::id))
        assertTrue(MuscleId.BICEPS in MuscleCatalog.searchNodes("бицепс").map(MuscleNode::id))
        assertTrue(MuscleId.HAMSTRINGS in MuscleCatalog.searchNodes("бицепс бедра").map(MuscleNode::id))
        assertTrue(MuscleId.BICEPS_FEMORIS in MuscleCatalog.searchNodes("бицепс бедра").map(MuscleNode::id))
        assertTrue(MuscleId.LATISSIMUS_DORSI in MuscleCatalog.searchNodes("широчайшие").map(MuscleNode::id))
        assertTrue(MuscleId.BRACHIALIS in MuscleCatalog.searchNodes("брахиалис").map(MuscleNode::id))
        assertTrue(MuscleId.PECTORALIS_MAJOR_CLAVICULAR in MuscleCatalog.searchNodes("верх груди").map(MuscleNode::id))

        assertEquals(listOf(ChestAccent.UPPER), MuscleCatalog.searchChestAccents("верх груди"))
        assertEquals(listOf(ChestAccent.MIDDLE), MuscleCatalog.searchChestAccents("середина груди"))
        assertEquals(listOf(ChestAccent.LOWER), MuscleCatalog.searchChestAccents("низ груди"))
    }

    @Test
    fun `every legacy MuscleGroup maps uniquely to the exact node preserving precision`() {
        val expected = mapOf(
            MuscleGroup.ABS to MuscleId.ABS,
            MuscleGroup.BACK to MuscleId.BACK,
            MuscleGroup.BICEPS to MuscleId.BICEPS,
            MuscleGroup.CALVES to MuscleId.CALVES,
            MuscleGroup.CHEST to MuscleId.CHEST,
            MuscleGroup.FOREARMS to MuscleId.FOREARMS,
            MuscleGroup.GLUTES to MuscleId.GLUTES,
            MuscleGroup.HAMSTRINGS to MuscleId.HAMSTRINGS,
            MuscleGroup.HIP_FLEXORS to MuscleId.HIP_FLEXORS,
            MuscleGroup.LOWER_BACK to MuscleId.LOWER_BACK,
            MuscleGroup.QUADRICEPS to MuscleId.QUADRICEPS,
            MuscleGroup.SHOULDERS to MuscleId.SHOULDERS,
            MuscleGroup.TRICEPS to MuscleId.TRICEPS,
            MuscleGroup.UPPER_TRAPS to MuscleId.TRAPEZIUS_UPPER,
        )

        assertEquals(MuscleGroup.entries.size, expected.size)
        val mappedIds = MuscleGroup.entries.map { legacy ->
            val actual = MuscleCatalog.fromLegacy(legacy)
            assertEquals("Legacy mapping mismatch for $legacy", expected.getValue(legacy), actual)
            actual
        }
        assertEquals(mappedIds.size, mappedIds.distinct().size)
    }
}
