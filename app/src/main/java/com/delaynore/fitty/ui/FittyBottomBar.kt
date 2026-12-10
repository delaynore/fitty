package com.delaynore.fitty.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.launch

private val TabBarHeight = 64.dp
private val TabBarBottomMargin = 12.dp
private val PillHeight = 48.dp
private val PillMaxWidth = 132.dp
private val PillEdgeInset = 10.dp
private val IconSize = 22.dp
private val LabelGap = 2.dp
private val TabMotionEasing = CubicBezierEasing(0.22f, 0.62f, 0.31f, 1f)
private val TabPositionMotion = tween<Dp>(340, easing = TabMotionEasing)
internal val BottomBarContentPadding = TabBarHeight + TabBarBottomMargin

internal data class BottomTabItem(val label: String, val icon: BottomTabIcon)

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
    val scope = rememberCoroutineScope()
    val retap = remember { Animatable(0f) }
    val labelStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
    val labelHeight = with(LocalDensity.current) { labelStyle.lineHeight.toDp() }

    BoxWithConstraints(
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
                        if (abs(dragDistance) >= 24.dp.toPx()) {
                            val wentLeft = dragDistance < 0
                            val forward = wentLeft == (layoutDirection == LayoutDirection.Ltr)
                            val nextIndex = selectedIndex + if (forward) 1 else -1
                            if (nextIndex in items.indices) currentOnSelect(nextIndex)
                        }
                    },
                )
            }
            .selectableGroup(),
    ) {
        val barWidth = maxWidth
        val tabWidth = barWidth / (items.size + 1)
        val pillWidth = minOf(PillMaxWidth, (tabWidth * 2 - PillEdgeInset * 2).coerceAtLeast(0.dp))
        val activePillInset = when (selectedIndex) {
            0 -> PillEdgeInset
            items.lastIndex -> tabWidth * 2 - pillWidth - PillEdgeInset
            else -> (tabWidth * 2 - pillWidth) / 2
        }
        val pillStart = tabWidth * selectedIndex + activePillInset
        val pillTop = (TabBarHeight - PillHeight) / 2
        val target = Rect(
            left = pillStart.value,
            top = pillTop.value,
            right = (pillStart + pillWidth).value,
            bottom = (pillTop + PillHeight).value,
        )
        val indicator = remember(barWidth) { Animatable(target, Rect.VectorConverter) }
        LaunchedEffect(indicator, target) {
            val start = indicator.value
            if (start == target) return@LaunchedEffect
            retap.snapTo(0f)
            val travel = target.center.x - start.center.x
            val stretchedWidth = target.width + minOf(abs(travel) * 0.2f, 33f)
            val stretchedLeft = (start.center.x + travel * 0.7f - stretchedWidth / 2)
                .coerceIn(0f, (barWidth.value - stretchedWidth).coerceAtLeast(0f))
            val squeeze = target.height * 0.07f
            val stretched = Rect(
                left = stretchedLeft,
                top = target.top + squeeze,
                right = stretchedLeft + stretchedWidth,
                bottom = target.bottom - squeeze,
            )
            indicator.animateTo(
                targetValue = target,
                animationSpec = keyframes {
                    durationMillis = 510
                    start at 0 using TabMotionEasing
                    stretched at 180 using TabMotionEasing
                },
            )
        }
        Canvas(Modifier.matchParentSize()) {
            val rect = indicator.value
            val width = rect.width.dp.toPx()
            val height = rect.height.dp.toPx()
            val left = if (layoutDirection == LayoutDirection.Ltr) {
                rect.left.dp.toPx()
            } else {
                size.width - rect.right.dp.toPx()
            }
            val top = rect.top.dp.toPx()
            val press = retap.value
            scale(
                scaleX = 1f + 0.09f * press,
                scaleY = 1f - 0.08f * press,
                pivot = Offset(left + width / 2f, top + height / 2f),
            ) {
                drawRoundRect(
                    color = colors.primary,
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    cornerRadius = CornerRadius(height / 2f),
                )
            }
        }

        val tabBoundaries = (1 until items.size).map { index ->
            animateDpAsState(
                targetValue = tabWidth * (index + if (selectedIndex < index) 1 else 0),
                animationSpec = TabPositionMotion,
                label = "Tab touch boundary",
            )
        }
        Layout(modifier = Modifier.fillMaxSize(), content = {
            items.forEachIndexed { index, tab ->
                val active = index == selectedIndex
                val interactions = remember { MutableInteractionSource() }
                val pressed = interactions.collectIsPressedAsState()
                val focused = interactions.collectIsFocusedAsState()
                val hovered = interactions.collectIsHoveredAsState()
                val highlight = if (active) colors.onPrimary else colors.primary
                val feedbackWidth = if (active) pillWidth else minOf(48.dp, tabWidth)
                Box(
                    Modifier
                        .fillMaxHeight()
                        .drawBehind {
                            if (!pressed.value && !focused.value && !hovered.value) return@drawBehind
                            val width = feedbackWidth.toPx()
                            val height = PillHeight.toPx()
                            val start = if (active) activePillInset.toPx() else (size.width - width) / 2f
                            val left = if (layoutDirection == LayoutDirection.Ltr) start else size.width - start - width
                            val top = (size.height - height) / 2f
                            drawRoundRect(
                                color = highlight.copy(alpha = if (pressed.value) 0.11f else 0.08f),
                                topLeft = Offset(left, top),
                                size = Size(width, height),
                                cornerRadius = CornerRadius(height / 2f),
                            )
                            if (focused.value) {
                                val inset = 2.dp.toPx()
                                drawRoundRect(
                                    color = highlight,
                                    topLeft = Offset(left + inset, top + inset),
                                    size = Size((width - 2 * inset).coerceAtLeast(0f), height - 2 * inset),
                                    cornerRadius = CornerRadius(height / 2f - inset),
                                    style = Stroke(inset),
                                )
                            }
                        }
                        .selectable(
                            selected = active,
                            interactionSource = interactions,
                            indication = null,
                            role = Role.Tab,
                            onClick = {
                                if (active) {
                                    scope.launch {
                                        retap.animateTo(
                                            0f,
                                            keyframes {
                                                durationMillis = 380
                                                0f at 0 using TabMotionEasing
                                                1f at 210 using TabMotionEasing
                                            },
                                        )
                                    }
                                }
                                currentOnSelect(index)
                            },
                        )
                        .semantics { contentDescription = tab.label },
                )
            }
        }) { measurables, constraints ->
            var start = 0
            val tabs = measurables.mapIndexed { index, measurable ->
                val end = tabBoundaries.getOrNull(index)?.value?.roundToPx()
                    ?.coerceIn(start, constraints.maxWidth) ?: constraints.maxWidth
                val width = end - start
                val tab = measurable.measure(constraints.copy(minWidth = width, maxWidth = width)) to start
                start = end
                tab
            }
            layout(constraints.maxWidth, constraints.maxHeight) {
                tabs.forEach { (tab, left) -> tab.placeRelative(left, 0) }
            }
        }

        items.forEachIndexed { index, tab ->
            val active = index == selectedIndex
            val cellStart = tabWidth * (index + if (index > selectedIndex) 1 else 0)
            val tabCenter = if (active) pillStart + pillWidth / 2 else cellStart + tabWidth / 2
            val contentHeight = if (active) IconSize + LabelGap + labelHeight else IconSize
            val left = animateDpAsState(
                targetValue = tabCenter - pillWidth / 2,
                animationSpec = TabPositionMotion,
                label = "Tab horizontal position",
            )
            val top = animateDpAsState(
                targetValue = ((TabBarHeight - contentHeight) / 2).coerceAtLeast(0.dp),
                animationSpec = TabPositionMotion,
                label = "Tab vertical position",
            )
            val color = animateColorAsState(
                targetValue = if (active) colors.onPrimary else colors.onSurfaceVariant,
                animationSpec = tween(190, delayMillis = if (active) 105 else 0),
                label = "Tab content color",
            )
            Column(
                modifier = Modifier
                    .offset { IntOffset(left.value.roundToPx(), top.value.roundToPx()) }
                    .width(pillWidth)
                    .clearAndSetSemantics {},
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(LabelGap),
            ) {
                FittyBottomTabGlyph(tab.icon, active, color, Modifier.size(IconSize))
                if (active) {
                    Text(
                        text = tab.label,
                        modifier = Modifier.padding(horizontal = 10.dp),
                        color = color.value,
                        style = labelStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
