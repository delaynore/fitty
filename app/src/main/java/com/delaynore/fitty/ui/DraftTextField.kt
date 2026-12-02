package com.delaynore.fitty.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.delaynore.fitty.domain.TextLimitStatus
import com.delaynore.fitty.domain.normalizeSingleLineInput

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
) {
    // The field owns selection and IME composition. Only a new draft resets the buffer.
    var field by remember(resetKey) { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    OutlinedTextField(
        value = field,
        onValueChange = { rawNext ->
            val next = if (singleLine) {
                val normalized = rawNext.text.normalizeSingleLineInput()
                if (normalized == rawNext.text) {
                    rawNext
                } else {
                    val start = rawNext.selection.start.coerceIn(0, normalized.length)
                    val end = rawNext.selection.end.coerceIn(0, normalized.length)
                    rawNext.copy(text = normalized, selection = TextRange(start, end))
                }
            } else {
                rawNext
            }
            val textChanged = next.text != field.text
            field = next
            if (textChanged) onValueChange(next.text)
        },
        modifier = modifier,
        enabled = enabled,
        label = label,
        placeholder = placeholder,
        singleLine = singleLine,
        minLines = minLines,
        isError = isError,
        supportingText = supportingText,
        keyboardOptions = keyboardOptions,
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
