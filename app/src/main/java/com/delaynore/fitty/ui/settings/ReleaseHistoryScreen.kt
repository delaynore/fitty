package com.delaynore.fitty.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.updates.ReleaseHistoryEntry
import com.delaynore.fitty.data.updates.ReleaseHistoryNoteType
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.screenContentPadding
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val publicationDateFormat = DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.forLanguageTag("ru"))

@Composable
internal fun ReleaseHistoryScreen(
    state: ReleaseHistoryUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
) {
    val busy = state.status == ReleaseHistoryStatus.Loading || state.status == ReleaseHistoryStatus.Refreshing
    val failed = state.status == ReleaseHistoryStatus.RefreshFailed
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = screenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            PageHeader("История версий", onBack = onBack)
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onRefresh,
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                ) {
                    Text(if (failed) "Повторить обновление истории" else "Обновить историю")
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (failed) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, FittyTheme.colors.errorBorder),
                    ) {
                        Text(
                            text = "Не удалось обновить историю.",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
                if (!busy && state.entries.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .background(MaterialTheme.colorScheme.surface),
                            contentAlignment = Alignment.Center,
                        ) {
                            CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                                FittyGlyph(FittyIcon.History, size = 24.dp)
                            }
                        }
                        Text(
                            text = "История версий пока недоступна.",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Нажми «Обновить историю», когда появится интернет, чтобы загрузить список изменений.",
                            modifier = Modifier.widthIn(max = 260.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = FittyTheme.colors.textDim,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        items(state.entries, key = { it.versionCode }) { entry ->
            ReleaseHistoryCard(entry)
        }
    }
}

@Composable
internal fun ReleaseHistoryCard(entry: ReleaseHistoryEntry, modifier: Modifier = Modifier) {
    val linkStyles = TextLinkStyles(
        style = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline),
    )
    val date = entry.publishedAt?.atZone(ZoneId.systemDefault())?.format(publicationDateFormat)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Версия ${entry.versionName} · сборка ${entry.versionCode}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = date ?: "Дата публикации неизвестна",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                entry.branch?.let { branch ->
                    Text(
                        text = "Ветка: $branch",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            val groups = entry.notes.groupBy { it.type }
            if (groups.isEmpty()) {
                Text(
                    text = "Список изменений отсутствует.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            for (type in ReleaseHistoryNoteType.entries) {
                val notes = groups[type] ?: continue
                val accentColor = when (type) {
                    ReleaseHistoryNoteType.Added -> MaterialTheme.colorScheme.primary
                    ReleaseHistoryNoteType.Changed -> FittyTheme.colors.amber
                    ReleaseHistoryNoteType.Fixed -> MaterialTheme.colorScheme.onSurface
                    ReleaseHistoryNoteType.Removed -> MaterialTheme.colorScheme.error
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = type.heading,
                        style = MaterialTheme.typography.labelLarge,
                        color = accentColor,
                        modifier = Modifier.semantics { heading() },
                    )
                    for (note in notes) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodyMedium,
                                color = accentColor,
                            )
                            Text(
                                text = buildAnnotatedString {
                                    append(note.description)
                                    note.issue?.let { issue ->
                                        append(" ")
                                        withLink(LinkAnnotation.Url("https://github.com/delaynore/fitty/issues/$issue", linkStyles)) {
                                            append("#$issue")
                                        }
                                    }
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

private val ReleaseHistoryNoteType.heading: String
    get() = when (this) {
        ReleaseHistoryNoteType.Added -> "Добавлено"
        ReleaseHistoryNoteType.Changed -> "Улучшено"
        ReleaseHistoryNoteType.Fixed -> "Исправлено"
        ReleaseHistoryNoteType.Removed -> "Удалено"
    }
