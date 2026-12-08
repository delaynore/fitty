package com.delaynore.fitty.domain

import java.time.Month
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutHistoryModelTest {

    @Test
    fun formatsAllRussianShortMonthsInUppercase() {
        val expected = mapOf(
            Month.JANUARY to "ЯНВ",
            Month.FEBRUARY to "ФЕВ",
            Month.MARCH to "МАР",
            Month.APRIL to "АПР",
            Month.MAY to "МАЙ",
            Month.JUNE to "ИЮН",
            Month.JULY to "ИЮЛ",
            Month.AUGUST to "АВГ",
            Month.SEPTEMBER to "СЕН",
            Month.OCTOBER to "ОКТ",
            Month.NOVEMBER to "НОЯ",
            Month.DECEMBER to "ДЕК",
        )
        expected.forEach { (month, label) ->
            assertEquals(label, formatHistoryShortMonth(month))
        }
    }

    @Test
    fun formatsCalendarStampWithDateTimeAndDurationRules() {
        val utc = ZoneId.of("UTC")
        val finishedAt = ZonedDateTime.of(2026, 11, 26, 19, 42, 0, 0, utc).toInstant().toEpochMilli()
        val startedAt = finishedAt - 44 * 60_000L

        val stamp = formatHistoryCalendarStamp(startedAt, finishedAt, utc)
        assertEquals(
            HistoryCalendarStamp(
                dayOfMonth = "26",
                shortMonth = "НОЯ",
                completionTime = "19:42",
                duration = "44 мин",
            ),
            stamp,
        )

        val earlyMorning = ZonedDateTime.of(2026, 3, 5, 8, 5, 0, 0, utc).toInstant().toEpochMilli()
        assertEquals(
            HistoryCalendarStamp(
                dayOfMonth = "5",
                shortMonth = "МАР",
                completionTime = "08:05",
                duration = "< 1 мин",
            ),
            formatHistoryCalendarStamp(earlyMorning - 30_000L, earlyMorning, utc),
        )

        val exactEightHours = formatHistoryCalendarStamp(finishedAt - 8 * 60 * 60_000L, finishedAt, utc)
        assertEquals("8 ч", exactEightHours?.duration)

        val overEightHours = formatHistoryCalendarStamp(finishedAt - (8 * 60 + 1) * 60_000L, finishedAt, utc)
        assertEquals("26", overEightHours?.dayOfMonth)
        assertEquals("НОЯ", overEightHours?.shortMonth)
        assertEquals("19:42", overEightHours?.completionTime)
        assertNull(overEightHours?.duration)

        val negativeElapsed = formatHistoryCalendarStamp(finishedAt + 1_000L, finishedAt, utc)
        assertEquals("26", negativeElapsed?.dayOfMonth)
        assertEquals("19:42", negativeElapsed?.completionTime)
        assertNull(negativeElapsed?.duration)

        assertNull(formatHistoryCalendarStamp(startedAt, null, utc))
    }

    @Test
    fun resolvesLoadBadgeLabelAndRibbonAcrossAllSixCombinations() {
        assertNull(formatHistoryLoadBadgeLabel(WeekVariant.REGULAR, isLightened = false))
        assertEquals("Тяжёлая", formatHistoryLoadBadgeLabel(WeekVariant.HEAVY, isLightened = false))
        assertEquals("Лёгкая", formatHistoryLoadBadgeLabel(WeekVariant.LIGHT, isLightened = false))
        assertEquals("Облегчена", formatHistoryLoadBadgeLabel(WeekVariant.REGULAR, isLightened = true))
        assertEquals("Тяжёлая · Облегчена", formatHistoryLoadBadgeLabel(WeekVariant.HEAVY, isLightened = true))
        assertEquals("Лёгкая · Облегчена", formatHistoryLoadBadgeLabel(WeekVariant.LIGHT, isLightened = true))

        assertEquals(HistoryLoadRibbon.NONE, resolveHistoryLoadRibbon(WeekVariant.REGULAR, isLightened = false))
        assertEquals(HistoryLoadRibbon.HEAVY, resolveHistoryLoadRibbon(WeekVariant.HEAVY, isLightened = false))
        assertEquals(HistoryLoadRibbon.LIGHT, resolveHistoryLoadRibbon(WeekVariant.LIGHT, isLightened = false))
        assertEquals(HistoryLoadRibbon.LIGHTENED, resolveHistoryLoadRibbon(WeekVariant.REGULAR, isLightened = true))
        assertEquals(HistoryLoadRibbon.HEAVY_LIGHTENED, resolveHistoryLoadRibbon(WeekVariant.HEAVY, isLightened = true))
        assertEquals(HistoryLoadRibbon.LIGHT_LIGHTENED, resolveHistoryLoadRibbon(WeekVariant.LIGHT, isLightened = true))
    }
}
