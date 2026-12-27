package com.delaynore.fitty.ui.analytics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.domain.AchievementFeedItem
import com.delaynore.fitty.domain.AchievementNavigationTarget
import com.delaynore.fitty.domain.AchievementsOverview
import com.delaynore.fitty.domain.CurrentExerciseRecordItem
import com.delaynore.fitty.domain.CurrentPeriodRecordItem
import com.delaynore.fitty.domain.MilestoneMetricProgress
import com.delaynore.fitty.domain.WeeklyStreakCategorySummary
import com.delaynore.fitty.domain.formatAchievementDate
import com.delaynore.fitty.domain.formatAchievementWeekRange
import com.delaynore.fitty.domain.formatMilestoneCurrentValue
import com.delaynore.fitty.domain.formatMilestoneValue
import com.delaynore.fitty.domain.milestoneLabel
import com.delaynore.fitty.domain.streakCategoryLabel
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.ZoneId

private const val NEAREST_MILESTONES_COLLAPSED_LIMIT = 3
private const val CURRENT_RECORDS_PREVIEW_LIMIT = 6

@Composable
internal fun AchievementsScreen(
    viewModel: AchievementsViewModel,
    onBack: () -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onOpenExercise: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AchievementsContent(
        state = state,
        onBack = onBack,
        onOpenWorkout = onOpenWorkout,
        onOpenExercise = onOpenExercise,
    )
}

