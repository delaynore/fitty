package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionLighteningTest {

    @Test
    fun `null mode preserves planned target and uses four default rows when sets unset`() {
        assertEquals(
            LightenedSessionTarget(
                sets = 4,
                goal = ExerciseGoal.Repetitions(8, 12),
                hint = null,
                defaultRowCount = 4,
            ),
            calculateLightenedSessionTarget(
                type = ExerciseType.WEIGHT_AND_REPS,
                plannedSets = 4,
                plannedGoal = ExerciseGoal.Repetitions(8, 12),
                mode = null,
            ),
        )
        assertEquals(
            LightenedSessionTarget(
                sets = null,
                goal = null,
                hint = null,
                defaultRowCount = 4,
            ),
            calculateLightenedSessionTarget(
                type = ExerciseType.REPS,
                plannedSets = null,
                plannedGoal = null,
                mode = null,
            ),
        )
    }

    @Test
    fun `fewer sets reduces two or more sets by one, keeps one with hint, and uses three default rows for unset sets`() {
        val goal = ExerciseGoal.Repetitions(8, 12)
        assertEquals(
            LightenedSessionTarget(sets = 3, goal = goal, hint = null, defaultRowCount = 3),
            calculateLightenedSessionTarget(
                type = ExerciseType.WEIGHT_AND_REPS,
                plannedSets = 4,
                plannedGoal = goal,
                mode = SessionLighteningMode.FEWER_SETS,
            ),
        )
        assertEquals(
            LightenedSessionTarget(sets = 1, goal = goal, hint = null, defaultRowCount = 1),
            calculateLightenedSessionTarget(
                type = ExerciseType.DURATION,
                plannedSets = 2,
                plannedGoal = goal,
                mode = SessionLighteningMode.FEWER_SETS,
            ),
        )
        assertEquals(
            LightenedSessionTarget(sets = 1, goal = goal, hint = LightWeekHint.EASIER_BY_FEEL, defaultRowCount = 1),
            calculateLightenedSessionTarget(
                type = ExerciseType.DISTANCE,
                plannedSets = 1,
                plannedGoal = goal,
                mode = SessionLighteningMode.FEWER_SETS,
            ),
        )
        assertEquals(
            LightenedSessionTarget(sets = null, goal = goal, hint = null, defaultRowCount = 3),
            calculateLightenedSessionTarget(
                type = ExerciseType.REPS,
                plannedSets = null,
                plannedGoal = goal,
                mode = SessionLighteningMode.FEWER_SETS,
            ),
        )
    }

    @Test
    fun `easier sets applies shared per-type formulas on top of today target including planned light week`() {
        // Weight and reps: stacks on top of an already lightened planned target (6-10 -> 4-8) and hints on <= 4.
        assertEquals(
            LightenedSessionTarget(sets = 3, goal = ExerciseGoal.Repetitions(4, 8), hint = null, defaultRowCount = 3),
            calculateLightenedSessionTarget(
                type = ExerciseType.WEIGHT_AND_REPS,
                plannedSets = 3,
                plannedGoal = ExerciseGoal.Repetitions(6, 10),
                mode = SessionLighteningMode.EASIER_SETS,
            ),
        )
        assertEquals(
            LightenedSessionTarget(
                sets = 3,
                goal = ExerciseGoal.Repetitions(4),
                hint = LightWeekHint.LOWER_WEIGHT_BY_FEEL,
                defaultRowCount = 3,
            ),
            calculateLightenedSessionTarget(
                type = ExerciseType.WEIGHT_AND_REPS,
                plannedSets = 3,
                plannedGoal = ExerciseGoal.Repetitions(4),
                mode = SessionLighteningMode.EASIER_SETS,
            ),
        )

        // Reps: >= 5 subtracts 2, 2..4 subtracts 1, 1 keeps 1 with hint.
        assertEquals(
            LightenedSessionTarget(sets = 3, goal = ExerciseGoal.Repetitions(3), hint = null, defaultRowCount = 3),
            calculateLightenedSessionTarget(
                type = ExerciseType.REPS,
                plannedSets = 3,
                plannedGoal = ExerciseGoal.Repetitions(4),
                mode = SessionLighteningMode.EASIER_SETS,
            ),
        )
        assertEquals(
            LightenedSessionTarget(
                sets = 3,
                goal = ExerciseGoal.Repetitions(1),
                hint = LightWeekHint.EASIER_BY_FEEL,
                defaultRowCount = 3,
            ),
            calculateLightenedSessionTarget(
                type = ExerciseType.REPS,
                plannedSets = 3,
                plannedGoal = ExerciseGoal.Repetitions(1),
                mode = SessionLighteningMode.EASIER_SETS,
            ),
        )

        // Duration: 80% rounded to 5s, capped at original - 5s, floored at 5s; <= 5s keeps with hint.
        assertEquals(
            LightenedSessionTarget(sets = 2, goal = ExerciseGoal.Duration(40), hint = null, defaultRowCount = 2),
            calculateLightenedSessionTarget(
                type = ExerciseType.DURATION,
                plannedSets = 2,
                plannedGoal = ExerciseGoal.Duration(50),
                mode = SessionLighteningMode.EASIER_SETS,
            ),
        )
        assertEquals(
            LightenedSessionTarget(
                sets = 2,
                goal = ExerciseGoal.Duration(5),
                hint = LightWeekHint.EASIER_BY_FEEL,
                defaultRowCount = 2,
            ),
            calculateLightenedSessionTarget(
                type = ExerciseType.DURATION,
                plannedSets = 2,
                plannedGoal = ExerciseGoal.Duration(5),
                mode = SessionLighteningMode.EASIER_SETS,
            ),
        )

        // Distance: adaptive step rounding (800m -> 650m, 1000m -> 800m, 1m -> 1m + hint).
        assertEquals(
            LightenedSessionTarget(sets = 2, goal = ExerciseGoal.Distance(650.0), hint = null, defaultRowCount = 2),
            calculateLightenedSessionTarget(
                type = ExerciseType.DISTANCE,
                plannedSets = 2,
                plannedGoal = ExerciseGoal.Distance(800.0),
                mode = SessionLighteningMode.EASIER_SETS,
            ),
        )
        assertEquals(
            LightenedSessionTarget(
                sets = 1,
                goal = ExerciseGoal.Distance(1.0),
                hint = LightWeekHint.EASIER_BY_FEEL,
                defaultRowCount = 1,
            ),
            calculateLightenedSessionTarget(
                type = ExerciseType.DISTANCE,
                plannedSets = 1,
                plannedGoal = ExerciseGoal.Distance(1.0),
                mode = SessionLighteningMode.EASIER_SETS,
            ),
        )
    }

    @Test
    fun `easier sets with unset planned goal eases last normal set or hints when no normal history exists`() {
        assertEquals(
            LightenedSessionTarget(sets = 3, goal = ExerciseGoal.Repetitions(6), hint = null, defaultRowCount = 3),
            calculateLightenedSessionTarget(
                type = ExerciseType.WEIGHT_AND_REPS,
                plannedSets = 3,
                plannedGoal = null,
                mode = SessionLighteningMode.EASIER_SETS,
                lastNormalSet = SetResult.WeightAndReps(80.0, 8),
            ),
        )
        assertEquals(
            LightenedSessionTarget(
                sets = 3,
                goal = ExerciseGoal.Repetitions(4),
                hint = LightWeekHint.LOWER_WEIGHT_BY_FEEL,
                defaultRowCount = 3,
            ),
            calculateLightenedSessionTarget(
                type = ExerciseType.WEIGHT_AND_REPS,
                plannedSets = 3,
                plannedGoal = null,
                mode = SessionLighteningMode.EASIER_SETS,
                lastNormalSet = SetResult.WeightAndReps(100.0, 4),
            ),
        )
        assertEquals(
            LightenedSessionTarget(sets = null, goal = ExerciseGoal.Repetitions(8), hint = null, defaultRowCount = 4),
            calculateLightenedSessionTarget(
                type = ExerciseType.REPS,
                plannedSets = null,
                plannedGoal = null,
                mode = SessionLighteningMode.EASIER_SETS,
                lastNormalSet = SetResult.Reps(10),
            ),
        )
        assertEquals(
            LightenedSessionTarget(sets = 2, goal = ExerciseGoal.Duration(50), hint = null, defaultRowCount = 2),
            calculateLightenedSessionTarget(
                type = ExerciseType.DURATION,
                plannedSets = 2,
                plannedGoal = null,
                mode = SessionLighteningMode.EASIER_SETS,
                lastNormalSet = SetResult.Duration(60),
            ),
        )
        assertEquals(
            LightenedSessionTarget(sets = 1, goal = ExerciseGoal.Distance(800.0), hint = null, defaultRowCount = 1),
            calculateLightenedSessionTarget(
                type = ExerciseType.DISTANCE,
                plannedSets = 1,
                plannedGoal = null,
                mode = SessionLighteningMode.EASIER_SETS,
                lastNormalSet = SetResult.Distance(1000.0),
            ),
        )

        ExerciseType.entries.forEach { type ->
            assertEquals(
                "type=$type",
                LightenedSessionTarget(
                    sets = 3,
                    goal = null,
                    hint = LightWeekHint.EASIER_BY_FEEL,
                    defaultRowCount = 3,
                ),
                calculateLightenedSessionTarget(
                    type = type,
                    plannedSets = 3,
                    plannedGoal = null,
                    mode = SessionLighteningMode.EASIER_SETS,
                    lastNormalSet = null,
                ),
            )
        }
    }

    @Test
    fun `lightening applies to workout exercises regardless of progressionEnabled flag`() {
        val nonProgressionExercise = WorkoutExercise(
            id = 1,
            name = "Планка",
            sets = emptyList(),
            recommendedSets = 3,
            goal = ExerciseGoal.Duration(60),
            type = ExerciseType.DURATION,
            progressionEnabled = false,
        )

        assertEquals(
            LightenedSessionTarget(sets = 2, goal = ExerciseGoal.Duration(60), hint = null, defaultRowCount = 2),
            calculateLightenedSessionTarget(nonProgressionExercise, SessionLighteningMode.FEWER_SETS),
        )
        assertEquals(
            LightenedSessionTarget(sets = 3, goal = ExerciseGoal.Duration(50), hint = null, defaultRowCount = 3),
            calculateLightenedSessionTarget(nonProgressionExercise, SessionLighteningMode.EASIER_SETS),
        )
    }

    @Test
    fun `first set suggestion keeps normal set in fewer sets and pairs normal weight with eased target in easier sets`() {
        val normalWeight = SetResult.WeightAndReps(80.0, 9)
        assertEquals(
            normalWeight,
            calculateLightenedFirstSetSuggestion(
                type = ExerciseType.WEIGHT_AND_REPS,
                plannedGoal = ExerciseGoal.Repetitions(8, 12),
                mode = SessionLighteningMode.FEWER_SETS,
                lastNormalSet = normalWeight,
            ),
        )
        assertEquals(
            SetResult.WeightAndReps(80.0, 10),
            calculateLightenedFirstSetSuggestion(
                type = ExerciseType.WEIGHT_AND_REPS,
                plannedGoal = ExerciseGoal.Repetitions(8, 12),
                mode = SessionLighteningMode.EASIER_SETS,
                lastNormalSet = normalWeight,
            ),
        )
        assertEquals(
            SetResult.WeightAndReps(80.0, 7),
            calculateLightenedFirstSetSuggestion(
                type = ExerciseType.WEIGHT_AND_REPS,
                plannedGoal = null,
                mode = SessionLighteningMode.EASIER_SETS,
                lastNormalSet = normalWeight,
            ),
        )
        assertNull(
            calculateLightenedFirstSetSuggestion(
                type = ExerciseType.WEIGHT_AND_REPS,
                plannedGoal = ExerciseGoal.Repetitions(8, 12),
                mode = SessionLighteningMode.EASIER_SETS,
                lastNormalSet = null,
            ),
        )
        assertEquals(
            SetResult.Reps(10),
            calculateLightenedFirstSetSuggestion(
                type = ExerciseType.REPS,
                plannedGoal = ExerciseGoal.Repetitions(8, 12),
                mode = SessionLighteningMode.EASIER_SETS,
                lastNormalSet = SetResult.Reps(12),
            ),
        )
        assertEquals(
            SetResult.Distance(800.0),
            calculateLightenedFirstSetSuggestion(
                type = ExerciseType.DISTANCE,
                plannedGoal = ExerciseGoal.Distance(1000.0),
                mode = SessionLighteningMode.EASIER_SETS,
                lastNormalSet = SetResult.Distance(1000.0),
            ),
        )
        assertEquals(
            SetResult.Distance(800.0),
            calculateLightenedFirstSetSuggestion(
                type = ExerciseType.DISTANCE,
                plannedGoal = null,
                mode = SessionLighteningMode.EASIER_SETS,
                lastNormalSet = SetResult.Distance(1000.0),
            ),
        )
        assertEquals(
            SetResult.Duration(50),
            calculateLightenedFirstSetSuggestion(
                type = ExerciseType.DURATION,
                plannedGoal = null,
                mode = SessionLighteningMode.EASIER_SETS,
                lastNormalSet = SetResult.Duration(60),
            ),
        )
        assertNull(
            calculateLightenedFirstSetSuggestion(
                type = ExerciseType.REPS,
                plannedGoal = null,
                mode = SessionLighteningMode.EASIER_SETS,
                lastNormalSet = null,
            ),
        )
    }

    @Test
    fun `workout exercise completion respects effective planned sets from fewer sets lightening`() {
        val exercise = WorkoutExercise(
            id = 1,
            name = "Жим штанги",
            sets = listOf(
                LoggedSet(1, SetResult.WeightAndReps(80.0, 8)),
                LoggedSet(2, SetResult.WeightAndReps(80.0, 8)),
            ),
            recommendedSets = 3,
            goal = ExerciseGoal.Repetitions(8, 12),
        )

        assertFalse(isWorkoutExerciseDone(exercise))
        val easedSets = calculateLightenedSessionTarget(exercise, SessionLighteningMode.FEWER_SETS).sets
        assertEquals(2, easedSets)
        assertTrue(isWorkoutExerciseDone(exercise, effectivePlannedSets = easedSets))
    }

    @Test
    fun `formatLightenedSessionTarget formats targets and hints without duplicating copy when base is null`() {
        assertEquals(
            "4 × 6–10",
            formatLightenedSessionTarget(
                LightenedSessionTarget(sets = 4, goal = ExerciseGoal.Repetitions(6, 10), hint = null),
            ),
        )
        assertEquals(
            "3 × 1–3 · легче вес",
            formatLightenedSessionTarget(
                LightenedSessionTarget(
                    sets = 3,
                    goal = ExerciseGoal.Repetitions(1, 3),
                    hint = LightWeekHint.LOWER_WEIGHT_BY_FEEL,
                ),
            ),
        )
        assertEquals(
            "1 × 8–12 · по ощущениям",
            formatLightenedSessionTarget(
                LightenedSessionTarget(
                    sets = 1,
                    goal = ExerciseGoal.Repetitions(8, 12),
                    hint = LightWeekHint.EASIER_BY_FEEL,
                ),
            ),
        )
        assertEquals(
            "Легче вес",
            formatLightenedSessionTarget(
                LightenedSessionTarget(
                    sets = null,
                    goal = null,
                    hint = LightWeekHint.LOWER_WEIGHT_BY_FEEL,
                ),
            ),
        )
        assertEquals(
            "Легче по ощущениям",
            formatLightenedSessionTarget(
                LightenedSessionTarget(
                    sets = null,
                    goal = null,
                    hint = LightWeekHint.EASIER_BY_FEEL,
                ),
            ),
        )
        assertNull(
            formatLightenedSessionTarget(
                LightenedSessionTarget(sets = null, goal = null, hint = null),
            ),
        )
        assertEquals(
            "3 × 1–3",
            formatLightenedSessionTarget(
                LightenedSessionTarget(
                    sets = 3,
                    goal = ExerciseGoal.Repetitions(1, 3),
                    hint = LightWeekHint.LOWER_WEIGHT_BY_FEEL,
                ),
                includeHint = false,
            ),
        )
        assertNull(
            formatLightenedSessionTarget(
                LightenedSessionTarget(
                    sets = null,
                    goal = null,
                    hint = LightWeekHint.EASIER_BY_FEEL,
                ),
                includeHint = false,
            ),
        )
    }
}
