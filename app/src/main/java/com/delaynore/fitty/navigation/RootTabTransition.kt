package com.delaynore.fitty.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
internal fun RootTabTransition(
    selectedTab: RootTab,
    content: @Composable (RootTab) -> Unit,
) {
    val viewport = remember { Animatable(0f) }
    var pages by remember { mutableStateOf(mapOf(selectedTab to 0)) }
    var previousTarget by remember { mutableStateOf(selectedTab) }

    LaunchedEffect(selectedTab) {
        val firstVisible = floor(viewport.value).toInt()
        val lastVisible = ceil(viewport.value).toInt()
        val visible = pages.filterValues { it in firstVisible..lastVisible }
        // Keep the visible pages in place on interruption. A new page enters just
        // beyond them, so independently animated pages can never cross each other.
        val target = visible[selectedTab] ?: if (selectedTab > previousTarget) {
            lastVisible + 1
        } else {
            firstVisible - 1
        }
        previousTarget = selectedTab
        pages = visible + (selectedTab to target)
        if (viewport.value != target.toFloat()) {
            viewport.animateTo(target.toFloat(), tween(durationMillis = 280))
        }
        pages = mapOf(selectedTab to target)
    }

    val placedPages = pages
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
            val viewportOffset = (viewport.value * width).roundToInt()
            screens.forEach { (screen, position) ->
                screen.placeRelative(position * width - viewportOffset, 0)
            }
        }
    }
}
