package com.delaynore.fitty.ui

import com.delaynore.fitty.domain.SetInput
import com.delaynore.fitty.domain.SetInputField

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.delaynore.fitty.data.exercises.ExerciseType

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
