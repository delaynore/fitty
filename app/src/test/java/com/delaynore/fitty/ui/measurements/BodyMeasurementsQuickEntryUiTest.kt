package com.delaynore.fitty.ui.measurements

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.delaynore.fitty.data.measurements.FakeBodyMeasurementsRepository
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.MILLIS_PER_MINUTE
import com.delaynore.fitty.domain.SaveEntryResult
import com.delaynore.fitty.domain.normalizeToMinuteMillis
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BodyMeasurementsQuickEntryUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun quickEntryShowsHintsSwitchesPresetsAddsUnpinnedMetricAndWarnsOnLargeDeviation() = runBlocking {
        val nowMillis = 1_765_000_000_000L
        val repository = FakeBodyMeasurementsRepository()
        val earlier = nowMillis - 86_400_000L
        val saved = repository.saveEntry(
            recordedAtMinuteMillis = earlier,
            inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 80.0)),
        )
        assertTrue(saved is SaveEntryResult.Saved)
        val presetId = repository.savePreset(
            name = "Обхваты",
            metricIds = listOf(BuiltInBodyMetrics.WAIST_ID),
        )

        val viewModel = BodyMeasurementsViewModel(
            repository = repository,
            nowMillis = { nowMillis },
        )

        composeRule.setContent {
            FittyTheme {
                BodyMeasurementsScreen(
                    viewModel = viewModel,
                    onBack = {},
                )
            }
        }

        // Open quick entry sheet
        composeRule.onNodeWithTag("body-measurements-add-button").performClick()
        composeRule.waitForIdle()

        // Previous value hint for pinned body weight is shown
        composeRule.onNodeWithTag("measurement-input-${BuiltInBodyMetrics.BODY_WEIGHT_ID}")
            .assertIsDisplayed()
            .assertTextContains("80,0")

        // Switch preset to «Обхваты» -> waist field appears
        composeRule.onNodeWithTag("entry-preset-chip-$presetId").performClick()
        composeRule.onNodeWithTag("measurement-input-${BuiltInBodyMetrics.WAIST_ID}").assertIsDisplayed()

        // Add unpinned metric «Грудь» directly inside quick entry
        composeRule.onNodeWithTag("entry-add-metric-button").performScrollTo().performClick()
        composeRule.onNodeWithTag("entry-add-metric-option-${BuiltInBodyMetrics.CHEST_ID}").performScrollTo().performClick()
        composeRule.onNodeWithTag("measurement-input-${BuiltInBodyMetrics.CHEST_ID}").performScrollTo().assertIsDisplayed()

        // Switch back to pinned and enter >20% deviation (80 -> 100)
        composeRule.onNodeWithTag("entry-preset-chip-pinned").performClick()
        composeRule.onNodeWithTag("measurement-input-${BuiltInBodyMetrics.BODY_WEIGHT_ID}")
            .performScrollTo()
            .performTextInput("100")
        composeRule.onNodeWithTag("body-measurements-save-button").performClick()

        // Deviation warning dialog is displayed
        composeRule.onNodeWithText("Резкое изменение").assertIsDisplayed()
        composeRule.onNode(hasText("Сохранить") and !hasTestTag("body-measurements-save-button")).performClick()
        composeRule.waitForIdle()

        val entries = repository.entries.first()
        assertEquals(2, entries.size)
        assertEquals(100.0, entries.first().measurements.first().value, 0.0)
    }

    @Test
    fun useCurrentTimeToggleCapturesTimeAtSaveAndRevealsManualPickersWhenOff() = runBlocking {
        var currentMillis = normalizeToMinuteMillis(1_765_000_000_000L)
        val repository = FakeBodyMeasurementsRepository()
        val viewModel = BodyMeasurementsViewModel(
            repository = repository,
            nowMillis = { currentMillis },
        )

        composeRule.setContent {
            FittyTheme {
                BodyMeasurementsScreen(
                    viewModel = viewModel,
                    onBack = {},
                )
            }
        }

        // Open sheet at t0: manual pickers hidden while «Текущее время» is ON
        composeRule.onNodeWithTag("body-measurements-add-button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("entry-datetime-use-current-switch").assertIsDisplayed()
        composeRule.onNodeWithTag("entry-datetime-date-button").assertDoesNotExist()

        // Turn switch OFF -> manual date & time stepper controls appear
        composeRule.onNodeWithTag("entry-datetime-use-current-switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("entry-datetime-date-button").assertIsDisplayed()
        composeRule.onNodeWithTag("entry-datetime-time-button").assertIsDisplayed()

        // Turn switch back ON, advance clock by 4 minutes, then save -> uses time at Save click
        composeRule.onNodeWithTag("entry-datetime-use-current-switch").performClick()
        composeRule.waitForIdle()
        currentMillis += 4 * MILLIS_PER_MINUTE
        composeRule.onNodeWithTag("measurement-input-${BuiltInBodyMetrics.BODY_WEIGHT_ID}")
            .performScrollTo()
            .performTextInput("81,2")
        composeRule.onNodeWithTag("body-measurements-save-button").performClick()
        composeRule.waitForIdle()

        val savedEntry = repository.entries.first().single()
        assertEquals(currentMillis, savedEntry.recordedAtMinuteMillis)
    }
}
