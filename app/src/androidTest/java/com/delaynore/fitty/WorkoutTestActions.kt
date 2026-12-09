package com.delaynore.fitty

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso.closeSoftKeyboard

internal fun ComposeTestRule.addCatalogExercise(name: String) {
    closeSoftKeyboard()
    onNodeWithText("Добавить упражнение").performScrollTo().performClick()
    searchExerciseCatalog(name)
    awaitNode(hasContentDescription("Добавить $name"))
    onNodeWithContentDescription("Добавить $name").performClick()
}

internal fun ComposeTestRule.searchExerciseCatalog(name: String) {
    awaitNode(hasTestTag("catalog-search-input"))
    onNodeWithTag("catalog-search-input").performTextReplacement(name)
    closeSoftKeyboard()
}

internal fun ComposeTestRule.openExerciseCard(name: String) {
    onNode(hasText(name) and !hasSetTextAction()).performClick()
}

internal fun ComposeTestRule.logSet(number: Int, weight: String, repetitions: String) {
    awaitEnabledSetEntry(number)
    onNodeWithTag("workout-weight-$number").performScrollTo().performTextInput(weight)
    onNodeWithTag("workout-repetitions-$number").performScrollTo().performTextInput(repetitions)
    onNodeWithContentDescription("Записать подход $number").performClick()
    waitUntil(timeoutMillis = 5_000) {
        onAllNodes(hasTestTag("workout-logged-weight-$number"), useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
    }
}

private fun ComposeTestRule.awaitEnabledSetEntry(number: Int) {
    waitUntil(timeoutMillis = 5_000) {
        onAllNodes(hasTestTag("workout-weight-$number") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
    }
}
