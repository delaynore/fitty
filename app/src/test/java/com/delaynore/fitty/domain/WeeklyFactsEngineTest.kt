package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class WeeklyFactsEngineTest {
    private val utc: ZoneId = ZoneId.of("UTC")
    private val weekStart: LocalDate = LocalDate.of(2026, 3, 2) // Monday

    @Test
    fun emptyWeekReturnsNoFacts() {
        val result = calculateWeeklyFacts(
            completedWorkouts = emptyList(),
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 8),
            zoneId = utc,
        )

        assertTrue(result.isEmpty)
        assertTrue(result.summaryFacts.isEmpty())
        assertTrue(result.allFacts.isEmpty())
        assertFalse(result.hasMoreFacts)
    }

    @Test
    fun firstWorkoutWithSixExercisesAndTwoMusclesShowsMusclesAndVarietyWithoutLongestWorkout() {
        val session = workout(
            id = 1L,
            dayName = "Полное тело",
            date = LocalDate.of(2026, 3, 2),
            durationMinutes = 55,
            exercises = listOf(
                weightedExercise(1, "Жим лёжа", "bench", MuscleId.CHEST, sets = 4),
                weightedExercise(2, "Разводка", "fly", MuscleId.CHEST, sets = 3),
                weightedExercise(3, "Тяга в наклоне", "row", MuscleId.BACK, sets = 3),
                weightedExercise(4, "Приседания", "squat", MuscleId.QUADRICEPS, sets = 3),
                weightedExercise(5, "Жим стоя", "ohp", MuscleId.SHOULDERS, sets = 2),
                weightedExercise(6, "Сгибания на бицепс", "curl", MuscleId.BICEPS, sets = 2),
            ),
        )

        val result = calculateWeeklyFacts(
            completedWorkouts = listOf(session),
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 8),
            zoneId = utc,
        )

        val kinds = result.allFacts.map(WeeklyFact::kind)
        assertEquals(
            listOf(
                WeeklyFactKind.PRIMARY_MUSCLES_DISTRIBUTION,
                WeeklyFactKind.EXERCISE_VARIETY,
                WeeklyFactKind.FUN_COMPARISON,
            ),
            kinds,
        )
        assertFalse(WeeklyFactKind.LONGEST_WORKOUT in kinds)
        assertFalse(WeeklyFactKind.MOST_FREQUENT_EXERCISE in kinds)
        assertEquals(3, result.summaryFacts.size)
        assertFalse(result.hasMoreFacts)
        assertTrue(result.allFacts.all { it.details.summary.isNotBlank() && it.details.lines.isNotEmpty() })
    }

    @Test
    fun twoWorkoutsWithSameCanonicalExerciseAndKnownDurationProduceAllFourFactsOrderedByCategoryPriority() {
        val workout1 = workout(
            id = 1L,
            dayName = "День A",
            date = LocalDate.of(2026, 3, 2), // Monday
            durationMinutes = 45,
            exercises = listOf(
                weightedExercise(1, "Жим лёжа (штанга)", "bench", MuscleId.CHEST, sets = 4, snapshotName = "Жим лёжа"),
                // Duplicate canonical exercise in the same workout still counts once for frequency
                weightedExercise(2, "Жим лёжа (гантели)", "bench", MuscleId.CHEST, sets = 2, snapshotName = "Жим лёжа"),
                weightedExercise(3, "Тяга штанги", "row", MuscleId.BACK, sets = 3),
                weightedExercise(4, "Присед", "squat", MuscleId.QUADRICEPS, sets = 3),
            ),
        )
        val workout2 = workout(
            id = 2L,
            dayName = "День B",
            date = LocalDate.of(2026, 3, 4), // Wednesday
            durationMinutes = 70,
            exercises = listOf(
                weightedExercise(5, "Жим лёжа на скамье", "bench", MuscleId.CHEST, sets = 3, snapshotName = "Жим лёжа"),
                weightedExercise(6, "Жим стоя", "ohp", MuscleId.SHOULDERS, sets = 3),
                weightedExercise(7, "Сгибания", "curl", MuscleId.BICEPS, sets = 2),
            ),
        )

        val result = calculateWeeklyFacts(
            completedWorkouts = listOf(workout1, workout2),
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 8),
            zoneId = utc,
        )

        assertEquals(
            listOf(
                WeeklyFactKind.MOST_FREQUENT_EXERCISE,
                WeeklyFactKind.PRIMARY_MUSCLES_DISTRIBUTION,
                WeeklyFactKind.LONGEST_WORKOUT,
                WeeklyFactKind.EXERCISE_VARIETY,
                WeeklyFactKind.FUN_COMPARISON,
            ),
            result.allFacts.map(WeeklyFact::kind),
        )
        assertEquals(3, result.summaryFacts.size)
        assertTrue(result.hasMoreFacts)
        assertEquals(
            listOf(
                WeeklyFactCategory.EXERCISE_FREQUENCY,
                WeeklyFactCategory.MUSCLES,
                WeeklyFactCategory.TIME,
            ),
            result.summaryFacts.map(WeeklyFact::category),
        )

        val freqFact = result.allFacts.first { it.kind == WeeklyFactKind.MOST_FREQUENT_EXERCISE }
        assertTrue(freqFact.title.contains("Жим лёжа"))
        assertTrue(freqFact.body.contains("2"))

        val longestFact = result.allFacts.first { it.kind == WeeklyFactKind.LONGEST_WORKOUT }
        assertTrue(longestFact.body.contains("1 ч 10 мин"))
    }

    @Test
    fun twoTiedLeadersAreBothNamedWhileThreeOrMoreTiedLeadersAreSkipped() {
        val twoTiesWorkouts = listOf(
            workout(
                id = 1L,
                dayName = "A",
                date = LocalDate.of(2026, 3, 2),
                durationMinutes = 40,
                exercises = listOf(
                    weightedExercise(1, "Жим лёжа", "bench", MuscleId.CHEST, sets = 3),
                    weightedExercise(2, "Тяга", "row", MuscleId.BACK, sets = 3),
                ),
            ),
            workout(
                id = 2L,
                dayName = "B",
                date = LocalDate.of(2026, 3, 4),
                durationMinutes = 50,
                exercises = listOf(
                    weightedExercise(3, "Жим лёжа", "bench", MuscleId.CHEST, sets = 3),
                    weightedExercise(4, "Тяга", "row", MuscleId.BACK, sets = 3),
                ),
            ),
        )

        val twoTiesResult = calculateWeeklyFacts(
            completedWorkouts = twoTiesWorkouts,
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 8),
            zoneId = utc,
        )
        val freqTwo = twoTiesResult.allFacts.first { it.kind == WeeklyFactKind.MOST_FREQUENT_EXERCISE }
        assertTrue(freqTwo.title.contains("Жим лёжа") && freqTwo.title.contains("Тяга"))

        val muscleTwo = twoTiesResult.allFacts.first { it.kind == WeeklyFactKind.PRIMARY_MUSCLES_DISTRIBUTION }
        assertTrue(muscleTwo.title.contains("Грудь") && muscleTwo.title.contains("Спина"))

        val threeTiesWorkouts = listOf(
            workout(
                id = 3L,
                dayName = "A",
                date = LocalDate.of(2026, 3, 2),
                durationMinutes = 40,
                exercises = listOf(
                    weightedExercise(1, "Жим лёжа", "bench", MuscleId.CHEST, sets = 3),
                    weightedExercise(2, "Тяга", "row", MuscleId.BACK, sets = 3),
                    weightedExercise(3, "Присед", "squat", MuscleId.QUADRICEPS, sets = 3),
                ),
            ),
            workout(
                id = 4L,
                dayName = "B",
                date = LocalDate.of(2026, 3, 4),
                durationMinutes = 50,
                exercises = listOf(
                    weightedExercise(4, "Жим лёжа", "bench", MuscleId.CHEST, sets = 3),
                    weightedExercise(5, "Тяга", "row", MuscleId.BACK, sets = 3),
                    weightedExercise(6, "Присед", "squat", MuscleId.QUADRICEPS, sets = 3),
                ),
            ),
        )

        val threeTiesResult = calculateWeeklyFacts(
            completedWorkouts = threeTiesWorkouts,
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 8),
            zoneId = utc,
        )
        val threeKinds = threeTiesResult.allFacts.map(WeeklyFact::kind)
        assertFalse(WeeklyFactKind.MOST_FREQUENT_EXERCISE in threeKinds)
        assertFalse(WeeklyFactKind.PRIMARY_MUSCLES_DISTRIBUTION in threeKinds)
    }

    @Test
    fun incompleteCurrentWeekUsesInProgressWordingWhilePastWeekUsesCompletedWording() {
        val session = workout(
            id = 1L,
            dayName = "День A",
            date = LocalDate.of(2026, 3, 2),
            durationMinutes = 50,
            exercises = listOf(
                weightedExercise(1, "Жим", "bench", MuscleId.CHEST, sets = 4),
                weightedExercise(2, "Тяга", "row", MuscleId.BACK, sets = 3),
                weightedExercise(3, "Присед", "squat", MuscleId.QUADRICEPS, sets = 2),
                weightedExercise(4, "Жим стоя", "ohp", MuscleId.SHOULDERS, sets = 2),
                weightedExercise(5, "Бицепс", "curl", MuscleId.BICEPS, sets = 2),
            ),
        )

        val inProgress = calculateWeeklyFacts(
            completedWorkouts = listOf(session),
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 4), // Wednesday of same week
            zoneId = utc,
        )
        assertTrue(inProgress.isIncompleteCurrentWeek)
        val inProgressVariety = inProgress.allFacts.first { it.kind == WeeklyFactKind.EXERCISE_VARIETY }
        assertTrue(inProgressVariety.body.contains("Пока на этой неделе"))

        val past = calculateWeeklyFacts(
            completedWorkouts = listOf(session),
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 12), // Next week
            zoneId = utc,
        )
        assertFalse(past.isIncompleteCurrentWeek)
        val pastVariety = past.allFacts.first { it.kind == WeeklyFactKind.EXERCISE_VARIETY }
        assertTrue(pastVariety.body.contains("За неделю"))
    }

    @Test
    fun repeatInPreviousTwoWeeksDemotesFactInFavorOfAlternativesAndRemainsDeterministic() {
        val prevWeek = weekStart.minusWeeks(1)
        val prevWorkouts = listOf(
            workout(
                id = 10L,
                dayName = "A",
                date = prevWeek,
                durationMinutes = 40,
                exercises = listOf(
                    weightedExercise(1, "Жим лёжа", "bench", MuscleId.CHEST, sets = 4),
                    weightedExercise(2, "Тяга", "row", MuscleId.BACK, sets = 2),
                ),
            ),
            workout(
                id = 11L,
                dayName = "B",
                date = prevWeek.plusDays(2),
                durationMinutes = 45,
                exercises = listOf(
                    weightedExercise(3, "Жим лёжа", "bench", MuscleId.CHEST, sets = 3),
                ),
            ),
        )
        // Current week has all 4 facts: MOST_FREQUENT_EXERCISE (bench), PRIMARY_MUSCLES (CHEST),
        // LONGEST_WORKOUT, EXERCISE_VARIETY.
        // In prevWeek, MOST_FREQUENT_EXERCISE (bench), PRIMARY_MUSCLES (CHEST), LONGEST_WORKOUT were in summary!
        // So in target week, EXERCISE_VARIETY is NOT repeated and must be promoted to #1!
        val currentWorkouts = listOf(
            workout(
                id = 20L,
                dayName = "A",
                date = weekStart,
                durationMinutes = 45,
                exercises = listOf(
                    weightedExercise(1, "Жим лёжа", "bench", MuscleId.CHEST, sets = 4),
                    weightedExercise(2, "Тяга", "row", MuscleId.BACK, sets = 3),
                    weightedExercise(3, "Присед", "squat", MuscleId.QUADRICEPS, sets = 2),
                ),
            ),
            workout(
                id = 21L,
                dayName = "B",
                date = weekStart.plusDays(2),
                durationMinutes = 65,
                exercises = listOf(
                    weightedExercise(4, "Жим лёжа", "bench", MuscleId.CHEST, sets = 3),
                    weightedExercise(5, "Жим стоя", "ohp", MuscleId.SHOULDERS, sets = 2),
                    weightedExercise(6, "Бицепс", "curl", MuscleId.BICEPS, sets = 2),
                ),
            ),
        )
        val allWorkouts = prevWorkouts + currentWorkouts

        val run1 = calculateWeeklyFacts(
            completedWorkouts = allWorkouts,
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 8),
            zoneId = utc,
        )
        val run2 = calculateWeeklyFacts(
            completedWorkouts = allWorkouts.reversed(),
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 8),
            zoneId = utc,
        )

        assertEquals(run1, run2)
        assertEquals(WeeklyFactKind.EXERCISE_VARIETY, run1.summaryFacts.first().kind)
        assertFalse(run1.summaryFacts.first().isDemotedByRepeat)
        assertTrue(run1.allFacts.first { it.kind == WeeklyFactKind.MOST_FREQUENT_EXERCISE }.isDemotedByRepeat)
    }

    @Test
    fun semanticDeduplicationKeepsHigherPriorityFactForSameObject() {
        val highPriority = WeeklyFact(
            id = "unusual:bench",
            kind = WeeklyFactKind.MOST_FREQUENT_EXERCISE,
            category = WeeklyFactCategory.UNUSUAL_EVENT,
            title = "Возвращение к жиму",
            body = "Тест",
            details = WeeklyFactDetails("Детали", listOf("Строка 1")),
            dedupKeys = setOf("exercise:id:bench"),
            repeatKey = "UNUSUAL:id:bench",
        )
        val lowerPriority = WeeklyFact(
            id = "freq:bench",
            kind = WeeklyFactKind.MOST_FREQUENT_EXERCISE,
            category = WeeklyFactCategory.EXERCISE_FREQUENCY,
            title = "Чаще всего — Жим",
            body = "Тест",
            details = WeeklyFactDetails("Детали", listOf("Строка 1")),
            dedupKeys = setOf("exercise:id:bench"),
            repeatKey = "FREQ:id:bench",
        )

        val selected = selectWeeklyFacts(
            candidates = listOf(lowerPriority, highPriority),
            recentSummaryRepeatKeys = emptySet(),
        )

        assertEquals(listOf("unusual:bench"), selected.allFacts.map(WeeklyFact::id))
        assertEquals(listOf("unusual:bench"), selected.summaryFacts.map(WeeklyFact::id))
    }

    @Test
    fun semanticDeduplicationRunsByCategoryPriorityBeforeRepeatDemotion() {
        val trend = WeeklyFact(
            id = "trend:sets",
            kind = WeeklyFactKind.TREND_SEQUENTIAL,
            category = WeeklyFactCategory.TREND,
            title = "Подходы",
            body = "Тест",
            details = WeeklyFactDetails("Детали", listOf("Строка 1")),
            dedupKeys = setOf("metric:external_tonnage"),
            repeatKey = "TREND:tonnage",
        )
        val comparison = WeeklyFact(
            id = "fun:tonnage",
            kind = WeeklyFactKind.FUN_COMPARISON,
            category = WeeklyFactCategory.FUN_COMPARISON,
            title = "Сравнение",
            body = "Тест",
            details = WeeklyFactDetails("Детали", listOf("Строка 1")),
            dedupKeys = setOf("metric:external_tonnage"),
            repeatKey = "FUN_COMPARISON:car",
        )

        val selected = selectWeeklyFacts(
            candidates = listOf(comparison, trend),
            recentSummaryRepeatKeys = setOf("TREND:tonnage"),
        )

        assertEquals(listOf("trend:sets"), selected.allFacts.map(WeeklyFact::id))
        assertTrue(selected.allFacts.single().isDemotedByRepeat)
    }

    @Test
    fun twoWorkoutsTiedForLongestAreBothMentionedWithoutAction() {
        val sessions = listOf(
            workout(1L, "День A", weekStart, 60, listOf(weightedExercise(1, "Жим лёжа", "bench", MuscleId.CHEST, sets = 3))),
            workout(2L, "День B", weekStart.plusDays(2), 60, listOf(weightedExercise(2, "Тяга", "row", MuscleId.BACK, sets = 3))),
            workout(3L, "День C", weekStart.plusDays(4), 30, listOf(weightedExercise(3, "Присед", "squat", MuscleId.QUADRICEPS, sets = 3))),
        )

        val fact = calculateWeeklyFacts(sessions, weekStart, today = weekStart.plusDays(6), zoneId = utc)
            .allFacts.first { it.kind == WeeklyFactKind.LONGEST_WORKOUT }

        assertTrue(fact.body.contains("День A") && fact.body.contains("День B"))
        assertEquals(null, fact.action)
        assertTrue("workout:1" in fact.dedupKeys && "workout:2" in fact.dedupKeys)
    }

    @Test
    fun threeWorkoutsTiedForLongestSkipLongestFact() {
        val sessions = (0 until 3).map { index ->
            workout(
                id = index + 1L,
                dayName = "День $index",
                date = weekStart.plusDays(index * 2L),
                durationMinutes = 60,
                exercises = listOf(weightedExercise(index + 1L, "Жим лёжа", "bench", MuscleId.CHEST, sets = 3)),
            )
        }

        val result = calculateWeeklyFacts(sessions, weekStart, today = weekStart.plusDays(6), zoneId = utc)

        assertFalse(result.allFacts.any { it.kind == WeeklyFactKind.LONGEST_WORKOUT })
    }

    @Test
    fun forgottenTimerWorkoutIsExcludedFromLongestWorkout() {
        val sessions = listOf(
            workout(1L, "Забытый", weekStart, 9 * 60, listOf(weightedExercise(1, "Жим лёжа", "bench", MuscleId.CHEST, sets = 3))),
            workout(2L, "Обычная", weekStart.plusDays(2), 60, listOf(weightedExercise(2, "Тяга", "row", MuscleId.BACK, sets = 3))),
            workout(3L, "Короткая", weekStart.plusDays(4), 30, listOf(weightedExercise(3, "Присед", "squat", MuscleId.QUADRICEPS, sets = 3))),
        )

        val fact = calculateWeeklyFacts(sessions, weekStart, today = weekStart.plusDays(6), zoneId = utc)
            .allFacts.first { it.kind == WeeklyFactKind.LONGEST_WORKOUT }

        assertEquals(WeeklyFactAction.OpenWorkout(2L), fact.action)
        assertTrue(fact.body.contains("1 ч"))
    }

    @Test
    fun zeroSetWorkoutsDoNotCountAsActiveWorkouts() {
        val session = workout(1L, "Пустая", weekStart, 45, emptyList())

        val result = calculateWeeklyFacts(listOf(session), weekStart, today = weekStart.plusDays(6), zoneId = utc)

        assertTrue(result.isEmpty)
    }

    @Test
    fun nonCatalogExerciseFrequencyFactOpensDynamicsWithCanonicalKey() {
        fun adHoc(id: Long) = WorkoutExercise(
            id = id,
            name = "Свой жим",
            catalogExerciseId = null,
            type = ExerciseType.WEIGHT_AND_REPS,
            sets = listOf(LoggedSet(1, SetResult.WeightAndReps(50.0, 10))),
            snapshot = WorkoutExerciseSnapshot(exerciseName = "Свой жим"),
        )
        val sessions = listOf(
            workout(1L, "День A", weekStart, 45, listOf(adHoc(1))),
            workout(2L, "День B", weekStart.plusDays(2), 45, listOf(adHoc(2))),
        )

        val fact = calculateWeeklyFacts(sessions, weekStart, today = weekStart.plusDays(6), zoneId = utc)
            .allFacts.first { it.kind == WeeklyFactKind.MOST_FREQUENT_EXERCISE }

        assertEquals(WeeklyFactAction.OpenExercise(dynamicsExerciseKeyOf(adHoc(1))), fact.action)
    }

    @Test
    fun returningToExerciseAfterAtLeastFourFullWeeksProducesReturnFactAndDisplacesFrequencyWhileAllowingMuscleFact() {
        val fiveWeeksAgo = weekStart.minusWeeks(5)
        val priorSession = workout(
            id = 1L,
            dayName = "Старая",
            date = fiveWeeksAgo,
            durationMinutes = 45,
            exercises = listOf(
                weightedExercise(1, "Жим лёжа", "bench", MuscleId.CHEST, sets = 4),
            ),
        )
        // Recent workout 1 week ago hits CHEST via another exercise so CHEST is NOT returning, only "bench" is.
        val recentSession = workout(
            id = 2L,
            dayName = "Недавняя",
            date = weekStart.minusWeeks(1),
            durationMinutes = 45,
            exercises = listOf(
                weightedExercise(2, "Разводка", "fly", MuscleId.CHEST, sets = 3),
                weightedExercise(3, "Тяга штанги", "row", MuscleId.BACK, sets = 3),
            ),
        )
        // Target week: bench done twice (would normally be MOST_FREQUENT_EXERCISE), CHEST leads muscles.
        val target1 = workout(
            id = 3L,
            dayName = "День A",
            date = weekStart,
            durationMinutes = 45,
            exercises = listOf(
                weightedExercise(4, "Жим лёжа", "bench", MuscleId.CHEST, sets = 4),
                weightedExercise(5, "Тяга штанги", "row", MuscleId.BACK, sets = 2),
            ),
        )
        val target2 = workout(
            id = 4L,
            dayName = "День B",
            date = weekStart.plusDays(2),
            durationMinutes = 50,
            exercises = listOf(
                weightedExercise(6, "Жим лёжа", "bench", MuscleId.CHEST, sets = 4),
            ),
        )

        val result = calculateWeeklyFacts(
            completedWorkouts = listOf(priorSession, recentSession, target1, target2),
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 8),
            zoneId = utc,
        )

        val returnFact = result.allFacts.first { it.kind == WeeklyFactKind.EXERCISE_RETURN }
        assertEquals(WeeklyFactCategory.UNUSUAL_EVENT, returnFact.category)
        assertTrue(returnFact.title.contains("Жим лёжа"))
        assertTrue(returnFact.body.contains("5 недель"))
        assertEquals(WeeklyFactAction.OpenExercise("exercise:bench"), returnFact.action)
        assertTrue(returnFact.details.lines.any { it.contains("5 недель") })

        // Displaces MOST_FREQUENT_EXERCISE for bench, but keeps PRIMARY_MUSCLES_DISTRIBUTION for CHEST
        assertFalse(result.allFacts.any { it.kind == WeeklyFactKind.MOST_FREQUENT_EXERCISE })
        assertTrue(result.allFacts.any { it.kind == WeeklyFactKind.PRIMARY_MUSCLES_DISTRIBUTION })
        assertEquals(WeeklyFactKind.EXERCISE_RETURN, result.summaryFacts.first().kind)
    }

    @Test
    fun returningToMuscleAfterFourFullWeeksQualifiesWhileGapUnderFourWeeksDoesNot() {
        val exactFourWeeksAgo = weekStart.minusWeeks(4)
        val underFourWeeksAgo = weekStart.minusDays(27)

        val qualifyingHistory = listOf(
            workout(
                id = 1L,
                dayName = "Ноги",
                date = exactFourWeeksAgo,
                durationMinutes = 45,
                exercises = listOf(
                    weightedExercise(1, "Присед", "squat", MuscleId.QUADRICEPS, sets = 4),
                ),
            ),
            workout(
                id = 2L,
                dayName = "Ноги снова",
                date = weekStart,
                durationMinutes = 45,
                exercises = listOf(
                    weightedExercise(2, "Выпады", "lunge", MuscleId.QUADRICEPS, sets = 4),
                ),
            ),
        )

        val qualifying = calculateWeeklyFacts(
            completedWorkouts = qualifyingHistory,
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 8),
            zoneId = utc,
        )
        val muscleReturn = qualifying.allFacts.first { it.kind == WeeklyFactKind.MUSCLE_RETURN }
        assertEquals(WeeklyFactCategory.UNUSUAL_EVENT, muscleReturn.category)
        assertEquals(WeeklyFactAction.OpenMuscleMap(MuscleMapZone.QUADRICEPS), muscleReturn.action)
        assertTrue(muscleReturn.body.contains("4 недели"))

        val nonQualifyingHistory = listOf(
            workout(
                id = 10L,
                dayName = "Ноги",
                date = underFourWeeksAgo,
                durationMinutes = 45,
                exercises = listOf(
                    weightedExercise(1, "Присед", "squat", MuscleId.QUADRICEPS, sets = 4),
                ),
            ),
            workout(
                id = 11L,
                dayName = "Ноги снова",
                date = weekStart,
                durationMinutes = 45,
                exercises = listOf(
                    weightedExercise(2, "Выпады", "lunge", MuscleId.QUADRICEPS, sets = 4),
                ),
            ),
        )

        val nonQualifying = calculateWeeklyFacts(
            completedWorkouts = nonQualifyingHistory,
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 8),
            zoneId = utc,
        )
        assertFalse(nonQualifying.allFacts.any { it.kind == WeeklyFactKind.MUSCLE_RETURN })
    }

    @Test
    fun firstTimeExerciseRequiresAtLeastFourPreviousCompletedWorkouts() {
        val target = workout(
            id = 100L,
            dayName = "Новая",
            date = weekStart,
            durationMinutes = 45,
            exercises = listOf(
                weightedExercise(10, "Подтягивания", "pullup", MuscleId.BACK, sets = 3),
            ),
        )

        val threePrior = (1..3).map { i ->
            workout(
                id = i.toLong(),
                dayName = "База $i",
                date = weekStart.minusDays((i * 2).toLong()),
                durationMinutes = 45,
                exercises = listOf(
                    weightedExercise(i.toLong(), "Жим лёжа", "bench", MuscleId.CHEST, sets = 3),
                ),
            )
        }
        val underThreshold = calculateWeeklyFacts(
            completedWorkouts = threePrior + target,
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 8),
            zoneId = utc,
        )
        assertFalse(underThreshold.allFacts.any { it.kind == WeeklyFactKind.FIRST_TIME_EXERCISE })

        val fourPrior = threePrior + workout(
            id = 4L,
            dayName = "База 4",
            date = weekStart.minusDays(8),
            durationMinutes = 45,
            exercises = listOf(
                weightedExercise(4L, "Жим лёжа", "bench", MuscleId.CHEST, sets = 3),
            ),
        )
        val atThreshold = calculateWeeklyFacts(
            completedWorkouts = fourPrior + target,
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 8),
            zoneId = utc,
        )
        val firstFact = atThreshold.allFacts.first { it.kind == WeeklyFactKind.FIRST_TIME_EXERCISE }
        assertEquals(WeeklyFactCategory.UNUSUAL_EVENT, firstFact.category)
        assertTrue(firstFact.title.contains("Подтягивания"))
        assertEquals(WeeklyFactAction.OpenExercise("exercise:pullup"), firstFact.action)
        assertTrue(firstFact.details.lines.any { it.contains("4") })
    }

    @Test
    fun firstExercisePairRequiresFourPriorWorkoutsAndThreeSeparateOccurrencesEach() {
        val priorSessions = listOf(
            workout(1L, "A1", weekStart.minusDays(14), 45, listOf(weightedExercise(1, "Жим лёжа", "bench", MuscleId.CHEST, 3))),
            workout(2L, "A2", weekStart.minusDays(12), 45, listOf(weightedExercise(2, "Жим лёжа", "bench", MuscleId.CHEST, 3))),
            workout(3L, "A3", weekStart.minusDays(10), 45, listOf(weightedExercise(3, "Жим лёжа", "bench", MuscleId.CHEST, 3))),
            workout(4L, "B1", weekStart.minusDays(8), 45, listOf(weightedExercise(4, "Тяга штанги", "row", MuscleId.BACK, 3))),
            workout(5L, "B2", weekStart.minusDays(6), 45, listOf(weightedExercise(5, "Тяга штанги", "row", MuscleId.BACK, 3))),
            workout(6L, "B3", weekStart.minusDays(4), 45, listOf(weightedExercise(6, "Тяга штанги", "row", MuscleId.BACK, 3))),
        )
        val combinedTarget = workout(
            id = 7L,
            dayName = "Верх",
            date = weekStart,
            durationMinutes = 55,
            exercises = listOf(
                weightedExercise(7, "Жим лёжа", "bench", MuscleId.CHEST, 3),
                weightedExercise(8, "Тяга штанги", "row", MuscleId.BACK, 3),
            ),
        )

        val result = calculateWeeklyFacts(
            completedWorkouts = priorSessions + combinedTarget,
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 8),
            zoneId = utc,
        )
        val pairFact = result.allFacts.first { it.kind == WeeklyFactKind.FIRST_EXERCISE_PAIR }
        assertEquals(WeeklyFactCategory.UNUSUAL_EVENT, pairFact.category)
        assertTrue(pairFact.title.contains("Жим лёжа") && pairFact.title.contains("Тяга штанги"))
        assertEquals(WeeklyFactAction.OpenWorkout(7L), pairFact.action)
        assertTrue(pairFact.details.lines.any { it.contains("3") })

        // If one exercise only had 2 prior workouts, pair fact must NOT appear
        val insufficientPrior = priorSessions.dropLast(1)
        val noPairResult = calculateWeeklyFacts(
            completedWorkouts = insufficientPrior + combinedTarget,
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 8),
            zoneId = utc,
        )
        assertFalse(noPairResult.allFacts.any { it.kind == WeeklyFactKind.FIRST_EXERCISE_PAIR })
    }

    @Test
    fun unusualDayOfWeekAndTimeOfDayRequireEightWeekCoverageAndFourActiveWeeks() {
        // 8-week coverage: workouts on Mondays at 18:00 (evening) in weeks -8, -6, -4, -2 (4 active weeks)
        val priorWorkouts = listOf(8L, 6L, 4L, 2L).mapIndexed { index, weeksBack ->
            workoutAt(
                id = (index + 1).toLong(),
                dayName = "База",
                date = weekStart.minusWeeks(weeksBack), // Monday
                startHour = 18,
                durationMinutes = 45,
                exercises = listOf(weightedExercise(1, "Жим лёжа", "bench", MuscleId.CHEST, 3)),
            )
        }
        // Target week: Saturday at 07:30 (morning) -> both day of week and time of day are unusual
        val target = workoutAt(
            id = 50L,
            dayName = "Субботняя",
            date = weekStart.plusDays(5), // Saturday
            startHour = 7,
            durationMinutes = 45,
            exercises = listOf(weightedExercise(2, "Жим лёжа", "bench", MuscleId.CHEST, 3)),
        )

        val result = calculateWeeklyFacts(
            completedWorkouts = priorWorkouts + target,
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 8),
            zoneId = utc,
        )

        val dayFact = result.allFacts.first { it.kind == WeeklyFactKind.UNUSUAL_DAY_OF_WEEK }
        assertEquals(WeeklyFactCategory.UNUSUAL_EVENT, dayFact.category)
        assertEquals(WeeklyFactAction.OpenWorkout(50L), dayFact.action)
        assertTrue(dayFact.body.contains("субботу"))
        assertTrue(dayFact.details.lines.any { it.contains("8") })

        val timeFact = result.allFacts.first { it.kind == WeeklyFactKind.UNUSUAL_TIME_OF_DAY }
        assertEquals(WeeklyFactCategory.UNUSUAL_EVENT, timeFact.category)
        assertEquals(WeeklyFactAction.OpenWorkout(50L), timeFact.action)
        assertTrue(timeFact.title.contains("утром", ignoreCase = true) || timeFact.body.contains("утром", ignoreCase = true))
        assertTrue(timeFact.details.lines.any { it.contains("05:00–11:59") })

        // Insufficient coverage: only 3 active weeks in the 8-week window -> skipped
        val onlyThreeActiveWeeks = priorWorkouts.drop(1)
        val skipped = calculateWeeklyFacts(
            completedWorkouts = onlyThreeActiveWeeks + target,
            weekStart = weekStart,
            today = LocalDate.of(2026, 3, 8),
            zoneId = utc,
        )
        assertFalse(skipped.allFacts.any { it.kind == WeeklyFactKind.UNUSUAL_DAY_OF_WEEK })
        assertFalse(skipped.allFacts.any { it.kind == WeeklyFactKind.UNUSUAL_TIME_OF_DAY })
    }

    private fun workoutAt(
        id: Long,
        dayName: String,
        date: LocalDate,
        startHour: Int,
        durationMinutes: Long,
        exercises: List<WorkoutExercise>,
    ): WorkoutSession {
        val startedAtMillis = date.atTime(startHour, 0).atZone(utc).toInstant().toEpochMilli()
        val finishedAtMillis = startedAtMillis + durationMinutes * 60_000L
        return WorkoutSession(
            summary = WorkoutSummary(
                id = id,
                programName = "База",
                dayName = dayName,
                finishedAtMillis = finishedAtMillis,
                startedAtMillis = startedAtMillis,
            ),
            exercises = exercises,
        )
    }

    private fun workout(
        id: Long,
        dayName: String,
        date: LocalDate,
        durationMinutes: Long?,
        exercises: List<WorkoutExercise>,
    ): WorkoutSession {
        val finishedAtMillis = date.atTime(18, 0).atZone(utc).toInstant().toEpochMilli()
        val startedAtMillis = durationMinutes?.let { finishedAtMillis - it * 60_000L }
        return WorkoutSession(
            summary = WorkoutSummary(
                id = id,
                programName = "База",
                dayName = dayName,
                finishedAtMillis = finishedAtMillis,
                startedAtMillis = startedAtMillis,
            ),
            exercises = exercises,
        )
    }

    private fun weightedExercise(
        id: Long,
        name: String,
        catalogId: String,
        primaryMuscle: MuscleId,
        sets: Int,
        snapshotName: String = name,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = name,
        catalogExerciseId = catalogId,
        type = ExerciseType.WEIGHT_AND_REPS,
        sets = (1..sets).map { LoggedSet(it, SetResult.WeightAndReps(60.0, 10)) },
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = snapshotName,
            muscles = MuscleMarkup(primary = setOf(primaryMuscle)),
        ),
    )
}
