package com.delaynore.fitty.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun RestTimerSettingsSheet(
    restSeconds: Int,
    autoStart: Boolean,
    onSelectRestSeconds: (Int) -> Unit,
    onStepRestSeconds: (Int) -> Unit,
    onAutoStartChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    activeTimerHeader: (@Composable () -> Unit)? = null,
) {
    val normalizedSeconds = WorkoutPreferences.normalizeRestSeconds(restSeconds)
    val canDecrement = WorkoutPreferences.canDecrementRestSeconds(normalizedSeconds)
    val canIncrement = WorkoutPreferences.canIncrementRestSeconds(normalizedSeconds)

    FittyModalSheet(onDismissRequest = onDismiss) {
        FittySheetContent(title = "Таймер отдыха") {
            activeTimerHeader?.invoke()

            Text(
                text = "Настройка синхронизируется с экраном тренировки.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(
                    onClick = { onStepRestSeconds(-1) },
                    enabled = canDecrement,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = "Уменьшить на 15 секунд" },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Text("−", style = MaterialTheme.typography.headlineMedium)
                }

                Text(
                    text = WorkoutPreferences.formatRestDuration(normalizedSeconds),
                    modifier = Modifier.weight(1f),
                    style = FittyTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                )

                FilledTonalIconButton(
                    onClick = { onStepRestSeconds(1) },
                    enabled = canIncrement,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = "Увеличить на 15 секунд" },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Text("+", style = MaterialTheme.typography.headlineMedium)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WorkoutPreferences.REST_PRESET_SECONDS.forEach { presetSeconds ->
                    val selected = normalizedSeconds == presetSeconds
                    val containerColor = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                    val contentColor = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                    val border = if (selected) {
                        BorderStroke(1.dp, FittyTheme.colors.primaryBorder)
                    } else {
                        null
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .selectable(
                                selected = selected,
                                role = Role.Button,
                                onClick = { onSelectRestSeconds(presetSeconds) },
                            ),
                        shape = MaterialTheme.shapes.medium,
                        color = containerColor,
                        contentColor = contentColor,
                        border = border,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = WorkoutPreferences.formatRestDuration(presetSeconds),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = autoStart,
                            role = Role.Switch,
                            onValueChange = onAutoStartChange,
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Автозапуск после подхода",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Switch(
                        checked = autoStart,
                        onCheckedChange = null,
                    )
                }
            }

            Column(Modifier.padding(top = 4.dp)) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Готово")
                }
            }
        }
    }
}
