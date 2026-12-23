package com.delaynore.fitty.ui.workout

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseCatalogRepository
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.domain.DistanceUnit
import com.delaynore.fitty.domain.PreliminarySetPr
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.formatResult
import com.delaynore.fitty.platform.achievements.areSystemAnimationsEnabled
import com.delaynore.fitty.platform.achievements.triggerAchievementVibration
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.RestTimerSettingsSheet
import com.delaynore.fitty.ui.SetFields
import com.delaynore.fitty.ui.UiEventEffect
import com.delaynore.fitty.ui.hasWeightField
import com.delaynore.fitty.ui.measureTag
import kotlinx.coroutines.delay

private class WorkoutCallbacks(
    val remainingRestMillis: (Long) -> Long,
    val setTimerNowMillis: () -> Long,
    val onStartRest: () -> Unit,
    val onResetRest: () -> Unit,
    val onAdjustRest: (Int) -> Unit,
    val onSelectRestDefaultSeconds: (Int) -> Unit,
    val onStepRestDefaultSeconds: (Int) -> Unit,
    val onRestAutoStartChange: (Boolean) -> Unit,
    val onSetDistanceUnit: (WorkoutExercise, DistanceUnit) -> Unit,
    val onQuickAdjustMeasure: (WorkoutExercise, Int, Double) -> Unit,
    val onStepSessionDurationTarget: (WorkoutExercise, Int) -> Unit,
    val onExpireRest: (Long) -> Unit,
    val onClearFocusRequest: () -> Unit,
    val onStartSetTimer: (Long, Int) -> Unit,
    val onStopSetTimer: (String) -> Unit,
    val onDeleteRow: (WorkoutExercise, Int, Int, Boolean) -> Unit,
    val onChangeDraft: (WorkoutExercise, Int, SetInputField, String) -> Unit,
    val onClearDraftInput: (WorkoutExercise, Int) -> Unit = { _, _ -> },
    val onClearLoggedSet: (WorkoutExercise, Int) -> Unit = { _, _ -> },
    val onLogSet: (WorkoutExercise, Int) -> Unit,
    val onOpenSetEditor: (WorkoutExercise, Int, LoggedSet) -> Unit,
    val onAddSetRow: (Long, Int) -> Unit,
    val onRestoreRow: (RemovedWorkoutRow) -> Unit,
    val onSelectExercise: (Int) -> Unit,
    val onOpenFinishWarning: (WorkoutFinishCheck.NeedsWarning) -> Unit,
    val onDismissFinishWarning: () -> Unit,
    val onOpenCancelConfirm: () -> Unit,
    val onDismissCancelConfirm: () -> Unit,
    val onFinish: () -> Unit,
    val onCancelWorkout: () -> Unit,
    val onChangeSetEdit: (SetInputField, String) -> Unit,
    val onCloseSetEditor: () -> Unit,
    val onSaveSetEdit: () -> Unit,
    val onBack: () -> Unit,
    val onOpenReplacement: (Long) -> Unit,
    val onRevertReplacement: (Long) -> Unit,
    val onSetLighteningMode: (SessionLighteningMode?) -> Unit,
    val onDismissProgressionPrompt: (Long) -> Unit,
    val onSetDurationManualMode: (Boolean) -> Unit = {},
    val onOpenWeightCalculator: (WorkoutExercise, Int) -> Unit = { _, _ -> },
    val onOpenSetEditWeightCalculator: (WorkoutExercise) -> Unit = {},
    val onCloseWeightCalculator: () -> Unit = {},
    val onSelectCalculatorBasePreset: (Double) -> Unit = {},
    val onChangeCalculatorBase: (String) -> Unit = {},
    val onChangeCalculatorPerSide: (String) -> Unit = {},
    val onToggleCalculatorPlatesOnly: (Boolean) -> Unit = {},
    val onApplyWeightCalculator: () -> Unit = {},
    val onSetExercisePlatesOnlyMode: (WorkoutExercise, Boolean) -> Unit = { _, _ -> },
    val onOpenQuickBodyWeight: () -> Unit = {},
    val onCloseQuickBodyWeight: () -> Unit = {},
    val onChangeQuickBodyWeightText: (String) -> Unit = {},
    val onChangeQuickBodyWeightMinute: (Long) -> Unit = {},
    val onSaveQuickBodyWeight: () -> Unit = {},
    val calibration: WorkoutCalibrationCallbacks,
)

