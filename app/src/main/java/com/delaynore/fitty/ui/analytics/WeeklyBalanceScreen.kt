package com.delaynore.fitty.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.domain.BodyZone
import com.delaynore.fitty.domain.BodyZoneShare
import com.delaynore.fitty.domain.PressPullBalance
import com.delaynore.fitty.domain.WeeklyBalanceSummary
import com.delaynore.fitty.domain.formatWeeklyBalanceSetsCount
import com.delaynore.fitty.domain.formatWeeklyRangeLabel
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun AnalyticsWeeklyBalanceCard(
    balance: WeeklyBalanceSummary,
    onOpenWeeklyBalance: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("analytics-balance-card")
            .clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClick = onOpenWeeklyBalance),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Баланс",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                    FittyGlyph(FittyIcon.ChevronRight, size = 18.dp)
                }
            }

            when {
                balance.isDistanceOnly -> {
                    Text(
                        text = "Данных для мышечного баланса нет",
                        style = MaterialTheme.typography.bodySmall,
                        color = FittyTheme.colors.textDim,
                    )
                }
                balance.totalZoneSets > 0 -> {
                    ZoneProportionBar(zoneShares = balance.zoneShares)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        balance.zoneShares.forEach { share ->
                            Text(
                                text = "${share.zone.label} ${share.percent ?: 0}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    if (balance.pressPull.hasData) {
                        Text(
                            text = "Жимы ${balance.pressPull.pressPercent}% · Тяги ${balance.pressPull.pullPercent}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = FittyTheme.colors.textDim,
                        )
                    }
                }
                balance.unmarkedPrimarySets > 0 -> {
                    Text(
                        text = "Без основной группы · ${formatWeeklyBalanceSetsCount(balance.unmarkedPrimarySets)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = FittyTheme.colors.textDim,
                    )
                    if (balance.pressPull.hasData) {
                        Text(
                            text = "Жимы ${balance.pressPull.pressPercent}% · Тяги ${balance.pressPull.pullPercent}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = FittyTheme.colors.textDim,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun WeeklyBalanceScreen(
    viewModel: AnalyticsViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    WeeklyBalanceContent(
        state = state,
        onBack = onBack,
        onPreviousWeek = viewModel::selectPreviousWeek,
        onNextWeek = viewModel::selectNextWeek,
    )
}

@Composable
internal fun WeeklyBalanceContent(
    state: AnalyticsUiState,
    onBack: () -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
) {
    val balance = state.weeklyBalance

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("weekly-balance-screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        WeeklyBalanceHeader(
            rangeLabel = formatWeeklyRangeLabel(state.selectedWeekStart),
            canGoNextWeek = state.canGoNextWeek,
            onBack = onBack,
            onPreviousWeek = onPreviousWeek,
            onNextWeek = onNextWeek,
        )

        Text(
            text = "Баланс",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )

        if (!state.isLoading && (balance == null || balance.isEmpty)) {
            WeeklyBalanceMessageCard(
                message = "За неделю пока нет тренировок",
                tag = "weekly-balance-empty",
            )
        } else if (balance != null && balance.isDistanceOnly) {
            WeeklyBalanceMessageCard(
                message = "За эту неделю записаны только тренировки на дистанцию — данных для мышечного баланса нет.",
                tag = "weekly-balance-distance-only",
            )
            WeeklyDailyActivityCard(dailyActivity = balance.dailyActivity)
        } else if (balance != null) {
            BodyZonesBalanceCard(balance = balance)
            PressPullBalanceCard(pressPull = balance.pressPull)
            WeeklyDailyActivityCard(dailyActivity = balance.dailyActivity)
            MuscleFrequencyBalanceCard(
                frequencies = balance.muscleFrequencies,
                isCurrentWeek = balance.isCurrentWeek,
            )
        }
    }
}

@Composable
private fun WeeklyBalanceHeader(
    rangeLabel: String,
    canGoNextWeek: Boolean,
    onBack: () -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            modifier = Modifier
                .size(48.dp)
                .testTag("weekly-balance-back")
                .clip(CircleShape)
                .clickable(onClick = onBack)
                .semantics {
                    role = Role.Button
                    contentDescription = "Назад"
                },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Box(contentAlignment = Alignment.Center) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    FittyGlyph(FittyIcon.Back, size = 20.dp)
                }
            }
        }

        Surface(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("weekly-balance-week-bar"),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BalanceHeaderChevronButton(
                    tag = "weekly-balance-week-prev",
                    contentDescription = "Предыдущая неделя",
                    enabled = true,
                    mirror = true,
                    onClick = onPreviousWeek,
                )
                Text(
                    text = rangeLabel,
                    modifier = Modifier.testTag("weekly-balance-week-label"),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                BalanceHeaderChevronButton(
                    tag = "weekly-balance-week-next",
                    contentDescription = "Следующая неделя",
                    enabled = canGoNextWeek,
                    mirror = false,
                    onClick = onNextWeek,
                )
            }
        }
    }
}

