package com.delaynore.fitty.ui.workout

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.domain.SetTimer
import com.delaynore.fitty.domain.adjustSessionDurationTarget
import com.delaynore.fitty.domain.formatExerciseNotificationText
import com.delaynore.fitty.domain.formatRestNotificationText
import com.delaynore.fitty.domain.formatTimerNotificationTitle
import com.delaynore.fitty.domain.shouldDiscardAccidentalStop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetTimerTest {
    private val timer = SetTimer("timer", 1, 2, "plank", 1, 1000, null)

    @Test
    fun elapsedTimeStaysNonNegativeAndFreezesOnStop() {
        assertEquals(0L, timer.elapsedMillis(999))
        assertEquals(499L, timer.elapsedMillis(1499))
        assertEquals(499L, timer.copy(stoppedAtMillis = 1499).elapsedMillis(3000))
    }

    @Test
    fun timerOnlyMatchesItsOriginalDurationExercise() {
        val plank = WorkoutExercise(2, "Планка", emptyList(), catalogExerciseId = "plank", type = ExerciseType.DURATION)
        assertTrue(timer.matches(plank))
        assertFalse(timer.matches(plank.copy(id = 3)))
        assertFalse(timer.matches(plank.copy(catalogExerciseId = "other")))
        assertFalse(timer.matches(plank.copy(type = ExerciseType.REPS)))
    }

    @Test
    fun readoutCountsDownToZeroThenOvertimeAndCountsUpWithoutTarget() {
        val targeted = SetTimer("t", 1, 2, "plank", 1, startedAtMillis = 1_000L, goalAtMillis = 31_000L)
        val mid = targeted.readout(11_000L)
        assertEquals("0:20", mid.displayText)
        assertFalse(mid.isOvertime)
        assertEquals(10, mid.elapsedSeconds)

        val exact = targeted.readout(31_000L)
        assertEquals("0:00", exact.displayText)
        assertTrue(exact.isOvertime)

        val overtime = targeted.readout(36_500L)
        assertEquals("+0:05", overtime.displayText)
        assertTrue(overtime.isOvertime)
        assertEquals(35, overtime.elapsedSeconds)

        val noTarget = SetTimer("u", 1, 2, "plank", 1, startedAtMillis = 1_000L, goalAtMillis = null)
        val countUp = noTarget.readout(14_200L)
        assertEquals("0:13", countUp.displayText)
        assertFalse(countUp.isOvertime)
    }

    @Test
    fun sessionDurationTargetStepsByFiveAndTransitionsWithNoTarget() {
        assertEquals(15, adjustSessionDurationTarget(null, +1))
        assertNull(adjustSessionDurationTarget(null, -1))
        assertEquals(20, adjustSessionDurationTarget(15, +1))
        assertEquals(5, adjustSessionDurationTarget(10, -1))
        assertNull(adjustSessionDurationTarget(5, -1))
    }

    @Test
    fun accidentalStopBeforeOneSecondIsDiscarded() {
        assertTrue(shouldDiscardAccidentalStop(0L))
        assertTrue(shouldDiscardAccidentalStop(999L))
        assertFalse(shouldDiscardAccidentalStop(1_000L))
    }

    @Test
    fun notificationTitleTruncatesOnlyExerciseNameAndPreservesSetSuffix() {
        assertEquals(
            "Планка · подход 2 из 3",
            formatTimerNotificationTitle("Планка", setNumber = 2, totalSets = 3),
        )
        val longName = "Боковая планка с подъёмом ноги на локте в упоре лёжа"
        val formatted = formatTimerNotificationTitle(longName, setNumber = 2, totalSets = 4, maxChars = 36)
        assertTrue(formatted.endsWith("… · подход 2 из 4"))
        assertTrue(formatted.length <= 36)

        val overtimeReadout = SetTimer("t", 1, 2, "plank", 1, 0L, 30_000L).readout(35_000L)
        assertEquals("Цель ✓ · +0:05", formatExerciseNotificationText(overtimeReadout))
        assertEquals("Отдых · 1:30", formatRestNotificationText(90))
    }
}
