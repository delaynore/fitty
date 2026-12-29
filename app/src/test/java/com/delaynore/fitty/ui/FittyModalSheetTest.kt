package com.delaynore.fitty.ui

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.delaynore.fitty.ui.theme.FittyTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FittyModalSheetTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun busyConfirmationSheetBlocksDismissAndDisablesButtons() {
        var busy by mutableStateOf(true)
        var dismissCount = 0
        var confirmCount = 0
        lateinit var backDispatcher: androidx.activity.OnBackPressedDispatcher

        rule.setContent {
            backDispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            FittyTheme {
                FittyConfirmationSheet(
                    title = "Удалить тренировку?",
                    confirmLabel = "Удалить тренировку",
                    dismissLabel = "Отмена",
                    onConfirm = { confirmCount++ },
                    onDismiss = { dismissCount++ },
                    destructive = true,
                    busy = busy,
                ) {
                    Text("Все подходы будут удалены.")
                }
            }
        }

        rule.onNodeWithText("Удалить тренировку?").assertIsDisplayed()
        rule.onNodeWithText("Удалить тренировку").assertIsNotEnabled()
        rule.onNodeWithText("Отмена").assertIsNotEnabled()

        rule.runOnIdle { backDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertEquals(0, dismissCount)
        assertEquals(0, confirmCount)
        rule.onNodeWithText("Удалить тренировку?").assertIsDisplayed()

        busy = false
        rule.waitForIdle()
        rule.onNodeWithText("Удалить тренировку").assertIsEnabled()
        rule.onNodeWithText("Отмена").assertIsEnabled().performClick()
        assertEquals(1, dismissCount)
    }
}
