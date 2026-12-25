package com.in40.aichat.kmp.shared.ui.markdown

/**
 * Splits markdown into prose and fenced code blocks.
 *
 * Code blocks are rendered by Compose (monospace background, language label,
 * «копировать» button), everything else goes to the markdown renderer — so the
 * fence scanner has to be exact, including the unclosed fence of a live stream.
 */
sealed interface MdSegment {
    data class Prose(val text: String) : MdSegment
    data class Code(val language: String?, val code: String, val complete: Boolean) : MdSegment
}

/** A segment plus its offsets in the source document (used by [MarkdownSegmentCache]). */
data class RangedSegment(val segment: MdSegment, val start: Int, val end: Int)

object MarkdownSegmenter {

    fun split(text: String): List<MdSegment> = splitRanged(text).map { it.segment }

    /** Всё, кроме последнего (ещё печатающегося) сегмента — для живого рендера при стриминге. */
    fun completedPrefix(text: String): String {
        val segs = splitRanged(text)
        return if (segs.size <= 1) "" else text.substring(0, segs.last().start)
    }

    fun splitRanged(text: String): List<RangedSegment> {
        val out = ArrayList<RangedSegment>(4)
        if (text.isEmpty()) return out
        val lines = lineIndex(text)
        var proseStart = 0

        fun flushProse(upto: Int) {
            if (upto > proseStart) {
                // Split prose into blocks at blank lines: a table/list/heading is
                // one block. The streaming cache can only reuse segments that end
                // before the changed tail — with one giant prose segment nothing
                // was ever reused and every token re-rendered (and re-jumped) all
                // tables above. Per-block segments keep finished blocks stable.
                var blockStart = proseStart
                for (ln in lines) {
                    if (ln.start < proseStart) continue
                    if (ln.start >= upto) break
                    if (ln.text.isBlank()) {
                        if (ln.start > blockStart) {
                            val body = text.substring(blockStart, ln.start).trim('\n')
                            if (body.isNotBlank()) {
                                out += RangedSegment(MdSegment.Prose(body), blockStart, ln.start)
                            }
                        }
                        blockStart = ln.end + 1
                    }
                }
                if (upto > blockStart) {
                    val body = text.substring(blockStart, upto).trim('\n')
                    if (body.isNotBlank()) {
                        out += RangedSegment(MdSegment.Prose(body), blockStart, upto)
                    }
                }
            }
            proseStart = upto
        }

        var idx = 0
        while (idx < lines.size) {
            val ln = lines[idx]
            val trimmed = ln.text.trim()
            val marker = fenceMarker(trimmed)
            if (marker == null || marker.length < 3) {
                idx++
                continue
            }
            val language = trimmed.substring(marker.length).trim().split(' ').firstOrNull()
                ?.takeIf { it.isNotBlank() }

            var closeIdx = -1
            var j = idx + 1
            while (j < lines.size) {
                val candidate = lines[j].text.trim()
                if (candidate.isNotEmpty() && candidate.all { it == marker[0] } && candidate.length >= marker.length) {
                    closeIdx = j
                    break
                }
                j++
            }

            flushProse(ln.start)

            val bodyStart = if (ln.terminated) ln.end + 1 else ln.end
            val closed = closeIdx >= 0
            val bodyEnd = if (closed) lines[closeIdx].start else text.length
            val code = text.substring(bodyStart.coerceAtMost(bodyEnd), bodyEnd).removeSuffix("\n")
            out += RangedSegment(MdSegment.Code(language, code, closed), ln.start, if (closed) lines[closeIdx].end else text.length)

            proseStart = if (closed) lines[closeIdx].end else text.length
            idx = if (closed) closeIdx + 1 else lines.size
        }
        flushProse(text.length)
        return out
    }

    private data class Line(val start: Int, val end: Int, val text: String, val terminated: Boolean)

    private fun lineIndex(text: String): List<Line> {
        val out = ArrayList<Line>(16)
        var start = 0
        var i = 0
        while (i < text.length) {
            if (text[i] == '\n') {
                out += Line(start, i, text.substring(start, i), true)
                start = i + 1
            }
            i++
        }
        if (start < text.length) out += Line(start, text.length, text.substring(start), false)
        return out
    }

    private fun fenceMarker(trimmed: String): String? {
        if (trimmed.isEmpty()) return null
        val c = trimmed[0]
        if (c != '`' && c != '~') return null
        var n = 0
        while (n < trimmed.length && trimmed[n] == c) n++
        return trimmed.substring(0, n)
    }
}

/**
 * Incremental re-segmentation.
 *
 * Streaming re-renders the whole message on every token. Segments that end before
 * the changed tail are reused instead of being parsed again — this is what keeps a
 * 500-token stream cheap (see the spike numbers in README.md).
 */
class MarkdownSegmentCache {

    private var source: String = ""
    private var segments: List<RangedSegment> = emptyList()

    /** Number of segments reused from the previous pass (measured by the spike test). */
    var reusedSegments: Int = 0
        private set

    var passes: Int = 0
        private set

    fun split(text: String): List<MdSegment> = splitRanged(text).map { it.segment }

    fun splitRanged(text: String): List<RangedSegment> {
        passes++
        val common = commonPrefixLength(source, text)
        // The last segment of the previous pass can always grow (prose continues,
        // a code block continues), so only earlier segments may be reused.
        var keep = 0
        while (keep < segments.size - 1 && segments[keep].end <= common) keep++
        reusedSegments = keep

        val kept = if (keep > 0) segments.subList(0, keep).toList() else emptyList()
        val from = kept.lastOrNull()?.end ?: 0
        val rest = MarkdownSegmenter.splitRanged(text.substring(from))
            .map { it.copy(start = it.start + from, end = it.end + from) }

        val result = if (kept.isEmpty()) rest else kept + rest
        source = text
        segments = result
        return result
    }

    fun reset() {
        source = ""
        segments = emptyList()
        reusedSegments = 0
        passes = 0
    }

    private fun commonPrefixLength(a: String, b: String): Int {
        val limit = minOf(a.length, b.length)
        var i = 0
        while (i < limit && a[i] == b[i]) i++
        return i
    }
}
