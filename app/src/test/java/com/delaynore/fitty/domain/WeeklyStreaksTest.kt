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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeeklyStreaksTest {

    private val zone = ZoneOffset.UTC

    private fun sessionOn(id: Long, date: LocalDate, hour: Int = 12): WorkoutSession {
        val finishedAt = date.atTime(LocalTime.of(hour, 0)).toInstant(zone).toEpochMilli()
        return WorkoutSession(
            summary = WorkoutSummary(
                id = id,
                programName = "Силовая",
                dayName = "День",
                finishedAtMillis = finishedAt,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = id * 10,
                    name = "Отжимания",
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(10), id = id * 100)),
                    snapshot = WorkoutExerciseSnapshot(exerciseName = "Отжимания", type = ExerciseType.REPS),
                ),
            ),
        )
    }

    @Test
    fun threeIndependentCategoriesTrackDistinctDaysWithoutFreeze() {
        val w1Mon = LocalDate.of(2026, 1, 5)
        val w2Mon = LocalDate.of(2026, 1, 12)
        val w3Mon = LocalDate.of(2026, 1, 19)

        val sessions = listOf(
            // W1: 3 distinct days (Mon, Wed, Fri)
            sessionOn(1, w1Mon),
            sessionOn(2, w1Mon.plusDays(2)),
            sessionOn(3, w1Mon.plusDays(4)),
            // W2: 2 distinct days (Mon morning & evening + Wed = 3 workouts, only 2 distinct days!)
            sessionOn(4, w2Mon, hour = 9),
            sessionOn(5, w2Mon, hour = 18),
            sessionOn(6, w2Mon.plusDays(2)),
            // W3: 1 distinct day (Tue)
            sessionOn(7, w3Mon.plusDays(1)),
        )

        // Today is W3 Sunday -> W3 is current unfinished week
        val history = calculateWeeklyStreaks(sessions, today = w3Mon.plusDays(6), zoneId = zone)

        val oneDay = history.status(StreakCategory.ONE_DAY)
        assertEquals(3, oneDay.currentLengthWeeks)
        assertTrue(oneDay.isCurrentWeekSatisfied)
        assertEquals(0, oneDay.remainingDaysInCurrentWeek)

        val twoDays = history.status(StreakCategory.TWO_DAYS)
        assertEquals(2, twoDays.currentLengthWeeks)
        assertFalse(twoDays.isCurrentWeekSatisfied)
        assertEquals(1, twoDays.remainingDaysInCurrentWeek) // 1 day done in W3, 1 more needed

        val threeDays = history.status(StreakCategory.THREE_DAYS)
        // W2 had only 2 distinct days -> THREE_DAYS streak broke after W1 (no freeze!)
        assertEquals(0, threeDays.currentLengthWeeks)
        assertEquals(1, threeDays.bestLengthWeeks)
        assertEquals(w1Mon, threeDays.bestRun!!.startDate)
        assertEquals(w1Mon.plusDays(6), threeDays.bestRun.endDate)
        assertEquals(2, threeDays.remainingDaysInCurrentWeek)
    }

    @Test
    fun unfinishedCurrentWeekPreservesActiveStreakAndMissedSundayClosesIt() {
        val w1Mon = LocalDate.of(2026, 2, 2)
        val w2Mon = LocalDate.of(2026, 2, 9)
        val w3Mon = LocalDate.of(2026, 2, 16)
        val w4Mon = LocalDate.of(2026, 2, 23)

        val sessions = listOf(
            sessionOn(1, w1Mon),
            sessionOn(2, w1Mon.plusDays(2)),
            sessionOn(3, w2Mon),
            sessionOn(4, w2Mon.plusDays(3)),
        )

        // On W3 Wednesday (no workouts in W3 yet): streak of 2 is still alive!
        val midW3 = calculateWeeklyStreaks(sessions, today = w3Mon.plusDays(2), zoneId = zone)
        val twoDaysMidW3 = midW3.status(StreakCategory.TWO_DAYS)
        assertEquals(2, twoDaysMidW3.currentLengthWeeks)
        assertFalse(twoDaysMidW3.isCurrentWeekSatisfied)
        assertEquals(2, twoDaysMidW3.remainingDaysInCurrentWeek)
        assertEquals(2, twoDaysMidW3.bestLengthWeeks)
        assertEquals(w1Mon, twoDaysMidW3.bestRun!!.startDate)
        assertEquals(w2Mon.plusDays(6), twoDaysMidW3.bestRun.endDate)

        // On W4 Monday (W3 finished with 0 workouts): streak is closed and current is 0
        val startW4 = calculateWeeklyStreaks(sessions, today = w4Mon, zoneId = zone)
        val twoDaysW4 = startW4.status(StreakCategory.TWO_DAYS)
        assertEquals(0, twoDaysW4.currentLengthWeeks)
        assertNull(twoDaysW4.currentRun)
        assertEquals(2, twoDaysW4.bestLengthWeeks)
        assertEquals(w1Mon, twoDaysW4.bestRun!!.startDate)
        assertEquals(w2Mon.plusDays(6), twoDaysW4.bestRun.endDate)
        assertEquals(2, twoDaysW4.remainingDaysInCurrentWeek)
    }

    @Test
    fun milestoneScaleFollows4_8_12_26_52AndEvery26WeeksAfter() {
        assertEquals(4, nextStreakMilestoneAfter(0))
        assertEquals(4, nextStreakMilestoneAfter(3))
        assertEquals(8, nextStreakMilestoneAfter(4))
        assertEquals(12, nextStreakMilestoneAfter(11))
        assertEquals(26, nextStreakMilestoneAfter(12))
        assertEquals(52, nextStreakMilestoneAfter(26))
        assertEquals(78, nextStreakMilestoneAfter(52))
        assertEquals(104, nextStreakMilestoneAfter(78))
        assertEquals(130, nextStreakMilestoneAfter(104))

        assertTrue(isStreakMilestone(4))
        assertTrue(isStreakMilestone(8))
        assertTrue(isStreakMilestone(12))
        assertTrue(isStreakMilestone(26))
        assertTrue(isStreakMilestone(52))
        assertTrue(isStreakMilestone(78))
        assertTrue(isStreakMilestone(104))
        assertFalse(isStreakMilestone(16))
        assertFalse(isStreakMilestone(60))
    }

    @Test
    fun fullScenario15ThenGapThen16Then17to25Then26() {
        val baseMon = LocalDate.of(2024, 1, 1) // Mon
        val sessions = mutableListOf<WorkoutSession>()
        var nextId = 1L

        // Run 1: 15 consecutive weeks (0..14)
        for (week in 0 until 15) {
            sessions += sessionOn(nextId++, baseMon.plusWeeks(week.toLong()))
        }
        // Gap week 15 (missed!)
        // Run 2: 26 consecutive weeks (16..41) -> lengths 1..26
        val run2SessionByLength = mutableMapOf<Int, Long>()
        for (length in 1..26) {
            val id = nextId++
            run2SessionByLength[length] = id
            sessions += sessionOn(id, baseMon.plusWeeks((15 + length).toLong()))
        }

        val today = baseMon.plusWeeks(41)
        val history = calculateWeeklyStreaks(sessions, today = today, zoneId = zone)
        val status = history.status(StreakCategory.ONE_DAY)

        assertEquals(26, status.currentLengthWeeks)
        assertEquals(26, status.bestLengthWeeks)
        assertEquals(baseMon.plusWeeks(16), status.bestRun!!.startDate)
        assertEquals(baseMon.plusWeeks(41).plusDays(6), status.bestRun.endDate)
        assertEquals(listOf(4, 8, 12, 26), status.achievedMilestones)
        assertEquals(52, status.nextMilestoneWeeks)
        assertEquals(52, status.nextUnachievedMilestoneWeeks)

        // Run 1 achieved milestones 4, 8, 12 once each (and NO NEW_RECORD events because first run sets baseline)
        val run1Events = (1L..15L).flatMap { history.events(it) }.filter { it.category == StreakCategory.ONE_DAY }
        assertEquals(listOf(4, 8, 12), run1Events.filter { it.kind == StreakEventKind.MILESTONE_REACHED }.map { it.milestoneWeeks })
        assertTrue(run1Events.none { it.kind == StreakEventKind.NEW_RECORD })

        // Run 2: NO repeat milestone congratulations at 4, 8, 12
        for (len in listOf(4, 8, 12)) {
            val events = history.events(run2SessionByLength.getValue(len)).filter { it.category == StreakCategory.ONE_DAY }
            assertTrue("Expected no events at Run 2 week $len, got $events", events.isEmpty())
        }

        // Run 2 week 15: RECORD_MATCHED (15 == 15)
        val w15Events = history.events(run2SessionByLength.getValue(15)).filter { it.category == StreakCategory.ONE_DAY }
        assertEquals(1, w15Events.size)
        assertEquals(StreakEventKind.RECORD_MATCHED, w15Events.single().kind)
        assertEquals(15, w15Events.single().lengthWeeks)

        // Run 2 week 16: single NEW_RECORD (16 > 15)
        val w16Events = history.events(run2SessionByLength.getValue(16)).filter { it.category == StreakCategory.ONE_DAY }
        assertEquals(1, w16Events.size)
        assertEquals(StreakEventKind.NEW_RECORD, w16Events.single().kind)
        assertEquals(16, w16Events.single().lengthWeeks)
        assertEquals(15, w16Events.single().previousBestWeeks)

        // Run 2 weeks 17..25: silent update (NO events at all)
        for (len in 17..25) {
            val events = history.events(run2SessionByLength.getValue(len)).filter { it.category == StreakCategory.ONE_DAY }
            assertTrue("Expected silent update at Run 2 week $len, got $events", events.isEmpty())
        }

        // Run 2 week 26: MILESTONE_REACHED (26), NO repeat NEW_RECORD
        val w26Events = history.events(run2SessionByLength.getValue(26)).filter { it.category == StreakCategory.ONE_DAY }
        assertEquals(1, w26Events.size)
        assertEquals(StreakEventKind.MILESTONE_REACHED, w26Events.single().kind)
        assertEquals(26, w26Events.single().milestoneWeeks)
    }

    @Test
    fun emptyHistoryReturnsZeroStreaksAndFullRemainingDays() {
        val history = calculateWeeklyStreaks(emptyList(), today = LocalDate.of(2026, 3, 4), zoneId = zone)
        assertEquals(0, history.status(StreakCategory.ONE_DAY).currentLengthWeeks)
        assertEquals(1, history.status(StreakCategory.ONE_DAY).remainingDaysInCurrentWeek)
        assertEquals(2, history.status(StreakCategory.TWO_DAYS).remainingDaysInCurrentWeek)
        assertEquals(3, history.status(StreakCategory.THREE_DAYS).remainingDaysInCurrentWeek)
        assertNull(history.status(StreakCategory.ONE_DAY).bestRun)
        assertEquals(4, history.status(StreakCategory.ONE_DAY).nextMilestoneWeeks)
    }

    @Test
    fun deletingMiddleSessionRecalculatesAndSplitsStreak() {
        val w1 = LocalDate.of(2026, 1, 5)
        val s1 = sessionOn(1, w1)
        val s2 = sessionOn(2, w1.plusWeeks(1))
        val s3 = sessionOn(3, w1.plusWeeks(2))

        val intact = calculateWeeklyStreaks(listOf(s1, s2, s3), today = w1.plusWeeks(2), zoneId = zone)
        assertEquals(3, intact.status(StreakCategory.ONE_DAY).currentLengthWeeks)

        val broken = calculateWeeklyStreaks(listOf(s1, s3), today = w1.plusWeeks(2), zoneId = zone)
        assertEquals(1, broken.status(StreakCategory.ONE_DAY).currentLengthWeeks)
        assertEquals(1, broken.status(StreakCategory.ONE_DAY).bestLengthWeeks)
        assertNotNull(broken.status(StreakCategory.ONE_DAY).bestRun)
    }
}
