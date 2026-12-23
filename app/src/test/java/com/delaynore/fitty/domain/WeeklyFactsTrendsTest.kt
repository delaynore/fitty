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

class WeeklyFactsTrendsTest {
    private val utc: ZoneId = ZoneId.of("UTC")
    private val targetWeekStart: LocalDate = LocalDate.of(2026, 3, 23) // Monday

    @Test
    fun sequentialChangeAcrossFourWeeksWithSameDaysAlignmentProducesTrendAfterUnusualEvents() {
        // Incomplete current week: today is Wednesday (Mon..Wed = 3 days).
        // Workouts on Monday in all 4 weeks with average duration 30 -> 40 -> 50 -> 60 min (+30 min >= 10 min).
        // Also add a Friday workout in week 1 with 120 min that must be excluded by same-days alignment.
        val workouts = listOf(
            trendWorkout(id = 1L, date = targetWeekStart.minusWeeks(3), durationMinutes = 30),
            trendWorkout(id = 2L, date = targetWeekStart.minusWeeks(3).plusDays(4), durationMinutes = 120),
            trendWorkout(id = 3L, date = targetWeekStart.minusWeeks(2), durationMinutes = 40),
            trendWorkout(id = 4L, date = targetWeekStart.minusWeeks(1), durationMinutes = 50),
            trendWorkout(id = 5L, date = targetWeekStart, durationMinutes = 60),
        )

        val result = calculateWeeklyFacts(
            completedWorkouts = workouts,
            weekStart = targetWeekStart,
            today = targetWeekStart.plusDays(2), // Wednesday (incomplete current week)
            zoneId = utc,
        )

        val trend = result.allFacts.firstOrNull { it.category == WeeklyFactCategory.TREND }
        assertTrue("Expected a TREND fact to be produced", trend != null)
        assertEquals(WeeklyFactKind.TREND_SEQUENTIAL, trend!!.kind)
        assertTrue(trend.details.lines.any { it.contains("30") && it.contains("60") })
        assertTrue(trend.details.lines.any { it.contains("+30") })
        assertEquals(
            WeeklyFactAction.OpenDynamicsWorkoutMetric(
                metric = DynamicsWorkoutMetric.AVERAGE_DURATION,
                period = DynamicsPeriod.WEEKS_4,
            ),
            trend.action,
        )
        assertTrue(result.summaryFacts.any { it.id == trend.id })
    }

    @Test
    fun habitShiftRequiresAtLeastThreeActiveWeeksAndSixWorkoutsInEachFourWeekBlock() {
        // Previous 4 weeks: only 5 workouts total (below 6) -> habit shift must be skipped.
        val workouts = buildList {
            var id = 1L
            // Previous block (weeks -7..-4): 5 workouts across 3 weeks, 30 min each
            for (weekOffset in 7L downTo 5L) {
                val ws = targetWeekStart.minusWeeks(weekOffset)
                add(trendWorkout(id = id++, date = ws, durationMinutes = 30))
                if (weekOffset != 5L) {
                    add(trendWorkout(id = id++, date = ws.plusDays(2), durationMinutes = 30))
                }
            }
            // Recent block (weeks -3..0): 8 workouts across 4 weeks, 60 min each
            for (weekOffset in 3L downTo 0L) {
                val ws = targetWeekStart.minusWeeks(weekOffset)
                add(trendWorkout(id = id++, date = ws, durationMinutes = 60))
                add(trendWorkout(id = id++, date = ws.plusDays(2), durationMinutes = 60))
            }
        }

        val result = calculateWeeklyFacts(
            completedWorkouts = workouts,
            weekStart = targetWeekStart,
            today = targetWeekStart.plusDays(6),
            zoneId = utc,
        )

        assertFalse(result.allFacts.any { it.kind == WeeklyFactKind.TREND_HABIT_SHIFT })
    }

