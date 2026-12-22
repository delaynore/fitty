package com.delaynore.fitty.ui.workout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.domain.ExerciseTimerReadout
import com.delaynore.fitty.domain.PreliminarySetKey
import com.delaynore.fitty.domain.PreliminarySetRecordSummary
import com.delaynore.fitty.domain.SESSION_DURATION_MAX_SECONDS
import com.delaynore.fitty.domain.SetInput
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.SetTimer
import com.delaynore.fitty.domain.formatMinSec
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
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
        color = FittyTheme.colors.revertBarBg,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, FittyTheme.colors.primaryBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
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
            Surface(
                onClick = onJumpToExercise,
                enabled = enabled,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape,
            ) {
                Text(
                    text = "Открыть",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                )
            }
            TextButton(
                onClick = { onStop(timer.token) },
                enabled = enabled,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text("■ Стоп", color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

internal enum class DurationEntryMode { Auto, Manual }

@Composable
internal fun DurationModeToggle(
    mode: DurationEntryMode,
    manualEnabled: Boolean,
    enabled: Boolean = true,
    onSelect: (DurationEntryMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val innerPadding = 3.dp
    val options = listOf(
        Triple(DurationEntryMode.Auto, "Авто", "workout-duration-mode-auto"),
        Triple(DurationEntryMode.Manual, "Вручную", "workout-duration-mode-manual"),
    )
    Surface(
        modifier = modifier
            .width(204.dp)
            .height(38.dp)
            .testTag("workout-duration-mode-toggle"),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = CircleShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val segmentWidth = maxWidth / 2
            val pillOffset by animateDpAsState(
                targetValue = if (mode == DurationEntryMode.Manual) segmentWidth else 0.dp,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "duration-mode-pill",
            )
            Box(
                modifier = Modifier
                    .offset { IntOffset(pillOffset.roundToPx(), 0) }
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
            Row(modifier = Modifier.fillMaxSize()) {
                options.forEach { (optionMode, label, tag) ->
                    val selected = mode == optionMode
                    val optionEnabled = enabled && (optionMode == DurationEntryMode.Auto || manualEnabled)
                    val textColor by animateColorAsState(
                        targetValue = when {
                            selected -> MaterialTheme.colorScheme.onPrimary
                            optionEnabled -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> FittyTheme.colors.textDisabled
                        },
                        animationSpec = tween(durationMillis = 180),
                        label = "duration-mode-text-$tag",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .selectable(
                                selected = selected,
                                enabled = optionEnabled,
                                role = Role.RadioButton,
                                onClick = { onSelect(optionMode) },
                            )
                            .testTag(tag),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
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

@Composable
internal fun DurationExerciseWorkspace(
    exercise: WorkoutExercise,
    plannedGoal: ExerciseGoal? = exercise.goal,
    timer: SetTimer?,
    sessionTargetSeconds: Int?,
    activePosition: Int?,
    saving: Boolean,
    nowMillis: () -> Long,
    onStepSessionTarget: (Int) -> Unit,
    onStartTimer: (Int) -> Unit,
    onStopTimer: (String) -> Unit,
    onOpenSetEditor: (Int, LoggedSet) -> Unit,
    onAddExtraSet: () -> Unit,
    preliminarySetRecords: Map<PreliminarySetKey, PreliminarySetRecordSummary> = emptyMap(),
    celebratedSetEvent: WorkoutEvent.SetRecordCelebrated? = null,
    onOpenRecordDetails: (PreliminarySetKey) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val activeTimer = timer?.takeIf { it.matches(exercise) }
    val isRunningForThis = activeTimer != null
    val tickNow = rememberTimerTick(activeTimer, nowMillis)
    val readout = activeTimer?.readout(tickNow)

    val compactScreen = LocalConfiguration.current.screenWidthDp < 380
    val dialSize = if (compactScreen) 238.dp else 268.dp
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val isOvertime = readout?.isOvertime == true
    val stopBgColor by animateColorAsState(
        targetValue = if (isOvertime) FittyTheme.colors.overtimeDialBg else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = tween(260),
        label = "duration-stop-bg",
    )

    fun displayNumber(position: Int): Int = position - exercise.removedPositions.count { it < position }
    val stagePosition = activeTimer?.position ?: activePosition
    val currentSetNumber = stagePosition?.let(::displayNumber) ?: (exercise.sets.size + 1)
    val chipPositions = remember(exercise.sets, activePosition, activeTimer?.position) {
        buildList {
            exercise.sets.forEach { add(it.position) }
            activePosition?.let { if (it !in this) add(it) }
            activeTimer?.position?.let { if (it !in this) add(it) }
        }.sorted()
    }
    val loggedByPosition = remember(exercise.sets) { exercise.sets.associateBy(LoggedSet::position) }
    val plannedSeconds = (plannedGoal as? ExerciseGoal.Duration)?.seconds?.takeIf { it > 0 }
    val goalSeconds = activeTimer?.goalAtMillis?.let { goalAt ->
        ((goalAt - activeTimer.startedAtMillis) / 1_000L).toInt().coerceAtLeast(0)
    } ?: sessionTargetSeconds

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Horizontal row of logged set chips + current set chip (.plank-chips)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(top = 6.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            chipPositions.forEach { pos ->
                val number = displayNumber(pos)
                val loggedSet = loggedByPosition[pos]
                if (loggedSet != null) {
                    val seconds = (loggedSet.result as? SetResult.Duration)?.seconds ?: 0
                    val recordKey = PreliminarySetKey(exercise.id, loggedSet.position)
                    val recordSummary = preliminarySetRecords[recordKey]
                    val celebrationToken = celebratedSetEvent
                        ?.takeIf { it.exerciseId == exercise.id && it.position == loggedSet.position }
                        ?.token
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Surface(
                            onClick = { onOpenSetEditor(number, loggedSet) },
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            shape = CircleShape,
                            modifier = Modifier
                                .height(40.dp)
                                .testTag("workout-logged-duration-$number")
                                .semantics { contentDescription = "Изменить подход $number" },
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "$number · ${formatMinSec(seconds)} ✓",
                                    style = FittyTheme.typography.metric.copy(fontSize = 17.sp, lineHeight = 20.sp),
                                    maxLines = 1,
                                )
                            }
                        }
                        if (recordSummary?.hasNewRecord == true) {
                            PreliminaryRecordBadgeButton(
                                number = number,
                                celebrationToken = celebrationToken,
                                onClick = { onOpenRecordDetails(recordKey) },
                            )
                        } else if (recordSummary?.hasMatchedOnly == true) {
                            MatchedRecordChip(
                                number = number,
                                onClick = { onOpenRecordDetails(recordKey) },
                            )
                        }
                    }
                } else {
                    val runningThisChip = activeTimer?.position == pos
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        contentColor = MaterialTheme.colorScheme.primary,
                        shape = CircleShape,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.height(40.dp),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "$number · ${if (runningThisChip) "идёт" else "…"}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Centered stage (.plank-stage)
        val allSetsCompleted = activePosition == null && exercise.sets.isNotEmpty() && !isRunningForThis
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = if (allSetsCompleted) "ВСЕ ПОДХОДЫ ВЫПОЛНЕНЫ ✓" else "ПОДХОД $currentSetNumber",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                ),
                color = MaterialTheme.colorScheme.primary,
            )

            Spacer(Modifier.height(6.dp))

            // Fixed-height slot above the dial so pressing Start NEVER shifts the dial vertically!
            // Keep "Цель сегодня" visible whenever idle (even after deleting or completing sets).
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                contentAlignment = Alignment.Center,
            ) {
                Crossfade(
                    targetState = isRunningForThis,
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    label = "duration-stepper-slot",
                ) { running ->
                    if (!running) {
                        Row(
                            modifier = Modifier.testTag("workout-session-target-bar"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalIconButton(
                                onClick = { onStepSessionTarget(-1) },
                                enabled = !saving && sessionTargetSeconds != null,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("workout-session-target-minus")
                                    .semantics { contentDescription = "Уменьшить цель на 5 секунд" },
                            ) {
                                Text("−", fontSize = 22.sp, fontWeight = FontWeight.Medium)
                            }
                            Column(
                                modifier = Modifier.widthIn(min = 132.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "Цель сегодня",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = sessionTargetSeconds?.let(::formatMinSec) ?: "Без цели",
                                    style = if (sessionTargetSeconds != null) {
                                        FittyTheme.typography.metric.copy(fontSize = 28.sp, lineHeight = 30.sp)
                                    } else {
                                        MaterialTheme.typography.titleLarge
                                    },
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("workout-session-target-value"),
                                )
                            }
                            FilledTonalIconButton(
                                onClick = { onStepSessionTarget(1) },
                                enabled = !saving && (sessionTargetSeconds == null || sessionTargetSeconds < SESSION_DURATION_MAX_SECONDS),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("workout-session-target-plus")
                                    .semantics { contentDescription = "Увеличить цель на 5 секунд" },
                            ) {
                                Text("+", fontSize = 22.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    } else {
                        Text(
                            text = goalSeconds?.let { "Цель подхода · ${formatMinSec(it)}" } ?: "Счёт вверх без цели",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Circular Exercise timer ring with full-circle inner Start / Stop button (.plank-ring-wrap)
            Box(
                modifier = Modifier
                    .size(dialSize)
                    .testTag("workout-duration-dial"),
                contentAlignment = Alignment.Center,
            ) {
                DurationDialCanvas(
                    activeTimer = activeTimer,
                    isRunning = isRunningForThis,
                    isOvertime = isOvertime,
                    nowMillis = nowMillis,
                    trackColor = trackColor,
                    primaryColor = primaryColor,
                )

                if (activeTimer != null && readout != null) {
                    // Running state: dark inner circle (green-tinted + lime border in overtime)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(22.dp)
                            .clip(CircleShape)
                            .background(stopBgColor)
                            .then(
                                if (isOvertime) {
                                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                } else {
                                    Modifier
                                },
                            )
                            .clickable(
                                enabled = !saving,
                                role = Role.Button,
                                onClick = { onStopTimer(activeTimer.token) },
                            )
                            .testTag("workout-duration-stop")
                            .semantics { contentDescription = "Остановить таймер" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (isOvertime) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    shape = CircleShape,
                                    modifier = Modifier.testTag("workout-duration-overtime-badge"),
                                ) {
                                    Text(
                                        text = "Цель ✓",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text(
                                text = readout.displayText,
                                style = FittyTheme.typography.timer.copy(
                                    fontSize = if (compactScreen) 58.sp else 66.sp,
                                    lineHeight = if (compactScreen) 60.sp else 68.sp,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.testTag("workout-duration-readout"),
                            )
                            val subText = when {
                                activeTimer.goalAtMillis == null -> "счёт вверх"
                                isOvertime && goalSeconds != null -> "сверх цели ${formatMinSec(goalSeconds)}"
                                goalSeconds != null -> "осталось из ${formatMinSec(goalSeconds)}"
                                else -> "идёт время"
                            }
                            Text(
                                text = subText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                                    FittyGlyph(FittyIcon.Stop)
                                }
                                Text(
                                    text = "СТОП",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                } else if (allSetsCompleted) {
                    // All planned sets completed: clear celebratory state + tap to add extra set
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                            .clickable(
                                enabled = !saving,
                                role = Role.Button,
                                onClick = onAddExtraSet,
                            )
                            .testTag("workout-duration-completed")
                            .semantics { contentDescription = "Все подходы выполнены, добавить ещё подход" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
                                FittyGlyph(FittyIcon.Check)
                            }
                            Text(
                                text = "ГОТОВО",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                            )
                            Text(
                                text = "${exercise.sets.size} из ${exercise.sets.size} подходов",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                } else {
                    // Idle state: big solid lime Start circle (.plank-start-btn)
                    val canStart = !saving && timer == null && activePosition != null
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(22.dp)
                            .alpha(if (canStart) 1f else 0.45f)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable(
                                enabled = canStart,
                                role = Role.Button,
                                onClick = { activePosition?.let(onStartTimer) },
                            )
                            .testTag("workout-duration-start")
                            .semantics { contentDescription = "Старт таймера подхода" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "СТАРТ",
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontSize = if (compactScreen) 38.sp else 44.sp,
                                    lineHeight = if (compactScreen) 42.sp else 48.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                ),
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                            )
                            Text(
                                text = sessionTargetSeconds?.let(::formatMinSec) ?: "Без цели",
                                style = if (sessionTargetSeconds != null) {
                                    FittyTheme.typography.metric.copy(fontSize = 22.sp, lineHeight = 24.sp)
                                } else {
                                    MaterialTheme.typography.titleMedium
                                },
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
                                modifier = Modifier.testTag("workout-duration-readout"),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Plan tag pill below ring
            if (plannedSeconds != null) {
                val planText = if (sessionTargetSeconds != null && sessionTargetSeconds != plannedSeconds) {
                    "План ${formatMinSec(plannedSeconds)} · цель ${formatMinSec(sessionTargetSeconds)}"
                } else {
                    "План ${formatMinSec(plannedSeconds)}"
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = CircleShape,
                ) {
                    Text(
                        text = planText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Extra set & Auto / Manual mode toggle
            if (activePosition == null) {
                OutlinedButton(
                    onClick = onAddExtraSet,
                    enabled = !saving,
                    shape = CircleShape,
                ) {
                    Text("+ Подход")
                }
            }
        }
    }
}

@Composable
private fun DurationDialCanvas(
    activeTimer: SetTimer?,
    isRunning: Boolean,
    isOvertime: Boolean,
    nowMillis: () -> Long,
    trackColor: Color,
    primaryColor: Color,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentNow by rememberUpdatedState(nowMillis)

    // Free count-up mode (no goal): use rememberInfiniteTransition keyed on RESUMED cycles
    // so Compose renders at native display Hz in Draw phase without blocking Compose test idle checks.
    if (isRunning && activeTimer != null && activeTimer.goalAtMillis == null && activeTimer.stoppedAtMillis == null) {
        var resumeCount by remember(activeTimer.token) { mutableIntStateOf(0) }
        var isResumed by remember(activeTimer.token) { mutableStateOf(false) }
        LaunchedEffect(activeTimer.token, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                resumeCount++
                isResumed = true
                try {
                    kotlinx.coroutines.awaitCancellation()
                } finally {
                    isResumed = false
                }
            }
        }
        val startDegrees = remember(activeTimer.token, resumeCount) {
            ((activeTimer.elapsedMillis(currentNow()) % 60_000L).toFloat() / 60_000f).coerceIn(0f, 1f) * 360f
        }
        if (isResumed) {
            key(activeTimer.token, resumeCount) {
                val infiniteTransition = rememberInfiniteTransition(label = "duration-free-dial")
                val lapOffset = infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 60_000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                    label = "duration-free-sweep",
                )
                DialArcCanvas(
                    trackColor = trackColor,
                    primaryColor = primaryColor,
                    sweepProvider = { (startDegrees + lapOffset.value) % 360f },
                )
            }
        } else {
            DialArcCanvas(
                trackColor = trackColor,
                primaryColor = primaryColor,
                sweepProvider = { startDegrees },
            )
        }
        return
    }

    val initialSweep = remember(activeTimer, isRunning, isOvertime) {
        durationDialSweepDegrees(
            isRunning = isRunning,
            hasGoal = activeTimer?.goalAtMillis != null,
            readout = activeTimer?.readout(currentNow()),
        )
    }
    val sweepAnim = remember { Animatable(initialSweep) }

    LaunchedEffect(activeTimer, isRunning, isOvertime, lifecycle) {
        if (!isRunning || activeTimer == null || isOvertime || activeTimer.stoppedAtMillis != null) {
            sweepAnim.snapTo(
                durationDialSweepDegrees(
                    isRunning = isRunning,
                    hasGoal = activeTimer?.goalAtMillis != null,
                    readout = activeTimer?.readout(currentNow()),
                ),
            )
            return@LaunchedEffect
        }
        val goalAt = activeTimer.goalAtMillis ?: return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val totalGoal = (goalAt - activeTimer.startedAtMillis).coerceAtLeast(1_000L)
            val remaining = (goalAt - currentNow()).coerceAtLeast(0L)
            val startSweep = (remaining.toFloat() / totalGoal.toFloat()).coerceIn(0f, 1f) * 360f
            sweepAnim.snapTo(startSweep)
            if (remaining > 0L) {
                sweepAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = remaining.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                        easing = LinearEasing,
                    ),
                )
            }
        }
    }

    DialArcCanvas(
        trackColor = trackColor,
        primaryColor = primaryColor,
        sweepProvider = { sweepAnim.value },
    )
}

@Composable
private fun DialArcCanvas(
    trackColor: Color,
    primaryColor: Color,
    sweepProvider: () -> Float,
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val strokePx = 10.dp.toPx()
        val inset = strokePx / 2f
        val arcSize = Size(size.width - strokePx, size.height - strokePx)
        drawArc(
            color = trackColor,
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
        val ringSweep = sweepProvider()
        if (ringSweep > 0.5f) {
            drawArc(
                color = primaryColor,
                startAngle = -90f,
                sweepAngle = ringSweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
    }
}

internal fun durationDialSweepDegrees(
    isRunning: Boolean,
    hasGoal: Boolean,
    readout: ExerciseTimerReadout?,
): Float = when {
    !isRunning || readout == null -> 360f
    !hasGoal -> readout.progress.coerceIn(0f, 1f) * 360f
    readout.isOvertime -> 360f
    else -> (1f - readout.progress).coerceIn(0f, 1f) * 360f
}

internal fun millisUntilNextTimerSecondTick(timer: SetTimer, now: Long): Long {
    val goal = timer.goalAtMillis
    if (goal == null) {
        val elapsed = timer.elapsedMillis(now)
        return (1_000L - (elapsed % 1_000L)).coerceIn(16L, 1_000L)
    }
    val remaining = goal - now
    return if (remaining > 0L) {
        (((remaining - 1L) % 1_000L) + 1L).coerceIn(16L, 1_000L)
    } else {
        (1_000L - ((-remaining) % 1_000L)).coerceIn(16L, 1_000L)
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
                val current = currentNow()
                now = current
                delay(millisUntilNextTimerSecondTick(timer, current))
            }
        }
    }
    return now
}
