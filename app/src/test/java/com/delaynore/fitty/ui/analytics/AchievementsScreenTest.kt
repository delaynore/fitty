package com.delaynore.fitty.ui.analytics

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AchievementsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val utc: ZoneId = ZoneId.of("UTC")
    private val epochWeekToday: LocalDate = LocalDate.of(1970, 1, 2)

    private fun sampleDay(): WorkoutSession = WorkoutSession(
        summary = WorkoutSummary(
            id = 1L,
            programName = "Силовая",
            dayName = "Жим",
            startedAtMillis = null,
            finishedAtMillis = null,
        ),
        exercises = listOf(
            WorkoutExercise(
                id = 1L,
                name = "Жим штанги лёжа",
                catalogExerciseId = "barbell-bench-press",
                catalogVariantId = "barbell-bench-press:base",
                type = ExerciseType.WEIGHT_AND_REPS,
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = "Жим штанги лёжа",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                ),
                sets = emptyList(),
            ),
        ),
    )

    @Test
    fun displaysAllFourSectionsAndRoutesExerciseAndWorkoutTaps() {
        val workouts = FakeWorkoutsRepository(trainingDays = mapOf(1L to sampleDay()))
        val secondWorkoutId: Long
        runBlocking {
            val s1 = checkNotNull(workouts.startWorkout(1L))
            val ex1 = checkNotNull(workouts.observeWorkout(s1).first()).exercises.single()
            assertTrue(workouts.logSet(s1, ex1, LoggedSet(1, SetResult.WeightAndReps(70.0, 8))))
            assertTrue(workouts.finishWorkout(s1))

            val s2 = checkNotNull(workouts.startWorkout(1L))
            secondWorkoutId = s2
            val ex2 = checkNotNull(workouts.observeWorkout(s2).first()).exercises.single()
            assertTrue(workouts.logSet(s2, ex2, LoggedSet(1, SetResult.WeightAndReps(80.0, 8))))
            assertTrue(workouts.finishWorkout(s2))
        }

        val formulaFlow = MutableStateFlow(OneRmFormula.EPLEY)
        val viewModel = AchievementsViewModel(
            workouts = workouts,
            oneRmFormula = formulaFlow,
            today = { epochWeekToday },
            zoneId = { utc },
        )

        var openedWorkoutId: Long? = null
        var openedExerciseId: String? = null
        var backClicked = false

        compose.setContent {
            FittyTheme {
                AchievementsScreen(
                    viewModel = viewModel,
                    onBack = { backClicked = true },
                    onOpenWorkout = { openedWorkoutId = it },
                    onOpenExercise = { openedExerciseId = it },
                )
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }

        // All 4 blocks exist (scroll LazyColumn items into view for Robolectric default viewport)
        val list = compose.onNodeWithTag("achievements-list")
        compose.onNodeWithTag("achievements-screen").assertIsDisplayed()
        compose.onNodeWithTag("achievements-streaks-section").assertIsDisplayed()
        compose.onNodeWithTag("achievements-streak-1").assertIsDisplayed()
        compose.onNodeWithTag("achievements-streak-2").assertIsDisplayed()
        compose.onNodeWithTag("achievements-streak-3").assertIsDisplayed()

        list.performScrollToNode(hasTestTag("achievements-records-section"))
        compose.onNodeWithTag("achievements-records-section").assertIsDisplayed()

        list.performScrollToNode(hasTestTag("achievements-milestones-section"))
        compose.onNodeWithTag("achievements-milestones-section").assertIsDisplayed()

        list.performScrollToNode(hasTestTag("achievements-feed-header"))
        compose.onNodeWithTag("achievements-feed-header").assertIsDisplayed()

        // Expand milestones
        list.performScrollToNode(hasTestTag("achievements-milestones-expand"))
        compose.onNodeWithTag("achievements-milestones-expand").performClick()
        compose.waitForIdle()
        list.performScrollToNode(hasText("Скрыть"))
        compose.onNodeWithText("Скрыть").assertIsDisplayed()

        // Tap exercise record -> opens exercise card
        list.performScrollToNode(hasTestTag("achievements-records-section"))
        compose.onAllNodesWithText("Жим штанги лёжа")[0].performClick()
        assertEquals("barbell-bench-press", openedExerciseId)

        // Tap workout record -> opens workout details
        list.performScrollToNode(hasText("Тоннаж тренировки"))
        compose.onAllNodesWithText("Тоннаж тренировки")[0].performClick()
        assertEquals(secondWorkoutId, openedWorkoutId)

        // Back button invokes callback
        compose.onNodeWithContentDescription("Назад").performClick()
        assertEquals(true, backClicked)
    }
}
