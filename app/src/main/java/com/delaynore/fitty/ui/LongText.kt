package com.delaynore.fitty.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow

/** Level 1: compact chips, snackbars, and timer banners (single line with ellipsis). */
@Composable
internal fun CompactText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) {
    Text(
        text = text,
        modifier = modifier,
        style = style,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Level 2: list card titles and exercise rows (up to 2 lines with ellipsis). */
@Composable
internal fun ListTitleText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    minLines: Int = 1,
) {
    Text(
        text = text,
        modifier = modifier,
        style = style,
        color = color,
        minLines = minLines,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Level 3: detail screens and modal sheets (full wrapping without truncation). */
@Composable
internal fun FullWrapText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) {
    Text(
        text = text,
        modifier = modifier,
        style = style,
        color = color,
        maxLines = Int.MAX_VALUE,
    )
}
