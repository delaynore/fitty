package com.delaynore.fitty.ui.measurements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.domain.ArchivedBodyMetricItem
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.ScreenColumn
import com.delaynore.fitty.ui.UiEventEffect

@Composable
internal fun ArchivedBodyMetricsScreen(
    viewModel: ArchivedBodyMetricsViewModel,
    onBack: () -> Unit,
    onOpenHistory: ((String) -> Unit)? = null,
    onOpenChart: ((String) -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    UiEventEffect(
        event = state.pendingEvent,
        onConsume = viewModel::consumeEvent,
    ) { event ->
        when (event) {
            is ArchivedBodyMetricsEvent.ShowMessage -> scope.launch {
                snackbarHostState.showSnackbar(event.text)
            }
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        ArchivedBodyMetricsContent(
            state = state,
            onBack = onBack,
            onRestore = viewModel::restoreMetric,
            onRequestDelete = viewModel::requestDelete,
            onDismissDelete = viewModel::dismissDelete,
            onConfirmDelete = viewModel::confirmDelete,
            onOpenHistory = onOpenHistory,
            onOpenChart = onOpenChart,
        )
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        )
    }
}

@Composable
internal fun ArchivedBodyMetricsContent(
    state: ArchivedBodyMetricsUiState,
    onBack: () -> Unit,
    onRestore: (String) -> Unit,
    onRequestDelete: (ArchivedBodyMetricItem) -> Unit,
    onDismissDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onOpenHistory: ((String) -> Unit)? = null,
    onOpenChart: ((String) -> Unit)? = null,
) {
    ScreenColumn(scrollState = rememberScrollState()) {
        PageHeader(title = "Архив показателей", onBack = onBack)

        if (state.items.isEmpty()) {
            Text(
                text = "В архиве пока нет показателей",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("archived-metrics-empty"),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.items.forEach { item ->
                    ArchivedMetricCard(
                        item = item,
                        onRestore = { onRestore(item.metric.id) },
                        onDelete = { onRequestDelete(item) },
                        onOpenHistory = onOpenHistory?.let { { it(item.metric.id) } },
                        onOpenChart = onOpenChart?.let { { it(item.metric.id) } },
                    )
                }
            }
        }
    }

    state.pendingDelete?.let { target ->
        DeleteCustomMetricDialog(
            metricName = target.metric.name,
            measurementCount = target.measurementCount,
            onDismiss = onDismissDelete,
            onConfirm = onConfirmDelete,
        )
    }
}

@Composable
private fun ArchivedMetricCard(
    item: ArchivedBodyMetricItem,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    onOpenHistory: (() -> Unit)?,
    onOpenChart: (() -> Unit)?,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("archived-metric-card-${item.metric.id}"),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.metric.name,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    val unitText = item.metric.unit.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                    Text(
                        text = "Замеров: ${item.measurementCount}$unitText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onRestore,
                    modifier = Modifier.testTag("restore-metric-${item.metric.id}"),
                ) {
                    Text("Восстановить")
                }
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete-archived-metric-${item.metric.id}"),
                ) {
                    Text(
                        text = "Удалить",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            if (onOpenHistory != null || onOpenChart != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onOpenHistory != null) {
                        TextButton(onClick = onOpenHistory) {
                            Text("История")
                        }
                    }
                    if (onOpenChart != null) {
                        TextButton(onClick = onOpenChart) {
                            Text("График")
                        }
                    }
                }
            }
        }
    }
}