@Composable
internal fun WorkoutScreen(
    id: Long,
    activeWorkout: ActiveWorkoutState,
    onBack: () -> Unit,
    onOpenReplacement: (Long) -> Unit = {},
    onFinished: () -> Unit,
    catalog: ExerciseCatalogRepository? = null,
) {
    LaunchedEffect(activeWorkout, id) { activeWorkout.open(id) }
    val context = LocalContext.current
    var askedNotificationPermission by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* Graceful degradation: timers & sound keep working if denied. */ }
    val requestNotificationPermissionIfNeeded: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 33 && !askedNotificationPermission) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                askedNotificationPermission = true
                try {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } catch (_: Exception) {
                }
            }
        }
    }
    val state by activeWorkout.uiState.collectAsStateWithLifecycle()
    val catalogExercises = catalog?.allExercises?.collectAsStateWithLifecycle(emptyList())?.value.orEmpty()
    val current = state.takeIf { it.sessionId == id } ?: WorkoutUiState()
    BackHandler(enabled = current.saving) {}
    val workout = current.session
    val finished = !current.saving && workout?.summary?.finishedAtMillis != null
    val missing = current.sessionLoaded && !current.saving && workout == null
    val currentOnFinished by rememberUpdatedState(onFinished)
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(id, finished, missing) {
        when {
            finished -> currentOnFinished()
            missing -> currentOnBack()
        }
    }
    var prCelebrationTrigger by remember { mutableStateOf<WorkoutEvent.PreliminaryPrCelebrated?>(null) }
    UiEventEffect(current.pendingEvent, activeWorkout::consumeEvent) { event ->
        when (event) {
            is WorkoutEvent.Finished -> if (event.sessionId == id) currentOnFinished()
            is WorkoutEvent.Cancelled -> if (event.sessionId == id) currentOnBack()
            is WorkoutEvent.PreliminaryPrCelebrated -> {
                if (current.celebrateAchievementsEnabled && areSystemAnimationsEnabled(context)) {
                    triggerAchievementVibration(context)
                    prCelebrationTrigger = event
                }
            }
        }
    }
    val exercise = workout?.exercises?.getOrNull(current.exerciseIndex)
    val catalogExercise = remember(catalogExercises, exercise?.catalogExerciseId) {
        val cid = exercise?.catalogExerciseId ?: return@remember null
        catalogExercises.firstOrNull { it.id == cid }
    }
    val callbacks = WorkoutCallbacks(
        remainingRestMillis = activeWorkout::remainingRestMillis,
        setTimerNowMillis = activeWorkout::setTimerNowMillis,
        onStartRest = {
            requestNotificationPermissionIfNeeded()
            activeWorkout.startRestTimer()
        },
        onResetRest = activeWorkout::resetRestTimer,
        onAdjustRest = activeWorkout::adjustRestTimer,
        onSelectRestDefaultSeconds = activeWorkout::setRestDefaultSeconds,
        onStepRestDefaultSeconds = activeWorkout::stepRestDefaultSeconds,
        onRestAutoStartChange = activeWorkout::setRestAutoStart,
        onSetDistanceUnit = activeWorkout::setDistanceUnit,
        onQuickAdjustMeasure = activeWorkout::quickAdjustMeasure,
        onStepSessionDurationTarget = activeWorkout::stepSessionDurationTarget,
        onExpireRest = activeWorkout::expireRestTimer,
        onClearFocusRequest = activeWorkout::clearFocusRequest,
        onStartSetTimer = { exerciseId, position ->
            requestNotificationPermissionIfNeeded()
            activeWorkout.startSetTimer(id, exerciseId, position)
        },
        onStopSetTimer = activeWorkout::stopSetTimer,
        onDeleteRow = { currentExercise, position, number, logged ->
            activeWorkout.deleteRow(id, currentExercise, position, number, logged)
        },
        onChangeDraft = activeWorkout::changeDraft,
        onClearDraftInput = activeWorkout::clearDraftInput,
        onClearLoggedSet = { currentExercise, position ->
            activeWorkout.clearLoggedSet(id, currentExercise, position)
        },
        onLogSet = { currentExercise, position ->
            if (current.restAutoStart) requestNotificationPermissionIfNeeded()
            activeWorkout.logSet(id, currentExercise, position)
        },
        onOpenSetEditor = activeWorkout::openSetEditor,
        onAddSetRow = activeWorkout::addSetRow,
        onRestoreRow = { activeWorkout.restoreRow(id, it) },
        onSelectExercise = activeWorkout::selectExercise,
        onOpenFinishWarning = activeWorkout::openFinishWarning,
        onDismissFinishWarning = activeWorkout::dismissFinishWarning,
        onOpenCancelConfirm = activeWorkout::openCancelConfirm,
        onDismissCancelConfirm = activeWorkout::dismissCancelConfirm,
        onFinish = { activeWorkout.finish(id) },
        onCancelWorkout = { activeWorkout.cancel(id) },
        onChangeSetEdit = activeWorkout::changeSetEdit,
        onCloseSetEditor = activeWorkout::closeSetEditor,
        onSaveSetEdit = { activeWorkout.saveSetEdit(id) },
        onBack = onBack,
        onOpenReplacement = onOpenReplacement,
        onRevertReplacement = activeWorkout::revertExercise,
        onSetLighteningMode = { mode -> activeWorkout.setLighteningMode(id, mode) },
        onDismissProgressionPrompt = activeWorkout::dismissProgressionPrompt,
        onSetDurationManualMode = activeWorkout::setDurationManualMode,
        onOpenWeightCalculator = activeWorkout::openWeightCalculator,
        onOpenSetEditWeightCalculator = activeWorkout::openWeightCalculatorForSetEdit,
        onCloseWeightCalculator = activeWorkout::closeWeightCalculator,
        onSelectCalculatorBasePreset = activeWorkout::selectCalculatorBasePreset,
        onChangeCalculatorBase = activeWorkout::changeCalculatorBase,
        onChangeCalculatorPerSide = activeWorkout::changeCalculatorPerSide,
        onToggleCalculatorPlatesOnly = activeWorkout::toggleCalculatorPlatesOnly,
        onApplyWeightCalculator = { activeWorkout.applyWeightCalculator(id) },
        onSetExercisePlatesOnlyMode = { currentExercise, platesOnly ->
            activeWorkout.setExercisePlatesOnlyMode(id, currentExercise, platesOnly)
        },
        onOpenQuickBodyWeight = activeWorkout::openQuickBodyWeightSheet,
        onCloseQuickBodyWeight = activeWorkout::closeQuickBodyWeightSheet,
        onChangeQuickBodyWeightText = activeWorkout::updateQuickBodyWeightText,
        onChangeQuickBodyWeightMinute = activeWorkout::updateQuickBodyWeightMinute,
        onSaveQuickBodyWeight = activeWorkout::saveQuickBodyWeight,
        calibration = WorkoutCalibrationCallbacks(
            onOpen = activeWorkout::openCalibration,
            onClose = activeWorkout::closeCalibration,
            onSelectMode = activeWorkout::selectCalibrationMode,
            onFeelWeightChange = activeWorkout::changeCalibrationFeelWeight,
            onFeelRepsChange = activeWorkout::changeCalibrationFeelReps,
            onFeelTooLight = activeWorkout::selectCalibrationFeelTooLight,
            onFeelTooHeavy = activeWorkout::selectCalibrationFeelTooHeavy,
            onFeelJustRight = { currentExercise ->
                if (current.restAutoStart) requestNotificationPermissionIfNeeded()
                activeWorkout.submitCalibrationFeelJustRight(id, currentExercise)
            },
            onRepMaxWeightChange = activeWorkout::changeCalibrationRepMaxWeight,
            onRepMaxRepsChange = activeWorkout::changeCalibrationRepMaxReps,
            onOpenFormulaPicker = activeWorkout::openCalibrationFormulaPicker,
            onCloseFormulaPicker = activeWorkout::closeCalibrationFormulaPicker,
            onSelectFormula = activeWorkout::setOneRmFormula,
            onApplyRepMaxEstimate = activeWorkout::submitCalibrationRepMaxEstimate,
            onResetEstimate = activeWorkout::resetCalibrationEstimate,
            onDismissSnackbar = activeWorkout::dismissCalibrationSnackbar,
        ),
    )
    WorkoutContent(
        uiState = current,
        exercise = exercise,
        catalogExercise = catalogExercise,
        callbacks = callbacks,
        prCelebrationTrigger = prCelebrationTrigger,
    )
}

