package com.delaynore.fitty

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.programs.FakeProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.domain.DistanceDisplayUnit
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.ui.programs.ExerciseDraft
import com.delaynore.fitty.ui.programs.PendingExerciseUndo
import com.delaynore.fitty.ui.programs.ProgramEditorEvent
import com.delaynore.fitty.ui.programs.ProgramEditorViewModel
import com.delaynore.fitty.ui.programs.TrainingDayDraft
import com.delaynore.fitty.ui.programs.TrainingDayEditorContent
import com.delaynore.fitty.ui.programs.TrainingDayEditorScreen
import com.delaynore.fitty.ui.theme.FittyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TrainingDayEditorContentTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun draggingAtTheBottomEdgeScrollsToTheLastExercise() {
        val exercises = (1..30).map { ExerciseDraft(it.toLong(), "Упражнение $it") }
        val moves = mutableListOf<Pair<Long, Int>>()
        showEditor(exercises) { id, index -> moves.add(id to index) }

        val first = exercises.first()
        val handle = compose.onNodeWithContentDescription("Переместить «${first.name}»")
        val start = handle.fetchSemanticsNode().boundsInRoot.center
        val viewport = compose.onNodeWithTag("day-editor-scroll").fetchSemanticsNode().boundsInRoot
        val addExercise = compose.onAllNodesWithText("Добавить упражнение")
        check(addExercise.fetchSemanticsNodes().none { it.boundsInRoot.height > 0f })
        val root = compose.onRoot()
        root.performTouchInput {
            down(start)
            moveTo(start.copy(y = viewport.bottom - 4f))
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            addExercise.fetchSemanticsNodes().any { it.boundsInRoot.height > 0f }
        }
        root.performTouchInput { up() }
        compose.runOnIdle { assertEquals(listOf(first.id to exercises.lastIndex), moves) }
    }

    @Test
    fun draggingMovesBothRowsBeforeCommittingTheNewPosition() {
        val exercises = (1..3).map { ExerciseDraft(it.toLong(), "Exercise $it") }
        val moves = mutableListOf<Pair<Long, Int>>()
        showEditor(exercises, viewportHeight = 600.dp) { id, index -> moves.add(id to index) }
        val first = compose.onNodeWithContentDescription("Переместить «Exercise 1»")
        val last = compose.onNodeWithContentDescription("Переместить «Exercise 3»")
        val firstBounds = first.fetchSemanticsNode().boundsInRoot
        val firstY = firstBounds.center.y
        val start = last.fetchSemanticsNode().boundsInRoot.center
        val root = compose.onRoot()

        root.performTouchInput {
            down(start)
            // Move past the first row's midpoint after the drag consumes touch slop.
            moveTo(start.copy(y = firstBounds.top))
        }
        assertTrue(last.fetchSemanticsNode().boundsInRoot.center.y < (start.y + firstY) / 2)
        assertTrue(first.fetchSemanticsNode().boundsInRoot.center.y > firstY)
        compose.runOnIdle { assertTrue(moves.isEmpty()) }
        root.performTouchInput { up() }
        compose.runOnIdle { assertEquals(listOf(3L to 0), moves) }
    }

    @Test
    fun talkBackActionsReorderExercises() {
        val exercises = (1..3).map { ExerciseDraft(it.toLong(), "Exercise $it") }
        val moves = mutableListOf<Pair<Long, Int>>()
        showEditor(exercises) { id, index -> moves.add(id to index) }

        val middleHandle = compose.onNodeWithContentDescription("Переместить «Exercise 2»").fetchSemanticsNode()
        val actions = middleHandle.config[SemanticsActions.CustomActions]
        assertTrue(actions.first { it.label == "Переместить выше" }.action())
        assertTrue(actions.first { it.label == "Переместить ниже" }.action())

        compose.runOnIdle { assertEquals(listOf(2L to 0, 2L to 2), moves) }
    }

    @Test
    fun startingDragAutoCollapsesExpandedExercise() {
        val exercises = listOf(
            ExerciseDraft(1L, "Жим лёжа", sets = "3", target = "8"),
            ExerciseDraft(2L, "Присед", sets = "3", target = "8"),
        )
        showEditor(exercises)

        compose.onNodeWithText("Жим лёжа").performClick()
        compose.onNodeWithTag("recommendation-repetitions").assertExists()

        val firstHandle = compose.onNodeWithContentDescription("Переместить «Жим лёжа»")
        val start = firstHandle.fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput {
            down(start)
            moveBy(androidx.compose.ui.geometry.Offset(0f, 30f))
            up()
        }

        compose.onNodeWithTag("recommendation-repetitions").assertDoesNotExist()
    }

    @Test
    fun replaceAndUndoExerciseActionsWorkInExpandedCard() {
        val day = mutableStateOf(
            TrainingDayDraft(
                id = 1L,
                name = "День А",
                exercises = listOf(
                    ExerciseDraft(1L, "Жим лёжа", sets = "3", target = "8", catalogExerciseId = "bench"),
                    ExerciseDraft(2L, "Присед", sets = "3", target = "8", catalogExerciseId = "squat"),
                ),
            ),
        )
        val expandedId = mutableStateOf<Long?>(1L)
        val pendingUndo = mutableStateOf<PendingExerciseUndo?>(null)
        var replaceRequestedFor: Long? = null

        compose.setContent {
            FittyTheme {
                TrainingDayEditorContent(
                    day = day.value,
                    expandedExerciseId = expandedId.value,
                    pendingExerciseUndo = pendingUndo.value,
                    showErrors = false,
                    onBack = {},
                    onPickExercise = { replaceRequestedFor = it },
                    onDayNameChange = {},
                    onToggleExercise = { id -> expandedId.value = if (expandedId.value == id) null else id },
                    onCollapseExercise = { expandedId.value = null },
                    onChangeExercise = { _, _ -> },
                    onDeleteExercise = { id ->
                        val idx = day.value.exercises.indexOfFirst { it.id == id }
                        val removed = day.value.exercises[idx]
                        day.value = day.value.copy(exercises = day.value.exercises.filterNot { it.id == id })
                        expandedId.value = null
                        pendingUndo.value = PendingExerciseUndo(1L, removed, idx, token = 1L, deadlineMillis = Long.MAX_VALUE)
                    },
                    onRestoreExercise = {
                        val undo = pendingUndo.value ?: return@TrainingDayEditorContent
                        val updated = day.value.exercises.toMutableList()
                        updated.add(undo.index, undo.exercise)
                        day.value = day.value.copy(exercises = updated)
                        pendingUndo.value = null
                    },
                    onMoveExercise = { _, _ -> },
                    onSave = {},
                )
            }
        }

        compose.onNodeWithText("⇄ Заменить упражнение").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1L, replaceRequestedFor) }

        compose.onNodeWithContentDescription("Удалить упражнение «Жим лёжа»").performScrollTo().performClick()
        compose.onNodeWithText("Жим лёжа").assertDoesNotExist()
        compose.onNodeWithText("Отменить").assertIsDisplayed().performClick()
        compose.onNodeWithText("Жим лёжа").assertIsDisplayed()
    }

    @Test
    fun editedTargetAppearsOnTheCollapsedExercise() {
        showEditor(listOf(ExerciseDraft(1, "Pulldown", sets = "3", target = "8")))
        compose.onNodeWithText("3 × 8").assertIsDisplayed()
        compose.onNodeWithTag("recommendation-repetitions").assertDoesNotExist()
        compose.onNodeWithText("Pulldown").performClick()
        compose.onNodeWithTag("recommendation-repetitions").performScrollTo().performTextReplacement("10")
        compose.onNodeWithText("3 × 10").performClick()
        compose.onNodeWithTag("recommendation-repetitions").assertDoesNotExist()
        compose.onNodeWithText("3 × 10").assertIsDisplayed()
    }

    @Test
    fun restoredDayScreenSelectsTheRouteDayWithoutRequestingNavigation() {
        val previousDay = TrainingDay(1, "День A", emptyList())
        val routeDay = TrainingDay(2, "День B", emptyList())
        val editor = ProgramEditorViewModel(FakeProgramsRepository(), { 0L }, FakeWorkoutsRepository())
        editor.openEditor(TrainingProgram(1, "Strength", listOf(previousDay, routeDay)))
        editor.openDay(previousDay.id)
        editor.consumeEvent(ProgramEditorEvent.OpenDay(previousDay.id))
        editor.finishDay()

        compose.setContent {
            FittyTheme {
                TrainingDayEditorScreen(
                    viewModel = editor,
                    dayId = routeDay.id,
                    onMissingDay = { error("The route day is in the draft") },
                    onBack = {},
                    onPickExercise = {},
                )
            }
        }

        compose.onNodeWithText(routeDay.name).assertIsDisplayed()
        compose.runOnIdle {
            val state = editor.uiState.value
            assertEquals(routeDay.id, state.editingDayId)
            assertFalse(state.showDayErrors)
            assertNull(state.pendingEvent)
        }
    }

    @Test
    fun invalidDurationGoalCanBeCollapsedAndOpenedAgain() {
        val day = TrainingDay(1, "A", listOf(TrainingExercise(1, "Plank", null, null, type = ExerciseType.DURATION)))
        val editor = ProgramEditorViewModel(FakeProgramsRepository(), { 0L }, FakeWorkoutsRepository())
        editor.openEditor(TrainingProgram(1, "Strength", listOf(day)))
        editor.openDay(day.id)
        var finished = false
        compose.setContent {
            FittyTheme {
                TrainingDayEditorScreen(
                    viewModel = editor,
                    dayId = day.id,
                    onMissingDay = { error("The route day is in the draft") },
                    onBack = { finished = true },
                    onPickExercise = {},
                )
            }
        }

        compose.onNodeWithText("Plank").performClick()
        val goal = compose.onNodeWithTag("recommendation-duration")
        compose.runOnIdle { editor.changeExercise(1L) { it.copy(target = "0") } }
        compose.onNodeWithText("Сохранить день").performClick()
        compose.runOnIdle { assertFalse(finished) }
        goal.assertExists()
        compose.onNodeWithText("Plank").performClick()
        goal.assertDoesNotExist()
        compose.onNodeWithText("Plank").performClick()
        goal.assertExists()
    }

    @Test
    fun preset8To12LiveLightRecalculationCursorStabilityAndResetToRule() {
        val day = TrainingDay(
            id = 1L,
            name = "Грудь",
            exercises = listOf(
                TrainingExercise(1L, "Жим лёжа", recommendedSets = 3, goal = ExerciseGoal.Repetitions(6), type = ExerciseType.WEIGHT_AND_REPS),
            ),
        )
        val editor = ProgramEditorViewModel(FakeProgramsRepository(), { 0L }, FakeWorkoutsRepository())
        editor.openEditor(TrainingProgram(1L, "Силовая", listOf(day), alternatingWeeks = true, lightWeekRule = LightWeekRule.EASIER_SETS))
        editor.openDay(day.id)
        editor.toggleExerciseExpanded(1L)

        compose.setContent {
            FittyTheme {
                TrainingDayEditorScreen(
                    viewModel = editor,
                    dayId = day.id,
                    onMissingDay = {},
                    onBack = {},
                    onPickExercise = {},
                )
            }
        }

        // Preset 8-12 updates heavy DraftTextField AND live auto-recalculates light DraftTextField to 6-10
        compose.onNodeWithTag("preset-8-12-heavy").performScrollTo().performClick()
        compose.onNodeWithTag("heavy-range-min").assertTextContains("8")
        compose.onNodeWithTag("heavy-range-max").assertTextContains("12")
        compose.onNodeWithTag("light-range-min").assertTextContains("6")
        compose.onNodeWithTag("light-range-max").assertTextContains("10")

        // Typing multi-digit number in heavy range keeps cursor stable while light auto-recalculates live
        val heavyMin = compose.onNodeWithTag("heavy-range-min")
        heavyMin.performScrollTo().performTextReplacement("1")
        heavyMin.performSemanticsAction(SemanticsActions.SetSelection) { select ->
            val _ = select(1, 1, false)
        }
        heavyMin.performTextInput("0")
        heavyMin.assertTextContains("10")
        heavyMin.assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(2)))
        compose.onNodeWithTag("light-range-min").assertTextContains("8")

        // Manual override on light side shows Reset chip; clicking Reset recalculates back to rule
        val lightMin = compose.onNodeWithTag("light-range-min")
        lightMin.performScrollTo().performTextReplacement("7")
        compose.onNodeWithText("↺ Сбросить к правилу").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("light-range-min").assertTextContains("8")
        compose.onNodeWithText("↺ Сбросить к правилу").assertDoesNotExist()
    }

    @Test
    fun durationStepperAndNoneModeUpdateDraftTextField() {
        val day = TrainingDay(
            id = 1L,
            name = "Кор",
            exercises = listOf(TrainingExercise(1L, "Планка", recommendedSets = 3, goal = null, type = ExerciseType.DURATION)),
        )
        val editor = ProgramEditorViewModel(FakeProgramsRepository(), { 0L }, FakeWorkoutsRepository())
        editor.openEditor(TrainingProgram(1L, "Силовая", listOf(day)))
        editor.openDay(day.id)
        editor.toggleExerciseExpanded(1L)

        compose.setContent {
            FittyTheme {
                TrainingDayEditorScreen(
                    viewModel = editor,
                    dayId = day.id,
                    onMissingDay = {},
                    onBack = {},
                    onPickExercise = {},
                )
            }
        }

        val durationField = compose.onNodeWithTag("recommendation-duration")
        compose.onNodeWithTag("duration-plus-heavy").performScrollTo().performClick()
        durationField.assertTextContains("00:05")
        compose.onNodeWithTag("duration-plus-heavy").performClick()
        durationField.assertTextContains("00:10")
        compose.onNodeWithTag("duration-minus-heavy").performClick()
        durationField.assertTextContains("00:05")
        compose.onNodeWithTag("duration-none-heavy").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals("", editor.uiState.value.editingDay!!.exercises.single().target)
        }
    }

    @Test
    fun distanceLightUnitToggleUpdatesDisplayedValueWithoutManualOverride() {
        val day = TrainingDay(
            id = 1L,
            name = "Кардио",
            exercises = listOf(
                TrainingExercise(
                    id = 1L,
                    name = "Бег",
                    recommendedSets = 1,
                    goal = ExerciseGoal.Distance(1000.0),
                    type = ExerciseType.DISTANCE,
                    progressionEnabled = true,
                ),
            ),
        )
        val editor = ProgramEditorViewModel(FakeProgramsRepository(), { 0L }, FakeWorkoutsRepository())
        editor.openEditor(TrainingProgram(1L, "Бег", listOf(day), alternatingWeeks = true, lightWeekRule = LightWeekRule.EASIER_SETS))
        editor.openDay(day.id)
        editor.toggleExerciseExpanded(1L)

        compose.setContent {
            FittyTheme {
                TrainingDayEditorScreen(
                    viewModel = editor,
                    dayId = day.id,
                    onMissingDay = {},
                    onBack = {},
                    onPickExercise = {},
                )
            }
        }

        compose.onNodeWithTag("light-target").performScrollTo().assertTextContains("800")
        compose.onNodeWithTag("distance-unit-km-light").performScrollTo().performClick()
        compose.onNodeWithTag("light-target").assertTextContains("0,8")
        compose.runOnIdle {
            val ex = editor.uiState.value.editingDay!!.exercises.single()
            assertFalse(ex.lightManualOverride)
            assertEquals(DistanceDisplayUnit.KILOMETERS, ex.lightDistanceUnit)
        }
    }

    @Test
    fun savingWithCollapsedInvalidFirstCardExpandsAndScrollsToItAndMarksSecondWithPill() {
        val exercises = listOf(
            TrainingExercise(1L, "Упражнение 1", recommendedSets = 3, goal = ExerciseGoal.Repetitions(8, 12)),
            TrainingExercise(2L, "Упражнение 2", recommendedSets = 3, goal = ExerciseGoal.Repetitions(8, 12)),
            TrainingExercise(3L, "Упражнение 3", recommendedSets = 3, goal = ExerciseGoal.Repetitions(8, 12)),
        )
        val day = TrainingDay(1L, "День А", exercises)
        val editor = ProgramEditorViewModel(FakeProgramsRepository(), { 0L }, FakeWorkoutsRepository())
        editor.openEditor(TrainingProgram(1L, "Силовая", listOf(day), alternatingWeeks = true))
        editor.openDay(day.id)
        // Make #1 and #3 invalid, then collapse all
        editor.changeExercise(1L) { it.copy(target = "12", targetMax = "8") }
        editor.changeExercise(3L) { it.copy(sets = "100") }
        editor.collapseExercise()

        compose.setContent {
            FittyTheme {
                Box(Modifier.height(720.dp)) {
                    TrainingDayEditorScreen(
                        viewModel = editor,
                        dayId = day.id,
                        onMissingDay = {},
                        onBack = {},
                        onPickExercise = {},
                    )
                }
            }
        }

        // Scroll away from the first card before clicking Save to verify auto-scroll back to #1
        compose.onNodeWithText("Упражнение 3").performScrollTo()
        compose.onNodeWithText("Сохранить день").performClick()
        compose.runOnIdle {
            assertEquals(1L, editor.uiState.value.expandedExerciseId)
            assertTrue(editor.uiState.value.showDayErrors)
        }
        compose.onNodeWithText("«От» должно быть меньше «до»").assertIsDisplayed()
        compose.onNodeWithText("Лёгкая неделя: авторасчёт на паузе — исправь тяжёлую цель.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Проверь цель").performScrollTo().assertIsDisplayed()
    }

    private fun showEditor(
        exercises: List<ExerciseDraft>,
        viewportHeight: androidx.compose.ui.unit.Dp = 440.dp,
        onMove: (Long, Int) -> Unit = { _, _ -> },
    ) {
        val day = mutableStateOf(TrainingDayDraft(1, "Day A", exercises))
        val expandedId = mutableStateOf<Long?>(null)
        compose.setContent {
            FittyTheme {
                Box(Modifier.height(viewportHeight)) {
                    TrainingDayEditorContent(
                        day = day.value,
                        expandedExerciseId = expandedId.value,
                        showErrors = false,
                        onBack = {},
                        onPickExercise = {},
                        onDayNameChange = {},
                        onToggleExercise = { id -> expandedId.value = if (expandedId.value == id) null else id },
                        onCollapseExercise = { expandedId.value = null },
                        onChangeExercise = { id, change ->
                            day.value = day.value.copy(exercises = day.value.exercises.map {
                                if (it.id == id) change(it) else it
                            })
                        },
                        onDeleteExercise = {},
                        onMoveExercise = onMove,
                        onSave = {},
                    )
                }
            }
        }
    }
}
