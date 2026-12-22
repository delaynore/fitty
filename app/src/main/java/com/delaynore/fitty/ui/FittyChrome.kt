package com.delaynore.fitty.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.ui.theme.FittyTheme

internal fun screenContentPadding(bottomContentPadding: Dp = 0.dp): PaddingValues =
    PaddingValues(start = 20.dp, top = 14.dp, end = 20.dp, bottom = 14.dp + bottomContentPadding)

@Composable
internal fun ScreenColumn(
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    bottomContentPadding: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxSize().verticalScroll(scrollState)
            .padding(screenContentPadding(bottomContentPadding)),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

@Composable
internal fun PageHeader(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
    subtitle: String? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Назад" }) {
                FittyGlyph(FittyIcon.Back)
            }
        }
        val titleModifier = if (actions == null && subtitle == null) Modifier else Modifier.weight(1f)
        if (subtitle == null) {
            Text(title, modifier = titleModifier, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        } else {
            Column(modifier = titleModifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                CompactText(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        actions?.invoke()
    }
}

internal enum class FittyIcon {
    Home,
    History,
    Analytics,
    Settings,
    Back,
    ArrowForward,
    Check,
    Stopwatch,
    Stop,
    ChevronRight,
    ChevronDown,
    Readiness,
    LoadPrompt,
    Catalog,
    Scale,
    Bell,
    Vibrate,
    BellOff,
    Hourglass,
    Plan,
    Flag,
    Info,
    Lock,
    Skip,
    Play,
    Feather,
    TrendUp,
    TrendDown,
    Close,
    Edit,
    Trash,
    Plus,
    Minus,
    Reset,
    Expand,
    Collapse,
    Trophy,
}

@Composable
internal fun FittyGlyph(
    icon: FittyIcon,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    val color = LocalContentColor.current
    Canvas(modifier.size(size)) {
        val scale = this.size.width / 24
        val stroke = Stroke(1.8f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path()
        when (icon) {
            FittyIcon.Home -> {
                path.moveTo(3 * scale, 11 * scale)
                path.lineTo(12 * scale, 3 * scale)
                path.lineTo(21 * scale, 11 * scale)
                path.lineTo(21 * scale, 20 * scale)
                path.quadraticTo(21 * scale, 21 * scale, 20 * scale, 21 * scale)
                path.lineTo(15 * scale, 21 * scale)
                path.lineTo(15 * scale, 15 * scale)
                path.lineTo(9 * scale, 15 * scale)
                path.lineTo(9 * scale, 21 * scale)
                path.lineTo(4 * scale, 21 * scale)
                path.quadraticTo(3 * scale, 21 * scale, 3 * scale, 20 * scale)
                path.close()
            }
            FittyIcon.History -> {
                drawCircle(color, radius = 9 * scale, center = Offset(12 * scale, 12 * scale), style = stroke)
                path.moveTo(12 * scale, 7 * scale)
                path.lineTo(12 * scale, 12 * scale)
                path.lineTo(15 * scale, 14 * scale)
            }
            FittyIcon.Analytics -> {
                path.moveTo(5 * scale, 20 * scale)
                path.lineTo(5 * scale, 13 * scale)
                path.moveTo(12 * scale, 20 * scale)
                path.lineTo(12 * scale, 5 * scale)
                path.moveTo(19 * scale, 20 * scale)
                path.lineTo(19 * scale, 10 * scale)
            }
            FittyIcon.Settings -> {
                path.moveTo(4 * scale, 7 * scale)
                path.lineTo(14 * scale, 7 * scale)
                path.moveTo(18 * scale, 7 * scale)
                path.lineTo(20 * scale, 7 * scale)
                path.moveTo(4 * scale, 17 * scale)
                path.lineTo(6 * scale, 17 * scale)
                path.moveTo(10 * scale, 17 * scale)
                path.lineTo(20 * scale, 17 * scale)
                drawCircle(color, radius = 2 * scale, center = Offset(16 * scale, 7 * scale), style = stroke)
                drawCircle(color, radius = 2 * scale, center = Offset(8 * scale, 17 * scale), style = stroke)
            }
            FittyIcon.Back -> {
                path.moveTo(13 * scale, 5 * scale)
                path.lineTo(6 * scale, 12 * scale)
                path.lineTo(13 * scale, 19 * scale)
                path.moveTo(6 * scale, 12 * scale)
                path.lineTo(21 * scale, 12 * scale)
            }
            FittyIcon.ArrowForward -> {
                path.moveTo(11 * scale, 5 * scale)
                path.lineTo(18 * scale, 12 * scale)
                path.lineTo(11 * scale, 19 * scale)
                path.moveTo(3 * scale, 12 * scale)
                path.lineTo(18 * scale, 12 * scale)
            }
            FittyIcon.Check -> {
                path.moveTo(5 * scale, 12 * scale)
                path.lineTo(10 * scale, 17 * scale)
                path.lineTo(19 * scale, 7 * scale)
            }
            FittyIcon.Stopwatch -> {
                drawCircle(color, radius = 7.5f * scale, center = Offset(12 * scale, 13.5f * scale), style = stroke)
                path.moveTo(10 * scale, 3 * scale)
                path.lineTo(14 * scale, 3 * scale)
                path.moveTo(12 * scale, 3 * scale)
                path.lineTo(12 * scale, 6 * scale)
                path.moveTo(12 * scale, 10 * scale)
                path.lineTo(12 * scale, 14 * scale)
                path.lineTo(15 * scale, 14 * scale)
            }
            FittyIcon.Stop -> drawRect(color, topLeft = Offset(7 * scale, 7 * scale), size = Size(10 * scale, 10 * scale))
            FittyIcon.Hourglass -> {
                path.moveTo(6.5f * scale, 3.5f * scale)
                path.lineTo(17.5f * scale, 3.5f * scale)
                path.moveTo(6.5f * scale, 20.5f * scale)
                path.lineTo(17.5f * scale, 20.5f * scale)
                path.moveTo(8 * scale, 3.5f * scale)
                path.lineTo(8 * scale, 7.2f * scale)
                path.lineTo(12 * scale, 12 * scale)
                path.lineTo(16 * scale, 7.2f * scale)
                path.lineTo(16 * scale, 3.5f * scale)
                path.moveTo(8 * scale, 20.5f * scale)
                path.lineTo(8 * scale, 16.8f * scale)
                path.lineTo(12 * scale, 12 * scale)
                path.lineTo(16 * scale, 16.8f * scale)
                path.lineTo(16 * scale, 20.5f * scale)
            }
            FittyIcon.Plan -> {
                drawCircle(color, radius = 1.4f * scale, center = Offset(5 * scale, 7 * scale))
                drawCircle(color, radius = 1.4f * scale, center = Offset(5 * scale, 12 * scale))
                drawCircle(color, radius = 1.4f * scale, center = Offset(5 * scale, 17 * scale))
                drawLine(color, Offset(9 * scale, 7 * scale), Offset(20 * scale, 7 * scale), stroke.width, StrokeCap.Round)
                drawLine(color, Offset(9 * scale, 12 * scale), Offset(20 * scale, 12 * scale), stroke.width, StrokeCap.Round)
                drawLine(color, Offset(9 * scale, 17 * scale), Offset(17 * scale, 17 * scale), stroke.width, StrokeCap.Round)
            }
            FittyIcon.Flag -> {
                path.moveTo(5 * scale, 21 * scale)
                path.lineTo(5 * scale, 4 * scale)
                path.lineTo(17 * scale, 4 * scale)
                path.lineTo(14.5f * scale, 8.5f * scale)
                path.lineTo(17 * scale, 13 * scale)
                path.lineTo(5 * scale, 13 * scale)
            }
            FittyIcon.Info -> {
                drawCircle(color, radius = 9 * scale, center = Offset(12 * scale, 12 * scale), style = stroke)
                drawCircle(color, radius = 1.2f * scale, center = Offset(12 * scale, 8 * scale))
                drawLine(color, Offset(12 * scale, 11.5f * scale), Offset(12 * scale, 16.5f * scale), stroke.width, StrokeCap.Round)
            }
            FittyIcon.ChevronRight -> {
                path.moveTo(9 * scale, 6 * scale)
                path.lineTo(15 * scale, 12 * scale)
                path.lineTo(9 * scale, 18 * scale)
            }
            FittyIcon.ChevronDown -> {
                path.moveTo(6 * scale, 9 * scale)
                path.lineTo(12 * scale, 15 * scale)
                path.lineTo(18 * scale, 9 * scale)
            }
            FittyIcon.Readiness -> {
                path.moveTo(3 * scale, 12 * scale)
                path.lineTo(7 * scale, 12 * scale)
                path.lineTo(10 * scale, 6 * scale)
                path.lineTo(14 * scale, 18 * scale)
                path.lineTo(17 * scale, 12 * scale)
                path.lineTo(21 * scale, 12 * scale)
            }
            FittyIcon.LoadPrompt -> {
                path.moveTo(4 * scale, 16 * scale)
                path.lineTo(10 * scale, 10 * scale)
                path.lineTo(14 * scale, 14 * scale)
                path.lineTo(20 * scale, 7 * scale)
                path.moveTo(15 * scale, 7 * scale)
                path.lineTo(20 * scale, 7 * scale)
                path.lineTo(20 * scale, 12 * scale)
            }
            FittyIcon.Catalog -> {
                path.moveTo(4 * scale, 6 * scale)
                path.lineTo(11 * scale, 6 * scale)
                path.lineTo(12 * scale, 8 * scale)
                path.lineTo(12 * scale, 19 * scale)
                path.lineTo(4 * scale, 19 * scale)
                path.close()
                path.moveTo(20 * scale, 6 * scale)
                path.lineTo(13 * scale, 6 * scale)
                path.lineTo(12 * scale, 8 * scale)
                path.lineTo(12 * scale, 19 * scale)
                path.lineTo(20 * scale, 19 * scale)
                path.close()
            }
            FittyIcon.Scale -> {
                path.moveTo(12 * scale, 4 * scale)
                path.lineTo(12 * scale, 20 * scale)
                path.moveTo(7 * scale, 20 * scale)
                path.lineTo(17 * scale, 20 * scale)
                path.moveTo(4 * scale, 8 * scale)
                path.lineTo(20 * scale, 8 * scale)
                path.moveTo(6 * scale, 8 * scale)
                path.lineTo(3.5f * scale, 14 * scale)
                path.lineTo(8.5f * scale, 14 * scale)
                path.close()
                path.moveTo(18 * scale, 8 * scale)
                path.lineTo(15.5f * scale, 14 * scale)
                path.lineTo(20.5f * scale, 14 * scale)
                path.close()
            }
            FittyIcon.Bell,
            FittyIcon.BellOff,
            -> {
                path.moveTo(18 * scale, 16 * scale)
                path.lineTo(6 * scale, 16 * scale)
                path.lineTo(7.5f * scale, 13.5f * scale)
                path.lineTo(7.5f * scale, 10 * scale)
                path.cubicTo(7.5f * scale, 7 * scale, 9.5f * scale, 5 * scale, 12 * scale, 5 * scale)
                path.cubicTo(14.5f * scale, 5 * scale, 16.5f * scale, 7 * scale, 16.5f * scale, 10 * scale)
                path.lineTo(16.5f * scale, 13.5f * scale)
                path.close()
                path.moveTo(10 * scale, 19 * scale)
                path.cubicTo(10.5f * scale, 20.2f * scale, 13.5f * scale, 20.2f * scale, 14 * scale, 19 * scale)
                if (icon == FittyIcon.BellOff) {
                    path.moveTo(4 * scale, 4 * scale)
                    path.lineTo(20 * scale, 20 * scale)
                }
            }
            FittyIcon.Vibrate -> {
                path.moveTo(8.5f * scale, 5 * scale)
                path.lineTo(15.5f * scale, 5 * scale)
                path.lineTo(15.5f * scale, 19 * scale)
                path.lineTo(8.5f * scale, 19 * scale)
                path.close()
                path.moveTo(5 * scale, 8.5f * scale)
                path.lineTo(3.5f * scale, 10.5f * scale)
                path.lineTo(5 * scale, 12.5f * scale)
                path.lineTo(3.5f * scale, 14.5f * scale)
                path.lineTo(5 * scale, 16 * scale)
                path.moveTo(19 * scale, 8.5f * scale)
                path.lineTo(20.5f * scale, 10.5f * scale)
                path.lineTo(19 * scale, 12.5f * scale)
                path.lineTo(20.5f * scale, 14.5f * scale)
                path.lineTo(19 * scale, 16 * scale)
            }
            FittyIcon.Lock -> {
                drawRoundRect(
                    color,
                    topLeft = Offset(5 * scale, 11 * scale),
                    size = Size(14 * scale, 10 * scale),
                    cornerRadius = CornerRadius(2.5f * scale),
                    style = stroke,
                )
                path.moveTo(8 * scale, 11 * scale)
                path.lineTo(8 * scale, 8 * scale)
                path.cubicTo(8 * scale, 5.5f * scale, 9.8f * scale, 4 * scale, 12 * scale, 4 * scale)
                path.cubicTo(14.2f * scale, 4 * scale, 16 * scale, 5.5f * scale, 16 * scale, 8 * scale)
                path.lineTo(16 * scale, 11 * scale)
            }
            FittyIcon.Skip -> {
                path.moveTo(5 * scale, 4 * scale)
                path.lineTo(15 * scale, 12 * scale)
                path.lineTo(5 * scale, 20 * scale)
                path.close()
                drawLine(color, Offset(19 * scale, 5 * scale), Offset(19 * scale, 19 * scale), stroke.width, StrokeCap.Round)
            }
            FittyIcon.Play -> {
                val fillPath = Path().apply {
                    moveTo(7 * scale, 5 * scale)
                    lineTo(19 * scale, 12 * scale)
                    lineTo(7 * scale, 19 * scale)
                    close()
                }
                drawPath(fillPath, color)
            }
            FittyIcon.Feather -> {
                path.moveTo(20 * scale, 12 * scale)
                path.cubicTo(
                    21.5f * scale,
                    8.5f * scale,
                    18.5f * scale,
                    3.5f * scale,
                    12 * scale,
                    4 * scale,
                )
                path.lineTo(5 * scale, 11 * scale)
                path.lineTo(5 * scale, 19 * scale)
                path.lineTo(13 * scale, 19 * scale)
                path.close()
                drawLine(color, Offset(16 * scale, 8 * scale), Offset(2.5f * scale, 21.5f * scale), stroke.width, StrokeCap.Round)
            }
            FittyIcon.TrendUp -> {
                path.moveTo(4 * scale, 16 * scale)
                path.lineTo(10 * scale, 10 * scale)
                path.lineTo(14 * scale, 14 * scale)
                path.lineTo(20 * scale, 7 * scale)
                path.moveTo(15 * scale, 7 * scale)
                path.lineTo(20 * scale, 7 * scale)
                path.lineTo(20 * scale, 12 * scale)
            }
            FittyIcon.TrendDown -> {
                path.moveTo(4 * scale, 8 * scale)
                path.lineTo(10 * scale, 14 * scale)
                path.lineTo(14 * scale, 10 * scale)
                path.lineTo(20 * scale, 17 * scale)
                path.moveTo(15 * scale, 17 * scale)
                path.lineTo(20 * scale, 17 * scale)
                path.lineTo(20 * scale, 12 * scale)
            }
            FittyIcon.Close -> {
                drawLine(color, Offset(6 * scale, 6 * scale), Offset(18 * scale, 18 * scale), stroke.width, StrokeCap.Round)
                drawLine(color, Offset(18 * scale, 6 * scale), Offset(6 * scale, 18 * scale), stroke.width, StrokeCap.Round)
            }
            FittyIcon.Edit -> {
                path.moveTo(16.5f * scale, 4.5f * scale)
                path.lineTo(19.5f * scale, 7.5f * scale)
                path.lineTo(8.5f * scale, 18.5f * scale)
                path.lineTo(4.5f * scale, 19.5f * scale)
                path.lineTo(5.5f * scale, 15.5f * scale)
                path.close()
                drawLine(color, Offset(14 * scale, 7 * scale), Offset(17 * scale, 10 * scale), stroke.width, StrokeCap.Round)
            }
            FittyIcon.Trash -> {
                drawLine(color, Offset(4 * scale, 6.5f * scale), Offset(20 * scale, 6.5f * scale), stroke.width, StrokeCap.Round)
                path.moveTo(9 * scale, 6.5f * scale)
                path.lineTo(9.8f * scale, 4 * scale)
                path.lineTo(14.2f * scale, 4 * scale)
                path.lineTo(15 * scale, 6.5f * scale)
                path.moveTo(6.5f * scale, 6.5f * scale)
                path.lineTo(7.5f * scale, 19.5f * scale)
                path.lineTo(16.5f * scale, 19.5f * scale)
                path.lineTo(17.5f * scale, 6.5f * scale)
                drawLine(color, Offset(10 * scale, 10.5f * scale), Offset(10 * scale, 16 * scale), stroke.width, StrokeCap.Round)
                drawLine(color, Offset(14 * scale, 10.5f * scale), Offset(14 * scale, 16 * scale), stroke.width, StrokeCap.Round)
            }
            FittyIcon.Plus -> {
                drawLine(color, Offset(12 * scale, 6 * scale), Offset(12 * scale, 18 * scale), stroke.width, StrokeCap.Round)
                drawLine(color, Offset(6 * scale, 12 * scale), Offset(18 * scale, 12 * scale), stroke.width, StrokeCap.Round)
            }
            FittyIcon.Minus -> {
                drawLine(color, Offset(6 * scale, 12 * scale), Offset(18 * scale, 12 * scale), stroke.width, StrokeCap.Round)
            }
            FittyIcon.Reset -> {
                drawArc(
                    color = color,
                    startAngle = -50f,
                    sweepAngle = 290f,
                    useCenter = false,
                    topLeft = Offset(5.5f * scale, 5.5f * scale),
                    size = Size(13 * scale, 13 * scale),
                    style = stroke,
                )
                path.moveTo(15.5f * scale, 5 * scale)
                path.lineTo(18.5f * scale, 8 * scale)
                path.lineTo(14.5f * scale, 9.2f * scale)
            }
            FittyIcon.Expand -> {
                path.moveTo(14 * scale, 5 * scale)
                path.lineTo(19 * scale, 5 * scale)
                path.lineTo(19 * scale, 10 * scale)
                drawLine(color, Offset(19 * scale, 5 * scale), Offset(13.5f * scale, 10.5f * scale), stroke.width, StrokeCap.Round)
                path.moveTo(10 * scale, 19 * scale)
                path.lineTo(5 * scale, 19 * scale)
                path.lineTo(5 * scale, 14 * scale)
                drawLine(color, Offset(5 * scale, 19 * scale), Offset(10.5f * scale, 13.5f * scale), stroke.width, StrokeCap.Round)
            }
            FittyIcon.Collapse -> {
                path.moveTo(14 * scale, 10 * scale)
                path.lineTo(14 * scale, 5 * scale)
                path.moveTo(14 * scale, 10 * scale)
                path.lineTo(19 * scale, 10 * scale)
                drawLine(color, Offset(19 * scale, 5 * scale), Offset(14 * scale, 10 * scale), stroke.width, StrokeCap.Round)
                path.moveTo(10 * scale, 14 * scale)
                path.lineTo(10 * scale, 19 * scale)
                path.moveTo(10 * scale, 14 * scale)
                path.lineTo(5 * scale, 14 * scale)
                drawLine(color, Offset(5 * scale, 19 * scale), Offset(10 * scale, 14 * scale), stroke.width, StrokeCap.Round)
            }
            FittyIcon.Trophy -> {
                // Cup body
                path.moveTo(7 * scale, 4 * scale)
                path.lineTo(17 * scale, 4 * scale)
                path.lineTo(17 * scale, 9.5f * scale)
                path.cubicTo(17 * scale, 13 * scale, 14.8f * scale, 15 * scale, 12 * scale, 15 * scale)
                path.cubicTo(9.2f * scale, 15 * scale, 7 * scale, 13 * scale, 7 * scale, 9.5f * scale)
                path.close()
                // Left handle
                path.moveTo(7 * scale, 6 * scale)
                path.lineTo(4.5f * scale, 6 * scale)
                path.cubicTo(4.5f * scale, 9.5f * scale, 5.2f * scale, 11 * scale, 7.2f * scale, 11.2f * scale)
                // Right handle
                path.moveTo(17 * scale, 6 * scale)
                path.lineTo(19.5f * scale, 6 * scale)
                path.cubicTo(19.5f * scale, 9.5f * scale, 18.8f * scale, 11 * scale, 16.8f * scale, 11.2f * scale)
                // Stem and base
                drawLine(color, Offset(12 * scale, 15 * scale), Offset(12 * scale, 19 * scale), stroke.width, StrokeCap.Round)
                drawLine(color, Offset(8 * scale, 19.5f * scale), Offset(16 * scale, 19.5f * scale), stroke.width, StrokeCap.Round)
            }
        }
        drawPath(path, color, style = stroke)
    }
}

@Composable
internal fun FittyMetricText(
    value: String,
    unit: String? = null,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = FittyTheme.typography.metric,
    unitStyle: TextStyle = MaterialTheme.typography.labelMedium,
    color: Color = Color.Unspecified,
) {
    if (unit.isNullOrEmpty()) {
        Text(
            text = value,
            modifier = modifier,
            style = valueStyle,
            color = color,
        )
    } else {
        FittyMetricText(
            metrics = listOf(value to unit),
            modifier = modifier,
            valueStyle = valueStyle,
            unitStyle = unitStyle,
            color = color,
        )
    }
}

@Composable
internal fun FittyMetricText(
    metrics: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = FittyTheme.typography.metric,
    unitStyle: TextStyle = MaterialTheme.typography.labelMedium,
    color: Color = Color.Unspecified,
) {
    Text(
        text = buildAnnotatedString {
            metrics.forEachIndexed { index, (value, unit) ->
                if (index > 0) append(' ')
                withStyle(valueStyle.toSpanStyle()) { append(value) }
                append(' ')
                withStyle(unitStyle.toSpanStyle()) { append(unit) }
            }
        },
        modifier = modifier,
        style = valueStyle,
        color = color,
    )
}
