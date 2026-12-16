package com.delaynore.fitty.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.ScreenColumn

@Composable
internal fun DeveloperMenuScreen(
    demoModeEnabled: Boolean,
    onToggleDemoMode: (Boolean) -> Unit,
    onResetDemoData: () -> Unit,
    onBack: () -> Unit,
) {
    ScreenColumn(
        modifier = Modifier.testTag("developer-menu-screen"),
    ) {
        PageHeader("Меню разработчика", onBack = onBack)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("developer-demo-mode-row")
                    .toggleable(
                        value = demoModeEnabled,
                        role = Role.Switch,
                        onValueChange = onToggleDemoMode,
                    )
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Демо-режим",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Изолированная база с примерами программ, календаря и граничных случаев. Личные данные не затрагиваются.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = demoModeEnabled,
                    onCheckedChange = null,
                )
            }
        }
        if (demoModeEnabled) {
            OutlinedButton(
                onClick = onResetDemoData,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("developer-reset-demo-button"),
            ) {
                Text("Сбросить демо-данные")
            }
        }
    }
}
