package com.delaynore.fitty.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PageHeader("Лицензии", onBack = onBack) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (notice in LicenseNotice.entries) {
                    OutlinedButton(onClick = { onOpenNotice(notice) }, modifier = Modifier.fillMaxWidth()) {
                        Text(notice.label)
                    }
                }
            }
        }
        item { Text("Библиотеки", style = MaterialTheme.typography.titleMedium) }
        val libraries = inventory?.getOrNull()
        if (libraries == null) {
            item { BundledContentStatus(loading = inventory == null) }
        } else {
            items(libraries) { library ->
                Text(library.coordinates, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${library.version} · ${library.licenses.joinToString()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
            SelectionContainer {
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
