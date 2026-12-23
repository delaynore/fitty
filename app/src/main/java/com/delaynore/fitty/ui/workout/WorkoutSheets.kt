package com.delaynore.fitty.ui.workout

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.domain.LightenedSessionTarget
import com.delaynore.fitty.domain.ProgressionPrompt
import com.delaynore.fitty.domain.SetTimer
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.calculateLightenedSessionTarget
import com.delaynore.fitty.domain.formatLightenedSessionTarget
import com.delaynore.fitty.domain.formatMinSec
import com.delaynore.fitty.domain.formatRussianSetCount
import com.delaynore.fitty.domain.isWorkoutExerciseDone
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.FullWrapText
import com.delaynore.fitty.ui.LoadLamps
import com.delaynore.fitty.ui.buildSessionLoadLamps
import com.delaynore.fitty.ui.theme.FittyTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val HOLD_TO_FINISH_MILLIS = 1_200L
private const val HOLD_HINT_MILLIS = 2_000L

@Composable
internal fun HoldToFinishButton(
    hasLoggedSets: Boolean,
    enabled: Boolean,
    onZeroSetsTap: () -> Unit,
    onHoldComplete: () -> Unit,
    modifier: Modifier = Modifier,
    testTagValue: String = "workout-finish-button",
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentHasSets by rememberUpdatedState(hasLoggedSets)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentZeroTap by rememberUpdatedState(onZeroSetsTap)
    val currentHoldComplete by rememberUpdatedState(onHoldComplete)

    val holdAnim = remember { Animatable(0f) }
    var isHolding by remember { mutableStateOf(false) }
    var showHoldHint by remember { mutableStateOf(false) }
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(showHoldHint) {
        if (!showHoldHint) return@LaunchedEffect
        val pattern = listOf(-5f, 5f, -3.5f, 3.5f, -1.5f, 0f)
        pattern.forEach { target ->
            shakeOffset.animateTo(target, animationSpec = tween(durationMillis = 48))
        }
        delay(HOLD_HINT_MILLIS)
        showHoldHint = false
    }

    val holdScale by animateFloatAsState(
        targetValue = if (isHolding) 0.985f else 1f,
        animationSpec = tween(140, easing = FastOutSlowInEasing),
        label = "hold-finish-scale",
    )
    val holdProgress = holdAnim.value

    val containerColor = when {
        !hasLoggedSets -> MaterialTheme.colorScheme.surfaceContainer
        showHoldHint -> FittyTheme.colors.amberContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val borderColor = when {
        !hasLoggedSets -> MaterialTheme.colorScheme.outlineVariant
        showHoldHint -> FittyTheme.colors.amber
        else -> MaterialTheme.colorScheme.primary
    }
    val baseContentColor = when {
        !hasLoggedSets -> FittyTheme.colors.textDim
        showHoldHint -> FittyTheme.colors.onAmberContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Box(
        modifier = modifier
            .height(48.dp)
            .offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
            .graphicsLayer {
                scaleX = holdScale
                scaleY = holdScale
            }
            .clip(CircleShape)
            .background(containerColor)
            .border(1.5.dp, borderColor, CircleShape)
            .testTag(testTagValue)
            .semantics {
                role = Role.Button
                contentDescription = if (hasLoggedSets) {
                    "Завершить тренировку, удерживайте"
                } else {
                    "Завершить тренировку, нет записанных подходов"
                }
                onClick {
                    if (!currentEnabled) return@onClick false
                    if (!currentHasSets) {
                        currentZeroTap()
                    } else {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showHoldHint = true
                    }
                    true
                }
                onLongClick {
                    if (!currentEnabled) return@onLongClick false
                    if (!currentHasSets) {
                        currentZeroTap()
                    } else {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentHoldComplete()
                    }
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    if (!currentEnabled) {
                        waitForUpOrCancellation()
                        return@awaitEachGesture
                    }
                    if (!currentHasSets) {
                        val up = waitForUpOrCancellation()
                        if (up != null) currentZeroTap()
                        return@awaitEachGesture
                    }
                    showHoldHint = false
                    isHolding = true
                    var completed = false
                    val holdJob = scope.launch {
                        holdAnim.snapTo(0f)
                        holdAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = HOLD_TO_FINISH_MILLIS.toInt(),
                                easing = LinearEasing,
                            ),
                        )
                        completed = true
                        isHolding = false
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        holdAnim.snapTo(0f)
                        currentHoldComplete()
                    }
                    val up = waitForUpOrCancellation()
                    if (!completed) {
                        holdJob.cancel()
                        isHolding = false
                        val progressAtRelease = holdAnim.value
                        val wasShortTap = up != null && progressAtRelease < 0.3f
                        scope.launch {
                            holdAnim.animateTo(0f, animationSpec = tween(160, easing = FastOutSlowInEasing))
                        }
                        if (wasShortTap) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showHoldHint = true
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Layer 1: Base content (light text on tonal green / amber hint / dimmed zero-sets)
        HoldToFinishContent(
            hasLoggedSets = hasLoggedSets,
            showHoldHint = showHoldHint,
            contentColor = baseContentColor,
        )
        // Layer 2: Clipped lime fill + dark content — sweeps letter-by-letter at 60-120fps!
        if (hasLoggedSets && !showHoldHint && holdProgress > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        clipRect(right = size.width * holdProgress.coerceIn(0f, 1f)) {
                            this@drawWithContent.drawContent()
                        }
                    }
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                HoldToFinishContent(
                    hasLoggedSets = true,
                    showHoldHint = false,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun HoldToFinishContent(
    hasLoggedSets: Boolean,
    showHoldHint: Boolean,
    contentColor: Color,
) {
    Row(
        modifier = Modifier.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (showHoldHint && hasLoggedSets) {
            Text(
                text = "Удерживайте",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = contentColor,
                maxLines = 1,
                softWrap = false,
            )
        } else {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                Box(modifier = Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                    FittyGlyph(if (hasLoggedSets) FittyIcon.Flag else FittyIcon.Info)
                }
            }
            Text(
                text = "Завершить",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = contentColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
internal fun ProgressionPromptDetailSheet(
    prompt: ProgressionPrompt,
    onDismiss: () -> Unit,
) {
    val visuals = progressionPromptVisuals(prompt.direction)

    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .testTag("workout-progression-prompt-sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Surface(
                    color = visuals.iconContainerColor,
                    contentColor = visuals.accentColor,
                    shape = CircleShape,
                    modifier = Modifier.size(32.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        FittyGlyph(
                            icon = visuals.icon,
                            size = 16.dp,
                        )
                    }
                }
                Text(
                    text = prompt.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = visuals.titleColor,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("workout-progression-prompt-sheet-title"),
                )
            }
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = prompt.reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(14.dp)
                        .testTag("workout-progression-prompt-sheet-reason"),
                )
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("workout-progression-prompt-sheet-close"),
            ) {
                Text("Понятно")
            }
        }
    }
}

@Composable
internal fun FinishZeroSetsSheet(
    saving: Boolean,
    onReturnToWorkout: () -> Unit,
    onRequestCancelWorkout: () -> Unit,
) {
    FittyModalSheet(
        onDismissRequest = onReturnToWorkout,
        dismissible = !saving,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .testTag("workout-finish-zero-sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Нет записанных подходов",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
            ) {
                Text(
                    text = "Чтобы сохранить тренировку в историю, запишите хотя бы один подход. Если тренировка не состоялась, её можно отменить.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp),
                )
            }
            Button(
                onClick = onReturnToWorkout,
                enabled = !saving,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("Вернуться к тренировке")
            }
            TextButton(
                onClick = onRequestCancelWorkout,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Отменить тренировку", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
internal fun FinishWarningSheet(
    warning: WorkoutFinishCheck.NeedsWarning,
    saving: Boolean,
    error: String?,
    onReturnToWorkout: () -> Unit,
    onConfirmFinish: () -> Unit,
) {
    val bothItems = warning.runningTimerExerciseName != null && warning.manualDraftExerciseNames.isNotEmpty()
    val confirmLabel = if (bothItems || warning.manualDraftExerciseNames.size > 1) {
        "Завершить без этих подходов"
    } else {
        "Завершить без этого подхода"
    }

    FittyModalSheet(
        onDismissRequest = onReturnToWorkout,
        dismissible = !saving,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .testTag("workout-finish-warn-sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Есть незавершённый подход",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "✓ Сохранится в историю",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Подходов: ${warning.loggedSetCount} · Упражнений: ${warning.completedExerciseCount}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(FittyTheme.colors.amberContainer)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "⚠ Не сохранится при завершении",
                            style = MaterialTheme.typography.labelLarge,
                            color = FittyTheme.colors.amber,
                        )
                        warning.runningTimerExerciseName?.let { name ->
                            FullWrapText(
                                text = "Идёт таймер упражнения: $name",
                                style = MaterialTheme.typography.bodyMedium,
                                color = FittyTheme.colors.onAmberContainer,
                            )
                        }
                        warning.manualDraftExerciseNames.forEach { name ->
                            FullWrapText(
                                text = "Неподтверждённый черновик: $name",
                                style = MaterialTheme.typography.bodyMedium,
                                color = FittyTheme.colors.onAmberContainer,
                            )
                        }
                    }
                }
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Button(
                onClick = onReturnToWorkout,
                enabled = !saving,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("Вернуться к тренировке")
            }
            OutlinedButton(
                onClick = onConfirmFinish,
                enabled = !saving,
                border = BorderStroke(1.dp, FittyTheme.colors.amberBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = FittyTheme.colors.amberContainer,
                    contentColor = FittyTheme.colors.amber,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("workout-finish-warn-confirm"),
            ) {
                Text(confirmLabel)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CancelWorkoutSheet(
    dayName: String,
    loggedSetCount: Int,
    hasActiveTimer: Boolean,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirmCancel: () -> Unit,
    weekVariant: WeekVariant = WeekVariant.REGULAR,
    isLightened: Boolean = false,
) {
    val lamps = buildSessionLoadLamps(weekVariant, isLightened)
    FittyModalSheet(
        onDismissRequest = onDismiss,
        dismissible = !saving,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .testTag("workout-cancel-sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Отменить тренировку?",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = dayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (lamps.isNotEmpty()) {
                            LoadLamps(
                                lamps = lamps,
                                modifier = Modifier.testTag("workout-cancel-lamps"),
                            )
                        }
                    }
                    Text(
                        text = if (loggedSetCount > 0) {
                            "Записано подходов: $loggedSetCount. Они будут удалены и не попадут в историю."
                        } else {
                            "Текущая тренировка будет удалена без сохранения в историю."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (hasActiveTimer) {
                        Text(
                            text = "Активные таймеры и уведомления будут остановлены.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FittyTheme.colors.amber,
                        )
                    }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = onConfirmCancel,
                enabled = !saving,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("workout-cancel-confirm"),
            ) {
                Text("Отменить тренировку")
            }
            TextButton(
                onClick = onDismiss,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Оставить тренировку")
            }
        }
    }
}

@Composable
internal fun AllExercisesSheet(
    workout: WorkoutSession,
    currentIndex: Int,
    runningTimer: SetTimer?,
    runningTimerExercise: WorkoutExercise?,
    runningTimerIndex: Int,
    nowMillis: () -> Long,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSelectExercise: (Int) -> Unit,
    onStopTimer: (String) -> Unit,
    onRequestCancel: () -> Unit,
    onZeroSetsFinishTap: () -> Unit,
    onHoldFinishComplete: () -> Unit,
    effectiveTargetFor: (WorkoutExercise) -> LightenedSessionTarget = {
        calculateLightenedSessionTarget(it, workout.summary.activeLighteningMode)
    },
) {
    val totalExercises = workout.exercises.size
    val totalSets = workout.exercises.sumOf { it.sets.size }
    val isEased = workout.summary.activeLighteningMode != null
    val completedExercises = workout.exercises.count { ex ->
        isWorkoutExerciseDone(ex, effectiveTargetFor(ex).sets)
    }

    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("workout-all-exercises-sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Все упражнения",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "$completedExercises из $totalExercises выполнено · ${formatRussianSetCount(totalSets)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Segmented workout progress strip (.allex-segbar)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                workout.exercises.forEachIndexed { idx, ex ->
                    val isDone = isWorkoutExerciseDone(ex, effectiveTargetFor(ex).sets)
                    val isCurrent = idx == currentIndex
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isDone -> MaterialTheme.colorScheme.primary
                                    isCurrent -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                            ),
                    ) {
                        if (isCurrent && !isDone) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(0.55f)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                    }
                }
            }

            if (runningTimer != null && runningTimerExercise != null && runningTimerIndex >= 0) {
                RunningExerciseTimerBanner(
                    timer = runningTimer,
                    exerciseName = runningTimerExercise.name,
                    nowMillis = nowMillis,
                    enabled = !saving,
                    onJumpToExercise = { onSelectExercise(runningTimerIndex) },
                    onStop = onStopTimer,
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                itemsIndexed(workout.exercises, key = { _, ex -> ex.id }) { idx, ex ->
                    val effectiveTarget = effectiveTargetFor(ex)
                    val planned = effectiveTarget.sets
                    val isDone = isWorkoutExerciseDone(ex, planned)
                    val isCurrent = idx == currentIndex
                    val prevDone = idx > 0 && isWorkoutExerciseDone(
                        workout.exercises[idx - 1],
                        effectiveTargetFor(workout.exercises[idx - 1]).sets,
                    )
                    val isLive = runningTimer?.matches(ex) == true
                    val planText = formatLightenedSessionTarget(effectiveTarget, includeHint = isEased)
                    val counterText = if (planned != null && planned > 0) {
                        "${ex.sets.size}/$planned"
                    } else {
                        "${ex.sets.size}"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clickable(enabled = !saving) { onSelectExercise(idx) }
                            .padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                    ) {
                        // Connected vertical timeline rail (.allex-c-rail)
                        Column(
                            modifier = Modifier
                                .width(24.dp)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .weight(1f)
                                    .heightIn(min = 10.dp)
                                    .background(
                                        when {
                                            idx == 0 -> Color.Transparent
                                            prevDone -> FittyTheme.colors.primaryBorder
                                            else -> MaterialTheme.colorScheme.outlineVariant
                                        },
                                    ),
                            )
                            Box(
                                modifier = Modifier
                                    .size(if (isCurrent && !isDone) 26.dp else 20.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isCurrent && !isDone) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        } else {
                                            Color.Transparent
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isDone -> MaterialTheme.colorScheme.primary
                                                isCurrent -> MaterialTheme.colorScheme.primaryContainer
                                                else -> MaterialTheme.colorScheme.surface
                                            },
                                        )
                                        .border(
                                            width = 2.dp,
                                            color = when {
                                                isDone || isCurrent -> MaterialTheme.colorScheme.primary
                                                else -> FittyTheme.colors.outlineStrong
                                            },
                                            shape = CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isDone) {
                                        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onPrimary) {
                                            Box(Modifier.size(13.dp), contentAlignment = Alignment.Center) {
                                                FittyGlyph(FittyIcon.Check)
                                            }
                                        }
                                    } else {
                                        Text(
                                            text = (idx + 1).toString(),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = if (isCurrent) MaterialTheme.colorScheme.primary else FittyTheme.colors.textDim,
                                        )
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .weight(1f)
                                    .heightIn(min = 10.dp)
                                    .background(
                                        when {
                                            idx == workout.exercises.lastIndex -> Color.Transparent
                                            isDone -> FittyTheme.colors.primaryBorder
                                            else -> MaterialTheme.colorScheme.outlineVariant
                                        },
                                    ),
                            )
                        }

                        // Exercise card body (.allex-c-body)
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 2.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(
                                    if (isCurrent) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = ex.name,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 14.5.sp,
                                        lineHeight = 19.sp,
                                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (planText != null) {
                                        Text(
                                            text = "План $planText",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (isCurrent) {
                                        Text(
                                            text = "· сейчас",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                        )
                                    }
                                    runningTimer?.takeIf { isLive }?.let { activeTimer ->
                                        val elapsedSec = activeTimer.readout(nowMillis()).elapsedSeconds
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = CircleShape,
                                        ) {
                                            Text(
                                                text = "● ${formatMinSec(elapsedSec)}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            Text(
                                text = counterText,
                                style = FittyTheme.typography.metric.copy(fontSize = 20.sp, lineHeight = 20.sp),
                                color = if (isDone || isCurrent) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    FittyTheme.colors.textDim
                                },
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = onRequestCancel,
                    enabled = !saving,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.52f),
                    contentColor = MaterialTheme.colorScheme.error,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, FittyTheme.colors.errorBorder),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("all-exercises-cancel-button"),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Отменить",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                        )
                    }
                }
                HoldToFinishButton(
                    hasLoggedSets = totalSets > 0,
                    enabled = !saving,
                    onZeroSetsTap = onZeroSetsFinishTap,
                    onHoldComplete = onHoldFinishComplete,
                    modifier = Modifier.weight(1f),
                    testTagValue = "all-exercises-finish-button",
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExerciseTechniqueSheet(
    exercise: WorkoutExercise,
    exerciseIndex: Int,
    exerciseCount: Int,
    catalogExercise: CatalogExercise?,
    onDismiss: () -> Unit,
    replacementModule: @Composable () -> Unit,
    effectiveTarget: LightenedSessionTarget = LightenedSessionTarget(exercise.recommendedSets, exercise.goal),
    isLightenedMode: Boolean = false,
) {
    val planText = formatLightenedSessionTarget(effectiveTarget, includeHint = isLightenedMode)
    val kicker = if (planText != null) {
        "Упражнение ${exerciseIndex + 1} из $exerciseCount · План $planText"
    } else {
        "Упражнение ${exerciseIndex + 1} из $exerciseCount"
    }

    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .testTag("workout-technique-sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = kicker,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FullWrapText(
                text = exercise.name,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // Compact inline metadata line: Primary muscle · assisting · equipment · 3-bar difficulty
            if (catalogExercise != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    catalogExercise.primaryMuscle?.let { primary ->
                        Text(
                            text = primary.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (catalogExercise.assistingMuscles.isNotEmpty()) {
                        Text(
                            text = "· ${catalogExercise.assistingMuscles.joinToString(", ") { it.label }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (catalogExercise.equipment.isNotEmpty()) {
                        Text(
                            text = "· ${catalogExercise.equipment.joinToString(", ") { it.label }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    catalogExercise.difficulty?.let { diff ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text("·", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            DifficultyBars(diff)
                            Text(
                                text = diff.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Technique card (#141914)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Техника выполнения",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val techniqueText = catalogExercise?.technique?.trim().orEmpty()
                    if (techniqueText.isNotEmpty()) {
                        FullWrapText(
                            text = techniqueText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = "Описание техники пока не добавлено.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FittyTheme.colors.textDim,
                        )
                    }
                }
            }

            if (exercise.catalogExerciseId != null || exercise.originalExercise != null) {
                replacementModule()
            }
        }
    }
}

@Composable
private fun DifficultyBars(difficulty: TechniqueDifficulty) {
    val filledCount = when (difficulty) {
        TechniqueDifficulty.BEGINNER -> 1
        TechniqueDifficulty.INTERMEDIATE -> 2
        TechniqueDifficulty.ADVANCED -> 3
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        for (level in 1..3) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((5 + level * 3).dp)
                    .clip(CircleShape)
                    .background(
                        if (level <= filledCount) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                    ),
            )
        }
    }
}

private const val HOUR_MILLIS = 3_600_000L
private const val DAY_MILLIS = 86_400_000L

@Composable
internal fun QuickBodyWeightSheet(
    state: QuickBodyWeightSheetState,
    onDismiss: () -> Unit,
    onWeightTextChange: (String) -> Unit,
    onMinuteChange: (Long) -> Unit,
    onSave: () -> Unit,
) {
    val dateTimeText = remember(state.recordedAtMinuteMillis) {
        SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.forLanguageTag("ru"))
            .format(Date(state.recordedAtMinuteMillis))
    }
    FittyModalSheet(
        onDismissRequest = onDismiss,
        dismissible = !state.saving,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Масса тела",
                style = MaterialTheme.typography.titleLarge,
            )
            DraftTextField(
                value = state.weightText,
                onValueChange = onWeightTextChange,
                resetKey = state.draftResetVersion,
                enabled = !state.saving,
                label = { Text("Масса тела, кг") },
                placeholder = { Text("Например, 80") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick-body-weight-input"),
            )
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Дата и время замера",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = dateTimeText,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.testTag("quick-body-weight-datetime"),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedButton(
                            onClick = { onMinuteChange(state.recordedAtMinuteMillis - DAY_MILLIS) },
                            enabled = !state.saving,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("quick-body-weight-minus-day"),
                        ) {
                            Text("−1 дн")
                        }
                        OutlinedButton(
                            onClick = { onMinuteChange(state.recordedAtMinuteMillis - HOUR_MILLIS) },
                            enabled = !state.saving,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("quick-body-weight-minus-hour"),
                        ) {
                            Text("−1 ч")
                        }
                        OutlinedButton(
                            onClick = { onMinuteChange(state.recordedAtMinuteMillis + HOUR_MILLIS) },
                            enabled = !state.saving,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("quick-body-weight-plus-hour"),
                        ) {
                            Text("+1 ч")
                        }
                        OutlinedButton(
                            onClick = { onMinuteChange(state.recordedAtMinuteMillis + DAY_MILLIS) },
                            enabled = !state.saving,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("quick-body-weight-plus-day"),
                        ) {
                            Text("+1 дн")
                        }
                    }
                }
            }
            state.warnings.forEach { Text(it) }
            if (state.hasConflicts) Text("Заменить существующий замер за эту минуту?")
            state.error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("quick-body-weight-error"),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !state.saving,
                ) {
                    Text("Отмена")
                }
                Button(
                    onClick = onSave,
                    enabled = !state.saving,
                    modifier = Modifier.testTag("quick-body-weight-save"),
                ) {
                    Text(if (state.hasConflicts || state.warnings.isNotEmpty()) "Подтвердить" else "Сохранить")
                }
            }
        }
    }
}
