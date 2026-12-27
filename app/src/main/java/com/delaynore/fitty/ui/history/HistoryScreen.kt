package com.delaynore.fitty.ui.history

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.HistoryCalendarMonthState
import com.delaynore.fitty.domain.HistoryDetailsStamp
import com.delaynore.fitty.domain.HistoryLoadRibbon
import com.delaynore.fitty.domain.MachineStartingResistanceMode
import com.delaynore.fitty.domain.HistoryViewMode
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.calculateHistoryWorkoutTonnage
import com.delaynore.fitty.domain.BodyWeightLoadIncrease
import com.delaynore.fitty.ui.BodyWeightLoadIncreaseText
import com.delaynore.fitty.ui.TonnageCard
import com.delaynore.fitty.domain.formatHistoryCalendarStamp
import com.delaynore.fitty.domain.formatHistoryDetailsStamp
import com.delaynore.fitty.domain.formatHistoryExerciseTotal
import com.delaynore.fitty.domain.formatHistoryGroupedNumber
import com.delaynore.fitty.domain.formatHistoryLoadBadgeLabel
import com.delaynore.fitty.domain.formatHistorySetResult
import com.delaynore.fitty.domain.formatRussianSetCount
import com.delaynore.fitty.domain.resolveHistoryLoadRibbon
import com.delaynore.fitty.ui.CompactText
import com.delaynore.fitty.ui.FittyConfirmationSheet
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.FittyUndoSnackbar
import com.delaynore.fitty.ui.FullWrapText
import com.delaynore.fitty.ui.ListTitleText
import com.delaynore.fitty.ui.LoadLamps
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.UiEventEffect
import com.delaynore.fitty.ui.buildSessionLoadLamps
import com.delaynore.fitty.ui.screenContentPadding
import com.delaynore.fitty.ui.theme.FittyTheme
import com.delaynore.fitty.ui.workout.WorkoutSummaryAchievementsBlock

@Composable
internal fun HistoryScreen(
    viewModel: HistoryViewModel,
    listState: LazyListState = rememberLazyListState(),
    calendarListState: LazyListState = rememberLazyListState(),
    bottomContentPadding: Dp = 0.dp,
    onOpen: (Long) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    UiEventEffect(uiState.pendingEvent, viewModel::consumeEvent) { event ->
        when (event) {
            is HistoryEvent.ResetScrollToTop -> {
                calendarListState.requestScrollToItem(0)
                listState.requestScrollToItem(0)
            }
        }
    }
    HistoryContent(
        uiState = uiState,
        onOpen = onOpen,
        onSelectMode = viewModel::selectMode,
        onSelectDate = viewModel::selectDate,
        onSelectMonth = viewModel::selectMonth,
        onPreviousMonth = viewModel::previousMonth,
        onNextMonth = viewModel::nextMonth,
        onGoToday = viewModel::goToToday,
        listState = listState,
        calendarListState = calendarListState,
        bottomContentPadding = bottomContentPadding,
    )
}

