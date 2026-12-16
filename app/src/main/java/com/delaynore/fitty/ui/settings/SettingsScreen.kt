package com.delaynore.fitty.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.delaynore.fitty.data.export.ExportResult
import com.delaynore.fitty.data.export.TrainingDataExporter
import kotlinx.coroutines.launch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.BuildConfig
import com.delaynore.fitty.R
import com.delaynore.fitty.data.documents.LegalDocument
import com.delaynore.fitty.data.updates.FittyUpdate
import com.delaynore.fitty.data.updates.UpdateCheckFailure
import com.delaynore.fitty.data.updates.UpdateCheckResult
import com.delaynore.fitty.data.updates.UpdateDownloadFailure
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.TimerSound
import com.delaynore.fitty.ui.FittyConfirmationSheet
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.OneRmFormulaSheet
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.RestTimerSettingsSheet
import com.delaynore.fitty.ui.ScreenColumn
import com.delaynore.fitty.ui.TimerSignalSheet
import com.delaynore.fitty.ui.displayName
import com.delaynore.fitty.ui.formatRestDuration
import com.delaynore.fitty.ui.formatTimerSignalSummary
import com.delaynore.fitty.ui.openWebLinkOrShowError
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun SettingsScreen(
    viewModel: SettingsViewModel,
    exporter: TrainingDataExporter,
    onBrowseExercises: () -> Unit,
    onOpenReleaseHistory: () -> Unit,
    onOpenUpdateNotes: () -> Unit,
    onOpenLegalDocument: (LegalDocument) -> Unit,
    onOpenLicenses: () -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    bottomContentPadding: Dp = 0.dp,
    demoModeEnabled: Boolean = false,
    onToggleDemoMode: (Boolean) -> Unit = {},
    onResetDemoData: () -> Unit = {},
    onEraseLocalData: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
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
    SettingsContent(
        state = state,
        scrollState = scrollState,
        bottomContentPadding = bottomContentPadding,
        onSelectRestSeconds = viewModel::setRestDefaultSeconds,
        onStepRestSeconds = viewModel::stepRestDefaultSeconds,
        onToggleRestAutoStart = viewModel::setRestAutoStart,
        onSelectOneRmFormula = viewModel::setOneRmFormula,
        onSelectTimerSound = viewModel::selectTimerSound,
        onToggleTimerVibration = viewModel::setTimerVibrationEnabled,
        onOpenTimerSignalSheet = viewModel::refreshSystemSoundMode,
        onDismissTimerSignalSheet = viewModel::stopTimerSoundPreview,
        onToggleReadinessCheckIn = viewModel::setReadinessCheckInEnabled,
        onToggleLoadPrompts = viewModel::setLoadPromptsEnabled,
        onBrowseExercises = onBrowseExercises,
        onOpenReleaseHistory = onOpenReleaseHistory,
        onOpenUpdateNotes = onOpenUpdateNotes,
        onOpenLegalDocument = onOpenLegalDocument,
        onOpenLicenses = onOpenLicenses,
        onExport = {
            try {
                exportLauncher.launch("fitty-export.json")
            } catch (_: android.content.ActivityNotFoundException) {
                Toast.makeText(context, "Не удалось открыть диалог сохранения", Toast.LENGTH_LONG).show()
            }
        },
        onCheck = viewModel::checkForUpdate,
        onUpdate = viewModel::startUpdate,
        onConfirmDownload = viewModel::confirmDownload,
        onDismissWarning = viewModel::dismissWarning,
        onCancelDownload = viewModel::cancelDownload,
        onContinueInstallation = viewModel::continueInstallation,
        demoModeEnabled = demoModeEnabled,
        onToggleDemoMode = onToggleDemoMode,
        onResetDemoData = onResetDemoData,
        onEraseLocalData = onEraseLocalData,
    )
}

