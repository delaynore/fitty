package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import kotlinx.coroutines.flow.StateFlow

internal enum class DynamicsExerciseMetricCategory {
    WEIGHTED,
    ADDED_WEIGHT,
    ASSISTANCE,
    REPS,
    DISTANCE,
    DURATION,
    ;

    fun availableMetrics(): List<DynamicsExerciseMetric> = when (this) {
        WEIGHTED -> availableExerciseMetrics(ExerciseType.WEIGHT_AND_REPS, WeightRecordingMethod.TOTAL_WEIGHT)
        ADDED_WEIGHT -> availableExerciseMetrics(ExerciseType.WEIGHT_AND_REPS, WeightRecordingMethod.ADDED_WEIGHT)
        ASSISTANCE -> availableExerciseMetrics(ExerciseType.WEIGHT_AND_REPS, WeightRecordingMethod.ASSISTANCE)
        REPS -> availableExerciseMetrics(ExerciseType.REPS, null)
        DISTANCE -> availableExerciseMetrics(ExerciseType.DISTANCE, null)
        DURATION -> availableExerciseMetrics(ExerciseType.DURATION, null)
    }

    companion object {
        fun of(
            type: ExerciseType,
            weightRecordingMethod: WeightRecordingMethod?,
        ): DynamicsExerciseMetricCategory = when (type) {
            ExerciseType.WEIGHT_AND_REPS -> when (weightRecordingMethod) {
                WeightRecordingMethod.ADDED_WEIGHT -> ADDED_WEIGHT
                WeightRecordingMethod.ASSISTANCE -> ASSISTANCE
                else -> WEIGHTED
            }
            ExerciseType.REPS -> REPS
            ExerciseType.DISTANCE -> DISTANCE
            ExerciseType.DURATION -> DURATION
        }
    }
}

internal enum class DynamicsAutoComparisonBaseline {
    PREVIOUS_WEEK,
    FOUR_WEEK_AVERAGE,
    ;

    fun toComparisonBaseline(): DynamicsComparisonBaseline = when (this) {
        PREVIOUS_WEEK -> DynamicsComparisonBaseline.PreviousWeek
        FOUR_WEEK_AVERAGE -> DynamicsComparisonBaseline.FourWeekAverage
    }

    companion object {
        val DEFAULT: DynamicsAutoComparisonBaseline = PREVIOUS_WEEK
    }
}

internal data class DynamicsPreferences(
    val period: DynamicsPeriod = DynamicsPeriod.DEFAULT,
    val workoutMetric: DynamicsWorkoutMetric = DynamicsWorkoutMetric.DEFAULT,
    val muscleMetric: DynamicsMuscleMetric = DynamicsMuscleMetric.DEFAULT,
    val exerciseMetricsByCategory: Map<DynamicsExerciseMetricCategory, DynamicsExerciseMetric> = emptyMap(),
    val exerciseMode: DynamicsExerciseMode = DynamicsExerciseMode.BY_WORKOUT,
    val showAverageLine: Boolean = false,
    val autoComparisonBaseline: DynamicsAutoComparisonBaseline = DynamicsAutoComparisonBaseline.DEFAULT,
) {
    fun normalized(): DynamicsPreferences = copy(
        exerciseMetricsByCategory = exerciseMetricsByCategory.filter { (category, metric) ->
            metric in category.availableMetrics()
        },
    )
}

internal enum class TimerSound(val durationMillis: Int) {
    SOFT_CHIME(650),
    DOUBLE_BEEP(520),
    GONG(880),
    CLICK(260),
    BRIGHT_CHORD(680),
    NONE(0),
}

internal enum class TonnageDisplayMode {
    EXTERNAL,
    ESTIMATED,
    BOTH,
}

internal enum class HistoryViewMode {
    CALENDAR,
    LIST,
}

internal data class WorkoutPreferences(
    val restDefaultSeconds: Int = DEFAULT_REST_SECONDS,
    val restAutoStart: Boolean = true,
    val oneRmFormula: OneRmFormula = OneRmFormula.EPLEY,
    val timerSound: TimerSound = TimerSound.SOFT_CHIME,
    val timerVibrationEnabled: Boolean = true,
    val readinessCheckInEnabled: Boolean = true,
    val loadPromptsEnabled: Boolean = true,
    val celebrateAchievementsEnabled: Boolean = true,
    val durationManualMode: Boolean = false,
    val historyViewMode: HistoryViewMode = HistoryViewMode.CALENDAR,
    val chartPeriodSelection: ChartPeriodSelection = ChartPeriodSelection(),
    val dynamicsPreferences: DynamicsPreferences = DynamicsPreferences(),
    val tonnageDisplayMode: TonnageDisplayMode = TonnageDisplayMode.BOTH,
) {
    fun normalized(): WorkoutPreferences = copy(
        restDefaultSeconds = normalizeRestSeconds(restDefaultSeconds),
        chartPeriodSelection = chartPeriodSelection.normalized(),
        dynamicsPreferences = dynamicsPreferences.normalized(),
    )

    companion object {
        const val DEFAULT_REST_SECONDS = 120
        const val MIN_REST_SECONDS = 15
        const val MAX_REST_SECONDS = 600
        const val REST_STEP_SECONDS = 15
        val REST_PRESET_SECONDS: List<Int> = listOf(60, 90, 120, 180)

        fun normalizeRestSeconds(seconds: Int): Int {
            val clamped = seconds.coerceIn(MIN_REST_SECONDS, MAX_REST_SECONDS)
            return ((clamped + REST_STEP_SECONDS / 2) / REST_STEP_SECONDS) * REST_STEP_SECONDS
        }

        fun stepRestSeconds(currentSeconds: Int, deltaSteps: Int): Int =
            normalizeRestSeconds(normalizeRestSeconds(currentSeconds) + deltaSteps * REST_STEP_SECONDS)

        fun canDecrementRestSeconds(seconds: Int): Boolean =
            normalizeRestSeconds(seconds) > MIN_REST_SECONDS

        fun canIncrementRestSeconds(seconds: Int): Boolean =
            normalizeRestSeconds(seconds) < MAX_REST_SECONDS
    }
}

internal interface WorkoutPreferencesStore {
    val preferences: StateFlow<WorkoutPreferences>
    fun update(transform: (WorkoutPreferences) -> WorkoutPreferences)
}
