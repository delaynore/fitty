package com.delaynore.fitty.ui.analytics

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import com.delaynore.fitty.domain.MuscleMapFacing
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.domain.AchievementsTileSummary
import com.delaynore.fitty.domain.DynamicsComparisonBaseline
import com.delaynore.fitty.domain.DynamicsExerciseMetric
import com.delaynore.fitty.domain.DynamicsExerciseMode
import com.delaynore.fitty.domain.DynamicsExerciseWorkoutBaseline
import com.delaynore.fitty.domain.DynamicsPeriod
import com.delaynore.fitty.domain.DynamicsWorkoutMetric
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.MuscleLoadLevel
import com.delaynore.fitty.domain.DynamicsMuscleMetric
import com.delaynore.fitty.domain.DynamicsSlice
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleMapZone
import com.delaynore.fitty.domain.WeeklyFactAction
import com.delaynore.fitty.domain.WeeklyLoadSummary
import java.time.LocalDate
import com.delaynore.fitty.domain.TonnageDisplayMode
import com.delaynore.fitty.ui.TonnageCard
import com.delaynore.fitty.domain.formatMilestoneCurrentValue
import com.delaynore.fitty.domain.formatMilestoneValue
import com.delaynore.fitty.domain.formatMinSec
import com.delaynore.fitty.domain.formatTotalWorkoutDurationPairs
import com.delaynore.fitty.domain.formatWeeklyDistance
import com.delaynore.fitty.domain.formatWeeklyRangeLabel
import com.delaynore.fitty.domain.milestoneLabel
import com.delaynore.fitty.domain.streakCategoryLabel
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.UiEventEffect
import com.delaynore.fitty.ui.screenContentPadding
import com.delaynore.fitty.ui.theme.FittyTheme

private data class WeeklyKpiMetric(
    val tag: String,
    val label: String,
    val value: String? = null,
    val unit: String? = null,
    val pairs: List<Pair<String, String>>? = null,
)

@Composable
internal fun AnalyticsScreen(
    viewModel: AnalyticsViewModel,
    scrollState: ScrollState = rememberScrollState(),
    bottomContentPadding: Dp = 0.dp,
    onOpenMuscleMap: (MuscleMapZone?) -> Unit = {},
    onOpenAchievements: () -> Unit = {},
    onOpenWeeklyBalance: () -> Unit = {},
    onOpenWeeklyFacts: () -> Unit = {},
    onOpenWorkoutDetails: (Long) -> Unit = {},
    onOpenBodyMetricChart: (String) -> Unit = {},
    onOpenBodyMeasurements: () -> Unit = {},
    muscleMapViewport: MuscleMapViewportSlot = { zoneLoads, facing, modifier ->
        MuscleMapViewport(zoneLoads = zoneLoads, facing = facing, modifier = modifier)
    },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    UiEventEffect(state.pendingEvent, viewModel::consumeEvent) { event ->
        when (event) {
            is AnalyticsEvent.OpenDynamicsFact -> viewModel.openDynamicsFromFact(event.action)
        }
    }
    AnalyticsContent(
        state = state,
        onSelectMode = viewModel::selectMode,
        onPreviousWeek = viewModel::selectPreviousWeek,
        onNextWeek = viewModel::selectNextWeek,
        onReturnToCurrentWeek = viewModel::returnToCurrentWeek,
        onSelectDynamicsSlice = viewModel::selectDynamicsSlice,
        onSelectDynamicsPeriod = viewModel::selectDynamicsPeriod,
        onSelectDynamicsMetric = viewModel::selectDynamicsMetric,
        onSelectDynamicsMuscle = viewModel::selectDynamicsMuscle,
        onSelectDynamicsMuscleMetric = viewModel::selectDynamicsMuscleMetric,
        onToggleDynamicsMusclePairedBars = viewModel::toggleDynamicsMusclePairedBars,
        onSelectDynamicsExercise = viewModel::selectDynamicsExercise,
        onSelectDynamicsExerciseSnapshotSeries = viewModel::selectDynamicsExerciseSnapshotSeries,
        onSelectDynamicsExerciseMode = viewModel::selectDynamicsExerciseMode,
        onSelectDynamicsExerciseMetric = viewModel::selectDynamicsExerciseMetric,
        onSelectDynamicsExerciseWorkout = viewModel::selectDynamicsExerciseWorkout,
        onSelectDynamicsExerciseWorkoutBaseline = viewModel::selectDynamicsExerciseWorkoutBaseline,
        onSelectDynamicsWeek = viewModel::selectDynamicsWeek,
        onShiftDynamicsWindow = viewModel::shiftDynamicsWindow,
        onJumpDynamicsToDate = viewModel::jumpDynamicsToDate,
        onReturnDynamicsToToday = viewModel::returnDynamicsToToday,
        onSelectDynamicsComparisonBaseline = viewModel::selectDynamicsComparisonBaseline,
        onToggleDynamicsAverageLine = viewModel::toggleDynamicsAverageLine,
        onSelectDynamicsWeekVariantFilter = viewModel::selectDynamicsWeekVariantFilter,
        onOpenMuscleMap = onOpenMuscleMap,
        onOpenAchievements = onOpenAchievements,
        onOpenWeeklyBalance = onOpenWeeklyBalance,
        onOpenWeeklyFacts = onOpenWeeklyFacts,
        onOpenWorkoutDetails = onOpenWorkoutDetails,
        onOpenBodyMetricChart = onOpenBodyMetricChart,
        onOpenBodyMeasurements = onOpenBodyMeasurements,
        onOpenQuickMeasurementEntry = viewModel::openQuickMeasurementEntry,
        onDismissQuickMeasurementEntry = viewModel::dismissQuickMeasurementEntry,
        onQuickMeasurementCurrentTimeMillis = viewModel::currentTimeMillis,
        onQuickMeasurementDraftChange = viewModel::updateQuickMeasurementDraft,
        onQuickMeasurementUseCurrentTimeChange = viewModel::updateQuickMeasurementUseCurrentTime,
        onQuickMeasurementMinuteChange = viewModel::updateQuickMeasurementMinute,
        onSubmitQuickMeasurementEntry = viewModel::submitQuickMeasurementEntry,
        onOpenDynamicsFact = viewModel::openDynamicsFromFact,
        muscleMapViewport = muscleMapViewport,
        scrollState = scrollState,
        bottomContentPadding = bottomContentPadding,
    )
}

