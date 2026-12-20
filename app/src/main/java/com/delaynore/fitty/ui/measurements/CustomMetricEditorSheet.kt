package com.delaynore.fitty.ui.measurements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.ui.FittyModalSheet

internal data class CustomMetricEditorState(
    val editingMetricId: String? = null,
    val name: String = "",
    val unit: String = "",
    val supportsSide: Boolean = false,
    val measurementCount: Int = 0,
    val nameError: String? = null,
    val isSaving: Boolean = false,
    val isDeleteConfirmOpen: Boolean = false,
) {
    val isEditing: Boolean get() = editingMetricId != null
    val fieldsLocked: Boolean get() = isEditing && measurementCount > 0
}

@Composable
internal fun CustomMetricEditorSheet(
    state: CustomMetricEditorState,
    onDismiss: () -> Unit,
    onNameChange: (String) -> Unit,
    onUnitChange: (String) -> Unit,
    onSupportsSideChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    onArchive: () -> Unit = {},
    onRequestDelete: () -> Unit = {},
    onDismissDelete: () -> Unit = {},
    onConfirmDelete: () -> Unit = {},
) {
    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (state.isEditing) "Редактировать показатель" else "Новый показатель",
                style = MaterialTheme.typography.headlineSmall,
            )

            OutlinedTextField(
                value = state.name,
                onValueChange = onNameChange,
                label = { Text("Название") },
                isError = state.nameError != null,
                supportingText = state.nameError?.let { { Text(it) } },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom-metric-name-input"),
            )

            OutlinedTextField(
                value = state.unit,
                onValueChange = onUnitChange,
                enabled = !state.fieldsLocked,
                label = { Text("Единица измерения (необязательно)") },
                supportingText = if (state.fieldsLocked) {
                    { Text("Нельзя изменить после добавления первого замера") }
                } else {
                    null
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom-metric-unit-input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Разделять по сторонам (Л / П)",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (state.fieldsLocked) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                    if (state.fieldsLocked) {
                        Text(
                            text = "Заблокировано: уже есть замеры (${state.measurementCount})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = state.supportsSide,
                    onCheckedChange = onSupportsSideChange,
                    enabled = !state.fieldsLocked,
                    modifier = Modifier.testTag("custom-metric-side-switch"),
                )
            }

            Button(
                onClick = onSave,
                enabled = !state.isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom-metric-save-button"),
            ) {
                Text(if (state.isEditing) "Сохранить" else "Создать")
            }

            if (state.isEditing) {
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onArchive,
                        enabled = !state.isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom-metric-archive-button"),
                    ) {
                        Text("В архив")
                    }
                    TextButton(
                        onClick = onRequestDelete,
                        enabled = !state.isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom-metric-delete-button"),
                    ) {
                        Text(
                            text = "Удалить",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }

    if (state.isDeleteConfirmOpen) {
        DeleteCustomMetricDialog(
            metricName = state.name,
            measurementCount = state.measurementCount,
            onDismiss = onDismissDelete,
            onConfirm = onConfirmDelete,
        )
    }
}

@Composable
internal fun DeleteCustomMetricDialog(
    metricName: String,
    measurementCount: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Удалить показатель?") },
        text = {
            Text(
                "Показатель «$metricName» и все его замеры ($measurementCount) будут удалены без возможности восстановления.",
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("delete-custom-metric-confirm"),
            ) {
                Text(
                    text = "Удалить",
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        },
    )
}
