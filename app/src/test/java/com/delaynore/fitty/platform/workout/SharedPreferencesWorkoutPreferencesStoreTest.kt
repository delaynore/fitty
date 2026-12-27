package com.delaynore.fitty.platform.workout

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.domain.ChartPeriodSelection
import com.delaynore.fitty.domain.ChartPeriodType
import com.delaynore.fitty.domain.DynamicsAutoComparisonBaseline
import com.delaynore.fitty.domain.DynamicsExerciseMetric
import com.delaynore.fitty.domain.DynamicsExerciseMetricCategory
import com.delaynore.fitty.domain.DynamicsExerciseMode
import com.delaynore.fitty.domain.DynamicsMuscleMetric
import com.delaynore.fitty.domain.DynamicsPeriod
import com.delaynore.fitty.domain.DynamicsPreferences
import com.delaynore.fitty.domain.DynamicsWorkoutMetric
import com.delaynore.fitty.domain.HistoryViewMode
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.TonnageDisplayMode
import com.delaynore.fitty.domain.TimerSound
import com.delaynore.fitty.domain.WorkoutPreferences
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SharedPreferencesWorkoutPreferencesStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun cleanInstallReturnsAllV2Defaults() {
        val store = SharedPreferencesWorkoutPreferencesStore(context, "clean-defaults.db")

        assertEquals(
            WorkoutPreferences(
                restDefaultSeconds = 120,
                restAutoStart = true,
                oneRmFormula = OneRmFormula.EPLEY,
                timerSound = TimerSound.SOFT_CHIME,
                timerVibrationEnabled = true,
                readinessCheckInEnabled = true,
                loadPromptsEnabled = true,
                celebrateAchievementsEnabled = true,
                historyViewMode = HistoryViewMode.CALENDAR,
            ),
            store.preferences.value,
        )
    }

    @Test
    fun allFieldsPersistAcrossStoreInstancesAndDatabaseNamesAreIsolated() {
        val updated = WorkoutPreferences(
            restDefaultSeconds = 180,
            restAutoStart = false,
            oneRmFormula = OneRmFormula.BRZYCKI,
            timerSound = TimerSound.NONE,
            timerVibrationEnabled = false,
            readinessCheckInEnabled = false,
            loadPromptsEnabled = false,
            celebrateAchievementsEnabled = false,
            historyViewMode = HistoryViewMode.LIST,
            tonnageDisplayMode = TonnageDisplayMode.ESTIMATED,
            chartPeriodSelection = ChartPeriodSelection(
                type = ChartPeriodType.CUSTOM,
                customStartMillis = 1_700_000_000_000L,
                customEndMillis = 1_700_864_000_000L,
            ),
        )
        SharedPreferencesWorkoutPreferencesStore(context, "first-prefs.db").update { updated }

        assertEquals(updated, SharedPreferencesWorkoutPreferencesStore(context, "first-prefs.db").preferences.value)
        assertEquals(WorkoutPreferences(), SharedPreferencesWorkoutPreferencesStore(context, "second-prefs.db").preferences.value)
    }

    @Test
    fun restDefaultSecondsIsClampedAndSnappedToStep15() {
        val store = SharedPreferencesWorkoutPreferencesStore(context, "rest-clamp.db")

        store.update { it.copy(restDefaultSeconds = 5) }
        assertEquals(15, store.preferences.value.restDefaultSeconds)

        store.update { it.copy(restDefaultSeconds = 999) }
        assertEquals(600, store.preferences.value.restDefaultSeconds)

        store.update { it.copy(restDefaultSeconds = 100) }
        assertEquals(105, store.preferences.value.restDefaultSeconds)
    }

    @Test
    fun malformedValuesFallBackToDefaults() {
        context.getSharedPreferences("broken-prefs.db.preferences", Context.MODE_PRIVATE).edit()
            .putString("workout.restDefaultSeconds", "not an int")
            .putString("workout.restAutoStart", "not a bool")
            .putString("workout.oneRmFormula", "UNKNOWN")
            .putString("workout.timerSound", "UNKNOWN")
            .putString("history.viewMode", "UNKNOWN")
            .apply()

        assertEquals(WorkoutPreferences(), SharedPreferencesWorkoutPreferencesStore(context, "broken-prefs.db").preferences.value)
    }

    @Test
    fun clearRemovesPersistedPreferencesForDatabase() {
        val store = SharedPreferencesWorkoutPreferencesStore(context, "clear-prefs.db")
        store.update { it.copy(readinessCheckInEnabled = false, loadPromptsEnabled = false) }
        assertEquals(false, store.preferences.value.readinessCheckInEnabled)

        SharedPreferencesWorkoutPreferencesStore.clear(context, "clear-prefs.db")

        assertEquals(WorkoutPreferences(), SharedPreferencesWorkoutPreferencesStore(context, "clear-prefs.db").preferences.value)
    }

    @Test
    fun dynamicsPreferencesPersistAcrossStoreInstances() {
        val dynamics = DynamicsPreferences(
            period = DynamicsPeriod.WEEKS_26,
            workoutMetric = DynamicsWorkoutMetric.EXTERNAL_TONNAGE,
            muscleMetric = DynamicsMuscleMetric.PRIMARY_SHARE,
            exerciseMetricsByCategory = mapOf(
                DynamicsExerciseMetricCategory.WEIGHTED to DynamicsExerciseMetric.MAX_WEIGHT,
                DynamicsExerciseMetricCategory.ADDED_WEIGHT to DynamicsExerciseMetric.EXTERNAL_TONNAGE,
                DynamicsExerciseMetricCategory.ASSISTANCE to DynamicsExerciseMetric.TOTAL_REPS,
                DynamicsExerciseMetricCategory.REPS to DynamicsExerciseMetric.TOTAL_REPS,
                DynamicsExerciseMetricCategory.DISTANCE to DynamicsExerciseMetric.TOTAL_DISTANCE,
                DynamicsExerciseMetricCategory.DURATION to DynamicsExerciseMetric.TOTAL_DURATION,
            ),
            exerciseMode = DynamicsExerciseMode.BY_WEEK,
            showAverageLine = true,
            autoComparisonBaseline = DynamicsAutoComparisonBaseline.FOUR_WEEK_AVERAGE,
        )
        SharedPreferencesWorkoutPreferencesStore(context, "dynamics-prefs.db").update {
            it.copy(dynamicsPreferences = dynamics)
        }

        val restored = SharedPreferencesWorkoutPreferencesStore(context, "dynamics-prefs.db")
            .preferences.value.dynamicsPreferences

        assertEquals(dynamics, restored)
    }

    @Test
    fun malformedDynamicsPreferencesFallBackToDefaults() {
        context.getSharedPreferences("broken-dynamics.db.preferences", Context.MODE_PRIVATE).edit()
            .putString("dynamics.period", "INVALID")
            .putString("dynamics.workoutMetric", "INVALID")
            .putString("dynamics.muscleMetric", "INVALID")
            .putString("dynamics.exerciseMode", "INVALID")
            .putString("dynamics.showAverageLine", "not-a-bool")
            .putString("dynamics.autoComparisonBaseline", "INVALID")
            .putString("dynamics.exerciseMetric.WEIGHTED", "MAX_DISTANCE")
            .putString("dynamics.exerciseMetric.REPS", "INVALID")
            .apply()

        assertEquals(
            DynamicsPreferences(),
            SharedPreferencesWorkoutPreferencesStore(context, "broken-dynamics.db")
                .preferences.value.dynamicsPreferences,
        )
    }
}
