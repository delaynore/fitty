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
import java.time.ZoneOffset

class DynamicsExerciseSeriesModelTest {

    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 4, 15) // Wednesday

    private fun epochAt(date: LocalDate, hour: Int = 10, minute: Int = 0): Long =
        date.atTime(hour, minute).toInstant(zone).toEpochMilli()

    private fun weightedSession(
        id: Long,
        date: LocalDate,
        hour: Int = 10,
        exerciseName: String = "Жим лёжа",
        variantId: String = "bench_barbell",
        method: WeightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        sets: List<SetResult>,
        weekVariant: WeekVariant = WeekVariant.REGULAR,
        isLightened: Boolean = false,
        dayName: String = "Верх А",
        programName: String = "Сила",
    ): WorkoutSession = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = programName,
            dayName = dayName,
            finishedAtMillis = epochAt(date, hour),
            weekVariant = weekVariant,
            isLightened = isLightened,
        ),
        exercises = listOf(
            WorkoutExercise(
                id = id * 10,
                name = exerciseName,
                type = ExerciseType.WEIGHT_AND_REPS,
                catalogVariantId = variantId,
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = exerciseName,
                    variantName = "Штанга",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    weightRecordingMethod = method,
                ),
                sets = sets.mapIndexed { idx, res -> LoggedSet(position = idx + 1, result = res) },
            ),
        ),
    )

    private fun typedSession(
        id: Long,
        date: LocalDate,
        hour: Int = 10,
        exerciseName: String,
        variantId: String,
        type: ExerciseType,
        sets: List<SetResult>,
        dayName: String = "День 1",
    ): WorkoutSession = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = "Общая",
            dayName = dayName,
            finishedAtMillis = epochAt(date, hour),
        ),
        exercises = listOf(
            WorkoutExercise(
                id = id * 10,
                name = exerciseName,
                type = type,
                catalogVariantId = variantId,
                sets = sets.mapIndexed { idx, res -> LoggedSet(position = idx + 1, result = res) },
            ),
        ),
    )

    @Test
    fun weightedExerciseDefaultsToE1rmAndFallsBackToMaxWeightWhenNoSetsUpTo15Reps() {
        val withEligibleSets = listOf(
            weightedSession(
                id = 1,
                date = LocalDate.of(2026, 4, 10),
                sets = listOf(SetResult.WeightAndReps(100.0, 5)),
            ),
        )
        val key = listDynamicsExerciseOptions(withEligibleSets).single().key
        val defaultMetricEligible = defaultExerciseDynamicsMetric(
            completedWorkouts = withEligibleSets,
            exerciseKey = key,
        )
        assertEquals(DynamicsExerciseMetric.E1RM, defaultMetricEligible)

        val onlyHighRepSets = listOf(
            weightedSession(
                id = 2,
                date = LocalDate.of(2026, 4, 10),
                sets = listOf(SetResult.WeightAndReps(40.0, 20), SetResult.WeightAndReps(45.0, 18)),
            ),
        )
        val highRepKey = listDynamicsExerciseOptions(onlyHighRepSets).single().key
        val defaultMetricFallback = defaultExerciseDynamicsMetric(
            completedWorkouts = onlyHighRepSets,
            exerciseKey = highRepKey,
        )
        assertEquals(DynamicsExerciseMetric.MAX_WEIGHT, defaultMetricFallback)
    }

    @Test
    fun addedWeightAndAssistanceExposeExpectedMetricsOnly() {
        val addedMetrics = availableExerciseMetrics(
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = WeightRecordingMethod.ADDED_WEIGHT,
        )
        assertEquals(DynamicsExerciseMetric.MAX_ADDED_WEIGHT, addedMetrics.first())
        assertTrue(DynamicsExerciseMetric.MAX_ADDED_WEIGHT in addedMetrics)
        assertTrue(DynamicsExerciseMetric.EXTERNAL_TONNAGE in addedMetrics)
        assertTrue(DynamicsExerciseMetric.WORKOUTS in addedMetrics)
        assertTrue(DynamicsExerciseMetric.SETS in addedMetrics)

        val assistanceMetrics = availableExerciseMetrics(
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
        )
        assertEquals(DynamicsExerciseMetric.MIN_ASSISTANCE, assistanceMetrics.first())
        assertTrue(DynamicsExerciseMetric.MIN_ASSISTANCE in assistanceMetrics)
        assertFalse(DynamicsExerciseMetric.EXTERNAL_TONNAGE in assistanceMetrics)
        assertFalse(DynamicsExerciseMetric.E1RM in assistanceMetrics)
    }

    @Test
    fun assistancePicksMinimumWeightAsPeakAndIgnoresTonnageAndE1rm() {
        val sessions = listOf(
            weightedSession(
                id = 1,
                date = LocalDate.of(2026, 4, 10),
                exerciseName = "Подтягивания в гравитроне",
                variantId = "gravitron_pullup",
                method = WeightRecordingMethod.ASSISTANCE,
                sets = listOf(
                    SetResult.WeightAndReps(30.0, 8),
                    SetResult.WeightAndReps(20.0, 6),
                    SetResult.WeightAndReps(25.0, 8),
                ),
            ),
        )
        val key = listDynamicsExerciseOptions(sessions).single().key
        val series = calculateExerciseDynamicsSeries(
            completedWorkouts = sessions,
            exerciseKey = key,
            mode = DynamicsExerciseMode.BY_WORKOUT,
            period = DynamicsPeriod.WEEKS_8,
            selectedMetric = DynamicsExerciseMetric.MIN_ASSISTANCE,
            today = today,
            zoneId = zone,
        )

        val point = series.workoutPoints.single()
        assertEquals(20.0, point.value!!, 1e-6)
        val peak = point.peakByMetric[DynamicsExerciseMetric.MIN_ASSISTANCE]
        assertNotNull(peak)
        assertEquals(SetResult.WeightAndReps(20.0, 6), peak!!.setResult)
        assertEquals(1, peak.achievementCount)
        assertNull(point.metrics.e1rmKg)
        assertEquals(0.0, point.metrics.externalTonnageKg, 1e-6)
    }

    @Test
    fun peakTieBreakerPrefersMoreRepsThenLatestTimestampAndCountsAchievements() {
        val sessions = listOf(
            weightedSession(
                id = 10,
                date = LocalDate.of(2026, 4, 13), // Monday
                hour = 9,
                sets = listOf(
                    SetResult.WeightAndReps(100.0, 5),
                    SetResult.WeightAndReps(100.0, 8),
                ),
                dayName = "Понедельник",
            ),
            weightedSession(
                id = 11,
                date = LocalDate.of(2026, 4, 15), // Wednesday (same week)
                hour = 18,
                sets = listOf(
                    SetResult.WeightAndReps(100.0, 8),
                    SetResult.WeightAndReps(90.0, 10),
                ),
                dayName = "Среда",
            ),
        )
        val key = listDynamicsExerciseOptions(sessions).single().key
        val weekSeries = calculateExerciseDynamicsSeries(
            completedWorkouts = sessions,
            exerciseKey = key,
            mode = DynamicsExerciseMode.BY_WEEK,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsExerciseMetric.MAX_WEIGHT,
            today = today,
            zoneId = zone,
        )

        val currentWeekPoint = weekSeries.weekPoints.last()
        val peak = currentWeekPoint.peakByMetric[DynamicsExerciseMetric.MAX_WEIGHT]
        assertNotNull(peak)
        // Three sets hit 100 kg; tie-breaker picks 8 reps over 5 reps, then later session 11 over 10
        assertEquals(3, peak!!.achievementCount)
        assertEquals(11L, peak.sessionId)
        assertEquals(SetResult.WeightAndReps(100.0, 8), peak.setResult)
        assertEquals("Среда", peak.dayName)
    }

    @Test
    fun byWorkoutComparesWithPreviousOrManualWorkoutAndByWeekPreservesPeriodWithFourWeekAverage() {
        val sessions = listOf(
            weightedSession(
                id = 1,
                date = LocalDate.of(2026, 3, 23), // 3 weeks ago Mon
                sets = listOf(SetResult.WeightAndReps(80.0, 5)),
            ),
            weightedSession(
                id = 2,
                date = LocalDate.of(2026, 3, 30), // 2 weeks ago Mon
                sets = listOf(SetResult.WeightAndReps(90.0, 5)),
            ),
            weightedSession(
                id = 3,
                date = LocalDate.of(2026, 4, 6), // prev week Mon
                sets = listOf(SetResult.WeightAndReps(100.0, 5)),
            ),
            weightedSession(
                id = 4,
                date = LocalDate.of(2026, 4, 15), // current week Wed
                sets = listOf(SetResult.WeightAndReps(110.0, 5)),
            ),
        )
        val key = listDynamicsExerciseOptions(sessions).single().key

        // ByWorkout with PreviousWorkout baseline
        val byWorkoutPrev = calculateExerciseDynamicsSeries(
            completedWorkouts = sessions,
            exerciseKey = key,
            mode = DynamicsExerciseMode.BY_WORKOUT,
            period = DynamicsPeriod.WEEKS_12,
            selectedMetric = DynamicsExerciseMetric.MAX_WEIGHT,
            today = today,
            zoneId = zone,
            workoutBaseline = DynamicsExerciseWorkoutBaseline.PreviousWorkout,
        )
        assertEquals(DynamicsPeriod.WEEKS_12, byWorkoutPrev.period)
        val lastWorkout = byWorkoutPrev.workoutPoints.last()
        val prevComp = lastWorkout.comparisonByMetric[DynamicsExerciseMetric.MAX_WEIGHT]!!
        assertEquals(110.0, prevComp.currentValue!!, 1e-6)
        assertEquals(100.0, prevComp.baselineValue!!, 1e-6)
        assertEquals("+10 кг (+10%)", prevComp.formattedDelta)

        // ByWorkout with ManualWorkout baseline (session 1 = 80 kg)
        val byWorkoutManual = calculateExerciseDynamicsSeries(
            completedWorkouts = sessions,
            exerciseKey = key,
            mode = DynamicsExerciseMode.BY_WORKOUT,
            period = DynamicsPeriod.WEEKS_12,
            selectedMetric = DynamicsExerciseMetric.MAX_WEIGHT,
            today = today,
            zoneId = zone,
            workoutBaseline = DynamicsExerciseWorkoutBaseline.ManualWorkout(1L),
        )
        val manualComp = byWorkoutManual.workoutPoints.last()
            .comparisonByMetric[DynamicsExerciseMetric.MAX_WEIGHT]!!
        assertEquals(80.0, manualComp.baselineValue!!, 1e-6)
        assertEquals("+30 кг (+37,5%)", manualComp.formattedDelta)

        // ByWeek preserving period = WEEKS_12 with FourWeekAverage baseline (same-days-to-date Mon-Wed)
        val byWeekAvg = calculateExerciseDynamicsSeries(
            completedWorkouts = sessions,
            exerciseKey = key,
            mode = DynamicsExerciseMode.BY_WEEK,
            period = DynamicsPeriod.WEEKS_12,
            selectedMetric = DynamicsExerciseMetric.MAX_WEIGHT,
            today = today,
            zoneId = zone,
            weekBaseline = DynamicsComparisonBaseline.FourWeekAverage,
        )
        assertEquals(DynamicsPeriod.WEEKS_12, byWeekAvg.period)
        assertEquals(12, byWeekAvg.weekPoints.size)
        val currentWeekComp = byWeekAvg.weekPoints.last()
            .comparisonByMetric[DynamicsExerciseMetric.MAX_WEIGHT]!!
        assertTrue(currentWeekComp.isSameDaysToDate)
        assertEquals(3, currentWeekComp.baselineSampleSize)
        assertEquals(90.0, currentWeekComp.baselineValue!!, 1e-6) // avg(80, 90, 100) = 90
    }

    @Test
    fun repsDistanceAndDurationComputeMaxPerSetTotalsAndCounts() {
        val repsSession = typedSession(
            id = 1,
            date = LocalDate.of(2026, 4, 14),
            exerciseName = "Отжимания",
            variantId = "pushups",
            type = ExerciseType.REPS,
            sets = listOf(SetResult.Reps(20), SetResult.Reps(25)),
        )
        val repsKey = listDynamicsExerciseOptions(listOf(repsSession)).single().key
        val repsSeries = calculateExerciseDynamicsSeries(
            completedWorkouts = listOf(repsSession),
            exerciseKey = repsKey,
            mode = DynamicsExerciseMode.BY_WORKOUT,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsExerciseMetric.MAX_REPS,
            today = today,
            zoneId = zone,
        )
        val repsMetrics = repsSeries.workoutPoints.single().metrics
        assertEquals(25, repsMetrics.maxReps)
        assertEquals(45, repsMetrics.totalReps)
        assertEquals(2, repsMetrics.sets)
        assertEquals(1, repsMetrics.workouts)

        val distSession = typedSession(
            id = 2,
            date = LocalDate.of(2026, 4, 14),
            exerciseName = "Бег",
            variantId = "running",
            type = ExerciseType.DISTANCE,
            sets = listOf(SetResult.Distance(1500.0), SetResult.Distance(2500.0)),
        )
        val distKey = listDynamicsExerciseOptions(listOf(distSession)).single().key
        val distSeries = calculateExerciseDynamicsSeries(
            completedWorkouts = listOf(distSession),
            exerciseKey = distKey,
            mode = DynamicsExerciseMode.BY_WORKOUT,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsExerciseMetric.MAX_DISTANCE,
            today = today,
            zoneId = zone,
        )
        val distMetrics = distSeries.workoutPoints.single().metrics
        assertEquals(2500.0, distMetrics.maxDistanceMeters!!, 1e-6)
        assertEquals(4000.0, distMetrics.totalDistanceMeters, 1e-6)

        val durSession = typedSession(
            id = 3,
            date = LocalDate.of(2026, 4, 14),
            exerciseName = "Планка",
            variantId = "plank",
            type = ExerciseType.DURATION,
            sets = listOf(SetResult.Duration(60), SetResult.Duration(95)),
        )
        val durKey = listDynamicsExerciseOptions(listOf(durSession)).single().key
        val durSeries = calculateExerciseDynamicsSeries(
            completedWorkouts = listOf(durSession),
            exerciseKey = durKey,
            mode = DynamicsExerciseMode.BY_WORKOUT,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsExerciseMetric.MAX_DURATION,
            today = today,
            zoneId = zone,
        )
        val durMetrics = durSeries.workoutPoints.single().metrics
        assertEquals(95, durMetrics.maxDurationSeconds)
        assertEquals(155, durMetrics.totalDurationSeconds)
    }
}
