package com.delaynore.fitty.ui.workout

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.measurements.FakeBodyMeasurementsRepository
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BodyWeightParticipation
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.NoopWorkoutTimerStore
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.ui.measureTag
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w390dp-h844dp")
class WorkoutEstimatedLoadTest {
    @get:Rule
    val compose = createComposeRule()

    private val dayMs = 86_400_000L
    private val workoutStartMs = 1_750_000_020_000L // exact minute

    private fun renderWorkout(
        workouts: FakeWorkoutsRepository,
        bodyMeasurements: FakeBodyMeasurementsRepository,
        sessionId: Long,
        block: (ActiveWorkoutState) -> Unit,
    ) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val activeWorkout = ActiveWorkoutState(
            workouts = workouts,
            bootCount = 1,
            timerClock = { 10_000L },
            setTimerSignals = object : SetTimerSignalScheduler {
                override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
                override fun cancel(token: String) = Unit
                override fun cancelWorkout(workoutId: Long) = Unit
            },
            scope = scope,
            timerStore = NoopWorkoutTimerStore,
            preferencesStore = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restAutoStart = false)),
            bodyMeasurements = bodyMeasurements,
        )
        try {
            compose.setContent {
                FittyTheme {
                    WorkoutScreen(
                        id = sessionId,
                        activeWorkout = activeWorkout,
                        onBack = {},
                        onFinished = {},
                    )
                }
            }
            compose.waitForIdle()
            block(activeWorkout)
        } finally {
            scope.cancel()
        }
    }

    private fun seedSession(
        exercise: WorkoutExercise,
    ): Pair<FakeWorkoutsRepository, Long> {
        val template = WorkoutSession(
            summary = WorkoutSummary(
                id = 0L,
                programId = 1L,
                programName = "Тест",
                dayName = "День 1",
                startedAtMillis = workoutStartMs,
                finishedAtMillis = null,
            ),
            exercises = listOf(exercise),
        )
        val repo = FakeWorkoutsRepository(mapOf(10L to template))
        val sessionId = requireNotNull(runBlocking { repo.startWorkout(10L) })
        return repo to sessionId
    }

    @Test
    fun fullParticipationWeightedPullUps_showsEstimatedLoadAndExpandsFormula() {
        val exercise = WorkoutExercise(
            id = 10L,
            name = "Подтягивания с отягощением",
            type = ExerciseType.WEIGHT_AND_REPS,
            sets = emptyList(),
            recommendedSets = 3,
            snapshot = WorkoutExerciseSnapshot(
                exerciseName = "Подтягивания с отягощением",
                weightRecordingMethod = WeightRecordingMethod.ADDED_WEIGHT,
                bodyWeightParticipation = BodyWeightParticipation.FULL,
            ),
        )
        val (workouts, sessionId) = seedSession(exercise)
        val measurements = FakeBodyMeasurementsRepository()
        runBlocking {
            measurements.saveEntry(
                recordedAtMinuteMillis = workoutStartMs - 2 * dayMs,
                inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 80.0)),
            )
        }

        renderWorkout(workouts, measurements, sessionId) {
            compose.onNodeWithTag("workout-weight-1").performTextReplacement("15")
            compose.waitForIdle()

            compose.onNodeWithTag("workout-estimated-load").assertIsDisplayed()
            compose.onNodeWithText("Расчётная нагрузка 95 кг").assertIsDisplayed()

            // Tap to expand formula
            compose.onNodeWithTag("workout-estimated-load").performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("workout-estimated-load-formula").assertIsDisplayed()
            compose.onNodeWithText("80 кг массы тела + 15 кг отягощения").assertIsDisplayed()
        }
    }

    @Test
    fun assistanceExceedsBodyWeight_allowsLoggingAndShowsExplanation() {
        val exercise = WorkoutExercise(
            id = 11L,
            name = "Подтягивания в гравитроне",
            type = ExerciseType.WEIGHT_AND_REPS,
            sets = emptyList(),
            recommendedSets = 1,
            snapshot = WorkoutExerciseSnapshot(
                exerciseName = "Подтягивания в гравитроне",
                weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
                bodyWeightParticipation = BodyWeightParticipation.FULL,
            ),
        )
        val (workouts, sessionId) = seedSession(exercise)
        val measurements = FakeBodyMeasurementsRepository()
        runBlocking {
            measurements.saveEntry(
                recordedAtMinuteMillis = workoutStartMs - dayMs,
                inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 80.0)),
            )
        }

        renderWorkout(workouts, measurements, sessionId) {
            compose.onNodeWithTag("workout-weight-1").performTextReplacement("85")
            compose.onNodeWithTag("workout-${ExerciseType.WEIGHT_AND_REPS.measureTag}-1").performTextReplacement("10")
            compose.waitForIdle()

            compose.onNodeWithTag("workout-estimated-load-unknown").assertIsDisplayed()
            compose.onNodeWithTag("workout-estimated-load-unknown")
                .assertTextContains("Помощь (85 кг) не меньше массы тела (80 кг)", substring = true)

            // Logging must NOT be blocked
            compose.onNodeWithContentDescription("Записать подход 1").performScrollTo().performClick()
            compose.waitForIdle()

            val updated = runBlocking { workouts.observeWorkout(sessionId).first() }!!
            assertEquals(1, updated.exercises.single().sets.size)
            assertEquals(SetResult.WeightAndReps(85.0, 10), updated.exercises.single().sets.single().result)
            // Explanation stays visible after logging
            compose.onNodeWithTag("workout-estimated-load-unknown").assertIsDisplayed()
        }
    }

    @Test
    fun missingBodyWeight_showsAddPromptAndQuickEntryUpdatesLoadReactively() {
        val exercise = WorkoutExercise(
            id = 12L,
            name = "Подтягивания",
            type = ExerciseType.REPS,
            sets = emptyList(),
            recommendedSets = 3,
            snapshot = WorkoutExerciseSnapshot(
                exerciseName = "Подтягивания",
                bodyWeightParticipation = BodyWeightParticipation.FULL,
            ),
        )
        val (workouts, sessionId) = seedSession(exercise)
        val measurements = FakeBodyMeasurementsRepository()

        renderWorkout(workouts, measurements, sessionId) {
            compose.onNodeWithTag("workout-estimated-load-missing").assertIsDisplayed()
            compose.onNodeWithTag("workout-add-body-weight").assertIsDisplayed()

            // Open quick entry sheet
            compose.onNodeWithTag("workout-add-body-weight").performScrollTo().performClick()
            compose.waitForIdle()

            compose.onNodeWithTag("quick-body-weight-input").assertIsDisplayed()
            compose.onNodeWithTag("quick-body-weight-datetime").assertIsDisplayed()

            compose.onNodeWithTag("quick-body-weight-input").performTextInput("80")
            compose.onNodeWithTag("quick-body-weight-save").performClick()
            compose.waitForIdle()

            // Load appears immediately
            compose.onNodeWithTag("workout-estimated-load").assertIsDisplayed()
            compose.onNodeWithText("Расчётная нагрузка 80 кг").assertIsDisplayed()
        }
    }

    @Test
    fun quickBodyWeightEntryRequiresConfirmationBeforeReplacingTheSameMinute() {
        val exercise = WorkoutExercise(
            id = 14L,
            name = "Подтягивания",
            type = ExerciseType.REPS,
            recommendedSets = 3,
            sets = emptyList(),
            snapshot = WorkoutExerciseSnapshot(
                exerciseName = "Подтягивания",
                bodyWeightParticipation = BodyWeightParticipation.FULL,
            ),
        )
        val (workouts, sessionId) = seedSession(exercise)
        val measurements = FakeBodyMeasurementsRepository()
        runBlocking {
            measurements.saveEntry(
                workoutStartMs,
                listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 75.0)),
            )
        }

        renderWorkout(workouts, measurements, sessionId) { activeWorkout ->
            compose.runOnIdle { activeWorkout.openQuickBodyWeightSheet() }
            compose.onNodeWithTag("quick-body-weight-input").performTextReplacement("80")
            val save = compose.onNodeWithTag("quick-body-weight-save")
            save.performClick()
            compose.onNodeWithText("Заменить существующий замер за эту минуту?").assertIsDisplayed()
            org.junit.Assert.assertEquals(
                75.0,
                runBlocking { measurements.getLatestBodyWeightAtOrBefore(workoutStartMs)?.value },
            )
            save.performClick()
            compose.onNodeWithText("Расчётная нагрузка 80 кг").assertIsDisplayed()
        }
    }

    @Test
    fun staleBodyWeightOver30Days_showsWarningAndQuickUpdateClearsIt() {
        val exercise = WorkoutExercise(
            id = 13L,
            name = "Подтягивания",
            type = ExerciseType.REPS,
            sets = emptyList(),
            recommendedSets = 3,
            snapshot = WorkoutExerciseSnapshot(
                exerciseName = "Подтягивания",
                bodyWeightParticipation = BodyWeightParticipation.FULL,
            ),
        )
        val (workouts, sessionId) = seedSession(exercise)
        val measurements = FakeBodyMeasurementsRepository()
        runBlocking {
            measurements.saveEntry(
                recordedAtMinuteMillis = workoutStartMs - 40 * dayMs,
                inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 75.0)),
            )
        }

        renderWorkout(workouts, measurements, sessionId) {
            compose.onNodeWithText("Расчётная нагрузка 75 кг").assertIsDisplayed()
            compose.onNodeWithTag("workout-body-weight-stale").assertIsDisplayed()
            compose.onNodeWithTag("workout-body-weight-stale").assertTextContains("40 дн. назад", substring = true)
            compose.onNodeWithTag("workout-update-body-weight").assertIsDisplayed()

            // Update via quick sheet
            compose.onNodeWithTag("workout-update-body-weight").performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("quick-body-weight-input").performTextReplacement("80")
            compose.onNodeWithTag("quick-body-weight-save").performClick()
            compose.waitForIdle()

            // Recalculated and staleness warning gone
            compose.onNodeWithText("Расчётная нагрузка 80 кг").assertIsDisplayed()
            compose.onNodeWithTag("workout-body-weight-stale").assertDoesNotExist()
        }
    }
}