@Composable
private fun BalanceHeaderChevronButton(
    tag: String,
    contentDescription: String,
    enabled: Boolean,
    mirror: Boolean,
    onClick: () -> Unit,
) {
    val tint = if (enabled) MaterialTheme.colorScheme.onSurface else FittyTheme.colors.textDisabled
    Box(
        modifier = Modifier
            .size(40.dp)
            .testTag(tag)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides tint) {
            FittyGlyph(
                icon = FittyIcon.ChevronRight,
                size = 18.dp,
                modifier = if (mirror) Modifier.graphicsLayer { scaleX = -1f } else Modifier,
            )
        }
    }
}

@Composable
private fun WeeklyBalanceMessageCard(
    message: String,
    tag: String,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun BodyZonesBalanceCard(balance: WeeklyBalanceSummary) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("weekly-balance-zones-card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Верх, низ и кор",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (balance.totalZoneSets > 0) {
                ZoneProportionBar(zoneShares = balance.zoneShares)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    balance.zoneShares.forEach { share ->
                        BalanceMetricRow(
                            label = share.zone.label,
                            dotColor = bodyZoneColor(share.zone),
                            setsText = formatWeeklyBalanceSetsCount(share.sets),
                            percentText = share.percent?.let { "$it%" },
                            tag = "weekly-balance-zone-${share.zone.name.lowercase()}",
                        )
                    }
                }
            }

            if (balance.unmarkedPrimarySets > 0) {
                if (balance.totalZoneSets > 0) {
                    HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                }
                Text(
                    text = "Без основной группы · ${formatWeeklyBalanceSetsCount(balance.unmarkedPrimarySets)}",
                    modifier = Modifier.testTag("weekly-balance-unmarked-row"),
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.textDim,
                )
            }
        }
    }
}

@Composable
private fun PressPullBalanceCard(pressPull: PressPullBalance) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("weekly-balance-press-pull-card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Жимы и тяги",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (pressPull.hasData) {
                SegmentedNeutralBar(
                    segments = listOf(
                        pressPull.pressSets to MaterialTheme.colorScheme.primary,
                        pressPull.pullSets to FittyTheme.colors.loadLight,
                    ),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BalanceMetricRow(
                        label = "Жимы",
                        dotColor = MaterialTheme.colorScheme.primary,
                        setsText = formatWeeklyBalanceSetsCount(pressPull.pressSets),
                        percentText = pressPull.pressPercent?.let { "$it%" },
                        tag = "weekly-balance-press-row",
                    )
                    BalanceMetricRow(
                        label = "Тяги",
                        dotColor = FittyTheme.colors.loadLight,
                        setsText = formatWeeklyBalanceSetsCount(pressPull.pullSets),
                        percentText = pressPull.pullPercent?.let { "$it%" },
                        tag = "weekly-balance-pull-row",
                    )
                }
            } else {
                Text(
                    text = "За неделю нет подходов с основным движением жима или тяги",
                    modifier = Modifier.testTag("weekly-balance-press-pull-empty"),
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.textDim,
                )
            }
        }
    }
}

@Composable
private fun ZoneProportionBar(zoneShares: List<BodyZoneShare>) {
    SegmentedNeutralBar(
        segments = zoneShares.map { share -> share.sets to bodyZoneColor(share.zone) },
    )
}

@Composable
private fun SegmentedNeutralBar(
    segments: List<Pair<Int, Color>>,
) {
    val nonZero = segments.filter { it.first > 0 }
    if (nonZero.isEmpty()) return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        nonZero.forEach { (count, color) ->
            Box(
                modifier = Modifier
                    .weight(count.toFloat())
                    .fillMaxHeight()
                    .background(color),
            )
        }
    }
}

@Composable
private fun BalanceMetricRow(
    label: String,
    dotColor: Color,
    setsText: String,
    percentText: String?,
    tag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = setsText,
                style = MaterialTheme.typography.bodySmall,
                color = FittyTheme.colors.textDim,
            )
            if (percentText != null) {
                Text(
                    text = percentText,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun bodyZoneColor(zone: BodyZone): Color = when (zone) {
    BodyZone.UPPER -> MaterialTheme.colorScheme.primary
    BodyZone.LOWER -> FittyTheme.colors.loadLight
    BodyZone.CORE -> FittyTheme.colors.loadEase
}
