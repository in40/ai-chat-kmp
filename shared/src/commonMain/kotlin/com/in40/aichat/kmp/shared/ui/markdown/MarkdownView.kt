package com.in40.aichat.kmp.shared.ui.markdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Порт боевого рендера markdown: проза — платформенным рендерером (Android:
 * Markwon: заголовки, вложенные списки, GFM-таблицы, task-списки, зачёркивание,
 * автолинки), fenced-код — Compose-блоком с тегом языка и «копировать».
 */
@Composable
expect fun MarkdownView(
    markdown: String,
    textColor: Color,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
    streaming: Boolean = false,
)

// --- цвета подсветки (боевой ui/theme/Color.kt) ------------------------------

val CodeKeyword = Color(0xFF7C4DFF)
val CodeString = Color(0xFF2E7D32)
val CodeNumber = Color(0xFFB26500)
val CodeComment = Color(0xFF8A8A8E)
val CodeAnnotation = Color(0xFF00838F)
val CodeType = Color(0xFF1565C0)
val CodeFunction = Color(0xFFAD1457)

/**
 * Fenced code block: monospace surface, language from the fence tag, «копировать»
 * (порт боевого CodeBlock). Подсветка — [SyntaxHighlighter], работает и на
 * незакрытом стримящемся блоке.
 */
@Composable
fun CodeBlock(
    language: String?,
    code: String,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var copied by remember { mutableStateOf(false) }
    val tokens = remember(code, language) { SyntaxHighlighter.highlight(code, language) }
    val annotated = remember(tokens) { tokens.toAnnotated() }
    val background = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
    val shape = RoundedCornerShape(10.dp)

    Surface(
        color = background,
        shape = shape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = language?.uppercase().orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(onClick = { onCopy(code); copied = true }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = if (copied) "Скопировано" else "Скопировать код",
                        tint = if (copied) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val scroll = rememberScrollState()
            Text(
                text = annotated,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scroll)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

private fun List<CodeToken>.toAnnotated(): AnnotatedString = buildAnnotatedString {
    for (token in this@toAnnotated) {
        withStyle(SpanStyle(color = token.kind.color())) {
            append(token.text)
        }
    }
}

private fun TokenKind.color(): Color = when (this) {
    TokenKind.KEYWORD -> CodeKeyword
    TokenKind.STRING, TokenKind.CHAR -> CodeString
    TokenKind.NUMBER -> CodeNumber
    TokenKind.COMMENT -> CodeComment
    TokenKind.ANNOTATION -> CodeAnnotation
    TokenKind.TYPE -> CodeType
    TokenKind.FUNCTION -> CodeFunction
    TokenKind.BOOLEAN -> CodeKeyword
    TokenKind.PLAIN -> Color.Unspecified
}
