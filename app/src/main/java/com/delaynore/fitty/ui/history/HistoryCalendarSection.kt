package com.delaynore.fitty.ui.history

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.delaynore.fitty.domain.HistoryCalendarCell
import com.delaynore.fitty.domain.HistoryCalendarMonthState
import com.delaynore.fitty.domain.TonnageComparison
import com.delaynore.fitty.domain.TonnageDisplayMode
import com.delaynore.fitty.ui.TonnageCard
import com.delaynore.fitty.domain.HistoryCalendarMonthlyTotals
import com.delaynore.fitty.domain.HistoryCalendarTone
import com.delaynore.fitty.domain.HistoryViewMode
import com.delaynore.fitty.domain.formatRussianDayHeading
import com.delaynore.fitty.domain.formatRussianMonthNominative
import com.delaynore.fitty.domain.formatRussianMonthShortPicker
import com.delaynore.fitty.domain.formatRussianWorkoutCount
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import kotlin.math.abs
import kotlinx.coroutines.launch

private val WeekdaysShort = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

@Composable
internal fun HistoryHeaderAndTabs(
    mode: HistoryViewMode,
    horizontalPadding: Dp,
    onSelectMode: (HistoryViewMode) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding, vertical = 14.dp)
                .padding(bottom = 0.dp),
        ) {
            PageHeader("История")
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(26.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            HistoryModeTab(
                label = "КАЛЕНДАРЬ",
                selected = mode == HistoryViewMode.CALENDAR,
                tag = "history-mode-calendar",
                onClick = { onSelectMode(HistoryViewMode.CALENDAR) },
            )
            HistoryModeTab(
                label = "СПИСОК",
                selected = mode == HistoryViewMode.LIST,
                tag = "history-mode-list",
                onClick = { onSelectMode(HistoryViewMode.LIST) },
            )
        }
        HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
    }
}

