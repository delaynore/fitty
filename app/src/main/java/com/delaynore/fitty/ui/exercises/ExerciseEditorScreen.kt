package com.delaynore.fitty.ui.exercises

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.data.exercises.Equipment
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.MuscleGroup
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.domain.EXERCISE_NAME_MAX_GRAPHEMES
import com.delaynore.fitty.domain.BodyWeightParticipation
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.MovementFamily
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.TECHNIQUE_MAX_GRAPHEMES
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.evaluateTextLimit
import com.delaynore.fitty.domain.isPrimaryEquipmentAllowed
import com.delaynore.fitty.domain.matchesNormalizedWordQuery
import com.delaynore.fitty.domain.toggleEquipmentSelection
import com.delaynore.fitty.domain.validateExerciseName
import com.delaynore.fitty.domain.validateTechnique
import com.delaynore.fitty.ui.CompactText
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.FittyConfirmationSheet
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.FullWrapText
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.limitSupportingText
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlin.math.roundToInt

internal enum class ExerciseEditorSubmitMode {
    CreateFromCatalog,
    CreateForDayPick,
    CreateForDayReplace,
    Edit,
}

private enum class EditorSheet {
    TYPE,
    PRIMARY_EQUIPMENT,
    WEIGHT_RECORDING_METHOD,
    PRIMARY_MOVEMENT,
    PRIMARY_MUSCLE,
    ASSISTING_MUSCLES,
    EQUIPMENT,
}