@Composable
private fun WorkoutContent(
    uiState: WorkoutUiState,
    exercise: WorkoutExercise?,
    catalogExercise: CatalogExercise?,
    callbacks: WorkoutCallbacks,
    prCelebrationTrigger: WorkoutEvent.PreliminaryPrCelebrated? = null,
) {
    val workout = uiState.session
    val finishCheck = uiState.evaluateFinish()
    val timer = uiState.setTimer
    val restDeadlineMillis = uiState.restDeadlineMillis

    var showExercises by remember { mutableStateOf(false) }
    var showTechnique by remember { mutableStateOf(false) }
    var showRestSettings by remember { mutableStateOf(false) }
    var showFinishZero by remember { mutableStateOf(false) }
    var showLighten by remember { mutableStateOf(false) }
    var showProgressionPromptDetail by remember { mutableStateOf(false) }
    var selectedPrDetails by remember { mutableStateOf<PreliminarySetPr?>(null) }
    var prPulseTarget by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    val context = LocalContext.current
    val animationsAllowed = remember(context) { areSystemAnimationsEnabled(context) }
    LaunchedEffect(prCelebrationTrigger?.token) {
        val trigger = prCelebrationTrigger ?: return@LaunchedEffect
        prPulseTarget = trigger.exerciseId to trigger.position
        delay(650L)
        if (prPulseTarget == (trigger.exerciseId to trigger.position)) {
            prPulseTarget = null
        }
    }
    val focus = LocalFocusManager.current
    val triggerFinish: () -> Unit = {
        focus.clearFocus()
        showExercises = false
        when (finishCheck) {
            WorkoutFinishCheck.ZeroSets -> showFinishZero = true
            is WorkoutFinishCheck.NeedsWarning -> callbacks.onOpenFinishWarning(finishCheck)
            WorkoutFinishCheck.Ready -> callbacks.onFinish()
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnExpireRest by rememberUpdatedState(callbacks.onExpireRest)
    val currentRemainingRestMillis by rememberUpdatedState(callbacks.remainingRestMillis)
    var remainingRestMillisValue by remember(restDeadlineMillis) {
        mutableLongStateOf(restDeadlineMillis?.let(currentRemainingRestMillis) ?: 0L)
    }
    LaunchedEffect(restDeadlineMillis, lifecycle) {
        if (restDeadlineMillis == null) {
            remainingRestMillisValue = 0L
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            remainingRestMillisValue = currentRemainingRestMillis(restDeadlineMillis)
            while (remainingRestMillisValue > 0L) {
                val nextTickDelay = ((remainingRestMillisValue - 1L) % 1_000L) + 1L
                delay(nextTickDelay)
                remainingRestMillisValue = currentRemainingRestMillis(restDeadlineMillis)
            }
            currentOnExpireRest(restDeadlineMillis)
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (workout == null || exercise == null) {
            PageHeader("Тренировка", callbacks.onBack)
            CircularProgressIndicator(Modifier.padding(20.dp))
        } else {
            val catalogId = exercise.catalogExerciseId
            val hideRestRing = timer?.matches(exercise) == true
            val effectiveTarget = uiState.effectiveTarget(exercise)
            val rows = uiState.rows(exercise.id)
            val distanceUnit = uiState.distanceUnitFor(exercise)
            val sessionDurationTargetSeconds = uiState.sessionDurationTargetFor(exercise)
            val activeCalibration = uiState.calibration?.takeIf { it.exerciseId == exercise.id }
            val activeProgressionPrompt = uiState.activeProgressionPrompt(exercise)
            WorkoutHeader(
                exercise = exercise,
                weekVariant = workout.summary.weekVariant,
                activeLighteningMode = uiState.activeLighteningMode,
                isLightened = uiState.isSessionLightened,
                effectiveTarget = effectiveTarget,
                showEaseHintNote = !(exercise.type == ExerciseType.DURATION && hideRestRing),
                progressionPrompt = activeProgressionPrompt,
                variantReferenceHint = uiState.variantReferenceHints[exercise.id],
                onOpenProgressionPrompt = {
                    focus.clearFocus()
                    showProgressionPromptDetail = true
                },
                onDismissProgressionPrompt = {
                    showProgressionPromptDetail = false
                    callbacks.onDismissProgressionPrompt(exercise.id)
                },
                saving = uiState.saving,
                remainingRestMillis = remainingRestMillisValue,
                restDeadlineMillis = restDeadlineMillis,
                remainingRestMillisNow = callbacks.remainingRestMillis,
                restTotalDurationMillis = uiState.restTotalDurationMillis,
                restDefaultSeconds = uiState.restDefaultSeconds,
                pulseTrigger = uiState.restGuardArmed?.takeIf { it.exerciseId == exercise.id }?.armedAtMillis,
                showRestRing = !hideRestRing,
                showCalibrateChip = uiState.canCalibrate(exercise),
                onOpenCalibration = {
                    focus.clearFocus()
                    callbacks.calibration.onOpen(exercise)
                },
                onOpenTechnique = {
                    focus.clearFocus()
                    showTechnique = true
                },
                onOpenLighten = {
                    focus.clearFocus()
                    showLighten = true
                },
                onStartRest = callbacks.onStartRest,
                onResetRest = callbacks.onResetRest,
                onLongPressRest = {
                    focus.clearFocus()
                    showRestSettings = true
                },
                onBack = callbacks.onBack,
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Column(Modifier.fillMaxSize()) {
                    key(workout.summary.id, exercise.id, catalogId) {
                        val measuredIndex = workout.exercises.indexOfFirst { current -> timer?.matches(current) == true }
                        val measuredExercise = workout.exercises.getOrNull(measuredIndex)
                        WorkoutSetList(
                            exercise = exercise,
                            effectiveTarget = effectiveTarget,
                            measuredExercise = measuredExercise,
                            measuredExerciseIndex = measuredIndex,
                            rows = rows,
                            timer = timer,
                            savedPosition = uiState.savedPosition,
                            saving = uiState.saving,
                            distanceUnit = distanceUnit,
                            durationMode = if (uiState.durationManualMode) DurationEntryMode.Manual else DurationEntryMode.Auto,
                            sessionDurationTargetSeconds = sessionDurationTargetSeconds,
                            suggestionFor = { position -> uiState.suggestionFor(exercise, position) },
                            restGuardActive = remainingRestMillisValue > 0L,
                            restGuardArmed = uiState.restGuardArmed?.takeIf { it.exerciseId == exercise.id },
                            remainingRestMillis = remainingRestMillisValue,
                            setTimerNowMillis = callbacks.setTimerNowMillis,
                            onStartTimer = { callbacks.onStartSetTimer(exercise.id, it) },
                            onStopTimer = callbacks.onStopSetTimer,
                            onJumpToExercise = { idx ->
                                focus.clearFocus()
                                callbacks.onSelectExercise(idx)
                            },
                            onStepSessionDurationTarget = { delta -> callbacks.onStepSessionDurationTarget(exercise, delta) },
                            onClearFocusRequest = callbacks.onClearFocusRequest,
                            onDeleteRow = { position, number, logged -> callbacks.onDeleteRow(exercise, position, number, logged) },
                            onChangeDraft = { position, field, text -> callbacks.onChangeDraft(exercise, position, field, text) },
                            onCancelInput = { position -> callbacks.onClearDraftInput(exercise, position) },
                            onCancelLoggedSet = { position -> callbacks.onClearLoggedSet(exercise, position) },
                            onSetDistanceUnit = { unit -> callbacks.onSetDistanceUnit(exercise, unit) },
                            onSelectDurationMode = { mode ->
                                callbacks.onSetDurationManualMode(mode == DurationEntryMode.Manual)
                            },
                            onQuickAdjustMeasure = { position, delta -> callbacks.onQuickAdjustMeasure(exercise, position, delta) },
                            onLogSet = { callbacks.onLogSet(exercise, it) },
                            onOpenSetEditor = { number, set -> callbacks.onOpenSetEditor(exercise, number, set) },
                            onAddSetRow = { callbacks.onAddSetRow(exercise.id, it) },
                            onOpenWeightCalculator = { position -> callbacks.onOpenWeightCalculator(exercise, position) },
                            onTogglePlatesOnly = { platesOnly -> callbacks.onSetExercisePlatesOnlyMode(exercise, platesOnly) },
                            preliminaryPrs = uiState.preliminaryPrsByExercise[exercise.id].orEmpty(),
                            celebratePosition = prPulseTarget?.takeIf { it.first == exercise.id }?.second,
                            celebrateAnimationsEnabled = uiState.celebrateAchievementsEnabled && animationsAllowed,
                            onOpenPreliminaryPr = { _, mark ->
                                focus.clearFocus()
                                selectedPrDetails = mark
                            },
                            resolvedBodyWeight = uiState.resolvedBodyWeight,
                            onOpenQuickBodyWeight = callbacks.onOpenQuickBodyWeight,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    uiState.error?.let {
                        Text(it, Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.error)
                    }
                    UndoRemovedRows(uiState.pendingRemovals, uiState.saving, callbacks.onRestoreRow)
                }
                val activeSnackbar = uiState.calibrationSnackbar?.takeIf {
                    it.exerciseId == exercise.id && activeCalibration == null
                }
                if (activeSnackbar != null) {
                    CalibrationEstimateSnackbar(
                        snackbar = activeSnackbar,
                        saving = uiState.saving,
                        onReset = {
                            focus.clearFocus()
                            callbacks.calibration.onResetEstimate(exercise.id)
                        },
                        onDismiss = callbacks.calibration.onDismissSnackbar,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            ExerciseControls(
                index = uiState.exerciseIndex,
                lastIndex = workout.exercises.lastIndex,
                hasLoggedSets = workout.exercises.any { it.sets.isNotEmpty() },
                saving = uiState.saving,
                onSelect = {
                    focus.clearFocus()
                    showProgressionPromptDetail = false
                    callbacks.onSelectExercise(it)
                },
                onShowExercises = {
                    focus.clearFocus()
                    showExercises = true
                },
                onZeroSetsFinishTap = {
                    focus.clearFocus()
                    showFinishZero = true
                },
                onHoldFinishComplete = triggerFinish,
            )
            uiState.weightCalculator?.let { calcState ->
                WeightCalculatorSheet(
                    state = calcState,
                    saving = uiState.saving,
                    onDismiss = callbacks.onCloseWeightCalculator,
                    onSelectBasePreset = callbacks.onSelectCalculatorBasePreset,
                    onBaseChange = callbacks.onChangeCalculatorBase,
                    onPerSideChange = callbacks.onChangeCalculatorPerSide,
                    onTogglePlatesOnly = callbacks.onToggleCalculatorPlatesOnly,
                    onApply = callbacks.onApplyWeightCalculator,
                )
            }
            uiState.quickBodyWeightSheet?.let { sheetState ->
                QuickBodyWeightSheet(
                    state = sheetState,
                    onDismiss = callbacks.onCloseQuickBodyWeight,
                    onWeightTextChange = callbacks.onChangeQuickBodyWeightText,
                    onMinuteChange = callbacks.onChangeQuickBodyWeightMinute,
                    onSave = callbacks.onSaveQuickBodyWeight,
                )
            }
            if (activeCalibration != null) {
                WorkoutCalibrationSheet(
                    exercise = exercise,
                    effectiveGoal = effectiveTarget.goal,
                    state = activeCalibration,
                    formula = uiState.oneRmFormula,
                    saving = uiState.saving,
                    error = uiState.error,
                    callbacks = callbacks.calibration,
                    onOpenReplacement = {
                        focus.clearFocus()
                        callbacks.calibration.onClose()
                        callbacks.onOpenReplacement(exercise.id)
                    },
                )
            }
            if (showExercises) {
                val measuredIndex = workout.exercises.indexOfFirst { current -> timer?.matches(current) == true }
                val measuredExercise = workout.exercises.getOrNull(measuredIndex)
                AllExercisesSheet(
                    workout = workout,
                    currentIndex = uiState.exerciseIndex,
                    effectiveTargetFor = uiState::effectiveTarget,
                    runningTimer = timer,
                    runningTimerExercise = measuredExercise,
                    runningTimerIndex = measuredIndex,
                    nowMillis = callbacks.setTimerNowMillis,
                    saving = uiState.saving,
                    onDismiss = { showExercises = false },
                    onSelectExercise = { index ->
                        callbacks.onSelectExercise(index)
                        showExercises = false
                    },
                    onStopTimer = callbacks.onStopSetTimer,
                    onRequestCancel = {
                        showExercises = false
                        callbacks.onOpenCancelConfirm()
                    },
                    onZeroSetsFinishTap = {
                        showExercises = false
                        showFinishZero = true
                    },
                    onHoldFinishComplete = triggerFinish,
                )
            }
            if (showProgressionPromptDetail && activeProgressionPrompt != null) {
                ProgressionPromptDetailSheet(
                    prompt = activeProgressionPrompt,
                    onDismiss = { showProgressionPromptDetail = false },
                )
            }
            selectedPrDetails?.let { pr ->
                PreliminaryPrDetailsSheet(
                    pr = pr,
                    distanceUnit = distanceUnit,
                    onDismiss = { selectedPrDetails = null },
                )
            }
            if (showTechnique) {
                ExerciseTechniqueSheet(
                    exercise = exercise,
                    effectiveTarget = effectiveTarget,
                    isLightenedMode = uiState.activeLighteningMode != null,
                    exerciseIndex = uiState.exerciseIndex,
                    exerciseCount = workout.exercises.size,
                    catalogExercise = catalogExercise,
                    onDismiss = { showTechnique = false },
                    replacementModule = {
                        WorkoutReplacementModule(
                            exercise = exercise,
                            saving = uiState.saving,
                            onOpenReplacement = {
                                showTechnique = false
                                callbacks.onOpenReplacement(exercise.id)
                            },
                            onRevertReplacement = {
                                callbacks.onRevertReplacement(exercise.id)
                            },
                        )
                    },
                )
            }
            if (showFinishZero) {
                FinishZeroSetsSheet(
                    saving = uiState.saving,
                    onReturnToWorkout = { showFinishZero = false },
                    onRequestCancelWorkout = {
                        showFinishZero = false
                        callbacks.onOpenCancelConfirm()
                    },
                )
            }
            uiState.finishWarning?.let { warning ->
                FinishWarningSheet(
                    warning = warning,
                    saving = uiState.saving,
                    error = uiState.error,
                    onReturnToWorkout = callbacks.onDismissFinishWarning,
                    onConfirmFinish = callbacks.onFinish,
                )
            }
            if (uiState.cancelConfirmOpen) {
                CancelWorkoutSheet(
                    dayName = workout.summary.dayName,
                    weekVariant = workout.summary.weekVariant,
                    isLightened = uiState.showLightenedLamp,
                    loggedSetCount = workout.exercises.sumOf { it.sets.size },
                    hasActiveTimer = timer != null || remainingRestMillisValue > 0L,
                    saving = uiState.saving,
                    error = uiState.error,
                    onDismiss = callbacks.onDismissCancelConfirm,
                    onConfirmCancel = callbacks.onCancelWorkout,
                )
            }
            if (showLighten) {
                WorkoutLightenSheet(
                    activeMode = uiState.activeLighteningMode,
                    saving = uiState.saving,
                    error = uiState.error,
                    onSelectMode = callbacks.onSetLighteningMode,
                    onDismiss = { showLighten = false },
                )
            }
            if (showRestSettings) {
                RestTimerSettingsSheet(
                    restSeconds = uiState.restDefaultSeconds,
                    autoStart = uiState.restAutoStart,
                    onSelectRestSeconds = callbacks.onSelectRestDefaultSeconds,
                    onStepRestSeconds = callbacks.onStepRestDefaultSeconds,
                    onAutoStartChange = callbacks.onRestAutoStartChange,
                    onDismiss = { showRestSettings = false },
                    activeTimerHeader = if (remainingRestMillisValue > 0L) {
                        {
                            ActiveRestQuickAdjustBar(
                                remainingMillis = remainingRestMillisValue,
                                onAdjust = callbacks.onAdjustRest,
                            )
                        }
                    } else {
                        null
                    },
                )
            }
            uiState.editingSet?.let { edit ->
                key(workout.summary.id, edit.version) {
                    val editExercise = workout.exercises.firstOrNull { it.id == edit.exerciseId }
                    val canOpenCalculator = editExercise != null && editExercise.type == ExerciseType.WEIGHT_AND_REPS
                    EditSetSheet(
                        edit = edit,
                        saving = uiState.saving,
                        error = uiState.error,
                        onInput = callbacks.onChangeSetEdit,
                        onOpenWeightCalculator = if (canOpenCalculator && editExercise != null) {
                            { callbacks.onOpenSetEditWeightCalculator(editExercise) }
                        } else {
                            null
                        },
                        onDismiss = callbacks.onCloseSetEditor,
                        onSave = callbacks.onSaveSetEdit,
                        onCancelInput = editExercise?.let { target ->
                            { callbacks.onClearLoggedSet(target, edit.position) }
                        },
                        onDelete = editExercise?.let { target ->
                            {
                                callbacks.onCloseSetEditor()
                                callbacks.onDeleteRow(target, edit.position, edit.number, true)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun UndoRemovedRows(rows: List<RemovedWorkoutRow>, saving: Boolean, onRestore: (RemovedWorkoutRow) -> Unit) {
    if (rows.isEmpty()) return
    LazyColumn(
        Modifier.fillMaxWidth().heightIn(max = 224.dp),
        contentPadding = PaddingValues(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(rows, key = { "${it.exerciseId}-${it.position}" }) { removed ->
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.small) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                        Text(
                            "Удалён подход ${removed.number} · ${removed.exerciseName}",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val values = when {
                            removed.set != null -> removed.set.result.formatResult()
                            removed.draft != null -> "Черновик: ${removed.draft.formatDraft()}"
                            else -> "Пустая строка"
                        }
                        Text(values, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    }
                    TextButton(
                        onClick = { onRestore(removed) },
                        enabled = !saving,
                        modifier = Modifier.semantics {
                            contentDescription = "Вернуть подход ${removed.number}, ${removed.exerciseName}"
                        },
                    ) { Text("Вернуть") }
                }
            }
        }
    }
}

@Composable
private fun EditSetSheet(
    edit: WorkoutSetEdit,
    saving: Boolean,
    error: String?,
    onInput: (SetInputField, String) -> Unit,
    onOpenWeightCalculator: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onCancelInput: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    FittyModalSheet(
        onDismissRequest = onDismiss,
        dismissible = !saving,
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(edit.exerciseName, style = MaterialTheme.typography.titleLarge)
            Text("Подход ${edit.number}", style = MaterialTheme.typography.titleMedium)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                SetFields(
                    edit.input,
                    onFieldChange = onInput,
                    enabled = !saving,
                    weightModifier = Modifier.weight(1f).testTag("workout-edit-weight"),
                    measureModifier = Modifier.weight(1f).testTag("workout-edit-${edit.input.type.measureTag}"),
                    showLabels = true,
                    showInlineErrors = false,
                )
            }
            val editWeightError = edit.input.errors?.weight
            val editMeasureError = edit.input.errors?.measure
            if (editWeightError != null || editMeasureError != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    if (edit.input.type.hasWeightField) {
                        Box(Modifier.weight(1f)) {
                            if (editWeightError != null) {
                                Text(
                                    text = editWeightError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        if (editMeasureError != null) {
                            Text(
                                text = editMeasureError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (onOpenWeightCalculator != null) {
                OutlinedButton(
                    onClick = onOpenWeightCalculator,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth().testTag("workout-edit-calculator-button"),
                ) {
                    Text(
                        if (edit.calculatorPerSideKg != null) {
                            "Калькулятор веса (${com.delaynore.fitty.domain.formatDecimal(edit.calculatorPerSideKg)} кг/ст.)"
                        } else {
                            "Калькулятор веса"
                        },
                    )
                }
            }
            var showMoreActions by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onSave,
                    enabled = !saving,
                    modifier = Modifier.weight(1f),
                ) { Text("Сохранить") }
                if (onCancelInput != null || onDelete != null) {
                    Box {
                        FilledTonalIconButton(
                            onClick = { showMoreActions = true },
                            enabled = !saving,
                            modifier = Modifier
                                .testTag("workout-edit-more-actions")
                                .semantics { contentDescription = "Ещё действия" },
                        ) {
                            Text(
                                text = "⋮",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(
                            expanded = showMoreActions,
                            onDismissRequest = { showMoreActions = false },
                        ) {
                            if (onCancelInput != null) {
                                DropdownMenuItem(
                                    text = { Text("Отменить ввод") },
                                    onClick = {
                                        showMoreActions = false
                                        onCancelInput()
                                    },
                                    modifier = Modifier.testTag("workout-edit-cancel-input"),
                                )
                            }
                            if (onDelete != null) {
                                DropdownMenuItem(
                                    text = { Text("Удалить подход", color = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showMoreActions = false
                                        onDelete()
                                    },
                                    modifier = Modifier.testTag("workout-edit-delete-set"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
