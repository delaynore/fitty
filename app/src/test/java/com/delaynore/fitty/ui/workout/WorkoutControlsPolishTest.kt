package com.delaynore.fitty.ui.workout

import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.SetTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutControlsPolishTest {

    @Test
    fun setTableActionColumnAlwaysFitsCircularRestGuardRing() {
        val baseline = setTableMetricsFor(isSingleMeasureTable = false, compactScreen = false)
        assertEquals(44.dp, baseline.confirmButtonSize)
        for (singleMeasure in listOf(false, true)) {
            for (compact in listOf(false, true)) {
                val metrics = setTableMetricsFor(singleMeasure, compact)
                assertEquals(
                    "Table metrics must be unified across exercise types and screen widths",
                    baseline,
                    metrics,
                )
                assertEquals(
                    "actionColWidth must match SetConfirmButton outer ring diameter (buttonSize + 8.dp)",
                    metrics.confirmButtonSize + 8.dp,
                    metrics.actionColWidth,
                )
            }
        }
    }

    @Test
    fun durationDialWithoutGoalStartsAtZeroAndFillsSmoothlyFromFirstSecond() {
        val timer = SetTimer(
            token = "t1",
            workoutId = 1L,
            exerciseId = 2L,
            catalogExerciseId = "side_plank",
            position = 1,
            startedAtMillis = 10_000L,
            goalAtMillis = null,
        )

        val atStart = durationDialSweepDegrees(isRunning = true, hasGoal = false, readout = timer.readout(10_000L))
        val atOneSec = durationDialSweepDegrees(isRunning = true, hasGoal = false, readout = timer.readout(11_000L))
        val atFifteenSec = durationDialSweepDegrees(isRunning = true, hasGoal = false, readout = timer.readout(25_000L))

        assertEquals(0f, atStart, 0.01f)
        assertEquals(6f, atOneSec, 0.01f)
        assertEquals(90f, atFifteenSec, 0.01f)
        assertTrue(atOneSec > atStart)
        assertTrue(atFifteenSec > atOneSec)
    }

    @Test
    fun durationDialWithGoalDrainsSmoothlyAllTheWayToZeroBeforeOvertime() {
        val timer = SetTimer(
            token = "t2",
            workoutId = 1L,
            exerciseId = 2L,
            catalogExerciseId = "side_plank",
            position = 1,
            startedAtMillis = 10_000L,
            goalAtMillis = 70_000L,
        )

        val atStart = durationDialSweepDegrees(isRunning = true, hasGoal = true, readout = timer.readout(10_000L))
        val atHalfSecondLeft = durationDialSweepDegrees(isRunning = true, hasGoal = true, readout = timer.readout(69_500L))
        val atTenthSecondLeft = durationDialSweepDegrees(isRunning = true, hasGoal = true, readout = timer.readout(69_900L))
        val inOvertime = durationDialSweepDegrees(isRunning = true, hasGoal = true, readout = timer.readout(71_000L))

        assertEquals(360f, atStart, 0.01f)
        assertEquals(3f, atHalfSecondLeft, 0.05f)
        assertEquals(0.6f, atTenthSecondLeft, 0.05f)
        assertTrue(atTenthSecondLeft < atHalfSecondLeft)
        assertEquals(360f, inOvertime, 0.01f)
    }

    @Test
    fun nextTimerSecondTickAlignsToSecondBoundaries() {
        val countUp = SetTimer(
            token = "t3",
            workoutId = 1L,
            exerciseId = 2L,
            catalogExerciseId = "side_plank",
            position = 1,
            startedAtMillis = 10_000L,
            goalAtMillis = null,
        )
        assertEquals(1_000L, millisUntilNextTimerSecondTick(countUp, 10_000L))
        assertEquals(650L, millisUntilNextTimerSecondTick(countUp, 10_350L))

        val countdown = countUp.copy(goalAtMillis = 40_000L)
        assertEquals(1_000L, millisUntilNextTimerSecondTick(countdown, 10_000L))
        assertEquals(250L, millisUntilNextTimerSecondTick(countdown, 39_750L))
        assertEquals(1_000L, millisUntilNextTimerSecondTick(countdown, 40_000L))
        assertEquals(400L, millisUntilNextTimerSecondTick(countdown, 40_600L))
    }
}