@Composable
internal fun ExerciseEditorScreen(
    viewModel: ExerciseEditorViewModel,
    onBack: () -> Unit,
    submitMode: ExerciseEditorSubmitMode? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val draft = uiState.draft ?: return
    val resolvedSubmitMode = submitMode
        ?: if (draft.isEditing) ExerciseEditorSubmitMode.Edit else ExerciseEditorSubmitMode.CreateFromCatalog
    var confirmDiscard by rememberSaveable(uiState.draftVersion) { mutableStateOf(false) }

    val handleBack = {
        val current = viewModel.uiState.value.draft
        if (current != null && !current.saving) {
            if (current.isDirty) confirmDiscard = true else onBack()
        }
    }

    BackHandler(onBack = handleBack)

    if (confirmDiscard) {
        FittyConfirmationSheet(
            title = "Выйти без сохранения?",
            confirmLabel = "Выйти без сохранения",
            dismissLabel = "Остаться в редакторе",
            onConfirm = {
                confirmDiscard = false
                onBack()
            },
            onDismiss = { confirmDiscard = false },
            destructive = true,
        ) {
            Text(
                text = "Внесённые изменения не сохранятся.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (draft.createBasedOnPrompt != null) {
        FittyConfirmationSheet(
            title = "Создать новое упражнение?",
            confirmLabel = "Создать на основе",
            dismissLabel = "Отмена",
            onConfirm = viewModel::confirmCreateBasedOn,
            onDismiss = viewModel::dismissCreateBasedOn,
        ) {
            Text(
                text = "Изменение базового свойства создаст новое упражнение с предзаполненными параметрами, не затрагивая прежнее.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    key(uiState.draftVersion) {
        ExerciseEditorContent(
            state = draft,
            draftVersion = uiState.draftVersion,
            submitMode = resolvedSubmitMode,
            onNameChange = viewModel::changeName,
            onTypeSelected = viewModel::selectType,
            onPrimaryEquipmentSelected = viewModel::selectPrimaryEquipment,
            onWeightRecordingMethodSelected = viewModel::selectWeightRecordingMethod,
            onPrimaryMovementSelected = viewModel::selectPrimaryMovement,
            onPrimaryMuscleSelected = viewModel::selectPrimaryMuscle,
            onAssistingMusclesChange = viewModel::setAssistingMuscles,
            onEquipmentChange = viewModel::setEquipment,
            onDifficultySelected = viewModel::selectDifficulty,
            onBodyWeightParticipationSelected = viewModel::selectBodyWeightParticipation,
            onTechniqueChange = viewModel::changeTechnique,
            onBack = handleBack,
            onSave = viewModel::save,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExerciseEditorContent(
    state: ExerciseEditorState,
    draftVersion: Long = 0L,
    submitMode: ExerciseEditorSubmitMode = if (state.isEditing) {
        ExerciseEditorSubmitMode.Edit
    } else {
        ExerciseEditorSubmitMode.CreateFromCatalog
    },
    onNameChange: (String) -> Unit,
    onTypeSelected: (ExerciseType) -> Unit,
    onPrimaryEquipmentSelected: (PrimaryEquipment) -> Unit = {},
    onWeightRecordingMethodSelected: (WeightRecordingMethod?) -> Unit = {},
    onPrimaryMovementSelected: (MovementSelection?) -> Unit = {},
    onPrimaryMuscleSelected: (MuscleGroup?) -> Unit,
    onAssistingMusclesChange: (Set<MuscleGroup>) -> Unit,
    onEquipmentChange: (Set<Equipment>) -> Unit,
    onDifficultySelected: (TechniqueDifficulty?) -> Unit,
    onBodyWeightParticipationSelected: (BodyWeightParticipation) -> Unit = {},
    onTechniqueChange: (String) -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()
    var activeSheet by rememberSaveable(draftVersion) { mutableStateOf<EditorSheet?>(null) }

    val nameFocusRequester = remember { FocusRequester() }
    val techniqueFocusRequester = remember { FocusRequester() }
    val nameBringIntoView = remember { BringIntoViewRequester() }
    val typeBringIntoView = remember { BringIntoViewRequester() }
    val techniqueBringIntoView = remember { BringIntoViewRequester() }

    LaunchedEffect(state.validationAttempt) {
        if (state.validationAttempt <= 0) return@LaunchedEffect
        when {
            validateExerciseName(state.name) != null -> {
                nameBringIntoView.bringIntoView()
                nameFocusRequester.requestFocus()
            }
            state.type == null -> {
                focusManager.clearFocus()
                typeBringIntoView.bringIntoView()
            }
            validateTechnique(state.technique) != null -> {
                techniqueBringIntoView.bringIntoView()
                techniqueFocusRequester.requestFocus()
            }
        }
    }

    val title = if (state.isEditing) "Редактирование" else "Новое упражнение"
    val ctaLabel = when (submitMode) {
        ExerciseEditorSubmitMode.Edit -> "Сохранить изменения"
        ExerciseEditorSubmitMode.CreateFromCatalog -> "Сохранить упражнение"
        ExerciseEditorSubmitMode.CreateForDayPick -> "Создать и добавить в день"
        ExerciseEditorSubmitMode.CreateForDayReplace -> "Создать и заменить в дне"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PageHeader(title, onBack)

            // Section 1: Основное (обязательно)
            EditorSectionCard(title = "Основное", badge = "обязательно") {
                val nameLimit = evaluateTextLimit(state.name, EXERCISE_NAME_MAX_GRAPHEMES)
                val nameError = validateExerciseName(state.name)
                    ?.takeIf { state.showValidation || nameLimit.isOverLimit }

                Column(
                    modifier = Modifier.bringIntoViewRequester(nameBringIntoView),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DraftTextField(
                        value = state.name,
                        onValueChange = onNameChange,
                        resetKey = draftVersion,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(nameFocusRequester)
                            .testTag("exercise-name-input"),
                        enabled = !state.saving && !state.isEditingBuiltIn,
                        label = { Text("Название *") },
                        placeholder = { Text("Название упражнения") },
                        singleLine = true,
                        isError = nameError != null,
                        supportingText = limitSupportingText(nameLimit, nameError),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    )

                    state.duplicateName?.let { duplicate ->
                        DuplicateNameBanner(duplicateName = duplicate)
                    }
                }

                Column(
                    modifier = Modifier.bringIntoViewRequester(typeBringIntoView),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Тип записи *",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.typeLocked && state.type != null) {
                        LockedExerciseTypeCard(
                            type = state.type,
                            enabled = !state.saving,
                            onClick = {
                                focusManager.clearFocus()
                                activeSheet = EditorSheet.TYPE
                            },
                        )
                    } else {
                        val typeError = state.showValidation && state.type == null
                        EditorPickerField(
                            value = state.type?.label,
                            placeholder = "Выберите тип записи",
                            leadingContent = state.type?.let { selected ->
                                { ExerciseTypeBadge(type = selected, size = 32.dp, cornerRadius = 10.dp) }
                            },
                            isError = typeError,
                            enabled = !state.saving,
                            testTag = "exercise-type-field",
                            onClick = {
                                focusManager.clearFocus()
                                activeSheet = EditorSheet.TYPE
                            },
                        )
                        if (typeError) {
                            Text(
                                text = "Выберите тип записи",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("exercise-type-error"),
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Основной инвентарь",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    EditorPickerField(
                        value = primaryEquipmentEditorLabel(state.primaryEquipment),
                        placeholder = "Не указан",
                        enabled = !state.saving,
                        testTag = "exercise-primary-equipment-field",
                        onClick = {
                            focusManager.clearFocus()
                            activeSheet = EditorSheet.PRIMARY_EQUIPMENT
                        },
                    )
                }

                if (state.type == ExerciseType.WEIGHT_AND_REPS) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Учёт веса",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        EditorPickerField(
                            value = state.weightRecordingMethod?.label,
                            placeholder = "Общий вес",
                            enabled = !state.saving,
                            testTag = "exercise-weight-method-field",
                            onClick = {
                                focusManager.clearFocus()
                                activeSheet = EditorSheet.WEIGHT_RECORDING_METHOD
                            },
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Основное движение",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    EditorPickerField(
                        value = state.primaryMovement?.family?.label,
                        placeholder = "Не указано",
                        enabled = !state.saving,
                        testTag = "exercise-primary-movement-field",
                        onClick = {
                            focusManager.clearFocus()
                            activeSheet = EditorSheet.PRIMARY_MOVEMENT
                        },
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Участие массы тела",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BodyWeightParticipation.entries.forEach { option ->
                            FilterChip(
                                selected = state.bodyWeightParticipation == option,
                                onClick = { onBodyWeightParticipationSelected(option) },
                                enabled = !state.saving,
                                label = { Text(option.label) },
                                modifier = Modifier.testTag("editor-bodyweight-${option.name}"),
                            )
                        }
                    }
                    state.defaultBodyWeightParticipation?.let { default ->
                        TextButton(
                            onClick = { onBodyWeightParticipationSelected(default) },
                            enabled = !state.saving && state.bodyWeightParticipation != default,
                        ) {
                            Text("Сбросить участие массы тела")
                        }
                    }
                }
            }

            // Section 2: Мышцы и инвентарь (необязательно)
            EditorSectionCard(title = "Мышцы и инвентарь", badge = "необязательно") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Основная группа мышц",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    EditorPickerField(
                        value = state.primaryMuscle?.label,
                        placeholder = "Не указана",
                        enabled = !state.saving,
                        testTag = "exercise-primary-muscle-field",
                        onClick = {
                            focusManager.clearFocus()
                            activeSheet = EditorSheet.PRIMARY_MUSCLE
                        },
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Вспомогательные группы",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val assistingSummary = MuscleGroup.entries
                        .filter { it in state.assistingMuscles }
                        .takeIf { it.isNotEmpty() }
                        ?.joinToString(", ") { it.label }
                    EditorPickerField(
                        value = assistingSummary,
                        placeholder = "Не указаны",
                        enabled = !state.saving,
                        testTag = "exercise-assisting-muscles-field",
                        onClick = {
                            focusManager.clearFocus()
                            activeSheet = EditorSheet.ASSISTING_MUSCLES
                        },
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Оборудование",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val equipmentSummary = Equipment.entries
                        .filter { it in state.equipment }
                        .takeIf { it.isNotEmpty() }
                        ?.joinToString(", ") { it.label }
                    EditorPickerField(
                        value = equipmentSummary,
                        placeholder = "Не указано",
                        enabled = !state.saving,
                        testTag = "exercise-equipment-field",
                        onClick = {
                            focusManager.clearFocus()
                            activeSheet = EditorSheet.EQUIPMENT
                        },
                    )
                }
            }

            // Section 3: Техника (необязательно)
            EditorSectionCard(title = "Техника", badge = "необязательно") {
                DifficultySliderBlock(
                    difficulty = state.difficulty,
                    enabled = !state.saving,
                    onSelect = onDifficultySelected,
                )

                val techniqueLimit = evaluateTextLimit(
                    state.technique,
                    TECHNIQUE_MAX_GRAPHEMES,
                    alwaysShowCounter = true,
                )
                val techniqueError = validateTechnique(state.technique)
                    ?.takeIf { state.showValidation || techniqueLimit.isOverLimit }

                Column(modifier = Modifier.bringIntoViewRequester(techniqueBringIntoView)) {
                    DraftTextField(
                        value = state.technique,
                        onValueChange = onTechniqueChange,
                        resetKey = draftVersion,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(techniqueFocusRequester)
                            .testTag("exercise-technique-input"),
                        enabled = !state.saving,
                        label = { Text("Техника выполнения") },
                        placeholder = { Text("Опишите технику выполнения по шагам") },
                        minLines = 3,
                        isError = techniqueError != null,
                        supportingText = limitSupportingText(techniqueLimit, techniqueError),
                    )
                }
            }

            state.error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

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
                    onClick = onSave,
                    enabled = state.canSave,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("exercise-editor-save"),
                ) {
                    Text(ctaLabel)
                }
            }
        }
    }

    when (activeSheet) {
        EditorSheet.TYPE -> ExerciseTypePickerSheet(
            selected = state.type,
            onSelect = { type ->
                onTypeSelected(type)
                activeSheet = null
            },
            onDismiss = { activeSheet = null },
        )
        EditorSheet.PRIMARY_EQUIPMENT -> PrimaryEquipmentPickerSheet(
            exerciseType = state.type,
            selected = state.primaryEquipment,
            onSelect = { equipment ->
                onPrimaryEquipmentSelected(equipment)
                activeSheet = null
            },
            onDismiss = { activeSheet = null },
        )
        EditorSheet.WEIGHT_RECORDING_METHOD -> WeightRecordingMethodPickerSheet(
            selected = state.weightRecordingMethod,
            onSelect = { method ->
                onWeightRecordingMethodSelected(method)
                activeSheet = null
            },
            onDismiss = { activeSheet = null },
        )
        EditorSheet.PRIMARY_MOVEMENT -> PrimaryMovementPickerSheet(
            selected = state.primaryMovement,
            onSelect = { movement ->
                onPrimaryMovementSelected(movement)
                activeSheet = null
            },
            onDismiss = { activeSheet = null },
        )
        EditorSheet.PRIMARY_MUSCLE -> PrimaryMusclePickerSheet(
            selected = state.primaryMuscle,
            onSelect = { muscle ->
                onPrimaryMuscleSelected(muscle)
                activeSheet = null
            },
            onDismiss = { activeSheet = null },
        )
        EditorSheet.ASSISTING_MUSCLES -> AssistingMusclesPickerSheet(
            primaryMuscle = state.primaryMuscle,
            selected = state.assistingMuscles,
            onConfirm = { muscles ->
                onAssistingMusclesChange(muscles)
                activeSheet = null
            },
            onDismiss = { activeSheet = null },
        )
        EditorSheet.EQUIPMENT -> EquipmentPickerSheet(
            selected = state.equipment,
            onConfirm = { equipment ->
                onEquipmentChange(equipment)
                activeSheet = null
            },
            onDismiss = { activeSheet = null },
        )
        null -> Unit
    }
}

@Composable
private fun EditorSectionCard(
    title: String,
    badge: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = FittyTheme.colors.textDim,
                )
            }
            content()
        }
    }
}

