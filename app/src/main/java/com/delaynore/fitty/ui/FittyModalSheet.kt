package com.delaynore.fitty.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.ui.theme.FittyTheme

internal const val FITTY_SHEET_DISMISS_FRACTION: Float = 0.25f

private val ConsumeVerticalPostScrollConnection = object : NestedScrollConnection {
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = Offset(0f, available.y)

    override suspend fun onPostFling(
        consumed: Velocity,
        available: Velocity,
    ): Velocity = Velocity(0f, available.y)
}

/**
 * Prevents vertical overscroll inside a scrollable modal sheet body from bubbling up
 * to ModalBottomSheet's dismiss drag gesture. Dragging the sheet handle/header still dismisses it.
 */
internal fun Modifier.consumeSheetVerticalNestedScroll(): Modifier =
    nestedScroll(ConsumeVerticalPostScrollConnection)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FittyModalSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    dismissible: Boolean = true,
    sheetGesturesEnabled: Boolean = true,
    dismissThresholdFraction: Float = FITTY_SHEET_DISMISS_FRACTION,
    content: @Composable ColumnScope.() -> Unit,
) {
    val currentDismissible by rememberUpdatedState(dismissible)
    val currentFraction by rememberUpdatedState(dismissThresholdFraction)
    val density = LocalDensity.current
    val minDismissPx = with(density) { 56.dp.toPx() }
    var sheetHeightPx by remember { mutableIntStateOf(0) }
    val sheetState = remember {
        SheetState(
            positionalThreshold = {
                val measured = sheetHeightPx * currentFraction
                if (measured > 0f) measured else minDismissPx
            },
            velocityThreshold = { Float.MAX_VALUE },
            initialValue = SheetValue.Hidden,
            confirmValueChange = { target -> target != SheetValue.Hidden || currentDismissible },
            enabledValues = setOf(SheetValue.Expanded, SheetValue.Hidden),
        )
    }
    ModalBottomSheet(
        onDismissRequest = { if (currentDismissible) onDismissRequest() },
        modifier = modifier.statusBarsPadding(),
        sheetState = sheetState,
        sheetGesturesEnabled = dismissible && sheetGesturesEnabled,
        shape = MaterialTheme.shapes.extraLarge.copy(
            bottomStart = CornerSize(0.dp),
            bottomEnd = CornerSize(0.dp),
        ),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { FittySheetHandle() },
        contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom) },
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = dismissible),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { sheetHeightPx = it.height },
            content = content,
        )
    }
}

@Composable
internal fun FittySheetHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 4.dp)
                .clip(CircleShape)
                .background(FittyTheme.colors.outlineStrong),
        )
    }
}

@Composable
internal fun FittySheetContent(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FullWrapText(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

@Composable
internal fun FittyConfirmationSheet(
    title: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    busy: Boolean = false,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    FittyModalSheet(
        onDismissRequest = onDismiss,
        dismissible = !busy,
    ) {
        FittySheetContent(title = title) {
            content()
            val confirmColors = if (destructive) {
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                )
            } else {
                ButtonDefaults.buttonColors()
            }
            val confirmBorder = if (destructive) BorderStroke(1.dp, FittyTheme.colors.errorBorder) else null
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onConfirm,
                    enabled = confirmEnabled && !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = confirmColors,
                    border = confirmBorder,
                ) {
                    Text(confirmLabel)
                }
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(dismissLabel)
                }
            }
        }
    }
}
