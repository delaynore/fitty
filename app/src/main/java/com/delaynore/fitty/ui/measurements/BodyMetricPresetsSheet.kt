package com.delaynore.fitty.ui.measurements

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.BodyMetricPreset
import com.delaynore.fitty.domain.formatBodyMetricUnitSuffix
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.FittyModalSheet
import kotlinx.coroutines.delay

private const val REORDER_HIGHLIGHT_MILLIS = 550L
private const val REORDER_COLOR_DURATION_MILLIS = 260
private val ReorderPlacementSpec = spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow,
    visibilityThreshold = IntOffset.VisibilityThreshold,
)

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
    var highlightedPinnedId by remember { mutableStateOf<String?>(null) }
    var pinnedMoveToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(highlightedPinnedId, pinnedMoveToken) {
        if (highlightedPinnedId != null) {
            delay(REORDER_HIGHLIGHT_MILLIS)
            highlightedPinnedId = null
        }
    }

    val pinned = remember(metrics) { metrics.filter { it.isPinned } }
    val unpinned = remember(metrics) { metrics.filterNot { it.isPinned } }
    val metricsById = remember(metrics) { metrics.associateBy { it.id } }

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

                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .consumeSheetVerticalNestedScroll(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    item(key = "presets-header") {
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
                                onClick = { isCreatingPreset = true },
                                modifier = Modifier.testTag("create-preset-button"),
                            ) {
                                Text("Создать набор")
                            }
                        }
                    }

                    if (presets.isEmpty()) {
                        item(key = "presets-empty") {
                            Text(
                                text = "Нет наборов. Создайте набор (например, «Ежедневные» или «Обхваты») для быстрого ввода.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = presets,
                            key = { _, preset -> "preset-${preset.id}" },
                        ) { _, preset ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(placementSpec = ReorderPlacementSpec),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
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
                                        onClick = { editingPreset = preset },
                                        modifier = Modifier.testTag("edit-preset-${preset.id}"),
                                    ) {
                                        Text("Изм.")
                                    }
                                    TextButton(
                                        onClick = { onDeletePreset(preset.id) },
                                        modifier = Modifier.testTag("delete-preset-${preset.id}"),
                                    ) {
                                        Text("Уд.")
                                    }
                                }
                            }
                        }
                    }

                    item(key = "divider-pinned") {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }

                    item(key = "pinned-header") {
                        Text(
                            text = "Закреплённые показатели",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }

                    if (pinned.isEmpty()) {
                        item(key = "pinned-empty") {
                            Text(
                                text = "Нет закреплённых показателей.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = pinned,
                            key = { _, metric -> "pinned-${metric.id}" },
                        ) { index, metric ->
                            val isHighlighted = highlightedPinnedId == metric.id
                            val containerColor by animateColorAsState(
                                targetValue = if (isHighlighted) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                animationSpec = tween(REORDER_COLOR_DURATION_MILLIS),
                                label = "pinned-reorder-highlight",
                            )
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(placementSpec = ReorderPlacementSpec),
                                color = containerColor,
                                shape = MaterialTheme.shapes.medium,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${index + 1}. ${metric.name}${formatBodyMetricUnitSuffix(metric)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        onClick = {
                                            highlightedPinnedId = metric.id
                                            pinnedMoveToken++
                                            onMovePinnedUp(metric.id)
                                        },
                                        enabled = index > 0,
                                        modifier = Modifier.testTag("move-pin-up-${metric.id}"),
                                    ) {
                                        Text("↑")
                                    }
                                    TextButton(
                                        onClick = {
                                            highlightedPinnedId = metric.id
                                            pinnedMoveToken++
                                            onMovePinnedDown(metric.id)
                                        },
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
                    }

                    if (unpinned.isNotEmpty()) {
                        item(key = "unpinned-header") {
                            Text(
                                text = "Остальные показатели",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        itemsIndexed(
                            items = unpinned,
                            key = { _, metric -> "unpinned-${metric.id}" },
                        ) { _, metric ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(placementSpec = ReorderPlacementSpec),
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
private fun PresetEditorForm(
    existingPreset: BodyMetricPreset?,
    metrics: List<BodyMetric>,
    onCancel: () -> Unit,
    onSave: (name: String, metricIds: List<String>) -> Unit,
) {
    var name by remember(existingPreset) { mutableStateOf(existingPreset?.name.orEmpty()) }
    var selectedIds by remember(existingPreset) { mutableStateOf(existingPreset?.metricIds.orEmpty()) }
    var nameError by remember { mutableStateOf<String?>(null) }
    var highlightedMetricId by remember { mutableStateOf<String?>(null) }
    var moveToken by remember { mutableIntStateOf(0) }
    val metricsById = remember(metrics) { metrics.associateBy { it.id } }
    val selectedMetrics = remember(selectedIds, metricsById) {
        selectedIds.mapNotNull { metricsById[it] }
    }
    val unselected = remember(metrics, selectedIds) {
        metrics.filterNot { it.id in selectedIds }
    }

    LaunchedEffect(highlightedMetricId, moveToken) {
        if (highlightedMetricId != null) {
            delay(REORDER_HIGHLIGHT_MILLIS)
            highlightedMetricId = null
        }
    }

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

        LazyColumn(
            modifier = Modifier
                .weight(1f, fill = false)
                .heightIn(max = 320.dp)
                .consumeSheetVerticalNestedScroll(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
        ) {
            if (selectedMetrics.isNotEmpty()) {
                item(key = "selected-header") {
                    Text(
                        text = "Выбранные (порядок ввода)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                itemsIndexed(
                    items = selectedMetrics,
                    key = { _, metric -> "selected-${metric.id}" },
                ) { index, metric ->
                    val isHighlighted = highlightedMetricId == metric.id
                    val containerColor by animateColorAsState(
                        targetValue = if (isHighlighted) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        animationSpec = tween(REORDER_COLOR_DURATION_MILLIS),
                        label = "preset-reorder-highlight",
                    )
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(placementSpec = ReorderPlacementSpec),
                        color = containerColor,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 4.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = true,
                                onCheckedChange = { checked ->
                                    if (!checked) selectedIds = selectedIds - metric.id
                                },
                                modifier = Modifier.testTag("preset-metric-toggle-${metric.id}"),
                            )
                            Text(
                                text = "${index + 1}. ${metric.name}",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    if (index > 0) {
                                        highlightedMetricId = metric.id
                                        moveToken++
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
                                    if (index < selectedMetrics.lastIndex) {
                                        highlightedMetricId = metric.id
                                        moveToken++
                                        val mutable = selectedIds.toMutableList()
                                        val item = mutable.removeAt(index)
                                        mutable.add(index + 1, item)
                                        selectedIds = mutable
                                    }
                                },
                                enabled = index < selectedMetrics.lastIndex,
                            ) {
                                Text("↓")
                            }
                        }
                    }
                }
            }

            if (unselected.isNotEmpty()) {
                item(key = "unselected-header") {
                    Text(
                        text = "Добавить в набор",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                itemsIndexed(
                    items = unselected,
                    key = { _, metric -> "unselected-${metric.id}" },
                ) { _, metric ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(placementSpec = ReorderPlacementSpec),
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
