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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.Equipment
import com.delaynore.fitty.data.exercises.MuscleGroup
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.domain.CATALOG_SEARCH_MAX_GRAPHEMES
import com.delaynore.fitty.domain.CatalogFilters
import com.delaynore.fitty.domain.MuscleRole
import com.delaynore.fitty.domain.capGraphemes
import com.delaynore.fitty.domain.matchesNormalizedWordQuery
import com.delaynore.fitty.domain.normalizeSingleLineInput
import com.delaynore.fitty.ui.CompactText
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.FullWrapText
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlin.math.roundToInt

internal val CatalogFiltersSaver = listSaver<CatalogFilters, String>(
    save = { filters ->
        listOf(
            filters.customOnly.toString(),
            filters.minDifficulty.name,
            filters.maxDifficulty.name,
            filters.muscle?.name.orEmpty(),
            filters.role.name,
        ) + filters.availableEquipment.map { it.name }
    },
    restore = { list ->
        CatalogFilters(
            customOnly = list[0].toBoolean(),
            minDifficulty = TechniqueDifficulty.valueOf(list[1]),
            maxDifficulty = TechniqueDifficulty.valueOf(list[2]),
            muscle = list[3].takeIf(String::isNotEmpty)?.let(MuscleGroup::valueOf),
            role = MuscleRole.valueOf(list[4]),
            availableEquipment = list.drop(5).map(Equipment::valueOf).toSet(),
        )
    },
)

private enum class FilterAccordionSection {
    DIFFICULTY,
    MUSCLES,
    EQUIPMENT,
}

