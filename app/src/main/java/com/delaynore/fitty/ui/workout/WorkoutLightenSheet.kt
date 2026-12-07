package com.delaynore.fitty.ui.workout

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.LightWeekHint
import com.delaynore.fitty.domain.LightenedSessionTarget
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.formatRecommendation
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.FullWrapText
import com.delaynore.fitty.ui.LoadLamp
import com.delaynore.fitty.ui.LoadLampKind
import com.delaynore.fitty.ui.theme.FittyTheme

internal fun formatLightenedPlanChipText(
    target: LightenedSessionTarget,
    isEased: Boolean,
): String? {
    val base = formatRecommendation(target.sets, target.goal)
    if (!isEased) return base
    val hintSuffix = when (target.hint) {
        LightWeekHint.LOWER_WEIGHT_BY_FEEL -> "легче вес"
        LightWeekHint.EASIER_BY_FEEL -> "по ощущениям"
        null -> null
    }
    return when {
        base != null && hintSuffix != null -> "$base · $hintSuffix"
        base != null -> base
        hintSuffix != null -> "Легче $hintSuffix"
        else -> null
    }
}

internal fun SessionLighteningMode.headerButtonLabel(): String = when (this) {
    SessionLighteningMode.FEWER_SETS -> "−1 подход"
    SessionLighteningMode.EASIER_SETS -> "Легче"
}

internal fun SessionLighteningMode.workoutHintNote(): String = when (this) {
    SessionLighteningMode.FEWER_SETS ->
        "Облегчение: −1 подход. При желании вес можно слегка снизить по ощущениям."
    SessionLighteningMode.EASIER_SETS ->
        "Облегчение: цель снижена только на сегодня, программа и подсказки не изменятся."
}

@Composable
internal fun WorkoutLightenSheet(
    activeMode: SessionLighteningMode?,
    saving: Boolean,
    error: String?,
    onSelectMode: (SessionLighteningMode?) -> Unit,
    onDismiss: () -> Unit,
) {
    FittyModalSheet(
        onDismissRequest = onDismiss,
        dismissible = !saving,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 20.dp)
                .testTag("workout-lighten-sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FullWrapText(
                    text = "Облегчить тренировку сегодня",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                )
                LoadLamp(
                    kind = LoadLampKind.Lightened,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
            FullWrapText(
                text = "Затронет оставшиеся упражнения и незаписанные подходы. Программа и будущие подсказки не изменятся.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LightenModeOptionCard(
                    title = "Меньше подходов (−1)",
                    subtitle = "Рабочий вес остаётся, короче объём",
                    selected = activeMode == SessionLighteningMode.FEWER_SETS,
                    enabled = !saving,
                    onClick = { onSelectMode(SessionLighteningMode.FEWER_SETS) },
                    modifier = Modifier.testTag("workout-lighten-option-fewer-sets"),
                )
                LightenModeOptionCard(
                    title = "Легче подходы",
                    subtitle = "−2 повтора / ~80% времени от цели сегодня",
                    selected = activeMode == SessionLighteningMode.EASIER_SETS,
                    enabled = !saving,
                    onClick = { onSelectMode(SessionLighteningMode.EASIER_SETS) },
                    modifier = Modifier.testTag("workout-lighten-option-easier-sets"),
                )
            }
            error?.let {
                FullWrapText(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (activeMode != null) {
                OutlinedButton(
                    onClick = { onSelectMode(null) },
                    enabled = !saving,
                    border = BorderStroke(1.dp, FittyTheme.colors.loadEaseBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("workout-lighten-reset"),
                ) {
                    Text("Вернуть обычный план")
                }
            }
            Button(
                onClick = onDismiss,
                enabled = !saving,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("workout-lighten-done"),
            ) {
                Text("Готово")
            }
        }
    }
}

@Composable
private fun LightenModeOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (selected) {
        FittyTheme.colors.loadEaseContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderColor = if (selected) {
        FittyTheme.colors.loadEase
    } else {
        FittyTheme.colors.loadEaseBorder
    }
    val borderWidth = if (selected) 1.5.dp else 1.dp

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        shape = MaterialTheme.shapes.small,
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) {
                        FittyTheme.colors.onLoadEaseContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            LightenRadioIndicator(selected = selected)
        }
    }
}

@Composable
private fun LightenRadioIndicator(selected: Boolean) {
    val fillColor = if (selected) FittyTheme.colors.loadEase else MaterialTheme.colorScheme.surface
    val strokeColor = if (selected) FittyTheme.colors.loadEase else FittyTheme.colors.loadEaseBorder
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(fillColor)
            .border(1.5.dp, strokeColor, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.background) {
                FittyGlyph(FittyIcon.Check, size = 12.dp)
            }
        }
    }
}