@Composable
private fun DuplicateNameBanner(duplicateName: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exercise-duplicate-warning"),
        color = FittyTheme.colors.amberContainer,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, FittyTheme.colors.amberBorder),
    ) {
        Text(
            text = "Упражнение «$duplicateName» уже есть в каталоге. Можно сохранить всё равно или уточнить название.",
            style = MaterialTheme.typography.bodySmall,
            color = FittyTheme.colors.onAmberContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun LockedExerciseTypeCard(
    type: ExerciseType,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val dashColor = MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .background(FittyTheme.colors.surfaceSlider)
            .drawBehind {
                drawRoundRect(
                    color = dashColor,
                    cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f),
                    ),
                )
            }
            .padding(12.dp)
            .testTag("exercise-type-locked"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ExerciseTypeBadge(type = type, size = 32.dp, cornerRadius = 10.dp)
            Text(
                text = type.label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            CatalogIcon(
                glyph = CatalogGlyph.Lock,
                size = 18.dp,
                tint = FittyTheme.colors.textDim,
                modifier = Modifier.semantics { contentDescription = "Тип записи заблокирован" },
            )
        }
        Text(
            text = "Тип записи нельзя изменить — упражнение уже используется в программе или истории.",
            style = MaterialTheme.typography.bodySmall,
            color = FittyTheme.colors.textDim,
        )
    }
}

