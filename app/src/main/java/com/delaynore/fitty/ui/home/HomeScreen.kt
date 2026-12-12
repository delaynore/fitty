package com.delaynore.fitty.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.toWeekVariant
import com.delaynore.fitty.domain.TrainingWeekDayStatus
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.ui.buildSessionLoadLamps
import com.delaynore.fitty.ui.CompactText
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyUndoSnackbar
import com.delaynore.fitty.ui.FullWrapText
import com.delaynore.fitty.ui.ListTitleText
import com.delaynore.fitty.ui.LoadLamp
import com.delaynore.fitty.ui.LoadLampKind
import com.delaynore.fitty.ui.LoadLamps
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.PulsingLiveDot
import com.delaynore.fitty.ui.screenContentPadding
import com.delaynore.fitty.ui.theme.FittyTheme
import com.delaynore.fitty.ui.toLoadLampKind
import com.delaynore.fitty.ui.UiEventEffect
import kotlinx.coroutines.flow.drop

@Composable
internal fun HomeScreen(
    viewModel: HomeViewModel,
    onCreateProgram: () -> Unit,
    onPrograms: () -> Unit,
    onWorkout: (Long) -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    bottomContentPadding: Dp = 0.dp,
    canOpenWorkout: () -> Boolean = { true },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    UiEventEffect(state.pendingEvent, viewModel::consumeEvent, canHandle = canOpenWorkout) { event ->
        when (event) {
            is HomeEvent.OpenWorkout -> onWorkout(event.id)
        }
    }
    HomeContent(
        state = state,
        onCreateProgram = onCreateProgram,
        onPrograms = onPrograms,
        onWorkout = onWorkout,
        scrollState = scrollState,
        bottomContentPadding = bottomContentPadding,
        onSelectDay = viewModel::selectDay,
        onSelectWeekVariant = viewModel::selectWeekVariant,
        onLockedWeekClick = viewModel::openLockedWeekSheet,
        onSkipDayClick = viewModel::openSkipDaySheet,
        onRestoreSkippedDay = viewModel::restoreSkippedDay,
        onDismissSheet = viewModel::dismissSheet,
        onConfirmSkipDay = viewModel::confirmSkipDay,
        onOpenConfirmEndWeekEarly = viewModel::openConfirmEndWeekEarly,
        onConfirmEndWeekEarly = viewModel::confirmEndWeekEarly,
        onUndo = viewModel::undo,
        onSelectReadinessRecovered = viewModel::selectReadinessRecovered,
        onSelectReadinessFatigued = viewModel::selectReadinessFatigued,
        onSelectLighteningMode = viewModel::selectLighteningMode,
        onResetReadinessCheckIn = viewModel::resetReadinessCheckIn,
        onStartWorkout = viewModel::startWorkout,
        nowMillis = viewModel::nowMillis,
        onExpireRestTimer = viewModel::expireRestTimer,
        onOpenCancelWorkout = viewModel::openCancelWorkoutSheet,
        onConfirmCancelWorkout = viewModel::confirmCancelWorkout,
    )
}

