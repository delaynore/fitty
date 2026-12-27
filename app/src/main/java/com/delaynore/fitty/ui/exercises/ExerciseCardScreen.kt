package com.delaynore.fitty.ui.exercises

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.Equipment
import com.delaynore.fitty.data.exercises.ExerciseProgramUsage
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.MuscleGroup
import com.delaynore.fitty.data.exercises.toLegacyCatalogExercise
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.DayReplacePreview
import com.delaynore.fitty.domain.BodyWeightParticipation
import com.delaynore.fitty.domain.EffectiveExerciseVariant
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.DistanceUnit
import com.delaynore.fitty.domain.ExercisePrMetric
import com.delaynore.fitty.domain.bodyWeightRecordReason
import com.delaynore.fitty.domain.formatExercisePrMetricLabel
import com.delaynore.fitty.domain.formatExercisePrMetricValue
import com.delaynore.fitty.domain.ExerciseRemovalAction
import com.delaynore.fitty.domain.ExerciseVariantPrSummary
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.MilestoneMetric
import com.delaynore.fitty.domain.MilestoneMetricProgress
import com.delaynore.fitty.domain.MilestonesSummary
import com.delaynore.fitty.domain.formatMilestoneNumber
import com.delaynore.fitty.domain.milestoneLabel
import com.delaynore.fitty.domain.milestoneUnit
import com.delaynore.fitty.domain.OverridableProperty
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.PropertyOrigin
import com.delaynore.fitty.domain.RECORD_EPSILON
import com.delaynore.fitty.domain.RepMaxRecord
import com.delaynore.fitty.domain.VariantMergeAction
import com.delaynore.fitty.domain.defaultProgressionEnabled
import com.delaynore.fitty.domain.hasAnyPersonalOverrides
import com.delaynore.fitty.domain.isCompatibleForDayReplacement
import com.delaynore.fitty.domain.propertyOrigin
import com.delaynore.fitty.domain.supportsFullWeightedPrs
import com.delaynore.fitty.ui.AnchoredMenuAction
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.FittyAnchoredMenu
import com.delaynore.fitty.ui.FittyConfirmationSheet
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.FittySheetContent
import com.delaynore.fitty.ui.FullWrapText
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.UiEventEffect
import com.delaynore.fitty.ui.theme.FittyTheme
import java.text.DateFormat
import java.util.Date
import java.util.Locale

internal sealed interface ExerciseCardMode {
    data object SettingsBrowse : ExerciseCardMode
    data class DayPick(
        val alreadyInDay: Boolean = false,
        val inDayVariantIds: Set<String> = emptySet(),
    ) : ExerciseCardMode
    data class DayReplace(
        val alreadyInDay: Boolean = false,
        val inDayVariantIds: Set<String> = emptySet(),
        val preview: DayReplacePreview? = null,
        val excludeVariantId: String? = null,
    ) : ExerciseCardMode
    data class WorkoutReplace(
        val alreadyInWorkout: Boolean = false,
        val inWorkoutVariantIds: Set<String> = emptySet(),
        val excludeVariantId: String? = null,
    ) : ExerciseCardMode
}

