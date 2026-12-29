package com.delaynore.fitty.ui.programs

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.ui.theme.FittyTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProgramEditorWeeksAndLoadTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun newProgramHidesRuleRowUntilAlternatingEnabledAndSheetSelectsRule() {
        var uiState by mutableStateOf(
            ProgramEditorUiState(
                editing = true,
                days = listOf(
                    TrainingDayDraft(
                        id = 1L,
                        name = "День А",
                        exercises = listOf(
                            ExerciseDraft(id = 10L, name = "Жим", lightManualOverride = true),
                            ExerciseDraft(id = 11L, name = "Тяга", lightManualOverride = true),
                        ),
                    ),
                ),
            ),
        )

        composeRule.setContent {
            FittyTheme {
                ProgramEditorContent(
                    state = uiState,
                    onBack = {},
                    onNameChange = {},
                    onAlternatingWeeksChange = { enabled ->
                        uiState = uiState.copy(alternatingWeeks = enabled)
                    },
                    onLightWeekRuleChange = { rule ->
                        uiState = uiState.copy(lightWeekRule = rule)
                    },
                    onRemoveDay = {},
                    onRestoreDay = {},
                    onOpenDay = {},
                    onAddDay = {},
                    onSave = {},
                )
            }
        }

        composeRule.onNodeWithText("Недели и нагрузка").assertIsDisplayed()
        composeRule.onNodeWithTag("alternating-weeks-switch").assertIsOff()
        composeRule.onNodeWithTag("light-week-rule-row").assertDoesNotExist()

        composeRule.onNodeWithTag("alternating-weeks-switch").performClick()

        composeRule.onNodeWithTag("alternating-weeks-switch").assertIsOn()
        composeRule.onNodeWithTag("light-week-rule-row").assertIsDisplayed()
        composeRule.onNodeWithText("Легче подходы").assertIsDisplayed()
        composeRule.onNodeWithText("· 2 вручную").assertIsDisplayed()

        composeRule.onNodeWithTag("light-week-rule-row").performClick()
        composeRule.onNodeWithTag("light-week-rule-option-FEWER_SETS").performClick()
        composeRule.onNodeWithTag("light-week-rule-done").performClick()

        assertEquals(LightWeekRule.FEWER_SETS, uiState.lightWeekRule)
        composeRule.onNodeWithText("Меньше подходов (−1)").assertIsDisplayed()
    }
}