    @Test
    fun habitShiftSupportsBothIncreaseAndDecreaseWithNeutralWordingAndDetails() {
        // Previous 4 completed weeks (weeks -7..-4): 2 workouts/week, 60 min each, 20 sets/week.
        // Recent 4 completed weeks (weeks -3..0): 2 workouts/week, 45 min each (-15 min >= 10 min).
        val workouts = buildList {
            var id = 1L
            for (weekOffset in 7L downTo 4L) {
                val ws = targetWeekStart.minusWeeks(weekOffset)
                add(trendWorkout(id = id++, date = ws, durationMinutes = 60))
                add(trendWorkout(id = id++, date = ws.plusDays(2), durationMinutes = 60))
            }
            for (weekOffset in 3L downTo 0L) {
                val ws = targetWeekStart.minusWeeks(weekOffset)
                add(trendWorkout(id = id++, date = ws, durationMinutes = 45))
                add(trendWorkout(id = id++, date = ws.plusDays(2), durationMinutes = 45))
            }
        }

        val result = calculateWeeklyFacts(
            completedWorkouts = workouts,
            weekStart = targetWeekStart,
            today = targetWeekStart.plusDays(6), // completed week
            zoneId = utc,
        )

        val trend = result.allFacts.firstOrNull {
            it.kind == WeeklyFactKind.TREND_HABIT_SHIFT && "metric:average_duration" in it.dedupKeys
        }
        assertTrue("Expected habit shift decrease trend", trend != null)
        assertTrue(trend!!.body.contains("у тебя"))
        assertTrue(trend.details.lines.any { it.contains("60 мин") })
        assertTrue(trend.details.lines.any { it.contains("45 мин") })
        assertTrue(trend.details.lines.any { it.contains("−15 мин") })
        assertEquals(
            WeeklyFactAction.OpenDynamicsWorkoutMetric(
                metric = DynamicsWorkoutMetric.AVERAGE_DURATION,
                period = DynamicsPeriod.WEEKS_8,
            ),
            trend.action,
        )
    }

    @Test
    fun primaryEquipmentShareUsesSnapshotsOnlyAndIgnoresUnspecifiedOrMissingSnapshots() {
        // Previous 4 weeks: all workouts have null snapshot or Unspecified equipment (catalogId still present!).
        // Recent 4 weeks: all workouts have BARBELL in snapshot.
        // Because previous block has 0 known-equipment sets, equipment share trend must NOT be produced.
        val workouts = buildList {
            var id = 1L
            for (weekOffset in 7L downTo 4L) {
                val ws = targetWeekStart.minusWeeks(weekOffset)
                add(
                    trendWorkout(
                        id = id++,
                        date = ws,
                        exercises = listOf(
                            weightedExercise(id * 10, "Жим лёжа", "bench", MuscleId.CHEST, sets = 3, includeSnapshot = false),
                        ),
                    ),
                )
                add(
                    trendWorkout(
                        id = id++,
                        date = ws.plusDays(2),
                        exercises = listOf(
                            weightedExercise(
                                id * 10,
                                "Жим лёжа",
                                "bench",
                                MuscleId.CHEST,
                                sets = 3,
                                primaryEquipment = PrimaryEquipment.Unspecified,
                            ),
                        ),
                    ),
                )
            }
            for (weekOffset in 3L downTo 0L) {
                val ws = targetWeekStart.minusWeeks(weekOffset)
                add(
                    trendWorkout(
                        id = id++,
                        date = ws,
                        exercises = listOf(
                            weightedExercise(
                                id * 10,
                                "Жим лёжа",
                                "bench",
                                MuscleId.CHEST,
                                sets = 3,
                                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
                            ),
                        ),
                    ),
                )
                add(
                    trendWorkout(
                        id = id++,
                        date = ws.plusDays(2),
                        exercises = listOf(
                            weightedExercise(
                                id * 10,
                                "Жим лёжа",
                                "bench",
                                MuscleId.CHEST,
                                sets = 3,
                                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
                            ),
                        ),
                    ),
                )
            }
        }

        val result = calculateWeeklyFacts(
            completedWorkouts = workouts,
            weekStart = targetWeekStart,
            today = targetWeekStart.plusDays(6),
            zoneId = utc,
        )

        assertFalse(
            result.allFacts.any { fact ->
                fact.category == WeeklyFactCategory.TREND &&
                    fact.dedupKeys.any { it.startsWith("metric:equipment_share:") }
            },
        )
    }

