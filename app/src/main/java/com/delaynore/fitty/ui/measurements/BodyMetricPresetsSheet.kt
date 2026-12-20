package com.delaynore.fitty.ui.measurements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.BodyMetricPreset
import com.delaynore.fitty.domain.formatBodyMetricUnitSuffix
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.FittyModalSheet

@Composable
internal fun BodyMetricPresetsSheet(
    metrics: List<BodyMetric>,
    presets: List<BodyMetricPreset>,
    onDismiss: () -> Unit,
    onTogglePin: (metricId: String, isPinned: Boolean) -> Unit,
    onMovePinnedUp: (metricId: String) -> Unit,
    onMovePinnedDown: (metricId: String) -> Unit,
    onSavePreset: (id: String?, name: String, metricIds: List<String>) -> Unit,
    onDeletePreset: (presetId: String) -> Unit,
) {
    var editingPreset by remember { mutableStateOf<BodyMetricPreset?>(null) }
    var isCreatingPreset by remember { mutableStateOf(false) }

    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isCreatingPreset || editingPreset != null) {
                PresetEditorForm(
                    existingPreset = editingPreset,
                    metrics = metrics,
                    onCancel = {
                        isCreatingPreset = false
                        editingPreset = null
                    },
                    onSave = { name, metricIds ->
                        onSavePreset(editingPreset?.id, name, metricIds)
                        isCreatingPreset = false
                        editingPreset = null
                    },
                )
            } else {
                Text(
                    text = "Наборы и закрепление",
                    style = MaterialTheme.typography.headlineSmall,
                )

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    PresetsSection(
                        presets = presets,
                        metricsById = metrics.associateBy { it.id },
                        onCreate = { isCreatingPreset = true },
                        onEdit = { editingPreset = it },
                        onDelete = onDeletePreset,
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

                    PinnedMetricsSection(
                        metrics = metrics,
                        onTogglePin = onTogglePin,
                        onMovePinnedUp = onMovePinnedUp,
                        onMovePinnedDown = onMovePinnedDown,
                    )
                }

                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Готово")
                }
            }
        }
    }
}

