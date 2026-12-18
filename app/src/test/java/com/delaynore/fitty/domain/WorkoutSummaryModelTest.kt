package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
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
        assertEquals(SummaryPill("Впервые", SummaryPillKind.FIRST), bench.badge)
        assertEquals(SummaryWeightLabel("62,5", "кг", SummarySetTone.NEUTRAL), bench.weightLabel)
        assertEquals(listOf("10", "11", "10"), bench.setCapsules.map { it.text })
        assertTrue(bench.setCapsules.all { it.tone == SummarySetTone.NEUTRAL })
        assertNull(bench.previousLine)

        val pullUps = section.exercises[1]
        assertEquals("Всего: 35 повт.", pullUps.totalLine)
        assertEquals(SummaryPill("Впервые", SummaryPillKind.FIRST), pullUps.badge)
        assertNull(pullUps.weightLabel)
        assertEquals(listOf("12", "12", "11"), pullUps.setCapsules.map { it.text })

        val carry = section.exercises[2]
        assertEquals("Всего: 130 м", carry.totalLine)
        assertEquals(SummaryPill("Впервые", SummaryPillKind.FIRST), carry.badge)
        assertEquals(listOf("40 м", "45 м", "45 м"), carry.setCapsules.map { it.text })
        assertEquals(listOf("40", "45", "45"), carry.setCapsules.map { it.value })
        assertEquals(listOf("м", "м", "м"), carry.setCapsules.map { it.unit })

        val plank = section.exercises[3]
        assertEquals("Всего: 2:55", plank.totalLine)
        assertEquals(SummaryPill("Впервые", SummaryPillKind.FIRST), plank.badge)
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
        assertEquals(listOf("1,1", "1,1"), run.setCapsules.map { it.value })
        assertEquals(listOf("км", "км"), run.setCapsules.map { it.unit })
    }

    @Test
    fun formatsDurationEdgeCasesAndRegularLoadLabel() {
        assertNull(formatWorkoutDuration(null, 60_000L))
        assertNull(formatWorkoutDuration(10_000L, null))
        assertNull(formatWorkoutDuration(20_000L, 10_000L))
        assertNull(formatWorkoutDuration(1_000L, 0L))
        assertEquals("< 1 мин", formatWorkoutDuration(0L, 0L))
        assertEquals("< 1 мин", formatWorkoutDuration(0L, 45_000L))
        assertEquals("< 1 мин", formatWorkoutDuration(0L, 59_000L))
        assertEquals("1 мин", formatWorkoutDuration(0L, 60_000L))
        assertEquals("44 мин", formatWorkoutDuration(0L, 44 * 60_000L))
        assertEquals("1 ч", formatWorkoutDuration(0L, 60 * 60_000L))
        assertEquals("1 ч 15 мин", formatWorkoutDuration(0L, 75 * 60_000L))
        assertEquals("2 ч 5 мин", formatWorkoutDuration(0L, 125 * 60_000L))
        assertEquals("8 ч", formatWorkoutDuration(0L, 8 * 60 * 60_000L))
        assertNull(formatWorkoutDuration(0L, 8 * 60 * 60_000L + 1_000L))
        assertNull(formatWorkoutDuration(0L, (8 * 60 + 1) * 60_000L))
        assertNull(formatWorkoutDuration(0L, 12 * 60 * 60_000L))

        val overEightHours = buildWorkoutSummaryDisplay(
            WorkoutSession(
                summary = WorkoutSummary(
                    id = 99L,
                    programName = "Силовая",
                    dayName = "День А",
                    startedAtMillis = 0L,
                    finishedAtMillis = (8 * 60 + 1) * 60_000L,
                ),
                exercises = listOf(
                    WorkoutExercise(1L, "Отжимания", listOf(LoggedSet(1, SetResult.Reps(15))), type = ExerciseType.REPS),
                ),
            ),
        )
        assertNull(overEightHours.durationLabel)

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

    @Test
    fun comparesAllFourExerciseTypesGroupsProgressAndHighlightsCapsules() {
        val previous = WorkoutSession(
            summary = WorkoutSummary(
                id = 1L,
                programName = "Силовая",
                dayName = "День А",
                trainingDayId = 5L,
                finishedAtMillis = 10_000L,
                weekVariant = WeekVariant.HEAVY,
                isLightened = false,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 11L,
                    name = "Жим штанги лёжа",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(60.0, 12)),
                        LoggedSet(2, SetResult.WeightAndReps(60.0, 12)),
                        LoggedSet(3, SetResult.WeightAndReps(60.0, 12)),
                    ),
                ),
                WorkoutExercise(
                    id = 12L,
                    name = "Подтягивания",
                    type = ExerciseType.REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.Reps(11)),
                        LoggedSet(2, SetResult.Reps(10)),
                        LoggedSet(3, SetResult.Reps(11)),
                    ),
                ),
                WorkoutExercise(
                    id = 13L,
                    name = "Фермерская прогулка",
                    type = ExerciseType.DISTANCE,
                    sets = listOf(
                        LoggedSet(1, SetResult.Distance(40.0)),
                        LoggedSet(2, SetResult.Distance(40.0)),
                        LoggedSet(3, SetResult.Distance(40.0)),
                    ),
                ),
                WorkoutExercise(
                    id = 14L,
                    name = "Планка",
                    type = ExerciseType.DURATION,
                    sets = listOf(
                        LoggedSet(1, SetResult.Duration(55)),
                        LoggedSet(2, SetResult.Duration(55)),
                        LoggedSet(3, SetResult.Duration(50)),
                    ),
                ),
                WorkoutExercise(
                    id = 15L,
                    name = "Тяга штанги в наклоне",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(70.0, 7)),
                        LoggedSet(2, SetResult.WeightAndReps(70.0, 7)),
                        LoggedSet(3, SetResult.WeightAndReps(70.0, 6)),
                    ),
                ),
                WorkoutExercise(
                    id = 16L,
                    name = "Отжимания",
                    type = ExerciseType.REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.Reps(15)),
                        LoggedSet(2, SetResult.Reps(15)),
                    ),
                ),
            ),
        )

        val current = WorkoutSession(
            summary = WorkoutSummary(
                id = 2L,
                programName = "Силовая",
                dayName = "День А",
                trainingDayId = 5L,
                startedAtMillis = 20_000L,
                finishedAtMillis = 20_000L + 44 * 60_000L,
                weekVariant = WeekVariant.HEAVY,
                isLightened = false,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 21L,
                    name = "Жим штанги лёжа",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(62.5, 10)),
                        LoggedSet(2, SetResult.WeightAndReps(62.5, 12)),
                        LoggedSet(3, SetResult.WeightAndReps(62.5, 10)),
                    ),
                ),
                WorkoutExercise(
                    id = 22L,
                    name = "Подтягивания",
                    type = ExerciseType.REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.Reps(12)),
                        LoggedSet(2, SetResult.Reps(12)),
                        LoggedSet(3, SetResult.Reps(11)),
                    ),
                ),
                WorkoutExercise(
                    id = 23L,
                    name = "Фермерская прогулка",
                    type = ExerciseType.DISTANCE,
                    sets = listOf(
                        LoggedSet(1, SetResult.Distance(40.0)),
                        LoggedSet(2, SetResult.Distance(45.0)),
                        LoggedSet(3, SetResult.Distance(45.0)),
                    ),
                ),
                WorkoutExercise(
                    id = 24L,
                    name = "Планка",
                    type = ExerciseType.DURATION,
                    sets = listOf(
                        LoggedSet(1, SetResult.Duration(65)),
                        LoggedSet(2, SetResult.Duration(60)),
                        LoggedSet(3, SetResult.Duration(50)),
                    ),
                ),
                WorkoutExercise(
                    id = 25L,
                    name = "Тяга штанги в наклоне",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(70.0, 7)),
                        LoggedSet(2, SetResult.WeightAndReps(70.0, 6)),
                        LoggedSet(3, SetResult.WeightAndReps(70.0, 5)),
                    ),
                ),
                WorkoutExercise(
                    id = 26L,
                    name = "Отжимания",
                    type = ExerciseType.REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.Reps(15)),
                        LoggedSet(2, SetResult.Reps(15)),
                    ),
                ),
                WorkoutExercise(
                    id = 27L,
                    name = "Жим гантелей на наклонной скамье",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(20.0, 10)),
                        LoggedSet(2, SetResult.WeightAndReps(20.0, 10)),
                    ),
                ),
            ),
        )

        val display = buildWorkoutSummaryDisplay(current, previousComparable = previous)

        assertFalse(display.hero.isLightened)
        assertEquals("К прошлой тяжёлой тренировке · День А", display.hero.eyebrow)
        assertEquals("+3", display.hero.primaryMetricValue)
        assertEquals("повт.", display.hero.primaryMetricUnit)
        assertEquals("+2,5", display.hero.secondaryMetricValue)
        assertEquals("кг к весу", display.hero.secondaryMetricUnit)

        assertEquals(listOf("Есть прогресс", "Остальные упражнения"), display.sections.map { it.title })

        val progress = display.sections[0].exercises
        assertEquals(
            listOf("Жим штанги лёжа", "Подтягивания", "Фермерская прогулка", "Планка"),
            progress.map { it.name },
        )
        assertTrue(progress.all { it.isProgress })

        val bench = progress[0]
        assertEquals(SummaryPill("+2,5 кг", SummaryPillKind.UP), bench.badge)
        assertEquals(SummaryWeightLabel("62,5", "кг", SummarySetTone.GREW), bench.weightLabel)
        assertEquals(
            listOf(SummarySetTone.TONAL_UP, SummarySetTone.GREW, SummarySetTone.TONAL_UP),
            bench.setCapsules.map { it.tone },
        )
        assertEquals("Было: 60 кг · 12, 12, 12", bench.previousLine)

        val pullUps = progress[1]
        assertEquals("Всего: 35 повт.", pullUps.totalLine)
        assertEquals(SummaryPill("+3 повт.", SummaryPillKind.UP), pullUps.badge)
        assertEquals(
            listOf(SummarySetTone.GREW, SummarySetTone.GREW, SummarySetTone.TONAL_UP),
            pullUps.setCapsules.map { it.tone },
        )
        assertEquals("Было: 11, 10, 11 (32 повт.)", pullUps.previousLine)

        val carry = progress[2]
        assertEquals("Всего: 130 м", carry.totalLine)
        assertEquals(SummaryPill("+10 м", SummaryPillKind.UP), carry.badge)
        assertEquals(
            listOf(SummarySetTone.TONAL_UP, SummarySetTone.GREW, SummarySetTone.GREW),
            carry.setCapsules.map { it.tone },
        )
        assertEquals("Было: 40 м, 40 м, 40 м (120 м)", carry.previousLine)

        val plank = progress[3]
        assertEquals("Всего: 2:55", plank.totalLine)
        assertEquals(SummaryPill("+15 с", SummaryPillKind.UP), plank.badge)
        assertEquals(
            listOf(SummarySetTone.GREW, SummarySetTone.GREW, SummarySetTone.TONAL_UP),
            plank.setCapsules.map { it.tone },
        )
        assertEquals("Было: 0:55, 0:55, 0:50", plank.previousLine)

        val others = display.sections[1].exercises
        assertEquals(
            listOf("Тяга штанги в наклоне", "Отжимания", "Жим гантелей на наклонной скамье"),
            others.map { it.name },
        )
        assertTrue(others.none { it.isProgress })

        val row = others[0]
        assertEquals(SummaryPill("−2 повт.", SummaryPillKind.DOWN), row.badge)
        assertEquals(SummaryWeightLabel("70", "кг", SummarySetTone.NEUTRAL), row.weightLabel)
        assertEquals(
            listOf(SummarySetTone.NEUTRAL, SummarySetTone.DIPPED, SummarySetTone.DIPPED),
            row.setCapsules.map { it.tone },
        )
        assertEquals("Было: 70 кг · 7, 7, 6", row.previousLine)

        val pushUps = others[1]
        assertEquals(SummaryPill("=", SummaryPillKind.NEUTRAL), pushUps.badge)
        assertEquals(listOf(SummarySetTone.NEUTRAL, SummarySetTone.NEUTRAL), pushUps.setCapsules.map { it.tone })
        assertNull(pushUps.previousLine)

        val incline = others[2]
        assertEquals(SummaryPill("Впервые", SummaryPillKind.FIRST), incline.badge)
        assertEquals(listOf(SummarySetTone.NEUTRAL, SummarySetTone.NEUTRAL), incline.setCapsules.map { it.tone })
        assertNull(incline.previousLine)
    }

    @Test
    fun lightenedSessionIgnoresPreviousComparableSessionCompletely() {
        val previous = WorkoutSession(
            summary = WorkoutSummary(1L, "Силовая", "День А", finishedAtMillis = 10_000L, weekVariant = WeekVariant.HEAVY),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Приседания",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(100.0, 10)),
                        LoggedSet(2, SetResult.WeightAndReps(100.0, 10)),
                    ),
                ),
            ),
        )
        val lightened = WorkoutSession(
            summary = WorkoutSummary(
                id = 2L,
                programName = "Силовая",
                dayName = "День А",
                finishedAtMillis = 20_000L,
                weekVariant = WeekVariant.HEAVY,
                isLightened = true,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 2L,
                    name = "Приседания",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(80.0, 6)),
                    ),
                ),
            ),
        )

        val display = buildWorkoutSummaryDisplay(lightened, previousComparable = previous)

        assertTrue(display.hero.isLightened)
        assertEquals("Облегчённая тренировка · без сравнения с нормой", display.hero.eyebrow)
        val section = display.sections.single()
        assertEquals("Выполнено сегодня", section.title)
        val squat = section.exercises.single()
        assertFalse(squat.isProgress)
        assertEquals(SummaryPill("1 подх.", SummaryPillKind.NEUTRAL), squat.badge)
        assertEquals(listOf(SummarySetTone.NEUTRAL), squat.setCapsules.map { it.tone })
        assertNull(squat.previousLine)
    }

    @Test
    fun handlesLightAndRegularEyebrowsAddedSetsCatalogMatchAndNoGrowthFallback() {
        val previousLight = WorkoutSession(
            summary = WorkoutSummary(1L, "Силовая", "День Б", finishedAtMillis = 10_000L, weekVariant = WeekVariant.LIGHT),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Старое название",
                    catalogExerciseId = "ex-99",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(50.0, 8)),
                        LoggedSet(2, SetResult.WeightAndReps(50.0, 8)),
                    ),
                ),
            ),
        )
        val currentLight = WorkoutSession(
            summary = WorkoutSummary(2L, "Силовая", "День Б", finishedAtMillis = 20_000L, weekVariant = WeekVariant.LIGHT),
            exercises = listOf(
                WorkoutExercise(
                    id = 2L,
                    name = "Новое название",
                    catalogExerciseId = "ex-99",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(50.0, 8)),
                        LoggedSet(2, SetResult.WeightAndReps(50.0, 8)),
                        LoggedSet(3, SetResult.WeightAndReps(50.0, 8)),
                    ),
                ),
            ),
        )

        val lightDisplay = buildWorkoutSummaryDisplay(currentLight, previousComparable = previousLight)
        assertEquals("К прошлой лёгкой тренировке · День Б", lightDisplay.hero.eyebrow)
        assertEquals("+8", lightDisplay.hero.primaryMetricValue)
        assertEquals("повт.", lightDisplay.hero.primaryMetricUnit)
        assertEquals(listOf("Есть прогресс"), lightDisplay.sections.map { it.title })
        val addedSetCard = lightDisplay.sections.single().exercises.single()
        assertEquals(SummaryPill("+8 повт.", SummaryPillKind.UP), addedSetCard.badge)
        assertEquals(
            listOf(SummarySetTone.TONAL_UP, SummarySetTone.TONAL_UP, SummarySetTone.GREW),
            addedSetCard.setCapsules.map { it.tone },
        )

        val prevRegular = WorkoutSession(
            summary = WorkoutSummary(3L, "Силовая", "День В", finishedAtMillis = 10_000L, weekVariant = WeekVariant.REGULAR),
            exercises = listOf(
                WorkoutExercise(
                    id = 3L,
                    name = "Жим",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(60.0, 10))),
                ),
            ),
        )
        val currRegular = WorkoutSession(
            summary = WorkoutSummary(4L, "Силовая", "День В", finishedAtMillis = 20_000L, weekVariant = WeekVariant.REGULAR),
            exercises = listOf(
                WorkoutExercise(
                    id = 4L,
                    name = "Жим",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(57.5, 10))),
                ),
            ),
        )
        val regularDisplay = buildWorkoutSummaryDisplay(currRegular, previousComparable = prevRegular)
        assertEquals("К прошлой тренировке · День В", regularDisplay.hero.eyebrow)
        assertEquals("1", regularDisplay.hero.primaryMetricValue)
        assertEquals("подход выполнен", regularDisplay.hero.primaryMetricUnit)
        assertEquals(listOf("Выполнено сегодня"), regularDisplay.sections.map { it.title })
        val dippedWeightCard = regularDisplay.sections.single().exercises.single()
        assertEquals(SummaryPill("−2,5 кг", SummaryPillKind.DOWN), dippedWeightCard.badge)
        assertEquals(listOf(SummarySetTone.DIPPED), dippedWeightCard.setCapsules.map { it.tone })
    }

    @Test
    fun hidesExternalTonnageForAssistanceOnlyWorkoutAndDoublesPerSideTotals() {
        val assistanceSession = WorkoutSession(
            summary = WorkoutSummary(5L, "Силовая", "День А", finishedAtMillis = 30_000L),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Подтягивания в гравитроне",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(30.0, 10))),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Подтягивания",
                        weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
                    ),
                ),
            ),
        )
        val assistanceDisplay = buildWorkoutSummaryDisplay(assistanceSession)
        assertNull(assistanceDisplay.externalTonnageLabel)
        assertEquals("1", assistanceDisplay.hero.primaryMetricValue)

        val mixedPerSideSession = WorkoutSession(
            summary = WorkoutSummary(6L, "Силовая", "День Б", finishedAtMillis = 40_000L),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Жим гантелей",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(20.0, 10))),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Жим гантелей",
                        weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                    ),
                ),
                WorkoutExercise(
                    id = 2L,
                    name = "Выпады",
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(12))),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Выпады",
                        type = ExerciseType.REPS,
                        isPerSideSet = true,
                    ),
                ),
                WorkoutExercise(
                    id = 3L,
                    name = "Боковая планка",
                    type = ExerciseType.DURATION,
                    sets = listOf(LoggedSet(1, SetResult.Duration(30))),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Боковая планка",
                        type = ExerciseType.DURATION,
                        isPerSideSet = true,
                    ),
                ),
            ),
        )
        val mixedDisplay = buildWorkoutSummaryDisplay(mixedPerSideSession)
        assertEquals("400 кг", mixedDisplay.externalTonnageLabel)
        assertEquals("3", mixedDisplay.hero.primaryMetricValue)
        val cards = mixedDisplay.sections.single().exercises.associateBy { it.name }
        assertEquals("Всего: 24 повт.", cards.getValue("Выпады").totalLine)
        assertEquals("Всего: 1:00", cards.getValue("Боковая планка").totalLine)
    }

    @Test
    fun assistanceProgressEvaluatesLessAssistanceAtSameOrHigherRepsAsProgress() {
        val assistanceSnapshot = WorkoutExerciseSnapshot(
            exerciseName = "Подтягивания в гравитроне",
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
        )
        val prev = WorkoutSession(
            summary = WorkoutSummary(1L, "Силовая", "Спина", finishedAtMillis = 10_000L, weekVariant = WeekVariant.REGULAR),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Подтягивания в гравитроне",
                    catalogExerciseId = "pull-up",
                    catalogVariantId = "pull-up:gravitron",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(35.0, 10)),
                        LoggedSet(2, SetResult.WeightAndReps(35.0, 10)),
                    ),
                    snapshot = assistanceSnapshot,
                ),
            ),
        )
        val currLessAssistanceSameReps = WorkoutSession(
            summary = WorkoutSummary(2L, "Силовая", "Спина", finishedAtMillis = 20_000L, weekVariant = WeekVariant.REGULAR),
            exercises = listOf(
                WorkoutExercise(
                    id = 2L,
                    name = "Подтягивания в гравитроне",
                    catalogExerciseId = "pull-up",
                    catalogVariantId = "pull-up:gravitron",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(30.0, 10)),
                        LoggedSet(2, SetResult.WeightAndReps(30.0, 10)),
                    ),
                    snapshot = assistanceSnapshot,
                ),
            ),
        )

        val progressDisplay = buildWorkoutSummaryDisplay(currLessAssistanceSameReps, previousComparable = prev)
        assertEquals(listOf("Есть прогресс"), progressDisplay.sections.map { it.title })
        val progressCard = progressDisplay.sections.single().exercises.single()
        assertTrue(progressCard.isProgress)
        assertEquals(SummaryPill("−5 кг", SummaryPillKind.UP), progressCard.badge)
        assertEquals(SummarySetTone.GREW, progressCard.weightLabel?.tone)
        assertEquals(listOf(SummarySetTone.GREW, SummarySetTone.GREW), progressCard.setCapsules.map { it.tone })

        val currMoreAssistance = WorkoutSession(
            summary = WorkoutSummary(3L, "Силовая", "Спина", finishedAtMillis = 30_000L, weekVariant = WeekVariant.REGULAR),
            exercises = listOf(
                WorkoutExercise(
                    id = 3L,
                    name = "Подтягивания в гравитроне",
                    catalogExerciseId = "pull-up",
                    catalogVariantId = "pull-up:gravitron",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(40.0, 10)),
                        LoggedSet(2, SetResult.WeightAndReps(40.0, 10)),
                    ),
                    snapshot = assistanceSnapshot,
                ),
            ),
        )
        val regressDisplay = buildWorkoutSummaryDisplay(currMoreAssistance, previousComparable = prev)
        assertEquals(listOf("Выполнено сегодня"), regressDisplay.sections.map { it.title })
        val regressCard = regressDisplay.sections.single().exercises.single()
        assertFalse(regressCard.isProgress)
        assertEquals(SummaryPill("+5 кг", SummaryPillKind.DOWN), regressCard.badge)
        assertEquals(listOf(SummarySetTone.DIPPED, SummarySetTone.DIPPED), regressCard.setCapsules.map { it.tone })
    }
}
