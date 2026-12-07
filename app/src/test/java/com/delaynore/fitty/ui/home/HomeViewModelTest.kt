package com.delaynore.fitty.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.programs.FakeProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.NoopWorkoutTimerStore
import com.delaynore.fitty.domain.SavedRestTimer
import com.delaynore.fitty.domain.SavedSessionState
import com.delaynore.fitty.domain.SavedSetTimer
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.TrainingWeekDayStatus
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.domain.WorkoutTimerStore
import com.delaynore.fitty.domain.WorkoutTimersSnapshot
import com.delaynore.fitty.ui.workout.ActiveWorkoutState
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
            assertTrue(home.uiState.value.isActiveWorkoutInCurrentProgram)
            home.openLockedWeekSheet()
            runCurrent()
            val sameProgramLocked = home.uiState.value.sheet as? HomeSheet.LockedWeek
            assertNotNull(sameProgramLocked)
            assertEquals(0, sameProgramLocked!!.resolvedCount)
            assertTrue(sameProgramLocked.hasActiveWorkout)
            assertTrue(sameProgramLocked.isActiveWorkoutInCurrentProgram)
            home.dismissSheet()
            runCurrent()
            val event = home.uiState.value.pendingEvent as HomeEvent.OpenWorkout
            val session = requireNotNull(workouts.observeWorkout(event.id).first())
            assertEquals(WeekVariant.LIGHT, session.summary.weekVariant)
            assertEquals(ExerciseGoal.Repetitions(6, 8), session.exercises[0].goal)
            assertEquals(2, session.exercises[1].recommendedSets)
            assertEquals(ExerciseGoal.Duration(40), session.exercises[1].goal)

            // Cancelling the 0/N workout unlocks the week again and keeps LIGHT selected
            home.openCancelWorkoutSheet()
            runCurrent()
            assertTrue(home.uiState.value.sheet is HomeSheet.CancelWorkout)
            home.confirmCancelWorkout()
            runCurrent()
            assertNull(home.uiState.value.sheet)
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
    fun singleSlotUndoReplacesAndRestartsTimerClearsOnExpiryProgramSwitchOrWorkoutAndIgnoresNormalFinish() = runTest {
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

            // Auto-expiry clears Undo
            advanceTimeBy(UNDO_SNACKBAR_DURATION_MS)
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

    @Test
    fun heroCardTracksProgressPluralizedSetsLiveActiveDayWithReplacementsAndReadOnlyOtherDay() = runTest {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val program = TrainingProgram(
            id = 1,
            name = "Силовая",
            alternatingWeeks = true,
            days = listOf(
                day(
                    10,
                    "День А",
                    exercise(101, "Жим штанги лёжа", 2, ExerciseGoal.Repetitions(8)),
                    exercise(102, "Тяга в наклоне", 3, ExerciseGoal.Repetitions(10)),
                    exercise(103, "Приседания", null, ExerciseGoal.Repetitions(8)),
                ),
                day(
                    20,
                    "День Б",
                    exercise(201, "Становая тяга", 3, ExerciseGoal.Repetitions(5)),
                ),
            ),
        )
        programs.saveProgram(program)
        val activeWorkout = ActiveWorkoutState(
            workouts = workouts,
            bootCount = 1,
            timerClock = { 10_000L },
            setTimerSignals = NoTimerSignals,
            scope = backgroundScope,
            timerStore = NoopWorkoutTimerStore,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
        )

        withViewModel({ HomeViewModel(programs, workouts, activeWorkout) }) { home ->
            backgroundScope.launch { home.uiState.collect() }
            runCurrent()

            val sessionId = requireNotNull(workouts.startWorkout(10L))
            runCurrent()

            // Initial active state: 0 подходов, exercise 1/3 current, viewing active day
            val initialHero = requireNotNull(home.uiState.value.activeWorkoutHero)
            assertEquals("День А", initialHero.dayName)
            assertEquals(WeekVariant.HEAVY, initialHero.weekVariant)
            assertNull(initialHero.crossProgramName)
            assertEquals(0, initialHero.currentExerciseIndex)
            assertEquals(3, initialHero.exerciseCount)
            assertEquals("Жим штанги лёжа", initialHero.currentExerciseName)
            assertEquals(0, initialHero.totalLoggedSets)
            assertEquals("0 подходов", initialHero.formattedSetCount)
            assertEquals(
                listOf(HeroProgressSegment.CURRENT, HeroProgressSegment.UPCOMING, HeroProgressSegment.UPCOMING),
                initialHero.segments,
            )
            assertNull(initialHero.timerAt(10_000L))
            assertEquals(10L, home.uiState.value.runningDayId)
            assertTrue(home.uiState.value.isViewingActiveWorkoutDay)
            assertEquals(
                HomeExerciseLiveBadge.Current("0/2 · сейчас"),
                home.uiState.value.selectedDayExercises[0].liveBadge,
            )

            // Log 2/2 sets on ex 0 (done), move to ex 1 and log 1/3 set, replace ex 2 temporarily
            val session = requireNotNull(workouts.observeWorkout(sessionId).first())
            workouts.logSet(sessionId, session.exercises[0], LoggedSet(1, SetResult.WeightAndReps(60.0, 8)))
            runCurrent()
            assertEquals("1 подход", home.uiState.value.activeWorkoutHero?.formattedSetCount)

            workouts.logSet(sessionId, session.exercises[0], LoggedSet(2, SetResult.WeightAndReps(60.0, 8)))
            activeWorkout.selectExercise(1)
            workouts.logSet(sessionId, session.exercises[1], LoggedSet(1, SetResult.WeightAndReps(50.0, 10)))
            workouts.replaceExercise(
                sessionId,
                session.exercises[2].id,
                CatalogExercise("front-squat", "Фронтальные приседания", ExerciseType.WEIGHT_AND_REPS),
            )
            runCurrent()

            val updatedHero = requireNotNull(home.uiState.value.activeWorkoutHero)
            assertEquals(1, updatedHero.currentExerciseIndex)
            assertEquals("Тяга в наклоне", updatedHero.currentExerciseName)
            assertEquals(3, updatedHero.totalLoggedSets)
            assertEquals("3 подхода", updatedHero.formattedSetCount)
            assertEquals(
                listOf(HeroProgressSegment.DONE, HeroProgressSegment.CURRENT, HeroProgressSegment.UPCOMING),
                updatedHero.segments,
            )

            // Active day preview reflects live exercises including temporary replacement and badges
            val activePreview = home.uiState.value.selectedDayExercises
            assertEquals(listOf("Жим штанги лёжа", "Тяга в наклоне", "Фронтальные приседания"), activePreview.map { it.name })
            assertEquals(HomeExerciseLiveBadge.Done("2/2 ✓"), activePreview[0].liveBadge)
            assertEquals(HomeExerciseLiveBadge.Current("1/3 · сейчас"), activePreview[1].liveBadge)
            assertNull(activePreview[2].liveBadge)
            assertEquals("8 повт.", activePreview[2].formattedTarget)

            // Unplanned exercise (plan == null) formats without "/plan"
            activeWorkout.selectExercise(2)
            runCurrent()
            assertEquals(
                HomeExerciseLiveBadge.Current("0 · сейчас"),
                home.uiState.value.selectedDayExercises[2].liveBadge,
            )
            val replacedEx = requireNotNull(workouts.observeWorkout(sessionId).first()).exercises[2]
            workouts.logSet(sessionId, replacedEx, LoggedSet(1, SetResult.WeightAndReps(40.0, 8)))
            workouts.logSet(sessionId, replacedEx, LoggedSet(2, SetResult.WeightAndReps(40.0, 8)))
            runCurrent()
            assertEquals("5 подходов", home.uiState.value.activeWorkoutHero?.formattedSetCount)
            assertEquals(
                HomeExerciseLiveBadge.Done("2 ✓"),
                home.uiState.value.selectedDayExercises[2].liveBadge,
            )

            // Browsing Day B switches to read-only template preview
            home.selectDay(20L)
            runCurrent()
            assertFalse(home.uiState.value.isViewingActiveWorkoutDay)
            assertEquals(listOf("Становая тяга"), home.uiState.value.selectedDayExercises.map { it.name })
            assertTrue(home.uiState.value.selectedDayExercises.all { it.liveBadge == null })
        }
    }

    @Test
    fun coldStartHydratesActiveExerciseIndexAndTimersWithPriorityAndOvertime() = runTest {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        programs.saveProgram(
            TrainingProgram(
                id = 1,
                name = "Кор",
                alternatingWeeks = false,
                days = listOf(
                    day(
                        10,
                        "День А",
                        exercise(101, "Жим штанги лёжа", 3, ExerciseGoal.Repetitions(8)),
                        exercise(102, "Планка на предплечьях", 3, ExerciseGoal.Duration(40), type = ExerciseType.DURATION),
                    ),
                ),
            ),
        )
        val sessionId = requireNotNull(workouts.startWorkout(10L))
        val session = requireNotNull(workouts.observeWorkout(sessionId).first())
        val plank = session.exercises[1]

        // Simulate process death: timer store has persisted activeExerciseIndex=1 + running set timer + rest timer
        var nowMillis = 25_000L
        val timerStore = InMemoryTimerStore(
            WorkoutTimersSnapshot(
                restTimer = SavedRestTimer(
                    workoutId = sessionId,
                    deadlineMillis = 100_000L,
                    bootCount = 1,
                    totalDurationMillis = 90_000L,
                ),
                setTimer = SavedSetTimer(
                    token = "tok-1",
                    workoutId = sessionId,
                    exerciseId = plank.id,
                    catalogExerciseId = plank.catalogExerciseId,
                    position = 1,
                    startedAtMillis = 10_000L,
                    goalAtMillis = 50_000L,
                    stoppedAtMillis = null,
                    bootCount = 1,
                ),
                sessionState = SavedSessionState(
                    workoutId = sessionId,
                    activeExerciseIndex = 1,
                ),
            ),
        )
        // Fresh ActiveWorkoutState after cold launch: open() has NOT been called manually!
        val coldActiveWorkout = ActiveWorkoutState(
            workouts = workouts,
            bootCount = 1,
            timerClock = { nowMillis },
            setTimerSignals = NoTimerSignals,
            scope = backgroundScope,
            timerStore = timerStore,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
        )

        withViewModel({ HomeViewModel(programs, workouts, coldActiveWorkout) }) { home ->
            backgroundScope.launch { home.uiState.collect() }
            runCurrent()

            val hero = requireNotNull(home.uiState.value.activeWorkoutHero)
            assertEquals(1, hero.currentExerciseIndex)
            assertEquals("Планка на предплечьях", hero.currentExerciseName)

            // Exercise timer takes priority over rest timer
            val beforeGoal = requireNotNull(hero.timerAt(25_000L))
            assertEquals(HeroTimerKind.EXERCISE, beforeGoal.kind)
            assertEquals("Планка на пре…", beforeGoal.label)
            assertEquals("0:25", beforeGoal.displayText)
            assertFalse(beforeGoal.isOvertime)

            // Overtime shows "ЦЕЛЬ ✓" and "+m:ss"
            val overtime = requireNotNull(hero.timerAt(57_000L))
            assertEquals(HeroTimerKind.EXERCISE, overtime.kind)
            assertEquals("ЦЕЛЬ ✓", overtime.label)
            assertEquals("+0:07", overtime.displayText)
            assertTrue(overtime.isOvertime)

            // When exercise timer stops, rest timer takes over
            nowMillis = 55_000L
            coldActiveWorkout.stopSetTimer("tok-1")
            runCurrent()
            val afterStopHero = requireNotNull(home.uiState.value.activeWorkoutHero)
            val restTimer = requireNotNull(afterStopHero.timerAt(55_000L))
            assertEquals(HeroTimerKind.REST, restTimer.kind)
            assertEquals("ОТДЫХ", restTimer.label)
            // Rest auto-started at 55_000 with default 120s -> 2:00
            assertEquals("2:00", restTimer.displayText)

            // When rest timer expires, tile is omitted (null)
            nowMillis = 200_000L
            assertNull(afterStopHero.timerAt(200_000L))
            home.expireRestTimer(requireNotNull(afterStopHero.restDeadlineMillis))
            runCurrent()
            val afterExpireHero = requireNotNull(home.uiState.value.activeWorkoutHero)
            assertNull(afterExpireHero.timerAt(200_000L))
            assertNull(afterExpireHero.setTimer)
            assertNull(afterExpireHero.restDeadlineMillis)
        }
    }

    @Test
    fun crossProgramBadgeAppearsWhenHomeShowsDifferentProgramIncludingRegularSessions() = runTest {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val programA = TrainingProgram(
            id = 1,
            name = "Базовая силовая",
            alternatingWeeks = false,
            days = listOf(day(10, "День А", exercise(101, "Жим", 3, ExerciseGoal.Repetitions(8)))),
        )
        val programB = TrainingProgram(
            id = 2,
            name = "Верх / Низ",
            alternatingWeeks = true,
            days = listOf(day(20, "Верх", exercise(201, "Подтягивания", 3, ExerciseGoal.Repetitions(10), ExerciseType.REPS))),
        )
        programs.saveProgram(programA)
        programs.saveProgram(programB)
        programs.selectProgram(programA.id)

        withViewModel({ HomeViewModel(programs, workouts) {} }) { home ->
            backgroundScope.launch { home.uiState.collect() }
            runCurrent()

            workouts.startWorkout(10L)
            runCurrent()
            assertNull(home.uiState.value.activeWorkoutHero?.crossProgramName)
            assertEquals(WeekVariant.REGULAR, home.uiState.value.activeWorkoutHero?.weekVariant)
            assertTrue(home.uiState.value.isActiveWorkoutInCurrentProgram)
            assertTrue(home.uiState.value.isViewingActiveWorkoutDay)

            // Switch Home to Program B -> cross-program badge appears even for REGULAR workout, week locked
            programs.selectProgram(programB.id)
            runCurrent()
            val hero = requireNotNull(home.uiState.value.activeWorkoutHero)
            assertEquals("Базовая силовая", hero.crossProgramName)
            assertEquals(WeekVariant.REGULAR, hero.weekVariant)
            assertFalse(home.uiState.value.isActiveWorkoutInCurrentProgram)
            assertFalse(home.uiState.value.isViewingActiveWorkoutDay)
            assertNull(home.uiState.value.runningDayId)
            assertTrue(requireNotNull(home.uiState.value.trainingWeek).isLocked)

            // Locked week sheet on another 0/N alternating program distinguishes cross-program active workout
            home.openLockedWeekSheet()
            runCurrent()
            val crossProgramLocked = home.uiState.value.sheet as? HomeSheet.LockedWeek
            assertNotNull(crossProgramLocked)
            assertEquals(0, crossProgramLocked!!.resolvedCount)
            assertTrue(crossProgramLocked.hasActiveWorkout)
            assertFalse(crossProgramLocked.isActiveWorkoutInCurrentProgram)
        }
    }

    @Test
    fun cancelWorkoutSheetReflectsRunningTimerClearsSessionAndTimersAndPreservesPass() = runTest {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val program = TrainingProgram(
            id = 1,
            name = "Фулбоди",
            alternatingWeeks = true,
            days = listOf(
                day(10, "День А", exercise(101, "Жим", 3, ExerciseGoal.Repetitions(8))),
                day(20, "День Б", exercise(201, "Планка", 3, ExerciseGoal.Duration(40), type = ExerciseType.DURATION)),
            ),
        )
        programs.saveProgram(program)
        completeDay(workouts, 10L) // Pass is now 1/2 (Day A COMPLETED, Day B TODO)

        val nowMillis = 10_000L
        val timerStore = InMemoryTimerStore()
        var cancelledId: Long? = null
        val activeWorkout = ActiveWorkoutState(
            workouts = workouts,
            bootCount = 1,
            timerClock = { nowMillis },
            setTimerSignals = NoTimerSignals,
            scope = backgroundScope,
            timerStore = timerStore,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
        )

        withViewModel({
            HomeViewModel(
                programs = programs,
                workouts = workouts,
                onWorkoutCancelled = { id ->
                    cancelledId = id
                    activeWorkout.clear(id)
                },
                activeWorkout = activeWorkout,
            )
        }) { home ->
            backgroundScope.launch { home.uiState.collect() }
            runCurrent()

            val sessionId = requireNotNull(workouts.startWorkout(20L))
            runCurrent()
            val plank = requireNotNull(workouts.observeWorkout(sessionId).first()).exercises.single()

            // Open cancel sheet with no timer running
            home.openCancelWorkoutSheet()
            runCurrent()
            val noTimerSheet = home.uiState.value.sheet as HomeSheet.CancelWorkout
            assertEquals(sessionId, noTimerSheet.workoutId)
            assertEquals("День Б", noTimerSheet.dayName)
            assertEquals(WeekVariant.HEAVY, noTimerSheet.weekVariant)
            assertEquals(0, noTimerSheet.loggedSetCount)
            assertNull(noTimerSheet.runningTimerKind)

            // Start rest timer -> sheet reflects REST timer
            activeWorkout.startRestTimer()
            runCurrent()
            assertEquals(HeroTimerKind.REST, (home.uiState.value.sheet as HomeSheet.CancelWorkout).runningTimerKind)

            // Start exercise timer -> sheet reflects EXERCISE timer
            activeWorkout.startSetTimer(sessionId, plank.id, 1)
            runCurrent()
            assertEquals(HeroTimerKind.EXERCISE, (home.uiState.value.sheet as HomeSheet.CancelWorkout).runningTimerKind)

            // Dismissing keeps workout running
            home.dismissSheet()
            runCurrent()
            assertNull(home.uiState.value.sheet)
            assertNotNull(home.uiState.value.inProgressWorkout)

            // Confirm cancel -> deletes workout, clears timers, preserves 1/2 pass (Day B still TODO)
            home.openCancelWorkoutSheet()
            runCurrent()
            home.confirmCancelWorkout()
            runCurrent()

            assertNull(home.uiState.value.inProgressWorkout)
            assertNull(home.uiState.value.activeWorkoutHero)
            assertNull(home.uiState.value.sheet)
            assertEquals(sessionId, cancelledId)
            assertNull(timerStore.read().setTimer)
            assertNull(timerStore.read().restTimer)
            assertNull(timerStore.read().sessionState)
            val passAfter = requireNotNull(home.uiState.value.trainingWeek)
            assertEquals(1, passAfter.resolvedCount)
            assertEquals(TrainingWeekDayStatus.COMPLETED, passAfter.statusOf(10L))
            assertEquals(TrainingWeekDayStatus.TODO, passAfter.statusOf(20L))
        }
    }

    @Test
    fun readinessCheckInObservesPreferenceRecalculatesTargetsAcrossWeeksAndPassesModeOnStart() = runTest {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val preferences = InMemoryWorkoutPreferencesStore(WorkoutPreferences(readinessCheckInEnabled = true))
        val program = TrainingProgram(
            id = 1,
            name = "Верх / Низ",
            alternatingWeeks = true,
            lightWeekRule = LightWeekRule.EASIER_SETS,
            days = listOf(
                day(
                    10,
                    "Верх",
                    exercise(101, "Жим штанги лёжа", 4, ExerciseGoal.Repetitions(8, 12)),
                    exercise(
                        102,
                        "Планка",
                        3,
                        ExerciseGoal.Duration(60),
                        type = ExerciseType.DURATION,
                        progressionEnabled = false,
                    ),
                    exercise(
                        103,
                        "Бег",
                        2,
                        ExerciseGoal.Distance(1000.0),
                        type = ExerciseType.DISTANCE,
                        progressionEnabled = false,
                    ),
                    exercise(104, "Тяжёлый сингл", 4, ExerciseGoal.Repetitions(3)),
                ),
            ),
        )
        programs.saveProgram(program)

        withViewModel({
            HomeViewModel(
                programs = programs,
                workouts = workouts,
                preferencesStore = preferences,
            )
        }) { home ->
            backgroundScope.launch { home.uiState.collect() }
            runCurrent()

            // Enabled by default with program selected and no active workout
            assertTrue(home.uiState.value.readinessCheckInEnabled)
            assertTrue(home.uiState.value.showReadinessCheckIn)
            assertEquals(ReadinessAnswer.NONE, home.uiState.value.readinessAnswer)
            assertNull(home.uiState.value.selectedLighteningMode)
            assertEquals(
                listOf("4 × 8–12", "3 × 60 с", "2 × 1000 м", "4 × 3"),
                home.uiState.value.selectedDayExercises.map { it.formattedTarget },
            )
            assertTrue(home.uiState.value.selectedDayExercises.none { it.isLightenedTarget })

            // Selecting Fatigued defaults to FEWER_SETS and recalculates ALL exercises (including progressionEnabled=false)
            home.selectReadinessFatigued()
            runCurrent()
            assertEquals(ReadinessAnswer.FATIGUED, home.uiState.value.readinessAnswer)
            assertEquals(SessionLighteningMode.FEWER_SETS, home.uiState.value.selectedLighteningMode)
            assertEquals(
                listOf("3 × 8–12", "2 × 60 с", "1 × 1000 м", "3 × 3"),
                home.uiState.value.selectedDayExercises.map { it.formattedTarget },
            )
            assertTrue(home.uiState.value.selectedDayExercises.all { it.isLightenedTarget })

            // Switching to EASIER_SETS recalculates over heavy targets including progressionEnabled=false & short-range hint
            home.selectLighteningMode(SessionLighteningMode.EASIER_SETS)
            runCurrent()
            assertEquals(SessionLighteningMode.EASIER_SETS, home.uiState.value.selectedLighteningMode)
            assertEquals(
                listOf("4 × 6–10", "3 × 50 с", "2 × 800 м", "4 × 3 · легче вес"),
                home.uiState.value.selectedDayExercises.map { it.formattedTarget },
            )

            // Switching to planned LIGHT week stacks EASIER_SETS on top of planned light targets
            home.selectWeekVariant(TrainingWeekVariant.LIGHT)
            runCurrent()
            // Planned light targets: Bench 4×6-10 (prog=true), Plank 3×60s (prog=false), Run 2×1000m (prog=false), Single 4×3 (short)
            // One-off EASIER_SETS on top: Bench 4×4-8, Plank 3×50s, Run 2×800m, Single 4×3 · легче вес
            assertEquals(
                listOf("4 × 4–8", "3 × 50 с", "2 × 800 м", "4 × 3 · легче вес"),
                home.uiState.value.selectedDayExercises.map { it.formattedTarget },
            )

            // Selecting Recovered resets lightening and restores planned light preview
            home.selectReadinessRecovered()
            runCurrent()
            assertEquals(ReadinessAnswer.RECOVERED, home.uiState.value.readinessAnswer)
            assertNull(home.uiState.value.selectedLighteningMode)
            assertEquals(
                listOf("4 × 6–10", "3 × 60 с", "2 × 1000 м", "4 × 3"),
                home.uiState.value.selectedDayExercises.map { it.formattedTarget },
            )
            assertTrue(home.uiState.value.selectedDayExercises.none { it.isLightenedTarget })
            assertTrue(home.uiState.value.selectedDayExercises.all { it.isLightTarget })

            // Selecting Fatigued again defaults to FEWER_SETS, reset returns to NONE
            home.selectReadinessFatigued()
            runCurrent()
            assertEquals(SessionLighteningMode.FEWER_SETS, home.uiState.value.selectedLighteningMode)
            home.resetReadinessCheckIn()
            runCurrent()
            assertEquals(ReadinessAnswer.NONE, home.uiState.value.readinessAnswer)
            assertNull(home.uiState.value.selectedLighteningMode)

            // Disabling readiness check-in in Settings hides card and clears any selected mode
            home.selectReadinessFatigued()
            runCurrent()
            preferences.update { it.copy(readinessCheckInEnabled = false) }
            runCurrent()
            assertFalse(home.uiState.value.readinessCheckInEnabled)
            assertFalse(home.uiState.value.showReadinessCheckIn)
            assertEquals(ReadinessAnswer.NONE, home.uiState.value.readinessAnswer)
            assertNull(home.uiState.value.selectedLighteningMode)

            // Re-enable, choose EASIER_SETS, and start workout -> session gets activeLighteningMode and local readiness resets
            preferences.update { it.copy(readinessCheckInEnabled = true) }
            runCurrent()
            home.selectReadinessFatigued()
            home.selectLighteningMode(SessionLighteningMode.EASIER_SETS)
            runCurrent()
            home.startWorkout()
            runCurrent()

            val startedId = (home.uiState.value.pendingEvent as HomeEvent.OpenWorkout).id
            val session = requireNotNull(workouts.observeWorkout(startedId).first())
            assertEquals(WeekVariant.LIGHT, session.summary.weekVariant)
            assertEquals(SessionLighteningMode.EASIER_SETS, session.summary.activeLighteningMode)
            assertFalse(session.summary.isLightened)
            assertFalse(home.uiState.value.showReadinessCheckIn)
            assertEquals(ReadinessAnswer.NONE, home.uiState.value.readinessAnswer)
            assertNull(home.uiState.value.selectedLighteningMode)
        }
    }

    @Test
    fun untouchedOrRecoveredReadinessStartsNormalSessionWithNullLighteningMode() = runTest {
        val programs = FakeProgramsRepository()
        val workouts = FakeWorkoutsRepository(programs = programs)
        val preferences = InMemoryWorkoutPreferencesStore(WorkoutPreferences(readinessCheckInEnabled = true))
        programs.saveProgram(
            TrainingProgram(
                id = 1,
                name = "Базовая",
                alternatingWeeks = false,
                days = listOf(day(10, "День А", exercise(101, "Жим", 4, ExerciseGoal.Repetitions(8)))),
            ),
        )

        withViewModel({
            HomeViewModel(programs = programs, workouts = workouts, preferencesStore = preferences)
        }) { home ->
            backgroundScope.launch { home.uiState.collect() }
            runCurrent()

            // Untouched -> starts normal session in 0 extra taps
            home.startWorkout()
            runCurrent()
            val firstId = (home.uiState.value.pendingEvent as HomeEvent.OpenWorkout).id
            home.consumeEvent(HomeEvent.OpenWorkout(firstId))
            val firstSession = requireNotNull(workouts.observeWorkout(firstId).first())
            assertNull(firstSession.summary.activeLighteningMode)
            assertFalse(firstSession.summary.isLightened)

            // Cancel, pick Fatigued then Recovered -> starts normal session
            workouts.cancelWorkout(firstId)
            runCurrent()
            home.selectReadinessFatigued()
            home.selectReadinessRecovered()
            runCurrent()
            home.startWorkout()
            runCurrent()
            val secondId = (home.uiState.value.pendingEvent as HomeEvent.OpenWorkout).id
            val secondSession = requireNotNull(workouts.observeWorkout(secondId).first())
            assertNull(secondSession.summary.activeLighteningMode)
            assertFalse(secondSession.summary.isLightened)
        }
    }

    @Test
    fun activeLightenedHeroAndCancelSheetTrackEffectiveFewerSetsProgressAndStickyLightenedState() = runTest {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val program = TrainingProgram(
            id = 1,
            name = "Силовая",
            alternatingWeeks = true,
            days = listOf(
                day(
                    10,
                    "День А",
                    exercise(101, "Жим штанги лёжа", 3, ExerciseGoal.Repetitions(8)),
                    exercise(102, "Тяга в наклоне", 4, ExerciseGoal.Repetitions(10)),
                    exercise(103, "Подтягивания", 1, ExerciseGoal.Repetitions(8), type = ExerciseType.REPS),
                ),
            ),
        )
        programs.saveProgram(program)
        val activeWorkout = ActiveWorkoutState(
            workouts = workouts,
            bootCount = 1,
            timerClock = { 10_000L },
            setTimerSignals = NoTimerSignals,
            scope = backgroundScope,
            timerStore = NoopWorkoutTimerStore,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
        )

        withViewModel({ HomeViewModel(programs, workouts, activeWorkout) }) { home ->
            backgroundScope.launch { home.uiState.collect() }
            runCurrent()

            // Start lightened FEWER_SETS workout -> 0 sets logged yet, but activeLighteningMode != null marks hero & cancel sheet lightened
            val sessionId = requireNotNull(
                workouts.startWorkout(dayId = 10L, activeLighteningMode = SessionLighteningMode.FEWER_SETS),
            )
            runCurrent()

            val initialHero = requireNotNull(home.uiState.value.activeWorkoutHero)
            assertEquals(WeekVariant.HEAVY, initialHero.weekVariant)
            assertTrue(initialHero.isLightened)
            assertEquals(
                listOf(HeroProgressSegment.CURRENT, HeroProgressSegment.UPCOMING, HeroProgressSegment.UPCOMING),
                initialHero.segments,
            )
            // Live active-day preview uses FEWER_SETS targets (3->2, 4->3, 1->1 · по ощущениям)
            val initialPreview = home.uiState.value.selectedDayExercises
            assertEquals(HomeExerciseLiveBadge.Current("0/2 · сейчас"), initialPreview[0].liveBadge)
            assertEquals("3 × 10", initialPreview[1].formattedTarget)
            assertTrue(initialPreview[1].isLightenedTarget)
            assertEquals("1 × 8 · по ощущениям", initialPreview[2].formattedTarget)
            assertTrue(initialPreview[2].isLightenedTarget)

            // Log 2 sets on ex 0 (planned 3, effective 2 under FEWER_SETS) -> DONE immediately!
            val session = requireNotNull(workouts.observeWorkout(sessionId).first())
            workouts.logSet(sessionId, session.exercises[0], LoggedSet(1, SetResult.WeightAndReps(60.0, 8)))
            workouts.logSet(sessionId, session.exercises[0], LoggedSet(2, SetResult.WeightAndReps(60.0, 8)))
            activeWorkout.selectExercise(1)
            workouts.logSet(sessionId, session.exercises[1], LoggedSet(1, SetResult.WeightAndReps(50.0, 10)))
            runCurrent()

            val progressedHero = requireNotNull(home.uiState.value.activeWorkoutHero)
            assertTrue(progressedHero.isLightened)
            assertEquals(
                listOf(HeroProgressSegment.DONE, HeroProgressSegment.CURRENT, HeroProgressSegment.UPCOMING),
                progressedHero.segments,
            )
            val progressedPreview = home.uiState.value.selectedDayExercises
            assertEquals(HomeExerciseLiveBadge.Done("2/2 ✓"), progressedPreview[0].liveBadge)
            assertEquals(HomeExerciseLiveBadge.Current("1/3 · сейчас"), progressedPreview[1].liveBadge)

            // Cancel sheet carries isLightened = true alongside WeekVariant.HEAVY
            home.openCancelWorkoutSheet()
            runCurrent()
            val cancelSheet = home.uiState.value.sheet as HomeSheet.CancelWorkout
            assertEquals(WeekVariant.HEAVY, cancelSheet.weekVariant)
            assertTrue(cancelSheet.isLightened)
            home.dismissSheet()
            runCurrent()

            // Turning activeLighteningMode OFF mid-workout after logging sets keeps sticky isLightened = true on hero & cancel sheet,
            // while remaining exercise targets revert to normal planned sets (3, 4, 1)
            workouts.setSessionLighteningMode(sessionId, null)
            runCurrent()

            val stickyHero = requireNotNull(home.uiState.value.activeWorkoutHero)
            assertTrue(stickyHero.isLightened)
            // Ex 0 has 2/3 sets under normal plan -> no longer DONE, ex 1 is CURRENT
            assertEquals(
                listOf(HeroProgressSegment.UPCOMING, HeroProgressSegment.CURRENT, HeroProgressSegment.UPCOMING),
                stickyHero.segments,
            )
            val revertedPreview = home.uiState.value.selectedDayExercises
            assertEquals(HomeExerciseLiveBadge.Current("1/4 · сейчас"), revertedPreview[1].liveBadge)
            assertEquals("1 × 8", revertedPreview[2].formattedTarget)
            assertFalse(revertedPreview[2].isLightenedTarget)

            home.openCancelWorkoutSheet()
            runCurrent()
            assertTrue((home.uiState.value.sheet as HomeSheet.CancelWorkout).isLightened)
        }
    }

    @Test
    fun activeEasierSetsSessionListUsesFirstSetSuggestionsForUnsetGoals() = runTest {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)
        val program = TrainingProgram(
            id = 1,
            name = "Силовая",
            alternatingWeeks = false,
            days = listOf(
                day(
                    10,
                    "День А",
                    exercise(101, "Жим штанги лёжа", 3, ExerciseGoal.Repetitions(8, 12)),
                    exercise(102, "Тяга гантели", 3, null, type = ExerciseType.WEIGHT_AND_REPS),
                    exercise(103, "Отжимания на брусьях", 3, null, type = ExerciseType.REPS),
                ),
            ),
        )
        programs.saveProgram(program)

        // Seed normal history for exercise 102 ("Тяга гантели": 10 reps) while leaving 103 without history
        val pastSessionId = requireNotNull(workouts.startWorkout(10L))
        val pastSession = requireNotNull(workouts.observeWorkout(pastSessionId).first())
        assertTrue(workouts.logSet(pastSessionId, pastSession.exercises[1], LoggedSet(1, SetResult.WeightAndReps(24.0, 10))))
        assertTrue(workouts.finishWorkout(pastSessionId))

        val activeWorkout = ActiveWorkoutState(
            workouts = workouts,
            bootCount = 1,
            timerClock = { 10_000L },
            setTimerSignals = NoTimerSignals,
            scope = backgroundScope,
            timerStore = NoopWorkoutTimerStore,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
        )

        withViewModel({ HomeViewModel(programs, workouts, activeWorkout) }) { home ->
            backgroundScope.launch { home.uiState.collect() }
            runCurrent()

            workouts.startWorkout(dayId = 10L, activeLighteningMode = SessionLighteningMode.EASIER_SETS)
            runCurrent()

            val preview = home.uiState.value.selectedDayExercises
            assertEquals("3 × 6–10", preview[0].formattedTarget)
            assertEquals(ExerciseGoal.Repetitions(8), preview[1].goal)
            assertEquals("3 × 8", preview[1].formattedTarget)
            assertNull(preview[2].goal)
            assertEquals("3 подх. · по ощущениям", preview[2].formattedTarget)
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
        progressionEnabled: Boolean = true,
        lightManualOverride: Boolean = false,
        lightRecommendedSets: Int? = null,
        lightGoal: ExerciseGoal? = null,
    ) = TrainingExercise(
        id = id,
        name = name,
        recommendedSets = sets,
        goal = goal,
        type = type,
        progressionEnabled = progressionEnabled,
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

    private class InMemoryTimerStore(
        private var snapshot: WorkoutTimersSnapshot = WorkoutTimersSnapshot(),
    ) : WorkoutTimerStore {
        override fun read(): WorkoutTimersSnapshot = snapshot
        override fun save(snapshot: WorkoutTimersSnapshot) {
            this.snapshot = snapshot
        }
    }

    private object NoTimerSignals : SetTimerSignalScheduler {
        override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
        override fun cancel(token: String) = Unit
        override fun cancelWorkout(workoutId: Long) = Unit
    }
}
