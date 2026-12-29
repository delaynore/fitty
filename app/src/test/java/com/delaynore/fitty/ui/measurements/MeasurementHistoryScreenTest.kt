package com.delaynore.fitty.ui.measurements

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.delaynore.fitty.domain.BodyMeasurement
import com.delaynore.fitty.domain.BodyMeasurementEntry
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.MeasurementHistoryPeriod
import com.delaynore.fitty.domain.MeasurementMonthGroup
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.ui.theme.FittyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MeasurementHistoryScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun displaysMonthGroupsEntriesAndHandlesFiltersAndReset() {
        val zone = ZoneId.systemDefault()
        val morning = LocalDateTime.of(2026, 12, 10, 7, 30).atZone(zone).toInstant().toEpochMilli()
        val evening = LocalDateTime.of(2026, 12, 10, 21, 15).atZone(zone).toInstant().toEpochMilli()
        val state = MeasurementHistoryUiState(
            metrics = BuiltInBodyMetrics.ALL,
            monthGroups = listOf(
                MeasurementMonthGroup(
                    yearMonth = YearMonth.of(2026, 12),
                    label = "Декабрь 2026",
                    entries = listOf(
                        BodyMeasurementEntry(
                            id = 2,
                            recordedAtMinuteMillis = evening,
                            measurements = listOf(
                                BodyMeasurement(2, 2, BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 80.5),
                            ),
                        ),
                        BodyMeasurementEntry(
                            id = 1,
                            recordedAtMinuteMillis = morning,
                            measurements = listOf(
                                BodyMeasurement(1, 1, BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 79.8),
                            ),
                        ),
                    ),
                ),
            ),
            selectedPeriod = MeasurementHistoryPeriod.DAYS_7,
            isLoading = false,
        )

        var resetClicked = false
        var openedEntryId: Long? = null

        composeRule.setContent {
            FittyTheme {
                MeasurementHistoryContent(
                    state = state,
                    onBack = {},
                    onSelectPeriod = {},
                    onSelectMetric = {},
                    onResetFilters = { resetClicked = true },
                    onOpenEntry = { openedEntryId = it },
                )
            }
        }

        composeRule.onNodeWithTag("history-month-2026-12").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("history-entry-2").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(2L, openedEntryId)

        composeRule.onNodeWithTag("history-reset-filters").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(resetClicked)
    }
}
