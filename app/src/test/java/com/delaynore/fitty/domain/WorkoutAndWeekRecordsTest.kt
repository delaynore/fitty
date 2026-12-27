package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutAndWeekRecordsTest {
    private val zone: ZoneId = ZoneId.of("UTC")

    private fun epoch(date: String, hour: Int = 12, minute: Int = 0): Long =
        LocalDateTime.parse("${date}T${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}:00")
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    private fun session(
        id: Long,
        date: String,
        hour: Int = 12,
        durationMinutes: Long = 60,
        programName: String = "Program A",
        dayName: String = "Day 1",
        weekVariant: WeekVariant = WeekVariant.HEAVY,
        isLightened: Boolean = false,
        exercises: List<WorkoutExercise>,
    ): WorkoutSession {
        val finishedAt = epoch(date, hour)
        val startedAt = finishedAt - durationMinutes * 60_000L
        return WorkoutSession(
            summary = WorkoutSummary(
                id = id,
                programName = programName,
                dayName = dayName,
                startedAtMillis = startedAt,
                finishedAtMillis = finishedAt,
                weekVariant = weekVariant,
                isLightened = isLightened,
            ),
            exercises = exercises,
        )
    }

    private fun weightedEx(
        id: Long,
        sets: List<SetResult.WeightAndReps>,
        method: WeightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        isPerSide: Boolean = false,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = "Bench",
        type = ExerciseType.WEIGHT_AND_REPS,
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = "Bench",
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = method,
            isPerSideSet = isPerSide,
        ),
        sets = sets.mapIndexed { idx, res -> LoggedSet(id = id * 100 + idx + 1, position = idx + 1, result = res) },
    )

    private fun repsEx(
        id: Long,
        sets: List<Int>,
        isPerSide: Boolean = false,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = "Pull-up",
        type = ExerciseType.REPS,
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = "Pull-up",
            type = ExerciseType.REPS,
            isPerSideSet = isPerSide,
        ),
        sets = sets.mapIndexed { idx, r -> LoggedSet(id = id * 100 + idx + 1, position = idx + 1, result = SetResult.Reps(r)) },
    )

    private fun durationEx(
        id: Long,
        sets: List<Int>,
        isPerSide: Boolean = false,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = "Plank",
        type = ExerciseType.DURATION,
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = "Plank",
            type = ExerciseType.DURATION,
            isPerSideSet = isPerSide,
        ),
        sets = sets.mapIndexed { idx, s -> LoggedSet(id = id * 100 + idx + 1, position = idx + 1, result = SetResult.Duration(s)) },
    )

    private fun distanceEx(
        id: Long,
        sets: List<Double>,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = "Run",
        type = ExerciseType.DISTANCE,
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = "Run",
            type = ExerciseType.DISTANCE,
        ),
        sets = sets.mapIndexed { idx, m -> LoggedSet(id = id * 100 + idx + 1, position = idx + 1, result = SetResult.Distance(m)) },
    )

    @Test
    fun incompleteWorkoutCannotSetEstimatedRecordsAndInvalidatesItsCalendarWeek() {
        val early = weightedEx(1, listOf(SetResult.WeightAndReps(20.0, 5)))
        val later = weightedEx(2, listOf(SetResult.WeightAndReps(30.0, 5)))
        val partial = weightedEx(3, listOf(SetResult.WeightAndReps(100.0, 5)))
        val history = listOf(
            session(1, "2026-01-05", exercises = listOf(
                early.copy(snapshot = early.snapshot?.copy(bodyWeightParticipation = BodyWeightParticipation.NONE)),
            )),
            session(2, "2026-01-12", exercises = listOf(
                later.copy(snapshot = later.snapshot?.copy(bodyWeightParticipation = BodyWeightParticipation.NONE)),
            )),
            session(3, "2026-01-13", exercises = listOf(
                partial.copy(snapshot = partial.snapshot?.copy(bodyWeightParticipation = BodyWeightParticipation.PARTIAL)),
            )),
        )

        val completeWeeks = calculateWorkoutAndWeekRecords(history.take(2), zone)
        val weekRecord = completeWeeks.currentWeekRecords.getValue(WeekPrMetric.ESTIMATED_TONNAGE_KG)
        assertEquals(RecordStatus.PERSONAL_RECORD, weekRecord.status)
        assertEquals(150.0, weekRecord.value, 1e-9)

        val records = calculateWorkoutAndWeekRecords(history, zone)

        assertEquals(2L, records.currentWorkoutRecords.getValue(WorkoutPrMetric.ESTIMATED_TONNAGE_KG).sessionId)
        assertEquals(3L, records.currentWorkoutRecords.getValue(WorkoutPrMetric.EXTERNAL_TONNAGE_KG).sessionId)
        assertEquals(1L, records.currentWeekRecords.getValue(WeekPrMetric.ESTIMATED_TONNAGE_KG).sessionId)
        assertTrue(records.weekEvents.none { it.metric == WeekPrMetric.ESTIMATED_TONNAGE_KG })
    }

    @Test
    fun firstWorkoutAndFirstWeekEstablishBaselineWithoutPrEvents() {
        val s1 = session(
            id = 1L,
            date = "2026-01-05", // Monday
            durationMinutes = 45,
            exercises = listOf(
                weightedEx(1, listOf(SetResult.WeightAndReps(100.0, 5))), // 500 kg tonnage, 5 reps
                durationEx(2, listOf(60)),
                distanceEx(3, listOf(1000.0)),
            ),
        )
        val result = calculateWorkoutAndWeekRecords(listOf(s1), zoneId = zone)

        assertTrue(result.workoutEvents.isEmpty())
        assertTrue(result.weekEvents.isEmpty())
        assertEquals(500.0, result.currentWorkoutRecords[WorkoutPrMetric.EXTERNAL_TONNAGE_KG]?.value)
        assertEquals(3.0, result.currentWorkoutRecords[WorkoutPrMetric.LOGGED_SETS]?.value)
        assertEquals(5.0, result.currentWorkoutRecords[WorkoutPrMetric.TOTAL_REPS]?.value)
        assertEquals(60.0, result.currentWorkoutRecords[WorkoutPrMetric.TOTAL_DURATION_SECONDS]?.value)
        assertEquals(1000.0, result.currentWorkoutRecords[WorkoutPrMetric.TOTAL_DISTANCE_METERS]?.value)
        assertEquals(1.0, result.currentWeekRecords[WeekPrMetric.COMPLETED_WORKOUTS]?.value)
        assertEquals(1.0, result.currentWeekRecords[WeekPrMetric.TRAINING_DAYS]?.value)
    }

    @Test
    fun workoutPrsTrackAllFiveMetricsSupportRepeatAndExcludeWorkoutDuration() {
        val s1 = session(
            id = 1L,
            date = "2026-01-05",
            durationMinutes = 30,
            exercises = listOf(
                weightedEx(1, listOf(SetResult.WeightAndReps(100.0, 5))),
                repsEx(2, listOf(10)),
                durationEx(3, listOf(60)),
                distanceEx(4, listOf(1000.0)),
            ),
        )
        // Session 2 has longer workout duration (180 min) which must NOT emit any PR.
        // It equals tonnage/reps/sets/duration/distance -> REPEATs.
        val s2 = session(
            id = 2L,
            date = "2026-01-07",
            durationMinutes = 180,
            exercises = listOf(
                weightedEx(1, listOf(SetResult.WeightAndReps(50.0, 10))), // 500 kg, 10 reps
                repsEx(2, listOf(5)), // total reps = 15 (same as s1: 5 + 10)
                durationEx(3, listOf(60)),
                distanceEx(4, listOf(1000.0)),
            ),
        )
        // Session 3 strictly beats all 5 metrics.
        val s3 = session(
            id = 3L,
            date = "2026-01-09",
            durationMinutes = 20,
            isLightened = true,
            exercises = listOf(
                weightedEx(1, listOf(SetResult.WeightAndReps(100.0, 6))), // 600 kg
                repsEx(2, listOf(10)), // total reps = 16
                durationEx(3, listOf(90)),
                distanceEx(4, listOf(1500.0)),
                repsEx(5, listOf(1)), // 5 sets total, 17 reps
            ),
        )

        val result = calculateWorkoutAndWeekRecords(listOf(s1, s2, s3), zoneId = zone)

        val s2Events = result.workoutEventsBySession[2L].orEmpty()
        assertEquals(5, s2Events.size)
        assertTrue(s2Events.all { it.status == RecordStatus.REPEAT })

        val s3Events = result.workoutEventsBySession[3L].orEmpty().associateBy { it.metric }
        assertEquals(5, s3Events.size)
        assertEquals(RecordStatus.PERSONAL_RECORD, s3Events[WorkoutPrMetric.EXTERNAL_TONNAGE_KG]?.status)
        assertEquals(600.0, s3Events[WorkoutPrMetric.EXTERNAL_TONNAGE_KG]?.value)
        assertEquals(500.0, s3Events[WorkoutPrMetric.EXTERNAL_TONNAGE_KG]?.previousBestValue)
        assertEquals(RecordStatus.PERSONAL_RECORD, s3Events[WorkoutPrMetric.LOGGED_SETS]?.status)
        assertEquals(5.0, s3Events[WorkoutPrMetric.LOGGED_SETS]?.value)
        assertEquals(RecordStatus.PERSONAL_RECORD, s3Events[WorkoutPrMetric.TOTAL_REPS]?.status)
        assertEquals(17.0, s3Events[WorkoutPrMetric.TOTAL_REPS]?.value)
        assertEquals(RecordStatus.PERSONAL_RECORD, s3Events[WorkoutPrMetric.TOTAL_DURATION_SECONDS]?.status)
        assertEquals(90.0, s3Events[WorkoutPrMetric.TOTAL_DURATION_SECONDS]?.value)
        assertEquals(RecordStatus.PERSONAL_RECORD, s3Events[WorkoutPrMetric.TOTAL_DISTANCE_METERS]?.status)
        assertEquals(1500.0, s3Events[WorkoutPrMetric.TOTAL_DISTANCE_METERS]?.value)
    }

    @Test
    fun weeklyPrFiresImmediatelyAndUpdatesQuietlyWithinSameWeek() {
        // Week 1 (2026-01-05 Mon..Sun): 1 workout, 1 day, 500 kg tonnage, 1 set, 5 reps
        val w1s1 = session(
            id = 1L,
            date = "2026-01-05",
            exercises = listOf(weightedEx(1, listOf(SetResult.WeightAndReps(100.0, 5)))),
        )
        // Week 2 (2026-01-12 Mon..Sun):
        // s2 beats week 1 immediately in tonnage (600 > 500), sets (2 > 1), reps (6 > 5)
        // s2 repeats workouts (1 == 1) and training days (1 == 1)
        val w2s1 = session(
            id = 2L,
            date = "2026-01-12",
            hour = 10,
            exercises = listOf(
                weightedEx(
                    1,
                    listOf(
                        SetResult.WeightAndReps(100.0, 3),
                        SetResult.WeightAndReps(100.0, 3),
                    ),
                ),
            ),
        )
        // s3 on the SAME day (2026-01-12) in week 2:
        // workouts becomes 2 (> 1) -> NEW PR for COMPLETED_WORKOUTS!
        // training days stays 1 (== 1) -> already emitted REPEAT in week 2, no duplicate event!
        // tonnage becomes 1000 (> 600) -> QUIET update, NO second PR event in week 2!
        val w2s2 = session(
            id = 3L,
            date = "2026-01-12",
            hour = 18,
            exercises = listOf(weightedEx(1, listOf(SetResult.WeightAndReps(100.0, 4)))),
        )
        // s4 on a second day (2026-01-14) in week 2:
        // training days becomes 2 (> 1) -> NEW PR for TRAINING_DAYS!
        // workouts becomes 3 (> 2) -> QUIET update!
        val w2s3 = session(
            id = 4L,
            date = "2026-01-14",
            exercises = listOf(weightedEx(1, listOf(SetResult.WeightAndReps(100.0, 2)))),
        )

        val result = calculateWorkoutAndWeekRecords(listOf(w1s1, w2s1, w2s2, w2s3), zoneId = zone)

        val w2s1WeekEvents = result.weekEventsBySession[2L].orEmpty().associateBy { it.metric }
        assertEquals(RecordStatus.PERSONAL_RECORD, w2s1WeekEvents[WeekPrMetric.EXTERNAL_TONNAGE_KG]?.status)
        assertEquals(600.0, w2s1WeekEvents[WeekPrMetric.EXTERNAL_TONNAGE_KG]?.value)
        assertEquals(RecordStatus.PERSONAL_RECORD, w2s1WeekEvents[WeekPrMetric.LOGGED_SETS]?.status)
        assertEquals(RecordStatus.PERSONAL_RECORD, w2s1WeekEvents[WeekPrMetric.TOTAL_REPS]?.status)
        assertEquals(RecordStatus.REPEAT, w2s1WeekEvents[WeekPrMetric.COMPLETED_WORKOUTS]?.status)
        assertEquals(RecordStatus.REPEAT, w2s1WeekEvents[WeekPrMetric.TRAINING_DAYS]?.status)

        val w2s2WeekEvents = result.weekEventsBySession[3L].orEmpty().associateBy { it.metric }
        assertEquals(setOf(WeekPrMetric.COMPLETED_WORKOUTS), w2s2WeekEvents.keys)
        assertEquals(RecordStatus.PERSONAL_RECORD, w2s2WeekEvents[WeekPrMetric.COMPLETED_WORKOUTS]?.status)
        assertEquals(2.0, w2s2WeekEvents[WeekPrMetric.COMPLETED_WORKOUTS]?.value)

        val w2s3WeekEvents = result.weekEventsBySession[4L].orEmpty().associateBy { it.metric }
        assertEquals(setOf(WeekPrMetric.TRAINING_DAYS), w2s3WeekEvents.keys)
        assertEquals(RecordStatus.PERSONAL_RECORD, w2s3WeekEvents[WeekPrMetric.TRAINING_DAYS]?.status)
        assertEquals(2.0, w2s3WeekEvents[WeekPrMetric.TRAINING_DAYS]?.value)

        // Current peak records reflect quiet updates!
        assertEquals(1200.0, result.currentWeekRecords[WeekPrMetric.EXTERNAL_TONNAGE_KG]?.value)
        assertEquals(3.0, result.currentWeekRecords[WeekPrMetric.COMPLETED_WORKOUTS]?.value)
        assertEquals(2.0, result.currentWeekRecords[WeekPrMetric.TRAINING_DAYS]?.value)
        assertEquals(LocalDate.of(2026, 1, 12), result.currentWeekRecords[WeekPrMetric.EXTERNAL_TONNAGE_KG]?.weekStart)
    }

    @Test
    fun perSideAndWeightPerImplementCountCorrectlyAndIgnoreZeroSetWorkouts() {
        val emptySession = session(id = 99L, date = "2026-01-01", exercises = emptyList())
        val s1 = session(
            id = 1L,
            date = "2026-01-05",
            exercises = listOf(
                // 20 kg per dumbbell * 2 dumbbells * 10 reps * 2 sides = 800 kg, 1 set, 20 reps
                weightedEx(
                    id = 1,
                    sets = listOf(SetResult.WeightAndReps(20.0, 10)),
                    method = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                    isPerSide = true,
                ),
                // Assistance does not contribute to tonnage, still counts sets and reps
                weightedEx(
                    id = 2,
                    sets = listOf(SetResult.WeightAndReps(30.0, 8)),
                    method = WeightRecordingMethod.ASSISTANCE,
                ),
                durationEx(id = 3, sets = listOf(30), isPerSide = true), // 60 s
            ),
        )

        val result = calculateWorkoutAndWeekRecords(listOf(emptySession, s1), zoneId = zone)

        assertEquals(800.0, result.currentWorkoutRecords[WorkoutPrMetric.EXTERNAL_TONNAGE_KG]?.value)
        assertEquals(3.0, result.currentWorkoutRecords[WorkoutPrMetric.LOGGED_SETS]?.value)
        assertEquals(28.0, result.currentWorkoutRecords[WorkoutPrMetric.TOTAL_REPS]?.value)
        assertEquals(60.0, result.currentWorkoutRecords[WorkoutPrMetric.TOTAL_DURATION_SECONDS]?.value)
        assertNull(result.currentWorkoutRecords[WorkoutPrMetric.TOTAL_DISTANCE_METERS])
        assertEquals(1.0, result.currentWeekRecords[WeekPrMetric.COMPLETED_WORKOUTS]?.value)
    }
}
