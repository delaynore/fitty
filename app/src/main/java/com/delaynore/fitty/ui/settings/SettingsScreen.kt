package com.delaynore.fitty.ui.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.data.updates.UpdateCheckFailure
import com.delaynore.fitty.data.updates.UpdateCheckResult
import com.delaynore.fitty.data.updates.UpdateDownloadFailure
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.TimerSound
import com.delaynore.fitty.ui.FittyConfirmationSheet
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.OneRmFormulaSheet
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.RestTimerSettingsSheet
import com.delaynore.fitty.ui.ScreenColumn
import com.delaynore.fitty.ui.TimerSignalSheet
import com.delaynore.fitty.ui.displayName
import com.delaynore.fitty.ui.formatRestDuration
import com.delaynore.fitty.ui.formatTimerSignalSummary
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBrowseExercises: () -> Unit,
    scrollState: ScrollState = rememberScrollState(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsContent(
        state = state,
        scrollState = scrollState,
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
        onCheck = viewModel::checkForUpdate,
        onUpdate = { viewModel.startUpdate(hasUnsavedInput = false) },
        onConfirmDownload = viewModel::confirmDownload,
        onDismissWarning = viewModel::dismissWarning,
        onCancelDownload = viewModel::cancelDownload,
        onContinueInstallation = viewModel::continueInstallation,
    )
}

@Composable
internal fun SettingsContent(
    state: SettingsUiState,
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
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
    onConfirmDownload: () -> Unit,
    onDismissWarning: () -> Unit,
    onCancelDownload: () -> Unit,
    onContinueInstallation: () -> Unit,
    scrollState: ScrollState = rememberScrollState(),
) {
    val installedApp = state.installedApp
    val check = state.updateCheck
    val install = state.updateInstall
    var showRestTimerSheet by rememberSaveable { mutableStateOf(false) }
    var showOneRmFormulaSheet by rememberSaveable { mutableStateOf(false) }
    var showTimerSignalSheet by rememberSaveable { mutableStateOf(false) }

    ScreenColumn(scrollState = scrollState) {
        PageHeader("Настройки")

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

        SettingsSection("Приложение и обновления") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Fitty", style = MaterialTheme.typography.titleLarge)
                    Text("Версия ${installedApp.versionName} · сборка ${installedApp.versionCode}")
                    Button(onClick = onCheck, enabled = check != UpdateCheckState.Checking && install.canCheckForUpdates) {
                        Text("Проверить обновления")
                    }
                    Column(
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        when (check) {
                            UpdateCheckState.Idle -> Unit
                            UpdateCheckState.Checking -> {
                                Text("Проверяем обновления…")
                                LinearProgressIndicator(Modifier.fillMaxWidth())
                            }
                            is UpdateCheckState.Checked -> UpdateCheckResultContent(check.result)
                        }
                        UpdateInstallContent(install, onCancelDownload, onContinueInstallation)
                        if (check is UpdateCheckState.Checked && check.result is UpdateCheckResult.Available &&
                            install.canStartAnotherUpdate
                        ) {
                            Button(onClick = onUpdate) {
                                Text(if (install is UpdateInstallState.DownloadFailed) "Повторить загрузку" else "Обновить")
                            }
                        }
                    }
                }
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
            title = "Продолжить обновление?",
            confirmLabel = "Продолжить",
            dismissLabel = "Назад",
            onConfirm = onConfirmDownload,
            onDismiss = onDismissWarning,
        ) {
            Text("Сохранённые программы и записанные подходы останутся. Несохранённый ввод может пропасть.")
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
            style = FittyTheme.typography.metric,
            color = MaterialTheme.colorScheme.onSurface,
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
        "По умолчанию · ${OneRmFormula.entries.size}"
    } else {
        "Выбрана · из ${OneRmFormula.entries.size}"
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
private fun UpdateCheckResultContent(result: UpdateCheckResult) {
    when (result) {
        is UpdateCheckResult.Available -> {
            Text("Доступно обновление", style = MaterialTheme.typography.titleMedium)
            Text("Версия ${result.update.versionName} · сборка ${result.update.versionCode}")
        }
        UpdateCheckResult.UpToDate -> Text("Текущая сборка актуальна.")
        UpdateCheckResult.NoStableRelease -> Text("Стабильных релизов пока нет.")
        is UpdateCheckResult.Failed -> Text(
            text = when (result.reason) {
                UpdateCheckFailure.Network -> "Не удалось подключиться. Проверь интернет и попробуй ещё раз."
                UpdateCheckFailure.GitHub -> "Не удалось проверить обновления на GitHub. Попробуй ещё раз."
                UpdateCheckFailure.MissingApk -> "В стабильном релизе нет подходящего APK для Fitty. Попробуй ещё раз позже."
            },
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun UpdateInstallContent(
    state: UpdateInstallState,
    onCancelDownload: () -> Unit,
    onContinueInstallation: () -> Unit,
) {
    val error = MaterialTheme.colorScheme.error
    when (state) {
        is UpdateInstallState.Downloading -> {
            Text("Скачиваем обновление…")
            val percent = state.percent
            if (percent == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
            }
            TextButton(onClick = onCancelDownload) { Text("Отменить") }
        }
        is UpdateInstallState.PermissionDenied -> {
            Text("Чтобы продолжить, разреши Android устанавливать обновления из Fitty.")
            Button(onClick = onContinueInstallation) { Text("Разрешить установку") }
        }
        is UpdateInstallState.DownloadFailed -> Text(
            text = when (state.reason) {
                UpdateDownloadFailure.Network -> "Не удалось скачать обновление. Проверь интернет и попробуй ещё раз."
                UpdateDownloadFailure.Delivery -> "Не удалось получить APK целиком с GitHub. Попробуй ещё раз позже."
                UpdateDownloadFailure.LocalWrite -> "Не удалось сохранить APK. Освободи место на устройстве и попробуй ещё раз."
                UpdateDownloadFailure.InvalidApk -> "Скачанный APK повреждён или не соответствует релизу Fitty."
            },
            color = error,
        )
        UpdateInstallState.WorkoutCheckFailed -> Text("Не удалось проверить, есть ли незавершённая тренировка.", color = error)
        UpdateInstallState.InstallerUnavailable -> Text("Не удалось открыть установщик Android.", color = error)
        UpdateInstallState.InstallCancelled -> Text("Установка отменена.")
        UpdateInstallState.InstallFailed -> Text("Android не смог установить обновление.", color = error)
        else -> Unit
    }
}
