package com.delaynore.fitty.ui.measurements

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.ui.theme.FittyTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MeasurementEntryEditorScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun displaysDeleteLastMeasurementConfirmationAndTimeError() {
        var confirmedDeleteLast = false
        val state = MeasurementEntryEditorUiState(
            entryId = 10L,
            recordedAtMinuteMillis = 1_700_000_000_000L,
            rows = listOf(
                MeasurementDraftRow(
                    key = "m-1",
                    measurementId = 1L,
                    metric = BuiltInBodyMetrics.byId(BuiltInBodyMetrics.BODY_WEIGHT_ID)!!,
                    side = MeasurementSide.UNSPECIFIED,
                    draftText = "80.0",
                ),
            ),
            availableMetrics = BuiltInBodyMetrics.ALL,
            timeError = "Нельзя выбрать время в будущем",
            pendingDeleteLastMeasurementKey = "m-1",
            isLoading = false,
        )

        composeRule.setContent {
            FittyTheme {
                MeasurementEntryEditorContent(
                    state = state,
                    onBack = {},
                    onMinuteChange = {},
                    onDraftChange = { _, _ -> },
                    onRemoveRow = {},
                    onOpenAddMetric = {},
                    onDismissAddMetric = {},
                    onAddMetric = { _, _ -> },
                    onSave = {},
                    onRequestDeleteEntry = {},
                    onConfirmDeleteEntry = {},
                    onDismissDeleteEntry = {},
                    onConfirmDeleteLast = { confirmedDeleteLast = true },
                    onDismissDeleteLast = {},
                    onConfirmReplaceConflicts = {},
                    onDismissConflicts = {},
                    onConfirmDeviations = {},
                    onDismissDeviations = {},
                    onConfirmAffectedWorkouts = {},
                    onDismissAffectedWorkouts = {},
                )
            }
        }

        composeRule.onNodeWithTag("entry-editor-datetime-error").assertIsDisplayed()
        composeRule.onNodeWithTag("entry-editor-confirm-delete-last").assertIsDisplayed().performClick()
        assertTrue(confirmedDeleteLast)
    }
}
