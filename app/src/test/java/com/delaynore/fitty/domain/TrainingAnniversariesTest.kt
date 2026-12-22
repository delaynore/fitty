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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingAnniversariesTest {
    private val utc: ZoneId = ZoneId.of("UTC")

    private fun epochAt(date: String, hour: Int = 12, zone: ZoneId = utc): Long =
        LocalDate.parse(date).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun benchExercise(
        id: Long,
        vararg sets: Pair<Double, Int>,
        method: WeightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        isPerSide: Boolean = false,
        catalogId: String? = "bench",
        variantId: String? = "bench:base",
    ) = WorkoutExercise(
        id = id,
        name = "Жим лёжа",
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
            exerciseName = "Жим лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = method,
            isPerSideSet = isPerSide,
        ),
    )

    private fun session(
        id: Long,
        date: String,
        hour: Int = 12,
        zone: ZoneId = utc,
        exercises: List<WorkoutExercise>,
    ) = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = "Силовая",
            dayName = "День А",
            startedAtMillis = epochAt(date, hour, zone) - 3_600_000L,
            finishedAtMillis = epochAt(date, hour, zone),
        ),
        exercises = exercises,
    )

    @Test
    fun emptyOrSubYearHistoryAndZeroSetSessionsProduceNoAnniversaries() {
        val empty = calculateTrainingAnniversaries(
            completedSessions = emptyList(),
            today = LocalDate.parse("2026-03-10"),
            zoneId = utc,
        )
        assertTrue(empty.isEmpty())

        val zeroSetOld = session(
            id = 1L,
            date = "2024-01-01",
            exercises = listOf(
                WorkoutExercise(
                    id = 10L,
                    name = "Жим лёжа",
                    catalogExerciseId = "bench",
                    catalogVariantId = "bench:base",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = emptyList(),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Жим лёжа",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                    ),
                ),
            ),
        )
        val recentValid = session(
            id = 2L,
            date = "2025-03-11",
            exercises = listOf(benchExercise(20L, 60.0 to 10)),
        )
        val beforeFirstYear = calculateTrainingAnniversaries(
            completedSessions = listOf(zeroSetOld, recentValid),
            today = LocalDate.parse("2026-03-10"),
            zoneId = utc,
        )
        assertTrue("Zero-set session must not anchor anniversary; 364 days is < 1 year", beforeFirstYear.isEmpty())
    }

    @Test
    fun leapDayStartMapsToFeb28InNonLeapYearsAndReturnsToFeb29InLeapYears() {
        val first = session(
            id = 1L,
            date = "2024-02-29",
            exercises = listOf(benchExercise(10L, 60.0 to 10)),
        )

        val dayBefore = calculateTrainingAnniversaries(
            completedSessions = listOf(first),
            today = LocalDate.parse("2025-02-27"),
            zoneId = utc,
        )
        assertTrue(dayBefore.isEmpty())

        val firstYear = calculateTrainingAnniversaries(
            completedSessions = listOf(first),
            today = LocalDate.parse("2025-02-28"),
            zoneId = utc,
        )
        assertEquals(1, firstYear.size)
        assertEquals(1, firstYear[0].yearNumber)
        assertEquals(LocalDate.parse("2025-02-28"), firstYear[0].date)
        assertEquals(LocalDate.parse("2024-02-29"), firstYear[0].periodStartDate)
        assertEquals(LocalDate.parse("2025-02-28"), firstYear[0].periodEndDate)

        val fourthYear = calculateTrainingAnniversaries(
            completedSessions = listOf(first),
            today = LocalDate.parse("2028-02-28"),
            zoneId = utc,
        )
        assertEquals(3, fourthYear.size)
        assertEquals(LocalDate.parse("2025-02-28"), fourthYear[0].date)
        assertEquals(LocalDate.parse("2026-02-28"), fourthYear[1].date)
        assertEquals(LocalDate.parse("2027-02-28"), fourthYear[2].date)

        val onLeapAnniversary = calculateTrainingAnniversaries(
            completedSessions = listOf(first),
            today = LocalDate.parse("2028-02-29"),
            zoneId = utc,
        )
        assertEquals(4, onLeapAnniversary.size)
        assertEquals(LocalDate.parse("2028-02-29"), onLeapAnniversary[3].date)
    }

    @Test
    fun respectsTimeZoneWhenDeterminingFirstWorkoutAndAnniversaryDate() {
        // 2024-03-10 23:00 UTC == 2024-03-11 02:00 UTC+3
        val first = session(
            id = 1L,
            date = "2024-03-10",
            hour = 23,
            zone = utc,
            exercises = listOf(benchExercise(10L, 60.0 to 10)),
        )
        val moscow = ZoneId.of("Europe/Moscow")

        val inUtc = calculateTrainingAnniversaries(
            completedSessions = listOf(first),
            today = LocalDate.parse("2025-03-10"),
            zoneId = utc,
        )
        val inMoscowBefore = calculateTrainingAnniversaries(
            completedSessions = listOf(first),
            today = LocalDate.parse("2025-03-10"),
            zoneId = moscow,
        )
        val inMoscowOnDay = calculateTrainingAnniversaries(
            completedSessions = listOf(first),
            today = LocalDate.parse("2025-03-11"),
            zoneId = moscow,
        )

        assertEquals(1, inUtc.size)
        assertEquals(LocalDate.parse("2025-03-10"), inUtc.single().date)
        assertTrue(inMoscowBefore.isEmpty())
        assertEquals(1, inMoscowOnDay.size)
        assertEquals(LocalDate.parse("2025-03-11"), inMoscowOnDay.single().date)
        assertEquals(
            LocalDate.parse("2025-03-11").atStartOfDay(moscow).toInstant().toEpochMilli(),
            inMoscowOnDay.single().achievedAtMillis,
        )
    }

    @Test
    fun computesWorkoutsExternalTonnageAndPersonalRecordsPerTrainingYear() {
        // Year 1: [2024-03-10, 2025-03-10)
        // s1 (baseline): 60x10 = 600 kg external tonnage, 0 PRs
        val s1 = session(
            id = 1L,
            date = "2024-03-10",
            exercises = listOf(benchExercise(10L, 60.0 to 10)),
        )
        // s2: dumbbell pair 15x10 (WEIGHT_PER_IMPLEMENT -> 15*2*10 = 300 kg) + assistance 20x10 (0 kg external tonnage)
        val s2 = session(
            id = 2L,
            date = "2024-06-01",
            exercises = listOf(
                benchExercise(
                    20L,
                    15.0 to 10,
                    method = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                    catalogId = "db-press",
                    variantId = "db-press:base",
                ),
                benchExercise(
                    21L,
                    20.0 to 10,
                    method = WeightRecordingMethod.ASSISTANCE,
                    catalogId = "assisted-dip",
                    variantId = "assisted-dip:base",
                ),
            ),
        )
        // s3: beats bench (80x10 = 800 kg) -> sets exercise, session, and week PRs!
        val s3 = session(
            id = 3L,
            date = "2024-12-15",
            exercises = listOf(benchExercise(30L, 80.0 to 10)),
        )
        // Year 2 boundary: 2025-03-10 belongs to Year 2, NOT Year 1
        val s4 = session(
            id = 4L,
            date = "2025-03-10",
            exercises = listOf(benchExercise(40L, 100.0 to 10)),
        )

        val history = listOf(s1, s2, s3, s4)

        val anniversaries = calculateTrainingAnniversaries(
            completedSessions = history,
            oneRmFormula = OneRmFormula.EPLEY,
            today = LocalDate.parse("2026-03-10"),
            zoneId = utc,
        )

        assertEquals(2, anniversaries.size)
        val year1 = anniversaries[0]
        assertEquals(1, year1.yearNumber)
        assertEquals(1L, year1.firstSessionId)
        assertEquals(3, year1.completedWorkoutsCount)
        assertEquals(1_700.0, year1.externalTonnageKg, 1e-6) // 600 + 300 + 0 + 800
        // s1: 0 (baseline); s2: 2 session + 2 week = 4; s3: 5 bench + 1 session + 1 week = 7
        assertEquals(11, year1.personalRecordCount)

        val year2 = anniversaries[1]
        assertEquals(2, year2.yearNumber)
        assertEquals(1, year2.completedWorkoutsCount)
        assertEquals(1_000.0, year2.externalTonnageKg, 1e-6)
        // s4: 5 bench + 1 session tonnage + 1 week tonnage = 7
        assertEquals(7, year2.personalRecordCount)
    }

    @Test
    fun deletingEarliestWorkoutRemovesAnniversaryDynamically() {
        val earliest = session(
            id = 1L,
            date = "2024-03-10",
            exercises = listOf(benchExercise(10L, 60.0 to 10)),
        )
        val later = session(
            id = 2L,
            date = "2025-01-15",
            exercises = listOf(benchExercise(20L, 70.0 to 10)),
        )
        val today = LocalDate.parse("2025-03-15")

        val before = calculateTrainingAnniversaries(listOf(earliest, later), today = today, zoneId = utc)
        assertEquals(1, before.size)

        val after = calculateTrainingAnniversaries(listOf(later), today = today, zoneId = utc)
        assertTrue(after.isEmpty())
    }

    @Test
    fun pendingAnniversaryRespectsCutoffAndShownYearsAndPicksLatest() {
        val first = session(id = 1L, date = "2023-03-10", exercises = listOf(benchExercise(10L, 60.0 to 10)))
        val second = session(id = 2L, date = "2024-03-12", exercises = listOf(benchExercise(20L, 70.0 to 10)))
        val history = listOf(first, second)

        val uninitialized = selectPendingTrainingAnniversary(
            completedSessions = history,
            markers = AchievementCelebrationMarkers(historyCutoffMillis = null),
            today = LocalDate.parse("2025-03-15"),
            zoneId = utc,
        )
        assertNull(uninitialized)

        // Cutoff after Year 1 (2024-03-10) but before Year 2 (2025-03-10)
        val markers = AchievementCelebrationMarkers(historyCutoffMillis = epochAt("2024-03-12"))
        val pending = selectPendingTrainingAnniversary(
            completedSessions = history,
            markers = markers,
            today = LocalDate.parse("2025-03-15"),
            zoneId = utc,
        )
        assertNotNull(pending)
        assertEquals(2, pending!!.yearNumber)

        val afterShown = selectPendingTrainingAnniversary(
            completedSessions = history,
            markers = markers.copy(shownAnniversaryKeys = setOf(anniversaryShownKey(2, LocalDate.parse("2025-03-10")))),
            today = LocalDate.parse("2025-03-15"),
            zoneId = utc,
        )
        assertNull(afterShown)

        // Multiple unshown eligible years pick the latest year
        val pickLatest = selectPendingTrainingAnniversary(
            completedSessions = listOf(first),
            markers = AchievementCelebrationMarkers(historyCutoffMillis = 0L),
            today = LocalDate.parse("2025-03-15"),
            zoneId = utc,
        )
        assertEquals(2, pickLatest?.yearNumber)
    }

    @Test
    fun initializeCutoffSuppressesAlreadyPastAnniversariesWithoutBlockingFutureOnes() {
        // First workout 2023-01-10, last workout 2023-06-01, first app update on 2025-03-15.
        // Years 1 (2024-01-10) and 2 (2025-01-10) already passed before update, even though
        // lastWorkout is older than 2024-01-10!
        val first = session(id = 1L, date = "2023-01-10", exercises = listOf(benchExercise(10L, 60.0 to 10)))
        val last = session(id = 2L, date = "2023-06-01", exercises = listOf(benchExercise(20L, 70.0 to 10)))
        val store = InMemoryAchievementCelebrationStore(
            initial = AchievementCelebrationMarkers(historyCutoffMillis = null),
        )

        initializeAchievementCelebrationCutoff(
            completedSessions = listOf(first, last),
            celebrationStore = store,
            today = LocalDate.parse("2025-03-15"),
            zoneId = utc,
        )

        assertTrue(store.markers.value.isCutoffInitialized)
        assertEquals(epochAt("2023-06-01"), store.markers.value.historyCutoffMillis)
        assertTrue(store.markers.value.isAnniversaryShown(1, LocalDate.parse("2024-01-10")))
        assertTrue(store.markers.value.isAnniversaryShown(2, LocalDate.parse("2025-01-10")))
        assertNull(
            selectPendingTrainingAnniversary(
                completedSessions = listOf(first, last),
                markers = store.markers.value,
                today = LocalDate.parse("2025-03-15"),
                zoneId = utc,
            ),
        )

        // When Year 3 arrives (2026-01-10), it triggers normally!
        val year3 = selectPendingTrainingAnniversary(
            completedSessions = listOf(first, last),
            markers = store.markers.value,
            today = LocalDate.parse("2026-01-10"),
            zoneId = utc,
        )
        assertNotNull(year3)
        assertEquals(3, year3!!.yearNumber)
    }

    @Test
    fun initializeCutoffOnExactFirstAnniversaryDayAllowsCelebratingTodayWhenNoPriorWorkoutToday() {
        val first = session(id = 1L, date = "2025-03-15", exercises = listOf(benchExercise(10L, 60.0 to 10)))
        val store = InMemoryAchievementCelebrationStore(
            initial = AchievementCelebrationMarkers(historyCutoffMillis = null),
        )

        initializeAchievementCelebrationCutoff(
            completedSessions = listOf(first),
            celebrationStore = store,
            today = LocalDate.parse("2026-03-15"),
            zoneId = utc,
        )

        val pending = selectPendingTrainingAnniversary(
            completedSessions = listOf(first),
            markers = store.markers.value,
            today = LocalDate.parse("2026-03-15"),
            zoneId = utc,
        )
        assertNotNull(pending)
        assertEquals(1, pending!!.yearNumber)
    }

    @Test
    fun deletingEarlyErroneousWorkoutDoesNotBlockFutureRealFirstAnniversary() {
        val erroneousEarly = session(id = 1L, date = "2024-01-10", exercises = listOf(benchExercise(10L, 60.0 to 10)))
        val realFirst = session(id = 2L, date = "2024-06-15", exercises = listOf(benchExercise(20L, 70.0 to 10)))
        val store = InMemoryAchievementCelebrationStore(
            initial = AchievementCelebrationMarkers(historyCutoffMillis = 0L),
        )

        // Year 1 for erroneous early workout (2025-01-10) is shown and marked.
        store.markAnniversaryShown(1, LocalDate.parse("2025-01-10"))

        // User deletes the erroneous early workout; realFirst becomes the first workout -> real Year 1 is 2025-06-15.
        val pendingRealYear1 = selectPendingTrainingAnniversary(
            completedSessions = listOf(realFirst),
            markers = store.markers.value,
            today = LocalDate.parse("2025-06-15"),
            zoneId = utc,
        )
        assertNotNull(pendingRealYear1)
        assertEquals(1, pendingRealYear1!!.yearNumber)
        assertEquals(LocalDate.parse("2025-06-15"), pendingRealYear1.date)
    }

    @Test
    fun anniversarySortsFirstOnItsDateInAchievementsFeedAboveSameDayWorkoutPr() {
        val first = session(id = 1L, date = "2024-03-10", exercises = listOf(benchExercise(10L, 60.0 to 10)))
        val sameDayPr = session(id = 2L, date = "2025-03-10", exercises = listOf(benchExercise(20L, 90.0 to 8)))

        val overview = buildAchievementsOverview(
            completedSessions = listOf(first, sameDayPr),
            today = LocalDate.parse("2025-03-10"),
            zoneId = utc,
        )

        val firstItem = overview.feed.first()
        assertTrue(firstItem is AchievementFeedItem.Anniversary)
        assertEquals(1, (firstItem as AchievementFeedItem.Anniversary).anniversary.yearNumber)
    }
}
