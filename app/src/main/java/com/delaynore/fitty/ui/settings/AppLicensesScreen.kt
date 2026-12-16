package com.delaynore.fitty.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.documents.LicenseNotice
import com.delaynore.fitty.data.documents.readLicenseNotice
import com.delaynore.fitty.data.documents.readLicensedLibraries
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.ScreenColumn
import com.delaynore.fitty.ui.documents.BundledContentStatus
import com.delaynore.fitty.ui.documents.rememberBundledContent
import com.delaynore.fitty.ui.screenContentPadding

@Composable
internal fun AppLicensesScreen(onBack: () -> Unit, onOpenNotice: (LicenseNotice) -> Unit) {
    val inventory = rememberBundledContent("libraries") { readLicensedLibraries() }.value
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = screenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { PageHeader("Лицензии", onBack = onBack) }
        item {
            SettingsSection("Тексты лицензий") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        LicenseNotice.entries.forEachIndexed { index, notice ->
                            if (index > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                            }
                            AboutListRow(
                                title = notice.label,
                                onClick = { onOpenNotice(notice) },
                            )
                        }
                    }
                }
            }
        }
        item {
            Text(
                text = "Библиотеки",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val libraries = inventory?.getOrNull()
        if (libraries == null) {
            item { BundledContentStatus(loading = inventory == null) }
        } else {
            itemsIndexed(libraries) { index, library ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(library.coordinates, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "${library.version} · ${library.licenses.joinToString()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LicenseNoticeScreen(notice: LicenseNotice, onBack: () -> Unit) {
    val noticeText = rememberBundledContent(notice) { readLicenseNotice(notice) }.value
    ScreenColumn {
        PageHeader(notice.label, onBack = onBack)
        val text = noticeText?.getOrNull()
        if (text == null) {
            BundledContentStatus(loading = noticeText == null)
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
            ) {
                SelectionContainer {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    )
                }
            }
        }
    }
}