@Composable
internal fun AnalyticsContent(
    state: AnalyticsUiState,
    onSelectMode: (AnalyticsMode) -> Unit,
    onPreviousWeek: () -> Unit = {},
    onNextWeek: () -> Unit = {},
    onReturnToCurrentWeek: () -> Unit = {},
    onSelectDynamicsSlice: (DynamicsSlice) -> Unit = {},
    onSelectDynamicsPeriod: (DynamicsPeriod) -> Unit = {},
    onSelectDynamicsMetric: (DynamicsWorkoutMetric) -> Unit = {},
    onSelectDynamicsMuscle: (MuscleId) -> Unit = {},
    onSelectDynamicsMuscleMetric: (DynamicsMuscleMetric) -> Unit = {},
    onToggleDynamicsMusclePairedBars: () -> Unit = {},
    onSelectDynamicsExercise: (String) -> Unit = {},
    onSelectDynamicsExerciseSnapshotSeries: (String) -> Unit = {},
    onSelectDynamicsExerciseMode: (DynamicsExerciseMode) -> Unit = {},
    onSelectDynamicsExerciseMetric: (DynamicsExerciseMetric) -> Unit = {},
    onSelectDynamicsExerciseWorkout: (Long) -> Unit = {},
    onSelectDynamicsExerciseWorkoutBaseline: (DynamicsExerciseWorkoutBaseline) -> Unit = {},
    onSelectDynamicsWeek: (LocalDate) -> Unit = {},
    onShiftDynamicsWindow: (Long) -> Unit = {},
    onJumpDynamicsToDate: (LocalDate) -> Unit = {},
    onReturnDynamicsToToday: () -> Unit = {},
    onSelectDynamicsComparisonBaseline: (DynamicsComparisonBaseline) -> Unit = {},
    onToggleDynamicsAverageLine: () -> Unit = {},
    onSelectDynamicsWeekVariantFilter: (WeekVariant?) -> Unit = {},
    onOpenMuscleMap: (MuscleMapZone?) -> Unit = {},
    onOpenAchievements: () -> Unit = {},
    onOpenWeeklyBalance: () -> Unit = {},
    onOpenWeeklyFacts: () -> Unit = {},
    onOpenWorkoutDetails: (Long) -> Unit = {},
    onOpenBodyMetricChart: (String) -> Unit = {},
    onOpenBodyMeasurements: () -> Unit = {},
    onOpenQuickMeasurementEntry: () -> Unit = {},
    onDismissQuickMeasurementEntry: () -> Unit = {},
    onQuickMeasurementCurrentTimeMillis: () -> Long = { 0L },
    onQuickMeasurementDraftChange: (String, MeasurementSide, String) -> Unit = { _, _, _ -> },
    onQuickMeasurementUseCurrentTimeChange: (Boolean) -> Unit = {},
    onQuickMeasurementMinuteChange: (Long) -> Unit = {},
    onSubmitQuickMeasurementEntry: () -> Unit = {},
    onOpenDynamicsFact: (WeeklyFactAction) -> Unit = {},
    muscleMapViewport: MuscleMapViewportSlot = { zoneLoads, facing, modifier ->
        MuscleMapViewport(zoneLoads = zoneLoads, facing = facing, modifier = modifier)
    },
    scrollState: ScrollState = rememberScrollState(),
    bottomContentPadding: Dp = 0.dp,
) {
    val isNarrowScreen = LocalConfiguration.current.screenWidthDp <= 360
    val horizontalPadding = if (isNarrowScreen) 16.dp else 20.dp

    if (state.isLoading) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(screenContentPadding()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PageHeader("Аналитика")
            CircularProgressIndicator()
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(bottom = 14.dp + bottomContentPadding),
    ) {
        AnalyticsHeaderAndTabs(
            mode = state.mode,
            horizontalPadding = horizontalPadding,
            onSelectMode = onSelectMode,
        )
        Crossfade(targetState = state.mode, label = "analytics-mode") { mode ->
            when (mode) {
                AnalyticsMode.WEEK -> if (!state.hasCompletedWorkouts) {
                    AnalyticsEmptyHistoryState(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 36.dp),
                    )
                } else {
                    AnalyticsWeekSection(
                        state = state,
                        horizontalPadding = horizontalPadding,
                        onPreviousWeek = onPreviousWeek,
                        onNextWeek = onNextWeek,
                        onReturnToCurrentWeek = onReturnToCurrentWeek,
                        onOpenDynamics = { onSelectMode(AnalyticsMode.DYNAMICS) },
                        onOpenMuscleMap = onOpenMuscleMap,
                        onOpenAchievements = onOpenAchievements,
                        onOpenWeeklyBalance = onOpenWeeklyBalance,
                        onOpenBodyMetricChart = onOpenBodyMetricChart,
                        onOpenQuickMeasurementEntry = onOpenQuickMeasurementEntry,
                        onOpenWeeklyFacts = onOpenWeeklyFacts,
                        onOpenWorkoutDetails = onOpenWorkoutDetails,
                        onOpenDynamicsFact = onOpenDynamicsFact,
                        muscleMapViewport = muscleMapViewport,
                    )
                }
                AnalyticsMode.DYNAMICS -> if (!state.hasCompletedWorkouts || state.dynamicsSeries == null) {
                    AnalyticsDynamicsEmptyState(horizontalPadding = horizontalPadding)
                } else {
                    AnalyticsDynamicsSection(
                        slice = state.dynamicsSlice,
                        initialTonnageMode = state.tonnageMode,
                        series = state.dynamicsSeries,
                        muscleSeries = state.dynamicsMuscleSeries,
                        musclePairedBars = state.dynamicsMusclePairedBars,
                        exerciseOptions = state.dynamicsExerciseOptions,
                        exerciseSeries = state.dynamicsExerciseSeries,
                        selectedExerciseSessionId = state.dynamicsSelectedExerciseSessionId,
                        selectedWeekStart = state.dynamicsSelectedWeekStart,
                        showAverageLine = state.dynamicsShowAverageLine,
                        horizontalPadding = horizontalPadding,
                        actions = AnalyticsDynamicsActions(
                            onSelectSlice = onSelectDynamicsSlice,
                            onSelectPeriod = onSelectDynamicsPeriod,
                            onSelectMetric = onSelectDynamicsMetric,
                            onSelectMuscle = onSelectDynamicsMuscle,
                            onSelectMuscleMetric = onSelectDynamicsMuscleMetric,
                            onToggleMusclePairedBars = onToggleDynamicsMusclePairedBars,
                            onSelectExercise = onSelectDynamicsExercise,
                            onSelectExerciseSnapshotSeries = onSelectDynamicsExerciseSnapshotSeries,
                            onSelectExerciseMode = onSelectDynamicsExerciseMode,
                            onSelectExerciseMetric = onSelectDynamicsExerciseMetric,
                            onSelectExerciseWorkout = onSelectDynamicsExerciseWorkout,
                            onSelectExerciseWorkoutBaseline = onSelectDynamicsExerciseWorkoutBaseline,
                            onSelectWeek = onSelectDynamicsWeek,
                            onShiftWindow = onShiftDynamicsWindow,
                            onJumpToDate = onJumpDynamicsToDate,
                            onReturnToToday = onReturnDynamicsToToday,
                            onSelectComparisonBaseline = onSelectDynamicsComparisonBaseline,
                            onToggleAverageLine = onToggleDynamicsAverageLine,
                            onSelectWeekVariantFilter = onSelectDynamicsWeekVariantFilter,
                            onOpenWorkoutDetails = onOpenWorkoutDetails,
                            onOpenBodyMeasurements = onOpenBodyMeasurements,
                        ),
                    )
                }
            }
        }
    }

    state.quickMeasurementEntry?.let { quickState ->
        AnalyticsQuickMeasurementSheet(
            state = quickState,
            onDismiss = onDismissQuickMeasurementEntry,
            onCurrentTimeMillis = onQuickMeasurementCurrentTimeMillis,
            onDraftChange = onQuickMeasurementDraftChange,
            onUseCurrentTimeChange = onQuickMeasurementUseCurrentTimeChange,
            onMinuteChange = onQuickMeasurementMinuteChange,
            onSubmit = onSubmitQuickMeasurementEntry,
        )
    }
}

