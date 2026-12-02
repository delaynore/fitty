package com.delaynore.fitty.ui.exercises

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.domain.CATALOG_SEARCH_MAX_GRAPHEMES
import com.delaynore.fitty.domain.capGraphemes
import com.delaynore.fitty.domain.normalizeSingleLineInput
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun ExerciseTypeBadge(
    type: ExerciseType,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    cornerRadius: Dp = 12.dp,
) {
    val colors = FittyTheme.colors
    val bg: Color
    val fg: Color
    when (type) {
        ExerciseType.WEIGHT_AND_REPS -> {
            bg = colors.exerciseTypeWeightBg
            fg = colors.exerciseTypeWeightFg
        }
        ExerciseType.REPS -> {
            bg = colors.exerciseTypeRepsBg
            fg = colors.exerciseTypeRepsFg
        }
        ExerciseType.DURATION -> {
            bg = colors.exerciseTypeDurationBg
            fg = colors.exerciseTypeDurationFg
        }
        ExerciseType.DISTANCE -> {
            bg = colors.exerciseTypeDistanceBg
            fg = colors.exerciseTypeDistanceFg
        }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(bg)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size * 0.55f)) {
            val s = this.size.width / 24f
            val stroke = Stroke(width = 2f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (type) {
                ExerciseType.WEIGHT_AND_REPS -> {
                    // Dumbbell
                    drawLine(fg, Offset(6 * s, 12 * s), Offset(18 * s, 12 * s), stroke.width, StrokeCap.Round)
                    drawRoundRect(fg, Offset(3.5f * s, 7.5f * s), Size(2.8f * s, 9f * s), CornerRadius(1.2f * s))
                    drawRoundRect(fg, Offset(17.7f * s, 7.5f * s), Size(2.8f * s, 9f * s), CornerRadius(1.2f * s))
                    drawRoundRect(fg, Offset(1.5f * s, 9.5f * s), Size(2f * s, 5f * s), CornerRadius(1f * s))
                    drawRoundRect(fg, Offset(20.5f * s, 9.5f * s), Size(2f * s, 5f * s), CornerRadius(1f * s))
                }
                ExerciseType.REPS -> {
                    // Repeat arrows
                    val path = Path().apply {
                        moveTo(17 * s, 4 * s)
                        lineTo(20 * s, 7 * s)
                        lineTo(17 * s, 10 * s)
                        moveTo(4 * s, 11 * s)
                        lineTo(4 * s, 9 * s)
                        cubicTo(4 * s, 7.5f * s, 5.2f * s, 7 * s, 7 * s, 7 * s)
                        lineTo(20 * s, 7 * s)

                        moveTo(7 * s, 20 * s)
                        lineTo(4 * s, 17 * s)
                        lineTo(7 * s, 14 * s)
                        moveTo(20 * s, 13 * s)
                        lineTo(20 * s, 15 * s)
                        cubicTo(20 * s, 16.5f * s, 18.8f * s, 17 * s, 17 * s, 17 * s)
                        lineTo(4 * s, 17 * s)
                    }
                    drawPath(path, fg, style = stroke)
                }
                ExerciseType.DURATION -> {
                    // Stopwatch
                    drawCircle(fg, radius = 7.5f * s, center = Offset(12 * s, 13.5f * s), style = stroke)
                    val path = Path().apply {
                        moveTo(10 * s, 3 * s)
                        lineTo(14 * s, 3 * s)
                        moveTo(12 * s, 3 * s)
                        lineTo(12 * s, 6 * s)
                        moveTo(12 * s, 10 * s)
                        lineTo(12 * s, 14 * s)
                        lineTo(15 * s, 14 * s)
                    }
                    drawPath(path, fg, style = stroke)
                }
                ExerciseType.DISTANCE -> {
                    // Route / path
                    drawCircle(fg, radius = 2.5f * s, center = Offset(6 * s, 18 * s), style = stroke)
                    drawCircle(fg, radius = 2.5f * s, center = Offset(18 * s, 6 * s), style = stroke)
                    val path = Path().apply {
                        moveTo(8.5f * s, 18 * s)
                        lineTo(14 * s, 18 * s)
                        cubicTo(16.5f * s, 18 * s, 16.5f * s, 12 * s, 14 * s, 12 * s)
                        lineTo(10 * s, 12 * s)
                        cubicTo(7.5f * s, 12 * s, 7.5f * s, 6 * s, 10 * s, 6 * s)
                        lineTo(15.5f * s, 6 * s)
                    }
                    drawPath(path, fg, style = stroke)
                }
            }
        }
    }
}