@Composable
internal fun ExerciseCardScreen(
    viewModel: ExerciseCardViewModel,
    mode: ExerciseCardMode,
    onBack: () -> Unit,
    onSelect: ((CatalogExercise) -> Unit)? = null,
    onEdit: ((CatalogExercise) -> Unit)? = null,
    allowedVariantIds: Set<String> = emptySet(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnBack by rememberUpdatedState(onBack)
    var exited by remember { mutableStateOf(false) }
    val exitOnce: () -> Unit = {
        if (!exited) {
            exited = true
            currentOnBack()
        }
    }

    var selectedVariantId by rememberSaveable(state.exercise?.id) {
        mutableStateOf(state.domainExercise?.baseVariant?.id ?: state.exercise?.effectiveVariantId.orEmpty())
    }

    UiEventEffect(state.pendingEvent, viewModel::consumeEvent) { event ->
        when (event) {
            ExerciseCardEvent.Deleted -> exitOnce()
            is ExerciseCardEvent.VariantSaved -> selectedVariantId = event.variantId
        }
    }

    LaunchedEffect(state.loaded, state.exercise == null, state.pendingEvent == null) {
        if (state.loaded && state.exercise == null && state.pendingEvent == null) {
            exitOnce()
        }
    }

    val exercise = state.exercise
    if (exercise == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val excludedVariantId = when (mode) {
        is ExerciseCardMode.DayReplace -> mode.excludeVariantId
        is ExerciseCardMode.WorkoutReplace -> mode.excludeVariantId
        else -> null
    }
    val variants = remember(state.domainExercise, mode, allowedVariantIds, excludedVariantId) {
        val domain = state.domainExercise
        val base = when {
            domain == null -> emptyList()
            mode is ExerciseCardMode.SettingsBrowse -> domain.resolveAllVariants()
            else -> domain.resolveActiveVariants()
        }
        val byAllowed = if (allowedVariantIds.isEmpty()) base else base.filter { it.variantId in allowedVariantIds }
        if (excludedVariantId == null) byAllowed else byAllowed.filterNot { it.variantId == excludedVariantId }
    }
    val activeVariant = variants.find { it.variantId == selectedVariantId } ?: variants.firstOrNull()
    val displayedExercise = remember(activeVariant, exercise) {
        activeVariant?.toLegacyCatalogExercise() ?: exercise
    }
    val activeVariantId = activeVariant?.variantId ?: selectedVariantId
    val activePrSummary = state.prSummaryByVariantId[activeVariantId]
    val activeMilestonesSummary = state.milestonesByVariantId[activeVariantId]

    ExerciseCardContent(
        exercise = displayedExercise,
        mode = mode,
        domainExercise = state.domainExercise,
        variants = variants,
        selectedVariantId = activeVariantId,
        prSummary = activePrSummary,
        milestonesSummary = activeMilestonesSummary,
        onSelectVariant = { selectedVariantId = it },
        isExerciseArchived = state.domainExercise?.isArchived == true,
        deleteSheet = state.deleteSheet,
        variantEditor = state.variantEditor,
        usageError = state.usageError,
        onBack = exitOnce,
        onSelect = onSelect?.let { select -> { select(displayedExercise) } },
        onEdit = onEdit?.takeIf { mode is ExerciseCardMode.SettingsBrowse && state.domainExercise?.isArchived != true }?.let { edit ->
            { edit(exercise) }
        },
        onCreateVariant = viewModel::openCreateVariant,
        onEditVariant = viewModel::openEditVariant,
        onVariantNameChange = viewModel::changeVariantName,
        onVariantPerSideToggle = viewModel::toggleVariantPerSide,
        onSaveVariant = viewModel::saveVariant,
        onDismissVariantEditor = viewModel::dismissVariantEditor,
        onResetBuiltInProperty = viewModel::resetBuiltInProperty,
        onResetAllBuiltInOverrides = viewModel::resetAllBuiltInOverrides,
        onRequestDelete = viewModel::requestDelete,
        onRestoreExercise = viewModel::restoreExercise,
        onRequestRemoveVariant = viewModel::requestRemoveVariant,
        onRestoreVariant = viewModel::restoreVariant,
        onConfirmDelete = viewModel::confirmDelete,
        onDismissDeleteSheet = viewModel::dismissDeleteSheet,
        mergeSheet = state.mergeSheet,
        onRequestMergeExercise = viewModel::requestMergeExercise,
        onRequestMergeVariant = viewModel::requestMergeVariant,
        onDismissMergeSheet = viewModel::dismissMergeSheet,
        onBackMergeWizard = viewModel::stepBackMergeWizard,
        onSelectMergeTargetExercise = viewModel::selectMergeTargetExercise,
        onUpdateVariantMergeAction = viewModel::updateVariantMergeAction,
        onProceedToMergeConfirm = viewModel::proceedToMergeConfirm,
        onSelectMergeConfirmedEquipment = viewModel::selectMergeConfirmedEquipment,
        onToggleMergeEquipmentConfirmed = viewModel::toggleMergeEquipmentConfirmed,
        onConfirmMergeExercise = viewModel::confirmMergeExercise,
        onSelectMergeTargetVariant = viewModel::selectMergeTargetVariant,
        onConfirmMergeVariant = viewModel::confirmMergeVariant,
        historyMarkupRefreshSheet = state.historyMarkupRefreshSheet,
        onRequestHistoryMarkupRefresh = {
            viewModel.requestHistoryMarkupRefresh(activeVariant?.variantId ?: selectedVariantId)
        },
        onRequestHistoryBodyWeightRefresh = {
            viewModel.requestHistoryBodyWeightRefresh(activeVariant?.variantId ?: selectedVariantId)
        },
        onSelectHistoryMarkupRefreshScope = viewModel::selectHistoryMarkupRefreshScope,
        onToggleHistoryMarkupRefreshSession = viewModel::toggleHistoryMarkupRefreshSession,
        onConfirmHistoryMarkupRefresh = viewModel::confirmHistoryMarkupRefresh,
        onDismissHistoryMarkupRefreshSheet = viewModel::dismissHistoryMarkupRefreshSheet,
    )
}

@Composable
internal fun ExerciseCardContent(
    exercise: CatalogExercise,
    mode: ExerciseCardMode,
    domainExercise: Exercise? = null,
    variants: List<EffectiveExerciseVariant> = emptyList(),
    selectedVariantId: String = exercise.effectiveVariantId,
    prSummary: ExerciseVariantPrSummary? = null,
    milestonesSummary: MilestonesSummary? = null,
    onSelectVariant: (String) -> Unit = {},
    isExerciseArchived: Boolean = false,
    deleteSheet: ExerciseDeleteSheet? = null,
    variantEditor: VariantEditorDraft? = null,
    usageError: Boolean = false,
    onBack: () -> Unit,
    onSelect: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onCreateVariant: () -> Unit = {},
    onEditVariant: (String) -> Unit = {},
    onVariantNameChange: (String) -> Unit = {},
    onVariantPerSideToggle: (Boolean) -> Unit = {},
    onSaveVariant: () -> Unit = {},
    onDismissVariantEditor: () -> Unit = {},
    onResetBuiltInProperty: (String, OverridableProperty) -> Unit = { _, _ -> },
    onResetAllBuiltInOverrides: () -> Unit = {},
    onRequestDelete: () -> Unit = {},
    onRestoreExercise: () -> Unit = {},
    onRequestRemoveVariant: (String) -> Unit = {},
    onRestoreVariant: (String) -> Unit = {},
    onConfirmDelete: () -> Unit = {},
    onDismissDeleteSheet: () -> Unit = {},
    mergeSheet: ExerciseMergeSheetState? = null,
    onRequestMergeExercise: () -> Unit = {},
    onRequestMergeVariant: (String) -> Unit = {},
    onDismissMergeSheet: () -> Unit = {},
    onBackMergeWizard: () -> Unit = {},
    onSelectMergeTargetExercise: (String) -> Unit = {},
    onUpdateVariantMergeAction: (String, VariantMergeAction) -> Unit = { _, _ -> },
    onProceedToMergeConfirm: () -> Unit = {},
    onSelectMergeConfirmedEquipment: (PrimaryEquipment) -> Unit = {},
    onToggleMergeEquipmentConfirmed: (Boolean) -> Unit = {},
    onConfirmMergeExercise: () -> Unit = {},
    onSelectMergeTargetVariant: (String) -> Unit = {},
    onConfirmMergeVariant: () -> Unit = {},
    historyMarkupRefreshSheet: HistoryMarkupRefreshSheetState? = null,
    onRequestHistoryMarkupRefresh: () -> Unit = {},
    onRequestHistoryBodyWeightRefresh: () -> Unit = {},
    onSelectHistoryMarkupRefreshScope: (HistoryMarkupRefreshScope) -> Unit = {},
    onToggleHistoryMarkupRefreshSession: (Long) -> Unit = {},
    onConfirmHistoryMarkupRefresh: () -> Unit = {},
    onDismissHistoryMarkupRefreshSheet: () -> Unit = {},
) {
    val showBrowseActions = mode is ExerciseCardMode.SettingsBrowse && !isExerciseArchived
    val showEdit = showBrowseActions && onEdit != null
    val inContextVariantIds = when (mode) {
        ExerciseCardMode.SettingsBrowse -> emptySet()
        is ExerciseCardMode.DayPick -> mode.inDayVariantIds
        is ExerciseCardMode.DayReplace -> mode.inDayVariantIds
        is ExerciseCardMode.WorkoutReplace -> mode.inWorkoutVariantIds
    }
    val selectedInContext = when (mode) {
        ExerciseCardMode.SettingsBrowse -> false
        is ExerciseCardMode.DayPick ->
            if (inContextVariantIds.isNotEmpty()) selectedVariantId in inContextVariantIds else mode.alreadyInDay
        is ExerciseCardMode.DayReplace ->
            if (inContextVariantIds.isNotEmpty()) selectedVariantId in inContextVariantIds else mode.alreadyInDay
        is ExerciseCardMode.WorkoutReplace ->
            if (inContextVariantIds.isNotEmpty()) selectedVariantId in inContextVariantIds else mode.alreadyInWorkout
    }
    val contextBadgeLabel = when (mode) {
        ExerciseCardMode.SettingsBrowse -> null
        is ExerciseCardMode.DayPick -> if (selectedInContext) "Уже в дне" else null
        is ExerciseCardMode.DayReplace -> if (selectedInContext) "Уже в дне" else null
        is ExerciseCardMode.WorkoutReplace -> if (selectedInContext) "Уже в тренировке" else null
    }
    var menuExpanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 6.dp),
        ) {
            PageHeader(
                title = "Упражнение",
                onBack = onBack,
                actions = if (showBrowseActions) {
                    {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (showEdit) {
                                IconButton(
                                    onClick = onEdit,
                                    modifier = Modifier
                                        .semantics { contentDescription = "Редактировать" }
                                        .testTag("exercise-card-edit"),
                                ) {
                                    CatalogIcon(
                                        glyph = CatalogGlyph.Edit,
                                        size = 20.dp,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier
                                        .semantics { contentDescription = "Ещё" }
                                        .testTag("exercise-card-more"),
                                ) {
                                    CatalogIcon(
                                        glyph = CatalogGlyph.MoreVert,
                                        size = 20.dp,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                FittyAnchoredMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                    actions = if (exercise.isCustom) {
                                        listOf(
                                            AnchoredMenuAction(
                                                label = "Редактировать",
                                                onClick = { onEdit?.invoke() },
                                            ),
                                            AnchoredMenuAction(
                                                label = "Объединить",
                                                onClick = onRequestMergeExercise,
                                            ),
                                            AnchoredMenuAction(
                                                label = "Удалить",
                                                destructive = true,
                                                onClick = onRequestDelete,
                                            ),
                                        )
                                    } else {
                                        listOf(
                                            AnchoredMenuAction(
                                                label = "В архив",
                                                destructive = true,
                                                onClick = onRequestDelete,
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                    }
                } else {
                    null
                },
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 6.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CardQuietBadge(
                        text = if (exercise.isCustom) "Своё упражнение" else "Встроенное",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (isExerciseArchived) {
                        CardQuietBadge(
                            text = "В архиве",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (contextBadgeLabel != null) {
                        CardQuietBadge(
                            text = contextBadgeLabel,
                            containerColor = FittyTheme.colors.badgeDone,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                FullWrapText(
                    text = exercise.name,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.testTag("exercise-card-title"),
                )
            }

            if (usageError) {
                Text(
                    text = "Не удалось проверить использование упражнения. Попробуйте ещё раз.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (isExerciseArchived && mode is ExerciseCardMode.SettingsBrowse) {
                Button(
                    onClick = onRestoreExercise,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("exercise-card-restore"),
                ) {
                    Text("Восстановить упражнение")
                }
            }

            val canCreateVariant = mode is ExerciseCardMode.SettingsBrowse ||
                mode is ExerciseCardMode.DayPick ||
                mode is ExerciseCardMode.DayReplace
            if (variants.size > 1 || (canCreateVariant && domainExercise != null)) {
                ExerciseVariantsSection(
                    variants = variants,
                    selectedVariantId = selectedVariantId,
                    mode = mode,
                    inContextVariantIds = inContextVariantIds,
                    canCreateVariant = canCreateVariant,
                    onSelectVariant = onSelectVariant,
                    onCreateVariant = onCreateVariant,
                    onEditVariant = onEditVariant,
                )
            }

            if (domainExercise != null) {
                BuiltInOverridesSection(
                    domainExercise = domainExercise,
                    selectedVariantId = selectedVariantId,
                    showResetActions = mode is ExerciseCardMode.SettingsBrowse,
                    onResetProperty = { property -> onResetBuiltInProperty(selectedVariantId, property) },
                    onResetAll = onResetAllBuiltInOverrides,
                )
                val selectedVariant = variants.find { it.variantId == selectedVariantId }
                if (mode is ExerciseCardMode.SettingsBrowse &&
                    !isExerciseArchived &&
                    selectedVariant != null &&
                    !selectedVariant.isBaseVariant
                ) {
                    if (selectedVariant.isArchived) {
                        Button(
                            onClick = { onRestoreVariant(selectedVariant.variantId) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .testTag("exercise-variant-restore"),
                        ) {
                            Text("Восстановить вариант")
                        }
                    } else {
                        if (!selectedVariant.isBuiltInVariant) {
                            TextButton(
                                onClick = { onRequestMergeVariant(selectedVariant.variantId) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp)
                                    .testTag("exercise-variant-merge"),
                            ) {
                                Text("Объединить вариант")
                            }
                        }
                        Button(
                            onClick = { onRequestRemoveVariant(selectedVariant.variantId) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .testTag("exercise-variant-remove"),
                        ) {
                            Text(if (selectedVariant.isBuiltInVariant) "Вариант в архив" else "Удалить или архивировать вариант")
                        }
                    }
                }
            }

            ExercisePassportCard(exercise = exercise)

            val activeEffectiveVariant = domainExercise?.resolveVariant(selectedVariantId)
                ?: domainExercise?.resolveBaseVariant()
            if (activeEffectiveVariant != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Участие массы тела",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = activeEffectiveVariant.bodyWeightParticipation.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("exercise-card-bodyweight-participation"),
                            )
                        }
                        if (showBrowseActions && domainExercise != null) {
                            OutlinedButton(
                                onClick = onRequestHistoryBodyWeightRefresh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("exercise-card-apply-bodyweight-history"),
                            ) {
                                Text("Применить к истории")
                            }
                        }
                    }
                }
            }

            prSummary?.currentRecords?.get(ExercisePrMetric.MAX_ESTIMATED_LOAD_PER_REP)?.let { record ->
                Surface(
                    modifier = Modifier.fillMaxWidth().testTag("exercise-card-estimated-load-record"),
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(formatExercisePrMetricLabel(record), style = MaterialTheme.typography.titleSmall)
                        Text(
                            formatExercisePrMetricValue(record.metric, record.value, DistanceUnit.METERS),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        record.bodyWeightRecordReason()?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (prSummary != null &&
                supportsFullWeightedPrs(prSummary.type, prSummary.weightRecordingMethod) &&
                prSummary.repMaxTable.isNotEmpty()
            ) {
                ExerciseRepMaxTableCard(prSummary = prSummary)
            }

            if (milestonesSummary != null &&
                milestonesSummary.progress.any { it.currentValue > RECORD_EPSILON }
            ) {
                ExerciseVariantMilestonesCard(milestonesSummary = milestonesSummary)
            }

            if (showBrowseActions && domainExercise != null) {
                OutlinedButton(
                    onClick = onRequestHistoryMarkupRefresh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("exercise-card-refresh-history-markup"),
                ) {
                    Text("Обновить разметку в истории")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Техника выполнения",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        val technique = exercise.technique?.trim()?.takeIf(String::isNotEmpty)
                        if (technique != null) {
                            FullWrapText(
                                text = technique,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        } else {
                            Text(
                                text = "Описание техники не указано.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = FittyTheme.colors.textDim,
                            )
                        }
                    }
                }
            }
        }

        if (onSelect != null && mode !is ExerciseCardMode.SettingsBrowse) {
            val ctaLabel = when (mode) {
                is ExerciseCardMode.DayPick ->
                    if (selectedInContext) "+ Добавить ещё раз в день" else "+ Добавить в день"
                is ExerciseCardMode.DayReplace -> "⇄ Выбрать для замены"
                is ExerciseCardMode.WorkoutReplace -> "⇄ Заменить упражнение"
                ExerciseCardMode.SettingsBrowse -> ""
            }
            val incompatiblePreview = (mode as? ExerciseCardMode.DayReplace)
                ?.preview
                ?.takeIf { !it.sourceType.isCompatibleForDayReplacement(exercise.type) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .navigationBarsPadding(),
            ) {
                HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (incompatiblePreview != null) {
                        DayReplaceIncompatiblePreviewCard(
                            preview = incompatiblePreview,
                            targetType = exercise.type,
                        )
                    }
                    if (mode is ExerciseCardMode.WorkoutReplace) {
                        Text(
                            text = "Только на сегодняшнюю тренировку · план программы не изменится",
                            style = MaterialTheme.typography.bodySmall,
                            color = FittyTheme.colors.textDim,
                            modifier = Modifier.testTag("workout-replace-scope-caption"),
                        )
                    }
                    Button(
                        onClick = onSelect,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("exercise-card-cta"),
                    ) {
                        Text(ctaLabel)
                    }
                }
            }
        }
    }

    when (deleteSheet) {
        is ExerciseDeleteSheet.Blocked -> BlockedDeleteSheet(
            exerciseName = deleteSheet.variantName?.let { "${exercise.name} — $it" } ?: exercise.name,
            usages = deleteSheet.usages,
            onDismiss = onDismissDeleteSheet,
        )
        is ExerciseDeleteSheet.Confirm -> ConfirmDeleteSheet(
            exercise = exercise,
            action = deleteSheet.action,
            variantName = deleteSheet.variantName,
            deleting = deleteSheet.deleting,
            failed = deleteSheet.failed,
            onConfirm = onConfirmDelete,
            onDismiss = onDismissDeleteSheet,
        )
        null -> Unit
    }

    if (mergeSheet != null && domainExercise != null) {
        ExerciseMergeModalSheet(
            sourceExercise = domainExercise,
            sheet = mergeSheet,
            onDismiss = onDismissMergeSheet,
            onBack = onBackMergeWizard,
            onSelectTargetExercise = onSelectMergeTargetExercise,
            onUpdateVariantMapping = onUpdateVariantMergeAction,
            onProceedToConfirm = onProceedToMergeConfirm,
            onSelectConfirmedEquipment = onSelectMergeConfirmedEquipment,
            onToggleEquipmentConfirmed = onToggleMergeEquipmentConfirmed,
            onConfirmMergeExercise = onConfirmMergeExercise,
            onSelectTargetVariant = onSelectMergeTargetVariant,
            onConfirmMergeVariant = onConfirmMergeVariant,
        )
    }

    if (variantEditor != null) {
        VariantEditorSheet(
            draft = variantEditor,
            onNameChange = onVariantNameChange,
            onPerSideToggle = onVariantPerSideToggle,
            onSave = onSaveVariant,
            onDismiss = onDismissVariantEditor,
        )
    }

    if (historyMarkupRefreshSheet != null) {
        HistoryMarkupRefreshModalSheet(
            sheet = historyMarkupRefreshSheet,
            onSelectScope = onSelectHistoryMarkupRefreshScope,
            onToggleSession = onToggleHistoryMarkupRefreshSession,
            onConfirm = onConfirmHistoryMarkupRefresh,
            onDismiss = onDismissHistoryMarkupRefreshSheet,
        )
    }
}

@Composable
private fun ExerciseVariantsSection(
    variants: List<EffectiveExerciseVariant>,
    selectedVariantId: String,
    mode: ExerciseCardMode,
    inContextVariantIds: Set<String>,
    canCreateVariant: Boolean,
    onSelectVariant: (String) -> Unit,
    onCreateVariant: () -> Unit,
    onEditVariant: (String) -> Unit,
) {
    val contextLabel = when (mode) {
        ExerciseCardMode.SettingsBrowse -> null
        is ExerciseCardMode.DayPick,
        is ExerciseCardMode.DayReplace,
        -> "В дне"
        is ExerciseCardMode.WorkoutReplace -> "В тренировке"
    }
    val fallbackBaseInContext = when (mode) {
        ExerciseCardMode.SettingsBrowse -> false
        is ExerciseCardMode.DayPick -> mode.alreadyInDay && inContextVariantIds.isEmpty()
        is ExerciseCardMode.DayReplace -> mode.alreadyInDay && inContextVariantIds.isEmpty()
        is ExerciseCardMode.WorkoutReplace -> mode.alreadyInWorkout && inContextVariantIds.isEmpty()
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Варианты",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (canCreateVariant) {
                TextButton(
                    onClick = onCreateVariant,
                    modifier = Modifier.testTag("exercise-card-add-variant"),
                ) {
                    Text("+ Новый вариант")
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            variants.forEach { variant ->
                val selected = variant.variantId == selectedVariantId
                val inContext = variant.variantId in inContextVariantIds ||
                    (variant.isBaseVariant && fallbackBaseInContext)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.RadioButton) { onSelectVariant(variant.variantId) }
                        .testTag("exercise-card-variant-${variant.variantId}"),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selected) {
                            FittyTheme.colors.primaryBorder
                        } else {
                            FittyTheme.colors.surfaceHairline
                        },
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = variant.variantName ?: "Базовый",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f),
                        )
                        if (mode is ExerciseCardMode.SettingsBrowse && !variant.isBaseVariant && !variant.isBuiltInVariant) {
                            TextButton(
                                onClick = { onEditVariant(variant.variantId) },
                                modifier = Modifier.testTag("exercise-card-edit-variant-${variant.variantId}"),
                            ) {
                                Text("Изменить")
                            }
                        }
                        if (inContext && contextLabel != null) {
                            CardQuietBadge(
                                text = contextLabel,
                                containerColor = FittyTheme.colors.badgeDone,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayReplaceIncompatiblePreviewCard(
    preview: DayReplacePreview,
    targetType: ExerciseType,
) {
    val beforeSummary = preview.sourceSummary ?: "Без цели"
    val afterSetsPrefix = preview.sourceHeavySets?.let { "$it × " }.orEmpty()
    val lightPart = when {
        !preview.alternatingWeeks -> ""
        preview.lightWeekRule == LightWeekRule.MANUAL -> " · цель лёгкой недели сбросится (подходы сохранятся)"
        else -> " · лёгкая неделя сбросится к «АВТО»"
    }
    val progressionLabel = if (targetType.defaultProgressionEnabled()) "вкл." else "выкл."

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("day-replace-incompatible-preview"),
        color = FittyTheme.colors.amberContainer,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, FittyTheme.colors.amberBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "Было → Станет",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = FittyTheme.colors.amber,
            )
            FullWrapText(
                text = "Смена типа записи: $beforeSummary → ${afterSetsPrefix}Без цели$lightPart, Прогрессия — $progressionLabel",
                style = MaterialTheme.typography.bodySmall,
                color = FittyTheme.colors.onAmberContainer,
            )
        }
    }
}

@Composable
private fun ExercisePassportCard(exercise: CatalogExercise) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exercise-passport-card"),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 1. Тип записи
            PassportRow(
                icon = {
                    ExerciseTypeBadge(
                        type = exercise.type,
                        size = 34.dp,
                        cornerRadius = 10.dp,
                    )
                },
                label = "Тип записи",
            ) {
                FullWrapText(
                    text = exercise.type.label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            HorizontalDivider(color = FittyTheme.colors.surfaceDivider)

            // 2. Мышцы
            PassportRow(
                icon = { PassportIconTile(CatalogGlyph.Muscles) },
                label = "Мышцы",
            ) {
                val orderedAssisting = MuscleGroup.entries.filter { it in exercise.assistingMuscles }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    when {
                        exercise.primaryMuscle != null -> {
                            FullWrapText(
                                text = exercise.primaryMuscle.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        orderedAssisting.isEmpty() -> {
                            Text(
                                text = "Не указаны",
                                style = MaterialTheme.typography.bodyLarge,
                                color = FittyTheme.colors.textDim,
                            )
                        }
                        else -> {
                            Text(
                                text = "Основная не указана",
                                style = MaterialTheme.typography.bodyMedium,
                                color = FittyTheme.colors.textDim,
                            )
                        }
                    }
                    if (orderedAssisting.isNotEmpty()) {
                        val assistingLabels = orderedAssisting.joinToString(", ") { it.label }
                        FullWrapText(
                            text = "Вспомогательные: $assistingLabels",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            HorizontalDivider(color = FittyTheme.colors.surfaceDivider)

            // 3. Инвентарь
            PassportRow(
                icon = { PassportIconTile(CatalogGlyph.Equipment) },
                label = "Инвентарь",
            ) {
                when {
                    Equipment.NONE in exercise.equipment -> {
                        Text(
                            text = Equipment.NONE.label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = FittyTheme.colors.bodyweight,
                        )
                    }
                    exercise.equipment.isNotEmpty() -> {
                        val labels = Equipment.entries
                            .filter { it in exercise.equipment }
                            .joinToString(", ") { it.label }
                        FullWrapText(
                            text = labels,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    else -> {
                        Text(
                            text = "Не указан",
                            style = MaterialTheme.typography.bodyLarge,
                            color = FittyTheme.colors.textDim,
                        )
                    }
                }
            }

            HorizontalDivider(color = FittyTheme.colors.surfaceDivider)

            // 4. Сложность техники
            PassportRow(
                icon = { PassportIconTile(CatalogGlyph.Difficulty) },
                label = "Сложность техники",
            ) {
                val difficulty = exercise.difficulty
                if (difficulty != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DifficultyBars(difficulty = difficulty)
                        Text(
                            text = difficulty.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                } else {
                    Text(
                        text = "Не указана",
                        style = MaterialTheme.typography.bodyLarge,
                        color = FittyTheme.colors.textDim,
                    )
                }
            }
        }
    }
}

@Composable
private fun PassportRow(
    icon: @Composable () -> Unit,
    label: String,
    value: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        icon()
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = FittyTheme.colors.textDim,
            )
            value()
        }
    }
}

@Composable
private fun PassportIconTile(glyph: CatalogGlyph) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        CatalogIcon(
            glyph = glyph,
            size = 18.dp,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CardQuietBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Box(
        modifier = Modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
        )
    }
}

@Composable
private fun BlockedDeleteSheet(
    exerciseName: String,
    usages: List<ExerciseProgramUsage>,
    onDismiss: () -> Unit,
) {
    FittyModalSheet(onDismissRequest = onDismiss) {
        FittySheetContent(title = "Нельзя удалить") {
            FullWrapText(
                text = "Упражнение «$exerciseName» используется в программах. Сначала замените или удалите его из этих дней:",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    usages.forEachIndexed { index, usage ->
                        if (index > 0) {
                            HorizontalDivider(color = FittyTheme.colors.surfaceDivider)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            FullWrapText(
                                text = usage.programName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            FullWrapText(
                                text = usage.dayName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("Понятно")
            }
        }
    }
}

@Composable
private fun ConfirmDeleteSheet(
    exercise: CatalogExercise,
    action: ExerciseRemovalAction,
    variantName: String?,
    deleting: Boolean,
    failed: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isArchive = action == ExerciseRemovalAction.ARCHIVE
    val isVariant = variantName != null
    val title = when {
        isArchive && isVariant -> "Архивировать вариант?"
        isArchive -> "Архивировать упражнение?"
        isVariant -> "Удалить вариант?"
        else -> "Удалить упражнение?"
    }
    val confirmLabel = when {
        isArchive -> "В архив"
        isVariant -> "Удалить вариант"
        else -> "Удалить упражнение"
    }
    val bodyText = when {
        isArchive && isVariant -> "Вариант скроется из активного каталога и выбора, но останется доступен в архиве для восстановления."
        isArchive -> "Упражнение скроется из активного каталога и выбора, но останется доступно в архиве для восстановления. Записи в истории сохранятся."
        isVariant -> "Вариант исчезнет из каталога навсегда без отмены."
        else -> "Упражнение исчезнет из каталога навсегда без отмены. Записи в истории тренировок сохранятся."
    }
    val errorText = when {
        isArchive -> "Не удалось отправить в архив. Попробуйте ещё раз."
        isVariant -> "Не удалось удалить вариант. Попробуйте ещё раз."
        else -> "Не удалось удалить упражнение. Попробуйте ещё раз."
    }
    FittyConfirmationSheet(
        title = title,
        confirmLabel = confirmLabel,
        dismissLabel = "Отмена",
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        destructive = !isArchive,
        busy = deleting,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FullWrapText(
                    text = if (variantName != null) "${exercise.name} — $variantName" else exercise.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val subtitle = listOfNotNull(
                    exercise.type.label,
                    exercise.primaryMuscle?.label,
                ).joinToString(" · ")
                FullWrapText(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = bodyText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (failed) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun BuiltInOverridesSection(
    domainExercise: Exercise,
    selectedVariantId: String,
    showResetActions: Boolean,
    onResetProperty: (OverridableProperty) -> Unit,
    onResetAll: () -> Unit,
) {
    val entries = remember(domainExercise, selectedVariantId) {
        OverridableProperty.entries.map { property ->
            property to domainExercise.propertyOrigin(selectedVariantId, property)
        }.filter { (_, origin) ->
            origin == PropertyOrigin.PERSONAL || origin == PropertyOrigin.INHERITED
        }
    }
    val hasAnyPersonal = (domainExercise as? Exercise.BuiltIn)?.hasAnyPersonalOverrides() == true
    if (entries.isEmpty() && !hasAnyPersonal) return

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exercise-card-overrides-section"),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Свойства и переопределения",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (showResetActions && hasAnyPersonal) {
                    TextButton(
                        onClick = onResetAll,
                        modifier = Modifier.testTag("exercise-card-reset-all-overrides"),
                    ) {
                        Text("Сбросить все")
                    }
                }
            }
            entries.forEach { (property, origin) ->
                val label = when (property) {
                    OverridableProperty.MUSCLES -> "Мышцы"
                    OverridableProperty.ADDITIONAL_MOVEMENTS -> "Доп. движения"
                    OverridableProperty.ADDITIONAL_EQUIPMENT -> "Доп. инвентарь"
                    OverridableProperty.DIFFICULTY -> "Сложность"
                    OverridableProperty.TECHNIQUE -> "Техника"
                    OverridableProperty.BODY_WEIGHT_PARTICIPATION -> "Участие массы тела"
                }
                val originLabel = when (origin) {
                    PropertyOrigin.PERSONAL -> "Своё"
                    PropertyOrigin.INHERITED -> "От упражнения"
                    PropertyOrigin.DEFAULT -> ""
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        CardQuietBadge(
                            text = originLabel,
                            containerColor = if (origin == PropertyOrigin.PERSONAL) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = if (origin == PropertyOrigin.PERSONAL) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    if (showResetActions && origin == PropertyOrigin.PERSONAL) {
                        TextButton(
                            onClick = { onResetProperty(property) },
                            modifier = Modifier.testTag("exercise-card-reset-${property.name}"),
                        ) {
                            Text("Сбросить")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VariantEditorSheet(
    draft: VariantEditorDraft,
    onNameChange: (String) -> Unit,
    onPerSideToggle: (Boolean) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    FittyModalSheet(
        onDismissRequest = onDismiss,
        dismissible = !draft.saving,
    ) {
        FittySheetContent(
            title = if (draft.isEditing) "Редактировать вариант" else "Новый вариант",
        ) {
            DraftTextField(
                value = draft.name,
                onValueChange = onNameChange,
                placeholder = { Text("Например: Узким хватом") },
                enabled = !draft.saving,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("variant-editor-name"),
            )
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
                        text = "Подход на каждую сторону",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (!draft.perSideSupported) {
                        Text(
                            text = "Для упражнений на дистанцию учёт по сторонам недоступен",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("variant-editor-per-side-unsupported"),
                        )
                    } else if (draft.perSideLocked) {
                        Text(
                            text = "Нельзя изменить после использования в программе или истории",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("variant-editor-per-side-locked"),
                        )
                    }
                }
                Switch(
                    checked = draft.isPerSideSet,
                    onCheckedChange = onPerSideToggle,
                    enabled = !draft.saving && draft.perSideSupported && !draft.perSideLocked,
                    modifier = Modifier.testTag("variant-editor-per-side"),
                )
            }
            if (draft.error != null) {
                Text(
                    text = draft.error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("variant-editor-error"),
                )
            }
            Button(
                onClick = onSave,
                enabled = !draft.saving,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("variant-editor-save"),
            ) {
                Text("Сохранить")
            }
        }
    }
}

@Composable
private fun HistoryMarkupRefreshModalSheet(
    sheet: HistoryMarkupRefreshSheetState,
    onSelectScope: (HistoryMarkupRefreshScope) -> Unit,
    onToggleSession: (Long) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    FittyModalSheet(
        onDismissRequest = onDismiss,
        dismissible = !sheet.applying,
    ) {
        val isBodyWeightTarget = sheet.target == HistoryRefreshTarget.BODY_WEIGHT_PARTICIPATION
        FittySheetContent(
            title = if (isBodyWeightTarget) "Применить к истории" else "Обновить разметку в истории",
        ) {
            if (sheet.affectedWorkouts.isEmpty()) {
                Text(
                    text = if (isBodyWeightTarget) {
                        "Участие массы тела в истории обновлять не нужно."
                    } else {
                        "Нет завершённых тренировок с этим вариантом."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("history-markup-empty"),
                )
            } else {
                Text(
                    text = if (isBodyWeightTarget) {
                        "Затронуто завершённых тренировок: ${sheet.affectedWorkouts.size}. " +
                            "Обновится только разметка участия массы тела и пересчитается расчётный тоннаж."
                    } else {
                        "Затронуто завершённых тренировок: ${sheet.affectedWorkouts.size}. " +
                            "Обновятся только мышцы, роли, акценты и классификация движений."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("history-markup-preview-count"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(enabled = !sheet.applying) {
                            onSelectScope(HistoryMarkupRefreshScope.ALL_HISTORY)
                        }
                        .padding(vertical = 6.dp)
                        .testTag("history-markup-scope-all"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RadioButton(
                        selected = sheet.scope == HistoryMarkupRefreshScope.ALL_HISTORY,
                        onClick = null,
                        enabled = !sheet.applying,
                    )
                    Text(
                        text = "Вся история варианта (${sheet.affectedWorkouts.size})",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(enabled = !sheet.applying) {
                            onSelectScope(HistoryMarkupRefreshScope.SELECTED_WORKOUTS)
                        }
                        .padding(vertical = 6.dp)
                        .testTag("history-markup-scope-selected"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RadioButton(
                        selected = sheet.scope == HistoryMarkupRefreshScope.SELECTED_WORKOUTS,
                        onClick = null,
                        enabled = !sheet.applying,
                    )
                    Text(
                        text = "Выбранные тренировки",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                if (sheet.scope == HistoryMarkupRefreshScope.SELECTED_WORKOUTS) {
                    val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        sheet.affectedWorkouts.forEach { workout ->
                            val selected = workout.id in sheet.selectedSessionIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable(enabled = !sheet.applying) {
                                        onToggleSession(workout.id)
                                    }
                                    .padding(vertical = 6.dp, horizontal = 4.dp)
                                    .testTag("history-markup-session-${workout.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Checkbox(
                                    checked = selected,
                                    onCheckedChange = null,
                                    enabled = !sheet.applying,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${workout.programName} · ${workout.dayName}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    workout.finishedAtMillis?.let { finishedAt ->
                                        Text(
                                            text = dateFormat.format(Date(finishedAt)),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (sheet.failed) {
                Text(
                    text = "Не удалось обновить разметку истории. Попробуйте ещё раз.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (sheet.affectedWorkouts.isNotEmpty()) {
                Button(
                    onClick = onConfirm,
                    enabled = sheet.canConfirm,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("history-markup-confirm"),
                ) {
                    Text("Обновить (${sheet.selectedCount})")
                }
            }

            TextButton(
                onClick = onDismiss,
                enabled = !sheet.applying,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Отмена")
            }
        }
    }
}

@Composable
private fun ExerciseRepMaxTableCard(prSummary: ExerciseVariantPrSummary) {
    val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.forLanguageTag("ru")) }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.testTag("exercise-card-rep-max-table"),
    ) {
        Text(
            text = "Рекорды по повторениям",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Один подход может удерживать сразу несколько рекордов.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.textDim,
                )
                prSummary.repMaxTable.forEachIndexed { index, record ->
                    if (index > 0) {
                        HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                    }
                    RepMaxTableRow(
                        record = record,
                        formattedDate = dateFormat.format(Date(record.finishedAtMillis)),
                    )
                }
            }
        }
    }
}

@Composable
private fun RepMaxTableRow(
    record: RepMaxRecord,
    formattedDate: String,
) {
    val badgeLabels = remember(record.sharedMetrics) {
        buildList {
            if (ExercisePrMetric.MAX_WEIGHT in record.sharedMetrics) add("Макс. вес")
            if (ExercisePrMetric.ESTIMATED_ONE_RM in record.sharedMetrics) add("e1RM")
            if (ExercisePrMetric.SET_TONNAGE in record.sharedMetrics) add("Тоннаж")
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exercise-rep-max-row-${record.reps}"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FittyMetricText(
                value = record.reps.toString(),
                unit = "повт.",
                valueStyle = FittyTheme.typography.metric,
                unitStyle = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FittyMetricText(
                value = formatPrWeightKg(record.weightKg),
                unit = "кг",
                valueStyle = FittyTheme.typography.metric,
                unitStyle = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = formattedDate,
                style = MaterialTheme.typography.bodySmall,
                color = FittyTheme.colors.textDim,
            )
        }
        if (badgeLabels.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                badgeLabels.forEach { label ->
                    CardQuietBadge(
                        text = label,
                        containerColor = FittyTheme.colors.badgeDone,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

private fun formatPrWeightKg(weightKg: Double): String {
    val rounded = kotlin.math.round(weightKg * 100.0) / 100.0
    return if (rounded % 1.0 == 0.0) {
        rounded.toLong().toString()
    } else {
        rounded.toString().trimEnd('0').trimEnd('.').replace('.', ',')
    }
}

@Composable
private fun ExerciseVariantMilestonesCard(milestonesSummary: MilestonesSummary) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.testTag("exercise-card-milestones"),
    ) {
        Text(
            text = "Рубежи варианта",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                milestonesSummary.progress.forEachIndexed { index, item ->
                    if (index > 0) {
                        HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                    }
                    MilestoneProgressRow(item = item)
                }
            }
        }
    }
}

@Composable
private fun MilestoneProgressRow(item: MilestoneMetricProgress) {
    val label = milestoneLabel(item.metric)
    val unit = when (item.metric) {
        MilestoneMetric.WORKOUTS,
        MilestoneMetric.TRAINING_DAYS,
        MilestoneMetric.LOGGED_SETS,
        MilestoneMetric.REPETITIONS,
        -> ""
        else -> milestoneUnit(item.metric)
    }
    val currentText = formatMilestoneNumber(item.metric, item.currentValue)
    val nextText = formatMilestoneNumber(item.metric, item.nextThreshold.toDouble())
    val remainingText = formatMilestoneNumber(item.metric, item.remainingValue)
    val unitSuffix = if (unit.isNotEmpty()) " $unit" else ""

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exercise-milestone-row-${item.metric.name}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "$currentText / $nextText$unitSuffix",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(
            progress = { item.progressFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            color = MaterialTheme.colorScheme.primary,
            trackColor = FittyTheme.colors.surfaceHairline,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        Text(
            text = "Осталось: $remainingText$unitSuffix",
            style = MaterialTheme.typography.bodySmall,
            color = FittyTheme.colors.textDim,
        )
        if (item.achieved.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item.achieved.takeLast(4).forEach { achieved ->
                    CardQuietBadge(
                        text = "${achieved.threshold}$unitSuffix",
                        containerColor = FittyTheme.colors.badgeDone,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}
