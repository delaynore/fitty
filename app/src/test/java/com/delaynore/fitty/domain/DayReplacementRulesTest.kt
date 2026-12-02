package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DayReplacementRulesTest {

    @Test
    fun `compatibility matrix matches exact 4x4 rules`() {
        val expectedCompatible = setOf(
            ExerciseType.WEIGHT_AND_REPS to ExerciseType.WEIGHT_AND_REPS,
            ExerciseType.WEIGHT_AND_REPS to ExerciseType.REPS,
            ExerciseType.REPS to ExerciseType.WEIGHT_AND_REPS,
            ExerciseType.REPS to ExerciseType.REPS,
            ExerciseType.DURATION to ExerciseType.DURATION,
            ExerciseType.DISTANCE to ExerciseType.DISTANCE,
        )

        for (from in ExerciseType.entries) {
            for (to in ExerciseType.entries) {
                val expected = (from to to) in expectedCompatible
                assertEquals(
                    "Compatibility mismatch for $from -> $to",
                    expected,
                    from.isCompatibleForDayReplacement(to),
                )
            }
        }
    }

    @Test
    fun `default progression is enabled only for repetition-based types`() {
        assertTrue(ExerciseType.WEIGHT_AND_REPS.defaultProgressionEnabled())
        assertTrue(ExerciseType.REPS.defaultProgressionEnabled())
        assertFalse(ExerciseType.DURATION.defaultProgressionEnabled())
        assertFalse(ExerciseType.DISTANCE.defaultProgressionEnabled())
    }

    @Test
    fun `day replacement candidates exclude only current slot catalog id and keep all four types`() {
        val bench = CatalogExercise("bench", "Жим лёжа", ExerciseType.WEIGHT_AND_REPS)
        val pushups = CatalogExercise("pushups", "Отжимания", ExerciseType.REPS)
        val plank = CatalogExercise("plank", "Планка", ExerciseType.DURATION)
        val run = CatalogExercise("run", "Бег", ExerciseType.DISTANCE)
        val all = listOf(bench, pushups, plank, run)

        assertEquals(listOf(pushups, plank, run), all.dayReplacementCandidatesExcluding("bench"))
        assertEquals(all, all.dayReplacementCandidatesExcluding(null))
    }

    @Test
    fun `all 16 type pairs follow compatible preserve and incompatible reset rules with manual light override across all light week rules`() {
        val sampleGoals: Map<ExerciseType, Pair<ExerciseGoal, ExerciseGoal>> = mapOf(
            ExerciseType.WEIGHT_AND_REPS to (ExerciseGoal.Repetitions(8, 12) to ExerciseGoal.Repetitions(6, 10)),
            ExerciseType.REPS to (ExerciseGoal.Repetitions(10) to ExerciseGoal.Repetitions(8)),
            ExerciseType.DURATION to (ExerciseGoal.Duration(60) to ExerciseGoal.Duration(45)),
            ExerciseType.DISTANCE to (ExerciseGoal.Distance(1000.0) to ExerciseGoal.Distance(800.0)),
        )

        for (rule in LightWeekRule.entries) {
            for (from in ExerciseType.entries) {
                val (heavyGoal, manualLightGoal) = sampleGoals.getValue(from)
                val initial = DayReplaceTargetState(
                    type = from,
                    heavySets = 4,
                    heavyGoal = heavyGoal,
                    progressionEnabled = !from.defaultProgressionEnabled(),
                    lightManualOverride = true,
                    lightSets = 2,
                    lightGoal = manualLightGoal,
                )

                for (to in ExerciseType.entries) {
                    val result = transferDayReplaceTarget(
                        current = initial,
                        toType = to,
                        alternatingWeeks = true,
                        lightWeekRule = rule,
                    )
                    val label = "$from -> $to (rule=$rule)"
                    assertEquals(label, to, result.state.type)
                    assertEquals(label, 4, result.state.heavySets)

                    if (from.isCompatibleForDayReplacement(to)) {
                        assertTrue(label, result.compatible)
                        assertEquals(label, heavyGoal, result.state.heavyGoal)
                        assertEquals(label, initial.progressionEnabled, result.state.progressionEnabled)
                        assertTrue(label, result.state.lightManualOverride)
                        assertEquals(label, 2, result.state.lightSets)
                        assertEquals(label, manualLightGoal, result.state.lightGoal)
                    } else {
                        assertFalse(label, result.compatible)
                        assertNull(label, result.state.heavyGoal)
                        assertEquals(label, to.defaultProgressionEnabled(), result.state.progressionEnabled)
                        if (rule == LightWeekRule.MANUAL) {
                            assertTrue(label, result.state.lightManualOverride)
                        } else {
                            assertFalse(label, result.state.lightManualOverride)
                        }
                        assertNull(label, result.state.lightGoal)

                        val expectedLightSets = when (rule) {
                            LightWeekRule.MANUAL -> 2
                            LightWeekRule.EASIER_SETS -> 4
                            LightWeekRule.FEWER_SETS -> if (to.defaultProgressionEnabled()) 3 else 4
                        }
                        assertEquals(label, expectedLightSets, result.state.lightSets)
                    }
                }
            }
        }
    }

    @Test
    fun `compatible transition without manual override recalculates auto light for new type`() {
        // WEIGHT_AND_REPS with 4 reps (<5) gives LOWER_WEIGHT_BY_FEEL, while REPS with 4 reps reduces to 3 reps.
        val initial = DayReplaceTargetState(
            type = ExerciseType.WEIGHT_AND_REPS,
            heavySets = 3,
            heavyGoal = ExerciseGoal.Repetitions(4),
            progressionEnabled = true,
            lightManualOverride = false,
            lightSets = 3,
            lightGoal = ExerciseGoal.Repetitions(4),
            lightHint = LightWeekHint.LOWER_WEIGHT_BY_FEEL,
        )

        val result = transferDayReplaceTarget(
            current = initial,
            toType = ExerciseType.REPS,
            alternatingWeeks = true,
            lightWeekRule = LightWeekRule.EASIER_SETS,
        )

        assertTrue(result.compatible)
        assertEquals(ExerciseGoal.Repetitions(4), result.state.heavyGoal)
        assertEquals(3, result.state.lightSets)
        assertEquals(ExerciseGoal.Repetitions(3), result.state.lightGoal)
        assertNull(result.state.lightHint)
    }

    @Test
    fun `incompatible transition without alternating weeks clears light week state and keeps heavy sets`() {
        val initial = DayReplaceTargetState(
            type = ExerciseType.WEIGHT_AND_REPS,
            heavySets = 3,
            heavyGoal = ExerciseGoal.Repetitions(8, 12),
            progressionEnabled = true,
            lightManualOverride = false,
            lightSets = null,
            lightGoal = null,
        )

        val result = transferDayReplaceTarget(
            current = initial,
            toType = ExerciseType.DURATION,
            alternatingWeeks = false,
            lightWeekRule = LightWeekRule.EASIER_SETS,
        )

        assertFalse(result.compatible)
        assertEquals(3, result.state.heavySets)
        assertNull(result.state.heavyGoal)
        assertFalse(result.state.progressionEnabled)
        assertFalse(result.state.lightManualOverride)
        assertNull(result.state.lightSets)
        assertNull(result.state.lightGoal)
    }
}
