package com.delaynore.fitty.ui.workout

import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.DistanceUnit
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.LiveExerciseNotification
import com.delaynore.fitty.domain.LiveRestNotification
import com.delaynore.fitty.domain.SavedRestTimer
import com.delaynore.fitty.domain.SavedSessionState
import com.delaynore.fitty.domain.SavedSetTimer
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.SetTimerSignal
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.StorageException
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.domain.WorkoutTimerStore
import com.delaynore.fitty.domain.WorkoutTimersSnapshot
import com.delaynore.fitty.ui.measureLabel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutTimingTest {
    @Test
    fun timersRestoreFromTheStoreAndFutureGoalIsScheduledAgain() = runTest {
        val store = FakeTimerStore(
            WorkoutTimersSnapshot(
                SavedRestTimer(1, 120_000, 7),
                SavedSetTimer("fixed", 1, 1, null, 1, 0, 40_000, null, 7),
            ),
        )
        val signals = RecordingSignals()
        val (workout, id) = openWorkout(
            goal = ExerciseGoal.Duration(40), signals = signals, bootCount = 7, timerStore = store,
        )

        assertEquals(1L, id)
        assertEquals(120_000L, workout.uiState.value.restDeadlineMillis)
        assertEquals("fixed", workout.uiState.value.setTimer?.token)
        assertEquals(SetTimerSignal("fixed", id, 40_000), signals.pending)
    }

    @Test
    fun invalidBootCountClearsStoredTimersImmediately() = runTest {
        val store = FakeTimerStore(
            WorkoutTimersSnapshot(
                SavedRestTimer(1, 120_000, 6),
                SavedSetTimer("fixed", 1, 1, null, 1, 0, null, null, 6),
            ),
        )
        val (workout, _) = openWorkout(bootCount = 7, timerStore = store)

        assertNull(workout.uiState.value.restDeadlineMillis)
        assertNull(workout.uiState.value.setTimer)
        assertEquals(WorkoutTimersSnapshot(), store.snapshot)
    }

    @Test
    fun rejectedGoalSignalKeepsTheTimerAndShowsAnError() = runTest {
        val signals = RecordingSignals(scheduleResult = false)
        val (workout, id) = openWorkout(goal = ExerciseGoal.Duration(40), signals = signals, bootCount = 7)

        workout.startSetTimer(id, 1, 1)

        assertEquals("Не удалось запустить сигнал цели", workout.uiState.value.error)
        assertEquals("fixed-token", workout.uiState.value.setTimer?.token)
    }

    @Test
    fun foregroundFailureIsShownWhileTheTimerKeepsRunning() = runTest {
        val signals = RecordingSignals()
        val (workout, id) = openWorkout(goal = ExerciseGoal.Duration(40), signals = signals, bootCount = 7)

        workout.startSetTimer(id, 1, 1)
        val timer = requireNotNull(workout.uiState.value.setTimer)
        signals.reportFailure(timer.token, id, requireNotNull(timer.goalAtMillis))
        runCurrent()

        assertEquals(timer, workout.uiState.value.setTimer)
        assertEquals("Не удалось запустить сигнал цели", workout.uiState.value.error)
    }

    @Test
    fun restTimerAutoStartsWhenEnabledAndManualModeUsesElapsedTime() = runTest {
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restDefaultSeconds = 90, restAutoStart = true))
        val (workout, id) = openWorkout(preferencesStore = prefs)
        val exercise = workout.exercise()
        workout.changeDraft(exercise, 1, SetInputField.Measure, "12")
        workout.logSet(id, exercise, 1)
        runCurrent()
        assertEquals(listOf(SetResult.Duration(12)), workout.exercise().sets.map { it.result })
        val autoDeadline = requireNotNull(workout.uiState.value.restDeadlineMillis)
        assertEquals(90_000L, workout.remainingRestMillis(autoDeadline))
        assertEquals(exercise.id, workout.uiState.value.restOwnerExerciseId)

        workout.adjustRestTimer(30)
        assertEquals(120_000L, workout.remainingRestMillis(requireNotNull(workout.uiState.value.restDeadlineMillis)))

        workout.resetRestTimer()
        assertNull(workout.uiState.value.restDeadlineMillis)

        // Editing an already logged set does not start rest timer
        workout.openSetEditor(workout.exercise(), 1, workout.exercise().sets.first())
        workout.changeSetEdit(SetInputField.Measure, "15")
        workout.saveSetEdit(id)
        runCurrent()
        assertNull(workout.uiState.value.restDeadlineMillis)

        // Turning auto-start off keeps rest timer manual
        workout.setRestAutoStart(false)
        workout.setRestDefaultSeconds(120)
        runCurrent()
        assertFalse(prefs.preferences.value.restAutoStart)
        assertEquals(120, prefs.preferences.value.restDefaultSeconds)

        workout.changeDraft(workout.exercise(), 2, SetInputField.Measure, "20")
        workout.logSet(id, workout.exercise(), 2)
        runCurrent()
        assertNull(workout.uiState.value.restDeadlineMillis)

        workout.startRestTimer()
        val deadline = requireNotNull(workout.uiState.value.restDeadlineMillis)
        assertEquals(120_000L, workout.remainingRestMillis(deadline))

        advanceTimeBy(45_000)
        workout.open(id)
        assertEquals(deadline, workout.uiState.value.restDeadlineMillis)
        assertEquals(75_000L, workout.remainingRestMillis(deadline))
        advanceTimeBy(75_000)
        workout.open(id)
        assertNull(workout.uiState.value.restDeadlineMillis)
    }

    @Test
    fun activeExerciseIndexPersistsAcrossReopenAndClearsOnFinish() = runTest {
        val store = FakeTimerStore()
        val (workout, id) = openWorkout(secondExercise = true, timerStore = store, bootCount = 7)
        workout.selectExercise(1)
        assertEquals(1, workout.uiState.value.exerciseIndex)
        assertEquals(SavedSessionState(id, activeExerciseIndex = 1), store.snapshot.sessionState)

        // Simulate process restart with new ActiveWorkoutState reading the same store
        val session = workout.uiState.value.session!!
        val repo = FakeWorkoutsRepository(mapOf(1L to session))
        val restartedId = requireNotNull(repo.startWorkout(1))
        assertEquals(id, restartedId)
        val restarted = ActiveWorkoutState(
            repo, 7, { testScheduler.currentTime }, RecordingSignals(),
            backgroundScope, store, InMemoryWorkoutPreferencesStore(), { "fixed-token" },
        )
        restarted.open(id)
        runCurrent()
        assertEquals(1, restarted.uiState.value.exerciseIndex)

        workout.clear(id)
        assertNull(store.snapshot.sessionState)
    }

    @Test
    fun stoppingBeforeTheGoalRecordsElapsedSecondsAndCancelsTheScheduledCue() = runTest {
        val signals = RecordingSignals()
        val (workout, id) = openWorkout(goal = ExerciseGoal.Duration(40), signals = signals)
        workout.startSetTimer(id, 1, 1)
        val timer = requireNotNull(workout.uiState.value.setTimer)
        assertEquals(SetTimerSignal(timer.token, id, 40_000), signals.pending)
        advanceTimeBy(12_999)
        assertEquals(12_999L, workout.elapsedSetMillis(timer))
        workout.stopSetTimer(timer.token)
        runCurrent()

        assertNull(signals.pending)
        assertNull(workout.uiState.value.setTimer)
        assertEquals(listOf(SetResult.Duration(12)), workout.exercise().sets.map { it.result })
        workout.stopSetTimer(timer.token)
        runCurrent()
        assertEquals(1, workout.exercise().sets.size)
    }

    @Test
    fun stoppingInTheFirstSecondDiscardsAccidentalTapWithoutLogging() = runTest {
        val signals = RecordingSignals()
        val (workout, id) = openWorkout(signals = signals)
        workout.startSetTimer(id, 1, 1)
        val timer = requireNotNull(workout.uiState.value.setTimer)
        assertNull(signals.pending)
        advanceTimeBy(999)
        workout.stopSetTimer(timer.token)
        runCurrent()

        assertNull(signals.pending)
        assertNull(workout.uiState.value.setTimer)
        assertEquals(emptyList<SetResult>(), workout.exercise().sets.map { it.result })
    }

    @Test
    fun startingExerciseTimerCancelsRestTimerUsesSessionTargetAndAutoStartsRestOnStop() = runTest {
        val store = FakeTimerStore()
        val signals = RecordingSignals()
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restDefaultSeconds = 90, restAutoStart = true))
        val (workout, id) = openWorkout(
            goal = ExerciseGoal.Duration(40),
            signals = signals,
            bootCount = 7,
            timerStore = store,
            preferencesStore = prefs,
        )

        // Adjust session target from 40s -> 45s (persisted in store, does not mutate program)
        workout.stepSessionDurationTarget(workout.exercise(), +1)
        assertEquals(45, workout.uiState.value.sessionDurationTargetFor(workout.exercise()))
        assertEquals(mapOf(1L to 45), store.snapshot.sessionState?.durationTargets)

        // Start rest timer, then starting exercise timer cancels rest timer and schedules 45s goal
        workout.startRestTimer()
        assertTrue(workout.uiState.value.restDeadlineMillis != null)

        workout.startSetTimer(id, 1, 1)
        assertNull(workout.uiState.value.restDeadlineMillis)
        val timer = requireNotNull(workout.uiState.value.setTimer)
        assertEquals(45_000L, timer.goalAtMillis)
        assertEquals(SetTimerSignal(timer.token, id, 45_000L), signals.pending)

        // Stop in overtime (50s) -> logs full 50s and auto-starts rest timer
        advanceTimeBy(50_000L)
        workout.stopSetTimer(timer.token)
        runCurrent()
        assertEquals(listOf(SetResult.Duration(50)), workout.exercise().sets.map { it.result })
        assertEquals(90_000L, workout.remainingRestMillis(requireNotNull(workout.uiState.value.restDeadlineMillis)))
    }

    @Test
    fun removedSetsCanBeRestoredInReverseOrderFromAnotherExercise() = runTest {
        val sets = listOf(LoggedSet(1, SetResult.Duration(12)), LoggedSet(2, SetResult.Duration(24)))
        val (workout, id) = openWorkout(sets = sets, secondExercise = true)
        workout.deleteRow(id, workout.exercise(), 2, 2, isRecorded = true)
        runCurrent()
        workout.deleteRow(id, workout.exercise(), 1, 1, isRecorded = true)
        runCurrent()
        assertEquals(emptyList<LoggedSet>(), workout.exercise().sets)

        workout.selectExercise(1)
        assertFalse(workout.canFinish())
        val (second, first) = workout.uiState.value.pendingRemovals
        workout.restoreRow(id, first)
        runCurrent()
        assertEquals(listOf(sets.first()), workout.exercise().sets)
        assertEquals(listOf(second), workout.uiState.value.pendingRemovals)
        workout.restoreRow(id, second)
        runCurrent()
        assertEquals(sets, workout.exercise().sets)
        assertEquals(emptyList<RemovedWorkoutRow>(), workout.uiState.value.pendingRemovals)
        assertTrue(workout.canFinish())

        workout.finish(id)
        runCurrent()
        assertEquals(WorkoutEvent.Finished(id), workout.uiState.value.pendingEvent)
        workout.consumeEvent(WorkoutEvent.Finished(id + 1))
        assertEquals(WorkoutEvent.Finished(id), workout.uiState.value.pendingEvent)
        workout.consumeEvent(WorkoutEvent.Finished(id))
        assertNull(workout.uiState.value.pendingEvent)
    }

    @Test
    fun theFirstUndoDeadlineExpiresWhileTheSecondSetCanStillBeRestored() = runTest {
        val first = LoggedSet(1, SetResult.Duration(12))
        val second = LoggedSet(2, SetResult.Duration(24))
        val (workout, id) = openWorkout(sets = listOf(first, second))
        workout.deleteRow(id, workout.exercise(), 1, 1, isRecorded = true)
        runCurrent()
        val firstRemoval = workout.uiState.value.pendingRemovals.single()
        advanceTimeBy(2_000)
        workout.deleteRow(id, workout.exercise(), 2, 2, isRecorded = true)
        runCurrent()
        val secondRemoval = workout.uiState.value.pendingRemovals.last()

        advanceTimeBy(2_999)
        assertEquals(listOf(firstRemoval, secondRemoval), workout.uiState.value.pendingRemovals)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(secondRemoval), workout.uiState.value.pendingRemovals)
        workout.restoreRow(id, firstRemoval)
        workout.restoreRow(id, secondRemoval)
        runCurrent()
        assertEquals(listOf(second), workout.exercise().sets)

        workout.deleteRow(id, workout.exercise(), 2, 2, isRecorded = true)
        runCurrent()
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(emptyList<RemovedWorkoutRow>(), workout.uiState.value.pendingRemovals)
        assertEquals(emptyList<LoggedSet>(), workout.exercise().sets)
    }

    @Test
    fun invalidOrForeignOrExpiredStoredTimersAreClearedOnOpenAndClearBeforeOpen() = runTest {
        val negativeBoot = FakeTimerStore(
            WorkoutTimersSnapshot(
                SavedRestTimer(1, 120_000, 7),
                SavedSetTimer("t1", 1, 1, null, 1, 0, null, null, 7),
            ),
        )
        val (wNeg, _) = openWorkout(bootCount = -1, timerStore = negativeBoot)
        assertNull(wNeg.uiState.value.restDeadlineMillis)
        assertNull(wNeg.uiState.value.setTimer)
        assertEquals(WorkoutTimersSnapshot(), negativeBoot.snapshot)

        val futureStart = FakeTimerStore(
            WorkoutTimersSnapshot(
                SavedRestTimer(1, 100, 7),
                SavedSetTimer("t2", 1, 1, null, 1, 50_000, null, null, 7),
            ),
        )
        advanceTimeBy(1_000)
        val (wFuture, _) = openWorkout(bootCount = 7, timerStore = futureStart)
        assertNull(wFuture.uiState.value.restDeadlineMillis)
        assertNull(wFuture.uiState.value.setTimer)
        assertEquals(WorkoutTimersSnapshot(), futureStart.snapshot)

        val foreignStore = FakeTimerStore(
            WorkoutTimersSnapshot(
                SavedRestTimer(999, 120_000, 7),
                SavedSetTimer("t3", 999, 1, null, 1, 0, null, null, 7),
            ),
        )
        val (wForeign, id) = openWorkout(bootCount = 7, timerStore = foreignStore)
        assertNull(wForeign.uiState.value.restDeadlineMillis)
        assertNull(wForeign.uiState.value.setTimer)
        assertEquals(WorkoutTimersSnapshot(), foreignStore.snapshot)

        val clearBeforeOpen = FakeTimerStore(
            WorkoutTimersSnapshot(
                SavedRestTimer(id, 120_000, 7),
                SavedSetTimer("t4", id, 1, null, 1, 0, null, null, 7),
            ),
        )
        val session = WorkoutSession(
            WorkoutSummary(0, "Strength", "A", null),
            listOf(WorkoutExercise(1, "Plank", emptyList(), type = ExerciseType.DURATION)),
        )
        val repo = FakeWorkoutsRepository(mapOf(1L to session))
        val active = ActiveWorkoutState(
            repo, 7, { testScheduler.currentTime }, RecordingSignals(),
            backgroundScope, clearBeforeOpen, InMemoryWorkoutPreferencesStore(), { "fixed-token" },
        )
        active.clear(id)
        assertEquals(WorkoutTimersSnapshot(), clearBeforeOpen.snapshot)
    }

    @Test
    fun setTimerIsDiscardedWhenExerciseIsRemovedOrSetAlreadyLogged() = runTest {
        val logged = LoggedSet(1, SetResult.Duration(10))
        val storeLogged = FakeTimerStore(
            WorkoutTimersSnapshot(setTimer = SavedSetTimer("t1", 1, 1, null, 1, 0, 40_000, null, 7)),
        )
        val signalsLogged = RecordingSignals()
        val (wLogged, _) = openWorkout(sets = listOf(logged), signals = signalsLogged, bootCount = 7, timerStore = storeLogged)
        assertNull(wLogged.uiState.value.setTimer)
        assertNull(signalsLogged.pending)
        assertNull(storeLogged.snapshot.setTimer)

        val storeMissing = FakeTimerStore(
            WorkoutTimersSnapshot(setTimer = SavedSetTimer("t2", 1, 999, null, 1, 0, 40_000, null, 7)),
        )
        val signalsMissing = RecordingSignals()
        val (wMissing, _) = openWorkout(signals = signalsMissing, bootCount = 7, timerStore = storeMissing)
        assertNull(wMissing.uiState.value.setTimer)
        assertNull(signalsMissing.pending)
        assertNull(storeMissing.snapshot.setTimer)
    }

    @Test
    fun stoppingPreservesStoppedAtMillisAndAllowsRetryAfterStorageException() = runTest {
        val session = WorkoutSession(
            WorkoutSummary(0, "Strength", "A", null),
            listOf(WorkoutExercise(1, "Plank", emptyList(), type = ExerciseType.DURATION)),
        )
        val base = FakeWorkoutsRepository(mapOf(1L to session))
        var shouldFail = true
        val failingRepo = object : WorkoutsRepository by base {
            override suspend fun logSet(sessionId: Long, expectedExercise: WorkoutExercise, set: LoggedSet): Boolean {
                if (shouldFail) throw StorageException(IllegalStateException("db error"))
                return base.logSet(sessionId, expectedExercise, set)
            }
        }
        val id = requireNotNull(base.startWorkout(1))
        val store = FakeTimerStore()
        val active = ActiveWorkoutState(
            failingRepo, 7, { testScheduler.currentTime }, RecordingSignals(),
            backgroundScope, store, InMemoryWorkoutPreferencesStore(), { "fixed-token" },
        )
        active.open(id)
        runCurrent()

        active.startSetTimer(id, 1, 1)
        advanceTimeBy(15_000)
        active.stopSetTimer("fixed-token")
        runCurrent()

        assertEquals("Не удалось записать подход", active.uiState.value.error)
        assertEquals(15_000L, active.uiState.value.setTimer?.stoppedAtMillis)
        assertEquals(15_000L, store.snapshot.setTimer?.stoppedAtMillis)

        shouldFail = false
        advanceTimeBy(5_000)
        active.stopSetTimer("fixed-token")
        runCurrent()

        assertNull(active.uiState.value.setTimer)
        assertNull(store.snapshot.setTimer)
        assertEquals(listOf(SetResult.Duration(15)), active.exercise().sets.map { it.result })
    }

    @Test
    fun deletingUnrecordedRowWithDraftRestoresDraftOnUndo() = runTest {
        val (workout, id) = openWorkout()
        val exercise = workout.exercise()
        workout.changeDraft(exercise, 1, SetInputField.Measure, "33")
        workout.deleteRow(id, exercise, 1, 1, isRecorded = false)
        runCurrent()

        assertNull(workout.uiState.value.rows(exercise.id).inputs[1])
        val removed = workout.uiState.value.pendingRemovals.single()
        workout.restoreRow(id, removed)
        runCurrent()

        assertEquals("33", workout.uiState.value.rows(exercise.id).inputs[1]?.measure)
        assertTrue(workout.uiState.value.pendingRemovals.isEmpty())
    }

    @Test
    fun setSuggestionsUseSameDayHistoryFallbackAndPreviousLoggedSetWithoutCountingAsManualDraft() = runTest {
        val dayASession = WorkoutSession(
            WorkoutSummary(0, "Strength", "A", null, programId = 1L),
            listOf(
                WorkoutExercise(1, "Bench", emptyList(), catalogExerciseId = "bench", type = ExerciseType.WEIGHT_AND_REPS),
                WorkoutExercise(2, "Row", emptyList(), catalogExerciseId = "row", type = ExerciseType.WEIGHT_AND_REPS),
            ),
        )
        val dayBSession = WorkoutSession(
            WorkoutSummary(0, "Strength", "B", null, programId = 1L),
            listOf(
                WorkoutExercise(2, "Row", emptyList(), catalogExerciseId = "row", type = ExerciseType.WEIGHT_AND_REPS),
            ),
        )
        val repo = FakeWorkoutsRepository(mapOf(1L to dayASession, 2L to dayBSession))

        // Complete Day A with Bench = 80x8 (set 1) and 85x6 (set 2)
        val firstDayA = requireNotNull(repo.startWorkout(1L))
        val benchFirst = WorkoutExercise(1, "Bench", emptyList(), catalogExerciseId = "bench", type = ExerciseType.WEIGHT_AND_REPS)
        repo.logSet(firstDayA, benchFirst, LoggedSet(1, SetResult.WeightAndReps(80.0, 8)))
        repo.logSet(firstDayA, benchFirst, LoggedSet(2, SetResult.WeightAndReps(85.0, 6)))
        repo.finishWorkout(firstDayA)

        // Complete Day B with Row = 60x10 (fallback for Day A)
        val firstDayB = requireNotNull(repo.startWorkout(2L))
        val rowFirst = WorkoutExercise(2, "Row", emptyList(), catalogExerciseId = "row", type = ExerciseType.WEIGHT_AND_REPS)
        repo.logSet(firstDayB, rowFirst, LoggedSet(1, SetResult.WeightAndReps(60.0, 10)))
        repo.finishWorkout(firstDayB)

        // Start new Day A session
        val currentId = requireNotNull(repo.startWorkout(1L))
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restAutoStart = false))
        val workout = ActiveWorkoutState(
            repo, -1, { testScheduler.currentTime }, RecordingSignals(),
            backgroundScope, FakeTimerStore(), prefs, { "tok" },
        )
        workout.open(currentId)
        runCurrent()

        val bench = workout.uiState.value.session!!.exercises[0]
        val row = workout.uiState.value.session!!.exercises[1]
        assertEquals("80", workout.uiState.value.suggestionFor(bench, 1)?.weight)
        assertEquals("8", workout.uiState.value.suggestionFor(bench, 1)?.measure)
        assertEquals("60", workout.uiState.value.suggestionFor(row, 1)?.weight)
        assertEquals("10", workout.uiState.value.suggestionFor(row, 1)?.measure)
        assertFalse(workout.uiState.value.hasManualDraft())

        // Accepting untouched suggestion in 1 tap logs 80x8
        workout.logSet(currentId, bench, 1)
        runCurrent()
        assertEquals(listOf(SetResult.WeightAndReps(80.0, 8)), workout.uiState.value.session!!.exercises[0].sets.map { it.result })

        // Editing only reps merges with suggested weight (80x10) and counts as manual draft before logging
        val updatedBench = workout.uiState.value.session!!.exercises[0]
        workout.changeDraft(updatedBench, 2, SetInputField.Measure, "10")
        assertTrue(workout.uiState.value.hasManualDraft())
        workout.logSet(currentId, updatedBench, 2)
        runCurrent()
        assertEquals(
            listOf(SetResult.WeightAndReps(80.0, 8), SetResult.WeightAndReps(80.0, 10)),
            workout.uiState.value.session!!.exercises[0].sets.map { it.result },
        )
        // Row 3 now suggests actual previous logged set (80x10)
        val benchAfter2 = workout.uiState.value.session!!.exercises[0]
        assertEquals("10", workout.uiState.value.suggestionFor(benchAfter2, 3)?.measure)
        assertFalse(workout.uiState.value.hasManualDraft())
    }

    @Test
    fun softRestGuardRequiresTwoTapsAcrossAllExercisesUntilRestResets() = runTest {
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restDefaultSeconds = 90, restAutoStart = true))
        val (workout, id) = openWorkout(
            exerciseType = ExerciseType.REPS,
            secondExercise = true,
            preferencesStore = prefs,
        )
        val ex1 = workout.uiState.value.session!!.exercises[0]

        // Log set 1 -> auto-starts rest timer owned by ex1
        workout.changeDraft(ex1, 1, SetInputField.Measure, "12")
        workout.logSet(id, ex1, 1)
        runCurrent()
        assertEquals(ex1.id, workout.uiState.value.restOwnerExerciseId)
        assertTrue(workout.isRestGuardActiveFor(ex1.id))

        // First tap on row 2 arms guard without logging
        val ex1After1 = workout.uiState.value.session!!.exercises[0]
        workout.logSet(id, ex1After1, 2)
        runCurrent()
        assertEquals(1, workout.uiState.value.session!!.exercises[0].sets.size)
        assertEquals(2, workout.uiState.value.restGuardArmed?.position)

        // Timeout after 4s clears armed state without logging
        advanceTimeBy(REST_GUARD_ARMED_MILLIS)
        runCurrent()
        assertNull(workout.uiState.value.restGuardArmed)
        assertEquals(1, workout.uiState.value.session!!.exercises[0].sets.size)

        // Arm again and tap second time within window -> logs set 2 and restarts rest
        workout.logSet(id, ex1After1, 2)
        assertEquals(2, workout.uiState.value.restGuardArmed?.position)
        advanceTimeBy(1_000)
        workout.logSet(id, ex1After1, 2)
        runCurrent()
        assertNull(workout.uiState.value.restGuardArmed)
        assertEquals(2, workout.uiState.value.session!!.exercises[0].sets.size)
        assertEquals(90_000L, workout.remainingRestMillis(requireNotNull(workout.uiState.value.restDeadlineMillis)))

        // Switch to ex2 -> guard still applies: first tap arms, second tap logs and transfers rest owner to ex2
        workout.selectExercise(1)
        val ex2 = workout.uiState.value.session!!.exercises[1]
        assertTrue(workout.isRestGuardActiveFor(ex2.id))
        workout.changeDraft(ex2, 1, SetInputField.Measure, "15")
        workout.logSet(id, ex2, 1)
        runCurrent()
        assertEquals(0, workout.uiState.value.session!!.exercises[1].sets.size)
        assertEquals(1, workout.uiState.value.restGuardArmed?.position)
        advanceTimeBy(1_000)
        workout.logSet(id, ex2, 1)
        runCurrent()
        assertNull(workout.uiState.value.restGuardArmed)
        assertEquals(1, workout.uiState.value.session!!.exercises[1].sets.size)
        assertEquals(ex2.id, workout.uiState.value.restOwnerExerciseId)

        // Manual rest reset restores 1-tap logging on ex2
        workout.resetRestTimer()
        assertFalse(workout.isRestGuardActiveFor(ex2.id))
        workout.logSet(id, workout.uiState.value.session!!.exercises[1], 2)
        runCurrent()
        assertEquals(2, workout.uiState.value.session!!.exercises[1].sets.size)
    }

    @Test
    fun manualDurationLoggingUsesSoftRestGuardWhileRestTimerRuns() = runTest {
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restDefaultSeconds = 90, restAutoStart = true))
        val (workout, id) = openWorkout(exerciseType = ExerciseType.DURATION, preferencesStore = prefs)
        val plank = workout.exercise()

        workout.changeDraft(plank, 1, SetInputField.Measure, "30")
        workout.logSet(id, plank, 1)
        runCurrent()
        assertEquals(1, workout.exercise().sets.size)
        assertTrue(workout.isRestGuardActiveFor(plank.id))

        // Manual Duration entry uses the same two-tap soft rest guard while rest timer runs on the same exercise
        val updatedPlank = workout.exercise()
        workout.changeDraft(updatedPlank, 2, SetInputField.Measure, "35")
        workout.logSet(id, updatedPlank, 2)
        runCurrent()
        assertEquals(2, workout.uiState.value.restGuardArmed?.position)
        assertEquals(listOf(SetResult.Duration(30)), workout.exercise().sets.map { it.result })

        workout.logSet(id, updatedPlank, 2)
        runCurrent()
        assertNull(workout.uiState.value.restGuardArmed)
        assertEquals(listOf(SetResult.Duration(30), SetResult.Duration(35)), workout.exercise().sets.map { it.result })
    }

    @Test
    fun expireRestTimerClearsUiWithoutCancellingServiceRestNotification() = runTest {
        val signals = RecordingSignals()
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restDefaultSeconds = 60, restAutoStart = false))
        val (workout, id) = openWorkout(signals = signals, preferencesStore = prefs)

        workout.startRestTimer()
        val deadline = requireNotNull(workout.uiState.value.restDeadlineMillis)
        assertEquals(id, signals.restNotification?.workoutId)

        advanceTimeBy(60_000L)
        workout.expireRestTimer(deadline)
        assertNull(workout.uiState.value.restDeadlineMillis)
        // Rest notification stays owned by SetTimerSignalService until it plays the 0:00 signal.
        assertEquals(id, signals.restNotification?.workoutId)
        assertTrue(signals.clearedRestWorkoutIds.isEmpty())
    }

    @Test
    fun stopSetTimerShowsRestNotificationBeforeClearingExerciseNotification() = runTest {
        val signals = RecordingSignals()
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restDefaultSeconds = 90, restAutoStart = true))
        val (workout, id) = openWorkout(goal = ExerciseGoal.Duration(60), signals = signals, preferencesStore = prefs)

        workout.startSetTimer(id, 1, 1)
        val timer = requireNotNull(workout.uiState.value.setTimer)
        signals.events.clear()

        advanceTimeBy(15_000L)
        workout.stopSetTimer(timer.token)
        runCurrent()

        val restIndex = signals.events.indexOf("showRest")
        val clearExerciseIndex = signals.events.indexOf("clearExercise")
        assertTrue("Expected showRest before clearExercise, got ${signals.events}", restIndex >= 0 && restIndex < clearExerciseIndex)
        assertNull(signals.exerciseNotification)
        assertEquals(id, signals.restNotification?.workoutId)
    }

    @Test
    fun resetScreenStatePreservesActiveExerciseIndexAndReplacePersistsClearedSlotState() = runTest {
        val store = FakeTimerStore()
        val (workout, id) = openWorkout(
            goal = ExerciseGoal.Duration(40),
            secondExercise = true,
            bootCount = 7,
            timerStore = store,
        )
        workout.selectExercise(1)
        assertEquals(1, workout.uiState.value.exerciseIndex)

        // Closing Activity in the same process must keep activeExerciseIndex for the active session
        workout.resetScreenState()
        workout.open(id)
        assertEquals(1, workout.uiState.value.exerciseIndex)

        // Replace slot 0 -> persisted sessionDurationTargets and restOwnerExerciseId are cleared in store
        workout.selectExercise(0)
        val plank = workout.exercise()
        workout.stepSessionDurationTarget(plank, +1)
        workout.startRestTimer(ownerExerciseId = plank.id)
        assertEquals(mapOf(plank.id to 45), store.snapshot.sessionState?.durationTargets)
        assertEquals(plank.id, store.snapshot.restTimer?.ownerExerciseId)

        workout.replaceExercise(plank.id, CatalogExercise("side-plank", "Боковая планка", ExerciseType.DURATION))
        runCurrent()
        assertEquals(emptyMap<Long, Int?>(), store.snapshot.sessionState?.durationTargets)
        assertNull(store.snapshot.restTimer?.ownerExerciseId)
    }

    @Test
    fun distanceUnitToggleConvertsDraftWithoutLossAndStoresCanonicalMeters() = runTest {
        val session = WorkoutSession(
            WorkoutSummary(0, "Cardio", "Run", null),
            listOf(
                WorkoutExercise(1, "Run", emptyList(), type = ExerciseType.DISTANCE, goal = ExerciseGoal.Distance(1_000.0)),
                WorkoutExercise(2, "Pull-ups", emptyList(), type = ExerciseType.REPS),
            ),
        )
        val repo = FakeWorkoutsRepository(mapOf(1L to session))
        val id = requireNotNull(repo.startWorkout(1L))
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restAutoStart = false))
        val workout = ActiveWorkoutState(
            repo, -1, { testScheduler.currentTime }, RecordingSignals(),
            backgroundScope, FakeTimerStore(), prefs, { "tok" },
        )
        workout.open(id)
        runCurrent()

        val run = workout.uiState.value.session!!.exercises[0]
        assertEquals(com.delaynore.fitty.domain.DistanceUnit.KILOMETERS, workout.uiState.value.distanceUnitFor(run))

        workout.changeDraft(run, 1, SetInputField.Measure, "1,2")
        workout.setDistanceUnit(run, com.delaynore.fitty.domain.DistanceUnit.METERS)
        assertEquals("1200", workout.uiState.value.rows(run.id).inputs[1]?.measure)

        workout.quickAdjustMeasure(run, 1, 100.0)
        assertEquals("1300", workout.uiState.value.rows(run.id).inputs[1]?.measure)

        workout.setDistanceUnit(run, com.delaynore.fitty.domain.DistanceUnit.KILOMETERS)
        assertEquals("1,3", workout.uiState.value.rows(run.id).inputs[1]?.measure)

        workout.logSet(id, run, 1)
        runCurrent()
        val loggedRunSet = workout.uiState.value.session!!.exercises[0].sets.single()
        assertEquals(SetResult.Distance(1_300.0), loggedRunSet.result)

        // Opening set editor in km mode keeps km unit and kilometer label
        workout.openSetEditor(workout.uiState.value.session!!.exercises[0], 1, loggedRunSet)
        val editInput = requireNotNull(workout.uiState.value.editingSet?.input)
        assertEquals(DistanceUnit.KILOMETERS, editInput.distanceUnit)
        assertEquals("1,3", editInput.measure)
        assertEquals("Дистанция, км", editInput.type.measureLabel(editInput.distanceUnit))
    }

    @Test
    fun evaluateFinishDistinguishesZeroSetsWarningAndCleanFinishAndCancelClearsTimers() = runTest {
        val store = FakeTimerStore()
        val signals = RecordingSignals()
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restAutoStart = false))
        val (workout, id) = openWorkout(secondExercise = true, signals = signals, bootCount = 7, timerStore = store, preferencesStore = prefs)

        // 0 sets -> ZeroSets
        assertEquals(WorkoutFinishCheck.ZeroSets, workout.uiState.value.evaluateFinish())

        // Log set 1 on ex1, leave ex2 with 0 sets -> Ready
        val ex1 = workout.uiState.value.session!!.exercises[0]
        workout.changeDraft(ex1, 1, SetInputField.Measure, "30")
        workout.logSet(id, ex1, 1)
        runCurrent()
        assertEquals(WorkoutFinishCheck.Ready, workout.uiState.value.evaluateFinish())

        // Manual draft on ex1 row 2 -> NeedsWarning
        workout.changeDraft(workout.uiState.value.session!!.exercises[0], 2, SetInputField.Measure, "25")
        val warnDraft = workout.uiState.value.evaluateFinish() as WorkoutFinishCheck.NeedsWarning
        assertEquals(1, warnDraft.loggedSetCount)
        assertEquals(1, warnDraft.completedExerciseCount)
        assertEquals(listOf("Plank"), warnDraft.manualDraftExerciseNames)
        assertNull(warnDraft.runningTimerExerciseName)

        // Clear draft, start Exercise timer -> NeedsWarning with runningTimerExerciseName
        workout.changeDraft(workout.uiState.value.session!!.exercises[0], 2, SetInputField.Measure, "")
        workout.startSetTimer(id, ex1.id, 2)
        val warnTimer = workout.uiState.value.evaluateFinish() as WorkoutFinishCheck.NeedsWarning
        assertEquals("Plank", warnTimer.runningTimerExerciseName)

        // Finish atomically omits 0-set ex2 and clears timers
        workout.finish(id)
        runCurrent()
        assertEquals(WorkoutEvent.Finished(id), workout.uiState.value.pendingEvent)
        assertNull(store.snapshot.setTimer)
        assertNull(store.snapshot.restTimer)
        assertNull(store.snapshot.sessionState)

        // Cancel deletes session and clears timers
        val (workout2, id2) = openWorkout(bootCount = 7, timerStore = store, preferencesStore = prefs)
        workout2.startRestTimer()
        workout2.cancel(id2)
        runCurrent()
        assertEquals(WorkoutEvent.Cancelled(id2), workout2.uiState.value.pendingEvent)
        assertNull(store.snapshot.restTimer)
        assertNull(store.snapshot.sessionState)
    }

    private suspend fun TestScope.openWorkout(
        exerciseType: ExerciseType = ExerciseType.DURATION,
        goal: ExerciseGoal.Duration? = null,
        sets: List<LoggedSet> = emptyList(),
        signals: RecordingSignals = RecordingSignals(),
        secondExercise: Boolean = false,
        bootCount: Int = -1,
        timerStore: FakeTimerStore = FakeTimerStore(),
        preferencesStore: InMemoryWorkoutPreferencesStore = InMemoryWorkoutPreferencesStore(),
    ): Pair<ActiveWorkoutState, Long> {
        val exercises = buildList {
            add(WorkoutExercise(1, "Plank", sets, type = exerciseType, goal = goal))
            if (secondExercise) add(WorkoutExercise(2, "Side plank", emptyList(), type = exerciseType))
        }
        val session = WorkoutSession(WorkoutSummary(0, "Strength", "A", null), exercises)
        val repository = FakeWorkoutsRepository(mapOf(1L to session))
        val id = requireNotNull(repository.startWorkout(1))
        val workout = ActiveWorkoutState(
            repository, bootCount, { testScheduler.currentTime }, signals, backgroundScope,
            timerStore, preferencesStore, { "fixed-token" },
        )
        workout.open(id)
        runCurrent()
        return workout to id
    }

    private fun ActiveWorkoutState.exercise() = requireNotNull(uiState.value.session).exercises.first()

    // Mirrors the Finish button's enabled state in WorkoutScreen.
    private fun ActiveWorkoutState.canFinish() =
        requireNotNull(uiState.value.session).exercises.any { it.sets.isNotEmpty() }

    private class RecordingSignals(private val scheduleResult: Boolean = true) : SetTimerSignalScheduler {
        override val failures = MutableSharedFlow<SetTimerSignal>(extraBufferCapacity = 1)
        var pending: SetTimerSignal? = null
            private set
        var exerciseNotification: LiveExerciseNotification? = null
            private set
        var restNotification: LiveRestNotification? = null
            private set
        val clearedRestWorkoutIds = mutableListOf<Long>()
        val events = mutableListOf<String>()

        override fun schedule(token: String, workoutId: Long, deadlineMillis: Long): Boolean {
            pending = SetTimerSignal(token, workoutId, deadlineMillis)
            events += "schedule"
            return scheduleResult
        }

        override fun cancel(token: String) {
            if (pending?.token == token) pending = null
            events += "cancel"
        }

        override fun cancelWorkout(workoutId: Long) {
            if (pending?.workoutId == workoutId) pending = null
            if (exerciseNotification?.workoutId == workoutId) exerciseNotification = null
            if (restNotification?.workoutId == workoutId) restNotification = null
            events += "cancelWorkout"
        }

        override fun showExerciseNotification(info: LiveExerciseNotification): Boolean {
            exerciseNotification = info
            restNotification = null
            events += "showExercise"
            return true
        }

        override fun clearExerciseNotification(token: String) {
            if (exerciseNotification?.token == token) exerciseNotification = null
            events += "clearExercise"
        }

        override fun showRestNotification(info: LiveRestNotification): Boolean {
            restNotification = info
            events += "showRest"
            return true
        }

        override fun clearRestNotification(workoutId: Long) {
            if (restNotification?.workoutId == workoutId) restNotification = null
            clearedRestWorkoutIds += workoutId
            events += "clearRest"
        }

        fun reportFailure(token: String, workoutId: Long, deadlineMillis: Long) {
            failures.tryEmit(SetTimerSignal(token, workoutId, deadlineMillis))
        }
    }

    private class FakeTimerStore(initial: WorkoutTimersSnapshot = WorkoutTimersSnapshot()) : WorkoutTimerStore {
        var snapshot = initial
            private set
        override fun read() = snapshot
        override fun save(snapshot: WorkoutTimersSnapshot) { this.snapshot = snapshot }
    }
}
