package com.delaynore.fitty.ui.programs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.FittySheetContent
import com.delaynore.fitty.ui.LoadLampKind
import com.delaynore.fitty.ui.LoadLamps
import com.delaynore.fitty.ui.theme.FittyTheme

internal val LightWeekRule.displayName: String
    get() = when (this) {
        LightWeekRule.EASIER_SETS -> "Легче подходы"
        LightWeekRule.FEWER_SETS -> "Меньше подходов (−1)"
        LightWeekRule.MANUAL -> "Вручную"
    }

internal val LightWeekRule.description: String
    get() = when (this) {
        LightWeekRule.EASIER_SETS -> "По умолчанию · снижает повторения, время или дистанцию в подходах"
        LightWeekRule.FEWER_SETS -> "Убирает 1 подход, сохраняя цели упражнений"
        LightWeekRule.MANUAL -> "Копирует цели тяжёлой недели без автопересчёта"
    }

@Composable
internal fun WeeksAndLoadCard(
    alternatingWeeks: Boolean,
    lightWeekRule: LightWeekRule,
    manualLightOverridesCount: Int,
    enabled: Boolean,
    onAlternatingWeeksChange: (Boolean) -> Unit,
    onOpenRuleSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Недели и нагрузка",
            style = MaterialTheme.typography.titleMedium,
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("weeks-and-load-card"),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoadLamps(
                            lamps = listOf(LoadLampKind.Heavy, LoadLampKind.PlannedLight),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = "Чередовать недели",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (alternatingWeeks) {
                                "Тяжёлая и лёгкая по проходам"
                            } else {
                                "Выкл. · один план на все недели"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = FittyTheme.colors.textDim,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Switch(
                        checked = alternatingWeeks,
                        onCheckedChange = onAlternatingWeeksChange,
                        enabled = enabled,
                        modifier = Modifier.testTag("alternating-weeks-switch"),
                    )
                }

                if (alternatingWeeks) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(enabled = enabled, onClick = onOpenRuleSheet)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("light-week-rule-row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.loadLight) {
                                FittyGlyph(FittyIcon.Readiness)
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Правило лёгкой недели",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = lightWeekRule.displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FittyTheme.colors.loadLight,
                                )
                                if (manualLightOverridesCount > 0) {
                                    Text(
                                        text = "· $manualLightOverridesCount вручную",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        CompositionLocalProvider(
                            LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant,
                        ) {
                            FittyGlyph(FittyIcon.ChevronRight)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LightWeekRuleSheet(
    selectedRule: LightWeekRule,
    onSelectRule: (LightWeekRule) -> Unit,
    onDismiss: () -> Unit,
) {
    FittyModalSheet(onDismissRequest = onDismiss) {
        FittySheetContent(
            title = "Правило лёгкой недели",
            modifier = Modifier.verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LightWeekRule.entries.forEach { rule ->
                    LightWeekRuleOptionCard(
                        rule = rule,
                        selected = rule == selectedRule,
                        onClick = { onSelectRule(rule) },
                    )
                }
            }
            Column(Modifier.padding(top = 4.dp)) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("light-week-rule-done"),
                ) {
                    Text("Готово")
                }
            }
        }
    }
}

@Composable
private fun LightWeekRuleOptionCard(
    rule: LightWeekRule,
    selected: Boolean,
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

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .testTag("light-week-rule-option-${rule.name}"),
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
            RuleRadioIndicator(selected = selected)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = rule.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Text(
                    text = rule.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RuleRadioIndicator(selected: Boolean) {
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