@Composable
private fun HomeContent(
    state: HomeUiState,
    onCreateProgram: () -> Unit,
    onPrograms: () -> Unit,
    onWorkout: (Long) -> Unit,
    scrollState: ScrollState,
    bottomContentPadding: Dp,
    onSelectDay: (Long) -> Unit,
    onSelectWeekVariant: (TrainingWeekVariant) -> Unit,
    onLockedWeekClick: () -> Unit,
    onSkipDayClick: () -> Unit,
    onRestoreSkippedDay: () -> Unit,
    onDismissSheet: () -> Unit,
    onConfirmSkipDay: () -> Unit,
    onOpenConfirmEndWeekEarly: () -> Unit,
    onConfirmEndWeekEarly: () -> Unit,
    onUndo: () -> Unit,
    onSelectReadinessRecovered: () -> Unit,
    onSelectReadinessFatigued: () -> Unit,
    onSelectLighteningMode: (SessionLighteningMode) -> Unit,
    onResetReadinessCheckIn: () -> Unit,
    onStartWorkout: () -> Unit,
    nowMillis: () -> Long,
    onExpireRestTimer: (Long) -> Unit,
    onOpenCancelWorkout: () -> Unit,
    onConfirmCancelWorkout: () -> Unit,
) {
    val program = state.program
    val selectedDay = state.selectedDay
    val hasActiveWorkout = state.inProgressWorkout != null
    val showDays = !state.loading && program != null
    Column(
        Modifier.fillMaxSize().padding(screenContentPadding(bottomContentPadding)),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Layout(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(scrollState),
            content = {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    PageHeader("Fitty")
                    val hero = state.activeWorkoutHero
                    if (hero != null) {
                        HomeActiveWorkoutHeroCard(
                            hero = hero,
                            busy = state.busy,
                            nowMillis = nowMillis,
                            onExpireRestTimer = onExpireRestTimer,
                            onContinueWorkout = onWorkout,
                            onCancelClick = onOpenCancelWorkout,
                        )
                    }
                    when {
                        state.loading -> CircularProgressIndicator()
                        program == null -> EmptyProgramsCard(onCreateProgram = onCreateProgram)
                        else -> {
                            val trainingWeek = state.trainingWeek

                            HomeProgramCard(
                                program = program,
                                trainingWeek = trainingWeek,
                                hasActiveWorkout = hasActiveWorkout,
                                isActiveWorkoutInCurrentProgram = state.isActiveWorkoutInCurrentProgram,
                                runningDayId = state.runningDayId,
                                busy = state.busy,
                                onPrograms = onPrograms,
                                onSelectWeekVariant = onSelectWeekVariant,
                                onLockedWeekClick = onLockedWeekClick,
                            )

                            if (state.showReadinessCheckIn) {
                                HomeReadinessCheckInCard(
                                    answer = state.readinessAnswer,
                                    selectedMode = state.selectedLighteningMode,
                                    busy = state.busy,
                                    onSelectRecovered = onSelectReadinessRecovered,
                                    onSelectFatigued = onSelectReadinessFatigued,
                                    onSelectMode = onSelectLighteningMode,
                                    onReset = onResetReadinessCheckIn,
                                )
                            }

                            val sectionTitle = when {
                                hasActiveWorkout -> "Дни программы · просмотр"
                                trainingWeek != null -> "Тренировочный день · ${trainingWeek.todoCount} осталось"
                                else -> "Тренировочный день · ${program.days.size}"
                            }
                            Text(
                                text = sectionTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
                if (showDays && program != null) {
                    HomeTrainingDayCard(
                        state = state,
                        days = program.days,
                        onSelectDay = onSelectDay,
                        onSkipDayClick = onSkipDayClick,
                        onRestoreSkippedDay = onRestoreSkippedDay,
                    )
                }
            },
        ) { children, constraints ->
            // The scroll container preserves the viewport height as the minimum.
            val viewport = constraints.minHeight
            val header = children.first().measure(constraints.copy(minHeight = 0))
            val cardTop = header.height + 12.dp.roundToPx()
            val minCardHeight = minOf(viewport, 248.dp.roundToPx())
            val cardHeight = maxOf(minCardHeight, viewport - cardTop)
            val card = children.getOrNull(1)?.measure(Constraints.fixed(constraints.maxWidth, cardHeight))
            val height = if (card == null) maxOf(viewport, header.height) else cardTop + cardHeight
            layout(constraints.maxWidth, height) {
                header.placeRelative(0, 0)
                card?.placeRelative(0, cardTop)
            }
        }
        state.undoBanner?.let { undo ->
            FittyUndoSnackbar(
                undoKey = undo.key,
                message = undo.message,
                enabled = !state.busy,
                onUndo = onUndo,
                modifier = Modifier
                    .testTag("home-undo-snackbar"),
            )
        }
        if (showDays && program != null && selectedDay != null && !hasActiveWorkout) {
            val isPreWorkoutLightened = state.selectedLighteningMode != null
            val ctaLabel = homeStartCtaLabel(
                alternatingWeeks = program.alternatingWeeks,
                dayName = selectedDay.name,
                dayStatus = state.selectedDayStatus,
                isLightened = isPreWorkoutLightened,
            )
            val buttonColors = if (state.isLightWeek) {
                ButtonDefaults.buttonColors(
                    containerColor = FittyTheme.colors.loadLight,
                    contentColor = FittyTheme.colors.onLoadLight,
                )
            } else {
                ButtonDefaults.buttonColors()
            }
            Button(
                onClick = onStartWorkout,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("home-start-workout-button"),
                enabled = !state.busy && selectedDay.exercises.isNotEmpty(),
                colors = buttonColors,
                border = if (isPreWorkoutLightened) {
                    BorderStroke(2.dp, FittyTheme.colors.loadEase)
                } else {
                    null
                },
            ) {
                CompactText(ctaLabel)
            }
        }
    }

    state.sheet?.let { activeSheet ->
        HomeTrainingWeekSheet(
            sheet = activeSheet,
            busy = state.busy,
            error = state.error,
            onDismiss = onDismissSheet,
            onConfirmSkipDay = onConfirmSkipDay,
            onOpenConfirmEndWeekEarly = onOpenConfirmEndWeekEarly,
            onConfirmEndWeekEarly = onConfirmEndWeekEarly,
            onConfirmCancelWorkout = onConfirmCancelWorkout,
        )
    }
}

@Composable
private fun EmptyProgramsCard(onCreateProgram: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Тренировочные программы", style = MaterialTheme.typography.titleLarge)
            Text("Добавь тренировочный день и упражнение, чтобы начать тренировку.")
            Button(
                onClick = onCreateProgram,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
                Text("Создать программу")
            }
        }
    }
}

@Composable
private fun HomeProgramCard(
    program: TrainingProgram,
    trainingWeek: HomeTrainingWeekUi?,
    hasActiveWorkout: Boolean,
    isActiveWorkoutInCurrentProgram: Boolean,
    runningDayId: Long?,
    busy: Boolean,
    onPrograms: () -> Unit,
    onSelectWeekVariant: (TrainingWeekVariant) -> Unit,
    onLockedWeekClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onPrograms)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Мои программы",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    )
                    ListTitleText(
                        text = program.name,
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                FittyGlyph(FittyIcon.ChevronRight, size = 20.dp)
            }

            if (trainingWeek != null) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f),
                )
                TrainingWeekFooter(
                    days = program.days,
                    trainingWeek = trainingWeek,
                    hasActiveWorkout = hasActiveWorkout,
                    isActiveWorkoutInCurrentProgram = isActiveWorkoutInCurrentProgram,
                    runningDayId = runningDayId,
                    busy = busy,
                    onSelectWeekVariant = onSelectWeekVariant,
                    onLockedWeekClick = onLockedWeekClick,
                )
            }
        }
    }
}