@Composable
internal fun DifficultyBars(
    difficulty: TechniqueDifficulty?,
    modifier: Modifier = Modifier,
) {
    val filledCount = difficulty?.let { it.ordinal + 1 } ?: 0
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = modifier.semantics {
            contentDescription = "Сложность: ${difficulty?.label ?: "Не указана"}"
        },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        val heights = listOf(6.dp, 10.dp, 14.dp)
        heights.forEachIndexed { index, barHeight ->
            Box(
                modifier = Modifier
                    .size(width = 3.dp, height = barHeight)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(if (index < filledCount) activeColor else inactiveColor),
            )
        }
    }
}

internal enum class CatalogGlyph {
    Search,
    Filter,
    Close,
    Plus,
    Swap,
    ChevronDown,
    ChevronUp,
    Edit,
    MoreVert,
    Muscles,
    Equipment,
    Difficulty,
    Lock,
}

@Composable
internal fun CatalogIcon(
    glyph: CatalogGlyph,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier.size(size)) {
        val s = this.size.width / 24f
        val stroke = Stroke(width = 2f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (glyph) {
            CatalogGlyph.Search -> {
                drawCircle(tint, radius = 7f * s, center = Offset(10.5f * s, 10.5f * s), style = stroke)
                drawLine(tint, Offset(16 * s, 16 * s), Offset(21 * s, 21 * s), stroke.width, StrokeCap.Round)
            }
            CatalogGlyph.Filter -> {
                drawLine(tint, Offset(4 * s, 7 * s), Offset(20 * s, 7 * s), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(7 * s, 12 * s), Offset(17 * s, 12 * s), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(10 * s, 17 * s), Offset(14 * s, 17 * s), stroke.width, StrokeCap.Round)
            }
            CatalogGlyph.Close -> {
                drawLine(tint, Offset(6 * s, 6 * s), Offset(18 * s, 18 * s), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(18 * s, 6 * s), Offset(6 * s, 18 * s), stroke.width, StrokeCap.Round)
            }
            CatalogGlyph.Plus -> {
                drawLine(tint, Offset(12 * s, 5 * s), Offset(12 * s, 19 * s), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(5 * s, 12 * s), Offset(19 * s, 12 * s), stroke.width, StrokeCap.Round)
            }
            CatalogGlyph.Swap -> {
                val path = Path().apply {
                    moveTo(5 * s, 9 * s)
                    lineTo(19 * s, 9 * s)
                    moveTo(15.5f * s, 5.5f * s)
                    lineTo(19 * s, 9 * s)
                    lineTo(15.5f * s, 12.5f * s)

                    moveTo(19 * s, 15 * s)
                    lineTo(5 * s, 15 * s)
                    moveTo(8.5f * s, 11.5f * s)
                    lineTo(5 * s, 15 * s)
                    lineTo(8.5f * s, 18.5f * s)
                }
                drawPath(path, tint, style = stroke)
            }
            CatalogGlyph.ChevronDown -> {
                val path = Path().apply {
                    moveTo(6 * s, 9 * s)
                    lineTo(12 * s, 15 * s)
                    lineTo(18 * s, 9 * s)
                }
                drawPath(path, tint, style = stroke)
            }
            CatalogGlyph.ChevronUp -> {
                val path = Path().apply {
                    moveTo(6 * s, 15 * s)
                    lineTo(12 * s, 9 * s)
                    lineTo(18 * s, 15 * s)
                }
                drawPath(path, tint, style = stroke)
            }
            CatalogGlyph.Edit -> {
                val path = Path().apply {
                    moveTo(4 * s, 20 * s)
                    lineTo(8.5f * s, 19 * s)
                    lineTo(19.5f * s, 8 * s)
                    lineTo(16 * s, 4.5f * s)
                    lineTo(5 * s, 15.5f * s)
                    close()
                }
                drawPath(path, tint, style = stroke)
                drawLine(tint, Offset(13.5f * s, 7 * s), Offset(17 * s, 10.5f * s), stroke.width, StrokeCap.Round)
            }
            CatalogGlyph.MoreVert -> {
                drawCircle(tint, radius = 1.6f * s, center = Offset(12 * s, 6 * s))
                drawCircle(tint, radius = 1.6f * s, center = Offset(12 * s, 12 * s))
                drawCircle(tint, radius = 1.6f * s, center = Offset(12 * s, 18 * s))
            }
            CatalogGlyph.Muscles -> {
                drawCircle(tint, radius = 8f * s, center = Offset(12 * s, 12 * s), style = stroke)
                drawCircle(tint, radius = 3.5f * s, center = Offset(12 * s, 12 * s), style = stroke)
                drawCircle(tint, radius = 1.2f * s, center = Offset(12 * s, 12 * s))
            }
            CatalogGlyph.Equipment -> {
                drawRoundRect(
                    tint,
                    topLeft = Offset(4 * s, 9 * s),
                    size = Size(16 * s, 10 * s),
                    cornerRadius = CornerRadius(2.5f * s),
                    style = stroke,
                )
                val handle = Path().apply {
                    moveTo(9 * s, 9 * s)
                    lineTo(9 * s, 6.5f * s)
                    cubicTo(9 * s, 5.5f * s, 10 * s, 5 * s, 11 * s, 5 * s)
                    lineTo(13 * s, 5 * s)
                    cubicTo(14 * s, 5 * s, 15 * s, 5.5f * s, 15 * s, 6.5f * s)
                    lineTo(15 * s, 9 * s)
                }
                drawPath(handle, tint, style = stroke)
            }
            CatalogGlyph.Difficulty -> {
                drawLine(tint, Offset(6 * s, 19 * s), Offset(6 * s, 14 * s), stroke.width * 1.2f, StrokeCap.Round)
                drawLine(tint, Offset(12 * s, 19 * s), Offset(12 * s, 10 * s), stroke.width * 1.2f, StrokeCap.Round)
                drawLine(tint, Offset(18 * s, 19 * s), Offset(18 * s, 6 * s), stroke.width * 1.2f, StrokeCap.Round)
            }
            CatalogGlyph.Lock -> {
                drawRoundRect(
                    tint,
                    topLeft = Offset(5 * s, 11 * s),
                    size = Size(14 * s, 10 * s),
                    cornerRadius = CornerRadius(2.5f * s),
                    style = stroke,
                )
                val shackle = Path().apply {
                    moveTo(8 * s, 11 * s)
                    lineTo(8 * s, 8 * s)
                    cubicTo(8 * s, 5.5f * s, 9.8f * s, 4 * s, 12 * s, 4 * s)
                    cubicTo(14.2f * s, 4 * s, 16 * s, 5.5f * s, 16 * s, 8 * s)
                    lineTo(16 * s, 11 * s)
                }
                drawPath(shackle, tint, style = stroke)
            }
        }
    }
}

@Composable
internal fun CatalogSearchInput(
    value: String,
    resetVersion: Long,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onClear: () -> Unit,
    inputTag: String,
    clearTag: String,
    clearContentDescription: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    clearButtonSize: Dp = 36.dp,
) {
    var field by remember(resetVersion) { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    Surface(
        modifier = modifier.height(48.dp),
        color = containerColor,
        shape = MaterialTheme.shapes.small,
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
                        text = placeholder,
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
                        .testTag(inputTag),
                )
            }
            if (field.text.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(clearButtonSize)
                        .clip(CircleShape)
                        .clickable(onClick = onClear)
                        .semantics { contentDescription = clearContentDescription }
                        .testTag(clearTag),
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
