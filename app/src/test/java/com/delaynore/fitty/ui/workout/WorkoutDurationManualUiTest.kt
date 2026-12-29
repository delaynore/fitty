package com.delaynore.fitty.ui.workout

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.delaynore.fitty.data.exercises.ExerciseGoal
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
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h800dp-xhdpi")
class WorkoutDurationManualUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun autoModeShowsDialAndDisablesManualToggleWhileTimerRunning() {
        runBlocking {
        var now = 10_000L
        val workouts = FakeWorkoutsRepository(mapOf(10L to durationTemplate()))
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newActiveWorkoutState(workouts, scope, now = { now }, restAutoStart = false)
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

            compose.onNodeWithTag("workout-duration-dial").assertIsDisplayed()
            compose.onNodeWithTag("workout-session-target-bar").assertIsDisplayed()
            compose.onNodeWithTag("workout-duration-mode-auto").assertIsDisplayed()
            compose.onNodeWithTag("workout-duration-mode-manual").assertIsDisplayed().assertIsEnabled()

            // Start timer -> switching to manual is disabled
            compose.onNodeWithTag("workout-duration-start").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("workout-duration-mode-manual").assertIsNotEnabled()

            // Stop after 15 seconds -> logs into set #1 and re-enables manual toggle
            now += 15_000L
            compose.onNodeWithTag("workout-duration-stop").performClick()
            compose.waitForIdle()

            val ex = state.uiState.value.session!!.exercises.single()
            assertEquals(1, ex.sets.size)
            assertEquals(1, ex.sets.single().position)
            assertEquals(SetResult.Duration(15), ex.sets.single().result)
            compose.onNodeWithTag("workout-logged-duration-1").assertIsDisplayed()
            compose.onNodeWithTag("workout-duration-mode-manual").assertIsEnabled()
        } finally {
            scope.cancel()
        }
        }
    }

    @Test
    fun manualModeAt360dpShowsTableWithFormattedLoggedSetsAndNoOverflow() {
        runBlocking {
        val workouts = FakeWorkoutsRepository(mapOf(10L to durationTemplate()))
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newActiveWorkoutState(workouts, scope, now = { 10_000L }, restAutoStart = false)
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

            compose.onNodeWithTag("workout-duration-mode-manual").performClick()
            compose.waitForIdle()

            compose.onNodeWithTag("workout-duration-dial").assertDoesNotExist()
            compose.onNodeWithTag("workout-sets").assertIsDisplayed()
            compose.onNodeWithText("Время, с").assertIsDisplayed()
            compose.onNodeWithTag("workout-duration-1").assertIsDisplayed()
            compose.onNodeWithTag("workout-log-set-1").assertIsDisplayed()

            // Verify confirm button fits within 360dp root width without horizontal overflow
            val rootBounds = compose.onRoot().getUnclippedBoundsInRoot()
            val confirmBounds = compose.onNodeWithTag("workout-log-set-1").getUnclippedBoundsInRoot()
            assertTrue(
                "Confirm button right (${confirmBounds.right}) exceeds root right (${rootBounds.right})",
                confirmBounds.right <= rootBounds.right,
            )

            // Log 75 seconds in one tap -> displayed as 1:15
            compose.onNodeWithTag("workout-duration-1").performTextInput("75")
            compose.waitForIdle()
            compose.onNodeWithTag("workout-log-set-1").performClick()
            compose.waitForIdle()

            compose.onNodeWithTag("workout-logged-duration-1", useUnmergedTree = true).assertIsDisplayed()
            compose.onNodeWithText("1:15").assertIsDisplayed()
        } finally {
            scope.cancel()
        }
        }
    }

    @Test
    fun manualModeAppliesTwoTapRestGuardWhenRestIsActive() {
        runBlocking {
        var now = 10_000L
        val workouts = FakeWorkoutsRepository(mapOf(10L to durationTemplate()))
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newActiveWorkoutState(workouts, scope, now = { now }, restAutoStart = true)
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

            compose.onNodeWithTag("workout-duration-mode-manual").performClick()
            compose.waitForIdle()

            // Log set #1 in one tap -> auto-starts rest for this exercise
            compose.onNodeWithTag("workout-duration-1").performTextInput("60")
            compose.waitForIdle()
            compose.onNodeWithTag("workout-log-set-1").performClick()
            compose.waitForIdle()
            assertEquals(1, state.uiState.value.session!!.exercises.single().sets.size)

            // Set #2 shows rest-guard confirm description; first tap arms guard and shows strip
            compose.onNodeWithContentDescription("Идёт отдых — нажмите дважды, чтобы записать подход 2")
                .assertIsDisplayed()
                .performClick()
            compose.waitForIdle()

            compose.onNodeWithTag("workout-rest-guard-strip").assertIsDisplayed()
            assertEquals(1, state.uiState.value.session!!.exercises.single().sets.size)

            // Second tap within window logs set #2 (using suggestion 60 from set #1)
            now += 1_000L
            compose.onNodeWithTag("workout-log-set-2").performClick()
            compose.waitForIdle()

            val ex = state.uiState.value.session!!.exercises.single()
            assertEquals(2, ex.sets.size)
            assertEquals(SetResult.Duration(60), ex.sets.last().result)
        } finally {
            scope.cancel()
        }
        }
    }

    @Test
    fun switchingModesAndCancellingInputPreservesModeAndRowNumbers() {
        runBlocking {
        val workouts = FakeWorkoutsRepository(mapOf(10L to durationTemplate()))
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newActiveWorkoutState(workouts, scope, now = { 10_000L }, restAutoStart = false)
            state.open(sessionId)
            val ex = state.uiState.value.session!!.exercises.single()
            workouts.logSet(sessionId, ex, LoggedSet(1, SetResult.Duration(60)))
            workouts.logSet(sessionId, ex, LoggedSet(2, SetResult.Duration(70)))
            workouts.logSet(sessionId, ex, LoggedSet(3, SetResult.Duration(80)))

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

            // Switch to manual -> all 3 logged sets visible with m:ss
            compose.onNodeWithTag("workout-duration-mode-manual").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("1:00").assertIsDisplayed()
            compose.onNodeWithText("1:10").assertIsDisplayed()
            compose.onNodeWithText("1:20").assertIsDisplayed()

            // Cancel input on set #2 via editor overflow menu
            compose.onNodeWithContentDescription("Изменить подход 2").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("workout-edit-more-actions").assertIsDisplayed().performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("workout-edit-cancel-input").assertIsDisplayed().performClick()
            compose.waitForIdle()

            // Stays in manual mode; #3 keeps its result; #2 is ready for input with suggestion 60 from #1
            compose.onNodeWithTag("workout-sets").assertIsDisplayed()
            compose.onNodeWithTag("workout-duration-dial").assertDoesNotExist()
            compose.onNodeWithText("1:20").assertIsDisplayed()
            compose.onNodeWithTag("workout-duration-2").assertIsDisplayed()

            // Confirming #2 accepts suggestion 60 from #1 and occupies position 2
            compose.onNodeWithTag("workout-log-set-2").performClick()
            compose.waitForIdle()

            val updated = state.uiState.value.session!!.exercises.single()
            assertEquals(listOf(1, 2, 3), updated.sets.map { it.position }.sorted())
            assertEquals(SetResult.Duration(60), updated.sets.first { it.position == 2 }.result)
            assertEquals(SetResult.Duration(80), updated.sets.first { it.position == 3 }.result)

            // Switch back to auto -> same logged sets visible
            compose.onNodeWithTag("workout-duration-mode-auto").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("workout-duration-dial").assertIsDisplayed()
            compose.onNodeWithTag("workout-logged-duration-2").assertIsDisplayed()
        } finally {
            scope.cancel()
        }
        }
    }

    @Test
    fun manualModeSwipeLeftRevealsCancelInputAndOnlyClearsAfterTap() {
        runBlocking {
        val workouts = FakeWorkoutsRepository(mapOf(10L to durationTemplate()))
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newActiveWorkoutState(workouts, scope, now = { 10_000L }, restAutoStart = false)
            state.open(sessionId)
            val ex = state.uiState.value.session!!.exercises.single()
            workouts.logSet(sessionId, ex, LoggedSet(1, SetResult.Duration(60)))
            workouts.logSet(sessionId, ex, LoggedSet(2, SetResult.Duration(70)))
            workouts.logSet(sessionId, ex, LoggedSet(3, SetResult.Duration(80)))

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

            compose.onNodeWithTag("workout-duration-mode-manual").performClick()
            compose.waitForIdle()

            // Swipe left on logged set #2 -> reveals "Отменить ввод", result remains until tapped
            compose.onNodeWithTag("workout-set-row-2").performTouchInput { swipeLeft() }
            compose.waitForIdle()

            compose.onNodeWithContentDescription("Отменить ввод подхода 2").assertIsDisplayed()
            compose.onNodeWithText("1:10").assertIsDisplayed()
            assertEquals(3, state.uiState.value.session!!.exercises.single().sets.size)

            // Tap "Отменить ввод" -> #2 returns to draft input, #3 keeps its number and result
            compose.onNodeWithContentDescription("Отменить ввод подхода 2").performClick()
            compose.waitForIdle()

            val updated = state.uiState.value.session!!.exercises.single()
            assertEquals(listOf(1, 3), updated.sets.map { it.position }.sorted())
            assertEquals(SetResult.Duration(80), updated.sets.first { it.position == 3 }.result)
            compose.onNodeWithTag("workout-duration-2").assertIsDisplayed()
            compose.onNodeWithText("1:20").assertIsDisplayed()
        } finally {
            scope.cancel()
        }
        }
    }

    @Test
    fun manualModeSwipeRightRevealsDeleteAndOnlyRemovesAfterTap() {
        runBlocking {
        val workouts = FakeWorkoutsRepository(mapOf(10L to durationTemplate()))
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newActiveWorkoutState(workouts, scope, now = { 10_000L }, restAutoStart = false)
            state.open(sessionId)
            val ex = state.uiState.value.session!!.exercises.single()
            workouts.logSet(sessionId, ex, LoggedSet(1, SetResult.Duration(60)))
            workouts.logSet(sessionId, ex, LoggedSet(2, SetResult.Duration(70)))
            workouts.logSet(sessionId, ex, LoggedSet(3, SetResult.Duration(80)))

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

            compose.onNodeWithTag("workout-duration-mode-manual").performClick()
            compose.waitForIdle()

            // Swipe right on logged set #2 -> reveals "Удалить", result remains until tapped
            compose.onNodeWithTag("workout-set-row-2").performTouchInput { swipeRight() }
            compose.waitForIdle()

            compose.onNodeWithContentDescription("Удалить подход 2").assertIsDisplayed()
            compose.onNodeWithText("1:10").assertIsDisplayed()
            assertEquals(3, state.uiState.value.session!!.exercises.single().sets.size)

            // Tap "Удалить" -> row #2 disappears
            compose.onNodeWithContentDescription("Удалить подход 2").performClick()
            compose.waitForIdle()

            val updated = state.uiState.value.session!!.exercises.single()
            assertEquals(
                listOf(SetResult.Duration(60), SetResult.Duration(80)),
                updated.sets.sortedBy { it.position }.map { it.result },
            )
            compose.onNodeWithText("1:10").assertDoesNotExist()
            compose.onNodeWithText("1:20").assertIsDisplayed()
        } finally {
            scope.cancel()
        }
        }
    }

    @Test
    fun tapLoggedSetOpensEditorWithBothActionsAndAutoModeChipSwipeScrollsList() {
        runBlocking {
        val workouts = FakeWorkoutsRepository(mapOf(10L to durationTemplate()))
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val state = newActiveWorkoutState(workouts, scope, now = { 10_000L }, restAutoStart = false)
            state.open(sessionId)
            val ex = state.uiState.value.session!!.exercises.single()
            for (pos in 1..6) {
                workouts.logSet(sessionId, ex, LoggedSet(pos, SetResult.Duration(50 + pos * 10)))
            }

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

            // Manual mode: tap on logged set #2 opens editor with both actions inside overflow menu
            compose.onNodeWithTag("workout-duration-mode-manual").performClick()
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Изменить подход 2").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("workout-edit-more-actions").assertIsDisplayed().performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("workout-edit-cancel-input").assertIsDisplayed()
            compose.onNodeWithText("Удалить подход").assertIsDisplayed()
            state.closeSetEditor()
            compose.waitForIdle()

            // Auto mode: horizontal swipe on chips scrolls the list without triggering actions
            compose.onNodeWithTag("workout-duration-mode-auto").performClick()
            compose.waitForIdle()
            val chip1Before = compose.onNodeWithTag("workout-logged-duration-1").getUnclippedBoundsInRoot()
            compose.onNodeWithTag("workout-logged-duration-2").performTouchInput { swipeLeft() }
            compose.waitForIdle()
            val chip1After = compose.onNodeWithTag("workout-logged-duration-1").getUnclippedBoundsInRoot()

            assertTrue(
                "Expected chip #1 to scroll left (before=${chip1Before.left}, after=${chip1After.left})",
                chip1After.left < chip1Before.left,
            )
            assertEquals(6, state.uiState.value.session!!.exercises.single().sets.size)
        } finally {
            scope.cancel()
        }
        }
    }

    private fun durationTemplate(): WorkoutSession = WorkoutSession(
        summary = WorkoutSummary(0L, "Силовая", "День А", null, 1L, 10L),
        exercises = listOf(
            WorkoutExercise(
                id = 1L,
                name = "Планка",
                sets = emptyList(),
                recommendedSets = 3,
                type = ExerciseType.DURATION,
                goal = ExerciseGoal.Duration(60),
            ),
        ),
    )

    private fun newActiveWorkoutState(
        workouts: FakeWorkoutsRepository,
        scope: CoroutineScope,
        now: () -> Long,
        restAutoStart: Boolean,
    ): ActiveWorkoutState = ActiveWorkoutState(
        workouts = workouts,
        bootCount = -1,
        timerClock = now,
        setTimerSignals = object : SetTimerSignalScheduler {
            override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
            override fun cancel(token: String) = Unit
            override fun cancelWorkout(workoutId: Long) = Unit
        },
        scope = scope,
        timerStore = NoopWorkoutTimerStore,
        preferencesStore = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restAutoStart = restAutoStart)),
    )
}