@Composable
private fun TrainingWeekFooter(
    days: List<TrainingDay>,
    trainingWeek: HomeTrainingWeekUi,
    hasActiveWorkout: Boolean,
    isActiveWorkoutInCurrentProgram: Boolean,
    runningDayId: Long?,
    busy: Boolean,
    onSelectWeekVariant: (TrainingWeekVariant) -> Unit,
    onLockedWeekClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .testTag("home-week-footer"),
    ) {
        if (!trainingWeek.isLocked) {
            UnlockedWeekToggleFooter(
                trainingWeek = trainingWeek,
                busy = busy,
                onSelectWeekVariant = onSelectWeekVariant,
            )
        } else {
            LockedWeekProgressFooter(
                days = days,
                trainingWeek = trainingWeek,
                hasActiveWorkout = hasActiveWorkout,
                isActiveWorkoutInCurrentProgram = isActiveWorkoutInCurrentProgram,
                runningDayId = runningDayId,
                onLockedWeekClick = onLockedWeekClick,
            )
        }
    }
}

@Composable
private fun UnlockedWeekToggleFooter(
    trainingWeek: HomeTrainingWeekUi,
    busy: Boolean,
    onSelectWeekVariant: (TrainingWeekVariant) -> Unit,
) {
    val metaColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.80f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Новый проход · ${trainingWeek.totalCount} дн.",
            style = MaterialTheme.typography.bodySmall,
            color = metaColor,
        )
        Text(
            text = "Смена до старта",
            style = MaterialTheme.typography.bodySmall,
            color = metaColor,
        )
    }
    Spacer(Modifier.height(6.dp))
    val isLightSelected = trainingWeek.variant == TrainingWeekVariant.LIGHT
    val pillColor by animateColorAsState(
        targetValue = if (isLightSelected) FittyTheme.colors.loadLight else MaterialTheme.colorScheme.primary,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "home-week-pill-color",
    )
    Surface(
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.42f),
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f)),
    ) {
        val segmentGap = 4.dp
        val segmentHeight = 36.dp
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
        ) {
            val segmentWidth = ((maxWidth - segmentGap) / 2f).coerceAtLeast(0.dp)
            val pillOffset by animateDpAsState(
                targetValue = if (isLightSelected) segmentWidth + segmentGap else 0.dp,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "home-week-pill-offset",
            )
            Box(
                modifier = Modifier
                    .offset { IntOffset(pillOffset.roundToPx(), 0) }
                    .width(segmentWidth)
                    .height(segmentHeight)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(pillColor),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(segmentGap),
            ) {
                WeekVariantSegment(
                    label = if (trainingWeek.proposedVariant == TrainingWeekVariant.HEAVY) {
                        "Тяжёлая · план"
                    } else {
                        "Тяжёлая"
                    },
                    lampKind = LoadLampKind.Heavy,
                    selected = !isLightSelected,
                    activeContentColor = MaterialTheme.colorScheme.onPrimary,
                    enabled = !busy,
                    testTag = "home-week-toggle-heavy",
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectWeekVariant(TrainingWeekVariant.HEAVY) },
                )
                WeekVariantSegment(
                    label = if (trainingWeek.proposedVariant == TrainingWeekVariant.LIGHT) {
                        "Лёгкая · план"
                    } else {
                        "Лёгкая"
                    },
                    lampKind = LoadLampKind.PlannedLight,
                    selected = isLightSelected,
                    activeContentColor = FittyTheme.colors.onLoadLight,
                    enabled = !busy,
                    testTag = "home-week-toggle-light",
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectWeekVariant(TrainingWeekVariant.LIGHT) },
                )
            }
        }
    }
}

