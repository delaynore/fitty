package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class TrainingAnniversariesTest {
    private val utc: ZoneId = ZoneId.of("UTC")
    private val moscow: ZoneId = ZoneId.of("Europe/Moscow")

    private fun millis(date: LocalDate, hour: Int = 12, minute: Int = 0, zone: ZoneId = utc): Long =
        ZonedDateTime.of(date.year, date.monthValue, date.dayOfMonth, hour, minute, 0, 0, zone)
            .toInstant()
            .toEpochMilli()

    private fun bench(id: Long, sets: List<Pair<Double, Int>>): WorkoutExercise = WorkoutExercise(
        id = id,
        name = "Жим штанги лёжа",
        catalogExerciseId = "barbell-bench-press",
        catalogVariantId = "barbell-bench-press:base",
        type = ExerciseType.WEIGHT_AND_REPS,
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = "Жим штанги лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        ),
        sets = sets.mapIndexed { index, (w, r) ->
            LoggedSet(
                position = index + 1,
                result = SetResult.WeightAndReps(w, r),
                id = id * 100 + index + 1,
            )
        },
    )

    private fun session(
        id: Long,
        finishedAtMillis: Long,
        exercises: List<WorkoutExercise>,
    ): WorkoutSession = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = "Силовая",
            dayName = "День $id",
            startedAtMillis = finishedAtMillis - 45 * 60_000L,
            finishedAtMillis = finishedAtMillis,
        ),
        exercises = exercises,
    )

    @Test
    fun emptyHistoryOrSessionsWithoutLoggedSetsProduceNoAnniversaries() {
        val emptySession = session(1L, millis(LocalDate.of(2024, 1, 10)), emptyList())
        val zeroSetExercise = WorkoutExercise(
            id = 10L,
            name = "Жим штанги лёжа",
            catalogExerciseId = "barbell-bench-press",
            catalogVariantId = "barbell-bench-press:base",
            type = ExerciseType.WEIGHT_AND_REPS,
            sets = emptyList(),
        )
        val noValidSets = session(2L, millis(LocalDate.of(2024, 1, 11)), listOf(zeroSetExercise))

        val result = calculateTrainingAnniversaries(
            completed = listOf(emptySession, noValidSets),
            today = LocalDate.of(2026, 1, 15),
            zoneId = utc,
        )

        assertTrue(result.isEmpty())
    }

    @Test
    fun computesOneYearAnniversaryWithWorkoutsTonnageAndPrCount() {
        val d1 = LocalDate.of(2025, 1, 10)
        val d2 = LocalDate.of(2025, 6, 15)
        val dAnniversary = LocalDate.of(2026, 1, 10)

        // s1: baseline (60x10 = 600 kg), no PRs
        val s1 = session(1L, millis(d1), listOf(bench(11L, listOf(60.0 to 10))))
        // s2: strictly beats s1 (80x10 = 800 kg)
        val s2 = session(2L, millis(d2), listOf(bench(21L, listOf(80.0 to 10))))
        // s3: on the anniversary date itself -> belongs to year 2, NOT year 1
        val s3 = session(3L, millis(dAnniversary), listOf(bench(31L, listOf(100.0 to 10))))

        val result = calculateTrainingAnniversaries(
            completed = listOf(s1, s2, s3),
            today = dAnniversary,
            zoneId = utc,
        )

        assertEquals(1, result.size)
        val year1 = result.single()
        assertEquals(1, year1.year)
        assertEquals(d1, year1.firstWorkoutDate)
        assertEquals(1L, year1.firstWorkoutSessionId)
        assertEquals(d1, year1.periodStartDate)
        assertEquals(dAnniversary.minusDays(1), year1.periodEndDate)
        assertEquals(dAnniversary, year1.anniversaryDate)
        assertEquals(2, year1.completedWorkoutsCount)
        assertEquals(1400.0, year1.externalTonnageKg, 1e-6)
        assertTrue("Expected PR count > 0 for year 1", year1.personalRecordCount > 0)

        // Day before anniversary -> not yet achieved
        val beforeResult = calculateTrainingAnniversaries(
            completed = listOf(s1, s2, s3),
            today = dAnniversary.minusDays(1),
            zoneId = utc,
        )
        assertTrue(beforeResult.isEmpty())
    }

    @Test
    fun leapYearFeb29FirstWorkoutUsesFeb28OnNonLeapYearAndFeb29OnLeapYear() {
        val feb29 = LocalDate.of(2024, 2, 29)
        val s1 = session(1L, millis(feb29), listOf(bench(11L, listOf(60.0 to 8))))

        val before2025 = calculateTrainingAnniversaries(listOf(s1), today = LocalDate.of(2025, 2, 27), zoneId = utc)
        assertTrue(before2025.isEmpty())

        val onFeb28 = calculateTrainingAnniversaries(listOf(s1), today = LocalDate.of(2025, 2, 28), zoneId = utc)
        assertEquals(1, onFeb28.size)
        assertEquals(LocalDate.of(2025, 2, 28), onFeb28[0].anniversaryDate)

        val onLeap2028 = calculateTrainingAnniversaries(listOf(s1), today = LocalDate.of(2028, 2, 29), zoneId = utc)
        assertEquals(4, onLeap2028.size)
        assertEquals(LocalDate.of(2028, 2, 29), onLeap2028[3].anniversaryDate)
    }

    @Test
    fun usesLocalTimezoneToDetermineFirstWorkoutDate() {
        // 2024-01-01 22:30 UTC is 2024-01-02 01:30 in Europe/Moscow (UTC+3)
        val utcInstant = Instant.parse("2024-01-01T22:30:00Z").toEpochMilli()
        val s1 = session(1L, utcInstant, listOf(bench(11L, listOf(60.0 to 8))))

        // In UTC, 2025-01-01 reaches year 1
        assertEquals(1, calculateTrainingAnniversaries(listOf(s1), today = LocalDate.of(2025, 1, 1), zoneId = utc).size)

        // In Moscow, first workout was Jan 2, so Jan 1 is NOT yet year 1, Jan 2 IS year 1
        assertTrue(calculateTrainingAnniversaries(listOf(s1), today = LocalDate.of(2025, 1, 1), zoneId = moscow).isEmpty())
        val moscowResult = calculateTrainingAnniversaries(listOf(s1), today = LocalDate.of(2025, 1, 2), zoneId = moscow)
        assertEquals(1, moscowResult.size)
        assertEquals(LocalDate.of(2024, 1, 2), moscowResult[0].firstWorkoutDate)
        assertEquals(LocalDate.of(2025, 1, 2), moscowResult[0].anniversaryDate)
    }

    @Test
    fun deletingEarliestWorkoutDynamicallyRemovesAnniversary() {
        val oldFirst = session(1L, millis(LocalDate.of(2024, 1, 10)), listOf(bench(11L, listOf(60.0 to 8))))
        val recent = session(2L, millis(LocalDate.of(2025, 8, 1)), listOf(bench(21L, listOf(70.0 to 8))))
        val today = LocalDate.of(2025, 10, 1)

        assertEquals(1, calculateTrainingAnniversaries(listOf(oldFirst, recent), today = today, zoneId = utc).size)
        assertTrue(calculateTrainingAnniversaries(listOf(recent), today = today, zoneId = utc).isEmpty())
    }

    @Test
    fun pendingSelectionRespectsCutoffAndShownYearsAndPicksLatest() {
        val first = session(1L, millis(LocalDate.of(2023, 1, 10)), listOf(bench(11L, listOf(60.0 to 8))))
        val second = session(2L, millis(LocalDate.of(2024, 6, 1)), listOf(bench(21L, listOf(70.0 to 8))))
        val today = LocalDate.of(2026, 2, 1)
        val all = calculateTrainingAnniversaries(listOf(first, second), today = today, zoneId = utc)
        assertEquals(listOf(1, 2, 3), all.map { it.year })

        // Cutoff on 2024-06-01 suppresses year 1 (2024-01-10), leaves years 2 and 3 eligible
        val cutoff = AchievementCutoff(finishedAtMillis = second.summary.finishedAtMillis!!, sessionId = 2L)
        val pending = selectPendingTrainingAnniversary(
            anniversaries = all,
            cutoff = cutoff,
            shownYears = emptySet(),
            zoneId = utc,
        )
        assertNotNull(pending)
        assertEquals(3, pending!!.anniversary.year)
        assertEquals(setOf(2, 3), pending.yearsToMarkShown)

        // Once year 3 is shown, nothing remains pending
        val afterShown = selectPendingTrainingAnniversary(
            anniversaries = all,
            cutoff = cutoff,
            shownYears = pending.yearsToMarkShown,
            zoneId = utc,
        )
        assertNull(afterShown)

        // Cutoff after all 3 anniversaries suppresses retrospective celebration completely
        val futureCutoff = AchievementCutoff(finishedAtMillis = millis(LocalDate.of(2026, 1, 15)), sessionId = 99L)
        assertNull(
            selectPendingTrainingAnniversary(
                anniversaries = all,
                cutoff = futureCutoff,
                shownYears = emptySet(),
                zoneId = utc,
            ),
        )
    }

    @Test
    fun upgradeInitializedAtDateSuppressesAnniversariesPassedBetweenLastWorkoutAndUpgrade() {
        val first = session(1L, millis(LocalDate.of(2024, 1, 10)), listOf(bench(11L, listOf(60.0 to 8))))
        val lastBeforeUpgrade = session(2L, millis(LocalDate.of(2024, 12, 1)), listOf(bench(21L, listOf(70.0 to 8))))
        val upgradeDate = LocalDate.of(2025, 2, 15)
        val all = calculateTrainingAnniversaries(listOf(first, lastBeforeUpgrade), today = upgradeDate, zoneId = utc)
        assertEquals(listOf(1), all.map { it.year })

        // Last workout was before year-1 anniversary (2025-01-10), but app upgraded AFTER it (2025-02-15).
        val cutoff = AchievementCutoff(
            finishedAtMillis = lastBeforeUpgrade.summary.finishedAtMillis!!,
            sessionId = 2L,
            initializedAtMillis = millis(upgradeDate),
        )
        assertNull(
            selectPendingTrainingAnniversary(
                anniversaries = all,
                cutoff = cutoff,
                shownYears = emptySet(),
                zoneId = utc,
            ),
        )
    }

    @Test
    fun formatsRussianAnniversaryTitleAndPluralization() {
        assertEquals("1 год тренировок", formatAnniversaryTitle(1))
        assertEquals("2 года тренировок", formatAnniversaryTitle(2))
        assertEquals("4 года тренировок", formatAnniversaryTitle(4))
        assertEquals("5 лет тренировок", formatAnniversaryTitle(5))
        assertEquals("11 лет тренировок", formatAnniversaryTitle(11))
        assertEquals("21 год тренировок", formatAnniversaryTitle(21))
    }
}
