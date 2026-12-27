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
        isPerSideSet: Boolean = false,
        machineStartingResistanceMode: MachineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
        sets: List<SetResult>,
        weekVariant: WeekVariant = WeekVariant.REGULAR,
        isLightened: Boolean = false,
        dayName: String = "Верх А",
        trainingDayId: Long? = null,
        programName: String = "Сила",
    ): WorkoutSession = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = programName,
            dayName = dayName,
            trainingDayId = trainingDayId,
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
                    isPerSideSet = isPerSideSet,
                    machineStartingResistanceMode = machineStartingResistanceMode,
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
        val defaultMetricEligible = calculateExerciseDynamicsSeries(
            completedWorkouts = withEligibleSets,
            exerciseKey = key,
            today = today,
            zoneId = zone,
        ).selectedMetric
        assertEquals(DynamicsExerciseMetric.E1RM, defaultMetricEligible)

        val onlyHighRepSets = listOf(
            weightedSession(
                id = 2,
                date = LocalDate.of(2026, 4, 10),
                sets = listOf(SetResult.WeightAndReps(40.0, 20), SetResult.WeightAndReps(45.0, 18)),
            ),
        )
        val highRepKey = listDynamicsExerciseOptions(onlyHighRepSets).single().key
        val defaultMetricFallback = calculateExerciseDynamicsSeries(
            completedWorkouts = onlyHighRepSets,
            exerciseKey = highRepKey,
            today = today,
            zoneId = zone,
        ).selectedMetric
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
        assertTrue(DynamicsExerciseMetric.EXTERNAL_TONNAGE in assistanceMetrics)
        assertFalse(DynamicsExerciseMetric.E1RM in assistanceMetrics)
    }

    @Test
    fun weeklyLoadIncreaseKeepsTheWorkoutDatesSeparateFromWeeklyTotals() {
        val dates = listOf(today.minusDays(8), today.minusDays(7), today)
        val sessions = dates.mapIndexed { index, date ->
            val workout = weightedSession(
                id = index + 1L,
                date = date,
                method = WeightRecordingMethod.ASSISTANCE,
                exerciseName = "Гравитрон",
                variantId = "gravitron",
                trainingDayId = 1L,
                sets = listOf(SetResult.WeightAndReps(30.0, 10)),
            )
            val exercise = workout.exercises.single()
            workout.copy(
                summary = workout.summary.copy(startedAtMillis = epochAt(date, 9)),
                exercises = listOf(exercise.copy(snapshot = requireNotNull(exercise.snapshot).copy(
                    bodyWeightParticipation = BodyWeightParticipation.FULL,
                ))),
            )
        }
        fun weight(id: Long, date: LocalDate, kg: Double) = BodyMeasurementEntry(
            id, epochAt(date, 8),
            listOf(BodyMeasurement(id, id, BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, kg)),
        )
        val series = calculateExerciseDynamicsSeries(
            completedWorkouts = sessions,
            exerciseKey = listDynamicsExerciseOptions(sessions).single().key,
            mode = DynamicsExerciseMode.BY_WEEK,
            selectedMetric = DynamicsExerciseMetric.EXTERNAL_TONNAGE,
            measurements = listOf(weight(1L, dates.first(), 80.0), weight(2L, today, 85.0)),
            today = today,
            zoneId = zone,
        )
        val week = series.weekPoints.last()
        val workout = requireNotNull(week.loadIncreaseWorkout)
        assertEquals(today.minusDays(7), workout.progressEvaluation.baselineDate)
        assertEquals(today, workout.localDate)
        assertEquals(500.0, workout.bodyWeightLoadIncrease?.previousTonnageKg)
        assertEquals(1_000.0, week.tonnage?.previous?.estimated?.tonnageKg)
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

    @Test
    fun incompatibleSnapshotsSplitIntoSeparateSwitchableSeriesWithoutMixing() {
        val sessions = listOf(
            // Series 1: TOTAL_WEIGHT, bilateral, FULL_WEIGHT
            weightedSession(
                id = 1,
                date = LocalDate.of(2026, 4, 1),
                variantId = "press_var",
                method = WeightRecordingMethod.TOTAL_WEIGHT,
                isPerSideSet = false,
                machineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
                sets = listOf(SetResult.WeightAndReps(80.0, 8)),
            ),
            // Series 2: WEIGHT_PER_IMPLEMENT, per-side
            weightedSession(
                id = 2,
                date = LocalDate.of(2026, 4, 6),
                variantId = "press_var",
                method = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                isPerSideSet = true,
                sets = listOf(SetResult.WeightAndReps(24.0, 10)),
            ),
            // Series 3: MACHINE_LOAD, PLATES_ONLY
            weightedSession(
                id = 3,
                date = LocalDate.of(2026, 4, 10),
                variantId = "press_var",
                method = WeightRecordingMethod.MACHINE_LOAD,
                machineStartingResistanceMode = MachineStartingResistanceMode.PLATES_ONLY,
                sets = listOf(SetResult.WeightAndReps(60.0, 10)),
            ),
            // Series 4: ExerciseType.REPS for same catalogVariantId (most recent)
            typedSession(
                id = 4,
                date = LocalDate.of(2026, 4, 14),
                exerciseName = "Жим лёжа",
                variantId = "press_var",
                type = ExerciseType.REPS,
                sets = listOf(SetResult.Reps(25)),
            ),
        )
        val key = listDynamicsExerciseOptions(sessions).single().key

        // Default selects most recent snapshot series (REPS, session 4)
        val defaultSeries = calculateExerciseDynamicsSeries(
            completedWorkouts = sessions,
            exerciseKey = key,
            mode = DynamicsExerciseMode.BY_WORKOUT,
            period = DynamicsPeriod.WEEKS_8,
            today = today,
            zoneId = zone,
        )
        assertTrue(defaultSeries.hasMultipleSnapshotSeries)
        assertEquals(4, defaultSeries.snapshotSeries.size)
        assertEquals(listOf(4L), defaultSeries.workoutPoints.map { it.sessionId })
        assertEquals(DynamicsExerciseMetric.MAX_REPS, defaultSeries.selectedMetric)

        // Switch to TOTAL_WEIGHT series (session 1) -> only session 1 appears, weighted metrics
        val totalWeightSeriesKey = defaultSeries.snapshotSeries
            .first { it.weightRecordingMethod == WeightRecordingMethod.TOTAL_WEIGHT }
            .key
        val totalWeightSeries = calculateExerciseDynamicsSeries(
            completedWorkouts = sessions,
            exerciseKey = key,
            mode = DynamicsExerciseMode.BY_WORKOUT,
            period = DynamicsPeriod.WEEKS_8,
            selectedSnapshotSeriesKey = totalWeightSeriesKey,
            today = today,
            zoneId = zone,
        )
        assertEquals(totalWeightSeriesKey, totalWeightSeries.selectedSnapshotSeriesKey)
        assertEquals(listOf(1L), totalWeightSeries.workoutPoints.map { it.sessionId })
        assertEquals(DynamicsExerciseMetric.E1RM, totalWeightSeries.selectedMetric)

        // Switch to per-side series (session 2)
        val perSideKey = defaultSeries.snapshotSeries.first { it.isPerSideSet }.key
        val perSideSeries = calculateExerciseDynamicsSeries(
            completedWorkouts = sessions,
            exerciseKey = key,
            mode = DynamicsExerciseMode.BY_WORKOUT,
            period = DynamicsPeriod.WEEKS_8,
            selectedSnapshotSeriesKey = perSideKey,
            today = today,
            zoneId = zone,
        )
        assertEquals(listOf(2L), perSideSeries.workoutPoints.map { it.sessionId })

        // Switch to PLATES_ONLY series (session 3)
        val platesOnlyKey = defaultSeries.snapshotSeries
            .first { it.machineStartingResistanceMode == MachineStartingResistanceMode.PLATES_ONLY }
            .key
        val platesOnlySeries = calculateExerciseDynamicsSeries(
            completedWorkouts = sessions,
            exerciseKey = key,
            mode = DynamicsExerciseMode.BY_WORKOUT,
            period = DynamicsPeriod.WEEKS_8,
            selectedSnapshotSeriesKey = platesOnlyKey,
            today = today,
            zoneId = zone,
        )
        assertEquals(listOf(3L), platesOnlySeries.workoutPoints.map { it.sessionId })
    }

    @Test
    fun progressEvaluationFollows249RulesSeparatelyFromNeutralNumericalDelta() {
        val sessions = listOf(
            // Session 1: Day A (id=100), HEAVY, 100kg x 5
            weightedSession(
                id = 1,
                date = LocalDate.of(2026, 4, 1),
                dayName = "Верх А",
                trainingDayId = 100L,
                weekVariant = WeekVariant.HEAVY,
                sets = listOf(SetResult.WeightAndReps(100.0, 5)),
            ),
            // Session 2: Day B (id=200), HEAVY, 90kg x 5
            weightedSession(
                id = 2,
                date = LocalDate.of(2026, 4, 4),
                dayName = "Верх Б",
                trainingDayId = 200L,
                weekVariant = WeekVariant.HEAVY,
                sets = listOf(SetResult.WeightAndReps(90.0, 5)),
            ),
            // Session 3: Day A (id=100), HEAVY, Lightened session (must be skipped as baseline!)
            weightedSession(
                id = 3,
                date = LocalDate.of(2026, 4, 8),
                dayName = "Верх А",
                trainingDayId = 100L,
                weekVariant = WeekVariant.HEAVY,
                isLightened = true,
                sets = listOf(SetResult.WeightAndReps(70.0, 5)),
            ),
            // Session 4: Day A (id=100), HEAVY, 105kg x 5
            // Neutral delta vs previous workout (session 3 = 70kg) is +35 кг (+50%),
            // while #249 progress evaluation skips lightened session 3 and prioritizes Day A (session 1 = 100kg) -> UP!
            weightedSession(
                id = 4,
                date = LocalDate.of(2026, 4, 12),
                dayName = "Верх А",
                trainingDayId = 100L,
                weekVariant = WeekVariant.HEAVY,
                sets = listOf(SetResult.WeightAndReps(105.0, 5)),
            ),
            // Session 5: Day A (id=100), LIGHT, 80kg x 5
            // Neutral delta vs previous workout (session 4 = 105kg) is -25 кг (-23,8%),
            // while #249 progress evaluation has no prior LIGHT workout -> FIRST_RECORD (no better/worse!)
            weightedSession(
                id = 5,
                date = LocalDate.of(2026, 4, 15),
                dayName = "Верх А",
                trainingDayId = 100L,
                weekVariant = WeekVariant.LIGHT,
                sets = listOf(SetResult.WeightAndReps(80.0, 5)),
            ),
        )
        val key = listDynamicsExerciseOptions(sessions).single().key

        val series = calculateExerciseDynamicsSeries(
            completedWorkouts = sessions,
            exerciseKey = key,
            mode = DynamicsExerciseMode.BY_WORKOUT,
            period = DynamicsPeriod.WEEKS_8,
            selectedMetric = DynamicsExerciseMetric.MAX_WEIGHT,
            today = today,
            zoneId = zone,
        )

        // Session 3 (Lightened): neutral delta exists, progress evaluation is LIGHTENED with no trend
        val p3 = series.workoutPoints.first { it.sessionId == 3L }
        assertEquals("−20 кг (−22,2%)", p3.comparisonByMetric[DynamicsExerciseMetric.MAX_WEIGHT]!!.formattedDelta)
        assertEquals(DynamicsExerciseProgressStatus.LIGHTENED, p3.progressEvaluation.status)
        assertNull(p3.progressEvaluation.peakTrend)
        assertNull(p3.progressEvaluation.totalTrend)

        // Session 4 (HEAVY Day A): neutral delta vs session 3 (+35 кг), #249 progress vs session 1 (same Day A, skipping lightened 3)
        val p4 = series.workoutPoints.first { it.sessionId == 4L }
        assertEquals("+35 кг (+50%)", p4.comparisonByMetric[DynamicsExerciseMetric.MAX_WEIGHT]!!.formattedDelta)
        assertEquals(DynamicsExerciseProgressStatus.COMPARED, p4.progressEvaluation.status)
        assertEquals(1L, p4.progressEvaluation.baselineSessionId)
        assertTrue(p4.progressEvaluation.isSameTrainingDay)
        assertEquals(ComparisonTrend.UP, p4.progressEvaluation.peakTrend)

        // Session 5 (LIGHT Day A): neutral delta vs session 4 (−25 кг), #249 progress has no prior LIGHT baseline
        val p5 = series.workoutPoints.first { it.sessionId == 5L }
        assertEquals("−25 кг (−23,8%)", p5.comparisonByMetric[DynamicsExerciseMetric.MAX_WEIGHT]!!.formattedDelta)
        assertEquals(DynamicsExerciseProgressStatus.NO_COMPATIBLE_BASELINE, p5.progressEvaluation.status)
        assertNull(p5.progressEvaluation.peakTrend)

        // Manual baseline comparing LIGHT session 5 against HEAVY session 4 changes only numerical comparison;
        // #249 progress evaluation stays strictly independent (NO_COMPATIBLE_BASELINE for session 5).
        val manualMismatchSeries = calculateExerciseDynamicsSeries(
            completedWorkouts = sessions,
            exerciseKey = key,
            mode = DynamicsExerciseMode.BY_WORKOUT,
            period = DynamicsPeriod.WEEKS_8,
            selectedMetric = DynamicsExerciseMetric.MAX_WEIGHT,
            workoutBaseline = DynamicsExerciseWorkoutBaseline.ManualWorkout(4L),
            today = today,
            zoneId = zone,
        )
        val p5Manual = manualMismatchSeries.workoutPoints.first { it.sessionId == 5L }
        assertEquals("−25 кг (−23,8%)", p5Manual.comparisonByMetric[DynamicsExerciseMetric.MAX_WEIGHT]!!.formattedDelta)
        assertEquals(DynamicsExerciseProgressStatus.NO_COMPATIBLE_BASELINE, p5Manual.progressEvaluation.status)
        assertNull(p5Manual.progressEvaluation.peakTrend)

        // Manual baseline pointing to Lightened session 3 changes only numerical comparison;
        // #249 progress evaluation for session 4 still compares against session 1 (UP).
        val manualLightenedSeries = calculateExerciseDynamicsSeries(
            completedWorkouts = sessions,
            exerciseKey = key,
            mode = DynamicsExerciseMode.BY_WORKOUT,
            period = DynamicsPeriod.WEEKS_8,
            selectedMetric = DynamicsExerciseMetric.MAX_WEIGHT,
            workoutBaseline = DynamicsExerciseWorkoutBaseline.ManualWorkout(3L),
            today = today,
            zoneId = zone,
        )
        val p4ManualLightened = manualLightenedSeries.workoutPoints.first { it.sessionId == 4L }
        assertEquals("+35 кг (+50%)", p4ManualLightened.comparisonByMetric[DynamicsExerciseMetric.MAX_WEIGHT]!!.formattedDelta)
        assertEquals(DynamicsExerciseProgressStatus.COMPARED, p4ManualLightened.progressEvaluation.status)
        assertEquals(1L, p4ManualLightened.progressEvaluation.baselineSessionId)
        assertEquals(ComparisonTrend.UP, p4ManualLightened.progressEvaluation.peakTrend)
    }

    @Test
    fun perSideSetDoublesTotalRepsAndCrossWeekProgramSwitchIsDetected() {
        val perSideSession1 = weightedSession(
            id = 1,
            date = LocalDate.of(2026, 4, 6),
            programName = "Программа А",
            isPerSideSet = true,
            sets = listOf(SetResult.WeightAndReps(20.0, 10)),
        )
        val perSideSession2 = weightedSession(
            id = 2,
            date = LocalDate.of(2026, 4, 13),
            programName = "Программа Б",
            isPerSideSet = true,
            sets = listOf(SetResult.WeightAndReps(20.0, 12)),
        )
        val key = listDynamicsExerciseOptions(listOf(perSideSession1, perSideSession2)).single().key
        val series = calculateExerciseDynamicsSeries(
            completedWorkouts = listOf(perSideSession1, perSideSession2),
            exerciseKey = key,
            mode = DynamicsExerciseMode.BY_WEEK,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsExerciseMetric.TOTAL_REPS,
            today = LocalDate.of(2026, 4, 19),
            zoneId = zone,
        )
        val week1 = series.weekPoints.first { it.weekStart == LocalDate.of(2026, 4, 6) }
        val week2 = series.weekPoints.first { it.weekStart == LocalDate.of(2026, 4, 13) }
        assertEquals(20, week1.metrics.totalReps)
        assertEquals(24, week2.metrics.totalReps)
        assertFalse(week1.hasProgramSwitch)
        assertTrue(week2.hasProgramSwitch)
    }

    @Test
    fun byWorkoutVisibleAverageExcludesIncompleteFirstAndCurrentWeeks() {
        // First history workout is on Wednesday (incomplete first history week 2026-03-30)
        // Middle workout is in full week 2026-04-06
        // Current workout is on Wednesday 2026-04-15 (incomplete current week 2026-04-13)
        val sessions = listOf(
            weightedSession(id = 1, date = LocalDate.of(2026, 4, 1), sets = listOf(SetResult.WeightAndReps(50.0, 5))),
            weightedSession(id = 2, date = LocalDate.of(2026, 4, 8), sets = listOf(SetResult.WeightAndReps(100.0, 5))),
            weightedSession(id = 3, date = LocalDate.of(2026, 4, 15), sets = listOf(SetResult.WeightAndReps(150.0, 5))),
        )
        val key = listDynamicsExerciseOptions(sessions).single().key
        val series = calculateExerciseDynamicsSeries(
            completedWorkouts = sessions,
            exerciseKey = key,
            mode = DynamicsExerciseMode.BY_WORKOUT,
            period = DynamicsPeriod.WEEKS_4,
            selectedMetric = DynamicsExerciseMetric.MAX_WEIGHT,
            today = LocalDate.of(2026, 4, 15), // Wednesday
            zoneId = zone,
        )
        // Only session 2 (100.0) is in a complete week
        assertEquals(100.0, series.visiblePeriodAverage!!, 1e-6)
    }
}
