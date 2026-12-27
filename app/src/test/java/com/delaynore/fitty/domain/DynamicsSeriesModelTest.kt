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

    @Test
    fun historyWindowNavigationShiftsWindowAndTracksCurrentPeriod() {
        val today = LocalDate.of(2026, 4, 15) // week 2026-04-13
        val oldDate = LocalDate.of(2026, 1, 5) // week 2026-01-05 (14 weeks earlier)
        val workouts = listOf(
            workoutOn(id = 1L, date = oldDate, sets = List(3) { LoggedSet(it + 1, SetResult.Reps(10)) }),
            workoutOn(id = 2L, date = today, sets = List(5) { LoggedSet(it + 1, SetResult.Reps(10)) }),
        )

        val shiftedEnd = LocalDate.of(2026, 3, 2) // 6 weeks before currentWeekStart
        val shiftedSeries = calculateWorkoutDynamicsSeries(
            completedWorkouts = workouts,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsWorkoutMetric.SETS,
            today = today,
            zoneId = utc,
            windowEndWeekStart = shiftedEnd,
        )

        assertEquals(shiftedEnd, shiftedSeries.windowEndWeekStart)
        assertEquals(shiftedEnd, shiftedSeries.weeks.last().weekStart)
        assertEquals(shiftedEnd.minusWeeks(3), shiftedSeries.weeks.first().weekStart)
        assertFalse(shiftedSeries.isViewingCurrentPeriod)

        val currentSeries = calculateWorkoutDynamicsSeries(
            completedWorkouts = workouts,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsWorkoutMetric.SETS,
            today = today,
            zoneId = utc,
            windowEndWeekStart = LocalDate.of(2026, 4, 20), // future clamped to currentWeekStart
        )
        assertEquals(LocalDate.of(2026, 4, 13), currentSeries.windowEndWeekStart)
        assertTrue(currentSeries.isViewingCurrentPeriod)
    }

    @Test
    fun manualWeekComparisonRecalculatesDeltasRelativeToChosenWeek() {
        val today = LocalDate.of(2026, 4, 19) // Sunday (completed current week 2026-04-13)
        val manualWeekStart = LocalDate.of(2026, 3, 30)
        val workouts = listOf(
            workoutOn(
                id = 1L,
                date = LocalDate.of(2026, 3, 30), // 4 sets
                sets = List(4) { LoggedSet(it + 1, SetResult.Reps(10)) },
            ),
            workoutOn(
                id = 2L,
                date = LocalDate.of(2026, 4, 6), // 10 sets (previous week, ignored when manual is 03-30)
                sets = List(10) { LoggedSet(it + 1, SetResult.Reps(10)) },
            ),
            workoutOn(
                id = 3L,
                date = LocalDate.of(2026, 4, 14), // 6 sets
                sets = List(6) { LoggedSet(it + 1, SetResult.Reps(10)) },
            ),
        )

        val series = calculateWorkoutDynamicsSeries(
            completedWorkouts = workouts,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsWorkoutMetric.SETS,
            today = today,
            zoneId = utc,
            comparisonBaseline = DynamicsComparisonBaseline.ManualWeek(manualWeekStart),
        )

        val currentComparison = series.comparisonFor(LocalDate.of(2026, 4, 13), DynamicsWorkoutMetric.SETS)
        assertEquals(4.0, currentComparison.baselineValue!!, 0.001)
        assertEquals("+2 (+50%)", currentComparison.formattedDelta)
    }

    @Test
    fun fourWeekAverageIncludesZerosInSumsExcludesGapsInAveragesAndExcludesIncompleteFirstWeek() {
        val today = LocalDate.of(2026, 4, 19) // Sunday (completed week 2026-04-13)
        // History starts on Wednesday 2026-03-18 -> week 2026-03-16 is INCOMPLETE first history week -> excluded!
        // Remaining 3 preceding weeks before 2026-04-13:
        //   2026-03-23: 6 sets, 60 min
        //   2026-03-30: 0 sets (empty week!) -> counts as 0 for SETS, excluded for AVERAGE_DURATION
        //   2026-04-06: 9 sets, 30 min
        // Current week 2026-04-13: 10 sets, 60 min
        val workouts = listOf(
            workoutOn(
                id = 1L,
                date = LocalDate.of(2026, 3, 18), // Wednesday -> incomplete first history week
                durationMinutes = 90,
                sets = List(20) { LoggedSet(it + 1, SetResult.Reps(10)) },
            ),
            workoutOn(
                id = 2L,
                date = LocalDate.of(2026, 3, 23), // 6 sets, 60 min
                durationMinutes = 60,
                sets = List(6) { LoggedSet(it + 1, SetResult.Reps(10)) },
            ),
            // 2026-03-30 intentionally empty
            workoutOn(
                id = 3L,
                date = LocalDate.of(2026, 4, 6), // 9 sets, 30 min
                durationMinutes = 30,
                sets = List(9) { LoggedSet(it + 1, SetResult.Reps(10)) },
            ),
            workoutOn(
                id = 4L,
                date = LocalDate.of(2026, 4, 14), // 10 sets, 60 min
                durationMinutes = 60,
                sets = List(10) { LoggedSet(it + 1, SetResult.Reps(10)) },
            ),
        )

        val series = calculateWorkoutDynamicsSeries(
            completedWorkouts = workouts,
            period = DynamicsPeriod.WEEKS_8,
            selectedMetric = DynamicsWorkoutMetric.SETS,
            today = today,
            zoneId = utc,
            comparisonBaseline = DynamicsComparisonBaseline.FourWeekAverage,
        )

        assertTrue(series.isFirstHistoryWeekIncomplete)

        // SETS (SUM): (6 + 0 + 9) / 3 = 5.0, sampleSize = 3
        val setsComparison = series.comparisonFor(LocalDate.of(2026, 4, 13), DynamicsWorkoutMetric.SETS)
        assertEquals(3, setsComparison.baselineSampleSize)
        assertEquals(5.0, setsComparison.baselineValue!!, 0.001)
        assertEquals("+5 (+100%)", setsComparison.formattedDelta)
        assertEquals("Среднее за 3 недели", formatFourWeekAverageLabel(setsComparison.baselineSampleSize!!))

        // AVERAGE_DURATION (AVERAGE_OR_PEAK): (60 + 30) / 2 = 45 min, sampleSize = 2 (empty week excluded!)
        val avgDurComparison = series.comparisonFor(
            LocalDate.of(2026, 4, 13),
            DynamicsWorkoutMetric.AVERAGE_DURATION,
        )
        assertEquals(2, avgDurComparison.baselineSampleSize)
        assertEquals(45.0 * 60_000.0, avgDurComparison.baselineValue!!, 0.001)
    }

    @Test
    fun fourWeekAverageUsesSameDaysToDateForIncompleteCurrentWeek() {
        val today = LocalDate.of(2026, 4, 15) // Wednesday (Mon-Wed)
        // First history week starts on Monday 2026-03-16 -> complete, included!
        val workouts = listOf(
            // Week -4 (2026-03-16): Mon 4 sets, Fri 10 sets -> Mon-Wed = 4
            workoutOn(id = 1L, date = LocalDate.of(2026, 3, 16), sets = List(4) { LoggedSet(it + 1, SetResult.Reps(10)) }),
            workoutOn(id = 2L, date = LocalDate.of(2026, 3, 20), sets = List(10) { LoggedSet(it + 1, SetResult.Reps(10)) }),
            // Week -3 (2026-03-23): Tue 6 sets -> Mon-Wed = 6
            workoutOn(id = 3L, date = LocalDate.of(2026, 3, 24), sets = List(6) { LoggedSet(it + 1, SetResult.Reps(10)) }),
            // Week -2 (2026-03-30): Thu 8 sets -> Mon-Wed = 0
            workoutOn(id = 4L, date = LocalDate.of(2026, 4, 2), sets = List(8) { LoggedSet(it + 1, SetResult.Reps(10)) }),
            // Week -1 (2026-04-06): Wed 2 sets, Sat 12 sets -> Mon-Wed = 2
            workoutOn(id = 5L, date = LocalDate.of(2026, 4, 8), sets = List(2) { LoggedSet(it + 1, SetResult.Reps(10)) }),
            workoutOn(id = 6L, date = LocalDate.of(2026, 4, 11), sets = List(12) { LoggedSet(it + 1, SetResult.Reps(10)) }),
            // Current week (2026-04-13): Tue 6 sets
            workoutOn(id = 7L, date = LocalDate.of(2026, 4, 14), sets = List(6) { LoggedSet(it + 1, SetResult.Reps(10)) }),
        )

        val series = calculateWorkoutDynamicsSeries(
            completedWorkouts = workouts,
            period = DynamicsPeriod.WEEKS_8,
            selectedMetric = DynamicsWorkoutMetric.SETS,
            today = today,
            zoneId = utc,
            comparisonBaseline = DynamicsComparisonBaseline.FourWeekAverage,
        )

        assertFalse(series.isFirstHistoryWeekIncomplete)
        val comparison = series.comparisonFor(LocalDate.of(2026, 4, 13), DynamicsWorkoutMetric.SETS)
        // Mon-Wed values across 4 weeks: (4 + 6 + 0 + 2) / 4 = 3.0
        assertTrue(comparison.isSameDaysToDate)
        assertEquals(4, comparison.baselineSampleSize)
        assertEquals(3.0, comparison.baselineValue!!, 0.001)
        assertEquals("+3 (+100%)", comparison.formattedDelta)
    }

    @Test
    fun visiblePeriodAverageExcludesIncompleteCurrentWeekAndIncompleteFirstWeek() {
        val today = LocalDate.of(2026, 4, 15) // Wednesday -> current week 2026-04-13 is incomplete
        val workouts = listOf(
            // Incomplete first week (starts Thu 2026-03-26) -> excluded
            workoutOn(id = 1L, date = LocalDate.of(2026, 3, 26), sets = List(50) { LoggedSet(it + 1, SetResult.Reps(10)) }),
            // Completed visible week 2026-03-30: 4 sets
            workoutOn(id = 2L, date = LocalDate.of(2026, 3, 30), sets = List(4) { LoggedSet(it + 1, SetResult.Reps(10)) }),
            // Completed visible week 2026-04-06: 8 sets
            workoutOn(id = 3L, date = LocalDate.of(2026, 4, 6), sets = List(8) { LoggedSet(it + 1, SetResult.Reps(10)) }),
            // Incomplete current week 2026-04-13: 100 sets -> excluded!
            workoutOn(id = 4L, date = LocalDate.of(2026, 4, 14), sets = List(100) { LoggedSet(it + 1, SetResult.Reps(10)) }),
        )

        val series = calculateWorkoutDynamicsSeries(
            completedWorkouts = workouts,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsWorkoutMetric.SETS,
            today = today,
            zoneId = utc,
        )

        // Average of 2026-03-30 (4) and 2026-04-06 (8) = 6.0
        assertEquals(6.0, series.visiblePeriodAverage!!, 0.001)
    }

    @Test
    fun weekVariantFilterIncludesLightenedByDefaultAndFiltersBySelectedVariant() {
        val today = LocalDate.of(2026, 4, 19)
        val workouts = listOf(
            workoutOn(
                id = 1L,
                date = LocalDate.of(2026, 4, 13),
                weekVariant = WeekVariant.HEAVY,
                isLightened = false,
                sets = List(5) { LoggedSet(it + 1, SetResult.Reps(10)) },
            ),
            workoutOn(
                id = 2L,
                date = LocalDate.of(2026, 4, 15),
                weekVariant = WeekVariant.LIGHT,
                isLightened = true,
                sets = List(3) { LoggedSet(it + 1, SetResult.Reps(10)) },
            ),
        )

        // Default (null filter): all work including lightened = 8 sets
        val allSeries = calculateWorkoutDynamicsSeries(
            completedWorkouts = workouts,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsWorkoutMetric.SETS,
            today = today,
            zoneId = utc,
        )
        assertEquals(8.0, allSeries.weeks.last().value!!, 0.001)

        // Filtered by HEAVY: 5 sets
        val heavySeries = calculateWorkoutDynamicsSeries(
            completedWorkouts = workouts,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsWorkoutMetric.SETS,
            today = today,
            zoneId = utc,
            weekVariantFilter = WeekVariant.HEAVY,
        )
        assertEquals(5.0, heavySeries.weeks.last().value!!, 0.001)

        // Filtered by LIGHT: 3 sets (lightened session of LIGHT variant)
        val lightSeries = calculateWorkoutDynamicsSeries(
            completedWorkouts = workouts,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsWorkoutMetric.SETS,
            today = today,
            zoneId = utc,
            weekVariantFilter = WeekVariant.LIGHT,
        )
        assertEquals(3.0, lightSeries.weeks.last().value!!, 0.001)
    }

    @Test
    fun marksProgramSwitchesAndMixedWeekVariantsInContext() {
        val today = LocalDate.of(2026, 4, 19)
        val workouts = listOf(
            workoutOn(
                id = 1L,
                date = LocalDate.of(2026, 4, 6),
                programName = "Upper / Lower",
                weekVariant = WeekVariant.HEAVY,
                sets = List(4) { LoggedSet(it + 1, SetResult.Reps(10)) },
            ),
            workoutOn(
                id = 2L,
                date = LocalDate.of(2026, 4, 13),
                programName = "Full Body",
                weekVariant = WeekVariant.HEAVY,
                sets = List(3) { LoggedSet(it + 1, SetResult.Reps(10)) },
            ),
            workoutOn(
                id = 3L,
                date = LocalDate.of(2026, 4, 16),
                programName = "Full Body",
                weekVariant = WeekVariant.LIGHT,
                sets = List(3) { LoggedSet(it + 1, SetResult.Reps(10)) },
            ),
        )

        val series = calculateWorkoutDynamicsSeries(
            completedWorkouts = workouts,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsWorkoutMetric.SETS,
            today = today,
            zoneId = utc,
        )

        val prevWeek = series.weeks[series.weeks.lastIndex - 1]
        assertFalse(prevWeek.hasProgramSwitch)
        assertFalse(prevWeek.hasMixedWeekVariants)
        assertEquals(listOf("Upper / Lower"), prevWeek.programNames)
        assertEquals(setOf(WeekVariant.HEAVY), prevWeek.weekVariants)

        val currentWeek = series.weeks.last()
        assertTrue(currentWeek.hasProgramSwitch)
        assertTrue(currentWeek.hasMixedWeekVariants)
        assertEquals(listOf("Full Body"), currentWeek.programNames)
        assertEquals(setOf(WeekVariant.HEAVY, WeekVariant.LIGHT), currentWeek.weekVariants)
    }

    @Test
    fun muscleSliceHasFiveMetricsWithoutTonnageAndDefaultsToPrimarySets() {
        assertEquals(DynamicsMuscleMetric.PRIMARY_SETS, DynamicsMuscleMetric.DEFAULT)
        assertEquals(
            listOf(
                DynamicsMuscleMetric.PRIMARY_SETS,
                DynamicsMuscleMetric.ASSISTING_SETS,
                DynamicsMuscleMetric.PRIMARY_DAYS,
                DynamicsMuscleMetric.PRIMARY_EXERCISES,
                DynamicsMuscleMetric.PRIMARY_SHARE,
            ),
            DynamicsMuscleMetric.entries,
        )
        assertTrue(DynamicsMuscleMetric.entries.none { it.label.contains("тоннаж", ignoreCase = true) })
        assertEquals(DynamicsChartType.BAR, DynamicsMuscleMetric.PRIMARY_SETS.chartType)
        assertEquals(DynamicsChartType.BAR, DynamicsMuscleMetric.ASSISTING_SETS.chartType)
        assertEquals(DynamicsChartType.BAR, DynamicsMuscleMetric.PRIMARY_DAYS.chartType)
        assertEquals(DynamicsChartType.BAR, DynamicsMuscleMetric.PRIMARY_EXERCISES.chartType)
        assertEquals(DynamicsChartType.LINE, DynamicsMuscleMetric.PRIMARY_SHARE.chartType)
    }

    @Test
    fun muscleSliceCalculatesAllMetricsUsingHierarchyAndExcludesDistanceWithoutSummingPairedSets() {
        val today = LocalDate.of(2026, 4, 19) // Sunday (full week 2026-04-13..2026-04-19)
        val monday = LocalDate.of(2026, 4, 13)
        val wednesday = LocalDate.of(2026, 4, 15)

        val w1 = workoutOn(
            id = 1L,
            date = monday,
            exercises = listOf(
                muscleExercise(
                    id = 10L,
                    name = "Incline Bench",
                    catalogId = "incline_bench",
                    primary = setOf(MuscleId.PECTORALIS_MAJOR_CLAVICULAR), // child of CHEST
                    assisting = setOf(MuscleId.TRICEPS, MuscleId.DELTOID_ANTERIOR),
                    setCount = 3,
                ),
                muscleExercise(
                    id = 11L,
                    name = "Dips",
                    catalogId = "dips",
                    primary = setOf(MuscleId.TRICEPS),
                    assisting = setOf(MuscleId.PECTORALIS_MAJOR), // assisting for CHEST
                    setCount = 2,
                ),
                muscleExercise(
                    id = 12L,
                    name = "Running",
                    catalogId = "run",
                    type = ExerciseType.DISTANCE,
                    primary = setOf(MuscleId.CHEST), // Distance must be excluded by #90
                    setCount = 4,
                ),
            ),
        )
        val w2 = workoutOn(
            id = 2L,
            date = wednesday,
            exercises = listOf(
                muscleExercise(
                    id = 13L,
                    name = "Flat Bench",
                    catalogId = "flat_bench",
                    primary = setOf(MuscleId.CHEST),
                    setCount = 3,
                ),
                muscleExercise(
                    id = 14L,
                    name = "Squat",
                    catalogId = "squat",
                    primary = setOf(MuscleId.QUADRICEPS),
                    setCount = 2,
                ),
            ),
        )

        val series = calculateMuscleDynamicsSeries(
            completedWorkouts = listOf(w1, w2),
            muscleId = MuscleId.CHEST,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsMuscleMetric.PRIMARY_SETS,
            today = today,
            zoneId = utc,
        )

        val point = series.weeks.last()
        // Primary sets for CHEST: 3 (Incline Bench) + 3 (Flat Bench) = 6 (Distance excluded)
        assertEquals(6, point.metrics.primarySets)
        // Assisting sets for CHEST: 2 (Dips) — kept separate from primarySets (not summed to 8)
        assertEquals(2, point.metrics.assistingSets)
        // Days with direct CHEST load: Mon + Wed = 2
        assertEquals(2, point.metrics.primaryDays)
        // Unique exercises with direct CHEST load: Incline Bench + Flat Bench = 2
        assertEquals(2, point.metrics.primaryExercises)
        // Total direct strength sets in week: 3 (Incline) + 2 (Dips) + 3 (Flat) + 2 (Squat) = 10 -> 6/10 = 60%
        assertEquals(60.0, point.metrics.primarySharePercent!!, 1e-6)
        assertEquals(6.0, point.value!!, 1e-6)
        assertEquals(2, point.workouts.size)
    }

    @Test
    fun muscleShareUsesNullGapsAndPercentagePointDeltas() {
        val today = LocalDate.of(2026, 4, 19) // Sunday (week 2026-04-13)
        val prevWeekMonday = LocalDate.of(2026, 4, 6)
        val currWeekMonday = LocalDate.of(2026, 4, 13)
        // Two weeks ago (2026-03-30) has no workouts -> null share (gap in line chart)

        val wPrev = workoutOn(
            id = 1L,
            date = prevWeekMonday,
            exercises = listOf(
                muscleExercise(id = 10L, name = "Bench", primary = setOf(MuscleId.CHEST), setCount = 5),
                muscleExercise(id = 11L, name = "Squat", primary = setOf(MuscleId.QUADRICEPS), setCount = 5),
            ),
        ) // 50%
        val wCurr = workoutOn(
            id = 2L,
            date = currWeekMonday,
            exercises = listOf(
                muscleExercise(id = 12L, name = "Bench", primary = setOf(MuscleId.CHEST), setCount = 11),
                muscleExercise(id = 13L, name = "Squat", primary = setOf(MuscleId.QUADRICEPS), setCount = 9),
            ),
        ) // 55% -> +5 п. п.

        val series = calculateMuscleDynamicsSeries(
            completedWorkouts = listOf(wPrev, wCurr),
            muscleId = MuscleId.CHEST,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsMuscleMetric.PRIMARY_SHARE,
            today = today,
            zoneId = utc,
        )

        val twoWeeksAgo = series.weeks[series.weeks.lastIndex - 2]
        assertNull(twoWeeksAgo.value)

        val prevPoint = series.weeks[series.weeks.lastIndex - 1]
        assertEquals(50.0, prevPoint.value!!, 1e-6)
        assertEquals(DYNAMICS_NO_DATA_LABEL, series.comparisonFor(prevPoint.weekStart, DynamicsMuscleMetric.PRIMARY_SHARE).formattedDelta)

        val currPoint = series.weeks.last()
        assertEquals(55.0, currPoint.value!!, 1e-6)
        val delta = series.comparisonFor(currPoint.weekStart, DynamicsMuscleMetric.PRIMARY_SHARE)
        assertEquals(DynamicsDeltaStatus.CHANGE, delta.deltaStatus)
        assertEquals("+5 п. п.", delta.formattedDelta)

        // Direct formatting edge cases for percentage points
        assertEquals("−5 п. п.", formatMuscleDynamicsDelta(DynamicsMuscleMetric.PRIMARY_SHARE, 45.0, 50.0).formatted)
        assertEquals("+5,5 п. п.", formatMuscleDynamicsDelta(DynamicsMuscleMetric.PRIMARY_SHARE, 55.5, 50.0).formatted)
        assertEquals(DYNAMICS_NO_CHANGE_LABEL, formatMuscleDynamicsDelta(DynamicsMuscleMetric.PRIMARY_SHARE, 50.0, 50.0).formatted)
        assertEquals(DYNAMICS_NO_DATA_LABEL, formatMuscleDynamicsDelta(DynamicsMuscleMetric.PRIMARY_SHARE, null, 50.0).formatted)
        assertEquals(DYNAMICS_NO_DATA_LABEL, formatMuscleDynamicsDelta(DynamicsMuscleMetric.PRIMARY_SHARE, 50.0, null).formatted)
    }

    @Test
    fun muscleSliceSupportsSameDaysToDateFourWeekAvgVisibleAvgAndWeekVariantFilter() {
        val today = LocalDate.of(2026, 4, 15) // Wednesday (Mon–Wed = 3 days)
        val workouts = listOf(
            // First history week starts Tuesday 2026-03-17 -> incomplete first week, excluded from 4-week avg & visible avg
            workoutOn(
                id = 1L,
                date = LocalDate.of(2026, 3, 17),
                weekVariant = WeekVariant.HEAVY,
                exercises = listOf(muscleExercise(id = 10L, name = "Bench", primary = setOf(MuscleId.CHEST), setCount = 20)),
            ),
            // Week 2026-03-30 (complete): Mon 4 sets (HEAVY), Fri 6 sets (HEAVY) -> same-days Mon-Wed = 4, full = 10
            workoutOn(
                id = 2L,
                date = LocalDate.of(2026, 3, 30),
                weekVariant = WeekVariant.HEAVY,
                exercises = listOf(muscleExercise(id = 11L, name = "Bench", primary = setOf(MuscleId.CHEST), setCount = 4)),
            ),
            workoutOn(
                id = 3L,
                date = LocalDate.of(2026, 4, 3),
                weekVariant = WeekVariant.HEAVY,
                exercises = listOf(muscleExercise(id = 12L, name = "Bench", primary = setOf(MuscleId.CHEST), setCount = 6)),
            ),
            // Week 2026-04-06 (complete): Tue 6 sets (HEAVY), Thu 4 sets (LIGHT)
            workoutOn(
                id = 4L,
                date = LocalDate.of(2026, 4, 7),
                weekVariant = WeekVariant.HEAVY,
                exercises = listOf(muscleExercise(id = 13L, name = "Bench", primary = setOf(MuscleId.CHEST), setCount = 6)),
            ),
            workoutOn(
                id = 5L,
                date = LocalDate.of(2026, 4, 9),
                weekVariant = WeekVariant.LIGHT,
                exercises = listOf(muscleExercise(id = 14L, name = "Bench", primary = setOf(MuscleId.CHEST), setCount = 4)),
            ),
            // Current incomplete week 2026-04-13: Mon 8 sets (HEAVY)
            workoutOn(
                id = 6L,
                date = LocalDate.of(2026, 4, 13),
                weekVariant = WeekVariant.HEAVY,
                exercises = listOf(muscleExercise(id = 15L, name = "Bench", primary = setOf(MuscleId.CHEST), setCount = 8)),
            ),
        )

        val heavySeries = calculateMuscleDynamicsSeries(
            completedWorkouts = workouts,
            muscleId = MuscleId.CHEST,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsMuscleMetric.PRIMARY_SETS,
            today = today,
            zoneId = utc,
            comparisonBaseline = DynamicsComparisonBaseline.FourWeekAverage,
            weekVariantFilter = WeekVariant.HEAVY,
        )

        // Eligible weeks in 4-week avg before 2026-04-13 (excluding incomplete first week 2026-03-16):
        // 2026-03-23 (0), 2026-03-30 (same-days Mon-Wed = 4), 2026-04-06 (same-days Mon-Wed = 6) -> avg = 10/3 = 3.333...
        val currComparison = heavySeries.comparisonFor(LocalDate.of(2026, 4, 13), DynamicsMuscleMetric.PRIMARY_SETS)
        assertTrue(currComparison.isSameDaysToDate)
        assertEquals(3, currComparison.baselineSampleSize)
        assertEquals(10.0 / 3.0, currComparison.baselineValue!!, 1e-6)

        // Visible period (4 weeks: 03-23, 03-30, 04-06, 04-13):
        // Excludes incomplete current week 04-13; 03-23=0, 03-30=10, 04-06=6 (LIGHT Thu excluded!) -> avg = 16/3
        assertEquals(16.0 / 3.0, heavySeries.visiblePeriodAverage!!, 1e-6)
    }

    @Test
    fun measuredBodyWeightRecalculatesIncompleteWeeksAndKeepsEmptyWeeksAsGaps() {
        val today = LocalDate.of(2026, 4, 19)
        val earlier = LocalDate.of(2026, 3, 30)
        val latest = LocalDate.of(2026, 4, 13)
        val sample = muscleExercise(id = 10L, name = "Weighted pull-up")
        val exercise = sample.copy(snapshot = checkNotNull(sample.snapshot).copy(
            weightRecordingMethod = WeightRecordingMethod.ADDED_WEIGHT,
            bodyWeightParticipation = BodyWeightParticipation.FULL,
        ))
        val workouts = listOf(
            workoutOn(id = 1L, date = earlier, exercises = listOf(exercise)),
            workoutOn(id = 2L, date = latest, exercises = listOf(exercise)),
        )
        fun measurement(id: Long, date: LocalDate, kg: Double) = BodyMeasurementEntry(
            id = id,
            recordedAtMinuteMillis = date.atStartOfDay(utc).toInstant().toEpochMilli(),
            measurements = listOf(
                BodyMeasurement(id, id, BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, kg),
            ),
        )
        fun series(vararg entries: BodyMeasurementEntry) = calculateWorkoutDynamicsSeries(
            completedWorkouts = workouts,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsWorkoutMetric.EXTERNAL_TONNAGE,
            today = today,
            zoneId = utc,
            comparisonBaseline = DynamicsComparisonBaseline.ManualWeek(earlier),
            measurements = entries.toList(),
        )

        val before = series(measurement(2L, latest, 80.0))
        val current = checkNotNull(before.weeks.last().tonnage)
        val baseline = checkNotNull(current.previous)
        assertTrue(current.current.estimated.isComplete)
        assertEquals(1400.0, current.current.estimated.tonnageKg)
        assertFalse(baseline.estimated.isComplete)
        assertEquals(600.0, baseline.estimated.tonnageKg)
        val gap = checkNotNull(before.weeks.first { it.weekStart == earlier.plusWeeks(1) }.tonnage)
        assertNull(gap.current.externalKg)
        assertNull(gap.current.estimated.tonnageKg)

        val after = series(measurement(1L, earlier, 70.0), measurement(2L, latest, 80.0))
        val corrected = checkNotNull(after.weeks.last().tonnage?.previous)
        assertTrue(corrected.estimated.isComplete)
        assertEquals(1300.0, corrected.estimated.tonnageKg)
        assertEquals(600.0, corrected.externalKg)
    }

    private fun muscleExercise(
        id: Long,
        name: String,
        catalogId: String = name.lowercase(),
        type: ExerciseType = ExerciseType.WEIGHT_AND_REPS,
        primary: Set<MuscleId> = emptySet(),
        assisting: Set<MuscleId> = emptySet(),
        setCount: Int = 1,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = name,
        catalogExerciseId = catalogId,
        type = type,
        sets = List(setCount) { idx ->
            val result = when (type) {
                ExerciseType.WEIGHT_AND_REPS -> SetResult.WeightAndReps(60.0, 10)
                ExerciseType.REPS -> SetResult.Reps(10)
                ExerciseType.DURATION -> SetResult.Duration(60)
                ExerciseType.DISTANCE -> SetResult.Distance(1000.0)
            }
            LoggedSet(idx + 1, result)
        },
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = name,
            variantName = "Base",
            type = type,
            muscles = MuscleMarkup(primary = primary, assisting = assisting),
        ),
    )

    private fun workoutOn(
        id: Long,
        date: LocalDate,
        durationMinutes: Long? = 45,
        programName: String = "Demo Program",
        weekVariant: WeekVariant = WeekVariant.REGULAR,
        isLightened: Boolean = false,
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
                programName = programName,
                dayName = "Day $id",
                startedAtMillis = startedAtMillis,
                finishedAtMillis = finishedAtMillis,
                weekVariant = weekVariant,
                isLightened = isLightened,
            ),
            exercises = exercises,
        )
    }
}
