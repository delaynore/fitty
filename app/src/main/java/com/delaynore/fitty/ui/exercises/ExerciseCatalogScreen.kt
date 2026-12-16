package com.delaynore.fitty.ui.exercises

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.Equipment
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.toLegacyCatalogExercise
import com.delaynore.fitty.domain.CatalogFilterMatch
import com.delaynore.fitty.domain.CatalogFilters
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.resolveEffectiveVariantId
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.MuscleCatalog
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleRole
import com.delaynore.fitty.domain.QuickSelectOutcome
import com.delaynore.fitty.domain.capGraphemes
import com.delaynore.fitty.domain.excludingVariant
import com.delaynore.fitty.domain.graphemeCount
import com.delaynore.fitty.domain.isCompatibleForWorkoutReplacement
import com.delaynore.fitty.domain.rankReplacementMatches
import com.delaynore.fitty.domain.resolveQuickSelect
import com.delaynore.fitty.ui.CompactText
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.FittySheetContent
import com.delaynore.fitty.ui.FullWrapText
import com.delaynore.fitty.ui.ListTitleText
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.theme.FittyTheme

internal sealed interface ExerciseCatalogMode {
    data object SettingsBrowse : ExerciseCatalogMode
    data class DayPick(
        val inDayExerciseIds: Set<String> = emptySet(),
        val inDayVariantIds: Set<String> = emptySet(),
    ) : ExerciseCatalogMode
    data class DayReplace(
        val currentExerciseName: String,
        val excludeCatalogExerciseId: String? = null,
        val excludeCatalogVariantId: String? = null,
        val inDayExerciseIds: Set<String> = emptySet(),
        val inDayVariantIds: Set<String> = emptySet(),
    ) : ExerciseCatalogMode
    data class WorkoutReplace(
        val currentExerciseName: String,
        val currentExerciseType: ExerciseType,
        val excludeCatalogExerciseId: String? = null,
        val excludeCatalogVariantId: String? = null,
        val inWorkoutExerciseIds: Set<String> = emptySet(),
        val inWorkoutVariantIds: Set<String> = emptySet(),
        val originalExerciseName: String? = null,
    ) : ExerciseCatalogMode
}

