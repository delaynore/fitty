package com.delaynore.fitty.ui.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MuscleMapViewportTest {
    @Test
    fun pickSession_afterDispose_doesNotTouchNativeResolverOrCallback() {
        var resolverCalls = 0
        val picked = mutableListOf<String>()
        val session = MuscleMapPickSession(
            resolveNodeName = {
                resolverCalls++
                "CHEST"
            },
            onNodePicked = { picked += it },
        )

        assertFalse(session.isDisposed)
        session.dispose()
        assertTrue(session.isDisposed)

        session.handlePickResult(renderable = 42)

        assertEquals(0, resolverCalls)
        assertTrue(picked.isEmpty())
    }

    @Test
    fun pickSession_zeroRenderable_isIgnoredWithoutCallingResolver() {
        var resolverCalls = 0
        val picked = mutableListOf<String>()
        val session = MuscleMapPickSession(
            resolveNodeName = {
                resolverCalls++
                "CHEST"
            },
            onNodePicked = { picked += it },
        )

        session.handlePickResult(renderable = 0)

        assertEquals(0, resolverCalls)
        assertTrue(picked.isEmpty())
    }

    @Test
    fun pickSession_activeValidRenderable_dispatchesResolvedNodeName() {
        val picked = mutableListOf<String>()
        val session = MuscleMapPickSession(
            resolveNodeName = { renderable -> if (renderable == 7) "CHEST" else null },
            onNodePicked = { picked += it },
        )

        session.handlePickResult(renderable = 7)

        assertEquals(listOf("CHEST"), picked)
    }
}
