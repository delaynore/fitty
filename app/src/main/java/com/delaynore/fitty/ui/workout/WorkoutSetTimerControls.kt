package com.delaynore.fitty.ui.workout

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.domain.SESSION_DURATION_MAX_SECONDS
import com.delaynore.fitty.domain.SetInput
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.SetTimer
import com.delaynore.fitty.domain.formatMinSec
import com.delaynore.fitty.ui.SetFields
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.delay

@Composable
internal fun RunningExerciseTimerBanner(
    timer: SetTimer,
    exerciseName: String,
    nowMillis: () -> Long,
    enabled: Boolean,
    onJumpToExercise: () -> Unit,
    onStop: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = rememberTimerTick(timer, nowMillis)
    val readout = timer.readout(now)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("workout-other-exercise-timer-banner"),
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, FittyTheme.colors.primaryBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = exerciseName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val status = if (readout.isOvertime) {
                    "Цель ✓ · ${readout.displayText}"
                } else {
                    "Идёт таймер · ${readout.displayText}"
                }
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            TextButton(
                onClick = onJumpToExercise,
                enabled = enabled,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text("Открыть")
            }
            Button(
                onClick = { onStop(timer.token) },
                enabled = enabled,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text("■ Стоп")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DurationExerciseWorkspace(
    exercise: WorkoutExercise,
    timer: SetTimer?,
    sessionTargetSeconds: Int?,
    activePosition: Int?,
    manualInput: SetInput,
    saving: Boolean,
    nowMillis: () -> Long,
    onStepSessionTarget: (Int) -> Unit,
    onStartTimer: (Int) -> Unit,
    onStopTimer: (String) -> Unit,
    onOpenSetEditor: (Int, LoggedSet) -> Unit,
    onManualInputChange: (SetInputField, String) -> Unit,
    onLogManualSet: (Int) -> Unit,
    onAddExtraSet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isRunningForThis = timer?.matches(exercise) == true
    val tickNow = rememberTimerTick(timer?.takeIf { isRunningForThis }, nowMillis)
    val readout = if (isRunningForThis && timer != null) timer.readout(tickNow) else null
    var showManualEntry by remember(exercise.id) { mutableStateOf(false) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val overtimeBg = MaterialTheme.colorScheme.primaryContainer
    val surfaceColor = MaterialTheme.colorScheme.surface

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 280 dp circular Exercise timer dial
        Box(
            modifier = Modifier
                .size(280.dp)
                .clip(CircleShape)
                .background(if (readout?.isOvertime == true) overtimeBg else surfaceColor)
                .testTag("workout-duration-dial"),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 10.dp.toPx()
                val inset = strokePx / 2f + 4.dp.toPx()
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
                val progress = readout?.progress ?: 0f
                if (isRunningForThis && progress > 0f) {
                    drawArc(
                        color = primaryColor,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (readout?.isOvertime == true) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = CircleShape,
                        modifier = Modifier.testTag("workout-duration-overtime-badge"),
                    ) {
                        Text(
                            text = "Цель ✓",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
                        )
                    }
                } else {
                    val subtitle = when {
                        isRunningForThis && timer?.goalAtMillis != null -> "Осталось"
                        isRunningForThis -> "Идёт время"
                        sessionTargetSeconds != null -> "Цель сегодня"
                        else -> "Без цели"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val centerText = when {
                    readout != null -> readout.displayText
                    sessionTargetSeconds != null -> formatMinSec(sessionTargetSeconds)
                    else -> "0:00"
                }
                Text(
                    text = centerText,
                    style = FittyTheme.typography.timer,
                    color = if (isRunningForThis) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("workout-duration-readout"),
                )

                if (isRunningForThis && timer != null) {
                    Button(
                        onClick = { onStopTimer(timer.token) },
                        enabled = !saving,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("workout-duration-stop"),
                    ) {
                        Text("■ Стоп")
                    }
                } else {
                    val canStart = !saving && timer == null && activePosition != null
                    Button(
                        onClick = { activePosition?.let(onStartTimer) },
                        enabled = canStart,
                        shape = CircleShape,
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("workout-duration-start"),
                    ) {
                        Text("Старт")
                    }
                }
            }
        }

        // Session target ("Цель сегодня") ±5 s stepper
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("workout-session-target-bar"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Цель сегодня",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = sessionTargetSeconds?.let(::formatMinSec) ?: "Без цели",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("workout-session-target-value"),
                    )
                }
                val controlsEnabled = !saving && !isRunningForThis
                FilledTonalIconButton(
                    onClick = { onStepSessionTarget(-1) },
                    enabled = controlsEnabled && sessionTargetSeconds != null,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("workout-session-target-minus")
                        .semantics { contentDescription = "Уменьшить цель на 5 секунд" },
                ) {
                    Text("−", style = MaterialTheme.typography.titleLarge)
                }
                FilledTonalIconButton(
                    onClick = { onStepSessionTarget(1) },
                    enabled = controlsEnabled && (sessionTargetSeconds == null || sessionTargetSeconds < SESSION_DURATION_MAX_SECONDS),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("workout-session-target-plus")
                        .semantics { contentDescription = "Увеличить цель на 5 секунд" },
                ) {
                    Text("+", style = MaterialTheme.typography.titleLarge)
                }
            }
        }

        // Logged duration chips
        if (exercise.sets.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Записанные подходы",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    exercise.sets.forEachIndexed { idx, set ->
                        val number = idx + 1
                        val seconds = (set.result as? SetResult.Duration)?.seconds ?: 0
                        Surface(
                            onClick = { onOpenSetEditor(number, set) },
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, FittyTheme.colors.primaryBorder),
                            modifier = Modifier
                                .testTag("workout-logged-duration-$number")
                                .semantics { contentDescription = "Изменить подход $number" },
                        ) {
                            Text(
                                text = "#$number · ${formatMinSec(seconds)}",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }

        // Extra set & manual duration entry
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (activePosition == null) {
                OutlinedButton(
                    onClick = onAddExtraSet,
                    enabled = !saving,
                ) {
                    Text("Ещё подход")
                }
            } else {
                TextButton(
                    onClick = { showManualEntry = !showManualEntry },
                    enabled = !saving && !isRunningForThis,
                    modifier = Modifier.testTag("workout-duration-manual-toggle"),
                ) {
                    Text(if (showManualEntry) "Скрыть ручной ввод" else "Ввести вручную")
                }
            }
        }

        if (showManualEntry && activePosition != null && !isRunningForThis) {
            val number = exercise.sets.size + 1
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SetFields(
                        input = manualInput,
                        onFieldChange = onManualInputChange,
                        enabled = !saving,
                        weightModifier = Modifier,
                        measureModifier = Modifier
                            .weight(1f)
                            .testTag("workout-duration-$number")
                            .semantics { contentDescription = "Время, сек, подход $number" },
                        showLabels = true,
                    )
                    Button(
                        onClick = { onLogManualSet(activePosition) },
                        enabled = !saving,
                        modifier = Modifier.semantics { contentDescription = "Записать подход $number" },
                    ) {
                        Text("✓")
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberTimerTick(timer: SetTimer?, nowMillis: () -> Long): Long {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentNow by rememberUpdatedState(nowMillis)
    var now by remember(timer) { mutableLongStateOf(currentNow()) }
    LaunchedEffect(timer, lifecycle) {
        if (timer == null || timer.stoppedAtMillis != null) {
            now = currentNow()
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                now = currentNow()
                val elapsed = timer.elapsedMillis(now)
                delay(minOf(250L, 1_000L - (elapsed % 1_000L)))
            }
        }
    }
    return now
}
