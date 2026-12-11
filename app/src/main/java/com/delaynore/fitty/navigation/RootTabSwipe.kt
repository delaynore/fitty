package com.delaynore.fitty.navigation

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs

internal fun Modifier.rootTabSwipe(
    tab: RootTab,
    transition: RootTabTransitionState,
    systemGestures: WindowInsets,
    contentPadding: PaddingValues,
    layoutDirection: LayoutDirection,
    onSelect: (RootTab) -> Unit,
): Modifier = pointerInput(tab, transition, systemGestures, contentPadding, layoutDirection) {
    val direction = if (layoutDirection == LayoutDirection.Ltr) -1 else 1
    val minimumSwipe = 24.dp.toPx()
    val horizontalPadding = contentPadding.calculateLeftPadding(layoutDirection).roundToPx() +
        contentPadding.calculateRightPadding(layoutDirection).roundToPx()

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val leftEdge = systemGestures.getLeft(this@pointerInput, layoutDirection)
        val rightEdge = size.width - systemGestures.getRight(this@pointerInput, layoutDirection)
        val pageWidth = size.width - horizontalPadding
        if (down.position.x < leftEdge || down.position.x >= rightEdge || pageWidth <= 0) {
            return@awaitEachGesture
        }

        var distance = 0f
        var declined = false
        // Descendant scrollables see the Main pass first, including the bottom bar's
        // vertical scroll and the training-day row's horizontal scroll.
        val start = awaitTouchSlopOrCancellation(down.id) { change, overSlop ->
            declined = declined || abs(overSlop.y) > abs(overSlop.x) || !transition.canDrag(tab)
            if (!declined) {
                change.consume()
                distance = overSlop.x * direction
            }
        } ?: return@awaitEachGesture

        transition.startDrag()
        try {
            var neighbor = transition.dragTo(tab, distance / pageWidth)
            val released = horizontalDrag(start.id) { change ->
                distance += change.positionChange().x * direction
                change.consume()
                neighbor = transition.dragTo(tab, distance / pageWidth)
            }
            if (released && abs(distance) >= minimumSwipe) neighbor?.let(onSelect)
        } finally {
            transition.endDrag()
        }
    }
}
