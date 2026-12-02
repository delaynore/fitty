package com.delaynore.fitty.ui.workout

import androidx.compose.animation.core.Animatable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.domain.SetTimer
import com.delaynore.fitty.domain.formatRecommendation
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.FullWrapText
import com.delaynore.fitty.ui.theme.FittyTheme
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

    var holdProgress by remember { mutableFloatStateOf(0f) }
    var showHoldHint by remember { mutableStateOf(false) }
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(showHoldHint) {
        if (!showHoldHint) return@LaunchedEffect
        val pattern = listOf(-6f, 6f, -4f, 4f, -2f, 0f)
        pattern.forEach { target ->
            shakeOffset.animateTo(target, animationSpec = tween(durationMillis = 50))
        }
        delay(HOLD_HINT_MILLIS)
        showHoldHint = false
    }

    val containerColor = when {
        !hasLoggedSets -> MaterialTheme.colorScheme.surfaceContainer
        showHoldHint -> FittyTheme.colors.amberContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val borderColor = when {
        !hasLoggedSets -> MaterialTheme.colorScheme.outlineVariant
        showHoldHint -> FittyTheme.colors.amberBorder
        else -> FittyTheme.colors.primaryBorder
    }
    val textColor = when {
        !hasLoggedSets -> FittyTheme.colors.textDim
        showHoldHint -> FittyTheme.colors.amber
        holdProgress > 0.55f -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val label = when {
        showHoldHint && hasLoggedSets -> "Удерживайте 1,2 с"
        else -> "🏁 Завершить"
    }

    Box(
        modifier = modifier
            .height(48.dp)
            .offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
            .clip(CircleShape)
            .background(containerColor)
            .border(1.dp, borderColor, CircleShape)
            .testTag(testTagValue)
            .semantics {
                role = Role.Button
                contentDescription = if (hasLoggedSets) {
                    "Завершить тренировку, удерживайте 1,2 секунды"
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
                    var completed = false
                    val holdJob = scope.launch {
                        val steps = 30
                        val stepMs = HOLD_TO_FINISH_MILLIS / steps
                        for (i in 1..steps) {
                            delay(stepMs)
                            holdProgress = i.toFloat() / steps.toFloat()
                        }
                        completed = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        holdProgress = 0f
                        currentHoldComplete()
                    }
                    val up = waitForUpOrCancellation()
                    if (!completed) {
                        holdJob.cancel()
                        val wasShortTap = up != null && holdProgress < 0.3f
                        holdProgress = 0f
                        if (wasShortTap) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showHoldHint = true
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (hasLoggedSets && holdProgress > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .fillMaxWidth(holdProgress.coerceIn(0f, 1f))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = textColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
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

@Composable
internal fun CancelWorkoutSheet(
    dayName: String,
    loggedSetCount: Int,
    hasActiveTimer: Boolean,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirmCancel: () -> Unit,
) {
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
                    Text(
                        text = dayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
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
) {
    val totalExercises = workout.exercises.size
    val totalSets = workout.exercises.sumOf { it.sets.size }
    val completedExercises = workout.exercises.count { ex ->
        val planned = ex.recommendedSets
        if (planned != null && planned > 0) ex.sets.size >= planned else ex.sets.isNotEmpty()
    }

    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("workout-all-exercises-sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "ВСЕ УПРАЖНЕНИЯ",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "$completedExercises из $totalExercises выполн. · $totalSets подх.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            // Segmented workout progress strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                workout.exercises.forEachIndexed { idx, ex ->
                    val planned = ex.recommendedSets
                    val isDone = if (planned != null && planned > 0) ex.sets.size >= planned else ex.sets.isNotEmpty()
                    val isCurrent = idx == currentIndex
                    val color = when {
                        isDone -> MaterialTheme.colorScheme.primary
                        isCurrent -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(color),
                    )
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
                    .heightIn(max = 360.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                itemsIndexed(workout.exercises, key = { _, ex -> ex.id }) { idx, ex ->
                    val planned = ex.recommendedSets
                    val isDone = if (planned != null && planned > 0) ex.sets.size >= planned else ex.sets.isNotEmpty()
                    val isCurrent = idx == currentIndex
                    val counterText = if (planned != null && planned > 0) {
                        "${ex.sets.size}/$planned"
                    } else {
                        "${ex.sets.size}"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable(enabled = !saving) { onSelectExercise(idx) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Timeline node
                        Box(
                            modifier = Modifier.width(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                isDone -> Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "✓",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                }
                                isCurrent -> Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                    )
                                }
                                else -> Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ex.name,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Text(
                            text = counterText,
                            style = FittyTheme.typography.metric,
                            color = if (isDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            HorizontalDivider(color = FittyTheme.colors.surfaceHairline)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onRequestCancel,
                    enabled = !saving,
                    modifier = Modifier.testTag("all-exercises-cancel-button"),
                ) {
                    Text("Отменить", color = MaterialTheme.colorScheme.error)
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
    saving: Boolean,
    onDismiss: () -> Unit,
    onOpenReplacement: () -> Unit,
    onRevertReplacement: () -> Unit,
    replacementModule: @Composable () -> Unit,
) {
    val planText = formatRecommendation(exercise.recommendedSets, exercise.goal)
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
