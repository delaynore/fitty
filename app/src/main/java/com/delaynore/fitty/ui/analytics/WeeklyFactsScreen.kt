package com.delaynore.fitty.ui.analytics

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.domain.MuscleMapZone
import com.delaynore.fitty.domain.WeeklyFact
import com.delaynore.fitty.domain.WeeklyFactAction
import com.delaynore.fitty.domain.WeeklyFactCategory
import com.delaynore.fitty.domain.WeeklyFactsSummary
import com.delaynore.fitty.domain.formatWeeklyRangeLabel
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun AnalyticsWeeklyFactsSection(
    facts: WeeklyFactsSummary,
    onOpenAllFacts: () -> Unit,
    onFactClick: (WeeklyFactAction) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (facts.isEmpty) return

    val expandedById = remember(facts.weekStart) { mutableStateMapOf<String, Boolean>() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("analytics-facts-section"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Интересные факты",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (facts.hasMoreFacts) {
                Row(
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .clickable(role = Role.Button, onClick = onOpenAllFacts)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("analytics-facts-all-button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Все факты",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
                        FittyGlyph(FittyIcon.ChevronRight, size = 16.dp)
                    }
                }
            }
        }

        facts.summaryFacts.forEach { fact ->
            val expanded = expandedById[fact.id] == true
            WeeklyFactCard(
                fact = fact,
                expanded = expanded,
                onToggleDetails = { expandedById[fact.id] = !expanded },
                onActionClick = fact.action?.let { action -> { onFactClick(action) } },
                cardTag = "analytics-fact-card-${fact.kind.name}",
                detailsToggleTag = "analytics-fact-details-toggle-${fact.kind.name}",
                detailsContentTag = "analytics-fact-details-${fact.kind.name}",
            )
        }
    }
}

@Composable
internal fun WeeklyFactsScreen(
    viewModel: AnalyticsViewModel,
    onBack: () -> Unit,
    onOpenMuscleMap: (MuscleMapZone?) -> Unit = {},
    onOpenWorkoutDetails: (Long) -> Unit = {},
    onOpenDynamicsFact: (WeeklyFactAction) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    WeeklyFactsScreenContent(
        state = state,
        onBack = onBack,
        onPreviousWeek = viewModel::selectPreviousWeek,
        onNextWeek = viewModel::selectNextWeek,
        onFactClick = { action ->
            dispatchWeeklyFactAction(
                action = action,
                onOpenMuscleMap = onOpenMuscleMap,
                onOpenWorkoutDetails = onOpenWorkoutDetails,
                onOpenDynamicsFact = onOpenDynamicsFact,
            )
        },
    )
}

/** Routes a weekly fact card tap to the matching screen callback. */
internal fun dispatchWeeklyFactAction(
    action: WeeklyFactAction,
    onOpenMuscleMap: (MuscleMapZone?) -> Unit,
    onOpenWorkoutDetails: (Long) -> Unit,
    onOpenDynamicsFact: (WeeklyFactAction) -> Unit,
) {
    when (action) {
        is WeeklyFactAction.OpenMuscleMap -> onOpenMuscleMap(action.zone)
        is WeeklyFactAction.OpenWorkout -> onOpenWorkoutDetails(action.sessionId)
        is WeeklyFactAction.OpenExercise,
        is WeeklyFactAction.OpenDynamicsWorkoutMetric,
        is WeeklyFactAction.OpenDynamicsMuscle,
        -> onOpenDynamicsFact(action)
    }
}

@Composable
internal fun WeeklyFactsScreenContent(
    state: AnalyticsUiState,
    onBack: () -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onFactClick: (WeeklyFactAction) -> Unit = {},
) {
    val facts = state.weeklyFacts
    val expandedById = remember(state.selectedWeekStart) { mutableStateMapOf<String, Boolean>() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("weekly-facts-screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AnalyticsWeekChildHeader(
            rangeLabel = formatWeeklyRangeLabel(state.selectedWeekStart),
            canGoNextWeek = state.canGoNextWeek,
            backTag = "weekly-facts-back",
            weekBarTag = "weekly-facts-week-bar",
            onBack = onBack,
            onPreviousWeek = onPreviousWeek,
            onNextWeek = onNextWeek,
            prevTag = "weekly-facts-week-prev",
            labelTag = "weekly-facts-week-label",
            nextTag = "weekly-facts-week-next",
        )

        Text(
            text = "Все факты",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )

        if (facts == null || facts.allFacts.isEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("weekly-facts-empty"),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
            ) {
                Text(
                    text = "На этой неделе подходящих фактов нет.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = FittyTheme.colors.textDim,
                )
            }
        } else {
            facts.allFacts.forEach { fact ->
                val expanded = expandedById[fact.id] == true
                WeeklyFactCard(
                    fact = fact,
                    expanded = expanded,
                    onToggleDetails = { expandedById[fact.id] = !expanded },
                    onActionClick = fact.action?.let { action -> { onFactClick(action) } },
                    cardTag = "weekly-facts-item-${fact.kind.name}",
                    detailsToggleTag = "weekly-facts-details-toggle-${fact.kind.name}",
                    detailsContentTag = "weekly-facts-details-${fact.kind.name}",
                )
            }
        }
    }
}

@Composable
private fun WeeklyFactCard(
    fact: WeeklyFact,
    expanded: Boolean,
    onToggleDetails: () -> Unit,
    onActionClick: (() -> Unit)?,
    cardTag: String,
    detailsToggleTag: String,
    detailsContentTag: String,
) {
    val clickableModifier = if (onActionClick != null) {
        Modifier.clickable(role = Role.Button, onClick = onActionClick)
    } else {
        Modifier
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag(cardTag),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .then(clickableModifier),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
                            FittyGlyph(fact.category.icon(), size = 16.dp)
                        }
                    }
                    Text(
                        text = fact.category.label,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = FittyTheme.colors.textDim,
                    )
                    if (onActionClick != null) {
                        CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                            FittyGlyph(FittyIcon.ChevronRight, size = 16.dp)
                        }
                    }
                }

                Text(
                    text = fact.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Text(
                    text = fact.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable(role = Role.Button, onClick = onToggleDetails)
                    .padding(vertical = 4.dp)
                    .testTag(detailsToggleTag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                    FittyGlyph(FittyIcon.Info, size = 14.dp)
                }
                Text(
                    text = if (expanded) "Скрыть расчёт" else "Как посчитано",
                    style = MaterialTheme.typography.labelMedium,
                    color = FittyTheme.colors.textDim,
                )
            }

            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(detailsContentTag),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = fact.details.summary,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    fact.details.lines.forEach { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodySmall,
                            color = FittyTheme.colors.textDim,
                        )
                    }
                }
            }
        }
    }
}

private fun WeeklyFactCategory.icon(): FittyIcon = when (this) {
    WeeklyFactCategory.UNUSUAL_EVENT -> FittyIcon.Flag
    WeeklyFactCategory.TREND -> FittyIcon.TrendUp
    WeeklyFactCategory.EXERCISE_FREQUENCY -> FittyIcon.Check
    WeeklyFactCategory.MUSCLES -> FittyIcon.Analytics
    WeeklyFactCategory.TIME -> FittyIcon.Stopwatch
    WeeklyFactCategory.VARIETY -> FittyIcon.Catalog
    WeeklyFactCategory.FUN_COMPARISON -> FittyIcon.Scale
}
