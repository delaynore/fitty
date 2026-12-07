package com.delaynore.fitty.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun SessionLighteningModeOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedContainerColor: Color = FittyTheme.colors.loadEaseContainer,
    unselectedContainerColor: Color = MaterialTheme.colorScheme.surface,
    unselectedBorderColor: Color = FittyTheme.colors.loadEaseBorder,
    unselectedBorderWidth: Dp = 1.dp,
    unselectedRadioFillColor: Color = MaterialTheme.colorScheme.surface,
    unselectedRadioBorderColor: Color = FittyTheme.colors.loadEaseBorder,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    textSpacing: Dp = 2.dp,
    titleStyle: TextStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    radioSize: Dp = 20.dp,
) {
    val shape = MaterialTheme.shapes.small
    val containerColor = if (selected) selectedContainerColor else unselectedContainerColor
    val borderColor = if (selected) FittyTheme.colors.loadEase else unselectedBorderColor
    val borderWidth = if (selected) 1.5.dp else unselectedBorderWidth
    val subtitleColor = if (selected) {
        FittyTheme.colors.onLoadEaseContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        shape = shape,
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(borderWidth, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(textSpacing),
            ) {
                Text(
                    text = title,
                    style = titleStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
                )
            }
            SessionLighteningRadioIndicator(
                selected = selected,
                size = radioSize,
                unselectedFillColor = unselectedRadioFillColor,
                unselectedBorderColor = unselectedRadioBorderColor,
            )
        }
    }
}

@Composable
private fun SessionLighteningRadioIndicator(
    selected: Boolean,
    size: Dp,
    unselectedFillColor: Color,
    unselectedBorderColor: Color,
) {
    val fillColor = if (selected) FittyTheme.colors.loadEase else unselectedFillColor
    val strokeColor = if (selected) FittyTheme.colors.loadEase else unselectedBorderColor
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(fillColor)
            .border(1.5.dp, strokeColor, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.onLoadEase) {
                FittyGlyph(FittyIcon.Check, size = 12.dp)
            }
        }
    }
}
