package com.delaynore.fitty

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.SummaryAchievementCard
import com.delaynore.fitty.domain.SummaryAchievementDetail
import com.delaynore.fitty.domain.SummaryCelebrationKind
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WorkoutSummaryAchievements
import com.delaynore.fitty.domain.buildWorkoutSummaryDisplay
import com.delaynore.fitty.ui.theme.FittyTheme
import com.delaynore.fitty.ui.workout.WorkoutSummaryContent
import com.delaynore.fitty.ui.workout.WorkoutSummaryUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = WorkoutSummaryTestApplication::class)
class WorkoutSummaryNavigationTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val application get() = ApplicationProvider.getApplicationContext<FittyApplication>()

    @After
    fun cleanUp() {
        application.deleteDatabase()
    }

    @Test
    fun finishOpensSummaryWithoutTabBarOrBackArrowAndDoneReturnsToHome() {
        seedActiveWorkoutWithSet()

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.awaitText("Продолжить тренировку")
            compose.onNodeWithText("Продолжить тренировку").performClick()
            compose.awaitNode(hasTestTag("workout-finish-button"))

            compose.onNodeWithTag("workout-finish-button").performSemanticsAction(SemanticsActions.OnLongClick)

            compose.awaitText("Тренировка завершена")
            compose.onNodeWithTag("workout-summary-screen").assertIsDisplayed()
            compose.onNodeWithTag("summary-day-name").assertIsDisplayed()
            compose.onNodeWithTag("summary-load-label").assertIsDisplayed()
            compose.onNodeWithTag("summary-hero-card").assertIsDisplayed()
            compose.onNodeWithTag("bottom-nav-bar").assertDoesNotExist()
            compose.onNodeWithContentDescription("Назад").assertDoesNotExist()
            compose.onNodeWithContentDescription("История").assertDoesNotExist()

            compose.onNodeWithTag("summary-done-button").performClick()

            compose.awaitNode(hasTestTag("bottom-nav-bar"))
            compose.onNodeWithTag("workout-summary-screen").assertDoesNotExist()
            compose.awaitText("Силовая")
        }
    }

    @Test
    fun systemBackOnSummaryReturnsToHomeWithCompletedWorkoutRemovedFromStack() {
        seedActiveWorkoutWithSet()

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.awaitText("Продолжить тренировку")
            compose.onNodeWithText("Продолжить тренировку").performClick()
            compose.awaitNode(hasTestTag("workout-finish-button"))

            compose.onNodeWithTag("workout-finish-button").performSemanticsAction(SemanticsActions.OnLongClick)
            compose.awaitText("Тренировка завершена")

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

            compose.awaitNode(hasTestTag("bottom-nav-bar"))
            compose.onNodeWithTag("workout-summary-screen").assertDoesNotExist()
            compose.onNodeWithTag("workout-finish-button").assertDoesNotExist()
            compose.awaitText("Силовая")
        }
    }

    private fun seedActiveWorkoutWithSet() = runBlocking {
        val container = application.appContainer(null)
        container.programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "Силовая",
                days = listOf(
                    TrainingDay(
                        id = 0,
                        name = "День А",
                        exercises = listOf(TrainingExercise(0, "Жим штанги лёжа", null, null)),
                    ),
                ),
            ),
        )
        val dayId = requireNotNull(container.programs.homeProgram.first()).days.single().id
        val workoutId = requireNotNull(container.workouts.startWorkout(dayId))
        val exercise = requireNotNull(container.workouts.observeWorkout(workoutId).first()).exercises.single()
        assertTrue(container.workouts.logSet(workoutId, exercise, LoggedSet(1, SetResult.WeightAndReps(60.5, 8))))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkoutSummaryScreenUiTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun rendersLightenedSessionHeroAndNeutralExerciseCards() {
        val session = WorkoutSession(
            summary = WorkoutSummary(
                id = 1L,
                programName = "Силовая",
                dayName = "День Б",
                startedAtMillis = 0L,
                finishedAtMillis = 32 * 60_000L,
                weekVariant = WeekVariant.HEAVY,
                isLightened = true,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 10L,
                    name = "Жим штанги лёжа",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(60.0, 10)),
                        LoggedSet(2, SetResult.WeightAndReps(60.0, 10)),
                    ),
                ),
            ),
        )
        val state = WorkoutSummaryUiState(
            workoutId = 1L,
            loaded = true,
            summary = buildWorkoutSummaryDisplay(session),
        )

        rule.setContent {
            FittyTheme {
                WorkoutSummaryContent(state = state, onDone = {})
            }
        }

        rule.onNodeWithText("Тренировка завершена").assertIsDisplayed()
        rule.onNodeWithText("32 мин").assertIsDisplayed()
        rule.onNodeWithText("День Б").assertIsDisplayed()
        rule.onNodeWithText("Тяжёлая неделя · Облегчена").assertIsDisplayed()
        rule.onNodeWithContentDescription("Тяжёлая неделя").assertIsDisplayed()
        rule.onNodeWithContentDescription("Разовое облегчение").assertIsDisplayed()
        rule.onNodeWithText("Облегчённая тренировка · без сравнения с нормой").assertIsDisplayed()
        rule.onNodeWithText("День засчитан в проход недели. Будущие подсказки веса остались прежними.").assertIsDisplayed()
        rule.onNodeWithTag("summary-list").performScrollToNode(hasTestTag("summary-exercise-card-10"))
        rule.onNodeWithText("Выполнено сегодня").assertIsDisplayed()
        rule.onNodeWithText("2 подх.").assertIsDisplayed()
        rule.onNodeWithText("60 кг").assertIsDisplayed()
        rule.onNodeWithText("Готово").assertIsDisplayed()
    }

    @Test
    fun rendersAllFourExerciseTypesWithTotalsAndFormattedSets() {
        val session = WorkoutSession(
            summary = WorkoutSummary(
                id = 2L,
                programName = "Силовая",
                dayName = "Полный день",
                startedAtMillis = 0L,
                finishedAtMillis = 44 * 60_000L,
                weekVariant = WeekVariant.REGULAR,
                isLightened = false,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Жим штанги лёжа",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(62.5, 10))),
                ),
                WorkoutExercise(
                    id = 2L,
                    name = "Подтягивания",
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(12)), LoggedSet(2, SetResult.Reps(11))),
                ),
                WorkoutExercise(
                    id = 3L,
                    name = "Фермерская прогулка",
                    type = ExerciseType.DISTANCE,
                    sets = listOf(LoggedSet(1, SetResult.Distance(40.0)), LoggedSet(2, SetResult.Distance(45.0))),
                ),
                WorkoutExercise(
                    id = 4L,
                    name = "Планка",
                    type = ExerciseType.DURATION,
                    sets = listOf(LoggedSet(1, SetResult.Duration(65)), LoggedSet(2, SetResult.Duration(50))),
                ),
            ),
        )
        val state = WorkoutSummaryUiState(
            workoutId = 2L,
            loaded = true,
            summary = buildWorkoutSummaryDisplay(session),
        )

        rule.setContent {
            FittyTheme {
                WorkoutSummaryContent(state = state, onDone = {})
            }
        }

        rule.onNodeWithText("44 мин").assertIsDisplayed()
        rule.onNodeWithText("Обычный план").assertIsDisplayed()
        rule.onNodeWithTag("summary-list").performScrollToNode(hasTestTag("summary-exercise-card-1"))
        rule.onNodeWithText("Жим штанги лёжа").assertIsDisplayed()
        rule.onNodeWithText("62,5 кг").assertIsDisplayed()
        rule.onNodeWithTag("summary-list").performScrollToNode(hasTestTag("summary-exercise-card-2"))
        rule.onNodeWithText("Подтягивания").assertIsDisplayed()
        rule.onNodeWithText("Всего: 23 повт.").assertIsDisplayed()
        rule.onNodeWithTag("summary-list").performScrollToNode(hasTestTag("summary-exercise-card-3"))
        rule.onNodeWithText("Всего: 85 м").assertIsDisplayed()
        rule.onNodeWithTag("summary-list").performScrollToNode(hasTestTag("summary-exercise-card-4"))
        rule.onNodeWithText("Всего: 1:55").assertIsDisplayed()
    }

    @Test
    fun rendersComparisonHeroProgressSectionsDeltaPillsAndPreviousLines() {
        val previous = WorkoutSession(
            summary = WorkoutSummary(
                id = 1L,
                programName = "Силовая",
                dayName = "День А",
                finishedAtMillis = 10_000L,
                weekVariant = WeekVariant.HEAVY,
                isLightened = false,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 101L,
                    name = "Жим штанги лёжа",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(60.0, 12)),
                        LoggedSet(2, SetResult.WeightAndReps(60.0, 12)),
                    ),
                ),
                WorkoutExercise(
                    id = 102L,
                    name = "Подтягивания",
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(10)), LoggedSet(2, SetResult.Reps(10))),
                ),
                WorkoutExercise(
                    id = 103L,
                    name = "Фермерская прогулка",
                    type = ExerciseType.DISTANCE,
                    sets = listOf(LoggedSet(1, SetResult.Distance(40.0)), LoggedSet(2, SetResult.Distance(40.0))),
                ),
                WorkoutExercise(
                    id = 104L,
                    name = "Планка",
                    type = ExerciseType.DURATION,
                    sets = listOf(LoggedSet(1, SetResult.Duration(50)), LoggedSet(2, SetResult.Duration(50))),
                ),
                WorkoutExercise(
                    id = 105L,
                    name = "Тяга штанги в наклоне",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(70.0, 8)), LoggedSet(2, SetResult.WeightAndReps(70.0, 8))),
                ),
                WorkoutExercise(
                    id = 106L,
                    name = "Отжимания",
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(15))),
                ),
            ),
        )
        val current = WorkoutSession(
            summary = WorkoutSummary(
                id = 2L,
                programName = "Силовая",
                dayName = "День А",
                startedAtMillis = 20_000L,
                finishedAtMillis = 20_000L + 44 * 60_000L,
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
                        LoggedSet(2, SetResult.WeightAndReps(62.5, 12)),
                    ),
                ),
                WorkoutExercise(
                    id = 2L,
                    name = "Подтягивания",
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(12)), LoggedSet(2, SetResult.Reps(12))),
                ),
                WorkoutExercise(
                    id = 3L,
                    name = "Фермерская прогулка",
                    type = ExerciseType.DISTANCE,
                    sets = listOf(LoggedSet(1, SetResult.Distance(45.0)), LoggedSet(2, SetResult.Distance(45.0))),
                ),
                WorkoutExercise(
                    id = 4L,
                    name = "Планка",
                    type = ExerciseType.DURATION,
                    sets = listOf(LoggedSet(1, SetResult.Duration(65)), LoggedSet(2, SetResult.Duration(50))),
                ),
                WorkoutExercise(
                    id = 5L,
                    name = "Тяга штанги в наклоне",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(70.0, 8)), LoggedSet(2, SetResult.WeightAndReps(70.0, 6))),
                ),
                WorkoutExercise(
                    id = 6L,
                    name = "Отжимания",
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(15))),
                ),
                WorkoutExercise(
                    id = 7L,
                    name = "Жим гантелей",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(20.0, 10))),
                ),
            ),
        )
        val state = WorkoutSummaryUiState(
            workoutId = 2L,
            loaded = true,
            summary = buildWorkoutSummaryDisplay(current, previousComparable = previous),
        )

        rule.setContent {
            FittyTheme {
                WorkoutSummaryContent(state = state, onDone = {})
            }
        }

        rule.onNodeWithText("К прошлой тяжёлой тренировке · День А").assertIsDisplayed()
        rule.onNodeWithText("+4").assertIsDisplayed()
        rule.onNodeWithText("+2,5").assertIsDisplayed()
        rule.onNodeWithText("Есть прогресс").assertIsDisplayed()

        rule.onNodeWithTag("summary-list").performScrollToNode(hasTestTag("summary-exercise-card-1"))
        rule.onNodeWithText("+2,5 кг").assertIsDisplayed()
        rule.onNodeWithText("Было: 60 кг · 12, 12").assertIsDisplayed()

        rule.onNodeWithTag("summary-list").performScrollToNode(hasTestTag("summary-exercise-card-2"))
        rule.onNodeWithText("+4 повт.").assertIsDisplayed()
        rule.onNodeWithText("Всего: 24 повт.").assertIsDisplayed()
        rule.onNodeWithText("Было: 10, 10 (20 повт.)").assertIsDisplayed()

        rule.onNodeWithTag("summary-list").performScrollToNode(hasTestTag("summary-exercise-card-3"))
        rule.onNodeWithText("+10 м").assertIsDisplayed()
        rule.onNodeWithText("Всего: 90 м").assertIsDisplayed()
        rule.onNodeWithText("Было: 40 м, 40 м (80 м)").assertIsDisplayed()

        rule.onNodeWithTag("summary-list").performScrollToNode(hasTestTag("summary-exercise-card-4"))
        rule.onNodeWithText("+15 с").assertIsDisplayed()
        rule.onNodeWithText("Всего: 1:55").assertIsDisplayed()
        rule.onNodeWithText("Было: 0:50, 0:50").assertIsDisplayed()

        rule.onNodeWithTag("summary-list").performScrollToNode(hasTestTag("summary-exercise-card-5"))
        rule.onNodeWithText("Остальные упражнения").assertIsDisplayed()
        rule.onNodeWithText("−2 повт.").assertIsDisplayed()
        rule.onNodeWithText("Было: 70 кг · 8, 8").assertIsDisplayed()

        rule.onNodeWithTag("summary-list").performScrollToNode(hasTestTag("summary-exercise-card-6"))
        rule.onNodeWithText("=").assertIsDisplayed()

        rule.onNodeWithTag("summary-list").performScrollToNode(hasTestTag("summary-exercise-card-7"))
        rule.onNodeWithText("Впервые").assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun rendersTopThreeAchievementsAndExpandsAllWithShowAllButton() {
        val session = WorkoutSession(
            summary = WorkoutSummary(
                id = 9L,
                programName = "Силовая",
                dayName = "День А",
                startedAtMillis = 0L,
                finishedAtMillis = 30 * 60_000L,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Жим штанги лёжа",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(80.0, 5))),
                ),
            ),
        )
        val achievements = WorkoutSummaryAchievements(
            cards = listOf(
                SummaryAchievementCard(
                    id = "c1",
                    priorityTier = 1,
                    celebrationKind = SummaryCelebrationKind.FESTIVE,
                    badgeText = "РУБЕЖ",
                    title = "Тренировки",
                    subtitle = "За всё время",
                    valueText = "10 трен.",
                ),
                SummaryAchievementCard(
                    id = "c2",
                    priorityTier = 2,
                    celebrationKind = SummaryCelebrationKind.TROPHY,
                    badgeText = "NEW PR",
                    title = "Макс. вес +2",
                    subtitle = "Жим штанги лёжа",
                    valueText = "80 кг",
                    details = listOf(
                        SummaryAchievementDetail("Макс. вес", "80 кг", "Было: 60 кг"),
                        SummaryAchievementDetail("e1RM", "93 кг", "Было: 70 кг"),
                        SummaryAchievementDetail("Тоннаж подхода", "400 кг", "Было: 300 кг"),
                    ),
                ),
                SummaryAchievementCard(
                    id = "c3",
                    priorityTier = 3,
                    celebrationKind = SummaryCelebrationKind.TROPHY,
                    badgeText = "NEW PR",
                    title = "Макс. расчётная нагрузка за повторение",
                    subtitle = "Приседания · Было: 100 кг",
                    valueText = "108 кг",
                ),
                SummaryAchievementCard(
                    id = "c4",
                    priorityTier = 4,
                    celebrationKind = SummaryCelebrationKind.TROPHY,
                    badgeText = "NEW PR",
                    title = "Тоннаж тренировки",
                    subtitle = "Рекорд тренировки",
                    valueText = "1 640 кг",
                ),
                SummaryAchievementCard(
                    id = "c5",
                    priorityTier = 6,
                    celebrationKind = SummaryCelebrationKind.TROPHY,
                    badgeText = "NEW PR",
                    title = "Повторы с 50 кг",
                    subtitle = "Жим штанги лёжа · Было: 10 повт.",
                    valueText = "12 повт.",
                ),
            ),
            shouldCelebrate = false,
        )
        val state = WorkoutSummaryUiState(
            workoutId = 9L,
            loaded = true,
            summary = buildWorkoutSummaryDisplay(session),
            achievements = achievements,
        )

        rule.setContent {
            FittyTheme {
                WorkoutSummaryContent(state = state, onDone = {})
            }
        }

        rule.onNodeWithTag("summary-list").performScrollToNode(hasTestTag("summary-achievements-block"))
        rule.onNodeWithTag("summary-achievements-block").assertIsDisplayed()
        rule.onNodeWithTag("summary-achievements-count").assertIsDisplayed()
        rule.onNodeWithText("5").assertIsDisplayed()
        rule.onNodeWithTag("summary-achievement-card-c1").assertExists()
        rule.onNodeWithTag("summary-achievement-card-c2").assertExists()
        rule.onNodeWithTag("summary-achievement-card-c3").assertExists()
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText("Макс. расчётная нагрузка за повторение", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        assertFalse(layouts.single().hasVisualOverflow)
        rule.onNodeWithTag("summary-achievement-card-c4").assertDoesNotExist()
        rule.onNodeWithTag("summary-achievement-card-c5").assertDoesNotExist()

        rule.onNodeWithTag("summary-achievements-expand").performScrollTo().performClick()
        rule.onNodeWithTag("summary-achievement-card-c4").assertExists()
        rule.onNodeWithTag("summary-achievement-card-c5").assertExists()
        rule.onNodeWithText("Скрыть").assertExists()
    }
}

class WorkoutSummaryTestApplication : ConsentedTestApplication() {
    override val databaseName = "workout-summary-test.db"

    override fun buildDatabase(): FittyDatabase =
        Room.inMemoryDatabaseBuilder(this, FittyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
}
