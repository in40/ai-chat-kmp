package com.in40.aichat.kmp.shared.ui.markdown

/**
 * Makes a partially received markdown document safe to render.
 *
 * While the model is streaming, the text is cut at arbitrary places: in the middle
 * of a code fence, in the middle of a table row, in the middle of `**bold**`.
 * Rendering that verbatim shows raw markers and broken blocks (TZ §2.1).
 *
 * [preview] returns text that always renders cleanly:
 *  - an unclosed ``` fence is closed for the preview,
 *  - a half-typed table (no separator row yet) or a half-typed row is hidden,
 *  - a half-typed emphasis / inline-code / link marker is completed or hidden,
 *  - a split surrogate pair is held back until its second half arrives.
 *
 * [finalize] returns the document as received (only an unclosed fence is closed),
 * because the finished answer must not silently lose content.
 *
 * Pure Kotlin: no Android APIs, so it is fully unit-testable.
 */
object MarkdownSanitizer {

    fun preview(text: String): String {
        if (text.isEmpty()) return text
        val t = dropIncompleteSurrogateTail(text)
        if (t.isEmpty()) return ""

        val lines = lineIndex(t)
        if (lines.isEmpty()) return ""

        var fence: String? = null
        var fenceLine: LineIndex? = null
        var tableStart = -1
        var tableSeparatorSeen = false
        var tableSeparatorStart = -1
        var blockStart = 0

        for (ln in lines) {
            val trimmed = ln.text.trim()
            val marker = fenceMarker(trimmed)

            if (fence != null) {
                if (marker != null && marker.length >= fence.length && marker[0] == fence[0]) {
                    fence = null
                    fenceLine = null
                    blockStart = ln.end + if (ln.terminated) 1 else 0
                }
                continue
            }

            if (marker != null && marker.length >= 3) {
                fence = marker
                fenceLine = ln
                tableStart = -1
                tableSeparatorSeen = false
                continue
            }

            if (trimmed.isEmpty()) {
                tableStart = -1
                tableSeparatorSeen = false
                blockStart = ln.end + if (ln.terminated) 1 else 0
                continue
            }

            val row = isTableRow(trimmed)
            val separator = isTableSeparator(trimmed)
            when {
                tableStart < 0 && row -> {
                    tableStart = ln.start
                    tableSeparatorSeen = false
                }
                tableStart >= 0 && !tableSeparatorSeen && separator -> {
                    tableSeparatorSeen = true
                    tableSeparatorStart = ln.start
                }
                tableStart >= 0 && (row || separator) -> Unit
                else -> {
                    tableStart = -1
                    tableSeparatorSeen = false
                }
            }
        }

        val last = lines.last()

        // 1. Inside an unclosed code fence → close it for the preview.
        if (fence != null) {
            val opener = fenceLine
            if (opener != null && opener.start == last.start && !last.terminated) {
                // The fence opener itself is still being typed — show nothing of it yet.
                return trimTrailing(t.substring(0, opener.start))
            }
            val newline = if (t.endsWith("\n")) "" else "\n"
            return t + newline + fence
        }

        // 2. A trailing 1–2 backtick/tildes fragment is a marker being typed: hide it.
        if (!last.terminated) {
            val partial = partialFenceFragment(last.text)
            if (partial != null) return trimTrailing(t.substring(0, last.start + partial))
        }

        // 3. Half-typed table.
        if (tableStart >= 0) {
            if (!tableSeparatorSeen) return trimTrailing(t.substring(0, tableStart))
            // The separator row itself may still be arriving.
            if (!last.terminated && last.start == tableSeparatorStart) {
                return trimTrailing(t.substring(0, tableStart))
            }
            if (!last.terminated && !last.text.trimEnd().endsWith("|")) {
                return trimTrailing(t.substring(0, last.start))
            }
        }

        // 4. Inline markers of the trailing block.
        if (tableStart < 0) {
            val block = t.substring(blockStart)
            val (hidden, closers) = balanceInline(block)
            if (hidden == 0 && closers.isEmpty()) return t
            return trimTrailing(t.substring(0, t.length - hidden)) + closers
        }

        return t
    }

