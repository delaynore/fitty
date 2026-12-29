package com.delaynore.fitty.ui.exercises

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.viewmodel.compose.viewModel
import com.delaynore.fitty.data.exercises.BuiltInExercises
import com.delaynore.fitty.data.exercises.FakeExerciseCatalogRepository
import com.delaynore.fitty.ui.theme.FittyTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CatalogFilterResetTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun resetBringsBackResultsForTheCurrentSearch() {
        val catalog = FakeExerciseCatalogRepository()
        catalog.allExercises.value = BuiltInExercises.all.filter {
            it.id in setOf("dumbbell-bench-press", "plank")
        }
        compose.setContent {
            FittyTheme {
                ExerciseCatalogScreen(
                    viewModel = viewModel { ExerciseCatalogViewModel(catalog) },
                    onBack = {},
                    onOpenExercise = {},
                )
            }
        }

        val benchPress = compose.onNodeWithText("Жим гантелей лёжа")
        compose.onNodeWithTag("catalog-search-input")
            .performTextReplacement("жим гантелей лежа")
        benchPress.assertIsDisplayed()

        compose.onNodeWithContentDescription("Фильтры").performClick()
        compose.onNodeWithTag("filter-accordion-equipment").performScrollTo().performClick()
        compose.onNodeWithText("Гантели").performScrollTo().performClick()
        compose.onNodeWithText("Показать 0").performClick()
        compose.onNodeWithText("Ничего не найдено").assertIsDisplayed()
        benchPress.assertDoesNotExist()

        compose.onNodeWithContentDescription("Фильтры (1)").performClick()
        compose.onNodeWithTag("filter-sheet-reset").performClick()
        compose.onNodeWithText("Показать 1").performClick()
        benchPress.assertIsDisplayed()
        compose.onNodeWithText("Планка на предплечьях").assertDoesNotExist()
    }
}
