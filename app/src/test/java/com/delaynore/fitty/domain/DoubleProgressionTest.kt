package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.OriginalWorkoutExercise
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DoubleProgressionTest {
    @Test
    fun increaseTriggersForAllFourTypesWhenPlannedSetsHitTargetOrUpperBound() {
        val current = session(
            id = 10,
            finishedAtMillis = null,
            weekVariant = WeekVariant.HEAVY,
            exercises = listOf(
                exercise(
                    id = 1,
                    name = "Жим штанги",
                    catalogId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    recommendedSets = 3,
                    goal = ExerciseGoal.Repetitions(8, 12),
                ),
                exercise(
                    id = 2,
                    name = "Подтягивания",
                    catalogId = "pullup",
                    type = ExerciseType.REPS,
                    recommendedSets = 3,
                    goal = ExerciseGoal.Repetitions(10),
                ),
                exercise(
                    id = 3,
                    name = "Планка",
                    catalogId = "plank",
                    type = ExerciseType.DURATION,
                    recommendedSets = 3,
                    goal = ExerciseGoal.Duration(60),
                ),
                exercise(
                    id = 4,
                    name = "Фермерская прогулка",
                    catalogId = "walk",
                    type = ExerciseType.DISTANCE,
                    recommendedSets = 4,
                    goal = ExerciseGoal.Distance(40.0),
                ),
            ),
        )
        val previous = session(
            id = 9,
            finishedAtMillis = 9_000L,
            weekVariant = WeekVariant.HEAVY,
            exercises = listOf(
                exercise(
                    id = 11,
                    name = "Жим штанги",
                    catalogId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(60.0, 12)),
                        LoggedSet(2, SetResult.WeightAndReps(60.0, 12)),
                        LoggedSet(3, SetResult.WeightAndReps(60.0, 13)),
                    ),
                ),
                exercise(
                    id = 12,
                    name = "Подтягивания",
                    catalogId = "pullup",
                    type = ExerciseType.REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.Reps(10)),
                        LoggedSet(2, SetResult.Reps(10)),
                        LoggedSet(3, SetResult.Reps(11)),
                    ),
                ),
                exercise(
                    id = 13,
                    name = "Планка",
                    catalogId = "plank",
                    type = ExerciseType.DURATION,
                    sets = listOf(
                        LoggedSet(1, SetResult.Duration(60)),
                        LoggedSet(2, SetResult.Duration(60)),
                        LoggedSet(3, SetResult.Duration(65)),
                    ),
                ),
                exercise(
                    id = 14,
                    name = "Фермерская прогулка",
                    catalogId = "walk",
                    type = ExerciseType.DISTANCE,
                    sets = listOf(
                        LoggedSet(1, SetResult.Distance(40.0)),
                        LoggedSet(2, SetResult.Distance(40.0)),
                        LoggedSet(3, SetResult.Distance(40.0)),
                        LoggedSet(4, SetResult.Distance(45.0)),
                    ),
                ),
            ),
        )

        val prompts = resolveProgressionPrompts(current, listOf(previous))

        assertEquals(ProgressionDirection.INCREASE, prompts[1]?.direction)
        assertEquals("Можно попробовать вес потяжелее", prompts[1]?.title)
        assertTrue(prompts[1]!!.reason.contains("60 кг"))
        assertTrue(prompts[1]!!.reason.contains("12"))

        assertEquals(ProgressionDirection.INCREASE, prompts[2]?.direction)
        assertTrue(prompts[2]!!.title.isNotBlank())
        assertTrue(prompts[2]!!.reason.contains("10"))

        assertEquals(ProgressionDirection.INCREASE, prompts[3]?.direction)
        assertTrue(prompts[3]!!.title.isNotBlank())
        assertTrue(prompts[3]!!.reason.contains("1:00"))

        assertEquals(ProgressionDirection.INCREASE, prompts[4]?.direction)
        assertTrue(prompts[4]!!.title.isNotBlank())
        assertTrue(prompts[4]!!.reason.contains("40 м"))
    }

    @Test
    fun increaseRequiresSameWeightAndAllPlannedSetsForWeightAndReps() {
        val current = session(
            id = 10,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 1,
                    name = "Жим штанги",
                    catalogId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    recommendedSets = 3,
                    goal = ExerciseGoal.Repetitions(8, 12),
                ),
                exercise(
                    id = 2,
                    name = "Тяга штанги",
                    catalogId = "row",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    recommendedSets = 3,
                    goal = ExerciseGoal.Repetitions(8, 12),
                ),
            ),
        )
        val previous = session(
            id = 9,
            finishedAtMillis = 9_000L,
            exercises = listOf(
                // Different weights across sets -> no increase prompt
                exercise(
                    id = 11,
                    name = "Жим штанги",
                    catalogId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(60.0, 12)),
                        LoggedSet(2, SetResult.WeightAndReps(60.0, 12)),
                        LoggedSet(3, SetResult.WeightAndReps(55.0, 12)),
                    ),
                ),
                // Only 2 of 3 planned sets logged -> no increase prompt
                exercise(
                    id = 12,
                    name = "Тяга штанги",
                    catalogId = "row",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(70.0, 12)),
                        LoggedSet(2, SetResult.WeightAndReps(70.0, 12)),
                    ),
                ),
            ),
        )

        val prompts = resolveProgressionPrompts(current, listOf(previous))
        assertTrue(prompts.isEmpty())
    }

    @Test
    fun unsetGoalIncreaseTriggersOnlyForWeightAndRepsWhenTotalRepsGrowAtSameWeightAndSetCount() {
        val current = session(
            id = 10,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(id = 1, name = "Жим", catalogId = "bench", type = ExerciseType.WEIGHT_AND_REPS, goal = null),
                exercise(id = 2, name = "Подтягивания", catalogId = "pullup", type = ExerciseType.REPS, goal = null),
                exercise(id = 3, name = "Планка", catalogId = "plank", type = ExerciseType.DURATION, goal = null),
                exercise(id = 4, name = "Прогулка", catalogId = "walk", type = ExerciseType.DISTANCE, goal = null),
            ),
        )
        val older = session(
            id = 8,
            finishedAtMillis = 8_000L,
            exercises = listOf(
                exercise(
                    id = 11,
                    name = "Жим",
                    catalogId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(60.0, 8)),
                        LoggedSet(2, SetResult.WeightAndReps(60.0, 8)),
                        LoggedSet(3, SetResult.WeightAndReps(60.0, 7)),
                    ),
                ),
                exercise(
                    id = 12,
                    name = "Подтягивания",
                    catalogId = "pullup",
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(8)), LoggedSet(2, SetResult.Reps(8))),
                ),
                exercise(
                    id = 13,
                    name = "Планка",
                    catalogId = "plank",
                    type = ExerciseType.DURATION,
                    sets = listOf(LoggedSet(1, SetResult.Duration(45))),
                ),
                exercise(
                    id = 14,
                    name = "Прогулка",
                    catalogId = "walk",
                    type = ExerciseType.DISTANCE,
                    sets = listOf(LoggedSet(1, SetResult.Distance(30.0))),
                ),
            ),
        )
        val newer = session(
            id = 9,
            finishedAtMillis = 9_000L,
            exercises = listOf(
                exercise(
                    id = 21,
                    name = "Жим",
                    catalogId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(60.0, 9)),
                        LoggedSet(2, SetResult.WeightAndReps(60.0, 9)),
                        LoggedSet(3, SetResult.WeightAndReps(60.0, 8)),
                    ),
                ),
                exercise(
                    id = 22,
                    name = "Подтягивания",
                    catalogId = "pullup",
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(10)), LoggedSet(2, SetResult.Reps(10))),
                ),
                exercise(
                    id = 23,
                    name = "Планка",
                    catalogId = "plank",
                    type = ExerciseType.DURATION,
                    sets = listOf(LoggedSet(1, SetResult.Duration(60))),
                ),
                exercise(
                    id = 24,
                    name = "Прогулка",
                    catalogId = "walk",
                    type = ExerciseType.DISTANCE,
                    sets = listOf(LoggedSet(1, SetResult.Distance(50.0))),
                ),
            ),
        )

        val prompts = resolveProgressionPrompts(current, listOf(newer, older))
        assertEquals(setOf(1L), prompts.keys)
        assertEquals(ProgressionDirection.INCREASE, prompts[1]?.direction)
        assertEquals("Можно попробовать вес потяжелее", prompts[1]?.title)
    }

    @Test
    fun decreaseTriggersOnlyAfterTwoConsecutiveSessionsBelowRangeLowerBoundWithoutRepGrowth() {
        val current = session(
            id = 10,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 1,
                    name = "Тяга штанги",
                    catalogId = "row",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    recommendedSets = 3,
                    goal = ExerciseGoal.Repetitions(8, 12),
                ),
                exercise(
                    id = 2,
                    name = "Подтягивания",
                    catalogId = "pullup",
                    type = ExerciseType.REPS,
                    recommendedSets = 3,
                    goal = ExerciseGoal.Repetitions(8, 12),
                ),
                exercise(
                    id = 3,
                    name = "Жим с ростом суммы",
                    catalogId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    recommendedSets = 3,
                    goal = ExerciseGoal.Repetitions(8, 12),
                ),
                exercise(
                    id = 4,
                    name = "Точные повторы",
                    catalogId = "exact",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    recommendedSets = 3,
                    goal = ExerciseGoal.Repetitions(10),
                ),
                exercise(
                    id = 5,
                    name = "Планка",
                    catalogId = "plank",
                    type = ExerciseType.DURATION,
                    recommendedSets = 3,
                    goal = ExerciseGoal.Duration(60),
                ),
                exercise(
                    id = 6,
                    name = "Прогулка",
                    catalogId = "walk",
                    type = ExerciseType.DISTANCE,
                    recommendedSets = 3,
                    goal = ExerciseGoal.Distance(40.0),
                ),
            ),
        )
        val older = session(
            id = 8,
            finishedAtMillis = 8_000L,
            exercises = listOf(
                exercise(
                    id = 11,
                    name = "Тяга штанги",
                    catalogId = "row",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(70.0, 7)),
                        LoggedSet(2, SetResult.WeightAndReps(70.0, 6)),
                        LoggedSet(3, SetResult.WeightAndReps(70.0, 6)),
                    ),
                ),
                exercise(
                    id = 12,
                    name = "Подтягивания",
                    catalogId = "pullup",
                    type = ExerciseType.REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.Reps(6)),
                        LoggedSet(2, SetResult.Reps(6)),
                        LoggedSet(3, SetResult.Reps(5)),
                    ),
                ),
                exercise(
                    id = 13,
                    name = "Жим с ростом суммы",
                    catalogId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(80.0, 5)),
                        LoggedSet(2, SetResult.WeightAndReps(80.0, 5)),
                        LoggedSet(3, SetResult.WeightAndReps(80.0, 5)),
                    ),
                ),
                exercise(
                    id = 14,
                    name = "Точные повторы",
                    catalogId = "exact",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(50.0, 7))),
                ),
                exercise(
                    id = 15,
                    name = "Планка",
                    catalogId = "plank",
                    type = ExerciseType.DURATION,
                    sets = listOf(LoggedSet(1, SetResult.Duration(30))),
                ),
                exercise(
                    id = 16,
                    name = "Прогулка",
                    catalogId = "walk",
                    type = ExerciseType.DISTANCE,
                    sets = listOf(LoggedSet(1, SetResult.Distance(20.0))),
                ),
            ),
        )
        val newer = session(
            id = 9,
            finishedAtMillis = 9_000L,
            exercises = listOf(
                // Same total reps (19 == 19), all sets < 8 -> DECREASE
                exercise(
                    id = 21,
                    name = "Тяга штанги",
                    catalogId = "row",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(70.0, 7)),
                        LoggedSet(2, SetResult.WeightAndReps(70.0, 6)),
                        LoggedSet(3, SetResult.WeightAndReps(70.0, 6)),
                    ),
                ),
                // Lower total reps (16 < 17), all sets < 8 -> DECREASE
                exercise(
                    id = 22,
                    name = "Подтягивания",
                    catalogId = "pullup",
                    type = ExerciseType.REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.Reps(6)),
                        LoggedSet(2, SetResult.Reps(5)),
                        LoggedSet(3, SetResult.Reps(5)),
                    ),
                ),
                // Still below 8, but total reps grew (18 > 15) -> NO DECREASE
                exercise(
                    id = 23,
                    name = "Жим с ростом суммы",
                    catalogId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(80.0, 6)),
                        LoggedSet(2, SetResult.WeightAndReps(80.0, 6)),
                        LoggedSet(3, SetResult.WeightAndReps(80.0, 6)),
                    ),
                ),
                exercise(
                    id = 24,
                    name = "Точные повторы",
                    catalogId = "exact",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(50.0, 6))),
                ),
                exercise(
                    id = 25,
                    name = "Планка",
                    catalogId = "plank",
                    type = ExerciseType.DURATION,
                    sets = listOf(LoggedSet(1, SetResult.Duration(25))),
                ),
                exercise(
                    id = 26,
                    name = "Прогулка",
                    catalogId = "walk",
                    type = ExerciseType.DISTANCE,
                    sets = listOf(LoggedSet(1, SetResult.Distance(15.0))),
                ),
            ),
        )

        // With only 1 session, no DECREASE
        assertTrue(resolveProgressionPrompts(current, listOf(newer)).isEmpty())

        // With 2 consecutive sessions, only exercises 1 and 2 get DECREASE
        val prompts = resolveProgressionPrompts(current, listOf(newer, older))
        assertEquals(setOf(1L, 2L), prompts.keys)
        assertEquals(ProgressionDirection.DECREASE, prompts[1]?.direction)
        assertEquals("Возможно, вес сейчас тяжеловат", prompts[1]?.title)
        assertEquals(ProgressionDirection.DECREASE, prompts[2]?.direction)
    }

    @Test
    fun hidingConditionsAndComparableSessionIsolationAreEnforced() {
        val baseExercise = exercise(
            id = 1,
            name = "Жим штанги",
            catalogId = "bench",
            type = ExerciseType.WEIGHT_AND_REPS,
            recommendedSets = 3,
            goal = ExerciseGoal.Repetitions(8, 12),
        )
        val comparableHeavy = session(
            id = 5,
            finishedAtMillis = 5_000L,
            trainingDayId = 100L,
            weekVariant = WeekVariant.HEAVY,
            exercises = listOf(
                exercise(
                    id = 51,
                    name = "Жим штанги",
                    catalogId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(60.0, 12)),
                        LoggedSet(2, SetResult.WeightAndReps(60.0, 12)),
                        LoggedSet(3, SetResult.WeightAndReps(60.0, 12)),
                    ),
                ),
            ),
        )
        // More recent LIGHT and lightened HEAVY sessions must be skipped
        val recentLight = comparableHeavy.copy(
            summary = comparableHeavy.summary.copy(
                id = 6,
                finishedAtMillis = 6_000L,
                weekVariant = WeekVariant.LIGHT,
            ),
            exercises = listOf(
                exercise(
                    id = 61,
                    name = "Жим штанги",
                    catalogId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(50.0, 6))),
                ),
            ),
        )
        val recentLightenedHeavy = comparableHeavy.copy(
            summary = comparableHeavy.summary.copy(
                id = 7,
                finishedAtMillis = 7_000L,
                isLightened = true,
            ),
            exercises = listOf(
                exercise(
                    id = 71,
                    name = "Жим штанги",
                    catalogId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(55.0, 6))),
                ),
            ),
        )
        val recentOtherDay = comparableHeavy.copy(
            summary = comparableHeavy.summary.copy(
                id = 8,
                finishedAtMillis = 8_000L,
                trainingDayId = 200L,
            ),
            exercises = listOf(
                exercise(
                    id = 81,
                    name = "Жим штанги",
                    catalogId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(55.0, 6))),
                ),
            ),
        )
        val history = listOf(recentOtherDay, recentLightenedHeavy, recentLight, comparableHeavy)

        // Normal HEAVY sees the earlier comparableHeavy session -> INCREASE
        val currentHeavy = session(
            id = 10,
            finishedAtMillis = null,
            trainingDayId = 100L,
            weekVariant = WeekVariant.HEAVY,
            exercises = listOf(baseExercise),
        )
        assertEquals(ProgressionDirection.INCREASE, resolveProgressionPrompts(currentHeavy, history)[1]?.direction)

        // loadPromptsEnabled = false -> hidden
        assertTrue(resolveProgressionPrompts(currentHeavy, history, loadPromptsEnabled = false).isEmpty())

        // progressionEnabled = false -> hidden
        assertNull(
            resolveProgressionPrompts(
                currentHeavy.copy(exercises = listOf(baseExercise.copy(progressionEnabled = false))),
                history,
            )[1],
        )

        // Planned LIGHT week -> hidden
        assertTrue(
            resolveProgressionPrompts(
                currentHeavy.copy(summary = currentHeavy.summary.copy(weekVariant = WeekVariant.LIGHT)),
                history,
            ).isEmpty(),
        )

        // Active lightening mode or already lightened -> hidden
        assertTrue(
            resolveProgressionPrompts(
                currentHeavy.copy(summary = currentHeavy.summary.copy(activeLighteningMode = SessionLighteningMode.EASIER_SETS)),
                history,
            ).isEmpty(),
        )
        assertTrue(
            resolveProgressionPrompts(
                currentHeavy.copy(summary = currentHeavy.summary.copy(isLightened = true)),
                history,
            ).isEmpty(),
        )

        // Temporarily replaced exercise -> hidden
        assertTrue(
            resolveProgressionPrompts(
                currentHeavy.copy(
                    exercises = listOf(
                        baseExercise.copy(
                            originalExercise = OriginalWorkoutExercise(
                                catalogExerciseId = "incline",
                                name = "Наклонный жим",
                                type = ExerciseType.WEIGHT_AND_REPS,
                            ),
                        ),
                    ),
                ),
                history,
            ).isEmpty(),
        )

        // Already has a logged set -> hidden
        assertTrue(
            resolveProgressionPrompts(
                currentHeavy.copy(
                    exercises = listOf(
                        baseExercise.copy(sets = listOf(LoggedSet(1, SetResult.WeightAndReps(62.5, 10)))),
                    ),
                ),
                history,
            ).isEmpty(),
        )
    }

    @Test
    fun selectComparableNormalSessionsIgnoresNewerSessionsForFinishedSession() {
        val oldest = session(
            id = 1,
            finishedAtMillis = 1_000L,
            trainingDayId = 100L,
            weekVariant = WeekVariant.HEAVY,
            exercises = emptyList(),
        )
        val middle = session(
            id = 2,
            finishedAtMillis = 2_000L,
            trainingDayId = 100L,
            weekVariant = WeekVariant.HEAVY,
            exercises = emptyList(),
        )
        val newest = session(
            id = 3,
            finishedAtMillis = 3_000L,
            trainingDayId = 100L,
            weekVariant = WeekVariant.HEAVY,
            exercises = emptyList(),
        )
        val history = listOf(newest, middle, oldest)

        assertEquals(
            listOf(1L),
            selectComparableNormalSessions(middle, history, limit = 2).map { it.summary.id },
        )
        assertTrue(selectComparableNormalSessions(oldest, history, limit = 2).isEmpty())
        assertEquals(
            listOf(2L, 1L),
            selectComparableNormalSessions(newest, history, limit = 2).map { it.summary.id },
        )
    }

    @Test
    fun assistanceProgressionSuggestsLessAssistanceAtUpperBoundAndMoreAssistanceBelowLowerBound() {
        val assistanceSnapshot = WorkoutExerciseSnapshot(
            exerciseName = "Подтягивания в гравитроне",
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
        )
        val current = session(
            id = 20,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 1,
                    name = "Подтягивания в гравитроне",
                    catalogId = "pull-up",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    recommendedSets = 3,
                    goal = ExerciseGoal.Repetitions(8, 12),
                    snapshot = assistanceSnapshot,
                ),
            ),
        )
        val hitUpperBound = session(
            id = 19,
            finishedAtMillis = 19_000L,
            exercises = listOf(
                exercise(
                    id = 11,
                    name = "Подтягивания в гравитроне",
                    catalogId = "pull-up",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(30.0, 12)),
                        LoggedSet(2, SetResult.WeightAndReps(30.0, 12)),
                        LoggedSet(3, SetResult.WeightAndReps(30.0, 12)),
                    ),
                    snapshot = assistanceSnapshot,
                ),
            ),
        )

        val reducePrompt = resolveProgressionPrompts(current, listOf(hitUpperBound))[1]
        assertEquals(ProgressionDirection.INCREASE, reducePrompt?.direction)
        assertEquals("Можно уменьшить помощь", reducePrompt?.title)
        assertTrue(reducePrompt!!.reason.contains("30 кг"))

        val belowLower1 = session(
            id = 18,
            finishedAtMillis = 18_000L,
            exercises = listOf(
                exercise(
                    id = 21,
                    name = "Подтягивания в гравитроне",
                    catalogId = "pull-up",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(25.0, 6)),
                        LoggedSet(2, SetResult.WeightAndReps(25.0, 6)),
                        LoggedSet(3, SetResult.WeightAndReps(25.0, 5)),
                    ),
                    snapshot = assistanceSnapshot,
                ),
            ),
        )
        val belowLower2 = session(
            id = 19,
            finishedAtMillis = 19_000L,
            exercises = listOf(
                exercise(
                    id = 22,
                    name = "Подтягивания в гравитроне",
                    catalogId = "pull-up",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(25.0, 6)),
                        LoggedSet(2, SetResult.WeightAndReps(25.0, 5)),
                        LoggedSet(3, SetResult.WeightAndReps(25.0, 5)),
                    ),
                    snapshot = assistanceSnapshot,
                ),
            ),
        )

        val increaseAssistancePrompt = resolveProgressionPrompts(current, listOf(belowLower2, belowLower1))[1]
        assertEquals(ProgressionDirection.DECREASE, increaseAssistancePrompt?.direction)
        assertEquals("Возможно, стоит увеличить помощь", increaseAssistancePrompt?.title)
    }

    @Test
    fun progressionIgnoresIncompatibleSnapshotsAndUsesLastOverlappingSlot() {
        val fullWeight = WorkoutExerciseSnapshot(
            exerciseName = "Жим ногами",
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
            machineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
        )
        val platesOnly = fullWeight.copy(
            machineStartingResistanceMode = MachineStartingResistanceMode.PLATES_ONLY,
        )
        val current = session(
            id = 30,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 1,
                    name = "Жим ногами",
                    catalogId = "leg-press",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    recommendedSets = 2,
                    goal = ExerciseGoal.Repetitions(8, 12),
                    snapshot = fullWeight,
                ),
            ),
        )
        val incompatiblePast = session(
            id = 29,
            finishedAtMillis = 29_000L,
            exercises = listOf(
                exercise(
                    id = 10,
                    name = "Жим ногами",
                    catalogId = "leg-press",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(100.0, 12)),
                        LoggedSet(2, SetResult.WeightAndReps(100.0, 12)),
                    ),
                    snapshot = platesOnly,
                ),
            ),
        )
        assertTrue(resolveProgressionPrompts(current, listOf(incompatiblePast)).isEmpty())

        val overlappingPast = session(
            id = 28,
            finishedAtMillis = 28_000L,
            exercises = listOf(
                exercise(
                    id = 11,
                    name = "Жим ногами",
                    catalogId = "leg-press",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(140.0, 9)),
                        LoggedSet(2, SetResult.WeightAndReps(140.0, 9)),
                    ),
                    snapshot = fullWeight,
                ),
                exercise(
                    id = 12,
                    name = "Жим ногами",
                    catalogId = "leg-press",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(140.0, 12)),
                        LoggedSet(2, SetResult.WeightAndReps(140.0, 12)),
                    ),
                    snapshot = fullWeight,
                ),
            ),
        )
        val prompt = resolveProgressionPrompts(current, listOf(overlappingPast))[1]
        assertEquals(ProgressionDirection.INCREASE, prompt?.direction)
    }

    @Test
    fun newerIncompatiblePlatesOnlySessionDoesNotHideOlderCompatibleSessions() {
        val fullWeight = WorkoutExerciseSnapshot(
            exerciseName = "Жим ногами",
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
            machineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
        )
        val platesOnly = fullWeight.copy(
            machineStartingResistanceMode = MachineStartingResistanceMode.PLATES_ONLY,
        )
        val current = session(
            id = 40,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 1,
                    name = "Жим ногами",
                    catalogId = "leg-press",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    recommendedSets = 2,
                    goal = ExerciseGoal.Repetitions(8, 12),
                    snapshot = fullWeight,
                ),
            ),
        )
        val newerIncompatible = session(
            id = 39,
            finishedAtMillis = 39_000L,
            exercises = listOf(
                exercise(
                    id = 10,
                    name = "Жим ногами",
                    catalogId = "leg-press",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(100.0, 12)),
                        LoggedSet(2, SetResult.WeightAndReps(100.0, 12)),
                    ),
                    snapshot = platesOnly,
                ),
            ),
        )
        val olderCompatible2 = session(
            id = 38,
            finishedAtMillis = 38_000L,
            exercises = listOf(
                exercise(
                    id = 11,
                    name = "Жим ногами",
                    catalogId = "leg-press",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(140.0, 6)),
                        LoggedSet(2, SetResult.WeightAndReps(140.0, 6)),
                    ),
                    snapshot = fullWeight,
                ),
            ),
        )
        val olderCompatible1 = session(
            id = 37,
            finishedAtMillis = 37_000L,
            exercises = listOf(
                exercise(
                    id = 12,
                    name = "Жим ногами",
                    catalogId = "leg-press",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(140.0, 6)),
                        LoggedSet(2, SetResult.WeightAndReps(140.0, 6)),
                    ),
                    snapshot = fullWeight,
                ),
            ),
        )

        val prompt = resolveProgressionPrompts(
            current = current,
            completed = listOf(newerIncompatible, olderCompatible2, olderCompatible1),
        )[1]
        assertEquals(ProgressionDirection.DECREASE, prompt?.direction)
    }

    private fun session(
        id: Long,
        finishedAtMillis: Long?,
        programId: Long = 1L,
        trainingDayId: Long = 100L,
        weekVariant: WeekVariant = WeekVariant.REGULAR,
        isLightened: Boolean = false,
        activeLighteningMode: SessionLighteningMode? = null,
        exercises: List<WorkoutExercise>,
    ) = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = "Силовая",
            dayName = "День А",
            finishedAtMillis = finishedAtMillis,
            programId = programId,
            trainingDayId = trainingDayId,
            weekVariant = weekVariant,
            isLightened = isLightened,
            activeLighteningMode = activeLighteningMode,
        ),
        exercises = exercises,
    )

    private fun exercise(
        id: Long,
        name: String,
        catalogId: String,
        type: ExerciseType,
        recommendedSets: Int? = null,
        goal: ExerciseGoal? = null,
        sets: List<LoggedSet> = emptyList(),
        progressionEnabled: Boolean = true,
        snapshot: WorkoutExerciseSnapshot? = null,
    ) = WorkoutExercise(
        id = id,
        name = name,
        sets = sets,
        recommendedSets = recommendedSets,
        goal = goal,
        catalogExerciseId = catalogId,
        type = type,
        progressionEnabled = progressionEnabled,
        snapshot = snapshot,
    )
}
