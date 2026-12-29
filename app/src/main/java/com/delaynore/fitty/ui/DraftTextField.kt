package com.delaynore.fitty.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.byValue
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.delaynore.fitty.domain.TextLimitStatus
import com.delaynore.fitty.domain.capGraphemes
import com.delaynore.fitty.domain.normalizeSingleLineInput
import com.delaynore.fitty.ui.theme.FittyTheme

internal class DraftInput(
    initialText: String,
    singleLine: Boolean,
    maxGraphemes: Int?,
    private val onChange: (String) -> Unit,
) {
    val state = TextFieldState(initialText)
    private var reportedText by mutableStateOf(initialText)

    val transformation = InputTransformation.byValue { _, proposed ->
        val raw = proposed.toString()
        val normalized = if (singleLine) raw.normalizeSingleLineInput() else raw
        val accepted = if (maxGraphemes == null) normalized else normalized.capGraphemes(maxGraphemes)
        // Save can run immediately after the edit, before a flow collector resumes.
        report(accepted)
        if (accepted == raw) proposed else accepted
    }

    private fun report(text: String) {
        if (text == reportedText) return
        reportedText = text
        onChange(text)
    }

    // Undo and redo bypass InputTransformation.
    suspend fun observeHistory() {
        snapshotFlow { state.text.toString().takeIf { it != reportedText } }
            .collect { if (it != null) report(it) }
    }
}

@Composable
internal fun rememberDraftInput(
    value: String,
    resetKey: Any?,
    onChange: (String) -> Unit,
    singleLine: Boolean = true,
    maxGraphemes: Int? = null,
): DraftInput {
    val latestOnChange by rememberUpdatedState(onChange)
    val input = remember(resetKey, singleLine, maxGraphemes) {
        DraftInput(value, singleLine, maxGraphemes) { latestOnChange(it) }
    }
    LaunchedEffect(input) { input.observeHistory() }
    return input
}

internal fun Modifier.draftInputBorder(
    dashed: Boolean,
    color: Color,
    shape: Shape,
    cornerRadius: Dp = 12.dp,
    strokeWidth: Dp = 1.5.dp,
): Modifier = if (dashed) {
    drawBehind {
        val radius = cornerRadius.toPx()
        drawRoundRect(
            color = color,
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(
                width = strokeWidth.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
            ),
        )
    }
} else {
    border(strokeWidth, color, shape)
}

@Composable
internal fun DraftTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    resetKey: Any? = null,
    enabled: Boolean = true,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
    isError: Boolean = false,
    supportingText: @Composable (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    dashedBorder: Boolean = false,
    highlightedBorder: Boolean = false,
    centeredNumeric: Boolean = false,
    compact: Boolean = false,
) {
    // The field owns selection and IME composition. Only a new draft resets the buffer.
    val field = rememberDraftInput(value, resetKey, onValueChange, singleLine)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val effectiveMinLines = if (singleLine) 1 else minLines.coerceAtLeast(1)
    val textColor = if (enabled) MaterialTheme.colorScheme.onSurface else FittyTheme.colors.textDisabled
    val baseStyle = if (centeredNumeric) {
        FittyTheme.typography.metric.copy(
            fontSize = 22.sp,
            lineHeight = 26.sp,
            textAlign = TextAlign.Center,
            color = textColor,
        )
    } else {
        MaterialTheme.typography.bodyLarge.copy(color = textColor)
    }
    val borderColor = when {
        isError -> MaterialTheme.colorScheme.error
        focused || highlightedBorder -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val useDashed = dashedBorder && !focused && !highlightedBorder && !isError
    val containerColor = when {
        isError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.32f)
        focused -> MaterialTheme.colorScheme.surface
        useDashed -> FittyTheme.colors.suggestionInputBg
        else -> MaterialTheme.colorScheme.background
    }
    val cursorColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val boxShape = MaterialTheme.shapes.small
    val boxMinHeight = when {
        effectiveMinLines > 1 -> (effectiveMinLines * 24 + 24).dp
        centeredNumeric -> 48.dp
        compact -> 38.dp
        else -> 52.dp
    }
    val horizontalPadding = when {
        centeredNumeric -> 6.dp
        compact -> 10.dp
        else -> 14.dp
    }
    val verticalPadding = if (centeredNumeric || compact) 7.dp else 12.dp

    BasicTextField(
        state = field.state,
        inputTransformation = field.transformation,
        modifier = modifier,
        enabled = enabled,
        textStyle = baseStyle,
        keyboardOptions = keyboardOptions,
        lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(minHeightInLines = effectiveMinLines),
        interactionSource = interactionSource,
        cursorBrush = SolidColor(cursorColor),
        decorator = { innerTextField ->
            Column(verticalArrangement = Arrangement.spacedBy(if (compact || centeredNumeric) 2.dp else 6.dp)) {
                if (label != null) {
                    CompositionLocalProvider(
                        LocalTextStyle provides MaterialTheme.typography.labelMedium,
                        LocalContentColor provides if (isError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    ) {
                        label()
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (centeredNumeric && effectiveMinLines == 1) {
                                Modifier.height(boxMinHeight)
                            } else {
                                Modifier.heightIn(min = boxMinHeight)
                            },
                        )
                        .clip(boxShape)
                        .background(containerColor)
                        .draftInputBorder(
                            dashed = useDashed,
                            color = borderColor,
                            shape = boxShape,
                            cornerRadius = 12.dp,
                        )
                        .padding(
                            horizontal = horizontalPadding,
                            vertical = if (centeredNumeric && effectiveMinLines == 1) 0.dp else verticalPadding,
                        ),
                    contentAlignment = when {
                        effectiveMinLines > 1 -> Alignment.TopStart
                        centeredNumeric -> Alignment.Center
                        else -> Alignment.CenterStart
                    },
                ) {
                    if (field.state.text.isEmpty() && placeholder != null) {
                        CompositionLocalProvider(
                            LocalTextStyle provides baseStyle.copy(color = FittyTheme.colors.textPlaceholder),
                            LocalContentColor provides FittyTheme.colors.textPlaceholder,
                        ) {
                            placeholder()
                        }
                    }
                    innerTextField()
                }
                if (supportingText != null) {
                    CompositionLocalProvider(
                        LocalTextStyle provides MaterialTheme.typography.bodySmall,
                        LocalContentColor provides if (isError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    ) {
                        supportingText()
                    }
                }
            }
        },
    )
}

internal fun limitSupportingText(
    status: TextLimitStatus,
    errorText: String?,
): (@Composable () -> Unit)? {
    if (errorText == null && !status.showCounter) return null
    return {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = errorText.orEmpty(),
                modifier = Modifier.weight(1f),
                color = if (errorText != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (status.showCounter) {
                Text(
                    text = status.counterText,
                    color = if (status.isOverLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
