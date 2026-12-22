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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class DynamicsSeriesModelTest {
    private val utc: ZoneId = ZoneId.of("UTC")

    @Test
    fun emptyHistoryProducesNoCompletedWorkoutsAndNullFirstWeek() {
        val today = LocalDate.of(2026, 4, 15) // Wednesday
        val series = calculateWorkoutDynamicsSeries(
            completedWorkouts = emptyList(),
            period = DynamicsPeriod.WEEKS_8,
            selectedMetric = DynamicsWorkoutMetric.SETS,
            today = today,
            zoneId = utc,
        )

        assertFalse(series.hasCompletedWorkouts)
        assertNull(series.firstHistoryWeekStart)
        assertEquals(8, series.weeks.size)
        assertTrue(series.weeks.all { it.value == 0.0 })
    }

    @Test
    fun periodWindowsBuildExactConsecutiveCalendarWeeksIncluding52Weeks() {
        val today = LocalDate.of(2026, 4, 15) // Wednesday, week starts 2026-04-13
        val expectedEndWeek = LocalDate.of(2026, 4, 13)

        for (period in DynamicsPeriod.entries) {
            val series = calculateWorkoutDynamicsSeries(
                completedWorkouts = listOf(
                    workoutOn(id = 1L, date = today, sets = listOf(LoggedSet(1, SetResult.Reps(10)))),
                ),
                period = period,
                selectedMetric = DynamicsWorkoutMetric.SETS,
                today = today,
                zoneId = utc,
            )

            assertEquals(period.weeks, series.weeks.size)
            assertEquals(expectedEndWeek, series.weeks.last().weekStart)
            assertEquals(expectedEndWeek.minusWeeks(period.weeks.toLong() - 1L), series.weeks.first().weekStart)
            for (index in 1 until series.weeks.size) {
                assertEquals(
                    series.weeks[index - 1].weekStart.plusWeeks(1),
                    series.weeks[index].weekStart,
                )
            }
        }
    }

    @Test
    fun calculatesAllElevenWorkoutsMetricsAndChartTypes() {
        val today = LocalDate.of(2026, 4, 19) // Sunday (full week 2026-04-13..2026-04-19)
        val monday = LocalDate.of(2026, 4, 13)
        val wednesday = LocalDate.of(2026, 4, 15)

        val w1 = workoutOn(
            id = 1L,
            date = monday,
            durationMinutes = 60,
            exercises = listOf(
                WorkoutExercise(
                    id = 10L,
                    name = "Bench Press",
                    catalogExerciseId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(100.0, 10)),
                        LoggedSet(2, SetResult.WeightAndReps(100.0, 8)),
                    ),
                ),
                WorkoutExercise(
                    id = 11L,
                    name = "Pull-up",
                    catalogExerciseId = "pullup",
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(12))),
                ),
            ),
        )
        val w2 = workoutOn(
            id = 2L,
            date = monday, // same date as w1 -> unique dates = 2 (Mon, Wed)
            durationMinutes = 40,
            exercises = listOf(
                WorkoutExercise(
                    id = 12L,
                    name = "Plank",
                    catalogExerciseId = "plank",
                    type = ExerciseType.DURATION,
                    sets = listOf(LoggedSet(1, SetResult.Duration(90))),
                ),
            ),
        )
        val w3 = workoutOn(
            id = 3L,
            date = wednesday,
            durationMinutes = 600, // > 8h forgotten timer -> ignored for duration
            exercises = listOf(
                WorkoutExercise(
                    id = 13L,
                    name = "Run",
                    catalogExerciseId = "run",
                    type = ExerciseType.DISTANCE,
                    sets = listOf(LoggedSet(1, SetResult.Distance(3000.0))),
                ),
                WorkoutExercise(
                    id = 14L,
                    name = "Gravitron",
                    catalogExerciseId = "gravitron",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Gravitron",
                        variantName = "Default",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
                    ),
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(20.0, 10))),
                ),
            ),
        )

        val series = calculateWorkoutDynamicsSeries(
            completedWorkouts = listOf(w1, w2, w3),
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsWorkoutMetric.SETS,
            today = today,
            zoneId = utc,
        )

        val currentWeek = series.weeks.last()
        assertEquals(6.0, currentWeek.metricValue(DynamicsWorkoutMetric.SETS)!!, 0.001)
        assertEquals(3.0, currentWeek.metricValue(DynamicsWorkoutMetric.WORKOUTS)!!, 0.001)
        assertEquals(2.0, currentWeek.metricValue(DynamicsWorkoutMetric.UNIQUE_DATES)!!, 0.001)
        assertEquals(5.0, currentWeek.metricValue(DynamicsWorkoutMetric.UNIQUE_EXERCISES)!!, 0.001)
        assertEquals(100.0 * 60_000.0, currentWeek.metricValue(DynamicsWorkoutMetric.TOTAL_DURATION)!!, 0.001)
        assertEquals(50.0 * 60_000.0, currentWeek.metricValue(DynamicsWorkoutMetric.AVERAGE_DURATION)!!, 0.001)
        assertEquals(28.0, currentWeek.metricValue(DynamicsWorkoutMetric.WEIGHTED_REPS)!!, 0.001)
        assertEquals(12.0, currentWeek.metricValue(DynamicsWorkoutMetric.BODYWEIGHT_REPS)!!, 0.001)
        // Assistance excluded from external tonnage -> only Bench Press 100*(10+8) = 1800
        assertEquals(1800.0, currentWeek.metricValue(DynamicsWorkoutMetric.EXTERNAL_TONNAGE)!!, 0.001)
        assertEquals(3000.0, currentWeek.metricValue(DynamicsWorkoutMetric.DISTANCE)!!, 0.001)
        assertEquals(90.0, currentWeek.metricValue(DynamicsWorkoutMetric.EXERCISE_DURATION)!!, 0.001)

        // Empty week has null for AVERAGE_DURATION (line gap) and 0.0 for sums/counters
        val previousWeek = series.weeks[series.weeks.lastIndex - 1]
        assertNull(previousWeek.metricValue(DynamicsWorkoutMetric.AVERAGE_DURATION))
        assertEquals(0.0, previousWeek.metricValue(DynamicsWorkoutMetric.SETS)!!, 0.001)

        assertEquals(DynamicsChartType.LINE, DynamicsWorkoutMetric.AVERAGE_DURATION.chartType)
        assertEquals(DynamicsChartType.BAR, DynamicsWorkoutMetric.SETS.chartType)
        assertEquals(DynamicsChartType.BAR, DynamicsWorkoutMetric.EXTERNAL_TONNAGE.chartType)
    }

    @Test
    fun incompleteCurrentWeekComparesSameDaysToDateAndExposesFullPreviousWeekTotal() {
        val today = LocalDate.of(2026, 4, 15) // Wednesday (Mon-Wed = 3 days)
        val workouts = listOf(
            // Previous week (2026-04-06..2026-04-12): Mon 4 sets, Fri 6 sets (total 10, Mon-Wed = 4)
            workoutOn(
                id = 1L,
                date = LocalDate.of(2026, 4, 6), // Mon
                sets = List(4) { LoggedSet(it + 1, SetResult.Reps(10)) },
            ),
            workoutOn(
                id = 2L,
                date = LocalDate.of(2026, 4, 10), // Fri (after Wed)
                sets = List(6) { LoggedSet(it + 1, SetResult.Reps(10)) },
            ),
            // Current week (2026-04-13..2026-04-19): Tue 6 sets
            workoutOn(
                id = 3L,
                date = LocalDate.of(2026, 4, 14), // Tue
                sets = List(6) { LoggedSet(it + 1, SetResult.Reps(10)) },
            ),
        )

        val series = calculateWorkoutDynamicsSeries(
            completedWorkouts = workouts,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsWorkoutMetric.SETS,
            today = today,
            zoneId = utc,
        )

        val currentPoint = series.weeks.last()
        assertTrue(currentPoint.isCurrentWeek)
        assertTrue(currentPoint.isIncompleteCurrentWeek)
        assertEquals(6.0, currentPoint.value!!, 0.001)

        val comparison = series.comparisonFor(
            weekStart = currentPoint.weekStart,
            metric = DynamicsWorkoutMetric.SETS,
        )
        assertTrue(comparison.isSameDaysToDate)
        assertEquals(4.0, comparison.baselineValue!!, 0.001)
        assertEquals(10.0, comparison.fullPreviousWeekValue!!, 0.001)
        assertEquals("+2 (+50%)", comparison.formattedDelta)
    }

    @Test
    fun neutralDeltaFormattingCoversAllEdgeCases() {
        // +1 200 кг (+10,7%) -> 11 200 -> 12 400 (diff 1200, 1200/11200 = 10.714%)
        val tonnageUp = formatDynamicsDelta(
            metric = DynamicsWorkoutMetric.EXTERNAL_TONNAGE,
            current = 12_400.0,
            baseline = 11_200.0,
        )
        assertEquals(DynamicsDeltaStatus.CHANGE, tonnageUp.status)
        assertEquals("+1 200 кг (+10,7%)", tonnageUp.formatted)

        // 0 -> 10: +10 without percent
        val zeroToTen = formatDynamicsDelta(
            metric = DynamicsWorkoutMetric.SETS,
            current = 10.0,
            baseline = 0.0,
        )
        assertEquals(DynamicsDeltaStatus.CHANGE, zeroToTen.status)
        assertEquals("+10", zeroToTen.formatted)

        // 10 -> 0: −10 (−100%)
        val tenToZero = formatDynamicsDelta(
            metric = DynamicsWorkoutMetric.SETS,
            current = 0.0,
            baseline = 10.0,
        )
        assertEquals(DynamicsDeltaStatus.CHANGE, tenToZero.status)
        assertEquals("−10 (−100%)", tenToZero.formatted)

        // 0 -> 0: Без изменений
        val zeroToZero = formatDynamicsDelta(
            metric = DynamicsWorkoutMetric.SETS,
            current = 0.0,
            baseline = 0.0,
        )
        assertEquals(DynamicsDeltaStatus.NO_CHANGE, zeroToZero.status)
        assertEquals("Без изменений", zeroToZero.formatted)

        // null on either side: Нет данных для сравнения
        val nullBaseline = formatDynamicsDelta(
            metric = DynamicsWorkoutMetric.AVERAGE_DURATION,
            current = 3_600_000.0,
            baseline = null,
        )
        assertEquals(DynamicsDeltaStatus.NO_DATA, nullBaseline.status)
        assertEquals("Нет данных для сравнения", nullBaseline.formatted)

        val nullCurrent = formatDynamicsDelta(
            metric = DynamicsWorkoutMetric.AVERAGE_DURATION,
            current = null,
            baseline = 3_600_000.0,
        )
        assertEquals(DynamicsDeltaStatus.NO_DATA, nullCurrent.status)
        assertEquals("Нет данных для сравнения", nullCurrent.formatted)
    }

    @Test
    fun marksFirstHistoryWeekAndReturnsNoDataForItsComparison() {
        val today = LocalDate.of(2026, 4, 15)
        val firstDate = LocalDate.of(2026, 4, 2) // Thursday of week 2026-03-30
        val firstWeekStart = LocalDate.of(2026, 3, 30)

        val series = calculateWorkoutDynamicsSeries(
            completedWorkouts = listOf(
                workoutOn(id = 1L, date = firstDate, sets = listOf(LoggedSet(1, SetResult.Reps(10)))),
                workoutOn(id = 2L, date = today, sets = listOf(LoggedSet(1, SetResult.Reps(10)))),
            ),
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsWorkoutMetric.SETS,
            today = today,
            zoneId = utc,
        )

        assertEquals(firstWeekStart, series.firstHistoryWeekStart)
        val firstPoint = series.weeks.first { it.weekStart == firstWeekStart }
        assertTrue(firstPoint.isFirstHistoryWeek)
        assertFalse(series.weeks.last().isFirstHistoryWeek)

        val comparison = series.comparisonFor(firstWeekStart, DynamicsWorkoutMetric.SETS)
        assertEquals(DynamicsDeltaStatus.NO_DATA, comparison.deltaStatus)
        assertEquals("Нет данных для сравнения", comparison.formattedDelta)
        assertNotNull(firstPoint.workouts.singleOrNull())
    }

    private fun workoutOn(
        id: Long,
        date: LocalDate,
        durationMinutes: Long? = 45,
        sets: List<LoggedSet> = emptyList(),
        exercises: List<WorkoutExercise> = if (sets.isNotEmpty()) {
            listOf(
                WorkoutExercise(
                    id = id * 100,
                    name = "Exercise $id",
                    type = ExerciseType.REPS,
                    sets = sets,
                ),
            )
        } else {
            emptyList()
        },
    ): WorkoutSession {
        val finishedAtMillis = date.atTime(18, 0).atZone(utc).toInstant().toEpochMilli()
        val startedAtMillis = durationMinutes?.let { finishedAtMillis - it * 60_000L }
        return WorkoutSession(
            summary = WorkoutSummary(
                id = id,
                programName = "Demo Program",
                dayName = "Day $id",
                startedAtMillis = startedAtMillis,
                finishedAtMillis = finishedAtMillis,
            ),
            exercises = exercises,
        )
    }
}
