package com.delaynore.fitty.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance

private val TabBarHeight = 64.dp
private val TabBarBottomMargin = 12.dp
internal val BottomBarContentPadding = TabBarHeight + TabBarBottomMargin

internal data class BottomTabItem(val label: String, val icon: FittyIcon)

@Composable
internal fun FittyBottomBar(
    items: List<BottomTabItem>,
    selectedIndex: Int,
    scrollState: ScrollableState,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val currentOnSelect by rememberUpdatedState(onSelect)
    val layoutDirection = LocalLayoutDirection.current
    Row(
        modifier = modifier
            .padding(start = 16.dp, end = 16.dp, bottom = TabBarBottomMargin)
            .fillMaxWidth()
            .height(TabBarHeight)
            .testTag("bottom-nav-bar")
            .clip(CircleShape)
            .background(colors.surfaceContainer.copy(alpha = 0.64f))
            .scrollable(state = scrollState, orientation = Orientation.Vertical, reverseDirection = true)
            .pointerInput(selectedIndex, items.size, layoutDirection) {
                var dragDistance = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragDistance = 0f },
                    onHorizontalDrag = { _, amount -> dragDistance += amount },
                    onDragEnd = {
                        if (kotlin.math.abs(dragDistance) >= 24.dp.toPx()) {
                            val wentLeft = dragDistance < 0
                            val forward = wentLeft == (layoutDirection == LayoutDirection.Ltr)
                            val nextIndex = selectedIndex + if (forward) 1 else -1
                            if (nextIndex in items.indices) currentOnSelect(nextIndex)
                        }
                    },
                )
            }
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, tab ->
            val active = index == selectedIndex
            val interactions = remember { MutableInteractionSource() }
            val pressed by interactions.collectIsPressedAsState()
            val focused by interactions.collectIsFocusedAsState()
            val hovered by interactions.collectIsHoveredAsState()
            val pulse = remember { Animatable(1f) }
            LaunchedEffect(interactions) {
                interactions.interactions.filterIsInstance<PressInteraction.Release>().collectLatest {
                    pulse.snapTo(0f)
                    pulse.animateTo(1f, tween(durationMillis = 380, easing = LinearEasing))
                }
            }
            val selection = updateTransition(active, label = "Tab selection")
            val weight by selection.animateFloat(label = "Tab width") { if (it) 2f else 1f }
            val containerColor by selection.animateColor(label = "Tab background") {
                if (it) colors.primary else colors.primary.copy(alpha = 0f)
            }
            val contentColor by selection.animateColor(label = "Tab content") {
                if (it) colors.onPrimary else colors.onSurfaceVariant
            }
            val horizontalPadding by selection.animateDp(label = "Tab padding") {
                if (it) 18.dp else 12.dp
            }
            Box(
                modifier = Modifier
                    .weight(weight)
                    .fillMaxHeight()
                    .selectable(
                        selected = active,
                        interactionSource = interactions,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(index) },
                    )
                    .semantics { contentDescription = tab.label },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .widthIn(min = 48.dp)
                        .graphicsLayer {
                            val progress = pulse.value
                            val stretch = sin(2f * PI.toFloat() * progress) * (1f - progress)
                            scaleX = 1f + 0.12f * stretch
                            scaleY = 1f - 0.16f * stretch
                        }
                        .clip(CircleShape)
                        .background(containerColor)
                        .drawBehind {
                            val highlight = if (active) colors.onPrimary else colors.primary
                            if (pressed || hovered || focused) {
                                drawRect(highlight.copy(alpha = if (pressed) 0.11f else 0.08f))
                            }
                            if (focused) {
                                val stroke = 2.dp.toPx()
                                drawRoundRect(
                                    color = highlight.copy(alpha = 0.8f),
                                    topLeft = Offset(stroke, stroke),
                                    size = Size(size.width - 2 * stroke, size.height - 2 * stroke),
                                    cornerRadius = CornerRadius(center.y - stroke),
                                    style = Stroke(stroke),
                                )
                            }
                            val progress = pulse.value
                            if (progress < 1f) {
                                val waveSize = Size(
                                    width = size.width * (0.24f + 0.8f * progress),
                                    height = size.height * (0.32f + 0.64f * progress),
                                )
                                drawRoundRect(
                                    color = highlight.copy(alpha = 0.38f * (1f - progress)),
                                    topLeft = Offset(
                                        center.x - waveSize.width / 2f,
                                        center.y - waveSize.height / 2f,
                                    ),
                                    size = waveSize,
                                    cornerRadius = CornerRadius(waveSize.minDimension / 2f),
                                    style = Stroke(1.5.dp.toPx()),
                                )
                            }
                        }
                        .padding(horizontal = horizontalPadding),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompositionLocalProvider(LocalContentColor provides contentColor) {
                        FittyGlyph(tab.icon)
                        selection.AnimatedVisibility(
                            visible = { it },
                            enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
                            exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut(),
                        ) {
                            Text(
                                text = tab.label,
                                modifier = Modifier.padding(start = 6.dp).clearAndSetSemantics {},
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