@Composable
private fun WeekVariantSegment(
    label: String,
    lampKind: LoadLampKind,
    selected: Boolean,
    activeContentColor: Color,
    enabled: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            activeContentColor
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.74f)
        },
        animationSpec = tween(durationMillis = 180),
        label = "home-week-segment-text-$testTag",
    )
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .selectable(
                selected = selected,
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .height(36.dp)
            .padding(horizontal = 6.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LoadLamp(kind = lampKind)
        CompactText(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
        )
    }
}

@Composable
private fun LockedWeekProgressFooter(
    days: List<TrainingDay>,
    trainingWeek: HomeTrainingWeekUi,
    hasActiveWorkout: Boolean,
    isActiveWorkoutInCurrentProgram: Boolean,
    runningDayId: Long?,
    onLockedWeekClick: () -> Unit,
) {
    val isLight = trainingWeek.variant == TrainingWeekVariant.LIGHT
    val weekLamp = trainingWeek.variant.toLoadLampKind()
    val pillLabel = when {
        trainingWeek.resolvedCount == 0 && isActiveWorkoutInCurrentProgram ->
            if (isLight) "Лёгкая · идёт 1-й день" else "Тяжёлая · идёт 1-й день"
        else -> weekLamp.label
    }
    val pillContainer = if (isLight) {
        FittyTheme.colors.loadLightContainer.copy(alpha = 0.88f)
    } else {
        MaterialTheme.colorScheme.background.copy(alpha = 0.34f)
    }
    val pillBorder = if (isLight) {
        FittyTheme.colors.loadLight.copy(alpha = 0.46f)
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.22f)
    }
    val pillContentColor = if (isLight) {
        FittyTheme.colors.onLoadLightContainer
    } else {
        FittyTheme.colors.homeLockedHeavyText
    }

    val labelStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
    val labelLineHeight = with(LocalDensity.current) { labelStyle.lineHeight.toDp() }

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onLockedWeekClick)
            .padding(vertical = 2.dp)
            .testTag("home-week-locked-row"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            color = pillContainer,
            contentColor = pillContentColor,
            shape = CircleShape,
            border = BorderStroke(1.dp, pillBorder),
            modifier = Modifier.align(Alignment.CenterVertically),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.height(labelLineHeight),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FittyGlyph(FittyIcon.Lock, size = 13.dp)
                    LoadLamp(kind = weekLamp)
                }
                FullWrapText(text = pillLabel, style = labelStyle)
            }
        }
        FlowRow(
            modifier = Modifier
                .align(Alignment.CenterVertically)
                .padding(start = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            days.forEach { day ->
                val status = trainingWeek.statusOf(day.id)
                val isRunningTodo = hasActiveWorkout &&
                    runningDayId == day.id &&
                    status == TrainingWeekDayStatus.TODO
                TrainingWeekProgressDot(
                    modifier = Modifier.align(Alignment.CenterVertically),
                    status = status,
                    isLight = isLight,
                    isRunningTodo = isRunningTodo,
                )
            }
            Spacer(Modifier.width(3.dp))
            Text(
                text = "${trainingWeek.resolvedCount}/${trainingWeek.totalCount}",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f),
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .padding(start = 8.dp)
                    .testTag("home-week-progress-count"),
            )
        }
    }
}

