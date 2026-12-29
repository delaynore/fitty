package com.delaynore.fitty.ui.exercises

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.domain.CATALOG_SEARCH_MAX_GRAPHEMES
import com.delaynore.fitty.domain.CatalogFilters
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.Movement
import com.delaynore.fitty.domain.MovementCatalog
import com.delaynore.fitty.domain.MovementFamily
import com.delaynore.fitty.domain.MovementRole
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.MuscleCatalog
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleMatchMode
import com.delaynore.fitty.domain.MuscleRole
import com.delaynore.fitty.domain.capGraphemes
import com.delaynore.fitty.domain.normalizeSingleLineInput
import com.delaynore.fitty.ui.CompactText
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.FullWrapText
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlin.math.roundToInt

private fun encodeMovementSelection(selection: MovementSelection): String = when (selection) {
    is MovementSelection.FamilyOnly -> "F:${selection.family.name}"
    is MovementSelection.Specific -> "M:${selection.movement.name}"
}

private fun decodeMovementSelection(raw: String): MovementSelection = when {
    raw.startsWith("F:") -> MovementSelection.FamilyOnly(MovementFamily.valueOf(raw.removePrefix("F:")))
    raw.startsWith("M:") -> MovementSelection.Specific(Movement.valueOf(raw.removePrefix("M:")))
    else -> error("Unknown encoded movement selection: $raw")
}

internal val CatalogFiltersSaver = listSaver<CatalogFilters, String>(
    save = { filters ->
        listOf(
            filters.customOnly.toString(),
            filters.minDifficulty.name,
            filters.maxDifficulty.name,
            filters.muscleRole.name,
            filters.muscleMatchMode.name,
            filters.movementRole.name,
            filters.equipmentFreeOnly.toString(),
            filters.muscles.joinToString(",") { it.name },
            filters.movements.joinToString(",") { encodeMovementSelection(it) },
            filters.availableEquipment.joinToString(",") { it.name },
        )
    },
    restore = { list ->
        CatalogFilters(
            customOnly = list[0].toBoolean(),
            minDifficulty = TechniqueDifficulty.valueOf(list[1]),
            maxDifficulty = TechniqueDifficulty.valueOf(list[2]),
            muscleRole = MuscleRole.valueOf(list[3]),
            muscleMatchMode = MuscleMatchMode.valueOf(list[4]),
            movementRole = MovementRole.valueOf(list[5]),
            equipmentFreeOnly = list[6].toBoolean(),
            muscles = list[7].split(",").filter(String::isNotEmpty).map(MuscleId::valueOf).toSet(),
            movements = list[8].split(",").filter(String::isNotEmpty).map(::decodeMovementSelection).toSet(),
            availableEquipment = list[9].split(",").filter(String::isNotEmpty).map(EquipmentKind::valueOf).toSet(),
        )
    },
)

private enum class FilterAccordionSection {
    DIFFICULTY,
    MUSCLES,
    MOVEMENTS,
    EQUIPMENT,
}

