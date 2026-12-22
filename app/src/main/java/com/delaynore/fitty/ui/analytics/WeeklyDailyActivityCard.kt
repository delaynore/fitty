package com.delaynore.fitty.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.DailyActivityDay
import com.delaynore.fitty.domain.WeeklyDailyActivity
import com.delaynore.fitty.domain.formatWeeklyBalanceDaysCount
import com.delaynore.fitty.domain.shortRuLabel
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun WeeklyDailyActivityCard(
    dailyActivity: WeeklyDailyActivity,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("weekly-balance-daily-activity-card"),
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
                text = "Активность по дням",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            val maxSets = dailyActivity.maxSets.coerceAtLeast(1)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                dailyActivity.days.forEach { day ->
                    DailyActivityBarColumn(
                        day = day,
                        maxSets = maxSets,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            HorizontalDivider(color = FittyTheme.colors.surfaceHairline)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DailyActivityCounter(
                    label = "Тренировочные дни",
                    value = formatWeeklyBalanceDaysCount(dailyActivity.trainingDaysCount),
                    tag = "weekly-balance-training-days",
                    modifier = Modifier.weight(1f),
                )
                DailyActivityCounter(
                    label = "Без тренировок",
                    value = formatWeeklyBalanceDaysCount(dailyActivity.restDaysCount),
                    tag = "weekly-balance-rest-days",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun DailyActivityBarColumn(
    day: DailyActivityDay,
    maxSets: Int,
    modifier: Modifier = Modifier,
) {
    val barAreaHeight = 72.dp
    Column(
        modifier = modifier.testTag("weekly-balance-day-${day.dayOfWeek.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier.height(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (!day.isFuture && day.loggedSets > 0) {
                Text(
                    text = day.loggedSets.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }

        Box(
            modifier = Modifier.height(barAreaHeight),
            contentAlignment = Alignment.BottomCenter,
        ) {
            when {
                day.isFuture -> Unit
                day.loggedSets > 0 -> {
                    val fraction = (day.loggedSets.toFloat() / maxSets.toFloat()).coerceIn(0.14f, 1f)
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(barAreaHeight * fraction)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(4.dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    )
                }
            }
        }

        Text(
            text = day.dayOfWeek.shortRuLabel(),
            style = MaterialTheme.typography.labelSmall,
            color = if (day.isFuture) FittyTheme.colors.textDisabled else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun DailyActivityCounter(
    label: String,
    value: String,
    tag: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = FittyTheme.colors.textDim,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
