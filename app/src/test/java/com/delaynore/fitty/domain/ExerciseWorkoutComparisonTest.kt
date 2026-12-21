package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExerciseWorkoutComparisonTest {
    @Test
    fun weightAndRepsEvaluatesPeakAndTotalIndependently() {
        val baseline = session(
            id = 1L,
            finishedAtMillis = 1_000L,
            exercises = listOf(
                exercise(
                    id = 10L,
                    catalogExerciseId = "bench",
                    sets = listOf(
                        weightSet(1, 80.0, 8),
                        weightSet(2, 80.0, 8),
                        weightSet(3, 80.0, 8),
                    ),
                ),
            ),
        )
        val current = session(
            id = 2L,
            finishedAtMillis = 2_000L,
            exercises = listOf(
                exercise(
                    id = 20L,
                    catalogExerciseId = "bench",
                    sets = listOf(
                        weightSet(1, 90.0, 8),
                        weightSet(2, 80.0, 6),
                    ),
                ),
            ),
        )

        val comparisons = compareExerciseWorkouts(
            completed = listOf(baseline, current),
            target = current.exercises.single(),
        )

        assertEquals(2, comparisons.size)
        val first = comparisons[0]
        assertEquals(ExerciseComparisonStatus.FIRST_RECORD, first.status)
        assertNull(first.baselineSessionId)
        assertNull(first.peak.trend)
        assertNull(first.total.trend)
        assertEquals(SetResult.WeightAndReps(80.0, 8), first.peak.bestSet)
        assertEquals(1920.0, first.total.value, 1e-9)

        val second = comparisons[1]
        assertEquals(ExerciseComparisonStatus.COMPARED, second.status)
        assertEquals(1L, second.baselineSessionId)
        assertEquals(ComparisonTrend.UP, second.peak.trend)
        assertEquals(SetResult.WeightAndReps(90.0, 8), second.peak.bestSet)
        assertEquals(SetResult.WeightAndReps(80.0, 8), second.peak.baselineBestSet)
        assertEquals(ComparisonTrend.DOWN, second.total.trend)
        assertEquals(1200.0, second.total.value, 1e-9)
        assertEquals(1920.0, second.total.baselineValue!!, 1e-9)
        assertEquals(-720.0, second.total.delta!!, 1e-9)
    }

    @Test
    fun assistanceInvertsWeightDirectionAndUsesTotalReps() {
        val baseline = session(
            id = 1L,
            finishedAtMillis = 1_000L,
            exercises = listOf(
                exercise(
                    id = 10L,
                    catalogExerciseId = "gravitron",
                    weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
                    sets = listOf(weightSet(1, 40.0, 8), weightSet(2, 40.0, 8)),
                ),
            ),
        )
        val betterPeakLowerTotal = session(
            id = 2L,
            finishedAtMillis = 2_000L,
            exercises = listOf(
                exercise(
                    id = 20L,
                    catalogExerciseId = "gravitron",
                    weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
                    sets = listOf(weightSet(1, 35.0, 8)),
                ),
            ),
        )
        val neutralOpposingShift = session(
            id = 3L,
            finishedAtMillis = 3_000L,
            exercises = listOf(
                exercise(
                    id = 30L,
                    catalogExerciseId = "gravitron",
                    weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
                    sets = listOf(weightSet(1, 30.0, 6), weightSet(2, 30.0, 6)),
                ),
            ),
        )

        val comparisons = compareExerciseWorkouts(
            completed = listOf(baseline, betterPeakLowerTotal, neutralOpposingShift),
            target = baseline.exercises.single(),
        )

        val second = comparisons[1]
        assertEquals(ComparisonMetricKind.TOTAL_REPS, second.total.kind)
        assertEquals(ComparisonTrend.UP, second.peak.trend)
        assertEquals(8.0, second.total.value, 1e-9)
        assertEquals(16.0, second.total.baselineValue!!, 1e-9)
        assertEquals(ComparisonTrend.DOWN, second.total.trend)

        val third = comparisons[2]
        assertEquals(ComparisonTrend.NEUTRAL, third.peak.trend)
        assertEquals(12.0, third.total.value, 1e-9)
        assertEquals(ComparisonTrend.UP, third.total.trend)
    }

    @Test
    fun repsDurationAndDistanceComparePeakAndTotalIndependently() {
        val repsResult = compareExerciseWorkouts(
            completed = listOf(
                session(1L, 1_000L, listOf(exercise(10L, "pullup", type = ExerciseType.REPS, sets = listOf(repsSet(1, 10), repsSet(2, 10))))),
                session(2L, 2_000L, listOf(exercise(20L, "pullup", type = ExerciseType.REPS, sets = listOf(repsSet(1, 12))))),
            ),
            target = exercise(20L, "pullup", type = ExerciseType.REPS, sets = listOf(repsSet(1, 12))),
        )[1]
        assertEquals(ComparisonMetricKind.BEST_SET_REPS, repsResult.peak.kind)
        assertEquals(ComparisonMetricKind.TOTAL_REPS, repsResult.total.kind)
        assertEquals(ComparisonTrend.UP, repsResult.peak.trend)
        assertEquals(ComparisonTrend.DOWN, repsResult.total.trend)

        val durationResult = compareExerciseWorkouts(
            completed = listOf(
                session(1L, 1_000L, listOf(exercise(10L, "plank", type = ExerciseType.DURATION, sets = listOf(durationSet(1, 60), durationSet(2, 60))))),
                session(2L, 2_000L, listOf(exercise(20L, "plank", type = ExerciseType.DURATION, sets = listOf(durationSet(1, 75), durationSet(2, 50))))),
            ),
            target = exercise(20L, "plank", type = ExerciseType.DURATION, sets = listOf(durationSet(1, 75))),
        )[1]
        assertEquals(ComparisonMetricKind.BEST_SET_DURATION_SECONDS, durationResult.peak.kind)
        assertEquals(ComparisonMetricKind.TOTAL_DURATION_SECONDS, durationResult.total.kind)
        assertEquals(ComparisonTrend.UP, durationResult.peak.trend)
        assertEquals(125.0, durationResult.total.value, 1e-9)
        assertEquals(ComparisonTrend.UP, durationResult.total.trend)

        val distanceResult = compareExerciseWorkouts(
            completed = listOf(
                session(1L, 1_000L, listOf(exercise(10L, "run", type = ExerciseType.DISTANCE, sets = listOf(distanceSet(1, 1000.0), distanceSet(2, 1000.0))))),
                session(2L, 2_000L, listOf(exercise(20L, "run", type = ExerciseType.DISTANCE, sets = listOf(distanceSet(1, 1500.0))))),
            ),
            target = exercise(20L, "run", type = ExerciseType.DISTANCE, sets = listOf(distanceSet(1, 1500.0))),
        )[1]
        assertEquals(ComparisonMetricKind.BEST_SEGMENT_DISTANCE_METERS, distanceResult.peak.kind)
        assertEquals(ComparisonMetricKind.TOTAL_DISTANCE_METERS, distanceResult.total.kind)
        assertEquals(SetResult.Distance(1500.0), distanceResult.peak.bestSet)
        assertEquals(ComparisonTrend.UP, distanceResult.peak.trend)
        assertEquals(1500.0, distanceResult.total.value, 1e-9)
        assertEquals(2000.0, distanceResult.total.baselineValue!!, 1e-9)
        assertEquals(ComparisonTrend.DOWN, distanceResult.total.trend)
    }

    @Test
    fun perSideSetUsesRecordedValueForPeakAndBothSidesForTotal() {
        val baseline = session(
            id = 1L,
            finishedAtMillis = 1_000L,
            exercises = listOf(
                exercise(
                    id = 10L,
                    catalogExerciseId = "split-squat",
                    weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                    isPerSideSet = true,
                    sets = listOf(weightSet(1, 20.0, 10)),
                ),
            ),
        )
        val current = session(
            id = 2L,
            finishedAtMillis = 2_000L,
            exercises = listOf(
                exercise(
                    id = 20L,
                    catalogExerciseId = "split-squat",
                    weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                    isPerSideSet = true,
                    sets = listOf(weightSet(1, 22.0, 10)),
                ),
            ),
        )

        val result = compareExerciseWorkouts(listOf(baseline, current), current.exercises.single())[1]
        // Peak stays recorded per-side value
        assertEquals(SetResult.WeightAndReps(22.0, 10), result.peak.bestSet)
        assertEquals(ComparisonTrend.UP, result.peak.trend)
        // Total counts both implements (x2) AND both sides (x2) => 22 * 2 * 10 * 2 = 880
        assertEquals(800.0, result.total.baselineValue!!, 1e-9)
        assertEquals(880.0, result.total.value, 1e-9)
        assertEquals(80.0, result.total.delta!!, 1e-9)
    }

    @Test
    fun directDominanceOverridesOneRmIncludingCrossingFifteenReps() {
        val baseline = session(
            id = 1L,
            finishedAtMillis = 1_000L,
            exercises = listOf(
                exercise(id = 10L, catalogExerciseId = "press", sets = listOf(weightSet(1, 80.0, 12))),
            ),
        )
        val higherRepsOverFifteen = session(
            id = 2L,
            finishedAtMillis = 2_000L,
            exercises = listOf(
                exercise(id = 20L, catalogExerciseId = "press", sets = listOf(weightSet(1, 80.0, 16))),
            ),
        )
        val lowerRepsBackDown = session(
            id = 3L,
            finishedAtMillis = 3_000L,
            exercises = listOf(
                exercise(id = 30L, catalogExerciseId = "press", sets = listOf(weightSet(1, 80.0, 12))),
            ),
        )

        val comparisons = compareExerciseWorkouts(
            completed = listOf(baseline, higherRepsOverFifteen, lowerRepsBackDown),
            target = baseline.exercises.single(),
        )

        assertEquals(ComparisonTrend.UP, comparisons[1].peak.trend)
        assertNull(comparisons[1].peak.oneRmDeltaKg)
        assertEquals(ComparisonTrend.DOWN, comparisons[2].peak.trend)
        assertNull(comparisons[2].peak.oneRmDeltaKg)
    }

    @Test
    fun opposingShiftUsesRoundedOneRmForSupportedMethodsWithinFifteenReps() {
        // Epley: 80x8 = 101.33 -> 101 kg; 85x6 = 102.0 -> 102 kg (+1 kg => UP)
        val up = compareTwoWeighted(
            method = WeightRecordingMethod.TOTAL_WEIGHT,
            prev = 80.0 to 8,
            curr = 85.0 to 6,
            formula = OneRmFormula.EPLEY,
        )
        assertEquals(ComparisonTrend.UP, up.peak.trend)
        assertEquals(1, up.peak.oneRmDeltaKg)

        val down = compareTwoWeighted(
            method = WeightRecordingMethod.MACHINE_LOAD,
            prev = 85.0 to 6,
            curr = 80.0 to 8,
            formula = OneRmFormula.EPLEY,
        )
        assertEquals(ComparisonTrend.DOWN, down.peak.trend)
        assertEquals(-1, down.peak.oneRmDeltaKg)

        // Equal rounded Epley e1RM: 100x3 = 110.0 -> 110 kg; 90x7 = 111.0 (not equal),
        // use 80x10 = 106.67 -> 107 kg vs 82x9 = 106.6 -> 107 kg (diff = 0 => SAME)
        val sameRounded = compareTwoWeighted(
            method = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
            prev = 80.0 to 10,
            curr = 82.0 to 9,
            formula = OneRmFormula.EPLEY,
        )
        assertEquals(ComparisonTrend.SAME, sameRounded.peak.trend)
        assertEquals(0, sameRounded.peak.oneRmDeltaKg)

        // Formula switch changes rounding verdict: BRZYCKI 80x10 = 106.67 -> 107; 82x9 = 105.43 -> 105 (-2 kg => DOWN)
        val brzycki = compareTwoWeighted(
            method = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
            prev = 80.0 to 10,
            curr = 82.0 to 9,
            formula = OneRmFormula.BRZYCKI,
        )
        assertEquals(ComparisonTrend.DOWN, brzycki.peak.trend)
        assertEquals(-2, brzycki.peak.oneRmDeltaKg)

        // > 15 reps in either set => NEUTRAL
        val overThreshold = compareTwoWeighted(
            method = WeightRecordingMethod.TOTAL_WEIGHT,
            prev = 60.0 to 16,
            curr = 65.0 to 14,
            formula = OneRmFormula.EPLEY,
        )
        assertEquals(ComparisonTrend.NEUTRAL, overThreshold.peak.trend)
        assertNull(overThreshold.peak.oneRmDeltaKg)

        // ADDED_WEIGHT opposing shift => NEUTRAL
        val addedWeight = compareTwoWeighted(
            method = WeightRecordingMethod.ADDED_WEIGHT,
            prev = 20.0 to 8,
            curr = 25.0 to 6,
            formula = OneRmFormula.EPLEY,
        )
        assertEquals(ComparisonTrend.NEUTRAL, addedWeight.peak.trend)
    }

    @Test
    fun selectsBestSetByMethodRulesAndTieBreaks() {
        // <= 15 reps picked by max e1RM even if a > 15 rep set has higher total or similar estimate
        val standard = session(
            id = 1L,
            finishedAtMillis = 1_000L,
            exercises = listOf(
                exercise(
                    id = 10L,
                    sets = listOf(
                        weightSet(1, 60.0, 20), // ignored for e1RM since > 15
                        weightSet(2, 80.0, 5), // Epley: 93.33
                        weightSet(3, 70.0, 10), // Epley: 93.33 (tie -> higher weight 80x5 wins)
                    ),
                ),
            ),
        )
        val standardBest = compareExerciseWorkouts(listOf(standard), standard.exercises.single())[0].peak.bestSet
        assertEquals(SetResult.WeightAndReps(80.0, 5), standardBest)

        // All > 15 reps: max weight -> max reps
        val allHighReps = session(
            id = 2L,
            finishedAtMillis = 2_000L,
            exercises = listOf(
                exercise(
                    id = 20L,
                    sets = listOf(
                        weightSet(1, 50.0, 20),
                        weightSet(2, 55.0, 16),
                        weightSet(3, 55.0, 18),
                    ),
                ),
            ),
        )
        val highRepsBest = compareExerciseWorkouts(listOf(allHighReps), allHighReps.exercises.single())[0].peak.bestSet
        assertEquals(SetResult.WeightAndReps(55.0, 18), highRepsBest)

        // ADDED_WEIGHT: max added weight -> max reps
        val added = session(
            id = 3L,
            finishedAtMillis = 3_000L,
            exercises = listOf(
                exercise(
                    id = 30L,
                    weightRecordingMethod = WeightRecordingMethod.ADDED_WEIGHT,
                    sets = listOf(
                        weightSet(1, 10.0, 12), // higher e1RM, lower added weight
                        weightSet(2, 20.0, 5),
                        weightSet(3, 20.0, 6),
                    ),
                ),
            ),
        )
        val addedBest = compareExerciseWorkouts(listOf(added), added.exercises.single())[0].peak.bestSet
        assertEquals(SetResult.WeightAndReps(20.0, 6), addedBest)

        // ASSISTANCE: min assistance -> max reps
        val assistance = session(
            id = 4L,
            finishedAtMillis = 4_000L,
            exercises = listOf(
                exercise(
                    id = 40L,
                    weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
                    sets = listOf(
                        weightSet(1, 40.0, 12),
                        weightSet(2, 30.0, 6),
                        weightSet(3, 30.0, 8),
                    ),
                ),
            ),
        )
        val assistanceBest = compareExerciseWorkouts(listOf(assistance), assistance.exercises.single())[0].peak.bestSet
        assertEquals(SetResult.WeightAndReps(30.0, 8), assistanceBest)

        // IEEE-754 tie-break regression: Epley 100x3 = 110.00000000000001 vs 110x1 = 110.0 -> heavier weight wins
        val ieeeTieFirst = session(
            id = 5L,
            finishedAtMillis = 5_000L,
            exercises = listOf(
                exercise(
                    id = 50L,
                    sets = listOf(
                        weightSet(1, 100.0, 3),
                        weightSet(2, 110.0, 1),
                    ),
                ),
            ),
        )
        assertEquals(
            SetResult.WeightAndReps(110.0, 1),
            compareExerciseWorkouts(listOf(ieeeTieFirst), ieeeTieFirst.exercises.single())[0].peak.bestSet,
        )
        val ieeeTieReversed = session(
            id = 6L,
            finishedAtMillis = 6_000L,
            exercises = listOf(
                exercise(
                    id = 60L,
                    sets = listOf(
                        weightSet(1, 110.0, 1),
                        weightSet(2, 100.0, 3),
                    ),
                ),
            ),
        )
        assertEquals(
            SetResult.WeightAndReps(110.0, 1),
            compareExerciseWorkouts(listOf(ieeeTieReversed), ieeeTieReversed.exercises.single())[0].peak.bestSet,
        )
    }

    @Test
    fun skipsIncompatibleSnapshots() {
        val fullWeight = exercise(
            id = 10L,
            catalogExerciseId = "leg-press",
            weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
            machineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
            sets = listOf(weightSet(1, 120.0, 10)),
        )
        val platesOnly = exercise(
            id = 20L,
            catalogExerciseId = "leg-press",
            weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
            machineStartingResistanceMode = MachineStartingResistanceMode.PLATES_ONLY,
            sets = listOf(weightSet(1, 80.0, 10)),
        )
        val perSide = exercise(
            id = 30L,
            catalogExerciseId = "leg-press",
            weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
            isPerSideSet = true,
            sets = listOf(weightSet(1, 60.0, 10)),
        )
        val totalWeight = exercise(
            id = 40L,
            catalogExerciseId = "leg-press",
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            sets = listOf(weightSet(1, 100.0, 10)),
        )
        val repsType = exercise(
            id = 50L,
            catalogExerciseId = "leg-press",
            type = ExerciseType.REPS,
            sets = listOf(repsSet(1, 15)),
        )

        val completed = listOf(
            session(1L, 1_000L, listOf(platesOnly)),
            session(2L, 2_000L, listOf(perSide)),
            session(3L, 3_000L, listOf(totalWeight)),
            session(4L, 4_000L, listOf(repsType)),
            session(5L, 5_000L, listOf(fullWeight)),
        )

        val result = compareExerciseWorkout(completed, targetSessionId = 5L, target = fullWeight)!!
        assertEquals(ExerciseComparisonStatus.FIRST_RECORD, result.status)
        assertNull(result.baselineSessionId)
    }

    @Test
    fun isolatesWeekVariantsAndPrefersSameTrainingDayIdWithFallback() {
        val regularDayA = session(1L, 1_000L, listOf(exercise(10L, sets = listOf(weightSet(1, 80.0, 8)))), trainingDayId = 100L, dayName = "Push", weekVariant = WeekVariant.REGULAR)
        val regularDayB = session(2L, 2_000L, listOf(exercise(20L, sets = listOf(weightSet(1, 85.0, 8)))), trainingDayId = 200L, dayName = "Upper", weekVariant = WeekVariant.REGULAR)
        val heavyDayA = session(3L, 3_000L, listOf(exercise(30L, sets = listOf(weightSet(1, 100.0, 5)))), trainingDayId = 100L, dayName = "Push Renamed", weekVariant = WeekVariant.HEAVY)
        val lightDayA = session(4L, 4_000L, listOf(exercise(40L, sets = listOf(weightSet(1, 60.0, 12)))), trainingDayId = 100L, dayName = "Push Renamed", weekVariant = WeekVariant.LIGHT)
        // Regular Day A renamed — must still pick regularDayA (id=1), NOT regularDayB (id=2), NOT heavy/light
        val regularDayARenamed = session(5L, 5_000L, listOf(exercise(50L, sets = listOf(weightSet(1, 82.5, 8)))), trainingDayId = 100L, dayName = "Push Renamed", weekVariant = WeekVariant.REGULAR)
        // Regular Day C (no prior Day C) — must fall back to latest regular workout (regularDayARenamed, id=5)
        val regularDayC = session(6L, 6_000L, listOf(exercise(60L, sets = listOf(weightSet(1, 82.5, 9)))), trainingDayId = 300L, dayName = "Full Body", weekVariant = WeekVariant.REGULAR)

        val comparisons = compareExerciseWorkouts(
            completed = listOf(regularDayA, regularDayB, heavyDayA, lightDayA, regularDayARenamed, regularDayC),
            target = regularDayA.exercises.single(),
        ).associateBy { it.sessionId }

        assertEquals(ExerciseComparisonStatus.FIRST_RECORD, comparisons.getValue(3L).status)
        assertEquals(ExerciseComparisonStatus.FIRST_RECORD, comparisons.getValue(4L).status)
        assertEquals(1L, comparisons.getValue(5L).baselineSessionId)
        assertEquals(ComparisonTrend.UP, comparisons.getValue(5L).peak.trend)
        assertEquals(5L, comparisons.getValue(6L).baselineSessionId)
    }

    @Test
    fun skipsLightenedSessionsAsBaselineAndMarksThemCalmly() {
        val normal1 = session(1L, 1_000L, listOf(exercise(10L, sets = listOf(weightSet(1, 80.0, 8)))))
        val lightened = session(2L, 2_000L, listOf(exercise(20L, sets = listOf(weightSet(1, 60.0, 8)))), isLightened = true)
        val normal2 = session(3L, 3_000L, listOf(exercise(30L, sets = listOf(weightSet(1, 82.5, 8)))))

        val comparisons = compareExerciseWorkouts(
            completed = listOf(normal1, lightened, normal2),
            target = normal1.exercises.single(),
        )

        assertEquals(ExerciseComparisonStatus.LIGHTENED, comparisons[1].status)
        assertNull(comparisons[1].baselineSessionId)
        assertNull(comparisons[1].peak.trend)
        assertNull(comparisons[1].total.trend)
        assertEquals(480.0, comparisons[1].total.value, 1e-9)

        assertEquals(ExerciseComparisonStatus.COMPARED, comparisons[2].status)
        assertEquals(1L, comparisons[2].baselineSessionId)
        assertEquals(ComparisonTrend.UP, comparisons[2].peak.trend)

        // First record after only lightened session is still FIRST_RECORD
        val onlyAfterLightened = compareExerciseWorkouts(
            completed = listOf(lightened, normal2),
            target = normal2.exercises.single(),
        )
        assertEquals(ExerciseComparisonStatus.LIGHTENED, onlyAfterLightened[0].status)
        assertEquals(ExerciseComparisonStatus.FIRST_RECORD, onlyAfterLightened[1].status)
    }

    @Test
    fun collapsesDuplicateSlotsAndOrdersSameDaySessionsAndRecalculatesOnDelete() {
        val baseline = session(
            id = 1L,
            finishedAtMillis = 1_000L,
            exercises = listOf(
                exercise(id = 10L, sets = listOf(weightSet(1, 80.0, 8))),
                exercise(id = 11L, sets = listOf(weightSet(1, 90.0, 5))),
            ),
        )
        // Two workouts with identical finishedAtMillis ordered by id
        val sameDayEarlierId = session(
            id = 2L,
            finishedAtMillis = 5_000L,
            exercises = listOf(exercise(id = 20L, sets = listOf(weightSet(1, 85.0, 8)))),
        )
        val sameDayLaterId = session(
            id = 3L,
            finishedAtMillis = 5_000L,
            exercises = listOf(exercise(id = 30L, sets = listOf(weightSet(1, 87.5, 8)))),
        )

        val comparisons = compareExerciseWorkouts(
            completed = listOf(sameDayLaterId, baseline, sameDayEarlierId),
            target = baseline.exercises.first(),
        )

        assertEquals(listOf(1L, 2L, 3L), comparisons.map { it.sessionId })
        // Collapsed slot metrics: tonnage = 640 + 450 = 1090; best set = max e1RM (80x8 = 101.33 vs 90x5 = 105.0)
        assertEquals(2, comparisons[0].setCount)
        assertEquals(1090.0, comparisons[0].total.value, 1e-9)
        assertEquals(SetResult.WeightAndReps(90.0, 5), comparisons[0].peak.bestSet)
        assertEquals(1L, comparisons[1].baselineSessionId)
        assertEquals(2L, comparisons[2].baselineSessionId)

        // Delete baseline -> session 2 becomes FIRST_RECORD, session 3 still compares to session 2
        val afterDelete = compareExerciseWorkouts(
            completed = listOf(sameDayEarlierId, sameDayLaterId),
            target = sameDayEarlierId.exercises.single(),
        )
        assertEquals(ExerciseComparisonStatus.FIRST_RECORD, afterDelete[0].status)
        assertEquals(2L, afterDelete[1].baselineSessionId)
    }

    private fun compareTwoWeighted(
        method: WeightRecordingMethod,
        prev: Pair<Double, Int>,
        curr: Pair<Double, Int>,
        formula: OneRmFormula,
    ): ExerciseWorkoutComparison {
        val baseline = session(
            id = 1L,
            finishedAtMillis = 1_000L,
            exercises = listOf(
                exercise(
                    id = 10L,
                    weightRecordingMethod = method,
                    sets = listOf(weightSet(1, prev.first, prev.second)),
                ),
            ),
        )
        val current = session(
            id = 2L,
            finishedAtMillis = 2_000L,
            exercises = listOf(
                exercise(
                    id = 20L,
                    weightRecordingMethod = method,
                    sets = listOf(weightSet(1, curr.first, curr.second)),
                ),
            ),
        )
        return compareExerciseWorkouts(
            completed = listOf(baseline, current),
            target = current.exercises.single(),
            oneRmFormula = formula,
        )[1]
    }

    private fun session(
        id: Long,
        finishedAtMillis: Long?,
        exercises: List<WorkoutExercise>,
        trainingDayId: Long? = 1L,
        dayName: String = "Day A",
        programId: Long? = 1L,
        programName: String = "Program",
        weekVariant: WeekVariant = WeekVariant.REGULAR,
        isLightened: Boolean = false,
    ): WorkoutSession = WorkoutSession(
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
        catalogExerciseId: String? = "bench",
        catalogVariantId: String? = null,
        name: String = "Bench press",
        type: ExerciseType = ExerciseType.WEIGHT_AND_REPS,
        weightRecordingMethod: WeightRecordingMethod? = if (type == ExerciseType.WEIGHT_AND_REPS) {
            WeightRecordingMethod.TOTAL_WEIGHT
        } else {
            null
        },
        isPerSideSet: Boolean = false,
        machineStartingResistanceMode: MachineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
        sets: List<LoggedSet>,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = name,
        sets = sets,
        catalogExerciseId = catalogExerciseId,
        catalogVariantId = catalogVariantId,
        type = type,
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = name,
            type = type,
            weightRecordingMethod = weightRecordingMethod,
            isPerSideSet = isPerSideSet,
            machineStartingResistanceMode = machineStartingResistanceMode,
        ),
    )

    private fun weightSet(position: Int, weightKg: Double, reps: Int): LoggedSet =
        LoggedSet(position = position, result = SetResult.WeightAndReps(weightKg, reps))

    private fun repsSet(position: Int, reps: Int): LoggedSet =
        LoggedSet(position = position, result = SetResult.Reps(reps))

    private fun durationSet(position: Int, seconds: Int): LoggedSet =
        LoggedSet(position = position, result = SetResult.Duration(seconds))

    private fun distanceSet(position: Int, meters: Double): LoggedSet =
        LoggedSet(position = position, result = SetResult.Distance(meters))
}
