package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Test

class LightWeekCalculationTest {

    @Test
    fun `progression disabled returns heavy target unchanged across all rules`() {
        val goal = ExerciseGoal.Repetitions(8, 12)
        LightWeekRule.entries.forEach { rule ->
            val result = calculateLightTarget(
                type = ExerciseType.WEIGHT_AND_REPS,
                heavySets = 4,
                heavyGoal = goal,
                rule = rule,
                progressionEnabled = false,
            )
            assertEquals(
                LightTargetResult.Computed(sets = 4, goal = goal, hint = null),
                result,
            )
        }
    }

    @Test
    fun `manual rule copies heavy target unchanged`() {
        val cases = listOf(
            Triple(ExerciseType.WEIGHT_AND_REPS, 4, ExerciseGoal.Repetitions(8, 12)),
            Triple(ExerciseType.REPS, 3, ExerciseGoal.Repetitions(10)),
            Triple(ExerciseType.DURATION, 3, ExerciseGoal.Duration(60)),
            Triple(ExerciseType.DISTANCE, 2, ExerciseGoal.Distance(1000.0)),
        )
        cases.forEach { (type, sets, goal) ->
            val result = calculateLightTarget(
                type = type,
                heavySets = sets,
                heavyGoal = goal,
                rule = LightWeekRule.MANUAL,
                progressionEnabled = true,
            )
            assertEquals(
                LightTargetResult.Computed(sets = sets, goal = goal, hint = null),
                result,
            )
        }
    }

    @Test
    fun `fewer sets subtracts one set for two or more, keeps one with hint, and leaves null empty`() {
        val goal = ExerciseGoal.Repetitions(8, 12)
        assertEquals(
            LightTargetResult.Computed(sets = 3, goal = goal, hint = null),
            calculateLightTarget(
                type = ExerciseType.WEIGHT_AND_REPS,
                heavySets = 4,
                heavyGoal = goal,
                rule = LightWeekRule.FEWER_SETS,
                progressionEnabled = true,
            ),
        )
        assertEquals(
            LightTargetResult.Computed(sets = 1, goal = goal, hint = null),
            calculateLightTarget(
                type = ExerciseType.WEIGHT_AND_REPS,
                heavySets = 2,
                heavyGoal = goal,
                rule = LightWeekRule.FEWER_SETS,
                progressionEnabled = true,
            ),
        )
        assertEquals(
            LightTargetResult.Computed(sets = 1, goal = goal, hint = LightWeekHint.EASIER_BY_FEEL),
            calculateLightTarget(
                type = ExerciseType.WEIGHT_AND_REPS,
                heavySets = 1,
                heavyGoal = goal,
                rule = LightWeekRule.FEWER_SETS,
                progressionEnabled = true,
            ),
        )
        assertEquals(
            LightTargetResult.Computed(sets = null, goal = goal, hint = null),
            calculateLightTarget(
                type = ExerciseType.WEIGHT_AND_REPS,
                heavySets = null,
                heavyGoal = goal,
                rule = LightWeekRule.FEWER_SETS,
                progressionEnabled = true,
            ),
        )
    }

    @Test
    fun `easier sets for weight and reps subtracts two when min is at least five and hints for four or less`() {
        val cases = listOf(
            ExerciseGoal.Repetitions(8, 12) to LightTargetResult.Computed(3, ExerciseGoal.Repetitions(6, 10), null),
            ExerciseGoal.Repetitions(5) to LightTargetResult.Computed(3, ExerciseGoal.Repetitions(3), null),
            ExerciseGoal.Repetitions(4) to LightTargetResult.Computed(3, ExerciseGoal.Repetitions(4), LightWeekHint.LOWER_WEIGHT_BY_FEEL),
            ExerciseGoal.Repetitions(1, 3) to LightTargetResult.Computed(3, ExerciseGoal.Repetitions(1, 3), LightWeekHint.LOWER_WEIGHT_BY_FEEL),
        )
        cases.forEach { (heavyGoal, expected) ->
            assertEquals(
                expected,
                calculateLightTarget(
                    type = ExerciseType.WEIGHT_AND_REPS,
                    heavySets = 3,
                    heavyGoal = heavyGoal,
                    rule = LightWeekRule.EASIER_SETS,
                    progressionEnabled = true,
                ),
            )
        }
    }

