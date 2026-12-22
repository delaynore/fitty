package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionAndWeekRecordsTest {

    private val zone = ZoneOffset.UTC

    private fun millisAt(date: LocalDate, hour: Int = 12, minute: Int = 0): Long =
        date.atTime(LocalTime.of(hour, minute)).toInstant(zone).toEpochMilli()

    private fun session(
        id: Long,
        date: LocalDate,
        hour: Int = 12,
        durationMinutes: Long = 45,
        programName: String = "Силовая",
        dayName: String = "День А",
        weekVariant: WeekVariant = WeekVariant.REGULAR,
        isLightened: Boolean = false,
        exercises: List<WorkoutExercise>,
    ): WorkoutSession {
        val finishedAt = millisAt(date, hour)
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

    private fun exercise(
        id: Long,
        type: ExerciseType,
        sets: List<SetResult>,
        method: WeightRecordingMethod? = if (type == ExerciseType.WEIGHT_AND_REPS) WeightRecordingMethod.TOTAL_WEIGHT else null,
        isPerSideSet: Boolean = false,
        name: String = "Упражнение $id",
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = name,
        type = type,
        sets = sets.mapIndexed { index, result -> LoggedSet(position = index + 1, id = id * 100 + index + 1, result = result) },
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = name,
            type = type,
            weightRecordingMethod = method,
            isPerSideSet = isPerSideSet,
            muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
        ),
    )

    @Test
    fun firstSessionEstablishesBaselineWithoutPrs_equalIsMatched_strictlyHigherIsNewRecord() {
        val d1 = LocalDate.of(2026, 1, 5) // Mon
        val d2 = LocalDate.of(2026, 1, 12) // Next Mon
        val d3 = LocalDate.of(2026, 1, 19) // Following Mon

        val sessions = listOf(
            session(
                id = 1L,
                date = d1,
                durationMinutes = 30,
                exercises = listOf(
                    exercise(1, ExerciseType.WEIGHT_AND_REPS, listOf(SetResult.WeightAndReps(100.0, 5))),
                ),
            ),
            // Same values, longer workout duration (duration must NOT trigger a PR)
            session(
                id = 2L,
                date = d2,
                durationMinutes = 120,
                exercises = listOf(
                    exercise(2, ExerciseType.WEIGHT_AND_REPS, listOf(SetResult.WeightAndReps(100.0, 5))),
                ),
            ),
            // Strictly higher on all 3 metrics
            session(
                id = 3L,
                date = d3,
                durationMinutes = 20,
                exercises = listOf(
                    exercise(3, ExerciseType.WEIGHT_AND_REPS, listOf(SetResult.WeightAndReps(100.0, 6))),
                ),
            ),
        )

        val history = calculateSessionAndWeekRecords(sessions, zoneId = zone)

        // Session 1 sets baseline: no events
        assertTrue(history.sessionEvents(1L).isEmpty())
        assertTrue(history.weekEvents(1L).isEmpty())

        // Session 2 matches session 1: all MATCHED, no NEW_RECORD
        val s2Events = history.sessionEvents(2L)
        assertTrue(s2Events.none { it.status == RecordEventStatus.NEW_RECORD })
        assertEquals(
            setOf(
                SessionRecordMetric.EXTERNAL_TONNAGE_KG,
                SessionRecordMetric.LOGGED_SETS,
                SessionRecordMetric.TOTAL_REPS,
            ),
            s2Events.filter { it.status == RecordEventStatus.MATCHED }.map { it.metric }.toSet(),
        )

        // Session 3 beats tonnage (600 > 500) and reps (6 > 5), matches sets (1 == 1)
        val s3New = history.sessionEvents(3L).filter { it.status == RecordEventStatus.NEW_RECORD }
        assertEquals(
            setOf(SessionRecordMetric.EXTERNAL_TONNAGE_KG, SessionRecordMetric.TOTAL_REPS),
            s3New.map { it.metric }.toSet(),
        )
        val s3Tonnage = s3New.single { it.metric == SessionRecordMetric.EXTERNAL_TONNAGE_KG }
        assertEquals(600.0, s3Tonnage.value, 1e-9)
        assertEquals(500.0, s3Tonnage.previousValue, 1e-9)
        assertTrue(
            history.sessionEvents(3L).any {
                it.metric == SessionRecordMetric.LOGGED_SETS && it.status == RecordEventStatus.MATCHED
            },
        )
    }

    @Test
    fun allFiveSessionMetricsAndTwoAdditionalWeekMetricsWorkIndependently() {
        val w1Mon = LocalDate.of(2026, 1, 5)
        val w2Mon = LocalDate.of(2026, 1, 12)
        val w2Wed = LocalDate.of(2026, 1, 14)

        val sessions = listOf(
            session(
                id = 1L,
                date = w1Mon,
                exercises = listOf(
                    exercise(1, ExerciseType.WEIGHT_AND_REPS, listOf(SetResult.WeightAndReps(50.0, 10))), // 500kg, 10r, 1 set
                    exercise(2, ExerciseType.REPS, listOf(SetResult.Reps(15))), // 15r, 1 set
                    exercise(3, ExerciseType.DURATION, listOf(SetResult.Duration(60))), // 60s, 1 set
                    exercise(4, ExerciseType.DISTANCE, listOf(SetResult.Distance(1000.0))), // 1000m, 1 set
                ),
            ),
            session(
                id = 2L,
                date = w2Mon,
                exercises = listOf(
                    exercise(5, ExerciseType.WEIGHT_AND_REPS, listOf(SetResult.WeightAndReps(60.0, 10))), // 600kg, 10r, 1 set
                    exercise(6, ExerciseType.REPS, listOf(SetResult.Reps(20))), // 20r, 1 set
                    exercise(7, ExerciseType.DURATION, listOf(SetResult.Duration(90))), // 90s, 1 set
                    exercise(8, ExerciseType.DISTANCE, listOf(SetResult.Distance(1500.0))), // 1500m, 1 set
                ),
            ),
            // Same week, second day -> boosts week workout count (2 > 1) and training days (2 > 1)
            session(
                id = 3L,
                date = w2Wed,
                exercises = listOf(
                    exercise(9, ExerciseType.DURATION, listOf(SetResult.Duration(30))),
                ),
            ),
        )

        val history = calculateSessionAndWeekRecords(sessions, zoneId = zone)

        val s2New = history.sessionEvents(2L).filter { it.status == RecordEventStatus.NEW_RECORD }.map { it.metric }.toSet()
        assertEquals(
            setOf(
                SessionRecordMetric.EXTERNAL_TONNAGE_KG,
                SessionRecordMetric.TOTAL_REPS,
                SessionRecordMetric.TOTAL_DISTANCE_METERS,
                SessionRecordMetric.TOTAL_DURATION_SECONDS,
            ),
            s2New,
        )
        assertTrue(
            history.sessionEvents(2L).any {
                it.metric == SessionRecordMetric.LOGGED_SETS && it.status == RecordEventStatus.MATCHED
            },
        )

        val w2NewFromS2 = history.weekEvents(2L).filter { it.status == RecordEventStatus.NEW_RECORD }.map { it.metric }.toSet()
        assertEquals(
            setOf(
                WeekRecordMetric.EXTERNAL_TONNAGE_KG,
                WeekRecordMetric.TOTAL_REPS,
                WeekRecordMetric.TOTAL_DISTANCE_METERS,
                WeekRecordMetric.TOTAL_DURATION_SECONDS,
            ),
            w2NewFromS2,
        )
        assertTrue(
            history.weekEvents(2L).any {
                it.metric == WeekRecordMetric.LOGGED_SETS && it.status == RecordEventStatus.MATCHED
            },
        )

        val w2NewFromS3 = history.weekEvents(3L).filter { it.status == RecordEventStatus.NEW_RECORD }.map { it.metric }.toSet()
        assertEquals(
            setOf(
                WeekRecordMetric.LOGGED_SETS,
                WeekRecordMetric.WORKOUT_COUNT,
                WeekRecordMetric.TRAINING_DAYS,
            ),
            w2NewFromS3,
        )
        // Duration was already celebrated on session 2 in w2 -> silently updated to 120s, NOT celebrated again
        assertTrue(history.weekEvents(3L).none { it.metric == WeekRecordMetric.TOTAL_DURATION_SECONDS })
        assertEquals(120.0, history.bestWeekRecords[WeekRecordMetric.TOTAL_DURATION_SECONDS]!!.value, 1e-9)
        assertEquals(5.0, history.bestWeekRecords[WeekRecordMetric.LOGGED_SETS]!!.value, 1e-9)
    }

    @Test
    fun weeklyRecordIsAwardedImmediatelyAndSubsequentWorkoutsInSameWeekUpdateSilently() {
        val w1Mon = LocalDate.of(2026, 2, 2)
        val w2Mon = LocalDate.of(2026, 2, 9)
        val w2Wed = LocalDate.of(2026, 2, 11)
        val w2Fri = LocalDate.of(2026, 2, 13)
        val w3Mon = LocalDate.of(2026, 2, 16)

        val sessions = listOf(
            // W1 baseline: 1000 kg
            session(
                id = 1L,
                date = w1Mon,
                exercises = listOf(
                    exercise(1, ExerciseType.WEIGHT_AND_REPS, listOf(SetResult.WeightAndReps(100.0, 10))),
                ),
            ),
            // W2a: 600 kg (< 1000 kg) -> no PR yet
            session(
                id = 2L,
                date = w2Mon,
                exercises = listOf(
                    exercise(2, ExerciseType.WEIGHT_AND_REPS, listOf(SetResult.WeightAndReps(60.0, 10))),
                ),
            ),
            // W2b: +600 kg = 1200 kg (> 1000 kg) -> IMMEDIATE week PR celebrated!
            session(
                id = 3L,
                date = w2Wed,
                exercises = listOf(
                    exercise(3, ExerciseType.WEIGHT_AND_REPS, listOf(SetResult.WeightAndReps(60.0, 10))),
                ),
            ),
            // W2c: +500 kg = 1700 kg (> 1200 kg) -> SILENT update (NO repeat celebration for tonnage in W2!)
            session(
                id = 4L,
                date = w2Fri,
                exercises = listOf(
                    exercise(4, ExerciseType.WEIGHT_AND_REPS, listOf(SetResult.WeightAndReps(50.0, 10))),
                ),
            ),
            // W3a: 1500 kg (< 1700 kg final W2 total!) -> MUST NOT beat W2
            session(
                id = 5L,
                date = w3Mon,
                exercises = listOf(
                    exercise(5, ExerciseType.WEIGHT_AND_REPS, listOf(SetResult.WeightAndReps(150.0, 10))),
                ),
            ),
        )

        val history = calculateSessionAndWeekRecords(sessions, zoneId = zone)

        assertTrue(history.weekEvents(2L).none { it.metric == WeekRecordMetric.EXTERNAL_TONNAGE_KG })

        val w2bTonnage = history.weekEvents(3L).single { it.metric == WeekRecordMetric.EXTERNAL_TONNAGE_KG }
        assertEquals(RecordEventStatus.NEW_RECORD, w2bTonnage.status)
        assertEquals(1200.0, w2bTonnage.value, 1e-9)
        assertEquals(1000.0, w2bTonnage.previousValue, 1e-9)
        assertEquals(w2Mon, w2bTonnage.weekStart)

        assertTrue(history.weekEvents(4L).none { it.metric == WeekRecordMetric.EXTERNAL_TONNAGE_KG })
        assertEquals(1700.0, history.bestWeekRecords[WeekRecordMetric.EXTERNAL_TONNAGE_KG]!!.value, 1e-9)
        assertEquals(w2Mon, history.bestWeekRecords[WeekRecordMetric.EXTERNAL_TONNAGE_KG]!!.weekStart)

        assertTrue(history.weekEvents(5L).none { it.metric == WeekRecordMetric.EXTERNAL_TONNAGE_KG })
    }

    @Test
    fun twoWorkoutsOnSameDayCountAsTwoWorkoutsAndOneTrainingDay() {
        val w1Mon = LocalDate.of(2026, 3, 2)
        val w2Mon = LocalDate.of(2026, 3, 9)

        val sessions = listOf(
            session(
                id = 1L,
                date = w1Mon,
                hour = 9,
                exercises = listOf(exercise(1, ExerciseType.REPS, listOf(SetResult.Reps(10)))),
            ),
            session(
                id = 2L,
                date = w2Mon,
                hour = 9,
                exercises = listOf(exercise(2, ExerciseType.REPS, listOf(SetResult.Reps(5)))),
            ),
            session(
                id = 3L,
                date = w2Mon,
                hour = 18,
                exercises = listOf(exercise(3, ExerciseType.REPS, listOf(SetResult.Reps(5)))),
            ),
        )

        val history = calculateSessionAndWeekRecords(sessions, zoneId = zone)

        val w2s3Events = history.weekEvents(3L)
        assertTrue(
            w2s3Events.any {
                it.metric == WeekRecordMetric.WORKOUT_COUNT &&
                    it.status == RecordEventStatus.NEW_RECORD &&
                    it.value == 2.0 &&
                    it.previousValue == 1.0
            },
        )
        // Training days stays 1 (not 2!) -> does NOT emit NEW_RECORD for TRAINING_DAYS
        assertTrue(
            w2s3Events.none {
                it.metric == WeekRecordMetric.TRAINING_DAYS && it.status == RecordEventStatus.NEW_RECORD
            },
        )
        assertEquals(2.0, history.bestWeekRecords[WeekRecordMetric.WORKOUT_COUNT]!!.value, 1e-9)
        assertEquals(1.0, history.bestWeekRecords[WeekRecordMetric.TRAINING_DAYS]!!.value, 1e-9)
    }

    @Test
    fun perSideSetsAndWeightPerImplementCountVolumeDoubledAndAssistanceExcludesTonnage() {
        val w1Mon = LocalDate.of(2026, 4, 6)
        val w2Mon = LocalDate.of(2026, 4, 13)

        val sessions = listOf(
            session(
                id = 1L,
                date = w1Mon,
                exercises = listOf(
                    // 1 set, 20kg per dumbbell * 10 reps * 2 implements * 2 sides = 800kg, 20 reps
                    exercise(
                        id = 1,
                        type = ExerciseType.WEIGHT_AND_REPS,
                        sets = listOf(SetResult.WeightAndReps(20.0, 10)),
                        method = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                        isPerSideSet = true,
                    ),
                    // Assistance: 0 external tonnage, 10 reps, 1 set
                    exercise(
                        id = 2,
                        type = ExerciseType.WEIGHT_AND_REPS,
                        sets = listOf(SetResult.WeightAndReps(30.0, 10)),
                        method = WeightRecordingMethod.ASSISTANCE,
                    ),
                    // Per-side duration: 40s * 2 = 80s, 1 set
                    exercise(
                        id = 3,
                        type = ExerciseType.DURATION,
                        sets = listOf(SetResult.Duration(40)),
                        isPerSideSet = true,
                    ),
                ),
            ),
            // Baseline for assistance-only session: external tonnage must NOT be tracked
            session(
                id = 2L,
                date = w2Mon,
                exercises = listOf(
                    exercise(
                        id = 4,
                        type = ExerciseType.WEIGHT_AND_REPS,
                        sets = listOf(SetResult.WeightAndReps(10.0, 5)),
                        method = WeightRecordingMethod.ASSISTANCE,
                    ),
                ),
            ),
        )

        val history = calculateSessionAndWeekRecords(sessions, zoneId = zone)

        assertEquals(800.0, history.bestSessionRecords[SessionRecordMetric.EXTERNAL_TONNAGE_KG]!!.value, 1e-9)
        assertEquals(30.0, history.bestSessionRecords[SessionRecordMetric.TOTAL_REPS]!!.value, 1e-9)
        assertEquals(3.0, history.bestSessionRecords[SessionRecordMetric.LOGGED_SETS]!!.value, 1e-9)
        assertEquals(80.0, history.bestSessionRecords[SessionRecordMetric.TOTAL_DURATION_SECONDS]!!.value, 1e-9)
        assertNull(history.bestSessionRecords[SessionRecordMetric.TOTAL_DISTANCE_METERS])
        assertTrue(history.sessionEvents(2L).none { it.metric == SessionRecordMetric.EXTERNAL_TONNAGE_KG })
    }

    @Test
    fun sundayAndMondayRespectCalendarWeekBoundaryInZone() {
        val sunday = LocalDate.of(2026, 5, 10) // Sun of May 4 week
        val monday = LocalDate.of(2026, 5, 11) // Mon of May 11 week

        val sessions = listOf(
            session(
                id = 1L,
                date = sunday,
                exercises = listOf(exercise(1, ExerciseType.REPS, listOf(SetResult.Reps(10)))),
            ),
            session(
                id = 2L,
                date = monday,
                exercises = listOf(exercise(2, ExerciseType.REPS, listOf(SetResult.Reps(12)))),
            ),
        )

        val history = calculateSessionAndWeekRecords(sessions, zoneId = zone)

        val weekPr = history.weekEvents(2L).single { it.metric == WeekRecordMetric.TOTAL_REPS }
        assertEquals(RecordEventStatus.NEW_RECORD, weekPr.status)
        assertEquals(LocalDate.of(2026, 5, 11), weekPr.weekStart)
        assertEquals(12.0, weekPr.value, 1e-9)
        assertEquals(10.0, weekPr.previousValue, 1e-9)
        assertNotNull(history.bestWeekRecords[WeekRecordMetric.TOTAL_REPS])
    }

    @Test
    fun deletingOrEditingSessionRecalculatesRecordsDynamically() {
        val d1 = LocalDate.of(2026, 6, 1)
        val d2 = LocalDate.of(2026, 6, 8)
        val s1 = session(1L, d1, exercises = listOf(exercise(1, ExerciseType.REPS, listOf(SetResult.Reps(20)))))
        val s2 = session(2L, d2, exercises = listOf(exercise(2, ExerciseType.REPS, listOf(SetResult.Reps(30)))))

        val before = calculateSessionAndWeekRecords(listOf(s1, s2), zoneId = zone)
        assertEquals(30.0, before.bestSessionRecords[SessionRecordMetric.TOTAL_REPS]!!.value, 1e-9)

        val afterDelete = calculateSessionAndWeekRecords(listOf(s1), zoneId = zone)
        assertEquals(20.0, afterDelete.bestSessionRecords[SessionRecordMetric.TOTAL_REPS]!!.value, 1e-9)
        assertTrue(afterDelete.sessionEvents(2L).isEmpty())
    }

    @Test
    fun weeklyBestSessionIdPointsToContributingSessionNotZeroContributionLaterSession() {
        val mon = LocalDate.of(2026, 6, 1)
        val wed = LocalDate.of(2026, 6, 3)
        val tonnageSession = session(
            id = 10L,
            date = mon,
            exercises = listOf(
                exercise(1, ExerciseType.WEIGHT_AND_REPS, listOf(SetResult.WeightAndReps(100.0, 10))),
            ),
        )
        val cardioOnlySession = session(
            id = 20L,
            date = wed,
            exercises = listOf(
                exercise(2, ExerciseType.DURATION, listOf(SetResult.Duration(600))),
            ),
        )

        val history = calculateSessionAndWeekRecords(listOf(tonnageSession, cardioOnlySession), zoneId = zone)

        assertEquals(10L, history.bestWeekRecords[WeekRecordMetric.EXTERNAL_TONNAGE_KG]!!.sessionId)
        assertEquals(20L, history.bestWeekRecords[WeekRecordMetric.TOTAL_DURATION_SECONDS]!!.sessionId)
        assertEquals(20L, history.bestWeekRecords[WeekRecordMetric.WORKOUT_COUNT]!!.sessionId)
    }
}