@Composable
internal fun CatalogFiltersSheet(
    filters: CatalogFilters,
    exercises: List<CatalogExercise>,
    query: String,
    onApply: (CatalogFilters) -> Unit,
    onCancel: () -> Unit,
) {
    var draft by rememberSaveable(stateSaver = CatalogFiltersSaver) { mutableStateOf(filters) }
    var expandedSection by rememberSaveable { mutableStateOf<FilterAccordionSection?>(FilterAccordionSection.DIFFICULTY) }
    var muscleQuery by rememberSaveable { mutableStateOf("") }
    var muscleQueryVersion by rememberSaveable { mutableStateOf(0L) }

    val matchCount = remember(exercises, query, draft) {
        draft.applyTo(exercises, query).size
    }

    FittyModalSheet(onDismissRequest = onCancel) {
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
                    )
                }

                FilterAccordionCard(
                    title = "Мышцы",
                    subtitle = muscleSummaryLabel(draft),
                    badgeCount = if (draft.muscle != null) 1 else 0,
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
                        onMuscleSelect = { group ->
                            draft = draft.selectMuscle(if (draft.muscle == group) null else group)
                        },
                        onRoleSelect = { role ->
                            draft = draft.selectMuscleRole(role)
                        },
                    )
                }

                FilterAccordionCard(
                    title = "Доступный инвентарь",
                    subtitle = equipmentSummaryLabel(draft),
                    badgeCount = draft.availableEquipment.size,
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
                        onToggle = { draft = draft.toggleEquipment(it) },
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
                    text = "Только свои упражнения",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Показать только созданные вручную",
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
            RangeSlider(
                value = filters.minDifficulty.ordinal.toFloat()..filters.maxDifficulty.ordinal.toFloat(),
                onValueChange = { range ->
                    val startIndex = range.start.roundToInt().coerceIn(0, levels.lastIndex)
                    val endIndex = range.endInclusive.roundToInt().coerceIn(0, levels.lastIndex)
                    onRangeChange(levels[startIndex], levels[endIndex])
                },
                valueRange = 0f..levels.lastIndex.toFloat(),
                steps = 1,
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
private fun MuscleAccordionBody(
    filters: CatalogFilters,
    searchQuery: String,
    searchVersion: Long,
    onSearchChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onMuscleSelect: (MuscleGroup) -> Unit,
    onRoleSelect: (MuscleRole) -> Unit,
) {
    val roleEnabled = filters.muscle != null
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .alpha(if (roleEnabled) 1f else 0.45f),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            MuscleRole.entries.forEach { role ->
                val selected = filters.role == role
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .clickable(enabled = roleEnabled) { onRoleSelect(role) }
                        .testTag("filter-muscle-role-${role.name}"),
                    color = if (selected && roleEnabled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = MaterialTheme.shapes.extraSmall,
                    border = if (selected && roleEnabled) {
                        BorderStroke(1.dp, FittyTheme.colors.primaryBorder)
                    } else {
                        null
                    },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CompactText(
                            text = role.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected && roleEnabled) {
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

    MuscleSearchInput(
        value = searchQuery,
        resetVersion = searchVersion,
        onValueChange = onSearchChange,
        onClear = onClearSearch,
    )

    val filteredMuscles = remember(searchQuery) {
        MuscleGroup.entries.filter { matchesNormalizedWordQuery(it.label, searchQuery) }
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
            filteredMuscles.forEach { group ->
                val selected = filters.muscle == group
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(role = Role.RadioButton) { onMuscleSelect(group) }
                        .padding(horizontal = 4.dp)
                        .testTag("filter-muscle-${group.name}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = null,
                    )
                    Text(
                        text = group.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selected) {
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
private fun MuscleSearchInput(
    value: String,
    resetVersion: Long,
    onValueChange: (String) -> Unit,
    onClear: () -> Unit,
) {
    var field by remember(resetVersion) { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        color = FittyTheme.colors.surfaceSlider,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CatalogIcon(
                glyph = CatalogGlyph.Search,
                size = 18.dp,
                tint = FittyTheme.colors.textDim,
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (field.text.isEmpty()) {
                    Text(
                        text = "Поиск мышцы",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FittyTheme.colors.textPlaceholder,
                    )
                }
                BasicTextField(
                    value = field,
                    onValueChange = { rawNext ->
                        val normalized = rawNext.text
                            .normalizeSingleLineInput()
                            .capGraphemes(CATALOG_SEARCH_MAX_GRAPHEMES)
                        val next = if (normalized == rawNext.text) {
                            rawNext
                        } else {
                            val start = rawNext.selection.start.coerceIn(0, normalized.length)
                            val end = rawNext.selection.end.coerceIn(0, normalized.length)
                            rawNext.copy(text = normalized, selection = TextRange(start, end))
                        }
                        val changed = next.text != field.text
                        field = next
                        if (changed) onValueChange(next.text)
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("filter-muscle-search"),
                )
            }
            if (field.text.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClear)
                        .semantics { contentDescription = "Очистить поиск мышцы" }
                        .testTag("filter-muscle-search-clear"),
                    contentAlignment = Alignment.Center,
                ) {
                    CatalogIcon(
                        glyph = CatalogGlyph.Close,
                        size = 16.dp,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun EquipmentAccordionBody(
    selected: Set<Equipment>,
    onToggle: (Equipment) -> Unit,
) {
    Text(
        text = "Показываем упражнения, для которых хватит отмеченного инвентаря.",
        style = MaterialTheme.typography.bodySmall,
        color = FittyTheme.colors.textDim,
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Equipment.entries.forEach { equipment ->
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
                        if (equipment == Equipment.NONE) {
                            FittyTheme.colors.bodyweight
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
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
    val muscle = filters.muscle ?: return "Любая"
    return when (filters.role) {
        MuscleRole.PRIMARY -> "${muscle.label} (основная)"
        MuscleRole.ASSISTING -> "${muscle.label} (вспом.)"
    }
}

private fun equipmentSummaryLabel(filters: CatalogFilters): String {
    if (filters.availableEquipment.isEmpty()) return "Любой"
    return Equipment.entries
        .filter { it in filters.availableEquipment }
        .joinToString(", ") { it.label }
}