@Composable
internal fun AchievementsContent(
    state: AchievementsUiState,
    onBack: () -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onOpenExercise: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("achievements-screen"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
        ) {
            PageHeader(
                title = "Рекорды и достижения",
                onBack = onBack,
            )
        }

        if (state.isLoading || state.overview == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Column
        }

        val overview = state.overview
        var showAllMilestones by rememberSaveable { mutableStateOf(false) }
        var showAllExerciseRecords by rememberSaveable { mutableStateOf(false) }

        val visibleMilestones = if (showAllMilestones) {
            overview.milestones.progress
        } else {
            overview.nearestMilestones.take(NEAREST_MILESTONES_COLLAPSED_LIMIT)
        }
        val achievedMilestones = overview.milestones.progress
            .flatMap { progress -> progress.achieved.map { progress.metric to it } }
            .sortedByDescending { it.second.finishedAtMillis }

        val visibleExerciseRecords = if (showAllExerciseRecords) {
            overview.currentExerciseRecords
        } else {
            overview.currentExerciseRecords.take(CURRENT_RECORDS_PREVIEW_LIMIT)
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("achievements-list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Weekly streaks (1, 2, 3 distinct training days/week)
            item(key = "section-streaks") {
                StreaksSection(categories = overview.streaks.categories)
            }

            // 2. Current max records with dates (exercises, workouts, weeks)
            item(key = "section-current-records") {
                CurrentRecordsSection(
                    exerciseRecords = visibleExerciseRecords,
                    totalExerciseRecords = overview.currentExerciseRecords.size,
                    showAllExerciseRecords = showAllExerciseRecords,
                    onToggleShowAllExerciseRecords = { showAllExerciseRecords = !showAllExerciseRecords },
                    workoutRecords = overview.currentWorkoutRecords,
                    weekRecords = overview.currentWeekRecords,
                    zoneId = state.zoneId,
                    onOpenWorkout = onOpenWorkout,
                    onOpenExercise = onOpenExercise,
                )
            }

            // 3. Cumulative milestones (nearest + achieved + expand)
            item(key = "section-milestones") {
                MilestonesSection(
                    visibleMilestones = visibleMilestones,
                    totalMilestonesCount = overview.milestones.progress.size,
                    expanded = showAllMilestones,
                    onToggleExpanded = { showAllMilestones = !showAllMilestones },
                    achievedMilestones = achievedMilestones,
                    zoneId = state.zoneId,
                )
            }

            // 4. Chronological feed header
            item(key = "section-feed-header") {
                Text(
                    text = "Лента достижений",
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .testTag("achievements-feed-header"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            if (overview.feed.isEmpty()) {
                item(key = "section-feed-empty") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Первые рекорды появятся после следующей завершённой тренировки.",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = FittyTheme.colors.textDim,
                        )
                    }
                }
            } else {
                items(
                    items = overview.feed,
                    key = { it.id },
                ) { item ->
                    AchievementFeedRow(
                        item = item,
                        zoneId = state.zoneId,
                        onClick = {
                            when (val target = item.navigationTarget) {
                                is AchievementNavigationTarget.Exercise -> onOpenExercise(target.catalogExerciseId)
                                is AchievementNavigationTarget.Workout -> onOpenWorkout(target.workoutId)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun StreaksSection(categories: List<WeeklyStreakCategorySummary>) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("achievements-streaks-section"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, FittyTheme.colors.prGoldBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            FittyTheme.colors.prGoldContainer,
                            MaterialTheme.colorScheme.surface,
                        ),
                    ),
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.prGold) {
                    FittyGlyph(FittyIcon.Trophy, size = 18.dp)
                }
                Text(
                    text = "Серии недель",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            categories.forEachIndexed { index, summary ->
                if (index > 0) {
                    HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                }
                StreakCategoryRow(summary = summary)
            }
        }
    }
}

@Composable
private fun StreakCategoryRow(summary: WeeklyStreakCategorySummary) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("achievements-streak-${summary.category.requiredDaysPerWeek}"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = streakCategoryLabel(summary.category),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Текущая: ${summary.currentLengthWeeks} нед.",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (summary.currentLengthWeeks > 0) FittyTheme.colors.prGold else FittyTheme.colors.textDim,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val bestText = if (summary.bestLengthWeeks > 0 && summary.bestStartWeek != null && summary.bestEndWeek != null) {
                "Рекорд: ${summary.bestLengthWeeks} нед. (${formatAchievementWeekRange(summary.bestStartWeek, summary.bestEndWeek)})"
            } else {
                "Рекорд: 0 нед."
            }
            Text(
                text = bestText,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall,
                color = FittyTheme.colors.textDim,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val remainingText = if (summary.remainingDaysInCurrentWeek == 0) {
            "Эта неделя выполнена"
        } else {
            "Осталось на этой неделе: ${summary.remainingDaysInCurrentWeek} дн."
        }
        Text(
            text = remainingText,
            style = MaterialTheme.typography.labelSmall,
            color = if (summary.remainingDaysInCurrentWeek == 0) {
                MaterialTheme.colorScheme.primary
            } else {
                FittyTheme.colors.prOnGoldContainer
            },
        )
    }
}

@Composable
private fun CurrentRecordsSection(
    exerciseRecords: List<CurrentExerciseRecordItem>,
    totalExerciseRecords: Int,
    showAllExerciseRecords: Boolean,
    onToggleShowAllExerciseRecords: () -> Unit,
    workoutRecords: List<CurrentPeriodRecordItem>,
    weekRecords: List<CurrentPeriodRecordItem>,
    zoneId: ZoneId,
    onOpenWorkout: (Long) -> Unit,
    onOpenExercise: (String) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("achievements-records-section"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Актуальные максимумы",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (exerciseRecords.isNotEmpty()) {
                Text(
                    text = "По упражнениям",
                    style = MaterialTheme.typography.labelMedium,
                    color = FittyTheme.colors.textDim,
                )
                exerciseRecords.forEachIndexed { idx, record ->
                    if (idx > 0) HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                    RecordRow(
                        title = record.exerciseName,
                        reason = record.reason,
                        subtitle = "${record.metricLabel} · ${formatAchievementDate(record.finishedAtMillis, zoneId)}",
                        value = record.valueText,
                        onClick = {
                            if (record.catalogExerciseId != null) {
                                onOpenExercise(record.catalogExerciseId)
                            } else {
                                onOpenWorkout(record.sessionId)
                            }
                        },
                    )
                }
                if (totalExerciseRecords > CURRENT_RECORDS_PREVIEW_LIMIT) {
                    TextButton(
                        onClick = onToggleShowAllExerciseRecords,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .testTag("achievements-records-expand"),
                    ) {
                        Text(
                            text = if (showAllExerciseRecords) "Скрыть" else "Показать все ($totalExerciseRecords)",
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (workoutRecords.isNotEmpty()) {
                HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                Text(
                    text = "За тренировку",
                    style = MaterialTheme.typography.labelMedium,
                    color = FittyTheme.colors.textDim,
                )
                workoutRecords.forEachIndexed { idx, record ->
                    if (idx > 0) HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                    RecordRow(
                        title = record.metricLabel,
                        subtitle = formatAchievementDate(record.finishedAtMillis, zoneId),
                        value = record.valueText,
                        onClick = { onOpenWorkout(record.sessionId) },
                    )
                }
            }

            if (weekRecords.isNotEmpty()) {
                HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                Text(
                    text = "За календарную неделю",
                    style = MaterialTheme.typography.labelMedium,
                    color = FittyTheme.colors.textDim,
                )
                weekRecords.forEachIndexed { idx, record ->
                    if (idx > 0) HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                    RecordRow(
                        title = record.metricLabel,
                        subtitle = formatAchievementDate(record.finishedAtMillis, zoneId),
                        value = record.valueText,
                        onClick = { onOpenWorkout(record.sessionId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordRow(
    title: String,
    subtitle: String,
    value: String,
    reason: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = FittyTheme.colors.textDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            reason?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = FittyTheme.colors.textDim)
            }
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = FittyTheme.colors.prGold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun MilestonesSection(
    visibleMilestones: List<MilestoneMetricProgress>,
    totalMilestonesCount: Int,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    achievedMilestones: List<Pair<com.delaynore.fitty.domain.MilestoneMetric, com.delaynore.fitty.domain.AchievedMilestone>>,
    zoneId: ZoneId,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("achievements-milestones-section"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Накопительные рубежи",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )

            visibleMilestones.forEach { progress ->
                MilestoneProgressRow(progress = progress)
            }

            if (totalMilestonesCount > NEAREST_MILESTONES_COLLAPSED_LIMIT) {
                TextButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .testTag("achievements-milestones-expand"),
                ) {
                    Text(
                        text = if (expanded) "Скрыть" else "Показать остальные рубежи ($totalMilestonesCount)",
                        color = FittyTheme.colors.prGold,
                    )
                }
            }

            if (achievedMilestones.isNotEmpty()) {
                HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                Text(
                    text = "Достигнутые (${achievedMilestones.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = FittyTheme.colors.textDim,
                )
                achievedMilestones.take(if (expanded) achievedMilestones.size else 4).forEach { (metric, ms) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${milestoneLabel(metric)} · ${formatMilestoneValue(metric, ms.threshold)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = formatAchievementDate(ms.finishedAtMillis, zoneId),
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
private fun MilestoneProgressRow(progress: MilestoneMetricProgress) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("achievements-milestone-${progress.metric.name}"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = milestoneLabel(progress.metric),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "${formatMilestoneCurrentValue(progress.metric, progress.currentValue)} / ${formatMilestoneValue(progress.metric, progress.nextThreshold)}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = FittyTheme.colors.prOnGoldContainer,
            )
        }
        LinearProgressIndicator(
            progress = { progress.progressFraction.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            color = FittyTheme.colors.prGold,
            trackColor = FittyTheme.colors.surfaceHairline,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        Text(
            text = "Осталось: ${formatMilestoneCurrentValue(progress.metric, progress.remainingValue)}",
            style = MaterialTheme.typography.labelSmall,
            color = FittyTheme.colors.textDim,
        )
    }
}

@Composable
private fun AchievementFeedRow(
    item: AchievementFeedItem,
    zoneId: ZoneId,
    onClick: () -> Unit,
) {
    val badgeBg = if (item.isFestive) MaterialTheme.colorScheme.primary else FittyTheme.colors.prGold
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("achievements-feed-item-${item.id}")
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(badgeBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = item.badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.4.sp,
                            ),
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Text(
                        text = formatAchievementDate(item.finishedAtMillis, zoneId),
                        style = MaterialTheme.typography.labelSmall,
                        color = FittyTheme.colors.textDim,
                    )
                }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = FittyTheme.colors.textDim,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.valueText,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (item.isFestive) MaterialTheme.colorScheme.primary else FittyTheme.colors.prGold,
                    maxLines = 1,
                    softWrap = false,
                )
                CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                    FittyGlyph(FittyIcon.ChevronRight, size = 16.dp)
                }
            }
        }
    }
}
