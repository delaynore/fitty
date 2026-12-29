package com.delaynore.fitty.ui

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.AnnotatedString
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.FakeExerciseCatalogRepository
import com.delaynore.fitty.data.exercises.MuscleGroup
import com.delaynore.fitty.data.programs.FakeProgramsRepository
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.ui.exercises.ExerciseEditorScreen
import com.delaynore.fitty.ui.exercises.ExerciseEditorViewModel
import com.delaynore.fitty.ui.programs.ProgramEditorScreen
import com.delaynore.fitty.ui.programs.ProgramEditorViewModel
import com.delaynore.fitty.ui.theme.FittyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TextLimitsUiTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun undoAndRedoUpdateTheDraftOncePerEdit() {
        val changes = mutableListOf<String>()
        lateinit var input: DraftInput
        rule.setContent {
            input = rememberDraftInput("A", resetKey = null, onChange = { changes.add(it) })
            BasicTextField(
                state = input.state,
                inputTransformation = input.transformation,
                modifier = Modifier.testTag("draft"),
            )
        }

        rule.onNodeWithTag("draft").performTextReplacement("B")
        rule.runOnIdle { input.state.undoState.undo() }
        rule.runOnIdle { input.state.undoState.redo() }
        rule.runOnIdle { assertEquals(listOf("B", "A", "B"), changes) }
    }

    @Test
    fun programNameShowsCounterAtEightyPercentNormalizesNewlinesAndBlocksSaveOnOverflow() {
        val programs = FakeProgramsRepository()
        val editor = ProgramEditorViewModel(programs, { 0L }, FakeWorkoutsRepository())
        editor.openEditor(null)
        var saved = false

        rule.setContent {
            FittyTheme {
                ProgramEditorScreen(
                    viewModel = editor,
                    onBack = {},
                    onEditDay = {},
                    onSaved = { saved = true },
                )
            }
        }

        val nameField = rule.onNodeWithTag("program-name")
        nameField.performTextReplacement("a".repeat(47))
        rule.onNodeWithText("47 / 60").assertDoesNotExist()

        nameField.performTextReplacement("a".repeat(48))
        rule.onNodeWithText("48 / 60").assertIsDisplayed()

        nameField.performSemanticsAction(SemanticsActions.SetText) { setText ->
            assertEquals(true, setText(AnnotatedString("Сила\nВыносливость")))
            assertEquals("Сила Выносливость", editor.uiState.value.name)
        }

        nameField.performTextReplacement("а".repeat(61))
        rule.onNodeWithText("61 / 60").assertIsDisplayed()
        rule.onNodeWithText("Название не длиннее 60 символов").assertIsDisplayed()
        rule.onNodeWithText("Сохранить программу").assertIsEnabled().performClick()
        rule.runOnIdle {
            assertEquals(false, saved)
            assertEquals(true, editor.uiState.value.showProgramErrors)
            assertNull(editor.uiState.value.error)
        }
    }

    @Test
    fun techniqueFieldAlwaysShowsCounterAndSavesBlankAsNull() {
        val catalog = FakeExerciseCatalogRepository()
        val exercise = CatalogExercise(
            id = "custom:ex-1",
            name = "Жим",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryMuscle = MuscleGroup.CHEST,
            technique = "   ",
        )
        catalog.allExercises.value = listOf(exercise)
        val editor = ExerciseEditorViewModel(catalog)
        editor.open(exercise)

        rule.setContent {
            FittyTheme {
                ExerciseEditorScreen(viewModel = editor, onBack = {})
            }
        }

        rule.onNodeWithText("0 / 500").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Сохранить изменения").assertIsEnabled().performClick()
        rule.waitUntil(2_000) { editor.uiState.value.pendingEvent != null }
        rule.runOnIdle {
            assertNull(catalog.allExercises.value.single().technique)
        }
    }
}
