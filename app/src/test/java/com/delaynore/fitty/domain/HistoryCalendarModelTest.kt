package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.WorkoutSummary
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryCalendarModelTest {
    private val utc = ZoneId.of("UTC")

    @Test
    fun groupsSessionsByCompletionDateInDeviceZoneIncludingMidnightCrossings() {
        val plusFour = ZoneId.of("UTC+04:00")
        // Started Dec 9 23:30 UTC+4, finished Dec 10 00:45 UTC+4 -> belongs to Dec 10
        val started = ZonedDateTime.of(2026, 12, 9, 23, 30, 0, 0, plusFour).toInstant().toEpochMilli()
        val finished = ZonedDateTime.of(2026, 12, 10, 0, 45, 0, 0, plusFour).toInstant().toEpochMilli()
        val workout = summary(id = 1L, startedAt = started, finishedAt = finished, tonnageKg = 1200.0)

        val monthState = buildHistoryCalendarMonth(
            history = listOf(workout),
            displayedMonth = YearMonth.of(2026, Month.DECEMBER),
            selectedDate = LocalDate.of(2026, 12, 10),
            today = LocalDate.of(2026, 12, 14),
            zoneId = plusFour,
        )

        val dec9 = monthState.cells.first { it.date == LocalDate.of(2026, 12, 9) }
        val dec10 = monthState.cells.first { it.date == LocalDate.of(2026, 12, 10) }
        assertNull(dec9.marker)
        assertEquals(1, dec10.marker?.workoutCount)
        assertEquals(listOf(workout), monthState.selectedDayWorkouts)
    }

    @Test
    fun resolvesCellTonePriorityAndExtraLightenedDot() {
        val baseTime = ZonedDateTime.of(2026, 12, 14, 10, 0, 0, 0, utc).toInstant().toEpochMilli()
        val heavy = summary(id = 1L, finishedAt = baseTime, weekVariant = WeekVariant.HEAVY, isLightened = false)
        val regular = summary(id = 2L, finishedAt = baseTime + 1, weekVariant = WeekVariant.REGULAR, isLightened = false)
        val light = summary(id = 3L, finishedAt = baseTime + 2, weekVariant = WeekVariant.LIGHT, isLightened = false)
        val standaloneLightened = summary(id = 4L, finishedAt = baseTime + 3, weekVariant = WeekVariant.REGULAR, isLightened = true)
        val heavyLightened = summary(id = 5L, finishedAt = baseTime + 4, weekVariant = WeekVariant.HEAVY, isLightened = true)
        val lightLightened = summary(id = 6L, finishedAt = baseTime + 5, weekVariant = WeekVariant.LIGHT, isLightened = true)

        // Heavy beats regular, light, and lightened; lightened triggers extra dot
        assertEquals(
            HistoryCalendarDayMarker(HistoryCalendarTone.HEAVY, showLightenedDot = true, workoutCount = 2),
            resolveHistoryCalendarDayMarker(listOf(heavy, standaloneLightened)),
        )
        // Regular beats light and lightened
        assertEquals(
            HistoryCalendarDayMarker(HistoryCalendarTone.REGULAR, showLightenedDot = false, workoutCount = 2),
            resolveHistoryCalendarDayMarker(listOf(light, regular)),
        )
        // Light beats standalone lightened, with extra lavender dot
        assertEquals(
            HistoryCalendarDayMarker(HistoryCalendarTone.LIGHT, showLightenedDot = true, workoutCount = 2),
            resolveHistoryCalendarDayMarker(listOf(standaloneLightened, light)),
        )
        // Standalone lightened alone has no extra dot (cell itself is lavender)
        assertEquals(
            HistoryCalendarDayMarker(HistoryCalendarTone.LIGHTENED, showLightenedDot = false, workoutCount = 1),
            resolveHistoryCalendarDayMarker(listOf(standaloneLightened)),
        )
        // Lightened heavy retains heavy color and adds extra lavender dot
        assertEquals(
            HistoryCalendarDayMarker(HistoryCalendarTone.HEAVY, showLightenedDot = true, workoutCount = 1),
            resolveHistoryCalendarDayMarker(listOf(heavyLightened)),
        )
        // Lightened planned light retains light color and adds extra lavender dot
        assertEquals(
            HistoryCalendarDayMarker(HistoryCalendarTone.LIGHT, showLightenedDot = true, workoutCount = 1),
            resolveHistoryCalendarDayMarker(listOf(lightLightened)),
        )
    }

    @Test
    fun calculatesMonthlyTotalsWithPerSessionDurationCapAndTonnageFormatting() {
        val dec14 = ZonedDateTime.of(2026, 12, 14, 18, 0, 0, 0, utc).toInstant().toEpochMilli()
        val dec10 = ZonedDateTime.of(2026, 12, 10, 18, 0, 0, 0, utc).toInstant().toEpochMilli()
        val dec05 = ZonedDateTime.of(2026, 12, 5, 18, 0, 0, 0, utc).toInstant().toEpochMilli()
        val dec01 = ZonedDateTime.of(2026, 12, 1, 18, 0, 0, 0, utc).toInstant().toEpochMilli()

        val workouts = listOf(
            // 50 min, 900 kg
            summary(id = 1L, startedAt = dec14 - 50 * 60_000L, finishedAt = dec14, tonnageKg = 900.0),
            // 45 min, 640 kg -> total 1540 kg -> 1,5 т
            summary(id = 2L, startedAt = dec10 - 45 * 60_000L, finishedAt = dec10, tonnageKg = 640.0),
            // > 8 hours (8h 1m) -> excluded from duration sum, still counted in sessions
            summary(id = 3L, startedAt = dec05 - (8 * 60 + 1) * 60_000L, finishedAt = dec05, tonnageKg = null),
            // negative duration -> excluded from duration sum
            summary(id = 4L, startedAt = dec01 + 60_000L, finishedAt = dec01, tonnageKg = null),
        )

        val monthState = buildHistoryCalendarMonth(
            history = workouts,
            displayedMonth = YearMonth.of(2026, Month.DECEMBER),
            selectedDate = LocalDate.of(2026, 12, 14),
            today = LocalDate.of(2026, 12, 14),
            zoneId = utc,
        )

        assertEquals(4, monthState.totals.workoutCount)
        assertEquals("1 ч 35 мин", monthState.totals.formattedDuration)
        assertEquals("1,5 т", monthState.totals.formattedTonnage)

        // Sub-1000 kg stays in kg; no weighted sets hides tonnage
        assertEquals("850 кг", formatHistoryMonthlyTonnage(850.0))
        assertEquals("1 т", formatHistoryMonthlyTonnage(1000.0))
        assertEquals("1,6 т", formatHistoryMonthlyTonnage(1550.0))
        assertNull(formatHistoryMonthlyTonnage(null))

        // Monthly duration formatting edge cases
        assertEquals("0 мин", formatHistoryMonthlyDuration(0L))
        assertEquals("< 1 мин", formatHistoryMonthlyDuration(30_000L))
        assertEquals("1 ч", formatHistoryMonthlyDuration(60 * 60_000L))
        assertEquals("8 ч", formatHistoryMonthlyDuration(8 * 60 * 60_000L))
    }

    @Test
    fun buildsFourFiveAndSixRowGridsAndAccessibleLabels() {
        // February 2021 started on Monday and had 28 days -> exactly 4 rows
        val feb2021 = buildHistoryCalendarMonth(
            history = emptyList(),
            displayedMonth = YearMonth.of(2021, Month.FEBRUARY),
            selectedDate = null,
            today = LocalDate.of(2021, 2, 14),
            zoneId = utc,
        )
        assertEquals(4, feb2021.rowCount)
        assertEquals(28, feb2021.cells.size)

        // November 2026 started on Sunday -> 6 rows (42 cells)
        val nov2026 = buildHistoryCalendarMonth(
            history = emptyList(),
            displayedMonth = YearMonth.of(2026, Month.NOVEMBER),
            selectedDate = null,
            today = LocalDate.of(2026, 12, 14),
            zoneId = utc,
        )
        assertEquals(6, nov2026.rowCount)
        assertEquals(42, nov2026.cells.size)
        assertEquals(6, nov2026.cells.take(6).count { it.date == null })
        assertEquals(LocalDate.of(2026, 11, 1), nov2026.cells[6].date)

        // Accessible labels on active & disabled today
        val dec14Ts = ZonedDateTime.of(2026, 12, 14, 18, 0, 0, 0, utc).toInstant().toEpochMilli()
        val dec2026 = buildHistoryCalendarMonth(
            history = listOf(
                summary(id = 1L, finishedAt = dec14Ts, weekVariant = WeekVariant.HEAVY),
                summary(id = 2L, finishedAt = dec14Ts - 3600_000L, weekVariant = WeekVariant.REGULAR, isLightened = true),
            ),
            displayedMonth = YearMonth.of(2026, Month.DECEMBER),
            selectedDate = LocalDate.of(2026, 12, 14),
            today = LocalDate.of(2026, 12, 14),
            zoneId = utc,
        )
        val dec14Cell = dec2026.cells.first { it.date == LocalDate.of(2026, 12, 14) }
        val dec13Cell = dec2026.cells.first { it.date == LocalDate.of(2026, 12, 13) }
        assertTrue(dec14Cell.isToday)
        assertTrue(dec14Cell.isSelected)
        assertEquals(
            "14 декабря, сегодня, выбрана, 2 тренировки, тяжёлая, есть облегчённая",
            dec14Cell.contentDescription,
        )
        assertEquals("13 декабря, нет тренировок", dec13Cell.contentDescription)
    }

    @Test
    fun reconcilesSelectionAfterDeletionAndRangeChange() {
        val today = LocalDate.of(2026, 12, 14)
        val dec14 = ZonedDateTime.of(2026, 12, 14, 18, 0, 0, 0, utc).toInstant().toEpochMilli()
        val dec10 = ZonedDateTime.of(2026, 12, 10, 18, 0, 0, 0, utc).toInstant().toEpochMilli()
        val aug18 = ZonedDateTime.of(2026, 8, 18, 18, 0, 0, 0, utc).toInstant().toEpochMilli()

        // 1. Selected date still has a workout -> keep selected date
        val kept = reconcileCalendarSelection(
            displayedMonth = YearMonth.of(2026, Month.DECEMBER),
            selectedDate = LocalDate.of(2026, 12, 10),
            history = listOf(summary(1L, finishedAt = dec14), summary(2L, finishedAt = dec10)),
            today = today,
            zoneId = utc,
        )
        assertEquals(YearMonth.of(2026, Month.DECEMBER) to LocalDate.of(2026, 12, 10), kept)

        // 2. Last workout on selected date deleted -> fall back to latest remaining date in month
        val fallback = reconcileCalendarSelection(
            displayedMonth = YearMonth.of(2026, Month.DECEMBER),
            selectedDate = LocalDate.of(2026, 12, 14),
            history = listOf(summary(2L, finishedAt = dec10)),
            today = today,
            zoneId = utc,
        )
        assertEquals(YearMonth.of(2026, Month.DECEMBER) to LocalDate.of(2026, 12, 10), fallback)

        // 3. Displayed month is now empty but still within range (Aug..Dec, viewing Oct) -> keep month, unselected
        val emptyInRange = reconcileCalendarSelection(
            displayedMonth = YearMonth.of(2026, Month.OCTOBER),
            selectedDate = LocalDate.of(2026, 10, 5),
            history = listOf(summary(1L, finishedAt = dec14), summary(3L, finishedAt = aug18)),
            today = today,
            zoneId = utc,
        )
        assertEquals(YearMonth.of(2026, Month.OCTOBER) to null, emptyInRange)

        // 4. Sole workout in earliest month (Aug) deleted while viewing Aug -> move to nearest available month (Dec)
        val clamped = reconcileCalendarSelection(
            displayedMonth = YearMonth.of(2026, Month.AUGUST),
            selectedDate = LocalDate.of(2026, 8, 18),
            history = listOf(summary(1L, finishedAt = dec14)),
            today = today,
            zoneId = utc,
        )
        assertEquals(YearMonth.of(2026, Month.DECEMBER) to LocalDate.of(2026, 12, 14), clamped)

        // 5. Entire history deleted -> current month, no selection
        val allDeleted = reconcileCalendarSelection(
            displayedMonth = YearMonth.of(2026, Month.NOVEMBER),
            selectedDate = LocalDate.of(2026, 11, 20),
            history = emptyList(),
            today = today,
            zoneId = utc,
        )
        assertEquals(YearMonth.of(2026, Month.DECEMBER) to null, allDeleted)
    }

    @Test
    fun formatsDayHeadingAndRussianWorkoutCounts() {
        assertEquals("14 декабря, пн", formatRussianDayHeading(LocalDate.of(2026, 12, 14)))
        assertEquals("1 ноября, вс", formatRussianDayHeading(LocalDate.of(2026, 11, 1)))
        assertEquals("1 тренировка", formatRussianWorkoutCount(1))
        assertEquals("2 тренировки", formatRussianWorkoutCount(2))
        assertEquals("5 тренировок", formatRussianWorkoutCount(5))
        assertEquals("11 тренировок", formatRussianWorkoutCount(11))
        assertEquals("21 тренировка", formatRussianWorkoutCount(21))
    }

    private fun summary(
        id: Long,
        finishedAt: Long,
        startedAt: Long = finishedAt - 30 * 60_000L,
        weekVariant: WeekVariant = WeekVariant.REGULAR,
        isLightened: Boolean = false,
        tonnageKg: Double? = null,
    ) = WorkoutSummary(
        id = id,
        programName = "Силовая",
        dayName = "День $id",
        finishedAtMillis = finishedAt,
        startedAtMillis = startedAt,
        weekVariant = weekVariant,
        isLightened = isLightened,
        tonnageKg = tonnageKg,
    )
}
