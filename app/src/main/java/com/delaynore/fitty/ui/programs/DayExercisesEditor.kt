package com.delaynore.fitty.ui.programs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.domain.formatRecommendation
import com.delaynore.fitty.ui.DragHandleZone
import com.delaynore.fitty.ui.DragReorderState
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.ListTitleText
import com.delaynore.fitty.ui.dragReorderItem
import com.delaynore.fitty.ui.measureLabel
import com.delaynore.fitty.ui.measureTag
import com.delaynore.fitty.ui.rememberDragReorderState
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun DayExercisesEditor(
    day: TrainingDayDraft,
    expandedExerciseId: Long?,
    showErrors: Boolean,
    scrollState: ScrollState,
    viewport: () -> LayoutCoordinates?,
    onToggleExpanded: (Long) -> Unit,
    onCollapseExpanded: () -> Unit,
    onPickExercise: (Long?) -> Unit,
    onChange: (Long, (ExerciseDraft) -> ExerciseDraft) -> Unit,
    onDelete: (Long) -> Unit,
    onMove: (Long, Int) -> Unit,
) {
    val focus = LocalFocusManager.current
    val reorderState = rememberDragReorderState()

    LaunchedEffect(expandedExerciseId, day.exercises.size) {
        if (expandedExerciseId != null && day.exercises.lastOrNull()?.id == expandedExerciseId) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val handleWidth = if (maxWidth <= 360.dp) 38.dp else 42.dp
        val exerciseIds = day.exercises.map { it.id }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            day.exercises.forEachIndexed { index, exercise ->
                key(exercise.id) {
                    ExerciseEditorCard(
                        exercise = exercise,
                        index = index,
                        exerciseCount = day.exercises.size,
                        exerciseIds = exerciseIds,
                        handleWidth = handleWidth,
                        expanded = expandedExerciseId == exercise.id,
                        showErrors = showErrors,
                        reorderState = reorderState,
                        onToggle = {
                            focus.clearFocus()
                            onToggleExpanded(exercise.id)
                        },
                        onDragStart = {
                            focus.clearFocus()
                            onCollapseExpanded()
                        },
                        onChange = { change -> onChange(exercise.id, change) },
                        onReplace = {
                            focus.clearFocus()
                            onPickExercise(exercise.id)
                        },
                        onDelete = {
                            focus.clearFocus()
                            onDelete(exercise.id)
                        },
                        onMove = onMove,
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    focus.clearFocus()
                    onPickExercise(null)
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Добавить упражнение") }
        }
    }
}

@Composable
private fun ExerciseEditorCard(
    exercise: ExerciseDraft,
    index: Int,
    exerciseCount: Int,
    exerciseIds: List<Long>,
    handleWidth: Dp,
    expanded: Boolean,
    showErrors: Boolean,
    reorderState: DragReorderState,
    onToggle: () -> Unit,
    onDragStart: () -> Unit,
    onChange: ((ExerciseDraft) -> ExerciseDraft) -> Unit,
    onReplace: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Long, Int) -> Unit,
) {
    val isDragging = reorderState.draggingId == exercise.id
    val invalid = showErrors && !exercise.valid
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "exercise-chevron",
    )
    val containerColor = when {
        isDragging -> MaterialTheme.colorScheme.surfaceContainer
        invalid -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val border = when {
        isDragging -> BorderStroke(1.dp, FittyTheme.colors.primaryBorder)
        invalid -> BorderStroke(1.dp, FittyTheme.colors.errorBorder)
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exercise-card-${exercise.id}")
            .dragReorderItem(exercise.id, reorderState),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DragHandleZone(
                    id = exercise.id,
                    index = index,
                    itemCount = exerciseCount,
                    orderedIds = exerciseIds,
                    itemLabel = exercise.name,
                    enabled = exerciseCount > 1,
                    reorderState = reorderState,
                    onDragStart = onDragStart,
                    onMove = onMove,
                    modifier = Modifier
                        .width(handleWidth)
                        .fillMaxHeight()
                        .heightIn(min = 56.dp),
                )

                VerticalDivider(
                    modifier = Modifier.fillMaxHeight(),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            stateDescription = if (expanded) "Развёрнуто" else "Свёрнуто"
                        }
                        .clickable(onClick = onToggle)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        ListTitleText(
                            text = exercise.name,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        val summary = formatRecommendation(exercise.sets.trim().toIntOrNull(), exercise.goal)
                        if (summary != null) {
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        text = "⌄",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(chevronRotation),
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(Modifier.fillMaxWidth()) {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val setsError = !exercise.sets.validRecommendation()
                            DraftTextField(
                                value = exercise.sets,
                                resetKey = exercise.id,
                                onValueChange = { value -> onChange { it.copy(sets = value) } },
                                label = { Text("Подходы") },
                                singleLine = true,
                                isError = setsError,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f).testTag("recommendation-sets"),
                            )
                            val targetError = !exercise.validTarget
                            DraftTextField(
                                value = exercise.target,
                                resetKey = exercise.id,
                                onValueChange = { value -> onChange { it.copy(target = value) } },
                                label = { Text(exercise.type.measureLabel) },
                                singleLine = true,
                                isError = targetError,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = if (exercise.type == ExerciseType.DISTANCE) {
                                        KeyboardType.Decimal
                                    } else {
                                        KeyboardType.Number
                                    },
                                ),
                                modifier = Modifier.weight(1f).testTag("recommendation-${exercise.type.measureTag}"),
                            )
                        }

                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = onReplace,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text("⇄ Заменить упражнение")
                            }
                            TextButton(
                                onClick = onDelete,
                                shape = CircleShape,
                                colors = ButtonDefaults.textButtonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                modifier = Modifier.semantics {
                                    contentDescription = "Удалить упражнение «${exercise.name}»"
                                },
                            ) {
                                Text("Удалить")
                            }
                        }
                    }
                }
            }
        }
    }
}
