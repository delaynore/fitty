package com.delaynore.fitty.ui.workout

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.NoopWorkoutTimerStore
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkoutCancelInputUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun cancelInputActionHiddenOnEmptyOrSuggestionRowAndClearsTypedDraft() = runBlocking {
        val template = WorkoutSession(
            summary = WorkoutSummary(0L, "Силовая", "День А", null, 1L, 10L),
            exercises = listOf(
                WorkoutExercise(1L, "Жим штанги", emptyList(), recommendedSets = 3, type = ExerciseType.WEIGHT_AND_REPS),
            ),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to template))
        val prevId = requireNotNull(workouts.startWorkout(10L))
        val prevEx = workouts.observeWorkout(prevId).first()!!.exercises.single()
        workouts.logSet(prevId, prevEx, LoggedSet(1, SetResult.WeightAndReps(80.0, 8)))
        workouts.finishWorkout(prevId)

        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newActiveWorkoutState(workouts, scope)
            state.open(sessionId)

            compose.setContent {
                FittyTheme {
                    WorkoutScreen(
                        id = sessionId,
                        activeWorkout = state,
                        onBack = {},
                        onFinished = {},
                    )
                }
            }
            compose.waitForIdle()

            // Suggestion-only row must not show "Отменить ввод"
            compose.onNodeWithTag("workout-cancel-input-1").assertDoesNotExist()

            // Type value -> "Отменить ввод" appears
            compose.onNodeWithTag("workout-weight-1").performTextInput("85")
            compose.waitForIdle()
            compose.onNodeWithTag("workout-cancel-input-1").assertIsDisplayed()

            // Tap "Отменить ввод" -> draft cleared, action hidden again
            compose.onNodeWithTag("workout-cancel-input-1").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("workout-cancel-input-1").assertDoesNotExist()
            assertTrue(state.uiState.value.rows(1L).inputs.isEmpty())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun editSetSheetCancelInputKeepsRowWhileDeleteRemovesIt() = runBlocking {
        val template = WorkoutSession(
            summary = WorkoutSummary(0L, "Силовая", "День А", null, 1L, 10L),
            exercises = listOf(
                WorkoutExercise(1L, "Жим штанги", emptyList(), recommendedSets = 3, type = ExerciseType.WEIGHT_AND_REPS),
            ),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to template))
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newActiveWorkoutState(workouts, scope)
            state.open(sessionId)
            val ex = state.uiState.value.session!!.exercises.single()
            workouts.logSet(sessionId, ex, LoggedSet(1, SetResult.WeightAndReps(60.0, 10)))
            workouts.logSet(sessionId, ex, LoggedSet(2, SetResult.WeightAndReps(65.0, 8)))
            workouts.logSet(sessionId, ex, LoggedSet(3, SetResult.WeightAndReps(70.0, 6)))

            compose.setContent {
                FittyTheme {
                    WorkoutScreen(
                        id = sessionId,
                        activeWorkout = state,
                        onBack = {},
                        onFinished = {},
                    )
                }
            }
            compose.waitForIdle()

            // Open editor for set #2, open more actions menu, and tap "Отменить ввод"
            compose.onNodeWithContentDescription("Изменить подход 2").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("workout-edit-more-actions").assertIsDisplayed().performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("workout-edit-cancel-input").assertIsDisplayed().performClick()
            compose.waitForIdle()

            val afterCancel = state.uiState.value.session!!.exercises.single()
            assertEquals(listOf(1, 3), afterCancel.sets.map { it.position })
            assertTrue(afterCancel.removedPositions.isEmpty())

            // Open editor for set #3, open more actions menu, and tap "Удалить подход" -> row is removed
            compose.onNodeWithTag("workout-sets")
                .performScrollToNode(androidx.compose.ui.test.hasContentDescription("Изменить подход 3"))
            compose.onNodeWithContentDescription("Изменить подход 3").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("workout-edit-more-actions").assertIsDisplayed().performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Удалить подход").performClick()
            compose.waitForIdle()

            val afterDelete = state.uiState.value.session!!.exercises.single()
            assertEquals(listOf(1), afterDelete.sets.map { it.position })
            assertEquals(setOf(3), afterDelete.removedPositions)
        } finally {
            scope.cancel()
        }
    }

    private fun newActiveWorkoutState(
        workouts: FakeWorkoutsRepository,
        scope: CoroutineScope,
    ): ActiveWorkoutState = ActiveWorkoutState(
        workouts = workouts,
        bootCount = -1,
        timerClock = { 10_000L },
        setTimerSignals = object : SetTimerSignalScheduler {
            override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
            override fun cancel(token: String) = Unit
            override fun cancelWorkout(workoutId: Long) = Unit
        },
        scope = scope,
        timerStore = NoopWorkoutTimerStore,
        preferencesStore = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restAutoStart = false)),
    )
}
