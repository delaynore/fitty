package com.delaynore.fitty.navigation

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

internal class RootTabTransitionState(initialTab: RootTab) {
    var viewport by mutableFloatStateOf(0f)
        private set
    var pages by mutableStateOf(mapOf(initialTab to 0))
        private set
    var dragging by mutableStateOf(false)
        private set
    private var previousTarget = initialTab

    fun canDrag(tab: RootTab): Boolean =
        !dragging && pages.size == 1 && pages[tab]?.toFloat() == viewport

    fun startDrag() {
        dragging = true
    }

    fun dragTo(tab: RootTab, displacement: Float): RootTab? {
        val origin = pages.getValue(tab)
        val direction = if (displacement > 0) 1 else -1
        val neighbor = RootTab.entries.getOrNull(tab.ordinal + direction)
        if (neighbor == null) {
            viewport = origin.toFloat()
        } else {
            if (neighbor !in pages) pages = mapOf(tab to origin, neighbor to origin + direction)
            viewport = origin + displacement.coerceIn(-1f, 1f)
        }
        return neighbor
    }

    fun endDrag() {
        dragging = false
    }

    suspend fun settle(selectedTab: RootTab) {
        val firstVisible = floor(viewport).toInt()
        val lastVisible = ceil(viewport).toInt()
        val visible = pages.filterValues { it in firstVisible..lastVisible }
        // Keep the visible pages in place on interruption. A new page enters just
        // beyond them, so independently animated pages can never cross each other.
        val adjacentTarget = pages[selectedTab]?.takeIf { it in (firstVisible - 1)..(lastVisible + 1) }
        val target = adjacentTarget ?: if (selectedTab > previousTarget) {
            lastVisible + 1
        } else {
            firstVisible - 1
        }
        previousTarget = selectedTab
        pages = visible + (selectedTab to target)
        if (viewport != target.toFloat()) {
            animate(viewport, target.toFloat(), animationSpec = tween(durationMillis = 280)) { value, _ ->
                viewport = value
            }
        }
        pages = mapOf(selectedTab to target)
    }
}

@Composable
internal fun RootTabTransition(
    selectedTab: RootTab,
    state: RootTabTransitionState = remember { RootTabTransitionState(selectedTab) },
    content: @Composable (RootTab) -> Unit,
) {
    val dragging = state.dragging
    LaunchedEffect(state, selectedTab, dragging) {
        if (!dragging) state.settle(selectedTab)
    }

    val placedPages = state.pages
    Layout(
        modifier = Modifier.fillMaxSize().clipToBounds(),
        content = {
            placedPages.keys.forEach { tab ->
                key(tab) {
                    Box(Modifier.fillMaxSize().clipToBounds()) { content(tab) }
                }
            }
        },
    ) { measurables, constraints ->
        val screens = measurables.zip(placedPages.values) { measurable, position ->
            measurable.measure(constraints) to position
        }
        val width = constraints.maxWidth
        layout(width, constraints.maxHeight) {
            val viewportOffset = (state.viewport * width).roundToInt()
            screens.forEach { (screen, position) ->
                screen.placeRelative(position * width - viewportOffset, 0)
            }
        }
    }
}