    fun finalize(text: String): String {
        if (text.isEmpty()) return text
        val t = dropIncompleteSurrogateTail(normalizeHeadings(text))
        val lines = lineIndex(t)
        var fence: String? = null
        for (ln in lines) {
            val trimmed = ln.text.trim()
            val marker = fenceMarker(trimmed)
            if (fence == null && marker != null && marker.length >= 3) {
                fence = marker
            } else if (fence != null && marker != null && marker.length >= fence.length && marker[0] == fence[0]) {
                fence = null
            }
        }
        val last = lines.lastOrNull()
        if (fence == null && last != null && !last.terminated) {
            val fragment = partialFenceFragment(last.text)
            if (fragment != null) return trimTrailing(t.substring(0, last.start + fragment))
        }
        return if (fence == null) t else t + if (t.endsWith("\n")) "" else "\n"
    }

    /** «###Текст» без пробела — не заголовок по CommonMark; модели так пишут. Чиним молча. */
    private val headingRe = Regex("^(#{1,6})(?=\\S)")
    // «текст ### Заголовок» посреди строки — заголовок только с начала строки.
    private val inlineHeadingRe = Regex("([^\\s#`])\\s+(#{1,6}\\s+\\S)")
    internal fun normalizeHeadings(text: String): String {
        if (!text.contains('#')) return text
        var fence: String? = null
        var lastEnd = 0
        var sb: StringBuilder? = null
        for (ln in lineIndex(text)) {
            val trimmed = ln.text.trim()
            val marker = fenceMarker(trimmed)
            if (fence == null && marker != null && marker.length >= 3) fence = marker
            else if (fence != null && marker != null && marker.length >= fence.length && marker[0] == fence[0]) fence = null
            if (fence == null) {
                var fixed = headingRe.replace(ln.text, "$1 ")
                fixed = inlineHeadingRe.replace(fixed, "$1\n\n$2")
                // заголовок вплотную к абзацу — Markwon не даёт отступа сверху; просим пустую строку.
                if (fixed.startsWith("#") && ln.start > 0 &&
                    !text.substring(0, ln.start).endsWith("\n\n")) fixed = "\n" + fixed
                if (fixed != ln.text) {
                    if (sb == null) sb = StringBuilder()
                    sb.append(text, lastEnd, ln.start).append(fixed)
                    lastEnd = ln.start + ln.text.length
                }
            }
        }
        return sb?.append(text, lastEnd, text.length)?.toString() ?: text
    }

    // --- line helpers -------------------------------------------------------

    internal data class LineIndex(val start: Int, val end: Int, val text: String, val terminated: Boolean)

    private fun lineIndex(text: String): List<LineIndex> {
        val out = ArrayList<LineIndex>(16)
        var start = 0
        var i = 0
        while (i < text.length) {
            if (text[i] == '\n') {
                out += LineIndex(start, i, text.substring(start, i), true)
                start = i + 1
            }
            i++
        }
        if (start < text.length) out += LineIndex(start, text.length, text.substring(start), false)
        return out
    }

    /** The run of leading ``` or ~~~ of a line, if the line starts with one. */
    private fun fenceMarker(trimmed: String): String? {
        if (trimmed.isEmpty()) return null
        val c = trimmed[0]
        if (c != '`' && c != '~') return null
        var n = 0
        while (n < trimmed.length && trimmed[n] == c) n++
        return trimmed.substring(0, n)
    }

    /**
     * Offset where a trailing, still-unfinished fence marker begins
     * (`` ` `` or ``` `` ``` — three or more means it is already a real fence),
     * or null when the last line is not such a fragment.
     */
    private fun partialFenceFragment(line: String): Int? {
        val trimmedEnd = line.trimEnd()
        if (trimmedEnd.isEmpty()) return null
        val lastChar = trimmedEnd.last()
        if (lastChar != '`' && lastChar != '~') return null
        var n = 0
        var i = trimmedEnd.length - 1
        while (i >= 0 && trimmedEnd[i] == lastChar) {
            n++
            i--
        }
        if (n >= 3) return null
        // Only treat it as a fence fragment when the backticks are the whole tail
        // of the line (otherwise it is inline code, handled by the balancer).
        val before = trimmedEnd.substring(0, i + 1)
        if (before.isNotEmpty() && !before.endsWith(" ") && !before.endsWith("\t")) return null
        return i + 1
    }

    private fun isTableRow(trimmed: String): Boolean =
        trimmed.startsWith("|") && trimmed.length > 1

    private fun isTableSeparator(trimmed: String): Boolean {
        val body = trimmed.trim('|').trim()
        if (body.isEmpty()) return false
        val cells = body.split('|')
        if (cells.isEmpty()) return false
        return cells.all { cell ->
            val c = cell.trim()
            c.isNotEmpty() && c.all { it == '-' || it == ':' || it == ' ' } && c.contains('-')
        }
    }

