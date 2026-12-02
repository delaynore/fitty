package com.delaynore.fitty.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val ReorderDurationMillis = 180
private const val AutoScrollIntervalMillis = 16L
private val AutoScrollEdge = 48.dp
private val AutoScrollStep = 12.dp

private class ActiveDrag(
    val id: Long,
    val initialHeight: Int,
    startTop: Float,
    index: Int,
) {
    var top by mutableFloatStateOf(startTop)
    var pointerY by mutableFloatStateOf(Float.NaN)
    var destination by mutableIntStateOf(index)
    var moving by mutableStateOf(true)
}

@Composable
internal fun <T> DragReorderColumn(
    items: List<T>,
    itemId: (T) -> Long,
    itemLabel: (T) -> String,
    scrollState: ScrollState,
    viewport: () -> LayoutCoordinates?,
    spacing: Dp,
    enabled: Boolean,
    onMove: (Long, Int) -> Unit,
    onDragStart: () -> Unit = {},
    modifier: Modifier = Modifier,
    itemContent: @Composable (
        item: T,
        index: Int,
        isDragging: Boolean,
        handle: @Composable (Modifier) -> Unit,
        itemModifier: Modifier,
    ) -> Unit,
) {
    val heights = remember { mutableStateMapOf<Long, Int>() }
    var drag by remember { mutableStateOf<ActiveDrag?>(null) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val spacingPx = with(density) { spacing.roundToPx() }
    val edgePx = with(density) { AutoScrollEdge.toPx() }
    val stepPx = with(density) { AutoScrollStep.toPx() }

    val ids = items.map(itemId)
    val baseTops = rowTops(ids, heights, spacingPx)
    val moving = drag?.takeIf { it.moving }
    val previewIds = if (moving == null) ids else ids.withMove(moving.id, moving.destination)
    val previewTops = rowTops(previewIds, heights, spacingPx)

    val currentViewport by rememberUpdatedState(viewport)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnDragStart by rememberUpdatedState(onDragStart)

    val startDrag by rememberUpdatedState<(Long) -> Unit> { id ->
        if (enabled && drag == null && ids.size > 1 && ids.all { it in heights }) {
            currentOnDragStart()
            val height = heights[id] ?: return@rememberUpdatedState
            drag = ActiveDrag(id, height, baseTops[id] ?: 0f, ids.indexOf(id))
        }
    }

    val moveDrag by rememberUpdatedState<(Long, Float) -> Unit> { id, delta ->
        drag?.takeIf { it.moving && it.id == id }?.let { current ->
            val currentHeight = heights[id] ?: current.initialHeight
            val listHeight = ids.sumOf { heights[it] ?: 0 } + spacingPx * (ids.size - 1)
            val maxTop = (listHeight - currentHeight).coerceAtLeast(0).toFloat()
            current.top = (current.top + delta).coerceIn(0f, maxTop)
            val source = ids.indexOf(id)
            if (source == -1) return@let
            var destination = source
            ids.forEachIndexed { index, neighbor ->
                val neighborHeight = heights[neighbor] ?: 0
                val midpoint = (baseTops[neighbor] ?: 0f) + neighborHeight / 2f
                if (index < source && current.top < midpoint) destination--
                if (index > source && current.top + currentHeight > midpoint) destination++
            }
            current.destination = destination.coerceIn(0, ids.lastIndex)
        }
    }

    val finishDrag by rememberUpdatedState<(Long, Boolean) -> Unit> { id, commit ->
        drag?.takeIf { it.moving && it.id == id }?.let { current ->
            val targetTop = if (commit) {
                rowTops(ids.withMove(id, current.destination), heights, spacingPx)[id] ?: 0f
            } else {
                baseTops[id] ?: 0f
            }
            val source = ids.indexOf(id)
            current.moving = false
            if (commit && source != -1 && current.destination != source) {
                currentOnMove(current.id, current.destination)
            }
            scope.launch {
                animate(current.top, targetTop, animationSpec = tween(ReorderDurationMillis)) { position, _ ->
                    current.top = position
                }
                drag = null
            }
        }
    }

    LaunchedEffect(moving, scrollState, edgePx, stepPx) {
        val current = moving ?: return@LaunchedEffect
        while (current.moving) {
            delay(AutoScrollIntervalMillis)
            val edgeSize = minOf(edgePx, scrollState.viewportSize / 2f)
            val y = current.pointerY
            if (edgeSize <= 0f || y.isNaN()) continue
            val direction = when {
                y < edgeSize && scrollState.canScrollBackward -> (y / edgeSize - 1f).coerceAtLeast(-1f)
                y > scrollState.viewportSize - edgeSize && scrollState.canScrollForward ->
                    (1f - (scrollState.viewportSize - y) / edgeSize).coerceAtMost(1f)
                else -> 0f
            }
            if (direction != 0f) {
                val scrolled = scrollState.scrollBy(stepPx * direction)
                moveDrag(current.id, scrolled)
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        items.forEachIndexed { index, item ->
            val id = itemId(item)
            key(id) {
                val label = itemLabel(item)
                val lifted = drag?.takeIf { it.id == id }
                val baseTop = baseTops[id] ?: 0f
                val animatedTop by animateFloatAsState(
                    targetValue = previewTops[id] ?: baseTop,
                    animationSpec = tween(ReorderDurationMillis),
                    label = "reorder-item-position",
                )
                var handleCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
                val canReorder = enabled && ids.size > 1
                val a11yActions = buildList {
                    if (canReorder && index > 0) {
                        add(
                            CustomAccessibilityAction("Переместить выше") {
                                currentOnMove(id, index - 1)
                                true
                            },
                        )
                    }
                    if (canReorder && index < ids.lastIndex) {
                        add(
                            CustomAccessibilityAction("Переместить ниже") {
                                currentOnMove(id, index + 1)
                                true
                            },
                        )
                    }
                }
                val itemModifier = Modifier
                    .onSizeChanged { if (it.height > 0) heights[id] = it.height }
                    .zIndex(if (lifted != null) 1f else 0f)
                    .graphicsLayer {
                        translationY = when {
                            lifted != null -> lifted.top - baseTop
                            drag != null -> animatedTop - baseTop
                            else -> 0f
                        }
                        if (lifted != null) {
                            scaleX = 1.015f
                            scaleY = 1.015f
                        }
                    }

                itemContent(
                    item,
                    index,
                    lifted != null,
                    { handleModifier ->
                        Box(
                            modifier = handleModifier
                                .onGloballyPositioned { handleCoordinates = it }
                                .semantics {
                                    contentDescription = "Переместить «$label»"
                                    customActions = a11yActions
                                }
                                .pointerInput(id, canReorder) {
                                    if (!canReorder) return@pointerInput
                                    detectVerticalDragGestures(
                                        onDragStart = { startDrag(id) },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            val handleLayout = handleCoordinates
                                            val viewportLayout = currentViewport()
                                            val current = drag
                                            if (
                                                current?.id == id &&
                                                handleLayout?.isAttached == true &&
                                                viewportLayout?.isAttached == true
                                            ) {
                                                current.pointerY = viewportLayout
                                                    .localPositionOf(handleLayout, change.position)
                                                    .y
                                            }
                                            moveDrag(id, dragAmount)
                                        },
                                        onDragEnd = { finishDrag(id, true) },
                                        onDragCancel = { finishDrag(id, false) },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "⠿",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    itemModifier,
                )
            }
        }
    }
}

private fun List<Long>.withMove(id: Long, destination: Int): List<Long> = toMutableList().apply {
    if (remove(id)) add(destination.coerceIn(0, size), id)
}

private fun rowTops(ids: List<Long>, heights: Map<Long, Int>, spacing: Int): Map<Long, Float> {
    var top = 0f
    return ids.associateWith { id ->
        val current = top
        top += (heights[id] ?: 0) + spacing
        current
    }
}
