package com.delaynore.fitty.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import com.delaynore.fitty.ui.analytics.DynamicsTonnageChart
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.delaynore.fitty.domain.EstimatedLoadIncompletenessReason
import com.delaynore.fitty.domain.IncompleteEstimatedExercise
import com.delaynore.fitty.domain.TonnageComparison
import com.delaynore.fitty.domain.TonnageDisplayMode
import com.delaynore.fitty.domain.TonnageTotals
import com.delaynore.fitty.domain.WorkoutEstimatedTonnage
import com.delaynore.fitty.ui.theme.FittyTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TonnageCardTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun dynamicsCanvasStaysInPlaceWhenChangingTonnageMode() {
        val mode = mutableStateOf(TonnageDisplayMode.BOTH)
        compose.setContent {
            FittyTheme {
                DynamicsTonnageChart(
                    points = listOf(null),
                    selectedIndex = 0,
                    mode = mode.value,
                    onSelectMode = { mode.value = it },
                    onSelectIndex = {},
                    onShiftWindow = {},
                    axisStart = null,
                    axisEnd = null,
                    canvasTag = "canvas",
                )
            }
        }
        val canvas = compose.onNodeWithTag("canvas")
        val initialBounds = canvas.getUnclippedBoundsInRoot()
        compose.onNodeWithTag("dynamics-tonnage-external").performClick()
        assertEquals(initialBounds, canvas.getUnclippedBoundsInRoot())
        compose.onNodeWithTag("dynamics-tonnage-estimated").performClick()
        assertEquals(initialBounds, canvas.getUnclippedBoundsInRoot())
    }

    @Test
    fun modesSelectValuesAndIncompleteEstimateOpensReasons() {
        val mode = mutableStateOf(TonnageDisplayMode.BOTH)
        val totals = TonnageTotals(
            externalKg = 600.0,
            estimated = WorkoutEstimatedTonnage(
                tonnageKg = 600.0,
                isComplete = false,
                isLowerBound = true,
                completeSets = 1,
                totalApplicableSets = 2,
                incompleteExercises = listOf(
                    IncompleteEstimatedExercise(
                        exerciseId = 2,
                        exerciseName = "Отжимания",
                        reason = EstimatedLoadIncompletenessReason.PARTIAL_BODY_WEIGHT_PARTICIPATION,
                        incompleteSets = 1,
                    ),
                ),
            ),
            includesBodyWeight = true,
        )
        compose.setContent {
            FittyTheme {
                TonnageCard(TonnageComparison(totals, previous = null), mode.value)
            }
        }

        compose.onNodeWithText("Внешний тоннаж").assertIsDisplayed()
        compose.onNodeWithText("≥ 600 кг · Полностью учтено подходов: 1 из 2").assertIsDisplayed()

        compose.runOnIdle { mode.value = TonnageDisplayMode.EXTERNAL }
        compose.onNodeWithText("Внешний тоннаж").assertIsDisplayed()
        compose.onNodeWithText("Расчётный тоннаж").assertDoesNotExist()

        compose.runOnIdle { mode.value = TonnageDisplayMode.ESTIMATED }
        compose.onNodeWithText("Внешний тоннаж").assertDoesNotExist()
        compose.onNodeWithTag("tonnage-incompleteness").performClick()
        compose.onNodeWithText("Масса тела участвует частично").assertIsDisplayed()
        compose.onNodeWithText("Отжимания · Подходов: 1").assertIsDisplayed()
    }
}