@Composable
internal fun CatalogFiltersSheet(
    filters: CatalogFilters,
    exercises: List<Exercise>,
    query: String,
    onApply: (CatalogFilters) -> Unit,
    onCancel: () -> Unit,
) {
    var draft by rememberSaveable(stateSaver = CatalogFiltersSaver) { mutableStateOf(filters) }
    var expandedSection by rememberSaveable { mutableStateOf<FilterAccordionSection?>(FilterAccordionSection.DIFFICULTY) }
    var muscleQuery by rememberSaveable { mutableStateOf("") }
    var muscleQueryVersion by rememberSaveable { mutableStateOf(0L) }
    var draggingDifficultySlider by remember { mutableStateOf(false) }

    val matchCount = remember(exercises, query, draft) {
        draft.applyTo(exercises, query).size
    }

    FittyModalSheet(
        onDismissRequest = onCancel,
        sheetGesturesEnabled = !draggingDifficultySlider,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FullWrapText(
                    text = "Фильтры",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                TextButton(
                    onClick = { draft = CatalogFilters() },
                    enabled = draft.activeCount > 0,
                    modifier = Modifier.testTag("filter-sheet-reset"),
                ) {
                    Text("Сбросить")
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CustomOnlyToggleCard(
                    checked = draft.customOnly,
                    onCheckedChange = { draft = draft.copy(customOnly = it) },
                )

                FilterAccordionCard(
                    title = "Сложность",
                    subtitle = difficultySummaryLabel(draft),
                    badgeCount = if (draft.isDifficultyFiltered) 1 else 0,
                    expanded = expandedSection == FilterAccordionSection.DIFFICULTY,
                    onToggle = {
                        expandedSection = if (expandedSection == FilterAccordionSection.DIFFICULTY) {
                            null
                        } else {
                            FilterAccordionSection.DIFFICULTY
                        }
                    },
                    headerTestTag = "filter-accordion-difficulty",
                ) {
                    DifficultyAccordionBody(
                        filters = draft,
                        onRangeChange = { min, max -> draft = draft.withDifficultyRange(min, max) },
                        onReset = { draft = draft.resetDifficulty() },
                        onDragStateChange = { draggingDifficultySlider = it },
                    )
                }

                FilterAccordionCard(
                    title = "Мышцы",
                    subtitle = muscleSummaryLabel(draft),
                    badgeCount = draft.muscles.size,
                    expanded = expandedSection == FilterAccordionSection.MUSCLES,
                    onToggle = {
                        expandedSection = if (expandedSection == FilterAccordionSection.MUSCLES) {
                            null
                        } else {
                            FilterAccordionSection.MUSCLES
                        }
                    },
                    headerTestTag = "filter-accordion-muscles",
                ) {
                    MuscleAccordionBody(
                        filters = draft,
                        searchQuery = muscleQuery,
                        searchVersion = muscleQueryVersion,
                        onSearchChange = { raw ->
                            muscleQuery = raw.normalizeSingleLineInput().capGraphemes(CATALOG_SEARCH_MAX_GRAPHEMES)
                        },
                        onClearSearch = {
                            muscleQuery = ""
                            muscleQueryVersion += 1
                        },
                        onMuscleToggle = { id -> draft = draft.toggleMuscle(id) },
                        onRoleSelect = { role -> draft = draft.selectMuscleRole(role) },
                        onMatchModeSelect = { mode -> draft = draft.selectMuscleMatchMode(mode) },
                    )
                }

                FilterAccordionCard(
                    title = "Движения",
                    subtitle = movementSummaryLabel(draft),
                    badgeCount = draft.movements.size,
                    expanded = expandedSection == FilterAccordionSection.MOVEMENTS,
                    onToggle = {
                        expandedSection = if (expandedSection == FilterAccordionSection.MOVEMENTS) {
                            null
                        } else {
                            FilterAccordionSection.MOVEMENTS
                        }
                    },
                    headerTestTag = "filter-accordion-movements",
                ) {
                    MovementAccordionBody(
                        filters = draft,
                        onMovementToggle = { selection -> draft = draft.toggleMovement(selection) },
                        onRoleSelect = { role -> draft = draft.selectMovementRole(role) },
                    )
                }

                FilterAccordionCard(
                    title = "Доступный инвентарь",
                    subtitle = equipmentSummaryLabel(draft),
                    badgeCount = if (draft.equipmentFreeOnly) 1 else draft.availableEquipment.size,
                    expanded = expandedSection == FilterAccordionSection.EQUIPMENT,
                    onToggle = {
                        expandedSection = if (expandedSection == FilterAccordionSection.EQUIPMENT) {
                            null
                        } else {
                            FilterAccordionSection.EQUIPMENT
                        }
                    },
                    headerTestTag = "filter-accordion-equipment",
                ) {
                    EquipmentAccordionBody(
                        selected = draft.availableEquipment,
                        equipmentFreeOnly = draft.equipmentFreeOnly,
                        onToggle = { draft = draft.toggleEquipment(it) },
                        onToggleFree = { draft = draft.toggleEquipmentFree() },
                    )
                }
            }

            Button(
                onClick = { onApply(draft) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("filter-sheet-apply"),
            ) {
                Text("Показать $matchCount")
            }
        }
    }
}

@Composable
private fun CustomOnlyToggleCard(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .testTag("filter-sheet-custom-only"),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = 1.dp,
            color = if (checked) FittyTheme.colors.primaryBorder else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Только свои",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Свои упражнения и встроенные со своими вариантами",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
            )
        }
    }
}