@Composable
internal fun SettingsContent(
    state: SettingsUiState,
    onExport: () -> Unit,
    onSelectRestSeconds: (Int) -> Unit,
    onStepRestSeconds: (Int) -> Unit,
    onToggleRestAutoStart: (Boolean) -> Unit,
    onSelectOneRmFormula: (OneRmFormula) -> Unit,
    onSelectTimerSound: (TimerSound) -> Unit,
    onToggleTimerVibration: (Boolean) -> Unit,
    onOpenTimerSignalSheet: () -> Unit,
    onDismissTimerSignalSheet: () -> Unit,
    onToggleReadinessCheckIn: (Boolean) -> Unit,
    onToggleLoadPrompts: (Boolean) -> Unit,
    onBrowseExercises: () -> Unit,
    onOpenReleaseHistory: () -> Unit,
    onOpenUpdateNotes: () -> Unit,
    onOpenLegalDocument: (LegalDocument) -> Unit,
    onOpenLicenses: () -> Unit,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
    onConfirmDownload: () -> Unit,
    onDismissWarning: () -> Unit,
    onCancelDownload: () -> Unit,
    onContinueInstallation: () -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    bottomContentPadding: Dp = 0.dp,
    demoModeEnabled: Boolean = false,
    onToggleDemoMode: (Boolean) -> Unit = {},
    onResetDemoData: () -> Unit = {},
    onEraseLocalData: () -> Unit = {},
) {
    val installedApp = state.installedApp
    val check = state.updateCheck
    val install = state.updateInstall
    var showRestTimerSheet by rememberSaveable { mutableStateOf(false) }
    var showOneRmFormulaSheet by rememberSaveable { mutableStateOf(false) }
    var showTimerSignalSheet by rememberSaveable { mutableStateOf(false) }
    var showDeveloperSheet by rememberSaveable { mutableStateOf(false) }
    var eraseStep by remember { mutableStateOf<EraseStep?>(null) }
    var headerTapCount by remember { mutableIntStateOf(0) }
    val headerInteraction = remember { MutableInteractionSource() }

    ScreenColumn(scrollState = scrollState, bottomContentPadding = bottomContentPadding) {
        Box(
            modifier = Modifier
                .testTag("settings-header")
                .clickable(
                    interactionSource = headerInteraction,
                    indication = null,
                ) {
                    val next = headerTapCount + 1
                    if (next >= DEVELOPER_MENU_TAPS) {
                        headerTapCount = 0
                        showDeveloperSheet = true
                    } else {
                        headerTapCount = next
                    }
                },
        ) {
            PageHeader("Настройки")
        }

        if (demoModeEnabled) {
            Surface(
                onClick = { showDeveloperSheet = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings-demo-banner"),
                color = FittyTheme.colors.amberContainer,
                border = BorderStroke(1.dp, FittyTheme.colors.amberBorder),
                shape = MaterialTheme.shapes.large,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Демо-режим активен",
                            style = MaterialTheme.typography.titleSmall,
                            color = FittyTheme.colors.amber,
                        )
                        Text(
                            text = "Показаны тестовые данные. Личные записи не затрагиваются.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FittyTheme.colors.onAmberContainer,
                        )
                    }
                    CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.amber) {
                        FittyGlyph(FittyIcon.ChevronRight, size = 18.dp)
                    }
                }
            }
        }

        SettingsSection("Тренировка") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RestTimerTile(
                    restSeconds = state.restDefaultSeconds,
                    autoStart = state.restAutoStart,
                    onClick = { showRestTimerSheet = true },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                OneRmFormulaTile(
                    formula = state.oneRmFormula,
                    onClick = { showOneRmFormulaSheet = true },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
            ) {
                Column(Modifier.fillMaxWidth()) {
                    TimerSignalRow(
                        sound = state.timerSound,
                        vibrationEnabled = state.timerVibrationEnabled,
                        onClick = {
                            onOpenTimerSignalSheet()
                            showTimerSignalSheet = true
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    SettingsToggleRow(
                        icon = FittyIcon.Readiness,
                        title = "Опрос о самочувствии",
                        checked = state.readinessCheckInEnabled,
                        onCheckedChange = onToggleReadinessCheckIn,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    SettingsToggleRow(
                        icon = FittyIcon.LoadPrompt,
                        title = "Подсказки по нагрузке",
                        checked = state.loadPromptsEnabled,
                        onCheckedChange = onToggleLoadPrompts,
                    )
                }
            }
        }

        SettingsSection("База упражнений") {
            Surface(
                onClick = onBrowseExercises,
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SettingsIconTile(FittyIcon.Catalog)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text("Каталог упражнений", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Поиск, фильтры и техника выполнения",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FittyGlyph(FittyIcon.ChevronRight)
                }
            }
        }

        SettingsSection("О приложении") {
            UpdateCard(
                installedApp = installedApp,
                check = check,
                install = install,
                onCheck = onCheck,
                onUpdate = onUpdate,
                onCancelDownload = onCancelDownload,
                onContinueInstallation = onContinueInstallation,
                onOpenUpdateNotes = onOpenUpdateNotes,
            )
            OutlinedButton(onClick = onOpenReleaseHistory, modifier = Modifier.fillMaxWidth()) {
                Text("История версий")
            }
            AboutAppLinks(onOpenLegalDocument, onOpenLicenses)
        }

        SettingsSection("Данные") {
            OutlinedButton(onClick = onExport, modifier = Modifier.fillMaxWidth()) {
                Text("Экспортировать данные в JSON")
            }
            OutlinedButton(onClick = { eraseStep = EraseStep.Warning }, modifier = Modifier.fillMaxWidth()) {
                Text("Удалить все данные")
            }
        }
    }
    eraseStep?.let { step ->
        val finalStep = step == EraseStep.Confirm
        FittyConfirmationSheet(
            title = if (finalStep) "Удалить данные безвозвратно?" else "Удалить все данные?",
            confirmLabel = if (finalStep) "Удалить навсегда" else "Продолжить",
            dismissLabel = "Отмена",
            destructive = finalStep,
            onConfirm = {
                if (finalStep) {
                    eraseStep = null
                    onEraseLocalData()
                } else {
                    eraseStep = EraseStep.Confirm
                }
            },
            onDismiss = { eraseStep = null },
        ) {
            if (finalStep) {
                Text("Восстановить данные нельзя. Fitty закроется и при следующем запуске откроется как в первый раз.")
            } else {
                Text(
                    "Таймеры остановятся. Fitty удалит личные и демоданные, включая тренировки, программы, " +
                        "свои упражнения, настройки, принятые редакции документов и кеш. " +
                        "Ранее экспортированные файлы сохранятся.",
                )
            }
        }
    }
    if (showRestTimerSheet) {
        RestTimerSettingsSheet(
            restSeconds = state.restDefaultSeconds,
            autoStart = state.restAutoStart,
            onSelectRestSeconds = onSelectRestSeconds,
            onStepRestSeconds = onStepRestSeconds,
            onAutoStartChange = onToggleRestAutoStart,
            onDismiss = { showRestTimerSheet = false },
        )
    }
    if (showOneRmFormulaSheet) {
        OneRmFormulaSheet(
            selectedFormula = state.oneRmFormula,
            onSelectFormula = onSelectOneRmFormula,
            onDismiss = { showOneRmFormulaSheet = false },
        )
    }
    if (showTimerSignalSheet) {
        TimerSignalSheet(
            selectedSound = state.timerSound,
            vibrationEnabled = state.timerVibrationEnabled,
            previewingSound = state.previewingSound,
            systemSoundMode = state.systemSoundMode,
            onSelectSound = onSelectTimerSound,
            onVibrationEnabledChange = onToggleTimerVibration,
            onDismiss = {
                onDismissTimerSignalSheet()
                showTimerSignalSheet = false
            },
        )
    }
    if (install == UpdateInstallState.Warning) {
        FittyConfirmationSheet(
            title = "Идёт тренировка",
            confirmLabel = "Скачать обновление",
            dismissLabel = "Обновить позже",
            onConfirm = onConfirmDownload,
            onDismiss = onDismissWarning,
        ) {
            Text("Записанные подходы сохранятся в базе, но установка перезапустит Fitty и остановит активные таймеры.")
        }
    }
    if (showDeveloperSheet) {
        DeveloperMenuSheet(
            demoModeEnabled = demoModeEnabled,
            onToggleDemoMode = { enabled ->
                showDeveloperSheet = false
                onToggleDemoMode(enabled)
            },
            onResetDemoData = {
                showDeveloperSheet = false
                onResetDemoData()
            },
            onDismiss = { showDeveloperSheet = false },
        )
    }
}

@Composable
private fun AboutAppLinks(
    onOpenLegalDocument: (LegalDocument) -> Unit,
    onOpenLicenses: () -> Unit,
) {
    val context = LocalContext.current
    val repository = "https://github.com/delaynore/fitty"

    for (document in LegalDocument.entries) {
        OutlinedButton(onClick = { onOpenLegalDocument(document) }, modifier = Modifier.fillMaxWidth()) {
            Text(document.label)
        }
    }
    OutlinedButton(onClick = onOpenLicenses, modifier = Modifier.fillMaxWidth()) {
        Text("Лицензии")
    }
    OutlinedButton(
        onClick = { context.openWebLinkOrShowError("https://github.com/delaynore") },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("Разработчик · delaynore")
    }
    OutlinedButton(
        onClick = { context.openWebLinkOrShowError(repository) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("Исходный код")
    }
    OutlinedButton(
        onClick = { context.openWebLinkOrShowError("$repository/issues") },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("GitHub Issues")
    }
}

private enum class EraseStep { Warning, Confirm }

private const val DEVELOPER_MENU_TAPS = 10

@Composable
private fun DeveloperMenuSheet(
    demoModeEnabled: Boolean,
    onToggleDemoMode: (Boolean) -> Unit,
    onResetDemoData: () -> Unit,
    onDismiss: () -> Unit,
) {
    FittyModalSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("developer-menu-sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Меню разработчика",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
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
}

@Composable
private fun SettingsBentoTile(
    title: String,
    icon: FittyIcon,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
                    FittyGlyph(icon)
                }
            }
            content()
        }
    }
}

