package com.delaynore.fitty.ui.analytics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.MuscleMapZone
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.theme.FittyTheme

internal fun MuscleMapZone.displayName(): String = when (this) {
    MuscleMapZone.ABS -> "Пресс"
    MuscleMapZone.BACK -> "Спина"
    MuscleMapZone.BICEPS -> "Бицепсы"
    MuscleMapZone.CALVES -> "Икры"
    MuscleMapZone.CHEST -> "Грудь"
    MuscleMapZone.FOREARMS -> "Предплечья"
    MuscleMapZone.GLUTES -> "Ягодицы"
    MuscleMapZone.HAMSTRINGS -> "Задняя поверхность бедра"
    MuscleMapZone.HIP_FLEXORS -> "Сгибатели бедра"
    MuscleMapZone.LOWER_BACK -> "Поясница"
    MuscleMapZone.QUADRICEPS -> "Квадрицепсы"
    MuscleMapZone.SHOULDERS -> "Плечи"
    MuscleMapZone.TRICEPS -> "Трицепсы"
    MuscleMapZone.UPPER_TRAPS -> "Верх трапеции"
}

@Composable
internal fun AnalyticsWeekChildHeader(
    rangeLabel: String,
    canGoNextWeek: Boolean,
    backTag: String,
    weekBarTag: String,
    onBack: () -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    prevTag: String? = null,
    labelTag: String? = null,
    nextTag: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            modifier = Modifier
                .size(48.dp)
                .testTag(backTag)
                .clip(CircleShape)
                .clickable(onClick = onBack)
                .semantics {
                    role = Role.Button
                    contentDescription = "Назад"
                },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Box(contentAlignment = Alignment.Center) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    FittyGlyph(FittyIcon.Back, size = 20.dp)
                }
            }
        }

        Surface(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag(weekBarTag),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                AnalyticsHeaderChevronButton(
                    tag = prevTag,
                    contentDescription = "Предыдущая неделя",
                    enabled = true,
                    mirror = true,
                    onClick = onPreviousWeek,
                )
                Text(
                    text = rangeLabel,
                    modifier = if (labelTag != null) Modifier.testTag(labelTag) else Modifier,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                AnalyticsHeaderChevronButton(
                    tag = nextTag,
                    contentDescription = "Следующая неделя",
                    enabled = canGoNextWeek,
                    mirror = false,
                    onClick = onNextWeek,
                )
            }
        }
    }
}

@Composable
private fun AnalyticsHeaderChevronButton(
    tag: String?,
    contentDescription: String,
    enabled: Boolean,
    mirror: Boolean,
    onClick: () -> Unit,
) {
    val tint = if (enabled) MaterialTheme.colorScheme.onSurface else FittyTheme.colors.textDisabled
    Box(
        modifier = Modifier
            .size(40.dp)
            .let { if (tag != null) it.testTag(tag) else it }
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides tint) {
            FittyGlyph(
                icon = FittyIcon.ChevronRight,
                size = 18.dp,
                modifier = if (mirror) Modifier.graphicsLayer { scaleX = -1f } else Modifier,
            )
        }
    }
}
