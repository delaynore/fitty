package com.delaynore.fitty.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.ui.CompactText
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.LoadLamp
import com.delaynore.fitty.ui.LoadLampKind
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun HomeReadinessCheckInCard(
    answer: ReadinessAnswer,
    selectedMode: SessionLighteningMode?,
    busy: Boolean,
    onSelectRecovered: () -> Unit,
    onSelectFatigued: () -> Unit,
    onSelectMode: (SessionLighteningMode) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isOk = answer == ReadinessAnswer.RECOVERED
    val isTired = answer == ReadinessAnswer.FATIGUED
    val isEased = isTired && selectedMode != null

    val gradientColors = when {
        isEased -> listOf(FittyTheme.colors.readinessCardEasedStart, FittyTheme.colors.readinessCardEasedEnd)
        isOk -> listOf(FittyTheme.colors.readinessCardOkStart, FittyTheme.colors.readinessCardOkEnd)
        else -> listOf(FittyTheme.colors.readinessCardStart, FittyTheme.colors.readinessCardEnd)
    }
    val borderColor = when {
        isEased -> FittyTheme.colors.loadEase
        isOk -> FittyTheme.colors.readinessCardOkBorder
        else -> FittyTheme.colors.readinessCardBorder
    }
    val iconBg = if (isEased) {
        FittyTheme.colors.loadEase.copy(alpha = 0.20f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    }
    val iconTint = if (isEased) FittyTheme.colors.loadEase else MaterialTheme.colorScheme.primary
    val subtitle = when {
        isEased && selectedMode == SessionLighteningMode.FEWER_SETS ->
            "На сегодня: −1 подход в каждом упражнении"
        isEased && selectedMode == SessionLighteningMode.EASIER_SETS ->
            "На сегодня: легче подходы без изменения программы"
        isOk -> "Отлично — идём по обычному плану"
        else -> "Необязательно — можно сразу жать «Начать»"
    }

    Surface(
        color = Color.Transparent,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.5.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("home-readiness-card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(colors = gradientColors))
                .padding(horizontal = 13.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(iconBg),
                    contentAlignment = Alignment.Center,
                ) {
                    CompositionLocalProvider(LocalContentColor provides iconTint) {
                        FittyGlyph(FittyIcon.Readiness, size = 16.dp)
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = "Как самочувствие сегодня?",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isEased) {
                    LoadLamp(kind = LoadLampKind.Lightened)
                }
            }

            Spacer(Modifier.height(9.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReadinessChoiceButton(
                    label = "Бодро",
                    selected = isOk,
                    enabled = !busy,
                    containerColor = if (isOk) MaterialTheme.colorScheme.primary else FittyTheme.colors.readinessOkBg,
                    borderColor = if (isOk) MaterialTheme.colorScheme.primary else FittyTheme.colors.readinessOkBorder,
                    contentColor = if (isOk) MaterialTheme.colorScheme.onPrimary else FittyTheme.colors.readinessOkText,
                    testTag = "home-readiness-ok-button",
                    modifier = Modifier.weight(1f),
                    onClick = onSelectRecovered,
                )
                ReadinessChoiceButton(
                    label = "Устал · облегчить",
                    selected = isTired,
                    enabled = !busy,
                    containerColor = if (isTired) FittyTheme.colors.loadEase else FittyTheme.colors.readinessTiredBg,
                    borderColor = if (isTired) FittyTheme.colors.loadEase else FittyTheme.colors.readinessTiredBorder,
                    contentColor = if (isTired) FittyTheme.colors.onLoadEase else FittyTheme.colors.readinessTiredText,
                    testTag = "home-readiness-tired-button",
                    modifier = Modifier.weight(1f),
                    onClick = onSelectFatigued,
                )
            }

            if (isTired) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .testTag("home-readiness-inline-modes"),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    HorizontalDivider(color = FittyTheme.colors.loadEase.copy(alpha = 0.24f))
                    Spacer(Modifier.height(2.dp))
                    ReadinessModeOptionCard(
                        title = "Меньше подходов (−1)",
                        subtitle = "Рабочий вес тот же, короче объём",
                        selected = selectedMode == SessionLighteningMode.FEWER_SETS,
                        enabled = !busy,
                        testTag = "home-readiness-mode-fewer-sets",
                        onClick = { onSelectMode(SessionLighteningMode.FEWER_SETS) },
                    )
                    ReadinessModeOptionCard(
                        title = "Легче подходы",
                        subtitle = "−2 повтора / ~80% времени от плана сегодня",
                        selected = selectedMode == SessionLighteningMode.EASIER_SETS,
                        enabled = !busy,
                        testTag = "home-readiness-mode-easier-sets",
                        onClick = { onSelectMode(SessionLighteningMode.EASIER_SETS) },
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.extraSmall)
                            .clickable(enabled = !busy, role = Role.Button, onClick = onReset)
                            .padding(vertical = 6.dp)
                            .testTag("home-readiness-reset-button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Оставить обычный план",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadinessChoiceButton(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    containerColor: Color,
    borderColor: Color,
    contentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.small
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = shape,
        border = BorderStroke(1.5.dp, borderColor),
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .testTag(testTag),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            CompactText(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = contentColor,
            )
        }
    }
}

@Composable
private fun ReadinessModeOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.small
    val containerColor = if (selected) {
        FittyTheme.colors.loadEase.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.background.copy(alpha = 0.65f)
    }
    val borderColor = if (selected) {
        FittyTheme.colors.loadEase
    } else {
        FittyTheme.colors.readinessModeBorder
    }
    val subtitleColor = if (selected) {
        FittyTheme.colors.onLoadEaseContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = shape,
        border = BorderStroke(1.5.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
                )
            }
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(if (selected) FittyTheme.colors.loadEase else Color.Transparent)
                    .border(
                        width = 1.5.dp,
                        color = if (selected) FittyTheme.colors.loadEase else FittyTheme.colors.readinessRadioBorder,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.onLoadEase) {
                        FittyGlyph(FittyIcon.Check, size = 12.dp)
                    }
                }
            }
        }
    }
}
