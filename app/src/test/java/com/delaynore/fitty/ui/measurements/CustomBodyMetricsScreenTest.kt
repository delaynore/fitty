package com.delaynore.fitty.ui.measurements

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.delaynore.fitty.domain.ArchivedBodyMetricItem
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.BodyMetricKind
import com.delaynore.fitty.ui.theme.FittyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CustomBodyMetricsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val customMetric = BodyMetric(
        id = "custom_1",
        name = "Пульс покоя",
        unit = "уд/мин",
        kind = BodyMetricKind.CUSTOM,
        supportsSide = false,
        isBuiltIn = false,
        isPinned = false,
        pinnedOrder = null,
        defaultOrder = 15,
        isArchived = true,
    )

    @Test
    fun `editor enables unit and side before first measurement`() {
        composeRule.setContent {
            FittyTheme {
                CustomMetricEditorSheet(
                    state = CustomMetricEditorState(
                        editingMetricId = customMetric.id,
                        name = customMetric.name,
                        unit = customMetric.unit,
                        supportsSide = false,
                        measurementCount = 0,
                    ),
                    onDismiss = {},
                    onNameChange = {},
                    onUnitChange = {},
                    onSupportsSideChange = {},
                    onSave = {},
                )
            }
        }
        composeRule.onNodeWithTag("custom-metric-unit-input").assertIsEnabled()
        composeRule.onNodeWithTag("custom-metric-side-switch").assertIsEnabled()
    }

    @Test
    fun `editor locks unit and side after first measurement`() {
        composeRule.setContent {
            FittyTheme {
                CustomMetricEditorSheet(
                    state = CustomMetricEditorState(
                        editingMetricId = customMetric.id,
                        name = customMetric.name,
                        unit = customMetric.unit,
                        supportsSide = false,
                        measurementCount = 3,
                    ),
                    onDismiss = {},
                    onNameChange = {},
                    onUnitChange = {},
                    onSupportsSideChange = {},
                    onSave = {},
                )
            }
        }
        composeRule.onNodeWithTag("custom-metric-unit-input").assertIsNotEnabled()
        composeRule.onNodeWithTag("custom-metric-side-switch").assertIsNotEnabled()
    }

    @Test
    fun `archived screen shows count restore and delete confirmation dialog`() {
        var restoredId: String? = null
        var confirmedDelete = false
        val item = ArchivedBodyMetricItem(metric = customMetric, measurementCount = 7)

        composeRule.setContent {
            FittyTheme {
                ArchivedBodyMetricsContent(
                    state = ArchivedBodyMetricsUiState(
                        items = listOf(item),
                        pendingDelete = item,
                    ),
                    onBack = {},
                    onRestore = { restoredId = it },
                    onRequestDelete = {},
                    onDismissDelete = {},
                    onConfirmDelete = { confirmedDelete = true },
                )
            }
        }

        composeRule.onNodeWithText("Пульс покоя").assertExists()
        composeRule.onNodeWithText("Замеров: 7 · уд/мин").assertExists()
        composeRule.onNodeWithText(
            "Показатель «Пульс покоя» и все его замеры (7) будут удалены без возможности восстановления.",
        ).assertExists()

        composeRule.onNodeWithTag("delete-custom-metric-confirm").performClick()
        assertTrue(confirmedDelete)

        composeRule.onNodeWithTag("restore-metric-custom_1").performScrollTo().performClick()
        assertEquals("custom_1", restoredId)
    }
}
