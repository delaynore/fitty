package com.delaynore.fitty.ui.history

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.HistoryLoadRibbon
import com.delaynore.fitty.domain.SetInput
import com.delaynore.fitty.domain.SetInputErrors
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.formatHistoryCalendarStamp
import com.delaynore.fitty.domain.formatHistoryLoadBadgeLabel
import com.delaynore.fitty.domain.formatResult
import com.delaynore.fitty.domain.resolveHistoryLoadRibbon
import com.delaynore.fitty.domain.toInput
import com.delaynore.fitty.ui.CompactText
import com.delaynore.fitty.ui.FittyConfirmationSheet
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.FullWrapText
import com.delaynore.fitty.ui.ListTitleText
import com.delaynore.fitty.ui.LoadLamps
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.ScreenColumn
import com.delaynore.fitty.ui.SetFields
import com.delaynore.fitty.ui.buildSessionLoadLamps
import com.delaynore.fitty.ui.measureTag
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HistoryDateFormat = DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.forLanguageTag("ru"))
private val HistoryTimeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("ru"))

@Composable
internal fun HistoryScreen(
    viewModel: HistoryViewModel,
    listState: LazyListState = rememberLazyListState(),
    onOpen: (Long) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val history = uiState.history
    val isNarrowScreen = LocalConfiguration.current.screenWidthDp <= 360

    when {
        history == null -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PageHeader("История")
                CircularProgressIndicator()
            }
        }
        history.isEmpty() -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                PageHeader("История")
                HistoryEmptyState(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
        }
        else -> {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("history-feed-list"),
                state = listState,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "history-header") {
                    Box(Modifier.padding(bottom = 4.dp)) {
                        PageHeader("История")
                    }
                }
                items(history, key = { it.id }) { workout ->
                    HistoryFeedCard(
                        workout = workout,
                        isNarrowScreen = isNarrowScreen,
                        onClick = { onOpen(workout.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryEmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (stamp != null) {
                    Row(
                        modifier = Modifier
                            .width(calendarWidth)
                            .fillMaxHeight()
                            .testTag("history-card-calendar-${workout.id}"),
                        verticalAlignment = Alignment.CenterVertically,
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
                            stamp.duration?.let { duration ->
                                Text(
                                    text = duration,
                                    modifier = Modifier.padding(top = 1.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = FittyTheme.colors.textDim,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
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
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
internal fun WorkoutDetailsScreen(id: Long, viewModel: WorkoutDetailsViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(enabled = state.saving) {}
    val details = state.details.takeIf { state.workoutId == id }
    var confirmingDeletion by rememberSaveable(id) { mutableStateOf(false) }
    val workout = details?.workout?.takeIf { it.summary.id == id }
    val closeEditor = {
        viewModel.closeSetEditor()
    }
    val confirmDeletion = {
        closeEditor()
        confirmingDeletion = true
    }

    LaunchedEffect(details) {
        if (details != null && workout == null) onBack()
    }

    ScreenColumn {
        PageHeader(workout?.summary?.dayName ?: "Тренировка", onBack)
        if (workout == null) {
            CircularProgressIndicator()
        } else {
            workout.summary.finishedAtMillis?.let { WorkoutDate(it) }
            Text(workout.summary.programName, color = MaterialTheme.colorScheme.onSurfaceVariant)
            workout.exercises.forEach { exercise ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        FullWrapText(
                            exercise.name,
                            Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        if (exercise.sets.isEmpty()) {
                            Text(
                                "Без записанных подходов",
                                Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        exercise.sets.forEachIndexed { index, set ->
                            HorizontalDivider()
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable(enabled = !state.saving) {
                                        viewModel.openSetEditor(set.id)
                                    }
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 18.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Подход ${index + 1}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(set.result.formatResult())
                            }
                        }
                    }
                }
            }
            TextButton(
                onClick = confirmDeletion,
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Удалить тренировку", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    val exercise = workout?.exercises?.find { item -> item.sets.any { it.id == state.editingSetId } }
    val set = exercise?.sets?.find { it.id == state.editingSetId }
    if (workout != null && exercise != null && set != null) {
        key(set.id) {
            EditSetSheet(
                exerciseName = exercise.name,
                set = set,
                lastSet = workout.exercises.sumOf { it.sets.size } == 1,
                saving = state.saving,
                error = state.error,
                onDismiss = closeEditor,
                setErrors = state.setErrors,
                onEdit = viewModel::changeSetInput,
                onSave = { input -> viewModel.saveSet(set, input) },
                onDeleteSet = { viewModel.deleteSet(set.id) },
                onDeleteWorkout = confirmDeletion,
            )
        }
    }

    if (confirmingDeletion && workout != null) {
        val closeConfirmation = {
            if (!viewModel.uiState.value.saving) {
                viewModel.clearError()
                confirmingDeletion = false
            }
        }
        FittyConfirmationSheet(
            title = "Удалить тренировку?",
            confirmLabel = "Удалить тренировку",
            dismissLabel = "Отмена",
            onConfirm = viewModel::deleteWorkout,
            onDismiss = closeConfirmation,
            destructive = true,
            busy = state.saving,
        ) {
            Text(workout.summary.dayName, style = MaterialTheme.typography.titleMedium)
            workout.summary.finishedAtMillis?.let { WorkoutDate(it) }
            Text("Все записанные подходы будут удалены из истории.")
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun WorkoutDate(millis: Long) {
    val dateTime = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            dateTime.format(HistoryDateFormat),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge,
        )
        Text(
            dateTime.format(HistoryTimeFormat),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun EditSetSheet(
    exerciseName: String,
    set: LoggedSet,
    lastSet: Boolean,
    saving: Boolean,
    error: String?,
    setErrors: SetInputErrors?,
    onDismiss: () -> Unit,
    onEdit: (SetInput) -> Unit,
    onSave: (SetInput) -> Unit,
    onDeleteSet: () -> Unit,
    onDeleteWorkout: () -> Unit,
) {
    val original = set.result.toInput()
    var weight by rememberSaveable { mutableStateOf(original.weight) }
    var measure by rememberSaveable { mutableStateOf(original.measure) }
    val input = original.copy(weight = weight, measure = measure, errors = setErrors)
    FittyModalSheet(
        onDismissRequest = onDismiss,
        dismissible = !saving,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Изменить подход", style = MaterialTheme.typography.headlineSmall)
            Text(exerciseName, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SetFields(
                input = input,
                onInput = {
                    weight = it.weight
                    measure = it.measure
                    onEdit(it)
                },
                enabled = !saving,
                weightModifier = Modifier.fillMaxWidth().testTag("history-set-weight"),
                measureModifier = Modifier.fillMaxWidth().testTag("history-set-${input.type.measureTag}"),
                showLabels = true,
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = { onSave(input) }, modifier = Modifier.fillMaxWidth(), enabled = !saving) {
                Text("Сохранить")
            }
            if (lastSet) {
                Text(
                    "Это последний подход. Чтобы убрать его из истории, удали тренировку целиком.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onDeleteWorkout, modifier = Modifier.fillMaxWidth(), enabled = !saving) {
                    Text("Удалить тренировку целиком", color = MaterialTheme.colorScheme.error)
                }
            } else {
                TextButton(onClick = onDeleteSet, modifier = Modifier.fillMaxWidth(), enabled = !saving) {
                    Text("Удалить подход", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
