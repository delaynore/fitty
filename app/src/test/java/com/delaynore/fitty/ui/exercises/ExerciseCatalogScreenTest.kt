package com.delaynore.fitty.ui.exercises

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import kotlinx.serialization.Serializable
import com.delaynore.fitty.data.exercises.BuiltInExercises
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.Equipment
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.FakeExerciseCatalogRepository
import com.delaynore.fitty.data.exercises.MuscleGroup
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.ui.theme.FittyTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExerciseCatalogScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun filterSheetUpdatesLiveCountAcrossDifficultyMuscleRoleEquipmentAndReset() {
        val catalog = FakeExerciseCatalogRepository()
        val benchPress = BuiltInExercises.all.single { it.id == "dumbbell-bench-press" }
        val plank = BuiltInExercises.all.single { it.id == "plank" }
        val pulldown = BuiltInExercises.all.single { it.id == "lat-pulldown" }
        val customBeginner = CatalogExercise(
            id = "custom:1",
            name = "Своё упражнение",
            type = ExerciseType.REPS,
            equipment = setOf(Equipment.NONE),
            primaryMuscle = MuscleGroup.CHEST,
            assistingMuscles = setOf(MuscleGroup.BICEPS),
            difficulty = TechniqueDifficulty.BEGINNER,
        )
        catalog.allExercises.value = listOf(benchPress, plank, pulldown, customBeginner)

        compose.setContent {
            FittyTheme {
                ExerciseCatalogScreen(
                    viewModel = viewModel { ExerciseCatalogViewModel(catalog) },
                    onBack = {},
                    onOpenExercise = {},
                )
            }
        }

        compose.onNodeWithContentDescription("Фильтры").performClick()
        compose.onNodeWithText("Показать 4").assertIsDisplayed()

        // Tap single difficulty label, then reset via "Любая"
        compose.onNodeWithTag("filter-difficulty-label-BEGINNER").performScrollTo().performClick()
        compose.onNodeWithText("Показать 3").assertIsDisplayed()
        compose.onNodeWithTag("filter-difficulty-any").performScrollTo().performClick()
        compose.onNodeWithText("Показать 4").assertIsDisplayed()

        // Open Muscles accordion: role is disabled until a muscle is selected
        compose.onNodeWithTag("filter-accordion-muscles").performScrollTo().performClick()
        compose.onNodeWithTag("filter-muscle-role-ASSISTING").assertIsNotEnabled()
        compose.onNodeWithTag("filter-muscle-search").performTextReplacement("бицепс")
        compose.onNodeWithText("Бицепс").performScrollTo().performClick()
        compose.onNodeWithTag("filter-muscle-role-ASSISTING").assertIsEnabled()
        compose.onNodeWithText("Показать 0").assertIsDisplayed()
        compose.onNodeWithTag("filter-muscle-role-ASSISTING").performClick()
        compose.onNodeWithText("Показать 2").assertIsDisplayed()
        compose.onNodeWithTag("filter-muscle-search-clear").performClick()

        // Open Equipment accordion: specific equipment then NONE replaces specific
        compose.onNodeWithTag("filter-accordion-equipment").performScrollTo().performClick()
        compose.onNodeWithTag("filter-equipment-DUMBBELLS").performScrollTo().performClick()
        compose.onNodeWithTag("filter-equipment-NONE").performScrollTo().performClick()
        compose.onNodeWithText("Показать 1").assertIsDisplayed()

        // Reset clears all 4 dimensions
        compose.onNodeWithTag("filter-sheet-reset").performClick()
        compose.onNodeWithText("Показать 4").assertIsDisplayed()
    }

    @Test
    fun applyingTwoOrMoreFiltersShowsChipsBadgeAndClearAllChip() {
        val catalog = FakeExerciseCatalogRepository()
        val customWithMuscle = CatalogExercise(
            id = "custom:chest",
            name = "Жим свой",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryMuscle = MuscleGroup.CHEST,
            difficulty = TechniqueDifficulty.INTERMEDIATE,
        )
        val customWithoutMuscle = CatalogExercise(
            id = "custom:empty",
            name = "Своё без мышцы",
            type = ExerciseType.REPS,
            primaryMuscle = null,
            difficulty = null,
        )
        catalog.allExercises.value = listOf(
            BuiltInExercises.all.single { it.id == "dumbbell-bench-press" },
            customWithMuscle,
            customWithoutMuscle,
        )

        compose.setContent {
            FittyTheme {
                ExerciseCatalogScreen(
                    viewModel = viewModel { ExerciseCatalogViewModel(catalog) },
                    onBack = {},
                    onOpenExercise = {},
                )
            }
        }

        // Toggle quick chip "Только свои"
        compose.onNodeWithTag("chip-custom-only").performClick()
        compose.onNodeWithText("Жим свой").assertIsDisplayed()
        compose.onNodeWithText("Своё без мышцы").assertIsDisplayed()
        compose.onNodeWithContentDescription("Фильтры (1)").assertIsDisplayed()
        compose.onNodeWithTag("chip-reset-all").assertDoesNotExist()

        // Add difficulty filter -> 2 active filters, unset custom exercise is hidden
        compose.onNodeWithContentDescription("Фильтры (1)").performClick()
        compose.onNodeWithTag("filter-difficulty-label-INTERMEDIATE").performClick()
        compose.onNodeWithText("Показать 1").performClick()

        compose.onNodeWithContentDescription("Фильтры (2)").assertIsDisplayed()
        compose.onNodeWithTag("chip-custom-only-active").assertIsDisplayed()
        compose.onNodeWithTag("chip-difficulty-active").assertIsDisplayed()
        compose.onNodeWithTag("chip-reset-all").assertIsDisplayed()
        compose.onNodeWithText("Жим свой").assertIsDisplayed()
        compose.onNodeWithText("Своё без мышцы").assertDoesNotExist()

        // Remove single chip in one tap
        compose.onNodeWithTag("chip-difficulty-active").performClick()
        compose.onNodeWithContentDescription("Фильтры (1)").assertIsDisplayed()
        compose.onNodeWithText("Своё без мышцы").assertIsDisplayed()
        compose.onNodeWithTag("chip-reset-all").assertDoesNotExist()
    }

    @Test
    fun emptyStatesShowResetFiltersAndCreateInDayPickAndCalmEmptyForCustomOnly() {
        val catalog = FakeExerciseCatalogRepository()
        catalog.allExercises.value = listOf(
            BuiltInExercises.all.single { it.id == "dumbbell-bench-press" },
        )
        var createdName: String? = null

        compose.setContent {
            FittyTheme {
                ExerciseCatalogScreen(
                    viewModel = viewModel { ExerciseCatalogViewModel(catalog) },
                    onBack = {},
                    onOpenExercise = {},
                    mode = ExerciseCatalogMode.DayPick(),
                    onSelect = {},
                    onCreate = { createdName = it },
                )
            }
        }

        // Calm empty state when "Только свои" is active and user has 0 custom exercises
        compose.onNodeWithTag("chip-custom-only").performClick()
        compose.onNodeWithText("Своих упражнений пока нет").assertIsDisplayed()

        // Non-empty query with active filter -> "Сбросить фильтры (1)" and "Создать «…»"
        compose.onNodeWithTag("catalog-search-input").performTextReplacement("Тяга Т-грифа")
        compose.onNodeWithText("Ничего не найдено").assertIsDisplayed()
        compose.onNodeWithText("Сбросить фильтры (1)").assertIsDisplayed()
        compose.onNodeWithText("Создать «Тяга Т-грифа»").performClick()
        assertEquals("Тяга Т-грифа", createdName)
    }

    @Test
    fun dayPickShowsInDayBadgeStickyCreateAndQuickAddCallback() {
        val catalog = FakeExerciseCatalogRepository()
        val benchPress = BuiltInExercises.all.single { it.id == "dumbbell-bench-press" }
        catalog.allExercises.value = listOf(benchPress)
        var selected: CatalogExercise? = null

        compose.setContent {
            FittyTheme {
                ExerciseCatalogScreen(
                    viewModel = viewModel { ExerciseCatalogViewModel(catalog) },
                    onBack = {},
                    onOpenExercise = {},
                    mode = ExerciseCatalogMode.DayPick(inDayExerciseIds = setOf(benchPress.id)),
                    onSelect = { selected = it },
                    onCreate = {},
                )
            }
        }

        compose.onNodeWithText("Выбор упражнения").assertIsDisplayed()
        compose.onNodeWithText("В дне").assertIsDisplayed()
        compose.onNodeWithTag("catalog-sticky-create").assertIsDisplayed()
        compose.onNodeWithContentDescription("Добавить ${benchPress.name}").performClick()
        assertEquals(benchPress, selected)
    }

    @Test
    fun catalogSessionPreservesSearchAndFiltersAcrossCardAndResetsOnExit() {
        val catalog = FakeExerciseCatalogRepository()
        val benchPress = BuiltInExercises.all.single { it.id == "dumbbell-bench-press" }
        val plank = BuiltInExercises.all.single { it.id == "plank" }
        val exercises = listOf(benchPress, plank)
        catalog.allExercises.value = exercises

        compose.setContent {
            FittyTheme {
                val backStack = rememberNavBackStack(TestSettingsRoute)
                NavDisplay(
                    backStack = backStack,
                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                    entryDecorators = listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator(),
                    ),
                    entryProvider = entryProvider {
                        entry<TestSettingsRoute> {
                            Button(onClick = { backStack.add(TestCatalogRoute) }) { Text("Открыть каталог") }
                        }
                        entry<TestCatalogRoute> {
                            val vm = viewModel { ExerciseCatalogViewModel(catalog) }
                            ExerciseCatalogScreen(
                                viewModel = vm,
                                onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                                onOpenExercise = { id -> backStack.add(TestCardRoute(id)) },
                            )
                        }
                        entry<TestCardRoute> { route ->
                            val exercise = exercises.first { it.id == route.id }
                            ExerciseCardContent(
                                exercise = exercise,
                                mode = ExerciseCardMode.SettingsBrowse,
                                onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                            )
                        }
                    },
                )
            }
        }

        compose.onNodeWithText("Открыть каталог").performClick()
        compose.onNodeWithTag("catalog-search-input").performTextReplacement("гантелей жим")
        compose.onNodeWithContentDescription("Фильтры").performClick()
        compose.onNodeWithTag("filter-difficulty-label-INTERMEDIATE").performScrollTo().performClick()
        compose.onNodeWithTag("filter-sheet-apply").performClick()
        compose.onNodeWithContentDescription("Фильтры (1)").assertIsDisplayed()

        // Open card and return <- : search and filters must persist
        compose.onNodeWithText(benchPress.name).performClick()
        compose.onNodeWithText("Тип записи").assertIsDisplayed()
        compose.onNodeWithContentDescription("Назад").performClick()

        compose.onNodeWithTag("catalog-search-input").assertTextContains("гантелей жим")
        compose.onNodeWithContentDescription("Фильтры (1)").assertIsDisplayed()

        // Exit catalog completely and reopen: search and filters must be reset
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.onNodeWithText("Открыть каталог").performClick()
        compose.onNodeWithTag("catalog-search-input").assertTextContains("")
        compose.onNodeWithContentDescription("Фильтры").assertIsDisplayed()
    }
}

@Serializable internal data object TestSettingsRoute : NavKey
@Serializable internal data object TestCatalogRoute : NavKey
@Serializable internal data class TestCardRoute(val id: String) : NavKey