@Composable
private fun EditorPickerField(
    value: String?,
    placeholder: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    leadingContent: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
) {
    val borderColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .testTag(testTag),
        color = FittyTheme.colors.surfaceSlider,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            leadingContent?.invoke()
            Text(
                text = value ?: placeholder,
                style = MaterialTheme.typography.bodyLarge,
                color = if (value != null) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    FittyTheme.colors.textPlaceholder
                },
                modifier = Modifier.weight(1f),
            )
            FittyGlyph(FittyIcon.ChevronRight)
        }
    }
}

@Composable
private fun DifficultySliderBlock(
    difficulty: TechniqueDifficulty?,
    enabled: Boolean,
    onSelect: (TechniqueDifficulty?) -> Unit,
) {
    val currentIndex = difficulty?.let { it.ordinal + 1 } ?: 0
    val stopLabels = listOf("Нет", "Нач.", "Сред.", "Продв.")

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Сложность техники",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DifficultyBars(difficulty = difficulty)
            }
            if (difficulty != null) {
                TextButton(
                    onClick = { onSelect(null) },
                    enabled = enabled,
                    modifier = Modifier.testTag("editor-difficulty-reset"),
                ) {
                    Text("Сбросить")
                }
            }
        }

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
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = difficulty?.label ?: "Не указана",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (difficulty != null) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        FittyTheme.colors.textDim
                    },
                )
                val slider = remember { SliderState(currentIndex.toFloat(), steps = 2, trackRange = 0f..3f) }
                SideEffect { slider.value = currentIndex.toFloat() }
                Slider(
                    state = slider,
                    onValueChange = { raw ->
                        val step = raw.roundToInt().coerceIn(0, 3)
                        onSelect(if (step == 0) null else TechniqueDifficulty.entries[step - 1])
                    },
                    enabled = enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor-difficulty-slider"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    stopLabels.forEachIndexed { index, label ->
                        val selected = index == currentIndex
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                FittyTheme.colors.textDim
                            },
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.extraSmall)
                                .clickable(enabled = enabled) {
                                    onSelect(if (index == 0) null else TechniqueDifficulty.entries[index - 1])
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("editor-difficulty-$index"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseTypePickerSheet(
    selected: ExerciseType?,
    onSelect: (ExerciseType) -> Unit,
    onDismiss: () -> Unit,
) {
    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FullWrapText(
                text = "Тип записи",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            ExerciseType.entries.forEach { type ->
                val isSelected = type == selected
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.RadioButton) { onSelect(type) }
                        .testTag("type-option-${type.name}"),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) FittyTheme.colors.primaryBorder else MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ExerciseTypeBadge(type = type, size = 36.dp, cornerRadius = 10.dp)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = type.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = type.exampleHint(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        RadioButton(selected = isSelected, onClick = null)
                    }
                }
            }
        }
    }
}

