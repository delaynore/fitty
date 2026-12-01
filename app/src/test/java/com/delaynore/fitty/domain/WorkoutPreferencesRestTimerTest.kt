package com.delaynore.fitty.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutPreferencesRestTimerTest {
    @Test
    fun defaultsUseTwoMinutesAndAutoStartEnabled() {
        val defaults = WorkoutPreferences()

        assertEquals(120, defaults.restDefaultSeconds)
        assertTrue(defaults.restAutoStart)
        assertEquals(listOf(60, 90, 120, 180), WorkoutPreferences.REST_PRESET_SECONDS)
    }

    @Test
    fun normalizeClampsToBoundsAndSnapsToFifteenSecondStep() {
        assertEquals(15, WorkoutPreferences.normalizeRestSeconds(-30))
        assertEquals(15, WorkoutPreferences.normalizeRestSeconds(0))
        assertEquals(15, WorkoutPreferences.normalizeRestSeconds(14))
        assertEquals(15, WorkoutPreferences.normalizeRestSeconds(15))
        assertEquals(15, WorkoutPreferences.normalizeRestSeconds(22))
        assertEquals(30, WorkoutPreferences.normalizeRestSeconds(23))
        assertEquals(120, WorkoutPreferences.normalizeRestSeconds(120))
        assertEquals(600, WorkoutPreferences.normalizeRestSeconds(600))
        assertEquals(600, WorkoutPreferences.normalizeRestSeconds(615))
        assertEquals(600, WorkoutPreferences.normalizeRestSeconds(999))
    }

    @Test
    fun stepMovesByFifteenSecondsAndClampsAtBounds() {
        assertEquals(105, WorkoutPreferences.stepRestSeconds(120, deltaSteps = -1))
        assertEquals(135, WorkoutPreferences.stepRestSeconds(120, deltaSteps = 1))
        assertEquals(15, WorkoutPreferences.stepRestSeconds(15, deltaSteps = -1))
        assertEquals(600, WorkoutPreferences.stepRestSeconds(600, deltaSteps = 1))
        assertEquals(15, WorkoutPreferences.stepRestSeconds(30, deltaSteps = -5))
        assertEquals(600, WorkoutPreferences.stepRestSeconds(585, deltaSteps = 5))
    }

    @Test
    fun boundaryChecksDisableControlsAtMinAndMax() {
        assertFalse(WorkoutPreferences.canDecrementRestSeconds(15))
        assertTrue(WorkoutPreferences.canIncrementRestSeconds(15))

        assertTrue(WorkoutPreferences.canDecrementRestSeconds(120))
        assertTrue(WorkoutPreferences.canIncrementRestSeconds(120))

        assertTrue(WorkoutPreferences.canDecrementRestSeconds(600))
        assertFalse(WorkoutPreferences.canIncrementRestSeconds(600))
    }

    @Test
    fun formatRestDurationRendersMinutesAndPaddedSeconds() {
        assertEquals("0:15", WorkoutPreferences.formatRestDuration(15))
        assertEquals("1:00", WorkoutPreferences.formatRestDuration(60))
        assertEquals("1:30", WorkoutPreferences.formatRestDuration(90))
        assertEquals("2:00", WorkoutPreferences.formatRestDuration(120))
        assertEquals("3:00", WorkoutPreferences.formatRestDuration(180))
        assertEquals("10:00", WorkoutPreferences.formatRestDuration(600))
    }
}
