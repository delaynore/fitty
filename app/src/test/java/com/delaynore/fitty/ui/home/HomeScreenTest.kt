package com.delaynore.fitty.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.programs.FakeProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeScreenTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun nonAlternatingProgramRendersCleanBaselineWithoutWeekFooterOrStatusBadges() {
        val programs = FakeProgramsRepository()
        val workouts = FakeWorkoutsRepository(programs = programs)
        runBlocking {
            programs.saveProgram(
                TrainingProgram(
                    id = 1,
                    name = "Базовая силовая",
                    alternatingWeeks = false,
                    days = listOf(
                        TrainingDay(
                            id = 10,
                            name = "День А",
                            exercises = listOf(
                                TrainingExercise(101, "Жим штанги лёжа", 4, ExerciseGoal.Repetitions(8)),
                                TrainingExercise(102, "Тяга в наклоне", 3, ExerciseGoal.Repetitions(10)),
                            ),
                        ),
                        TrainingDay(
                            id = 20,
                            name = "День Б",
                            exercises = listOf(
                                TrainingExercise(201, "Приседания", 4, ExerciseGoal.Repetitions(6)),
                            ),
                        ),
                    ),
                ),
            )
        }
        val viewModel = HomeViewModel(programs, workouts) {}

        rule.setContent {
            FittyTheme {
                HomeScreen(
                    viewModel = viewModel,
                    onCreateProgram = {},
                    onPrograms = {},
                    onWorkout = {},
                )
            }
        }
        rule.waitForIdle()

        rule.onNodeWithText("Fitty").assertIsDisplayed()
        rule.onNodeWithText("Базовая силовая").assertIsDisplayed()
        rule.onNodeWithTag("home-week-footer").assertDoesNotExist()
        rule.onNodeWithText("Тяжёлая", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Лёгкая", substring = true).assertDoesNotExist()
        rule.onNodeWithContentDescription("Тяжёлая неделя").assertDoesNotExist()
        rule.onNodeWithContentDescription("Лёгкая неделя").assertDoesNotExist()
        rule.onNodeWithText("✓").assertDoesNotExist()
        rule.onNodeWithText("⊘").assertDoesNotExist()
        rule.onNodeWithTag("home-skip-day-button").assertDoesNotExist()
        rule.onNodeWithTag("home-restore-day-button").assertDoesNotExist()
        rule.onNodeWithTag("home-undo-snackbar").assertDoesNotExist()

        rule.onNodeWithText("Тренировочный день · 2").assertIsDisplayed()
        rule.onNodeWithTag("home-day-chip-10").assertIsSelected()
        rule.onNodeWithTag("home-selected-day-title").performScrollTo().assertTextEquals("День А").assertIsDisplayed()
        rule.onNodeWithText("2 упр.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("01").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Жим штанги лёжа").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("4 × 8").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("home-start-workout-button").performScrollTo().assertTextEquals("Начать тренировку").assertIsDisplayed()

        rule.onNodeWithTag("home-day-chip-20").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("home-selected-day-title").performScrollTo().assertTextEquals("День Б")
        rule.onNodeWithText("Приседания").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("4 × 6").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun alternatingProgramAtPassStartTogglesVariantRecalculatesTargetsLiveAndStartsLightSession() {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        runBlocking {
            programs.saveProgram(
                TrainingProgram(
                    id = 1,
                    name = "Верх / Низ",
                    alternatingWeeks = true,
                    lightWeekRule = LightWeekRule.EASIER_SETS,
                    days = listOf(
                        TrainingDay(
                            id = 10,
                            name = "Верх",
                            exercises = listOf(
                                TrainingExercise(101, "Жим штанги лёжа", 4, ExerciseGoal.Repetitions(8)),
                            ),
                        ),
                        TrainingDay(
                            id = 20,
                            name = "Низ",
                            exercises = listOf(
                                TrainingExercise(201, "Приседания", 4, ExerciseGoal.Repetitions(10)),
                            ),
                        ),
                    ),
                ),
            )
        }
        val viewModel = HomeViewModel(programs, workouts) {}
        var openedWorkoutId: Long? = null

        rule.setContent {
            FittyTheme {
                HomeScreen(
                    viewModel = viewModel,
                    onCreateProgram = {},
                    onPrograms = {},
                    onWorkout = { openedWorkoutId = it },
                )
            }
        }
        rule.waitForIdle()

        rule.onNodeWithTag("home-week-footer").assertIsDisplayed()
        rule.onNodeWithText("Новый проход · 2 дн.").assertIsDisplayed()
        rule.onNodeWithText("Смена до старта").assertIsDisplayed()
        rule.onNodeWithText("Тяжёлая · план").assertIsDisplayed()
        rule.onNodeWithText("Лёгкая").assertIsDisplayed()
        rule.onNodeWithText("Тренировочный день · 2 осталось").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("4 × 8").performScrollTo().assertIsDisplayed()

        // Switch to Light week -> live target recalculation from 4 × 8 to 4 × 6
        rule.onNodeWithTag("home-week-toggle-light").performScrollTo().performClick()
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasText("4 × 6")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("4 × 6").performScrollTo().assertIsDisplayed()

        // Start workout -> opens a LIGHT session
        rule.onNodeWithTag("home-start-workout-button").performScrollTo().performClick()
        rule.waitForIdle()
        val startedId = openedWorkoutId
        assertNotNull(startedId)
        val session = runBlocking { requireNotNull(workouts.observeWorkout(requireNotNull(startedId)).first()) }
        assertEquals(WeekVariant.LIGHT, session.summary.weekVariant)
        assertEquals(ExerciseGoal.Repetitions(6), session.exercises.single().goal)
    }

    @Test
    fun midPassRendersLockedFooterProgressDayStatusBadgesCtaCopyAndLongSelectedDayName() {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val longDayName = "Ноги, спина и стабилизация корпуса (объёмный)"
        runBlocking {
            programs.saveProgram(
                TrainingProgram(
                    id = 1,
                    name = "Сплит 3 дня",
                    alternatingWeeks = true,
                    days = listOf(
                        TrainingDay(10, "День А", listOf(TrainingExercise(101, "Жим", 3, ExerciseGoal.Repetitions(8)))),
                        TrainingDay(20, "День Б", listOf(TrainingExercise(201, "Тяга", 3, ExerciseGoal.Repetitions(8)))),
                        TrainingDay(30, longDayName, listOf(TrainingExercise(301, "Приседания", 4, ExerciseGoal.Repetitions(6)))),
                    ),
                ),
            )
            // Complete Day A and skip Day B
            val sessionId = requireNotNull(workouts.startWorkout(10L))
            val ex = requireNotNull(workouts.observeWorkout(sessionId).first()).exercises.single()
            workouts.logSet(sessionId, ex, LoggedSet(1, SetResult.WeightAndReps(60.0, 8)))
            workouts.finishWorkout(sessionId)
            programs.skipTrainingDay(1L, 20L)
        }
        val viewModel = HomeViewModel(programs, workouts) {}

        rule.setContent {
            FittyTheme {
                Box(Modifier.width(360.dp)) {
                    HomeScreen(
                        viewModel = viewModel,
                        onCreateProgram = {},
                        onPrograms = {},
                        onWorkout = {},
                    )
                }
            }
        }
        rule.waitForIdle()

        // Locked footer row with heavy week label and 2/3 counter
        rule.onNodeWithTag("home-week-locked-row").assertIsDisplayed()
        rule.onNodeWithText("Тяжёлая неделя", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("home-week-progress-count", useUnmergedTree = true).assertTextEquals("2/3").assertIsDisplayed()
        rule.onNodeWithTag("home-week-toggle-heavy").assertDoesNotExist()
        rule.onNodeWithText("Тренировочный день · 1 осталось").performScrollTo().assertIsDisplayed()

        // Day chip status badges
        rule.onNodeWithText("✓", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("⊘", useUnmergedTree = true).assertIsDisplayed()

        // Default selected day is remaining TODO Day 3 with full long name
        rule.onNodeWithTag("home-day-chip-30").assertIsSelected()
        rule.onNodeWithTag("home-selected-day-title").performScrollTo().assertTextEquals(longDayName).assertIsDisplayed()
        rule.onNodeWithTag("home-start-workout-button").performScrollTo().assertTextEquals("Начать тренировку")

        // Select COMPLETED Day A -> CTA becomes "Повторить · День А"
        rule.onNodeWithTag("home-day-chip-10").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Выполнен в проходе").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("home-start-workout-button").performScrollTo().assertTextEquals("Повторить · День А")

        // Select SKIPPED Day B -> CTA becomes "Всё-таки начать · День Б"
        rule.onNodeWithTag("home-day-chip-20").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("home-start-workout-button").performScrollTo().assertTextEquals("Всё-таки начать · День Б")
    }

    @Test
    fun finishingLastTodoDaySilentlyRollsOverToOppositeProposedWeek() {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        runBlocking {
            programs.saveProgram(
                TrainingProgram(
                    id = 1,
                    name = "Верх / Низ",
                    alternatingWeeks = true,
                    lightWeekRule = LightWeekRule.EASIER_SETS,
                    days = listOf(
                        TrainingDay(10, "Верх", listOf(TrainingExercise(101, "Жим", 4, ExerciseGoal.Repetitions(8)))),
                        TrainingDay(20, "Низ", listOf(TrainingExercise(201, "Присед", 4, ExerciseGoal.Repetitions(10)))),
                    ),
                ),
            )
            // Complete Day 1
            val s1 = requireNotNull(workouts.startWorkout(10L))
            val ex1 = requireNotNull(workouts.observeWorkout(s1).first()).exercises.single()
            workouts.logSet(s1, ex1, LoggedSet(1, SetResult.WeightAndReps(60.0, 8)))
            workouts.finishWorkout(s1)
        }
        val viewModel = HomeViewModel(programs, workouts) {}

        rule.setContent {
            FittyTheme {
                HomeScreen(
                    viewModel = viewModel,
                    onCreateProgram = {},
                    onPrograms = {},
                    onWorkout = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("home-week-progress-count", useUnmergedTree = true).assertTextEquals("1/2")

        // Finish last remaining TODO day (Day 2) -> silent rollover to 0/2 proposing LIGHT
        runBlocking {
            val s2 = requireNotNull(workouts.startWorkout(20L))
            val ex2 = requireNotNull(workouts.observeWorkout(s2).first()).exercises.single()
            workouts.logSet(s2, ex2, LoggedSet(1, SetResult.WeightAndReps(80.0, 10)))
            workouts.finishWorkout(s2)
        }
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasTestTag("home-week-toggle-light")).fetchSemanticsNodes().isNotEmpty()
        }

        rule.onNodeWithText("Новый проход · 2 дн.").assertIsDisplayed()
        rule.onNodeWithText("Лёгкая · план").assertIsDisplayed()
        rule.onNodeWithText("Тяжёлая").assertIsDisplayed()
        rule.onNodeWithText("Тренировочный день · 2 осталось").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("home-day-chip-10").assertIsSelected()
        rule.onNodeWithText("4 × 6").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("home-undo-snackbar").assertDoesNotExist()
    }

    @Test
    fun skippingTodoDayShowsSheetUpdatesChipAndUndoRestoresPass() {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        runBlocking { programs.saveProgram(threeDayAlternatingProgram()) }
        val viewModel = HomeViewModel(programs, workouts) {}

        rule.setContent {
            FittyTheme {
                HomeScreen(viewModel = viewModel, onCreateProgram = {}, onPrograms = {}, onWorkout = {})
            }
        }
        rule.waitForIdle()

        rule.onNodeWithTag("home-skip-day-button").performScrollTo().assertIsDisplayed().performClick()
        rule.waitForIdle()

        rule.onNodeWithText("Пропустить День А в этой неделе?").assertIsDisplayed()
        rule.onNodeWithText("текущем проходе (тяжёлая неделя)", substring = true).assertIsDisplayed()
        rule.onNodeWithTag("home-skip-last-day-callout").assertDoesNotExist()
        rule.onNodeWithText("Отмена").assertIsDisplayed()
        rule.onNodeWithText("Пропустить День А").assertIsDisplayed().performClick()
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasTestTag("home-undo-snackbar")).fetchSemanticsNodes().isNotEmpty()
        }

        rule.onNodeWithText("Пропустить День А в этой неделе?").assertDoesNotExist()
        rule.onNodeWithTag("home-week-progress-count", useUnmergedTree = true).assertTextEquals("1/3").assertIsDisplayed()
        rule.onNodeWithText("⊘", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("home-day-chip-20").assertIsSelected()
        rule.onNodeWithText("День А пропущен в этой неделе").assertIsDisplayed()

        // Tap Undo -> restores unlocked 0/3 pass and clears ⊘ badge
        rule.onNodeWithText("Отменить").performClick()
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasTestTag("home-undo-snackbar")).fetchSemanticsNodes().isEmpty()
        }

        rule.onNodeWithText("Новый проход · 3 дн.").assertIsDisplayed()
        rule.onNodeWithText("⊘", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithTag("home-day-chip-10").assertIsSelected()
    }

    @Test
    fun skippingLastRemainingTodoDayShowsWarningCalloutClosesPassAndUndoRestores() {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        runBlocking {
            programs.saveProgram(threeDayAlternatingProgram())
            completeDay(workouts, 10L)
            programs.skipTrainingDay(1L, 20L)
        }
        val viewModel = HomeViewModel(programs, workouts) {}

        rule.setContent {
            FittyTheme {
                HomeScreen(viewModel = viewModel, onCreateProgram = {}, onPrograms = {}, onWorkout = {})
            }
        }
        rule.waitForIdle()

        rule.onNodeWithTag("home-day-chip-30").assertIsSelected()
        rule.onNodeWithTag("home-skip-day-button").performScrollTo().performClick()
        rule.waitForIdle()

        rule.onNodeWithTag("home-skip-last-day-callout").assertIsDisplayed()
        rule.onNodeWithText("последний оставшийся день прохода", substring = true).assertIsDisplayed()
        rule.onNodeWithText("лёгкую неделю", substring = true).assertIsDisplayed()
        rule.onNodeWithText("с «День А»", substring = true).assertIsDisplayed()

        rule.onNodeWithText("Пропустить День В").performClick()
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasTestTag("home-week-toggle-light")).fetchSemanticsNodes().isNotEmpty()
        }

        rule.onNodeWithText("Новый проход · 3 дн.").assertIsDisplayed()
        rule.onNodeWithText("Лёгкая · план").assertIsDisplayed()
        rule.onNodeWithTag("home-day-chip-10").assertIsSelected()
        rule.onNodeWithTag("home-undo-snackbar").assertIsDisplayed()

        // Undo restores the 2/3 locked heavy pass
        rule.onNodeWithText("Отменить").performClick()
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasTestTag("home-week-locked-row")).fetchSemanticsNodes().isNotEmpty()
        }

        rule.onNodeWithTag("home-week-progress-count", useUnmergedTree = true).assertTextEquals("2/3").assertIsDisplayed()
        rule.onNodeWithText("Тяжёлая неделя", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("home-day-chip-30").assertIsSelected()
    }

    @Test
    fun skippedDayShowsRestorePillAndCompletedDayShowsCalmLabelWithRepeatCta() {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        runBlocking {
            programs.saveProgram(threeDayAlternatingProgram())
            completeDay(workouts, 10L)
            programs.skipTrainingDay(1L, 20L)
        }
        val viewModel = HomeViewModel(programs, workouts) {}

        rule.setContent {
            FittyTheme {
                HomeScreen(viewModel = viewModel, onCreateProgram = {}, onPrograms = {}, onWorkout = {})
            }
        }
        rule.waitForIdle()

        // Select SKIPPED Day B -> shows "Вернуть в неделю", no "Пропустить день"
        rule.onNodeWithTag("home-day-chip-20").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("home-skip-day-button").assertDoesNotExist()
        rule.onNodeWithTag("home-restore-day-button").performScrollTo().assertIsDisplayed().performClick()
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasTestTag("home-skip-day-button")).fetchSemanticsNodes().isNotEmpty()
        }

        rule.onNodeWithTag("home-restore-day-button").assertDoesNotExist()
        rule.onNodeWithText("⊘", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithTag("home-week-progress-count", useUnmergedTree = true).assertTextEquals("1/3")
        rule.onNodeWithTag("home-start-workout-button").performScrollTo().assertTextEquals("Начать тренировку")

        // Select COMPLETED Day A -> calm label + repeat CTA, no skip/restore actions
        rule.onNodeWithTag("home-day-chip-10").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Выполнен в проходе").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("home-skip-day-button").assertDoesNotExist()
        rule.onNodeWithTag("home-restore-day-button").assertDoesNotExist()
        rule.onNodeWithTag("home-start-workout-button").performScrollTo().assertTextEquals("Повторить · День А")
    }

    @Test
    fun lockedWeekPillRunsTwoStepEarlyFinishWithUndoAndActiveWorkoutShowsLockOnlySheet() {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        runBlocking {
            programs.saveProgram(threeDayAlternatingProgram())
            completeDay(workouts, 10L)
        }
        val viewModel = HomeViewModel(programs, workouts) {}

        rule.setContent {
            FittyTheme {
                HomeScreen(viewModel = viewModel, onCreateProgram = {}, onPrograms = {}, onWorkout = {})
            }
        }
        rule.waitForIdle()

        // Tap locked pill -> step 1 explanation + "Завершить неделю досрочно" + "Понятно"
        rule.onNodeWithTag("home-week-locked-row").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Тяжёлая неделя уже идёт").assertIsDisplayed()
        rule.onNodeWithText("Пройдено 1 из 3 дн.", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Понятно").assertIsDisplayed()
        rule.onNodeWithText("Завершить неделю досрочно").assertIsDisplayed().performClick()
        rule.waitForIdle()

        // Step 2 confirmation -> remaining todo count (2) + confirm + cancel
        rule.onNodeWithText("Завершить тяжёлую неделю досрочно?").assertIsDisplayed()
        rule.onNodeWithText("Оставшиеся дни (2)", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Отмена").assertIsDisplayed()
        rule.onNodeWithText("Завершить и перейти к новой неделе").assertIsDisplayed().performClick()
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasTestTag("home-week-toggle-light")).fetchSemanticsNodes().isNotEmpty()
        }

        rule.onNodeWithText("Новый проход · 3 дн.").assertIsDisplayed()
        rule.onNodeWithText("Лёгкая · план").assertIsDisplayed()
        rule.onNodeWithTag("home-day-chip-10").assertIsSelected()
        rule.onNodeWithText("Тяжёлая неделя завершена досрочно").assertIsDisplayed()

        // Undo restores 1/3 locked heavy pass
        rule.onNodeWithText("Отменить").performClick()
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasTestTag("home-week-locked-row")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("home-week-progress-count", useUnmergedTree = true).assertTextEquals("1/3")

        // Start active workout -> skip hidden, locked pill shows active-workout lock sheet without early finish button
        runBlocking { workouts.startWorkout(20L) }
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasText("Продолжить тренировку")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("home-skip-day-button").assertDoesNotExist()
        rule.onNodeWithTag("home-week-locked-row").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Тяжёлая неделя уже идёт").assertIsDisplayed()
        rule.onNodeWithText("Завершить неделю досрочно можно после того", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Завершить неделю досрочно").assertDoesNotExist()
        rule.onNodeWithText("Понятно").assertIsDisplayed().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Тяжёлая неделя уже идёт").assertDoesNotExist()
    }

    @Test
    fun secondSkipReplacesSingleSlotUndoSnackbarAndRestoresOnlySecondSkip() {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        runBlocking { programs.saveProgram(threeDayAlternatingProgram()) }
        val viewModel = HomeViewModel(programs, workouts) {}

        rule.setContent {
            FittyTheme {
                HomeScreen(viewModel = viewModel, onCreateProgram = {}, onPrograms = {}, onWorkout = {})
            }
        }
        rule.waitForIdle()

        // Skip Day A
        rule.onNodeWithTag("home-skip-day-button").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Пропустить День А").performClick()
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasText("День А пропущен в этой неделе")).fetchSemanticsNodes().isNotEmpty() &&
                rule.onAllNodes(hasTestTag("home-selected-day-title") and hasText("День Б"))
                    .fetchSemanticsNodes().isNotEmpty()
        }

        // Skip Day B -> replaces Undo slot
        rule.onNodeWithTag("home-skip-day-button").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Пропустить День Б").performClick()
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasText("День Б пропущен в этой неделе")).fetchSemanticsNodes().isNotEmpty() &&
                rule.onAllNodes(hasTestTag("home-selected-day-title") and hasText("День В"))
                    .fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("День А пропущен в этой неделе").assertDoesNotExist()
        rule.onNodeWithTag("home-week-progress-count", useUnmergedTree = true).assertTextEquals("2/3")

        // Tap Undo -> restores Day B only, leaving Day A skipped (1/3)
        rule.onNodeWithText("Отменить").performClick()
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasTestTag("home-undo-snackbar")).fetchSemanticsNodes().isEmpty()
        }
        rule.onNodeWithTag("home-week-progress-count", useUnmergedTree = true).assertTextEquals("1/3")
        rule.onNodeWithTag("home-day-chip-20").assertIsSelected()
    }

    private fun threeDayAlternatingProgram() = TrainingProgram(
        id = 1,
        name = "Сплит 3 дня",
        alternatingWeeks = true,
        lightWeekRule = LightWeekRule.EASIER_SETS,
        days = listOf(
            TrainingDay(10, "День А", listOf(TrainingExercise(101, "Жим", 4, ExerciseGoal.Repetitions(8)))),
            TrainingDay(20, "День Б", listOf(TrainingExercise(201, "Тяга", 4, ExerciseGoal.Repetitions(10)))),
            TrainingDay(30, "День В", listOf(TrainingExercise(301, "Присед", 4, ExerciseGoal.Repetitions(6)))),
        ),
    )

    private suspend fun completeDay(workouts: FakeWorkoutsRepository, dayId: Long) {
        val sessionId = requireNotNull(workouts.startWorkout(dayId))
        val ex = requireNotNull(workouts.observeWorkout(sessionId).first()).exercises.single()
        workouts.logSet(sessionId, ex, LoggedSet(1, SetResult.WeightAndReps(60.0, 8)))
        workouts.finishWorkout(sessionId)
    }
}
