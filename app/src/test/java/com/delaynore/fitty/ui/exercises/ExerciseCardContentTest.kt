package com.delaynore.fitty.ui.exercises

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.Equipment
import com.delaynore.fitty.data.exercises.ExerciseProgramUsage
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.MuscleGroup
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.ui.theme.FittyTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExerciseCardContentTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun builtInSettingsCardShowsPassportWithoutEditOrMenuActions() {
        val exercise = CatalogExercise(
            id = "plank",
            name = "Планка на предплечьях с удержанием нейтрального положения спины",
            type = ExerciseType.DURATION,
            equipment = setOf(Equipment.NONE),
            primaryMuscle = MuscleGroup.ABS,
            assistingMuscles = setOf(MuscleGroup.GLUTES, MuscleGroup.SHOULDERS),
            difficulty = TechniqueDifficulty.BEGINNER,
            technique = "Поставь локти под плечи и держи корпус ровно.",
        )

        compose.setContent {
            FittyTheme {
                ExerciseCardContent(
                    exercise = exercise,
                    mode = ExerciseCardMode.SettingsBrowse,
                    onBack = {},
                )
            }
        }

        compose.onNodeWithText("Встроенное").assertIsDisplayed()
        compose.onNodeWithText("Своё упражнение").assertDoesNotExist()
        compose.onNodeWithTag("exercise-card-title").assertIsDisplayed()
        compose.onNodeWithText(exercise.name).assertIsDisplayed()
        compose.onNodeWithText("Тип записи").assertIsDisplayed()
        compose.onNodeWithText("Время").assertIsDisplayed()
        compose.onNodeWithText("Мышцы").assertIsDisplayed()
        compose.onNodeWithText("Мышцы живота").assertIsDisplayed()
        compose.onNodeWithText("Вспомогательные: Ягодицы, Плечи").assertIsDisplayed()
        compose.onNodeWithText("Инвентарь").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Без инвентаря").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Сложность техники").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Начальный").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Техника выполнения").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Поставь локти под плечи и держи корпус ровно.").performScrollTo().assertIsDisplayed()

        compose.onNodeWithContentDescription("Редактировать").assertDoesNotExist()
        compose.onNodeWithContentDescription("Ещё").assertDoesNotExist()
        compose.onNodeWithTag("exercise-card-cta").assertDoesNotExist()
    }

    @Test
    fun customSettingsCardShowsEditAndMoreMenuActions() {
        val exercise = CatalogExercise(
            id = "custom:1",
            name = "Тяга Т-грифа в наклоне",
            type = ExerciseType.WEIGHT_AND_REPS,
            equipment = emptySet(),
            primaryMuscle = null,
            assistingMuscles = emptySet(),
            difficulty = null,
            technique = null,
        )
        var editClicked = false
        var deleteRequested = false

        compose.setContent {
            FittyTheme {
                ExerciseCardContent(
                    exercise = exercise,
                    mode = ExerciseCardMode.SettingsBrowse,
                    onBack = {},
                    onEdit = { editClicked = true },
                    onRequestDelete = { deleteRequested = true },
                )
            }
        }

        compose.onNodeWithText("Своё упражнение").assertIsDisplayed()
        compose.onNodeWithText("Не указаны").assertIsDisplayed()
        compose.onNodeWithText("Не указан").assertIsDisplayed()
        compose.onNodeWithText("Не указана").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Описание техники не указано.").performScrollTo().assertIsDisplayed()

        compose.onNodeWithContentDescription("Редактировать").performClick()
        assertTrue(editClicked)

        compose.onNodeWithContentDescription("Ещё").performClick()
        compose.onNodeWithText("Удалить").performClick()
        assertTrue(deleteRequested)
    }

    @Test
    fun dayPickCardHidesCustomActionsAndAdaptsBadgeAndCtaForAlreadyInDay() {
        val exercise = CatalogExercise(
            id = "custom:2",
            name = "Своя тяга",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        var selected = false

        compose.setContent {
            FittyTheme {
                ExerciseCardContent(
                    exercise = exercise,
                    mode = ExerciseCardMode.DayPick(alreadyInDay = true),
                    onBack = {},
                    onSelect = { selected = true },
                )
            }
        }

        compose.onNodeWithText("Своё упражнение").assertIsDisplayed()
        compose.onNodeWithText("Уже в дне").assertIsDisplayed()
        compose.onNodeWithContentDescription("Редактировать").assertDoesNotExist()
        compose.onNodeWithContentDescription("Ещё").assertDoesNotExist()
        compose.onNodeWithText("+ Добавить ещё раз в день").assertIsDisplayed().performClick()
        assertTrue(selected)
    }

    @Test
    fun blockedAndConfirmDeleteSheetsRenderExpectedCopyAndCallbacks() {
        val exercise = CatalogExercise(
            id = "custom:3",
            name = "Своё упражнение",
            type = ExerciseType.REPS,
            primaryMuscle = MuscleGroup.CHEST,
        )
        var dismissed = false

        compose.setContent {
            FittyTheme {
                ExerciseCardContent(
                    exercise = exercise,
                    mode = ExerciseCardMode.SettingsBrowse,
                    deleteSheet = ExerciseDeleteSheet.Blocked(
                        listOf(
                            ExerciseProgramUsage(1, "Силовая", 10, "День А"),
                            ExerciseProgramUsage(2, "Фулбоди", 20, "День 1"),
                        ),
                    ),
                    onBack = {},
                    onDismissDeleteSheet = { dismissed = true },
                )
            }
        }

        compose.onNodeWithText("Нельзя удалить").assertIsDisplayed()
        compose.onNodeWithText("Силовая").assertIsDisplayed()
        compose.onNodeWithText("День А").assertIsDisplayed()
        compose.onNodeWithText("Фулбоди").assertIsDisplayed()
        compose.onNodeWithText("День 1").assertIsDisplayed()
        compose.onNodeWithText("Понятно").performClick()
        assertTrue(dismissed)
    }
}
