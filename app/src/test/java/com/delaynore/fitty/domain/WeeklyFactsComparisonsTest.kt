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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class WeeklyFactsComparisonsTest {
    private val utc: ZoneId = ZoneId.of("UTC")
    private val weekStart: LocalDate = LocalDate.of(2026, 3, 2) // Monday

    @Test
    fun externalTonnageAround15TonsPrefersElephantsOverCarsWithCalculationDetails() {
        // 15 240 kg = 12 sets * 127 kg * 10 reps
        val session = workout(
            id = 1L,
            date = weekStart,
            durationMinutes = null,
            exercises = listOf(
                weightedExercise(1, "Приседания", "squat", weightKg = 127.0, reps = 10, sets = 12),
            ),
        )

        val result = calculateWeeklyFacts(
            completedWorkouts = listOf(session),
            weekStart = weekStart,
            today = weekStart.plusDays(6),
            zoneId = utc,
        )

        val comparison = result.allFacts.singleOrNull { it.category == WeeklyFactCategory.FUN_COMPARISON }
        assertNotNull("Expected a FUN_COMPARISON fact for 15 240 kg", comparison)
        comparison!!
        assertEquals(WeeklyFactKind.FUN_COMPARISON, comparison.kind)
        assertTrue("Expected elephant (~3), got title=${comparison.title}, body=${comparison.body}", comparison.body.contains("слон", ignoreCase = true))
        assertTrue("Expected ~3 in body: ${comparison.body}", comparison.body.contains("3"))
        assertTrue(
            "Expected calculation details with 15 240 кг and 5 000 кг: ${comparison.details.lines}",
            comparison.details.lines.any { it.contains("15 240 кг") && it.contains("5 000 кг") },
        )
        assertEquals(
            WeeklyFactAction.OpenDynamicsWorkoutMetric(
                metric = DynamicsWorkoutMetric.EXTERNAL_TONNAGE,
                period = DynamicsPeriod.WEEKS_8,
            ),
            comparison.action,
        )
    }

    @Test
    fun distanceDetailsFormatValueAndUnitWithoutPairToString() {
        val session = workout(
            id = 1L,
            date = weekStart,
            durationMinutes = null,
            exercises = listOf(
                distanceExercise(1, "Бег", "run", distanceMeters = 3_500.0),
            ),
        )

        val fact = calculateWeeklyFacts(
            completedWorkouts = listOf(session),
            weekStart = weekStart,
            today = weekStart.plusDays(6),
            zoneId = utc,
        ).allFacts.single { it.category == WeeklyFactCategory.FUN_COMPARISON }

        val detail = fact.details.lines.first()
        assertTrue(detail, detail.startsWith("Дистанция за неделю — 3,5 км."))
        assertFalse(detail, detail.contains("("))
    }

    @Test
    fun distanceUsesNaturalUnitUpTo100ForStadiumLapsAndNeverGeneratesForReps() {
        // 10 000 m = 25 stadium laps (400 m)
        val distanceSession = workout(
            id = 1L,
            date = weekStart,
            durationMinutes = null,
            exercises = listOf(
                distanceExercise(1, "Бег", "run", distanceMeters = 10_000.0),
            ),
        )

        val distanceResult = calculateWeeklyFacts(
            completedWorkouts = listOf(distanceSession),
            weekStart = weekStart,
            today = weekStart.plusDays(6),
            zoneId = utc,
        )

        val distanceFact = distanceResult.allFacts.singleOrNull { it.category == WeeklyFactCategory.FUN_COMPARISON }
        assertNotNull("Expected stadium lap comparison for 10 km", distanceFact)
        distanceFact!!
        assertTrue("Expected stadium laps in body: ${distanceFact.body}", distanceFact.body.contains("стадион", ignoreCase = true))
        assertTrue("Expected 25 in body: ${distanceFact.body}", distanceFact.body.contains("25"))
        assertEquals(
            WeeklyFactAction.OpenDynamicsWorkoutMetric(
                metric = DynamicsWorkoutMetric.DISTANCE,
                period = DynamicsPeriod.WEEKS_8,
            ),
            distanceFact.action,
        )

        // Reps-only workout with no duration -> no FUN_COMPARISON
        val repsOnlySession = workout(
            id = 2L,
            date = weekStart,
            durationMinutes = null,
            exercises = listOf(
                repsExercise(2, "Отжимания", "pushups", reps = 50, sets = 10),
            ),
        )
        val repsResult = calculateWeeklyFacts(
            completedWorkouts = listOf(repsOnlySession),
            weekStart = weekStart,
            today = weekStart.plusDays(6),
            zoneId = utc,
        )
        assertTrue(
            "Reps must never generate FUN_COMPARISON",
            repsResult.allFacts.none { it.category == WeeklyFactCategory.FUN_COMPARISON },
        )
    }

    @Test
    fun totalWorkoutDurationGeneratesComparisonAndAtMostOneFunComparisonPerWeek() {
        // Both tonnage (15 000 kg), distance (10 000 m), and duration (180 min) qualify -> max 1 FUN_COMPARISON
        val mixedSession = workout(
            id = 1L,
            date = weekStart,
            durationMinutes = 180,
            exercises = listOf(
                weightedExercise(1, "Приседания", "squat", weightKg = 150.0, reps = 10, sets = 10),
                distanceExercise(2, "Бег", "run", distanceMeters = 10_000.0),
            ),
        )
        val mixedResult = calculateWeeklyFacts(
            completedWorkouts = listOf(mixedSession),
            weekStart = weekStart,
            today = weekStart.plusDays(6),
            zoneId = utc,
        )
        assertEquals(1, mixedResult.allFacts.count { it.category == WeeklyFactCategory.FUN_COMPARISON })
        assertTrue(mixedResult.summaryFacts.count { it.category == WeeklyFactCategory.FUN_COMPARISON } <= 1)

        // Duration-only workout (180 min = 2 football matches or 4 TV episodes)
        val durationOnlySession = workout(
            id = 2L,
            date = weekStart,
            durationMinutes = 180,
            exercises = listOf(
                repsExercise(3, "Отжимания", "pushups", reps = 20, sets = 3),
            ),
        )
        val durationResult = calculateWeeklyFacts(
            completedWorkouts = listOf(durationOnlySession),
            weekStart = weekStart,
            today = weekStart.plusDays(6),
            zoneId = utc,
        )
        val durationFact = durationResult.allFacts.singleOrNull { it.category == WeeklyFactCategory.FUN_COMPARISON }
        assertNotNull("Expected duration FUN_COMPARISON for 180 min", durationFact)
        assertEquals(
            WeeklyFactAction.OpenDynamicsWorkoutMetric(
                metric = DynamicsWorkoutMetric.TOTAL_DURATION,
                period = DynamicsPeriod.WEEKS_8,
            ),
            durationFact!!.action,
        )
    }

    @Test
    fun fourWeekCooldownSkipsRecentlyShownEquivalentInFavorOfAnother() {
        // Week 0: 15 000 kg -> chooses elephant (3 elephants)
        // Week 1..4: same 15 000 kg -> elephant is on 4-week cooldown, so week 1 must pick another equivalent (e.g. city bus or car)
        val week0 = weekStart.minusWeeks(1)
        val sessions = listOf(
            workout(
                id = 1L,
                date = week0,
                durationMinutes = null,
                exercises = listOf(weightedExercise(1, "Приседания", "squat", weightKg = 150.0, reps = 10, sets = 10)),
            ),
            workout(
                id = 2L,
                date = weekStart,
                durationMinutes = null,
                exercises = listOf(weightedExercise(2, "Приседания", "squat", weightKg = 150.0, reps = 10, sets = 10)),
            ),
        )

        val week0Fact = calculateWeeklyFacts(
            completedWorkouts = sessions,
            weekStart = week0,
            today = weekStart.plusDays(6),
            zoneId = utc,
        ).allFacts.single { it.category == WeeklyFactCategory.FUN_COMPARISON }
        assertTrue("Week 0 should pick elephant: ${week0Fact.body}", week0Fact.body.contains("слон", ignoreCase = true))

        val week1Fact = calculateWeeklyFacts(
            completedWorkouts = sessions,
            weekStart = weekStart,
            today = weekStart.plusDays(6),
            zoneId = utc,
        ).allFacts.single { it.category == WeeklyFactCategory.FUN_COMPARISON }
        assertFalse("Week 1 must skip elephant due to 4-week cooldown: ${week1Fact.body}", week1Fact.body.contains("слон", ignoreCase = true))

        // After 4 full weeks (week0 + 5 weeks), elephant is available again
        val week5 = week0.plusWeeks(5)
        val sessionsWithWeek5 = sessions + workout(
            id = 3L,
            date = week5,
            durationMinutes = null,
            exercises = listOf(weightedExercise(3, "Приседания", "squat", weightKg = 150.0, reps = 10, sets = 10)),
        )
        val week5Fact = calculateWeeklyFacts(
            completedWorkouts = sessionsWithWeek5,
            weekStart = week5,
            today = week5.plusDays(6),
            zoneId = utc,
        ).allFacts.single { it.category == WeeklyFactCategory.FUN_COMPARISON }
        assertTrue("Week 5 should allow elephant again after 4-week cooldown: ${week5Fact.body}", week5Fact.body.contains("слон", ignoreCase = true))
    }

    @Test
    fun semanticDeduplicationSkipsTonnageComparisonWhenTonnageTrendIsSelected() {
        // 4 consecutive weeks with strictly increasing external tonnage (>= 20%):
        // 5 000 -> 7 000 -> 10 000 -> 15 000 kg -> triggers sequential external_tonnage trend in week 3.
        val w0 = weekStart.minusWeeks(3)
        val w1 = weekStart.minusWeeks(2)
        val w2 = weekStart.minusWeeks(1)
        val w3 = weekStart

        val sessions = listOf(
            workout(1L, w0, null, listOf(weightedExercise(1, "Присед", "squat", 50.0, 10, 10))),
            workout(2L, w1, null, listOf(weightedExercise(2, "Присед", "squat", 70.0, 10, 10))),
            workout(3L, w2, null, listOf(weightedExercise(3, "Присед", "squat", 100.0, 10, 10))),
            workout(4L, w3, null, listOf(weightedExercise(4, "Присед", "squat", 150.0, 10, 10))),
        )

        val result = calculateWeeklyFacts(
            completedWorkouts = sessions,
            weekStart = w3,
            today = w3.plusDays(6),
            zoneId = utc,
        )

        assertTrue(
            "Expected external_tonnage trend in w3",
            result.allFacts.any { it.category == WeeklyFactCategory.TREND && "metric:external_tonnage" in it.dedupKeys },
        )
        assertTrue(
            "FUN_COMPARISON for external_tonnage must be deduplicated when trend on same metric is selected",
            result.allFacts.none { it.category == WeeklyFactCategory.FUN_COMPARISON && "metric:external_tonnage" in it.dedupKeys },
        )
    }

    @Test
    fun deletingPastWorkoutDynamicallyRecomputesSubsequentWeekCooldown() {
        val week0 = weekStart.minusWeeks(1)
        val w0Session = workout(
            id = 1L,
            date = week0,
            durationMinutes = null,
            exercises = listOf(weightedExercise(1, "Приседания", "squat", weightKg = 150.0, reps = 10, sets = 10)),
        )
        val w1Session = workout(
            id = 2L,
            date = weekStart,
            durationMinutes = null,
            exercises = listOf(weightedExercise(2, "Приседания", "squat", weightKg = 150.0, reps = 10, sets = 10)),
        )

        val beforeDelete = calculateWeeklyFacts(
            completedWorkouts = listOf(w0Session, w1Session),
            weekStart = weekStart,
            today = weekStart.plusDays(6),
            zoneId = utc,
        ).allFacts.single { it.category == WeeklyFactCategory.FUN_COMPARISON }
        assertFalse(beforeDelete.body.contains("слон", ignoreCase = true))

        // Delete week0 workout -> elephant is no longer on cooldown in weekStart
        val afterDelete = calculateWeeklyFacts(
            completedWorkouts = listOf(w1Session),
            weekStart = weekStart,
            today = weekStart.plusDays(6),
            zoneId = utc,
        ).allFacts.single { it.category == WeeklyFactCategory.FUN_COMPARISON }
        assertTrue(afterDelete.body.contains("слон", ignoreCase = true))
    }

    private fun workout(
        id: Long,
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
                dayName = "День",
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
        weightKg: Double,
        reps: Int,
        sets: Int,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = name,
        catalogExerciseId = catalogId,
        type = ExerciseType.WEIGHT_AND_REPS,
        sets = (1..sets).map { LoggedSet(it, SetResult.WeightAndReps(weightKg, reps)) },
        snapshot = WorkoutExerciseSnapshot(exerciseName = name),
    )

    private fun distanceExercise(
        id: Long,
        name: String,
        catalogId: String,
        distanceMeters: Double,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = name,
        catalogExerciseId = catalogId,
        type = ExerciseType.DISTANCE,
        sets = listOf(LoggedSet(1, SetResult.Distance(distanceMeters))),
        snapshot = WorkoutExerciseSnapshot(exerciseName = name, type = ExerciseType.DISTANCE),
    )

    private fun repsExercise(
        id: Long,
        name: String,
        catalogId: String,
        reps: Int,
        sets: Int,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = name,
        catalogExerciseId = catalogId,
        type = ExerciseType.REPS,
        sets = (1..sets).map { LoggedSet(it, SetResult.Reps(reps)) },
        snapshot = WorkoutExerciseSnapshot(exerciseName = name, type = ExerciseType.REPS),
    )
}