@Composable
private fun HistoryContent(
    uiState: HistoryUiState,
    onOpen: (Long) -> Unit,
    onSelectMode: (HistoryViewMode) -> Unit,
    onSelectDate: (java.time.LocalDate) -> Unit,
    onSelectMonth: (java.time.YearMonth) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onGoToday: () -> Unit,
    listState: LazyListState = rememberLazyListState(),
    calendarListState: LazyListState = rememberLazyListState(),
    bottomContentPadding: Dp = 0.dp,
) {
    val isNarrowScreen = LocalConfiguration.current.screenWidthDp <= 360
    val horizontalPadding = if (isNarrowScreen) 16.dp else 20.dp
    var pickerOpen by rememberSaveable { mutableStateOf(false) }

    val history = uiState.history
    if (history == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(screenContentPadding()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PageHeader("История")
            CircularProgressIndicator()
        }
        return
    }

    Crossfade(targetState = uiState.mode, label = "history-mode") { mode ->
        when (mode) {
            HistoryViewMode.CALENDAR -> {
                val calendar = uiState.calendar
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("history-calendar-list"),
                    state = calendarListState,
                    contentPadding = PaddingValues(bottom = 14.dp + bottomContentPadding),
                ) {
                    item(key = "history-header-tabs") {
                        HistoryHeaderAndTabs(
                            mode = uiState.mode,
                            horizontalPadding = horizontalPadding,
                            onSelectMode = { nextMode ->
                                pickerOpen = false
                                onSelectMode(nextMode)
                            },
                        )
                    }
                    if (calendar != null) {
                        item(key = "history-calendar-zone") {
                            HistoryCalendarZone(
                                calendar = calendar,
                                tonnage = uiState.monthlyTonnage,
                                tonnageMode = uiState.tonnageMode,
                                isNarrowScreen = isNarrowScreen,
                                horizontalPadding = horizontalPadding,
                                onOpenPicker = { pickerOpen = true },
                                onGoToday = onGoToday,
                                onPreviousMonth = onPreviousMonth,
                                onNextMonth = onNextMonth,
                                onSelectDate = onSelectDate,
                            )
                        }
                        when {
                            calendar.range.isEmpty -> {
                                item(key = "history-empty-state") {
                                    HistoryEmptyState(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp),
                                    )
                                }
                            }
                            calendar.totals.workoutCount == 0 -> {
                                item(key = "history-empty-month") {
                                    HistoryEmptyMonthBox(horizontalPadding = horizontalPadding)
                                }
                            }
                            calendar.selectedDate != null && calendar.selectedDayWorkouts.isNotEmpty() -> {
                                val selectedDate = calendar.selectedDate
                                val isToday = calendar.cells.any { it.date == selectedDate && it.isToday }
                                item(key = "history-selected-day-header") {
                                    HistorySelectedDayHeader(
                                        date = selectedDate,
                                        isToday = isToday,
                                        workoutCount = calendar.selectedDayWorkouts.size,
                                        horizontalPadding = horizontalPadding,
                                        isNarrowScreen = isNarrowScreen,
                                    )
                                }
                                items(calendar.selectedDayWorkouts, key = { it.id }) { workout ->
                                    HistoryFeedCardItem(
                                        workout = workout,
                                        isNarrowScreen = isNarrowScreen,
                                        horizontalPadding = horizontalPadding,
                                        onOpen = onOpen,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            HistoryViewMode.LIST -> {
                if (history.isEmpty()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        HistoryHeaderAndTabs(
                            mode = uiState.mode,
                            horizontalPadding = horizontalPadding,
                            onSelectMode = onSelectMode,
                        )
                        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                            val minContentHeight = (maxHeight - bottomContentPadding).coerceAtLeast(0.dp)
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("history-feed-list"),
                                state = listState,
                                contentPadding = PaddingValues(bottom = bottomContentPadding),
                            ) {
                                item(key = "history-empty-state") {
                                    HistoryEmptyState(Modifier.fillMaxWidth().heightIn(min = minContentHeight))
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("history-feed-list"),
                        state = listState,
                        contentPadding = PaddingValues(bottom = 14.dp + bottomContentPadding),
                    ) {
                        item(key = "history-header-tabs") {
                            HistoryHeaderAndTabs(
                                mode = uiState.mode,
                                horizontalPadding = horizontalPadding,
                                onSelectMode = onSelectMode,
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        items(history, key = { it.id }) { workout ->
                            HistoryFeedCardItem(
                                workout = workout,
                                isNarrowScreen = isNarrowScreen,
                                horizontalPadding = horizontalPadding,
                                onOpen = onOpen,
                            )
                        }
                    }
                }
            }
        }
    }

    if (pickerOpen && uiState.mode == HistoryViewMode.CALENDAR) {
        uiState.calendar?.let { calendar ->
            HistoryMonthYearPickerSheet(
                calendar = calendar,
                onSelectMonth = onSelectMonth,
                onDismiss = { pickerOpen = false },
            )
        }
    }
}

@Composable
private fun HistoryFeedCardItem(
    workout: WorkoutSummary,
    isNarrowScreen: Boolean,
    horizontalPadding: Dp,
    onOpen: (Long) -> Unit,
) {
    Box(modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 4.dp)) {
        HistoryFeedCard(
            workout = workout,
            isNarrowScreen = isNarrowScreen,
            onClick = { onOpen(workout.id) },
        )
    }
}

@Composable
private fun HistoryEmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surface)
                .testTag("history-empty-icon"),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                FittyGlyph(FittyIcon.History, size = 24.dp)
            }
        }
        Text(
            text = "Завершённых тренировок пока нет",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Когда вы завершите тренировку, запись и её результаты появятся здесь.",
            modifier = Modifier.widthIn(max = 260.dp),
            style = MaterialTheme.typography.bodySmall,
            color = FittyTheme.colors.textDim,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun HistoryFeedCard(
    workout: WorkoutSummary,
    isNarrowScreen: Boolean,
    onClick: () -> Unit,
) {
    val ribbon = resolveHistoryLoadRibbon(workout.weekVariant, workout.isLightened)
    val stamp = formatHistoryCalendarStamp(workout.startedAtMillis, workout.finishedAtMillis)
    val calendarWidth = if (isNarrowScreen) 72.dp else 76.dp
    val calendarEndPadding = if (isNarrowScreen) 8.dp else 10.dp

    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history-card-${workout.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (ribbon != HistoryLoadRibbon.NONE) {
                HistoryLoadRibbonBar(
                    ribbon = ribbon,
                    modifier = Modifier.matchParentSize(),
                    tag = "history-card-ribbon-${workout.id}",
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(
                        start = if (ribbon != HistoryLoadRibbon.NONE) 16.dp else 14.dp,
                        end = 14.dp,
                        top = 12.dp,
                        bottom = 12.dp,
                    ),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (stamp != null) {
                    Row(
                        modifier = Modifier
                            .width(calendarWidth)
                            .fillMaxHeight()
                            .testTag("history-card-calendar-${workout.id}"),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = calendarEndPadding),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            FittyMetricText(
                                value = stamp.dayOfMonth,
                                unit = stamp.shortMonth,
                                valueStyle = FittyTheme.typography.metric.copy(
                                    fontSize = 27.sp,
                                    lineHeight = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                ),
                                unitStyle = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.4.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                            Box(
                                modifier = Modifier
                                    .padding(top = 5.dp, bottom = 4.dp)
                                    .width(22.dp)
                                    .height(1.dp)
                                    .background(FittyTheme.colors.surfaceHairline),
                            )
                            Text(
                                text = stamp.completionTime,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Text(
                                text = stamp.duration.orEmpty(),
                                modifier = Modifier.padding(top = 1.dp),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = FittyTheme.colors.textDim,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(FittyTheme.colors.surfaceHairline),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ListTitleText(
                        text = workout.dayName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        minLines = 2,
                    )
                    CompactText(
                        text = workout.programName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HistoryLoadBadge(
                        weekVariant = workout.weekVariant,
                        isLightened = workout.isLightened,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .testTag("history-card-badge-${workout.id}"),
                    )
                }
            }
        }
    }
}

@Composable
internal fun HistoryLoadRibbonBar(
    ribbon: HistoryLoadRibbon,
    modifier: Modifier = Modifier,
    tag: String? = null,
) {
    if (ribbon == HistoryLoadRibbon.NONE) return
    val colors = FittyTheme.colors
    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(4.dp)
                .let { if (tag != null) it.testTag(tag) else it },
        ) {
            when (ribbon) {
                HistoryLoadRibbon.NONE -> Unit
                HistoryLoadRibbon.HEAVY -> drawRect(color = colors.loadHeavy)
                HistoryLoadRibbon.LIGHT -> drawRect(color = colors.loadLight)
                HistoryLoadRibbon.LIGHTENED -> drawRect(color = colors.loadEase)
                HistoryLoadRibbon.HEAVY_LIGHTENED -> {
                    val half = size.height / 2f
                    drawRect(color = colors.loadHeavy, topLeft = Offset.Zero, size = Size(size.width, half))
                    drawRect(color = colors.loadEase, topLeft = Offset(0f, half), size = Size(size.width, size.height - half))
                }
                HistoryLoadRibbon.LIGHT_LIGHTENED -> {
                    val half = size.height / 2f
                    drawRect(color = colors.loadLight, topLeft = Offset.Zero, size = Size(size.width, half))
                    drawRect(color = colors.loadEase, topLeft = Offset(0f, half), size = Size(size.width, size.height - half))
                }
            }
        }
    }
}

@Composable
internal fun HistoryLoadBadge(
    weekVariant: WeekVariant,
    isLightened: Boolean,
    modifier: Modifier = Modifier,
) {
    val label = formatHistoryLoadBadgeLabel(weekVariant, isLightened) ?: return
    val lamps = buildSessionLoadLamps(weekVariant, isLightened)
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LoadLamps(lamps = lamps)
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun WorkoutDetailsScreen(id: Long, viewModel: WorkoutDetailsViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val leaveDetails = {
        viewModel.dismissSetUndo()
        onBack()
    }
    val currentOnBack by rememberUpdatedState(leaveDetails)
    BackHandler(enabled = state.saving || state.pendingSetUndo != null) {
        if (!state.saving) leaveDetails()
    }
    val details = state.details.takeIf { state.workoutId == id }
    val workout = details?.workout?.takeIf { it.summary.id == id }

    LaunchedEffect(details) {
        if (details != null && workout == null) currentOnBack()
    }

    WorkoutDetailsContent(
        workout = workout,
        state = state,
        onBack = leaveDetails,
        onEditSet = viewModel::openSetEditor,
        onEditSnapshot = viewModel::openSnapshotEditor,
        onChangeVariant = viewModel::openVariantChange,
        onConvertPlatesOnly = viewModel::openPlatesOnlyConversion,
        onDeleteWorkout = viewModel::openDeleteWorkoutConfirmation,
        onUndo = viewModel::restoreSet,
    )

    val activeSheet = state.activeSheet
    if (workout != null && activeSheet is WorkoutDetailsSheet.EditSet) {
        val exercise = workout.exercises.find { item -> item.sets.any { it.id == activeSheet.setId } }
        val set = exercise?.sets?.find { it.id == activeSheet.setId }
        if (exercise != null && set != null) {
            key(set.id) {
                HistorySetEditor(
                    exercise = exercise,
                    set = set,
                    lastSet = workout.exercises.sumOf { it.sets.size } == 1,
                    saving = state.saving,
                    error = state.error,
                    onDismiss = viewModel::closeSetEditor,
                    onClearError = viewModel::clearError,
                    onSave = { draft, calcBase, calcPerSide ->
                        viewModel.saveSet(set, draft, calcBase, calcPerSide)
                    },
                    onDeleteSet = { viewModel.deleteSet(set.id, exercise.name) },
                    onDeleteWorkout = viewModel::openDeleteWorkoutConfirmation,
                )
            }
        }
    }

    if (workout != null && activeSheet is WorkoutDetailsSheet.EditSnapshot) {
        val snapshotExercise = workout.exercises.find { it.id == activeSheet.exerciseId }
        if (snapshotExercise != null) {
            key(snapshotExercise.id) {
                HistorySnapshotEditorSheet(
                    exercise = snapshotExercise,
                    saving = state.saving,
                    error = state.error,
                    onDismiss = viewModel::closeSnapshotEditor,
                    onSave = { edit -> viewModel.saveSnapshotEdit(snapshotExercise.id, edit) },
                )
            }
        }
    }

    if (workout != null && activeSheet is WorkoutDetailsSheet.ChangeVariant) {
        val variantExercise = workout.exercises.find { it.id == activeSheet.exerciseId }
        if (variantExercise != null) {
            key(variantExercise.id) {
                HistoryVariantChangeSheet(
                    exercise = variantExercise,
                    catalogVariants = state.catalogVariants,
                    saving = state.saving,
                    error = state.error,
                    onDismiss = viewModel::closeVariantChange,
                    onConfirm = { replacement, updatedSets ->
                        viewModel.changeExerciseVariant(variantExercise.id, replacement, updatedSets)
                    },
                )
            }
        }
    }

    if (workout != null && activeSheet is WorkoutDetailsSheet.ConvertPlatesOnly) {
        val platesExercise = workout.exercises.find { it.id == activeSheet.exerciseId }
        if (platesExercise != null) {
            key(platesExercise.id) {
                HistoryPlatesOnlyConversionSheet(
                    currentExerciseId = platesExercise.id,
                    entries = activeSheet.entries,
                    saving = state.saving,
                    error = state.error,
                    onDismiss = viewModel::closePlatesOnlyConversion,
                    onConvert = { ids, resistanceKg ->
                        viewModel.convertPlatesOnlyEntries(ids, resistanceKg)
                    },
                )
            }
        }
    }

    if (activeSheet is WorkoutDetailsSheet.DeleteWorkout && workout != null) {
        val stamp = formatHistoryDetailsStamp(
            startedAtMillis = workout.summary.startedAtMillis,
            finishedAtMillis = workout.summary.finishedAtMillis,
        )
        val totalSets = workout.exercises.sumOf { it.sets.size }
        DeleteWorkoutConfirmationSheet(
            workout = workout,
            stamp = stamp,
            totalSets = totalSets,
            saving = state.saving,
            error = state.error,
            onConfirm = viewModel::deleteWorkout,
            onDismiss = viewModel::closeDeleteWorkoutConfirmation,
        )
    }
}

@Composable
private fun WorkoutDetailsContent(
    workout: WorkoutSession?,
    state: WorkoutDetailsUiState,
    onBack: () -> Unit,
    onEditSet: (Long) -> Unit,
    onEditSnapshot: (Long) -> Unit,
    onChangeVariant: (Long) -> Unit,
    onConvertPlatesOnly: (Long) -> Unit,
    onDeleteWorkout: () -> Unit,
    onUndo: (PendingHistorySetUndo) -> Unit,
) = Box(Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        WorkoutDetailsTopBar(
            onBack = onBack,
            enabled = !state.saving,
        )
        if (state.activeSheet !is WorkoutDetailsSheet.EditSet && state.activeSheet !is WorkoutDetailsSheet.DeleteWorkout) {
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        if (workout == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            val performedExercises = workout.exercises.filter { it.sets.isNotEmpty() }
            val stamp = formatHistoryDetailsStamp(
                startedAtMillis = workout.summary.startedAtMillis,
                finishedAtMillis = workout.summary.finishedAtMillis,
            )
            val comparison = state.details?.tonnage
            val tonnage = if (comparison == null) calculateHistoryWorkoutTonnage(performedExercises) else null
            val totalSets = performedExercises.sumOf { it.sets.size }

            WorkoutDetailsHeroCard(
                workout = workout,
                stamp = stamp,
                tonnage = tonnage,
                totalSets = totalSets,
                exerciseCount = performedExercises.size,
            )

            comparison?.let {
                TonnageCard(it, state.tonnageMode, Modifier.fillMaxWidth().testTag("workout-details-tonnage"))
            }

            state.details?.achievements?.let { achievements ->
                WorkoutSummaryAchievementsBlock(workout.summary.id, achievements)
            }

            performedExercises.forEach { exercise ->
                WorkoutDetailsExerciseCard(
                    bodyWeightLoadIncrease = state.details?.bodyWeightLoadIncreases?.get(exercise.id),
                    exercise = exercise,
                    enabled = !state.saving,
                    canChangeVariant = state.catalogVariants.isNotEmpty(),
                    onEditSet = onEditSet,
                    onEditSnapshot = { onEditSnapshot(exercise.id) },
                    onChangeVariant = { onChangeVariant(exercise.id) },
                    onConvertPlatesOnly = { onConvertPlatesOnly(exercise.id) },
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TextButton(
                    onClick = onDeleteWorkout,
                    enabled = !state.saving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("workout-details-delete-button"),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.error) {
                            FittyGlyph(FittyIcon.Trash, size = 18.dp)
                        }
                        Text(
                            text = "Удалить тренировку из истории",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }

    state.pendingSetUndo?.takeIf { workout != null }?.let { undo ->
        FittyUndoSnackbar(
            undoKey = undo,
            message = "Удалён подход · ${undo.exerciseName}",
            enabled = !state.saving,
            onUndo = { onUndo(undo) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
        )
    }
}

@Composable
private fun WorkoutDetailsTopBar(
    onBack: () -> Unit,
    enabled: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IconButton(
            onClick = onBack,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = "Назад" },
        ) {
            FittyGlyph(FittyIcon.Back)
        }
        Text(
            text = "Детали тренировки",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkoutDetailsHeroCard(
    workout: WorkoutSession,
    stamp: HistoryDetailsStamp?,
    tonnage: Double?,
    totalSets: Int,
    exerciseCount: Int,
) {
    val ribbon = resolveHistoryLoadRibbon(workout.summary.weekVariant, workout.summary.isLightened)
    val heroGradient = Brush.linearGradient(
        colors = listOf(
            FittyTheme.colors.historyHeroStart,
            MaterialTheme.colorScheme.surface,
        ),
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(heroGradient)
            .testTag("workout-details-hero"),
    ) {
        if (ribbon != HistoryLoadRibbon.NONE) {
            HistoryLoadRibbonBar(
                ribbon = ribbon,
                modifier = Modifier.matchParentSize(),
                tag = "workout-details-hero-ribbon",
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (ribbon != HistoryLoadRibbon.NONE) 19.dp else 16.dp,
                    end = 16.dp,
                    top = 14.dp,
                    bottom = 14.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (stamp != null) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                ).toSpanStyle(),
                            ) {
                                append(stamp.date)
                            }
                            withStyle(
                                MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ).toSpanStyle(),
                            ) {
                                append(" · ")
                                append(stamp.time)
                            }
                        },
                    )
                }
                HistoryLoadBadge(
                    weekVariant = workout.summary.weekVariant,
                    isLightened = workout.summary.isLightened,
                    modifier = Modifier.testTag("workout-details-hero-badge"),
                )
            }
            FullWrapText(
                text = workout.summary.dayName,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FullWrapText(
                text = workout.summary.programName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider(
                modifier = Modifier.padding(top = 8.dp, bottom = 7.dp),
                color = FittyTheme.colors.surfaceHairline,
            )
            WorkoutDetailsSummaryStrip(
                tonnage = tonnage,
                duration = stamp?.duration,
                totalSets = totalSets,
                exerciseCount = exerciseCount,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkoutDetailsSummaryStrip(
    tonnage: Double?,
    duration: String?,
    totalSets: Int,
    exerciseCount: Int,
) {
    val cells = buildList<@Composable (Modifier) -> Unit> {
        if (tonnage != null) {
            add { cellModifier ->
                Column(
                    modifier = cellModifier.testTag("workout-details-tonnage"),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "ТОННАЖ",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            letterSpacing = 0.25.sp,
                        ),
                        color = FittyTheme.colors.textDim,
                        maxLines = 1,
                        softWrap = false,
                    )
                    FittyMetricText(
                        value = formatHistoryGroupedNumber(tonnage),
                        unit = "кг",
                        valueStyle = FittyTheme.typography.metric.copy(
                            fontSize = 20.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        ),
                        unitStyle = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            }
        }
        if (duration != null) {
            add { cellModifier ->
                Column(
                    modifier = cellModifier.testTag("workout-details-duration"),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "ДЛИТЕЛЬНОСТЬ",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            letterSpacing = 0.25.sp,
                        ),
                        color = FittyTheme.colors.textDim,
                        maxLines = 1,
                        softWrap = false,
                    )
                    HistoryHeroDurationText(duration = duration)
                }
            }
        }
        add { cellModifier ->
            Column(
                modifier = cellModifier.testTag("workout-details-sets"),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "ПОДХОДЫ",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        letterSpacing = 0.25.sp,
                    ),
                    color = FittyTheme.colors.textDim,
                    maxLines = 1,
                    softWrap = false,
                )
                FittyMetricText(
                    value = totalSets.toString(),
                    valueStyle = FittyTheme.typography.metric.copy(
                        fontSize = 20.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                )
                Text(
                    text = "$exerciseCount упр.",
                    style = MaterialTheme.typography.labelSmall,
                    color = FittyTheme.colors.textDim,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("workout-details-summary-strip"),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.Start),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        cells.forEachIndexed { index, cell ->
            Box {
                cell(Modifier.padding(start = if (index == 0) 0.dp else 13.dp))
                if (index > 0) {
                    Box(Modifier.matchParentSize()) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(FittyTheme.colors.surfaceHairline)
                                .testTag("workout-details-summary-divider"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryHeroDurationText(duration: String) {
    val metrics = if (duration.startsWith("< ")) {
        listOf(duration.substringBeforeLast(' ') to duration.substringAfterLast(' '))
    } else {
        duration.split(' ').chunked(2).map { (value, unit) -> value to unit }
    }
    FittyMetricText(
        metrics = metrics,
        valueStyle = FittyTheme.typography.metric.copy(
            fontSize = 20.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold,
        ),
        unitStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkoutDetailsExerciseCard(
    exercise: WorkoutExercise,
    bodyWeightLoadIncrease: BodyWeightLoadIncrease?,
    enabled: Boolean,
    canChangeVariant: Boolean,
    onEditSet: (Long) -> Unit,
    onEditSnapshot: () -> Unit,
    onChangeVariant: () -> Unit,
    onConvertPlatesOnly: () -> Unit,
) {
    val sortedSets = exercise.sets.sortedBy { it.position }
    val isPlatesOnly = exercise.snapshot?.machineStartingResistanceMode == MachineStartingResistanceMode.PLATES_ONLY
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("workout-details-exercise-${exercise.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FullWrapText(
                    text = exercise.name,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = formatHistoryExerciseTotal(exercise),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(
                    onClick = onEditSnapshot,
                    enabled = enabled,
                    modifier = Modifier.testTag("workout-details-edit-snapshot-${exercise.id}"),
                ) {
                    Text("Снимок", style = MaterialTheme.typography.labelMedium)
                }
                if (canChangeVariant) {
                    TextButton(
                        onClick = onChangeVariant,
                        enabled = enabled,
                        modifier = Modifier.testTag("workout-details-change-variant-${exercise.id}"),
                    ) {
                        Text("Сменить вариант", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (isPlatesOnly) {
                    TextButton(
                        onClick = onConvertPlatesOnly,
                        enabled = enabled,
                        modifier = Modifier.testTag("workout-details-convert-plates-${exercise.id}"),
                    ) {
                        Text("Только блины → полный вес", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            bodyWeightLoadIncrease?.let {
                Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BodyWeightLoadIncreaseText(it)
                }
            }
            sortedSets.forEachIndexed { index, set ->
                HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = enabled) { onEditSet(set.id) }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("workout-details-set-${set.id}"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Подход ${index + 1}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatHistorySetResult(set.result),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                            FittyGlyph(FittyIcon.Edit, size = 16.dp)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeleteWorkoutConfirmationSheet(
    workout: WorkoutSession,
    stamp: HistoryDetailsStamp?,
    totalSets: Int,
    saving: Boolean,
    error: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    FittyConfirmationSheet(
        title = "Удалить тренировку?",
        confirmLabel = "Удалить тренировку",
        dismissLabel = "Оставить тренировку",
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        destructive = true,
        busy = saving,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("delete-workout-summary-card"),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FullWrapText(
                        text = workout.summary.dayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    HistoryLoadBadge(
                        weekVariant = workout.summary.weekVariant,
                        isLightened = workout.summary.isLightened,
                    )
                }
                if (stamp != null) {
                    Text(
                        text = "${stamp.date} · ${stamp.timeAndDuration}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "${workout.summary.programName} · ${formatRussianSetCount(totalSets)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = "Запись удалится навсегда без возможности отмены. Статус тренировочной недели не изменится.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
