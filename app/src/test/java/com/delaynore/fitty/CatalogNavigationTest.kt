package com.delaynore.fitty

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.domain.LightWeekRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
    @get:Rule(order = 0)
    val database = FittyDatabaseRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun returningFromAnIncompleteDayShowsItsErrorAndKeepsTheDraft() {
        val name = "День без упражнений"
        openDayDraft(name)
        back()

        val error = "Добавь хотя бы одно упражнение"
        awaitText(error)
        compose.onNodeWithText(error).performScrollTo().assertIsDisplayed()
        tap(name)
        compose.awaitNode(hasTestTag("day-name"))
        compose.onNodeWithTag("day-name").assertTextContains(name)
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
        awaitText("Создать «$exercise»")
        tap("Создать «$exercise»")
        compose.onNodeWithTag("exercise-name-input").assertTextContains(exercise)
        compose.onNodeWithTag("exercise-type-field").performClick()
        tap("Время")
        tap("Создать и добавить в день")

        compose.awaitNode(hasTestTag("day-name"))
        awaitText(exercise)
        compose.onNodeWithTag("day-name").assertTextContains("День А")
        compose.onNodeWithText("3 × 8").assertIsDisplayed()
        compose.onAllNodesWithText(exercise).assertCountEquals(1)
        compose.onNodeWithTag("recommendation-duration").assertExists()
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
        tapTab("Настройки")
        awaitText("Каталог упражнений")
        compose.scrollAboveBottomBar("Каталог упражнений").performClick()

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
        compose.scrollAboveBottomBar("Каталог упражнений").performClick()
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

        tapTab("Настройки")
        awaitText("Каталог упражнений")
        compose.scrollAboveBottomBar("Каталог упражнений").performClick()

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
        awaitText("Архивировать упражнение?")
        tap("В архив")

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

    @Test
    fun settingsCreatePrefillsLongQueryClosesWithoutDiscardWhenUntouchedAndOpensCardPoppingCreate() {
        tapTab("Настройки")
        awaitText("Каталог упражнений")
        compose.scrollAboveBottomBar("Каталог упражнений").performClick()

        // Active filter + long search query (> 60 chars)
        compose.onNodeWithTag("chip-custom-only").performClick()
        val longQuery = "Очень длинное название пользовательского упражнения для проверки переноса"
        search(longQuery)
        compose.awaitNode(hasTestTag("empty-create-exercise"))
        compose.onNodeWithTag("empty-create-exercise").performClick()

        // Full query carried without silent truncation
        compose.onNodeWithTag("exercise-name-input").assertTextContains(longQuery)

        // Immediate Back without edits closes WITHOUT discard sheet
        back()
        awaitText("Каталог упражнений")
        compose.onNodeWithText("Выйти без сохранения?").assertDoesNotExist()
        compose.onNodeWithTag("catalog-search-input").assertTextContains(longQuery)
        compose.onNodeWithTag("chip-custom-only-active").assertIsDisplayed()

        // Re-open create, edit fields, verify discard sheet opens when dirty, stay, then save
        compose.onNodeWithTag("empty-create-exercise").performClick()
        compose.onNodeWithTag("exercise-name-input").performTextReplacement("Тяга Т-грифа")
        back()
        awaitText("Выйти без сохранения?")
        tap("Остаться в редакторе")

        compose.onNodeWithTag("exercise-type-field").performClick()
        tap("Вес и повторы")
        compose.onNodeWithTag("exercise-primary-muscle-field").performScrollTo().performClick()
        compose.onNodeWithTag("primary-muscle-BACK").performScrollTo().performClick()
        compose.onNodeWithTag("exercise-equipment-field").performScrollTo().performClick()
        compose.onNodeWithTag("equipment-option-BARBELL").performScrollTo().performClick()
        compose.onNodeWithTag("equipment-confirm").performClick()
        compose.onNodeWithTag("editor-difficulty-2").performScrollTo().performClick()
        compose.onNodeWithTag("exercise-technique-input").performScrollTo().performTextReplacement("Спина прямая")
        tap("Сохранить упражнение")

        // Lands directly on the new exercise's H3 passport card
        awaitText("Своё упражнение")
        compose.onNodeWithText("Тяга Т-грифа").assertIsDisplayed()
        compose.onNodeWithText("Спина").assertIsDisplayed()
        compose.onNodeWithText("Штанга").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Средний").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Спина прямая").performScrollTo().assertIsDisplayed()

        // Back from card returns to catalog with preserved search & filters (skipping create screen)
        back()
        awaitText("Каталог упражнений")
        compose.onNodeWithTag("catalog-search-input").assertTextContains(longQuery)
        compose.onNodeWithTag("chip-custom-only-active").assertIsDisplayed()
    }

    @Test
    fun editFromSettingsCardRenamesAndLocksTypeWhenUsed() {
        val app = ApplicationProvider.getApplicationContext<FittyApplication>()
        val container = app.appContainer(null)
        val initialName = "Своя тяга гантели"
        runBlocking {
            val created = container.catalog.create(initialName, ExerciseType.WEIGHT_AND_REPS)
            container.programs.saveProgram(
                TrainingProgram(
                    id = 0,
                    name = "Силовая",
                    days = listOf(
                        TrainingDay(
                            id = 0,
                            name = "День А",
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
        }

        tapTab("Настройки")
        awaitText("Каталог упражнений")
        compose.scrollAboveBottomBar("Каталог упражнений").performClick()

        compose.onNodeWithTag("chip-custom-only").performClick()
        awaitText(initialName)
        tap(initialName)
        awaitText("Своё упражнение")

        compose.onNodeWithContentDescription("Редактировать").performClick()
        awaitText("Редактирование")
        compose.awaitNode(androidx.compose.ui.test.hasTestTag("exercise-type-locked"))
        compose.onNodeWithTag("exercise-type-locked").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Тип записи нельзя изменить", substring = true).performScrollTo().assertIsDisplayed()

        compose.onNodeWithTag("exercise-name-input").performTextReplacement("Тяга гантели в наклоне")
        tap("Сохранить изменения")

        // Returns to updated H3 card
        awaitText("Своё упражнение")
        awaitText("Тяга гантели в наклоне")

        // Program exercise name was cascaded
        runBlocking {
            val program = requireNotNull(container.programs.homeProgram.first())
            assertEquals("Тяга гантели в наклоне", program.days.single().exercises.single().name)
        }
    }

    @Test
    fun dayReplaceQuickSwapPreservesCompatibleGoalsAndCardShowsAmberPreviewOnIncompatibleType() {
        val app = ApplicationProvider.getApplicationContext<FittyApplication>()
        val container = app.appContainer(null)
        runBlocking {
            container.programs.saveProgram(
                TrainingProgram(
                    id = 0,
                    name = "Чередование",
                    alternatingWeeks = true,
                    lightWeekRule = LightWeekRule.EASIER_SETS,
                    days = listOf(
                        TrainingDay(
                            id = 0,
                            name = "День А",
                            exercises = listOf(
                                TrainingExercise(
                                    id = 0,
                                    name = "Жим штанги лёжа",
                                    recommendedSets = 3,
                                    goal = ExerciseGoal.Repetitions(8, 12),
                                    catalogExerciseId = "barbell-bench-press",
                                    type = ExerciseType.WEIGHT_AND_REPS,
                                    progressionEnabled = false,
                                    lightManualOverride = true,
                                    lightRecommendedSets = 2,
                                    lightGoal = ExerciseGoal.Repetitions(6, 10),
                                ),
                                TrainingExercise(
                                    id = 0,
                                    name = "Приседания со штангой",
                                    recommendedSets = 4,
                                    goal = ExerciseGoal.Repetitions(6, 8),
                                    catalogExerciseId = "barbell-squat",
                                    type = ExerciseType.WEIGHT_AND_REPS,
                                    progressionEnabled = true,
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }

        awaitText("Мои программы")
        tap("Мои программы")
        awaitText("Чередование")
        compose.onNodeWithContentDescription("Меню программы «Чередование»").performClick()
        tap("Редактировать")
        awaitText("День А")
        compose.onNodeWithText("День А").performScrollTo().performClick()
        awaitText("Жим штанги лёжа")
        tap("Жим штанги лёжа")

        compose.onNodeWithText("⇄ Заменить упражнение").performScrollTo().performClick()
        awaitText("Замена · в дне")
        compose.onNodeWithText("Вместо: Жим штанги лёжа").assertIsDisplayed()

        // Current slot exercise is excluded from list
        search("Жим штанги лёжа")
        awaitText("Ничего не найдено")

        // Other day exercise remains visible with non-blocking "В дне" badge
        search("Приседания со штангой")
        awaitText("Приседания со штангой")
        compose.onNodeWithText("В дне").assertIsDisplayed()
        compose.onNodeWithContentDescription("Заменить на Приседания со штангой").assertIsDisplayed()

        // Compatible replacement via right ⇄ strip (WEIGHT_AND_REPS -> REPS)
        search("Отжимания")
        awaitText("Отжимания")
        compose.onNodeWithContentDescription("Заменить на Отжимания").performClick()

        // Returns to day editor, stays expanded in place with preserved target, manual light & disabled progression
        awaitText("Отжимания")
        compose.onNodeWithTag("day-name").assertTextContains("День А")
        compose.onNodeWithTag("recommendation-sets").performScrollTo().assertTextContains("3")
        compose.onNodeWithTag("heavy-range-min").performScrollTo().assertTextContains("8")
        compose.onNodeWithTag("heavy-range-max").performScrollTo().assertTextContains("12")
        compose.onNodeWithTag("light-sets").performScrollTo().assertTextContains("2")
        compose.onNodeWithTag("light-range-min").performScrollTo().assertTextContains("6")
        compose.onNodeWithTag("light-range-max").performScrollTo().assertTextContains("10")
        compose.onNodeWithContentDescription("Прогрессия для «Отжимания»").performScrollTo().assertIsOff()

        // Incompatible replacement via H3 card (REPS -> DURATION)
        compose.onNodeWithText("⇄ Заменить упражнение").performScrollTo().performClick()
        awaitText("Замена · в дне")
        compose.onNodeWithText("Вместо: Отжимания").assertIsDisplayed()
        search("ланка на предп")
        awaitText("Планка на предплечьях")
        tap("Планка на предплечьях")

        awaitText("⇄ Выбрать для замены")
        compose.onNodeWithContentDescription("Редактировать").assertDoesNotExist()
        compose.onNodeWithContentDescription("Ещё").assertDoesNotExist()
        compose.onNodeWithTag("day-replace-incompatible-preview").assertIsDisplayed()
        compose.onNodeWithText("Было → Станет").assertIsDisplayed()
        compose.onNodeWithText("Без цели", substring = true).assertIsDisplayed()
        tap("⇄ Выбрать для замены")

        awaitText("Планка на предплечьях")
        compose.onNodeWithTag("day-name").assertTextContains("День А")
        compose.onNodeWithTag("recommendation-sets").performScrollTo().assertTextContains("3")
        compose.onNodeWithTag("recommendation-duration").performScrollTo().assertTextContains("Без цели")
        compose.onNodeWithContentDescription("Прогрессия для «Планка на предплечьях»").performScrollTo().assertIsOff()
        compose.onNodeWithText("Лёгкая неделя — как тяжёлая").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun dayReplaceCreateNewExerciseReplacesSlotAndKeepsCardExpanded() {
        openDayDraft("День рук")
        val initial = "Жим штанги лёжа"
        tap("Добавить упражнение")
        search(initial)
        awaitText(initial)
        compose.onNodeWithContentDescription("Добавить $initial").performClick()
        compose.onNodeWithTag("recommendation-sets").performScrollTo().performTextReplacement("3")
        compose.onNodeWithTag("recommendation-repetitions").performScrollTo().performTextReplacement("10")

        compose.onNodeWithText("⇄ Заменить упражнение").performScrollTo().performClick()
        awaitText("Замена · в дне")
        val customName = "Жим в тренажёре Хаммер"
        search(customName)
        compose.onNodeWithTag("empty-create-exercise").performClick()

        compose.onNodeWithTag("exercise-name-input").assertTextContains(customName)
        compose.onNodeWithTag("exercise-type-field").performClick()
        tap("Вес и повторы")
        tap("Создать и заменить в дне")

        compose.awaitNode(hasTestTag("day-name"))
        awaitText(customName)
        compose.onNodeWithTag("day-name").assertTextContains("День рук")
        compose.onNodeWithText(initial).assertDoesNotExist()
        compose.onNodeWithTag("recommendation-sets").performScrollTo().assertTextContains("3")
        compose.onNodeWithTag("recommendation-repetitions").performScrollTo().assertTextContains("10")
    }

    @Test
    fun workoutReplaceCatalogFiltersCompatibleTypesHidesCreateReplacesViaCardAndRevertsOriginal() {
        val app = ApplicationProvider.getApplicationContext<FittyApplication>()
        val container = app.appContainer(null)
        runBlocking {
            container.programs.saveProgram(
                TrainingProgram(
                    id = 0,
                    name = "Силовая",
                    days = listOf(
                        TrainingDay(
                            id = 0,
                            name = "День А",
                            exercises = listOf(
                                TrainingExercise(
                                    id = 0,
                                    name = "Жим штанги лёжа",
                                    recommendedSets = 3,
                                    goal = ExerciseGoal.Repetitions(8, 12),
                                    catalogExerciseId = "barbell-bench-press",
                                    type = ExerciseType.WEIGHT_AND_REPS,
                                ),
                                TrainingExercise(
                                    id = 0,
                                    name = "Приседания со штангой",
                                    recommendedSets = 4,
                                    goal = ExerciseGoal.Repetitions(6, 8),
                                    catalogExerciseId = "barbell-squat",
                                    type = ExerciseType.WEIGHT_AND_REPS,
                                ),
                            ),
                        ),
                    ),
                ),
            )
            val dayId = requireNotNull(container.programs.homeProgram.first()).days.single().id
            requireNotNull(container.workouts.startWorkout(dayId))
        }

        awaitText("Продолжить тренировку")
        tap("Продолжить тренировку")
        awaitText("Жим штанги лёжа")
        compose.onNodeWithTag("workout-exercise-title").performClick()
        compose.awaitNode(hasTestTag("workout-replace-action"))
        compose.onNodeWithTag("workout-replace-action").performClick()

        awaitText("Замена · на сегодня")
        compose.onNodeWithText("Вместо: Жим штанги лёжа").assertIsDisplayed()
        compose.onNodeWithTag("chip-compatible-type-lock").assertIsDisplayed()
        compose.onNodeWithText("Вес и повторы · Повторы").assertIsDisplayed()
        compose.onNodeWithTag("catalog-sticky-create").assertDoesNotExist()
        compose.onNodeWithText("+ Создать упражнение").assertDoesNotExist()

        // Current slot exercise excluded, and no create button on empty search
        search("Жим штанги лёжа")
        awaitText("Ничего не найдено")
        compose.onNodeWithTag("empty-create-exercise").assertDoesNotExist()

        // Incompatible DURATION exercise excluded
        search("Планка на предплечьях")
        awaitText("Ничего не найдено")
        compose.onNodeWithTag("empty-create-exercise").assertDoesNotExist()

        // Other workout exercise remains visible with non-blocking "В тренировке" badge
        search("Приседания со штангой")
        awaitText("Приседания со штангой")
        compose.onNodeWithText("В тренировке").assertIsDisplayed()
        compose.onNodeWithContentDescription("Заменить на Приседания со штангой").assertIsDisplayed()

        // Open H3 passport card of compatible REPS exercise and confirm replacement
        search("тжимани")
        awaitText("Отжимания")
        tap("Отжимания")

        awaitText("⇄ Заменить упражнение")
        compose.onNodeWithContentDescription("Редактировать").assertDoesNotExist()
        compose.onNodeWithContentDescription("Ещё").assertDoesNotExist()
        compose.onNodeWithTag("workout-replace-scope-caption").assertIsDisplayed()
        compose.onNodeWithText("Только на сегодняшнюю тренировку · план программы не изменится").assertIsDisplayed()
        tap("⇄ Заменить упражнение")

        // Collapses to WorkoutRoute with new exercise and temporary replacement status inside technique sheet
        awaitText("Отжимания")
        compose.onNodeWithText("3 × 8–12").assertIsDisplayed()
        compose.onNodeWithTag("workout-exercise-title").performClick()
        compose.awaitNode(hasTestTag("workout-replace-original-name"))
        compose.onNodeWithTag("workout-replace-original-name").assertTextContains("Жим штанги лёжа")
        compose.onNodeWithTag("workout-revert-action").assertIsDisplayed()
        compose.onNodeWithText("Выбрать другую замену").assertIsDisplayed()

        // Open repeat replacement -> sticky bottom revert button restores original exercise & goal
        compose.onNodeWithTag("workout-replace-action").performClick()
        awaitText("Замена · на сегодня")
        compose.onNodeWithText("Вместо: Отжимания").assertIsDisplayed()
        compose.onNodeWithTag("catalog-sticky-revert").assertIsDisplayed()
        compose.onNodeWithText("↺ Вернуть исходное: Жим штанги лёжа").performClick()

        awaitText("Жим штанги лёжа")
        compose.onNodeWithText("3 × 8–12").assertIsDisplayed()
        compose.onNodeWithTag("workout-exercise-title").performClick()
        compose.awaitNode(hasTestTag("workout-replace-action"))
        compose.onNodeWithTag("workout-revert-action").assertDoesNotExist()
        compose.onNodeWithText("Заменить упражнение").assertIsDisplayed()

        // Quick swap via right ⇄ strip, then revert directly via "↺ Вернуть" inside technique sheet
        compose.onNodeWithTag("workout-replace-action").performClick()
        awaitText("Замена · на сегодня")
        search("Отжимания")
        awaitText("Отжимания")
        compose.onNodeWithContentDescription("Заменить на Отжимания").performClick()

        awaitText("Отжимания")
        compose.onNodeWithTag("workout-exercise-title").performClick()
        compose.awaitNode(hasTestTag("workout-revert-action"))
        compose.onNodeWithTag("workout-revert-action").performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasTestTag("workout-revert-action")).fetchSemanticsNodes().isEmpty()
        }
        awaitText("Жим штанги лёжа")
        compose.onNodeWithTag("workout-revert-action").assertDoesNotExist()
    }

    @Test
    fun workoutReplaceDistanceWithNoAlternativesShowsCalmEmptyStateAndReturnsToWorkout() {
        val app = ApplicationProvider.getApplicationContext<FittyApplication>()
        val container = app.appContainer(null)
        runBlocking {
            container.programs.saveProgram(
                TrainingProgram(
                    id = 0,
                    name = "Кардио",
                    days = listOf(
                        TrainingDay(
                            id = 0,
                            name = "Пробежка",
                            exercises = listOf(
                                TrainingExercise(
                                    id = 0,
                                    name = "Бег",
                                    recommendedSets = 1,
                                    goal = ExerciseGoal.Distance(5000.0),
                                    catalogExerciseId = "running",
                                    type = ExerciseType.DISTANCE,
                                ),
                            ),
                        ),
                    ),
                ),
            )
            val dayId = requireNotNull(container.programs.homeProgram.first()).days.single().id
            requireNotNull(container.workouts.startWorkout(dayId))
        }

        awaitText("Продолжить тренировку")
        tap("Продолжить тренировку")
        awaitText("Бег")
        compose.onNodeWithTag("workout-exercise-title").performClick()
        compose.awaitNode(hasTestTag("workout-replace-action"))
        compose.onNodeWithTag("workout-replace-action").performClick()

        awaitText("Замена · на сегодня")
        compose.onNodeWithText("Вместо: Бег").assertIsDisplayed()
        compose.onNodeWithText("Только дистанция").assertIsDisplayed()
        awaitText("Других упражнений этого типа пока нет")
        compose.onNodeWithTag("catalog-sticky-create").assertDoesNotExist()
        compose.onNodeWithTag("workout-replace-empty-back").performClick()

        awaitText("Бег")
        compose.onNodeWithTag("workout-exercise-title").performClick()
        compose.awaitNode(hasTestTag("workout-replace-action"))
        compose.onNodeWithTag("workout-replace-action").assertIsDisplayed()
    }

    @Test
    fun workoutReplaceLocksAfterFirstSetUnlocksAfterDeletingItAndSavesReplacedExerciseToHistory() {
        val app = ApplicationProvider.getApplicationContext<FittyApplication>()
        val container = app.appContainer(null)
        val workoutId = runBlocking {
            container.programs.saveProgram(
                TrainingProgram(
                    id = 0,
                    name = "Силовая",
                    days = listOf(
                        TrainingDay(
                            id = 0,
                            name = "День А",
                            exercises = listOf(
                                TrainingExercise(
                                    id = 0,
                                    name = "Жим штанги лёжа",
                                    recommendedSets = 3,
                                    goal = ExerciseGoal.Repetitions(8),
                                    catalogExerciseId = "barbell-bench-press",
                                    type = ExerciseType.WEIGHT_AND_REPS,
                                ),
                            ),
                        ),
                    ),
                ),
            )
            val dayId = requireNotNull(container.programs.homeProgram.first()).days.single().id
            requireNotNull(container.workouts.startWorkout(dayId))
        }

        awaitText("Продолжить тренировку")
        tap("Продолжить тренировку")
        awaitText("Жим штанги лёжа")

        // Log 1st set -> replacement module stays visible inside technique sheet, locked with 🔒 and caption
        compose.onNodeWithTag("workout-weight-1").performTextReplacement("60")
        compose.onNodeWithTag("workout-repetitions-1").performTextReplacement("8")
        compose.onNodeWithContentDescription("Записать подход 1").performClick()

        compose.onNodeWithTag("workout-exercise-title").performClick()
        compose.awaitNode(hasText("Доступно до записи первого подхода"))
        compose.onNodeWithTag("workout-replace-locked").assertIsDisplayed()
        compose.onNodeWithContentDescription("Замена заблокирована").assertIsDisplayed()
        compose.onNodeWithTag("workout-replace-action").assertDoesNotExist()

        // Delete that sole set -> 0 logged sets -> replacement unlocks again and opens WorkoutReplace
        runBlocking {
            val session = requireNotNull(container.workouts.observeWorkout(workoutId).first())
            val slot = session.exercises.single()
            container.workouts.removeSetPosition(workoutId, slot, position = 1, isRecorded = true)
        }
        compose.awaitNode(hasTestTag("workout-replace-action"))
        compose.onNodeWithTag("workout-replace-action").performClick()
        awaitText("Замена · на сегодня")

        // Quick-replace with dumbbell bench press
        search("Жим гантелей лёжа")
        awaitText("Жим гантелей лёжа")
        compose.onNodeWithContentDescription("Заменить на Жим гантелей лёжа").performClick()
        awaitText("Жим гантелей лёжа")

        // Log 1st set on temporarily replaced exercise -> locked with read-only original name and no revert button
        compose.onNodeWithContentDescription("Сбросить таймер отдыха").performClick()
        compose.onNodeWithTag("workout-weight-1").performTextReplacement("24")
        compose.onNodeWithTag("workout-repetitions-1").performTextReplacement("10")
        compose.onNodeWithContentDescription("Записать подход 1").performClick()

        compose.onNodeWithTag("workout-exercise-title").performClick()
        compose.awaitNode(hasText("Доступно до записи первого подхода"))
        compose.onNodeWithTag("workout-replace-locked").assertIsDisplayed()
        compose.onNodeWithTag("workout-replace-original-name").assertTextContains("Жим штанги лёжа")
        compose.onNodeWithTag("workout-revert-action").assertDoesNotExist()

        // Dismiss technique sheet and finish workout -> Workout history records the actually performed exercise
        compose.onNode(
            androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss),
        ).performSemanticsAction(SemanticsActions.Dismiss)
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasTestTag("workout-technique-sheet")).fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithTag("workout-finish-button").performSemanticsAction(SemanticsActions.OnLongClick)
        awaitText("Тренировка завершена")
        compose.onNodeWithTag("summary-list").performScrollToNode(hasText("Жим гантелей лёжа"))
        compose.onNodeWithText("Жим гантелей лёжа").assertIsDisplayed()
        compose.onNodeWithText("24 кг").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("summary-done-button").performClick()
        tapTab("История")
        compose.awaitNode(hasTestTag("history-calendar-list"))
        compose.onNodeWithTag("history-calendar-list").performScrollToNode(hasText("День А"))
        awaitText("День А")
        tap("День А")
        awaitText("24 кг × 10")
        compose.onNodeWithText("Жим гантелей лёжа").performScrollTo().assertIsDisplayed()
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private fun openDayDraft(name: String) {
        awaitText("Создать программу")
        tap("Создать программу")
        compose.awaitNode(hasTestTag("program-name"))
        compose.onNodeWithTag("program-name").performTextReplacement("Силовая")
        compose.onNodeWithText("Добавить день").performScrollTo().performClick()
        compose.awaitNode(hasTestTag("day-name"))
        compose.onNodeWithTag("day-name").performTextReplacement(name)
    }

    private fun search(query: String) {
        compose.onNodeWithTag("catalog-search-input").performTextReplacement(query)
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun tapTab(label: String) {
        compose.awaitNode(hasContentDescription(label))
        compose.onNodeWithContentDescription(label).performClick()
    }

    private fun back() = compose.onNodeWithContentDescription("Назад").performClick()

    private fun awaitText(text: String) = compose.awaitNode(hasText(text) and !hasSetTextAction())
}

class CatalogNavigationTestApplication : ConsentedTestApplication() {
    override val databaseName = "catalog-navigation-test.db"

    override fun buildDatabase(): FittyDatabase =
        Room.inMemoryDatabaseBuilder(this, FittyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
}
