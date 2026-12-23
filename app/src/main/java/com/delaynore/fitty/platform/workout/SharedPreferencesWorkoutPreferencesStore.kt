package com.delaynore.fitty.platform.workout

import android.content.Context
import com.delaynore.fitty.domain.ChartPeriodSelection
import com.delaynore.fitty.domain.DynamicsExerciseMetric
import com.delaynore.fitty.domain.DynamicsExerciseMetricCategory
import com.delaynore.fitty.domain.DynamicsPreferences
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.domain.WorkoutPreferencesStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class SharedPreferencesWorkoutPreferencesStore(
    context: Context,
    databaseName: String,
) : WorkoutPreferencesStore {
    private val sharedPreferences = context.getSharedPreferences(fileName(databaseName), Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())

    override val preferences: StateFlow<WorkoutPreferences> = state.asStateFlow()

    override fun update(transform: (WorkoutPreferences) -> WorkoutPreferences) {
        val next = transform(state.value).normalized()
        sharedPreferences.edit()
            .putInt(KEY_REST_DEFAULT_SECONDS, next.restDefaultSeconds)
            .putBoolean(KEY_REST_AUTO_START, next.restAutoStart)
            .putString(KEY_ONE_RM_FORMULA, next.oneRmFormula.name)
            .putString(KEY_TIMER_SOUND, next.timerSound.name)
            .putBoolean(KEY_TIMER_VIBRATION_ENABLED, next.timerVibrationEnabled)
            .putBoolean(KEY_READINESS_CHECK_IN_ENABLED, next.readinessCheckInEnabled)
            .putBoolean(KEY_LOAD_PROMPTS_ENABLED, next.loadPromptsEnabled)
            .putBoolean(KEY_CELEBRATE_ACHIEVEMENTS_ENABLED, next.celebrateAchievementsEnabled)
            .putBoolean(KEY_DURATION_MANUAL_MODE, next.durationManualMode)
            .putString(KEY_HISTORY_VIEW_MODE, next.historyViewMode.name)
            .putString(KEY_TONNAGE_DISPLAY_MODE, next.tonnageDisplayMode.name)
            .putString(KEY_CHART_PERIOD_TYPE, next.chartPeriodSelection.type.name)
            .apply {
                val start = next.chartPeriodSelection.customStartMillis
                if (start != null) putLong(KEY_CHART_PERIOD_CUSTOM_START, start) else remove(KEY_CHART_PERIOD_CUSTOM_START)
                val end = next.chartPeriodSelection.customEndMillis
                if (end != null) putLong(KEY_CHART_PERIOD_CUSTOM_END, end) else remove(KEY_CHART_PERIOD_CUSTOM_END)
                val dynamics = next.dynamicsPreferences
                putString(KEY_DYNAMICS_PERIOD, dynamics.period.name)
                putString(KEY_DYNAMICS_WORKOUT_METRIC, dynamics.workoutMetric.name)
                putString(KEY_DYNAMICS_MUSCLE_METRIC, dynamics.muscleMetric.name)
                putString(KEY_DYNAMICS_EXERCISE_MODE, dynamics.exerciseMode.name)
                putBoolean(KEY_DYNAMICS_SHOW_AVERAGE_LINE, dynamics.showAverageLine)
                putString(KEY_DYNAMICS_AUTO_COMPARISON_BASELINE, dynamics.autoComparisonBaseline.name)
                for (category in DynamicsExerciseMetricCategory.entries) {
                    val key = dynamicsExerciseMetricKey(category)
                    val metric = dynamics.exerciseMetricsByCategory[category]
                    if (metric != null) putString(key, metric.name) else remove(key)
                }
            }
            .apply()
        state.value = next
    }

    private fun read(): WorkoutPreferences {
        val defaults = WorkoutPreferences()
        val dynamicsDefaults = defaults.dynamicsPreferences
        val savedExerciseMetrics = buildMap {
            for (category in DynamicsExerciseMetricCategory.entries) {
                val metric = readOptionalEnum<DynamicsExerciseMetric>(dynamicsExerciseMetricKey(category))
                if (metric != null) {
                    put(category, metric)
                }
            }
        }
        return WorkoutPreferences(
            restDefaultSeconds = readInt(KEY_REST_DEFAULT_SECONDS, defaults.restDefaultSeconds),
            restAutoStart = readBoolean(KEY_REST_AUTO_START, defaults.restAutoStart),
            oneRmFormula = readEnum(KEY_ONE_RM_FORMULA, defaults.oneRmFormula),
            timerSound = readEnum(KEY_TIMER_SOUND, defaults.timerSound),
            timerVibrationEnabled = readBoolean(KEY_TIMER_VIBRATION_ENABLED, defaults.timerVibrationEnabled),
            readinessCheckInEnabled = readBoolean(KEY_READINESS_CHECK_IN_ENABLED, defaults.readinessCheckInEnabled),
            loadPromptsEnabled = readBoolean(KEY_LOAD_PROMPTS_ENABLED, defaults.loadPromptsEnabled),
            celebrateAchievementsEnabled = readBoolean(
                KEY_CELEBRATE_ACHIEVEMENTS_ENABLED,
                defaults.celebrateAchievementsEnabled,
            ),
            durationManualMode = readBoolean(KEY_DURATION_MANUAL_MODE, defaults.durationManualMode),
            historyViewMode = readEnum(KEY_HISTORY_VIEW_MODE, defaults.historyViewMode),
            tonnageDisplayMode = readEnum(KEY_TONNAGE_DISPLAY_MODE, defaults.tonnageDisplayMode),
            chartPeriodSelection = ChartPeriodSelection(
                type = readEnum(KEY_CHART_PERIOD_TYPE, defaults.chartPeriodSelection.type),
                customStartMillis = readOptionalLong(KEY_CHART_PERIOD_CUSTOM_START),
                customEndMillis = readOptionalLong(KEY_CHART_PERIOD_CUSTOM_END),
            ),
            dynamicsPreferences = DynamicsPreferences(
                period = readEnum(KEY_DYNAMICS_PERIOD, dynamicsDefaults.period),
                workoutMetric = readEnum(KEY_DYNAMICS_WORKOUT_METRIC, dynamicsDefaults.workoutMetric),
                muscleMetric = readEnum(KEY_DYNAMICS_MUSCLE_METRIC, dynamicsDefaults.muscleMetric),
                exerciseMetricsByCategory = savedExerciseMetrics,
                exerciseMode = readEnum(KEY_DYNAMICS_EXERCISE_MODE, dynamicsDefaults.exerciseMode),
                showAverageLine = readBoolean(KEY_DYNAMICS_SHOW_AVERAGE_LINE, dynamicsDefaults.showAverageLine),
                autoComparisonBaseline = readEnum(
                    KEY_DYNAMICS_AUTO_COMPARISON_BASELINE,
                    dynamicsDefaults.autoComparisonBaseline,
                ),
            ),
        ).normalized()
    }

    private fun readInt(key: String, defaultValue: Int): Int =
        runCatching { sharedPreferences.getInt(key, defaultValue) }.getOrDefault(defaultValue)

    private fun readBoolean(key: String, defaultValue: Boolean): Boolean =
        runCatching { sharedPreferences.getBoolean(key, defaultValue) }.getOrDefault(defaultValue)

    private fun readOptionalLong(key: String): Long? =
        runCatching {
            if (sharedPreferences.contains(key)) sharedPreferences.getLong(key, 0L) else null
        }.getOrNull()

    private inline fun <reified T : Enum<T>> readEnum(key: String, defaultValue: T): T =
        readOptionalEnum<T>(key) ?: defaultValue

    private inline fun <reified T : Enum<T>> readOptionalEnum(key: String): T? =
        runCatching {
            val raw = sharedPreferences.getString(key, null) ?: return null
            enumValueOf<T>(raw)
        }.getOrNull()

    companion object {
        private const val KEY_REST_DEFAULT_SECONDS = "workout.restDefaultSeconds"
        private const val KEY_REST_AUTO_START = "workout.restAutoStart"
        private const val KEY_ONE_RM_FORMULA = "workout.oneRmFormula"
        private const val KEY_TIMER_SOUND = "workout.timerSound"
        private const val KEY_TIMER_VIBRATION_ENABLED = "workout.timerVibrationEnabled"
        private const val KEY_READINESS_CHECK_IN_ENABLED = "workout.readinessCheckInEnabled"
        private const val KEY_LOAD_PROMPTS_ENABLED = "workout.loadPromptsEnabled"
        private const val KEY_CELEBRATE_ACHIEVEMENTS_ENABLED = "workout.celebrateAchievementsEnabled"
        private const val KEY_DURATION_MANUAL_MODE = "workout.durationManualMode"
        private const val KEY_TONNAGE_DISPLAY_MODE = "workout.tonnageDisplayMode"
        private const val KEY_HISTORY_VIEW_MODE = "history.viewMode"
        private const val KEY_CHART_PERIOD_TYPE = "bodyMeasurements.chartPeriod.type"
        private const val KEY_CHART_PERIOD_CUSTOM_START = "bodyMeasurements.chartPeriod.customStartMillis"
        private const val KEY_CHART_PERIOD_CUSTOM_END = "bodyMeasurements.chartPeriod.customEndMillis"
        private const val KEY_DYNAMICS_PERIOD = "dynamics.period"
        private const val KEY_DYNAMICS_WORKOUT_METRIC = "dynamics.workoutMetric"
        private const val KEY_DYNAMICS_MUSCLE_METRIC = "dynamics.muscleMetric"
        private const val KEY_DYNAMICS_EXERCISE_MODE = "dynamics.exerciseMode"
        private const val KEY_DYNAMICS_SHOW_AVERAGE_LINE = "dynamics.showAverageLine"
        private const val KEY_DYNAMICS_AUTO_COMPARISON_BASELINE = "dynamics.autoComparisonBaseline"

        private fun dynamicsExerciseMetricKey(category: DynamicsExerciseMetricCategory): String =
            "dynamics.exerciseMetric.${category.name}"

        private fun fileName(databaseName: String) = "$databaseName.preferences"

        fun clear(context: Context, databaseName: String) =
            context.deleteSharedPreferences(fileName(databaseName))
    }
}
