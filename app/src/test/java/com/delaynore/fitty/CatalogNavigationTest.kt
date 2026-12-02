package com.delaynore.fitty

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = CatalogNavigationTestApplication::class)
class CatalogNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @After
    fun closeDatabase() {
        ApplicationProvider.getApplicationContext<FittyApplication>().deleteDatabase()
    }

    @Test
    fun creatingADurationExerciseReturnsToTheDayWithItsExistingTarget() {
        openDayDraft("День А")
        val earlierExercise = "Жим штанги лёжа"
        tap("Добавить упражнение")
        search(earlierExercise)
        awaitText(earlierExercise)
        compose.onNodeWithContentDescription("Добавить $earlierExercise").performClick()
        compose.onNodeWithTag("recommendation-sets").performScrollTo().performTextReplacement("3")
        compose.onNodeWithTag("recommendation-repetitions").performScrollTo().performTextReplacement("8")
        tap("3 × 8")

        val exercise = "Удержание уголка"
        tap("Добавить упражнение")
        search(exercise)
        tap("Создать «$exercise»")
        compose.onNode(hasText("Название упражнения") and hasSetTextAction()).assertTextContains(exercise)
        tap("Время")
        tap("Сохранить упражнение")

        awaitText(exercise)
        compose.onNodeWithTag("day-name").assertTextContains("День А")
        compose.onNodeWithText("3 × 8").assertIsDisplayed()
        compose.onAllNodesWithText(exercise).assertCountEquals(1)
        compose.onNode(hasText("Время, с") and hasSetTextAction()).assertExists()
        tap("Сохранить день")
        compose.onNodeWithTag("program-name").assertTextContains("Силовая")
    }

    @Test
    fun browsingTheDayCatalogReturnsToTheSameDraftWithoutAddingTheExercise() {
        openDayDraft("Черновик среды")
        val exercise = "Планка на предплечьях"
        tap("Добавить упражнение")
        search("ланка на предп")
        awaitText(exercise)
        tap(exercise)

        awaitText("Время")
        compose.onNodeWithText("Без инвентаря").assertIsDisplayed()
        compose.onNodeWithText("Мышцы живота").assertIsDisplayed()
        compose.onNodeWithText("Ягодицы, плечи").assertIsDisplayed()
        compose.onNodeWithText("Начальный").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Поставь локти под плечи.", substring = true).performScrollTo().assertIsDisplayed()

        compose.onNodeWithContentDescription("Назад").performScrollTo().performClick()
        awaitText(exercise)
        compose.onNodeWithTag("catalog-search-input").assertTextContains("ланка на предп")
        back()
        compose.onNodeWithTag("day-name").assertTextContains("Черновик среды")
        compose.onNodeWithText(exercise).assertDoesNotExist()
    }

    @Test
    fun settingsCatalogPreservesSearchAndFiltersAcrossCardAndResetsOnExit() {
        awaitText("Настройки")
        tap("Настройки")
        awaitText("Каталог упражнений")
        compose.onNodeWithText("Каталог упражнений").performScrollTo().performClick()

        search("гантелей жим")
        awaitText("Жим гантелей лёжа")
        compose.onNodeWithContentDescription("Фильтры").performClick()
        compose.onNodeWithTag("filter-difficulty-label-INTERMEDIATE").performClick()
        compose.onNodeWithTag("filter-sheet-apply").performClick()
        compose.onNodeWithContentDescription("Фильтры (1)").assertIsDisplayed()

        tap("Жим гантелей лёжа")
        awaitText("Тип записи")
        back()

        awaitText("Жим гантелей лёжа")
        compose.onNodeWithTag("catalog-search-input").assertTextContains("гантелей жим")
        compose.onNodeWithContentDescription("Фильтры (1)").assertIsDisplayed()

        back()
        awaitText("Каталог упражнений")
        compose.onNodeWithText("Каталог упражнений").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Фильтры").assertIsDisplayed()
        compose.onNodeWithTag("catalog-search-input").assertTextContains("")
    }

    @Test
    fun dayPickShowsNonBlockingInDayBadgeAndAllowsAddingAgain() {
        openDayDraft("День ног")
        val exercise = "Жим штанги лёжа"
        tap("Добавить упражнение")
        search(exercise)
        awaitText(exercise)
        compose.onNodeWithContentDescription("Добавить $exercise").performClick()

        compose.onNodeWithText("Добавить упражнение").performScrollTo().performClick()
        search(exercise)
        awaitText(exercise)
        compose.onNodeWithText("В дне").assertIsDisplayed()
        compose.onNodeWithContentDescription("Добавить $exercise").performClick()
        compose.onNodeWithTag("day-name").assertTextContains("День ног")
    }

    private fun openDayDraft(name: String) {
        awaitText("Создать программу")
        tap("Создать программу")
        compose.onNodeWithTag("program-name").performTextReplacement("Силовая")
        tap("Добавить день")
        compose.onNodeWithTag("day-name").performTextReplacement(name)
    }

    private fun search(query: String) {
        compose.onNodeWithTag("catalog-search-input").performTextReplacement(query)
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun back() = compose.onNodeWithContentDescription("Назад").performClick()

    private fun awaitText(text: String) = compose.awaitNode(hasText(text) and !hasSetTextAction())
}

class CatalogNavigationTestApplication : FittyApplication() {
    override val databaseName = "catalog-navigation-test.db"
}
