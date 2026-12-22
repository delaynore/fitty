package com.delaynore.fitty.ui.workout

import android.content.Context
import android.os.VibratorManager
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.NoopWorkoutTimerStore
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w390dp-h844dp")
class WorkoutPreliminaryRecordUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @After
    fun resetAnimatorScale() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }

    @Test
    fun prTrophyAppearsWithoutModalOrStoppingRestTimerAndSheetPreservesTimerAndDraft() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        val workouts = runBlocking { seededRepository(100.0, 5) }
        val id = requireNotNull(runBlocking { workouts.startWorkout(10L) })
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restAutoStart = true, celebrateAchievements = true))
        val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator
        val shadowVibrator = shadowOf(vibrator)
        shadowVibrator.setHasVibrator(true)
        vibrator.cancel()

        renderWorkout(workouts, id, prefs) { active ->
            compose.onNodeWithTag("workout-weight-1").performTextReplacement("105")
            compose.onNodeWithTag("workout-repetitions-1").performTextReplacement("5")
            compose.onNodeWithTag("workout-log-set-1").performClick()
            compose.waitUntil(timeoutMillis = 5_000) {
                active.uiState.value.pendingEvent == null &&
                    compose.onAllNodes(androidx.compose.ui.test.hasTestTag("workout-set-pr-badge-1")).fetchSemanticsNodes().isNotEmpty()
            }

            // Trophy appears inline, vibration fires, no modal sheet auto-opens, rest timer is running!
            val activity = context
            assertTrue(
                "isSystemAnimationEnabled=${com.delaynore.fitty.platform.workout.isSystemAnimationEnabled(activity)} " +
                    "isVibrating=${shadowVibrator.isVibrating} " +
                    "hasVibrator=${vibrator.hasVibrator()} " +
                    "celebrate=${active.uiState.value.celebrateAchievements} " +
                    "ms=${shadowVibrator.milliseconds}",
                shadowVibrator.isVibrating || shadowVibrator.milliseconds > 0L,
            )
            compose.onNodeWithTag("workout-set-pr-badge-1").assertIsDisplayed()
            compose.onNodeWithTag("workout-pr-detail-sheet").assertDoesNotExist()
            val deadlineBeforeSheet = requireNotNull(active.uiState.value.restDeadlineMillis)

            // Type a draft on row 2 before opening the trophy sheet.
            compose.onNodeWithTag("workout-weight-2").performTextReplacement("107.5")

            // Tap trophy -> details sheet opens showing updated metrics & previous best.
            compose.onNodeWithTag("workout-set-pr-badge-1").performClick()
            compose.onNodeWithTag("workout-pr-detail-sheet").assertIsDisplayed()
            compose.onNodeWithText("Предварительный рекорд").assertIsDisplayed()
            compose.onNodeWithText("Макс. вес").assertIsDisplayed()
            assertTrue(compose.onAllNodes(hasText("105 кг")).fetchSemanticsNodes().isNotEmpty())
            assertTrue(compose.onAllNodes(hasText("100 кг")).fetchSemanticsNodes().isNotEmpty())
            compose.onNodeWithText("Макс. вес на 5 повт.").performScrollTo().assertIsDisplayed()

            // Rest timer deadline is unchanged (never paused or reset).
            assertEquals(deadlineBeforeSheet, active.uiState.value.restDeadlineMillis)

            // Close sheet -> draft text on row 2 is still preserved!
            compose.onNodeWithTag("workout-pr-detail-close").performScrollTo().performClick()
            compose.onNodeWithTag("workout-pr-detail-sheet").assertDoesNotExist()
            compose.onNodeWithTag("workout-weight-2").assertTextContains("107.5")
        }
    }

    @Test
    fun matchedRecordShowsStaticLabelWithoutVibrationAndEditingDownRemovesTrophy() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        val workouts = runBlocking { seededRepository(100.0, 5) }
        val id = requireNotNull(runBlocking { workouts.startWorkout(10L) })
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restAutoStart = false, celebrateAchievements = true))
        val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator
        val shadowVibrator = shadowOf(vibrator)
        shadowVibrator.setHasVibrator(true)
        vibrator.cancel()

        renderWorkout(workouts, id, prefs) {
            // Log matched set (100 x 5) -> static "Повтор рекорда", no trophy, no vibration.
            compose.onNodeWithTag("workout-weight-1").performTextReplacement("100")
            compose.onNodeWithTag("workout-repetitions-1").performTextReplacement("5")
            compose.onNodeWithTag("workout-log-set-1").performClick()
            compose.waitForIdle()

            compose.onNodeWithTag("workout-set-pr-badge-1").assertDoesNotExist()
            compose.onNodeWithTag("workout-set-pr-matched-1").assertIsDisplayed()
            compose.onNodeWithText("Повтор рекорда").assertIsDisplayed()
            assertFalse(shadowVibrator.isVibrating)

            // Edit set up to 110 x 5 -> trophy appears.
            compose.onNodeWithContentDescription("Изменить подход 1").performClick()
            compose.onNodeWithTag("workout-edit-weight").performTextReplacement("110")
            compose.onNodeWithText("Сохранить").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("workout-set-pr-badge-1").assertIsDisplayed()

            // Edit set down to 80 x 5 -> trophy disappears immediately.
            compose.onNodeWithContentDescription("Изменить подход 1").performClick()
            compose.onNodeWithTag("workout-edit-weight").performTextReplacement("80")
            compose.onNodeWithText("Сохранить").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("workout-set-pr-badge-1").assertDoesNotExist()
            compose.onNodeWithTag("workout-set-pr-matched-1").assertDoesNotExist()
        }
    }

    @Test
    fun disablingCelebrateAchievementsKeepsTrophyAndSheetWithoutVibration() {
        val workouts = runBlocking { seededRepository(100.0, 5) }
        val id = requireNotNull(runBlocking { workouts.startWorkout(10L) })
        val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator
        val shadowVibrator = shadowOf(vibrator)
        shadowVibrator.setHasVibrator(true)
        vibrator.cancel()

        val prefsDisabled = InMemoryWorkoutPreferencesStore(
            WorkoutPreferences(restAutoStart = false, celebrateAchievements = false),
        )
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        renderWorkout(workouts, id, prefsDisabled) {
            compose.onNodeWithTag("workout-weight-1").performTextReplacement("110")
            compose.onNodeWithTag("workout-repetitions-1").performTextReplacement("5")
            compose.onNodeWithTag("workout-log-set-1").performClick()
            compose.waitForIdle()

            assertFalse(shadowVibrator.isVibrating)
            compose.onNodeWithTag("workout-set-pr-badge-1").assertIsDisplayed().performClick()
            compose.onNodeWithTag("workout-pr-detail-sheet").assertIsDisplayed()
            compose.onNodeWithTag("workout-pr-detail-close").performClick()
        }
    }

    @Test
    fun zeroAnimatorScaleKeepsTrophyAndSheetWithoutVibrationInCompose() {
        val workouts = runBlocking { seededRepository(100.0, 5) }
        val id = requireNotNull(runBlocking { workouts.startWorkout(10L) })
        val prefsEnabled = InMemoryWorkoutPreferencesStore(
            WorkoutPreferences(restAutoStart = false, celebrateAchievements = true),
        )
        val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator
        val shadowVibrator = shadowOf(vibrator)
        shadowVibrator.setHasVibrator(true)
        vibrator.cancel()
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)

        renderWorkout(workouts, id, prefsEnabled) {
            compose.onNodeWithTag("workout-weight-1").performTextReplacement("115")
            compose.onNodeWithTag("workout-repetitions-1").performTextReplacement("5")
            compose.onNodeWithTag("workout-log-set-1").performClick()
            compose.waitForIdle()

            assertFalse(shadowVibrator.isVibrating)
            compose.onNodeWithTag("workout-set-pr-badge-1").assertIsDisplayed().performClick()
            compose.onNodeWithTag("workout-pr-detail-sheet").assertIsDisplayed()
            compose.onNodeWithTag("workout-pr-detail-close").performClick()
        }
    }

    @Test
    fun firstComparableWorkoutShowsNoTrophiesEvenWithIncreasingWeights() {
        val workouts = FakeWorkoutsRepository(mapOf(10L to dayTemplate()))
        val id = requireNotNull(runBlocking { workouts.startWorkout(10L) })
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(restAutoStart = false, celebrateAchievements = true))

        renderWorkout(workouts, id, prefs) {
            compose.onNodeWithTag("workout-weight-1").performTextReplacement("60")
            compose.onNodeWithTag("workout-repetitions-1").performTextReplacement("10")
            compose.onNodeWithTag("workout-log-set-1").performClick()
            compose.waitForIdle()

            compose.onNodeWithTag("workout-weight-2").performTextReplacement("80")
            compose.onNodeWithTag("workout-repetitions-2").performTextReplacement("8")
            compose.onNodeWithTag("workout-log-set-2").performClick()
            compose.waitForIdle()

            compose.onNodeWithTag("workout-set-pr-badge-1").assertDoesNotExist()
            compose.onNodeWithTag("workout-set-pr-badge-2").assertDoesNotExist()
            compose.onNodeWithTag("workout-set-pr-matched-1").assertDoesNotExist()
            compose.onNodeWithTag("workout-set-pr-matched-2").assertDoesNotExist()
        }
    }

    private fun renderWorkout(
        workouts: FakeWorkoutsRepository,
        sessionId: Long,
        prefs: InMemoryWorkoutPreferencesStore,
        testBody: (ActiveWorkoutState) -> Unit,
    ) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        var nowMs = 1_000L
        val active = ActiveWorkoutState(
            workouts = workouts,
            bootCount = 1,
            timerClock = { nowMs },
            setTimerSignals = NoTimerSignals,
            scope = scope,
            timerStore = NoopWorkoutTimerStore,
            preferencesStore = prefs,
        )
        try {
            compose.setContent {
                FittyTheme {
                    WorkoutScreen(
                        id = sessionId,
                        activeWorkout = active,
                        onBack = {},
                        onFinished = {},
                    )
                }
            }
            compose.waitForIdle()
            nowMs = 2_000L
            testBody(active)
        } finally {
            scope.cancel()
        }
    }

    private suspend fun seededRepository(historyWeightKg: Double, historyReps: Int): FakeWorkoutsRepository {
        val workouts = FakeWorkoutsRepository(mapOf(10L to dayTemplate()))
        val completedId = requireNotNull(workouts.startWorkout(10L))
        val ex = requireNotNull(workouts.observeWorkout(completedId).first()).exercises.single()
        assertTrue(workouts.logSet(completedId, ex, LoggedSet(1, SetResult.WeightAndReps(historyWeightKg, historyReps))))
        assertTrue(workouts.finishWorkout(completedId))
        return workouts
    }

    private fun dayTemplate() = WorkoutSession(
        summary = WorkoutSummary(
            id = 0L,
            programName = "Силовая",
            dayName = "День А",
            finishedAtMillis = null,
            programId = 1L,
            trainingDayId = 10L,
            weekVariant = WeekVariant.REGULAR,
        ),
        exercises = listOf(
            WorkoutExercise(
                id = 1L,
                name = "Жим штанги",
                sets = emptyList(),
                recommendedSets = 3,
                goal = ExerciseGoal.Repetitions(5, 10),
                catalogExerciseId = "barbell-bench",
                catalogVariantId = "barbell-bench:base",
                type = ExerciseType.WEIGHT_AND_REPS,
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = "Жим штанги",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                ),
            ),
        ),
    )

    private object NoTimerSignals : SetTimerSignalScheduler {
        override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
        override fun cancel(token: String) = Unit
        override fun cancelWorkout(workoutId: Long) = Unit
    }
}
