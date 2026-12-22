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

class WeeklyStreaksTest {
    private val zone: ZoneId = ZoneId.of("UTC")

    private fun epoch(date: LocalDate, hour: Int = 12): Long =
        LocalDateTime.of(date.year, date.month, date.dayOfMonth, hour, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    private fun session(id: Long, date: LocalDate, hour: Int = 12): WorkoutSession = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = "P",
            dayName = "D",
            startedAtMillis = epoch(date, hour) - 3_600_000L,
            finishedAtMillis = epoch(date, hour),
        ),
        exercises = listOf(
            WorkoutExercise(
                id = 1L,
                name = "Bench",
                type = ExerciseType.WEIGHT_AND_REPS,
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = "Bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                ),
                sets = listOf(LoggedSet(id = 1L, position = 1, result = SetResult.WeightAndReps(60.0, 10))),
            ),
        ),
    )

    @Test
    fun threeIndependentCategoriesCountDistinctDaysAndHandleIncompleteCurrentWeek() {
        val baseMonday = LocalDate.of(2026, 1, 5)
        val sessions = mutableListOf<WorkoutSession>()
        var nextId = 1L

        // Week 0: 3 distinct days (Mon, Wed, Fri) -> satisfies 1, 2, 3
        listOf(0L, 2L, 4L).forEach { offset -> sessions.add(session(nextId++, baseMonday.plusDays(offset))) }
        // Week 1: 2 workouts on Monday + 1 on Wednesday -> 2 distinct days (satisfies 1, 2; breaks 3!)
        sessions.add(session(nextId++, baseMonday.plusWeeks(1), hour = 9))
        sessions.add(session(nextId++, baseMonday.plusWeeks(1), hour = 18))
        sessions.add(session(nextId++, baseMonday.plusWeeks(1).plusDays(2)))
        // Week 2 (current week, today = Wednesday): 1 day so far (Monday)
        sessions.add(session(nextId++, baseMonday.plusWeeks(2)))

        val today = baseMonday.plusWeeks(2).plusDays(2) // Wednesday
        val summary = calculateWeeklyStreaks(sessions, today = today, zoneId = zone)

        val oneDay = summary.forCategory(WeeklyStreakCategory.ONE_DAY)
        assertEquals(3, oneDay.currentLengthWeeks)
        assertEquals(3, oneDay.bestLengthWeeks)
        assertEquals(baseMonday, oneDay.bestStartWeek)
        assertEquals(baseMonday.plusWeeks(2), oneDay.bestEndWeek)
        assertEquals(0, oneDay.remainingDaysInCurrentWeek)

        val twoDays = summary.forCategory(WeeklyStreakCategory.TWO_DAYS)
        // Incomplete current week does NOT break the active streak of 2 weeks!
        assertEquals(2, twoDays.currentLengthWeeks)
        assertEquals(2, twoDays.bestLengthWeeks)
        assertEquals(baseMonday, twoDays.bestStartWeek)
        assertEquals(baseMonday.plusWeeks(1), twoDays.bestEndWeek)
        assertEquals(1, twoDays.remainingDaysInCurrentWeek)

        val threeDays = summary.forCategory(WeeklyStreakCategory.THREE_DAYS)
        // Week 1 was a completed week with only 2 days -> streak closed at 1, no freeze!
        assertEquals(0, threeDays.currentLengthWeeks)
        assertEquals(1, threeDays.bestLengthWeeks)
        assertEquals(baseMonday, threeDays.bestStartWeek)
        assertEquals(baseMonday, threeDays.bestEndWeek)
        assertEquals(2, threeDays.remainingDaysInCurrentWeek)
    }

    @Test
    fun missedCompletedWeekClosesStreakWithDatesAndNoFreeze() {
        val baseMonday = LocalDate.of(2026, 1, 5)
        val sessions = listOf(
            session(1L, baseMonday),
            session(2L, baseMonday.plusWeeks(1)),
            session(3L, baseMonday.plusWeeks(2)),
            // Week 3 missed!
        )
        val today = baseMonday.plusWeeks(4) // Week 4 started after missed week 3
        val summary = calculateWeeklyStreaks(sessions, today = today, zoneId = zone)

        val oneDay = summary.forCategory(WeeklyStreakCategory.ONE_DAY)
        assertEquals(0, oneDay.currentLengthWeeks)
        assertEquals(3, oneDay.bestLengthWeeks)
        assertEquals(baseMonday, oneDay.bestStartWeek)
        assertEquals(baseMonday.plusWeeks(2), oneDay.bestEndWeek)
        assertEquals(1, oneDay.remainingDaysInCurrentWeek)
    }

    @Test
    fun streakEventsFollowFifteenSixteenSeventeenToTwentyFiveAndTwentySixRule() {
        val baseMonday = LocalDate.of(2025, 1, 6)
        val sessions = mutableListOf<WorkoutSession>()
        var nextId = 1L

        // Run 1: 15 consecutive weeks (0..14)
        for (w in 0 until 15) {
            sessions.add(session(nextId++, baseMonday.plusWeeks(w.toLong())))
        }
        // Gap at week 15!
        // Run 2: 26 consecutive weeks (16..41)
        val run2Start = baseMonday.plusWeeks(16)
        for (w in 0 until 26) {
            sessions.add(session(nextId++, run2Start.plusWeeks(w.toLong())))
        }

        val today = run2Start.plusWeeks(25).plusDays(2)
        val summary = calculateWeeklyStreaks(sessions, today = today, zoneId = zone)
        val oneDay = summary.forCategory(WeeklyStreakCategory.ONE_DAY)

        assertEquals(26, oneDay.currentLengthWeeks)
        assertEquals(26, oneDay.bestLengthWeeks)
        assertEquals(run2Start, oneDay.bestStartWeek)
        assertEquals(run2Start.plusWeeks(25), oneDay.bestEndWeek)

        val eventsByRunWeek = oneDay.events.map { event ->
            val label = when (event.kind) {
                WeeklyStreakEventKind.MILESTONE -> "M:${event.milestoneWeeks}"
                WeeklyStreakEventKind.RECORD -> "REC:${event.lengthWeeks}(prev=${event.previousBestWeeks})"
                WeeklyStreakEventKind.RECORD_REPEAT -> "REP:${event.lengthWeeks}"
            }
            event.weekStart to label
        }

        assertEquals(
            listOf(
                // Run 1 milestones (no record event on very first run)
                baseMonday.plusWeeks(3) to "M:4",
                baseMonday.plusWeeks(7) to "M:8",
                baseMonday.plusWeeks(11) to "M:12",
                // Run 2: NO repeat milestones at 4, 8, 12; repeat at 15; single record at 16; quiet 17..25; milestone at 26!
                run2Start.plusWeeks(14) to "REP:15",
                run2Start.plusWeeks(15) to "REC:16(prev=15)",
                run2Start.plusWeeks(25) to "M:26",
            ),
            eventsByRunWeek,
        )
    }

    @Test
    fun streakMilestonesContinueEveryTwentySixWeeksAfterFiftyTwo() {
        val baseMonday = LocalDate.of(2024, 1, 1)
        val sessions = (0 until 104).map { w ->
            session((w + 1).toLong(), baseMonday.plusWeeks(w.toLong()))
        }
        val summary = calculateWeeklyStreaks(
            sessions,
            today = baseMonday.plusWeeks(103).plusDays(1),
            zoneId = zone,
        )
        val milestones = summary.forCategory(WeeklyStreakCategory.ONE_DAY)
            .events
            .filter { it.kind == WeeklyStreakEventKind.MILESTONE }
            .map { it.milestoneWeeks }

        assertEquals(listOf(4, 8, 12, 26, 52, 78, 104), milestones)
    }

    @Test
    fun emptyHistoryReturnsZeroStreaksAndFullRemainingDays() {
        val today = LocalDate.of(2026, 1, 7)
        val summary = calculateWeeklyStreaks(emptyList(), today = today, zoneId = zone)

        assertEquals(0, summary.forCategory(WeeklyStreakCategory.ONE_DAY).currentLengthWeeks)
        assertEquals(1, summary.forCategory(WeeklyStreakCategory.ONE_DAY).remainingDaysInCurrentWeek)
        assertNull(summary.forCategory(WeeklyStreakCategory.ONE_DAY).bestStartWeek)
        assertEquals(2, summary.forCategory(WeeklyStreakCategory.TWO_DAYS).remainingDaysInCurrentWeek)
        assertEquals(3, summary.forCategory(WeeklyStreakCategory.THREE_DAYS).remainingDaysInCurrentWeek)
        assertTrue(summary.eventsBySession.isEmpty())
    }
}
