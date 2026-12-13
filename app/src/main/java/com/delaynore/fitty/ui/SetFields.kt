package com.delaynore.fitty.ui

import com.delaynore.fitty.domain.SetInput
import com.delaynore.fitty.domain.SetInputField

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.domain.DistanceUnit
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun SetFields(
    input: SetInput,
    onInput: (SetInput) -> Unit,
    enabled: Boolean,
    weightModifier: Modifier,
    measureModifier: Modifier,
    showLabels: Boolean,
) {
    SetFields(
        input = input,
        onFieldChange = { field, text ->
            onInput(when (field) {
                SetInputField.Weight -> input.copy(weight = text)
                SetInputField.Measure -> input.copy(measure = text)
            })
        },
        enabled = enabled,
        weightModifier = weightModifier,
        measureModifier = measureModifier,
        showLabels = showLabels,
        keepDraftBuffer = false,
    )
}

@Composable
internal fun SetFields(
    input: SetInput,
    onFieldChange: (SetInputField, String) -> Unit,
    enabled: Boolean,
    weightModifier: Modifier,
    measureModifier: Modifier,
    showLabels: Boolean,
    keepDraftBuffer: Boolean = true,
    suggestion: SetInput? = null,
    centeredNumeric: Boolean = false,
    showInlineErrors: Boolean = true,
    weightResetKey: Any? = null,
    measureResetKey: Any? = null,
) {
    if (input.type.hasWeightField) {
        val suggestedWeight = suggestion?.weight?.takeIf { it.isNotBlank() }
        val weightUntouched = input.weight.isBlank() && suggestedWeight != null
        SetField(
            value = input.weight,
            onValueChange = { onFieldChange(SetInputField.Weight, it) },
            enabled = enabled,
            label = if (showLabels) ({ Text(SET_WEIGHT_LABEL) }) else null,
            placeholder = (suggestedWeight ?: if (centeredNumeric) "—" else null)?.let { { Text(it) } },
            error = input.errors?.weight,
            showInlineError = showInlineErrors,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            modifier = weightModifier,
            keepDraftBuffer = keepDraftBuffer,
            resetKey = weightResetKey,
            dashedBorder = weightUntouched,
            highlightedBorder = input.weight.isNotBlank(),
            centeredNumeric = centeredNumeric,
        )
    }
    val suggestedMeasure = suggestion?.measure?.takeIf { it.isNotBlank() }
    val measureUntouched = input.measure.isBlank() && suggestedMeasure != null
    SetField(
        value = input.measure,
        onValueChange = { onFieldChange(SetInputField.Measure, it) },
        enabled = enabled,
        label = if (showLabels) ({ Text(input.type.measureLabel(input.distanceUnit)) }) else null,
        placeholder = (suggestedMeasure ?: if (centeredNumeric) "—" else null)?.let { { Text(it) } },
        error = input.errors?.measure,
        showInlineError = showInlineErrors,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (input.type == ExerciseType.DISTANCE) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = ImeAction.Done,
        ),
        modifier = measureModifier,
        keepDraftBuffer = keepDraftBuffer,
        resetKey = measureResetKey,
        dashedBorder = measureUntouched,
        highlightedBorder = input.measure.isNotBlank(),
        centeredNumeric = centeredNumeric,
    )
}

@Composable
private fun SetField(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    label: @Composable (() -> Unit)?,
    placeholder: @Composable (() -> Unit)?,
    error: String?,
    showInlineError: Boolean,
    keyboardOptions: KeyboardOptions,
    modifier: Modifier,
    keepDraftBuffer: Boolean,
    resetKey: Any? = null,
    dashedBorder: Boolean = false,
    highlightedBorder: Boolean = false,
    centeredNumeric: Boolean = false,
) {
    val supportingText: @Composable (() -> Unit)? = if (showInlineError) {
        error?.let { { Text(it) } }
    } else {
        null
    }
    if (keepDraftBuffer) {
        DraftTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            resetKey = resetKey,
            enabled = enabled,
            label = label,
            placeholder = placeholder,
            singleLine = true,
            isError = error != null,
            supportingText = supportingText,
            keyboardOptions = keyboardOptions,
            dashedBorder = dashedBorder,
            highlightedBorder = highlightedBorder,
            centeredNumeric = centeredNumeric,
        )
    } else {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            enabled = enabled,
            label = label,
            placeholder = placeholder,
            singleLine = true,
            isError = error != null,
            supportingText = supportingText,
            keyboardOptions = keyboardOptions,
        )
    }
}

@Composable
internal fun DistanceUnitToggle(
    selected: DistanceUnit,
    onSelect: (DistanceUnit) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    uppercaseLabels: Boolean = true,
    tagPrefix: String = "workout",
) {
    val toggleTag = "$tagPrefix-distance-unit-toggle"
    val metersTag = "$tagPrefix-distance-unit-m"
    val kilometersTag = "$tagPrefix-distance-unit-km"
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
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.testTag(toggleTag),
    ) {
        Box(modifier = Modifier.padding(3.dp)) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(pillOffset.roundToPx(), 0) }
                    .size(width = segmentWidth, height = segmentHeight)
                    .clip(MaterialTheme.shapes.extraSmall)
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
                            .clip(MaterialTheme.shapes.extraSmall)
                            .selectable(
                                selected = isSelected,
                                enabled = enabled,
                                role = Role.RadioButton,
                                onClick = { onSelect(unit) },
                            )
                            .testTag(if (unit == DistanceUnit.METERS) metersTag else kilometersTag),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (uppercaseLabels) unit.label.uppercase() else unit.label,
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

@Composable
internal fun SingleMeasureCapsuleInput(
    value: String,
    resetKey: Any?,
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
    // The field owns selection and IME composition. Only resetKey resets the buffer (ADR-0002).
    var field by remember(resetKey) { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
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
    val capsuleShape = MaterialTheme.shapes.small
    val valueStyle = FittyTheme.typography.metric.copy(
        fontSize = 22.sp,
        lineHeight = 26.sp,
        color = textColor,
        textAlign = TextAlign.Center,
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(capsuleShape)
            .background(containerColor)
            .draftInputBorder(
                dashed = useDashed,
                color = borderColor,
                shape = capsuleShape,
                cornerRadius = 12.dp,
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
                        val next = normalizeDraftTextFieldValue(rawNext, singleLine = true)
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
}
