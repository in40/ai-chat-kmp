package com.in40.aichat.kmp.shared.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp

/**
 * Лёгкий рендер GFM-подмножества для пузырей: fenced-блоки, заголовки, списки,
 * жирный/курсив (звёздочки), inline-код (backtick), ссылки [текст](url) → текст.
 * Не полный markdown — только то, что нужно в чате (порт поведения core:markdown).
 */
object MarkdownLite {

    fun render(source: String): AnnotatedString = buildAnnotatedString {
        val lines = source.split("\n")
        var inFence = false
        for ((i, raw) in lines.withIndex()) {
            if (raw.trimStart().startsWith("```")) {
                inFence = !inFence
                continue
            }
            if (inFence) {
                withStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp)) {
                    append(raw)
                }
                if (i != lines.lastIndex) append('\n')
                continue
            }
            when {
                raw.startsWith("### ") -> inline(raw.removePrefix("### "), bold = true, size = 14.sp)
                raw.startsWith("## ") -> inline(raw.removePrefix("## "), bold = true, size = 16.sp)
                raw.startsWith("# ") -> inline(raw.removePrefix("# "), bold = true, size = 18.sp)
                else -> inline(raw)
            }
            if (i != lines.lastIndex) append('\n')
        }
    }

    private fun androidx.compose.ui.text.AnnotatedString.Builder.inline(
        text: String,
        bold: Boolean = false,
        size: androidx.compose.ui.unit.TextUnit? = null,
    ) {
        var rest = text
        // Жадный проход по маркерам: **bold**, *italic*, `code`, [text](url).
        val pattern = Regex("""\*\*(.+?)\*\*|\*(.+?)\*|`([^`]+)`|\[([^\]]+)\]\([^)]*\)|(.+?)(?=\*\*|\*|`|\[|$)""")
        while (rest.isNotEmpty()) {
            val m = pattern.find(rest) ?: run {
                emitPlain(rest, bold, size); return
            }
            rest = rest.substring(m.range.last + 1)
            val g = m.groupValues
            when {
                g[1].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(g[1]) }
                g[2].isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(g[2]) }
                g[3].isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(g[3]) }
                g[4].isNotEmpty() -> append(g[4])
                else -> emitPlain(g[5], bold, size)
            }
        }
    }

    private fun androidx.compose.ui.text.AnnotatedString.Builder.emitPlain(
        text: String,
        bold: Boolean,
        size: androidx.compose.ui.unit.TextUnit?,
    ) {
        if (bold || size != null) {
            withStyle(SpanStyle(
                fontWeight = if (bold) FontWeight.Bold else null,
                fontSize = size ?: androidx.compose.ui.unit.TextUnit.Unspecified,
            )) { append(text) }
        } else append(text)
    }
}
