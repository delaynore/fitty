package com.delaynore.fitty.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.export.ExportResult
import com.delaynore.fitty.data.export.TrainingDataExporter
import com.delaynore.fitty.ui.FittyConfirmationSheet
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.ScreenColumn
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.launch

private const val ERASE_CONFIRMATION_WORD = "УДАЛИТЬ"

@Composable
internal fun DataManagementScreen(
    exporter: TrainingDataExporter,
    onBack: () -> Unit,
    onEraseLocalData: () -> Unit,
    scrollState: ScrollState = rememberScrollState(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        scope.launch {
            val message = when (exporter.export(uri)) {
                ExportResult.Cancelled -> return@launch
                ExportResult.Saved -> "Данные экспортированы"
                ExportResult.Failed -> "Не удалось сохранить данные"
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
    DataManagementContent(
        onBack = onBack,
        onExport = {
            try {
                exportLauncher.launch("fitty-export.json")
            } catch (_: android.content.ActivityNotFoundException) {
                Toast.makeText(context, "Не удалось открыть диалог сохранения", Toast.LENGTH_LONG).show()
            }
        },
        onEraseLocalData = onEraseLocalData,
        scrollState = scrollState,
    )
}

@Composable
internal fun DataManagementContent(
    onBack: () -> Unit,
    onExport: () -> Unit,
    onEraseLocalData: () -> Unit,
    scrollState: ScrollState = rememberScrollState(),
) {
    var eraseStep by remember { mutableStateOf<EraseStep?>(null) }
    var confirmationInput by remember { mutableStateOf("") }

    ScreenColumn(scrollState = scrollState) {
        PageHeader("Данные", onBack = onBack)

        SettingsSection("Резервная копия") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Экспорт в JSON",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Сохранит программы, свои упражнения, завершённые и текущую тренировки с подходами в файл.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalButton(
                        onClick = onExport,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                    ) {
                        Text("Экспортировать в JSON")
                    }
                }
            }
        }

        SettingsSection("Опасная зона") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, FittyTheme.colors.errorBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Удалить все данные",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = "Безвозвратно очистит локальные тренировки, программы, свои упражнения, настройки и кеш.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            confirmationInput = ""
                            eraseStep = EraseStep.Warning
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("data-delete-button"),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                        border = BorderStroke(1.dp, FittyTheme.colors.errorBorder),
                    ) {
                        Text("Удалить все данные")
                    }
                }
            }
        }
    }

    eraseStep?.let { step ->
        val finalStep = step == EraseStep.Confirm
        val confirmationMatches = confirmationInput.trim().equals(ERASE_CONFIRMATION_WORD, ignoreCase = true)
        FittyConfirmationSheet(
            title = if (finalStep) "Удалить данные безвозвратно?" else "Удалить все данные?",
            confirmLabel = if (finalStep) "Удалить навсегда" else "Продолжить",
            dismissLabel = "Отмена",
            destructive = finalStep,
            confirmEnabled = !finalStep || confirmationMatches,
            onConfirm = {
                if (finalStep) {
                    eraseStep = null
                    confirmationInput = ""
                    onEraseLocalData()
                } else {
                    confirmationInput = ""
                    eraseStep = EraseStep.Confirm
                }
            },
            onDismiss = {
                eraseStep = null
                confirmationInput = ""
            },
        ) {
            if (finalStep) {
                Text("Восстановить данные нельзя. Fitty закроется и при следующем запуске откроется как в первый раз.")
                Text(
                    text = "Введите $ERASE_CONFIRMATION_WORD, чтобы подтвердить удаление.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = confirmationInput,
                    onValueChange = { confirmationInput = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("erase-confirmation-input"),
                    singleLine = true,
                    placeholder = { Text(ERASE_CONFIRMATION_WORD) },
                )
            } else {
                Text(
                    "Таймеры остановятся. Fitty удалит личные и демоданные, включая тренировки, программы, " +
                        "свои упражнения, настройки, принятые редакции документов и кеш. " +
                        "Ранее экспортированные файлы сохранятся.",
                )
            }
        }
    }
}

private enum class EraseStep { Warning, Confirm }