@Composable
private fun AnalyticsHeaderAndTabs(
    mode: AnalyticsMode,
    horizontalPadding: Dp,
    onSelectMode: (AnalyticsMode) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analytics-header"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding, vertical = 14.dp),
        ) {
            PageHeader("Аналитика")
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(26.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            AnalyticsModeTab(
                label = "НЕДЕЛЯ",
                selected = mode == AnalyticsMode.WEEK,
                tag = "analytics-mode-week",
                onClick = { onSelectMode(AnalyticsMode.WEEK) },
            )
            AnalyticsModeTab(
                label = "ДИНАМИКА",
                selected = mode == AnalyticsMode.DYNAMICS,
                tag = "analytics-mode-dynamics",
                onClick = { onSelectMode(AnalyticsMode.DYNAMICS) },
            )
        }
        HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
    }
}

@Composable
private fun AnalyticsModeTab(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val labelColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface else FittyTheme.colors.textDim,
        label = "analytics-tab-label",
    )
    val indicatorColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        label = "analytics-tab-indicator",
    )
    Column(
        modifier = Modifier
            .width(IntrinsicSize.Max)
            .testTag(tag)
            .semantics {
                role = Role.Tab
                this.selected = selected
            }
            .clickable(onClick = onClick)
            .padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(bottom = 10.dp),
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
            ),
            color = labelColor,
            maxLines = 1,
            softWrap = false,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(indicatorColor),
        )
    }
}