@Composable
private fun PresetsSection(
    presets: List<BodyMetricPreset>,
    metricsById: Map<String, BodyMetric>,
    onCreate: () -> Unit,
    onEdit: (BodyMetricPreset) -> Unit,
    onDelete: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Именованные наборы",
                style = MaterialTheme.typography.titleMedium,
            )
            TextButton(
                onClick = onCreate,
                modifier = Modifier.testTag("create-preset-button"),
            ) {
                Text("Создать набор")
            }
        }

        if (presets.isEmpty()) {
            Text(
                text = "Нет наборов. Создайте набор (например, «Ежедневные» или «Обхваты») для быстрого ввода.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            presets.forEach { preset ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            val summary = preset.metricIds
                                .mapNotNull { metricsById[it]?.name }
                                .joinToString(", ")
                                .ifEmpty { "Нет показателей" }
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = { onEdit(preset) },
                            modifier = Modifier.testTag("edit-preset-${preset.id}"),
                        ) {
                            Text("Изм.")
                        }
                        TextButton(
                            onClick = { onDelete(preset.id) },
                            modifier = Modifier.testTag("delete-preset-${preset.id}"),
                        ) {
                            Text("Уд.")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinnedMetricsSection(
    metrics: List<BodyMetric>,
    onTogglePin: (metricId: String, isPinned: Boolean) -> Unit,
    onMovePinnedUp: (metricId: String) -> Unit,
    onMovePinnedDown: (metricId: String) -> Unit,
) {
    val pinned = metrics.filter { it.isPinned }
    val unpinned = metrics.filterNot { it.isPinned }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Закреплённые показатели",
            style = MaterialTheme.typography.titleMedium,
        )
        if (pinned.isEmpty()) {
            Text(
                text = "Нет закреплённых показателей.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            pinned.forEachIndexed { index, metric ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${metric.name}${formatBodyMetricUnitSuffix(metric)}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { onMovePinnedUp(metric.id) },
                        enabled = index > 0,
                        modifier = Modifier.testTag("move-pin-up-${metric.id}"),
                    ) {
                        Text("↑")
                    }
                    TextButton(
                        onClick = { onMovePinnedDown(metric.id) },
                        enabled = index < pinned.lastIndex,
                        modifier = Modifier.testTag("move-pin-down-${metric.id}"),
                    ) {
                        Text("↓")
                    }
                    TextButton(
                        onClick = { onTogglePin(metric.id, false) },
                        modifier = Modifier.testTag("unpin-metric-${metric.id}"),
                    ) {
                        Text("Открепить")
                    }
                }
            }
        }

        if (unpinned.isNotEmpty()) {
            Text(
                text = "Остальные показатели",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            unpinned.forEach { metric ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${metric.name}${formatBodyMetricUnitSuffix(metric)}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { onTogglePin(metric.id, true) },
                        modifier = Modifier.testTag("pin-metric-${metric.id}"),
                    ) {
                        Text("Закрепить")
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetEditorForm(
    existingPreset: BodyMetricPreset?,
    metrics: List<BodyMetric>,
    onCancel: () -> Unit,
    onSave: (name: String, metricIds: List<String>) -> Unit,
) {
    var name by remember(existingPreset) { mutableStateOf(existingPreset?.name.orEmpty()) }
    var selectedIds by remember(existingPreset) { mutableStateOf(existingPreset?.metricIds.orEmpty()) }
    var nameError by remember { mutableStateOf<String?>(null) }
    val metricsById = remember(metrics) { metrics.associateBy { it.id } }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = if (existingPreset == null) "Новый набор" else "Редактировать набор",
            style = MaterialTheme.typography.headlineSmall,
        )

        DraftTextField(
            value = name,
            onValueChange = {
                name = it
                nameError = null
            },
            label = { Text("Название набора") },
            placeholder = { Text("Например, Ежедневные") },
            isError = nameError != null,
            supportingText = nameError?.let { { Text(it) } },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("preset-name-input"),
        )

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (selectedIds.isNotEmpty()) {
                Text(
                    text = "Выбранные (порядок ввода)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                selectedIds.forEachIndexed { index, id ->
                    val metric = metricsById[id] ?: return@forEachIndexed
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = true,
                            onCheckedChange = { checked ->
                                if (!checked) selectedIds = selectedIds - id
                            },
                            modifier = Modifier.testTag("preset-metric-toggle-$id"),
                        )
                        Text(
                            text = "${index + 1}. ${metric.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                if (index > 0) {
                                    val mutable = selectedIds.toMutableList()
                                    val item = mutable.removeAt(index)
                                    mutable.add(index - 1, item)
                                    selectedIds = mutable
                                }
                            },
                            enabled = index > 0,
                        ) {
                            Text("↑")
                        }
                        TextButton(
                            onClick = {
                                if (index < selectedIds.lastIndex) {
                                    val mutable = selectedIds.toMutableList()
                                    val item = mutable.removeAt(index)
                                    mutable.add(index + 1, item)
                                    selectedIds = mutable
                                }
                            },
                            enabled = index < selectedIds.lastIndex,
                        ) {
                            Text("↓")
                        }
                    }
                }
            }

            val unselected = metrics.filterNot { it.id in selectedIds }
            if (unselected.isNotEmpty()) {
                Text(
                    text = "Добавить в набор",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                unselected.forEach { metric ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = false,
                            onCheckedChange = { checked ->
                                if (checked) selectedIds = selectedIds + metric.id
                            },
                            modifier = Modifier.testTag("preset-metric-toggle-${metric.id}"),
                        )
                        Text(
                            text = "${metric.name}${formatBodyMetricUnitSuffix(metric)}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f),
            ) {
                Text("Отмена")
            }
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        nameError = "Введите название"
                    } else {
                        onSave(trimmed, selectedIds)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("save-preset-button"),
            ) {
                Text("Сохранить")
            }
        }
    }
}