@Composable
internal fun ExerciseCatalogScreen(
    viewModel: ExerciseCatalogViewModel,
    onBack: () -> Unit,
    onOpenExercise: (String) -> Unit,
    mode: ExerciseCatalogMode = ExerciseCatalogMode.SettingsBrowse,
    onSelect: ((CatalogExercise) -> Unit)? = null,
    onCreate: ((String) -> Unit)? = null,
    onRevertOriginal: (() -> Unit)? = null,
    onOpenExerciseVariants: ((String, List<String>) -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var showArchive by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val openExerciseWithVariants: (String, List<String>) -> Unit = { exerciseId, variantIds ->
        if (onOpenExerciseVariants != null) {
            onOpenExerciseVariants(exerciseId, variantIds)
        } else {
            onOpenExercise(exerciseId)
        }
    }

    ExerciseCatalogContent(
        state = state,
        mode = mode,
        listState = listState,
        onQueryChange = { raw ->
            listState.requestScrollToItem(0)
            viewModel.onQueryChange(raw)
        },
        onClearQuery = {
            listState.requestScrollToItem(0)
            viewModel.clearQuery()
        },
        onOpenFilters = {
            focusManager.clearFocus()
            showFilters = true
        },
        onToggleCustomOnly = {
            listState.requestScrollToItem(0)
            viewModel.toggleCustomOnly()
        },
        onResetDifficulty = {
            listState.requestScrollToItem(0)
            viewModel.resetDifficultyFilter()
        },
        onRemoveMuscle = { muscle ->
            listState.requestScrollToItem(0)
            viewModel.removeMuscleFilter(muscle)
        },
        onRemoveMovement = { movement ->
            listState.requestScrollToItem(0)
            viewModel.removeMovementFilter(movement)
        },
        onRemoveEquipment = { equipment ->
            listState.requestScrollToItem(0)
            viewModel.toggleEquipmentFilter(equipment)
        },
        onRemoveEquipmentFree = {
            listState.requestScrollToItem(0)
            viewModel.toggleEquipmentFreeFilter()
        },
        onClearAllFilters = {
            listState.requestScrollToItem(0)
            viewModel.clearAllFilters()
        },
        onOpenExercise = openExerciseWithVariants,
        onBack = onBack,
        onSelectExercise = onSelect,
        onCreateExercise = onCreate?.takeIf { mode !is ExerciseCatalogMode.WorkoutReplace }?.let { create ->
            { initialName ->
                focusManager.clearFocus()
                create(initialName)
            }
        },
        onRevertOriginal = onRevertOriginal,
        onOpenArchive = if (mode is ExerciseCatalogMode.SettingsBrowse && state.archivedCount > 0) {
            {
                focusManager.clearFocus()
                showArchive = true
            }
        } else {
            null
        },
    )

    if (showArchive && mode is ExerciseCatalogMode.SettingsBrowse) {
        CatalogArchiveSheet(
            archivedExercises = state.archivedExercises,
            onOpenExercise = { exerciseId ->
                showArchive = false
                onOpenExercise(exerciseId)
            },
            onRestoreExercise = viewModel::restoreExercise,
            onRestoreVariant = viewModel::restoreVariant,
            onDismiss = { showArchive = false },
        )
    }

    if (showFilters) {
        val baseExercises = filterBaseExercisesForMode(state.exercises.orEmpty(), mode)
        CatalogFiltersSheet(
            filters = state.filters,
            exercises = baseExercises,
            query = state.query,
            onApply = { updated ->
                if (state.filters != updated) listState.requestScrollToItem(0)
                viewModel.applyFilters(updated)
                showFilters = false
            },
            onCancel = { showFilters = false },
        )
    }
}

private fun filterBaseExercisesForMode(
    exercises: List<Exercise>,
    mode: ExerciseCatalogMode,
): List<Exercise> = when (mode) {
    is ExerciseCatalogMode.WorkoutReplace ->
        exercises.filter { it.type.isCompatibleForWorkoutReplacement(mode.currentExerciseType) }
    else -> exercises
}

private fun excludedVariantIdForMode(mode: ExerciseCatalogMode): String? = when (mode) {
    is ExerciseCatalogMode.DayReplace ->
        resolveEffectiveVariantId(mode.excludeCatalogExerciseId, mode.excludeCatalogVariantId)
    is ExerciseCatalogMode.WorkoutReplace ->
        resolveEffectiveVariantId(mode.excludeCatalogExerciseId, mode.excludeCatalogVariantId)
    else -> null
}

@Composable
internal fun ExerciseCatalogContent(
    state: ExerciseCatalogUiState,
    mode: ExerciseCatalogMode,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onOpenFilters: () -> Unit,
    onToggleCustomOnly: () -> Unit,
    onResetDifficulty: () -> Unit,
    onRemoveMuscle: (MuscleId) -> Unit,
    onRemoveMovement: (MovementSelection) -> Unit,
    onRemoveEquipment: (EquipmentKind) -> Unit,
    onRemoveEquipmentFree: () -> Unit,
    onClearAllFilters: () -> Unit,
    onOpenExercise: (String, List<String>) -> Unit,
    onBack: () -> Unit,
    onSelectExercise: ((CatalogExercise) -> Unit)?,
    onCreateExercise: ((String) -> Unit)?,
    onRevertOriginal: (() -> Unit)? = null,
    onOpenArchive: (() -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
) {
    val baseExercises = state.exercises?.let { filterBaseExercisesForMode(it, mode) }
    val excludedVariantId = excludedVariantIdForMode(mode)
    val sourceVariant = excludedVariantId?.let { variantId ->
        state.exercises?.firstNotNullOfOrNull { it.resolveVariant(variantId) }
    }
    val rawResults: List<CatalogFilterMatch>? = baseExercises
        ?.let { state.filters.applyTo(it, state.query) }
        ?.excludingVariant(excludedVariantId)
    val results: List<CatalogFilterMatch>? = rawResults?.let { matches ->
        if (mode is ExerciseCatalogMode.DayReplace || mode is ExerciseCatalogMode.WorkoutReplace) {
            rankReplacementMatches(matches, source = sourceVariant, queryHasText = state.query.isNotBlank())
        } else {
            matches
        }
    }
    val hasAnyCustomExercises = baseExercises?.any {
        it.isCustom || it.namedVariants.any { variant -> variant.isCustom }
    } == true
    val title = when (mode) {
        ExerciseCatalogMode.SettingsBrowse -> "Каталог упражнений"
        is ExerciseCatalogMode.DayPick -> "Выбор упражнения"
        is ExerciseCatalogMode.DayReplace -> "Замена · в дне"
        is ExerciseCatalogMode.WorkoutReplace -> "Замена · на сегодня"
    }
    val subtitle = when (mode) {
        is ExerciseCatalogMode.DayReplace ->
            mode.currentExerciseName.takeIf(String::isNotBlank)?.let { "Вместо: $it" }
        is ExerciseCatalogMode.WorkoutReplace ->
            mode.currentExerciseName.takeIf(String::isNotBlank)?.let { "Вместо: $it" }
        else -> null
    }
    val highlightedIds = when (mode) {
        ExerciseCatalogMode.SettingsBrowse -> emptySet()
        is ExerciseCatalogMode.DayPick -> mode.inDayExerciseIds
        is ExerciseCatalogMode.DayReplace -> mode.inDayExerciseIds
        is ExerciseCatalogMode.WorkoutReplace -> mode.inWorkoutExerciseIds
    }
    val highlightedVariantIds = when (mode) {
        ExerciseCatalogMode.SettingsBrowse -> emptySet()
        is ExerciseCatalogMode.DayPick -> mode.inDayVariantIds
        is ExerciseCatalogMode.DayReplace -> mode.inDayVariantIds
        is ExerciseCatalogMode.WorkoutReplace -> mode.inWorkoutVariantIds
    }
    val effectiveOnCreate = onCreateExercise?.takeIf { mode !is ExerciseCatalogMode.WorkoutReplace }
    val showStickyCreate = effectiveOnCreate != null && results?.isNotEmpty() == true
    val stickyRevertOriginalName = (mode as? ExerciseCatalogMode.WorkoutReplace)
        ?.originalExerciseName
        ?.takeIf(String::isNotBlank)
    val showStickyRevert = stickyRevertOriginalName != null && onRevertOriginal != null
    val noCompatibleWorkoutCandidates = mode is ExerciseCatalogMode.WorkoutReplace &&
        baseExercises?.let { CatalogFilters().applyTo(it, "").excludingVariant(excludedVariantId) }?.isEmpty() == true

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PageHeader(
                title = title,
                onBack = onBack,
                subtitle = subtitle,
                actions = onOpenArchive?.let { openArchive ->
                    {
                        OutlinedButton(
                            onClick = openArchive,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("catalog-archive-button"),
                        ) {
                            Text("Архив (${state.archivedCount})")
                        }
                    }
                },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CatalogSearchBar(
                    query = state.query,
                    queryVersion = state.queryVersion,
                    onQueryChange = onQueryChange,
                    onClear = onClearQuery,
                    modifier = Modifier.weight(1f),
                )
                CatalogFilterButton(
                    activeCount = state.filters.activeCount,
                    onClick = onOpenFilters,
                )
            }

            CatalogChipsBar(
                filters = state.filters,
                lockedTypeLabel = (mode as? ExerciseCatalogMode.WorkoutReplace)
                    ?.currentExerciseType
                    ?.let(::compatibleTypeLockLabel),
                onToggleCustomOnly = onToggleCustomOnly,
                onResetDifficulty = onResetDifficulty,
                onRemoveMuscle = onRemoveMuscle,
                onRemoveMovement = onRemoveMovement,
                onRemoveEquipment = onRemoveEquipment,
                onRemoveEquipmentFree = onRemoveEquipmentFree,
                onClearAll = onClearAllFilters,
            )

            if (results != null && results.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (mode is ExerciseCatalogMode.DayReplace || mode is ExerciseCatalogMode.WorkoutReplace) {
                            "Доступно: ${results.size}"
                        } else {
                            "Найдено: ${results.size}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = FittyTheme.colors.textDim,
                    )
                    if (onSelectExercise != null) {
                        val hint = when (mode) {
                            is ExerciseCatalogMode.DayPick -> "Тап — карточка · + в день"
                            is ExerciseCatalogMode.DayReplace,
                            is ExerciseCatalogMode.WorkoutReplace,
                            -> "Тап — карточка · ⇄ заменить"
                            ExerciseCatalogMode.SettingsBrowse -> null
                        }
                        if (hint != null) {
                            Text(
                                text = hint,
                                style = MaterialTheme.typography.labelSmall,
                                color = FittyTheme.colors.textDim,
                            )
                        }
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 14.dp),
            ) {
                if (noCompatibleWorkoutCandidates) {
                    item(key = "workout-replace-empty") {
                        WorkoutReplaceNoCompatibleEmptyState(
                            typeLabel = compatibleTypeLockLabel(mode.currentExerciseType),
                            onBackToWorkout = onBack,
                        )
                    }
                } else if (results?.isEmpty() == true) {
                    item(key = "empty-state") {
                        CatalogEmptyState(
                            query = state.query,
                            filters = state.filters,
                            hasAnyCustomExercises = hasAnyCustomExercises,
                            onClearAllFilters = onClearAllFilters,
                            onCreateExercise = effectiveOnCreate,
                        )
                    }
                }
                items(results.orEmpty(), key = { it.exercise.id }) { match ->
                    val legacyExercise = match.exercise.toLegacyCatalogExercise()
                    val inContext = if (highlightedVariantIds.isNotEmpty()) {
                        match.matchingVariants.any { it.variantId in highlightedVariantIds }
                    } else {
                        match.exercise.id in highlightedIds
                    }
                    val restrictedVariantIds = if (state.filters.customOnly && match.exercise.isBuiltIn) {
                        match.matchingVariants.map { it.variantId }
                    } else {
                        emptyList()
                    }
                    ExerciseCatalogRow(
                        exercise = legacyExercise,
                        mode = mode,
                        inContext = inContext,
                        onOpen = { onOpenExercise(match.exercise.id, restrictedVariantIds) },
                        onQuickSelect = onSelectExercise?.let { select ->
                            {
                                when (val outcome = resolveQuickSelect(match.matchingVariants)) {
                                    is QuickSelectOutcome.SelectVariant ->
                                        select(outcome.variant.toLegacyCatalogExercise())
                                    is QuickSelectOutcome.OpenVariantPicker ->
                                        onOpenExercise(
                                            match.exercise.id,
                                            outcome.variants.map { it.variantId },
                                        )
                                    null -> Unit
                                }
                            }
                        },
                    )
                }
            }
        }

        if (showStickyCreate) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .navigationBarsPadding(),
            ) {
                HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    Button(
                        onClick = { effectiveOnCreate(state.query.trim()) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("catalog-sticky-create"),
                    ) {
                        Text("+ Создать упражнение")
                    }
                }
            }
        } else if (showStickyRevert) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .navigationBarsPadding(),
            ) {
                HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(MaterialTheme.shapes.small)
                            .clickable(role = Role.Button, onClick = onRevertOriginal)
                            .testTag("catalog-sticky-revert"),
                        color = FittyTheme.colors.revertBarBg,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, FittyTheme.colors.primaryBorder),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "↺ Вернуть исходное: $stickyRevertOriginalName",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogSearchBar(
    query: String,
    queryVersion: Long,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CatalogSearchInput(
        value = query,
        resetVersion = queryVersion,
        placeholder = "Поиск по названию",
        onValueChange = onQueryChange,
        onClear = onClear,
        inputTag = "catalog-search-input",
        clearTag = "catalog-search-clear",
        clearContentDescription = "Очистить поиск",
        modifier = modifier,
        clearButtonSize = 32.dp,
    )
}

