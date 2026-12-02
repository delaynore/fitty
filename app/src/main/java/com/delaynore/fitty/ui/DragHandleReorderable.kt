package com.delaynore.fitty.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex

internal class DragReorderState {
    var draggingId by mutableStateOf<Long?>(null)
        private set
    var dragOffsetY by mutableFloatStateOf(0f)
        private set
    private val itemHeights = mutableStateMapOf<Long, Int>()
    private var draggingIndex by mutableIntStateOf(-1)

    fun updateHeight(id: Long, heightPx: Int) {
        if (heightPx > 0) itemHeights[id] = heightPx
    }

    fun onDragStart(id: Long, index: Int) {
        draggingId = id
        draggingIndex = index
        dragOffsetY = 0f
    }

    fun onDragBy(
        id: Long,
        deltaY: Float,
        orderedIds: List<Long>,
        onMove: (Long, Int) -> Unit,
    ) {
        if (draggingId != id) return
        dragOffsetY += deltaY
        val currentIndex = orderedIds.indexOf(id)
        if (currentIndex == -1) return
        draggingIndex = currentIndex

        if (dragOffsetY > 0f && currentIndex < orderedIds.lastIndex) {
            val nextId = orderedIds[currentIndex + 1]
            val threshold = (itemHeights[nextId] ?: 120) * 0.55f
            if (dragOffsetY >= threshold) {
                onMove(id, currentIndex + 1)
                dragOffsetY -= (itemHeights[nextId] ?: 120).toFloat()
                draggingIndex = currentIndex + 1
            }
        } else if (dragOffsetY < 0f && currentIndex > 0) {
            val prevId = orderedIds[currentIndex - 1]
            val threshold = (itemHeights[prevId] ?: 120) * 0.55f
            if (dragOffsetY <= -threshold) {
                onMove(id, currentIndex - 1)
                dragOffsetY += (itemHeights[prevId] ?: 120).toFloat()
                draggingIndex = currentIndex - 1
            }
        }
    }

    fun onDragEnd() {
        draggingId = null
        draggingIndex = -1
        dragOffsetY = 0f
    }
}

@Composable
internal fun rememberDragReorderState(): DragReorderState = remember { DragReorderState() }

internal fun Modifier.dragReorderItem(
    id: Long,
    reorderState: DragReorderState,
): Modifier {
    val isDragging = reorderState.draggingId == id
    return this
        .onSizeChanged { reorderState.updateHeight(id, it.height) }
        .zIndex(if (isDragging) 1f else 0f)
        .graphicsLayer {
            if (isDragging) {
                translationY = reorderState.dragOffsetY
                scaleX = 1.015f
                scaleY = 1.015f
            }
        }
}

@Composable
internal fun DragHandleZone(
    id: Long,
    index: Int,
    itemCount: Int,
    orderedIds: List<Long>,
    itemLabel: String,
    enabled: Boolean,
    reorderState: DragReorderState,
    onDragStart: () -> Unit = {},
    onMove: (Long, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentIndex by rememberUpdatedState(index)
    val currentIds by rememberUpdatedState(orderedIds)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnDragStart by rememberUpdatedState(onDragStart)

    val a11yActions = buildList {
        if (enabled && index > 0) {
            add(
                CustomAccessibilityAction("Переместить выше") {
                    currentOnMove(id, currentIndex - 1)
                    true
                },
            )
        }
        if (enabled && index < itemCount - 1) {
            add(
                CustomAccessibilityAction("Переместить ниже") {
                    currentOnMove(id, currentIndex + 1)
                    true
                },
            )
        }
    }

    Box(
        modifier = modifier
            .semantics {
                contentDescription = "Переместить «$itemLabel»"
                customActions = a11yActions
            }
            .pointerInput(id, enabled) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = {
                        currentOnDragStart()
                        reorderState.onDragStart(id, currentIndex)
                    },
                    onDragEnd = { reorderState.onDragEnd() },
                    onDragCancel = { reorderState.onDragEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        reorderState.onDragBy(id, dragAmount.y, currentIds, currentOnMove)
                    },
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
}
