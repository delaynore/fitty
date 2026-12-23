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
            ),
            kinds,
        )
        assertFalse(WeeklyFactKind.LONGEST_WORKOUT in kinds)
        assertFalse(WeeklyFactKind.MOST_FREQUENT_EXERCISE in kinds)
        assertEquals(2, result.summaryFacts.size)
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
