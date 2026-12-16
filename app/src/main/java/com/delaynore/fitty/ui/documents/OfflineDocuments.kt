package com.delaynore.fitty.ui.documents

import android.content.res.AssetManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.documents.LegalDocument
import com.delaynore.fitty.data.documents.readLegalEdition
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.ScreenColumn
import com.delaynore.fitty.ui.openWebLinkOrShowError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.IOException

private data class DocumentSection(
    val heading: String?,
    val paragraphs: List<String>,
)

@Composable
internal fun OfflineLegalDocumentScreen(
    document: LegalDocument,
    onBack: () -> Unit,
    onOpenDocument: (LegalDocument) -> Unit,
    allowExternalLinks: Boolean = true,
) {
    val context = LocalContext.current
    val edition = rememberBundledContent(document) { readLegalEdition(document) }.value
    val linkStyles = TextLinkStyles(
        style = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline),
    )
    ScreenColumn {
        val content = edition?.getOrNull()
        PageHeader(content?.title ?: document.label, onBack = onBack)
        if (content == null) {
            BundledContentStatus(loading = edition == null)
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = CircleShape,
            ) {
                Text(
                    text = "Редакция ${content.revision} от ${content.date}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            for (section in groupDocumentSections(content.blocks)) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        section.heading?.let { headingText ->
                            Text(
                                text = headingText,
                                modifier = Modifier.semantics { heading() },
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        for (paragraph in section.paragraphs) {
                            Text(
                                text = buildAnnotatedString {
                                    var end = 0
                                    for (match in markdownLink.findAll(paragraph)) {
                                        append(paragraph.substring(end, match.range.first))
                                        val (label, target) = match.destructured
                                        val linkedDocument = LegalDocument.entries.firstOrNull { target == "${it.id}.md" }
                                        when {
                                            linkedDocument != null -> withLink(
                                                LinkAnnotation.Clickable(target, linkStyles) { onOpenDocument(linkedDocument) },
                                            ) { append(label) }
                                            allowExternalLinks && target.startsWith("https://") -> withLink(
                                                LinkAnnotation.Url(target, linkStyles) { context.openWebLinkOrShowError(target) },
                                            ) { append(label) }
                                            else -> append(label)
                                        }
                                        end = match.range.last + 1
                                    }
                                    append(paragraph.substring(end))
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun groupDocumentSections(blocks: List<String>): List<DocumentSection> {
    val sections = mutableListOf<DocumentSection>()
    var currentHeading: String? = null
    val currentParagraphs = mutableListOf<String>()

    fun flush() {
        if (currentHeading != null || currentParagraphs.isNotEmpty()) {
            sections += DocumentSection(currentHeading, currentParagraphs.toList())
            currentHeading = null
            currentParagraphs.clear()
        }
    }

    for (block in blocks) {
        val isHeading = block.startsWith("## ")
        val text = block.removePrefix("## ").replace(lineBreak, " ")
        if (isHeading) {
            flush()
            currentHeading = text
        } else {
            currentParagraphs += text
        }
    }
    flush()
    return sections
}

private val markdownLink = Regex("""\[([^\]\n]+)\]\(([^()\s]+)\)""")
private val lineBreak = Regex("""\s*\r?\n\s*""")

@Composable
internal fun <T> rememberBundledContent(
    contentKey: Any,
    read: AssetManager.() -> T,
): State<Result<T>?> {
    val assets = LocalContext.current.assets
    return key(contentKey, assets) {
        produceState<Result<T>?>(null) {
            value = withContext(Dispatchers.IO) {
                try {
                    Result.success(assets.read())
                } catch (error: IOException) {
                    Result.failure(error)
                } catch (error: JSONException) {
                    Result.failure(error)
                }
            }
        }
    }
}

@Composable
internal fun BundledContentStatus(loading: Boolean) {
    if (loading) {
        LinearProgressIndicator()
    } else {
        Text("Не удалось открыть данные из приложения.", color = MaterialTheme.colorScheme.error)
    }
}
