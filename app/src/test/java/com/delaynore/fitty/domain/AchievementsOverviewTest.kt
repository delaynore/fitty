package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AchievementsOverviewTest {
    private val zone = ZoneId.of("UTC")

    private fun epochAt(date: String, hour: Int = 12): Long =
        LocalDate.parse(date).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun benchExercise(
        id: Long,
        vararg sets: Pair<Double, Int>,
        catalogId: String? = "barbell-bench-press",
        variantId: String? = "barbell-bench-press:base",
    ) = WorkoutExercise(
        id = id,
        name = "Жим штанги лёжа",
        catalogExerciseId = catalogId,
        catalogVariantId = variantId,
        type = ExerciseType.WEIGHT_AND_REPS,
        sets = sets.mapIndexed { idx, (weight, reps) ->
            LoggedSet(
                position = idx + 1,
                result = SetResult.WeightAndReps(weight, reps),
                id = id * 100L + idx + 1,
            )
        },
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = "Жим штанги лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        ),
    )

    private fun session(
        id: Long,
        date: String,
        hour: Int = 12,
        exercises: List<WorkoutExercise>,
    ) = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = "Силовая",
            dayName = "День А",
            startedAtMillis = epochAt(date, hour) - 3_600_000L,
            finishedAtMillis = epochAt(date, hour),
        ),
        exercises = exercises,
    )

    @Test
    fun emptyHistoryReturnsEmptyOverview() {
        val overview = buildAchievementsOverview(
            completedSessions = emptyList(),
            oneRmFormula = OneRmFormula.EPLEY,
            today = LocalDate.parse("2026-03-18"),
            zoneId = zone,
        )

        assertFalse(overview.hasCompletedWorkouts)
        assertEquals(0, overview.recentPrCount)
        assertTrue(overview.feed.isEmpty())
        assertTrue(overview.sessionRecords.isEmpty())
        assertTrue(overview.weekRecords.isEmpty())
        assertTrue(overview.exerciseHighlights.isEmpty())
        assertEquals(3, overview.streaks.size)
        assertEquals(0, overview.primaryStreak.currentLengthWeeks)
        assertEquals(7, overview.globalMilestones.size)
        assertTrue(overview.achievedMilestones.isEmpty())
    }

    @Test
    fun singleWorkoutEstablishesBaselinesWithNoFeedItemsAndTracksRemainingStreakDays() {
        val first = session(
            id = 1L,
            date = "2026-03-16",
            exercises = listOf(benchExercise(10L, 60.0 to 10)),
        )

        val overview = buildAchievementsOverview(
            completedSessions = listOf(first),
            oneRmFormula = OneRmFormula.EPLEY,
            today = LocalDate.parse("2026-03-18"),
            zoneId = zone,
        )

        assertTrue(overview.hasCompletedWorkouts)
        assertEquals(0, overview.recentPrCount)
        assertTrue("First workout must not create feed PRs", overview.feed.isEmpty())
        assertEquals(1, overview.streaks.first { it.category == StreakCategory.ONE_DAY }.currentLengthWeeks)
        assertEquals(0, overview.streaks.first { it.category == StreakCategory.ONE_DAY }.remainingDaysInCurrentWeek)
        assertEquals(1, overview.streaks.first { it.category == StreakCategory.TWO_DAYS }.remainingDaysInCurrentWeek)
        assertEquals(2, overview.streaks.first { it.category == StreakCategory.THREE_DAYS }.remainingDaysInCurrentWeek)
        assertEquals(1, overview.exerciseHighlights.size)
        assertEquals(60.0, overview.exerciseHighlights.first().primaryValue, 1e-6)
        assertEquals(LocalDate.parse("2026-03-16"), overview.exerciseHighlights.first().primaryDate)
        assertTrue(overview.sessionRecords.isNotEmpty())
        assertTrue(overview.weekRecords.isNotEmpty())
        assertEquals(MilestoneMetric.EXTERNAL_TONNAGE_TONNES, overview.nextHighlightMilestone?.metric)
    }

    @Test
    fun feedOrdersNewestFirstThenByPriorityAndLinksWorkoutAndExerciseTargets() {
        val s1 = session(
            id = 1L,
            date = "2026-03-02",
            exercises = listOf(benchExercise(10L, 60.0 to 10)),
        )
        val s2 = session(
            id = 2L,
            date = "2026-03-09",
            exercises = listOf(benchExercise(20L, 70.0 to 10)),
        )
        val s3 = session(
            id = 3L,
            date = "2026-03-11",
            exercises = listOf(benchExercise(30L, 60.0 to 8, catalogId = null, variantId = null)),
        )
        val s4 = session(
            id = 4L,
            date = "2026-03-16",
            exercises = listOf(benchExercise(40L, 80.0 to 10, catalogId = null, variantId = null)),
        )

        val overview = buildAchievementsOverview(
            completedSessions = listOf(s1, s2, s3, s4),
            oneRmFormula = OneRmFormula.EPLEY,
            today = LocalDate.parse("2026-03-18"),
            zoneId = zone,
        )

        assertTrue(overview.recentPrCount > 0)
        assertTrue(overview.feed.isNotEmpty())
        val firstItem = overview.feed.first()
        assertEquals(LocalDate.parse("2026-03-16"), firstItem.date)
        // Verify feed is strictly sorted by timestamp descending, then priorityRank ascending.
        overview.feed.zipWithNext().forEach { (a, b) ->
            assertTrue(
                "Expected chronological desc then priority asc: $a vs $b",
                a.achievedAtMillis > b.achievedAtMillis ||
                    (a.achievedAtMillis == b.achievedAtMillis && a.priorityRank <= b.priorityRank),
            )
        }
        // Catalog-linked exercise PR navigates to ExerciseCardRoute.
        val linkedExerciseItem = overview.feed.first {
            it is AchievementFeedItem.ExerciseRecord && it.event.sessionId == 2L
        }
        assertEquals(
            AchievementFeedTarget.Exercise("barbell-bench-press"),
            linkedExerciseItem.target,
        )
        // Legacy unlinked exercise falls back to WorkoutDetailsRoute.
        val unlinkedExerciseItem = overview.feed.first {
            it is AchievementFeedItem.ExerciseRecord && it.event.sessionId == 4L
        }
        assertEquals(
            AchievementFeedTarget.Workout(4L),
            unlinkedExerciseItem.target,
        )
        // Session PR navigates to WorkoutDetailsRoute.
        val sessionItem = overview.feed.first { it is AchievementFeedItem.SessionRecord }
        assertEquals(AchievementFeedTarget.Workout(sessionItem.sessionId), sessionItem.target)
    }

    @Test
    fun deletingRecordWorkoutOrChangingFormulaRecalculatesOverviewImmediately() {
        val s1 = session(
            id = 1L,
            date = "2026-03-09",
            exercises = listOf(benchExercise(10L, 60.0 to 10)),
        )
        val s2 = session(
            id = 2L,
            date = "2026-03-16",
            exercises = listOf(benchExercise(20L, 100.0 to 8)),
        )

        val epley = buildAchievementsOverview(
            completedSessions = listOf(s1, s2),
            oneRmFormula = OneRmFormula.EPLEY,
            today = LocalDate.parse("2026-03-18"),
            zoneId = zone,
        )
        val brzycki = buildAchievementsOverview(
            completedSessions = listOf(s1, s2),
            oneRmFormula = OneRmFormula.BRZYCKI,
            today = LocalDate.parse("2026-03-18"),
            zoneId = zone,
        )
        val epleyOneRm = epley.exerciseHighlights.single().estimatedOneRmKg
        val brzyckiOneRm = brzycki.exerciseHighlights.single().estimatedOneRmKg
        assertNotNull(epleyOneRm)
        assertNotNull(brzyckiOneRm)
        assertTrue("Expected formula change to alter e1RM ($epleyOneRm vs $brzyckiOneRm)", epleyOneRm != brzyckiOneRm)

        val afterDelete = buildAchievementsOverview(
            completedSessions = listOf(s1),
            oneRmFormula = OneRmFormula.EPLEY,
            today = LocalDate.parse("2026-03-18"),
            zoneId = zone,
        )
        assertEquals(60.0, afterDelete.exerciseHighlights.single().primaryValue, 1e-6)
        assertTrue(afterDelete.feed.isEmpty())
        assertEquals(0, afterDelete.recentPrCount)
        assertNull(afterDelete.achievedMilestones.firstOrNull { it.metric == MilestoneMetric.EXTERNAL_TONNAGE_TONNES })
    }

    @Test
    fun recentPrCountReflectsLastSevenDaysRelativeToToday() {
        val s1 = session(id = 1L, date = "2026-03-01", exercises = listOf(benchExercise(10L, 60.0 to 10)))
        val s2 = session(id = 2L, date = "2026-03-05", exercises = listOf(benchExercise(20L, 70.0 to 10)))

        val soonAfter = buildAchievementsOverview(
            completedSessions = listOf(s1, s2),
            oneRmFormula = OneRmFormula.EPLEY,
            today = LocalDate.parse("2026-03-07"),
            zoneId = zone,
        )
        val later = buildAchievementsOverview(
            completedSessions = listOf(s1, s2),
            oneRmFormula = OneRmFormula.EPLEY,
            today = LocalDate.parse("2026-03-20"),
            zoneId = zone,
        )

        assertTrue(soonAfter.recentPrCount > 0)
        assertEquals(0, later.recentPrCount)
    }

    @Test
    fun achievedAnniversaryAppearsInFeedWithTopPriorityAndDisappearsWhenEarliestDeleted() {
        val first = session(
            id = 1L,
            date = "2024-03-10",
            hour = 12,
            exercises = listOf(benchExercise(10L, 60.0 to 10)),
        )
        // Same day as 1st anniversary (2025-03-10), at 00:00 UTC -> ties on achievedAtMillis!
        val anniversaryDayWorkout = session(
            id = 2L,
            date = "2025-03-10",
            hour = 0,
            exercises = listOf(benchExercise(20L, 80.0 to 10)),
        )
        val today = LocalDate.parse("2025-03-10")

        val withAnniversary = buildAchievementsOverview(
            completedSessions = listOf(first, anniversaryDayWorkout),
            oneRmFormula = OneRmFormula.EPLEY,
            today = today,
            zoneId = zone,
        )

        val anniversaryItems = withAnniversary.feed.filterIsInstance<AchievementFeedItem.Anniversary>()
        assertEquals(1, anniversaryItems.size)
        val anniversaryItem = anniversaryItems.single()
        assertEquals(1, anniversaryItem.anniversary.yearNumber)
        assertEquals(ACHIEVEMENT_PRIORITY_ANNIVERSARY, anniversaryItem.priorityRank)
        assertEquals(AchievementFeedTarget.Workout(1L), anniversaryItem.target)
        assertEquals(
            "Anniversary must sort before PRs at the same timestamp",
            anniversaryItem,
            withAnniversary.feed.first(),
        )
        // Must not inflate recentPrCount
        assertEquals(
            withAnniversary.feed.count {
                it is AchievementFeedItem.ExerciseRecord ||
                    it is AchievementFeedItem.SessionRecord ||
                    it is AchievementFeedItem.WeekRecord
            },
            withAnniversary.recentPrCount,
        )

        // Delete earliest workout -> tenure drops below 1 year -> anniversary disappears dynamically
        val afterDelete = buildAchievementsOverview(
            completedSessions = listOf(anniversaryDayWorkout),
            oneRmFormula = OneRmFormula.EPLEY,
            today = today,
            zoneId = zone,
        )
        assertTrue(afterDelete.feed.filterIsInstance<AchievementFeedItem.Anniversary>().isEmpty())
    }
}
