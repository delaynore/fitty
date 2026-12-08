package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutSummaryModelTest {

    @Test
    fun buildsNormalSessionSummaryAcrossAllFourExerciseTypes() {
        val session = WorkoutSession(
            summary = WorkoutSummary(
                id = 10L,
                programName = "Силовая",
                dayName = "День А",
                startedAtMillis = 1_000L,
                finishedAtMillis = 1_000L + 44 * 60_000L,
                weekVariant = WeekVariant.HEAVY,
                isLightened = false,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Жим штанги лёжа",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(62.5, 10)),
                        LoggedSet(2, SetResult.WeightAndReps(62.5, 11)),
                        LoggedSet(3, SetResult.WeightAndReps(62.5, 10)),
                    ),
                ),
                WorkoutExercise(
                    id = 2L,
                    name = "Подтягивания",
                    type = ExerciseType.REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.Reps(12)),
                        LoggedSet(2, SetResult.Reps(12)),
                        LoggedSet(3, SetResult.Reps(11)),
                    ),
                ),
                WorkoutExercise(
                    id = 3L,
                    name = "Фермерская прогулка",
                    type = ExerciseType.DISTANCE,
                    sets = listOf(
                        LoggedSet(1, SetResult.Distance(40.0)),
                        LoggedSet(2, SetResult.Distance(45.0)),
                        LoggedSet(3, SetResult.Distance(45.0)),
                    ),
                ),
                WorkoutExercise(
                    id = 4L,
                    name = "Планка",
                    type = ExerciseType.DURATION,
                    sets = listOf(
                        LoggedSet(1, SetResult.Duration(65)),
                        LoggedSet(2, SetResult.Duration(60)),
                        LoggedSet(3, SetResult.Duration(50)),
                    ),
                ),
                WorkoutExercise(
                    id = 5L,
                    name = "Пропущенное упражнение",
                    type = ExerciseType.REPS,
                    sets = emptyList(),
                ),
            ),
        )

        val display = buildWorkoutSummaryDisplay(session)

        assertEquals(10L, display.workoutId)
        assertEquals("День А", display.dayName)
        assertEquals("44 мин", display.durationLabel)
        assertEquals(WeekVariant.HEAVY, display.weekVariant)
        assertFalse(display.isLightened)
        assertEquals("Тяжёлая неделя", display.loadLabel)

        assertFalse(display.hero.isLightened)
        assertEquals("12", display.hero.primaryMetricValue)
        assertEquals("подходов выполнено", display.hero.primaryMetricUnit)
        assertEquals("4", display.hero.secondaryMetricValue)
        assertEquals("упражнения", display.hero.secondaryMetricUnit)
        assertNull(display.hero.note)

        assertEquals(1, display.sections.size)
        val section = display.sections.single()
        assertEquals("Выполнено сегодня", section.title)
        assertEquals(4, section.exercises.size)

        val bench = section.exercises[0]
        assertEquals("Жим штанги лёжа", bench.name)
        assertNull(bench.totalLine)
        assertEquals(SummaryPill("3 подх.", SummaryPillKind.NEUTRAL), bench.badge)
        assertEquals(SummaryWeightLabel("62,5 кг", SummarySetTone.NEUTRAL), bench.weightLabel)
        assertEquals(listOf("10", "11", "10"), bench.setCapsules.map { it.text })
        assertTrue(bench.setCapsules.all { it.tone == SummarySetTone.NEUTRAL })

        val pullUps = section.exercises[1]
        assertEquals("Всего: 35 повт.", pullUps.totalLine)
        assertNull(pullUps.weightLabel)
        assertEquals(listOf("12", "12", "11"), pullUps.setCapsules.map { it.text })

        val carry = section.exercises[2]
        assertEquals("Всего: 130 м", carry.totalLine)
        assertEquals(listOf("40 м", "45 м", "45 м"), carry.setCapsules.map { it.text })

        val plank = section.exercises[3]
        assertEquals("Всего: 2:55", plank.totalLine)
        assertEquals(listOf("1:05", "1:00", "0:50"), plank.setCapsules.map { it.text })
    }

    @Test
    fun buildsLightenedSessionHeroAndNeutralCards() {
        val session = WorkoutSession(
            summary = WorkoutSummary(
                id = 20L,
                programName = "Силовая",
                dayName = "День Б",
                startedAtMillis = 0L,
                finishedAtMillis = 25 * 60_000L,
                weekVariant = WeekVariant.HEAVY,
                isLightened = true,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Приседания",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(80.0, 8)),
                        LoggedSet(2, SetResult.WeightAndReps(80.0, 8)),
                    ),
                ),
            ),
        )

        val display = buildWorkoutSummaryDisplay(session)

        assertTrue(display.isLightened)
        assertEquals("Тяжёлая неделя · Облегчена", display.loadLabel)
        assertTrue(display.hero.isLightened)
        assertEquals("Облегчённая тренировка · без сравнения с нормой", display.hero.eyebrow)
        assertEquals("2", display.hero.primaryMetricValue)
        assertEquals("подхода выполнено", display.hero.primaryMetricUnit)
        assertNull(display.hero.secondaryMetricValue)
        assertEquals(
            "День засчитан в проход недели. Будущие подсказки веса остались прежними.",
            display.hero.note,
        )
        val section = display.sections.single()
        assertEquals("Выполнено сегодня", section.title)
        val squat = section.exercises.single()
        assertEquals(SummaryPill("2 подх.", SummaryPillKind.NEUTRAL), squat.badge)
        assertTrue(squat.setCapsules.all { it.tone == SummarySetTone.NEUTRAL })
        assertNull(squat.previousLine)
    }

    @Test
    fun formatsVaryingWeightsKilometersAndDurations() {
        val session = WorkoutSession(
            summary = WorkoutSummary(
                id = 30L,
                programName = "Силовая",
                dayName = "Бег",
                startedAtMillis = 10_000L,
                finishedAtMillis = 10_000L + 72 * 60_000L,
                weekVariant = WeekVariant.LIGHT,
                isLightened = false,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Жим",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(60.0, 10)),
                        LoggedSet(2, SetResult.WeightAndReps(65.0, 8)),
                    ),
                ),
                WorkoutExercise(
                    id = 2L,
                    name = "Бег",
                    type = ExerciseType.DISTANCE,
                    sets = listOf(
                        LoggedSet(1, SetResult.Distance(1100.0)),
                        LoggedSet(2, SetResult.Distance(1100.0)),
                    ),
                ),
            ),
        )

        val display = buildWorkoutSummaryDisplay(session)

        assertEquals("1 ч 12 мин", display.durationLabel)
        assertEquals("Лёгкая неделя", display.loadLabel)

        val bench = display.sections.single().exercises[0]
        assertNull(bench.weightLabel)
        assertEquals(listOf("60×10", "65×8"), bench.setCapsules.map { it.text })

        val run = display.sections.single().exercises[1]
        assertEquals("Всего: 2,2 км", run.totalLine)
        assertEquals(listOf("1,1 км", "1,1 км"), run.setCapsules.map { it.text })
    }

    @Test
    fun formatsDurationEdgeCasesAndRegularLoadLabel() {
        assertNull(formatWorkoutDuration(null, 60_000L))
        assertNull(formatWorkoutDuration(10_000L, null))
        assertNull(formatWorkoutDuration(20_000L, 10_000L))
        assertEquals("< 1 мин", formatWorkoutDuration(0L, 45_000L))
        assertEquals("1 мин", formatWorkoutDuration(0L, 60_000L))
        assertEquals("1 ч", formatWorkoutDuration(0L, 60 * 60_000L))
        assertEquals("2 ч 5 мин", formatWorkoutDuration(0L, 125 * 60_000L))

        val regular = buildWorkoutSummaryDisplay(
            WorkoutSession(
                summary = WorkoutSummary(1L, "Силовая", "День А", finishedAtMillis = 100L),
                exercises = listOf(
                    WorkoutExercise(1L, "Отжимания", listOf(LoggedSet(1, SetResult.Reps(15))), type = ExerciseType.REPS),
                ),
            ),
        )
        assertEquals("Обычный план", regular.loadLabel)
        assertEquals("1", regular.hero.primaryMetricValue)
        assertEquals("подход выполнен", regular.hero.primaryMetricUnit)
        assertEquals("1", regular.hero.secondaryMetricValue)
        assertEquals("упражнение", regular.hero.secondaryMetricUnit)
    }
}