@Composable
private fun TrainingWeekProgressDot(
    status: TrainingWeekDayStatus,
    isLight: Boolean,
    isRunningTodo: Boolean,
    modifier: Modifier = Modifier,
) {
    val filledColor = if (isLight) FittyTheme.colors.loadLight else FittyTheme.colors.loadHeavy
    val ringColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.48f)
    val skippedColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.32f)
    val runningStrokeColor = MaterialTheme.colorScheme.primary
    val runningFillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)

    Canvas(modifier.size(8.dp)) {
        val strokeWidth = 1.5.dp.toPx()
        val radius = (size.minDimension - strokeWidth) / 2f
        when {
            status == TrainingWeekDayStatus.COMPLETED -> {
                drawCircle(color = filledColor)
            }
            status == TrainingWeekDayStatus.SKIPPED -> {
                drawCircle(
                    color = skippedColor,
                    radius = radius,
                    style = Stroke(
                        width = strokeWidth,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)),
                    ),
                )
            }
            isRunningTodo -> {
                drawCircle(color = runningFillColor, radius = radius)
                drawCircle(color = runningStrokeColor, radius = radius, style = Stroke(width = strokeWidth))
            }
            else -> {
                drawCircle(color = ringColor, radius = radius, style = Stroke(width = strokeWidth))
            }
        }
    }
}

@Composable
private fun HomeDayTabs(
    days: List<TrainingDay>,
    selectedDayId: Long?,
    trainingWeek: HomeTrainingWeekUi?,
    isLightWeek: Boolean,
    runningDayId: Long?,
    onSelectDay: (Long) -> Unit,
) {
    val dayList = rememberLazyListState()
    val selectedIndex = days.indexOfFirst { it.id == selectedDayId }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 16.dp, vertical = 2.dp),
    ) {
        val chipPadding = when (days.size) {
            1 -> 45.dp
            2 -> 39.dp
            3 -> 33.dp
            else -> 29.dp
        }
        val peek = if (days.size > 1) 24.dp else 0.dp
        val chipWidthLimit = (maxWidth - peek).coerceIn(100.dp, 250.dp).coerceAtMost(maxWidth)
        val edgeColor = MaterialTheme.colorScheme.surfaceContainerLow
        val fadeWidth = 12.dp
        val inset = with(LocalDensity.current) { fadeWidth.roundToPx() }
        LaunchedEffect(dayList, selectedDayId, selectedIndex, inset) {
            if (selectedIndex < 0) return@LaunchedEffect
            val layout = dayList.layoutInfo
            val item = layout.visibleItemsInfo.firstOrNull { it.index == selectedIndex }
            if (item == null) {
                dayList.animateScrollToItem(selectedIndex, scrollOffset = -inset)
            } else {
                val start = item.offset - layout.viewportStartOffset - inset
                val end = item.offset + item.size - layout.viewportEndOffset + inset
                val delta = minOf(start, 0) + maxOf(end, 0)
                if (delta != 0) dayList.animateScrollBy(delta.toFloat(), tween(200, easing = LinearOutSlowInEasing))
            }
        }
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home-day-chips")
                .drawWithCache {
                    val width = fadeWidth.toPx()
                    val clear = edgeColor.copy(alpha = 0f)
                    val start = Brush.horizontalGradient(listOf(edgeColor, clear), endX = width)
                    val end = Brush.horizontalGradient(listOf(clear, edgeColor), startX = size.width - width)
                    onDrawWithContent {
                        drawContent()
                        if (dayList.canScrollBackward) drawRect(start)
                        if (dayList.canScrollForward) drawRect(end)
                    }
                }
                .pointerInput(Unit) {
                    // Keep horizontal gestures in the row even when all days fit.
                    detectHorizontalDragGestures { _, _ -> }
                },
            state = dayList,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            items(days, key = { it.id }) { day ->
                HomeDayChip(
                    day = day,
                    selected = day.id == selectedDayId,
                    status = trainingWeek?.statusOf(day.id),
                    isLightWeek = isLightWeek,
                    horizontalPadding = chipPadding,
                    maxWidth = chipWidthLimit,
                    isRunning = runningDayId == day.id,
                    onClick = { onSelectDay(day.id) },
                )
            }
        }
        if (dayList.canScrollBackward) {
            FittyGlyph(
                FittyIcon.ChevronRight,
                modifier = Modifier.align(Alignment.CenterStart).offset(x = (-16).dp).rotate(180f),
                size = 16.dp,
            )
        }
        if (dayList.canScrollForward) {
            FittyGlyph(
                FittyIcon.ChevronRight,
                modifier = Modifier.align(Alignment.CenterEnd).offset(x = 16.dp),
                size = 16.dp,
            )
        }
    }
}

