package com.delaynore.fitty.ui.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.MuscleGroupWeeklyFrequency
import com.delaynore.fitty.domain.formatDirectLoadRecency
import com.delaynore.fitty.domain.formatWeeklyBalanceDaysCount
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun MuscleFrequencyBalanceCard(
    frequencies: List<MuscleGroupWeeklyFrequency>,
    isCurrentWeek: Boolean,
) {
    if (frequencies.isEmpty()) return

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("weekly-balance-muscle-frequency-card"),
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
                text = "Частота по группам мышц",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                frequencies.forEachIndexed { index, item ->
                    if (index > 0) {
                        HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                    }
                    MuscleFrequencyRow(
                        item = item,
                        isCurrentWeek = isCurrentWeek,
                    )
                }
            }
        }
    }
}

@Composable
private fun MuscleFrequencyRow(
    item: MuscleGroupWeeklyFrequency,
    isCurrentWeek: Boolean,
) {
    val zoneKey = item.zone.name.lowercase()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("weekly-balance-muscle-freq-$zoneKey"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = item.zone.displayName(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (item.totalDays > 0) formatWeeklyBalanceDaysCount(item.totalDays) else "0 дн. за неделю",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (item.totalDays > 0) MaterialTheme.colorScheme.onSurface else FittyTheme.colors.textDim,
            )
        }

        if (item.totalDays > 0) {
            Text(
                text = "Прямая: ${item.directDays} · Вспом.: ${item.assistingDays}",
                style = MaterialTheme.typography.bodySmall,
                color = FittyTheme.colors.textDim,
            )
        }

        val daysSince = item.daysSinceLastDirectLoad
        if (daysSince != null) {
            Text(
                text = formatDirectLoadRecency(daysSince = daysSince, isCurrentWeek = isCurrentWeek),
                modifier = Modifier.testTag("weekly-balance-muscle-recency-$zoneKey"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
