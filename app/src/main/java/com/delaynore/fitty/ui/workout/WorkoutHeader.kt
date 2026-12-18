package com.delaynore.fitty.ui.workout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.domain.LightenedSessionTarget
import com.delaynore.fitty.domain.ProgressionDirection
import com.delaynore.fitty.domain.ProgressionPrompt
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.VariantReferenceHint
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.formatLightenedSessionTarget
import com.delaynore.fitty.domain.formatMinSec
import com.delaynore.fitty.domain.formatResult
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.LoadLamp
import com.delaynore.fitty.ui.LoadLampKind
import com.delaynore.fitty.ui.LoadLamps
import com.delaynore.fitty.ui.buildSessionLoadLamps
import com.delaynore.fitty.ui.toLoadLampKind
import com.delaynore.fitty.ui.exercises.CatalogGlyph
import com.delaynore.fitty.ui.exercises.CatalogIcon
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun WorkoutHeader(
    exercise: WorkoutExercise,
    weekVariant: WeekVariant = WeekVariant.REGULAR,
    activeLighteningMode: SessionLighteningMode? = null,
    isLightened: Boolean = false,
    effectiveTarget: LightenedSessionTarget = LightenedSessionTarget(exercise.recommendedSets, exercise.goal),
    showEaseHintNote: Boolean = activeLighteningMode != null,
    progressionPrompt: ProgressionPrompt? = null,
    variantReferenceHint: VariantReferenceHint? = null,
    onOpenProgressionPrompt: () -> Unit = {},
    onDismissProgressionPrompt: () -> Unit = {},
    saving: Boolean = false,
    remainingRestMillis: Long,
    restTotalDurationMillis: Long,
    restDefaultSeconds: Int,
    pulseTrigger: Long?,
    showRestRing: Boolean,
    showCalibrateChip: Boolean = false,
    onOpenCalibration: () -> Unit = {},
    onOpenTechnique: () -> Unit,
    onOpenLighten: () -> Unit = {},
    onStartRest: () -> Unit,
    onResetRest: () -> Unit,
    onLongPressRest: () -> Unit,
    onBack: () -> Unit,
    restDeadlineMillis: Long? = null,
    remainingRestMillisNow: (Long) -> Long = { remainingRestMillis },
    showTopBar: Boolean = true,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = 20.dp,
                end = 20.dp,
                top = if (showTopBar) 8.dp else 0.dp,
                bottom = 8.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showTopBar) {
            WorkoutTopBar(
                weekVariant = weekVariant,
                activeLighteningMode = activeLighteningMode,
                isLightened = isLightened,
                saving = saving,
                onOpenLighten = onOpenLighten,
                onBack = onBack,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp)
                .testTag("workout-header-title-row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AdaptiveExerciseTitle(
                name = exercise.name,
                modifier = Modifier
                    .weight(1f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onOpenTechnique,
                    )
                    .testTag("workout-exercise-title")
                    .semantics { contentDescription = "Карточка техники: ${exercise.name}" },
            )
            Box(
                modifier = Modifier.size(76.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (showRestRing) {
                    RestTimerRing(
                        remainingMillis = remainingRestMillis,
                        restDeadlineMillis = restDeadlineMillis,
                        remainingRestMillisNow = remainingRestMillisNow,
                        totalDurationMillis = restTotalDurationMillis,
                        defaultSeconds = restDefaultSeconds,
                        pulseTrigger = pulseTrigger,
                        onTap = if (remainingRestMillis > 0L) onResetRest else onStartRest,
                        onLongPress = onLongPressRest,
                    )
                }
            }
        }
        val isEased = activeLighteningMode != null
        val rawPlan = formatLightenedSessionTarget(effectiveTarget, includeHint = isEased)
        val plan = if (rawPlan != null && exercise.snapshot?.isPerSideSet == true) {
            "$rawPlan · на сторону"
        } else {
            rawPlan
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .testTag("workout-header-chips-row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (plan != null) {
                val isLightWeek = weekVariant == WeekVariant.LIGHT
                val chipContainerColor = when {
                    isEased -> FittyTheme.colors.loadEaseContainer
                    isLightWeek -> FittyTheme.colors.loadLightContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                val chipBorder = when {
                    isEased -> BorderStroke(1.dp, FittyTheme.colors.loadEaseBorder)
                    isLightWeek -> BorderStroke(1.dp, FittyTheme.colors.loadLightBorder)
                    else -> null
                }
                val chipTextColor = when {
                    isEased -> FittyTheme.colors.onLoadEaseContainer
                    isLightWeek -> FittyTheme.colors.onLoadLightContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    color = chipContainerColor,
                    shape = CircleShape,
                    border = chipBorder,
                    modifier = Modifier
                        .height(28.dp)
                        .testTag("workout-plan-chip"),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = plan,
                            style = MaterialTheme.typography.labelMedium,
                            color = chipTextColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (showCalibrateChip) {
                Surface(
                    onClick = onOpenCalibration,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, FittyTheme.colors.primaryBorder),
                    modifier = Modifier
                        .height(28.dp)
                        .testTag("workout-calibrate-chip"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        FittyGlyph(
                            icon = FittyIcon.Scale,
                            size = 13.dp,
                        )
                        Text(
                            text = "Подобрать вес",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
        if (activeLighteningMode != null && showEaseHintNote) {
            Surface(
                color = FittyTheme.colors.loadEaseContainer,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, FittyTheme.colors.loadEaseBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("workout-ease-hint-note"),
            ) {
                Text(
                    text = activeLighteningMode.workoutHintNote(),
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.onLoadEaseContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                )
            }
        } else if (progressionPrompt != null) {
            ProgressionPromptStrip(
                prompt = progressionPrompt,
                onClick = onOpenProgressionPrompt,
                onDismiss = onDismissProgressionPrompt,
            )
        }
        if (variantReferenceHint != null) {
            VariantReferenceHintNote(hint = variantReferenceHint)
        }
    }
}

@Composable
private fun VariantReferenceHintNote(hint: VariantReferenceHint) {
    val sourceLabel = if (hint.isFromBaseVariant) "базовый вариант" else hint.sourceName
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("workout-variant-reference-hint"),
    ) {
        Text(
            text = "Ориентир ($sourceLabel): ${hint.result.formatResult()}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
        )
    }
}

internal data class ProgressionPromptVisuals(
    val accentColor: Color,
    val iconContainerColor: Color,
    val titleColor: Color,
    val icon: FittyIcon,
)

@Composable
internal fun progressionPromptVisuals(direction: ProgressionDirection): ProgressionPromptVisuals =
    when (direction) {
        ProgressionDirection.INCREASE -> ProgressionPromptVisuals(
            accentColor = MaterialTheme.colorScheme.primary,
            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
            titleColor = MaterialTheme.colorScheme.onPrimaryContainer,
            icon = FittyIcon.TrendUp,
        )
        ProgressionDirection.DECREASE -> ProgressionPromptVisuals(
            accentColor = FittyTheme.colors.amber,
            iconContainerColor = FittyTheme.colors.amberContainer,
            titleColor = FittyTheme.colors.onAmberContainer,
            icon = FittyIcon.TrendDown,
        )
    }

@Composable
private fun ProgressionPromptStrip(
    prompt: ProgressionPrompt,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = progressionPromptVisuals(prompt.direction)
    val directionTag = if (prompt.direction == ProgressionDirection.INCREASE) {
        "workout-progression-prompt-increase"
    } else {
        "workout-progression-prompt-decrease"
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("workout-progression-prompt"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag(directionTag)
                .clickable(role = Role.Button, onClick = onClick)
                .drawBehind {
                    val barWidth = 3.dp.toPx()
                    val inset = 8.dp.toPx()
                    val barHeight = (size.height - inset * 2f).coerceAtLeast(0f)
                    drawRoundRect(
                        color = visuals.accentColor,
                        topLeft = Offset(0f, inset),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth, barWidth),
                    )
                }
                .padding(start = 13.dp, top = 10.dp, end = 8.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Surface(
                color = visuals.iconContainerColor,
                contentColor = visuals.accentColor,
                shape = CircleShape,
                modifier = Modifier.size(26.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    FittyGlyph(
                        icon = visuals.icon,
                        size = 14.dp,
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = prompt.title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = visuals.titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = prompt.reason,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onDismiss)
                    .testTag("workout-progression-prompt-dismiss")
                    .semantics { contentDescription = "Скрыть подсказку" },
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                    FittyGlyph(icon = FittyIcon.Close, size = 14.dp)
                }
            }
        }
    }
}

@Composable
private fun LightenTopButton(
    activeMode: SessionLighteningMode?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val active = activeMode != null
    val label = activeMode?.headerButtonLabel() ?: "Облегчить"
    val description = if (activeMode != null) {
        "Облегчение активно: $label"
    } else {
        "Облегчить тренировку"
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = if (active) FittyTheme.colors.loadEaseContainer else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (active) FittyTheme.colors.onLoadEaseContainer else MaterialTheme.colorScheme.onSurface,
        shape = CircleShape,
        border = BorderStroke(
            width = 1.dp,
            color = if (active) FittyTheme.colors.loadEase else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .height(30.dp)
            .testTag("workout-lighten-button")
            .semantics { contentDescription = description },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (active) {
                LoadLamp(
                    kind = LoadLampKind.Lightened,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            } else {
                FittyGlyph(FittyIcon.Feather, size = 14.dp)
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                softWrap = false,
            )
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
    restDeadlineMillis: Long?,
    remainingRestMillisNow: (Long) -> Long,
    totalDurationMillis: Long,
    defaultSeconds: Int,
    pulseTrigger: Long?,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val running = remainingMillis > 0L
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentRemainingRestMillisNow by rememberUpdatedState(remainingRestMillisNow)
    val initialProgress = if (running && totalDurationMillis > 0L) {
        (remainingMillis.toFloat() / totalDurationMillis.toFloat()).coerceIn(0f, 1f)
    } else {
        1f
    }
    val ringProgress = remember { Animatable(initialProgress) }
    LaunchedEffect(restDeadlineMillis, totalDurationMillis, lifecycle) {
        if (restDeadlineMillis == null || totalDurationMillis <= 0L) {
            ringProgress.snapTo(1f)
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val remaining = currentRemainingRestMillisNow(restDeadlineMillis).coerceAtLeast(0L)
            val start = (remaining.toFloat() / totalDurationMillis.toFloat()).coerceIn(0f, 1f)
            ringProgress.snapTo(start)
            if (remaining > 0L) {
                ringProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = remaining.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                        easing = LinearEasing,
                    ),
                )
            }
        }
    }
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
                    val w1Scale = 1f + 0.44f * t
                    val w1Alpha = (1f - t) * 0.72f
                    drawCircle(
                        color = activeColor.copy(alpha = w1Alpha),
                        radius = baseRadius * w1Scale,
                        center = center,
                        style = Stroke(width = 2.dp.toPx()),
                    )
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
                val sweepDegrees = 360f * if (running) {
                    if (restDeadlineMillis != null) ringProgress.value else initialProgress
                } else {
                    1f
                }
                if (sweepDegrees > 0.5f) {
                    drawArc(
                        color = if (running) activeColor else idleRingColor,
                        startAngle = -90f,
                        sweepAngle = sweepDegrees,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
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
internal fun ActiveRestQuickAdjustBar(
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
internal fun WorkoutReplacementModule(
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
internal fun WorkoutTopBar(
    weekVariant: WeekVariant = WeekVariant.REGULAR,
    activeLighteningMode: SessionLighteningMode? = null,
    isLightened: Boolean = false,
    saving: Boolean = false,
    onOpenLighten: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val weekLamp = weekVariant.toLoadLampKind()
    val showLightenedLamp = activeLighteningMode != null || isLightened
    val lamps = buildSessionLoadLamps(weekVariant, showLightenedLamp)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.semantics { contentDescription = "Назад" },
        ) {
            FittyGlyph(FittyIcon.Back)
        }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (lamps.isNotEmpty()) {
                val labelColor = when (weekLamp) {
                    LoadLampKind.Heavy -> FittyTheme.colors.loadHeavy
                    LoadLampKind.PlannedLight -> FittyTheme.colors.loadLight
                    LoadLampKind.Lightened, null -> FittyTheme.colors.onLoadEaseContainer
                }
                val labelText = weekLamp?.label ?: "Облегчена"
                Row(
                    modifier = Modifier.testTag("workout-header-week-badge"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LoadLamps(lamps = lamps)
                    Text(
                        text = labelText,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = labelColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        LightenTopButton(
            activeMode = activeLighteningMode,
            enabled = !saving,
            onClick = onOpenLighten,
        )
    }
}

@Composable
internal fun ExerciseControls(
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
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        val finishProgress by animateFloatAsState(
            targetValue = if (isLast) 1f else 0f,
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            label = "workout-next-finish-progress",
        )
        val remainingWidth = (maxWidth - 48.dp - 16.dp).coerceAtLeast(160.dp)
        val finishWidth = (remainingWidth * (1.15f / 2.15f)).coerceAtLeast(96.dp)
        val rightButtonWidth = lerp(96.dp, finishWidth, finishProgress)
        val planButtonWidth = (remainingWidth - rightButtonWidth).coerceAtLeast(0.dp)
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                    .width(planButtonWidth)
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
            AnimatedContent(
                targetState = isLast,
                transitionSpec = {
                    (fadeIn(tween(120, delayMillis = 40)) togetherWith fadeOut(tween(80)))
                        .using(null)
                },
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .width(rightButtonWidth)
                    .height(48.dp),
                label = "workout-next-finish-content",
            ) { showFinish ->
                if (showFinish) {
                    HoldToFinishButton(
                        hasLoggedSets = hasLoggedSets,
                        enabled = !saving,
                        onZeroSetsTap = onZeroSetsFinishTap,
                        onHoldComplete = onHoldFinishComplete,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Surface(
                        onClick = { onSelect(index + 1) },
                        enabled = !saving,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = CircleShape,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("workout-next-button")
                            .semantics { contentDescription = "Следующее упражнение" },
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Row(Modifier.rotate(180f)) { FittyGlyph(FittyIcon.Back) }
                        }
                    }
                }
            }
        }
    }
}