@Composable
private fun FilterAccordionCard(
    title: String,
    subtitle: String,
    badgeCount: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    headerTestTag: String,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag(headerTestTag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    CompactText(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (badgeCount > 0) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            FittyTheme.colors.textDim
                        },
                    )
                }
                if (badgeCount > 0) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = badgeCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                CatalogIcon(
                    glyph = if (expanded) CatalogGlyph.ChevronUp else CatalogGlyph.ChevronDown,
                    tint = FittyTheme.colors.textDim,
                )
            }
            if (expanded) {
                HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun DifficultyAccordionBody(
    filters: CatalogFilters,
    onRangeChange: (TechniqueDifficulty, TechniqueDifficulty) -> Unit,
    onReset: () -> Unit,
    onDragStateChange: (Boolean) -> Unit,
) {
    val levels = TechniqueDifficulty.entries
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = FittyTheme.colors.surfaceSlider,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, FittyTheme.colors.surfaceSliderBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val start = filters.minDifficulty.ordinal.toFloat()
            val end = filters.maxDifficulty.ordinal.toFloat()
            val slider = remember { RangeSliderState(start, end, steps = 1, trackRange = 0f..levels.lastIndex.toFloat()) }
            SideEffect {
                // Expand first when jumping to a higher level. Each thumb is clamped by the other.
                if (start > slider.endValue) slider.endValue = end
                slider.startValue = start
                slider.endValue = end
            }
            RangeSlider(
                state = slider,
                onValueChange = { range ->
                    onDragStateChange(true)
                    val startIndex = range.start.roundToInt().coerceIn(0, levels.lastIndex)
                    val endIndex = range.endInclusive.roundToInt().coerceIn(0, levels.lastIndex)
                    val newMin = levels[startIndex]
                    val newMax = levels[endIndex]
                    if (newMin != filters.minDifficulty || newMax != filters.maxDifficulty) {
                        onRangeChange(newMin, newMax)
                    }
                },
                onValueChangeFinished = { onDragStateChange(false) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("filter-difficulty-slider"),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                levels.forEach { level ->
                    val selected = level.ordinal in filters.minDifficulty.ordinal..filters.maxDifficulty.ordinal
                    val highlight = filters.isDifficultyFiltered && selected
                    Box(
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.extraSmall)
                            .clickable { onRangeChange(level, level) }
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                            .testTag("filter-difficulty-label-${level.name}"),
                    ) {
                        Text(
                            text = level.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (highlight) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = if (filters.isDifficultyFiltered) difficultySummaryLabel(filters) else "диапазон от — до",
            style = MaterialTheme.typography.bodySmall,
            color = FittyTheme.colors.textDim,
        )
        TextButton(
            onClick = onReset,
            enabled = filters.isDifficultyFiltered,
            modifier = Modifier.testTag("filter-difficulty-any"),
        ) {
            Text("Любая")
        }
    }
}

@Composable
private fun <T> FilterSegmentedBar(
    options: List<T>,
    selected: T,
    enabled: Boolean,
    label: (T) -> String,
    testTagPrefix: String,
    optionTag: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .alpha(if (enabled) 1f else 0.45f),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { option ->
                val isSelected = selected == option
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .clickable(enabled = enabled) { onSelect(option) }
                        .testTag("$testTagPrefix-${optionTag(option)}"),
                    color = if (isSelected && enabled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = MaterialTheme.shapes.extraSmall,
                    border = if (isSelected && enabled) {
                        BorderStroke(1.dp, FittyTheme.colors.primaryBorder)
                    } else {
                        null
                    },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CompactText(
                            text = label(option),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected && enabled) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MuscleAccordionBody(
    filters: CatalogFilters,
    searchQuery: String,
    searchVersion: Long,
    onSearchChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onMuscleToggle: (MuscleId) -> Unit,
    onRoleSelect: (MuscleRole) -> Unit,
    onMatchModeSelect: (MuscleMatchMode) -> Unit,
) {
    FilterSegmentedBar(
        options = MuscleRole.entries,
        selected = filters.muscleRole,
        enabled = filters.muscles.isNotEmpty(),
        label = { it.label },
        testTagPrefix = "filter-muscle-role",
        optionTag = { it.name },
        onSelect = onRoleSelect,
    )

    if (filters.muscles.size > 1) {
        FilterSegmentedBar(
            options = MuscleMatchMode.entries,
            selected = filters.muscleMatchMode,
            enabled = true,
            label = { it.label },
            testTagPrefix = "filter-muscle-mode",
            optionTag = { it.name },
            onSelect = onMatchModeSelect,
        )
    }

    MuscleSearchInput(
        value = searchQuery,
        resetVersion = searchVersion,
        onValueChange = onSearchChange,
        onClear = onClearSearch,
    )

    val filteredMuscles = remember(searchQuery) {
        MuscleCatalog.searchNodes(searchQuery)
    }

    if (filteredMuscles.isEmpty()) {
        Text(
            text = "Мышца не найдена",
            style = MaterialTheme.typography.bodyMedium,
            color = FittyTheme.colors.textDim,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            filteredMuscles.forEach { node ->
                val checked = node.id in filters.muscles
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(role = Role.Checkbox) { onMuscleToggle(node.id) }
                        .padding(horizontal = 4.dp)
                        .testTag("filter-muscle-${node.id.name}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = null,
                    )
                    Text(
                        text = node.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (checked) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MovementAccordionBody(
    filters: CatalogFilters,
    onMovementToggle: (MovementSelection) -> Unit,
    onRoleSelect: (MovementRole) -> Unit,
) {
    FilterSegmentedBar(
        options = MovementRole.entries,
        selected = filters.movementRole,
        enabled = filters.movements.isNotEmpty(),
        label = { it.label },
        testTagPrefix = "filter-movement-role",
        optionTag = { it.name },
        onSelect = onRoleSelect,
    )

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        MovementFamily.entries.forEach { family ->
            val familySelection = MovementSelection.FamilyOnly(family)
            val familyChecked = familySelection in filters.movements
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.small)
                    .clickable(role = Role.Checkbox) { onMovementToggle(familySelection) }
                    .padding(horizontal = 4.dp)
                    .testTag("filter-movement-family-${family.name}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Checkbox(checked = familyChecked, onCheckedChange = null)
                Text(
                    text = family.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (familyChecked) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
            MovementCatalog.movementsFor(family).forEach { movement ->
                val movementSelection = MovementSelection.Specific(movement)
                val movementChecked = movementSelection in filters.movements
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(role = Role.Checkbox) { onMovementToggle(movementSelection) }
                        .padding(start = 24.dp, end = 4.dp)
                        .testTag("filter-movement-${movement.name}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(checked = movementChecked, onCheckedChange = null)
                    Text(
                        text = movement.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (movementChecked) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MuscleSearchInput(
    value: String,
    resetVersion: Long,
    onValueChange: (String) -> Unit,
    onClear: () -> Unit,
) {
    CatalogSearchInput(
        value = value,
        resetVersion = resetVersion,
        placeholder = "Поиск мышцы",
        onValueChange = onValueChange,
        onClear = onClear,
        inputTag = "filter-muscle-search",
        clearTag = "filter-muscle-search-clear",
        clearContentDescription = "Очистить поиск мышцы",
        modifier = Modifier.fillMaxWidth(),
        containerColor = FittyTheme.colors.surfaceSlider,
    )
}

@Composable
private fun EquipmentAccordionBody(
    selected: Set<EquipmentKind>,
    equipmentFreeOnly: Boolean,
    onToggle: (EquipmentKind) -> Unit,
    onToggleFree: () -> Unit,
) {
    Text(
        text = "Показываем варианты, для которых хватит отмеченного инвентаря. Опциональный инвентарь не отсеивает вариант.",
        style = MaterialTheme.typography.bodySmall,
        color = FittyTheme.colors.textDim,
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Checkbox) { onToggleFree() }
                .padding(horizontal = 4.dp)
                .testTag("filter-equipment-NONE"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Checkbox(
                checked = equipmentFreeOnly,
                onCheckedChange = null,
            )
            Text(
                text = "Без инвентаря",
                style = MaterialTheme.typography.bodyMedium,
                color = if (equipmentFreeOnly) {
                    FittyTheme.colors.bodyweight
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
        EquipmentKind.entries.forEach { equipment ->
            val checked = equipment in selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.small)
                    .clickable(role = Role.Checkbox) { onToggle(equipment) }
                    .padding(horizontal = 4.dp)
                    .testTag("filter-equipment-${equipment.name}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = null,
                )
                Text(
                    text = equipment.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (checked) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
        }
    }
}

internal fun difficultySummaryLabel(filters: CatalogFilters): String = when {
    !filters.isDifficultyFiltered -> "Любая"
    filters.minDifficulty == filters.maxDifficulty -> filters.minDifficulty.label
    else -> "${filters.minDifficulty.label} – ${filters.maxDifficulty.label}"
}

private fun muscleSummaryLabel(filters: CatalogFilters): String {
    if (filters.muscles.isEmpty()) return "Любая"
    val names = filters.muscles.joinToString(", ") { MuscleCatalog.node(it).label }
    val roleSuffix = when (filters.muscleRole) {
        MuscleRole.PRIMARY -> "основная"
        MuscleRole.ASSISTING -> "вспом."
        MuscleRole.ANY -> "любая роль"
    }
    return "$names ($roleSuffix)"
}

private fun movementSummaryLabel(filters: CatalogFilters): String {
    if (filters.movements.isEmpty()) return "Любое"
    val names = filters.movements.joinToString(", ") { selection ->
        when (selection) {
            is MovementSelection.FamilyOnly -> selection.family.label
            is MovementSelection.Specific -> selection.movement.label
        }
    }
    return names
}

private fun equipmentSummaryLabel(filters: CatalogFilters): String {
    if (filters.equipmentFreeOnly) return "Без инвентаря"
    if (filters.availableEquipment.isEmpty()) return "Любой"
    return EquipmentKind.entries
        .filter { it in filters.availableEquipment }
        .joinToString(", ") { it.label }
}
