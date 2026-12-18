package com.delaynore.fitty.data.workouts

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.programs.RoomProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.MachineStartingResistanceMode
import com.delaynore.fitty.domain.NoopWorkoutTimerStore
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.ProgressionDirection
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.ui.workout.ActiveWorkoutState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HistoryReactivityRoomTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var database: FittyDatabase
    private lateinit var programs: RoomProgramsRepository
    private lateinit var workouts: RoomWorkoutsRepository
    private var now = 1_000L

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, FittyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        programs = RoomProgramsRepository(database)
        workouts = RoomWorkoutsRepository(database, nowMillis = { now += 1_000L; now })
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun roomHistoryMutationsReactivelyUpdateActiveWorkoutStateAndSubsequentSessions() = runBlocking {
        val day = saveTwoExerciseDay()

        // 1. Complete initial workout: bench 3x10@60, row 3x10@70 (no progression prompt yet).
        val completedId = requireNotNull(workouts.startWorkout(day.id))
        val completedExercises = requireNotNull(workouts.observeWorkout(completedId).first()).exercises
        repeat(3) { index ->
            assertTrue(workouts.logSet(completedId, completedExercises[0], LoggedSet(index + 1, SetResult.WeightAndReps(60.0, 10))))
            assertTrue(workouts.logSet(completedId, completedExercises[1], LoggedSet(index + 1, SetResult.WeightAndReps(70.0, 10))))
        }
        assertTrue(workouts.finishWorkout(completedId))
        val finishedRow = requireNotNull(workouts.observeWorkout(completedId).first()).exercises[1]

        // 2. Start active workout and open ActiveWorkoutState backed by real RoomWorkoutsRepository.
        val activeId = requireNotNull(workouts.startWorkout(day.id))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val active = ActiveWorkoutState(
                workouts = workouts,
                bootCount = 1,
                timerClock = { 1_000L },
                setTimerSignals = NoTimerSignals,
                scope = scope,
                timerStore = NoopWorkoutTimerStore,
                preferencesStore = InMemoryWorkoutPreferencesStore(WorkoutPreferences(loadPromptsEnabled = true)),
            )
            active.open(activeId)

            val initialState = withTimeout(5_000) {
                active.uiState.first { it.sessionLoaded && it.firstSetSuggestions.size == 2 }
            }
            val bench = requireNotNull(initialState.session).exercises[0]
            val row = initialState.session.exercises[1]
            assertEquals("70" to "10", initialState.suggestionFor(row, 1)?.let { it.weight to it.measure })
            assertNull(initialState.activeProgressionPrompt(row))

            // Touch Exercise A (bench): log set 1 + type draft on row 2.
            active.changeDraft(bench, 1, SetInputField.Weight, "62,5")
            active.changeDraft(bench, 1, SetInputField.Measure, "9")
            active.logSet(activeId, bench, 1)
            val afterBenchLog = withTimeout(5_000) {
                active.uiState.first { it.session?.exercises?.first()?.sets?.size == 1 }
            }
            val loggedBench = requireNotNull(afterBenchLog.session).exercises[0]
            active.changeDraft(loggedBench, 2, SetInputField.Weight, "65")
            active.changeDraft(loggedBench, 2, SetInputField.Measure, "8")

            // 3. Edit all 3 completed row sets in Room to 3x12@75 -> triggers reactive refresh in ActiveWorkoutState.
            finishedRow.sets.forEach { set ->
                assertTrue(workouts.updateCompletedSet(completedId, set.id, SetResult.WeightAndReps(75.0, 12)))
            }
            val afterEdit = withTimeout(5_000) {
                active.uiState.first { state ->
                    state.firstSetSuggestions[row.id] == SetResult.WeightAndReps(75.0, 12) &&
                        state.progressionPrompts[row.id]?.direction == ProgressionDirection.INCREASE
                }
            }
            val benchAfterEdit = requireNotNull(afterEdit.session).exercises[0]
            val rowAfterEdit = afterEdit.session.exercises[1]
            assertEquals("75" to "12", afterEdit.suggestionFor(rowAfterEdit, 1)?.let { it.weight to it.measure })
            assertEquals(ProgressionDirection.INCREASE, afterEdit.activeProgressionPrompt(rowAfterEdit)?.direction)
            assertFalse(afterEdit.canCalibrate(rowAfterEdit))
            assertEquals(listOf(SetResult.WeightAndReps(62.5, 9)), benchAfterEdit.sets.map { it.result })
            assertEquals("65", afterEdit.rows(benchAfterEdit.id).inputs[2]?.weight)
            assertEquals("8", afterEdit.rows(benchAfterEdit.id).inputs[2]?.measure)

            // 4. Delete all 3 completed sets of row in Room -> row loses history and becomes calibratable.
            finishedRow.sets.dropLast(1).forEach { set ->
                assertTrue(workouts.deleteCompletedSet(completedId, set.id))
            }
            val deletion = requireNotNull(workouts.deleteCompletedSetWithUndo(completedId, finishedRow.sets.last().id))
            val afterDeleteRowSets = withTimeout(5_000) {
                active.uiState.first { state ->
                    row.id !in state.firstSetSuggestions &&
                        row.id !in state.exercisesWithNormalHistory &&
                        row.id !in state.progressionPrompts
                }
            }
            val rowWithoutHistory = requireNotNull(afterDeleteRowSets.session).exercises[1]
            assertNull(afterDeleteRowSets.suggestionFor(rowWithoutHistory, 1))
            assertNull(afterDeleteRowSets.activeProgressionPrompt(rowWithoutHistory))
            assertTrue(afterDeleteRowSets.canCalibrate(rowWithoutHistory))

            // Open calibration for row, then undo the deletion of its last completed set.
            active.openCalibration(rowWithoutHistory)
            assertNotNull(active.uiState.value.calibration)

            assertTrue(workouts.restoreCompletedSet(deletion))
            val afterRestore = withTimeout(5_000) {
                active.uiState.first { state ->
                    state.firstSetSuggestions[row.id] == SetResult.WeightAndReps(75.0, 12) &&
                        row.id in state.exercisesWithNormalHistory
                }
            }
            val rowAfterRestore = requireNotNull(afterRestore.session).exercises[1]
            assertFalse(afterRestore.canCalibrate(rowAfterRestore))
            assertNull(afterRestore.calibration)
            assertEquals("75" to "12", afterRestore.suggestionFor(rowAfterRestore, 1)?.let { it.weight to it.measure })

            // 5. Delete the completed workout in Room -> row loses history again and becomes calibratable.
            assertTrue(workouts.deleteCompletedWorkout(completedId))
            val afterWorkoutDelete = withTimeout(5_000) {
                active.uiState.first { state ->
                    row.id !in state.firstSetSuggestions && row.id !in state.exercisesWithNormalHistory
                }
            }
            assertTrue(afterWorkoutDelete.canCalibrate(requireNotNull(afterWorkoutDelete.session).exercises[1]))
            assertTrue(workouts.cancelWorkout(activeId))
        } finally {
            scope.cancel()
        }

        // 6. Start a brand-new workout after history deletion -> Room queries immediately reflect empty history.
        val nextSessionId = requireNotNull(workouts.startWorkout(day.id))
        assertTrue(workouts.firstSetSuggestions(nextSessionId).isEmpty())
        assertTrue(workouts.progressionPrompts(nextSessionId).isEmpty())
        assertTrue(workouts.exercisesWithNormalHistory(nextSessionId).isEmpty())
    }

    @Test
    fun startingNewWorkoutAfterHistoryEditsReflectsUpdatedSuggestionsProgressionAndCalibrationInRoom() = runBlocking {
        val day = saveTwoExerciseDay()

        // Complete workout: bench 3x10@60, row 1x10@70.
        val completedId = requireNotNull(workouts.startWorkout(day.id))
        val completedExercises = requireNotNull(workouts.observeWorkout(completedId).first()).exercises
        repeat(3) { index ->
            assertTrue(workouts.logSet(completedId, completedExercises[0], LoggedSet(index + 1, SetResult.WeightAndReps(60.0, 10))))
        }
        assertTrue(workouts.logSet(completedId, completedExercises[1], LoggedSet(1, SetResult.WeightAndReps(70.0, 10))))
        assertTrue(workouts.finishWorkout(completedId))
        val finished = requireNotNull(workouts.observeWorkout(completedId).first())

        // Edit bench sets to 3x12@65 (triggers INCREASE) and delete row's sole set (row becomes calibratable).
        finished.exercises[0].sets.forEach { set ->
            assertTrue(workouts.updateCompletedSet(completedId, set.id, SetResult.WeightAndReps(65.0, 12)))
        }
        assertTrue(workouts.deleteCompletedSet(completedId, finished.exercises[1].sets.single().id))

        // Start a new workout -> Room queries immediately reflect updated history.
        val nextId = requireNotNull(workouts.startWorkout(day.id))
        val nextExercises = requireNotNull(workouts.observeWorkout(nextId).first()).exercises
        val nextBench = nextExercises[0]
        val nextRow = nextExercises[1]

        assertEquals(mapOf(nextBench.id to SetResult.WeightAndReps(65.0, 12)), workouts.firstSetSuggestions(nextId))
        assertEquals(ProgressionDirection.INCREASE, workouts.progressionPrompts(nextId)[nextBench.id]?.direction)
        assertEquals(setOf(nextBench.id), workouts.exercisesWithNormalHistory(nextId))
        assertFalse(nextRow.id in workouts.exercisesWithNormalHistory(nextId))
    }

    @Test
    fun historySummaryTonnageUpdatesOnSetEditDeleteAndUndo() = runBlocking {
        programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "Смешанная",
                days = listOf(
                    TrainingDay(
                        id = 0,
                        name = "С весом",
                        exercises = listOf(
                            TrainingExercise(0, "Жим штанги", 2, ExerciseGoal.Repetitions(10), type = ExerciseType.WEIGHT_AND_REPS),
                        ),
                    ),
                    TrainingDay(
                        id = 0,
                        name = "Без веса",
                        exercises = listOf(
                            TrainingExercise(0, "Подтягивания", 2, ExerciseGoal.Repetitions(10), type = ExerciseType.REPS),
                        ),
                    ),
                ),
            ),
        )
        val days = programs.allPrograms.first().single().toProgram().days

        val weightedId = requireNotNull(workouts.startWorkout(days[0].id))
        val weightedEx = requireNotNull(workouts.observeWorkout(weightedId).first()).exercises.single()
        assertTrue(workouts.logSet(weightedId, weightedEx, LoggedSet(1, SetResult.WeightAndReps(50.0, 10))))
        assertTrue(workouts.logSet(weightedId, weightedEx, LoggedSet(2, SetResult.WeightAndReps(60.0, 5))))
        assertTrue(workouts.finishWorkout(weightedId))

        val repsOnlyId = requireNotNull(workouts.startWorkout(days[1].id))
        val repsEx = requireNotNull(workouts.observeWorkout(repsOnlyId).first()).exercises.single()
        assertTrue(workouts.logSet(repsOnlyId, repsEx, LoggedSet(1, SetResult.Reps(12))))
        assertTrue(workouts.finishWorkout(repsOnlyId))

        val initialHistory = workouts.history.first()
        assertEquals(800.0, requireNotNull(initialHistory.first { it.id == weightedId }.tonnageKg), 1e-6)
        assertNull(initialHistory.first { it.id == repsOnlyId }.tonnageKg)

        // Edit set 2 to 70x5 -> 500 + 350 = 850
        val sets = requireNotNull(workouts.observeWorkout(weightedId).first()).exercises.single().sets
        assertTrue(workouts.updateCompletedSet(weightedId, sets[1].id, SetResult.WeightAndReps(70.0, 5)))
        assertEquals(850.0, requireNotNull(workouts.history.first().first { it.id == weightedId }.tonnageKg), 1e-6)

        // Delete set 2 -> 500, then undo -> 850
        val undo = requireNotNull(workouts.deleteCompletedSetWithUndo(weightedId, sets[1].id))
        assertEquals(500.0, requireNotNull(workouts.history.first().first { it.id == weightedId }.tonnageKg), 1e-6)
        assertTrue(workouts.restoreCompletedSet(undo))
        assertEquals(850.0, requireNotNull(workouts.history.first().first { it.id == weightedId }.tonnageKg), 1e-6)
    }

    @Test
    fun editingCompletedExerciseSnapshotPreservesTargetsAndRecalculatesTonnageAndSuggestions() = runBlocking {
        val day = saveTwoExerciseDay()

        val completedId = requireNotNull(workouts.startWorkout(day.id))
        val completedExercises = requireNotNull(workouts.observeWorkout(completedId).first()).exercises
        repeat(3) { index ->
            assertTrue(workouts.logSet(completedId, completedExercises[0], LoggedSet(index + 1, SetResult.WeightAndReps(50.0, 12))))
        }
        assertTrue(workouts.finishWorkout(completedId))
        val finishedBench = requireNotNull(workouts.observeWorkout(completedId).first()).exercises.single()
        assertEquals(1800.0, requireNotNull(workouts.history.first().first { it.id == completedId }.tonnageKg), 1e-6)

        // Start active workout to verify reactive refresh on snapshot edit.
        val activeId = requireNotNull(workouts.startWorkout(day.id))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val active = ActiveWorkoutState(
                workouts = workouts,
                bootCount = 1,
                timerClock = { 1_000L },
                setTimerSignals = NoTimerSignals,
                scope = scope,
                timerStore = NoopWorkoutTimerStore,
                preferencesStore = InMemoryWorkoutPreferencesStore(WorkoutPreferences(loadPromptsEnabled = true)),
            )
            active.open(activeId)
            val initialState = withTimeout(5_000) {
                active.uiState.first { it.sessionLoaded && it.firstSetSuggestions.isNotEmpty() }
            }
            val activeBench = requireNotNull(initialState.session).exercises[0]
            assertEquals(SetResult.WeightAndReps(50.0, 12), initialState.firstSetSuggestions[activeBench.id])
            assertEquals(ProgressionDirection.INCREASE, initialState.progressionPrompts[activeBench.id]?.direction)

            // Edit completed snapshot to WEIGHT_PER_IMPLEMENT -> tonnage doubles to 3600,
            // and snapshot becomes incompatible with TOTAL_WEIGHT active bench -> suggestion & progression clear.
            assertTrue(
                workouts.updateCompletedExerciseSnapshot(
                    sessionId = completedId,
                    exerciseId = finishedBench.id,
                    edit = CompletedExerciseSnapshotEdit(
                        exerciseName = "Жим гантелей",
                        primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.DUMBBELLS),
                        weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                        technique = "Лопатки сведены",
                    ),
                ),
            )

            val updatedBench = requireNotNull(workouts.observeWorkout(completedId).first()).exercises.single()
            assertEquals("Жим гантелей", updatedBench.name)
            assertEquals("Лопатки сведены", updatedBench.snapshot?.technique)
            assertEquals(WeightRecordingMethod.WEIGHT_PER_IMPLEMENT, updatedBench.snapshot?.weightRecordingMethod)
            // Planned targets preserved
            assertEquals(3, updatedBench.recommendedSets)
            assertEquals(ExerciseGoal.Repetitions(8, 12), updatedBench.goal)
            // Tonnage recalculated immediately (50 * 2 * 12 * 3 = 3600)
            assertEquals(3600.0, requireNotNull(workouts.history.first().first { it.id == completedId }.tonnageKg), 1e-6)

            // ActiveWorkoutState reactively updated
            val afterEdit = withTimeout(5_000) {
                active.uiState.first { state ->
                    activeBench.id !in state.firstSetSuggestions && activeBench.id !in state.progressionPrompts
                }
            }
            assertNull(afterEdit.firstSetSuggestions[activeBench.id])
            assertTrue(workouts.cancelWorkout(activeId))
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun changingCompletedExerciseVariantRecalculatesForBothOldAndNewVariants() = runBlocking {
        val day = saveTwoExerciseDay()

        val completedId = requireNotNull(workouts.startWorkout(day.id))
        val completedExercises = requireNotNull(workouts.observeWorkout(completedId).first()).exercises
        repeat(3) { index ->
            assertTrue(workouts.logSet(completedId, completedExercises[0], LoggedSet(index + 1, SetResult.WeightAndReps(60.0, 12))))
        }
        assertTrue(workouts.finishWorkout(completedId))
        val finishedBench = requireNotNull(workouts.observeWorkout(completedId).first()).exercises.single()

        // Change actual performed variant from barbell-bench to barbell-row (compatible type).
        val rowReplacement = CatalogExercise(
            id = "barbell-row",
            name = "Тяга штанги",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        assertTrue(
            workouts.changeCompletedExerciseVariant(
                sessionId = completedId,
                exerciseId = finishedBench.id,
                replacement = rowReplacement,
            ),
        )

        val changed = requireNotNull(workouts.observeWorkout(completedId).first()).exercises.single()
        assertEquals("barbell-row", changed.catalogExerciseId)
        assertEquals("barbell-row:base", changed.catalogVariantId)
        assertEquals(3, changed.recommendedSets)
        assertEquals(ExerciseGoal.Repetitions(8, 12), changed.goal)

        // Start a new workout: bench (old variant) has NO suggestion/progression, row (new variant) HAS both!
        val nextId = requireNotNull(workouts.startWorkout(day.id))
        val nextExercises = requireNotNull(workouts.observeWorkout(nextId).first()).exercises
        val nextBench = nextExercises[0]
        val nextRow = nextExercises[1]

        assertNull(workouts.firstSetSuggestions(nextId)[nextBench.id])
        assertEquals(SetResult.WeightAndReps(60.0, 12), workouts.firstSetSuggestions(nextId)[nextRow.id])
        assertNull(workouts.progressionPrompts(nextId)[nextBench.id])
        assertEquals(ProgressionDirection.INCREASE, workouts.progressionPrompts(nextId)[nextRow.id]?.direction)
        assertTrue(workouts.cancelWorkout(nextId))

        // Incompatible variant change (WEIGHT_AND_REPS -> REPS) requires manual set updates.
        val pushUpReplacement = CatalogExercise(
            id = "push-up",
            name = "Отжимания",
            type = ExerciseType.REPS,
        )
        // Without updatedSets -> rejected
        assertFalse(
            workouts.changeCompletedExerciseVariant(
                sessionId = completedId,
                exerciseId = changed.id,
                replacement = pushUpReplacement,
            ),
        )
        // With manual updatedSets -> succeeds and preserves planned targets
        val manualSets = changed.sets.associate { it.id to SetResult.Reps(15) }
        assertTrue(
            workouts.changeCompletedExerciseVariant(
                sessionId = completedId,
                exerciseId = changed.id,
                replacement = pushUpReplacement,
                updatedSets = manualSets,
            ),
        )
        val afterIncompatible = requireNotNull(workouts.observeWorkout(completedId).first()).exercises.single()
        assertEquals(ExerciseType.REPS, afterIncompatible.type)
        assertEquals(listOf(SetResult.Reps(15), SetResult.Reps(15), SetResult.Reps(15)), afterIncompatible.sets.map { it.result })
        assertEquals(3, afterIncompatible.recommendedSets)
        assertEquals(ExerciseGoal.Repetitions(8, 12), afterIncompatible.goal)
        assertNull(workouts.history.first().first { it.id == completedId }.tonnageKg)
    }

    @Test
    fun convertingSelectedPlatesOnlyEntriesRecalculatesSelectedAndLeavesUnselectedUntouched() = runBlocking {
        programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "Ноги",
                days = listOf(
                    TrainingDay(
                        id = 0,
                        name = "Жим ногами",
                        exercises = listOf(
                            TrainingExercise(
                                id = 0,
                                name = "Жим ногами",
                                recommendedSets = 2,
                                goal = ExerciseGoal.Repetitions(8, 12),
                                catalogExerciseId = "leg-press",
                                type = ExerciseType.WEIGHT_AND_REPS,
                            ),
                        ),
                    ),
                ),
            ),
        )
        val day = programs.allPrograms.first().single().toProgram().days.single()

        // Complete 2 workouts in PLATES_ONLY mode.
        val firstSessionId = requireNotNull(workouts.startWorkout(day.id))
        val firstEx = requireNotNull(workouts.observeWorkout(firstSessionId).first()).exercises.single()
        assertTrue(workouts.updateExerciseStartingResistanceMode(firstSessionId, firstEx.id, MachineStartingResistanceMode.PLATES_ONLY))
        assertTrue(workouts.logSet(firstSessionId, firstEx, LoggedSet(1, SetResult.WeightAndReps(80.0, 10), calculatorBaseKg = 0.0, calculatorPerSideKg = 40.0)))
        assertTrue(workouts.finishWorkout(firstSessionId))

        val secondSessionId = requireNotNull(workouts.startWorkout(day.id))
        val secondEx = requireNotNull(workouts.observeWorkout(secondSessionId).first()).exercises.single()
        assertTrue(workouts.updateExerciseStartingResistanceMode(secondSessionId, secondEx.id, MachineStartingResistanceMode.PLATES_ONLY))
        assertTrue(workouts.logSet(secondSessionId, secondEx, LoggedSet(1, SetResult.WeightAndReps(90.0, 10))))
        assertTrue(workouts.finishWorkout(secondSessionId))

        val entries = workouts.completedPlatesOnlyEntriesForVariant("leg-press", null)
        assertEquals(2, entries.size)

        // Convert only the first workout's exercise with startingResistanceKg = 25.0.
        val converted = workouts.convertPlatesOnlyExercisesToFullWeight(
            exerciseIds = setOf(firstEx.id),
            startingResistanceKg = 25.0,
        )
        assertEquals(1, converted)

        val updatedFirst = requireNotNull(workouts.observeWorkout(firstSessionId).first()).exercises.single()
        assertEquals(MachineStartingResistanceMode.FULL_WEIGHT, updatedFirst.snapshot?.machineStartingResistanceMode)
        assertEquals(SetResult.WeightAndReps(105.0, 10), updatedFirst.sets.single().result)
        assertEquals(25.0, updatedFirst.sets.single().calculatorBaseKg)

        // Second workout remains untouched in PLATES_ONLY mode.
        val untouchedSecond = requireNotNull(workouts.observeWorkout(secondSessionId).first()).exercises.single()
        assertEquals(MachineStartingResistanceMode.PLATES_ONLY, untouchedSecond.snapshot?.machineStartingResistanceMode)
        assertEquals(SetResult.WeightAndReps(90.0, 10), untouchedSecond.sets.single().result)

        // Remaining plates-only entries list only contains the second one.
        assertEquals(listOf(secondEx.id), workouts.completedPlatesOnlyEntriesForVariant("leg-press", null).map { it.exerciseId })
    }

    @Test
    fun deleteAndUndoSetWorksForAllFourExerciseTypesAndRecalculatesSuggestions() = runBlocking {
        programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "Все типы",
                days = listOf(
                    TrainingDay(
                        id = 0,
                        name = "Микс",
                        exercises = listOf(
                            TrainingExercise(0, "Жим", 2, ExerciseGoal.Repetitions(10), "ex-w", ExerciseType.WEIGHT_AND_REPS),
                            TrainingExercise(0, "Отжимания", 2, ExerciseGoal.Repetitions(15), "ex-r", ExerciseType.REPS),
                            TrainingExercise(0, "Планка", 2, ExerciseGoal.Duration(60), "ex-d", ExerciseType.DURATION),
                            TrainingExercise(0, "Бег", 2, ExerciseGoal.Distance(500.0), "ex-dist", ExerciseType.DISTANCE),
                        ),
                    ),
                ),
            ),
        )
        val day = programs.allPrograms.first().single().toProgram().days.single()

        val completedId = requireNotNull(workouts.startWorkout(day.id))
        val exercises = requireNotNull(workouts.observeWorkout(completedId).first()).exercises
        assertTrue(workouts.logSet(completedId, exercises[0], LoggedSet(1, SetResult.WeightAndReps(50.0, 10))))
        assertTrue(workouts.logSet(completedId, exercises[1], LoggedSet(1, SetResult.Reps(15))))
        assertTrue(workouts.logSet(completedId, exercises[2], LoggedSet(1, SetResult.Duration(60))))
        assertTrue(workouts.logSet(completedId, exercises[3], LoggedSet(1, SetResult.Distance(500.0))))
        assertTrue(workouts.finishWorkout(completedId))

        val finished = requireNotNull(workouts.observeWorkout(completedId).first())
        val nextId = requireNotNull(workouts.startWorkout(day.id))
        val nextExercises = requireNotNull(workouts.observeWorkout(nextId).first()).exercises

        // For each of the 4 ExerciseType values: delete its set -> suggestion disappears; undo -> suggestion returns.
        finished.exercises.forEachIndexed { index, finishedEx ->
            val setId = finishedEx.sets.single().id
            val nextEx = nextExercises[index]
            assertNotNull(workouts.firstSetSuggestions(nextId)[nextEx.id])

            val deletion = requireNotNull(workouts.deleteCompletedSetWithUndo(completedId, setId))
            assertNull(workouts.firstSetSuggestions(nextId)[nextEx.id])

            assertTrue(workouts.restoreCompletedSet(deletion))
            assertEquals(finishedEx.sets.single().result, workouts.firstSetSuggestions(nextId)[nextEx.id])
        }
        assertTrue(workouts.cancelWorkout(nextId))
    }

    private suspend fun saveTwoExerciseDay(): TrainingDay {
        programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "Силовая",
                days = listOf(
                    TrainingDay(
                        id = 0,
                        name = "День А",
                        exercises = listOf(
                            TrainingExercise(
                                id = 0,
                                name = "Жим штанги",
                                recommendedSets = 3,
                                goal = ExerciseGoal.Repetitions(8, 12),
                                catalogExerciseId = "barbell-bench",
                                type = ExerciseType.WEIGHT_AND_REPS,
                            ),
                            TrainingExercise(
                                id = 0,
                                name = "Тяга штанги",
                                recommendedSets = 3,
                                goal = ExerciseGoal.Repetitions(8, 12),
                                catalogExerciseId = "barbell-row",
                                type = ExerciseType.WEIGHT_AND_REPS,
                            ),
                        ),
                    ),
                ),
            ),
        )
        return programs.allPrograms.first().single().toProgram().days.single()
    }

    private object NoTimerSignals : SetTimerSignalScheduler {
        override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
        override fun cancel(token: String) = Unit
        override fun cancelWorkout(workoutId: Long) = Unit
    }
}