@Composable
private fun RestTimerTile(
    restSeconds: Int,
    autoStart: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsBentoTile(
        title = "Таймер отдыха",
        icon = FittyIcon.Stopwatch,
        onClick = onClick,
        modifier = modifier,
    ) {
        Text(
            text = formatRestDuration(restSeconds),
            style = FittyTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (autoStart) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
            Text(
                text = if (autoStart) "Автостарт вкл." else "Старт вручную",
                style = MaterialTheme.typography.bodySmall,
                color = if (autoStart) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
private fun OneRmFormulaTile(
    formula: OneRmFormula,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val footer = if (formula == OneRmFormula.DEFAULT) {
        "По умолчанию"
    } else {
        "Из ${OneRmFormula.entries.size} формул"
    }
    SettingsBentoTile(
        title = "Формула 1RM",
        icon = FittyIcon.Scale,
        onClick = onClick,
        modifier = modifier,
    ) {
        Text(
            text = formula.displayName,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = footer,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        content()
    }
}

@Composable
private fun SettingsIconTile(
    icon: FittyIcon,
    muted: Boolean = false,
) {
    Surface(
        modifier = Modifier.size(40.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small,
    ) {
        Box(contentAlignment = Alignment.Center) {
            val contentColor = if (muted) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                LocalContentColor.current
            }
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                FittyGlyph(icon)
            }
        }
    }
}

@Composable
private fun TimerSignalRow(
    sound: TimerSound,
    vibrationEnabled: Boolean,
    onClick: () -> Unit,
) {
    val active = sound != TimerSound.NONE || vibrationEnabled
    val icon = when {
        sound != TimerSound.NONE -> FittyIcon.Bell
        vibrationEnabled -> FittyIcon.Vibrate
        else -> FittyIcon.BellOff
    }
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsIconTile(icon = icon, muted = !active)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Сигнал таймеров",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = formatTimerSignalSummary(sound, vibrationEnabled),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (active) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            FittyGlyph(FittyIcon.ChevronRight)
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: FittyIcon,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsIconTile(icon)
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
        )
        Switch(
            checked = checked,
            onCheckedChange = null,
        )
    }
}

@Composable
private fun UpdateCard(
    installedApp: InstalledApp,
    check: UpdateCheckState,
    install: UpdateInstallState,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onContinueInstallation: () -> Unit,
    onOpenUpdateNotes: () -> Unit,
) {
    val availableUpdate = ((check as? UpdateCheckState.Checked)?.result as? UpdateCheckResult.Available)?.update
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("update-card"),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                KineticBrandBadge()
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (BuildConfig.PRERELEASE_UPDATES) "Предрелиз" else "Fitty",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Версия ${installedApp.versionName} · сборка ${installedApp.versionCode}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (availableUpdate != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, FittyTheme.colors.primaryBorder),
                    ) {
                        Text(
                            text = "v${availableUpdate.versionName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            maxLines = 1,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                contentAlignment = Alignment.CenterStart,
            ) {
                UpdateCardStatusSlot(check = check, install = install, onOpenUpdateNotes = onOpenUpdateNotes)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
            ) {
                UpdateCardActionSlot(
                    check = check,
                    install = install,
                    availableUpdate = availableUpdate,
                    onCheck = onCheck,
                    onUpdate = onUpdate,
                    onCancelDownload = onCancelDownload,
                    onContinueInstallation = onContinueInstallation,
                )
            }
        }
    }
}

