package com.delaynore.fitty.ui.workout

import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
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
import com.delaynore.fitty.domain.RecordStatus
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.platform.achievements.areSystemAnimationsEnabled
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w420dp-h900dp")
class PreliminaryPrUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun loggingPrSetShowsTrophyKeepsRestTimerRunningAndOpensDetailsSheetOnTap() {
        val workouts = FakeWorkoutsRepository(mapOf(10L to dayTemplate()))
        var activeId = 0L
        runBlocking {
            val completedId = requireNotNull(workouts.startWorkout(10L))
            val bench = requireNotNull(workouts.observeWorkout(completedId).first()).exercises.single()
            assertTrue(workouts.logSet(completedId, bench, LoggedSet(1, SetResult.WeightAndReps(80.0, 8))))
            assertTrue(workouts.finishWorkout(completedId))
            activeId = requireNotNull(workouts.startWorkout(10L))
        }
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main.immediate)
        val prefs = InMemoryWorkoutPreferencesStore(
            WorkoutPreferences(restAutoStart = true, celebrateAchievementsEnabled = true),
        )
        val active = ActiveWorkoutState(
            workouts = workouts,
            bootCount = 1,
            timerClock = { 10_000L },
            setTimerSignals = NoTimerSignals,
            scope = scope,
            timerStore = NoopWorkoutTimerStore,
            preferencesStore = prefs,
        )

        compose.setContent {
            FittyTheme {
                WorkoutScreen(
                    id = activeId,
                    activeWorkout = active,
                    onBack = {},
                    onFinished = {},
                )
            }
        }
        compose.waitForIdle()

        val bench = requireNotNull(active.uiState.value.session).exercises.single()
        compose.runOnUiThread {
            active.changeDraft(bench, 1, SetInputField.Weight, "85")
            active.changeDraft(bench, 1, SetInputField.Measure, "8")
            active.logSet(activeId, bench, 1)
        }
        compose.waitForIdle()

        // No modal opened, rest timer started, preliminary trophy displayed.
        compose.onNodeWithTag("workout-pr-details-sheet").assertDoesNotExist()
        val deadlineAfterLog = active.uiState.value.restDeadlineMillis
        assertNotNull(deadlineAfterLog)
        compose.onNodeWithTag("workout-pr-badge-1").assertIsDisplayed()

        // Tap trophy -> details sheet opens showing previous best, rest timer stays intact.
        compose.onNodeWithTag("workout-pr-badge-1").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("workout-pr-details-sheet").assertIsDisplayed()
        compose.onNodeWithText("Предварительный рекорд").assertIsDisplayed()
        compose.onNodeWithText("Макс. вес").assertIsDisplayed()
        compose.onNodeWithText("Макс. вес на 8 повт.").assertIsDisplayed()
        assertTrue(
            compose.onAllNodes(androidx.compose.ui.test.hasText("Прежний рекорд: 80 кг"))
                .fetchSemanticsNodes().size >= 2,
        )
        assertEquals(deadlineAfterLog, active.uiState.value.restDeadlineMillis)

        compose.onNodeWithText("Понятно").performClick()
        compose.onNodeWithTag("workout-pr-details-sheet").assertDoesNotExist()
    }

    @Test
    fun repeatRecordShowsStaticBadgeWithoutCelebrationAndDisablingAnimationsRespected() = runTest {
        val workouts = FakeWorkoutsRepository(mapOf(10L to dayTemplate()))
        val completedId = requireNotNull(workouts.startWorkout(10L))
        val completedBench = requireNotNull(workouts.observeWorkout(completedId).first()).exercises.single()
        assertTrue(workouts.logSet(completedId, completedBench, LoggedSet(1, SetResult.WeightAndReps(80.0, 8))))
        assertTrue(workouts.finishWorkout(completedId))

        val activeId = requireNotNull(workouts.startWorkout(10L))
        val prefs = InMemoryWorkoutPreferencesStore(
            WorkoutPreferences(restAutoStart = false, celebrateAchievementsEnabled = true),
        )
        val active = ActiveWorkoutState(
            workouts = workouts,
            bootCount = 1,
            timerClock = { testScheduler.currentTime },
            setTimerSignals = NoTimerSignals,
            scope = backgroundScope,
            timerStore = NoopWorkoutTimerStore,
            preferencesStore = prefs,
        )
        active.open(activeId)
        runCurrent()

        val bench = requireNotNull(active.uiState.value.session).exercises.single()
        // Log exact repeat -> REPEAT status, no celebration event.
        active.changeDraft(bench, 1, SetInputField.Weight, "80")
        active.changeDraft(bench, 1, SetInputField.Measure, "8")
        active.logSet(activeId, bench, 1)
        runCurrent()
        assertEquals(RecordStatus.REPEAT, active.uiState.value.preliminaryPrFor(bench.id, 1)?.status)
        assertNull(active.uiState.value.pendingEvent)

        // Disable celebration -> new PR marks set, no celebration event.
        prefs.update { it.copy(celebrateAchievementsEnabled = false) }
        runCurrent()
        active.changeDraft(bench, 2, SetInputField.Weight, "85")
        active.changeDraft(bench, 2, SetInputField.Measure, "8")
        active.logSet(activeId, bench, 2)
        runCurrent()
        assertEquals(RecordStatus.PERSONAL_RECORD, active.uiState.value.preliminaryPrFor(bench.id, 2)?.status)
        assertNull(active.uiState.value.pendingEvent)

        // Verify system animation scale helper respects animatorDurationScale = 0.
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        assertFalse(areSystemAnimationsEnabled(context))
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        assertTrue(areSystemAnimationsEnabled(context))
    }

    @Test
    fun editingOrDeletingPrSetRecomputesPreliminaryMarkImmediately() = runTest {
        val workouts = FakeWorkoutsRepository(mapOf(10L to dayTemplate()))
        val completedId = requireNotNull(workouts.startWorkout(10L))
        val completedBench = requireNotNull(workouts.observeWorkout(completedId).first()).exercises.single()
        assertTrue(workouts.logSet(completedId, completedBench, LoggedSet(1, SetResult.WeightAndReps(80.0, 8))))
        assertTrue(workouts.finishWorkout(completedId))

        val activeId = requireNotNull(workouts.startWorkout(10L))
        val active = ActiveWorkoutState(
            workouts = workouts,
            bootCount = 1,
            timerClock = { testScheduler.currentTime },
            setTimerSignals = NoTimerSignals,
            scope = backgroundScope,
            timerStore = NoopWorkoutTimerStore,
            preferencesStore = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restAutoStart = false)),
        )
        active.open(activeId)
        runCurrent()

        val bench = requireNotNull(active.uiState.value.session).exercises.single()
        // Set 1: 85x8 (beats 80x8)
        active.changeDraft(bench, 1, SetInputField.Weight, "85")
        active.changeDraft(bench, 1, SetInputField.Measure, "8")
        active.logSet(activeId, bench, 1)
        runCurrent()
        assertEquals(RecordStatus.PERSONAL_RECORD, active.uiState.value.preliminaryPrFor(bench.id, 1)?.status)
        assertTrue(active.uiState.value.pendingEvent is WorkoutEvent.PreliminaryPrCelebrated)

        // Edit set 1 downward to 70x8 -> trophy disappears immediately.
        val updatedBench = requireNotNull(active.uiState.value.session).exercises.single()
        active.openSetEditor(updatedBench, 1, updatedBench.sets.single())
        active.changeSetEdit(SetInputField.Weight, "70")
        active.saveSetEdit(activeId)
        runCurrent()
        assertNull(active.uiState.value.preliminaryPrFor(bench.id, 1))

        // Log set 2 (90x8) over set 1 (85x8) -> trophy moves to set 2; deleting set 2 restores it on set 1.
        active.changeDraft(updatedBench, 1, SetInputField.Weight, "85")
        active.openSetEditor(updatedBench, 1, requireNotNull(active.uiState.value.session).exercises.single().sets.single())
        active.changeSetEdit(SetInputField.Weight, "85")
        active.saveSetEdit(activeId)
        runCurrent()
        active.changeDraft(updatedBench, 2, SetInputField.Weight, "90")
        active.changeDraft(updatedBench, 2, SetInputField.Measure, "8")
        active.logSet(activeId, requireNotNull(active.uiState.value.session).exercises.single(), 2)
        runCurrent()
        assertNull(active.uiState.value.preliminaryPrFor(bench.id, 1))
        assertEquals(RecordStatus.PERSONAL_RECORD, active.uiState.value.preliminaryPrFor(bench.id, 2)?.status)

        active.deleteRow(activeId, requireNotNull(active.uiState.value.session).exercises.single(), 2, 2, true)
        runCurrent()
        assertNull(active.uiState.value.preliminaryPrFor(bench.id, 2))
        assertEquals(RecordStatus.PERSONAL_RECORD, active.uiState.value.preliminaryPrFor(bench.id, 1)?.status)
    }

    @Test
    fun firstComparableWorkoutShowsNoPreliminaryTrophies() = runTest {
        val workouts = FakeWorkoutsRepository(mapOf(10L to dayTemplate()))
        val activeId = requireNotNull(workouts.startWorkout(10L))
        val active = ActiveWorkoutState(
            workouts = workouts,
            bootCount = 1,
            timerClock = { testScheduler.currentTime },
            setTimerSignals = NoTimerSignals,
            scope = backgroundScope,
            timerStore = NoopWorkoutTimerStore,
            preferencesStore = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restAutoStart = false)),
        )
        active.open(activeId)
        runCurrent()

        val bench = requireNotNull(active.uiState.value.session).exercises.single()
        active.changeDraft(bench, 1, SetInputField.Weight, "60")
        active.changeDraft(bench, 1, SetInputField.Measure, "10")
        active.logSet(activeId, bench, 1)
        runCurrent()
        active.changeDraft(bench, 2, SetInputField.Weight, "80")
        active.changeDraft(bench, 2, SetInputField.Measure, "8")
        active.logSet(activeId, bench, 2)
        runCurrent()

        assertTrue(active.uiState.value.preliminaryPrsByExercise.isEmpty())
        assertNull(active.uiState.value.pendingEvent)
    }

    private fun dayTemplate() = WorkoutSession(
        summary = WorkoutSummary(
            id = 0L,
            programName = "Силовая",
            dayName = "День А",
            finishedAtMillis = null,
            programId = 1L,
            trainingDayId = 10L,
            weekVariant = WeekVariant.REGULAR,
        ),
        exercises = listOf(
            WorkoutExercise(
                id = 1L,
                name = "Жим штанги лёжа",
                sets = emptyList(),
                recommendedSets = 3,
                goal = ExerciseGoal.Repetitions(8, 12),
                catalogExerciseId = "barbell-bench",
                type = ExerciseType.WEIGHT_AND_REPS,
            ),
        ),
    )

    private object NoTimerSignals : SetTimerSignalScheduler {
        override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
        override fun cancel(token: String) = Unit
        override fun cancelWorkout(workoutId: Long) = Unit
    }
}
