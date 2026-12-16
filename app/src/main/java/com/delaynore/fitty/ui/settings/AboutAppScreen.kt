package com.delaynore.fitty.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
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
import com.delaynore.fitty.ui.FittyConfirmationSheet
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.ScreenColumn
import com.delaynore.fitty.ui.openWebLinkOrShowError
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun AboutAppScreen(
    updates: UpdateCoordinator,
    onBack: () -> Unit,
    onOpenReleaseHistory: () -> Unit,
    onOpenUpdateNotes: () -> Unit,
    onOpenLegalDocument: (LegalDocument) -> Unit,
    onOpenLicenses: () -> Unit,
    scrollState: ScrollState = rememberScrollState(),
) {
    val state by updates.uiState.collectAsStateWithLifecycle()
    AboutAppContent(
        installedApp = state.installedApp,
        check = state.updateCheck,
        install = state.updateInstall,
        onBack = onBack,
        onOpenReleaseHistory = onOpenReleaseHistory,
        onOpenUpdateNotes = onOpenUpdateNotes,
        onOpenLegalDocument = onOpenLegalDocument,
        onOpenLicenses = onOpenLicenses,
        onCheck = updates::checkForUpdate,
        onUpdate = updates::startUpdate,
        onConfirmDownload = updates::confirmDownload,
        onDismissWarning = updates::dismissWarning,
        onCancelDownload = updates::cancelDownload,
        onContinueInstallation = updates::continueInstallation,
        scrollState = scrollState,
    )
}

@Composable
internal fun AboutAppContent(
    installedApp: InstalledApp,
    check: UpdateCheckState,
    install: UpdateInstallState,
    onBack: () -> Unit,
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
) {
    val context = LocalContext.current
    val repository = "https://github.com/delaynore/fitty"

    ScreenColumn(scrollState = scrollState) {
        PageHeader("О приложении", onBack = onBack)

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

        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
        ) {
            AboutListRow(
                title = "История версий",
                onClick = onOpenReleaseHistory,
            )
        }

        SettingsSection("Документы") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
            ) {
                Column(Modifier.fillMaxWidth()) {
                    LegalDocument.entries.forEachIndexed { index, document ->
                        if (index > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        }
                        AboutListRow(
                            title = document.label,
                            onClick = { onOpenLegalDocument(document) },
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    AboutListRow(
                        title = "Лицензии",
                        onClick = onOpenLicenses,
                    )
                }
            }
        }

        SettingsSection("Проект и поддержка") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
            ) {
                Column(Modifier.fillMaxWidth()) {
                    AboutListRow(
                        title = "Разработчик · delaynore",
                        onClick = { context.openWebLinkOrShowError("https://github.com/delaynore") },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    AboutListRow(
                        title = "Исходный код",
                        onClick = { context.openWebLinkOrShowError(repository) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    AboutListRow(
                        title = "GitHub Issues",
                        onClick = { context.openWebLinkOrShowError("$repository/issues") },
                    )
                }
            }
        }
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
}

@Composable
internal fun AboutListRow(
    title: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            FittyGlyph(FittyIcon.ChevronRight)
        }
    }
}

@Composable
internal fun KineticBrandBadge(size: Dp = 48.dp) {
    Box(
        modifier = Modifier
            .size(size)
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
