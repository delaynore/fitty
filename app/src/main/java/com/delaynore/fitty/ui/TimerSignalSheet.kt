package com.delaynore.fitty.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.SystemSoundMode
import com.delaynore.fitty.domain.TimerSound
import com.delaynore.fitty.ui.theme.FittyTheme

internal val TimerSound.displayName: String
    get() = when (this) {
        TimerSound.SOFT_CHIME -> "Мягкий звон"
        TimerSound.DOUBLE_BEEP -> "Двойной сигнал"
        TimerSound.GONG -> "Гонг"
        TimerSound.CLICK -> "Щелчок"
        TimerSound.BRIGHT_CHORD -> "Бодрый аккорд"
        TimerSound.NONE -> "Без звука"
    }

internal val TimerSound.hint: String
    get() = when (this) {
        TimerSound.SOFT_CHIME -> "Спокойный колокольчик, не режет слух"
        TimerSound.DOUBLE_BEEP -> "Чёткий двойной тон, слышно в зале"
        TimerSound.GONG -> "Глубокий резонирующий удар"
        TimerSound.CLICK -> "Короткий сухой клик"
        TimerSound.BRIGHT_CHORD -> "Короткий восходящий аккорд"
        TimerSound.NONE -> "Только вибрация или полная тишина"
    }

internal fun formatTimerSignalSummary(
    sound: TimerSound,
    vibrationEnabled: Boolean,
): String = when {
    sound != TimerSound.NONE && vibrationEnabled -> "${sound.displayName} · вибро"
    sound != TimerSound.NONE -> sound.displayName
    vibrationEnabled -> "Только вибрация"
    else -> "Без сигнала"
}

@Composable
internal fun TimerSignalSheet(
    selectedSound: TimerSound,
    vibrationEnabled: Boolean,
    previewingSound: TimerSound?,
    systemSoundMode: SystemSoundMode,
    onSelectSound: (TimerSound) -> Unit,
    onVibrationEnabledChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "Готово",
) {
    FittyModalSheet(onDismissRequest = onDismiss) {
        FittySheetContent(
            title = "Сигнал таймеров",
            modifier = Modifier.verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = "Общий сигнал для таймера отдыха и упражнений на время.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SystemSoundModeHint(systemSoundMode)

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = vibrationEnabled,
                        role = Role.Switch,
                        onValueChange = onVibrationEnabledChange,
                    ),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Вибрация",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (vibrationEnabled) {
                                "Короткий виброотклик в 0:00"
                            } else {
                                "Отключена для обоих таймеров"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = vibrationEnabled,
                        onCheckedChange = null,
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TimerSound.entries.forEach { sound ->
                    TimerSoundOptionCard(
                        sound = sound,
                        selected = sound == selectedSound,
                        playing = sound != TimerSound.NONE && sound == previewingSound,
                        onClick = { onSelectSound(sound) },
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
                    Text(dismissLabel)
                }
            }
        }
    }
}

@Composable
private fun SystemSoundModeHint(mode: SystemSoundMode) {
    val text = when (mode) {
        SystemSoundMode.NORMAL -> return
        SystemSoundMode.VIBRATE ->
            "Телефон в режиме вибрации: предпрослушка играет сразу, но на тренировке звук не сработает."
        SystemSoundMode.SILENT_OR_DND ->
            "Включён беззвучный режим или «Не беспокоить»: на тренировке таймеры будут без звука и вибрации."
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TimerSoundOptionCard(
    sound: TimerSound,
    selected: Boolean,
    playing: Boolean,
    onClick: () -> Unit,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val border = if (selected) {
        BorderStroke(1.dp, FittyTheme.colors.primaryBorder)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    val title = if (sound == TimerSound.SOFT_CHIME) {
        "${sound.displayName} · по умолчанию"
    } else {
        sound.displayName
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = border,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TimerSoundRadioIndicator(selected = selected)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Text(
                    text = sound.hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (playing) {
                PlayingIndicator()
            }
        }
    }
}

@Composable
private fun TimerSoundRadioIndicator(selected: Boolean) {
    val modifier = if (selected) {
        Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
    } else {
        Modifier
            .size(20.dp)
            .clip(CircleShape)
            .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onPrimary) {
                Box(Modifier.size(14.dp), contentAlignment = Alignment.Center) {
                    FittyGlyph(FittyIcon.Check)
                }
            }
        }
    }
}

@Composable
private fun PlayingIndicator() {
    val transition = rememberInfiniteTransition(label = "timer-signal-equalizer")
    val bar1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(260), RepeatMode.Reverse),
        label = "bar1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(320), RepeatMode.Reverse),
        label = "bar2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(220), RepeatMode.Reverse),
        label = "bar3",
    )
    val primary = MaterialTheme.colorScheme.primary

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.height(14.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            listOf(bar1, bar2, bar3).forEach { fraction ->
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height((14f * fraction).dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(primary),
                )
            }
        }
        Text(
            text = "Играет",
            style = MaterialTheme.typography.labelMedium,
            color = primary,
        )
    }
}