@Composable
private fun HomeDayChip(
    day: TrainingDay,
    selected: Boolean,
    status: TrainingWeekDayStatus?,
    isLightWeek: Boolean,
    horizontalPadding: Dp,
    maxWidth: Dp,
    isRunning: Boolean,
    onClick: () -> Unit,
) {
    val shape = CircleShape
    val containerColor = when {
        selected && isLightWeek -> FittyTheme.colors.loadLight
        selected -> MaterialTheme.colorScheme.primary
        isRunning -> FittyTheme.colors.homeChipRunningBg
        status == TrainingWeekDayStatus.COMPLETED -> FittyTheme.colors.homeChipDoneBg
        status == TrainingWeekDayStatus.SKIPPED -> FittyTheme.colors.homeChipSkippedBg
        else -> Color.Transparent
    }
    val contentColor = when {
        selected && isLightWeek -> FittyTheme.colors.onLoadLight
        selected -> MaterialTheme.colorScheme.onPrimary
        isRunning -> MaterialTheme.colorScheme.onPrimaryContainer
        status == TrainingWeekDayStatus.COMPLETED -> FittyTheme.colors.homeChipDoneText
        status == TrainingWeekDayStatus.SKIPPED -> FittyTheme.colors.homeChipSkippedText
        else -> MaterialTheme.colorScheme.onSurface
    }
    val solidBorder = when {
        selected -> null
        isRunning -> BorderStroke(1.5.dp, FittyTheme.colors.primaryBorder)
        status == TrainingWeekDayStatus.COMPLETED -> BorderStroke(1.5.dp, FittyTheme.colors.homeChipDoneBorder)
        status == TrainingWeekDayStatus.SKIPPED -> null
        else -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    val skippedBorderColor = FittyTheme.colors.homeChipSkippedBorder
    val dashedModifier = if (!selected && !isRunning && status == TrainingWeekDayStatus.SKIPPED) {
        Modifier.drawBehind {
            val strokePx = 1.5.dp.toPx()
            val radiusPx = size.minDimension / 2f
            drawRoundRect(
                color = skippedBorderColor,
                cornerRadius = CornerRadius(radiusPx, radiusPx),
                style = Stroke(
                    width = strokePx,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                ),
            )
        }
    } else {
        Modifier
    }

    val interactions = remember { MutableInteractionSource() }
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = shape,
        border = solidBorder,
        modifier = Modifier
            .widthIn(min = minOf(100.dp, maxWidth), max = maxWidth)
            .selectable(
                selected = selected,
                interactionSource = interactions,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .testTag("home-day-chip-${day.id}")
            .padding(vertical = 8.dp)
            .heightIn(min = 32.dp)
            .then(dashedModifier),
    ) {
        Row(
            modifier = Modifier
                .indication(interactions, ripple())
                .padding(horizontal = horizontalPadding, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                text = day.name,
                modifier = Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    textDecoration = if (!selected && !isRunning && status == TrainingWeekDayStatus.SKIPPED) {
                        TextDecoration.LineThrough
                    } else {
                        TextDecoration.None
                    },
                ),
                color = contentColor,
            )
            if (isRunning) {
                PulsingLiveDot(
                    color = if (selected) contentColor else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("home-day-chip-live-dot-${day.id}"),
                )
            } else {
                when (status) {
                    TrainingWeekDayStatus.COMPLETED -> {
                        DayChipStatusBadge(
                            symbol = "✓",
                            backgroundColor = if (selected) {
                                MaterialTheme.colorScheme.background.copy(alpha = 0.16f)
                            } else {
                                FittyTheme.colors.badgeDone
                            },
                            contentColor = if (selected) contentColor else MaterialTheme.colorScheme.primary,
                        )
                    }
                    TrainingWeekDayStatus.SKIPPED -> {
                        DayChipStatusBadge(
                            symbol = "⊘",
                            backgroundColor = if (selected) {
                                MaterialTheme.colorScheme.background.copy(alpha = 0.16f)
                            } else {
                                FittyTheme.colors.homeChipSkippedBadgeBg
                            },
                            contentColor = if (selected) contentColor else FittyTheme.colors.homeChipSkippedBadgeText,
                        )
                    }
                    TrainingWeekDayStatus.TODO, null -> Unit
                }
            }
        }
    }
}

@Composable
private fun DayChipStatusBadge(
    symbol: String,
    backgroundColor: Color,
    contentColor: Color,
) {
    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(backgroundColor),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = contentColor,
        )
    }
}

