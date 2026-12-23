package com.delaynore.fitty.ui.workout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.domain.BAND_LOAD_WARNING
import com.delaynore.fitty.domain.BodyWeightParticipation
import com.delaynore.fitty.domain.DistanceUnit
import com.delaynore.fitty.domain.EstimatedLoadIncompletenessReason
import com.delaynore.fitty.domain.LightenedSessionTarget
import com.delaynore.fitty.domain.MachineStartingResistanceMode
import com.delaynore.fitty.domain.PreliminarySetPr
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.ResolvedBodyWeight
import com.delaynore.fitty.domain.SetInput
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.SetTimer
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.calculateEstimatedPerRepLoad
import com.delaynore.fitty.domain.formatAssistanceExceedsBodyWeightExplanation
import com.delaynore.fitty.domain.formatDecimal
import com.delaynore.fitty.domain.formatDistanceValue
import com.delaynore.fitty.domain.formatEstimatedLoadFormula
import com.delaynore.fitty.domain.formatMinSec
import com.delaynore.fitty.domain.formatQuickAdjustLabel
import com.delaynore.fitty.domain.isBandPrimaryEquipment
import com.delaynore.fitty.domain.parseDistanceMeters
import com.delaynore.fitty.domain.quickAdjustSteps
import com.delaynore.fitty.domain.supportsPlatesOnlyMode
import com.delaynore.fitty.domain.toInput
import com.delaynore.fitty.domain.weightColumnLabel
import com.delaynore.fitty.domain.weightMeaningLabel
import com.delaynore.fitty.ui.DistanceUnitToggle
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.SET_WEIGHT_LABEL
import com.delaynore.fitty.ui.SetFields
import com.delaynore.fitty.ui.SingleMeasureCapsuleInput
import com.delaynore.fitty.ui.SwipeAction
import com.delaynore.fitty.ui.SwipeToRevealDelete
import com.delaynore.fitty.ui.draftInputBorder
import com.delaynore.fitty.ui.hasWeightField
import com.delaynore.fitty.ui.measureLabel
import com.delaynore.fitty.ui.measureTag
import com.delaynore.fitty.ui.normalizeDraftTextFieldValue
import com.delaynore.fitty.ui.theme.FittyTheme

internal data class SetTableMetrics(
    val numberColWidth: Dp,
    val actionColWidth: Dp,
    val confirmButtonSize: Dp,
    val colGap: Dp,
    val rowPadStart: Dp,
    val rowPadEnd: Dp,
)

internal fun setTableMetricsFor(
    @Suppress("UNUSED_PARAMETER") isSingleMeasureTable: Boolean,
    @Suppress("UNUSED_PARAMETER") compactScreen: Boolean,
): SetTableMetrics {
    val confirmButtonSize = 44.dp
    return SetTableMetrics(
        numberColWidth = 32.dp,
        actionColWidth = confirmButtonSize + 8.dp,
        confirmButtonSize = confirmButtonSize,
        colGap = 8.dp,
        rowPadStart = 8.dp,
        rowPadEnd = 6.dp,
    )
}

