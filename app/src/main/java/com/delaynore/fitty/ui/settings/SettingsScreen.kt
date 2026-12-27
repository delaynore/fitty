package com.delaynore.fitty.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.data.updates.UpdateCheckResult
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.TonnageDisplayMode
import com.delaynore.fitty.domain.TimerSound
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
    onOpenBodyMeasurements: () -> Unit = {},
    onOpenData: () -> Unit,
    onOpenAbout: () -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    bottomContentPadding: Dp = 0.dp,
    demoModeEnabled: Boolean = false,
    onOpenDeveloperMenu: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsContent(
        state = state,
        onSelectTonnageDisplayMode = viewModel::setTonnageDisplayMode,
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
        onToggleCelebrateAchievements = viewModel::setCelebrateAchievementsEnabled,
        onBrowseExercises = onBrowseExercises,
        onOpenBodyMeasurements = onOpenBodyMeasurements,
        onOpenData = onOpenData,
        onOpenAbout = onOpenAbout,
        demoModeEnabled = demoModeEnabled,
        onOpenDeveloperMenu = onOpenDeveloperMenu,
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
    onToggleCelebrateAchievements: (Boolean) -> Unit = {},
    onBrowseExercises: () -> Unit,
    onOpenData: () -> Unit,
    onOpenAbout: () -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    bottomContentPadding: Dp = 0.dp,
    demoModeEnabled: Boolean = false,
    onOpenDeveloperMenu: () -> Unit = {},
    onOpenBodyMeasurements: () -> Unit = {},
    onSelectTonnageDisplayMode: (TonnageDisplayMode) -> Unit = {},
) {
    val installedApp = state.installedApp
    val availableUpdate = ((state.updateCheck as? UpdateCheckState.Checked)?.result as? UpdateCheckResult.Available)?.update
    var showRestTimerSheet by rememberSaveable { mutableStateOf(false) }
    var showOneRmFormulaSheet by rememberSaveable { mutableStateOf(false) }
    var showTimerSignalSheet by rememberSaveable { mutableStateOf(false) }

    ScreenColumn(scrollState = scrollState, bottomContentPadding = bottomContentPadding) {
        PageHeader("Настройки")

        if (demoModeEnabled) {
            Surface(
                onClick = onOpenDeveloperMenu,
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
            TonnageModeSetting(state.tonnageDisplayMode, onSelectTonnageDisplayMode)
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
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    SettingsToggleRow(
                        icon = FittyIcon.Trophy,
                        title = "Праздновать достижения",
                        checked = state.celebrateAchievementsEnabled,
                        onCheckedChange = onToggleCelebrateAchievements,
                    )
                }
            }
        }

        SettingsSection("Профиль") {
            Surface(
                onClick = onOpenBodyMeasurements,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings-body-measurements-card"),
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SettingsIconTile(FittyIcon.Scale)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text("Замеры тела", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Масса, обхваты и история измерений",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FittyGlyph(FittyIcon.ChevronRight)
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

        SettingsSection("Данные") {
            Surface(
                onClick = onOpenData,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings-data-card"),
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SettingsIconTile(FittyIcon.Plan)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text("Данные", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Экспорт в JSON и сброс данных",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FittyGlyph(FittyIcon.ChevronRight)
                }
            }
        }

        SettingsSection("О приложении") {
            Surface(
                onClick = onOpenAbout,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings-about-card"),
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    KineticBrandBadge(size = 40.dp)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text("О приложении", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (availableUpdate != null) {
                                "Доступно обновление v${availableUpdate.versionName}"
                            } else {
                                "Версия ${installedApp.versionName} · сборка ${installedApp.versionCode}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (availableUpdate != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    FittyGlyph(FittyIcon.ChevronRight)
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TonnageModeSetting(
    selectedMode: TonnageDisplayMode,
    onSelectMode: (TonnageDisplayMode) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Text("Отображение тоннажа", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TonnageDisplayMode.entries.forEach { mode ->
                FilterChip(
                    selected = selectedMode == mode,
                    onClick = { onSelectMode(mode) },
                    label = {
                        Text(when (mode) {
                            TonnageDisplayMode.EXTERNAL -> "Внешний"
                            TonnageDisplayMode.ESTIMATED -> "Расчётный"
                            TonnageDisplayMode.BOTH -> "Оба"
                        })
                    },
                    modifier = Modifier.testTag("settings-tonnage-mode-${mode.name.lowercase()}"),
                )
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
    iconTint: Color = MaterialTheme.colorScheme.primary,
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
                CompositionLocalProvider(LocalContentColor provides iconTint) {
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
internal fun SettingsSection(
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
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsIconTile(icon = icon, muted = !checked)
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = null,
            interactionSource = interactionSource,
        )
    }
}
