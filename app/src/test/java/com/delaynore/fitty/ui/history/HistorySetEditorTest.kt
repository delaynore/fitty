package com.delaynore.fitty.ui.history

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.domain.HistorySetDraft
import com.delaynore.fitty.ui.theme.FittyTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class HistorySetEditorTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun weightAndRepsEditorUpdatesFieldsPreviewValidatesAndSavesLastVisibleValue() {
        val set = LoggedSet(position = 1, result = SetResult.WeightAndReps(weightKg = 80.0, repetitions = 8), id = 10L)
        val exercise = WorkoutExercise(
            id = 1L,
            name = "Жим лёжа",
            sets = listOf(set),
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        var saved: HistorySetDraft? = null

        compose.setContent {
            FittyTheme {
                HistorySetEditor(
                    exercise = exercise,
                    set = set,
                    lastSet = false,
                    saving = false,
                    error = null,
                    onDismiss = {},
                    onClearError = {},
                    onSave = { draft, _, _ -> saved = draft },
                    onDeleteSet = {},
                    onDeleteWorkout = {},
                )
            }
        }

        compose.onNodeWithTag("history-set-weight").assertTextContains("80")
        compose.onNodeWithTag("history-set-repetitions").assertTextContains("8")
        compose.onNodeWithText("Сохранить").assertIsEnabled()

        compose.onNodeWithContentDescription("Вес, кг, +2,5").performClick()
        compose.onNodeWithTag("history-set-weight").assertTextContains("82,5")
        compose.onNodeWithContentDescription("Повторения, +1").performClick()
        compose.onNodeWithTag("history-set-repetitions").assertTextContains("9")
        compose.onNodeWithTag("history-set-exercise-total").assertTextContains("742,5", substring = true)

        compose.onNodeWithTag("history-set-weight").performTextClearance()
        compose.onNodeWithText("Сохранить").assertIsNotEnabled()
        compose.onNodeWithTag("history-set-weight").performTextInput("85.25")
        compose.onNodeWithText("Сохранить").assertIsEnabled()
        compose.onNodeWithText("Сохранить").performClick()

        assertEquals(SetResult.WeightAndReps(85.25, 9), saved?.result())
    }

    @Test
    fun repsEditorUsesSingleMeasureCapsuleWithUnitAndQuickSteps() {
        val set = LoggedSet(position = 1, result = SetResult.Reps(repetitions = 12), id = 11L)
        val exercise = WorkoutExercise(
            id = 2L,
            name = "Подтягивания",
            sets = listOf(set),
            type = ExerciseType.REPS,
        )
        var saved: HistorySetDraft? = null

        compose.setContent {
            FittyTheme {
                HistorySetEditor(
                    exercise = exercise,
                    set = set,
                    lastSet = false,
                    saving = false,
                    error = null,
                    onDismiss = {},
                    onClearError = {},
                    onSave = { draft, _, _ -> saved = draft },
                    onDeleteSet = {},
                    onDeleteWorkout = {},
                )
            }
        }

        compose.onNodeWithTag("history-set-repetitions").assertTextContains("12")
        compose.onNodeWithText("повт.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Повторения, +2").performClick()
        compose.onNodeWithTag("history-set-repetitions").assertTextContains("14")
        compose.onNodeWithTag("history-set-exercise-total").assertTextContains("14", substring = true)

        compose.onNodeWithTag("history-set-repetitions").performTextClearance()
        compose.onNodeWithText("Сохранить").assertIsNotEnabled()
        compose.onNodeWithTag("history-set-repetitions").performTextInput("15")
        compose.onNodeWithText("Сохранить").assertIsEnabled()
        compose.onNodeWithText("Сохранить").performClick()

        assertEquals(SetResult.Reps(15), saved?.result())
    }

    @Test
    fun distanceEditorDefaultsUnitsAtThresholdAndConvertsWithoutRounding() {
        val set999 = LoggedSet(position = 1, result = SetResult.Distance(meters = 999.0), id = 12L)
        val setPrecision = LoggedSet(position = 2, result = SetResult.Distance(meters = 1_234.56789), id = 13L)
        val exercise = WorkoutExercise(
            id = 3L,
            name = "Бег",
            sets = listOf(set999, setPrecision),
            type = ExerciseType.DISTANCE,
        )
        var activeSet by mutableStateOf(set999)
        var saved: HistorySetDraft? = null

        compose.setContent {
            FittyTheme {
                HistorySetEditor(
                    exercise = exercise,
                    set = activeSet,
                    lastSet = false,
                    saving = false,
                    error = null,
                    onDismiss = {},
                    onClearError = {},
                    onSave = { draft, _, _ -> saved = draft },
                    onDeleteSet = {},
                    onDeleteWorkout = {},
                )
            }
        }

        compose.onNodeWithTag("history-distance-unit-toggle").assertIsDisplayed()
        compose.onNodeWithTag("history-distance-unit-m").assertIsSelected()
        compose.onNodeWithTag("history-set-distance").assertTextContains("999")
        compose.onNodeWithContentDescription("Дистанция, м, +10").assertIsDisplayed()

        activeSet = setPrecision
        compose.waitForIdle()

        compose.onNodeWithTag("history-distance-unit-km").assertIsSelected()
        compose.onNodeWithTag("history-set-distance").assertTextContains("1,23456789")
        compose.onNodeWithContentDescription("Дистанция, км, +0,5").assertIsDisplayed()

        compose.onNodeWithTag("history-distance-unit-m").performClick()
        compose.onNodeWithTag("history-distance-unit-m").assertIsSelected()
        compose.onNodeWithTag("history-set-distance").assertTextContains("1234,56789")

        compose.onNodeWithTag("history-distance-unit-km").performClick()
        compose.onNodeWithTag("history-distance-unit-km").assertIsSelected()
        compose.onNodeWithTag("history-set-distance").assertTextContains("1,23456789")

        compose.onNodeWithText("Сохранить").performClick()
        assertEquals(SetResult.Distance(1_234.56789), saved?.result())
    }

    @Test
    fun distanceEditorKeepsIncompleteInputAcrossUnitSwitchAndRetriesAfterSaveError() {
        val set = LoggedSet(position = 1, result = SetResult.Distance(meters = 1_000.0), id = 14L)
        val exercise = WorkoutExercise(
            id = 4L,
            name = "Гребля",
            sets = listOf(set),
            type = ExerciseType.DISTANCE,
        )
        var errorMessage by mutableStateOf<String?>(null)
        var saveCalls = 0

        compose.setContent {
            FittyTheme {
                HistorySetEditor(
                    exercise = exercise,
                    set = set,
                    lastSet = false,
                    saving = false,
                    error = errorMessage,
                    onDismiss = {},
                    onClearError = { errorMessage = null },
                    onSave = { _, _, _ ->
                        saveCalls++
                        if (saveCalls == 1) errorMessage = "Не удалось сохранить"
                    },
                    onDeleteSet = {},
                    onDeleteWorkout = {},
                )
            }
        }

        compose.onNodeWithTag("history-distance-unit-km").assertIsSelected()
        compose.onNodeWithTag("history-set-distance").performTextClearance()
        compose.onNodeWithTag("history-set-distance").performTextInput("1,")
        compose.onNodeWithText("Сохранить").assertIsNotEnabled()

        compose.onNodeWithTag("history-distance-unit-m").performClick()
        compose.onNodeWithTag("history-set-distance").assertTextContains("1,")
        compose.onNodeWithText("Сохранить").assertIsNotEnabled()

        compose.onNodeWithTag("history-set-distance").performTextInput("5")
        compose.onNodeWithText("Сохранить").assertIsEnabled()
        compose.onNodeWithText("Сохранить").performClick()

        compose.onNodeWithText("Не удалось сохранить").assertIsDisplayed()
        compose.onNodeWithTag("history-set-distance").assertTextContains("1,5")
        compose.onNodeWithText("Сохранить").performClick()
        assertEquals(2, saveCalls)
    }
}
