package com.delaynore.fitty.ui.measurements

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.BodyMetricPreset
import com.delaynore.fitty.domain.formatBodyMetricUnitSuffix
import com.delaynore.fitty.ui.DragReorderColumn
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.consumeSheetVerticalNestedScroll

private val DragHandleWidth = 44.dp
private val ReorderRowMinHeight = 52.dp

@Composable
internal fun BodyMetricPresetsSheet(
    metrics: List<BodyMetric>,
    presets: List<BodyMetricPreset>,
    onDismiss: () -> Unit,
    onTogglePin: (metricId: String, isPinned: Boolean) -> Unit,
    onReorderPinned: (metricId: String, targetIndex: Int) -> Unit,
    onSavePreset: (id: String?, name: String, metricIds: List<String>) -> Unit,
    onDeletePreset: (presetId: String) -> Unit,
) {
    var editingPreset by remember { mutableStateOf<BodyMetricPreset?>(null) }
    var isCreatingPreset by remember { mutableStateOf(false) }
    var activeDragKeys by remember { mutableStateOf(emptySet<String>()) }
    val setDragging: (String, Boolean) -> Unit = remember {
        { key, dragging ->
            activeDragKeys = if (dragging) activeDragKeys + key else activeDragKeys - key
        }
    }

    val pinned = remember(metrics) { metrics.filter { it.isPinned } }
    val unpinned = remember(metrics) { metrics.filterNot { it.isPinned } }
    val metricsById = remember(metrics) { metrics.associateBy { it.id } }

    // Stable unique Long IDs for DragReorderColumn (mapped from String metric IDs)
    val idRegistry = remember { LinkedHashMap<String, Long>() }
    val metricLongId: (String) -> Long = remember(idRegistry) {
        { id -> idRegistry.getOrPut(id) { (idRegistry.size + 1).toLong() } }
    }

    FittyModalSheet(
        onDismissRequest = onDismiss,
        sheetGesturesEnabled = activeDragKeys.isEmpty(),
    ) {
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
                    metricLongId = metricLongId,
                    onItemDraggingChange = setDragging,
                    onCancel = {
                        activeDragKeys = emptySet()
                        isCreatingPreset = false
                        editingPreset = null
                    },
                    onSave = { name, metricIds ->
                        activeDragKeys = emptySet()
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

                val scrollState = rememberScrollState()
                var viewportCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .onGloballyPositioned { viewportCoords = it }
                        .consumeSheetVerticalNestedScroll()
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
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

                    if (presets.isEmpty()) {
                        Text(
                            text = "Нет наборов. Создайте набор (например, «Ежедневные» или «Обхваты») для быстрого ввода.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            presets.forEach { preset ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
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
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Закреплённые показатели",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (pinned.size > 1) {
                            Text(
                                text = "Потяните за ⠿ слева, чтобы изменить порядок",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (pinned.isEmpty()) {
                        Text(
                            text = "Нет закреплённых показателей.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        val longIdToMetricId = pinned.associate { metricLongId(it.id) to it.id }
                        DragReorderColumn(
                            items = pinned,
                            itemId = { metricLongId(it.id) },
                            itemLabel = BodyMetric::name,
                            scrollState = scrollState,
                            viewport = { viewportCoords },
                            spacing = 8.dp,
                            enabled = true,
                            onMove = { movedLongId, targetIndex ->
                                longIdToMetricId[movedLongId]?.let { movedId ->
                                    onReorderPinned(movedId, targetIndex)
                                }
                            },
                        ) { metric, index, isDragging, handle, itemModifier ->
                            val dragKey = "pinned-${metric.id}"
                            LaunchedEffect(isDragging) { setDragging(dragKey, isDragging) }
                            DisposableEffect(dragKey) { onDispose { setDragging(dragKey, false) } }
                            Surface(
                                modifier = itemModifier
                                    .fillMaxWidth()
                                    .testTag("pinned-metric-row-${metric.id}"),
                                color = if (isDragging) {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = if (isDragging) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                } else {
                                    null
                                },
                                shape = MaterialTheme.shapes.medium,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    handle(
                                        Modifier
                                            .width(DragHandleWidth)
                                            .fillMaxHeight()
                                            .heightIn(min = ReorderRowMinHeight)
                                            .testTag("drag-pinned-${metric.id}"),
                                    )
                                    VerticalDivider(
                                        modifier = Modifier.fillMaxHeight(),
                                        thickness = 1.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                    Text(
                                        text = "${index + 1}. ${metric.name}${formatBodyMetricUnitSuffix(metric)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                    )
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
                        Text(
                            text = "Остальные показатели",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
    metricLongId: (String) -> Long,
    onItemDraggingChange: (String, Boolean) -> Unit,
    onCancel: () -> Unit,
    onSave: (name: String, metricIds: List<String>) -> Unit,
) {
    var name by remember(existingPreset) { mutableStateOf(existingPreset?.name.orEmpty()) }
    var selectedIds by remember(existingPreset) { mutableStateOf(existingPreset?.metricIds.orEmpty()) }
    var nameError by remember { mutableStateOf<String?>(null) }
    val metricsById = remember(metrics) { metrics.associateBy { it.id } }
    val selectedMetrics = remember(selectedIds, metricsById) {
        selectedIds.mapNotNull { metricsById[it] }
    }
    val unselected = remember(metrics, selectedIds) {
        metrics.filterNot { it.id in selectedIds }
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

        val scrollState = rememberScrollState()
        var viewportCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .heightIn(max = 320.dp)
                .onGloballyPositioned { viewportCoords = it }
                .consumeSheetVerticalNestedScroll()
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (selectedMetrics.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Выбранные (порядок ввода)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (selectedMetrics.size > 1) {
                        Text(
                            text = "Потяните за ⠿ слева, чтобы изменить порядок",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                val longIdToMetricId = selectedMetrics.associate { metricLongId(it.id) to it.id }
                DragReorderColumn(
                    items = selectedMetrics,
                    itemId = { metricLongId(it.id) },
                    itemLabel = BodyMetric::name,
                    scrollState = scrollState,
                    viewport = { viewportCoords },
                    spacing = 6.dp,
                    enabled = true,
                    onMove = { movedLongId, targetIndex ->
                        val movedId = longIdToMetricId[movedLongId] ?: return@DragReorderColumn
                        val currentIndex = selectedIds.indexOf(movedId)
                        if (currentIndex != -1 && targetIndex in selectedIds.indices && targetIndex != currentIndex) {
                            val mutable = selectedIds.toMutableList()
                            val item = mutable.removeAt(currentIndex)
                            mutable.add(targetIndex, item)
                            selectedIds = mutable
                        }
                    },
                ) { metric, index, isDragging, handle, itemModifier ->
                    val dragKey = "preset-${metric.id}"
                    LaunchedEffect(isDragging) { onItemDraggingChange(dragKey, isDragging) }
                    DisposableEffect(dragKey) { onDispose { onItemDraggingChange(dragKey, false) } }
                    Surface(
                        modifier = itemModifier.fillMaxWidth(),
                        color = if (isDragging) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = if (isDragging) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        },
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            handle(
                                Modifier
                                    .width(DragHandleWidth)
                                    .fillMaxHeight()
                                    .heightIn(min = ReorderRowMinHeight)
                                    .testTag("drag-preset-metric-${metric.id}"),
                            )
                            VerticalDivider(
                                modifier = Modifier.fillMaxHeight(),
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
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
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                            )
                        }
                    }
                }
            }

            if (unselected.isNotEmpty()) {
                Text(
                    text = "Добавить в набор",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
