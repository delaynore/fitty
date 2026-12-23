package com.delaynore.fitty.ui.analytics

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.DynamicsComparisonBaseline
import com.delaynore.fitty.domain.DynamicsExerciseMetric
import com.delaynore.fitty.domain.DynamicsExerciseMode
import com.delaynore.fitty.domain.DynamicsExerciseWorkoutBaseline
import com.delaynore.fitty.domain.DynamicsMuscleMetric
import com.delaynore.fitty.domain.DynamicsPeriod
import com.delaynore.fitty.domain.DynamicsWorkoutMetric
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.WorkoutPreferencesStore
import com.delaynore.fitty.domain.calendarWeekStart
import com.delaynore.fitty.platform.workout.SharedPreferencesWorkoutPreferencesStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AnalyticsDynamicsPreferencesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val utc = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 4, 8) // Wednesday
    private val currentWeekStart = calendarWeekStart(today) // 2026-04-06

    @Test
    fun persistedDynamicsPreferencesRestoreAcrossScreenAndStoreRestart() = runTest(UnconfinedTestDispatcher()) {
        val dbName = "dynamics-restore-ac1.db"
        SharedPreferencesWorkoutPreferencesStore.clear(context, dbName)
        val sessions = listOf(
            session(
                id = 1L,
                date = currentWeekStart.minusWeeks(2),
                exercises = listOf(weightedExercise("bench", "Жим лёжа", weight = 80.0, reps = 8)),
            ),
            session(
                id = 2L,
                date = currentWeekStart,
                exercises = listOf(weightedExercise("bench", "Жим лёжа", weight = 85.0, reps = 8)),
            ),
        )
        val repo = staticRepo(sessions)
        val firstStore = SharedPreferencesWorkoutPreferencesStore(context, dbName)
        val firstVm = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = firstStore,
            today = { today },
            zoneId = { utc },
        )
        val firstJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            firstVm.uiState.collect()
        }

        firstVm.selectMode(AnalyticsMode.DYNAMICS)
        firstVm.selectDynamicsPeriod(DynamicsPeriod.WEEKS_26)
        firstVm.selectDynamicsMetric(DynamicsWorkoutMetric.EXTERNAL_TONNAGE)
        firstVm.selectDynamicsMuscleMetric(DynamicsMuscleMetric.PRIMARY_SHARE)
        firstVm.selectDynamicsExercise("variant:bench")
        firstVm.selectDynamicsExerciseMode(DynamicsExerciseMode.BY_WEEK)
        firstVm.selectDynamicsExerciseMetric(DynamicsExerciseMetric.MAX_WEIGHT)
        firstVm.toggleDynamicsAverageLine()
        firstVm.selectDynamicsComparisonBaseline(DynamicsComparisonBaseline.FourWeekAverage)
        firstJob.cancel()

        val restartedStore = SharedPreferencesWorkoutPreferencesStore(context, dbName)
        val restartedVm = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = restartedStore,
            today = { today },
            zoneId = { utc },
        )
        val restartedJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            restartedVm.uiState.collect()
        }

        val state = restartedVm.uiState.value
        assertEquals(DynamicsPeriod.WEEKS_26, state.dynamicsSeries?.period)
        assertEquals(DynamicsWorkoutMetric.EXTERNAL_TONNAGE, state.dynamicsSeries?.selectedMetric)
        assertEquals(DynamicsMuscleMetric.PRIMARY_SHARE, state.dynamicsMuscleSeries?.selectedMetric)
        assertEquals(true, state.dynamicsShowAverageLine)
        assertEquals(DynamicsComparisonBaseline.FourWeekAverage, state.dynamicsSeries?.comparisonBaseline)
        assertEquals(DynamicsExerciseMode.BY_WEEK, state.dynamicsExerciseSeries?.mode)
        assertEquals(DynamicsExerciseMetric.MAX_WEIGHT, state.dynamicsExerciseSeries?.selectedMetric)
        restartedJob.cancel()
    }

    @Test
    fun exerciseMetricsPersistIndependentlyPerExerciseTypeAndRecordingMethod() = runTest(UnconfinedTestDispatcher()) {
        val sessions = listOf(
            session(
                id = 1L,
                date = currentWeekStart,
                exercises = listOf(
                    weightedExercise("bench", "Жим лёжа", weight = 80.0, reps = 8),
                    weightedExercise(
                        variantId = "dips",
                        name = "Брусья с доп. весом",
                        weight = 15.0,
                        reps = 10,
                        method = WeightRecordingMethod.ADDED_WEIGHT,
                    ),
                    repsExercise("pushups", "Отжимания", reps = 25),
                    durationExercise("plank", "Планка", seconds = 90),
                ),
            ),
        )
        val repo = staticRepo(sessions)
        val store: WorkoutPreferencesStore = InMemoryWorkoutPreferencesStore()
        val firstVm = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = store,
            today = { today },
            zoneId = { utc },
        )
        val firstJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            firstVm.uiState.collect()
        }

        firstVm.selectDynamicsExercise("variant:bench")
        shadowOf(Looper.getMainLooper()).idle()
        firstVm.selectDynamicsExerciseMetric(DynamicsExerciseMetric.MAX_WEIGHT)
        shadowOf(Looper.getMainLooper()).idle()

        firstVm.selectDynamicsExercise("variant:dips")
        shadowOf(Looper.getMainLooper()).idle()
        firstVm.selectDynamicsExerciseMetric(DynamicsExerciseMetric.EXTERNAL_TONNAGE)
        shadowOf(Looper.getMainLooper()).idle()

        firstVm.selectDynamicsExercise("variant:pushups")
        shadowOf(Looper.getMainLooper()).idle()
        firstVm.selectDynamicsExerciseMetric(DynamicsExerciseMetric.TOTAL_REPS)
        shadowOf(Looper.getMainLooper()).idle()

        firstVm.selectDynamicsExercise("variant:plank")
        shadowOf(Looper.getMainLooper()).idle()
        firstVm.selectDynamicsExerciseMetric(DynamicsExerciseMetric.TOTAL_DURATION)
        shadowOf(Looper.getMainLooper()).idle()
        firstJob.cancel()

        val reopenedVm = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = store,
            today = { today },
            zoneId = { utc },
        )
        val reopenedJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            reopenedVm.uiState.collect()
        }

        reopenedVm.selectDynamicsExercise("variant:bench")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(DynamicsExerciseMetric.MAX_WEIGHT, reopenedVm.uiState.value.dynamicsExerciseSeries?.selectedMetric)

        reopenedVm.selectDynamicsExercise("variant:dips")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(DynamicsExerciseMetric.EXTERNAL_TONNAGE, reopenedVm.uiState.value.dynamicsExerciseSeries?.selectedMetric)

        reopenedVm.selectDynamicsExercise("variant:pushups")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(DynamicsExerciseMetric.TOTAL_REPS, reopenedVm.uiState.value.dynamicsExerciseSeries?.selectedMetric)

        reopenedVm.selectDynamicsExercise("variant:plank")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(DynamicsExerciseMetric.TOTAL_DURATION, reopenedVm.uiState.value.dynamicsExerciseSeries?.selectedMetric)
        reopenedJob.cancel()
    }

    @Test
    fun transientSessionStateResetsOnInSessionModeSwitchToDynamics() = runTest(UnconfinedTestDispatcher()) {
        val sessions = listOf(
            session(
                id = 1L,
                date = currentWeekStart.minusWeeks(4),
                weekVariant = WeekVariant.HEAVY,
                exercises = listOf(weightedExercise("bench", "Жим лёжа", weight = 75.0, reps = 8)),
            ),
            session(
                id = 2L,
                date = currentWeekStart.minusWeeks(2),
                weekVariant = WeekVariant.LIGHT,
                exercises = listOf(weightedExercise("bench", "Жим лёжа", weight = 80.0, reps = 8)),
            ),
            session(
                id = 3L,
                date = currentWeekStart,
                weekVariant = WeekVariant.HEAVY,
                exercises = listOf(weightedExercise("bench", "Жим лёжа", weight = 85.0, reps = 8)),
            ),
        )
        val repo = staticRepo(sessions)
        val store: WorkoutPreferencesStore = InMemoryWorkoutPreferencesStore()
        val vm = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = store,
            today = { today },
            zoneId = { utc },
        )
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }

        vm.selectMode(AnalyticsMode.DYNAMICS)
        vm.selectDynamicsComparisonBaseline(DynamicsComparisonBaseline.FourWeekAverage)
        vm.shiftDynamicsWindow(-2)
        vm.jumpDynamicsToDate(currentWeekStart.minusWeeks(2))
        vm.selectDynamicsWeekVariantFilter(WeekVariant.HEAVY)
        vm.selectDynamicsComparisonBaseline(
            DynamicsComparisonBaseline.ManualWeek(currentWeekStart.minusWeeks(4)),
        )
        vm.selectDynamicsExerciseWorkoutBaseline(
            DynamicsExerciseWorkoutBaseline.ManualWorkout(1L),
        )

        // Switch away to WEEK and back to DYNAMICS within the same ViewModel session
        vm.selectMode(AnalyticsMode.WEEK)
        shadowOf(Looper.getMainLooper()).idle()
        vm.selectMode(AnalyticsMode.DYNAMICS)
        shadowOf(Looper.getMainLooper()).idle()

        val state = vm.uiState.value
        assertTrue(state.dynamicsSeries!!.isViewingCurrentPeriod)
        assertEquals(currentWeekStart, state.dynamicsSelectedWeekStart)
        assertNull(state.dynamicsSeries!!.weekVariantFilter)
        assertEquals(DynamicsComparisonBaseline.FourWeekAverage, state.dynamicsSeries!!.comparisonBaseline)
        assertEquals(
            DynamicsExerciseWorkoutBaseline.PreviousWorkout,
            state.dynamicsExerciseSeries!!.workoutBaseline,
        )
        job.cancel()
    }

    @Test
    fun transientSessionStateResetsOnReopenWhileSavedAutoBaselineRemains() = runTest(UnconfinedTestDispatcher()) {
        val sessions = listOf(
            session(
                id = 1L,
                date = currentWeekStart.minusWeeks(4),
                weekVariant = WeekVariant.HEAVY,
                exercises = listOf(weightedExercise("bench", "Жим лёжа", weight = 75.0, reps = 8)),
            ),
            session(
                id = 2L,
                date = currentWeekStart.minusWeeks(2),
                weekVariant = WeekVariant.LIGHT,
                exercises = listOf(weightedExercise("bench", "Жим лёжа", weight = 80.0, reps = 8)),
            ),
            session(
                id = 3L,
                date = currentWeekStart,
                weekVariant = WeekVariant.HEAVY,
                exercises = listOf(weightedExercise("bench", "Жим лёжа", weight = 85.0, reps = 8)),
            ),
        )
        val repo = staticRepo(sessions)
        val store: WorkoutPreferencesStore = InMemoryWorkoutPreferencesStore()
        val firstVm = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = store,
            today = { today },
            zoneId = { utc },
        )
        val firstJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            firstVm.uiState.collect()
        }

        firstVm.selectDynamicsComparisonBaseline(DynamicsComparisonBaseline.FourWeekAverage)
        firstVm.shiftDynamicsWindow(-2)
        firstVm.jumpDynamicsToDate(currentWeekStart.minusWeeks(2))
        firstVm.selectDynamicsWeekVariantFilter(WeekVariant.HEAVY)
        firstVm.selectDynamicsComparisonBaseline(
            DynamicsComparisonBaseline.ManualWeek(currentWeekStart.minusWeeks(4)),
        )
        firstVm.selectDynamicsExerciseWorkoutBaseline(
            DynamicsExerciseWorkoutBaseline.ManualWorkout(1L),
        )
        firstJob.cancel()

        val reopenedVm = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = store,
            today = { today },
            zoneId = { utc },
        )
        val reopenedJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            reopenedVm.uiState.collect()
        }

        val state = reopenedVm.uiState.value
        assertTrue(state.dynamicsSeries?.isViewingCurrentPeriod == true)
        assertEquals(currentWeekStart, state.dynamicsSelectedWeekStart)
        assertNull(state.dynamicsSeries?.weekVariantFilter)
        assertEquals(DynamicsComparisonBaseline.FourWeekAverage, state.dynamicsSeries?.comparisonBaseline)
        assertEquals(
            DynamicsExerciseWorkoutBaseline.PreviousWorkout,
            state.dynamicsExerciseSeries?.workoutBaseline,
        )
        reopenedJob.cancel()
    }

    @Test
    fun firstOpenE1rmFallbackToMaxWeightDoesNotOverwriteSavedPreferenceForOtherExercises() =
        runTest(UnconfinedTestDispatcher()) {
            val sessions = listOf(
                session(
                    id = 1L,
                    date = currentWeekStart,
                    exercises = listOf(
                        weightedExercise("high_rep_curls", "Подъём на бицепс", weight = 12.0, reps = 20),
                        weightedExercise("bench", "Жим лёжа", weight = 80.0, reps = 8),
                    ),
                ),
            )
            val repo = staticRepo(sessions)
            val store = InMemoryWorkoutPreferencesStore()
            val viewModel = AnalyticsViewModel(
                workouts = repo,
                preferencesStore = store,
                today = { today },
                zoneId = { utc },
            )
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.uiState.collect()
            }

            viewModel.selectDynamicsExercise("variant:high_rep_curls")
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(
                DynamicsExerciseMetric.MAX_WEIGHT,
                viewModel.uiState.value.dynamicsExerciseSeries?.selectedMetric,
            )
            assertTrue(store.preferences.value.dynamicsPreferences.exerciseMetricsByCategory.isEmpty())

            viewModel.selectDynamicsExercise("variant:bench")
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(
                DynamicsExerciseMetric.E1RM,
                viewModel.uiState.value.dynamicsExerciseSeries?.selectedMetric,
            )
            job.cancel()
        }

    private fun session(
        id: Long,
        date: LocalDate,
        weekVariant: WeekVariant = WeekVariant.HEAVY,
        exercises: List<WorkoutExercise>,
    ): WorkoutSession {
        val millis = date.atTime(10, 0).toInstant(utc).toEpochMilli()
        return WorkoutSession(
            summary = WorkoutSummary(
                id = id,
                programName = "База",
                dayName = "День 1",
                finishedAtMillis = millis,
                weekVariant = weekVariant,
            ),
            exercises = exercises,
        )
    }

    private fun weightedExercise(
        variantId: String,
        name: String,
        weight: Double,
        reps: Int,
        method: WeightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
    ): WorkoutExercise = WorkoutExercise(
        id = variantId.hashCode().toLong(),
        name = name,
        type = ExerciseType.WEIGHT_AND_REPS,
        catalogVariantId = variantId,
        snapshot = WorkoutExerciseSnapshot(exerciseName = name, weightRecordingMethod = method),
        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(weightKg = weight, repetitions = reps))),
    )

    private fun repsExercise(variantId: String, name: String, reps: Int): WorkoutExercise = WorkoutExercise(
        id = variantId.hashCode().toLong(),
        name = name,
        type = ExerciseType.REPS,
        catalogVariantId = variantId,
        sets = listOf(LoggedSet(1, SetResult.Reps(repetitions = reps))),
    )

    private fun durationExercise(variantId: String, name: String, seconds: Int): WorkoutExercise = WorkoutExercise(
        id = variantId.hashCode().toLong(),
        name = name,
        type = ExerciseType.DURATION,
        catalogVariantId = variantId,
        sets = listOf(LoggedSet(1, SetResult.Duration(seconds = seconds))),
    )

    private fun staticRepo(sessions: List<WorkoutSession>): WorkoutsRepository {
        val state = MutableStateFlow(sessions)
        val delegate = FakeWorkoutsRepository()
        return object : WorkoutsRepository by delegate {
            override val completedWorkouts: Flow<List<WorkoutSession>> = state
        }
    }
}
