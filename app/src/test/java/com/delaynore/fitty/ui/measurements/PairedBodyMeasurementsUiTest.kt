package com.delaynore.fitty.ui.measurements

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.delaynore.fitty.data.measurements.FakeBodyMeasurementsRepository
import com.delaynore.fitty.domain.BodyMeasurement
import com.delaynore.fitty.domain.BodyMetricSummary
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.normalizeToMinuteMillis
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PairedBodyMeasurementsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun overviewRendersSeparateRowsAndDeltasForPairedMetricSides() {
        val bicep = BuiltInBodyMetrics.byId(BuiltInBodyMetrics.BICEP_ID)!!
        val state = BodyMeasurementsUiState(
            summaries = listOf(
                BodyMetricSummary(
                    metric = bicep,
                    side = MeasurementSide.UNSPECIFIED,
                    latest = BodyMeasurement(1, 1, bicep.id, MeasurementSide.UNSPECIFIED, 35.0),
                    latestRecordedAtMinuteMillis = 1_700_000_040_000L,
                    previousValue = null,
                ),
                BodyMetricSummary(
                    metric = bicep,
                    side = MeasurementSide.LEFT,
                    latest = BodyMeasurement(2, 2, bicep.id, MeasurementSide.LEFT, 36.5),
                    latestRecordedAtMinuteMillis = 1_700_003_640_000L,
                    previousValue = 36.0,
                ),
                BodyMetricSummary(
                    metric = bicep,
                    side = MeasurementSide.RIGHT,
                    latest = BodyMeasurement(3, 2, bicep.id, MeasurementSide.RIGHT, 38.0),
                    latestRecordedAtMinuteMillis = 1_700_003_640_000L,
                    previousValue = 37.0,
                ),
            ),
        )

        composeRule.setContent {
            FittyTheme {
                BodyMeasurementsContent(
                    state = state,
                    onBack = {},
                    onOpenEntry = {},
                    onDismissEntry = {},
                    onDraftChange = { _, _, _ -> },
                    onMinuteChange = {},
                    onSubmitEntry = {},
                    onConfirmReplace = {},
                    onDismissConflicts = {},
                    onConfirmDeviation = {},
                    onDismissDeviation = {},
                )
            }
        }

        composeRule.onNodeWithTag("paired-metric-card-bicep").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("paired-metric-row-bicep-unspecified", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("paired-metric-row-bicep-left", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("paired-metric-row-bicep-right", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("35,0 см", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("36,5 см", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("+0,5 см", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("38,0 см", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("+1,0 см", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun pairedQuickEntryShowsOnlyLeftAndRightAndSavesOnlyFilledSide() = runBlocking {
        val nowMillis = normalizeToMinuteMillis(1_765_000_000_000L)
        val repository = FakeBodyMeasurementsRepository()
        repository.setMetricPinned(BuiltInBodyMetrics.BICEP_ID, true)
        val viewModel = BodyMeasurementsViewModel(repository = repository, nowMillis = { nowMillis })

        composeRule.setContent {
            FittyTheme {
                BodyMeasurementsScreen(
                    viewModel = viewModel,
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("body-measurements-add-button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("measurement-input-bicep-left").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("measurement-input-bicep-right").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("measurement-input-bicep").assertDoesNotExist()

        composeRule.onNodeWithTag("measurement-input-bicep-right").performScrollTo().performTextInput("37,5")
        composeRule.onNodeWithTag("body-measurements-save-button").performClick()
        composeRule.waitForIdle()

        val savedMeasurements = repository.entries.first().flatMap { it.measurements }
        assertEquals(1, savedMeasurements.size)
        assertEquals(MeasurementSide.RIGHT, savedMeasurements.single().side)
        assertEquals(37.5, savedMeasurements.single().value, 0.001)
    }
}
