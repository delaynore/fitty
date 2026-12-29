package com.delaynore.fitty

import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.platform.workout.EXTRA_EXERCISE_ID
import com.delaynore.fitty.platform.workout.EXTRA_WORKOUT_ID
import com.delaynore.fitty.platform.workout.SetTimerSignalService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = WorkoutTimerTestApplication::class)
class WorkoutTimerScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val application get() = ApplicationProvider.getApplicationContext<WorkoutTimerTestApplication>()

    @Before
    fun setBootCount() {
        Settings.Global.putInt(application.contentResolver, Settings.Global.BOOT_COUNT, 1)
    }

    @After
    fun deleteDatabase() {
        application.deleteDatabase()
    }

    @Test
    fun stoppingAfterReturningFromBackgroundLogsOneSetAndCanBeCorrectedInHistory() {
        seedPlank(goal = 40)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            startWorkout()
            tapTag("workout-duration-start")
            awaitTag("workout-duration-stop")
            compose.onNodeWithContentDescription("Запустить таймер отдыха").assertDoesNotExist()

            withSetTimerSignalService {
                scenario.moveToState(Lifecycle.State.CREATED)
                application.workoutTimeMillis = 49_999L
                compose.waitForIdle()
                assertEquals(0, application.cues)
                application.workoutTimeMillis = 50_000L
                compose.waitUntil(timeoutMillis = 5_000) { application.cues == 1 }
                application.workoutTimeMillis = 57_000L
                scenario.moveToState(Lifecycle.State.RESUMED)
                compose.awaitText("+0:07")
                assertEquals(1, application.cues)
                compose.onNodeWithTag("workout-logged-duration-1", useUnmergedTree = true).assertDoesNotExist()
                tapTag("workout-duration-stop")
                awaitLogged(1, "0:47")
                compose.onNodeWithTag("workout-logged-duration-2", useUnmergedTree = true).assertDoesNotExist()

                compose.onNodeWithContentDescription("Сбросить таймер отдыха").assertExists()
                compose.onNodeWithTag("workout-finish-button").performSemanticsAction(SemanticsActions.OnLongClick)
                compose.awaitText("Тренировка завершена")
                compose.awaitText("0:47")
                compose.onNodeWithTag("summary-done-button").performClick()
                tap("История", description = true)
                awaitTag("history-calendar-list")
                compose.onNodeWithTag("history-calendar-list").performScrollToNode(hasText("A"))
                compose.awaitText("A")
                tap("A")
                awaitHistorySet("0:47").performClick()
                val seconds = compose.onNodeWithTag("history-set-duration")
                seconds.performTextReplacement("59")
                compose.onNodeWithContentDescription("Секунды, +5").performClick()
                compose.onNodeWithTag("history-set-minutes").assertTextEquals("1")
                seconds.assertTextEquals("04")
                compose.onNodeWithContentDescription("Секунды, −5").performClick()
                compose.onNodeWithTag("history-set-minutes").assertTextEquals("0")
                seconds.performTextReplacement("49")

                tap("Сохранить")
                awaitHistorySet("0:49")
            }
        }
        assertPersistedHistoryDuration(49)
    }

    @Test
    fun stoppingWithinTheFirstSecondLogsZeroAndCanBeSavedAgainInHistory() {
        seedPlank(goal = null)
        ActivityScenario.launch(MainActivity::class.java).use {
            startWorkout()
            tapTag("workout-duration-start")
            awaitTag("workout-duration-stop")
            application.workoutTimeMillis = 10_999L
            compose.awaitText("0:00")
            tapTag("workout-duration-stop")
            compose.onNodeWithTag("workout-logged-duration-1", useUnmergedTree = true).assertDoesNotExist()
            // Start again and stop at 1s -> logs 0:01
            tapTag("workout-duration-start")
            application.workoutTimeMillis = 12_000L
            tapTag("workout-duration-stop")
            awaitLogged(1, "0:01")
            compose.onNodeWithTag("workout-finish-button").performSemanticsAction(SemanticsActions.OnLongClick)
            compose.awaitText("Тренировка завершена")
            compose.awaitText("0:01")
            compose.onNodeWithTag("summary-done-button").performClick()
            tap("История", description = true)
            awaitTag("history-calendar-list")
            compose.onNodeWithTag("history-calendar-list").performScrollToNode(hasText("A"))
            compose.awaitText("A")
            tap("A")
            awaitHistorySet("0:01").performClick()
            compose.onNodeWithTag("history-set-duration").performTextReplacement("2")

            tap("Сохранить")
            compose.waitUntil(timeoutMillis = 5_000) {
                compose.onAllNodes(hasTestTag("history-set-duration")).fetchSemanticsNodes().isEmpty()
            }
            awaitHistorySet("0:02")
        }
        assertPersistedHistoryDuration(2)
    }

    @Test
    fun restoringAnActiveTimerSchedulesItsFutureCueAgain() {
        seedPlank(goal = 40)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            startWorkout()
            tapTag("workout-duration-start")
            awaitTag("workout-duration-stop")
            scenario.moveToState(Lifecycle.State.CREATED)
            val original = requireNotNull(application.setTimerSignals.pending.value)
            application.setTimerSignals.cancel(original.token)
            application.workoutTimeMillis = 25_000L
            scenario.onActivity {
                it.viewModelStore.clear()
                (it.application as FittyApplication).clearAppContainer()
            }
            scenario.recreate()
            scenario.moveToState(Lifecycle.State.RESUMED)
            compose.awaitText("0:25")
            val restored = requireNotNull(application.setTimerSignals.pending.value)
            assertEquals(original, restored)
            assertEquals(50_000L, restored.deadlineMillis)
            withSetTimerSignalService {
                application.workoutTimeMillis = 49_999L
                compose.waitForIdle()
                assertEquals(0, application.cues)

                application.workoutTimeMillis = 50_000L
                compose.waitUntil(timeoutMillis = 5_000) { application.cues == 1 }
                application.workoutTimeMillis = 51_000L
                compose.awaitText("+0:01")
                assertEquals(1, application.cues)
                tapTag("workout-duration-stop")
                awaitLogged(1, "0:41")
                assertNull(application.setTimerSignals.pending.value)
            }
        }
    }

    @Test
    fun stoppingWithoutAGoalLogsElapsedTimeAfterSavedStateRestoration() {
        seedPlank(goal = null)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            startWorkout()
            tapTag("workout-duration-start")
            scenario.moveToState(Lifecycle.State.CREATED)
            application.workoutTimeMillis = 25_000L
            scenario.onActivity {
                it.viewModelStore.clear()
                (it.application as FittyApplication).clearAppContainer()
            }
            scenario.recreate()
            scenario.moveToState(Lifecycle.State.RESUMED)
            compose.awaitText("0:15")
            tapTag("workout-duration-stop")
            awaitLogged(1, "0:15")
            assertNull(application.setTimerSignals.pending.value)
        }
    }

    @Test
    fun restTimerStartsManuallyKeepsSetRowsInPlaceAndCanBeReset() {
        seedStrength(secondExercise = true)
        ActivityScenario.launch(MainActivity::class.java).use {
            startWorkout()

            val firstRow = compose.onNodeWithTag("workout-set-row-1")
            val idleBounds = firstRow.getUnclippedBoundsInRoot()
            compose.onNodeWithContentDescription("Сбросить таймер отдыха").assertDoesNotExist()

            startRestTimerAtKnownTime()
            assertEquals(idleBounds, firstRow.getUnclippedBoundsInRoot())

            tap("Следующее упражнение", description = true)
            compose.awaitText("Тяга верхнего блока")
            compose.onNodeWithContentDescription("Сбросить таймер отдыха").assertExists()
            tap("Назад", description = true)
            compose.awaitText("Продолжить тренировку")
            tap("Продолжить тренировку")
            compose.awaitText("Тяга верхнего блока")
            tap("Сбросить таймер отдыха", description = true)
            compose.onNodeWithContentDescription("Запустить таймер отдыха").assertExists()
            compose.onNodeWithContentDescription("Сбросить таймер отдыха").assertDoesNotExist()
        }
    }

    @Test
    fun restTimerUsesElapsedTimeOnReturnFromBackground() {
        seedStrength()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            startWorkout()
            startRestTimerAtKnownTime()

            scenario.moveToState(Lifecycle.State.CREATED)
            application.workoutTimeMillis = 55_000L
            scenario.moveToState(Lifecycle.State.RESUMED)
            compose.awaitText("1:15")

            scenario.moveToState(Lifecycle.State.CREATED)
            application.workoutTimeMillis = 130_000L
            scenario.moveToState(Lifecycle.State.RESUMED)
            compose.waitUntil(timeoutMillis = 5_000) {
                compose.onAllNodes(hasContentDescription("Запустить таймер отдыха")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("Сбросить таймер отдыха").assertDoesNotExist()
        }
    }

    @Test
    fun restTimerAndLoggedSetReturnWithSavedStateAfterViewModelsAreLost() {
        seedStrength()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            startWorkout()

            startRestTimerAtKnownTime()

            scenario.moveToState(Lifecycle.State.CREATED)
            application.workoutTimeMillis = 55_000L
            // Keep the activity's saved state while discarding the in-memory ViewModels.
            scenario.onActivity {
                it.viewModelStore.clear()
                (it.application as FittyApplication).clearAppContainer()
            }
            scenario.recreate()
            scenario.moveToState(Lifecycle.State.RESUMED)

            compose.awaitText("1:15")
            compose.onNodeWithTag("workout-logged-weight-1", useUnmergedTree = true).assertTextEquals("60")
            compose.onNodeWithTag("workout-logged-repetitions-1", useUnmergedTree = true).assertTextEquals("6")
        }
    }

    @Test
    fun deepLinkOpensWorkoutWithHomeOnBackStackAndFocusesTargetExercise() {
        val (workoutId, secondExerciseId) = runBlocking {
            val container = application.appContainer(null)
            container.programs.saveProgram(
                TrainingProgram(
                    id = 0,
                    name = "Strength",
                    days = listOf(
                        TrainingDay(
                            id = 0,
                            name = "A",
                            exercises = listOf(
                                TrainingExercise(0, "Жим штанги лёжа", null, null),
                                TrainingExercise(0, "Планка на предплечьях", null, ExerciseGoal.Duration(45), type = ExerciseType.DURATION),
                            ),
                        ),
                    ),
                ),
            )
            val dayId = requireNotNull(container.programs.homeProgram.first()).days.single().id
            val id = requireNotNull(container.workouts.startWorkout(dayId))
            val secondId = requireNotNull(container.workouts.observeWorkout(id).first()).exercises[1].id
            id to secondId
        }
        val intent = Intent(application, MainActivity::class.java)
            .putExtra(EXTRA_WORKOUT_ID, workoutId)
            .putExtra(EXTRA_EXERCISE_ID, secondExerciseId)
        ActivityScenario.launch<MainActivity>(intent).use {
            compose.awaitText("Планка на предплечьях")
            tap("Назад", description = true)
            compose.awaitText("Продолжить тренировку")
        }
    }

    private fun withSetTimerSignalService(block: () -> Unit) {
        val service = Robolectric.buildService(SetTimerSignalService::class.java).create()
        try {
            service.get().onStartCommand(null, 0, 1)
            block()
        } finally {
            service.destroy()
        }
    }

    private fun assertPersistedHistoryDuration(seconds: Int) = runBlocking {
        application.closeDatabase()
        val workouts = application.appContainer(null).workouts
        val id = workouts.history.first().single().id
        val session = requireNotNull(workouts.observeWorkout(id).first())
        assertEquals(SetResult.Duration(seconds), session.exercises.single().sets.single().result)
    }

    private fun seedPlank(goal: Int?) {
        seedWorkout(listOf(TrainingExercise(
            0, "Планка на предплечьях", null, goal?.let { ExerciseGoal.Duration(it) }, type = ExerciseType.DURATION,
        )))
    }

    private fun seedStrength(secondExercise: Boolean = false) {
        val exercises = buildList {
            add(TrainingExercise(0, "Жим штанги лёжа", null, null))
            if (secondExercise) add(TrainingExercise(0, "Тяга верхнего блока", null, null))
        }
        seedWorkout(exercises, listOf(SetResult.WeightAndReps(60.0, 6)))
    }

    private fun seedWorkout(exercises: List<TrainingExercise>, recorded: List<SetResult> = emptyList()) = runBlocking {
        val container = application.appContainer(null)
        val programs = container.programs
        programs.saveProgram(TrainingProgram(0, "Strength", listOf(TrainingDay(0, "A", exercises))))
        val day = requireNotNull(programs.homeProgram.first()).days.single()
        if (recorded.isNotEmpty()) {
            val workouts = container.workouts
            val id = requireNotNull(workouts.startWorkout(day.id))
            val exercise = requireNotNull(workouts.observeWorkout(id).first()).exercises.first()
            recorded.forEachIndexed { index, result ->
                check(workouts.logSet(id, exercise, LoggedSet(index + 1, result)))
            }
        }
    }

    private fun startWorkout() {
        val start = hasText("Начать тренировку") or hasText("Продолжить тренировку")
        compose.awaitNode(start)
        compose.onNode(start).performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasTestTag("workout-rest-ring")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitLogged(number: Int, text: String) {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasTestTag("workout-logged-duration-$number") and hasText(text, substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitHistorySet(duration: String): SemanticsNodeInteraction {
        val row = hasText("Подход 1") and hasText(duration)
        compose.awaitNode(row)
        val node = compose.onNode(row)
        try {
            node.performScrollTo()
        } catch (_: AssertionError) {
        }
        return node
    }

    private fun awaitTag(tag: String) {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun tapTag(tag: String) {
        val node = compose.onNodeWithTag(tag)
        try {
            node.performScrollTo()
        } catch (_: AssertionError) {
        }
        node.performClick()
    }

    private fun startRestTimerAtKnownTime() {
        application.workoutTimeMillis = 10_000L
        tap("Запустить таймер отдыха", description = true)
        compose.onNodeWithText("2:00").assertExists()
    }

    private fun tap(text: String, description: Boolean = false) {
        val node = if (description) compose.onNodeWithContentDescription(text) else compose.onNodeWithText(text)
        node.performClick()
    }
}

class WorkoutTimerTestApplication : ConsentedTestApplication() {
    override val databaseName = "workout-timer-test.db"

    private val time = MutableStateFlow(10_000L)
    var workoutTimeMillis: Long
        get() = time.value
        set(value) { time.value = value }
    var cues: Int = 0
        private set

    override fun workoutTimerElapsedRealtime() = workoutTimeMillis

    override suspend fun awaitSetTimerDeadline(deadlineMillis: Long) {
        time.first { it >= deadlineMillis }
    }

    override suspend fun playSetTimerSignal() {
        cues++
    }
}
