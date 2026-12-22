package com.delaynore.fitty.ui.workout

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.NoopWorkoutTimerStore
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.PersonalRecordMetric
import com.delaynore.fitty.domain.PreliminarySetKey
import com.delaynore.fitty.domain.RecordEventStatus
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.WorkoutPreferences
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutPreliminaryRecordTest {

    @Test
    fun loggingNewRecordEmitsCelebrationWhileMatchedDoesNot() = runTest {
        val workouts = seededRepository(historyWeightKg = 100.0, historyReps = 5)
        val activeId = requireNotNull(workouts.startWorkout(10L))
        val active = createActiveWorkout(
            workouts,
            InMemoryWorkoutPreferencesStore(WorkoutPreferences(restAutoStart = false)),
            this,
        )
        active.open(activeId)
        runCurrent()

        val bench = requireNotNull(active.uiState.value.session).exercises.single()

        // Set 1 matches history 100 x 5 -> MATCHED, no celebration event.
        active.changeDraft(bench, 1, SetInputField.Weight, "100")
        active.changeDraft(bench, 1, SetInputField.Measure, "5")
        active.logSet(activeId, bench, 1)
        runCurrent()

        val matched = requireNotNull(active.uiState.value.preliminarySetRecords[PreliminarySetKey(bench.id, 1)])
        assertTrue(matched.hasMatchedOnly)
        assertNull(active.uiState.value.pendingEvent)

        // Set 2 beats history 105 x 5 -> NEW_RECORD + SetRecordCelebrated!
        val benchAfter1 = requireNotNull(active.uiState.value.session).exercises.single()
        active.changeDraft(benchAfter1, 2, SetInputField.Weight, "105")
        active.changeDraft(benchAfter1, 2, SetInputField.Measure, "5")
        active.logSet(activeId, benchAfter1, 2)
        runCurrent()

        val set1After2 = requireNotNull(active.uiState.value.preliminarySetRecords[PreliminarySetKey(bench.id, 1)])
        assertFalse(set1After2.hasNewRecord)
        assertFalse(set1After2.events.any { it.metric == PersonalRecordMetric.MAX_WEIGHT })
        assertEquals(
            setOf(PersonalRecordMetric.MAX_REPS_AT_WEIGHT),
            set1After2.matchedRecords.map { it.metric }.toSet(),
        )
        val winner = requireNotNull(active.uiState.value.preliminarySetRecords[PreliminarySetKey(bench.id, 2)])
        assertTrue(winner.hasNewRecord)
        val event = active.uiState.value.pendingSetRecordCelebration
        assertNotNull(event)
        assertEquals(bench.id, event?.exerciseId)
        assertEquals(2, event?.position)
        assertNull(active.uiState.value.pendingEvent)
    }

    @Test
    fun disablingCelebrateAchievementsKeepsPreliminaryRecordButSuppressesEvent() = runTest {
        val workouts = seededRepository(historyWeightKg = 100.0, historyReps = 5)
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(celebrateAchievements = false))
        val activeId = requireNotNull(workouts.startWorkout(10L))
        val active = createActiveWorkout(workouts, prefs, this)
        active.open(activeId)
        runCurrent()

        val bench = requireNotNull(active.uiState.value.session).exercises.single()
        active.changeDraft(bench, 1, SetInputField.Weight, "110")
        active.changeDraft(bench, 1, SetInputField.Measure, "5")
        active.logSet(activeId, bench, 1)
        runCurrent()

        assertFalse(active.uiState.value.celebrateAchievements)
        assertTrue(requireNotNull(active.uiState.value.preliminarySetRecords[PreliminarySetKey(bench.id, 1)]).hasNewRecord)
        assertNull(active.uiState.value.pendingSetRecordCelebration)
        assertNull(active.uiState.value.pendingEvent)
    }

    @Test
    fun deletingOrLoweringBetterSetMovesTrophyBackWithoutCelebrating() = runTest {
        val workouts = seededRepository(historyWeightKg = 90.0, historyReps = 5)
        val activeId = requireNotNull(workouts.startWorkout(10L))
        val active = createActiveWorkout(workouts, InMemoryWorkoutPreferencesStore(WorkoutPreferences(restAutoStart = false)), this)
        active.open(activeId)
        runCurrent()

        val bench = requireNotNull(active.uiState.value.session).exercises.single()
        // Set 1: 100 x 5 (beats 90)
        active.changeDraft(bench, 1, SetInputField.Weight, "100")
        active.changeDraft(bench, 1, SetInputField.Measure, "5")
        active.logSet(activeId, bench, 1)
        runCurrent()
        val firstEvent = requireNotNull(active.uiState.value.pendingSetRecordCelebration)
        active.consumeSetRecordCelebration(firstEvent)

        // Set 2: 110 x 5 (beats 100)
        val benchAfter1 = requireNotNull(active.uiState.value.session).exercises.single()
        active.changeDraft(benchAfter1, 2, SetInputField.Weight, "110")
        active.changeDraft(benchAfter1, 2, SetInputField.Measure, "5")
        active.logSet(activeId, benchAfter1, 2)
        runCurrent()
        val secondEvent = requireNotNull(active.uiState.value.pendingSetRecordCelebration)
        assertEquals(2, secondEvent.position)
        active.consumeSetRecordCelebration(secondEvent)

        // Edit set 2 down to 85 x 5 -> trophy moves back to set 1 without celebration!
        val benchAfter2 = requireNotNull(active.uiState.value.session).exercises.single()
        val set2 = benchAfter2.sets.first { it.position == 2 }
        active.openSetEditor(benchAfter2, 2, set2)
        active.changeSetEdit(SetInputField.Weight, "85")
        active.saveSetEdit(activeId)
        runCurrent()

        assertNull(active.uiState.value.pendingSetRecordCelebration)
        assertNull(active.uiState.value.pendingEvent)
        assertNull(active.uiState.value.preliminarySetRecords[PreliminarySetKey(bench.id, 2)])
        val backToSet1 = requireNotNull(active.uiState.value.preliminarySetRecords[PreliminarySetKey(bench.id, 1)])
        assertEquals(100.0, backToSet1.newRecords.first { it.metric == PersonalRecordMetric.MAX_WEIGHT }.value, 1e-6)

        // Delete set 1 -> trophy disappears completely!
        val benchAfterEdit = requireNotNull(active.uiState.value.session).exercises.single()
        active.deleteRow(activeId, benchAfterEdit, 1, 1, true)
        runCurrent()
        assertTrue(active.uiState.value.preliminarySetRecords.isEmpty())
        assertNull(active.uiState.value.pendingEvent)
    }

    @Test
    fun lightenedSessionInHistoryCountsTowardPreliminaryBaseline() = runTest {
        val workouts = FakeWorkoutsRepository(mapOf(10L to dayTemplate()))
        val lightId = requireNotNull(workouts.startWorkout(10L, activeLighteningMode = SessionLighteningMode.EASIER_SETS))
        val lightExercise = requireNotNull(workouts.observeWorkout(lightId).first()).exercises.single()
        assertTrue(workouts.logSet(lightId, lightExercise, LoggedSet(1, SetResult.WeightAndReps(100.0, 5))))
        assertTrue(workouts.finishWorkout(lightId))

        val activeId = requireNotNull(workouts.startWorkout(10L))
        val active = createActiveWorkout(workouts, InMemoryWorkoutPreferencesStore(WorkoutPreferences()), this)
        active.open(activeId)
        runCurrent()

        val bench = requireNotNull(active.uiState.value.session).exercises.single()
        active.changeDraft(bench, 1, SetInputField.Weight, "100")
        active.changeDraft(bench, 1, SetInputField.Measure, "5")
        active.logSet(activeId, bench, 1)
        runCurrent()

        val matched = requireNotNull(active.uiState.value.preliminarySetRecords[PreliminarySetKey(bench.id, 1)])
        assertTrue(matched.hasMatchedOnly)
        assertNull(active.uiState.value.pendingEvent)
    }

    @Test
    fun changingOneRmFormulaRecalculatesPreliminaryOneRmRecord() = runTest {
        val workouts = seededRepository(historyWeightKg = 100.0, historyReps = 5)
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(oneRmFormula = OneRmFormula.EPLEY))
        val activeId = requireNotNull(workouts.startWorkout(10L))
        val active = createActiveWorkout(workouts, prefs, this)
        active.open(activeId)
        runCurrent()

        val bench = requireNotNull(active.uiState.value.session).exercises.single()
        active.changeDraft(bench, 1, SetInputField.Weight, "88")
        active.changeDraft(bench, 1, SetInputField.Measure, "10")
        active.logSet(activeId, bench, 1)
        runCurrent()

        val epleyOneRm = requireNotNull(active.uiState.value.preliminarySetRecords[PreliminarySetKey(bench.id, 1)])
            .events.first { it.metric == PersonalRecordMetric.ESTIMATED_ONE_RM }
        assertEquals(RecordEventStatus.MATCHED, epleyOneRm.status)

        active.setOneRmFormula(OneRmFormula.BRZYCKI)
        runCurrent()

        val brzyckiOneRm = requireNotNull(active.uiState.value.preliminarySetRecords[PreliminarySetKey(bench.id, 1)])
            .events.first { it.metric == PersonalRecordMetric.ESTIMATED_ONE_RM }
        assertEquals(RecordEventStatus.NEW_RECORD, brzyckiOneRm.status)
    }

    private fun createActiveWorkout(
        workouts: FakeWorkoutsRepository,
        prefs: InMemoryWorkoutPreferencesStore,
        scope: kotlinx.coroutines.test.TestScope,
    ) = ActiveWorkoutState(
        workouts = workouts,
        bootCount = 1,
        timerClock = { scope.testScheduler.currentTime },
        setTimerSignals = NoTimerSignals,
        scope = scope.backgroundScope,
        timerStore = NoopWorkoutTimerStore,
        preferencesStore = prefs,
    )

    private suspend fun seededRepository(historyWeightKg: Double, historyReps: Int): FakeWorkoutsRepository {
        val workouts = FakeWorkoutsRepository(mapOf(10L to dayTemplate()))
        val completedId = requireNotNull(workouts.startWorkout(10L))
        val ex = requireNotNull(workouts.observeWorkout(completedId).first()).exercises.single()
        assertTrue(workouts.logSet(completedId, ex, LoggedSet(1, SetResult.WeightAndReps(historyWeightKg, historyReps))))
        assertTrue(workouts.finishWorkout(completedId))
        return workouts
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
                name = "Жим штанги",
                sets = emptyList(),
                recommendedSets = 3,
                goal = ExerciseGoal.Repetitions(5, 10),
                catalogExerciseId = "barbell-bench",
                catalogVariantId = "barbell-bench:base",
                type = ExerciseType.WEIGHT_AND_REPS,
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = "Жим штанги",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                ),
            ),
        ),
    )

    private object NoTimerSignals : SetTimerSignalScheduler {
        override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
        override fun cancel(token: String) = Unit
        override fun cancelWorkout(workoutId: Long) = Unit
    }
}