@Composable
internal fun WorkoutSetList(
    exercise: WorkoutExercise,
    effectiveTarget: LightenedSessionTarget = LightenedSessionTarget(exercise.recommendedSets, exercise.goal),
    measuredExercise: WorkoutExercise?,
    measuredExerciseIndex: Int,
    rows: WorkoutRowDrafts,
    timer: SetTimer?,
    savedPosition: Int?,
    saving: Boolean,
    distanceUnit: DistanceUnit,
    durationMode: DurationEntryMode = DurationEntryMode.Auto,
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
    onCancelInput: (Int) -> Unit = {},
    onCancelLoggedSet: (Int) -> Unit = {},
    onSetDistanceUnit: (DistanceUnit) -> Unit,
    onSelectDurationMode: (DurationEntryMode) -> Unit = {},
    onQuickAdjustMeasure: (Int, Double) -> Unit,
    onLogSet: (Int) -> Unit,
    onOpenSetEditor: (Int, LoggedSet) -> Unit,
    onAddSetRow: (Int) -> Unit,
    onOpenWeightCalculator: (Int) -> Unit = {},
    onTogglePlatesOnly: (Boolean) -> Unit = {},
    preliminaryPrs: Map<Int, PreliminarySetPr> = emptyMap(),
    celebratePosition: Int? = null,
    celebrateAnimationsEnabled: Boolean = true,
    onOpenPreliminaryPr: (Int, PreliminarySetPr) -> Unit = { _, _ -> },
    resolvedBodyWeight: ResolvedBodyWeight? = null,
    onOpenQuickBodyWeight: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isSingleMeasureTable = !exercise.type.hasWeightField
    val compactScreen = LocalConfiguration.current.screenWidthDp < 380
    val metrics = remember(isSingleMeasureTable, compactScreen) {
        setTableMetricsFor(isSingleMeasureTable, compactScreen)
    }
    val logged = remember(exercise.sets) { exercise.sets.associateBy(LoggedSet::position) }
    val removedPositions = remember(exercise.removedPositions) { exercise.removedPositions.sorted() }
    val lastPosition = maxOf(
        effectiveTarget.defaultRowCount,
        rows.addedThrough,
        exercise.sets.lastOrNull()?.position ?: 0,
        removedPositions.lastOrNull() ?: 0,
    )
    val rowCount = lastPosition - removedPositions.size
    val activePosition = (1..lastPosition).firstOrNull { it !in logged && it !in exercise.removedPositions }
    val listState = rememberLazyListState()
    val focus = LocalFocusManager.current
    val advanceFocus = savedPosition != null && savedPosition in logged
    LaunchedEffect(advanceFocus, activePosition) {
        if (advanceFocus) {
            withFrameNanos { }
            focus.clearFocus()
            if (activePosition != null) {
                listState.requestScrollToItem(activePosition - 1 - removedPositions.count { it < activePosition })
            }
            onClearFocusRequest()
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
        val isRunningForThis = timer?.matches(exercise) == true
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            DurationModeToggle(
                mode = durationMode,
                manualEnabled = !isRunningForThis,
                enabled = !saving,
                onSelect = { nextMode ->
                    focus.clearFocus()
                    onSelectDurationMode(nextMode)
                },
            )
        }
    }
    if (exercise.type == ExerciseType.DURATION && durationMode == DurationEntryMode.Auto) {
        val durationActivePosition = activePosition
            ?: if (exercise.sets.isEmpty() && lastPosition < Int.MAX_VALUE) lastPosition + 1 else null
        if (exercise.snapshot?.isPerSideSet == true) {
            Text(
                text = "Результат на сторону",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp)
                    .testTag("workout-per-side-hint"),
            )
        }
        DurationExerciseWorkspace(
            exercise = exercise,
            plannedGoal = effectiveTarget.goal,
            timer = timer,
            sessionTargetSeconds = sessionDurationTargetSeconds,
            activePosition = durationActivePosition,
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
            onAddExtraSet = { onAddSetRow(lastPosition) },
            modifier = modifier,
        )
        return
    }
    val snapshotMethod = exercise.snapshot?.weightRecordingMethod
    val isPerSideSet = exercise.snapshot?.isPerSideSet == true
    val isBandExercise = exercise.type == ExerciseType.WEIGHT_AND_REPS &&
        isBandPrimaryEquipment(exercise.snapshot?.primaryEquipment)
    SetHeadings(
        type = exercise.type,
        distanceUnit = distanceUnit,
        onSetDistanceUnit = onSetDistanceUnit,
        metrics = metrics,
        weightRecordingMethod = snapshotMethod,
        isPerSideSet = isPerSideSet,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
    )
    LazyColumn(
        modifier.fillMaxWidth().testTag("workout-sets"),
        state = listState,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (exercise.type == ExerciseType.WEIGHT_AND_REPS || isPerSideSet || isBandExercise) {
            item(key = "load-accounting-hints") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (exercise.type == ExerciseType.WEIGHT_AND_REPS) {
                        val effectiveMethod = snapshotMethod ?: WeightRecordingMethod.TOTAL_WEIGHT
                        Text(
                            text = weightMeaningLabel(effectiveMethod, isPerSideSet),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("workout-weight-meaning"),
                        )
                    } else if (isPerSideSet) {
                        Text(
                            text = "Результат на сторону",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("workout-per-side-hint"),
                        )
                    }
                    if (isBandExercise) {
                        Text(
                            text = BAND_LOAD_WARNING,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("workout-band-warning"),
                        )
                    }
                }
            }
        }
        items(rowCount, key = { rowPosition(it, removedPositions) }) { index ->
            val position = rowPosition(index, removedPositions)
            val number = index + 1
            val loggedSet = logged[position]
            val canSwipeCancelLogged = loggedSet != null
            val rowKind = when {
                loggedSet != null -> 0
                position == activePosition -> 1
                else -> 2
            }
            SwipeToRevealDelete(
                description = "Удалить подход $number",
                modifier = Modifier
                    .animateItem()
                    .testTag("workout-set-row-$number")
                    .animateContentSize(animationSpec = tween(220, easing = FastOutSlowInEasing)),
                endAction = if (canSwipeCancelLogged) {
                    SwipeAction(
                        label = "Отменить ввод",
                        contentDescription = "Отменить ввод подхода $number",
                        onClick = {
                            focus.clearFocus()
                            onClearFocusRequest()
                            onCancelLoggedSet(position)
                        },
                    )
                } else {
                    null
                },
                onDelete = {
                    focus.clearFocus()
                    onClearFocusRequest()
                    onDeleteRow(position, number, loggedSet != null)
                },
            ) {
                Crossfade(
                    targetState = rowKind,
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    label = "set-row-state-$position",
                ) { kind ->
                    when (kind) {
                        0 -> {
                            val currentLogged = loggedSet
                            if (currentLogged != null) {
                                val prMark = preliminaryPrs[position]
                                LoggedSetRow(
                                    number = number,
                                    set = currentLogged,
                                    effectiveGoal = effectiveTarget.goal,
                                    distanceUnit = distanceUnit,
                                    singleMeasureCentered = isSingleMeasureTable,
                                    metrics = metrics,
                                    preliminaryPr = prMark,
                                    animatePrPulse = celebrateAnimationsEnabled && celebratePosition == position,
                                    onOpenPreliminaryPr = prMark?.let { mark ->
                                        { onOpenPreliminaryPr(number, mark) }
                                    },
                                ) {
                                    focus.clearFocus()
                                    onOpenSetEditor(number, currentLogged)
                                }
                            }
                        }
                        1 -> {
                            val measuring = timer?.let { it.matches(exercise) && it.position == position } == true
                            val rowSuggestion = suggestionFor(position)
                            val armedForRow = restGuardArmed != null && restGuardArmed.position == position
                            val resetVersion = rows.resetVersions[position]
                            val draftInput = (rows.inputs[position] ?: SetInput(exercise.type, distanceUnit = distanceUnit))
                                .copy(distanceUnit = distanceUnit)
                            Column(modifier = Modifier.fillMaxWidth()) {
                                key(resetVersion) {
                                    DraftSetRow(
                                        number = number,
                                        input = draftInput,
                                        resetKey = resetVersion,
                                        suggestion = rowSuggestion,
                                        enabled = !measuring && !saving,
                                        restGuardActive = restGuardActive,
                                        restGuardArmed = armedForRow,
                                        restGuardArmedKey = restGuardArmed?.armedAtMillis,
                                        remainingRestMillis = remainingRestMillis,
                                        distanceUnit = distanceUnit,
                                        metrics = metrics,
                                        onInput = { field, text -> onChangeDraft(position, field, text) },
                                        onQuickAdjust = { delta -> onQuickAdjustMeasure(position, delta) },
                                        onCancelInput = {
                                            focus.clearFocus()
                                            onCancelInput(position)
                                        },
                                        onLog = { onLogSet(position) },
                                    )
                                }
                                if (exercise.snapshot?.bodyWeightParticipation == BodyWeightParticipation.FULL &&
                                    (exercise.type == ExerciseType.WEIGHT_AND_REPS || exercise.type == ExerciseType.REPS)
                                ) {
                                    val draftWeightKg = draftInput.weight.trim().replace(',', '.').toDoubleOrNull()
                                        ?: rowSuggestion?.weight?.trim()?.replace(',', '.')?.toDoubleOrNull()
                                    EstimatedLoadBanner(
                                        exercise = exercise,
                                        weightKg = draftWeightKg,
                                        resolvedBodyWeight = resolvedBodyWeight,
                                        onOpenQuickBodyWeight = {
                                            focus.clearFocus()
                                            onOpenQuickBodyWeight()
                                        },
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                }
                            }
                        }
                        else -> {
                            FutureSetRow(
                                number = number,
                                exercise = exercise,
                                effectiveGoal = effectiveTarget.goal,
                                distanceUnit = distanceUnit,
                                metrics = metrics,
                            )
                        }
                    }
                }
            }
        }
        if (activePosition == null &&
            exercise.snapshot?.bodyWeightParticipation == BodyWeightParticipation.FULL &&
            (exercise.type == ExerciseType.WEIGHT_AND_REPS || exercise.type == ExerciseType.REPS)
        ) {
            item(key = "estimated-load-post-sets") {
                val lastWeightKg = (exercise.sets.lastOrNull()?.result as? SetResult.WeightAndReps)?.weightKg
                EstimatedLoadBanner(
                    exercise = exercise,
                    weightKg = lastWeightKg,
                    resolvedBodyWeight = resolvedBodyWeight,
                    onOpenQuickBodyWeight = {
                        focus.clearFocus()
                        onOpenQuickBodyWeight()
                    },
                )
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
        if (exercise.type == ExerciseType.WEIGHT_AND_REPS) {
            item(key = "load-accounting-actions") {
                val supportsPlatesOnly = supportsPlatesOnlyMode(
                    exerciseType = exercise.type,
                    weightRecordingMethod = snapshotMethod,
                    primaryEquipment = exercise.snapshot?.primaryEquipment ?: PrimaryEquipment.Unspecified,
                )
                val platesOnly = supportsPlatesOnly &&
                    exercise.snapshot?.machineStartingResistanceMode == MachineStartingResistanceMode.PLATES_ONLY
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = activePosition != null && rows.calculatorParams[activePosition] != null,
                        onClick = {
                            if (activePosition != null) {
                                focus.clearFocus()
                                onOpenWeightCalculator(activePosition)
                            }
                        },
                        enabled = !saving && activePosition != null,
                        label = { Text("Калькулятор") },
                        modifier = Modifier.testTag("workout-weight-calculator-button"),
                    )
                    if (supportsPlatesOnly) {
                        FilterChip(
                            selected = platesOnly,
                            onClick = {
                                focus.clearFocus()
                                onTogglePlatesOnly(!platesOnly)
                            },
                            enabled = !saving,
                            label = { Text("Только блины") },
                            modifier = Modifier.testTag("workout-plates-only-toggle"),
                        )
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
private fun SetHeadings(
    type: ExerciseType,
    distanceUnit: DistanceUnit,
    onSetDistanceUnit: (DistanceUnit) -> Unit,
    metrics: SetTableMetrics,
    weightRecordingMethod: WeightRecordingMethod? = null,
    isPerSideSet: Boolean = false,
    modifier: Modifier = Modifier,
) {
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
                    .padding(start = metrics.rowPadStart, end = metrics.rowPadEnd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(metrics.colGap),
            ) {
                Text(
                    text = "№",
                    modifier = Modifier.width(metrics.numberColWidth),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (type.hasWeightField) {
                    Text(
                        text = weightColumnLabel(weightRecordingMethod),
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                val baseMeasureHeading = when (type) {
                    ExerciseType.DISTANCE -> "Дистанция"
                    ExerciseType.REPS -> "Повторения"
                    ExerciseType.DURATION -> "Время, с"
                    else -> type.measureLabel
                }
                Text(
                    text = if (isPerSideSet && type != ExerciseType.DISTANCE) {
                        "$baseMeasureHeading (на сторону)"
                    } else {
                        baseMeasureHeading
                    },
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Box(modifier = Modifier.width(metrics.actionColWidth))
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
private fun DurationStepButton(
    label: String,
    description: String,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = MaterialTheme.colorScheme.surface,
        contentColor = if (enabled) MaterialTheme.colorScheme.onSurface else FittyTheme.colors.textDisabled,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, FittyTheme.colors.quickChipBorder),
        modifier = Modifier
            .height(48.dp)
            .width(44.dp)
            .testTag(tag)
            .semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = FittyTheme.typography.metric.copy(fontSize = 15.sp, lineHeight = 16.sp),
                maxLines = 1,
            )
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
    effectiveGoal: ExerciseGoal?,
    distanceUnit: DistanceUnit,
    metrics: SetTableMetrics,
) {
    val isSingleMeasure = !exercise.type.hasWeightField
    val slotShape = MaterialTheme.shapes.small
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(0.5f)
            .padding(start = metrics.rowPadStart, end = metrics.rowPadEnd, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(metrics.colGap),
    ) {
        Box(modifier = Modifier.width(metrics.numberColWidth), contentAlignment = Alignment.Center) {
            SetNumberBadge(number = number, style = SetNumberStyle.Future)
        }
        if (isSingleMeasure) {
            val preview = when (val goal = effectiveGoal) {
                is ExerciseGoal.Distance -> "${formatDistanceValue(goal.meters, distanceUnit)} ${distanceUnit.label}"
                is ExerciseGoal.Repetitions -> {
                    val min = goal.repetitions
                    val max = goal.maxRepetitions
                    if (max != null && max > min) "$min–$max повт." else "$min повт."
                }
                is ExerciseGoal.Duration -> formatMinSec(goal.seconds)
                else -> "—"
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(slotShape)
                    .background(MaterialTheme.colorScheme.background)
                    .border(1.5.dp, MaterialTheme.colorScheme.surfaceVariant, slotShape),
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
                        .clip(slotShape)
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.5.dp, MaterialTheme.colorScheme.surfaceVariant, slotShape),
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(slotShape)
                    .background(MaterialTheme.colorScheme.background)
                    .border(1.5.dp, MaterialTheme.colorScheme.surfaceVariant, slotShape),
            )
        }
        Box(modifier = Modifier.width(metrics.actionColWidth))
    }
}

@Composable
private fun DraftSetRow(
    number: Int,
    input: SetInput,
    resetKey: Any?,
    suggestion: SetInput?,
    enabled: Boolean,
    restGuardActive: Boolean,
    restGuardArmed: Boolean,
    restGuardArmedKey: Long?,
    remainingRestMillis: Long,
    distanceUnit: DistanceUnit,
    metrics: SetTableMetrics,
    onInput: (SetInputField, String) -> Unit,
    onQuickAdjust: (Double) -> Unit,
    onCancelInput: () -> Unit = {},
    onLog: () -> Unit,
) {
    val isSingleMeasure = !input.type.hasWeightField
    val hasManualEdit = input.weight.isNotBlank() || input.measure.isNotBlank()
    val hasUntouchedSuggestion = suggestion != null && !hasManualEdit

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
    val rowShape = MaterialTheme.shapes.medium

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
                .padding(start = metrics.rowPadStart, end = metrics.rowPadEnd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(metrics.colGap),
        ) {
            Box(modifier = Modifier.width(metrics.numberColWidth), contentAlignment = Alignment.Center) {
                if (hasManualEdit && enabled) {
                    Surface(
                        onClick = onCancelInput,
                        enabled = enabled,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("workout-cancel-input-$number")
                            .semantics { contentDescription = "Отменить ввод" },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            FittyGlyph(
                                icon = FittyIcon.Close,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                } else {
                    SetNumberBadge(
                        number = number,
                        style = if (hasManualEdit) SetNumberStyle.ActiveEdited else SetNumberStyle.ActiveSuggestion,
                    )
                }
            }
            if (isSingleMeasure) {
                if (input.type == ExerciseType.DURATION) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DurationStepButton(
                            label = "−5",
                            description = "Уменьшить время на 5 секунд",
                            enabled = enabled,
                            tag = "workout-duration-step-minus-5-$number",
                            onClick = { onQuickAdjust(-5.0) },
                        )
                        SingleMeasureCapsuleInput(
                            value = input.measure,
                            resetKey = resetKey,
                            placeholderText = suggestion?.measure.orEmpty(),
                            unitLabel = "с",
                            keyboardType = KeyboardType.Number,
                            enabled = enabled,
                            dashedSuggestion = hasUntouchedSuggestion,
                            hasValue = input.measure.isNotBlank(),
                            error = input.errors?.measure,
                            onValueChange = { onInput(SetInputField.Measure, it) },
                            modifier = Modifier.weight(1f),
                            fieldModifier = Modifier
                                .testTag("workout-${input.type.measureTag}-$number")
                                .semantics { contentDescription = "${input.type.measureLabel(distanceUnit)}, подход $number" },
                        )
                        DurationStepButton(
                            label = "+5",
                            description = "Увеличить время на 5 секунд",
                            enabled = enabled,
                            tag = "workout-duration-step-plus-5-$number",
                            onClick = { onQuickAdjust(5.0) },
                        )
                    }
                } else {
                    SingleMeasureCapsuleInput(
                        value = input.measure,
                        resetKey = resetKey,
                        placeholderText = suggestion?.measure.orEmpty(),
                        unitLabel = when (input.type) {
                            ExerciseType.DISTANCE -> distanceUnit.label
                            else -> "повт."
                        },
                        keyboardType = if (input.type == ExerciseType.DISTANCE) KeyboardType.Decimal else KeyboardType.Number,
                        enabled = enabled,
                        dashedSuggestion = hasUntouchedSuggestion,
                        hasValue = input.measure.isNotBlank(),
                        error = input.errors?.measure,
                        onValueChange = { onInput(SetInputField.Measure, it) },
                        modifier = Modifier.weight(1f),
                        fieldModifier = Modifier
                            .testTag("workout-${input.type.measureTag}-$number")
                            .semantics { contentDescription = "${input.type.measureLabel(distanceUnit)}, подход $number" },
                    )
                }
            } else {
                SetFields(
                    input = input,
                    onFieldChange = onInput,
                    enabled = enabled,
                    weightModifier = Modifier
                        .weight(1f)
                        .testTag("workout-weight-$number")
                        .semantics { contentDescription = "Вес, подход $number" },
                    measureModifier = Modifier
                        .weight(1f)
                        .testTag("workout-${input.type.measureTag}-$number")
                        .semantics { contentDescription = "${input.type.measureLabel(distanceUnit)}, подход $number" },
                    showLabels = false,
                    suggestion = suggestion,
                    centeredNumeric = true,
                    showInlineErrors = false,
                )
            }
            Box(
                modifier = Modifier.width(metrics.actionColWidth),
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
                    buttonSize = metrics.confirmButtonSize,
                    onClick = onLog,
                )
            }
        }
        val weightError = input.errors?.weight
        val measureError = input.errors?.measure
        if (weightError != null || measureError != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = metrics.rowPadStart, end = metrics.rowPadEnd),
                horizontalArrangement = Arrangement.spacedBy(metrics.colGap),
                verticalAlignment = Alignment.Top,
            ) {
                Box(Modifier.width(metrics.numberColWidth))
                if (input.type.hasWeightField) {
                    Box(Modifier.weight(1f)) {
                        if (weightError != null) {
                            Text(
                                text = weightError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
                Box(Modifier.weight(1f)) {
                    if (measureError != null) {
                        Text(
                            text = measureError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
                Box(Modifier.width(metrics.actionColWidth))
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
                        .padding(start = metrics.rowPadStart, end = metrics.rowPadEnd)
                        .testTag("workout-quick-adjust-row-$number"),
                    horizontalArrangement = Arrangement.spacedBy(metrics.colGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(metrics.numberColWidth))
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
                                shape = MaterialTheme.shapes.small,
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
                    Box(Modifier.width(metrics.actionColWidth))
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
                    .clip(MaterialTheme.shapes.small)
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
    buttonSize: Dp = 44.dp,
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
        targetValue = if (restGuardArmed) 1.02f else 1f,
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
                    val diameter = (minOf(size.width, size.height) - strokePx).coerceAtLeast(0f)
                    val topLeft = Offset(
                        x = (size.width - diameter) / 2f,
                        y = (size.height - diameter) / 2f,
                    )
                    val arcSize = Size(diameter, diameter)
                    drawArc(
                        color = ringTrackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                    val sweep = 360f * armedFraction.coerceIn(0f, 1f)
                    if (sweep > 0.5f) {
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round),
                        )
                    }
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
    effectiveGoal: ExerciseGoal?,
    result: SetResult,
    distanceUnit: DistanceUnit,
): LoggedPlanBadge? {
    return when (result) {
        is SetResult.Distance -> {
            val targetMeters = (effectiveGoal as? ExerciseGoal.Distance)?.meters ?: return null
            val diff = result.meters - targetMeters
            when {
                kotlin.math.abs(diff) < 0.01 -> LoggedPlanBadge("= план", LoggedPlanDeltaTone.Neutral)
                diff > 0.0 -> LoggedPlanBadge("+${formatDistanceValue(diff, distanceUnit)} ${distanceUnit.label}", LoggedPlanDeltaTone.Plus)
                else -> LoggedPlanBadge("−${formatDistanceValue(-diff, distanceUnit)} ${distanceUnit.label}", LoggedPlanDeltaTone.Minus)
            }
        }
        is SetResult.Reps -> {
            val repGoal = effectiveGoal as? ExerciseGoal.Repetitions ?: return null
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
    effectiveGoal: ExerciseGoal?,
    distanceUnit: DistanceUnit,
    singleMeasureCentered: Boolean,
    metrics: SetTableMetrics,
    preliminaryPr: PreliminarySetPr? = null,
    animatePrPulse: Boolean = false,
    onOpenPreliminaryPr: (() -> Unit)? = null,
    onEdit: () -> Unit,
) {
    Surface(
        onClick = onEdit,
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.semantics { contentDescription = "Изменить подход $number" },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(start = metrics.rowPadStart, end = metrics.rowPadEnd, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(metrics.colGap),
        ) {
            Box(modifier = Modifier.width(metrics.numberColWidth), contentAlignment = Alignment.Center) {
                SetNumberBadge(number = number, style = SetNumberStyle.Done)
            }
            val input = set.result.toInput(distanceUnit)
            if (singleMeasureCentered) {
                val (numText, unitText) = when (val r = set.result) {
                    is SetResult.Distance -> formatDistanceValue(r.meters, distanceUnit) to distanceUnit.label
                    is SetResult.Reps -> r.repetitions.toString() to "повт."
                    is SetResult.Duration -> formatMinSec(r.seconds) to ""
                    else -> input.measure to ""
                }
                val badge = loggedPlanBadgeFor(effectiveGoal, set.result, distanceUnit)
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
                            style = FittyTheme.typography.metric.copy(fontSize = 22.sp, lineHeight = 24.sp),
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
                modifier = Modifier.width(metrics.actionColWidth),
                contentAlignment = Alignment.Center,
            ) {
                if (preliminaryPr != null && onOpenPreliminaryPr != null) {
                    PreliminaryPrBadge(
                        number = number,
                        pr = preliminaryPr,
                        animatePulse = animatePrPulse,
                        onClick = onOpenPreliminaryPr,
                    )
                } else {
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
}


@Composable
private fun EstimatedLoadBanner(
    exercise: WorkoutExercise,
    weightKg: Double?,
    resolvedBodyWeight: ResolvedBodyWeight?,
    onOpenQuickBodyWeight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot = exercise.snapshot ?: return
    val participation = snapshot.bodyWeightParticipation
    if (participation != BodyWeightParticipation.FULL) return
    val method = snapshot.weightRecordingMethod
    val isPerSideSet = snapshot.isPerSideSet
    val estimated = calculateEstimatedPerRepLoad(
        exerciseType = exercise.type,
        participation = participation,
        weightRecordingMethod = method,
        weightKg = weightKg,
        bodyWeightKg = resolvedBodyWeight?.weightKg,
        isPerSideSet = isPerSideSet,
    )
    var formulaExpanded by rememberSaveable(exercise.id) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(180, easing = FastOutSlowInEasing)),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when {
            resolvedBodyWeight == null -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val label = if (estimated.perRepLoadKg != null) {
                        "Расчётная нагрузка ≥ ${formatDecimal(estimated.perRepLoadKg)} кг"
                    } else {
                        "Масса тела не указана"
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("workout-estimated-load-missing"),
                    )
                    TextButton(
                        onClick = onOpenQuickBodyWeight,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("workout-add-body-weight"),
                    ) {
                        Text("Добавить замер")
                    }
                }
            }
            estimated.incompletenessReason == EstimatedLoadIncompletenessReason.ASSISTANCE_EXCEEDS_BODY_WEIGHT -> {
                val assistance = weightKg ?: 0.0
                Text(
                    text = formatAssistanceExceedsBodyWeightExplanation(
                        bodyWeightKg = resolvedBodyWeight.weightKg,
                        assistanceKg = assistance,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workout-estimated-load-unknown"),
                )
            }
            estimated.perRepLoadKg != null && estimated.formula != null -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { formulaExpanded = !formulaExpanded }
                        .padding(vertical = 2.dp)
                        .testTag("workout-estimated-load"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Расчётная нагрузка ${formatDecimal(estimated.perRepLoadKg)} кг",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    FittyGlyph(
                        icon = FittyIcon.ChevronDown,
                        size = 16.dp,
                        modifier = Modifier.graphicsLayer {
                            rotationZ = if (formulaExpanded) 180f else 0f
                        },
                    )
                }
                if (formulaExpanded) {
                    Text(
                        text = formatEstimatedLoadFormula(estimated.formula),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("workout-estimated-load-formula"),
                    )
                }
            }
        }
        if (resolvedBodyWeight != null && resolvedBodyWeight.isStale) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Замер массы тела от ${resolvedBodyWeight.ageDays} дн. назад",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("workout-body-weight-stale"),
                )
                TextButton(
                    onClick = onOpenQuickBodyWeight,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.testTag("workout-update-body-weight"),
                ) {
                    Text("Обновить")
                }
            }
        }
    }
}