@Composable
private fun HistoryModeTab(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val labelColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface else FittyTheme.colors.textDim,
        label = "history-tab-label",
    )
    val indicatorColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        label = "history-tab-indicator",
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
internal fun HistoryCalendarZone(
    calendar: HistoryCalendarMonthState,
    isNarrowScreen: Boolean,
    horizontalPadding: Dp,
    onOpenPicker: () -> Unit,
    onGoToday: () -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    tonnage: TonnageComparison? = null,
    tonnageMode: TonnageDisplayMode = TonnageDisplayMode.BOTH,
) {
    val dragOffset = remember { Animatable(0f) }
    val dragScope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history-calendar-zone")
            .historyCalendarSwipe(
                canGoPrevious = calendar.canGoPrevious,
                canGoNext = calendar.canGoNext,
                onDrag = { delta, canMove ->
                    dragScope.launch {
                        val factor = if (canMove) 0.55f else 0.18f
                        val limit = if (canMove) 120f else 36f
                        dragOffset.snapTo((dragOffset.value + delta * factor).coerceIn(-limit, limit))
                    }
                },
                onDragEnd = { committed ->
                    dragScope.launch {
                        if (committed) {
                            dragOffset.snapTo(0f)
                        } else {
                            dragOffset.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                        }
                    }
                },
                onPreviousMonth = onPreviousMonth,
                onNextMonth = onNextMonth,
            ),
    ) {
        HistoryCalendarMonthBlock(
            calendar = calendar,
            tonnage = tonnage,
            tonnageMode = tonnageMode,
            isNarrowScreen = isNarrowScreen,
            horizontalPadding = horizontalPadding,
            onOpenPicker = onOpenPicker,
            onGoToday = onGoToday,
            onPreviousMonth = onPreviousMonth,
            onNextMonth = onNextMonth,
        )
        HorizontalDivider(color = FittyTheme.colors.surfaceHairline)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = (horizontalPadding - 4.dp).coerceAtLeast(8.dp),
                    end = (horizontalPadding - 4.dp).coerceAtLeast(8.dp),
                    top = if (isNarrowScreen) 10.dp else 13.dp,
                    bottom = if (isNarrowScreen) 8.dp else 10.dp,
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (isNarrowScreen) 5.dp else 8.dp),
            ) {
                WeekdaysShort.forEach { day ->
                    Text(
                        text = day,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        color = FittyTheme.colors.textDim,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            AnimatedContent(
                targetState = calendar,
                contentKey = { it.displayedMonth },
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationX = dragOffset.value },
                transitionSpec = {
                    val forward = targetState.displayedMonth > initialState.displayedMonth
                    val slideSpec = tween<androidx.compose.ui.unit.IntOffset>(
                        durationMillis = 260,
                        easing = FastOutSlowInEasing,
                    )
                    val enter = slideInHorizontally(slideSpec) { width ->
                        if (forward) width / 3 else -width / 3
                    } + fadeIn(tween(220))
                    val exit = slideOutHorizontally(slideSpec) { width ->
                        if (forward) -width / 3 else width / 3
                    } + fadeOut(tween(180))
                    (enter togetherWith exit).using(
                        SizeTransform(clip = false) { _, _ ->
                            tween(240, easing = FastOutSlowInEasing)
                        },
                    )
                },
                label = "history-calendar-month-slide",
            ) { monthState ->
                val rowGap = when {
                    isNarrowScreen && monthState.rowCount >= 6 -> 2.dp
                    isNarrowScreen || monthState.rowCount >= 6 -> 4.dp
                    else -> 6.dp
                }
                val cellSize = when {
                    isNarrowScreen && monthState.rowCount >= 6 -> 34.dp
                    isNarrowScreen -> 37.dp
                    monthState.rowCount >= 6 -> 38.dp
                    else -> 41.dp
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history-calendar-grid"),
                    verticalArrangement = Arrangement.spacedBy(rowGap),
                ) {
                    monthState.cells.chunked(7).forEach { week ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            week.forEach { cell ->
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    HistoryCalendarDayCell(
                                        cell = cell,
                                        size = cellSize,
                                        isNarrowScreen = isNarrowScreen,
                                        onSelectDate = onSelectDate,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HistoryCalendarLegend(
                isNarrowScreen = isNarrowScreen,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (isNarrowScreen) 8.dp else 11.dp, start = 4.dp, end = 4.dp),
            )
        }
        HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryCalendarMonthBlock(
    calendar: HistoryCalendarMonthState,
    tonnage: TonnageComparison?,
    tonnageMode: TonnageDisplayMode,
    isNarrowScreen: Boolean,
    horizontalPadding: Dp,
    onOpenPicker: () -> Unit,
    onGoToday: () -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = horizontalPadding,
                vertical = if (isNarrowScreen) 9.dp else 11.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(if (isNarrowScreen) 3.dp else 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .testTag("history-calendar-month-picker-button")
                    .semantics { contentDescription = "Выбрать месяц и год" }
                    .clickable(onClick = onOpenPicker)
                    .padding(top = 2.dp, bottom = 2.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = calendar.monthNameUppercase,
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = if (isNarrowScreen) 16.sp else 19.sp,
                        lineHeight = if (isNarrowScreen) 20.sp else 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = calendar.year.toString(),
                    style = FittyTheme.typography.metric.copy(
                        fontSize = if (isNarrowScreen) 14.5.sp else 16.sp,
                        lineHeight = if (isNarrowScreen) 16.sp else 18.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = FittyTheme.colors.textDim,
                    maxLines = 1,
                    softWrap = false,
                )
                CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                    FittyGlyph(FittyIcon.ChevronDown, size = 14.dp)
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(if (isNarrowScreen) 4.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (calendar.showTodayAction) {
                    Surface(
                        onClick = onGoToday,
                        modifier = Modifier
                            .height(if (isNarrowScreen) 28.dp else 30.dp)
                            .testTag("history-calendar-today-button"),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, FittyTheme.colors.primaryBorder),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = if (isNarrowScreen) 8.dp else 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Сегодня",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = if (isNarrowScreen) 11.sp else 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
                CalendarArrowButton(
                    icon = FittyIcon.Back,
                    contentDescription = "Предыдущий месяц",
                    enabled = calendar.canGoPrevious,
                    size = if (isNarrowScreen) 36.dp else 40.dp,
                    iconSize = if (isNarrowScreen) 17.dp else 18.dp,
                    tag = "history-calendar-prev-month",
                    onClick = onPreviousMonth,
                )
                CalendarArrowButton(
                    icon = FittyIcon.ArrowForward,
                    contentDescription = "Следующий месяц",
                    enabled = calendar.canGoNext,
                    size = if (isNarrowScreen) 36.dp else 40.dp,
                    iconSize = if (isNarrowScreen) 17.dp else 18.dp,
                    tag = "history-calendar-next-month",
                    onClick = onNextMonth,
                )
            }
        }

        MonthlyTotalsSubtitle(
            totals = calendar.totals,
            showTonnage = tonnage == null && tonnageMode != TonnageDisplayMode.ESTIMATED,
        )
        tonnage?.let {
            TonnageCard(it, tonnageMode, Modifier.fillMaxWidth().testTag("history-monthly-tonnage"), monthly = true)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyTotalsSubtitle(totals: HistoryCalendarMonthlyTotals, showTonnage: Boolean) {
    val valueStyle = FittyTheme.typography.metric.copy(
        fontSize = 15.5.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Bold,
    )
    val unitStyle = MaterialTheme.typography.bodySmall.copy(
        fontSize = 12.sp,
        lineHeight = 18.sp,
    )
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val dimColor = FittyTheme.colors.textDim
    val limeColor = MaterialTheme.colorScheme.primary

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history-calendar-monthly-totals")
            .semantics { contentDescription = "Сводка за месяц" },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        FittyMetricText(
            value = totals.workoutCount.toString(),
            unit = "трен.",
            modifier = Modifier.testTag("history-monthly-count"),
            valueStyle = valueStyle.copy(color = mutedColor),
            unitStyle = unitStyle.copy(color = dimColor),
        )
        Text(
            text = "·",
            style = unitStyle,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        MonthlyMetricText(
            formatted = totals.formattedDuration,
            modifier = Modifier.testTag("history-monthly-duration"),
            valueStyle = valueStyle.copy(color = mutedColor),
            unitStyle = unitStyle.copy(color = mutedColor, fontWeight = FontWeight.SemiBold),
        )
        totals.formattedTonnage?.takeIf { showTonnage }?.let { tonnage ->
            Text(
                text = "·",
                style = unitStyle,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            MonthlyMetricText(
                formatted = tonnage,
                modifier = Modifier.testTag("history-monthly-tonnage"),
                valueStyle = valueStyle.copy(color = limeColor),
                unitStyle = unitStyle.copy(color = limeColor, fontWeight = FontWeight.Bold),
            )
        }
    }
}

@Composable
private fun MonthlyMetricText(
    formatted: String,
    valueStyle: androidx.compose.ui.text.TextStyle,
    unitStyle: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
) {
    val pairs = remember(formatted) { splitMetricPairs(formatted) }
    if (pairs != null) {
        FittyMetricText(
            metrics = pairs,
            modifier = modifier,
            valueStyle = valueStyle,
            unitStyle = unitStyle,
        )
    } else {
        Text(
            text = formatted,
            modifier = modifier,
            style = unitStyle.copy(fontFeatureSettings = "tnum"),
            maxLines = 1,
            softWrap = false,
        )
    }
}

private fun splitMetricPairs(formatted: String): List<Pair<String, String>>? {
    if (formatted.startsWith("< ")) {
        val rest = formatted.removePrefix("< ")
        val space = rest.lastIndexOf(' ')
        if (space <= 0) return null
        return listOf("< ${rest.substring(0, space)}" to rest.substring(space + 1))
    }
    val tokens = formatted.split(' ').filter { it.isNotEmpty() }
    if (tokens.size < 2) return null
    val pairs = mutableListOf<Pair<String, String>>()
    val currentNumber = StringBuilder()
    for (token in tokens) {
        val isNumeric = token.all { it.isDigit() || it == ',' || it == '.' }
        if (isNumeric) {
            if (currentNumber.isNotEmpty()) currentNumber.append(' ')
            currentNumber.append(token)
        } else {
            if (currentNumber.isEmpty()) return null
            pairs.add(currentNumber.toString() to token)
            currentNumber.clear()
        }
    }
    return if (currentNumber.isEmpty() && pairs.isNotEmpty()) pairs else null
}

@Composable
private fun CalendarArrowButton(
    icon: FittyIcon,
    contentDescription: String,
    enabled: Boolean,
    size: Dp,
    tag: String,
    iconSize: Dp = 16.dp,
    onClick: () -> Unit,
) {
    val borderColor = if (enabled) MaterialTheme.colorScheme.outlineVariant else Color.Transparent
    val iconColor = if (enabled) MaterialTheme.colorScheme.onSurface else FittyTheme.colors.textDisabled

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .border(1.dp, borderColor, CircleShape)
            .testTag(tag)
            .semantics {
                this.contentDescription = contentDescription
                role = Role.Button
            }
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides iconColor) {
            FittyGlyph(icon, size = iconSize)
        }
    }
}

@Composable
private fun HistoryCalendarDayCell(
    cell: HistoryCalendarCell,
    size: Dp,
    isNarrowScreen: Boolean,
    onSelectDate: (LocalDate) -> Unit,
) {
    val date = cell.date
    if (date == null) {
        Spacer(Modifier.size(size))
        return
    }

    val marker = cell.marker
    val hasWorkouts = marker != null
    val isSelected = cell.isSelected && hasWorkouts
    val isToday = cell.isToday
    val colors = FittyTheme.colors
    val scheme = MaterialTheme.colorScheme

    val toneColor = marker?.primaryTone?.let { toneColor(it) }
    val fillColor = when {
        isSelected -> scheme.primary
        marker != null -> {
            val alpha = if (marker.primaryTone == HistoryCalendarTone.LIGHTENED) 0.15f else 0.14f
            toneColor!!.copy(alpha = alpha)
        }
        else -> Color.Transparent
    }
    val borderColor = when {
        isSelected -> scheme.primary
        isToday && hasWorkouts -> scheme.primary
        isToday -> scheme.primary.copy(alpha = 0.65f)
        marker != null -> {
            val alpha = when (marker.primaryTone) {
                HistoryCalendarTone.HEAVY -> 0.52f
                HistoryCalendarTone.REGULAR -> 0.48f
                HistoryCalendarTone.LIGHT -> 0.50f
                HistoryCalendarTone.LIGHTENED -> 0.55f
            }
            toneColor!!.copy(alpha = alpha)
        }
        else -> Color.Transparent
    }
    val textColor = when {
        isSelected -> scheme.onPrimary
        hasWorkouts -> scheme.onSurface
        isToday -> scheme.onSurface
        else -> colors.textDisabled
    }

    val bgColor = scheme.background
    val ringColor = scheme.primary
    val outerTodayRing = if (isSelected && isToday) {
        Modifier.drawBehind {
            val gapStroke = 2.dp.toPx()
            val ringStroke = 1.5.dp.toPx()
            val baseRadius = this.size.minDimension / 2f
            drawCircle(
                color = bgColor,
                radius = baseRadius + gapStroke / 2f,
                style = Stroke(width = gapStroke),
            )
            drawCircle(
                color = ringColor,
                radius = baseRadius + gapStroke + ringStroke / 2f,
                style = Stroke(width = ringStroke),
            )
        }
    } else {
        Modifier
    }

    val animatedFillColor by animateColorAsState(targetValue = fillColor, label = "calendar-cell-fill")
    val animatedBorderColor by animateColorAsState(targetValue = borderColor, label = "calendar-cell-border")
    val animatedTextColor by animateColorAsState(targetValue = textColor, label = "calendar-cell-text")

    Box(
        modifier = Modifier
            .size(size)
            .then(outerTodayRing),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(animatedFillColor)
                .border(1.5.dp, animatedBorderColor, CircleShape)
                .testTag("history-calendar-day-$date")
                .semantics(mergeDescendants = true) {
                    cell.contentDescription?.let { contentDescription = it }
                    if (hasWorkouts) {
                        role = Role.Button
                        selected = isSelected
                    }
                }
                .clickable(enabled = hasWorkouts) { onSelectDate(date) },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = if (isNarrowScreen) 13.5.sp else 14.5.sp,
                        lineHeight = if (isNarrowScreen) 14.sp else 15.sp,
                        fontWeight = if (hasWorkouts) FontWeight.Bold else FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = animatedTextColor,
                    maxLines = 1,
                    softWrap = false,
                )
                if (isSelected && toneColor != null) {
                    Row(
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .clip(CircleShape)
                            .background(scheme.background.copy(alpha = 0.88f))
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(toneColor),
                        )
                        if (marker.showLightenedDot) {
                            Box(
                                modifier = Modifier
                                    .size(4.5.dp)
                                    .clip(CircleShape)
                                    .background(colors.loadEase),
                            )
                        }
                    }
                } else if (marker?.showLightenedDot == true) {
                    Box(
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(4.5.dp)
                            .clip(CircleShape)
                            .background(colors.loadEase),
                    )
                }
            }
        }

        if (marker != null && marker.workoutCount > 1) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-2).dp)
                    .widthIn(min = 15.dp)
                    .height(15.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) scheme.onPrimary else scheme.surfaceContainer)
                    .border(1.5.dp, scheme.background, CircleShape)
                    .padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = marker.workoutCount.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (isSelected) scheme.primary else scheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryCalendarLegend(
    isNarrowScreen: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = FittyTheme.colors
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = if (isNarrowScreen) 10.5.sp else 11.sp,
    )
    FlowRow(
        modifier = modifier.semantics { contentDescription = "Легенда нагрузок" },
        horizontalArrangement = Arrangement.spacedBy(if (isNarrowScreen) 10.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LegendSwatchItem("Тяжёлая", colors.loadHeavy, labelStyle)
        LegendSwatchItem("Обычная", colors.loadRegular, labelStyle)
        LegendSwatchItem("Лёгкая", colors.loadLight, labelStyle)
        LegendSwatchItem("Облегчена", colors.loadEase, labelStyle)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(5.5.dp)
                    .clip(CircleShape)
                    .background(colors.loadEase),
            )
            Text(
                text = "доп. облегч.",
                style = labelStyle,
                color = colors.textDim,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun LegendSwatchItem(
    label: String,
    color: Color,
    style: androidx.compose.ui.text.TextStyle,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.18f))
                .border(1.2.dp, color, CircleShape),
        )
        Text(
            text = label,
            style = style,
            color = FittyTheme.colors.textDim,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
internal fun HistorySelectedDayHeader(
    date: LocalDate,
    isToday: Boolean,
    workoutCount: Int,
    horizontalPadding: Dp,
    isNarrowScreen: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = if (isNarrowScreen) 11.dp else 14.dp,
                bottom = if (isNarrowScreen) 2.dp else 4.dp,
            )
            .testTag("history-selected-day-header"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = buildAnnotatedString {
                if (isToday) {
                    withStyle(
                        SpanStyle(
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        ),
                    ) {
                        append("Сегодня, ")
                    }
                }
                append(formatRussianDayHeading(date))
            },
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = if (isNarrowScreen) 15.5.sp else 16.5.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = formatRussianWorkoutCount(workoutCount),
            style = MaterialTheme.typography.bodySmall,
            color = FittyTheme.colors.textDim,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
internal fun HistoryEmptyMonthBox(horizontalPadding: Dp) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 14.dp)
            .testTag("history-empty-month"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "В этом месяце тренировок не было",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Листайте стрелками, свайпом по календарю или выберите другой месяц через заголовок.",
                modifier = Modifier.widthIn(max = 260.dp),
                style = MaterialTheme.typography.bodySmall,
                color = FittyTheme.colors.textDim,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun HistoryMonthYearPickerSheet(
    calendar: HistoryCalendarMonthState,
    onSelectMonth: (YearMonth) -> Unit,
    onDismiss: () -> Unit,
) {
    val minYear = calendar.range.minMonth.year
    val maxYear = calendar.range.maxMonth.year
    var pickerYear by remember(calendar.displayedMonth.year) {
        mutableIntStateOf(calendar.displayedMonth.year.coerceIn(minYear, maxYear))
    }

    FittyModalSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("history-month-picker-sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                CalendarArrowButton(
                    icon = FittyIcon.Back,
                    contentDescription = "Предыдущий год",
                    enabled = pickerYear > minYear,
                    size = 36.dp,
                    tag = "history-picker-prev-year",
                    onClick = { pickerYear -= 1 },
                )
                Text(
                    text = pickerYear.toString(),
                    style = FittyTheme.typography.metric.copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                CalendarArrowButton(
                    icon = FittyIcon.ArrowForward,
                    contentDescription = "Следующий год",
                    enabled = pickerYear < maxYear,
                    size = 36.dp,
                    tag = "history-picker-next-year",
                    onClick = { pickerYear += 1 },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Month.entries.chunked(3).forEach { rowMonths ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowMonths.forEach { month ->
                            val ym = YearMonth.of(pickerYear, month)
                            val inRange = ym >= calendar.range.minMonth && ym <= calendar.range.maxMonth
                            val isCurrent = ym == calendar.displayedMonth
                            val hasWorkouts = ym in calendar.activeMonths
                            PickerMonthButton(
                                label = formatRussianMonthShortPicker(month),
                                yearMonth = ym,
                                inRange = inRange,
                                isCurrent = isCurrent,
                                hasWorkouts = hasWorkouts,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    onSelectMonth(ym)
                                    onDismiss()
                                },
                            )
                        }
                    }
                }
            }

            val minLabel = "${formatRussianMonthNominative(calendar.range.minMonth.month)} ${calendar.range.minMonth.year}"
            val maxLabel = "${formatRussianMonthNominative(calendar.range.maxMonth.month)} ${calendar.range.maxMonth.year}"
            Text(
                text = "Диапазон: $minLabel — $maxLabel",
                style = MaterialTheme.typography.bodySmall,
                color = FittyTheme.colors.textDim,
            )
        }
    }
}

@Composable
private fun PickerMonthButton(
    label: String,
    yearMonth: YearMonth,
    inRange: Boolean,
    isCurrent: Boolean,
    hasWorkouts: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val bgColor = when {
        isCurrent -> scheme.primary
        inRange -> scheme.surface
        else -> Color.Transparent
    }
    val textColor = when {
        isCurrent -> scheme.onPrimary
        inRange && hasWorkouts -> scheme.onSurface
        inRange -> scheme.onSurfaceVariant
        else -> FittyTheme.colors.textDisabled
    }
    val borderModifier = when {
        isCurrent -> Modifier.border(1.dp, scheme.primary, shape)
        inRange && hasWorkouts -> Modifier.border(1.dp, FittyTheme.colors.surfaceHairline, shape)
        inRange -> {
            val dashColor = FittyTheme.colors.surfaceHairline
            Modifier.drawBehind {
                val stroke = 1.dp.toPx()
                val radius = 12.dp.toPx()
                drawRoundRect(
                    color = dashColor,
                    cornerRadius = CornerRadius(radius, radius),
                    style = Stroke(
                        width = stroke,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                    ),
                )
            }
        }
        else -> Modifier
    }

    Box(
        modifier = modifier
            .height(42.dp)
            .alpha(if (inRange) 1f else 0.30f)
            .clip(shape)
            .background(bgColor)
            .then(borderModifier)
            .testTag("history-picker-month-$yearMonth")
            .clickable(enabled = inRange, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                ),
                color = textColor,
                maxLines = 1,
                softWrap = false,
            )
            if (hasWorkouts) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(if (isCurrent) scheme.onPrimary else scheme.primary),
                )
            }
        }
    }
}

