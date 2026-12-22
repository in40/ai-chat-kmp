package com.in40.aichat.kmp.shared.ui.markdown

/**
 * Accumulates streamed tokens and exposes a renderable preview.
 *
 * The UI appends every SSE delta and re-renders [preview]; when the stream ends,
 * [finalize] produces the text that is stored in the database (TZ §2.1).
 */
class StreamingMarkdownBuffer {

    private val sb = StringBuilder()
    private var cachedPreview: String? = null

    val length: Int get() = sb.length

    fun isEmpty(): Boolean = sb.isEmpty()

    /** Appends a token and returns the sanitized text to render. */
    fun append(chunk: String): String {
        if (chunk.isEmpty()) return preview()
        sb.append(chunk)
        cachedPreview = null
        return preview()
    }

    fun append(char: Char): String = append(char.toString())

    /** Sanitized text for rendering; stable between appends. */
    fun preview(): String =
        cachedPreview ?: MarkdownSanitizer.preview(sb.toString()).also { cachedPreview = it }

    /** Exactly what arrived, for debugging and for the raw copy action. */
    fun raw(): String = sb.toString()

    /** Text to persist and render as the final message. */
    fun finalize(): String = MarkdownSanitizer.finalize(sb.toString())

    fun reset() {
        sb.setLength(0)
        cachedPreview = null
    }
}
