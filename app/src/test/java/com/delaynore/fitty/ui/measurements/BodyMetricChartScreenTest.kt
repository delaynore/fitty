package com.delaynore.fitty.ui.measurements

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.delaynore.fitty.data.measurements.FakeBodyMeasurementsRepository
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.ChartAggregationMode
import com.delaynore.fitty.domain.ChartPeriodType
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.normalizeToMinuteMillis
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BodyMetricChartScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun bodyWeightChartDefaultsTo3MonthsByDayPersistsPeriodAndTogglesMovingAverage() = runBlocking {
        val nowMillis = normalizeToMinuteMillis(1_765_000_000_000L)
        val repository = FakeBodyMeasurementsRepository()
        repository.saveEntry(
            nowMillis - 2 * 86_400_000L,
            listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 80.0)),
        )
        repository.saveEntry(
            nowMillis - 86_400_000L,
            listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 80.5)),
        )
        val preferencesStore = InMemoryWorkoutPreferencesStore()
        val viewModel = BodyMetricChartViewModel(
            metricId = BuiltInBodyMetrics.BODY_WEIGHT_ID,
            repository = repository,
            preferencesStore = preferencesStore,
            clock = { nowMillis },
        )

        composeRule.setContent {
            FittyTheme {
                BodyMetricChartScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onOpenEntry = {},
                )
            }
        }
        composeRule.waitForIdle()

        // Default is 3 months, By day, moving average visible and off
        assertEquals(ChartPeriodType.MONTHS_3, viewModel.uiState.value.period.type)
        assertEquals(ChartAggregationMode.BY_DAY, viewModel.uiState.value.mode)
        assertFalse(viewModel.uiState.value.showMovingAverage)
        composeRule.onNodeWithTag("chart-moving-average-toggle").performScrollTo().assertIsDisplayed()

        // Toggle moving average on
        composeRule.onNodeWithTag("chart-moving-average-toggle").performClick()
        assertTrue(viewModel.uiState.value.showMovingAverage)

        // Switch mode to all measurements
        composeRule.onNodeWithTag("chart-mode-${ChartAggregationMode.ALL_MEASUREMENTS.name}").performScrollTo().performClick()
        assertEquals(ChartAggregationMode.ALL_MEASUREMENTS, viewModel.uiState.value.mode)

        // Switch period to 30 days and verify persistence
        composeRule.onNodeWithTag("chart-period-${ChartPeriodType.DAYS_30.name}").performScrollTo().performClick()
        assertEquals(ChartPeriodType.DAYS_30, preferencesStore.preferences.value.chartPeriodSelection.type)
    }

    @Test
    fun pairedMetricHidesMovingAverageAndTogglesSideVisibility() = runBlocking {
        val nowMillis = normalizeToMinuteMillis(1_765_000_000_000L)
        val repository = FakeBodyMeasurementsRepository()
        repository.saveEntry(
            nowMillis - 86_400_000L,
            listOf(
                BodyMeasurementInput(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.LEFT, 36.0),
                BodyMeasurementInput(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.RIGHT, 37.0),
            ),
        )
        val preferencesStore = InMemoryWorkoutPreferencesStore()
        val viewModel = BodyMetricChartViewModel(
            metricId = BuiltInBodyMetrics.BICEP_ID,
            repository = repository,
            preferencesStore = preferencesStore,
            clock = { nowMillis },
        )

        composeRule.setContent {
            FittyTheme {
                BodyMetricChartScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onOpenEntry = {},
                )
            }
        }
        composeRule.waitForIdle()

        // Moving average toggle and UNSPECIFIED side chip are not shown for paired metrics
        composeRule.onNodeWithTag("chart-moving-average-toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("chart-side-${MeasurementSide.UNSPECIFIED.name}").assertDoesNotExist()

        // Toggle LEFT side off
        assertTrue(MeasurementSide.LEFT in viewModel.uiState.value.visibleSides)
        composeRule.onNodeWithTag("chart-side-${MeasurementSide.LEFT.name}").performScrollTo().performClick()
        assertFalse(MeasurementSide.LEFT in viewModel.uiState.value.visibleSides)

        // Add measurement sheet for paired metric has two separate inputs (left & right); entering only right saves only RIGHT
        composeRule.onNodeWithTag("chart-add-measurement-button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chart-add-left-input").assertIsDisplayed()
        composeRule.onNodeWithTag("chart-add-right-input").assertIsDisplayed()
        composeRule.onNodeWithTag("chart-add-right-input").performTextInput("37.5")
        composeRule.onNodeWithTag("chart-add-save-button").performClick()
        composeRule.waitForIdle()

        assertEquals(1, viewModel.uiState.value.sideSeries[MeasurementSide.LEFT]?.points?.size)
        assertEquals(2, viewModel.uiState.value.sideSeries[MeasurementSide.RIGHT]?.points?.size)
    }

    @Test
    fun outOfPeriodSaveShowsSnackbarActionThatExpandsPeriod() = runBlocking {
        val nowMillis = normalizeToMinuteMillis(1_765_000_000_000L)
        val oldTimestamp = nowMillis - 120 * 86_400_000L // ~4 months ago, outside 3-month default
        val repository = FakeBodyMeasurementsRepository()
        val preferencesStore = InMemoryWorkoutPreferencesStore()
        val viewModel = BodyMetricChartViewModel(
            metricId = BuiltInBodyMetrics.BODY_WEIGHT_ID,
            repository = repository,
            preferencesStore = preferencesStore,
            clock = { nowMillis },
        )

        composeRule.setContent {
            FittyTheme {
                BodyMetricChartScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onOpenEntry = {},
                )
            }
        }
        composeRule.waitForIdle()

        // Open add entry sheet, set old timestamp, enter value, and save
        composeRule.onNodeWithTag("chart-add-measurement-button").performScrollTo().performClick()
        viewModel.updateEntryMinute(oldTimestamp)
        composeRule.onNodeWithTag("chart-add-value-input").performTextInput("79.5")
        composeRule.onNodeWithTag("chart-add-save-button").performClick()
        composeRule.waitForIdle()

        // Snackbar with «Замер сохранён» and «Показать» appears
        composeRule.onNodeWithText("Замер сохранён").assertIsDisplayed()
        composeRule.onNodeWithText("Показать").performClick()
        composeRule.waitForIdle()

        // Period expanded to include the old timestamp
        assertTrue(viewModel.uiState.value.period.includes(oldTimestamp, nowMillis))
        assertEquals(1, viewModel.uiState.value.series.points.size)
    }
}