    @Test
    fun `easier sets for reps subtracts two at five or more, one at two to four, and hints at one`() {
        val cases = listOf(
            ExerciseGoal.Repetitions(8, 12) to LightTargetResult.Computed(3, ExerciseGoal.Repetitions(6, 10), null),
            ExerciseGoal.Repetitions(5) to LightTargetResult.Computed(3, ExerciseGoal.Repetitions(3), null),
            ExerciseGoal.Repetitions(4) to LightTargetResult.Computed(3, ExerciseGoal.Repetitions(3), null),
            ExerciseGoal.Repetitions(2, 4) to LightTargetResult.Computed(3, ExerciseGoal.Repetitions(1, 3), null),
            ExerciseGoal.Repetitions(1, 3) to LightTargetResult.Computed(3, ExerciseGoal.Repetitions(1, 3), LightWeekHint.EASIER_BY_FEEL),
            ExerciseGoal.Repetitions(1) to LightTargetResult.Computed(3, ExerciseGoal.Repetitions(1), LightWeekHint.EASIER_BY_FEEL),
        )
        cases.forEach { (heavyGoal, expected) ->
            assertEquals(
                expected,
                calculateLightTarget(
                    type = ExerciseType.REPS,
                    heavySets = 3,
                    heavyGoal = heavyGoal,
                    rule = LightWeekRule.EASIER_SETS,
                    progressionEnabled = true,
                ),
            )
        }
    }

    @Test
    fun `easier sets for duration rounds eighty percent to nearest five seconds with cap and floor`() {
        val cases = listOf(
            60 to LightTargetResult.Computed(3, ExerciseGoal.Duration(50), null),
            45 to LightTargetResult.Computed(3, ExerciseGoal.Duration(35), null),
            40 to LightTargetResult.Computed(3, ExerciseGoal.Duration(30), null),
            30 to LightTargetResult.Computed(3, ExerciseGoal.Duration(25), null),
            20 to LightTargetResult.Computed(3, ExerciseGoal.Duration(15), null),
            15 to LightTargetResult.Computed(3, ExerciseGoal.Duration(10), null),
            10 to LightTargetResult.Computed(3, ExerciseGoal.Duration(5), null),
            5 to LightTargetResult.Computed(3, ExerciseGoal.Duration(5), LightWeekHint.EASIER_BY_FEEL),
        )
        cases.forEach { (seconds, expected) ->
            assertEquals(
                "duration=$seconds",
                expected,
                calculateLightTarget(
                    type = ExerciseType.DURATION,
                    heavySets = 3,
                    heavyGoal = ExerciseGoal.Duration(seconds),
                    rule = LightWeekRule.EASIER_SETS,
                    progressionEnabled = true,
                ),
            )
        }
    }

    @Test
    fun `easier sets for distance uses adaptive rounding and formats values under 1000m in meters`() {
        val cases = listOf(
            1000.0 to Triple(800.0, null, DistanceDisplayUnit.METERS),
            1500.0 to Triple(1200.0, null, DistanceDisplayUnit.KILOMETERS),
            500.0 to Triple(400.0, null, DistanceDisplayUnit.METERS),
            40.0 to Triple(30.0, null, DistanceDisplayUnit.METERS),
            8.0 to Triple(6.0, null, DistanceDisplayUnit.METERS),
            2.0 to Triple(1.0, null, DistanceDisplayUnit.METERS),
            1.0 to Triple(1.0, LightWeekHint.EASIER_BY_FEEL, DistanceDisplayUnit.METERS),
        )
        cases.forEach { (meters, expected) ->
            val (expectedMeters, expectedHint, expectedUnit) = expected
            val result = calculateLightTarget(
                type = ExerciseType.DISTANCE,
                heavySets = 2,
                heavyGoal = ExerciseGoal.Distance(meters),
                rule = LightWeekRule.EASIER_SETS,
                progressionEnabled = true,
            )
            assertEquals(
                "distance=$meters",
                LightTargetResult.Computed(
                    sets = 2,
                    goal = ExerciseGoal.Distance(expectedMeters),
                    hint = expectedHint,
                ),
                result,
            )
            assertEquals(expectedUnit, autoDistanceDisplayUnit(expectedMeters))
        }
        assertEquals("800 м", formatAutoDistance(800.0))
        assertEquals("1,2 км", formatAutoDistance(1200.0))
    }

    @Test
    fun `empty heavy goal stays empty in planned light week`() {
        ExerciseType.entries.forEach { type ->
            assertEquals(
                LightTargetResult.Computed(sets = 3, goal = null, hint = null),
                calculateLightTarget(
                    type = type,
                    heavySets = 3,
                    heavyGoal = null,
                    rule = LightWeekRule.EASIER_SETS,
                    progressionEnabled = true,
                ),
            )
        }
    }

    @Test
    fun `invalid heavy target pauses auto calculation`() {
        assertEquals(
            LightTargetResult.PausedInvalidHeavy,
            calculateLightTarget(
                type = ExerciseType.WEIGHT_AND_REPS,
                heavySets = 3,
                heavyGoal = ExerciseGoal.Repetitions(8, 12),
                rule = LightWeekRule.EASIER_SETS,
                progressionEnabled = true,
                heavyValid = false,
            ),
        )
    }
}
