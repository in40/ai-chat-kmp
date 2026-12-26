package com.in40.aichat.kmp.shared.ui.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * GFM-таблицы рендерим Compose'ом, а не Markwon: TableRowSpan у Markwon рисует
 * ячейки как картинку — ссылки в них видно, но тап до них не доходит.
 */
internal sealed class ProsePart {
    data class Text(val text: String) : ProsePart()
    data class Table(val header: List<String>, val rows: List<List<String>>) : ProsePart()
}

/** Разбивает прозу на текстовые куски и таблицы (строка + строка-разделитель `|---|`). */
internal fun splitTables(text: String): List<ProsePart> {
    val lines = text.split('\n')
    val out = ArrayList<ProsePart>()
    val buf = StringBuilder()
    fun isTableStart(i: Int): Boolean {
        if (i + 1 >= lines.size) return false
        val h = lines[i]
        val sep = lines[i + 1]
        return h.contains('|') && sep.contains('-') && sep.all { it in "|-: " }
    }
    fun flush() {
        val s = buf.toString().trim('\n')
        if (s.isNotBlank()) out += ProsePart.Text(s)
        buf.setLength(0)
    }
    var i = 0
    while (i < lines.size) {
        if (isTableStart(i)) {
            val header = splitRow(lines[i])
            val rows = ArrayList<List<String>>()
            i += 2
            while (i < lines.size && lines[i].contains('|') && lines[i].isNotBlank()) {
                rows += splitRow(lines[i]); i++
            }
            flush()
            out += ProsePart.Table(header, rows)
        } else {
            buf.appendLine(lines[i]); i++
        }
    }
    flush()
    return out
}

private fun splitRow(line: String): List<String> {
    var s = line.trim()
    if (s.startsWith("|")) s = s.substring(1)
    if (s.endsWith("|")) s = s.dropLast(1)
    return s.split('|').map { it.trim() }
}

/** Минимальный inline-парсер ячеек: [текст](url), **жирный**, *курсив*, `код`. */
private val inlineRe = Regex(
    """\[([^\]]+)\]\(([^)\s]+)\)|\*\*([^*]+)\*\*|\*([^*]+)\*|`([^`]+)`"""
)

internal fun cellAnnotated(cell: String): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (m in inlineRe.findAll(cell)) {
        append(cell.substring(last, m.range.first))
        val g = m.groupValues
        when {
            m.groups[1] != null -> {
                pushStringAnnotation("url", g[2])
                withStyle(SpanStyle(color = LinkBlue, textDecoration = TextDecoration.Underline)) {
                    append(g[1])
                }
                pop()
            }
            m.groups[3] != null -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(g[3]) }
            m.groups[4] != null -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(g[4]) }
            else -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(g[5]) }
        }
        last = m.range.last + 1
    }
    append(cell.substring(last))
}

private val LinkBlue = Color(0xFF1565C0)

@Composable
fun MarkdownTableBlock(
    header: List<String>,
    rows: List<List<String>>,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    val border = MaterialTheme.colorScheme.outlineVariant
    val zebra = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    val cols = (listOf(header.size) + rows.map { it.size }).max().coerceAtLeast(1)
    Column(
        modifier
            .fillMaxWidth()
            .border(1.dp, border)
            .background(MaterialTheme.colorScheme.surface),
    ) {
        rows.forEachIndexed { r, row ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (r % 2 == 1) zebra else Color.Transparent),
            ) {
                for (c in 0 until cols) {
                    Box(
                        Modifier
                            .weight(1f)
                            .border(1.dp, border)
                            .padding(1.dp),
                    ) {
                        TableCell(row.getOrElse(c) { "" }, textColor)
                    }
                }
            }
        }
    }
}

@Composable
private fun TableCell(cell: String, textColor: Color) {
    val annotated = remember(cell) { cellAnnotated(cell) }
    val uriHandler = LocalUriHandler.current
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = annotated,
        color = textColor,
        fontSize = 14.sp,
        modifier = Modifier
            .padding(8.dp)
            .pointerInput(annotated) {
                detectTapGestures { pos ->
                    val lr = layoutResult ?: return@detectTapGestures
                    val off = lr.getOffsetForPosition(pos)
                    annotated.getStringAnnotations("url", off, off)
                        .firstOrNull()?.let { runCatching { uriHandler.openUri(it.item) } }
                }
            },
        onTextLayout = { layoutResult = it },
    )
}
