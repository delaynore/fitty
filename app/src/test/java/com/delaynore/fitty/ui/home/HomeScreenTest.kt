package com.delaynore.fitty.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.programs.FakeProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.NoopWorkoutTimerStore
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.ui.theme.FittyTheme
import com.delaynore.fitty.ui.workout.ActiveWorkoutState
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeScreenTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun workoutStartedWhileHomeIsLeavingOpensOnceWhenHomeIsActiveAgain() {
        val programs = FakeProgramsRepository()
        runBlocking {
            programs.saveProgram(
                TrainingProgram(
                    id = 1,
                    name = "Базовая силовая",
                    days = listOf(
                        TrainingDay(10, "День А", listOf(TrainingExercise(101, "Жим штанги лёжа", 4, null))),
                    ),
                ),
            )
        }
        val base = FakeWorkoutsRepository(programs = programs)
        val startRequested = CompletableDeferred<Unit>()
        val finishStart = CompletableDeferred<Unit>()
        val workouts = object : WorkoutsRepository by base {
            override suspend fun startWorkout(
                dayId: Long,
                weekVariant: TrainingWeekVariant?,
                activeLighteningMode: SessionLighteningMode?,
            ): Long? {
                startRequested.complete(Unit)
                finishStart.await()
                return base.startWorkout(dayId, weekVariant, activeLighteningMode)
            }
        }
        val viewModel = HomeViewModel(programs, workouts)
        var homeActive by mutableStateOf(true)
        val opened = mutableListOf<Long>()
        rule.setContent {
            FittyTheme {
                HomeScreen(
                    viewModel = viewModel,
                    onCreateProgram = {},
                    onPrograms = {},
                    onWorkout = { if (homeActive) opened += it },
                    canOpenWorkout = { homeActive },
                )
            }
        }

        rule.onNodeWithTag("home-start-workout-button").assertIsDisplayed().performClick()
        rule.waitUntil(5_000) { startRequested.isCompleted }
        rule.runOnIdle {
            homeActive = false
            finishStart.complete(Unit)
        }
        rule.waitForIdle()
        val pending = viewModel.uiState.value.pendingEvent as HomeEvent.OpenWorkout
        assertEquals(emptyList<Long>(), opened)

        rule.runOnIdle { homeActive = true }
        rule.waitForIdle()
        assertEquals(listOf(pending.id), opened)
        assertNull(viewModel.uiState.value.pendingEvent)
    }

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
                            ) + List(14) { index ->
                                TrainingExercise(202L + index, "Упражнение ${index + 1}", 3, ExerciseGoal.Repetitions(10))
                            },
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
        rule.onNodeWithTag("home-day-exercises").performScrollTo()
        rule.onNodeWithTag("home-selected-day-title").performScrollTo().assertTextEquals("День А").assertIsDisplayed()
        rule.onNodeWithText("2 упр.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("01").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Жим штанги лёжа").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("4 × 8").performScrollTo().assertIsDisplayed()
        val start = rule.onNodeWithTag("home-start-workout-button").assertIsDisplayed().assertTextEquals("Начать тренировку")
        val buttonBounds = start.getUnclippedBoundsInRoot()
        val card = rule.onNodeWithTag("home-day-exercises")
        val cardBounds = card.getUnclippedBoundsInRoot()

        rule.onNodeWithTag("home-day-chip-20").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("home-selected-day-title").performScrollTo().assertTextEquals("День Б")
        rule.onNodeWithText("Приседания").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("4 × 6").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Упражнение 14").performScrollTo().assertIsDisplayed()
        assertEquals(cardBounds, card.getUnclippedBoundsInRoot())
        assertEquals(buttonBounds, start.getUnclippedBoundsInRoot())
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
        rule.onNodeWithTag("home-day-exercises").performScrollTo()
        rule.onNodeWithText("4 × 8").performScrollTo().assertIsDisplayed()

        // Switch to Light week -> live target recalculation from 4 × 8 to 4 × 6
        rule.onNodeWithTag("home-week-toggle-light").performScrollTo().performClick()
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasText("4 × 6")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("home-day-exercises").performScrollTo()
        rule.onNodeWithText("4 × 6").performScrollTo().assertIsDisplayed()

        // Start workout -> opens a LIGHT session
        rule.onNodeWithTag("home-start-workout-button").assertIsDisplayed().performClick()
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

        val days = rule.onNodeWithTag("home-day-chips").performScrollTo()
        rule.onNodeWithTag("home-day-chip-30").assertIsSelected().assertIsDisplayed()

        // Browsing completed and skipped days preserves the selected TODO day.
        days.performScrollToIndex(0)
        rule.onNodeWithText("✓", useUnmergedTree = true).assertIsDisplayed()
        days.performScrollToIndex(1)
        rule.onNodeWithText("⊘", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("home-day-exercises").performScrollTo()
        rule.onNodeWithTag("home-selected-day-title").performScrollTo().assertTextEquals(longDayName).assertIsDisplayed()
        rule.onNodeWithTag("home-start-workout-button").assertIsDisplayed().assertTextEquals("Начать тренировку")

        // Select COMPLETED Day A -> CTA becomes "Повторить · День А"
        days.performScrollToIndex(0)
        rule.onNodeWithTag("home-day-chip-10").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Выполнен в проходе").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("home-start-workout-button").assertIsDisplayed().assertTextEquals("Повторить · День А")

        // Select SKIPPED Day B -> CTA becomes "Всё-таки начать · День Б"
        rule.onNodeWithTag("home-day-chip-20").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("home-start-workout-button").assertIsDisplayed().assertTextEquals("Всё-таки начать · День Б")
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
        rule.onNodeWithTag("home-day-exercises").performScrollTo()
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

        rule.onNodeWithTag("home-day-exercises").performScrollTo()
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
        rule.onNodeWithTag("home-week-progress-count", useUnmergedTree = true).performScrollTo().assertTextEquals("1/3").assertIsDisplayed()
        rule.onNodeWithTag("home-day-chips").performScrollTo()
        rule.onNodeWithText("⊘", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("home-day-chip-20").assertIsSelected()
        rule.onNodeWithText("День А пропущен в этой неделе").assertIsDisplayed()

        // Tap Undo -> restores unlocked 0/3 pass and clears ⊘ badge
        rule.onNodeWithText("Отменить").performClick()
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasTestTag("home-undo-snackbar")).fetchSemanticsNodes().isEmpty()
        }

        rule.onNodeWithText("Новый проход · 3 дн.").performScrollTo().assertIsDisplayed()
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
        rule.onNodeWithTag("home-day-exercises").performScrollTo()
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

        rule.onNodeWithText("Новый проход · 3 дн.").performScrollTo().assertIsDisplayed()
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
        rule.onNodeWithTag("home-day-chips").performScrollTo()
        rule.onNodeWithTag("home-day-chip-20").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("home-skip-day-button").assertDoesNotExist()
        rule.onNodeWithTag("home-day-exercises").performScrollTo()
        rule.onNodeWithTag("home-restore-day-button").performScrollTo().assertIsDisplayed().performClick()
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasTestTag("home-skip-day-button")).fetchSemanticsNodes().isNotEmpty()
        }

        rule.onNodeWithTag("home-restore-day-button").assertDoesNotExist()
        rule.onNodeWithText("⊘", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithTag("home-week-progress-count", useUnmergedTree = true).assertTextEquals("1/3")
        rule.onNodeWithTag("home-start-workout-button").assertIsDisplayed().assertTextEquals("Начать тренировку")

        // Select COMPLETED Day A -> calm label + repeat CTA, no skip/restore actions
        rule.onNodeWithTag("home-day-chips").performScrollTo()
        rule.onNodeWithTag("home-day-chip-10").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Выполнен в проходе").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("home-skip-day-button").assertDoesNotExist()
        rule.onNodeWithTag("home-restore-day-button").assertDoesNotExist()
        rule.onNodeWithTag("home-start-workout-button").assertIsDisplayed().assertTextEquals("Повторить · День А")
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
        rule.onNodeWithText("Если нужна полная разгрузка — можно завершить неделю досрочно и открыть новую лёгкую.")
            .assertIsDisplayed()
        rule.onNodeWithText("разовое облегчение", substring = true).assertDoesNotExist()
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
        rule.onNodeWithTag("home-day-exercises").performScrollTo()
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

    @Test
    fun activeWorkoutRendersCompactHeroCardA2WithProgressReadOnlyBrowsingAndReplacedExercise() {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            val activeWorkout = ActiveWorkoutState(
                workouts = workouts,
                bootCount = 1,
                timerClock = { 10_000L },
                setTimerSignals = NoTimerSignals,
                scope = scope,
                timerStore = NoopWorkoutTimerStore,
                preferencesStore = InMemoryWorkoutPreferencesStore(),
            )
            val sessionId = runBlocking {
                programs.saveProgram(
                    TrainingProgram(
                        id = 1,
                        name = "Базовая силовая",
                        alternatingWeeks = true,
                        days = listOf(
                            TrainingDay(
                                id = 10,
                                name = "День А",
                                exercises = listOf(
                                    TrainingExercise(101, "Жим штанги лёжа", 2, ExerciseGoal.Repetitions(8)),
                                    TrainingExercise(102, "Тяга в наклоне", 3, ExerciseGoal.Repetitions(10)),
                                    TrainingExercise(103, "Приседания", 4, ExerciseGoal.Repetitions(6)),
                                ),
                            ),
                            TrainingDay(
                                id = 20,
                                name = "День Б",
                                exercises = listOf(
                                    TrainingExercise(201, "Становая тяга", 3, ExerciseGoal.Repetitions(5)),
                                ),
                            ),
                        ),
                    ),
                )
                val id = requireNotNull(workouts.startWorkout(10L))
                val session = requireNotNull(workouts.observeWorkout(id).first())
                workouts.logSet(id, session.exercises[0], LoggedSet(1, SetResult.WeightAndReps(60.0, 8)))
                workouts.logSet(id, session.exercises[0], LoggedSet(2, SetResult.WeightAndReps(60.0, 8)))
                workouts.logSet(id, session.exercises[1], LoggedSet(1, SetResult.WeightAndReps(50.0, 10)))
                workouts.replaceExercise(
                    id,
                    session.exercises[2].id,
                    CatalogExercise("front-squat", "Фронтальные приседания", ExerciseType.WEIGHT_AND_REPS),
                )
                id
            }
            activeWorkout.open(sessionId)
            activeWorkout.selectExercise(1)
            val viewModel = HomeViewModel(programs, workouts, activeWorkout)
            var resumedId: Long? = null

            rule.setContent {
                FittyTheme {
                    HomeScreen(
                        viewModel = viewModel,
                        onCreateProgram = {},
                        onPrograms = {},
                        onWorkout = { resumedId = it },
                    )
                }
            }
            rule.waitForIdle()

            // Hero Card A2
            rule.onNodeWithTag("home-active-hero-card").assertIsDisplayed()
            rule.onNodeWithText("Идёт тренировка").assertIsDisplayed()
            rule.onNodeWithTag("home-hero-cancel-button").assertIsDisplayed()
            rule.onNodeWithTag("home-hero-day-name").assertTextEquals("День А").assertIsDisplayed()
            rule.onNodeWithText("Тяжёлая неделя").assertIsDisplayed()
            rule.onNodeWithTag("home-hero-timer-tile").assertDoesNotExist()
            rule.onNodeWithText("2/3").assertIsDisplayed()
            rule.onNodeWithText("3 подхода").assertIsDisplayed()
            rule.onNodeWithTag("home-hero-segments").assertIsDisplayed()

            // Locked week footer at 0/2
            rule.onNodeWithText("Тяжёлая · идёт 1-й день", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            rule.onNodeWithTag("home-week-toggle-heavy").assertDoesNotExist()

            // Read-only browsing header, live dot on running chip, hidden Start button
            rule.onNodeWithText("Дни программы · просмотр").performScrollTo().assertIsDisplayed()
            rule.onNodeWithTag("home-day-chip-live-dot-10", useUnmergedTree = true).assertExists()
            rule.onNodeWithTag("home-start-workout-button").assertDoesNotExist()

            // Viewing active day shows live progress pills & temporary replacement
            rule.onNodeWithTag("home-day-exercises").performScrollTo()
            rule.onNodeWithText("· идёт сейчас").performScrollTo().assertIsDisplayed()
            rule.onNodeWithText("2/2 ✓").performScrollTo().assertIsDisplayed()
            rule.onNodeWithText("1/3 · сейчас").performScrollTo().assertIsDisplayed()
            rule.onNodeWithText("Фронтальные приседания").performScrollTo().assertIsDisplayed()
            rule.onNodeWithTag("home-readonly-browse-note").assertDoesNotExist()

            // Browsing another day shows template preview & read-only notice
            rule.onNodeWithTag("home-day-chip-20").performScrollTo().performClick()
            rule.waitForIdle()
            rule.onNodeWithText("· идёт сейчас").assertDoesNotExist()
            rule.onNodeWithText("Становая тяга").performScrollTo().assertIsDisplayed()
            rule.onNodeWithTag("home-readonly-browse-note").performScrollTo().assertIsDisplayed()
            rule.onNodeWithText(
                "Режим просмотра · чтобы начать День Б, завершите или отмените текущую тренировку",
            ).assertIsDisplayed()

            // Continue CTA opens active session
            rule.onNodeWithTag("home-hero-continue-button").performScrollTo().performClick()
            assertEquals(sessionId, resumedId)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun heroCardDisplaysLiveExerciseTimerOvertimeRestTimerAndCrossProgramBadge() {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        var nowMillis = 10_000L
        try {
            val activeWorkout = ActiveWorkoutState(
                workouts = workouts,
                bootCount = 1,
                timerClock = { nowMillis },
                setTimerSignals = NoTimerSignals,
                scope = scope,
                timerStore = NoopWorkoutTimerStore,
                preferencesStore = InMemoryWorkoutPreferencesStore(),
            )
            val (sessionId, plankId) = runBlocking {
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
                                    TrainingExercise(
                                        id = 101,
                                        name = "Планка",
                                        recommendedSets = 3,
                                        goal = ExerciseGoal.Duration(40),
                                        type = ExerciseType.DURATION,
                                    ),
                                ),
                            ),
                        ),
                    ),
                )
                programs.saveProgram(
                    TrainingProgram(
                        id = 2,
                        name = "Другая программа",
                        alternatingWeeks = false,
                        days = listOf(
                            TrainingDay(
                                id = 20,
                                name = "День 1",
                                exercises = listOf(
                                    TrainingExercise(201, "Отжимания", 3, ExerciseGoal.Repetitions(15), type = ExerciseType.REPS),
                                ),
                            ),
                        ),
                    ),
                )
                val id = requireNotNull(workouts.startWorkout(10L))
                val plank = requireNotNull(workouts.observeWorkout(id).first()).exercises.single()
                programs.selectProgram(2L)
                id to plank.id
            }
            val viewModel = HomeViewModel(programs, workouts, activeWorkout)
            var resumedId: Long? = null

            rule.setContent {
                FittyTheme {
                    HomeScreen(
                        viewModel = viewModel,
                        onCreateProgram = {},
                        onPrograms = {},
                        onWorkout = { resumedId = it },
                    )
                }
            }
            rule.waitForIdle()

            // Cross-program badge shown even for REGULAR workout; no timer tile when idle
            rule.onNodeWithText("из «Базовая силовая»").assertIsDisplayed()
            rule.onNodeWithTag("home-hero-timer-tile").assertDoesNotExist()
            rule.onNodeWithTag("home-day-exercises").performScrollTo()
            rule.onNodeWithTag("home-readonly-browse-note").performScrollTo().assertIsDisplayed()

            // Rest timer appears with "ОТДЫХ" and live countdown
            rule.runOnIdle { activeWorkout.startRestTimer() }
            rule.waitUntil(timeoutMillis = 3_000) {
                rule.onAllNodes(hasTestTag("home-hero-timer-tile")).fetchSemanticsNodes().isNotEmpty()
            }
            rule.onNodeWithTag("home-hero-timer-tile").performScrollTo().assertIsDisplayed()
            rule.onNodeWithTag("home-hero-timer-label").assertTextEquals("ОТДЫХ").assertIsDisplayed()
            rule.onNodeWithTag("home-hero-timer-value").assertTextEquals("2:00").assertIsDisplayed()

            // Exercise timer takes priority over rest timer
            rule.runOnIdle { activeWorkout.startSetTimer(sessionId, plankId, 1) }
            rule.waitUntil(timeoutMillis = 3_000) {
                rule.onAllNodes(hasText("0:40")).fetchSemanticsNodes().isNotEmpty()
            }
            rule.onNodeWithTag("home-hero-timer-label").assertTextEquals("Планка").assertIsDisplayed()
            rule.onNodeWithTag("home-hero-timer-value").assertTextEquals("0:40").assertIsDisplayed()

            // Ticks live into overtime -> "ЦЕЛЬ ✓" and "+0:07"
            nowMillis = 57_000L
            rule.waitUntil(timeoutMillis = 3_000) {
                rule.onAllNodes(hasText("ЦЕЛЬ ✓")).fetchSemanticsNodes().isNotEmpty()
            }
            rule.onNodeWithTag("home-hero-timer-label").assertTextEquals("ЦЕЛЬ ✓").assertIsDisplayed()
            rule.onNodeWithTag("home-hero-timer-value").assertTextEquals("+0:07").assertIsDisplayed()

            // Continue CTA still resumes Program A's active workout
            rule.onNodeWithTag("home-hero-continue-button").performScrollTo().performClick()
            assertEquals(sessionId, resumedId)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun cancelWorkoutSheetShowsSummaryLoadLampAndTimerWarningAndClearsWorkoutPreservingPass() {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        var cancelledId: Long? = null
        try {
            val activeWorkout = ActiveWorkoutState(
                workouts = workouts,
                bootCount = 1,
                timerClock = { 10_000L },
                setTimerSignals = NoTimerSignals,
                scope = scope,
                timerStore = NoopWorkoutTimerStore,
                preferencesStore = InMemoryWorkoutPreferencesStore(),
            )
            val (sessionId, plankId) = runBlocking {
                programs.saveProgram(
                    TrainingProgram(
                        id = 1,
                        name = "Сплит 2 дня",
                        alternatingWeeks = true,
                        days = listOf(
                            TrainingDay(10, "День А", listOf(TrainingExercise(101, "Жим", 3, ExerciseGoal.Repetitions(8)))),
                            TrainingDay(
                                20,
                                "День Б",
                                listOf(
                                    TrainingExercise(
                                        201,
                                        "Планка",
                                        3,
                                        ExerciseGoal.Duration(40),
                                        type = ExerciseType.DURATION,
                                    ),
                                ),
                            ),
                        ),
                    ),
                )
                completeDay(workouts, 10L) // Pass is now 1/2
                val id = requireNotNull(workouts.startWorkout(20L))
                val plank = requireNotNull(workouts.observeWorkout(id).first()).exercises.single()
                workouts.logSet(id, plank, LoggedSet(1, SetResult.Duration(40)))
                id to plank.id
            }
            val viewModel = HomeViewModel(
                programs = programs,
                workouts = workouts,
                activeWorkout = activeWorkout,
                onWorkoutCancelled = { id ->
                    cancelledId = id
                    activeWorkout.clear(id)
                },
            )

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

            // Start rest timer, tap "Отменить" -> sheet shows summary, load lamp, and rest timer warning
            rule.runOnIdle { activeWorkout.startRestTimer() }
            rule.waitForIdle()
            rule.onNodeWithTag("home-hero-cancel-button").performClick()
            rule.waitForIdle()

            rule.onNodeWithTag("home-cancel-workout-sheet").assertIsDisplayed()
            rule.onNodeWithText("Отменить тренировку?").assertIsDisplayed()
            rule.onNodeWithText("Записано подходов: 1 · они удалятся без сохранения в историю").assertIsDisplayed()
            rule.onNodeWithTag("home-cancel-timer-warning").assertIsDisplayed()
            rule.onNodeWithText("Идущий таймер отдыха будет остановлен.").assertIsDisplayed()

            // Dismiss keeps workout active
            rule.onNodeWithText("Оставить тренировку").performClick()
            rule.waitForIdle()
            rule.onNodeWithTag("home-cancel-workout-sheet").assertDoesNotExist()
            rule.onNodeWithTag("home-active-hero-card").assertIsDisplayed()

            // Start exercise timer -> warning updates to exercise timer copy, then confirm cancel
            rule.runOnIdle { activeWorkout.startSetTimer(sessionId, plankId, 2) }
            rule.waitForIdle()
            rule.onNodeWithTag("home-hero-cancel-button").performClick()
            rule.waitForIdle()
            rule.onNodeWithText("Идущий таймер упражнения будет остановлен без записи подхода.").assertIsDisplayed()

            rule.onNodeWithTag("home-cancel-workout-confirm").performClick()
            rule.waitUntil(timeoutMillis = 3_000) {
                rule.onAllNodes(hasTestTag("home-active-hero-card")).fetchSemanticsNodes().isEmpty()
            }

            assertEquals(sessionId, cancelledId)
            rule.onNodeWithTag("home-cancel-workout-sheet").assertDoesNotExist()
            rule.onNodeWithTag("home-start-workout-button").assertIsDisplayed()
            rule.onNodeWithTag("home-week-progress-count", useUnmergedTree = true).assertTextEquals("1/2")
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun crossProgramSwitchAtZeroOfNUsesNeutralLockedWeekCopyInsteadOfFirstDayCopy() {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val programA = TrainingProgram(
            id = 1,
            name = "Программа А",
            alternatingWeeks = true,
            days = listOf(
                TrainingDay(10, "День А", listOf(TrainingExercise(101, "Жим", 3, ExerciseGoal.Repetitions(8)))),
            ),
        )
        val programB = TrainingProgram(
            id = 2,
            name = "Программа Б",
            alternatingWeeks = true,
            days = listOf(
                TrainingDay(20, "Верх", listOf(TrainingExercise(201, "Тяга", 3, ExerciseGoal.Repetitions(10)))),
                TrainingDay(21, "Низ", listOf(TrainingExercise(202, "Присед", 3, ExerciseGoal.Repetitions(8)))),
            ),
        )
        runBlocking {
            programs.saveProgram(programA)
            programs.saveProgram(programB)
            programs.selectProgram(programA.id)
            workouts.startWorkout(10L)
        }
        val viewModel = HomeViewModel(programs, workouts) {}

        rule.setContent {
            FittyTheme {
                HomeScreen(viewModel = viewModel, onCreateProgram = {}, onPrograms = {}, onWorkout = {})
            }
        }
        rule.waitForIdle()

        // Same program at 0/1 shows "идёт 1-й день" pill and first-workout cancel copy
        rule.onNodeWithText("Тяжёлая · идёт 1-й день", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("home-week-locked-row").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Сейчас запущена первая тренировка прохода — сменить вариант недели можно после её отмены.")
            .assertIsDisplayed()
        rule.onNodeWithText("Понятно").performClick()
        rule.waitForIdle()

        // Switch Home to Program B (another 0/2 alternating program) while Program A's workout is still active
        runBlocking { programs.selectProgram(programB.id) }
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasText("Программа Б")).fetchSemanticsNodes().isNotEmpty()
        }

        rule.onNodeWithText("Тяжёлая · идёт 1-й день", useUnmergedTree = true).assertDoesNotExist()
        rule.onNode(
            hasText("Тяжёлая неделя") and hasAnyAncestor(hasTestTag("home-week-locked-row")),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        rule.onNodeWithTag("home-week-progress-count", useUnmergedTree = true).assertTextEquals("0/2").assertIsDisplayed()
        rule.onNodeWithTag("home-week-locked-row").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Сменить вариант недели можно после того, как текущая тренировка будет завершена или отменена.")
            .assertIsDisplayed()
        rule.onNodeWithText("Сейчас запущена первая тренировка прохода", substring = true).assertDoesNotExist()
    }

    @Test
    fun readinessCheckInCardVisibleWhenEnabledHiddenWhenDisabledOrActiveAndStartsNormalInZeroExtraTaps() {
        val programs = FakeProgramsRepository()
        val workouts = FakeWorkoutsRepository(programs = programs)
        val preferences = InMemoryWorkoutPreferencesStore(WorkoutPreferences(readinessCheckInEnabled = true))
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
                            ),
                        ),
                    ),
                ),
            )
        }
        val viewModel = HomeViewModel(
            programs = programs,
            workouts = workouts,
            preferencesStore = preferences,
        )
        var startedId: Long? = null

        rule.setContent {
            FittyTheme {
                HomeScreen(
                    viewModel = viewModel,
                    onCreateProgram = {},
                    onPrograms = {},
                    onWorkout = { startedId = it },
                )
            }
        }
        rule.waitForIdle()

        // Card is visible with default untouched copy and buttons
        rule.onNodeWithTag("home-readiness-card").assertIsDisplayed()
        rule.onNodeWithText("Как самочувствие сегодня?").assertIsDisplayed()
        rule.onNodeWithText("Необязательно — можно сразу жать «Начать»").assertIsDisplayed()
        rule.onNodeWithTag("home-readiness-ok-button").assertIsDisplayed()
        rule.onNodeWithTag("home-readiness-tired-button").assertIsDisplayed()
        rule.onNodeWithTag("home-readiness-inline-modes").assertDoesNotExist()

        // Leaving untouched and tapping Start launches normal workout in 0 extra taps, hiding readiness card
        rule.onNodeWithTag("home-start-workout-button").assertIsDisplayed().assertTextEquals("Начать тренировку").performClick()
        rule.waitForIdle()
        assertNotNull(startedId)
        val session = runBlocking { requireNotNull(workouts.observeWorkout(requireNotNull(startedId)).first()) }
        assertNull(session.summary.activeLighteningMode)
        assertFalse(session.summary.isLightened)
        rule.onNodeWithTag("home-readiness-card").assertDoesNotExist()

        // Cancel workout -> readiness card reappears; disabling setting hides it
        runBlocking { workouts.cancelWorkout(requireNotNull(startedId)) }
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasTestTag("home-readiness-card")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("home-readiness-card").assertIsDisplayed()

        preferences.update { it.copy(readinessCheckInEnabled = false) }
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasTestTag("home-readiness-card")).fetchSemanticsNodes().isEmpty()
        }
        rule.onNodeWithTag("home-readiness-card").assertDoesNotExist()
    }

    @Test
    fun readinessCheckInExpandsInlineModesRecalculatesLightWeekAndProgressionOffPreviewAndStartsLightened() {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val preferences = InMemoryWorkoutPreferencesStore(WorkoutPreferences(readinessCheckInEnabled = true))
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
                                TrainingExercise(101, "Жим штанги лёжа", 4, ExerciseGoal.Repetitions(8, 12)),
                                TrainingExercise(
                                    id = 102,
                                    name = "Планка",
                                    recommendedSets = 3,
                                    goal = ExerciseGoal.Duration(60),
                                    type = ExerciseType.DURATION,
                                    progressionEnabled = false,
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }
        val viewModel = HomeViewModel(
            programs = programs,
            workouts = workouts,
            preferencesStore = preferences,
        )
        var startedId: Long? = null

        rule.setContent {
            FittyTheme {
                HomeScreen(
                    viewModel = viewModel,
                    onCreateProgram = {},
                    onPrograms = {},
                    onWorkout = { startedId = it },
                )
            }
        }
        rule.waitForIdle()

        // Switch to planned LIGHT week first -> Bench 4×6–10, Plank 3×60 с (progressionEnabled=false)
        rule.onNodeWithTag("home-week-toggle-light").performScrollTo().performClick()
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasText("4 × 6–10")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("home-day-exercises").performScrollTo()
        rule.onNodeWithText("3 × 60 с").performScrollTo().assertIsDisplayed()

        // Tap "Устал · облегчить" -> expands inline modes, defaults to FEWER_SETS, recalculates preview on top of light week
        rule.onNodeWithTag("home-readiness-tired-button").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("home-readiness-inline-modes").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Меньше подходов (−1)").assertIsDisplayed()
        rule.onNodeWithText("Легче подходы").assertIsDisplayed()
        rule.onNodeWithText("Оставить обычный план").assertIsDisplayed()
        rule.onNodeWithText("На сегодня: −1 подход в каждом упражнении").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("home-day-exercises").performScrollTo()
        rule.onNodeWithTag("home-preview-lightened-label").performScrollTo().assertTextEquals("Облегчён").assertIsDisplayed()
        rule.onNodeWithText("3 × 6–10").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("2 × 60 с").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("home-start-workout-button").assertIsDisplayed().assertTextEquals("Начать облегчённую · Верх")

        // Switch to "Легче подходы" -> recalculates reps & duration (including progressionEnabled=false!)
        rule.onNodeWithTag("home-readiness-mode-easier-sets").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("На сегодня: легче подходы без изменения программы").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("home-day-exercises").performScrollTo()
        rule.onNodeWithText("4 × 4–8").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("3 × 50 с").performScrollTo().assertIsDisplayed()

        // Tap "Бодро" -> collapses inline modes & restores planned light preview
        rule.onNodeWithTag("home-readiness-ok-button").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("home-readiness-inline-modes").assertDoesNotExist()
        rule.onNodeWithText("Отлично — идём по обычному плану").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("home-preview-lightened-label").assertDoesNotExist()
        rule.onNodeWithTag("home-day-exercises").performScrollTo()
        rule.onNodeWithText("4 × 6–10").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("3 × 60 с").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("home-start-workout-button").assertIsDisplayed().assertTextEquals("Начать тренировку")

        // Tap "Устал · облегчить" then "Оставить обычный план" -> resets to untouched
        rule.onNodeWithTag("home-readiness-tired-button").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("home-readiness-reset-button").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("home-readiness-inline-modes").assertDoesNotExist()
        rule.onNodeWithText("Необязательно — можно сразу жать «Начать»").performScrollTo().assertIsDisplayed()

        // Choose "Легче подходы" and start workout -> creates LIGHT + EASIER_SETS session
        rule.onNodeWithTag("home-readiness-tired-button").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("home-readiness-mode-easier-sets").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("home-start-workout-button").assertIsDisplayed().performClick()
        rule.waitForIdle()
        assertNotNull(startedId)

        val session = runBlocking { requireNotNull(workouts.observeWorkout(requireNotNull(startedId)).first()) }
        assertEquals(WeekVariant.LIGHT, session.summary.weekVariant)
        assertEquals(SessionLighteningMode.EASIER_SETS, session.summary.activeLighteningMode)
    }

    @Test
    fun lightenedActiveWorkoutHeroAndCancelSheetDisplayLavenderLampLabelAndFewerSetsBadges() {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            val activeWorkout = ActiveWorkoutState(
                workouts = workouts,
                bootCount = 1,
                timerClock = { 10_000L },
                setTimerSignals = NoTimerSignals,
                scope = scope,
                timerStore = NoopWorkoutTimerStore,
                preferencesStore = InMemoryWorkoutPreferencesStore(),
            )
            val sessionId = runBlocking {
                programs.saveProgram(
                    TrainingProgram(
                        id = 1,
                        name = "Базовая силовая",
                        alternatingWeeks = true,
                        days = listOf(
                            TrainingDay(
                                id = 10,
                                name = "День А",
                                exercises = listOf(
                                    TrainingExercise(101, "Жим штанги лёжа", 3, ExerciseGoal.Repetitions(8)),
                                    TrainingExercise(102, "Тяга в наклоне", 4, ExerciseGoal.Repetitions(10)),
                                ),
                            ),
                        ),
                    ),
                )
                val id = requireNotNull(
                    workouts.startWorkout(dayId = 10L, activeLighteningMode = SessionLighteningMode.FEWER_SETS),
                )
                val session = requireNotNull(workouts.observeWorkout(id).first())
                // Log 2 sets on ex 0 (done under FEWER_SETS: 3 -> 2) and 1 set on ex 1 (4 -> 3)
                workouts.logSet(id, session.exercises[0], LoggedSet(1, SetResult.WeightAndReps(60.0, 8)))
                workouts.logSet(id, session.exercises[0], LoggedSet(2, SetResult.WeightAndReps(60.0, 8)))
                workouts.logSet(id, session.exercises[1], LoggedSet(1, SetResult.WeightAndReps(50.0, 10)))
                id
            }
            activeWorkout.open(sessionId)
            activeWorkout.selectExercise(1)
            val viewModel = HomeViewModel(programs, workouts, activeWorkout)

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

            // Hero card displays paired Heavy + Lightened lamps and "Тяжёлая неделя · Облегчена"
            rule.onNodeWithTag("home-active-hero-card").assertIsDisplayed()
            rule.onNode(
                hasAnyAncestor(hasTestTag("home-active-hero-card")) and hasText("Тяжёлая неделя · Облегчена"),
                useUnmergedTree = true,
            ).assertIsDisplayed()
            rule.onNodeWithContentDescription("Разовое облегчение").assertIsDisplayed()
            rule.onNodeWithTag("home-readiness-card").assertDoesNotExist()

            // Active day preview badges reflect FEWER_SETS reduced plan (2/2 ✓, 1/3 · сейчас)
            rule.onNodeWithTag("home-day-exercises").performScrollTo()
            rule.onNodeWithText("2/2 ✓").performScrollTo().assertIsDisplayed()
            rule.onNodeWithText("1/3 · сейчас").performScrollTo().assertIsDisplayed()

            // Cancel sheet shows paired Heavy + Lightened lamps and "Облегчена"
            rule.onNodeWithTag("home-hero-cancel-button").performScrollTo().performClick()
            rule.waitForIdle()
            rule.onNodeWithTag("home-cancel-workout-sheet").assertIsDisplayed()
            rule.onNode(
                hasAnyAncestor(hasTestTag("home-cancel-workout-sheet")) and hasText("Облегчена"),
                useUnmergedTree = true,
            ).assertIsDisplayed()
            rule.onNodeWithText("Оставить тренировку").performClick()
            rule.waitForIdle()

            // Turning active mode off after logging lightened sets preserves sticky lavender indicator on Hero & Cancel sheet
            runBlocking { workouts.setSessionLighteningMode(sessionId, null) }
            rule.waitUntil(timeoutMillis = 3_000) {
                rule.onAllNodes(hasText("1/4 · сейчас")).fetchSemanticsNodes().isNotEmpty()
            }
            rule.onNode(
                hasAnyAncestor(hasTestTag("home-active-hero-card")) and hasText("Тяжёлая неделя · Облегчена"),
                useUnmergedTree = true,
            ).assertIsDisplayed()
            rule.onNodeWithContentDescription("Разовое облегчение").assertIsDisplayed()
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun lightWeekAndRegularLightenedHeroCardsRenderCombinedAndStandaloneIndicatorsAndNonAlternatingEasedCta() {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val preferences = InMemoryWorkoutPreferencesStore(WorkoutPreferences(readinessCheckInEnabled = true))
        runBlocking {
            programs.saveProgram(
                TrainingProgram(
                    id = 1,
                    name = "Базовая",
                    alternatingWeeks = false,
                    days = listOf(
                        TrainingDay(10, "День А", listOf(TrainingExercise(101, "Жим", 4, ExerciseGoal.Repetitions(8)))),
                    ),
                ),
            )
            programs.saveProgram(
                TrainingProgram(
                    id = 2,
                    name = "Чередующаяся",
                    alternatingWeeks = true,
                    days = listOf(
                        TrainingDay(20, "Верх", listOf(TrainingExercise(201, "Тяга", 4, ExerciseGoal.Repetitions(10)))),
                    ),
                ),
            )
            programs.selectProgram(1L)
        }
        val viewModel = HomeViewModel(programs = programs, workouts = workouts, preferencesStore = preferences)

        rule.setContent {
            FittyTheme {
                HomeScreen(viewModel = viewModel, onCreateProgram = {}, onPrograms = {}, onWorkout = {})
            }
        }
        rule.waitForIdle()

        // Non-alternating eased CTA is "Начать облегчённую" and starts a REGULAR + FEWER_SETS workout
        rule.onNodeWithTag("home-readiness-tired-button").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("home-start-workout-button").assertIsDisplayed().assertTextEquals("Начать облегчённую").performClick()
        rule.waitForIdle()

        // Regular + lightened Hero shows standalone "Облегчена" and lavender lamp only
        rule.onNodeWithTag("home-active-hero-card").performScrollTo().assertIsDisplayed()
        rule.onNode(
            hasAnyAncestor(hasTestTag("home-active-hero-card")) and hasText("Облегчена"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        rule.onNodeWithContentDescription("Разовое облегчение").assertIsDisplayed()
        rule.onNodeWithContentDescription("Тяжёлая неделя").assertDoesNotExist()
        rule.onNodeWithContentDescription("Лёгкая неделя").assertDoesNotExist()

        // Cancel regular session, switch to alternating program, start planned LIGHT + EASIER_SETS session
        val activeId = runBlocking { requireNotNull(workouts.inProgressWorkout.first()).id }
        runBlocking {
            workouts.cancelWorkout(activeId)
            programs.selectProgram(2L)
            workouts.startWorkout(
                dayId = 20L,
                weekVariant = TrainingWeekVariant.LIGHT,
                activeLighteningMode = SessionLighteningMode.EASIER_SETS,
            )
        }
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodes(hasText("Лёгкая неделя · Облегчена"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Planned light + lightened Hero & Cancel sheet show paired light + lavender lamps
        rule.onNode(
            hasAnyAncestor(hasTestTag("home-active-hero-card")) and hasText("Лёгкая неделя · Облегчена"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        rule.onNode(
            hasAnyAncestor(hasTestTag("home-active-hero-card")) and hasContentDescription("Лёгкая неделя"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        rule.onNode(
            hasAnyAncestor(hasTestTag("home-active-hero-card")) and hasContentDescription("Разовое облегчение"),
            useUnmergedTree = true,
        ).assertIsDisplayed()

        rule.onNodeWithTag("home-hero-cancel-button").performClick()
        rule.waitForIdle()
        rule.onNode(
            hasAnyAncestor(hasTestTag("home-cancel-workout-sheet")) and hasText("Облегчена"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        rule.onNode(
            hasAnyAncestor(hasTestTag("home-cancel-workout-sheet")) and hasContentDescription("Лёгкая неделя"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        rule.onNode(
            hasAnyAncestor(hasTestTag("home-cancel-workout-sheet")) and hasContentDescription("Разовое облегчение"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
    }

    private object NoTimerSignals : SetTimerSignalScheduler {
        override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
        override fun cancel(token: String) = Unit
        override fun cancelWorkout(workoutId: Long) = Unit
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