@Composable
private fun KineticBrandBadge() {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(MaterialTheme.shapes.medium)
            .testTag("kinetic-brand-badge"),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_background),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun UpdateStatusBanner(
    text: String,
    containerColor: Color,
    borderColor: Color,
    contentColor: Color,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = containerColor,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = contentColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun UpdateCardStatusSlot(
    check: UpdateCheckState,
    install: UpdateInstallState,
    onOpenUpdateNotes: () -> Unit,
) {
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val errorContainer = MaterialTheme.colorScheme.errorContainer
    val errorBorder = FittyTheme.colors.errorBorder
    val onErrorContainer = MaterialTheme.colorScheme.onErrorContainer
    when (install) {
        UpdateInstallState.Idle,
        UpdateInstallState.Warning -> when (check) {
            UpdateCheckState.Idle -> Text(
                text = "Проверка обновлений вручную",
                style = MaterialTheme.typography.bodyMedium,
                color = mutedColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            UpdateCheckState.Checking -> Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Проверяем обновления…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = mutedColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            is UpdateCheckState.Checked -> when (val result = check.result) {
                is UpdateCheckResult.Available -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Доступно обновление",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Версия ${result.update.versionName} · сборка ${result.update.versionCode}",
                            style = MaterialTheme.typography.bodySmall,
                            color = mutedColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(onClick = onOpenUpdateNotes) {
                        Text("Что нового")
                    }
                }
                UpdateCheckResult.UpToDate -> UpdateStatusBanner(
                    text = "Сборка актуальна",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    borderColor = FittyTheme.colors.primaryBorder,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                UpdateCheckResult.NoStableRelease -> Text(
                    text = "Стабильных релизов пока нет",
                    style = MaterialTheme.typography.bodyMedium,
                    color = mutedColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                is UpdateCheckResult.Failed -> UpdateStatusBanner(
                    text = when (result.reason) {
                        UpdateCheckFailure.Network -> "Не удалось подключиться. Проверь интернет и попробуй ещё раз."
                        UpdateCheckFailure.GitHub -> "Не удалось проверить обновления на GitHub. Попробуй ещё раз."
                        UpdateCheckFailure.MissingApk -> "В стабильном релизе нет подходящего APK для Fitty."
                    },
                    containerColor = errorContainer,
                    borderColor = errorBorder,
                    contentColor = onErrorContainer,
                )
            }
        }
        UpdateInstallState.CheckingWorkout -> Text(
            text = "Проверяем активную тренировку…",
            style = MaterialTheme.typography.bodyMedium,
            color = mutedColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        is UpdateInstallState.Downloading -> Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Скачиваем обновление…",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                install.percent?.let { percent ->
                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }
            }
            val percent = install.percent
            if (percent == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
            }
        }
        is UpdateInstallState.RequestingPermission,
        is UpdateInstallState.PermissionDenied -> Text(
            text = "Чтобы продолжить, разреши Android устанавливать обновления из Fitty.",
            style = MaterialTheme.typography.bodySmall,
            color = mutedColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        is UpdateInstallState.Ready,
        UpdateInstallState.PreparingInstall,
        is UpdateInstallState.PendingConfirmation,
        is UpdateInstallState.Installing -> Text(
            text = "APK загружен · передано установщику",
            style = MaterialTheme.typography.bodyMedium,
            color = mutedColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        is UpdateInstallState.DownloadFailed -> UpdateStatusBanner(
            text = when (install.reason) {
                UpdateDownloadFailure.Network -> "Не удалось скачать обновление. Проверь интернет и попробуй ещё раз."
                UpdateDownloadFailure.Delivery -> "Не удалось получить APK целиком с GitHub. Попробуй ещё раз позже."
                UpdateDownloadFailure.LocalWrite -> "Не удалось сохранить APK. Освободи место на устройстве и попробуй ещё раз."
                UpdateDownloadFailure.InvalidApk -> "Скачанный APK повреждён или не соответствует релизу Fitty."
            },
            containerColor = errorContainer,
            borderColor = errorBorder,
            contentColor = onErrorContainer,
        )
        UpdateInstallState.WorkoutCheckFailed -> UpdateStatusBanner(
            text = "Не удалось проверить, есть ли незавершённая тренировка.",
            containerColor = errorContainer,
            borderColor = errorBorder,
            contentColor = onErrorContainer,
        )
        UpdateInstallState.InstallerUnavailable -> UpdateStatusBanner(
            text = "Не удалось открыть установщик Android.",
            containerColor = errorContainer,
            borderColor = errorBorder,
            contentColor = onErrorContainer,
        )
        UpdateInstallState.InstallCancelled -> Text(
            text = "Установка отменена.",
            style = MaterialTheme.typography.bodySmall,
            color = mutedColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        UpdateInstallState.InstallFailed -> UpdateStatusBanner(
            text = "Android не смог установить обновление.",
            containerColor = errorContainer,
            borderColor = errorBorder,
            contentColor = onErrorContainer,
        )
    }
}

@Composable
private fun UpdateCardActionSlot(
    check: UpdateCheckState,
    install: UpdateInstallState,
    availableUpdate: FittyUpdate?,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onContinueInstallation: () -> Unit,
) {
    when {
        check == UpdateCheckState.Checking || install == UpdateInstallState.CheckingWorkout -> FilledTonalButton(
            onClick = {},
            enabled = false,
            modifier = Modifier.fillMaxSize(),
        ) {
            Text("Проверяем…", maxLines = 1)
        }
        install is UpdateInstallState.Downloading -> OutlinedButton(
            onClick = onCancelDownload,
            modifier = Modifier.fillMaxSize(),
        ) {
            Text("Отменить загрузку", maxLines = 1)
        }
        install is UpdateInstallState.PermissionDenied -> Button(
            onClick = onContinueInstallation,
            modifier = Modifier.fillMaxSize(),
        ) {
            Text("Разрешить установку", maxLines = 1)
        }
        install is UpdateInstallState.RequestingPermission -> FilledTonalButton(
            onClick = {},
            enabled = false,
            modifier = Modifier.fillMaxSize(),
        ) {
            Text("Разрешить установку", maxLines = 1)
        }
        install is UpdateInstallState.Ready ||
            install is UpdateInstallState.PreparingInstall ||
            install is UpdateInstallState.PendingConfirmation ||
            install is UpdateInstallState.Installing -> FilledTonalButton(
            onClick = {},
            enabled = false,
            modifier = Modifier.fillMaxSize(),
        ) {
            Text("Передано установщику…", maxLines = 1)
        }
        install is UpdateInstallState.DownloadFailed && availableUpdate != null -> Button(
            onClick = onUpdate,
            modifier = Modifier.fillMaxSize(),
        ) {
            Text("Повторить загрузку", maxLines = 1)
        }
        availableUpdate != null && install.canStartAnotherUpdate -> Button(
            onClick = onUpdate,
            modifier = Modifier.fillMaxSize(),
        ) {
            Text("Обновить до v${availableUpdate.versionName}", maxLines = 1)
        }
        check is UpdateCheckState.Checked && check.result is UpdateCheckResult.Failed -> FilledTonalButton(
            onClick = onCheck,
            modifier = Modifier.fillMaxSize(),
        ) {
            Text("Повторить проверку", maxLines = 1)
        }
        else -> FilledTonalButton(
            onClick = onCheck,
            modifier = Modifier.fillMaxSize(),
        ) {
            Text("Проверить обновления", maxLines = 1)
        }
    }
}
