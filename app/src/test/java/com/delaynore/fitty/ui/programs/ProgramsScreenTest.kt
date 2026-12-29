package com.delaynore.fitty.ui.programs

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.FakeExerciseCatalogRepository
import com.delaynore.fitty.data.programs.FakeProgramsRepository
import com.delaynore.fitty.data.programs.ProgramSelection
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.InProgressWorkout
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseOverridableProperties
import com.delaynore.fitty.domain.ExerciseVariant
import com.delaynore.fitty.domain.Movement
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.VariantOverrides
import com.delaynore.fitty.domain.VariantPropertyOverride
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.flow.first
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
        var createClicked = false

        rule.setContent {
            FittyTheme {
                ProgramsContent(
                    state = ProgramsUiState(programs = emptyList()),
                    onBack = {},
                    onCreate = { createClicked = true },
                    onOpenProgram = {},
                    onSelect = {},
                    onToggleExpanded = {},
                    onRequestDelete = {},
                    onConfirmSwitch = {},
                    onDismissSwitch = {},
                    onConfirmDelete = {},
                    onDismissDelete = {},
                )
            }
        }

        rule.onNodeWithText("Пока нет программ").assertIsDisplayed()
        rule.onNodeWithText("+ Создать программу").assertIsDisplayed().performClick()
        rule.runOnIdle { assertTrue(createClicked) }
    }

    @Test
    fun centerZoneTogglesInlineAccordionWithDaysAndTargets() {
        val program = ProgramSelection(
            id = 1L,
            name = "Силовая",
            selected = true,
            days = listOf(
                TrainingDay(
                    id = 10L,
                    name = "День A",
                    exercises = listOf(
                        TrainingExercise(
                            id = 100L,
                            name = "Жим лёжа",
                            recommendedSets = 4,
                            goal = ExerciseGoal.Repetitions(8, 10),
                        ),
                    ),
                ),
            ),
        )
        var uiState by mutableStateOf(ProgramsUiState(programs = listOf(program)))

        rule.setContent {
            FittyTheme {
                ProgramsContent(
                    state = uiState,
                    onBack = {},
                    onCreate = {},
                    onOpenProgram = {},
                    onSelect = {},
                    onToggleExpanded = { id ->
                        val next = if (id in uiState.expandedProgramIds) {
                            uiState.expandedProgramIds - id
                        } else {
                            uiState.expandedProgramIds + id
                        }
                        uiState = uiState.copy(expandedProgramIds = next)
                    },
                    onRequestDelete = {},
                    onConfirmSwitch = {},
                    onDismissSwitch = {},
                    onConfirmDelete = {},
                    onDismissDelete = {},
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
    fun switchDuringRunningWorkoutRequiresConfirmationAndTriggersConfirm() {
        val programA = ProgramSelection(
            id = 1L,
            name = "Программа A",
            selected = true,
            days = listOf(TrainingDay(10L, "День 1", emptyList())),
        )
        val programB = ProgramSelection(
            id = 2L,
            name = "Программа B",
            selected = false,
            days = listOf(TrainingDay(20L, "День 2", emptyList())),
        )
        var uiState by mutableStateOf(
            ProgramsUiState(
                programs = listOf(programA, programB),
                inProgressWorkout = InProgressWorkout(
                    id = 50L,
                    dayName = "День 1",
                    setCount = 1,
                    programId = 1L,
                    programName = "Программа A",
                ),
            ),
        )
        var confirmed = 0

        rule.setContent {
            FittyTheme {
                ProgramsContent(
                    state = uiState,
                    onBack = {},
                    onCreate = {},
                    onOpenProgram = {},
                    onSelect = { id ->
                        if (id == programB.id) {
                            uiState = uiState.copy(
                                switchConfirmation = ProgramSwitchConfirmation(
                                    programId = programB.id,
                                    programName = programB.name,
                                    activeWorkoutProgramName = programA.name,
                                    activeWorkoutDayName = "День 1",
                                ),
                            )
                        }
                    },
                    onToggleExpanded = {},
                    onRequestDelete = {},
                    onConfirmSwitch = {
                        confirmed += 1
                        uiState = uiState.copy(switchConfirmation = null)
                    },
                    onDismissSwitch = { uiState = uiState.copy(switchConfirmation = null) },
                    onConfirmDelete = {},
                    onDismissDelete = {},
                )
            }
        }

        rule.onNodeWithText("Идёт тренировка").assertIsDisplayed()
        rule.onNodeWithContentDescription("Выбрать программу «Программа B»").performClick()
        rule.onNodeWithText("Переключить программу?").assertIsDisplayed()
        rule.onNodeWithText("Переключить на «Программа B»").performClick()
        rule.runOnIdle { assertEquals(1, confirmed) }
    }

    @Test
    fun menuOpensEditAndDeleteSheetWithHistoryAndRunningWarning() {
        val programA = ProgramSelection(
            id = 1L,
            name = "Программа A",
            selected = true,
            days = listOf(TrainingDay(10L, "День 1", emptyList())),
        )
        val programB = ProgramSelection(
            id = 2L,
            name = "Программа B",
            selected = false,
            days = listOf(TrainingDay(20L, "День 2", emptyList())),
        )
        var uiState by mutableStateOf(ProgramsUiState(programs = listOf(programA, programB)))
        var openedProgramId: Long? = null

        rule.setContent {
            FittyTheme {
                ProgramsContent(
                    state = uiState,
                    onBack = {},
                    onCreate = {},
                    onOpenProgram = { openedProgramId = it },
                    onSelect = {},
                    onToggleExpanded = {},
                    onRequestDelete = { id ->
                        uiState = uiState.copy(
                            deleteConfirmation = ProgramDeleteConfirmation(
                                programId = id,
                                programName = "Программа A",
                                dayCount = 1,
                                exerciseCount = 0,
                                completedWorkoutsCount = 1,
                                nextActiveProgramName = "Программа B",
                                hasRunningWorkout = true,
                            ),
                        )
                    },
                    onConfirmSwitch = {},
                    onDismissSwitch = {},
                    onConfirmDelete = {
                        uiState = uiState.copy(
                            programs = listOf(programB.copy(selected = true)),
                            deleteConfirmation = null,
                        )
                    },
                    onDismissDelete = { uiState = uiState.copy(deleteConfirmation = null) },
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

    @Test
    fun displaysAndUpdatesPlannedMovementCoverageForSelectedVariants() {
        val bench = Exercise.BuiltIn(
            id = "bench",
            name = "Жим лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
            defaultProperties = ExerciseOverridableProperties(
                additionalMovements = setOf(MovementSelection.Specific(Movement.ELBOW_EXTENSION)),
            ),
            namedVariants = listOf(
                ExerciseVariant.Named.BuiltIn(
                    id = "bench:incline",
                    name = "На наклонной",
                    defaultOverrides = VariantOverrides(
                        additionalMovements = VariantPropertyOverride.Overridden(
                            setOf(MovementSelection.Specific(Movement.TRUNK_EXTENSION)),
                        ),
                    ),
                ),
            ),
        )
        val row = Exercise.BuiltIn(
            id = "row",
            name = "Тяга в наклоне",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PULL),
        )
        val unclassified = Exercise.Custom(
            id = "custom:1",
            name = "Своё упражнение",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        )

        val catalog = FakeExerciseCatalogRepository().apply {
            builtInDomainExercises.value = listOf(bench, row)
            customDomainExercises.value = listOf(unclassified)
        }
        val programs = FakeProgramsRepository()
        runBlocking {
            programs.saveProgram(
                TrainingProgram(
                    id = 0L,
                    name = "Силовая",
                    days = listOf(
                        TrainingDay(
                            id = 0L,
                            name = "День A",
                            exercises = listOf(
                                TrainingExercise(
                                    id = 0L,
                                    name = "Жим лёжа — На наклонной",
                                    recommendedSets = 4,
                                    goal = null,
                                    catalogExerciseId = "bench",
                                    catalogVariantId = "bench:incline",
                                ),
                            ),
                        ),
                    ),
                ),
            )
            programs.saveProgram(
                TrainingProgram(
                    id = 0L,
                    name = "Без разметки",
                    days = listOf(
                        TrainingDay(
                            id = 0L,
                            name = "День B",
                            exercises = listOf(
                                TrainingExercise(
                                    id = 0L,
                                    name = "Своё упражнение",
                                    recommendedSets = 3,
                                    goal = null,
                                    catalogExerciseId = "custom:1",
                                    catalogVariantId = "custom:1:base",
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }
        val viewModel = ProgramsViewModel(programs, FakeWorkoutsRepository(), catalog)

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

        rule.onNodeWithText("Силовая").assertIsDisplayed()
        rule.onNodeWithText("Жимы").assertIsDisplayed()
        rule.onNodeWithText("Движения корпуса · доп.").assertIsDisplayed()
        rule.onNodeWithText("Изолированные движения · доп.").assertDoesNotExist()
        rule.onNodeWithText("Без разметки").assertIsDisplayed()

        // Replace named variant with base variant and add row -> coverage updates reactively
        val savedProgram = runBlocking { programs.allPrograms.first().first { it.name == "Силовая" } }
        runBlocking {
            programs.saveProgram(
                savedProgram.toProgram().copy(
                    days = listOf(
                        savedProgram.days.first().copy(
                            exercises = listOf(
                                TrainingExercise(
                                    id = 0L,
                                    name = "Жим лёжа",
                                    recommendedSets = 4,
                                    goal = null,
                                    catalogExerciseId = "bench",
                                    catalogVariantId = "bench:base",
                                ),
                                TrainingExercise(
                                    id = 0L,
                                    name = "Тяга в наклоне",
                                    recommendedSets = 4,
                                    goal = null,
                                    catalogExerciseId = "row",
                                    catalogVariantId = "row:base",
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }

        rule.onNodeWithText("Тяги").assertIsDisplayed()
        rule.onNodeWithText("Изолированные движения · доп.").assertIsDisplayed()
        rule.onNodeWithText("Движения корпуса · доп.").assertDoesNotExist()
    }
}
