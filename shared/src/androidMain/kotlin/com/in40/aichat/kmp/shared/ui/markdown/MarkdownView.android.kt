package com.in40.aichat.kmp.shared.ui.markdown

import android.content.Context
import android.util.TypedValue
import android.widget.TextView
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.noties.markwon.Markwon
import io.noties.markwon.core.CorePlugin
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.ext.tasklist.TaskListPlugin
import io.noties.markwon.linkify.LinkifyPlugin
import java.util.WeakHashMap

/** Порт боевого MarkwonMarkdownRenderer: prose-сегменты через Markwon. */
private class MarkwonRenderer(context: Context) {
    private val markwon: Markwon = Markwon.builder(context)
        .usePlugin(CorePlugin.create())
        .usePlugin(TablePlugin.create(context))
        .usePlugin(TaskListPlugin.create(context))
        .usePlugin(StrikethroughPlugin.create())
        .usePlugin(LinkifyPlugin.create())
        .build()
    private val lastRendered = WeakHashMap<TextView, String>()

    fun apply(textView: TextView, markdown: String) {
        if (lastRendered[textView] == markdown) return
        lastRendered[textView] = markdown
        markwon.setMarkdown(textView, markdown)
        // Без movementMethod ссылки (и linkify) только синие, но не кликаются.
        textView.movementMethod = android.text.method.LinkMovementMethod.getInstance()
    }
}

/**
 * Порт боевого MarkdownView: проза — переиспользуемый TextView+Markwon,
 * fenced-код — Compose [CodeBlock]. Сегментация — боевой [MarkdownSegmentCache]
 * (готовые блоки не перерисовываются при стриме).
 */
@Composable
actual fun MarkdownView(
    markdown: String,
    textColor: Color,
    onCopy: (String) -> Unit,
    modifier: Modifier,
    streaming: Boolean,
) {
    if (markdown.isBlank()) return
    val cache = remember { MarkdownSegmentCache() }
    val segments = remember(markdown) { cache.split(markdown) }
    val bodySizeSp = MaterialTheme.typography.bodyMedium.fontSize.value
    Column(modifier = modifier.fillMaxWidth()) {
        segments.forEach { segment ->
            when (segment) {
                is MdSegment.Prose -> for (part in splitTables(segment.text)) when (part) {
                    // Таблицы — Compose'ом: у Markwon ячейки рисуются спаном,
                    // ссылки в них не кликабельны.
                    is ProsePart.Text -> MarkdownProse(part.text, textColor, bodySizeSp, selectable = !streaming)
                    is ProsePart.Table -> MarkdownTableBlock(part.header, part.rows, textColor)
                }
                is MdSegment.Code -> CodeBlock(
                    language = segment.language,
                    code = segment.code,
                    onCopy = onCopy,
                )
            }
        }
    }
}

@Composable
private fun MarkdownProse(text: String, color: Color, textSizeSp: Float, selectable: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val renderer = remember { MarkwonRenderer(context.applicationContext) }
    val linkColor = MaterialTheme.colorScheme.primary.toArgb()

    // Порт боевого комментария: пересоздаём TextView при смене текста блока —
    // TableRowSpan у Markwon не переживает замену текста (двойные/пустые таблицы).
    key(text) {
        AndroidView(
            factory = { ctx ->
                TextView(ctx).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
                    setTextColor(color.toArgb())
                    setLinkTextColor(linkColor)
                    setTextIsSelectable(selectable)
                    setPadding(0, 0, 0, 0)
                }
            },
            update = { view ->
                view.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
                view.setTextColor(color.toArgb())
                view.setLinkTextColor(linkColor)
                if (view.tag != selectable) { view.setTextIsSelectable(selectable); view.tag = selectable }
                renderer.apply(view, text)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
        )
    }
}
