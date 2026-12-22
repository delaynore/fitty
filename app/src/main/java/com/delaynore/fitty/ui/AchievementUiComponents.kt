package com.delaynore.fitty.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.delaynore.fitty.domain.MilestoneMetric
import com.delaynore.fitty.domain.SessionRecordMetric
import com.delaynore.fitty.domain.WeekRecordMetric
import com.delaynore.fitty.domain.formatDecimal
import com.delaynore.fitty.domain.formatHistoryGroupedNumber
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin

@Composable
internal fun FestiveParticlesOverlay(
    progressProvider: () -> Float,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    originXFraction: Float = 0.5f,
    originYDp: Dp = 52.dp,
    maxRadiusFraction: Float = 0.56f,
    particleCount: Int = 24,
    angleOffsetRad: Double = -PI / 2.0,
    verticalFactor: Float = 0.7f,
    gravityDp: Dp = 28.dp,
) {
    Canvas(modifier = modifier) {
        val progress = progressProvider()
        val alpha = (1f - progress * 0.85f).coerceIn(0f, 1f)
        val center = Offset(x = size.width * originXFraction, y = originYDp.toPx())
        val maxRadius = size.width * maxRadiusFraction
        val gravityPx = gravityDp.toPx()
        for (i in 0 until particleCount) {
            val angle = (2.0 * PI * i) / particleCount + angleOffsetRad
            val ringFactor = 0.3f + (i % 3) * 0.28f
            val distance = maxRadius * progress * ringFactor
            val px = center.x + (cos(angle) * distance).toFloat()
            val py = center.y + (sin(angle) * distance * verticalFactor).toFloat() + (progress * progress * gravityPx)
            val radius = (2.5f + (i % 3) * 1.4f).dp.toPx() * (1f - progress * 0.35f)
            drawCircle(
                color = colors[i % colors.size].copy(alpha = alpha * 0.78f),
                radius = radius,
                center = Offset(px, py),
            )
        }
    }
}

@Composable
internal fun NewPrBadgePill(
    modifier: Modifier = Modifier,
    text: String = "NEW PR",
) {
    Surface(
        modifier = modifier,
        color = FittyTheme.colors.amberContainer,
        shape = CircleShape,
        border = BorderStroke(1.dp, FittyTheme.colors.amberBorder),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp,
            ),
            color = FittyTheme.colors.amber,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

internal fun ruPlural(count: Int, one: String, few: String, many: String): String {
    val mod100 = abs(count) % 100
    val mod10 = abs(count) % 10
    return when {
        mod100 in 11..14 -> many
        mod10 == 1 -> one
        mod10 in 2..4 -> few
        else -> many
    }
}

internal fun formatRoundedMetricDecimal(value: Double): String {
    val rounded = (value * 100.0).roundToLong() / 100.0
    return formatDecimal(rounded)
}

internal fun MilestoneMetric.achievementLabel(): String = when (this) {
    MilestoneMetric.WORKOUTS -> "Тренировки"
    MilestoneMetric.TRAINING_DAYS -> "Тренировочные дни"
    MilestoneMetric.LOGGED_SETS -> "Подходы"
    MilestoneMetric.REPS -> "Повторения"
    MilestoneMetric.EXTERNAL_TONNAGE_TONNES -> "Внешний тоннаж"
    MilestoneMetric.DISTANCE_KM -> "Дистанция"
    MilestoneMetric.DURATION_HOURS -> "Время"
}

internal fun MilestoneMetric.achievementUnit(): String = when (this) {
    MilestoneMetric.WORKOUTS,
    MilestoneMetric.TRAINING_DAYS,
    MilestoneMetric.LOGGED_SETS,
    MilestoneMetric.REPS,
    -> ""
    MilestoneMetric.EXTERNAL_TONNAGE_TONNES -> "т"
    MilestoneMetric.DISTANCE_KM -> "км"
    MilestoneMetric.DURATION_HOURS -> "ч"
}

internal fun formatMilestoneProgressValue(metric: MilestoneMetric, value: Double): String = when (metric) {
    MilestoneMetric.WORKOUTS,
    MilestoneMetric.TRAINING_DAYS,
    MilestoneMetric.LOGGED_SETS,
    MilestoneMetric.REPS,
    -> formatHistoryGroupedNumber(value)
    MilestoneMetric.EXTERNAL_TONNAGE_TONNES,
    MilestoneMetric.DISTANCE_KM,
    MilestoneMetric.DURATION_HOURS,
    -> formatRoundedMetricDecimal(value)
}

internal fun formatMilestoneTargetValue(metric: MilestoneMetric, target: Long): String {
    val num = formatHistoryGroupedNumber(target.toDouble())
    val unit = metric.achievementUnit()
    return if (unit.isEmpty()) num else "$num $unit"
}

internal fun SessionRecordMetric.achievementLabel(): String = when (this) {
    SessionRecordMetric.EXTERNAL_TONNAGE_KG -> "Внешний тоннаж"
    SessionRecordMetric.LOGGED_SETS -> "Подходы"
    SessionRecordMetric.TOTAL_REPS -> "Повторения"
    SessionRecordMetric.TOTAL_DISTANCE_METERS -> "Дистанция"
    SessionRecordMetric.TOTAL_DURATION_SECONDS -> "Время упражнений"
}

internal fun WeekRecordMetric.achievementLabel(): String = when (this) {
    WeekRecordMetric.EXTERNAL_TONNAGE_KG -> "Внешний тоннаж"
    WeekRecordMetric.LOGGED_SETS -> "Подходы"
    WeekRecordMetric.TOTAL_REPS -> "Повторения"
    WeekRecordMetric.TOTAL_DISTANCE_METERS -> "Дистанция"
    WeekRecordMetric.TOTAL_DURATION_SECONDS -> "Время упражнений"
    WeekRecordMetric.WORKOUT_COUNT -> "Тренировки"
    WeekRecordMetric.TRAINING_DAYS -> "Тренировочные дни"
}
