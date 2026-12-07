package com.delaynore.fitty.ui.workout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.domain.resolveCalibrationTargetReps
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.FittySheetHandle
import com.delaynore.fitty.ui.theme.FittyTheme

private const val DISMISS_VELOCITY_PX = 800f

@Composable
internal fun WorkoutCalibrationSheet(
    exercise: WorkoutExercise,
    state: WeightCalibrationSheetState,
    saving: Boolean,
    error: String?,
    onWeightChange: (String) -> Unit,
    onRepsChange: (String) -> Unit,
    onTooLight: () -> Unit,
    onJustRight: () -> Unit,
    onTooHeavy: () -> Unit,
    onOpenReplacement: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = !saving, onBack = onDismiss)

    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 56.dp.toPx() }
    var dragOffsetPx by remember(state.exerciseId) { mutableFloatStateOf(0f) }
    val dragState = rememberDraggableState { delta ->
        if (!saving) {
            dragOffsetPx = (dragOffsetPx + delta).coerceAtLeast(0f)
        }
    }

    val targetReps = remember(exercise.goal) { resolveCalibrationTargetReps(exercise.goal) }
    val sheetShape = MaterialTheme.shapes.extraLarge.copy(
        bottomStart = CornerSize(0.dp),
        bottomEnd = CornerSize(0.dp),
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim)
            .testTag("workout-calibration-overlay"),
    ) {
        val maxSheetHeight = (maxHeight - 24.dp).coerceAtLeast(120.dp)
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable(
                        enabled = !saving,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onDismiss,
                    )
                    .semantics { contentDescription = "Закрыть подбор веса" }
                    .testTag("workout-calibration-scrim"),
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .graphicsLayer { translationY = dragOffsetPx }
                    .imePadding()
                    .testTag("workout-calibration-sheet"),
                color = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = sheetShape,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    FittySheetHandle(
                        modifier = Modifier
                            .draggable(
                                state = dragState,
                                orientation = Orientation.Vertical,
                                enabled = !saving,
                                onDragStopped = { velocity ->
                                    if (dragOffsetPx >= dismissThresholdPx || velocity > DISMISS_VELOCITY_PX) {
                                        dragOffsetPx = 0f
                                        onDismiss()
                                    } else {
                                        dragOffsetPx = 0f
                                    }
                                },
                            )
                            .testTag("workout-calibration-handle"),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Подобрать рабочий вес",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics { heading() },
                            )
                            IconButton(
                                onClick = onDismiss,
                                enabled = !saving,
                                modifier = Modifier
                                    .size(36.dp)
                                    .semantics { contentDescription = "Закрыть" }
                                    .testTag("calibration-close-button"),
                            ) {
                                Text(
                                    text = "✕",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = CircleShape,
                            modifier = Modifier.testTag("calibration-target-guideline"),
                        ) {
                            Text(
                                text = if (targetReps.isDefaultGuideline) {
                                    "Ориентир: ${targetReps.displayText} повт."
                                } else {
                                    "Цель дня: ${targetReps.displayText} повт."
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }

                        CalibrationFeelContent(
                            state = state,
                            saving = saving,
                            onWeightChange = onWeightChange,
                            onRepsChange = onRepsChange,
                            onTooLight = onTooLight,
                            onJustRight = onJustRight,
                            onTooHeavy = onTooHeavy,
                            onOpenReplacement = onOpenReplacement,
                        )

                        if (error != null) {
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalibrationFeelContent(
    state: WeightCalibrationSheetState,
    saving: Boolean,
    onWeightChange: (String) -> Unit,
    onRepsChange: (String) -> Unit,
    onTooLight: () -> Unit,
    onJustRight: () -> Unit,
    onTooHeavy: () -> Unit,
    onOpenReplacement: () -> Unit,
) {
    Text(
        text = "Сделайте лёгкий пробный подход и отметьте ощущения. В историю попадёт только вариант «В самый раз».",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        DraftTextField(
            value = state.feelWeight,
            onValueChange = onWeightChange,
            resetKey = state.exerciseId to state.draftResetVersion,
            enabled = !saving,
            label = {
                Text(
                    text = "Вес пробы, кг",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            },
            placeholder = { Text("—") },
            singleLine = true,
            isError = state.feelErrors?.weight != null,
            supportingText = state.feelErrors?.weight?.let { err -> { Text(err) } },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next,
            ),
            centeredNumeric = true,
            highlightedBorder = state.feelWeight.isNotBlank(),
            modifier = Modifier
                .weight(1f)
                .testTag("calibration-feel-weight"),
        )
        DraftTextField(
            value = state.feelReps,
            onValueChange = onRepsChange,
            resetKey = state.exerciseId to state.draftResetVersion,
            enabled = !saving,
            label = {
                Text(
                    text = "Повторения",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            },
            placeholder = { Text("—") },
            singleLine = true,
            isError = state.feelErrors?.repetitions != null,
            supportingText = state.feelErrors?.repetitions?.let { err -> { Text(err) } },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            centeredNumeric = true,
            highlightedBorder = state.feelReps.isNotBlank(),
            modifier = Modifier
                .weight(1f)
                .testTag("calibration-feel-reps"),
        )
    }

    val isTooLight = state.feelFeedback == CalibrationFeelFeedback.TOO_LIGHT
    val isTooHeavy = state.feelFeedback == CalibrationFeelFeedback.TOO_HEAVY

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CalibrationFeelCard(
            glyph = "↑",
            title = "Слишком легко",
            subtitle = "Отдохните и возьмите следующий комфортный вес тяжелее",
            containerColor = if (isTooLight) FittyTheme.colors.amberContainer else MaterialTheme.colorScheme.background,
            borderColor = if (isTooLight) FittyTheme.colors.amberBorder else MaterialTheme.colorScheme.outlineVariant,
            glyphContainerColor = if (isTooLight) FittyTheme.colors.amber else MaterialTheme.colorScheme.surfaceVariant,
            glyphContentColor = if (isTooLight) FittyTheme.colors.onWarn else MaterialTheme.colorScheme.onSurface,
            enabled = !saving,
            onClick = onTooLight,
            modifier = Modifier.testTag("calibration-feel-too-light"),
        )
        CalibrationFeelCard(
            glyph = "✓",
            title = "В самый раз (~2–3 в запасе)",
            subtitle = "Запишет подход 1 и подскажет вес для подхода 2",
            containerColor = FittyTheme.colors.calibrationJustRightBg,
            borderColor = FittyTheme.colors.primaryBorder,
            glyphContainerColor = MaterialTheme.colorScheme.primary,
            glyphContentColor = MaterialTheme.colorScheme.onPrimary,
            enabled = !saving,
            onClick = onJustRight,
            modifier = Modifier.testTag("calibration-feel-just-right"),
        )
        CalibrationFeelCard(
            glyph = "↓",
            title = "Слишком тяжело",
            subtitle = "Попробуйте легче · если вес минимальный — замените упражнение",
            containerColor = if (isTooHeavy) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.background,
            borderColor = if (isTooHeavy) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
            glyphContainerColor = if (isTooHeavy) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.surfaceVariant,
            glyphContentColor = if (isTooHeavy) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSurface,
            enabled = !saving,
            onClick = onTooHeavy,
            modifier = Modifier.testTag("calibration-feel-too-heavy"),
        )
    }

    when (state.feelFeedback) {
        CalibrationFeelFeedback.TOO_LIGHT -> {
            Surface(
                color = FittyTheme.colors.amberContainer,
                border = BorderStroke(1.dp, FittyTheme.colors.amberBorder),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calibration-too-light-callout"),
            ) {
                Text(
                    text = "Отдохните и попробуйте следующий комфортный вес тяжелее. Проба не сохранена.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.onAmberContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        CalibrationFeelFeedback.TOO_HEAVY -> {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, FittyTheme.colors.errorBorder),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calibration-too-heavy-callout"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Возьмите вес легче или замените упражнение в каталоге. Проба не сохранена.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FittyTheme.colors.calibrationErrorCalloutText,
                    )
                    OutlinedButton(
                        onClick = onOpenReplacement,
                        enabled = !saving,
                        border = BorderStroke(1.dp, FittyTheme.colors.errorBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 42.dp)
                            .testTag("calibration-replace-exercise"),
                    ) {
                        Text(
                            text = "Заменить упражнение",
                            style = MaterialTheme.typography.labelLarge,
                            color = FittyTheme.colors.calibrationErrorCalloutText,
                        )
                    }
                }
            }
        }
        null -> Unit
    }
}

@Composable
private fun CalibrationFeelCard(
    glyph: String,
    title: String,
    subtitle: String,
    containerColor: Color,
    borderColor: Color,
    glyphContainerColor: Color,
    glyphContentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.5.dp, borderColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(glyphContainerColor),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = glyph,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = glyphContentColor,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