@Composable
private fun CatalogFilterButton(
    activeCount: Int,
    onClick: () -> Unit,
) {
    val active = activeCount > 0
    Box(modifier = Modifier.size(48.dp)) {
        Surface(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics {
                    contentDescription = if (active) "Фильтры ($activeCount)" else "Фильтры"
                }
                .testTag("catalog-filter-button"),
            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
            shape = CircleShape,
            border = BorderStroke(
                width = 1.dp,
                color = if (active) FittyTheme.colors.primaryBorder else MaterialTheme.colorScheme.outlineVariant,
            ),
        ) {
            Box(contentAlignment = Alignment.Center) {
                CatalogIcon(
                    glyph = CatalogGlyph.Filter,
                    size = 20.dp,
                    tint = if (active) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
        if (active) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .testTag("catalog-filter-badge"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = activeCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun CatalogChipsBar(
    filters: CatalogFilters,
    lockedTypeLabel: String?,
    onToggleCustomOnly: () -> Unit,
    onResetDifficulty: () -> Unit,
    onRemoveMuscle: (MuscleId) -> Unit,
    onRemoveMovement: (MovementSelection) -> Unit,
    onRemoveEquipment: (EquipmentKind) -> Unit,
    onRemoveEquipmentFree: () -> Unit,
    onClearAll: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (lockedTypeLabel != null) {
            LockedTypeChip(label = lockedTypeLabel)
        }
        if (filters.customOnly) {
            ActiveFilterChip(
                label = "Только свои",
                onRemove = onToggleCustomOnly,
                testTag = "chip-custom-only-active",
            )
        } else {
            Surface(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onToggleCustomOnly)
                    .testTag("chip-custom-only"),
                color = MaterialTheme.colorScheme.surface,
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    text = "Только свои",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }

        if (filters.isDifficultyFiltered) {
            ActiveFilterChip(
                label = difficultySummaryLabel(filters),
                onRemove = onResetDifficulty,
                testTag = "chip-difficulty-active",
            )
        }

        filters.muscles.forEach { muscle ->
            val nodeLabel = MuscleCatalog.node(muscle).label
            val label = when (filters.muscleRole) {
                MuscleRole.PRIMARY -> nodeLabel
                MuscleRole.ASSISTING -> "$nodeLabel (вспом.)"
                MuscleRole.ANY -> "$nodeLabel (любая)"
            }
            ActiveFilterChip(
                label = label,
                onRemove = { onRemoveMuscle(muscle) },
                testTag = "chip-muscle-${muscle.name}",
            )
        }

        filters.movements.forEach { selection ->
            val label = when (selection) {
                is MovementSelection.FamilyOnly -> selection.family.label
                is MovementSelection.Specific -> selection.movement.label
            }
            ActiveFilterChip(
                label = label,
                onRemove = { onRemoveMovement(selection) },
                testTag = "chip-movement-$label",
            )
        }

        if (filters.equipmentFreeOnly) {
            ActiveFilterChip(
                label = "Без инвентаря",
                onRemove = onRemoveEquipmentFree,
                testTag = "chip-equipment-NONE",
            )
        }

        EquipmentKind.entries
            .filter { it in filters.availableEquipment }
            .forEach { equipment ->
                ActiveFilterChip(
                    label = equipment.label,
                    onRemove = { onRemoveEquipment(equipment) },
                    testTag = "chip-equipment-${equipment.name}",
                )
            }

        if (filters.activeCount >= 2) {
            Surface(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onClearAll)
                    .testTag("chip-reset-all"),
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    text = "Сбросить",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@Composable
private fun LockedTypeChip(label: String) {
    val dashColor = FittyTheme.colors.lockChipBorder
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(FittyTheme.colors.lockChipBg)
            .drawBehind {
                val radius = size.height / 2f
                drawRoundRect(
                    color = dashColor,
                    cornerRadius = CornerRadius(radius, radius),
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                    ),
                )
            }
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .testTag("chip-compatible-type-lock"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CatalogIcon(
            glyph = CatalogGlyph.Lock,
            size = 13.dp,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.semantics { contentDescription = "Фильтр совместимого типа закреплён" },
        )
        CompactText(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun ActiveFilterChip(
    label: String,
    onRemove: () -> Unit,
    testTag: String,
) {
    Surface(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onRemove)
            .semantics { contentDescription = "Убрать фильтр $label" }
            .testTag(testTag),
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = CircleShape,
        border = BorderStroke(1.dp, FittyTheme.colors.primaryBorder),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CompactText(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            CatalogIcon(
                glyph = CatalogGlyph.Close,
                size = 13.dp,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun ExerciseCatalogRow(
    exercise: CatalogExercise,
    mode: ExerciseCatalogMode,
    inContext: Boolean,
    onOpen: () -> Unit,
    onQuickSelect: (() -> Unit)?,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpen)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ExerciseTypeBadge(type = exercise.type, size = 38.dp, cornerRadius = 12.dp)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ListTitleText(
                            text = exercise.name,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (exercise.isCustom) {
                            QuietRowBadge(
                                text = "Своё",
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (inContext) {
                            QuietRowBadge(
                                text = if (mode is ExerciseCatalogMode.WorkoutReplace) "В тренировке" else "В дне",
                                containerColor = FittyTheme.colors.badgeDone,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }

                    val equipmentText = compactEquipmentText(exercise.equipment)
                    val isBodyweight = Equipment.NONE in exercise.equipment
                    if (exercise.primaryMuscle != null || equipmentText != null || exercise.difficulty != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                exercise.primaryMuscle?.let { muscle ->
                                    CompactText(
                                        text = muscle.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                                if (equipmentText != null) {
                                    CompactText(
                                        text = equipmentText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isBodyweight) {
                                            FittyTheme.colors.bodyweight
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                            exercise.difficulty?.let { diff ->
                                DifficultyBars(difficulty = diff)
                            }
                        }
                    }
                }
            }

            if (onQuickSelect != null) {
                val isReplace = mode is ExerciseCatalogMode.DayReplace || mode is ExerciseCatalogMode.WorkoutReplace
                val actionDescription = if (isReplace) {
                    "Заменить на ${exercise.name}"
                } else {
                    "Добавить ${exercise.name}"
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(FittyTheme.colors.surfaceHairline),
                )
                Box(
                    modifier = Modifier
                        .width(50.dp)
                        .fillMaxHeight()
                        .clickable(onClick = onQuickSelect)
                        .semantics { contentDescription = actionDescription },
                    contentAlignment = Alignment.Center,
                ) {
                    CatalogIcon(
                        glyph = if (isReplace) CatalogGlyph.Swap else CatalogGlyph.Plus,
                        size = 22.dp,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
            } else if (mode is ExerciseCatalogMode.SettingsBrowse) {
                Box(
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .clearAndSetSemantics {},
                    contentAlignment = Alignment.Center,
                ) {
                    FittyGlyph(FittyIcon.ChevronRight)
                }
            }
        }
    }
}

@Composable
private fun QuietRowBadge(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
) {
    Box(
        modifier = Modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(containerColor)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
        )
    }
}

@Composable
private fun CatalogEmptyState(
    query: String,
    filters: CatalogFilters,
    hasAnyCustomExercises: Boolean,
    onClearAllFilters: () -> Unit,
    onCreateExercise: ((String) -> Unit)?,
) {
    val isCalmCustomEmpty = filters.customOnly &&
        query.isBlank() &&
        filters.activeCount == 1 &&
        !hasAnyCustomExercises

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isCalmCustomEmpty) {
                Text(
                    text = "Своих упражнений пока нет",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Создайте своё упражнение — оно появится в каталоге и будет доступно во всех программах.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (onCreateExercise != null) {
                    Button(
                        onClick = { onCreateExercise("") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text("+ Создать упражнение")
                    }
                } else {
                    OutlinedButton(
                        onClick = onClearAllFilters,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("empty-reset-filters"),
                    ) {
                        Text("Сбросить фильтры (1)")
                    }
                }
            } else {
                Text(
                    text = "Ничего не найдено",
                    style = MaterialTheme.typography.titleMedium,
                )
                val body = when {
                    filters.activeCount > 0 && query.isNotBlank() ->
                        "По запросу и активным фильтрам упражнений нет. Попробуйте сбросить фильтры."
                    filters.activeCount > 0 ->
                        "По выбранным фильтрам упражнений нет."
                    else ->
                        "По вашему запросу упражнений не найдено."
                }
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (filters.activeCount > 0) {
                    OutlinedButton(
                        onClick = onClearAllFilters,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("empty-reset-filters"),
                    ) {
                        Text("Сбросить фильтры (${filters.activeCount})")
                    }
                }
                if (onCreateExercise != null) {
                    val trimmed = query.trim()
                    Button(
                        onClick = { onCreateExercise(trimmed) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("empty-create-exercise"),
                    ) {
                        Text(
                            if (trimmed.isNotEmpty()) {
                                "Создать «${abbreviateQuery(trimmed)}»"
                            } else {
                                "+ Создать упражнение"
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkoutReplaceNoCompatibleEmptyState(
    typeLabel: String,
    onBackToWorkout: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Других упражнений этого типа пока нет",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Во время тренировки можно заменить упражнение только на совместимый тип («$typeLabel»). Добавить своё упражнение можно в Настройках → Каталог.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = onBackToWorkout,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("workout-replace-empty-back"),
            ) {
                Text("Вернуться к тренировке")
            }
        }
    }
}

private fun compatibleTypeLockLabel(type: ExerciseType): String = when (type) {
    ExerciseType.WEIGHT_AND_REPS, ExerciseType.REPS -> "Вес и повторы · Повторы"
    ExerciseType.DURATION -> "Только время"
    ExerciseType.DISTANCE -> "Только дистанция"
}

private fun compactEquipmentText(equipment: Set<Equipment>): String? {
    if (equipment.isEmpty()) return null
    if (Equipment.NONE in equipment) return Equipment.NONE.label
    val ordered = Equipment.entries.filter { it in equipment }
    return when (ordered.size) {
        1 -> ordered[0].label
        2 -> "${ordered[0].label}, ${ordered[1].label}"
        else -> "${ordered[0].label} +${ordered.size - 1}"
    }
}

private fun abbreviateQuery(query: String, maxChars: Int = 24): String =
    if (query.graphemeCount() > maxChars) "${query.capGraphemes(maxChars).trimEnd()}…" else query

@Composable
private fun CatalogArchiveSheet(
    archivedExercises: List<Exercise>,
    onOpenExercise: (String) -> Unit,
    onRestoreExercise: (String) -> Unit,
    onRestoreVariant: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    FittyModalSheet(onDismissRequest = onDismiss) {
        FittySheetContent(
            title = "Архив",
        ) {
            Text(
                text = "Заархивированные упражнения и варианты скрыты из каталога и выбора.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (archivedExercises.isEmpty()) {
                Text(
                    text = "Архив пуст.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        var rowIndex = 0
                        for (exercise in archivedExercises) {
                            if (exercise.isArchived) {
                                if (rowIndex++ > 0) {
                                    HorizontalDivider(color = FittyTheme.colors.surfaceDivider)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenExercise(exercise.id) }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        FullWrapText(
                                            text = exercise.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "Упражнение",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onRestoreExercise(exercise.id) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("archive-restore-exercise-${exercise.id}"),
                                    ) {
                                        Text("Восстановить")
                                    }
                                }
                            } else {
                                for (variant in exercise.archivedNamedVariants) {
                                    if (rowIndex++ > 0) {
                                        HorizontalDivider(color = FittyTheme.colors.surfaceDivider)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenExercise(exercise.id) }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            FullWrapText(
                                                text = "${exercise.name} — ${variant.name}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = "Вариант",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { onRestoreVariant(exercise.id, variant.id) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("archive-restore-variant-${variant.id}"),
                                        ) {
                                            Text("Восстановить")
                                        }
                                    }
                                }
                            }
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
                Text("Закрыть")
            }
        }
    }
}
