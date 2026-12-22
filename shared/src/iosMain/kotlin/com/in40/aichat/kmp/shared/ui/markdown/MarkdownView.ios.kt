package com.in40.aichat.kmp.shared.ui.markdown

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.in40.aichat.kmp.shared.ui.MarkdownLite

/** iOS: Markwon недоступен — упрощённый рендер (тот же сегментер, MarkdownLite для прозы). */
@Composable
actual fun MarkdownView(
    markdown: String,
    textColor: Color,
    onCopy: (String) -> Unit,
    modifier: Modifier,
    streaming: Boolean,
) {
    if (markdown.isBlank()) return
    val segments = remember(markdown) { MarkdownSegmentCache().split(markdown) }
    Column(modifier = modifier) {
        segments.forEach { segment ->
            when (segment) {
                is MdSegment.Prose -> Text(
                    MarkdownLite.render(segment.text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor,
                )
                is MdSegment.Code -> CodeBlock(segment.language, segment.code, onCopy)
            }
        }
    }
}