@Composable
private fun HomeTrainingDayCard(
    state: HomeUiState,
    days: List<TrainingDay>,
    onSelectDay: (Long) -> Unit,
    onSkipDayClick: () -> Unit,
    onRestoreSkippedDay: () -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val day = state.selectedDay
    val currentOnSelectDay by rememberUpdatedState(onSelectDay)
    val selectedIndex = days.indexOfFirst { it.id == day?.id }
    var previewIndex by remember(selectedIndex, days) { mutableIntStateOf(selectedIndex) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        HomeDayTabs(
            days = days,
            selectedDayId = days.getOrNull(previewIndex)?.id,
            trainingWeek = state.trainingWeek,
            isLightWeek = state.isLightWeek,
            runningDayId = state.runningDayId,
            onSelectDay = onSelectDay,
        )
        if (day == null) return@Column
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        val pager = rememberPagerState(initialPage = selectedIndex) { days.size }
        LaunchedEffect(pager, selectedIndex) {
            if (pager.currentPage != selectedIndex) {
                pager.animateScrollToPage(selectedIndex, animationSpec = tween(180, easing = LinearOutSlowInEasing))
            }
        }
        LaunchedEffect(pager, days, selectedIndex) {
            // Move the tabs with the drag, but commit the workout day only after release.
            snapshotFlow { pager.currentPage to pager.isScrollInProgress }
                .drop(1)
                .collect { (index, scrolling) ->
                    if (!scrolling || pager.settledPage == selectedIndex) previewIndex = index
                    if (!scrolling && index != selectedIndex) currentOnSelectDay(days[index].id)
                }
        }
        HorizontalPager(
            state = pager,
            flingBehavior = PagerDefaults.flingBehavior(
                state = pager,
                snapAnimationSpec = tween(150, easing = LinearOutSlowInEasing),
            ),
            key = { days[it].id },
            verticalAlignment = Alignment.Top,
            modifier = Modifier
                .fillMaxSize()
                .testTag("home-day-exercises")
                .pointerInput(Unit) {
                    // Keep swipes at either boundary inside the card.
                    detectHorizontalDragGestures { _, _ -> }
                },
        ) { index ->
            DayExercises(days[index], days, state, onSkipDayClick, onRestoreSkippedDay)
        }
    }
}

