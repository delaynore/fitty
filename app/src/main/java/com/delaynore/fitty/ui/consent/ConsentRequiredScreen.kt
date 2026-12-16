package com.delaynore.fitty.ui.consent

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.documents.LegalDocument
import com.delaynore.fitty.platform.ConsentAccess
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.ScreenColumn
import com.delaynore.fitty.ui.documents.OfflineLegalDocumentScreen
import kotlinx.coroutines.launch

@Composable
internal fun ConsentRequiredScreen(access: ConsentAccess, onExit: () -> Unit) {
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var saveFailed by rememberSaveable { mutableStateOf(false) }
    var adult by rememberSaveable { mutableStateOf(false) }
    var acceptsTerms by rememberSaveable { mutableStateOf(false) }
    var understandsRecommendations by rememberSaveable { mutableStateOf(false) }
    var documentPath by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val currentDocument = LegalDocument.entries.firstOrNull { it.id == documentPath.lastOrNull() }
    val back: () -> Unit = {
        when {
            currentDocument != null -> documentPath = documentPath.dropLast(1)
            !saving -> onExit()
            else -> Unit
        }
    }
    BackHandler(onBack = back)

    if (currentDocument != null) {
        Box(Modifier.safeDrawingPadding()) {
            key(currentDocument) {
                OfflineLegalDocumentScreen(
                    document = currentDocument,
                    onBack = back,
                    onOpenDocument = { document ->
                        if (document != currentDocument) documentPath = documentPath + document.id
                    },
                    allowExternalLinks = false,
                )
            }
        }
        return
    }

    val documentsAvailable = access.currentRevisions != null
    ScreenColumn(modifier = Modifier.safeDrawingPadding()) {
        PageHeader("Требуется согласие с условиями")
        for (document in LegalDocument.entries) {
            TextButton(
                onClick = { documentPath = listOf(document.id) },
                enabled = !saving,
            ) {
                Text(document.label)
            }
        }
        ConsentCheckbox("Мне исполнилось 18 лет.", adult, !saving) { adult = it }
        ConsentCheckbox(
            "Я принимаю пользовательское соглашение и ознакомился с политикой конфиденциальности.",
            acceptsTerms,
            !saving,
        ) { acceptsTerms = it }
        ConsentCheckbox(
            "Я понимаю, что рекомендации приложения носят информационный характер.",
            understandsRecommendations,
            !saving,
        ) { understandsRecommendations = it }
        if (!documentsAvailable || saveFailed) {
            Text(
                if (!documentsAvailable) "Не удалось загрузить действующие редакции документов."
                else "Не удалось сохранить согласие. Попробуйте ещё раз.",
                color = MaterialTheme.colorScheme.error,
            )
        }
        Button(
            onClick = {
                saving = true
                saveFailed = false
                scope.launch {
                    try {
                        saveFailed = !access.acceptCurrent()
                    } finally {
                        saving = false
                    }
                }
            },
            enabled = documentsAvailable && adult && acceptsTerms && understandsRecommendations && !saving,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Принять и продолжить")
        }
        TextButton(onClick = onExit, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
            Text("Выйти")
        }
    }
}

@Composable
private fun ConsentCheckbox(text: String, checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Text(text)
    }
}
