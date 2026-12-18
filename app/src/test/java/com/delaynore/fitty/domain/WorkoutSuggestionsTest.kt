package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.OriginalWorkoutExercise
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutSuggestionsTest {
    @Test
    fun alternatingWeeksScopeSuggestionsStrictlyToTrainingDayIdAndWeekVariant() {
        val currentHeavy = session(
            id = 10,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "Верх тела",
            weekVariant = WeekVariant.HEAVY,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(1, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS),
                exercise(2, "Подтягивания", "pull-up", ExerciseType.REPS),
                exercise(3, "Планка", "plank", ExerciseType.DURATION),
                exercise(4, "Гребля", "rowing", ExerciseType.DISTANCE),
            ),
        )
        val completedLightSameDay = session(
            id = 9,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "Верх тела",
            weekVariant = WeekVariant.LIGHT,
            finishedAtMillis = 9_000L,
            exercises = listOf(
                exercise(11, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(60.0, 10))),
                exercise(12, "Подтягивания", "pull-up", ExerciseType.REPS, LoggedSet(1, SetResult.Reps(6))),
                exercise(13, "Планка", "plank", ExerciseType.DURATION, LoggedSet(1, SetResult.Duration(35))),
                exercise(14, "Гребля", "rowing", ExerciseType.DISTANCE, LoggedSet(1, SetResult.Distance(800.0))),
            ),
        )
        val completedHeavyOtherDay = session(
            id = 8,
            programId = 1L,
            trainingDayId = 200L,
            dayName = "Верх тела",
            weekVariant = WeekVariant.HEAVY,
            finishedAtMillis = 8_000L,
            exercises = listOf(
                exercise(21, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(90.0, 5))),
            ),
        )

        // Opposite variant on the same day and same variant on another day must not leak.
        assertTrue(
            resolveFirstSetSuggestions(currentHeavy, listOf(completedLightSameDay, completedHeavyOtherDay)).isEmpty(),
        )

        // Adding completed history for the exact (trainingDayId, HEAVY) returns the 1st logged set (lowest position)
        // from the most recent matching session, even if the day was renamed since then.
        val olderHeavySameDay = session(
            id = 5,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.HEAVY,
            finishedAtMillis = 5_000L,
            exercises = listOf(
                exercise(31, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(75.0, 8))),
            ),
        )
        val newerHeavySameDay = session(
            id = 7,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.HEAVY,
            finishedAtMillis = 7_000L,
            exercises = listOf(
                exercise(
                    41,
                    "Жим штанги",
                    "barbell-bench",
                    ExerciseType.WEIGHT_AND_REPS,
                    LoggedSet(2, SetResult.WeightAndReps(80.0, 6)),
                    LoggedSet(1, SetResult.WeightAndReps(80.0, 8)),
                ),
                exercise(42, "Подтягивания", "pull-up", ExerciseType.REPS, LoggedSet(1, SetResult.Reps(10))),
                exercise(43, "Планка", "plank", ExerciseType.DURATION, LoggedSet(1, SetResult.Duration(60))),
                exercise(44, "Гребля", "rowing", ExerciseType.DISTANCE, LoggedSet(1, SetResult.Distance(1200.0))),
            ),
        )

        val suggestions = resolveFirstSetSuggestions(
            currentHeavy,
            listOf(completedLightSameDay, completedHeavyOtherDay, newerHeavySameDay, olderHeavySameDay),
        )
        assertEquals(
            mapOf(
                1L to SetResult.WeightAndReps(80.0, 8),
                2L to SetResult.Reps(10),
                3L to SetResult.Duration(60),
                4L to SetResult.Distance(1200.0),
            ),
            suggestions,
        )
    }

    @Test
    fun firstLightPassHasNoHistorySuggestionWhileRegularKeepsSameDayThenOtherDayFallback() {
        val currentLight = session(
            id = 20,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.LIGHT,
            finishedAtMillis = null,
            exercises = listOf(exercise(1, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS)),
        )
        val completedHeavy = session(
            id = 19,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.HEAVY,
            finishedAtMillis = 19_000L,
            exercises = listOf(
                exercise(11, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(85.0, 8))),
            ),
        )
        val completedRegularSameDay = session(
            id = 18,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = 18_000L,
            exercises = listOf(
                exercise(12, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(77.5, 10))),
            ),
        )

        // First run of LIGHT has no LIGHT history -> empty map so planned light target applies.
        assertTrue(resolveFirstSetSuggestions(currentLight, listOf(completedHeavy, completedRegularSameDay)).isEmpty())

        // Regular program: same day first (by trainingDayId or legacy dayName+program), then other regular day, ignoring HEAVY/LIGHT.
        val currentRegular = session(
            id = 21,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(1, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS),
                exercise(2, "Присед", "barbell-squat", ExerciseType.WEIGHT_AND_REPS),
                exercise(3, "Тяга в наклоне", "barbell-row", ExerciseType.WEIGHT_AND_REPS),
            ),
        )
        val completedLightOtherDay = session(
            id = 20,
            programId = 2L,
            trainingDayId = 200L,
            dayName = "День Б",
            weekVariant = WeekVariant.LIGHT,
            finishedAtMillis = 20_000L,
            exercises = listOf(
                exercise(21, "Присед", "barbell-squat", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(50.0, 12))),
            ),
        )
        val completedRegularOtherDay = session(
            id = 17,
            programId = 2L,
            trainingDayId = 200L,
            dayName = "День Б",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = 17_000L,
            exercises = listOf(
                exercise(22, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(99.0, 5))),
                exercise(23, "Присед", "barbell-squat", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(100.0, 8))),
            ),
        )
        val legacyRegularSameDay = session(
            id = 16,
            programId = null,
            trainingDayId = null,
            dayName = "День А",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = 16_000L,
            exercises = listOf(
                exercise(24, "Тяга в наклоне", "barbell-row", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(70.0, 10))),
            ),
        )

        val regularSuggestions = resolveFirstSetSuggestions(
            currentRegular,
            listOf(completedLightOtherDay, completedHeavy, completedRegularSameDay, completedRegularOtherDay, legacyRegularSameDay),
        )
        assertEquals(
            mapOf(
                1L to SetResult.WeightAndReps(77.5, 10),
                2L to SetResult.WeightAndReps(100.0, 8),
                3L to SetResult.WeightAndReps(70.0, 10),
            ),
            regularSuggestions,
        )
    }

    @Test
    fun temporarilyReplacedExerciseInAlternatingWeekSearchesSameVariantAcrossDaysByCatalogOrNormalizedName() {
        val replacedCatalog = exercise(
            id = 1,
            name = "Жим гантелей",
            catalogExerciseId = "dumbbell-bench",
            type = ExerciseType.WEIGHT_AND_REPS,
            originalExercise = OriginalWorkoutExercise("barbell-bench", "Жим штанги", ExerciseType.WEIGHT_AND_REPS),
        )
        val replacedLegacyCustom = exercise(
            id = 2,
            name = "  Жим лёжа узким  ",
            catalogExerciseId = null,
            type = ExerciseType.WEIGHT_AND_REPS,
            originalExercise = OriginalWorkoutExercise("dips", "Брусья", ExerciseType.WEIGHT_AND_REPS),
        )
        val untouchedSlot = exercise(
            id = 3,
            name = "Жим гантелей",
            catalogExerciseId = "dumbbell-bench",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val currentLight = session(
            id = 30,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.LIGHT,
            finishedAtMillis = null,
            exercises = listOf(replacedCatalog, replacedLegacyCustom, untouchedSlot),
        )

        val otherProgramHeavy = session(
            id = 29,
            programId = 2L,
            trainingDayId = 300L,
            dayName = "Грудь",
            weekVariant = WeekVariant.HEAVY,
            finishedAtMillis = 29_000L,
            exercises = listOf(
                exercise(31, "Жим гантелей", "dumbbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(34.0, 8))),
                exercise(32, "жим лежа узким", null, ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(75.0, 6))),
            ),
        )
        val otherProgramLight = session(
            id = 28,
            programId = 2L,
            trainingDayId = 300L,
            dayName = "Грудь",
            weekVariant = WeekVariant.LIGHT,
            finishedAtMillis = 28_000L,
            exercises = listOf(
                exercise(41, "Жим гантелей", "dumbbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(24.0, 10))),
                exercise(42, "жим лежа узким", null, ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(55.0, 10))),
            ),
        )
        val otherProgramRegular = session(
            id = 27,
            programId = 3L,
            trainingDayId = 400L,
            dayName = "Верх",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = 27_000L,
            exercises = listOf(
                exercise(51, "Жим гантелей", "dumbbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(30.0, 10))),
            ),
        )

        val suggestions = resolveFirstSetSuggestions(
            currentLight,
            listOf(otherProgramHeavy, otherProgramLight, otherProgramRegular),
        )

        // Replaced slots pull from LIGHT across any day/program (never HEAVY/REGULAR); untouched slot stays strictly scoped to Day 100.
        assertEquals(
            mapOf(
                1L to SetResult.WeightAndReps(24.0, 10),
                2L to SetResult.WeightAndReps(55.0, 10),
            ),
            suggestions,
        )
    }

    @Test
    fun firstSetSuggestionsStrictlyExcludeCompletedLightenedSessions() {
        val current = session(
            id = 40,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.HEAVY,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(1, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS),
                exercise(2, "Тяга в наклоне", "barbell-row", ExerciseType.WEIGHT_AND_REPS),
            ),
        )
        val recentLightened = session(
            id = 39,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.HEAVY,
            finishedAtMillis = 39_000L,
            isLightened = true,
            exercises = listOf(
                exercise(11, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(70.0, 6))),
                exercise(12, "Тяга в наклоне", "barbell-row", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(50.0, 6))),
            ),
        )
        val olderNormal = session(
            id = 38,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.HEAVY,
            finishedAtMillis = 38_000L,
            isLightened = false,
            exercises = listOf(
                exercise(21, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(85.0, 8))),
            ),
        )

        // Bench falls back to older normal session (85x8); row had only a lightened session so stays empty.
        assertEquals(
            mapOf(1L to SetResult.WeightAndReps(85.0, 8)),
            resolveFirstSetSuggestions(current, listOf(recentLightened, olderNormal)),
        )
    }

    @Test
    fun exercisesWithNormalHistoryIgnoresLightenedAndEmptySetsButCountsHeavyHistoryOnFirstLightWeek() {
        val currentLight = session(
            id = 50,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.LIGHT,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(1, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS),
                exercise(2, "Присед", "barbell-squat", ExerciseType.WEIGHT_AND_REPS),
                exercise(3, "  Жим лёжа узким  ", null, ExerciseType.WEIGHT_AND_REPS),
                exercise(4, "Отжимания", null, ExerciseType.WEIGHT_AND_REPS),
            ),
        )
        val completedHeavyNormal = session(
            id = 49,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.HEAVY,
            finishedAtMillis = 49_000L,
            isLightened = false,
            exercises = listOf(
                exercise(11, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(80.0, 8))),
                exercise(12, "Жим лежа узким", null, ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(60.0, 10))),
                // Wrong exercise type must not count as normal history for WEIGHT_AND_REPS slot #4.
                exercise(13, "Отжимания", null, ExerciseType.REPS, LoggedSet(1, SetResult.Reps(15))),
            ),
        )
        val completedLightenedOnly = session(
            id = 48,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.HEAVY,
            finishedAtMillis = 48_000L,
            isLightened = true,
            exercises = listOf(
                exercise(21, "Присед", "barbell-squat", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(90.0, 6))),
            ),
        )
        val completedEmptySets = session(
            id = 47,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = 47_000L,
            isLightened = false,
            exercises = listOf(
                exercise(31, "Присед", "barbell-squat", ExerciseType.WEIGHT_AND_REPS),
            ),
        )

        assertEquals(
            setOf(1L, 3L),
            resolveExercisesWithNormalHistory(
                currentLight,
                listOf(completedHeavyNormal, completedLightenedOnly, completedEmptySets),
            ),
        )
    }

    @Test
    fun namedVariantWithoutOwnHistoryUsesBaseVariantReferenceHintAcrossAllExerciseTypesWithoutAutoFill() {
        val current = session(
            id = 50,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(1, "Жим штанги (узкий хват)", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, catalogVariantId = "barbell-bench:close-grip"),
                exercise(2, "Подтягивания (обратный хват)", "pull-up", ExerciseType.REPS, catalogVariantId = "pull-up:chin-up"),
                exercise(3, "Планка (на одной руке)", "plank", ExerciseType.DURATION, catalogVariantId = "plank:one-arm"),
                exercise(4, "Гребля (высокий темп)", "rowing", ExerciseType.DISTANCE, catalogVariantId = "rowing:sprint"),
            ),
        )
        val completedBase = session(
            id = 49,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = 49_000L,
            exercises = listOf(
                exercise(11, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(80.0, 8)), catalogVariantId = "barbell-bench:base"),
                exercise(12, "Подтягивания", "pull-up", ExerciseType.REPS, LoggedSet(1, SetResult.Reps(12)), catalogVariantId = "pull-up:base"),
                exercise(13, "Планка", "plank", ExerciseType.DURATION, LoggedSet(1, SetResult.Duration(60)), catalogVariantId = "plank:base"),
                exercise(14, "Гребля", "rowing", ExerciseType.DISTANCE, LoggedSet(1, SetResult.Distance(1500.0)), catalogVariantId = "rowing:base"),
            ),
        )

        // Base variant history must NOT auto-fill suggestions or mark named variant as having own normal history.
        assertTrue(resolveFirstSetSuggestions(current, listOf(completedBase)).isEmpty())
        assertTrue(resolveExercisesWithNormalHistory(current, listOf(completedBase)).isEmpty())

        assertEquals(
            mapOf(
                1L to VariantReferenceHint("Жим штанги", isFromBaseVariant = true, SetResult.WeightAndReps(80.0, 8)),
                2L to VariantReferenceHint("Подтягивания", isFromBaseVariant = true, SetResult.Reps(12)),
                3L to VariantReferenceHint("Планка", isFromBaseVariant = true, SetResult.Duration(60)),
                4L to VariantReferenceHint("Гребля", isFromBaseVariant = true, SetResult.Distance(1500.0)),
            ),
            resolveVariantReferenceHints(current, listOf(completedBase)),
        )
    }

    @Test
    fun referenceHintFallsBackToMostRecentNamedVariantOfSameExerciseAndNeverUsesOtherExercises() {
        val current = session(
            id = 60,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(1, "Жим штанги (пауза)", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, catalogVariantId = "barbell-bench:paused"),
                exercise(2, "Присед (фронтальный)", "barbell-squat", ExerciseType.WEIGHT_AND_REPS, catalogVariantId = "barbell-squat:front"),
            ),
        )
        val olderNamed = session(
            id = 58,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = 58_000L,
            exercises = listOf(
                exercise(11, "Жим штанги (узкий)", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(70.0, 8)), catalogVariantId = "barbell-bench:close"),
            ),
        )
        val newerNamed = session(
            id = 59,
            programId = 1L,
            trainingDayId = 200L,
            dayName = "День Б",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = 59_000L,
            exercises = listOf(
                exercise(12, "Жим штанги (широкий)", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(82.5, 6)), catalogVariantId = "barbell-bench:wide"),
                exercise(13, "Жим ногами", "leg-press", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(180.0, 10)), catalogVariantId = "leg-press:base"),
            ),
        )

        val hints = resolveVariantReferenceHints(current, listOf(olderNamed, newerNamed))
        assertEquals(
            mapOf(
                1L to VariantReferenceHint("Жим штанги (широкий)", isFromBaseVariant = false, SetResult.WeightAndReps(82.5, 6)),
            ),
            hints,
        )
    }

    @Test
    fun referenceHintDisappearsOnceCurrentVariantHasOwnHistory() {
        val current = session(
            id = 70,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(1, "Жим штанги (узкий)", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, catalogVariantId = "barbell-bench:close"),
            ),
        )
        val baseHistory = session(
            id = 68,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = 68_000L,
            exercises = listOf(
                exercise(11, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(85.0, 8)), catalogVariantId = "barbell-bench:base"),
            ),
        )
        val ownHistory = session(
            id = 69,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "День А",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = 69_000L,
            exercises = listOf(
                exercise(12, "Жим штанги (узкий)", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(72.5, 10)), catalogVariantId = "barbell-bench:close"),
            ),
        )

        assertTrue(resolveVariantReferenceHints(current, listOf(ownHistory, baseHistory)).isEmpty())
        assertEquals(
            mapOf(1L to SetResult.WeightAndReps(72.5, 10)),
            resolveFirstSetSuggestions(current, listOf(ownHistory, baseHistory)),
        )
        assertEquals(
            setOf(1L),
            resolveExercisesWithNormalHistory(current, listOf(ownHistory, baseHistory)),
        )
    }

    @Test
    fun suggestionsIgnoreIncompatibleSnapshotsAndUseCompatiblePastSlot() {
        val fullWeightMachine = WorkoutExerciseSnapshot(
            exerciseName = "Жим ногами",
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
            isPerSideSet = false,
            machineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
        )
        val platesOnlyMachine = fullWeightMachine.copy(
            machineStartingResistanceMode = MachineStartingResistanceMode.PLATES_ONLY,
        )
        val perSideMachine = fullWeightMachine.copy(isPerSideSet = true)
        val totalWeightMethod = fullWeightMachine.copy(
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        )

        val current = session(
            id = 20,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "Ноги",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 1,
                    name = "Жим ногами",
                    catalogExerciseId = "leg-press",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    catalogVariantId = "leg-press:base",
                    snapshot = fullWeightMachine,
                ),
            ),
        )
        val incompatibleNewer = session(
            id = 19,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "Ноги",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = 19_000L,
            exercises = listOf(
                exercise(
                    id = 11,
                    name = "Жим ногами",
                    catalogExerciseId = "leg-press",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    LoggedSet(1, SetResult.WeightAndReps(100.0, 10)),
                    catalogVariantId = "leg-press:base",
                    snapshot = platesOnlyMachine,
                ),
                exercise(
                    id = 12,
                    name = "Жим ногами",
                    catalogExerciseId = "leg-press",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    LoggedSet(1, SetResult.WeightAndReps(90.0, 10)),
                    catalogVariantId = "leg-press:base",
                    snapshot = perSideMachine,
                ),
                exercise(
                    id = 13,
                    name = "Жим ногами",
                    catalogExerciseId = "leg-press",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    LoggedSet(1, SetResult.WeightAndReps(110.0, 10)),
                    catalogVariantId = "leg-press:base",
                    snapshot = totalWeightMethod,
                ),
            ),
        )
        val compatibleOlder = session(
            id = 18,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "Ноги",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = 18_000L,
            exercises = listOf(
                exercise(
                    id = 21,
                    name = "Жим ногами",
                    catalogExerciseId = "leg-press",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    LoggedSet(1, SetResult.WeightAndReps(140.0, 12)),
                    catalogVariantId = "leg-press:base",
                    snapshot = fullWeightMachine,
                ),
            ),
        )

        assertEquals(
            mapOf(1L to SetResult.WeightAndReps(140.0, 12)),
            resolveFirstSetSuggestions(current, listOf(incompatibleNewer, compatibleOlder)),
        )
        assertTrue(
            resolveExercisesWithNormalHistory(current, listOf(incompatibleNewer)).isEmpty(),
        )
    }

    @Test
    fun overlappingSlotsUseLatestFinishedSessionAndLastSlotInOrder() {
        val current = session(
            id = 30,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "Верх",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(1, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, catalogVariantId = "barbell-bench:base"),
            ),
        )
        val olderSession = session(
            id = 25,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "Верх",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = 5_000L,
            exercises = listOf(
                exercise(10, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(60.0, 8)), catalogVariantId = "barbell-bench:base"),
            ),
        )
        val newerSessionWithOverlappingSlots = session(
            id = 26,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "Верх",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = 9_000L,
            exercises = listOf(
                exercise(20, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(70.0, 8)), catalogVariantId = "barbell-bench:base"),
                exercise(21, "Жим штанги", "barbell-bench", ExerciseType.WEIGHT_AND_REPS, LoggedSet(1, SetResult.WeightAndReps(75.0, 10)), catalogVariantId = "barbell-bench:base"),
            ),
        )

        // Pass older before newer to verify sorting by finishedAtMillis DESC, and verify last slot in newer session wins.
        assertEquals(
            mapOf(1L to SetResult.WeightAndReps(75.0, 10)),
            resolveFirstSetSuggestions(current, listOf(olderSession, newerSessionWithOverlappingSlots)),
        )
    }

    @Test
    fun lightenedAssistanceSessionKeepsSuggestionAndDoesNotAffectFutureSuggestions() {
        val assistanceSnapshot = WorkoutExerciseSnapshot(
            exerciseName = "Подтягивания в гравитроне",
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
        )
        val normalPast = session(
            id = 1,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "Спина",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = 1_000L,
            exercises = listOf(
                exercise(
                    id = 10,
                    name = "Подтягивания в гравитроне",
                    catalogExerciseId = "pull-up",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    LoggedSet(1, SetResult.WeightAndReps(30.0, 10)),
                    catalogVariantId = "pull-up:gravitron",
                    snapshot = assistanceSnapshot,
                ),
            ),
        )
        val currentLightened = session(
            id = 2,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "Спина",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = null,
            isLightened = true,
            exercises = listOf(
                exercise(
                    id = 20,
                    name = "Подтягивания в гравитроне",
                    catalogExerciseId = "pull-up",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    catalogVariantId = "pull-up:gravitron",
                    snapshot = assistanceSnapshot,
                ),
            ),
        )
        val completedLightened = currentLightened.copy(
            summary = currentLightened.summary.copy(finishedAtMillis = 2_000L),
            exercises = listOf(
                exercise(
                    id = 20,
                    name = "Подтягивания в гравитроне",
                    catalogExerciseId = "pull-up",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    LoggedSet(1, SetResult.WeightAndReps(45.0, 8)),
                    catalogVariantId = "pull-up:gravitron",
                    snapshot = assistanceSnapshot,
                ),
            ),
        )
        val futureNormal = session(
            id = 3,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "Спина",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 30,
                    name = "Подтягивания в гравитроне",
                    catalogExerciseId = "pull-up",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    catalogVariantId = "pull-up:gravitron",
                    snapshot = assistanceSnapshot,
                ),
            ),
        )

        assertEquals(
            mapOf(20L to SetResult.WeightAndReps(30.0, 10)),
            resolveFirstSetSuggestions(currentLightened, listOf(normalPast)),
        )
        assertEquals(
            mapOf(30L to SetResult.WeightAndReps(30.0, 10)),
            resolveFirstSetSuggestions(futureNormal, listOf(completedLightened, normalPast)),
        )
    }

    @Test
    fun migratedNullSnapshotWeightAndRepsIsCompatibleWithTotalWeightSnapshot() {
        val totalWeightSnapshot = WorkoutExerciseSnapshot(
            exerciseName = "Жим штанги лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        )
        val current = session(
            id = 40,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "Грудь",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 1,
                    name = "Жим штанги лёжа",
                    catalogExerciseId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    catalogVariantId = "bench:base",
                    snapshot = totalWeightSnapshot,
                ),
            ),
        )
        val legacyPreV16Session = session(
            id = 39,
            programId = 1L,
            trainingDayId = 100L,
            dayName = "Грудь",
            weekVariant = WeekVariant.REGULAR,
            finishedAtMillis = 10_000L,
            exercises = listOf(
                exercise(
                    id = 10,
                    name = "Жим штанги лёжа",
                    catalogExerciseId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    LoggedSet(1, SetResult.WeightAndReps(80.0, 8)),
                    catalogVariantId = null,
                    snapshot = null,
                ),
            ),
        )

        assertEquals(
            mapOf(1L to SetResult.WeightAndReps(80.0, 8)),
            resolveFirstSetSuggestions(current, listOf(legacyPreV16Session)),
        )
        assertEquals(setOf(1L), resolveExercisesWithNormalHistory(current, listOf(legacyPreV16Session)))
    }

    private fun session(
        id: Long,
        programId: Long?,
        trainingDayId: Long?,
        dayName: String,
        weekVariant: WeekVariant,
        finishedAtMillis: Long?,
        exercises: List<WorkoutExercise>,
        programName: String = "Силовая",
        isLightened: Boolean = false,
    ) = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = programName,
            dayName = dayName,
            finishedAtMillis = finishedAtMillis,
            programId = programId,
            trainingDayId = trainingDayId,
            weekVariant = weekVariant,
            isLightened = isLightened,
        ),
        exercises = exercises,
    )

    private fun exercise(
        id: Long,
        name: String,
        catalogExerciseId: String?,
        type: ExerciseType,
        vararg sets: LoggedSet,
        originalExercise: OriginalWorkoutExercise? = null,
        catalogVariantId: String? = null,
        snapshot: WorkoutExerciseSnapshot? = null,
    ) = WorkoutExercise(
        id = id,
        name = name,
        sets = sets.toList(),
        catalogExerciseId = catalogExerciseId,
        type = type,
        originalExercise = originalExercise,
        catalogVariantId = catalogVariantId,
        snapshot = snapshot,
    )
}
