package com.delaynore.fitty.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal data class SwipeAction(
    val label: String,
    val contentDescription: String,
    val onClick: () -> Unit,
)

@Composable
internal fun SwipeToRevealDelete(
    description: String,
    modifier: Modifier = Modifier,
    endAction: SwipeAction? = null,
    onDelete: () -> Unit,
    content: @Composable () -> Unit,
) {
    val revealWidth = 64.dp
    val endRevealWidth = 64.dp
    val density = LocalDensity.current
    val revealPx = with(density) { revealWidth.toPx() }
    val endRevealPx = with(density) { endRevealWidth.toPx() }
    val hasEndAction = endAction != null
    var offsetPx by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(hasEndAction) {
        if (!hasEndAction && offsetPx < 0f) offsetPx = 0f
    }
    Box(modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)) {
        if (offsetPx > 0f) {
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterStart) {
                DeleteIconButton(
                    description = description,
                    onClick = {
                        offsetPx = 0f
                        onDelete()
                    },
                    modifier = Modifier.width(revealWidth),
                )
            }
        }
        if (endAction != null && offsetPx < 0f) {
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
                UndoIconButton(
                    description = endAction.contentDescription,
                    onClick = {
                        offsetPx = 0f
                        endAction.onClick()
                    },
                    modifier = Modifier.width(endRevealWidth),
                )
            }
        }
        Box(
            Modifier.fillMaxWidth()
                .offset { IntOffset(offsetPx.roundToInt(), 0) }
                .semantics {
                    customActions = buildList {
                        add(
                            CustomAccessibilityAction(description) {
                                offsetPx = 0f
                                onDelete()
                                true
                            },
                        )
                        if (endAction != null) {
                            add(
                                CustomAccessibilityAction(endAction.contentDescription) {
                                    offsetPx = 0f
                                    endAction.onClick()
                                    true
                                },
                            )
                        }
                    }
                }
                .pointerInput(revealPx, endRevealPx, hasEndAction) {
                    val minOffset = if (hasEndAction) -endRevealPx else 0f
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            offsetPx = when {
                                offsetPx >= revealPx / 2f -> revealPx
                                hasEndAction && offsetPx <= -endRevealPx / 2f -> -endRevealPx
                                else -> 0f
                            }
                        },
                        onDragCancel = { offsetPx = 0f },
                    ) { change, delta ->
                        change.consume()
                        offsetPx = (offsetPx + delta).coerceIn(minOffset, revealPx)
                    }
                },
        ) { content() }
    }
}

@Composable
internal fun DeleteIconButton(description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.error
    IconButton(onClick = onClick, modifier = modifier.semantics { contentDescription = description }) {
        Canvas(Modifier.size(20.dp)) {
            val unit = size.width / 20f
            val stroke = 1.6f * unit
            drawLine(color, Offset(3f * unit, 5f * unit), Offset(17f * unit, 5f * unit), stroke)
            drawLine(color, Offset(7f * unit, 2f * unit), Offset(13f * unit, 2f * unit), stroke)
            drawRect(
                color,
                topLeft = Offset(5f * unit, 5f * unit),
                size = Size(10f * unit, 13f * unit),
                style = Stroke(stroke),
            )
        }
    }
}

@Composable
private fun UndoIconButton(description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    IconButton(onClick = onClick, modifier = modifier.semantics { contentDescription = description }) {
        Canvas(Modifier.size(20.dp)) {
            val u = size.width / 20f
            val stroke = Stroke(width = 1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val arrowHead = Path().apply {
                moveTo(7.5f * u, 4.5f * u)
                lineTo(3.5f * u, 8.5f * u)
                lineTo(7.5f * u, 12.5f * u)
            }
            drawPath(arrowHead, color, style = stroke)
            val arc = Path().apply {
                moveTo(4f * u, 8.5f * u)
                lineTo(12f * u, 8.5f * u)
                cubicTo(15.5f * u, 8.5f * u, 16.5f * u, 11f * u, 16.5f * u, 13f * u)
                cubicTo(16.5f * u, 15.2f * u, 14.8f * u, 16.5f * u, 12f * u, 16.5f * u)
                lineTo(8f * u, 16.5f * u)
            }
            drawPath(arc, color, style = stroke)
        }
    }
}
