package com.delaynore.fitty.ui.workout

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseCatalogRepository
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.ui.FittyConfirmationSheet
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.FullWrapText
import com.delaynore.fitty.ui.ListTitleText
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.RestTimerSettingsSheet
import com.delaynore.fitty.ui.SET_WEIGHT_LABEL
import com.delaynore.fitty.ui.SetFields
import com.delaynore.fitty.ui.exercises.CatalogGlyph
import com.delaynore.fitty.ui.exercises.CatalogIcon
import com.delaynore.fitty.ui.theme.FittyTheme
import com.delaynore.fitty.domain.DistanceUnit
import com.delaynore.fitty.domain.SetInput
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.SetTimer
import com.delaynore.fitty.domain.formatDistanceValue
import com.delaynore.fitty.domain.formatMinSec
import com.delaynore.fitty.domain.formatQuickAdjustLabel
import com.delaynore.fitty.domain.formatRecommendation
import com.delaynore.fitty.domain.formatResult
import com.delaynore.fitty.domain.normalizeSingleLineInput
import com.delaynore.fitty.domain.parseDistanceMeters
import com.delaynore.fitty.domain.quickAdjustSteps
import com.delaynore.fitty.domain.toInput
import com.delaynore.fitty.ui.SwipeToRevealDelete
import com.delaynore.fitty.ui.UiEventEffect
import com.delaynore.fitty.ui.hasWeightField
import com.delaynore.fitty.ui.measureLabel
import com.delaynore.fitty.ui.measureTag
import kotlinx.coroutines.delay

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
                runCatching { notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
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
    LaunchedEffect(id, finished, missing) {
        when {
            finished -> onFinished()
            missing -> onBack()
        }
    }
    UiEventEffect(current.pendingEvent, activeWorkout::consumeEvent) { event ->
        when (event) {
            is WorkoutEvent.Finished -> if (event.sessionId == id) onFinished()
            is WorkoutEvent.Cancelled -> if (event.sessionId == id) onBack()
        }
    }
    val exercise = workout?.exercises?.getOrNull(current.exerciseIndex)
    val catalogExercise = remember(catalogExercises, exercise?.catalogExerciseId) {
        val cid = exercise?.catalogExerciseId ?: return@remember null
        catalogExercises.firstOrNull { it.id == cid }
    }
    WorkoutContent(
        workout = workout,
        exercise = exercise,
        catalogExercise = catalogExercise,
        exerciseIndex = current.exerciseIndex,
        finishCheck = current.evaluateFinish(),
        rows = exercise?.let { current.rows(it.id) } ?: WorkoutRowDrafts(),
        timer = current.setTimer,
        savedPosition = current.savedPosition,
        saving = current.saving,
        error = current.error,
        pendingRemovals = current.pendingRemovals,
        editingSet = current.editingSet,
        finishWarning = current.finishWarning,
        cancelConfirmOpen = current.cancelConfirmOpen,
        restDeadlineMillis = current.restDeadlineMillis,
        restTotalDurationMillis = current.restTotalDurationMillis,
        restOwnerExerciseId = current.restOwnerExerciseId,
        restGuardArmed = current.restGuardArmed,
        restDefaultSeconds = current.restDefaultSeconds,
        restAutoStart = current.restAutoStart,
        distanceUnit = exercise?.let { current.distanceUnitFor(it) } ?: DistanceUnit.METERS,
        sessionDurationTargetSeconds = exercise?.let { current.sessionDurationTargetFor(it) },
        suggestionFor = { targetExercise, position -> current.suggestionFor(targetExercise, position) },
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
        onDeleteRow = { current, position, number, logged -> activeWorkout.deleteRow(id, current, position, number, logged) },
        onChangeDraft = activeWorkout::changeDraft,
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
    )
}