    // --- inline balancing ---------------------------------------------------

    /**
     * Returns `hiddenChars to suffix`: how much of the tail to drop and which
     * closing markers to append so the preview renders as intended.
     */
    internal fun balanceInline(block: String): Pair<Int, String> {
        var cut = block.length
        var hidden = 0

        // Incomplete link/image: hide from the opening bracket.
        val linkCut = incompleteLinkStart(block)
        if (linkCut != null) {
            cut = linkCut
            hidden = block.length - linkCut
        }
        val tail = block.substring(0, cut)

        val closers = StringBuilder()
        // Inline code: a trailing run of backticks is hidden, an odd count is closed.
        val ticks = countInlineTicks(tail)
        if (ticks.trailingRun > 0) {
            cut -= ticks.trailingRun
            hidden += ticks.trailingRun
        } else if (ticks.total % 2 == 1) {
            closers.append('`')
        }

        val visible = tail.substring(0, tail.length - ticks.trailingRun)
        val stripped = stripInlineCode(visible)

        val bold = countOccurrences(stripped, "**")
        if (bold % 2 == 1) closers.append("**")
        val singleStars = countSingleStars(stripped)
        if (singleStars % 2 == 1) closers.append('*')
        val strike = countOccurrences(stripped, "~~")
        if (strike % 2 == 1) closers.append("~~")

        return hidden to closers.toString()
    }

    private data class TickCount(val total: Int, val trailingRun: Int)

    private fun countInlineTicks(tail: String): TickCount {
        var total = 0
        for (c in tail) if (c == '`') total++
        var run = 0
        var i = tail.length - 1
        while (i >= 0 && tail[i] == '`') {
            run++
            i--
        }
        // A run of 3+ is a fence, not inline code — never touch it here.
        val trailing = if (run in 1..2) run else 0
        return TickCount(total - if (trailing > 0) trailing else 0, trailing)
    }

    /** Removes paired inline-code spans so their content is not counted as emphasis. */
    private fun stripInlineCode(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '`') {
                val close = text.indexOf('`', i + 1)
                if (close > i) {
                    i = close + 1
                    continue
                }
            }
            out.append(c)
            i++
        }
        return out.toString()
    }

    private fun countOccurrences(text: String, token: String): Int {
        var count = 0
        var i = 0
        while (true) {
            val at = text.indexOf(token, i)
            if (at < 0) break
            count++
            i = at + token.length
        }
        return count
    }

    /** Single `*` emphasis markers, ignoring `**` pairs and list bullets. */
    private fun countSingleStars(text: String): Int {
        var count = 0
        var i = 0
        var atLineStart = true
        while (i < text.length) {
            val c = text[i]
            when {
                c == '\n' -> {
                    atLineStart = true
                    i++
                }
                c == ' ' || c == '\t' -> {
                    i++
                }
                c == '*' -> {
                    if (i + 1 < text.length && text[i + 1] == '*') {
                        i += 2
                        atLineStart = false
                        continue
                    }
                    val next = if (i + 1 < text.length) text[i + 1] else ' '
                    val isBullet = atLineStart && (next == ' ' || next == '\t' || i + 1 >= text.length)
                    if (!isBullet) count++
                    atLineStart = false
                    i++
                }
                else -> {
                    atLineStart = false
                    i++
                }
            }
        }
        return count
    }

    private fun incompleteLinkStart(block: String): Int? {
        val open = block.lastIndexOf('[')
        if (open < 0) return null
        val rest = block.substring(open)
        if (!rest.contains(']')) return open
        val after = rest.substring(rest.indexOf(']') + 1)
        if (after.startsWith("(") && !after.contains(')')) return open
        return null
    }

    // --- misc ---------------------------------------------------------------

    /** Drops a trailing high surrogate whose low half has not arrived yet. */
    private fun dropIncompleteSurrogateTail(text: String): String =
        if (text.isNotEmpty() && text.last().isHighSurrogate()) text.substring(0, text.length - 1) else text

    private fun trimTrailing(text: String): String {
        var end = text.length
        while (end > 0 && (text[end - 1] == ' ' || text[end - 1] == '\n' || text[end - 1] == '\t' || text[end - 1] == '\r')) end--
        return text.substring(0, end)
    }
}
