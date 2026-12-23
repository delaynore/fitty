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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalRecordsTest {
    @Test
    fun heavierBodyWeightSetsEstimatedLoadRecordWithoutSettingRepetitionRecord() {
        fun pullUps(id: Long, date: Long, repetitions: Int): WorkoutSession {
            val variant = exercise(
                id = id,
                catalogExerciseId = "pull-up",
                type = ExerciseType.REPS,
                weightRecordingMethod = null,
                sets = listOf(repsSet(id, 0, repetitions)),
            )
            val full = variant.copy(
                snapshot = variant.snapshot?.copy(bodyWeightParticipation = BodyWeightParticipation.FULL),
            )
            val workout = session(id, date + 30_000L, listOf(full))
            return workout.copy(summary = workout.summary.copy(startedAtMillis = date))
        }

        fun weighIn(id: Long, date: Long, weight: Double) = BodyMeasurementEntry(
            id, date, listOf(BodyMeasurement(id, id, BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, weight)),
        )

        val first = pullUps(1L, 60_000L, 5)
        val second = pullUps(2L, 120_000L, 1)
        val initialWeight = weighIn(1L, 60_000L, 70.0)
        val correctedHistory = listOf(initialWeight, weighIn(2L, 120_000L, 75.0))
        val sessions = listOf(first, second)
        val target = second.exercises.single()

        val updated = calculateExerciseVariantPrs(sessions, target, measurements = correctedHistory)
        val loadRecord = updated.currentRecords.getValue(ExercisePrMetric.MAX_ESTIMATED_LOAD_PER_REP)
        assertEquals(2L, loadRecord.sessionId)
        assertEquals(75.0, loadRecord.value, 1e-9)
        assertTrue(loadRecord.isDueToBodyWeightIncrease)
        assertEquals(1L, updated.currentRecords.getValue(ExercisePrMetric.MAX_REPS).sessionId)

        val afterDeletion = calculateExerciseVariantPrs(sessions, target, measurements = listOf(initialWeight))
        assertEquals(1L, afterDeletion.currentRecords.getValue(ExercisePrMetric.MAX_ESTIMATED_LOAD_PER_REP).sessionId)
        assertTrue(afterDeletion.events.none {
            it.metric == ExercisePrMetric.MAX_ESTIMATED_LOAD_PER_REP && it.status == RecordStatus.PERSONAL_RECORD
        })
    }

    @Test
    fun firstComparableSessionSetsBaselineWithNoPrsAndEqualityReportsRepeat() {
        val target = exercise(
            id = 1L,
            catalogExerciseId = "bench",
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        )
        val first = session(
            id = 1L,
            finishedAtMillis = 1_000L,
            exercises = listOf(
                exercise(
                    id = 10L,
                    catalogExerciseId = "bench",
                    sets = listOf(
                        weightSet(id = 101L, position = 0, weightKg = 80.0, reps = 8),
                    ),
                ),
            ),
        )
        val equal = session(
            id = 2L,
            finishedAtMillis = 2_000L,
            exercises = listOf(
                exercise(
                    id = 20L,
                    catalogExerciseId = "bench",
                    sets = listOf(
                        weightSet(id = 201L, position = 0, weightKg = 80.0, reps = 8),
                    ),
                ),
            ),
        )

        val summary = calculateExerciseVariantPrs(
            completed = listOf(first, equal),
            target = target,
        )

        assertTrue(summary.hasComparableHistory)
        assertTrue(summary.events.none { it.status == RecordStatus.PERSONAL_RECORD })
        val repeats = summary.events.filter { it.status == RecordStatus.REPEAT }
        assertTrue(repeats.any { it.metric == ExercisePrMetric.MAX_WEIGHT && it.sessionId == 2L })
        assertTrue(repeats.any { it.metric == ExercisePrMetric.ESTIMATED_ONE_RM && it.sessionId == 2L })
        assertTrue(repeats.any { it.metric == ExercisePrMetric.SET_TONNAGE && it.sessionId == 2L })
        assertTrue(repeats.any { it.metric == ExercisePrMetric.REPS_AT_WEIGHT && it.sessionId == 2L })
        assertTrue(repeats.any { it.metric == ExercisePrMetric.MAX_WEIGHT_FOR_REPS && it.sessionId == 2L })
        assertTrue(repeats.any { it.metric == ExercisePrMetric.SESSION_EXTERNAL_TONNAGE && it.sessionId == 2L })

        // Rep-max table reflects only actually performed rep counts with baseline date
        assertEquals(1, summary.repMaxTable.size)
        val rep8 = summary.repMaxTable.single()
        assertEquals(8, rep8.reps)
        assertEquals(80.0, rep8.weightKg, 1e-9)
        assertEquals(1L, rep8.sessionId)
        assertEquals(1_000L, rep8.finishedAtMillis)
        assertEquals(101L, rep8.setId)
    }

    @Test
    fun noComparableHistoryReturnsEmptySummary() {
        val target = exercise(
            id = 1L,
            catalogExerciseId = "bench",
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        )
        val summary = calculateExerciseVariantPrs(completed = emptyList(), target = target)

        assertFalse(summary.hasComparableHistory)
        assertTrue(summary.repMaxTable.isEmpty())
        assertTrue(summary.events.isEmpty())
        assertTrue(summary.currentRecords.isEmpty())
    }

    @Test
    fun totalWeightStrictImprovementUpdatesMultipleMetricsAndTracksSharedMetricsOnRepMax() {
        val target = exercise(
            id = 1L,
            catalogExerciseId = "bench",
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        )
        val baseline = session(
            id = 1L,
            finishedAtMillis = 1_000L,
            exercises = listOf(
                exercise(
                    id = 10L,
                    catalogExerciseId = "bench",
                    sets = listOf(
                        weightSet(id = 101L, position = 0, weightKg = 80.0, reps = 8),
                    ),
                ),
            ),
        )
        val prSession = session(
            id = 2L,
            finishedAtMillis = 2_000L,
            exercises = listOf(
                exercise(
                    id = 20L,
                    catalogExerciseId = "bench",
                    sets = listOf(
                        // 85x8 beats max weight (80), e1RM (101 -> 108), reps@85 (first -> baseline),
                        // set tonnage (640 -> 680), max weight for 8 reps (80 -> 85), session tonnage (640 -> 680).
                        weightSet(id = 201L, position = 0, weightKg = 85.0, reps = 8),
                    ),
                ),
            ),
        )

        val summary = calculateExerciseVariantPrs(
            completed = listOf(baseline, prSession),
            target = target,
            oneRmFormula = OneRmFormula.EPLEY,
        )

        val prs = summary.sessionEvents[2L].orEmpty().filter { it.status == RecordStatus.PERSONAL_RECORD }
        assertTrue(prs.any { it.metric == ExercisePrMetric.MAX_WEIGHT && it.value == 85.0 && it.previousBestValue == 80.0 })
        // Epley(80, 8) = 101.33 -> 101, Epley(85, 8) = 107.67 -> 108
        assertTrue(prs.any { it.metric == ExercisePrMetric.ESTIMATED_ONE_RM && it.value == 108.0 && it.previousBestValue == 101.0 })
        assertTrue(prs.any { it.metric == ExercisePrMetric.SET_TONNAGE && it.value == 680.0 && it.previousBestValue == 640.0 })
        assertTrue(prs.any { it.metric == ExercisePrMetric.MAX_WEIGHT_FOR_REPS && it.qualifierReps == 8 && it.value == 85.0 })
        assertTrue(prs.any { it.metric == ExercisePrMetric.SESSION_EXTERNAL_TONNAGE && it.value == 680.0 && it.previousBestValue == 640.0 })
        // First time doing 85 kg sets baseline for REPS_AT_WEIGHT, NOT a PR
        assertFalse(prs.any { it.metric == ExercisePrMetric.REPS_AT_WEIGHT })

        val rep8 = summary.repMaxTable.single()
        assertEquals(8, rep8.reps)
        assertEquals(85.0, rep8.weightKg, 1e-9)
        assertEquals(201L, rep8.setId)
        assertTrue(ExercisePrMetric.MAX_WEIGHT in rep8.sharedMetrics)
        assertTrue(ExercisePrMetric.ESTIMATED_ONE_RM in rep8.sharedMetrics)
        assertTrue(ExercisePrMetric.SET_TONNAGE in rep8.sharedMetrics)
        assertTrue(ExercisePrMetric.MAX_WEIGHT_FOR_REPS in rep8.sharedMetrics)
    }

    @Test
    fun firstExecutionAtNewWeightOrNewRepCountSetsBaselineWithoutPr() {
        val target = exercise(
            id = 1L,
            catalogExerciseId = "bench",
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        )
        val s1 = session(
            id = 1L,
            finishedAtMillis = 1_000L,
            exercises = listOf(
                exercise(
                    id = 10L,
                    catalogExerciseId = "bench",
                    sets = listOf(weightSet(101L, 0, 80.0, 8)),
                ),
            ),
        )
        val s2 = session(
            id = 2L,
            finishedAtMillis = 2_000L,
            exercises = listOf(
                exercise(
                    id = 20L,
                    catalogExerciseId = "bench",
                    sets = listOf(weightSet(201L, 0, 70.0, 12)),
                ),
            ),
        )
        val s3 = session(
            id = 3L,
            finishedAtMillis = 3_000L,
            exercises = listOf(
                exercise(
                    id = 30L,
                    catalogExerciseId = "bench",
                    sets = listOf(weightSet(301L, 0, 70.0, 13)),
                ),
            ),
        )

        val summary = calculateExerciseVariantPrs(listOf(s1, s2, s3), target)

        val s2Prs = summary.sessionEvents[2L].orEmpty().filter { it.status == RecordStatus.PERSONAL_RECORD }
        // In s2, 70x12 sets baseline for reps@70 and maxWeight@12 (no PR for those),
        // only SET_TONNAGE (840 > 640) and SESSION_EXTERNAL_TONNAGE (840 > 640) are PRs.
        assertFalse(s2Prs.any { it.metric == ExercisePrMetric.REPS_AT_WEIGHT })
        assertFalse(s2Prs.any { it.metric == ExercisePrMetric.MAX_WEIGHT_FOR_REPS })
        assertTrue(s2Prs.any { it.metric == ExercisePrMetric.SET_TONNAGE && it.value == 840.0 })

        val s3Prs = summary.sessionEvents[3L].orEmpty().filter { it.status == RecordStatus.PERSONAL_RECORD }
        assertTrue(s3Prs.any { it.metric == ExercisePrMetric.REPS_AT_WEIGHT && it.qualifierWeightKg == 70.0 && it.value == 13.0 && it.previousBestValue == 12.0 })
        // 13 reps is first time, so MAX_WEIGHT_FOR_REPS is baseline (not PR)
        assertFalse(s3Prs.any { it.metric == ExercisePrMetric.MAX_WEIGHT_FOR_REPS })

        assertEquals(listOf(8, 13), summary.repMaxTable.map { it.reps })
    }

    @Test
    fun oneRmRespects15RepCutoffOneKgRoundingAndFormulaSetting() {
        val target = exercise(
            id = 1L,
            catalogExerciseId = "squat",
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        )
        val s1 = session(
            id = 1L,
            finishedAtMillis = 1_000L,
            exercises = listOf(
                exercise(
                    id = 10L,
                    catalogExerciseId = "squat",
                    sets = listOf(weightSet(101L, 0, 100.0, 5)),
                ),
            ),
        )
        val s2Over15 = session(
            id = 2L,
            finishedAtMillis = 2_000L,
            exercises = listOf(
                exercise(
                    id = 20L,
                    catalogExerciseId = "squat",
                    sets = listOf(weightSet(201L, 0, 90.0, 16)),
                ),
            ),
        )

        val epley = calculateExerciseVariantPrs(listOf(s1, s2Over15), target, OneRmFormula.EPLEY)
        // Epley(100, 5) = 116.67 -> 117; 16 reps excluded from e1RM
        assertEquals(117.0, epley.currentRecords[ExercisePrMetric.ESTIMATED_ONE_RM]?.value!!, 1e-9)
        assertEquals(1L, epley.currentRecords[ExercisePrMetric.ESTIMATED_ONE_RM]?.sessionId)

        val brzycki = calculateExerciseVariantPrs(listOf(s1, s2Over15), target, OneRmFormula.BRZYCKI)
        // Brzycki(100, 5) = 100 * 36 / 32 = 112.5 -> 113
        assertEquals(113.0, brzycki.currentRecords[ExercisePrMetric.ESTIMATED_ONE_RM]?.value!!, 1e-9)
        assertNull(epley.sessionEvents[2L]?.find { it.metric == ExercisePrMetric.ESTIMATED_ONE_RM })
    }

    @Test
    fun weightPerImplementAndMachineLoadTrackAllWeightedMetrics() {
        val dumbbellTarget = exercise(
            id = 1L,
            catalogExerciseId = "db-press",
            weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
        )
        val db1 = session(1L, 1_000L, listOf(exercise(10L, "db-press", weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT, sets = listOf(weightSet(1L, 0, 20.0, 10)))))
        val db2 = session(2L, 2_000L, listOf(exercise(20L, "db-press", weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT, sets = listOf(weightSet(2L, 0, 24.0, 10)))))
        val dbSummary = calculateExerciseVariantPrs(listOf(db1, db2), dumbbellTarget)
        // External tonnage for WEIGHT_PER_IMPLEMENT doubles weight: 24 * 2 * 10 = 480
        assertEquals(480.0, dbSummary.currentRecords[ExercisePrMetric.SET_TONNAGE]?.value!!, 1e-9)
        assertEquals(480.0, dbSummary.currentRecords[ExercisePrMetric.SESSION_EXTERNAL_TONNAGE]?.value!!, 1e-9)
        assertEquals(24.0, dbSummary.currentRecords[ExercisePrMetric.MAX_WEIGHT]?.value!!, 1e-9)
        assertTrue(dbSummary.currentRecords.containsKey(ExercisePrMetric.ESTIMATED_ONE_RM))
        assertEquals(listOf(10), dbSummary.repMaxTable.map { it.reps })

        val machineTarget = exercise(
            id = 2L,
            catalogExerciseId = "leg-press",
            weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
        )
        val m1 = session(1L, 1_000L, listOf(exercise(10L, "leg-press", weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD, sets = listOf(weightSet(1L, 0, 100.0, 10)))))
        val m2 = session(2L, 2_000L, listOf(exercise(20L, "leg-press", weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD, sets = listOf(weightSet(2L, 0, 120.0, 10)))))
        val mSummary = calculateExerciseVariantPrs(listOf(m1, m2), machineTarget)
        assertEquals(1200.0, mSummary.currentRecords[ExercisePrMetric.SET_TONNAGE]?.value!!, 1e-9)
        assertTrue(mSummary.currentRecords.containsKey(ExercisePrMetric.ESTIMATED_ONE_RM))
        assertEquals(listOf(10), mSummary.repMaxTable.map { it.reps })
    }

    @Test
    fun addedWeightTracksWeightRepsAtWeightAndTonnageWithoutOneRm() {
        val target = exercise(
            id = 1L,
            catalogExerciseId = "weighted-pullup",
            weightRecordingMethod = WeightRecordingMethod.ADDED_WEIGHT,
        )
        val s1 = session(1L, 1_000L, listOf(exercise(10L, "weighted-pullup", weightRecordingMethod = WeightRecordingMethod.ADDED_WEIGHT, sets = listOf(weightSet(1L, 0, 10.0, 6)))))
        val s2 = session(2L, 2_000L, listOf(exercise(20L, "weighted-pullup", weightRecordingMethod = WeightRecordingMethod.ADDED_WEIGHT, sets = listOf(weightSet(2L, 0, 15.0, 6)))))

        val summary = calculateExerciseVariantPrs(listOf(s1, s2), target)

        assertEquals(15.0, summary.currentRecords[ExercisePrMetric.MAX_WEIGHT]?.value!!, 1e-9)
        assertEquals(90.0, summary.currentRecords[ExercisePrMetric.SESSION_EXTERNAL_TONNAGE]?.value!!, 1e-9)
        assertNull(summary.currentRecords[ExercisePrMetric.ESTIMATED_ONE_RM])
        assertNull(summary.currentRecords[ExercisePrMetric.SET_TONNAGE])
        assertTrue(summary.repMaxTable.isEmpty())
    }

    @Test
    fun assistanceInvertsWeightTracksRepsAtAssistanceAndTotalRepsWithoutOneRm() {
        val target = exercise(
            id = 1L,
            catalogExerciseId = "gravitron-pullup",
            weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
        )
        val s1 = session(1L, 1_000L, listOf(exercise(10L, "gravitron-pullup", weightRecordingMethod = WeightRecordingMethod.ASSISTANCE, sets = listOf(weightSet(1L, 0, 40.0, 8), weightSet(2L, 1, 40.0, 8)))))
        val s2 = session(2L, 2_000L, listOf(exercise(20L, "gravitron-pullup", weightRecordingMethod = WeightRecordingMethod.ASSISTANCE, sets = listOf(weightSet(3L, 0, 30.0, 8), weightSet(4L, 1, 40.0, 10)))))

        val summary = calculateExerciseVariantPrs(listOf(s1, s2), target)

        assertEquals(30.0, summary.currentRecords[ExercisePrMetric.MAX_WEIGHT]?.value!!, 1e-9)
        assertEquals(18.0, summary.currentRecords[ExercisePrMetric.SESSION_TOTAL_REPS]?.value!!, 1e-9)
        assertNull(summary.currentRecords[ExercisePrMetric.ESTIMATED_ONE_RM])
        assertNull(summary.currentRecords[ExercisePrMetric.SESSION_EXTERNAL_TONNAGE])
        assertTrue(summary.repMaxTable.isEmpty())

        val s2Prs = summary.sessionEvents[2L].orEmpty().filter { it.status == RecordStatus.PERSONAL_RECORD }
        assertTrue(s2Prs.any { it.metric == ExercisePrMetric.MAX_WEIGHT && it.value == 30.0 && it.previousBestValue == 40.0 })
        assertTrue(s2Prs.any { it.metric == ExercisePrMetric.REPS_AT_WEIGHT && it.qualifierWeightKg == 40.0 && it.value == 10.0 })
        assertTrue(s2Prs.any { it.metric == ExercisePrMetric.SESSION_TOTAL_REPS && it.value == 18.0 && it.previousBestValue == 16.0 })
    }

    @Test
    fun repsDurationAndDistanceTrackSetPeakAndSessionTotal() {
        val repsTarget = exercise(1L, "pushup", type = ExerciseType.REPS, weightRecordingMethod = null)
        val r1 = session(1L, 1_000L, listOf(exercise(10L, "pushup", type = ExerciseType.REPS, weightRecordingMethod = null, sets = listOf(repsSet(1L, 0, 20), repsSet(2L, 1, 15)))))
        val r2 = session(2L, 2_000L, listOf(exercise(20L, "pushup", type = ExerciseType.REPS, weightRecordingMethod = null, sets = listOf(repsSet(3L, 0, 25), repsSet(4L, 1, 15)))))
        val repsSummary = calculateExerciseVariantPrs(listOf(r1, r2), repsTarget)
        assertEquals(25.0, repsSummary.currentRecords[ExercisePrMetric.MAX_REPS]?.value!!, 1e-9)
        assertEquals(40.0, repsSummary.currentRecords[ExercisePrMetric.SESSION_TOTAL_REPS]?.value!!, 1e-9)

        val durTarget = exercise(2L, "plank", type = ExerciseType.DURATION, weightRecordingMethod = null)
        val d1 = session(1L, 1_000L, listOf(exercise(10L, "plank", type = ExerciseType.DURATION, weightRecordingMethod = null, sets = listOf(durSet(1L, 0, 60)))))
        val d2 = session(2L, 2_000L, listOf(exercise(20L, "plank", type = ExerciseType.DURATION, weightRecordingMethod = null, sets = listOf(durSet(2L, 0, 90), durSet(3L, 1, 60)))))
        val durSummary = calculateExerciseVariantPrs(listOf(d1, d2), durTarget)
        assertEquals(90.0, durSummary.currentRecords[ExercisePrMetric.MAX_DURATION_SECONDS]?.value!!, 1e-9)
        assertEquals(150.0, durSummary.currentRecords[ExercisePrMetric.SESSION_TOTAL_DURATION_SECONDS]?.value!!, 1e-9)

        val distTarget = exercise(3L, "run", type = ExerciseType.DISTANCE, weightRecordingMethod = null)
        val x1 = session(1L, 1_000L, listOf(exercise(10L, "run", type = ExerciseType.DISTANCE, weightRecordingMethod = null, sets = listOf(distSet(1L, 0, 400.0)))))
        val x2 = session(2L, 2_000L, listOf(exercise(20L, "run", type = ExerciseType.DISTANCE, weightRecordingMethod = null, sets = listOf(distSet(2L, 0, 800.0), distSet(3L, 1, 400.0)))))
        val distSummary = calculateExerciseVariantPrs(listOf(x1, x2), distTarget)
        assertEquals(800.0, distSummary.currentRecords[ExercisePrMetric.MAX_DISTANCE_METERS]?.value!!, 1e-9)
        assertEquals(1200.0, distSummary.currentRecords[ExercisePrMetric.SESSION_TOTAL_DISTANCE_METERS]?.value!!, 1e-9)
    }

    @Test
    fun perSideSetUsesPeakPerSideAndDoubleVolume() {
        val target = exercise(
            id = 1L,
            catalogExerciseId = "one-arm-row",
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            isPerSideSet = true,
        )
        val s1 = session(1L, 1_000L, listOf(exercise(10L, "one-arm-row", isPerSideSet = true, sets = listOf(weightSet(1L, 0, 20.0, 10)))))
        val s2 = session(2L, 2_000L, listOf(exercise(20L, "one-arm-row", isPerSideSet = true, sets = listOf(weightSet(2L, 0, 24.0, 10)))))

        val summary = calculateExerciseVariantPrs(listOf(s1, s2), target)

        // Peak per side
        assertEquals(24.0, summary.currentRecords[ExercisePrMetric.MAX_WEIGHT]?.value!!, 1e-9)
        // Volume doubled: 24 * 10 * 2 = 480
        assertEquals(480.0, summary.currentRecords[ExercisePrMetric.SET_TONNAGE]?.value!!, 1e-9)
        assertEquals(480.0, summary.currentRecords[ExercisePrMetric.SESSION_EXTERNAL_TONNAGE]?.value!!, 1e-9)
    }

    @Test
    fun duplicateSlotsInSameSessionMergeVolumeAndPickBestPerMetric() {
        val target = exercise(
            id = 1L,
            catalogExerciseId = "bench",
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        )
        val s1 = session(1L, 1_000L, listOf(exercise(10L, "bench", sets = listOf(weightSet(1L, 0, 80.0, 8)))))
        val s2Merged = session(
            id = 2L,
            finishedAtMillis = 2_000L,
            exercises = listOf(
                exercise(20L, "bench", sets = listOf(weightSet(2L, 0, 80.0, 10))),
                exercise(21L, "bench", sets = listOf(weightSet(3L, 0, 90.0, 5))),
            ),
        )

        val summary = calculateExerciseVariantPrs(listOf(s1, s2Merged), target)

        assertEquals(90.0, summary.currentRecords[ExercisePrMetric.MAX_WEIGHT]?.value!!, 1e-9)
        // Session tonnage sums both slots: 80*10 + 90*5 = 1250
        assertEquals(1250.0, summary.currentRecords[ExercisePrMetric.SESSION_EXTERNAL_TONNAGE]?.value!!, 1e-9)
        assertEquals(listOf(5, 10), summary.repMaxTable.map { it.reps })
    }

    @Test
    fun snapshotIncompatibilityIsolatesResistanceModeAndMethodAndIncludesLightenedAndAllPrograms() {
        val targetFull = exercise(
            id = 1L,
            catalogExerciseId = "leg-press",
            weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
            machineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
        )
        val s1 = session(
            id = 1L,
            finishedAtMillis = 1_000L,
            programName = "Prog A",
            dayName = "Day 1",
            weekVariant = WeekVariant.REGULAR,
            exercises = listOf(
                exercise(10L, "leg-press", weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD, machineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT, sets = listOf(weightSet(1L, 0, 100.0, 8))),
            ),
        )
        val s2PlatesOnly = session(
            id = 2L,
            finishedAtMillis = 2_000L,
            programName = "Prog A",
            dayName = "Day 1",
            exercises = listOf(
                exercise(20L, "leg-press", weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD, machineStartingResistanceMode = MachineStartingResistanceMode.PLATES_ONLY, sets = listOf(weightSet(2L, 0, 200.0, 8))),
            ),
        )
        val s3LightenedOtherProgram = session(
            id = 3L,
            finishedAtMillis = 3_000L,
            programName = "Prog B",
            dayName = "Day 3",
            weekVariant = WeekVariant.LIGHT,
            isLightened = true,
            exercises = listOf(
                exercise(30L, "leg-press", weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD, machineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT, sets = listOf(weightSet(3L, 0, 110.0, 8))),
            ),
        )

        val summary = calculateExerciseVariantPrs(listOf(s1, s2PlatesOnly, s3LightenedOtherProgram), targetFull)

        // PLATES_ONLY session ignored; LIGHTENED session from another program/day/week variant IS included.
        assertEquals(110.0, summary.currentRecords[ExercisePrMetric.MAX_WEIGHT]?.value!!, 1e-9)
        assertEquals(3L, summary.currentRecords[ExercisePrMetric.MAX_WEIGHT]?.sessionId)
    }

    @Test
    fun deletingOrEditingRecordSessionRecomputesDynamically() {
        val target = exercise(1L, "bench")
        val s1 = session(1L, 1_000L, listOf(exercise(10L, "bench", sets = listOf(weightSet(1L, 0, 80.0, 8)))))
        val s2 = session(2L, 2_000L, listOf(exercise(20L, "bench", sets = listOf(weightSet(2L, 0, 100.0, 8)))))

        val before = calculateExerciseVariantPrs(listOf(s1, s2), target)
        assertEquals(100.0, before.repMaxTable.single().weightKg, 1e-9)

        val afterDelete = calculateExerciseVariantPrs(listOf(s1), target)
        assertEquals(80.0, afterDelete.repMaxTable.single().weightKg, 1e-9)
        assertEquals(1L, afterDelete.repMaxTable.single().sessionId)
    }

    @Test
    fun preliminarySetPrsReturnEmptyOnFirstComparableWorkout() {
        val active = exercise(
            id = 1L,
            catalogExerciseId = "bench",
            sets = listOf(
                weightSet(1L, 1, 60.0, 10),
                weightSet(2L, 2, 80.0, 8),
                weightSet(3L, 3, 100.0, 5),
            ),
        )
        val marks = calculatePreliminarySetPrs(
            completed = emptyList(),
            exercise = active,
            currentSessionId = 99L,
        )
        assertTrue(marks.isEmpty())
    }

    @Test
    fun preliminarySetPrsDetectNewRecordRepeatAndChainAcrossSetsInSameWorkout() {
        val history = listOf(
            session(
                id = 1L,
                finishedAtMillis = 1_000L,
                exercises = listOf(
                    exercise(10L, "bench", sets = listOf(weightSet(1L, 1, 80.0, 8))),
                ),
            ),
        )
        val active = exercise(
            id = 20L,
            catalogExerciseId = "bench",
            sets = listOf(
                // Set 1: exact repeat of history
                weightSet(2L, 1, 80.0, 8),
                // Set 2: beats weight, e1RM, set tonnage, max weight for 8 reps
                weightSet(3L, 2, 85.0, 8),
                // Set 3: beats Set 2 even further
                weightSet(4L, 3, 90.0, 8),
                // Set 4: below best
                weightSet(5L, 4, 70.0, 5),
            ),
        )

        val marks = calculatePreliminarySetPrs(history, active, currentSessionId = 2L)

        assertEquals(RecordStatus.REPEAT, marks[1]?.status)
        // Set 1 still repeats REPS_AT_WEIGHT(80 kg), while MAX_WEIGHT was superseded by Set 3 (90 kg).
        assertTrue(marks[1]?.metrics?.any { it.metric == ExercisePrMetric.REPS_AT_WEIGHT && it.value == 8.0 } == true)
        assertTrue(marks[1]?.metrics?.none { it.metric == ExercisePrMetric.MAX_WEIGHT } == true)

        // Set 3 (90x8) beats Set 2 (85x8), so preliminary PR moves to Set 3 and Set 2 is cleared.
        assertNull(marks[2])

        assertEquals(RecordStatus.PERSONAL_RECORD, marks[3]?.status)
        val set3Weight = marks[3]?.metrics?.firstOrNull { it.metric == ExercisePrMetric.MAX_WEIGHT }
        assertEquals(90.0, set3Weight?.value!!, 1e-9)
        // previousBestValue must reference historical baseline (80 kg), not intra-workout Set 2 (85 kg).
        assertEquals(80.0, set3Weight.previousBestValue!!, 1e-9)

        assertNull(marks[4])
    }

    @Test
    fun preliminarySetPrsMatchingEarlierIntraWorkoutPrDoesNotProduceFalseRepeat() {
        val history = listOf(
            session(
                id = 1L,
                finishedAtMillis = 1_000L,
                exercises = listOf(
                    exercise(10L, "bench", sets = listOf(weightSet(1L, 1, 100.0, 5))),
                ),
            ),
        )
        val active = exercise(
            id = 20L,
            catalogExerciseId = "bench",
            sets = listOf(
                weightSet(2L, 1, 105.0, 5),
                weightSet(3L, 2, 105.0, 5),
            ),
        )

        val marks = calculatePreliminarySetPrs(history, active, currentSessionId = 2L)

        assertEquals(RecordStatus.PERSONAL_RECORD, marks[1]?.status)
        assertEquals(100.0, marks[1]?.metrics?.first { it.metric == ExercisePrMetric.MAX_WEIGHT }?.previousBestValue!!, 1e-9)
        assertNull("Matching intra-workout PR must not produce a false REPEAT", marks[2])
    }

    @Test
    fun preliminarySetPrsSupportAssistanceDurationDistanceAndReps() {
        val assistanceHistory = listOf(
            session(
                1L,
                1_000L,
                listOf(exercise(10L, "assisted-pullup", weightRecordingMethod = WeightRecordingMethod.ASSISTANCE, sets = listOf(weightSet(1L, 1, 30.0, 8)))),
            ),
        )
        val assistanceActive = exercise(
            20L,
            "assisted-pullup",
            weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
            sets = listOf(weightSet(2L, 1, 20.0, 8)),
        )
        val assistanceMarks = calculatePreliminarySetPrs(assistanceHistory, assistanceActive, currentSessionId = 2L)
        assertEquals(RecordStatus.PERSONAL_RECORD, assistanceMarks[1]?.status)
        assertEquals(20.0, assistanceMarks[1]?.metrics?.single { it.metric == ExercisePrMetric.MAX_WEIGHT }?.value!!, 1e-9)
        assertEquals(30.0, assistanceMarks[1]?.metrics?.single { it.metric == ExercisePrMetric.MAX_WEIGHT }?.previousBestValue!!, 1e-9)

        val durHistory = listOf(
            session(1L, 1_000L, listOf(exercise(10L, "plank", type = ExerciseType.DURATION, weightRecordingMethod = null, sets = listOf(durSet(1L, 1, 60))))),
        )
        val durActive = exercise(20L, "plank", type = ExerciseType.DURATION, weightRecordingMethod = null, sets = listOf(durSet(2L, 1, 90)))
        val durMarks = calculatePreliminarySetPrs(durHistory, durActive, currentSessionId = 2L)
        assertEquals(RecordStatus.PERSONAL_RECORD, durMarks[1]?.status)
        assertEquals(90.0, durMarks[1]?.metrics?.single()?.value!!, 1e-9)

        val distHistory = listOf(
            session(1L, 1_000L, listOf(exercise(10L, "run", type = ExerciseType.DISTANCE, weightRecordingMethod = null, sets = listOf(distSet(1L, 1, 400.0))))),
        )
        val distActive = exercise(20L, "run", type = ExerciseType.DISTANCE, weightRecordingMethod = null, sets = listOf(distSet(2L, 1, 400.0)))
        val distMarks = calculatePreliminarySetPrs(distHistory, distActive, currentSessionId = 2L)
        assertEquals(RecordStatus.REPEAT, distMarks[1]?.status)

        val repsHistory = listOf(
            session(1L, 1_000L, listOf(exercise(10L, "pushup", type = ExerciseType.REPS, weightRecordingMethod = null, sets = listOf(repsSet(1L, 1, 15))))),
        )
        val repsActive = exercise(20L, "pushup", type = ExerciseType.REPS, weightRecordingMethod = null, sets = listOf(repsSet(2L, 1, 20)))
        val repsMarks = calculatePreliminarySetPrs(repsHistory, repsActive, currentSessionId = 2L)
        assertEquals(RecordStatus.PERSONAL_RECORD, repsMarks[1]?.status)
    }

    @Test
    fun preliminarySetPrsExcludeCurrentSessionFromHistory() {
        val currentSession = session(
            id = 5L,
            finishedAtMillis = 5_000L,
            exercises = listOf(exercise(10L, "bench", sets = listOf(weightSet(1L, 1, 100.0, 5)))),
        )
        val active = exercise(10L, "bench", sets = listOf(weightSet(1L, 1, 100.0, 5)))
        val marks = calculatePreliminarySetPrs(listOf(currentSession), active, currentSessionId = 5L)
        assertTrue(marks.isEmpty())
    }

    @Test
    fun repMaxTableHidesEntriesDominatedByHigherRepsWithEqualOrGreaterWeight() {
        val curl = exercise(
            id = 1L,
            catalogExerciseId = "barbell_curl",
            sets = listOf(
                weightSet(1L, 1, 30.0, 12),
                weightSet(2L, 2, 30.0, 11),
                weightSet(3L, 3, 27.5, 10),
                weightSet(4L, 4, 34.0, 8),
            ),
        )
        val history = listOf(session(id = 1L, finishedAtMillis = 1_000L, exercises = listOf(curl)))

        val summary = calculateExerciseVariantPrs(history, curl)

        assertEquals(
            listOf(8 to 34.0, 12 to 30.0),
            summary.repMaxTable.map { it.reps to it.weightKg },
        )
    }

    private fun session(
        id: Long,
        finishedAtMillis: Long,
        exercises: List<WorkoutExercise>,
        programName: String = "Силовая",
        dayName: String = "День А",
        weekVariant: WeekVariant = WeekVariant.REGULAR,
        isLightened: Boolean = false,
    ) = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = programName,
            dayName = dayName,
            finishedAtMillis = finishedAtMillis,
            weekVariant = weekVariant,
            isLightened = isLightened,
        ),
        exercises = exercises,
    )

    private fun exercise(
        id: Long,
        catalogExerciseId: String,
        type: ExerciseType = ExerciseType.WEIGHT_AND_REPS,
        weightRecordingMethod: WeightRecordingMethod? = WeightRecordingMethod.TOTAL_WEIGHT,
        isPerSideSet: Boolean = false,
        machineStartingResistanceMode: MachineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
        sets: List<LoggedSet> = emptyList(),
    ) = WorkoutExercise(
        id = id,
        catalogExerciseId = catalogExerciseId,
        catalogVariantId = "$catalogExerciseId:base",
        name = catalogExerciseId,
        type = type,
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = catalogExerciseId,
            type = type,
            weightRecordingMethod = weightRecordingMethod,
            isPerSideSet = isPerSideSet,
            machineStartingResistanceMode = machineStartingResistanceMode,
        ),
        sets = sets,
    )

    private fun weightSet(id: Long, position: Int, weightKg: Double, reps: Int) = LoggedSet(
        id = id,
        position = position,
        result = SetResult.WeightAndReps(weightKg = weightKg, repetitions = reps),
    )

    private fun repsSet(id: Long, position: Int, reps: Int) = LoggedSet(
        id = id,
        position = position,
        result = SetResult.Reps(repetitions = reps),
    )

    private fun durSet(id: Long, position: Int, seconds: Int) = LoggedSet(
        id = id,
        position = position,
        result = SetResult.Duration(seconds = seconds),
    )

    private fun distSet(id: Long, position: Int, meters: Double) = LoggedSet(
        id = id,
        position = position,
        result = SetResult.Distance(meters = meters),
    )
}
