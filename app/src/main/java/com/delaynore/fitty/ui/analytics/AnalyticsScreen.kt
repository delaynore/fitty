package com.delaynore.fitty.ui.analytics

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.screenContentPadding
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun AnalyticsScreen(
    viewModel: AnalyticsViewModel,
    scrollState: ScrollState = rememberScrollState(),
    bottomContentPadding: Dp = 0.dp,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AnalyticsContent(
        state = state,
        onSelectMode = viewModel::selectMode,
        scrollState = scrollState,
        bottomContentPadding = bottomContentPadding,
    )
}

@Composable
internal fun AnalyticsContent(
    state: AnalyticsUiState,
    onSelectMode: (AnalyticsMode) -> Unit,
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

    if (!state.hasCompletedWorkouts) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(bottom = 14.dp + bottomContentPadding),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding, vertical = 14.dp),
            ) {
                PageHeader("Аналитика")
            }
            AnalyticsEmptyHistoryState(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 36.dp),
            )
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
                AnalyticsMode.WEEK -> AnalyticsWeekShell(horizontalPadding = horizontalPadding)
                AnalyticsMode.DYNAMICS -> AnalyticsDynamicsPlaceholder(horizontalPadding = horizontalPadding)
            }
        }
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
private fun AnalyticsWeekShell(horizontalPadding: Dp) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 16.dp)
            .testTag("analytics-week-content"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("analytics-week-slot"),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Недельная сводка",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Здесь появятся выбор недели и показатели выполненной работы.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.textDim,
                )
            }
        }
    }
}

@Composable
private fun AnalyticsDynamicsPlaceholder(horizontalPadding: Dp) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 36.dp)
            .testTag("analytics-dynamics-placeholder"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                FittyGlyph(FittyIcon.TrendUp, size = 24.dp)
            }
        }
        Text(
            text = "Динамика появится позже",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Многонедельные графики и тренды по упражнениям будут добавлены в следующем обновлении.",
            modifier = Modifier.widthIn(max = 280.dp),
            style = MaterialTheme.typography.bodySmall,
            color = FittyTheme.colors.textDim,
            textAlign = TextAlign.Center,
        )
    }
}