    @Test
    fun programSwitchAndLightenedSessionAppearInTrendBodyAndCalculationDetails() {
        val workouts = listOf(
            trendWorkout(id = 1L, date = targetWeekStart.minusWeeks(3), durationMinutes = 30, programName = "Программа A"),
            trendWorkout(id = 2L, date = targetWeekStart.minusWeeks(2), durationMinutes = 40, programName = "Программа A"),
            trendWorkout(id = 3L, date = targetWeekStart.minusWeeks(1), durationMinutes = 50, programName = "Программа B", isLightened = true),
            trendWorkout(id = 4L, date = targetWeekStart, durationMinutes = 60, programName = "Программа B"),
        )

        val result = calculateWeeklyFacts(
            completedWorkouts = workouts,
            weekStart = targetWeekStart,
            today = targetWeekStart.plusDays(6),
            zoneId = utc,
        )

        val trend = result.allFacts.first { it.category == WeeklyFactCategory.TREND }
        assertTrue(trend.body.contains("менялась программа"))
        assertTrue(trend.body.contains("облегчённые тренировки"))
        assertTrue(trend.details.lines.any { it.contains("менялась программа") })
        assertTrue(trend.details.lines.any { it.contains("облегчённые тренировки") })
    }

    @Test
    fun bestTrendIsSelectedByThresholdMultipleAndOnlyOneTrendEntersSummary() {
        // Average duration: 30 -> 40 -> 50 -> 60 (+30 min / 10 min = 3.0x)
        // External tonnage: 1000 -> 1100 -> 1250 -> 1400 (+40% / 20% = 2.0x)
        // Both trigger TREND_SEQUENTIAL, but only 1 trend enters summary and duration (3.0x) beats tonnage (2.0x).
        val workouts = listOf(
            trendWorkout(
                id = 1L,
                date = targetWeekStart.minusWeeks(3),
                durationMinutes = 30,
                exercises = listOf(weightedExercise(1, "Жим лёжа", "bench", MuscleId.CHEST, sets = 2, reps = 10, weightKg = 50.0)),
            ),
            trendWorkout(
                id = 2L,
                date = targetWeekStart.minusWeeks(2),
                durationMinutes = 40,
                exercises = listOf(weightedExercise(2, "Жим лёжа", "bench", MuscleId.CHEST, sets = 2, reps = 10, weightKg = 55.0)),
            ),
            trendWorkout(
                id = 3L,
                date = targetWeekStart.minusWeeks(1),
                durationMinutes = 50,
                exercises = listOf(weightedExercise(3, "Жим лёжа", "bench", MuscleId.CHEST, sets = 2, reps = 10, weightKg = 62.5)),
            ),
            trendWorkout(
                id = 4L,
                date = targetWeekStart,
                durationMinutes = 60,
                exercises = listOf(weightedExercise(4, "Жим лёжа", "bench", MuscleId.CHEST, sets = 2, reps = 10, weightKg = 70.0)),
            ),
        )

        val result = calculateWeeklyFacts(
            completedWorkouts = workouts,
            weekStart = targetWeekStart,
            today = targetWeekStart.plusDays(6),
            zoneId = utc,
        )

        val allTrends = result.allFacts.filter { it.category == WeeklyFactCategory.TREND }
        assertTrue("Expected at least 2 competing trends", allTrends.size >= 2)
        val summaryTrends = result.summaryFacts.filter { it.category == WeeklyFactCategory.TREND }
        assertEquals(1, summaryTrends.size)
        assertTrue("metric:average_duration" in summaryTrends.single().dedupKeys)
    }

