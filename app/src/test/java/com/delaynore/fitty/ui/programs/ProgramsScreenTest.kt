package com.delaynore.fitty.ui.programs

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.programs.FakeProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProgramsScreenTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun emptyStateShowsCreateButtonAndTriggersCallback() {
        val programs = FakeProgramsRepository()
        val workouts = FakeWorkoutsRepository()
        val viewModel = ProgramsViewModel(programs, workouts)
        var createClicked = false

        rule.setContent {
            FittyTheme {
                ProgramsScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onCreate = { createClicked = true },
                    onOpenProgram = {},
                    onSelected = {},
                )
            }
        }

        rule.onNodeWithText("Пока нет программ").assertIsDisplayed()
        rule.onNodeWithText("+ Создать программу").assertIsDisplayed().performClick()
        rule.runOnIdle { assertTrue(createClicked) }
    }

    @Test
    fun centerZoneTogglesInlineAccordionWithDaysAndTargets() {
        val programs = FakeProgramsRepository()
        runBlocking {
            programs.saveProgram(
                TrainingProgram(
                    id = 0,
                    name = "Силовая",
                    days = listOf(
                        TrainingDay(
                            id = 0,
                            name = "День A",
                            exercises = listOf(
                                TrainingExercise(
                                    id = 0,
                                    name = "Жим лёжа",
                                    recommendedSets = 4,
                                    goal = ExerciseGoal.Repetitions(8, 10),
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }
        val viewModel = ProgramsViewModel(programs, FakeWorkoutsRepository())

        rule.setContent {
            FittyTheme {
                ProgramsScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onCreate = {},
                    onOpenProgram = {},
                    onSelected = {},
                )
            }
        }

        rule.onNodeWithText("Жим лёжа").assertDoesNotExist()
        rule.onNodeWithText("Силовая").performClick()
        rule.onNodeWithText("Жим лёжа").assertIsDisplayed()
        rule.onNodeWithText("4 × 8–10").assertIsDisplayed()
        rule.onNodeWithText("Силовая").performClick()
        rule.onNodeWithText("Жим лёжа").assertDoesNotExist()
    }

    @Test
    fun switchDuringRunningWorkoutRequiresConfirmationAndPreservesWorkout() {
        val programs = FakeProgramsRepository()
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to WorkoutSession(
                    summary = WorkoutSummary(
                        id = 0L,
                        programName = "Программа A",
                        dayName = "День 1",
                        finishedAtMillis = null,
                        programId = 1L,
                    ),
                    exercises = emptyList(),
                ),
            ),
        )
        runBlocking {
            programs.saveProgram(
                TrainingProgram(id = 0, name = "Программа A", days = listOf(TrainingDay(0, "День 1", emptyList()))),
            )
            programs.saveProgram(
                TrainingProgram(id = 0, name = "Программа B", days = listOf(TrainingDay(0, "День 2", emptyList()))),
            )
            workouts.startWorkout(1L)
        }
        val viewModel = ProgramsViewModel(programs, workouts)
        var selectedCount = 0

        rule.setContent {
            FittyTheme {
                ProgramsScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onCreate = {},
                    onOpenProgram = {},
                    onSelected = { selectedCount += 1 },
                )
            }
        }

        rule.onNodeWithText("Идёт тренировка").assertIsDisplayed()
        rule.onNodeWithContentDescription("Выбрать программу «Программа B»").performClick()
        rule.onNodeWithText("Переключить программу?").assertIsDisplayed()
        rule.onNodeWithText("Переключить на «Программа B»").performClick()
        rule.runOnIdle { assertEquals(1, selectedCount) }
    }

    @Test
    fun menuOpensEditAndDeleteSheetWithHistoryAndRunningWarning() {
        val programs = FakeProgramsRepository()
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to WorkoutSession(
                    summary = WorkoutSummary(
                        id = 0L,
                        programName = "Программа A",
                        dayName = "День 1",
                        finishedAtMillis = null,
                        programId = 1L,
                    ),
                    exercises = emptyList(),
                ),
            ),
        )
        runBlocking {
            programs.saveProgram(
                TrainingProgram(id = 0, name = "Программа A", days = listOf(TrainingDay(0, "День 1", emptyList()))),
            )
            programs.saveProgram(
                TrainingProgram(id = 0, name = "Программа B", days = listOf(TrainingDay(0, "День 2", emptyList()))),
            )
            val completedId = requireNotNull(workouts.startWorkout(1L))
            workouts.finishWorkout(completedId)
            workouts.startWorkout(1L)
        }
        val viewModel = ProgramsViewModel(programs, workouts)
        var openedProgramId: Long? = null

        rule.setContent {
            FittyTheme {
                ProgramsScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onCreate = {},
                    onOpenProgram = { openedProgramId = it },
                    onSelected = {},
                )
            }
        }

        rule.onNodeWithContentDescription("Меню программы «Программа A»").performClick()
        rule.onNodeWithText("Редактировать").performClick()
        rule.runOnIdle { assertEquals(1L, openedProgramId) }

        rule.onNodeWithContentDescription("Меню программы «Программа A»").performClick()
        rule.onNodeWithText("Удалить").performClick()
        rule.onNodeWithText("Удалить программу?").assertIsDisplayed()
        rule.onNodeWithText("Завершённые тренировки в истории (1) сохранятся.").assertIsDisplayed()
        rule.onNodeWithText("После удаления активной на Главной станет программа «Программа B».").assertIsDisplayed()
        rule.onNodeWithText("Удалить программу").performClick()
        rule.onNodeWithText("Программа A").assertDoesNotExist()
        rule.onNodeWithText("Программа B").assertIsDisplayed()
    }
}