@Composable
private fun PrimaryMusclePickerSheet(
    selected: MuscleGroup?,
    onSelect: (MuscleGroup?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var queryVersion by rememberSaveable { mutableStateOf(0L) }
    val filtered = remember(query) {
        MuscleGroup.entries.filter { matchesNormalizedWordQuery(it.label, query) }
    }

    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FullWrapText(
                text = "Основная мышца",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            MuscleSearchBox(
                query = query,
                queryVersion = queryVersion,
                onQueryChange = { query = it },
                onClear = {
                    query = ""
                    queryVersion += 1
                },
            )
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (query.isBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(MaterialTheme.shapes.small)
                            .clickable(role = Role.RadioButton) { onSelect(null) }
                            .padding(horizontal = 8.dp)
                            .testTag("primary-muscle-none"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        RadioButton(selected = selected == null, onClick = null)
                        Text(
                            text = "Не указана",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (filtered.isEmpty()) {
                    Text(
                        text = "Мышца не найдена",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FittyTheme.colors.textDim,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    filtered.forEach { muscle ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(MaterialTheme.shapes.small)
                                .clickable(role = Role.RadioButton) { onSelect(muscle) }
                                .padding(horizontal = 8.dp)
                                .testTag("primary-muscle-${muscle.name}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            RadioButton(selected = selected == muscle, onClick = null)
                            Text(
                                text = muscle.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistingMusclesPickerSheet(
    primaryMuscle: MuscleGroup?,
    selected: Set<MuscleGroup>,
    onConfirm: (Set<MuscleGroup>) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(selected) }
    var query by rememberSaveable { mutableStateOf("") }
    var queryVersion by rememberSaveable { mutableStateOf(0L) }
    val filtered = remember(query) {
        MuscleGroup.entries.filter { matchesNormalizedWordQuery(it.label, query) }
    }

    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FullWrapText(
                text = "Вспомогательные группы",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            MuscleSearchBox(
                query = query,
                queryVersion = queryVersion,
                onQueryChange = { query = it },
                onClear = {
                    query = ""
                    queryVersion += 1
                },
            )
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (filtered.isEmpty()) {
                    Text(
                        text = "Мышца не найдена",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FittyTheme.colors.textDim,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    filtered.forEach { muscle ->
                        val isPrimary = muscle == primaryMuscle
                        val checked = !isPrimary && muscle in draft
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(MaterialTheme.shapes.small)
                                .alpha(if (isPrimary) 0.5f else 1f)
                                .clickable(enabled = !isPrimary, role = Role.Checkbox) {
                                    draft = if (muscle in draft) draft - muscle else draft + muscle
                                }
                                .padding(horizontal = 8.dp)
                                .testTag("assisting-muscle-${muscle.name}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null, enabled = !isPrimary)
                            Text(
                                text = muscle.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            if (isPrimary) {
                                CompactText(
                                    text = "Основная",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }
            }
            Button(
                onClick = { onConfirm(draft) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("assisting-muscles-confirm"),
            ) {
                Text(if (draft.isEmpty()) "Готово" else "Готово · выбрано ${draft.size}")
            }
        }
    }
}

@Composable
private fun EquipmentPickerSheet(
    selected: Set<Equipment>,
    onConfirm: (Set<Equipment>) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(selected) }

    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FullWrapText(
                text = "Оборудование",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = "«Без инвентаря» взаимоисключающий с конкретным инвентарём.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Equipment.entries.forEach { equipment ->
                    val checked = equipment in draft
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(MaterialTheme.shapes.small)
                            .clickable(role = Role.Checkbox) {
                                draft = toggleEquipmentSelection(draft, equipment)
                            }
                            .padding(horizontal = 8.dp)
                            .testTag("equipment-option-${equipment.name}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Text(
                            text = equipment.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (equipment == Equipment.NONE) {
                                FittyTheme.colors.bodyweight
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
            }
            Button(
                onClick = { onConfirm(draft) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("equipment-confirm"),
            ) {
                Text(if (draft.isEmpty()) "Готово" else "Готово · выбрано ${draft.size}")
            }
        }
    }
}

@Composable
private fun MuscleSearchBox(
    query: String,
    queryVersion: Long,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
) {
    CatalogSearchInput(
        value = query,
        resetVersion = queryVersion,
        placeholder = "Поиск мышцы",
        onValueChange = onQueryChange,
        onClear = onClear,
        inputTag = "editor-muscle-search",
        clearTag = "editor-muscle-search-clear",
        clearContentDescription = "Очистить поиск мышцы",
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun ExerciseType.exampleHint(): String = when (this) {
    ExerciseType.WEIGHT_AND_REPS -> "Штанга, гантели, тренажёры"
    ExerciseType.REPS -> "Отжимания, подтягивания"
    ExerciseType.DURATION -> "Планка, статические удержания"
    ExerciseType.DISTANCE -> "Бег, прогулка фермера"
}

private fun primaryEquipmentEditorLabel(equipment: PrimaryEquipment): String? = when (equipment) {
    PrimaryEquipment.Unspecified -> null
    PrimaryEquipment.EquipmentFree -> "Без инвентаря"
    is PrimaryEquipment.Specific -> equipment.equipment.label
}

@Composable
private fun PrimaryEquipmentPickerSheet(
    exerciseType: ExerciseType?,
    selected: PrimaryEquipment,
    onSelect: (PrimaryEquipment) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = remember(exerciseType) {
        buildList {
            add(PrimaryEquipment.Unspecified)
            if (exerciseType == null || isPrimaryEquipmentAllowed(exerciseType, PrimaryEquipment.EquipmentFree)) {
                add(PrimaryEquipment.EquipmentFree)
            }
            EquipmentKind.entries.forEach { kind ->
                val candidate = PrimaryEquipment.Specific(kind)
                if (exerciseType == null || isPrimaryEquipmentAllowed(exerciseType, candidate)) {
                    add(candidate)
                }
            }
        }
    }
    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Основной инвентарь",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            options.forEach { option ->
                val label = primaryEquipmentEditorLabel(option) ?: "Не указан"
                val tag = when (option) {
                    PrimaryEquipment.Unspecified -> "unspecified"
                    PrimaryEquipment.EquipmentFree -> "equipment_free"
                    is PrimaryEquipment.Specific -> option.equipment.id
                }
                val isSelected = option == selected
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.Button) { onSelect(option) }
                        .testTag("primary-equipment-option-$tag"),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WeightRecordingMethodPickerSheet(
    selected: WeightRecordingMethod?,
    onSelect: (WeightRecordingMethod?) -> Unit,
    onDismiss: () -> Unit,
) {
    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Учёт веса",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            WeightRecordingMethod.entries.forEach { method ->
                val isSelected = method == selected
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.Button) { onSelect(method) }
                        .testTag("weight-method-option-${method.name}"),
                ) {
                    Text(
                        text = method.label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PrimaryMovementPickerSheet(
    selected: MovementSelection?,
    onSelect: (MovementSelection?) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = remember { listOf<MovementSelection?>(null) + MovementFamily.entries.map(MovementSelection::FamilyOnly) }
    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Основное движение",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            options.forEach { option ->
                val label = option?.family?.label ?: "Не указано"
                val tag = option?.family?.name ?: "NONE"
                val isSelected = option == selected
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.Button) { onSelect(option) }
                        .testTag("primary-movement-option-$tag"),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}
