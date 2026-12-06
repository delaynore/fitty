package com.delaynore.fitty.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.programs.FakeProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.TrainingWeekDayStatus
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WeekVariant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import com.delaynore.fitty.ui.UNDO_SNACKBAR_DURATION_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    @Test
    fun nonAlternatingProgramHasNoTrainingWeekAndSuggestsNextDayAfterLastCompletedWrapping() = runTest {
        val programs = FakeProgramsRepository()
        val workouts = FakeWorkoutsRepository(programs = programs)
        val program = TrainingProgram(
            id = 1,
            name = "Силовая",
            alternatingWeeks = false,
            days = listOf(
                day(10, "День А", exercise(101, "Жим штанги лёжа", 4, ExerciseGoal.Repetitions(8))),
                day(20, "День Б", exercise(201, "Приседания", 4, ExerciseGoal.Repetitions(6))),
                day(30, "День В", exercise(301, "Подтягивания", 3, ExerciseGoal.Repetitions(10), ExerciseType.REPS)),
            ),
        )
        val otherProgram = TrainingProgram(
            id = 2,
            name = "Другая",
            alternatingWeeks = false,
            days = listOf(
                day(40, "Другой день", exercise(401, "Отжимания", 3, ExerciseGoal.Repetitions(15), ExerciseType.REPS)),
            ),
        )
        programs.saveProgram(program)
        programs.saveProgram(otherProgram)
        programs.selectProgram(program.id)

        withViewModel({ HomeViewModel(programs, workouts) {} }) { home ->
            backgroundScope.launch { home.uiState.collect() }
            runCurrent()

            assertNull(home.uiState.value.trainingWeek)
            assertEquals(10L, home.uiState.value.activeDayId)
            assertEquals("4 × 8", home.uiState.value.selectedDayExercises.single().formattedTarget)
            assertFalse(home.uiState.value.selectedDayExercises.single().isLightTarget)

            // Finish Day A -> suggests Day B
            completeDay(workouts, dayId = 10L)
            runCurrent()
            assertEquals(20L, home.uiState.value.activeDayId)

            // Completing another program's day does not shift this program's suggestion
            completeDay(workouts, dayId = 40L)
            runCurrent()
            assertEquals(20L, home.uiState.value.activeDayId)

            // Manual selection overrides suggested day
            home.selectDay(30L)
            runCurrent()
            assertEquals(30L, home.uiState.value.activeDayId)

            // Finish Day C -> wraps around to Day A and clears manual override
            completeDay(workouts, dayId = 30L)
            runCurrent()
            assertNull(home.uiState.value.selectedDayId)
            assertEquals(10L, home.uiState.value.activeDayId)
        }
    }

    @Test
    fun alternatingProgramAtPassStartTogglesVariantRecalculatesLightTargetsAndStartsWithSelectedVariant() = runTest {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)

        val program = TrainingProgram(
            id = 1,
            name = "Верх / Низ",
            alternatingWeeks = true,
            lightWeekRule = LightWeekRule.EASIER_SETS,
            days = listOf(
                day(
                    10,
                    "Верх",
                    exercise(101, "Жим штанги лёжа", 4, ExerciseGoal.Repetitions(8, 10)),
                    exercise(
                        102,
                        "Планка",
                        3,
                        ExerciseGoal.Duration(60),
                        type = ExerciseType.DURATION,
                        lightManualOverride = true,
                        lightRecommendedSets = 2,
                        lightGoal = ExerciseGoal.Duration(40),
                    ),
                ),
                day(
                    20,
                    "Низ",
                    exercise(201, "Приседания", 4, ExerciseGoal.Repetitions(8)),
                ),
            ),
        )
        programs.saveProgram(program)

        withViewModel({ HomeViewModel(programs, workouts) {} }) { home ->
            backgroundScope.launch { home.uiState.collect() }
            runCurrent()

            val initialWeek = requireNotNull(home.uiState.value.trainingWeek)
            assertEquals(TrainingWeekVariant.HEAVY, initialWeek.variant)
            assertEquals(TrainingWeekVariant.HEAVY, initialWeek.proposedVariant)
            assertFalse(initialWeek.isLocked)
            assertEquals(0, initialWeek.resolvedCount)
            assertEquals(2, initialWeek.todoCount)
            assertEquals(2, initialWeek.totalCount)
            assertEquals(listOf("4 × 8–10", "3 × 60 с"), home.uiState.value.selectedDayExercises.map { it.formattedTarget })
            assertTrue(home.uiState.value.selectedDayExercises.none { it.isLightTarget })

            // Manually select Day 2, then toggle to LIGHT -> keeps Day 2 selected and recalculates targets
            home.selectDay(20L)
            runCurrent()
            assertEquals("4 × 8", home.uiState.value.selectedDayExercises.single().formattedTarget)

            home.selectWeekVariant(TrainingWeekVariant.LIGHT)
            runCurrent()

            assertEquals(TrainingWeekVariant.LIGHT, home.uiState.value.trainingWeek?.variant)
            assertEquals(TrainingWeekVariant.HEAVY, home.uiState.value.trainingWeek?.proposedVariant)
            assertEquals(TrainingWeekVariant.LIGHT, programs.observeTrainingWeekPass(program.id).first().variant)
            assertEquals(20L, home.uiState.value.activeDayId)
            assertEquals("4 × 6", home.uiState.value.selectedDayExercises.single().formattedTarget)
            assertTrue(home.uiState.value.selectedDayExercises.single().isLightTarget)

            // Switch back to Day 1 and verify both auto-calculated and manual override light targets
            home.selectDay(10L)
            runCurrent()
            assertEquals(listOf("4 × 6–8", "2 × 40 с"), home.uiState.value.selectedDayExercises.map { it.formattedTarget })
            assertTrue(home.uiState.value.selectedDayExercises.all { it.isLightTarget })

            // Starting workout passes LIGHT variant, locks week while active, and creates a LIGHT session
            home.startWorkout()
            runCurrent()
            assertTrue(requireNotNull(home.uiState.value.trainingWeek).isLocked)
            val event = home.uiState.value.pendingEvent as HomeEvent.OpenWorkout
            val session = requireNotNull(workouts.observeWorkout(event.id).first())
            assertEquals(WeekVariant.LIGHT, session.summary.weekVariant)
            assertEquals(ExerciseGoal.Repetitions(6, 8), session.exercises[0].goal)
            assertEquals(2, session.exercises[1].recommendedSets)
            assertEquals(ExerciseGoal.Duration(40), session.exercises[1].goal)

            // Cancelling the 0/N workout unlocks the week again and keeps LIGHT selected
            home.cancelWorkout(event.id)
            runCurrent()
            assertFalse(requireNotNull(home.uiState.value.trainingWeek).isLocked)
            assertEquals(TrainingWeekVariant.LIGHT, home.uiState.value.trainingWeek?.variant)
        }
    }

    @Test
    fun midPassLocksWeekFooterTracksStatusesSuggestsNextTodoDayAndSupportsRepeatingCompletedDay() = runTest {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)

        val program = TrainingProgram(
            id = 1,
            name = "Фулбоди",
            alternatingWeeks = true,
            days = listOf(
                day(10, "День А", exercise(101, "Жим", 3, ExerciseGoal.Repetitions(8))),
                day(20, "День Б", exercise(201, "Тяга", 3, ExerciseGoal.Repetitions(8))),
                day(30, "День В", exercise(301, "Присед", 3, ExerciseGoal.Repetitions(8))),
            ),
        )
        programs.saveProgram(program)

        withViewModel({ HomeViewModel(programs, workouts) {} }) { home ->
            backgroundScope.launch { home.uiState.collect() }
            runCurrent()

            // Start and finish Day B -> pass locks on HEAVY, resolved 1/3, next suggested day is Day C
            home.selectDay(20L)
            runCurrent()
            home.startWorkout()
            runCurrent()
            val firstEvent = home.uiState.value.pendingEvent as HomeEvent.OpenWorkout
            home.consumeEvent(firstEvent)
            finishSession(workouts, firstEvent.id)
            runCurrent()

            val lockedWeek = requireNotNull(home.uiState.value.trainingWeek)
            assertTrue(lockedWeek.isLocked)
            assertEquals(TrainingWeekVariant.HEAVY, lockedWeek.variant)
            assertEquals(1, lockedWeek.resolvedCount)
            assertEquals(2, lockedWeek.todoCount)
            assertEquals(TrainingWeekDayStatus.TODO, lockedWeek.statusOf(10L))
            assertEquals(TrainingWeekDayStatus.COMPLETED, lockedWeek.statusOf(20L))
            assertEquals(TrainingWeekDayStatus.TODO, lockedWeek.statusOf(30L))
            assertEquals(30L, home.uiState.value.activeDayId)

            // Trying to switch variant mid-pass is ignored
            home.selectWeekVariant(TrainingWeekVariant.LIGHT)
            runCurrent()
            assertEquals(TrainingWeekVariant.HEAVY, home.uiState.value.trainingWeek?.variant)

            // Skip Day C -> Day C is SKIPPED, wraps around to suggest Day A
            programs.skipTrainingDay(program.id, 30L)
            runCurrent()
            assertEquals(TrainingWeekDayStatus.SKIPPED, home.uiState.value.trainingWeek?.statusOf(30L))
            assertEquals(2, home.uiState.value.trainingWeek?.resolvedCount)
            assertEquals(1, home.uiState.value.trainingWeek?.todoCount)
            assertEquals(10L, home.uiState.value.activeDayId)

            // Repeat completed Day B -> adds history entry without changing Day A or Day C statuses
            home.selectDay(20L)
            runCurrent()
            assertEquals(TrainingWeekDayStatus.COMPLETED, home.uiState.value.selectedDayStatus)
            home.startWorkout()
            runCurrent()
            val repeatEvent = home.uiState.value.pendingEvent as HomeEvent.OpenWorkout
            home.consumeEvent(repeatEvent)
            finishSession(workouts, repeatEvent.id)
            runCurrent()

            assertEquals(2, workouts.history.first().size)
            assertEquals(TrainingWeekDayStatus.TODO, home.uiState.value.trainingWeek?.statusOf(10L))
            assertEquals(TrainingWeekDayStatus.COMPLETED, home.uiState.value.trainingWeek?.statusOf(20L))
            assertEquals(TrainingWeekDayStatus.SKIPPED, home.uiState.value.trainingWeek?.statusOf(30L))
            assertEquals(10L, home.uiState.value.activeDayId)

            // Finish last remaining TODO day (Day A) -> silent rollover to 0/3 proposing LIGHT and selecting Day A
            home.startWorkout()
            runCurrent()
            val finalEvent = home.uiState.value.pendingEvent as HomeEvent.OpenWorkout
            finishSession(workouts, finalEvent.id)
            runCurrent()

            val rolledWeek = requireNotNull(home.uiState.value.trainingWeek)
            assertFalse(rolledWeek.isLocked)
            assertEquals(0, rolledWeek.resolvedCount)
            assertEquals(3, rolledWeek.todoCount)
            assertEquals(TrainingWeekVariant.LIGHT, rolledWeek.variant)
            assertEquals(TrainingWeekVariant.LIGHT, rolledWeek.proposedVariant)
            assertEquals(10L, home.uiState.value.activeDayId)
            assertTrue(home.uiState.value.selectedDayExercises.single().isLightTarget)
        }
    }

    @Test
    fun skippingTodoDayOpensSheetUpdatesPassUndoRestoresAndManualRestoreReturnsToTodo() = runTest {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val program = TrainingProgram(
            id = 1,
            name = "Фулбоди",
            alternatingWeeks = true,
            days = listOf(
                day(10, "День А", exercise(101, "Жим", 3, ExerciseGoal.Repetitions(8))),
                day(20, "День Б", exercise(201, "Тяга", 3, ExerciseGoal.Repetitions(8))),
                day(30, "День В", exercise(301, "Присед", 3, ExerciseGoal.Repetitions(8))),
            ),
        )
        programs.saveProgram(program)

        withViewModel({ HomeViewModel(programs, workouts) {} }) { home ->
            backgroundScope.launch { home.uiState.collect() }
            runCurrent()

            // Select Day B (TODO) and open skip sheet
            home.selectDay(20L)
            runCurrent()
            home.openSkipDaySheet()
            runCurrent()

            val skipSheet = home.uiState.value.sheet as? HomeSheet.SkipDay
            assertNotNull(skipSheet)
            assertEquals(20L, skipSheet!!.dayId)
            assertEquals("День Б", skipSheet.dayName)
            assertEquals(TrainingWeekVariant.HEAVY, skipSheet.variant)
            assertFalse(skipSheet.willClosePass)
            assertEquals("День А", skipSheet.nextPassFirstDayName)

            // Confirm skip -> Day B skipped, progress 1/3, suggests Day C, sheet closes, Undo shown
            home.confirmSkipDay()
            runCurrent()

            assertNull(home.uiState.value.sheet)
            val afterSkip = requireNotNull(home.uiState.value.trainingWeek)
            assertEquals(TrainingWeekDayStatus.SKIPPED, afterSkip.statusOf(20L))
            assertEquals(1, afterSkip.resolvedCount)
            assertEquals(2, afterSkip.todoCount)
            assertTrue(afterSkip.isLocked)
            assertEquals(30L, home.uiState.value.activeDayId)

            val undo = requireNotNull(home.uiState.value.undoBanner)
            assertEquals("День Б пропущен в этой неделе", undo.message)

            // Undo restores Day B to TODO, unlocks 0/3 pass, selects Day B, clears Undo
            home.undo()
            runCurrent()

            assertNull(home.uiState.value.undoBanner)
            val afterUndo = requireNotNull(home.uiState.value.trainingWeek)
            assertEquals(TrainingWeekDayStatus.TODO, afterUndo.statusOf(20L))
            assertEquals(0, afterUndo.resolvedCount)
            assertFalse(afterUndo.isLocked)
            assertEquals(20L, home.uiState.value.activeDayId)

            // Skip Day B again, then select Day B and restore manually via "Вернуть в неделю"
            home.openSkipDaySheet()
            runCurrent()
            home.confirmSkipDay()
            runCurrent()
            assertEquals(TrainingWeekDayStatus.SKIPPED, home.uiState.value.trainingWeek?.statusOf(20L))
            assertNotNull(home.uiState.value.undoBanner)

            home.selectDay(20L)
            runCurrent()
            home.restoreSkippedDay()
            runCurrent()

            assertEquals(TrainingWeekDayStatus.TODO, home.uiState.value.trainingWeek?.statusOf(20L))
            assertEquals(0, home.uiState.value.trainingWeek?.resolvedCount)
            assertEquals(20L, home.uiState.value.activeDayId)
            assertNull(home.uiState.value.undoBanner)
        }
    }

    @Test
    fun skippingLastRemainingTodoDayWarnsClosesPassAndUndoRestoresPreviousPass() = runTest {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val program = TrainingProgram(
            id = 1,
            name = "Сплит",
            alternatingWeeks = true,
            days = listOf(
                day(10, "День А", exercise(101, "Жим", 3, ExerciseGoal.Repetitions(8))),
                day(20, "День Б", exercise(201, "Тяга", 3, ExerciseGoal.Repetitions(8))),
                day(30, "День В", exercise(301, "Присед", 3, ExerciseGoal.Repetitions(8))),
            ),
        )
        programs.saveProgram(program)
        completeDay(workouts, dayId = 10L)
        programs.skipTrainingDay(program.id, 20L)

        withViewModel({ HomeViewModel(programs, workouts) {} }) { home ->
            backgroundScope.launch { home.uiState.collect() }
            runCurrent()

            assertEquals(30L, home.uiState.value.activeDayId)
            assertEquals(1, home.uiState.value.trainingWeek?.todoCount)

            home.openSkipDaySheet()
            runCurrent()
            val sheet = home.uiState.value.sheet as? HomeSheet.SkipDay
            assertNotNull(sheet)
            assertTrue(sheet!!.willClosePass)
            assertEquals("День А", sheet.nextPassFirstDayName)
            assertEquals(TrainingWeekVariant.HEAVY, sheet.variant)

            // Confirming closes pass -> 0/3 proposing LIGHT, selects first day, shows Undo
            home.confirmSkipDay()
            runCurrent()

            assertNull(home.uiState.value.sheet)
            val rolled = requireNotNull(home.uiState.value.trainingWeek)
            assertFalse(rolled.isLocked)
            assertEquals(0, rolled.resolvedCount)
            assertEquals(3, rolled.todoCount)
            assertEquals(TrainingWeekVariant.LIGHT, rolled.variant)
            assertEquals(TrainingWeekVariant.LIGHT, rolled.proposedVariant)
            assertEquals(10L, home.uiState.value.activeDayId)
            assertEquals("День В пропущен в этой неделе", home.uiState.value.undoBanner?.message)

            // Undo restores previous 2/3 HEAVY pass with Day A completed, Day B skipped, Day C TODO
            home.undo()
            runCurrent()

            assertNull(home.uiState.value.undoBanner)
            val restored = requireNotNull(home.uiState.value.trainingWeek)
            assertTrue(restored.isLocked)
            assertEquals(TrainingWeekVariant.HEAVY, restored.variant)
            assertEquals(TrainingWeekVariant.HEAVY, restored.proposedVariant)
            assertEquals(2, restored.resolvedCount)
            assertEquals(1, restored.todoCount)
            assertEquals(TrainingWeekDayStatus.COMPLETED, restored.statusOf(10L))
            assertEquals(TrainingWeekDayStatus.SKIPPED, restored.statusOf(20L))
            assertEquals(TrainingWeekDayStatus.TODO, restored.statusOf(30L))
            assertEquals(30L, home.uiState.value.activeDayId)
        }
    }

    @Test
    fun lockedWeekSheetTwoStepEarlyFinishOpensOppositePassUndoRestoresAndActiveWorkoutBlocksEarlyFinish() = runTest {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val program = TrainingProgram(
            id = 1,
            name = "Фулбоди",
            alternatingWeeks = true,
            days = listOf(
                day(10, "День А", exercise(101, "Жим", 3, ExerciseGoal.Repetitions(8))),
                day(20, "День Б", exercise(201, "Тяга", 3, ExerciseGoal.Repetitions(8))),
                day(30, "День В", exercise(301, "Присед", 3, ExerciseGoal.Repetitions(8))),
            ),
        )
        programs.saveProgram(program)
        completeDay(workouts, dayId = 10L)

        withViewModel({ HomeViewModel(programs, workouts) {} }) { home ->
            backgroundScope.launch { home.uiState.collect() }
            runCurrent()

            // Mid-pass (1/3, no active workout) -> open locked week sheet
            home.openLockedWeekSheet()
            runCurrent()
            val lockedSheet = home.uiState.value.sheet as? HomeSheet.LockedWeek
            assertNotNull(lockedSheet)
            assertEquals(TrainingWeekVariant.HEAVY, lockedSheet!!.variant)
            assertEquals(1, lockedSheet.resolvedCount)
            assertEquals(2, lockedSheet.todoCount)
            assertEquals(3, lockedSheet.totalCount)
            assertFalse(lockedSheet.hasActiveWorkout)

            // Step 2: ConfirmEndWeekEarly
            home.openConfirmEndWeekEarly()
            runCurrent()
            val confirmSheet = home.uiState.value.sheet as? HomeSheet.ConfirmEndWeekEarly
            assertNotNull(confirmSheet)
            assertEquals(TrainingWeekVariant.HEAVY, confirmSheet!!.variant)
            assertEquals(2, confirmSheet.todoCount)

            // Confirm early finish -> fresh 0/3 LIGHT pass, selects first day, shows Undo
            home.confirmEndWeekEarly()
            runCurrent()
            assertNull(home.uiState.value.sheet)
            val afterEnd = requireNotNull(home.uiState.value.trainingWeek)
            assertFalse(afterEnd.isLocked)
            assertEquals(0, afterEnd.resolvedCount)
            assertEquals(3, afterEnd.todoCount)
            assertEquals(TrainingWeekVariant.LIGHT, afterEnd.variant)
            assertEquals(TrainingWeekVariant.LIGHT, afterEnd.proposedVariant)
            assertEquals(10L, home.uiState.value.activeDayId)
            assertEquals("Тяжёлая неделя завершена досрочно", home.uiState.value.undoBanner?.message)

            // Undo restores exact pre-finish 1/3 HEAVY pass
            home.undo()
            runCurrent()
            assertNull(home.uiState.value.undoBanner)
            val restored = requireNotNull(home.uiState.value.trainingWeek)
            assertTrue(restored.isLocked)
            assertEquals(TrainingWeekVariant.HEAVY, restored.variant)
            assertEquals(1, restored.resolvedCount)
            assertEquals(2, restored.todoCount)
            assertEquals(TrainingWeekDayStatus.COMPLETED, restored.statusOf(10L))
            assertEquals(TrainingWeekDayStatus.TODO, restored.statusOf(20L))

            // Start an active workout -> locked week sheet shows hasActiveWorkout = true and blocks early finish & skip
            home.startWorkout()
            runCurrent()
            home.openLockedWeekSheet()
            runCurrent()
            val activeLockedSheet = home.uiState.value.sheet as? HomeSheet.LockedWeek
            assertNotNull(activeLockedSheet)
            assertTrue(activeLockedSheet!!.hasActiveWorkout)

            home.openConfirmEndWeekEarly()
            runCurrent()
            assertTrue(home.uiState.value.sheet is HomeSheet.LockedWeek)

            home.dismissSheet()
            runCurrent()
            assertNull(home.uiState.value.sheet)

            home.openSkipDaySheet()
            runCurrent()
            assertNull(home.uiState.value.sheet)
        }
    }

    @Test
    fun singleSlotUndoReplacesAndRestartsTimerClearsOnDismissProgramSwitchOrWorkoutAndIgnoresNormalFinish() = runTest {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val program1 = TrainingProgram(
            id = 1,
            name = "Фулбоди",
            alternatingWeeks = true,
            days = listOf(
                day(10, "День А", exercise(101, "Жим", 3, ExerciseGoal.Repetitions(8))),
                day(20, "День Б", exercise(201, "Тяга", 3, ExerciseGoal.Repetitions(8))),
                day(30, "День В", exercise(301, "Присед", 3, ExerciseGoal.Repetitions(8))),
            ),
        )
        val program2 = TrainingProgram(
            id = 2,
            name = "Вторая",
            alternatingWeeks = true,
            days = listOf(
                day(40, "День 1", exercise(401, "Отжимания", 3, ExerciseGoal.Repetitions(12), ExerciseType.REPS)),
            ),
        )
        programs.saveProgram(program1)
        programs.saveProgram(program2)
        programs.selectProgram(program1.id)

        withViewModel({ HomeViewModel(programs, workouts) {} }) { home ->
            backgroundScope.launch { home.uiState.collect() }
            runCurrent()

            // Action 1: Skip Day A -> undo key k1
            home.openSkipDaySheet()
            runCurrent()
            home.confirmSkipDay()
            runCurrent()
            val undo1 = requireNotNull(home.uiState.value.undoBanner)
            assertEquals("День А пропущен в этой неделе", undo1.message)

            // Wait 2000ms (still active)
            advanceTimeBy(2_000L)
            runCurrent()
            assertEquals(undo1.key, home.uiState.value.undoBanner?.key)

            // Action 2: Skip Day B -> replaces slot with monotonic key k2 > k1 and restarts timer
            home.openSkipDaySheet()
            runCurrent()
            home.confirmSkipDay()
            runCurrent()
            val undo2 = requireNotNull(home.uiState.value.undoBanner)
            assertTrue(undo2.key > undo1.key)
            assertEquals("День Б пропущен в этой неделе", undo2.message)

            // 2000ms after Action 2 (4000ms after Action 1) -> still active because timer restarted
            advanceTimeBy(2_000L)
            runCurrent()
            assertEquals(undo2.key, home.uiState.value.undoBanner?.key)

            // Remaining 1000ms -> auto-dismisses cleanly
            advanceTimeBy(1_000L)
            runCurrent()
            assertNull(home.uiState.value.undoBanner)

            // End week early after skipping -> Undo reverts only to the pre-end-early snapshot (Day A & B still skipped)
            home.openLockedWeekSheet()
            runCurrent()
            home.openConfirmEndWeekEarly()
            runCurrent()
            home.confirmEndWeekEarly()
            runCurrent()
            val undo3 = requireNotNull(home.uiState.value.undoBanner)
            assertTrue(undo3.key > undo2.key)
            assertEquals("Тяжёлая неделя завершена досрочно", undo3.message)

            // Explicit dismiss clears Undo
            home.dismissUndo()
            runCurrent()
            assertNull(home.uiState.value.undoBanner)

            // Skip Day A on new pass, then switch Home program -> clears Undo permanently (even if switching back)
            home.openSkipDaySheet()
            runCurrent()
            home.confirmSkipDay()
            runCurrent()
            assertNotNull(home.uiState.value.undoBanner)

            programs.selectProgram(program2.id)
            runCurrent()
            assertNull(home.uiState.value.undoBanner)
            programs.selectProgram(program1.id)
            runCurrent()
            assertNull(home.uiState.value.undoBanner)

            // Skip Day B, then start a workout -> clears Undo; normal finish & rollover never show Undo
            home.openSkipDaySheet()
            runCurrent()
            home.confirmSkipDay()
            runCurrent()
            assertNotNull(home.uiState.value.undoBanner)

            home.startWorkout()
            runCurrent()
            assertNull(home.uiState.value.undoBanner)
            val event = home.uiState.value.pendingEvent as HomeEvent.OpenWorkout
            home.consumeEvent(event)
            finishSession(workouts, event.id)
            runCurrent()

            // Pass rolled over silently after finishing last TODO day (Day C) -> no Undo snackbar!
            assertEquals(0, home.uiState.value.trainingWeek?.resolvedCount)
            assertEquals(TrainingWeekVariant.HEAVY, home.uiState.value.trainingWeek?.proposedVariant)
            assertNull(home.uiState.value.undoBanner)
            assertEquals(3_000L, UNDO_SNACKBAR_DURATION_MS)
        }
    }

    private suspend fun completeDay(workouts: FakeWorkoutsRepository, dayId: Long) {
        val sessionId = requireNotNull(workouts.startWorkout(dayId))
        finishSession(workouts, sessionId)
    }

    private suspend fun finishSession(workouts: FakeWorkoutsRepository, sessionId: Long) {
        val session = requireNotNull(workouts.observeWorkout(sessionId).first())
        val firstExercise = session.exercises.first()
        val result = when (firstExercise.type) {
            ExerciseType.WEIGHT_AND_REPS -> SetResult.WeightAndReps(60.0, 8)
            ExerciseType.REPS -> SetResult.Reps(10)
            ExerciseType.DURATION -> SetResult.Duration(40)
            ExerciseType.DISTANCE -> SetResult.Distance(500.0)
        }
        assertTrue(workouts.logSet(sessionId, firstExercise, LoggedSet(1, result)))
        assertTrue(workouts.finishWorkout(sessionId))
    }

    private fun day(id: Long, name: String, vararg exercises: TrainingExercise) =
        TrainingDay(id = id, name = name, exercises = exercises.toList())

    private fun exercise(
        id: Long,
        name: String,
        sets: Int?,
        goal: ExerciseGoal?,
        type: ExerciseType = ExerciseType.WEIGHT_AND_REPS,
        lightManualOverride: Boolean = false,
        lightRecommendedSets: Int? = null,
        lightGoal: ExerciseGoal? = null,
    ) = TrainingExercise(
        id = id,
        name = name,
        recommendedSets = sets,
        goal = goal,
        type = type,
        lightManualOverride = lightManualOverride,
        lightRecommendedSets = lightRecommendedSets,
        lightGoal = lightGoal,
    )

    private suspend fun <T : ViewModel> TestScope.withViewModel(
        create: () -> T,
        verify: suspend (T) -> Unit,
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val viewModel = create()
            try {
                verify(viewModel)
            } finally {
                viewModel.viewModelScope.cancel()
                runCurrent()
            }
        } finally {
            Dispatchers.resetMain()
        }
    }
}