@Composable
private fun DayExercises(
    day: TrainingDay,
    days: List<TrainingDay>,
    state: HomeUiState,
    onSkipDayClick: () -> Unit,
    onRestoreSkippedDay: () -> Unit,
) {
    val selected = day.id == state.activeDayId
    val actionsEnabled = !state.busy && selected
    val exercises = remember(day, state.program, state.isLightWeek, state.selectedLighteningMode, state.runningDayId, state.runningDayExercises) {
        state.exercisesFor(day)
    }
    val status = state.trainingWeek?.statusOf(day.id)
    val trainingWeek = state.trainingWeek
    val hasActiveWorkout = state.inProgressWorkout != null
    val isPreWorkoutLightened = !hasActiveWorkout && state.selectedLighteningMode != null
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val style = MaterialTheme.typography.titleSmall
                    val measurer = rememberTextMeasurer()
                    val width = constraints.maxWidth
                    val lines = remember(days, measurer, style, width) {
                        days.maxOf { candidate ->
                            measurer.measure(
                                text = candidate.name,
                                style = style,
                                constraints = Constraints(maxWidth = width),
                            ).lineCount
                        }
                    }
                    Text(
                        text = day.name,
                        modifier = if (selected) Modifier.testTag("home-selected-day-title") else Modifier,
                        style = style,
                        minLines = lines,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${exercises.size} упр.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FittyTheme.colors.textDim,
                    )
                    if (day.id == state.runningDayId) {
                        Text(
                            text = "· идёт сейчас",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        val metaLamps = buildSessionLoadLamps(
                            weekVariant = trainingWeek?.variant?.toWeekVariant() ?: WeekVariant.REGULAR,
                            isLightened = isPreWorkoutLightened,
                        )
                        if (metaLamps.isNotEmpty()) {
                            LoadLamps(lamps = metaLamps)
                        }
                        if (isPreWorkoutLightened) {
                            Text(
                                text = "Облегчён",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = FittyTheme.colors.onLoadEaseContainer,
                                modifier = Modifier.testTag("home-preview-lightened-label"),
                            )
                        }
                    }
                }
            }
            if (trainingWeek != null) {
                Box(Modifier.widthIn(max = 144.dp)) {
                    when {
                        status == TrainingWeekDayStatus.COMPLETED -> {
                            Text(
                                text = "Выполнен в проходе",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = FittyTheme.colors.doneCheckTint,
                            )
                        }
                        !hasActiveWorkout && status == TrainingWeekDayStatus.TODO -> {
                            Surface(
                                color = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                shape = MaterialTheme.shapes.extraSmall,
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .clickable(enabled = actionsEnabled, role = Role.Button, onClick = onSkipDayClick)
                                    .testTag("home-skip-day-button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    FittyGlyph(FittyIcon.Skip, size = 13.dp)
                                    CompactText(
                                        text = "Пропустить день",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        !hasActiveWorkout && status == TrainingWeekDayStatus.SKIPPED -> {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(enabled = actionsEnabled, role = Role.Button, onClick = onRestoreSkippedDay)
                                    .testTag("home-restore-day-button"),
                            ) {
                                CompactText(
                                    text = "Вернуть в неделю",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }
                    }
                }
            }
        }

        exercises.forEachIndexed { index, exercise ->
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            val nameColor = when (exercise.liveBadge) {
                is HomeExerciseLiveBadge.Done -> MaterialTheme.colorScheme.onSurfaceVariant
                is HomeExerciseLiveBadge.Current -> MaterialTheme.colorScheme.onPrimaryContainer
                null -> MaterialTheme.colorScheme.onSurface
            }
            val nameStyle = if (exercise.liveBadge is HomeExerciseLiveBadge.Current) {
                MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            } else {
                MaterialTheme.typography.bodyMedium
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "%02d".format(index + 1),
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = FittyTheme.colors.textDim,
                    modifier = Modifier.widthIn(min = 22.dp),
                )
                ListTitleText(
                    text = exercise.name,
                    modifier = Modifier.weight(1f),
                    style = nameStyle,
                    color = nameColor,
                )
                when (val badge = exercise.liveBadge) {
                    is HomeExerciseLiveBadge.Done -> HomeLiveExercisePill(text = badge.text, isDone = true)
                    is HomeExerciseLiveBadge.Current -> HomeLiveExercisePill(text = badge.text, isDone = false)
                    null -> exercise.formattedTarget?.let { target ->
                        HomeTargetTag(
                            text = target,
                            isLight = exercise.isLightTarget,
                            isLightened = exercise.isLightenedTarget,
                        )
                    }
                }
            }
        }
        if (hasActiveWorkout && day.id != state.runningDayId) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home-readonly-browse-note"),
            ) {
                Text(
                    text = "Режим просмотра · чтобы начать ${day.name}, " +
                        "завершите или отмените текущую тренировку",
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.textDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                )
            }
        }
    }
}

@Composable
private fun HomeLiveExercisePill(
    text: String,
    isDone: Boolean,
) {
    val containerColor = if (isDone) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    }
    val contentColor = if (isDone) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.primary
    }
    val border = if (isDone) null else BorderStroke(1.dp, FittyTheme.colors.primaryBorder)
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = CircleShape,
        border = border,
    ) {
        CompactText(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

@Composable
private fun HomeTargetTag(
    text: String,
    isLight: Boolean,
    isLightened: Boolean = false,
) {
    val containerColor = when {
        isLightened -> FittyTheme.colors.loadEaseContainer
        isLight -> FittyTheme.colors.loadLightContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = when {
        isLightened -> FittyTheme.colors.onLoadEaseContainer
        isLight -> FittyTheme.colors.onLoadLightContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val border = when {
        isLightened -> BorderStroke(1.dp, FittyTheme.colors.loadEaseBorder)
        isLight -> BorderStroke(1.dp, FittyTheme.colors.loadLightBorder)
        else -> null
    }
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.extraSmall,
        border = border,
    ) {
        CompactText(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

internal fun homeStartCtaLabel(
    alternatingWeeks: Boolean,
    dayName: String,
    dayStatus: TrainingWeekDayStatus?,
    isLightened: Boolean = false,
): String {
    if (!alternatingWeeks) {
        return if (isLightened) "Начать облегчённую" else "Начать тренировку"
    }
    return when (dayStatus) {
        TrainingWeekDayStatus.COMPLETED -> "Повторить · $dayName"
        TrainingWeekDayStatus.SKIPPED -> "Всё-таки начать · $dayName"
        TrainingWeekDayStatus.TODO, null ->
            if (isLightened) "Начать облегчённую · $dayName" else "Начать тренировку"
    }
}
