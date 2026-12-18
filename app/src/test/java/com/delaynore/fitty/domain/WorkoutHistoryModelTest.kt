package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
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

    @Test
    fun formatsGroupedNumbersWithSpaceSeparatorAndRussianDecimalComma() {
        assertEquals("0", formatHistoryGroupedNumber(0.0))
        assertEquals("60,5", formatHistoryGroupedNumber(60.5))
        assertEquals("1 937,5", formatHistoryGroupedNumber(1937.5))
        assertEquals("4 820", formatHistoryGroupedNumber(4820.0))
        assertEquals("1 234 567,25", formatHistoryGroupedNumber(1234567.25))
        assertEquals("2,2", formatHistoryGroupedNumber(2.2))
        assertEquals("130", formatHistoryGroupedNumber(130.0))
    }

    @Test
    fun formatsHistorySetResultsAcrossAllFourExerciseTypes() {
        assertEquals("60,5 кг × 8", formatHistorySetResult(SetResult.WeightAndReps(60.5, 8)))
        assertEquals("1 025 кг × 3", formatHistorySetResult(SetResult.WeightAndReps(1025.0, 3)))
        assertEquals("12 повт.", formatHistorySetResult(SetResult.Reps(12)))
        assertEquals("130 м", formatHistorySetResult(SetResult.Distance(130.0)))
        assertEquals("999,5 м", formatHistorySetResult(SetResult.Distance(999.5)))
        assertEquals("1 км", formatHistorySetResult(SetResult.Distance(1000.0)))
        assertEquals("2,2 км", formatHistorySetResult(SetResult.Distance(2200.0)))
        assertEquals("0:47", formatHistorySetResult(SetResult.Duration(47)))
        assertEquals("2:05", formatHistorySetResult(SetResult.Duration(125)))
    }

    @Test
    fun calculatesExerciseTotalsForAllFourExerciseTypes() {
        val weighted = WorkoutExercise(
            id = 1L,
            name = "Жим лёжа",
            sets = listOf(
                LoggedSet(1, SetResult.WeightAndReps(62.5, 10), id = 1L),
                LoggedSet(2, SetResult.WeightAndReps(62.5, 10), id = 2L),
                LoggedSet(3, SetResult.WeightAndReps(62.5, 11), id = 3L),
            ),
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        assertEquals("1 937,5 кг", formatHistoryExerciseTotal(weighted))

        val repsOnly = WorkoutExercise(
            id = 2L,
            name = "Подтягивания",
            sets = listOf(
                LoggedSet(1, SetResult.Reps(12), id = 4L),
                LoggedSet(2, SetResult.Reps(12), id = 5L),
                LoggedSet(3, SetResult.Reps(11), id = 6L),
            ),
            type = ExerciseType.REPS,
        )
        assertEquals("35 повт.", formatHistoryExerciseTotal(repsOnly))

        val shortDistance = WorkoutExercise(
            id = 3L,
            name = "Фермерская прогулка",
            sets = listOf(
                LoggedSet(1, SetResult.Distance(60.0), id = 7L),
                LoggedSet(2, SetResult.Distance(70.0), id = 8L),
            ),
            type = ExerciseType.DISTANCE,
        )
        assertEquals("130 м", formatHistoryExerciseTotal(shortDistance))

        val longDistance = WorkoutExercise(
            id = 4L,
            name = "Бег",
            sets = listOf(
                LoggedSet(1, SetResult.Distance(1200.0), id = 9L),
                LoggedSet(2, SetResult.Distance(1000.0), id = 10L),
            ),
            type = ExerciseType.DISTANCE,
        )
        assertEquals("2,2 км", formatHistoryExerciseTotal(longDistance))

        val duration = WorkoutExercise(
            id = 5L,
            name = "Планка",
            sets = listOf(
                LoggedSet(1, SetResult.Duration(65), id = 11L),
                LoggedSet(2, SetResult.Duration(60), id = 12L),
            ),
            type = ExerciseType.DURATION,
        )
        assertEquals("2:05", formatHistoryExerciseTotal(duration))
    }

    @Test
    fun calculatesWorkoutTonnageAndReturnsNullWithoutWeightedLoggedSets() {
        val repsOnly = WorkoutExercise(
            id = 1L,
            name = "Отжимания",
            sets = listOf(LoggedSet(1, SetResult.Reps(20), id = 1L)),
            type = ExerciseType.REPS,
        )
        val emptyWeighted = WorkoutExercise(
            id = 2L,
            name = "Жим лёжа",
            sets = emptyList(),
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        assertNull(calculateHistoryWorkoutTonnage(listOf(repsOnly, emptyWeighted)))

        val weightedA = WorkoutExercise(
            id = 3L,
            name = "Жим лёжа",
            sets = listOf(
                LoggedSet(1, SetResult.WeightAndReps(62.5, 10), id = 2L),
                LoggedSet(2, SetResult.WeightAndReps(62.5, 11), id = 3L),
            ),
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val weightedB = WorkoutExercise(
            id = 4L,
            name = "Приседания",
            sets = listOf(LoggedSet(1, SetResult.WeightAndReps(100.0, 5), id = 4L)),
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        assertEquals(1812.5, requireNotNull(calculateHistoryWorkoutTonnage(listOf(repsOnly, weightedA, weightedB))), 1e-6)
    }

    @Test
    fun formatsDetailsStampWithDateTimeAndDurationCap() {
        val utc = ZoneId.of("UTC")
        val finishedAt = ZonedDateTime.of(2026, 11, 26, 19, 42, 0, 0, utc).toInstant().toEpochMilli()

        val normal = formatHistoryDetailsStamp(finishedAt - 44 * 60_000L, finishedAt, utc)
        assertEquals(
            HistoryDetailsStamp(
                date = "26 ноября 2026",
                time = "19:42",
                duration = "44 мин",
            ),
            normal,
        )
        assertEquals("19:42 · 44 мин", normal?.timeAndDuration)

        val overEightHours = formatHistoryDetailsStamp(finishedAt - (8 * 60 + 1) * 60_000L, finishedAt, utc)
        assertEquals("26 ноября 2026", overEightHours?.date)
        assertEquals("19:42", overEightHours?.time)
        assertNull(overEightHours?.duration)
        assertEquals("19:42", overEightHours?.timeAndDuration)

        assertNull(formatHistoryDetailsStamp(finishedAt - 60_000L, null, utc))
    }

    @Test
    fun formatsPerSideAndAssistanceExerciseTotalsAndWorkoutTonnage() {
        val assistanceOnly = WorkoutExercise(
            id = 1L,
            name = "Гравитрон",
            type = ExerciseType.WEIGHT_AND_REPS,
            sets = listOf(LoggedSet(1, SetResult.WeightAndReps(30.0, 10))),
            snapshot = WorkoutExerciseSnapshot(
                exerciseName = "Гравитрон",
                weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
            ),
        )
        assertEquals("10 повт.", formatHistoryExerciseTotal(assistanceOnly))
        assertNull(calculateHistoryWorkoutTonnage(listOf(assistanceOnly)))

        val perSideDumbbellRow = WorkoutExercise(
            id = 2L,
            name = "Тяга гантели одной рукой",
            type = ExerciseType.WEIGHT_AND_REPS,
            sets = listOf(LoggedSet(1, SetResult.WeightAndReps(20.0, 10))),
            snapshot = WorkoutExerciseSnapshot(
                exerciseName = "Тяга гантели одной рукой",
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                isPerSideSet = true,
            ),
        )
        assertEquals("400 кг", formatHistoryExerciseTotal(perSideDumbbellRow))

        val perSidePlank = WorkoutExercise(
            id = 3L,
            name = "Боковая планка",
            type = ExerciseType.DURATION,
            sets = listOf(LoggedSet(1, SetResult.Duration(30))),
            snapshot = WorkoutExerciseSnapshot(
                exerciseName = "Боковая планка",
                type = ExerciseType.DURATION,
                isPerSideSet = true,
            ),
        )
        assertEquals("1:00", formatHistoryExerciseTotal(perSidePlank))

        val perSideLunges = WorkoutExercise(
            id = 4L,
            name = "Выпады",
            type = ExerciseType.REPS,
            sets = listOf(LoggedSet(1, SetResult.Reps(12))),
            snapshot = WorkoutExerciseSnapshot(
                exerciseName = "Выпады",
                type = ExerciseType.REPS,
                isPerSideSet = true,
            ),
        )
        assertEquals("24 повт.", formatHistoryExerciseTotal(perSideLunges))
        assertEquals(400.0, calculateHistoryWorkoutTonnage(listOf(assistanceOnly, perSideDumbbellRow))!!, 1e-6)
    }
}
