package com.delaynore.fitty.ui.analytics

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.domain.AchievedMilestoneEntry
import com.delaynore.fitty.domain.AchievementFeedItem
import com.delaynore.fitty.domain.AchievementFeedTarget
import com.delaynore.fitty.domain.AchievementsOverview
import com.delaynore.fitty.domain.ExerciseRecordEvent
import com.delaynore.fitty.domain.ExerciseRecordHighlight
import com.delaynore.fitty.domain.MilestoneMetric
import com.delaynore.fitty.domain.MilestoneProgress
import com.delaynore.fitty.domain.MilestoneScope
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.PersonalRecordMetric
import com.delaynore.fitty.domain.SessionBestEntry
import com.delaynore.fitty.domain.SessionRecordMetric
import com.delaynore.fitty.domain.StreakCategory
import com.delaynore.fitty.domain.StreakEventKind
import com.delaynore.fitty.domain.TrainingAnniversary
import com.delaynore.fitty.domain.WeekBestEntry
import com.delaynore.fitty.domain.WeekRecordMetric
import com.delaynore.fitty.domain.WeeklyStreakStatus
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.formatAutoDistance
import com.delaynore.fitty.domain.formatDecimal
import com.delaynore.fitty.domain.formatHistoryGroupedNumber
import com.delaynore.fitty.domain.formatHistoryShortMonth
import com.delaynore.fitty.domain.formatMinSec
import com.delaynore.fitty.domain.formatWeeklyRangeLabel
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.displayName
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
internal fun AnalyticsAchievementsBentoCard(
    overview: AchievementsOverview,
    onOpenAchievements: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primaryStreak = overview.primaryStreak
    val nextMilestone = overview.nextHighlightMilestone
    val hasRecentPr = overview.recentPrCount > 0

    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("analytics-achievements-card")
            .clip(MaterialTheme.shapes.large)
            .background(
                Brush.linearGradient(
                    listOf(
                        FittyTheme.colors.amberContainer,
                        MaterialTheme.colorScheme.surface,
                    ),
                ),
            )
            .border(
                width = 1.dp,
                color = if (hasRecentPr) FittyTheme.colors.amberBorder else FittyTheme.colors.primaryBorder,
                shape = MaterialTheme.shapes.large,
            )
            .clickable(role = Role.Button, onClick = onOpenAchievements),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = FittyTheme.colors.amberContainer,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, FittyTheme.colors.amberBorder),
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.amber) {
                            FittyGlyph(icon = FittyIcon.Trophy, size = 18.dp)
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Серии и PR",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Рекорды, серии и рубежи",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (hasRecentPr) {
                    AchievementPillBadge(
                        text = if (overview.recentPrCount > 1) "NEW PR · ${overview.recentPrCount}" else "NEW PR",
                        isMilestone = false,
                        modifier = Modifier.testTag("analytics-achievements-new-pr-badge"),
                    )
                }
                CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                    FittyGlyph(FittyIcon.ChevronRight, size = 18.dp)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("analytics-achievements-streak"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Текущая серия",
                        style = MaterialTheme.typography.labelSmall,
                        color = FittyTheme.colors.textDim,
                    )
                    Text(
                        text = streakCategoryShortLabel(primaryStreak.category),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FittyMetricText(
                    value = primaryStreak.currentLengthWeeks.toString(),
                    unit = formatWeeksShortUnit(primaryStreak.currentLengthWeeks),
                    valueStyle = FittyTheme.typography.metric.copy(fontSize = 24.sp, lineHeight = 26.sp),
                    unitStyle = MaterialTheme.typography.labelMedium,
                    color = if (primaryStreak.currentLengthWeeks > 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        FittyTheme.colors.textDim
                    },
                )
            }

            if (nextMilestone != null) {
                HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("analytics-achievements-milestone-progress"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "До рубежа: ${nextMilestone.metric.label()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${formatMilestoneProgressValue(nextMilestone.metric, nextMilestone.currentValue)} / ${formatMilestoneTarget(nextMilestone.metric, nextMilestone.nextTarget)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    AchievementProgressBar(
                        fraction = nextMilestone.progressFraction,
                        fillColor = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AchievementsScreen(
    viewModel: AnalyticsViewModel,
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
    state: AnalyticsUiState,
    onBack: () -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onOpenExercise: (String) -> Unit,
) {
    val overview = state.achievementsOverview
    var showAllMilestones by rememberSaveable { mutableStateOf(false) }

    val openTarget: (AchievementFeedTarget) -> Unit = { target ->
        when (target) {
            is AchievementFeedTarget.Workout -> onOpenWorkout(target.sessionId)
            is AchievementFeedTarget.Exercise -> onOpenExercise(target.catalogExerciseId)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            AchievementsTopBar(onBack = onBack)
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("achievements-screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {

        if (state.isLoading) {
            item(key = "loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            return@LazyColumn
        }

        if (overview == null || !overview.hasCompletedWorkouts) {
            item(key = "empty") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("achievements-empty-state"),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                            FittyGlyph(FittyIcon.Trophy, size = 28.dp)
                        }
                        Text(
                            text = "Пока нет достижений",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Завершите первую тренировку, чтобы начать отслеживать рекорды, серии и рубежи.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FittyTheme.colors.textDim,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            return@LazyColumn
        }

        // 1. Weekly streaks (1 / 2 / 3 days per week)
        item(key = "streaks-section") {
            AchievementsSectionHeader(
                title = "Серии недель",
                subtitle = "Пн–Вс без заморозки",
                modifier = Modifier.testTag("achievements-streaks-section"),
            )
        }
        itemsIndexed(
            items = overview.streaks,
            key = { _, status -> "streak-${status.category.name}" },
        ) { _, status ->
            StreakStatusCard(status = status)
        }

        // 2. Cumulative milestones (nearest + achieved + expandable rest)
        item(key = "milestones-section") {
            AchievementsSectionHeader(
                title = "Накопительные рубежи",
                subtitle = "За всю историю тренировок",
                modifier = Modifier
                    .padding(top = 6.dp)
                    .testTag("achievements-milestones-section"),
            )
        }
        item(key = "milestones-card") {
            MilestonesOverviewCard(
                overview = overview,
                showAll = showAllMilestones,
                onToggleShowAll = { showAllMilestones = !showAllMilestones },
                onOpenTarget = openTarget,
            )
        }

        // 3. Current bests with dates (exercise highlights + session + week)
        item(key = "bests-section") {
            AchievementsSectionHeader(
                title = "Актуальные максимумы",
                subtitle = "e1RM · ${overview.oneRmFormula.displayName}",
                modifier = Modifier
                    .padding(top = 6.dp)
                    .testTag("achievements-bests-section"),
            )
        }
        if (overview.exerciseHighlights.isNotEmpty()) {
            item(key = "bests-exercises") {
                ExerciseHighlightsCard(
                    highlights = overview.exerciseHighlights,
                    oneRmFormula = overview.oneRmFormula,
                    onOpenTarget = openTarget,
                )
            }
        }
        if (overview.sessionRecords.isNotEmpty() || overview.weekRecords.isNotEmpty()) {
            item(key = "bests-session-week") {
                SessionAndWeekBestsCard(
                    sessionRecords = overview.sessionRecords,
                    weekRecords = overview.weekRecords,
                    onOpenWorkout = onOpenWorkout,
                )
            }
        }

        // 4. Chronological feed
        item(key = "feed-section") {
            AchievementsSectionHeader(
                title = "Лента достижений",
                subtitle = if (overview.feed.isNotEmpty()) formatFeedCountLabel(overview.feed.size) else null,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .testTag("achievements-feed-section"),
            )
        }
        if (overview.feed.isEmpty()) {
            item(key = "feed-empty") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("achievements-feed-empty"),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Text(
                        text = "Новые рекорды и рубежи появятся, когда вы превзойдёте первые результаты.",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = FittyTheme.colors.textDim,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            itemsIndexed(
                items = overview.feed,
                key = { _, item -> item.stableKey },
            ) { index, item ->
                AchievementFeedItemCard(
                    item = item,
                    oneRmFormula = overview.oneRmFormula,
                    index = index,
                    onClick = { openTarget(item.target) },
                )
            }
        }
    }
    }
}

@Composable
private fun AchievementsTopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            modifier = Modifier
                .size(48.dp)
                .testTag("achievements-back")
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
        Text(
            text = "Рекорды и достижения",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AchievementsSectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = FittyTheme.colors.textDim,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun StreakStatusCard(status: WeeklyStreakStatus) {
    val isActive = status.currentLengthWeeks > 0
    val bestRun = status.bestRun
    val nextMilestone = status.nextMilestoneWeeks
    val progressFraction = if (nextMilestone > 0) {
        (status.currentLengthWeeks.toFloat() / nextMilestone.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("achievements-streak-card-${status.category.requiredDaysPerWeek}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = if (isActive) BorderStroke(1.dp, FittyTheme.colors.primaryBorder) else null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = streakCategoryTitle(status.category),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (status.isCurrentWeekSatisfied) {
                            "Выполнено на этой неделе"
                        } else {
                            "Осталось ${formatDaysCount(status.remainingDaysInCurrentWeek)} на этой неделе"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status.isCurrentWeekSatisfied) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            FittyTheme.colors.amber
                        },
                    )
                }
                FittyMetricText(
                    value = status.currentLengthWeeks.toString(),
                    unit = formatWeeksShortUnit(status.currentLengthWeeks),
                    valueStyle = FittyTheme.typography.metric.copy(fontSize = 24.sp, lineHeight = 26.sp),
                    unitStyle = MaterialTheme.typography.labelMedium,
                    color = if (isActive) MaterialTheme.colorScheme.primary else FittyTheme.colors.textDim,
                )
            }

            AchievementProgressBar(
                fraction = progressFraction,
                fillColor = if (isActive) MaterialTheme.colorScheme.primary else FittyTheme.colors.outlineStrong,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (bestRun != null) {
                        "Рекорд: ${bestRun.lengthWeeks} нед. (${formatDateRange(bestRun.startDate, bestRun.endDate)})"
                    } else {
                        "Рекорда пока нет"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = FittyTheme.colors.textDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Цель: $nextMilestone нед.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun MilestonesOverviewCard(
    overview: AchievementsOverview,
    showAll: Boolean,
    onToggleShowAll: () -> Unit,
    onOpenTarget: (AchievementFeedTarget) -> Unit,
) {
    val hasExtra = overview.remainingMilestones.isNotEmpty() || overview.achievedVariantMilestones.isNotEmpty()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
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
                text = "Ближайшие",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            overview.nearestMilestones.forEachIndexed { index, milestone ->
                MilestoneProgressRow(
                    progress = milestone,
                    modifier = Modifier.testTag("achievements-milestone-nearest-$index"),
                )
            }

            if (overview.achievedMilestones.isNotEmpty()) {
                HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                Text(
                    text = "Достигнутые (${overview.achievedMilestones.size})",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                )
                overview.achievedMilestones.forEachIndexed { index, entry ->
                    AchievedMilestoneRow(
                        entry = entry,
                        onClick = { onOpenTarget(entry.target) },
                        modifier = Modifier.testTag("achievements-achieved-milestone-$index"),
                    )
                }
            }

            if (showAll && hasExtra) {
                if (overview.remainingMilestones.isNotEmpty()) {
                    HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                    Text(
                        text = "Остальные рубежи",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    overview.remainingMilestones.forEachIndexed { index, milestone ->
                        MilestoneProgressRow(
                            progress = milestone,
                            modifier = Modifier.testTag("achievements-milestone-extra-$index"),
                        )
                    }
                }
                if (overview.achievedVariantMilestones.isNotEmpty()) {
                    HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                    Text(
                        text = "Рубежи упражнений",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    overview.achievedVariantMilestones.forEachIndexed { index, entry ->
                        AchievedMilestoneRow(
                            entry = entry,
                            onClick = { onOpenTarget(entry.target) },
                            modifier = Modifier.testTag("achievements-achieved-variant-$index"),
                        )
                    }
                }
            }

            if (hasExtra) {
                TextButton(
                    onClick = onToggleShowAll,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("achievements-milestones-toggle"),
                ) {
                    Text(
                        text = if (showAll) "Скрыть" else "Показать все рубежи",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun MilestoneProgressRow(
    progress: MilestoneProgress,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = progress.metric.label(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${formatMilestoneProgressValue(progress.metric, progress.currentValue)} / ${formatMilestoneTarget(progress.metric, progress.nextTarget)}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        AchievementProgressBar(
            fraction = progress.progressFraction,
            fillColor = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = "Осталось ${formatMilestoneRemaining(progress.metric, progress.remaining)}",
            style = MaterialTheme.typography.labelSmall,
            color = FittyTheme.colors.textDim,
        )
    }
}

@Composable
private fun AchievedMilestoneRow(
    entry: AchievedMilestoneEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = when (val scope = entry.scope) {
        MilestoneScope.Global -> entry.metric.label()
        is MilestoneScope.Variant -> "${scope.exerciseName} · ${entry.metric.label()}"
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = CircleShape,
            modifier = Modifier.size(22.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
                    FittyGlyph(FittyIcon.Check, size = 13.dp)
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatShortDate(entry.date),
                style = MaterialTheme.typography.labelSmall,
                color = FittyTheme.colors.textDim,
            )
        }
        Text(
            text = formatMilestoneTarget(entry.metric, entry.threshold),
            style = FittyTheme.typography.metric.copy(fontSize = 18.sp, lineHeight = 20.sp),
            color = MaterialTheme.colorScheme.primary,
        )
        CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
            FittyGlyph(FittyIcon.ChevronRight, size = 16.dp)
        }
    }
}

@Composable
private fun ExerciseHighlightsCard(
    highlights: List<ExerciseRecordHighlight>,
    oneRmFormula: OneRmFormula,
    onOpenTarget: (AchievementFeedTarget) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Упражнения",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            highlights.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                }
                val primaryFormatted = formatHighlightValue(item.primaryMetric, item.primaryValue)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("achievements-best-exercise-$index")
                        .clip(MaterialTheme.shapes.small)
                        .clickable(role = Role.Button, onClick = { onOpenTarget(item.target) })
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = item.exerciseName,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = buildString {
                            append(formatShortDate(item.primaryDate))
                            item.estimatedOneRmKg?.let { oneRm ->
                                append(" · e1RM $oneRm кг (${oneRmFormula.displayName})")
                            }
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = FittyTheme.colors.textDim,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    FittyMetricText(
                        value = primaryFormatted.first,
                        unit = primaryFormatted.second,
                        valueStyle = FittyTheme.typography.metric.copy(fontSize = 19.sp, lineHeight = 21.sp),
                        unitStyle = MaterialTheme.typography.labelSmall,
                        color = FittyTheme.colors.amber,
                    )
                    CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                        FittyGlyph(FittyIcon.ChevronRight, size = 16.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionAndWeekBestsCard(
    sessionRecords: List<SessionBestEntry>,
    weekRecords: List<WeekBestEntry>,
    onOpenWorkout: (Long) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (sessionRecords.isNotEmpty()) {
                Text(
                    text = "Лучшие тренировки",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                sessionRecords.forEachIndexed { index, entry ->
                    val formatted = formatSessionValue(entry.metric, entry.value)
                    BestRow(
                        label = entry.metric.label(),
                        dateText = formatShortDate(entry.date),
                        value = formatted.first,
                        unit = formatted.second,
                        onClick = { onOpenWorkout(entry.sessionId) },
                        modifier = Modifier.testTag("achievements-best-session-$index"),
                    )
                }
            }
            if (sessionRecords.isNotEmpty() && weekRecords.isNotEmpty()) {
                HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
            }
            if (weekRecords.isNotEmpty()) {
                Text(
                    text = "Лучшие недели",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                weekRecords.forEachIndexed { index, entry ->
                    val formatted = formatWeekValue(entry.metric, entry.value)
                    BestRow(
                        label = entry.metric.label(),
                        dateText = formatWeeklyRangeLabel(entry.weekStart),
                        value = formatted.first,
                        unit = formatted.second,
                        onClick = { onOpenWorkout(entry.sessionId) },
                        modifier = Modifier.testTag("achievements-best-week-$index"),
                    )
                }
            }
        }
    }
}

@Composable
private fun BestRow(
    label: String,
    dateText: String,
    value: String,
    unit: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = dateText,
                style = MaterialTheme.typography.labelSmall,
                color = FittyTheme.colors.textDim,
            )
        }
        FittyMetricText(
            value = value,
            unit = unit,
            valueStyle = FittyTheme.typography.metric.copy(fontSize = 19.sp, lineHeight = 21.sp),
            unitStyle = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
            FittyGlyph(FittyIcon.ChevronRight, size = 16.dp)
        }
    }
}

@Composable
private fun AchievementFeedItemCard(
    item: AchievementFeedItem,
    oneRmFormula: OneRmFormula,
    index: Int,
    onClick: () -> Unit,
) {
    val isAnniversary = item is AchievementFeedItem.Anniversary
    val isMilestone = item is AchievementFeedItem.Milestone ||
        (item is AchievementFeedItem.Streak && item.event.kind == StreakEventKind.MILESTONE_REACHED)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("achievements-feed-item-$index")
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isAnniversary -> FittyTheme.colors.amberBorder
                isMilestone -> FittyTheme.colors.primaryBorder
                else -> FittyTheme.colors.surfaceHairline
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AchievementPillBadge(
                        text = feedBadgeText(item),
                        isMilestone = isMilestone,
                    )
                    Text(
                        text = formatShortDate(item.date),
                        style = MaterialTheme.typography.labelSmall,
                        color = FittyTheme.colors.textDim,
                    )
                }
                Text(
                    text = feedTitle(item),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = feedDetail(item, oneRmFormula),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                FittyGlyph(FittyIcon.ChevronRight, size = 18.dp)
            }
        }
    }
}

@Composable
private fun AchievementProgressBar(
    fraction: Float,
    fillColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        if (fraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(fillColor),
            )
        }
    }
}

@Composable
private fun AchievementPillBadge(
    text: String,
    isMilestone: Boolean,
    modifier: Modifier = Modifier,
) {
    val bgColor = if (isMilestone) MaterialTheme.colorScheme.primaryContainer else FittyTheme.colors.amberContainer
    val borderColor = if (isMilestone) FittyTheme.colors.primaryBorder else FittyTheme.colors.amberBorder
    val fgColor = if (isMilestone) MaterialTheme.colorScheme.primary else FittyTheme.colors.amber
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, borderColor, CircleShape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp,
            ),
            color = fgColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private fun feedBadgeText(item: AchievementFeedItem): String = when (item) {
    is AchievementFeedItem.Anniversary -> "ГОДОВЩИНА"
    is AchievementFeedItem.Milestone -> "РУБЕЖ"
    is AchievementFeedItem.Streak ->
        if (item.event.kind == StreakEventKind.MILESTONE_REACHED) "РУБЕЖ СЕРИИ" else "РЕКОРД СЕРИИ"
    is AchievementFeedItem.ExerciseRecord,
    is AchievementFeedItem.SessionRecord,
    is AchievementFeedItem.WeekRecord,
    -> "NEW PR"
}

private fun feedTitle(item: AchievementFeedItem): String = when (item) {
    is AchievementFeedItem.Anniversary -> formatAnniversaryTitle(item.anniversary.yearNumber)
    is AchievementFeedItem.Milestone -> when (val scope = item.event.scope) {
        MilestoneScope.Global -> "Новый рубеж"
        is MilestoneScope.Variant -> "Рубеж · ${scope.exerciseName}"
    }
    is AchievementFeedItem.Streak -> streakCategoryTitle(item.event.category)
    is AchievementFeedItem.ExerciseRecord -> item.exerciseName
    is AchievementFeedItem.SessionRecord -> "Рекорд тренировки"
    is AchievementFeedItem.WeekRecord -> "Рекорд недели"
}

private fun feedDetail(
    item: AchievementFeedItem,
    oneRmFormula: OneRmFormula,
): String = when (item) {
    is AchievementFeedItem.Anniversary -> formatAnniversarySummaryLine(item.anniversary)
    is AchievementFeedItem.Milestone ->
        "${item.event.metric.label()}: ${formatMilestoneTarget(item.event.metric, item.event.threshold)}"
    is AchievementFeedItem.Streak -> {
        val len = "${item.event.lengthWeeks} ${formatWeeksShortUnit(item.event.lengthWeeks)}"
        item.event.previousBestWeeks?.let { prev -> "$len (было $prev нед.)" } ?: len
    }
    is AchievementFeedItem.ExerciseRecord -> {
        val cur = formatExerciseEventValue(item.event, item.event.value)
        val curText = formatPair(cur.first, cur.second)
        val prevText = item.event.previousValue?.let {
            val prev = formatExerciseEventValue(item.event, it)
            " (было ${formatPair(prev.first, prev.second)})"
        }.orEmpty()
        "${exerciseMetricLabel(item.event, oneRmFormula)}: $curText$prevText"
    }
    is AchievementFeedItem.SessionRecord -> {
        val cur = formatSessionValue(item.event.metric, item.event.value)
        val prev = formatSessionValue(item.event.metric, item.event.previousValue)
        "${item.event.metric.label()}: ${formatPair(cur.first, cur.second)} (было ${formatPair(prev.first, prev.second)})"
    }
    is AchievementFeedItem.WeekRecord -> {
        val cur = formatWeekValue(item.event.metric, item.event.value)
        val prev = formatWeekValue(item.event.metric, item.event.previousValue)
        "${item.event.metric.label()}: ${formatPair(cur.first, cur.second)} (было ${formatPair(prev.first, prev.second)})"
    }
}

private fun exerciseMetricLabel(event: ExerciseRecordEvent, oneRmFormula: OneRmFormula): String = when (event.metric) {
    PersonalRecordMetric.MAX_WEIGHT -> "Макс. вес"
    PersonalRecordMetric.MIN_ASSISTANCE -> "Мин. помощь"
    PersonalRecordMetric.ESTIMATED_ONE_RM -> "e1RM · ${oneRmFormula.displayName}"
    PersonalRecordMetric.MAX_SET_TONNAGE -> "Тоннаж подхода"
    PersonalRecordMetric.MAX_WEIGHT_AT_REPS -> "Макс. вес на ${event.qualifierReps ?: 0} повт."
    PersonalRecordMetric.MAX_REPS_AT_WEIGHT -> {
        val weight = event.qualifierWeightKg?.let(::formatDecimal).orEmpty()
        if (event.key.weightRecordingMethod == WeightRecordingMethod.ASSISTANCE) {
            "Повторы с помощью $weight кг"
        } else {
            "Повторы с весом $weight кг"
        }
    }
    PersonalRecordMetric.MAX_SET_REPS -> "Макс. повторений"
    PersonalRecordMetric.MAX_SET_DURATION -> "Макс. время"
    PersonalRecordMetric.MAX_SET_DISTANCE -> "Макс. дистанция"
    PersonalRecordMetric.SESSION_VOLUME -> "Объём за тренировку"
}

private fun formatExerciseEventValue(event: ExerciseRecordEvent, value: Double): Pair<String, String?> =
    when (event.metric) {
        PersonalRecordMetric.MAX_WEIGHT,
        PersonalRecordMetric.MIN_ASSISTANCE,
        PersonalRecordMetric.MAX_WEIGHT_AT_REPS,
        PersonalRecordMetric.MAX_SET_TONNAGE,
        -> formatDecimal(value) to "кг"
        PersonalRecordMetric.ESTIMATED_ONE_RM -> value.roundToInt().toString() to "кг"
        PersonalRecordMetric.MAX_REPS_AT_WEIGHT,
        PersonalRecordMetric.MAX_SET_REPS,
        -> value.roundToInt().toString() to "повт."
        PersonalRecordMetric.MAX_SET_DURATION -> formatMinSec(value.roundToInt()) to null
        PersonalRecordMetric.MAX_SET_DISTANCE -> formatDistanceParts(value)
        PersonalRecordMetric.SESSION_VOLUME -> when (event.key.type) {
            ExerciseType.WEIGHT_AND_REPS ->
                if (event.key.weightRecordingMethod == WeightRecordingMethod.ASSISTANCE) {
                    value.roundToInt().toString() to "повт."
                } else {
                    formatHistoryGroupedNumber(value) to "кг"
                }
            ExerciseType.REPS -> value.roundToInt().toString() to "повт."
            ExerciseType.DURATION -> formatMinSec(value.roundToInt()) to null
            ExerciseType.DISTANCE -> formatDistanceParts(value)
        }
    }

private fun formatHighlightValue(metric: PersonalRecordMetric, value: Double): Pair<String, String?> =
    when (metric) {
        PersonalRecordMetric.MAX_WEIGHT,
        PersonalRecordMetric.MIN_ASSISTANCE,
        -> formatDecimal(value) to "кг"
        PersonalRecordMetric.MAX_SET_REPS -> value.roundToInt().toString() to "повт."
        PersonalRecordMetric.MAX_SET_DURATION -> formatMinSec(value.roundToInt()) to null
        PersonalRecordMetric.MAX_SET_DISTANCE -> formatDistanceParts(value)
        else -> formatDecimal(value) to null
    }

private fun formatSessionValue(metric: SessionRecordMetric, value: Double): Pair<String, String?> = when (metric) {
    SessionRecordMetric.EXTERNAL_TONNAGE_KG -> formatHistoryGroupedNumber(value) to "кг"
    SessionRecordMetric.LOGGED_SETS -> value.roundToInt().toString() to "подх."
    SessionRecordMetric.TOTAL_REPS -> value.roundToInt().toString() to "повт."
    SessionRecordMetric.TOTAL_DISTANCE_METERS -> formatDistanceParts(value)
    SessionRecordMetric.TOTAL_DURATION_SECONDS -> formatMinSec(value.roundToInt()) to null
}

private fun formatWeekValue(metric: WeekRecordMetric, value: Double): Pair<String, String?> = when (metric) {
    WeekRecordMetric.EXTERNAL_TONNAGE_KG -> formatHistoryGroupedNumber(value) to "кг"
    WeekRecordMetric.LOGGED_SETS -> value.roundToInt().toString() to "подх."
    WeekRecordMetric.TOTAL_REPS -> value.roundToInt().toString() to "повт."
    WeekRecordMetric.TOTAL_DISTANCE_METERS -> formatDistanceParts(value)
    WeekRecordMetric.TOTAL_DURATION_SECONDS -> formatMinSec(value.roundToInt()) to null
    WeekRecordMetric.WORKOUT_COUNT -> value.roundToInt().toString() to "тр."
    WeekRecordMetric.TRAINING_DAYS -> value.roundToInt().toString() to "дн."
}

private fun formatDistanceParts(meters: Double): Pair<String, String?> {
    val formatted = formatAutoDistance(meters)
    val parts = formatted.split(' ')
    return if (parts.size == 2) parts[0] to parts[1] else formatted to null
}

private fun formatPair(value: String, unit: String?): String =
    if (unit.isNullOrEmpty()) value else "$value $unit"

private fun MilestoneMetric.label(): String = when (this) {
    MilestoneMetric.WORKOUTS -> "Тренировки"
    MilestoneMetric.TRAINING_DAYS -> "Тренировочные дни"
    MilestoneMetric.LOGGED_SETS -> "Подходы"
    MilestoneMetric.REPS -> "Повторения"
    MilestoneMetric.EXTERNAL_TONNAGE_TONNES -> "Внешний тоннаж"
    MilestoneMetric.DISTANCE_KM -> "Дистанция"
    MilestoneMetric.DURATION_HOURS -> "Время"
}

private fun MilestoneMetric.unit(): String = when (this) {
    MilestoneMetric.WORKOUTS,
    MilestoneMetric.TRAINING_DAYS,
    MilestoneMetric.LOGGED_SETS,
    MilestoneMetric.REPS,
    -> ""
    MilestoneMetric.EXTERNAL_TONNAGE_TONNES -> "т"
    MilestoneMetric.DISTANCE_KM -> "км"
    MilestoneMetric.DURATION_HOURS -> "ч"
}

private fun formatMilestoneProgressValue(metric: MilestoneMetric, value: Double): String = when (metric) {
    MilestoneMetric.WORKOUTS,
    MilestoneMetric.TRAINING_DAYS,
    MilestoneMetric.LOGGED_SETS,
    MilestoneMetric.REPS,
    -> formatHistoryGroupedNumber(value)
    MilestoneMetric.EXTERNAL_TONNAGE_TONNES,
    MilestoneMetric.DISTANCE_KM,
    MilestoneMetric.DURATION_HOURS,
    -> formatDecimal(value)
}

private fun formatMilestoneTarget(metric: MilestoneMetric, target: Long): String {
    val num = formatHistoryGroupedNumber(target.toDouble())
    val unit = metric.unit()
    return if (unit.isEmpty()) num else "$num $unit"
}

private fun formatMilestoneRemaining(metric: MilestoneMetric, remaining: Double): String {
    val num = formatMilestoneProgressValue(metric, remaining)
    val unit = metric.unit()
    return if (unit.isEmpty()) num else "$num $unit"
}

private fun SessionRecordMetric.label(): String = when (this) {
    SessionRecordMetric.EXTERNAL_TONNAGE_KG -> "Внешний тоннаж"
    SessionRecordMetric.LOGGED_SETS -> "Подходы"
    SessionRecordMetric.TOTAL_REPS -> "Повторения"
    SessionRecordMetric.TOTAL_DISTANCE_METERS -> "Дистанция"
    SessionRecordMetric.TOTAL_DURATION_SECONDS -> "Время упражнений"
}

private fun WeekRecordMetric.label(): String = when (this) {
    WeekRecordMetric.EXTERNAL_TONNAGE_KG -> "Внешний тоннаж"
    WeekRecordMetric.LOGGED_SETS -> "Подходы"
    WeekRecordMetric.TOTAL_REPS -> "Повторения"
    WeekRecordMetric.TOTAL_DISTANCE_METERS -> "Дистанция"
    WeekRecordMetric.TOTAL_DURATION_SECONDS -> "Время упражнений"
    WeekRecordMetric.WORKOUT_COUNT -> "Тренировки"
    WeekRecordMetric.TRAINING_DAYS -> "Тренировочные дни"
}

private fun streakCategoryTitle(category: StreakCategory): String = when (category) {
    StreakCategory.ONE_DAY -> "1+ день в неделю"
    StreakCategory.TWO_DAYS -> "2+ дня в неделю"
    StreakCategory.THREE_DAYS -> "3+ дня в неделю"
}

private fun streakCategoryShortLabel(category: StreakCategory): String = when (category) {
    StreakCategory.ONE_DAY -> "1+ день/нед."
    StreakCategory.TWO_DAYS -> "2+ дня/нед."
    StreakCategory.THREE_DAYS -> "3+ дня/нед."
}

private fun formatShortDate(date: LocalDate): String =
    "${date.dayOfMonth} ${formatHistoryShortMonth(date.month)} ${date.year}"

private fun formatDateRange(start: LocalDate, end: LocalDate): String =
    if (start.year == end.year) {
        "${start.dayOfMonth} ${formatHistoryShortMonth(start.month)} — ${end.dayOfMonth} ${formatHistoryShortMonth(end.month)} ${end.year}"
    } else {
        "${formatShortDate(start)} — ${formatShortDate(end)}"
    }

private fun formatWeeksShortUnit(count: Int): String = when (ruPlural(count)) {
    1 -> "неделя"
    2 -> "недели"
    else -> "недель"
}

private fun formatDaysCount(count: Int): String = when (ruPlural(count)) {
    1 -> "$count день"
    2 -> "$count дня"
    else -> "$count дней"
}

private fun formatFeedCountLabel(count: Int): String = when (ruPlural(count)) {
    1 -> "$count запись"
    2 -> "$count записи"
    else -> "$count записей"
}

internal fun formatAnniversaryTitle(yearNumber: Int): String =
    "$yearNumber ${formatAnniversaryYearsUnit(yearNumber)} тренировок"

internal fun formatAnniversaryYearsUnit(count: Int): String = when (ruPlural(count)) {
    1 -> "год"
    2 -> "года"
    else -> "лет"
}

internal fun formatAnniversaryWorkoutsUnit(count: Int): String = when (ruPlural(count)) {
    1 -> "тренировка"
    2 -> "тренировки"
    else -> "тренировок"
}

internal fun formatAnniversaryRecordsUnit(count: Int): String = when (ruPlural(count)) {
    1 -> "рекорд"
    2 -> "рекорда"
    else -> "рекордов"
}

internal fun formatAnniversarySummaryLine(anniversary: TrainingAnniversary): String {
    val workouts = "${anniversary.completedWorkoutsCount} ${formatAnniversaryWorkoutsUnit(anniversary.completedWorkoutsCount)}"
    val tonnage = "${formatHistoryGroupedNumber(anniversary.externalTonnageKg)} кг"
    val prs = "${anniversary.personalRecordCount} ${formatAnniversaryRecordsUnit(anniversary.personalRecordCount)}"
    return "$workouts · $tonnage · $prs"
}

private fun ruPlural(count: Int): Int {
    val mod100 = count % 100
    val mod10 = count % 10
    return when {
        mod100 in 11..14 -> 5
        mod10 == 1 -> 1
        mod10 in 2..4 -> 2
        else -> 5
    }
}