@Composable
private fun AnalyticsEmptyHistoryState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .padding(horizontal = 20.dp, vertical = 24.dp)
            .testTag("analytics-empty-state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                FittyGlyph(FittyIcon.Analytics, size = 24.dp)
            }
        }
        Text(
            text = "Данных для аналитики пока нет",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Сводка недели и динамика появятся после первых завершённых тренировок.",
            modifier = Modifier.widthIn(max = 280.dp),
            style = MaterialTheme.typography.bodySmall,
            color = FittyTheme.colors.textDim,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun AnalyticsWeekSection(
    state: AnalyticsUiState,
    horizontalPadding: Dp,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onReturnToCurrentWeek: () -> Unit,
    onOpenDynamics: () -> Unit,
    onOpenMuscleMap: (MuscleMapZone?) -> Unit,
    onOpenAchievements: () -> Unit,
    onOpenWeeklyBalance: () -> Unit,
    onOpenBodyMetricChart: (String) -> Unit,
    onOpenQuickMeasurementEntry: () -> Unit,
    onOpenWeeklyFacts: () -> Unit,
    onOpenWorkoutDetails: (Long) -> Unit,
    onOpenDynamicsFact: (WeeklyFactAction) -> Unit,
    muscleMapViewport: MuscleMapViewportSlot,
) {
    val summary = state.weeklySummary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 12.dp)
            .testTag("analytics-week-content"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AnalyticsWeekSelectorBar(
            rangeLabel = formatWeeklyRangeLabel(state.selectedWeekStart),
            isCurrentWeek = !state.canGoNextWeek,
            canGoNextWeek = state.canGoNextWeek,
            onPreviousWeek = onPreviousWeek,
            onNextWeek = onNextWeek,
            onReturnToCurrentWeek = onReturnToCurrentWeek,
        )

        Crossfade(
            targetState = state.selectedWeekStart to summary?.takeUnless { it.isEmpty },
            modifier = Modifier.animateContentSize(),
            label = "analytics-week-body",
        ) { (_, displayedSummary) ->
            if (displayedSummary == null) {
                AnalyticsEmptyWeekState(
                    showReturnToCurrent = state.canGoNextWeek,
                    onReturnToCurrentWeek = onReturnToCurrentWeek,
                    onOpenDynamics = onOpenDynamics,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AnalyticsAchievementsBentoTile(
                        summary = state.achievementsTile,
                        onOpenAchievements = onOpenAchievements,
                    )
                    AnalyticsMuscleMapPreviewCard(
                        zoneLoads = state.muscleMapZones,
                        onOpenMuscleMap = { onOpenMuscleMap(null) },
                        muscleMapViewport = muscleMapViewport,
                    )
                    state.weeklyBalance?.let { balance ->
                        AnalyticsWeeklyBalanceCard(
                            balance = balance,
                            onOpenWeeklyBalance = onOpenWeeklyBalance,
                        )
                    }
                    AnalyticsWeeklyKpiCard(summary = displayedSummary, tonnageMode = state.tonnageMode)
                    state.weeklyFacts?.takeUnless { it.isEmpty }?.let { facts ->
                        AnalyticsWeeklyFactsSection(
                            facts = facts,
                            onOpenAllFacts = onOpenWeeklyFacts,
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
                }
            }
        }

        if (state.bodyMeasurementItems.isNotEmpty() || state.hasCompletedWorkouts) {
            AnalyticsBodyMeasurementsSection(
                items = state.bodyMeasurementItems,
                onOpenChart = onOpenBodyMetricChart,
                onOpenQuickEntry = onOpenQuickMeasurementEntry,
            )
        }
    }
}

@Composable
private fun AnalyticsWeekSelectorBar(
    rangeLabel: String,
    isCurrentWeek: Boolean,
    canGoNextWeek: Boolean,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onReturnToCurrentWeek: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .testTag("analytics-week-bar"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            WeekArrowButton(
                tag = "analytics-week-prev",
                contentDescription = "Предыдущая неделя",
                enabled = true,
                mirror = true,
                onClick = onPreviousWeek,
            )
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = rangeLabel,
                    modifier = Modifier.testTag("analytics-week-label"),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Crossfade(
                        targetState = isCurrentWeek,
                        modifier = Modifier.fillMaxWidth(),
                        label = "analytics-week-subtitle",
                    ) { showingCurrent ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (showingCurrent) {
                                Text(
                                    text = "Текущая неделя",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FittyTheme.colors.textDim,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            } else {
                                Text(
                                    text = "К текущей",
                                    modifier = Modifier
                                        .testTag("analytics-week-return-current")
                                        .clip(CircleShape)
                                        .clickable(onClick = onReturnToCurrentWeek)
                                        .padding(horizontal = 8.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
            WeekArrowButton(
                tag = "analytics-week-next",
                contentDescription = "Следующая неделя",
                enabled = canGoNextWeek,
                mirror = false,
                onClick = onNextWeek,
            )
        }
    }
}

@Composable
private fun WeekArrowButton(
    tag: String,
    contentDescription: String,
    enabled: Boolean,
    mirror: Boolean,
    onClick: () -> Unit,
) {
    val iconTint = if (enabled) MaterialTheme.colorScheme.onSurface else FittyTheme.colors.textDisabled
    Box(
        modifier = Modifier
            .size(40.dp)
            .testTag(tag)
            .clip(CircleShape)
            .semantics { this.contentDescription = contentDescription }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides iconTint) {
            FittyGlyph(
                icon = FittyIcon.ChevronRight,
                modifier = if (mirror) Modifier.graphicsLayer { scaleX = -1f } else Modifier,
                size = 20.dp,
            )
        }
    }
}

@Composable
private fun AnalyticsWeeklyKpiCard(
    summary: WeeklyLoadSummary,
    tonnageMode: TonnageDisplayMode,
) {
    val metrics = buildWeeklyKpiMetrics(summary)
    val rows = metrics.chunked(3)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analytics-week-slot"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .testTag("analytics-week-kpi"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            rows.forEachIndexed { rowIndex, rowMetrics ->
                if (rowIndex > 0) {
                    HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    for (metric in rowMetrics) {
                        WeeklyKpiCell(
                            metric = metric,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(3 - rowMetrics.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
            summary.tonnageComparison?.let { comparison ->
                TonnageCard(
                    comparison = comparison,
                    mode = tonnageMode,
                    modifier = Modifier.fillMaxWidth().testTag("analytics-kpi-tonnage"),
                    showIncompletePeriods = true,
                )
            }
        }
    }
}

@Composable
private fun WeeklyKpiCell(
    metric: WeeklyKpiMetric,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.testTag(metric.tag),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val valueStyle = FittyTheme.typography.metric.copy(fontSize = 20.sp, lineHeight = 22.sp)
        val unitStyle = MaterialTheme.typography.labelSmall
        if (metric.pairs != null) {
            FittyMetricText(
                metrics = metric.pairs,
                valueStyle = valueStyle,
                unitStyle = unitStyle,
                color = MaterialTheme.colorScheme.onSurface,
            )
        } else {
            FittyMetricText(
                value = checkNotNull(metric.value),
                unit = metric.unit,
                valueStyle = valueStyle,
                unitStyle = unitStyle,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = metric.label,
            style = MaterialTheme.typography.labelSmall,
            color = FittyTheme.colors.textDim,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun buildWeeklyKpiMetrics(summary: WeeklyLoadSummary): List<WeeklyKpiMetric> = buildList {
    add(
        WeeklyKpiMetric(
            tag = "analytics-kpi-workouts",
            label = "Тренировки",
            value = summary.completedWorkoutsCount.toString(),
        ),
    )
    if (summary.workoutsWithDurationCount > 0) {
        add(
            WeeklyKpiMetric(
                tag = "analytics-kpi-workout-duration",
                label = "Время трен.",
                pairs = formatTotalWorkoutDurationPairs(summary.totalWorkoutDurationMillis),
            ),
        )
    }
    add(
        WeeklyKpiMetric(
            tag = "analytics-kpi-sets",
            label = "Подходы",
            value = summary.totalLoggedSets.toString(),
        ),
    )
    add(
        WeeklyKpiMetric(
            tag = "analytics-kpi-exercises",
            label = "Упражнения",
            value = summary.uniqueExercisesCount.toString(),
        ),
    )
    summary.weightedReps?.let { reps ->
        add(
            WeeklyKpiMetric(
                tag = "analytics-kpi-weighted-reps",
                label = "Повт. с весом",
                value = reps.toString(),
            ),
        )
    }
    summary.bodyweightReps?.let { reps ->
        add(
            WeeklyKpiMetric(
                tag = "analytics-kpi-bodyweight-reps",
                label = "Повт. без веса",
                value = reps.toString(),
            ),
        )
    }
    summary.durationExerciseSeconds?.let { seconds ->
        add(
            WeeklyKpiMetric(
                tag = "analytics-kpi-exercise-duration",
                label = "Время упр.",
                value = formatMinSec(seconds),
            ),
        )
    }
    summary.distanceMeters?.let { meters ->
        val (distanceValue, distanceUnit) = formatWeeklyDistance(meters)
        add(
            WeeklyKpiMetric(
                tag = "analytics-kpi-distance",
                label = "Дистанция",
                value = distanceValue,
                unit = distanceUnit,
            ),
        )
    }
}

@Composable
private fun AnalyticsEmptyWeekState(
    showReturnToCurrent: Boolean,
    onReturnToCurrentWeek: () -> Unit,
    onOpenDynamics: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 28.dp)
            .testTag("analytics-empty-week-state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                FittyGlyph(FittyIcon.History, size = 22.dp)
            }
        }
        Text(
            text = "За эту неделю тренировок нет",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Выберите другую неделю или посмотрите динамику за всё время.",
            modifier = Modifier.widthIn(max = 280.dp),
            style = MaterialTheme.typography.bodySmall,
            color = FittyTheme.colors.textDim,
            textAlign = TextAlign.Center,
        )
        Row(
            modifier = Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showReturnToCurrent) {
                OutlinedButton(
                    onClick = onReturnToCurrentWeek,
                    modifier = Modifier.testTag("analytics-empty-week-return"),
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Text(
                        text = "К текущей неделе",
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            TextButton(
                onClick = onOpenDynamics,
                modifier = Modifier.testTag("analytics-empty-week-dynamics"),
            ) {
                Text(
                    text = "Динамика",
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun AnalyticsMuscleMapPreviewCard(
    zoneLoads: Map<MuscleMapZone, MuscleLoadLevel>,
    onOpenMuscleMap: () -> Unit,
    muscleMapViewport: MuscleMapViewportSlot,
) {
    var facing by remember { mutableStateOf(MuscleMapFacing.FRONT) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analytics-muscle-map-card")
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onOpenMuscleMap),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Карта мышц",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                MuscleMapFacingToggle(
                    facing = facing,
                    onSelectFacing = { facing = it },
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                muscleMapViewport(
                    zoneLoads,
                    facing,
                    Modifier
                        .fillMaxSize()
                        .testTag("muscle-map-viewport"),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(onClick = onOpenMuscleMap),
                )
            }
        }
    }
}

@Composable
private fun AnalyticsAchievementsBentoTile(
    summary: AchievementsTileSummary,
    onOpenAchievements: () -> Unit,
) {
    val nearest = summary.nearestMilestone
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analytics-achievements-card")
            .clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClick = onOpenAchievements),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, FittyTheme.colors.prGoldBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            FittyTheme.colors.prGoldContainer,
                            MaterialTheme.colorScheme.surface,
                        ),
                    ),
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(FittyTheme.colors.prGoldContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.prGold) {
                            FittyGlyph(FittyIcon.Trophy, size = 18.dp)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Серии и PR",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val streakLabel = if (summary.bestCurrentStreakWeeks > 0) {
                            "Серия: ${summary.bestCurrentStreakWeeks} нед. (${streakCategoryLabel(summary.bestCurrentStreakCategory)})"
                        } else {
                            "Начните серию тренировок"
                        }
                        Text(
                            text = streakLabel,
                            modifier = Modifier.testTag("analytics-achievements-streak"),
                            style = MaterialTheme.typography.labelSmall,
                            color = FittyTheme.colors.textDim,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (summary.newPrCountInSelectedWeek > 0) {
                        Box(
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(FittyTheme.colors.prGold)
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                .testTag("analytics-achievements-new-pr-badge"),
                        ) {
                            Text(
                                text = "NEW PR · ${summary.newPrCountInSelectedWeek}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.5.sp,
                                ),
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    } else if (summary.totalActiveRecordsCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                .testTag("analytics-achievements-pr-badge"),
                        ) {
                            Text(
                                text = "PR · ${summary.totalActiveRecordsCount}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.4.sp,
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                        FittyGlyph(FittyIcon.ChevronRight, size = 18.dp)
                    }
                }
            }

            if (nearest != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("analytics-achievements-milestone"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "До рубежа: ${milestoneLabel(nearest.metric)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = FittyTheme.colors.textDim,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${formatMilestoneCurrentValue(nearest.metric, nearest.currentValue)} / ${formatMilestoneValue(nearest.metric, nearest.nextThreshold)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = FittyTheme.colors.prOnGoldContainer,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { nearest.progressFraction.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                            .testTag("analytics-achievements-progress"),
                        color = FittyTheme.colors.prGold,
                        trackColor = FittyTheme.colors.surfaceHairline,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                }
            }
        }
    }
}
