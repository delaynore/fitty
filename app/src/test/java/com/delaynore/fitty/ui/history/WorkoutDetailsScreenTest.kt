package com.delaynore.fitty.ui.history

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class WorkoutDetailsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun hero2AndFourExerciseTypeCardsRenderTotalsAndHideEmptyExercises() {
        val zone = ZoneId.systemDefault()
        val finishedAt = ZonedDateTime.of(2026, 11, 26, 19, 42, 0, 0, zone).toInstant().toEpochMilli()
        val startedAt = finishedAt - 44 * 60_000L

        val session = WorkoutSession(
            summary = WorkoutSummary(
                id = 42L,
                programName = "Силовая база верх и низ",
                dayName = "Тяжёлый день груди и спины",
                startedAtMillis = startedAt,
                finishedAtMillis = finishedAt,
                weekVariant = WeekVariant.HEAVY,
                isLightened = true,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Жим штанги лёжа",
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(62.5, 10), id = 11L),
                        LoggedSet(2, SetResult.WeightAndReps(62.5, 10), id = 12L),
                        LoggedSet(3, SetResult.WeightAndReps(62.5, 11), id = 13L),
                    ),
                    type = ExerciseType.WEIGHT_AND_REPS,
                ),
                WorkoutExercise(
                    id = 2L,
                    name = "Подтягивания",
                    sets = listOf(
                        LoggedSet(1, SetResult.Reps(12), id = 21L),
                        LoggedSet(2, SetResult.Reps(12), id = 22L),
                        LoggedSet(3, SetResult.Reps(11), id = 23L),
                    ),
                    type = ExerciseType.REPS,
                ),
                WorkoutExercise(
                    id = 3L,
                    name = "Фермерская прогулка",
                    sets = listOf(
                        LoggedSet(1, SetResult.Distance(60.0), id = 31L),
                        LoggedSet(2, SetResult.Distance(70.0), id = 32L),
                    ),
                    type = ExerciseType.DISTANCE,
                ),
                WorkoutExercise(
                    id = 4L,
                    name = "Бег на дорожке",
                    sets = listOf(
                        LoggedSet(1, SetResult.Distance(1200.0), id = 41L),
                        LoggedSet(2, SetResult.Distance(1000.0), id = 42L),
                    ),
                    type = ExerciseType.DISTANCE,
                ),
                WorkoutExercise(
                    id = 5L,
                    name = "Планка",
                    sets = listOf(
                        LoggedSet(1, SetResult.Duration(65), id = 51L),
                        LoggedSet(2, SetResult.Duration(60), id = 52L),
                    ),
                    type = ExerciseType.DURATION,
                ),
                WorkoutExercise(
                    id = 6L,
                    name = "Пропущенное упражнение без подходов",
                    sets = emptyList(),
                    type = ExerciseType.WEIGHT_AND_REPS,
                ),
            ),
        )

        val repo = InMemoryDetailsRepository(session)
        val store = ViewModelStore()
        val viewModel = WorkoutDetailsViewModel(42L, repo, com.delaynore.fitty.data.exercises.FakeExerciseCatalogRepository())
        store.put("details", viewModel)
        var backClicks = 0
        try {
            compose.setContent {
                FittyTheme {
                    WorkoutDetailsScreen(id = 42L, viewModel = viewModel, onBack = { backClicks++ })
                }
            }

            // Top bar
            compose.onNodeWithText("Детали тренировки").assertIsDisplayed()
            compose.onNodeWithContentDescription("Назад").assertIsDisplayed()

            // Hero 2: ribbon, badge, unwrapped day & program, summary strip
            compose.onNodeWithTag("workout-details-hero-ribbon", useUnmergedTree = true)
                .assertIsDisplayed()
                .assertWidthIsEqualTo(4.dp)
            compose.onNodeWithText("Тяжёлая · Облегчена").assertIsDisplayed()
            compose.onNodeWithText("Тяжёлый день груди и спины").assertIsDisplayed()
            compose.onNodeWithText("Силовая база верх и низ").assertIsDisplayed()
            compose.onNodeWithTag("workout-details-tonnage", useUnmergedTree = true).assertIsDisplayed()
            compose.onNodeWithText("44 мин").assertIsDisplayed()
            compose.onNodeWithText("12").assertIsDisplayed()
            compose.onNodeWithText("5 упр.").assertIsDisplayed()

            // Exercise cards for all 4 types; empty exercise is hidden
            compose.onNodeWithText("Пропущенное упражнение без подходов").assertDoesNotExist()
            compose.onNodeWithText("Жим штанги лёжа").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("62,5 кг × 11").performScrollTo().assertIsDisplayed()

            compose.onNodeWithText("Подтягивания").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("35 повт.").performScrollTo().assertIsDisplayed()

            compose.onNodeWithText("Фермерская прогулка").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("130 м").performScrollTo().assertIsDisplayed()

            compose.onNodeWithText("Бег на дорожке").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("2,2 км").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("1,2 км").performScrollTo().assertIsDisplayed()

            compose.onNodeWithText("Планка").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("2:05").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("1:05").performScrollTo().assertIsDisplayed()

            // Clicking a set row opens the set editor; closing it returns to details
            compose.onNodeWithTag("workout-details-set-51").performScrollTo().performClick()
            compose.onNodeWithText("Итог упражнения после правки").assertIsDisplayed()
            compose.runOnIdle { viewModel.closeSetEditor() }
            compose.onNodeWithText("Итог упражнения после правки").assertDoesNotExist()

            // Back arrow triggers onBack
            compose.onNodeWithContentDescription("Назад").performScrollTo().performClick()
            assertEquals(1, backClicks)
        } finally {
            compose.runOnIdle { store.clear() }
        }
    }

    @Test
    fun aWeightedSetDraftUpdatesThePreviewThenSavingUpdatesBothPersistedTotals() {
        val (workouts, id) = runBlocking { completedWorkout(SetResult.WeightAndReps(60.0, 4)) }
        val store = ViewModelStore()
        val viewModel = WorkoutDetailsViewModel(id, workouts, com.delaynore.fitty.data.exercises.FakeExerciseCatalogRepository())
        store.put("details", viewModel)
        try {
            compose.setContent { FittyTheme { WorkoutDetailsScreen(id, viewModel, onBack = {}) } }
            val tonnage = hasAnyAncestor(hasTestTag("workout-details-tonnage"))
            val exerciseTotal = hasAnyAncestor(hasTestTag("workout-details-exercise-1"))
            compose.onNodeWithText("60 кг × 6").performScrollTo().performClick()
            compose.onNodeWithText("Подход 1 из 2").assertExists()

            val preview = compose.onNodeWithTag("history-set-exercise-total")
            preview.assertTextEquals("600 кг")
            compose.onNodeWithContentDescription("Вес, кг, +2,5").performClick()
            preview.assertTextEquals("615 кг")
            compose.onNode(tonnage and hasText("600 кг")).assertExists()

            val repetitions = compose.onNodeWithTag("history-set-repetitions")
            repetitions.performTextReplacement("0")
            compose.onNodeWithText("Целое число от 1").assertExists()
            compose.onNodeWithText("Сохранить").assertIsNotEnabled()
            repetitions.performTextReplacement("7")
            preview.assertTextEquals("677,5 кг")
            compose.onNodeWithText("Сохранить").performScrollTo().performClick()

            preview.assertDoesNotExist()
            compose.onNodeWithText("62,5 кг × 7").assertExists()
            compose.onNode(exerciseTotal and hasText("677,5 кг")).assertExists()
            compose.onNode(tonnage and hasText("677,5 кг")).assertExists()
        } finally {
            compose.runOnIdle { store.clear() }
        }
    }

    @Test
    fun hero2HidesTonnageWithoutWeightedExercisesAndHidesDurationOverEightHours() {
        val zone = ZoneId.systemDefault()
        val finishedAt = ZonedDateTime.of(2026, 11, 26, 19, 42, 0, 0, zone).toInstant().toEpochMilli()
        val startedAt = finishedAt - (8 * 60 + 1) * 60_000L

        val session = WorkoutSession(
            summary = WorkoutSummary(
                id = 7L,
                programName = "Домашняя",
                dayName = "Турник и пресс",
                startedAtMillis = startedAt,
                finishedAtMillis = finishedAt,
                weekVariant = WeekVariant.REGULAR,
                isLightened = false,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Отжимания",
                    sets = listOf(LoggedSet(1, SetResult.Reps(20), id = 101L)),
                    type = ExerciseType.REPS,
                ),
            ),
        )

        val repo = InMemoryDetailsRepository(session)
        val store = ViewModelStore()
        val viewModel = WorkoutDetailsViewModel(7L, repo, com.delaynore.fitty.data.exercises.FakeExerciseCatalogRepository())
        store.put("details-no-tonnage", viewModel)
        try {
            compose.setContent {
                FittyTheme {
                    WorkoutDetailsScreen(id = 7L, viewModel = viewModel, onBack = {})
                }
            }

            compose.onNodeWithTag("workout-details-hero-ribbon", useUnmergedTree = true).assertDoesNotExist()
            compose.onNodeWithTag("workout-details-tonnage", useUnmergedTree = true).assertDoesNotExist()
            compose.onNodeWithTag("workout-details-duration", useUnmergedTree = true).assertDoesNotExist()
            compose.onNodeWithText("Тоннаж").assertDoesNotExist()
            compose.onNodeWithText("Длительность").assertDoesNotExist()
            compose.onNodeWithText("1 упр.").assertIsDisplayed()
        } finally {
            compose.runOnIdle { store.clear() }
        }
    }

    @Test
    fun compactADeleteSheetCanBeDismissedOrConfirmedToDeleteWorkout() {
        val zone = ZoneId.systemDefault()
        val finishedAt = ZonedDateTime.of(2026, 11, 26, 19, 42, 0, 0, zone).toInstant().toEpochMilli()
        val startedAt = finishedAt - 44 * 60_000L

        val session = WorkoutSession(
            summary = WorkoutSummary(
                id = 99L,
                programName = "Силовая",
                dayName = "День А",
                startedAtMillis = startedAt,
                finishedAtMillis = finishedAt,
                weekVariant = WeekVariant.LIGHT,
                isLightened = false,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Жим лёжа",
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(60.0, 8), id = 1L),
                        LoggedSet(2, SetResult.WeightAndReps(60.0, 8), id = 2L),
                    ),
                    type = ExerciseType.WEIGHT_AND_REPS,
                ),
            ),
        )

        val repo = InMemoryDetailsRepository(session)
        val store = ViewModelStore()
        val viewModel = WorkoutDetailsViewModel(99L, repo, com.delaynore.fitty.data.exercises.FakeExerciseCatalogRepository())
        store.put("details-delete", viewModel)
        var backClicks = 0
        try {
            compose.setContent {
                FittyTheme {
                    WorkoutDetailsScreen(id = 99L, viewModel = viewModel, onBack = { backClicks++ })
                }
            }

            compose.onNodeWithText("Удалить тренировку из истории").performScrollTo().performClick()
            compose.onNodeWithText("Удалить тренировку?").assertIsDisplayed()
            compose.onNodeWithTag("delete-workout-summary-card").assertIsDisplayed()
            compose.onNode(
                hasAnyAncestor(isDialog()) and hasText("26 ноября 2026 · 19:42 · 44 мин"),
            ).assertIsDisplayed()
            compose.onNode(
                hasAnyAncestor(isDialog()) and hasText("Силовая · 2 подхода"),
            ).assertIsDisplayed()
            compose.onNodeWithText(
                "Запись удалится навсегда без возможности отмены. Статус тренировочной недели не изменится.",
            ).assertIsDisplayed()

            // Dismiss with "Оставить тренировку"
            compose.onNodeWithText("Оставить тренировку").performClick()
            compose.onNodeWithText("Удалить тренировку?").assertDoesNotExist()
            assertEquals(1, repo.remainingCount())
            assertEquals(0, backClicks)

            // Re-open and confirm deletion
            compose.onNodeWithText("Удалить тренировку из истории").performScrollTo().performClick()
            compose.onNode(hasAnyAncestor(isDialog()) and hasText("Удалить тренировку")).performClick()
            compose.runOnIdle {
                assertEquals(0, repo.remainingCount())
                assertEquals(1, backClicks)
            }
        } finally {
            compose.runOnIdle { store.clear() }
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun hero2SummaryStripWrapsCleanlyAtLargeFontScale() {
        val zone = ZoneId.systemDefault()
        val finishedAt = ZonedDateTime.of(2026, 11, 26, 19, 42, 0, 0, zone).toInstant().toEpochMilli()
        val startedAt = finishedAt - (7 * 60 + 15) * 60_000L

        val session = WorkoutSession(
            summary = WorkoutSummary(
                id = 55L,
                programName = "Базовая программа",
                dayName = "Полный день",
                startedAtMillis = startedAt,
                finishedAtMillis = finishedAt,
                weekVariant = WeekVariant.HEAVY,
                isLightened = false,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Приседания со штангой",
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(100.0, 10), id = 1L)),
                    type = ExerciseType.WEIGHT_AND_REPS,
                ),
            ),
        )

        val repo = InMemoryDetailsRepository(session)
        val store = ViewModelStore()
        val viewModel = WorkoutDetailsViewModel(55L, repo, com.delaynore.fitty.data.exercises.FakeExerciseCatalogRepository())
        store.put("details-large-font", viewModel)
        try {
            compose.setContent {
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density = baseDensity.density, fontScale = 2f),
                ) {
                    FittyTheme {
                        Box(Modifier.width(320.dp)) {
                            WorkoutDetailsScreen(id = 55L, viewModel = viewModel, onBack = {})
                        }
                    }
                }
            }

            val tonnage = compose.onNodeWithTag("workout-details-tonnage", useUnmergedTree = true)
            val sets = compose.onNodeWithTag("workout-details-sets", useUnmergedTree = true)
            tonnage.assertIsDisplayed()
            compose.onNodeWithTag("workout-details-duration", useUnmergedTree = true).assertIsDisplayed()
            sets.assertIsDisplayed()
            val setsBounds = sets.getUnclippedBoundsInRoot()
            val tonnageBounds = tonnage.getUnclippedBoundsInRoot()
            assertTrue("Sets $setsBounds should wrap below tonnage $tonnageBounds", setsBounds.top >= tonnageBounds.bottom)
            compose.onAllNodesWithTag("workout-details-summary-divider", useUnmergedTree = true)
                .assertCountEquals(2)
        } finally {
            compose.runOnIdle { store.clear() }
        }
    }
}

private class InMemoryDetailsRepository(
    initial: WorkoutSession,
    private val delegate: FakeWorkoutsRepository = FakeWorkoutsRepository(),
) : WorkoutsRepository by delegate {
    private val sessionFlow = MutableStateFlow<WorkoutSession?>(initial)

    override fun observeWorkout(id: Long): Flow<WorkoutSession?> = sessionFlow

    override suspend fun deleteCompletedWorkout(sessionId: Long): Boolean {
        val current = sessionFlow.value ?: return false
        if (current.summary.id != sessionId) return false
        sessionFlow.update { null }
        return true
    }

    fun remainingCount(): Int = if (sessionFlow.value != null) 1 else 0
}
