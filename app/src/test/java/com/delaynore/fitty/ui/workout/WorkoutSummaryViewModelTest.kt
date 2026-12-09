package com.delaynore.fitty.ui.workout

import androidx.lifecycle.ViewModelStore
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.SummaryPill
import com.delaynore.fitty.domain.SummaryPillKind
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WeekVariant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutSummaryViewModelTest {

    @Test
    fun loadsCompletedRegularHeavyLightAndLightenedSessions() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        var collection: Job? = null
        try {
            val template = WorkoutSession(
                summary = WorkoutSummary(0, "Силовая", "День А", null),
                exercises = listOf(
                    WorkoutExercise(1, "Жим штанги лёжа", emptyList(), type = ExerciseType.WEIGHT_AND_REPS),
                ),
            )
            val repo = FakeWorkoutsRepository(mapOf(1L to template))
            val id = requireNotNull(
                repo.startWorkout(
                    dayId = 1L,
                    weekVariant = TrainingWeekVariant.HEAVY,
                    activeLighteningMode = SessionLighteningMode.FEWER_SETS,
                ),
            )
            val exercise = requireNotNull(repo.observeWorkout(id).first()).exercises.single()
            assertTrue(repo.logSet(id, exercise, LoggedSet(1, SetResult.WeightAndReps(60.0, 10))))
            assertTrue(repo.finishWorkout(id))

            val viewModel = WorkoutSummaryViewModel(id, repo)
            store.put("summary", viewModel)
            collection = backgroundScope.launch { viewModel.uiState.collect() }
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state.loaded)
            val summary = assertNotNull(state.summary).let { state.summary!! }
            assertEquals("День А", summary.dayName)
            assertEquals(WeekVariant.HEAVY, summary.weekVariant)
            assertTrue(summary.isLightened)
            assertEquals("Тяжёлая неделя · Облегчена", summary.loadLabel)
            assertTrue(summary.hero.isLightened)
            assertEquals("1", summary.hero.primaryMetricValue)
        } finally {
            collection?.cancel()
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun exposesLoadedNullSummaryForMissingOrInProgressWorkout() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        var collection: Job? = null
        try {
            val template = WorkoutSession(
                summary = WorkoutSummary(0, "Силовая", "День А", null),
                exercises = listOf(WorkoutExercise(1, "Приседания", emptyList(), type = ExerciseType.REPS)),
            )
            val repo = FakeWorkoutsRepository(mapOf(1L to template))
            val activeId = requireNotNull(repo.startWorkout(1L))

            val viewModel = WorkoutSummaryViewModel(activeId, repo)
            store.put("summary-active", viewModel)
            collection = backgroundScope.launch { viewModel.uiState.collect() }
            runCurrent()

            assertTrue(viewModel.uiState.value.loaded)
            assertNull(viewModel.uiState.value.summary)
            assertFalse(viewModel.uiState.value.summary != null)
        } finally {
            collection?.cancel()
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun comparesNormalWorkoutAgainstLatestComparableNormalSkippingLightenedAndOtherVariant() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        var collection: Job? = null
        try {
            val template = WorkoutSession(
                summary = WorkoutSummary(0, "Силовая", "День А", null),
                exercises = listOf(
                    WorkoutExercise(1, "Жим штанги лёжа", emptyList(), type = ExerciseType.WEIGHT_AND_REPS),
                ),
            )
            val repo = FakeWorkoutsRepository(mapOf(1L to template))

            val firstHeavyId = requireNotNull(repo.startWorkout(dayId = 1L, weekVariant = TrainingWeekVariant.HEAVY))
            val firstEx = requireNotNull(repo.observeWorkout(firstHeavyId).first()).exercises.single()
            assertTrue(repo.logSet(firstHeavyId, firstEx, LoggedSet(1, SetResult.WeightAndReps(60.0, 10))))
            assertTrue(repo.finishWorkout(firstHeavyId))

            val lightenedHeavyId = requireNotNull(
                repo.startWorkout(
                    dayId = 1L,
                    weekVariant = TrainingWeekVariant.HEAVY,
                    activeLighteningMode = SessionLighteningMode.EASIER_SETS,
                ),
            )
            val lightenedEx = requireNotNull(repo.observeWorkout(lightenedHeavyId).first()).exercises.single()
            assertTrue(repo.logSet(lightenedHeavyId, lightenedEx, LoggedSet(1, SetResult.WeightAndReps(50.0, 6))))
            assertTrue(repo.finishWorkout(lightenedHeavyId))

            val lightWeekId = requireNotNull(repo.startWorkout(dayId = 1L, weekVariant = TrainingWeekVariant.LIGHT))
            val lightEx = requireNotNull(repo.observeWorkout(lightWeekId).first()).exercises.single()
            assertTrue(repo.logSet(lightWeekId, lightEx, LoggedSet(1, SetResult.WeightAndReps(55.0, 8))))
            assertTrue(repo.finishWorkout(lightWeekId))

            val latestHeavyId = requireNotNull(repo.startWorkout(dayId = 1L, weekVariant = TrainingWeekVariant.HEAVY))
            val latestEx = requireNotNull(repo.observeWorkout(latestHeavyId).first()).exercises.single()
            assertTrue(repo.logSet(latestHeavyId, latestEx, LoggedSet(1, SetResult.WeightAndReps(62.5, 10))))
            assertTrue(repo.finishWorkout(latestHeavyId))

            val viewModel = WorkoutSummaryViewModel(latestHeavyId, repo)
            store.put("summary-compared", viewModel)
            collection = backgroundScope.launch { viewModel.uiState.collect() }
            runCurrent()

            val summary = requireNotNull(viewModel.uiState.value.summary)
            assertEquals("К прошлой тяжёлой тренировке · День А", summary.hero.eyebrow)
            assertEquals("+2,5", summary.hero.primaryMetricValue)
            assertEquals("кг к весу", summary.hero.primaryMetricUnit)
            assertEquals(listOf("Есть прогресс"), summary.sections.map { it.title })
            val card = summary.sections.single().exercises.single()
            assertEquals(SummaryPill("+2,5 кг", SummaryPillKind.UP), card.badge)
            assertEquals("Было: 60 кг · 10", card.previousLine)
        } finally {
            collection?.cancel()
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun showsFirstTimeWithoutFalseDeltasWhenOnlyLightenedOrOtherVariantExists() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        var collection: Job? = null
        try {
            val template = WorkoutSession(
                summary = WorkoutSummary(0, "Силовая", "День А", null),
                exercises = listOf(
                    WorkoutExercise(1, "Жим штанги лёжа", emptyList(), type = ExerciseType.WEIGHT_AND_REPS),
                ),
            )
            val repo = FakeWorkoutsRepository(mapOf(1L to template))

            val lightenedHeavyId = requireNotNull(
                repo.startWorkout(
                    dayId = 1L,
                    weekVariant = TrainingWeekVariant.HEAVY,
                    activeLighteningMode = SessionLighteningMode.FEWER_SETS,
                ),
            )
            val lightenedEx = requireNotNull(repo.observeWorkout(lightenedHeavyId).first()).exercises.single()
            assertTrue(repo.logSet(lightenedHeavyId, lightenedEx, LoggedSet(1, SetResult.WeightAndReps(60.0, 10))))
            assertTrue(repo.finishWorkout(lightenedHeavyId))

            val lightWeekId = requireNotNull(repo.startWorkout(dayId = 1L, weekVariant = TrainingWeekVariant.LIGHT))
            val lightEx = requireNotNull(repo.observeWorkout(lightWeekId).first()).exercises.single()
            assertTrue(repo.logSet(lightWeekId, lightEx, LoggedSet(1, SetResult.WeightAndReps(60.0, 10))))
            assertTrue(repo.finishWorkout(lightWeekId))

            val firstNormalHeavyId = requireNotNull(repo.startWorkout(dayId = 1L, weekVariant = TrainingWeekVariant.HEAVY))
            val heavyEx = requireNotNull(repo.observeWorkout(firstNormalHeavyId).first()).exercises.single()
            assertTrue(repo.logSet(firstNormalHeavyId, heavyEx, LoggedSet(1, SetResult.WeightAndReps(55.0, 8))))
            assertTrue(repo.finishWorkout(firstNormalHeavyId))

            val viewModel = WorkoutSummaryViewModel(firstNormalHeavyId, repo)
            store.put("summary-first", viewModel)
            collection = backgroundScope.launch { viewModel.uiState.collect() }
            runCurrent()

            val summary = requireNotNull(viewModel.uiState.value.summary)
            assertEquals("Выполнено за тренировку", summary.hero.eyebrow)
            assertEquals(listOf("Выполнено сегодня"), summary.sections.map { it.title })
            val card = summary.sections.single().exercises.single()
            assertEquals(SummaryPill("Впервые", SummaryPillKind.FIRST), card.badge)
            assertNull(card.previousLine)
        } finally {
            collection?.cancel()
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
