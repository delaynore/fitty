package com.delaynore.fitty.ui.workout

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.NoopWorkoutTimerStore
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkoutCalibrationUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun showsCalibrateChipForEligibleWeightExerciseEvenWithoutPlanTargetAndHidesForOtherTypes() {
        val weightedNoPlan = WorkoutExercise(
            id = 1L,
            name = "Жим гантелей",
            sets = emptyList(),
            recommendedSets = null,
            goal = null,
            catalogExerciseId = "dumbbell-press",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val repsExercise = WorkoutExercise(
            id = 2L,
            name = "Отжимания",
            sets = emptyList(),
            recommendedSets = 3,
            goal = ExerciseGoal.Repetitions(15),
            catalogExerciseId = "push-up",
            type = ExerciseType.REPS,
        )
        renderSession(listOf(weightedNoPlan, repsExercise)) { active, _ ->
            compose.onNodeWithTag("workout-calibrate-chip").assertIsDisplayed()
            compose.onNodeWithText("Подобрать вес").assertIsDisplayed()

            // Open calibration on unset-plan exercise -> soft 8–12 guideline shown.
            compose.onNodeWithTag("workout-calibrate-chip").performClick()
            compose.onNodeWithTag("workout-calibration-sheet").assertIsDisplayed()
            compose.onNodeWithText("Ориентир: 8–12 повт.").assertIsDisplayed()

            // Switch to REPS exercise -> calibration closes and chip is hidden.
            active.selectExercise(1)
            compose.waitForIdle()
            compose.onNodeWithTag("workout-calibration-sheet").assertDoesNotExist()
            compose.onNodeWithTag("workout-calibrate-chip").assertDoesNotExist()
        }
    }

    @Test
    fun hidesChipOnPlannedLightWeekWithHeavyHistoryAndKeepsChipWithLightenedOnlyHistory() {
        val bench = WorkoutExercise(
            id = 1L,
            name = "Жим штанги",
            sets = emptyList(),
            recommendedSets = 3,
            goal = ExerciseGoal.Repetitions(8, 12),
            catalogExerciseId = "barbell-bench",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val row = WorkoutExercise(
            id = 2L,
            name = "Тяга гантели",
            sets = emptyList(),
            recommendedSets = 3,
            goal = ExerciseGoal.Repetitions(8, 12),
            catalogExerciseId = "dumbbell-row",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val day = WorkoutSession(
            WorkoutSummary(0L, "Силовая", "День А", null, programId = 1L, trainingDayId = 10L, weekVariant = WeekVariant.HEAVY),
            listOf(bench, row),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to day))
        runBlocking {
            val lightenedId = requireNotNull(
                workouts.startWorkout(10L, TrainingWeekVariant.HEAVY, SessionLighteningMode.FEWER_SETS),
            )
            workouts.logSet(lightenedId, row, LoggedSet(1, SetResult.WeightAndReps(18.0, 10)))
            workouts.finishWorkout(lightenedId)

            val heavyId = requireNotNull(workouts.startWorkout(10L, TrainingWeekVariant.HEAVY))
            workouts.logSet(heavyId, bench, LoggedSet(1, SetResult.WeightAndReps(60.0, 8)))
            workouts.finishWorkout(heavyId)
        }
        val lightId = requireNotNull(runBlocking { workouts.startWorkout(10L, TrainingWeekVariant.LIGHT) })
        renderExistingSession(workouts, lightId) { active, _ ->
            // Bench has completed heavy normal history -> chip hidden on planned light week.
            compose.onNodeWithTag("workout-calibrate-chip").assertDoesNotExist()

            // Row only had lightened history -> chip stays visible.
            active.selectExercise(1)
            compose.waitForIdle()
            compose.onNodeWithTag("workout-calibrate-chip").assertIsDisplayed()
        }
    }

    @Test
    fun calibrationSheetKeepsHeaderAndRestTimerRingVisibleAndInteractive() {
        val exercise = WorkoutExercise(
            id = 1L,
            name = "Тяга верхнего блока",
            sets = emptyList(),
            recommendedSets = 3,
            goal = ExerciseGoal.Repetitions(6, 10),
            catalogExerciseId = "lat-pulldown",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        renderSession(listOf(exercise)) { active, _ ->
            compose.onNodeWithTag("workout-plan-chip", useUnmergedTree = true).assertIsDisplayed()
            compose.onNodeWithTag("workout-calibrate-chip").performClick()

            compose.onNodeWithTag("workout-calibration-sheet").assertIsDisplayed()
            compose.onNodeWithText("Цель дня: 6–10 повт.").assertIsDisplayed()
            compose.onNodeWithTag("workout-exercise-title").assertIsDisplayed()
            compose.onNodeWithTag("workout-rest-ring").assertIsDisplayed()

            // Tap rest ring while calibration sheet is open -> starts rest timer without closing sheet.
            compose.onNodeWithTag("workout-rest-ring").performClick()
            compose.waitForIdle()
            assertNotNull(active.uiState.value.restDeadlineMillis)
            compose.onNodeWithText("ОТДЫХ").assertIsDisplayed()
            compose.onNodeWithTag("workout-calibration-sheet").assertIsDisplayed()

            // Tap rest ring again -> resets rest timer.
            compose.onNodeWithTag("workout-rest-ring").performClick()
            compose.waitForIdle()
            assertNull(active.uiState.value.restDeadlineMillis)
            compose.onNodeWithText("СТАРТ").assertIsDisplayed()

            // Long-press rest ring while calibration sheet is open -> opens rest settings sheet.
            compose.onNodeWithTag("workout-rest-ring").performTouchInput { longClick() }
            compose.waitForIdle()
            compose.onNodeWithText("Таймер отдыха").assertIsDisplayed()
        }
    }

    @Test
    fun feelOutcomesHandleTooLightTooHeavyReplacementAndJustRightLogging() {
        val exercise = WorkoutExercise(
            id = 1L,
            name = "Жим гантелей",
            sets = emptyList(),
            recommendedSets = 3,
            goal = ExerciseGoal.Repetitions(8, 12),
            catalogExerciseId = "dumbbell-press",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        var replacementRequestedFor: Long? = null
        renderSession(
            exercises = listOf(exercise),
            onOpenReplacement = { replacementRequestedFor = it },
        ) { active, _ ->
            compose.onNodeWithTag("workout-calibrate-chip").performClick()
            compose.onNodeWithTag("workout-calibration-sheet").assertIsDisplayed()

            // Too light shows upward guidance without logging any set.
            compose.onNodeWithTag("calibration-feel-weight").performTextInput("14")
            compose.onNodeWithTag("calibration-feel-reps").performTextInput("12")
            compose.onNodeWithTag("calibration-feel-too-light").performScrollTo().performClick()
            compose.onNodeWithTag("calibration-too-light-callout").performScrollTo().assertIsDisplayed()
            assertTrue(requireNotNull(active.uiState.value.session).exercises.single().sets.isEmpty())

            // Too heavy shows downward guidance and Replace exercise action.
            compose.onNodeWithTag("calibration-feel-too-heavy").performScrollTo().performClick()
            compose.onNodeWithTag("calibration-too-heavy-callout").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("calibration-replace-exercise").performScrollTo().performClick()
            compose.waitForIdle()
            assertEquals(1L, replacementRequestedFor)
            compose.onNodeWithTag("workout-calibration-sheet").assertDoesNotExist()
            assertTrue(requireNotNull(active.uiState.value.session).exercises.single().sets.isEmpty())

            // Re-open calibration: submitting Just right with empty inputs shows validation errors.
            compose.onNodeWithTag("workout-calibrate-chip").performClick()
            compose.onNodeWithTag("calibration-feel-just-right").performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("workout-calibration-sheet").assertIsDisplayed()
            assertTrue(requireNotNull(active.uiState.value.session).exercises.single().sets.isEmpty())

            // Fill valid trial values and tap Just right -> logs set 1, closes sheet, hides chip, starts rest, seeds row 2.
            compose.onNodeWithTag("calibration-feel-weight").performScrollTo().performTextInput("22,5")
            compose.onNodeWithTag("calibration-feel-reps").performScrollTo().performTextInput("10")
            compose.onNodeWithTag("calibration-feel-just-right").performScrollTo().performClick()
            compose.waitForIdle()

            compose.onNodeWithTag("workout-calibration-sheet").assertDoesNotExist()
            compose.onNodeWithTag("workout-calibrate-chip").assertDoesNotExist()
            val updated = requireNotNull(active.uiState.value.session).exercises.single()
            assertEquals(1, updated.sets.size)
            assertEquals(SetResult.WeightAndReps(22.5, 10), updated.sets.single().result)
            assertNotNull(active.uiState.value.restDeadlineMillis)
            val row2Suggestion = requireNotNull(active.uiState.value.suggestionFor(updated, 2))
            assertEquals("22,5", row2Suggestion.weight)
            assertEquals("10", row2Suggestion.measure)
        }
    }

    @Test
    fun closingSheetViaCloseButtonOrScrimDiscardsEphemeralStateWithoutSaving() {
        val exercise = WorkoutExercise(
            id = 1L,
            name = "Жим гантелей",
            sets = emptyList(),
            recommendedSets = 3,
            goal = ExerciseGoal.Repetitions(8, 12),
            catalogExerciseId = "dumbbell-press",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        renderSession(listOf(exercise)) { active, _ ->
            compose.onNodeWithTag("workout-calibrate-chip").performClick()
            compose.onNodeWithTag("calibration-feel-weight").performTextInput("20")
            compose.onNodeWithTag("calibration-close-button").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("workout-calibration-sheet").assertDoesNotExist()
            assertTrue(requireNotNull(active.uiState.value.session).exercises.single().sets.isEmpty())

            // Re-open -> previous trial input was discarded; scrim tap also dismisses.
            compose.onNodeWithTag("workout-calibrate-chip").performClick()
            assertEquals("", active.uiState.value.calibration?.feelWeight)
            compose.onNodeWithTag("workout-calibration-scrim").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("workout-calibration-sheet").assertDoesNotExist()
        }
    }

    @Test
    fun segmentedModeSwitchDefaultsToFeelWithRecommendedBadgeAndKeepsRestRingInteractive() {
        val exercise = WorkoutExercise(
            id = 1L,
            name = "Тяга верхнего блока",
            sets = emptyList(),
            recommendedSets = 3,
            goal = ExerciseGoal.Repetitions(8, 12),
            catalogExerciseId = "lat-pulldown",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        renderSession(listOf(exercise)) { active, _ ->
            compose.onNodeWithTag("workout-calibrate-chip").performClick()
            compose.waitForIdle()

            compose.onNodeWithTag("calibration-mode-feel").assertIsDisplayed().assertIsSelected()
            compose.onNodeWithText("Рек.", useUnmergedTree = true).assertIsDisplayed()
            compose.onNodeWithTag("calibration-mode-rep-max").assertIsDisplayed().assertIsNotSelected()

            // Switch to Rep-max tab -> header and rest timer ring remain visible & interactive.
            compose.onNodeWithTag("calibration-mode-rep-max").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("calibration-mode-rep-max").assertIsSelected()
            compose.onNodeWithTag("calibration-mode-feel").assertIsNotSelected()
            compose.onNodeWithText("Повторения (до 15)", useUnmergedTree = true).assertIsDisplayed()

            compose.onNodeWithTag("workout-exercise-title").assertIsDisplayed()
            compose.onNodeWithTag("workout-rest-ring").assertIsDisplayed().performClick()
            compose.waitForIdle()
            assertNotNull(active.uiState.value.restDeadlineMillis)
            compose.onNodeWithTag("workout-calibration-sheet").assertIsDisplayed()
            compose.onNodeWithTag("workout-rest-ring").performClick()
            compose.waitForIdle()
            assertNull(active.uiState.value.restDeadlineMillis)
        }
    }

    @Test
    fun repMaxBlocksAboveFifteenRepsAndCanSwitchToFeelMode() {
        val exercise = WorkoutExercise(
            id = 1L,
            name = "Жим гантелей",
            sets = emptyList(),
            recommendedSets = 3,
            goal = ExerciseGoal.Repetitions(10),
            catalogExerciseId = "dumbbell-press",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        renderSession(listOf(exercise)) { _, _ ->
            compose.onNodeWithTag("workout-calibrate-chip").performClick()
            compose.onNodeWithTag("calibration-mode-rep-max").performClick()
            compose.waitForIdle()

            compose.onNodeWithTag("calibration-repmax-weight").performTextInput("60")
            compose.onNodeWithTag("calibration-repmax-reps").performTextInput("16")
            compose.waitForIdle()

            compose.onNodeWithTag("calibration-repmax-over-cap-callout").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("calibration-repmax-apply").assertDoesNotExist()

            compose.onNodeWithText("Перейти «По ощущениям»").performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("calibration-mode-feel").assertIsSelected()
            compose.onNodeWithTag("calibration-feel-just-right").performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun repMaxFormulaPickerShowsSevenFormulasWithLivePreviewAndSyncsPreferences() {
        val exercise = WorkoutExercise(
            id = 1L,
            name = "Жим гантелей",
            sets = emptyList(),
            recommendedSets = 3,
            goal = null, // Unset target defaults to 10 reps
            catalogExerciseId = "dumbbell-press",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val preferencesStore = InMemoryWorkoutPreferencesStore()
        renderSession(
            exercises = listOf(exercise),
            preferencesStore = preferencesStore,
        ) { active, _ ->
            compose.onNodeWithTag("workout-calibrate-chip").performClick()
            compose.onNodeWithTag("calibration-mode-rep-max").performClick()
            compose.onNodeWithTag("calibration-repmax-weight").performTextInput("60")
            compose.onNodeWithTag("calibration-repmax-reps").performTextInput("8")
            compose.waitForIdle()

            compose.onNodeWithText("Формула: Эпли", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("1RM ≈ 76 кг · пересчёт под цель + 2", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("≈ 54,29", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("кг × 10", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("округлите к снаряду", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

            // Open inline 7-formula picker.
            compose.onNodeWithTag("calibration-formula-trigger").performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Формула расчёта 1RM").assertIsDisplayed()
            compose.onNodeWithText("Изменение здесь обновит формулу и в Настройках.").assertIsDisplayed()
            OneRmFormula.entries.forEach { formula ->
                compose.onNodeWithTag("calibration-formula-${formula.name}").performScrollTo().assertIsDisplayed()
            }
            compose.onNodeWithText("≈ 51,72 кг", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

            // Select Brzycki -> syncs to preferencesStore and immediately recalculates.
            compose.onNodeWithTag("calibration-formula-BRZYCKI").performScrollTo().performClick()
            compose.waitForIdle()
            assertEquals(OneRmFormula.BRZYCKI, preferencesStore.preferences.value.oneRmFormula)
            assertEquals(OneRmFormula.BRZYCKI, active.uiState.value.oneRmFormula)
            compose.onNodeWithText("Формула: Бжицки", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("≈ 51,72", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun applyingRepMaxEstimatePrefillsRowOneShowsResetSnackbarAndSupportsResetAndSwipeDismiss() {
        val exercise = WorkoutExercise(
            id = 1L,
            name = "Жим гантелей",
            sets = emptyList(),
            recommendedSets = 3,
            goal = null,
            catalogExerciseId = "dumbbell-press",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        renderSession(listOf(exercise)) { active, _ ->
            compose.onNodeWithTag("workout-calibrate-chip").performClick()
            compose.onNodeWithTag("calibration-mode-rep-max").performClick()
            compose.onNodeWithTag("calibration-repmax-weight").performTextInput("60")
            compose.onNodeWithTag("calibration-repmax-reps").performTextInput("8")
            compose.waitForIdle()

            compose.onNodeWithTag("calibration-repmax-apply").performScrollTo().performClick()
            compose.waitForIdle()

            // Sheet closes, no set logged to repository, row 1 receives calibrated suggestion, snackbar shown.
            compose.onNodeWithTag("workout-calibration-sheet").assertDoesNotExist()
            val updated = requireNotNull(active.uiState.value.session).exercises.single()
            assertTrue(updated.sets.isEmpty())
            val row1Suggestion = requireNotNull(active.uiState.value.suggestionFor(updated, 1))
            assertEquals("54,29", row1Suggestion.weight)
            assertEquals("10", row1Suggestion.measure)
            compose.onNodeWithTag("calibration-estimate-snackbar").assertIsDisplayed()
            compose.onNodeWithText("Ориентир ≈ 54,29 кг × 10 в подходе 1 · замер не записан").assertIsDisplayed()
            compose.onNodeWithText("Сбросить").assertIsDisplayed()

            // Tap Сбросить -> clears row 1 suggestion, dismisses snackbar, reopens Rep-max tab with preserved inputs.
            compose.onNodeWithText("Сбросить").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("calibration-estimate-snackbar").assertDoesNotExist()
            assertNull(active.uiState.value.suggestionFor(updated, 1))
            compose.onNodeWithTag("workout-calibration-sheet").assertIsDisplayed()
            compose.onNodeWithTag("calibration-mode-rep-max").assertIsSelected()
            assertEquals("60", active.uiState.value.calibration?.repMaxWeight)
            assertEquals("8", active.uiState.value.calibration?.repMaxReps)

            // Re-apply and swipe down snackbar -> dismisses snackbar while keeping row 1 suggestion.
            compose.onNodeWithTag("calibration-repmax-apply").performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("calibration-estimate-snackbar").assertIsDisplayed()
            compose.onNodeWithTag("calibration-estimate-snackbar").performTouchInput { swipeDown() }
            compose.waitForIdle()
            compose.onNodeWithTag("calibration-estimate-snackbar").assertDoesNotExist()
            assertEquals("54,29", active.uiState.value.suggestionFor(updated, 1)?.weight)
        }
    }

    @Test
    fun calibrationGuidelineAndRepMaxEstimateFollowEffectiveGoalUnderEasierSets() {
        val exercise = WorkoutExercise(
            id = 1L,
            name = "Жим гантелей",
            sets = emptyList(),
            recommendedSets = 3,
            goal = ExerciseGoal.Repetitions(8, 12),
            catalogExerciseId = "dumbbell-press",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val session = WorkoutSession(
            WorkoutSummary(0L, "Силовая", "День А", null, programId = 1L, trainingDayId = 10L),
            listOf(exercise),
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to session))
        val id = requireNotNull(
            runBlocking { workouts.startWorkout(10L, activeLighteningMode = SessionLighteningMode.EASIER_SETS) },
        )

        renderExistingSession(workouts, id) { _, _ ->
            compose.onNodeWithText("3 × 6–10").assertIsDisplayed()
            compose.onNodeWithTag("workout-calibrate-chip").performClick()
            compose.waitForIdle()

            compose.onNodeWithText("Цель дня: 6–10 повт.").assertIsDisplayed()
            compose.onNodeWithTag("calibration-mode-rep-max").performClick()
            compose.onNodeWithTag("calibration-repmax-weight").performTextInput("60")
            compose.onNodeWithTag("calibration-repmax-reps").performTextInput("8")
            compose.waitForIdle()

            compose.onNodeWithText("≈ 54,29", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("кг × 10", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        }
    }

    private fun renderSession(
        exercises: List<WorkoutExercise>,
        onOpenReplacement: (Long) -> Unit = {},
        preferencesStore: InMemoryWorkoutPreferencesStore = InMemoryWorkoutPreferencesStore(),
        assertions: (ActiveWorkoutState, Long) -> Unit,
    ) {
        val session = WorkoutSession(
            WorkoutSummary(0L, "Силовая", "День А", null, programId = 1L, trainingDayId = 10L),
            exercises,
        )
        val workouts = FakeWorkoutsRepository(mapOf(10L to session))
        val id = requireNotNull(runBlocking { workouts.startWorkout(10L) })
        renderExistingSession(workouts, id, onOpenReplacement, preferencesStore, assertions)
    }

    private fun renderExistingSession(
        workouts: FakeWorkoutsRepository,
        sessionId: Long,
        onOpenReplacement: (Long) -> Unit = {},
        preferencesStore: InMemoryWorkoutPreferencesStore = InMemoryWorkoutPreferencesStore(),
        assertions: (ActiveWorkoutState, Long) -> Unit,
    ) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            val active = ActiveWorkoutState(
                workouts,
                -1,
                { 10_000L },
                NoTimerSignals,
                scope,
                NoopWorkoutTimerStore,
                preferencesStore,
            )
            compose.setContent {
                FittyTheme {
                    WorkoutScreen(
                        id = sessionId,
                        activeWorkout = active,
                        onBack = {},
                        onOpenReplacement = onOpenReplacement,
                        onFinished = {},
                    )
                }
            }
            compose.waitForIdle()
            assertions(active, sessionId)
        } finally {
            scope.cancel()
        }
    }

    private object NoTimerSignals : SetTimerSignalScheduler {
        override fun schedule(token: String, workoutId: Long, deadlineMillis: Long) = true
        override fun cancel(token: String) = Unit
        override fun cancelWorkout(workoutId: Long) = Unit
    }
}
