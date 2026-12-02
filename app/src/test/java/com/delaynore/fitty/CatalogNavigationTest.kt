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
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        compose.onNodeWithText("Встроенное").assertIsDisplayed()
        compose.onNodeWithText("Без инвентаря").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Мышцы живота").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Вспомогательные: Ягодицы, Плечи").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Начальный").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Поставь локти под плечи.", substring = true).performScrollTo().assertIsDisplayed()

        compose.onNodeWithContentDescription("Назад").performClick()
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

    @Test
    fun dayPickCardAddsExerciseAndShowsAlreadyInDayStateOnSecondVisit() {
        openDayDraft("День груди")
        val exercise = "Жим штанги лёжа"
        tap("Добавить упражнение")
        search("штанги лёжа")
        awaitText(exercise)
        tap(exercise)

        awaitText("+ Добавить в день")
        compose.onNodeWithText("Уже в дне").assertDoesNotExist()
        compose.onNodeWithContentDescription("Редактировать").assertDoesNotExist()
        compose.onNodeWithContentDescription("Ещё").assertDoesNotExist()
        tap("+ Добавить в день")

        awaitText(exercise)
        compose.onNodeWithTag("day-name").assertTextContains("День груди")
        compose.onNodeWithText(exercise).assertIsDisplayed()

        compose.onNodeWithText("Добавить упражнение").performScrollTo().performClick()
        search("штанги лёжа")
        awaitText(exercise)
        tap(exercise)

        awaitText("+ Добавить ещё раз в день")
        compose.onNodeWithText("Уже в дне").assertIsDisplayed()
        tap("+ Добавить ещё раз в день")
        compose.awaitNode(hasText("День груди"))
        compose.onNodeWithTag("day-name").assertTextContains("День груди")
    }

    @Test
    fun settingsCustomExerciseDeleteBlocksWhileUsedAndDeletesWhenUnusedPreservingFiltersAndWorkouts() {
        val app = ApplicationProvider.getApplicationContext<FittyApplication>()
        val container = app.appContainer(null)
        val customName = "Своя тяга блока"
        val (customId, historyWorkoutId, activeWorkoutId, savedProgram) = runBlocking {
            val created = container.catalog.create(customName, ExerciseType.WEIGHT_AND_REPS)
            container.programs.saveProgram(
                TrainingProgram(
                    id = 0,
                    name = "Силовая",
                    days = listOf(
                        TrainingDay(
                            id = 0,
                            name = "День спины",
                            exercises = listOf(
                                TrainingExercise(
                                    id = 0,
                                    name = created.name,
                                    recommendedSets = 3,
                                    goal = null,
                                    catalogExerciseId = created.id,
                                    type = created.type,
                                ),
                            ),
                        ),
                    ),
                ),
            )
            val program = requireNotNull(container.programs.homeProgram.first())
            val dayId = program.days.single().id
            val historyId = requireNotNull(container.workouts.startWorkout(dayId))
            val historyWorkout = requireNotNull(container.workouts.observeWorkout(historyId).first())
            container.workouts.logSet(
                historyId,
                historyWorkout.exercises.single(),
                LoggedSet(1, SetResult.WeightAndReps(45.0, 10)),
            )
            container.workouts.finishWorkout(historyId)
            val activeId = requireNotNull(container.workouts.startWorkout(dayId))
            Quad(created.id, historyId, activeId, program)
        }

        awaitText("Настройки")
        tap("Настройки")
        awaitText("Каталог упражнений")
        compose.onNodeWithText("Каталог упражнений").performScrollTo().performClick()

        compose.onNodeWithTag("chip-custom-only").performClick()
        search("тяга")
        awaitText(customName)
        tap(customName)

        awaitText("Своё упражнение")
        compose.onNodeWithContentDescription("Редактировать").assertIsDisplayed()
        compose.onNodeWithContentDescription("Ещё").performClick()
        tap("Удалить")

        awaitText("Нельзя удалить")
        compose.onNodeWithText("Силовая").assertIsDisplayed()
        compose.onNodeWithText("День спины").assertIsDisplayed()
        tap("Понятно")
        awaitText("Своё упражнение")

        runBlocking {
            val replacement = container.catalog.allExercises.first().first { !it.isCustom }
            container.programs.saveProgram(
                savedProgram.copy(
                    days = listOf(
                        savedProgram.days.single().copy(
                            exercises = listOf(
                                TrainingExercise(
                                    id = 0,
                                    name = replacement.name,
                                    recommendedSets = 3,
                                    goal = null,
                                    catalogExerciseId = replacement.id,
                                    type = replacement.type,
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }

        compose.onNodeWithContentDescription("Ещё").performClick()
        tap("Удалить")
        awaitText("Удалить упражнение?")
        tap("Удалить упражнение")

        awaitText("Каталог упражнений")
        compose.onNodeWithTag("catalog-search-input").assertTextContains("тяга")
        compose.onNodeWithTag("chip-custom-only-active").assertIsDisplayed()
        compose.onNodeWithText(customName).assertDoesNotExist()

        runBlocking {
            assertFalse(container.catalog.allExercises.first().any { it.id == customId })
            val historyWorkout = requireNotNull(container.workouts.observeWorkout(historyWorkoutId).first())
            assertEquals(customName, historyWorkout.exercises.single().name)
            val activeWorkout = requireNotNull(container.workouts.observeWorkout(activeWorkoutId).first())
            assertEquals(customName, activeWorkout.exercises.single().name)
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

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