@Composable
private fun toneColor(tone: HistoryCalendarTone): Color = when (tone) {
    HistoryCalendarTone.HEAVY -> FittyTheme.colors.loadHeavy
    HistoryCalendarTone.REGULAR -> FittyTheme.colors.loadRegular
    HistoryCalendarTone.LIGHT -> FittyTheme.colors.loadLight
    HistoryCalendarTone.LIGHTENED -> FittyTheme.colors.loadEase
}

@Composable
private fun Modifier.historyCalendarSwipe(
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    onDrag: (delta: Float, canMove: Boolean) -> Unit,
    onDragEnd: (committed: Boolean) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
): Modifier {
    val currentCanPrev by rememberUpdatedState(canGoPrevious)
    val currentCanNext by rememberUpdatedState(canGoNext)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnPrevious by rememberUpdatedState(onPreviousMonth)
    val currentOnNext by rememberUpdatedState(onNextMonth)
    return pointerInput(Unit) {
        val thresholdPx = 28.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var totalDrag = 0f
            var vertical = false
            val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
                val travel = change.position - down.position
                vertical = vertical || abs(travel.y) > abs(travel.x)
                if (!vertical) {
                    change.consume()
                    totalDrag = overSlop
                    val canMove = if (totalDrag < 0f) currentCanNext else currentCanPrev
                    currentOnDrag(overSlop, canMove)
                }
            } ?: return@awaitEachGesture

            var committed = false
            try {
                val released = horizontalDrag(start.id) { change ->
                    val dx = change.positionChange().x
                    totalDrag += dx
                    val canMove = if (totalDrag < 0f) currentCanNext else currentCanPrev
                    currentOnDrag(dx, canMove)
                    change.consume()
                }
                if (released && abs(totalDrag) >= thresholdPx) {
                    if (totalDrag < 0f && currentCanNext) {
                        committed = true
                        currentOnNext()
                    } else if (totalDrag > 0f && currentCanPrev) {
                        committed = true
                        currentOnPrevious()
                    }
                }
            } finally {
                currentOnDragEnd(committed)
            }
        }
    }
}
