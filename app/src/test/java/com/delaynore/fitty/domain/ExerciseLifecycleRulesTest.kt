package com.delaynore.fitty.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseLifecycleRulesTest {
    @Test
    fun `built-in exercise or variant can only be archived`() {
        assertEquals(
            ExerciseRemovalAction.ARCHIVE,
            resolveExerciseRemovalAction(isBuiltIn = true, usedInHistory = false),
        )
        assertEquals(
            ExerciseRemovalAction.ARCHIVE,
            resolveExerciseRemovalAction(isBuiltIn = true, usedInHistory = true),
        )
    }

    @Test
    fun `custom exercise or variant without history can be permanently deleted`() {
        assertEquals(
            ExerciseRemovalAction.DELETE,
            resolveExerciseRemovalAction(isBuiltIn = false, usedInHistory = false),
        )
    }

    @Test
    fun `custom exercise or variant with history can only be archived`() {
        assertEquals(
            ExerciseRemovalAction.ARCHIVE,
            resolveExerciseRemovalAction(isBuiltIn = false, usedInHistory = true),
        )
    }

    @Test
    fun `program usage blocks removal while active workout alone does not`() {
        assertTrue(isRemovalBlockedByUsage(usedInPrograms = true))
        assertFalse(isRemovalBlockedByUsage(usedInPrograms = false))
    }
}
