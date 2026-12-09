package com.delaynore.fitty.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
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

        nameField.performTextReplacement("Сила\nВыносливость")
        rule.runOnIdle {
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
            id = "ex-1",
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
