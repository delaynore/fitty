package com.delaynore.fitty.navigation

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs

internal fun RootTab.swipeNeighbor(displacement: Float): RootTab? =
    RootTab.entries.getOrNull(ordinal + if (displacement > 0) 1 else -1)

@Composable
internal fun Modifier.rootTabSwipe(
    tab: RootTab,
    transition: RootTabTransitionState,
    systemGestures: WindowInsets,
    contentPadding: PaddingValues,
    layoutDirection: LayoutDirection,
    onSelect: (RootTab) -> Unit,
): Modifier {
    val currentOnSelect by rememberUpdatedState(onSelect)
    return pointerInput(tab, transition, systemGestures, contentPadding, layoutDirection) {
        val direction = if (layoutDirection == LayoutDirection.Ltr) -1 else 1
        val minimumSwipe = 24.dp.toPx()

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val leftEdge = systemGestures.getLeft(this@pointerInput, layoutDirection)
            val rightEdge = size.width - systemGestures.getRight(this@pointerInput, layoutDirection)
            val horizontalPadding = contentPadding.calculateLeftPadding(layoutDirection).roundToPx() +
                contentPadding.calculateRightPadding(layoutDirection).roundToPx()
            val pageWidth = size.width - horizontalPadding
            if (down.position.x < leftEdge || down.position.x >= rightEdge || pageWidth <= 0) {
                return@awaitEachGesture
            }

            var initialDelta = 0f
            var vertical = false
            // Match the training-day row's horizontal slop so it can claim a diagonal
            // gesture first in the Main pass. Vertical scrolling also runs before us.
            val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
                val travel = change.position - down.position
                vertical = vertical || abs(travel.y) > abs(travel.x)
                if (!vertical) {
                    change.consume()
                    initialDelta = overSlop
                }
            } ?: return@awaitEachGesture

            var distance = 0f
            var dragOrigin: Float? = null
            fun move(delta: Float) {
                // A tap transition can finish while the pointer is down. Start moving
                // the settled page from that point and keep the full distance for release.
                if (dragOrigin == null && transition.tryStartDrag(tab)) dragOrigin = distance
                distance += delta * direction
                dragOrigin?.let { transition.dragTo(tab, (distance - it) / pageWidth) }
            }

            try {
                move(initialDelta)
                val released = horizontalDrag(start.id) { change ->
                    move(change.positionChange().x)
                    change.consume()
                }
                if (released && abs(distance) >= minimumSwipe) {
                    tab.swipeNeighbor(distance)?.let(currentOnSelect)
                }
            } finally {
                if (dragOrigin != null) transition.endDrag()
            }
        }
    }
}
