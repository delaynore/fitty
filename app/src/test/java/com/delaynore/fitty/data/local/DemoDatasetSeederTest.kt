package com.delaynore.fitty.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.RoomWorkoutsRepository
import com.delaynore.fitty.domain.ExerciseRecordQuery
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.StreakCategory
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.buildAchievementsOverview
import com.delaynore.fitty.domain.calculateExercisePersonalRecords
import com.delaynore.fitty.domain.calendarWeekStart
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DemoDatasetSeederTest {
    private val zone = ZoneId.of("UTC")

    @Test
    fun seededDatasetShowcasesAchievementsWhilePreservingEmptyWeekAndMonthInvariants() = runBlocking {
        val today = LocalDate.of(2026, 12, 22)
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FittyDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            DemoDatasetSeeder.seed(db, today = today, zoneId = zone)
            val completed = RoomWorkoutsRepository(db).completedWorkouts.first()
            assertTrue("Expected seeded completed workouts", completed.isNotEmpty())

            // Empty calendar week 2 weeks ago must be preserved.
            val emptyWeekStart = calendarWeekStart(today).minusWeeks(2)
            val workoutsInEmptyWeek = completed.filter { session ->
                val date = Instant.ofEpochMilli(checkNotNull(session.summary.finishedAtMillis))
                    .atZone(zone).toLocalDate()
                calendarWeekStart(date) == emptyWeekStart
            }
            assertTrue("Expected empty week at $emptyWeekStart", workoutsInEmptyWeek.isEmpty())

            // Empty month 2 months ago must be preserved.
            val emptyMonth = YearMonth.from(today).minusMonths(2)
            val workoutsInEmptyMonth = completed.filter { session ->
                val date = Instant.ofEpochMilli(checkNotNull(session.summary.finishedAtMillis))
                    .atZone(zone).toLocalDate()
                YearMonth.from(date) == emptyMonth
            }
            assertTrue("Expected empty month at $emptyMonth", workoutsInEmptyMonth.isEmpty())

            // Achievements overview: active + longer best streak, achieved + upcoming milestones, populated feed & recent PRs.
            val overview = buildAchievementsOverview(
                completedSessions = completed,
                oneRmFormula = OneRmFormula.DEFAULT,
                today = today,
                zoneId = zone,
            )
            assertTrue(overview.hasCompletedWorkouts)
            assertTrue("Expected recent PRs in demo data", overview.recentPrCount > 0)
            assertTrue("Expected populated chronological feed", overview.feed.size >= 10)
            assertTrue("Expected achieved global milestones", overview.achievedMilestones.isNotEmpty())
            assertTrue("Expected upcoming milestones", overview.nearestMilestones.isNotEmpty())

            val oneDayStreak = overview.streaks.first { it.category == StreakCategory.ONE_DAY }
            assertEquals("Active 1-day streak spans prev week + current week", 2, oneDayStreak.currentLengthWeeks)
            assertTrue(
                "Expected historical best streak > active streak, got best=${oneDayStreak.bestLengthWeeks}",
                oneDayStreak.bestLengthWeeks > oneDayStreak.currentLengthWeeks,
            )

            // Bench press rep-max table covers multiple rep counts.
            val prHistory = calculateExercisePersonalRecords(completed, OneRmFormula.DEFAULT)
            val benchSummary = prHistory.variantSummary(
                ExerciseRecordQuery(
                    catalogExerciseId = "barbell-bench-press",
                    catalogVariantId = "barbell-bench-press:base",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                ),
            )
            val repCounts = benchSummary?.repMaxTable?.map { it.repetitions }.orEmpty()
            assertTrue(
                "Expected bench press rep-max table across >= 5 rep counts, got $repCounts",
                repCounts.size >= 5,
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun seededDatasetPreservesEmptyWeekOnFirstDayOfMonth() = runBlocking {
        val today = LocalDate.of(2026, 3, 1)
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FittyDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            DemoDatasetSeeder.seed(db, today = today, zoneId = zone)
            val completed = RoomWorkoutsRepository(db).completedWorkouts.first()
            val emptyWeekStart = calendarWeekStart(today).minusWeeks(2)
            val workoutsInEmptyWeek = completed.filter { session ->
                val date = Instant.ofEpochMilli(checkNotNull(session.summary.finishedAtMillis))
                    .atZone(zone).toLocalDate()
                calendarWeekStart(date) == emptyWeekStart
            }
            assertTrue("Expected empty week at $emptyWeekStart for $today", workoutsInEmptyWeek.isEmpty())

            val emptyMonth = YearMonth.from(today).minusMonths(2)
            val workoutsInEmptyMonth = completed.filter { session ->
                val date = Instant.ofEpochMilli(checkNotNull(session.summary.finishedAtMillis))
                    .atZone(zone).toLocalDate()
                YearMonth.from(date) == emptyMonth
            }
            assertTrue("Expected empty month at $emptyMonth for $today", workoutsInEmptyMonth.isEmpty())
        } finally {
            db.close()
        }
    }
}
