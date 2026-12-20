package com.delaynore.fitty.ui.history

import androidx.lifecycle.ViewModelStore
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.HistorySetDraft
import com.delaynore.fitty.domain.HistoryViewMode
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.SetInputErrors
import com.delaynore.fitty.domain.WorkoutPreferences
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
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
class HistoryViewModelTest {
    @Test
    fun invalidEditsKeepTheOriginalResultUntilBothFieldsAreCorrected() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        var collection: Job? = null
        try {
            val (repository, id) = completedWorkout()
            val viewModel = WorkoutDetailsViewModel(id, repository, com.delaynore.fitty.data.exercises.FakeExerciseCatalogRepository())
            store.put("history", viewModel)
            collection = backgroundScope.launch { viewModel.uiState.collect() }
            runCurrent()
            val set = viewModel.uiState.value.details?.workout?.exercises?.single()?.sets?.single()
                ?: error("Expected the completed set")
            val input = HistorySetDraft.from(set.result)
            val invalid = input.copy(weight = "62,50001", measure = "0")
            viewModel.openSetEditor(set.id)
            viewModel.saveSet(set, invalid)
            runCurrent()
            assertEquals(WorkoutDetailsSheet.EditSet(set.id), viewModel.uiState.value.activeSheet)
            assertEquals(SetInputErrors("Введи вес, например 62,5", "Целое число от 1"), invalid.errors())
            assertEquals(set, viewModel.uiState.value.details?.workout?.exercises?.single()?.sets?.single())

            val corrected = input.copy(weight = "62,5", measure = "7")
            assertEquals(SetInputErrors(), corrected.errors())
            viewModel.saveSet(set, corrected)
            runCurrent()
            assertNull(viewModel.uiState.value.activeSheet)
            assertEquals(
                set.copy(result = SetResult.WeightAndReps(62.5, 7)),
                viewModel.uiState.value.details?.workout?.exercises?.single()?.sets?.single(),
            )
        } finally {
            collection?.cancel()
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun modePersistsInPreferencesWhileMonthAndSelectionSurviveModeSwitches() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val utc = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 14)
        val dec14 = ZonedDateTime.of(2026, 12, 14, 18, 0, 0, 0, utc).toInstant().toEpochMilli()
        val nov20 = ZonedDateTime.of(2026, 11, 20, 18, 0, 0, 0, utc).toInstant().toEpochMilli()
        val nov10 = ZonedDateTime.of(2026, 11, 10, 18, 0, 0, 0, utc).toInstant().toEpochMilli()
        val flow = MutableStateFlow(
            listOf(
                WorkoutSummary(1L, "Силовая", "Декабрь", dec14, startedAtMillis = dec14 - 30 * 60_000L, tonnageKg = 1000.0),
                WorkoutSummary(2L, "Силовая", "Ноябрь 20", nov20, startedAtMillis = nov20 - 40 * 60_000L, tonnageKg = 800.0),
                WorkoutSummary(3L, "Силовая", "Ноябрь 10", nov10, startedAtMillis = nov10 - 50 * 60_000L, tonnageKg = 700.0),
            ),
        )
        val prefs = InMemoryWorkoutPreferencesStore()
        val store = ViewModelStore()
        var collection: Job? = null
        try {
            val viewModel = HistoryViewModel(
                workouts = MutableHistoryRepository(flow),
                preferencesStore = prefs,
                today = { today },
                zoneId = { utc },
            )
            store.put("history", viewModel)
            collection = backgroundScope.launch { viewModel.uiState.collect() }
            runCurrent()

            assertEquals(HistoryViewMode.CALENDAR, viewModel.uiState.value.mode)
            assertEquals(YearMonth.of(2026, Month.DECEMBER), viewModel.uiState.value.calendar?.displayedMonth)
            assertEquals(LocalDate.of(2026, 12, 14), viewModel.uiState.value.calendar?.selectedDate)

            viewModel.previousMonth()
            runCurrent()
            assertEquals(YearMonth.of(2026, Month.NOVEMBER), viewModel.uiState.value.calendar?.displayedMonth)
            assertEquals(LocalDate.of(2026, 11, 20), viewModel.uiState.value.calendar?.selectedDate)
            assertTrue(viewModel.uiState.value.calendar?.showTodayAction == true)

            viewModel.selectDate(LocalDate.of(2026, 11, 10))
            runCurrent()
            assertEquals(LocalDate.of(2026, 11, 10), viewModel.uiState.value.calendar?.selectedDate)

            viewModel.selectMode(HistoryViewMode.LIST)
            runCurrent()
            assertEquals(HistoryViewMode.LIST, viewModel.uiState.value.mode)
            assertEquals(HistoryViewMode.LIST, prefs.preferences.value.historyViewMode)

            viewModel.selectMode(HistoryViewMode.CALENDAR)
            runCurrent()
            assertEquals(YearMonth.of(2026, Month.NOVEMBER), viewModel.uiState.value.calendar?.displayedMonth)
            assertEquals(LocalDate.of(2026, 11, 10), viewModel.uiState.value.calendar?.selectedDate)

            viewModel.goToToday()
            runCurrent()
            assertEquals(YearMonth.of(2026, Month.DECEMBER), viewModel.uiState.value.calendar?.displayedMonth)
            assertEquals(LocalDate.of(2026, 12, 14), viewModel.uiState.value.calendar?.selectedDate)
            assertFalse(viewModel.uiState.value.calendar?.showTodayAction == true)
        } finally {
            collection?.cancel()
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun completingNewWorkoutResetsScrollAndSelectsItsDateWithoutChangingMode() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val utc = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 14)
        val nov20 = ZonedDateTime.of(2026, 11, 20, 18, 0, 0, 0, utc).toInstant().toEpochMilli()
        val dec14 = ZonedDateTime.of(2026, 12, 14, 19, 0, 0, 0, utc).toInstant().toEpochMilli()
        val flow = MutableStateFlow(
            listOf(
                WorkoutSummary(1L, "Силовая", "Ноябрь", nov20, startedAtMillis = nov20 - 40 * 60_000L, tonnageKg = 800.0),
            ),
        )
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(historyViewMode = HistoryViewMode.LIST))
        val store = ViewModelStore()
        var collection: Job? = null
        try {
            val viewModel = HistoryViewModel(
                workouts = MutableHistoryRepository(flow),
                preferencesStore = prefs,
                today = { today },
                zoneId = { utc },
            )
            store.put("history", viewModel)
            collection = backgroundScope.launch { viewModel.uiState.collect() }
            runCurrent()

            viewModel.previousMonth()
            runCurrent()
            assertEquals(YearMonth.of(2026, Month.NOVEMBER), viewModel.uiState.value.calendar?.displayedMonth)
            assertNull(viewModel.uiState.value.pendingEvent)

            // Complete a new workout today
            flow.value = listOf(
                WorkoutSummary(2L, "Силовая", "Новая", dec14, startedAtMillis = dec14 - 35 * 60_000L, tonnageKg = 1500.0),
                flow.value.single(),
            )
            runCurrent()

            assertEquals(HistoryViewMode.LIST, viewModel.uiState.value.mode)
            assertEquals(YearMonth.of(2026, Month.DECEMBER), viewModel.uiState.value.calendar?.displayedMonth)
            assertEquals(LocalDate.of(2026, 12, 14), viewModel.uiState.value.calendar?.selectedDate)
            val event = viewModel.uiState.value.pendingEvent
            assertNotNull(event)
            viewModel.consumeEvent(event!!)
            runCurrent()
            assertNull(viewModel.uiState.value.pendingEvent)

            // Editing tonnage refreshes monthly totals without resetting scroll
            flow.value = listOf(
                flow.value[0].copy(tonnageKg = 2000.0),
                flow.value[1],
            )
            runCurrent()
            assertEquals("2 т", viewModel.uiState.value.calendar?.totals?.formattedTonnage)
            assertNull(viewModel.uiState.value.pendingEvent)
        } finally {
            collection?.cancel()
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}

private class MutableHistoryRepository(
    override val history: Flow<List<WorkoutSummary>>,
    private val delegate: FakeWorkoutsRepository = FakeWorkoutsRepository(),
) : WorkoutsRepository by delegate

internal suspend fun completedWorkout(vararg additionalResults: SetResult.WeightAndReps): Pair<FakeWorkoutsRepository, Long> {
    val session = WorkoutSession(
        WorkoutSummary(0, "Strength", "Day A", null),
        listOf(WorkoutExercise(1, "Bench press", emptyList())),
    )
    val repository = FakeWorkoutsRepository(mapOf(1L to session))
    val id = requireNotNull(repository.startWorkout(1L))
    check(repository.logSet(id, session.exercises.single(), LoggedSet(1, SetResult.WeightAndReps(60.0, 6))))
    additionalResults.forEachIndexed { index, result ->
        check(repository.logSet(id, session.exercises.single(), LoggedSet(index + 2, result)))
    }
    check(repository.finishWorkout(id))
    return repository to id
}