@Composable
private fun WorkoutContent(
    workout: WorkoutSession?,
    exercise: WorkoutExercise?,
    catalogExercise: CatalogExercise?,
    exerciseIndex: Int,
    finishCheck: WorkoutFinishCheck,
    rows: WorkoutRowDrafts,
    timer: SetTimer?,
    savedPosition: Int?,
    saving: Boolean,
    error: String?,
    pendingRemovals: List<RemovedWorkoutRow>,
    editingSet: WorkoutSetEdit?,
    finishWarning: WorkoutFinishCheck.NeedsWarning?,
    cancelConfirmOpen: Boolean,
    restDeadlineMillis: Long?,
    restTotalDurationMillis: Long,
    restOwnerExerciseId: Long?,
    restGuardArmed: RestGuardArmed?,
    restDefaultSeconds: Int,
    restAutoStart: Boolean,
    distanceUnit: DistanceUnit,
    sessionDurationTargetSeconds: Int?,
    suggestionFor: (WorkoutExercise, Int) -> SetInput?,
    remainingRestMillis: (Long) -> Long,
    setTimerNowMillis: () -> Long,
    onStartRest: () -> Unit,
    onResetRest: () -> Unit,
    onAdjustRest: (Int) -> Unit,
    onSelectRestDefaultSeconds: (Int) -> Unit,
    onStepRestDefaultSeconds: (Int) -> Unit,
    onRestAutoStartChange: (Boolean) -> Unit,
    onSetDistanceUnit: (WorkoutExercise, DistanceUnit) -> Unit,
    onQuickAdjustMeasure: (WorkoutExercise, Int, Double) -> Unit,
    onStepSessionDurationTarget: (WorkoutExercise, Int) -> Unit,
    onExpireRest: (Long) -> Unit,
    onClearFocusRequest: () -> Unit,
    onStartSetTimer: (Long, Int) -> Unit,
    onStopSetTimer: (String) -> Unit,
    onDeleteRow: (WorkoutExercise, Int, Int, Boolean) -> Unit,
    onChangeDraft: (WorkoutExercise, Int, SetInputField, String) -> Unit,
    onLogSet: (WorkoutExercise, Int) -> Unit,
    onOpenSetEditor: (WorkoutExercise, Int, LoggedSet) -> Unit,
    onAddSetRow: (Long, Int) -> Unit,
    onRestoreRow: (RemovedWorkoutRow) -> Unit,
    onSelectExercise: (Int) -> Unit,
    onOpenFinishWarning: (WorkoutFinishCheck.NeedsWarning) -> Unit,
    onDismissFinishWarning: () -> Unit,
    onOpenCancelConfirm: () -> Unit,
    onDismissCancelConfirm: () -> Unit,
    onFinish: () -> Unit,
    onCancelWorkout: () -> Unit,
    onChangeSetEdit: (SetInputField, String) -> Unit,
    onCloseSetEditor: () -> Unit,
    onSaveSetEdit: () -> Unit,
    onBack: () -> Unit,
    onOpenReplacement: (Long) -> Unit,
    onRevertReplacement: (Long) -> Unit,
) {
    var showExercises by remember { mutableStateOf(false) }
    var showTechnique by remember { mutableStateOf(false) }
    var showRestSettings by remember { mutableStateOf(false) }
    var showFinishZero by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val triggerFinish: () -> Unit = {
        focus.clearFocus()
        showExercises = false
        when (finishCheck) {
            WorkoutFinishCheck.ZeroSets -> showFinishZero = true
            is WorkoutFinishCheck.NeedsWarning -> onOpenFinishWarning(finishCheck)
            WorkoutFinishCheck.Ready -> onFinish()
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnExpireRest by rememberUpdatedState(onExpireRest)
    val currentRemainingRestMillis by rememberUpdatedState(remainingRestMillis)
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
                delay(minOf(remainingRestMillisValue, 50L))
                remainingRestMillisValue = currentRemainingRestMillis(restDeadlineMillis)
            }
            currentOnExpireRest(restDeadlineMillis)
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (workout == null || exercise == null) {
            PageHeader("Тренировка", onBack)
            CircularProgressIndicator(Modifier.padding(20.dp))
        } else {
            val catalogId = exercise.catalogExerciseId
            val hideRestRing = timer?.matches(exercise) == true
            WorkoutHeader(
                exercise = exercise,
                remainingRestMillis = remainingRestMillisValue,
                restTotalDurationMillis = restTotalDurationMillis,
                restDefaultSeconds = restDefaultSeconds,
                pulseTrigger = restGuardArmed?.takeIf { it.exerciseId == exercise.id }?.armedAtMillis,
                showRestRing = !hideRestRing,
                onOpenTechnique = {
                    focus.clearFocus()
                    showTechnique = true
                },
                onStartRest = onStartRest,
                onResetRest = onResetRest,
                onLongPressRest = {
                    focus.clearFocus()
                    showRestSettings = true
                },
                onBack = onBack,
            )
            key(workout.summary.id, exercise.id, catalogId) {
                val measuredIndex = workout.exercises.indexOfFirst { current -> timer?.matches(current) == true }
                val measuredExercise = workout.exercises.getOrNull(measuredIndex)
                WorkoutSetList(
                    exercise = exercise,
                    measuredExercise = measuredExercise,
                    measuredExerciseIndex = measuredIndex,
                    rows = rows,
                    timer = timer,
                    savedPosition = savedPosition,
                    saving = saving,
                    distanceUnit = distanceUnit,
                    sessionDurationTargetSeconds = sessionDurationTargetSeconds,
                    suggestionFor = { position -> suggestionFor(exercise, position) },
                    restGuardActive = remainingRestMillisValue > 0L && restOwnerExerciseId == exercise.id,
                    restGuardArmed = restGuardArmed?.takeIf { it.exerciseId == exercise.id },
                    remainingRestMillis = remainingRestMillisValue,
                    setTimerNowMillis = setTimerNowMillis,
                    onStartTimer = { onStartSetTimer(exercise.id, it) },
                    onStopTimer = onStopSetTimer,
                    onJumpToExercise = { idx ->
                        focus.clearFocus()
                        onSelectExercise(idx)
                    },
                    onStepSessionDurationTarget = { delta -> onStepSessionDurationTarget(exercise, delta) },
                    onClearFocusRequest = onClearFocusRequest,
                    onDeleteRow = { position, number, logged -> onDeleteRow(exercise, position, number, logged) },
                    onChangeDraft = { position, field, text -> onChangeDraft(exercise, position, field, text) },
                    onSetDistanceUnit = { unit -> onSetDistanceUnit(exercise, unit) },
                    onQuickAdjustMeasure = { position, delta -> onQuickAdjustMeasure(exercise, position, delta) },
                    onLogSet = { onLogSet(exercise, it) },
                    onOpenSetEditor = { number, set -> onOpenSetEditor(exercise, number, set) },
                    onAddSetRow = { onAddSetRow(exercise.id, it) },
                    modifier = Modifier.weight(1f),
                )
            }
            error?.let {
                Text(it, Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.error)
            }
            UndoRemovedRows(pendingRemovals, saving, onRestoreRow)
            ExerciseControls(
                index = exerciseIndex,
                lastIndex = workout.exercises.lastIndex,
                hasLoggedSets = workout.exercises.any { it.sets.isNotEmpty() },
                saving = saving,
                onSelect = {
                    focus.clearFocus()
                    onSelectExercise(it)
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
            if (showExercises) {
                val measuredIndex = workout.exercises.indexOfFirst { current -> timer?.matches(current) == true }
                val measuredExercise = workout.exercises.getOrNull(measuredIndex)
                AllExercisesSheet(
                    workout = workout,
                    currentIndex = exerciseIndex,
                    runningTimer = timer,
                    runningTimerExercise = measuredExercise,
                    runningTimerIndex = measuredIndex,
                    nowMillis = setTimerNowMillis,
                    saving = saving,
                    onDismiss = { showExercises = false },
                    onSelectExercise = { index ->
                        onSelectExercise(index)
                        showExercises = false
                    },
                    onStopTimer = onStopSetTimer,
                    onRequestCancel = {
                        showExercises = false
                        onOpenCancelConfirm()
                    },
                    onZeroSetsFinishTap = {
                        showExercises = false
                        showFinishZero = true
                    },
                    onHoldFinishComplete = triggerFinish,
                )
            }
            if (showTechnique) {
                ExerciseTechniqueSheet(
                    exercise = exercise,
                    exerciseIndex = exerciseIndex,
                    exerciseCount = workout.exercises.size,
                    catalogExercise = catalogExercise,
                    onDismiss = { showTechnique = false },
                    replacementModule = {
                        WorkoutReplacementModule(
                            exercise = exercise,
                            saving = saving,
                            onOpenReplacement = {
                                showTechnique = false
                                onOpenReplacement(exercise.id)
                            },
                            onRevertReplacement = {
                                onRevertReplacement(exercise.id)
                            },
                        )
                    },
                )
            }
            if (showFinishZero) {
                FinishZeroSetsSheet(
                    saving = saving,
                    onReturnToWorkout = { showFinishZero = false },
                    onRequestCancelWorkout = {
                        showFinishZero = false
                        onOpenCancelConfirm()
                    },
                )
            }
            finishWarning?.let { warning ->
                FinishWarningSheet(
                    warning = warning,
                    saving = saving,
                    error = error,
                    onReturnToWorkout = onDismissFinishWarning,
                    onConfirmFinish = onFinish,
                )
            }
            if (cancelConfirmOpen) {
                CancelWorkoutSheet(
                    dayName = workout.summary.dayName,
                    loggedSetCount = workout.exercises.sumOf { it.sets.size },
                    hasActiveTimer = timer != null || remainingRestMillisValue > 0L,
                    saving = saving,
                    error = error,
                    onDismiss = onDismissCancelConfirm,
                    onConfirmCancel = onCancelWorkout,
                )
            }
            if (showRestSettings) {
                RestTimerSettingsSheet(
                    restSeconds = restDefaultSeconds,
                    autoStart = restAutoStart,
                    onSelectRestSeconds = onSelectRestDefaultSeconds,
                    onStepRestSeconds = onStepRestDefaultSeconds,
                    onAutoStartChange = onRestAutoStartChange,
                    onDismiss = { showRestSettings = false },
                    activeTimerHeader = if (remainingRestMillisValue > 0L) {
                        {
                            ActiveRestQuickAdjustBar(
                                remainingMillis = remainingRestMillisValue,
                                onAdjust = onAdjustRest,
                            )
                        }
                    } else {
                        null
                    },
                )
            }
            editingSet?.let { edit ->
                key(workout.summary.id, edit.version) {
                    val editExercise = workout.exercises.firstOrNull { it.id == edit.exerciseId }
                    EditSetSheet(
                        edit = edit,
                        saving = saving,
                        error = error,
                        onInput = onChangeSetEdit,
                        onDismiss = onCloseSetEditor,
                        onSave = onSaveSetEdit,
                        onDelete = editExercise?.let { target ->
                            {
                                onCloseSetEditor()
                                onDeleteRow(target, edit.position, edit.number, true)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkoutHeader(
    exercise: WorkoutExercise,
    remainingRestMillis: Long,
    restTotalDurationMillis: Long,
    restDefaultSeconds: Int,
    pulseTrigger: Long?,
    showRestRing: Boolean,
    onOpenTechnique: () -> Unit,
    onStartRest: () -> Unit,
    onResetRest: () -> Unit,
    onLongPressRest: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.semantics { contentDescription = "Назад" },
            ) {
                FittyGlyph(FittyIcon.Back)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .clickable(role = Role.Button, onClick = onOpenTechnique)
                    .testTag("workout-exercise-title")
                    .semantics { contentDescription = "Карточка техники: ${exercise.name}" },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AdaptiveExerciseTitle(name = exercise.name)
                formatRecommendation(exercise.recommendedSets, exercise.goal)?.let { plan ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = CircleShape,
                    ) {
                        Text(
                            text = plan,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            Box(
                modifier = Modifier.size(76.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (showRestRing) {
                    RestTimerRing(
                        remainingMillis = remainingRestMillis,
                        totalDurationMillis = restTotalDurationMillis,
                        defaultSeconds = restDefaultSeconds,
                        pulseTrigger = pulseTrigger,
                        onTap = if (remainingRestMillis > 0L) onResetRest else onStartRest,
                        onLongPress = onLongPressRest,
                    )
                }
            }
        }
    }
}

@Composable
private fun AdaptiveExerciseTitle(
    name: String,
    modifier: Modifier = Modifier,
) {
    val fontSizeSp = when {
        name.length <= 18 -> 26
        name.length <= 30 -> 21
        name.length <= 44 -> 18
        else -> 17
    }
    Text(
        text = name,
        modifier = modifier,
        style = MaterialTheme.typography.displaySmall.copy(
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp + 3).sp,
            fontWeight = FontWeight.Bold,
        ),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RestTimerRing(
    remainingMillis: Long,
    totalDurationMillis: Long,
    defaultSeconds: Int,
    pulseTrigger: Long?,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val running = remainingMillis > 0L
    val waveProgress = remember { Animatable(0f) }
    LaunchedEffect(pulseTrigger) {
        if (pulseTrigger != null && running) {
            waveProgress.snapTo(0f)
            waveProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1_050, easing = FastOutSlowInEasing),
            )
        } else {
            waveProgress.snapTo(0f)
        }
    }
    val t = waveProgress.value
    // Gentle breathe curve: 0 -> 0.34 (+7%), 0.34 -> 0.72 (-0.6%), 0.72 -> 1.0 (0%)
    val breatheScale = when {
        t <= 0f || t >= 1f -> 1f
        t < 0.34f -> 1f + 0.07f * (t / 0.34f)
        t < 0.72f -> 1.07f - 0.076f * ((t - 0.34f) / 0.38f)
        else -> 0.994f + 0.006f * ((t - 0.72f) / 0.28f)
    }

    val displaySeconds = if (running) {
        ((remainingMillis + 999L) / 1_000L).toInt()
    } else {
        defaultSeconds
    }
    val progress = if (running && totalDurationMillis > 0L) {
        (remainingMillis.toFloat() / totalDurationMillis.toFloat()).coerceIn(0f, 1f)
    } else {
        1f
    }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val activeColor = MaterialTheme.colorScheme.primary
    val idleRingColor = MaterialTheme.colorScheme.outlineVariant
    val textColor = if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface

    Box(
        modifier = modifier
            .size(76.dp)
            .drawBehind {
                if (t > 0f && t < 1f) {
                    val baseRadius = size.minDimension / 2f - 2.dp.toPx()
                    // Radial lime glow bloom
                    val glowAlpha = if (t < 0.32f) (t / 0.32f) * 0.34f else (1f - (t - 0.32f) / 0.68f) * 0.34f
                    val glowRadius = baseRadius * (0.95f + 0.39f * t)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(activeColor.copy(alpha = glowAlpha), Color.Transparent),
                            center = center,
                            radius = glowRadius,
                        ),
                        radius = glowRadius,
                        center = center,
                    )
                    // Concentric wave 1
                    val w1Scale = 1f + 0.44f * t
                    val w1Alpha = (1f - t) * 0.72f
                    drawCircle(
                        color = activeColor.copy(alpha = w1Alpha),
                        radius = baseRadius * w1Scale,
                        center = center,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    // Concentric wave 2 (delayed 20%)
                    if (t > 0.2f) {
                        val t2 = ((t - 0.2f) / 0.8f).coerceIn(0f, 1f)
                        val w2Scale = 1f + 0.44f * t2
                        val w2Alpha = (1f - t2) * 0.6f
                        drawCircle(
                            color = activeColor.copy(alpha = w2Alpha),
                            radius = baseRadius * w2Scale,
                            center = center,
                            style = Stroke(width = 1.5.dp.toPx()),
                        )
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = breatheScale
                    scaleY = breatheScale
                }
                .clip(CircleShape)
                .combinedClickable(
                    role = Role.Button,
                    onClick = onTap,
                    onLongClick = onLongPress,
                )
                .testTag("workout-rest-ring")
                .semantics {
                    contentDescription = if (running) "Сбросить таймер отдыха" else "Запустить таймер отдыха"
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 6.dp.toPx()
                val inset = strokePx / 2f + 1.dp.toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                drawArc(
                    color = trackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
                drawArc(
                    color = if (running) activeColor else idleRingColor,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = if (running) "ОТДЫХ" else "СТАРТ",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    text = formatMinSec(displaySeconds),
                    style = FittyTheme.typography.metric.copy(fontSize = 22.sp, lineHeight = 23.sp),
                    color = textColor,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun ActiveRestQuickAdjustBar(
    remainingMillis: Long,
    onAdjust: (Int) -> Unit,
) {
    val seconds = ((remainingMillis + 999L) / 1_000L).toInt()
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, FittyTheme.colors.primaryBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Сейчас идёт отдых",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatMinSec(seconds),
                    style = FittyTheme.typography.metric,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            listOf(15, 30).forEach { delta ->
                Surface(
                    onClick = { onAdjust(delta) },
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, FittyTheme.colors.primaryBorder),
                    modifier = Modifier.testTag("rest-quick-plus-$delta"),
                ) {
                    Text(
                        text = "+$delta с",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkoutReplacementModule(
    exercise: WorkoutExercise,
    saving: Boolean,
    onOpenReplacement: () -> Unit,
    onRevertReplacement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locked = exercise.sets.isNotEmpty()
    val original = exercise.originalExercise
    val borderColor = if (original != null && !locked) {
        FittyTheme.colors.primaryBorder
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("workout-replacement-module"),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (original != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.primaryContainer.copy(
                                alpha = if (locked) 0.2f else 0.34f,
                            ),
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (locked) FittyTheme.colors.textDim else MaterialTheme.colorScheme.primary,
                            ),
                    )
                    Text(
                        text = "Исходное:",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (locked) FittyTheme.colors.textDim else MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = original.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("workout-replace-original-name"),
                    )
                    if (locked) {
                        CatalogIcon(
                            glyph = CatalogGlyph.Lock,
                            size = 14.dp,
                            tint = FittyTheme.colors.textDim,
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                    } else {
                        Surface(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(enabled = !saving, role = Role.Button, onClick = onRevertReplacement)
                                .testTag("workout-revert-action"),
                            color = FittyTheme.colors.revertBarBg,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, FittyTheme.colors.primaryBorder),
                        ) {
                            Text(
                                text = "↺ Вернуть",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
            }

            if (locked) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(0.62f)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("workout-replace-locked"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CatalogIcon(
                        glyph = CatalogGlyph.Lock,
                        size = 14.dp,
                        tint = FittyTheme.colors.textDim,
                        modifier = Modifier.semantics { contentDescription = "Замена заблокирована" },
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = "Заменить упражнение",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Доступно до записи первого подхода",
                            style = MaterialTheme.typography.labelSmall,
                            color = FittyTheme.colors.textDim,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !saving, role = Role.Button, onClick = onOpenReplacement)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("workout-replace-action"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "⇄",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (original != null) "Выбрать другую замену" else "Заменить упражнение",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Box(modifier = Modifier.clearAndSetSemantics {}) {
                        FittyGlyph(FittyIcon.ChevronRight)
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkoutSetList(
    exercise: WorkoutExercise,
    measuredExercise: WorkoutExercise?,
    measuredExerciseIndex: Int,
    rows: WorkoutRowDrafts,
    timer: SetTimer?,
    savedPosition: Int?,
    saving: Boolean,
    distanceUnit: DistanceUnit,
    sessionDurationTargetSeconds: Int?,
    suggestionFor: (Int) -> SetInput?,
    restGuardActive: Boolean,
    restGuardArmed: RestGuardArmed?,
    remainingRestMillis: Long,
    setTimerNowMillis: () -> Long,
    onStartTimer: (Int) -> Unit,
    onStopTimer: (String) -> Unit,
    onJumpToExercise: (Int) -> Unit,
    onStepSessionDurationTarget: (Int) -> Unit,
    onClearFocusRequest: () -> Unit,
    onDeleteRow: (Int, Int, Boolean) -> Unit,
    onChangeDraft: (Int, SetInputField, String) -> Unit,
    onSetDistanceUnit: (DistanceUnit) -> Unit,
    onQuickAdjustMeasure: (Int, Double) -> Unit,
    onLogSet: (Int) -> Unit,
    onOpenSetEditor: (Int, LoggedSet) -> Unit,
    onAddSetRow: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isSingleMeasureTable = exercise.type == ExerciseType.DISTANCE || exercise.type == ExerciseType.REPS
    val compactScreen = LocalConfiguration.current.screenWidthDp < 380
    val numberColWidth = if (compactScreen && isSingleMeasureTable) 30.dp else 32.dp
    val actionColWidth = when {
        isSingleMeasureTable && compactScreen -> 48.dp
        isSingleMeasureTable -> 52.dp
        else -> 44.dp
    }
    val confirmButtonSize = when {
        isSingleMeasureTable && !compactScreen -> 48.dp
        else -> 44.dp
    }
    val colGap = if (isSingleMeasureTable && !compactScreen) 10.dp else 8.dp
    val rowPadStart = if (isSingleMeasureTable && compactScreen) 6.dp else 8.dp
    val rowPadEnd = 6.dp
    val logged = remember(exercise.sets) { exercise.sets.associateBy(LoggedSet::position) }
    val removedPositions = remember(exercise.removedPositions) { exercise.removedPositions.sorted() }
    val lastPosition = maxOf(
        exercise.recommendedSets ?: 4,
        rows.addedThrough,
        exercise.sets.lastOrNull()?.position ?: 0,
        removedPositions.lastOrNull() ?: 0,
    )
    val rowCount = lastPosition - removedPositions.size
    val activePosition = (1..lastPosition).firstOrNull { it !in logged && it !in exercise.removedPositions }
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val advanceFocus = savedPosition != null && savedPosition in logged
    LaunchedEffect(advanceFocus, activePosition) {
        if (advanceFocus) {
            withFrameNanos { }
            if (activePosition == null) {
                focus.clearFocus()
                onClearFocusRequest()
            } else {
                listState.requestScrollToItem(activePosition - 1 - removedPositions.count { it < activePosition })
            }
        }
    }
    if (timer != null && measuredExercise != null && measuredExercise.id != exercise.id && measuredExerciseIndex >= 0) {
        RunningExerciseTimerBanner(
            timer = timer,
            exerciseName = measuredExercise.name,
            nowMillis = setTimerNowMillis,
            enabled = !saving,
            onJumpToExercise = { onJumpToExercise(measuredExerciseIndex) },
            onStop = onStopTimer,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        )
    }
    if (exercise.type == ExerciseType.DURATION) {
        val durationActivePosition = activePosition
            ?: if (exercise.sets.isEmpty() && lastPosition < Int.MAX_VALUE) lastPosition + 1 else null
        val manualPosition = durationActivePosition
        val manualInput = manualPosition?.let { rows.inputs[it] } ?: SetInput(ExerciseType.DURATION)
        DurationExerciseWorkspace(
            exercise = exercise,
            timer = timer,
            sessionTargetSeconds = sessionDurationTargetSeconds,
            activePosition = durationActivePosition,
            manualInput = manualInput,
            saving = saving,
            nowMillis = setTimerNowMillis,
            onStepSessionTarget = onStepSessionDurationTarget,
            onStartTimer = { pos ->
                focus.clearFocus()
                onStartTimer(pos)
            },
            onStopTimer = onStopTimer,
            onOpenSetEditor = { number, set ->
                focus.clearFocus()
                onOpenSetEditor(number, set)
            },
            onManualInputChange = { field, text ->
                if (manualPosition != null) onChangeDraft(manualPosition, field, text)
            },
            onLogManualSet = { pos ->
                focus.clearFocus()
                onLogSet(pos)
            },
            onAddExtraSet = { onAddSetRow(lastPosition) },
            modifier = modifier,
        )
        return
    }
    SetHeadings(
        type = exercise.type,
        distanceUnit = distanceUnit,
        onSetDistanceUnit = onSetDistanceUnit,
        numberColWidth = numberColWidth,
        actionColWidth = actionColWidth,
        colGap = colGap,
        rowPadStart = rowPadStart,
        rowPadEnd = rowPadEnd,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
    )
    LazyColumn(
        modifier.fillMaxWidth().testTag("workout-sets"),
        state = listState,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(rowCount, key = { rowPosition(it, removedPositions) }) { index ->
            val position = rowPosition(index, removedPositions)
            val number = index + 1
            val loggedSet = logged[position]
            SwipeToRevealDelete(
                description = "Удалить подход $number",
                modifier = Modifier.testTag("workout-set-row-$number"),
                onDelete = {
                    focus.clearFocus()
                    onClearFocusRequest()
                    onDeleteRow(position, number, loggedSet != null)
                },
            ) {
                if (loggedSet == null) {
                    val active = position == activePosition
                    val measuring = timer?.let { it.matches(exercise) && it.position == position } == true
                    val rowSuggestion = if (active) suggestionFor(position) else null
                    val armedForRow = restGuardArmed != null && restGuardArmed.position == position
                    if (active) {
                        key(rows.resetVersions[position]) {
                            DraftSetRow(
                                number = number,
                                input = (rows.inputs[position] ?: SetInput(exercise.type, distanceUnit = distanceUnit))
                                    .copy(distanceUnit = distanceUnit),
                                suggestion = rowSuggestion,
                                enabled = !measuring && !saving,
                                restGuardActive = restGuardActive,
                                restGuardArmed = armedForRow,
                                restGuardArmedKey = restGuardArmed?.armedAtMillis,
                                remainingRestMillis = remainingRestMillis,
                                distanceUnit = distanceUnit,
                                numberColWidth = numberColWidth,
                                actionColWidth = actionColWidth,
                                confirmButtonSize = confirmButtonSize,
                                colGap = colGap,
                                rowPadStart = rowPadStart,
                                rowPadEnd = rowPadEnd,
                                onInput = { field, text -> onChangeDraft(position, field, text) },
                                onQuickAdjust = { delta -> onQuickAdjustMeasure(position, delta) },
                                onLog = { onLogSet(position) },
                                firstFieldModifier = Modifier.focusRequester(focusRequester),
                            )
                        }
                        if (advanceFocus && !measuring && !saving) {
                            LaunchedEffect(position) {
                                withFrameNanos { }
                                focusRequester.requestFocus()
                                onClearFocusRequest()
                            }
                        }
                    } else {
                        FutureSetRow(
                            number = number,
                            exercise = exercise,
                            distanceUnit = distanceUnit,
                            numberColWidth = numberColWidth,
                            actionColWidth = actionColWidth,
                            colGap = colGap,
                            rowPadStart = rowPadStart,
                            rowPadEnd = rowPadEnd,
                        )
                    }
                } else {
                    LoggedSetRow(
                        number = number,
                        set = loggedSet,
                        exercise = exercise,
                        distanceUnit = distanceUnit,
                        singleMeasureCentered = isSingleMeasureTable,
                        numberColWidth = numberColWidth,
                        actionColWidth = actionColWidth,
                        colGap = colGap,
                        rowPadStart = rowPadStart,
                        rowPadEnd = rowPadEnd,
                    ) {
                        focus.clearFocus()
                        onOpenSetEditor(number, loggedSet)
                    }
                }
            }
        }
        if (activePosition == null && lastPosition < Int.MAX_VALUE) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    OutlinedButton(
                        onClick = { onAddSetRow(lastPosition) },
                        enabled = !saving,
                        shape = CircleShape,
                    ) {
                        Text("+ Подход")
                    }
                }
            }
        }
    }
}

private fun rowPosition(index: Int, removedPositions: List<Int>): Int {
    var position = index + 1
    for (removed in removedPositions) {
        if (removed > position) break
        position++
    }
    return position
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
private fun ExerciseControls(
    index: Int,
    lastIndex: Int,
    hasLoggedSets: Boolean,
    saving: Boolean,
    onSelect: (Int) -> Unit,
    onShowExercises: () -> Unit,
    onZeroSetsFinishTap: () -> Unit,
    onHoldFinishComplete: () -> Unit,
) {
    val isLast = index == lastIndex
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilledTonalIconButton(
            enabled = index > 0 && !saving,
            onClick = { onSelect(index - 1) },
            modifier = Modifier
                .size(48.dp)
                .semantics { contentDescription = "Предыдущее упражнение" },
        ) { FittyGlyph(FittyIcon.Back) }
        Surface(
            onClick = onShowExercises,
            enabled = !saving,
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = CircleShape,
            border = BorderStroke(1.5.dp, FittyTheme.colors.outlineStrong),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("workout-plan-button"),
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                    FittyGlyph(FittyIcon.Plan)
                }
                Text(
                    text = "План",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        if (isLast) {
            HoldToFinishButton(
                hasLoggedSets = hasLoggedSets,
                enabled = !saving,
                onZeroSetsTap = onZeroSetsFinishTap,
                onHoldComplete = onHoldFinishComplete,
                modifier = Modifier.weight(1.15f),
            )
        } else {
            FilledTonalIconButton(
                enabled = !saving,
                onClick = { onSelect(index + 1) },
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = "Следующее упражнение" },
            ) {
                Row(Modifier.rotate(180f)) { FittyGlyph(FittyIcon.Back) }
            }
        }
    }
}

@Composable
private fun SetHeadings(
    type: ExerciseType,
    distanceUnit: DistanceUnit,
    onSetDistanceUnit: (DistanceUnit) -> Unit,
    numberColWidth: Dp,
    actionColWidth: Dp,
    colGap: Dp,
    rowPadStart: Dp,
    rowPadEnd: Dp,
    modifier: Modifier = Modifier,
) {
    val isSingleMeasure = type == ExerciseType.DISTANCE || type == ExerciseType.REPS
    ProvideTextStyle(MaterialTheme.typography.labelMedium) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 34.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = rowPadStart, end = rowPadEnd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(colGap),
            ) {
                Text(
                    text = "№",
                    modifier = Modifier.width(numberColWidth),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (type.hasWeightField) {
                    Text(
                        text = SET_WEIGHT_LABEL,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                Text(
                    text = when (type) {
                        ExerciseType.DISTANCE -> "Дистанция"
                        ExerciseType.REPS -> "Повторения"
                        else -> type.measureLabel
                    },
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Box(modifier = Modifier.width(actionColWidth))
            }
            if (type == ExerciseType.DISTANCE) {
                DistanceUnitToggle(
                    selected = distanceUnit,
                    onSelect = onSetDistanceUnit,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }
    }
}

@Composable
private fun DistanceUnitToggle(
    selected: DistanceUnit,
    onSelect: (DistanceUnit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val segmentWidth = 38.dp
    val segmentHeight = 26.dp
    val segmentGap = 2.dp
    val pillOffset by animateDpAsState(
        targetValue = if (selected == DistanceUnit.KILOMETERS) segmentWidth + segmentGap else 0.dp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "distance-unit-pill",
    )
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(11.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.testTag("workout-distance-unit-toggle"),
    ) {
        Box(modifier = Modifier.padding(3.dp)) {
            Box(
                modifier = Modifier
                    .offset(x = pillOffset)
                    .size(width = segmentWidth, height = segmentHeight)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(segmentGap)) {
                DistanceUnit.entries.forEach { unit ->
                    val isSelected = unit == selected
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(durationMillis = 180),
                        label = "distance-unit-text-${unit.name}",
                    )
                    Box(
                        modifier = Modifier
                            .size(width = segmentWidth, height = segmentHeight)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.RadioButton) { onSelect(unit) }
                            .testTag(
                                if (unit == DistanceUnit.METERS) "workout-distance-unit-m" else "workout-distance-unit-km",
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = unit.label.uppercase(),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.4.sp,
                            ),
                            color = textColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

private enum class SetNumberStyle { Done, ActiveEdited, ActiveSuggestion, Future }

@Composable
private fun SetNumberBadge(
    number: Int,
    style: SetNumberStyle,
    modifier: Modifier = Modifier,
) {
    val bgColor = when (style) {
        SetNumberStyle.Done -> FittyTheme.colors.badgeDone
        SetNumberStyle.Future -> MaterialTheme.colorScheme.surfaceVariant
        SetNumberStyle.ActiveEdited, SetNumberStyle.ActiveSuggestion -> Color.Transparent
    }
    val borderColor = when (style) {
        SetNumberStyle.ActiveEdited -> MaterialTheme.colorScheme.primary
        SetNumberStyle.ActiveSuggestion -> MaterialTheme.colorScheme.outlineVariant
        SetNumberStyle.Done, SetNumberStyle.Future -> Color.Transparent
    }
    val textColor = when (style) {
        SetNumberStyle.Done, SetNumberStyle.ActiveEdited -> MaterialTheme.colorScheme.primary
        SetNumberStyle.ActiveSuggestion -> MaterialTheme.colorScheme.onSurfaceVariant
        SetNumberStyle.Future -> FittyTheme.colors.textDim
    }
    Box(
        modifier = modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(bgColor)
            .then(
                if (borderColor != Color.Transparent) {
                    Modifier.border(1.5.dp, borderColor, CircleShape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = number.toString(),
            style = FittyTheme.typography.metric.copy(fontSize = 15.sp, lineHeight = 16.sp),
            color = textColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun FutureSetRow(
    number: Int,
    exercise: WorkoutExercise,
    distanceUnit: DistanceUnit,
    numberColWidth: Dp,
    actionColWidth: Dp,
    colGap: Dp,
    rowPadStart: Dp,
    rowPadEnd: Dp,
) {
    val isSingleMeasure = exercise.type == ExerciseType.DISTANCE || exercise.type == ExerciseType.REPS
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isSingleMeasure) 0.45f else 0.5f)
            .padding(start = rowPadStart, end = rowPadEnd, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(colGap),
    ) {
        Box(modifier = Modifier.width(numberColWidth), contentAlignment = Alignment.Center) {
            SetNumberBadge(number = number, style = SetNumberStyle.Future)
        }
        if (isSingleMeasure) {
            val preview = when (val goal = exercise.goal) {
                is ExerciseGoal.Distance -> "${formatDistanceValue(goal.meters, distanceUnit)} ${distanceUnit.label}"
                is ExerciseGoal.Repetitions -> {
                    val min = goal.repetitions
                    val max = goal.maxRepetitions
                    if (max != null && max > min) "$min–$max повт." else "$min повт."
                }
                else -> "—"
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .border(1.5.dp, MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.textDim,
                    maxLines = 1,
                )
            }
        } else {
            if (exercise.type.hasWeightField) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.5.dp, MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp)),
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .border(1.5.dp, MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp)),
            )
        }
        Box(modifier = Modifier.width(actionColWidth))
    }
}

@Composable
private fun SingleMeasureCapsuleInput(
    value: String,
    placeholderText: String,
    unitLabel: String,
    keyboardType: KeyboardType,
    enabled: Boolean,
    dashedSuggestion: Boolean,
    hasValue: Boolean,
    error: String?,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
) {
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (field.text != value) {
        field = TextFieldValue(value, TextRange(value.length))
    }
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val localFocusRequester = remember { FocusRequester() }
    val isError = error != null
    val useDashed = dashedSuggestion && !focused && !hasValue && !isError
    val borderColor = when {
        isError -> MaterialTheme.colorScheme.error
        focused || hasValue -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = when {
        isError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.32f)
        focused -> MaterialTheme.colorScheme.surface
        useDashed -> FittyTheme.colors.suggestionInputBg
        else -> MaterialTheme.colorScheme.background
    }
    val textColor = if (enabled) MaterialTheme.colorScheme.onSurface else FittyTheme.colors.textDisabled
    val unitColor = if (hasValue || focused) MaterialTheme.colorScheme.onSurfaceVariant else FittyTheme.colors.textPlaceholder
    val capsuleShape = RoundedCornerShape(14.dp)
    val valueStyle = FittyTheme.typography.metric.copy(
        fontSize = 24.sp,
        lineHeight = 26.sp,
        color = textColor,
        textAlign = TextAlign.Center,
    )

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(capsuleShape)
                .background(containerColor)
                .then(
                    if (useDashed) {
                        Modifier.drawBehind {
                            val strokeWidth = 1.5.dp.toPx()
                            val radius = 14.dp.toPx()
                            drawRoundRect(
                                color = borderColor,
                                cornerRadius = CornerRadius(radius, radius),
                                style = Stroke(
                                    width = strokeWidth,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                                ),
                            )
                        }
                    } else {
                        Modifier.border(1.5.dp, borderColor, capsuleShape)
                    },
                )
                .clickable(
                    enabled = enabled,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { localFocusRequester.requestFocus() },
                )
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            val measureText = field.text.ifEmpty { placeholderText.ifBlank { "—" } }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
            ) {
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .widthIn(min = 24.dp, max = 160.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // Invisible sizing text so BasicTextField expands dynamically for 3+ digits without clipping.
                    Text(
                        text = measureText,
                        style = valueStyle,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .alpha(0f)
                            .padding(horizontal = 4.dp),
                    )
                    BasicTextField(
                        value = field,
                        onValueChange = { rawNext ->
                            val normalized = rawNext.text.normalizeSingleLineInput()
                            val next = if (normalized == rawNext.text) {
                                rawNext
                            } else {
                                val start = rawNext.selection.start.coerceIn(0, normalized.length)
                                val end = rawNext.selection.end.coerceIn(0, normalized.length)
                                rawNext.copy(text = normalized, selection = TextRange(start, end))
                            }
                            val changed = next.text != field.text
                            field = next
                            if (changed) onValueChange(next.text)
                        },
                        enabled = enabled,
                        singleLine = true,
                        textStyle = valueStyle,
                        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
                        interactionSource = interactionSource,
                        cursorBrush = SolidColor(if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary),
                        modifier = fieldModifier
                            .focusRequester(localFocusRequester)
                            .matchParentSize(),
                        decorationBox = { innerTextField ->
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (field.text.isEmpty()) {
                                    Text(
                                        text = placeholderText.ifBlank { "—" },
                                        style = valueStyle.copy(color = FittyTheme.colors.textPlaceholder),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                                innerTextField()
                            }
                        },
                    )
                }
                Text(
                    text = unitLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = unitColor,
                    maxLines = 1,
                )
            }
        }
        if (error != null) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun DraftSetRow(
    number: Int,
    input: SetInput,
    suggestion: SetInput?,
    enabled: Boolean,
    restGuardActive: Boolean,
    restGuardArmed: Boolean,
    restGuardArmedKey: Long?,
    remainingRestMillis: Long,
    distanceUnit: DistanceUnit,
    numberColWidth: Dp,
    actionColWidth: Dp,
    confirmButtonSize: Dp,
    colGap: Dp,
    rowPadStart: Dp,
    rowPadEnd: Dp,
    onInput: (SetInputField, String) -> Unit,
    onQuickAdjust: (Double) -> Unit,
    onLog: () -> Unit,
    firstFieldModifier: Modifier,
) {
    val hasWeight = input.type.hasWeightField
    val isSingleMeasure = input.type == ExerciseType.DISTANCE || input.type == ExerciseType.REPS
    val hasManualEdit = input.weight.isNotBlank() || input.measure.isNotBlank()
    val hasUntouchedSuggestion = suggestion != null && !hasManualEdit

    // Smooth 60fps countdown fraction via Animatable
    val armedAnimatable = remember { Animatable(0f) }
    LaunchedEffect(restGuardArmed, restGuardArmedKey) {
        if (!restGuardArmed) {
            armedAnimatable.snapTo(0f)
        } else {
            armedAnimatable.snapTo(1f)
            armedAnimatable.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = REST_GUARD_ARMED_MILLIS.toInt(),
                    easing = LinearEasing,
                ),
            )
        }
    }
    val armedFraction = armedAnimatable.value

    // Zero-jump container: horizontal/vertical padding NEVER changes on arming; only color & inset border animate
    val armedBgColor by animateColorAsState(
        targetValue = if (restGuardArmed) FittyTheme.colors.guardArmedRowBg else Color.Transparent,
        animationSpec = tween(260),
        label = "armed-row-bg",
    )
    val armedBorderColor by animateColorAsState(
        targetValue = if (restGuardArmed) FittyTheme.colors.primaryBorder else Color.Transparent,
        animationSpec = tween(260),
        label = "armed-row-border",
    )
    val rowShape = RoundedCornerShape(16.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(armedBgColor)
            .border(1.5.dp, armedBorderColor, rowShape)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = rowPadStart, end = rowPadEnd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(colGap),
        ) {
            Box(modifier = Modifier.width(numberColWidth), contentAlignment = Alignment.Center) {
                SetNumberBadge(
                    number = number,
                    style = if (hasManualEdit) SetNumberStyle.ActiveEdited else SetNumberStyle.ActiveSuggestion,
                )
            }
            if (isSingleMeasure) {
                SingleMeasureCapsuleInput(
                    value = input.measure,
                    placeholderText = suggestion?.measure.orEmpty(),
                    unitLabel = if (input.type == ExerciseType.DISTANCE) distanceUnit.label else "повт.",
                    keyboardType = if (input.type == ExerciseType.DISTANCE) KeyboardType.Decimal else KeyboardType.Number,
                    enabled = enabled,
                    dashedSuggestion = hasUntouchedSuggestion,
                    hasValue = input.measure.isNotBlank(),
                    error = input.errors?.measure,
                    onValueChange = { onInput(SetInputField.Measure, it) },
                    modifier = Modifier.weight(1f),
                    fieldModifier = firstFieldModifier
                        .testTag("workout-${input.type.measureTag}-$number")
                        .semantics { contentDescription = "${input.type.measureLabel}, подход $number" },
                )
            } else {
                SetFields(
                    input = input,
                    onFieldChange = onInput,
                    enabled = enabled,
                    weightModifier = Modifier
                        .weight(1f)
                        .then(firstFieldModifier)
                        .testTag("workout-weight-$number")
                        .semantics { contentDescription = "Вес, подход $number" },
                    measureModifier = Modifier
                        .weight(1f)
                        .then(if (hasWeight) Modifier else firstFieldModifier)
                        .testTag("workout-${input.type.measureTag}-$number")
                        .semantics { contentDescription = "${input.type.measureLabel}, подход $number" },
                    showLabels = false,
                    suggestion = suggestion,
                    centeredNumeric = true,
                )
            }
            Box(
                modifier = Modifier.width(actionColWidth),
                contentAlignment = Alignment.Center,
            ) {
                SetConfirmButton(
                    number = number,
                    enabled = enabled,
                    hasUntouchedSuggestion = hasUntouchedSuggestion,
                    hasManualEdit = hasManualEdit,
                    restGuardActive = restGuardActive,
                    restGuardArmed = restGuardArmed,
                    armedFraction = armedFraction,
                    buttonSize = confirmButtonSize,
                    onClick = onLog,
                )
            }
        }
        if (isSingleMeasure && enabled) {
            val baseText = input.measure.ifBlank { suggestion?.measure.orEmpty() }
            val currentMetersOrReps = when (input.type) {
                ExerciseType.DISTANCE -> parseDistanceMeters(baseText, distanceUnit)
                ExerciseType.REPS -> baseText.trim().toDoubleOrNull()
                else -> null
            }
            val steps = quickAdjustSteps(input.type, currentMetersOrReps, distanceUnit)
            if (steps.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = rowPadStart, end = rowPadEnd)
                        .testTag("workout-quick-adjust-row-$number"),
                    horizontalArrangement = Arrangement.spacedBy(colGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(numberColWidth))
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        steps.forEach { delta ->
                            val label = formatQuickAdjustLabel(delta)
                            Surface(
                                onClick = { onQuickAdjust(delta) },
                                color = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, FittyTheme.colors.quickChipBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(33.dp)
                                    .testTag("workout-quick-adjust-$label"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        style = FittyTheme.typography.metric.copy(
                                            fontSize = 15.sp,
                                            lineHeight = 16.sp,
                                            letterSpacing = 0.2.sp,
                                        ),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    Box(Modifier.width(actionColWidth))
                }
            }
        }
        AnimatedVisibility(
            visible = restGuardArmed,
            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(200)) + fadeOut(tween(150)),
        ) {
            val restSeconds = ((remainingRestMillis + 999L) / 1_000L).toInt().coerceAtLeast(0)
            val primaryColor = MaterialTheme.colorScheme.primary
            val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, bottom = 4.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(primaryColor.copy(alpha = 0.08f))
                    .testTag("workout-rest-guard-strip"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, top = 7.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    CompositionLocalProvider(LocalContentColor provides primaryColor) {
                        Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                            FittyGlyph(FittyIcon.Stopwatch)
                        }
                    }
                    Text(
                        text = buildAnnotatedString {
                            append("Идёт отдых ")
                            withStyle(SpanStyle(color = primaryColor, fontWeight = FontWeight.Bold)) {
                                append(formatMinSec(restSeconds))
                            }
                            append(" — нажмите ")
                            withStyle(SpanStyle(color = primaryColor, fontWeight = FontWeight.Bold)) {
                                append("✓")
                            }
                            append(" ещё раз")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = onPrimaryContainer,
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(armedFraction.coerceIn(0f, 1f))
                            .height(2.5.dp)
                            .background(primaryColor),
                    )
                }
            }
        }
    }
}

@Composable
internal fun SetConfirmButton(
    number: Int,
    enabled: Boolean,
    hasUntouchedSuggestion: Boolean,
    hasManualEdit: Boolean,
    restGuardActive: Boolean,
    restGuardArmed: Boolean,
    armedFraction: Float,
    buttonSize: Dp = 48.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = when {
        restGuardArmed -> "Подтвердить запись подхода $number во время отдыха"
        restGuardActive && hasManualEdit -> "Идёт отдых — нажмите дважды, чтобы записать изменённый подход $number"
        restGuardActive -> "Идёт отдых — нажмите дважды, чтобы записать подход $number"
        hasUntouchedSuggestion -> "Принять подсказку, подход $number"
        else -> "Записать подход $number"
    }
    val targetBg = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        restGuardArmed -> MaterialTheme.colorScheme.primary
        restGuardActive && hasManualEdit -> FittyTheme.colors.guardEditedSurface
        restGuardActive -> FittyTheme.colors.guardSurface
        hasUntouchedSuggestion -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.primary
    }
    val targetFg = when {
        !enabled -> FittyTheme.colors.textDisabled
        restGuardArmed -> MaterialTheme.colorScheme.onPrimary
        restGuardActive && hasManualEdit -> FittyTheme.colors.guardEditedIcon
        restGuardActive -> FittyTheme.colors.guardIcon
        hasUntouchedSuggestion -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onPrimary
    }
    val targetBorder = when {
        !enabled -> Color.Transparent
        restGuardArmed -> MaterialTheme.colorScheme.primary
        restGuardActive && hasManualEdit -> FittyTheme.colors.guardEditedBorder
        restGuardActive -> FittyTheme.colors.guardBorder
        hasUntouchedSuggestion -> FittyTheme.colors.primaryBorder
        else -> Color.Transparent
    }
    val bgColor by animateColorAsState(targetBg, tween(240), label = "confirm-bg")
    val fgColor by animateColorAsState(targetFg, tween(240), label = "confirm-fg")
    val borderColor by animateColorAsState(targetBorder, tween(240), label = "confirm-border")
    val buttonScale by animateFloatAsState(
        targetValue = if (restGuardArmed) 1.04f else 1f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "confirm-scale",
    )
    val dashedGuard = enabled && restGuardActive && !restGuardArmed && !hasManualEdit
    val ringColor = MaterialTheme.colorScheme.primary
    val ringTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)

    Box(
        modifier = modifier
            .size(buttonSize + 8.dp)
            .drawBehind {
                if (restGuardArmed && armedFraction > 0f) {
                    val strokePx = 2.6.dp.toPx()
                    val inset = strokePx / 2f
                    val arcSize = Size(size.width - strokePx, size.height - strokePx)
                    drawArc(
                        color = ringTrackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * armedFraction.coerceIn(0f, 1f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(buttonSize)
                .graphicsLayer {
                    scaleX = buttonScale
                    scaleY = buttonScale
                }
                .clip(CircleShape)
                .background(bgColor)
                .then(
                    when {
                        dashedGuard -> Modifier.drawBehind {
                            val stroke = 1.5.dp.toPx()
                            drawCircle(
                                color = borderColor,
                                radius = size.minDimension / 2f - stroke / 2f,
                                style = Stroke(
                                    width = stroke,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                                ),
                            )
                        }
                        borderColor != Color.Transparent -> Modifier.border(1.5.dp, borderColor, CircleShape)
                        else -> Modifier
                    },
                )
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .testTag("workout-log-set-$number")
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides fgColor) {
                Crossfade(
                    targetState = restGuardActive && !restGuardArmed,
                    animationSpec = tween(180),
                    label = "confirm-icon",
                ) { showHourglass ->
                    if (showHourglass) {
                        FittyGlyph(FittyIcon.Hourglass)
                    } else {
                        FittyGlyph(FittyIcon.Check)
                    }
                }
            }
        }
    }
}

private enum class LoggedPlanDeltaTone { Neutral, Plus, Minus }

private data class LoggedPlanBadge(val text: String, val tone: LoggedPlanDeltaTone)

private fun loggedPlanBadgeFor(
    exercise: WorkoutExercise,
    result: SetResult,
    distanceUnit: DistanceUnit,
): LoggedPlanBadge? {
    return when (result) {
        is SetResult.Distance -> {
            val targetMeters = (exercise.goal as? ExerciseGoal.Distance)?.meters ?: return null
            val diff = result.meters - targetMeters
            when {
                kotlin.math.abs(diff) < 0.01 -> LoggedPlanBadge("= план", LoggedPlanDeltaTone.Neutral)
                diff > 0.0 -> LoggedPlanBadge("+${formatDistanceValue(diff, distanceUnit)} ${distanceUnit.label}", LoggedPlanDeltaTone.Plus)
                else -> LoggedPlanBadge("−${formatDistanceValue(-diff, distanceUnit)} ${distanceUnit.label}", LoggedPlanDeltaTone.Minus)
            }
        }
        is SetResult.Reps -> {
            val repGoal = exercise.goal as? ExerciseGoal.Repetitions ?: return null
            val min = repGoal.repetitions
            val max = repGoal.maxRepetitions ?: min
            when {
                result.repetitions > max -> LoggedPlanBadge("+${result.repetitions - max}", LoggedPlanDeltaTone.Plus)
                result.repetitions >= min -> LoggedPlanBadge("в цели", LoggedPlanDeltaTone.Neutral)
                else -> LoggedPlanBadge("−${min - result.repetitions}", LoggedPlanDeltaTone.Minus)
            }
        }
        else -> null
    }
}

@Composable
private fun LoggedSetRow(
    number: Int,
    set: LoggedSet,
    exercise: WorkoutExercise,
    distanceUnit: DistanceUnit,
    singleMeasureCentered: Boolean,
    numberColWidth: Dp,
    actionColWidth: Dp,
    colGap: Dp,
    rowPadStart: Dp,
    rowPadEnd: Dp,
    onEdit: () -> Unit,
) {
    Surface(
        onClick = onEdit,
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.semantics { contentDescription = "Изменить подход $number" },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(start = rowPadStart, end = rowPadEnd, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(colGap),
        ) {
            Box(modifier = Modifier.width(numberColWidth), contentAlignment = Alignment.Center) {
                SetNumberBadge(number = number, style = SetNumberStyle.Done)
            }
            val input = set.result.toInput(distanceUnit)
            if (singleMeasureCentered) {
                val (numText, unitText) = when (val r = set.result) {
                    is SetResult.Distance -> formatDistanceValue(r.meters, distanceUnit) to distanceUnit.label
                    is SetResult.Reps -> r.repetitions.toString() to "повт."
                    else -> input.measure to ""
                }
                val badge = loggedPlanBadgeFor(exercise, set.result, distanceUnit)
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(modifier = Modifier.weight(1f))
                    Row(
                        modifier = Modifier.testTag("workout-logged-${input.type.measureTag}-$number"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = numText,
                            style = FittyTheme.typography.metric.copy(fontSize = 24.sp, lineHeight = 25.sp),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            softWrap = false,
                        )
                        if (unitText.isNotEmpty()) {
                            Text(
                                text = unitText,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        if (badge != null) {
                            val pillBg = when (badge.tone) {
                                LoggedPlanDeltaTone.Plus -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                LoggedPlanDeltaTone.Minus -> FittyTheme.colors.amber.copy(alpha = 0.16f)
                                LoggedPlanDeltaTone.Neutral -> MaterialTheme.colorScheme.background.copy(alpha = 0.28f)
                            }
                            val pillFg = when (badge.tone) {
                                LoggedPlanDeltaTone.Plus -> MaterialTheme.colorScheme.primary
                                LoggedPlanDeltaTone.Minus -> FittyTheme.colors.amber
                                LoggedPlanDeltaTone.Neutral -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.86f)
                            }
                            Surface(
                                color = pillBg,
                                contentColor = pillFg,
                                shape = CircleShape,
                            ) {
                                Text(
                                    text = badge.text,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                if (set.result is SetResult.WeightAndReps) {
                    Text(
                        text = input.weight,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("workout-logged-weight-$number"),
                        style = FittyTheme.typography.metric.copy(fontSize = 22.sp, lineHeight = 24.sp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
                Text(
                    text = input.measure,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("workout-logged-${input.type.measureTag}-$number"),
                    style = FittyTheme.typography.metric.copy(fontSize = 22.sp, lineHeight = 24.sp),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier.width(actionColWidth),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(FittyTheme.colors.badgeDone),
                    contentAlignment = Alignment.Center,
                ) {
                    CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.doneCheckTint) {
                        FittyGlyph(FittyIcon.Check)
                    }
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
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    FittyModalSheet(
        onDismissRequest = onDismiss,
        dismissible = !saving,
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(edit.exerciseName, style = MaterialTheme.typography.titleLarge)
            Text("Подход ${edit.number}", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SetFields(
                    edit.input,
                    onFieldChange = onInput,
                    enabled = !saving,
                    weightModifier = Modifier.weight(1f).testTag("workout-edit-weight"),
                    measureModifier = Modifier.weight(1f).testTag("workout-edit-${edit.input.type.measureTag}"),
                    showLabels = true,
                )
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = onSave,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Сохранить") }
            if (onDelete != null) {
                TextButton(
                    onClick = onDelete,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Удалить подход", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