    @Test
    fun habitShiftCoversDistanceDurationMuscleShareEquipmentShareAndTimeOfDayShare() {
        val workouts = buildList {
            var id = 1L
            // Previous 4 completed weeks: 2 workouts/week, morning (08:00), BARBELL, CHEST, 2 km distance, 2 min plank
            for (weekOffset in 7L downTo 4L) {
                val ws = targetWeekStart.minusWeeks(weekOffset)
                for (dayShift in listOf(0L, 2L)) {
                    add(
                        trendWorkout(
                            id = id++,
                            date = ws.plusDays(dayShift),
                            startHour = 8,
                            exercises = listOf(
                                weightedExercise(id * 10, "Жим", "bench", MuscleId.CHEST, sets = 4, primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL)),
                                distanceExercise(id * 10 + 1, "Бег", "run", meters = 1000.0),
                                durationExercise(id * 10 + 2, "Планка", "plank", seconds = 60),
                            ),
                        ),
                    )
                }
            }
            // Recent 4 completed weeks: 2 workouts/week, evening (19:00), DUMBBELLS, BACK, 4 km distance, 6 min plank
            for (weekOffset in 3L downTo 0L) {
                val ws = targetWeekStart.minusWeeks(weekOffset)
                for (dayShift in listOf(0L, 2L)) {
                    add(
                        trendWorkout(
                            id = id++,
                            date = ws.plusDays(dayShift),
                            startHour = 19,
                            exercises = listOf(
                                weightedExercise(id * 10, "Тяга", "row", MuscleId.BACK, sets = 4, primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.DUMBBELLS)),
                                distanceExercise(id * 10 + 1, "Бег", "run", meters = 2000.0),
                                durationExercise(id * 10 + 2, "Планка", "plank", seconds = 180),
                            ),
                        ),
                    )
                }
            }
        }

        val result = calculateWeeklyFacts(
            completedWorkouts = workouts,
            weekStart = targetWeekStart,
            today = targetWeekStart.plusDays(6),
            zoneId = utc,
        )

        val trendDedupKeys = result.allFacts
            .filter { it.kind == WeeklyFactKind.TREND_HABIT_SHIFT }
            .flatMap { it.dedupKeys }
            .toSet()

        assertTrue("metric:distance" in trendDedupKeys)
        assertTrue("metric:duration_exercise" in trendDedupKeys)
        assertTrue("metric:muscle_share:BACK" in trendDedupKeys)
        assertTrue("metric:equipment_share:dumbbells" in trendDedupKeys)
        assertTrue("metric:time_of_day_share:EVENING" in trendDedupKeys)

        val muscleTrend = result.allFacts.first { "metric:muscle_share:BACK" in it.dedupKeys }
        assertEquals(
            WeeklyFactAction.OpenDynamicsMuscle(MuscleMapZone.BACK, DynamicsPeriod.WEEKS_8),
            muscleTrend.action,
        )
    }

    private fun distanceExercise(
        id: Long,
        name: String,
        catalogId: String,
        meters: Double,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = name,
        catalogExerciseId = catalogId,
        type = ExerciseType.DISTANCE,
        sets = listOf(LoggedSet(position = 1, result = SetResult.Distance(meters))),
    )

    private fun durationExercise(
        id: Long,
        name: String,
        catalogId: String,
        seconds: Int,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = name,
        catalogExerciseId = catalogId,
        type = ExerciseType.DURATION,
        sets = listOf(LoggedSet(position = 1, result = SetResult.Duration(seconds))),
    )

    private fun trendWorkout(
        id: Long,
        date: LocalDate,
        durationMinutes: Int = 45,
        startHour: Int = 18,
        programName: String = "Базовая программа",
        isLightened: Boolean = false,
        exercises: List<WorkoutExercise> = listOf(
            weightedExercise(
                id = id * 10,
                name = "Жим лёжа",
                catalogId = "bench",
                muscle = MuscleId.CHEST,
                sets = 3,
                reps = 10,
                weightKg = 60.0,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            ),
        ),
    ): WorkoutSession {
        val startedAt = date.atTime(startHour, 0).atZone(utc).toInstant().toEpochMilli()
        val finishedAt = startedAt + durationMinutes * 60_000L
        return WorkoutSession(
            summary = WorkoutSummary(
                id = id,
                programName = programName,
                dayName = "День $id",
                startedAtMillis = startedAt,
                finishedAtMillis = finishedAt,
                isLightened = isLightened,
            ),
            exercises = exercises,
        )
    }

    private fun weightedExercise(
        id: Long,
        name: String,
        catalogId: String?,
        muscle: MuscleId,
        sets: Int,
        reps: Int = 10,
        weightKg: Double = 60.0,
        primaryEquipment: PrimaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
        includeSnapshot: Boolean = true,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = name,
        catalogExerciseId = catalogId,
        type = ExerciseType.WEIGHT_AND_REPS,
        sets = List(sets) { idx ->
            LoggedSet(
                position = idx + 1,
                result = SetResult.WeightAndReps(weightKg = weightKg, repetitions = reps),
            )
        },
        snapshot = if (includeSnapshot) {
            WorkoutExerciseSnapshot(
                exerciseName = name,
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = primaryEquipment,
                muscles = MuscleMarkup(primary = setOf(muscle)),
            )
        } else {
            null
        },
    )
}
