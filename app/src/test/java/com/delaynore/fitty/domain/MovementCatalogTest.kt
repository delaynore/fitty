package com.delaynore.fitty.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementCatalogTest {

    @Test
    fun `catalog defines all 11 movement families and every family has concrete movements`() {
        assertEquals(11, MovementFamily.entries.size)

        MovementFamily.entries.forEach { family ->
            val movements = MovementCatalog.movementsFor(family)
            assertTrue("Expected at least one movement in $family", movements.isNotEmpty())
            assertTrue(movements.all { it.family == family })
        }
    }

    @Test
    fun `every isolated movement specifies a joint or region and non-isolated movements do not`() {
        val isolated = MovementCatalog.movementsFor(MovementFamily.ISOLATION)
        assertEquals(IsolationJoint.entries.toSet(), isolated.mapNotNull { it.isolationJoint }.toSet())
        isolated.forEach { movement ->
            assertNotNull("Expected isolationJoint for $movement", movement.isolationJoint)
        }

        Movement.entries
            .filter { it.family != MovementFamily.ISOLATION }
            .forEach { movement ->
                assertNull("Expected no isolationJoint for $movement", movement.isolationJoint)
            }
    }
}
