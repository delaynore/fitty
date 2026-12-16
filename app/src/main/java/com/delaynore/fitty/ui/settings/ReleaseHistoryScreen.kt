package com.delaynore.fitty.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.updates.ReleaseHistoryEntry
import com.delaynore.fitty.data.updates.ReleaseHistoryNoteType
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.screenContentPadding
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
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            PageHeader("История версий", onBack = onBack)
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRefresh, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (failed) "Повторить обновление истории" else "Обновить историю")
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (failed) {
                    Text(
                        text = "Не удалось обновить историю.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (!busy && state.entries.isEmpty()) {
                    Text("История версий пока недоступна.", style = MaterialTheme.typography.bodyMedium)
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
            val groups = entry.notes.groupBy { it.type }
            if (groups.isEmpty()) {
                Text("Список изменений отсутствует.", style = MaterialTheme.typography.bodyMedium)
            }
            for (type in ReleaseHistoryNoteType.entries) {
                val notes = groups[type] ?: continue
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(type.heading, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                    for (note in notes) {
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
                        )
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
