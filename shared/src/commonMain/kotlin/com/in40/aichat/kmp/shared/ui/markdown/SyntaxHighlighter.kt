package com.in40.aichat.kmp.shared.ui.markdown

/**
 * Small dependency-free syntax highlighter for fenced code blocks.
 *
 * Prism4j (the usual Markwon companion) needs a build-time grammar bundler and
 * ships grammars for a fixed language list; for the MVP a token-colouring pass
 * over the most common languages is enough, it is pure Kotlin (unit-testable) and
 * it costs zero APK size. See README «Выбор markdown-библиотеки».
 */
enum class TokenKind { PLAIN, KEYWORD, STRING, CHAR, NUMBER, COMMENT, ANNOTATION, TYPE, FUNCTION, BOOLEAN }

data class CodeToken(val text: String, val kind: TokenKind)

object SyntaxHighlighter {

    private data class Spec(
        val name: String,
        val keywords: Set<String>,
        val literals: Set<String> = setOf("true", "false", "null"),
        val lineComment: List<String> = emptyList(),
        val blockComment: Pair<String, String>? = null,
        val tripleQuotes: Boolean = false,
    )

    private val cLike = listOf("//")
    private val cBlock = "/*" to "*/"

    private val specs: Map<String, Spec> = listOf(
        Spec(
            "kotlin",
            setOf(
                "package", "import", "class", "interface", "object", "fun", "val", "var", "if", "else",
                "when", "while", "for", "do", "return", "break", "continue", "try", "catch", "finally",
                "throw", "suspend", "private", "internal", "public", "protected", "override", "open",
                "sealed", "data", "enum", "is", "as", "in", "out", "by", "init", "companion", "lateinit",
                "vararg", "noinline", "crossinline", "reified", "operator", "inline", "abstract", "const",
            ),
            literals = setOf("true", "false", "null"),
            lineComment = cLike, blockComment = cBlock, tripleQuotes = true,
        ),
        Spec(
            "java",
            setOf(
                "package", "import", "class", "interface", "enum", "extends", "implements", "public",
                "private", "protected", "static", "final", "void", "int", "long", "double", "float",
                "boolean", "char", "byte", "short", "new", "if", "else", "while", "for", "do", "switch",
                "case", "break", "continue", "return", "try", "catch", "finally", "throw", "throws",
                "this", "super", "instanceof", "record", "var",
            ),
            lineComment = cLike, blockComment = cBlock,
        ),
        Spec(
            "python",
            setOf(
                "def", "class", "return", "if", "elif", "else", "for", "while", "break", "continue",
                "import", "from", "as", "with", "try", "except", "finally", "raise", "lambda", "yield",
                "global", "nonlocal", "pass", "assert", "del", "in", "is", "not", "and", "or", "async",
                "await", "match", "case",
            ),
            literals = setOf("True", "False", "None"),
            lineComment = listOf("#"), tripleQuotes = true,
        ),
        Spec(
            "javascript",
            setOf(
                "const", "let", "var", "function", "return", "if", "else", "for", "while", "do",
                "switch", "case", "break", "continue", "class", "extends", "new", "delete", "typeof",
                "instanceof", "in", "of", "try", "catch", "finally", "throw", "async", "await",
                "yield", "import", "export", "default", "from", "this", "super", "static", "get", "set",
            ),
            literals = setOf("true", "false", "null", "undefined", "NaN"),
            lineComment = cLike, blockComment = cBlock,
        ),
        Spec(
            "go",
            setOf(
                "package", "import", "func", "var", "const", "type", "struct", "interface", "map",
                "chan", "go", "defer", "return", "if", "else", "for", "range", "switch", "case",
                "default", "break", "continue", "select", "fallthrough",
            ),
            literals = setOf("true", "false", "nil", "iota"),
            lineComment = cLike, blockComment = cBlock,
        ),
        Spec(
            "rust",
            setOf(
                "fn", "let", "mut", "const", "static", "struct", "enum", "impl", "trait", "pub",
                "use", "mod", "match", "if", "else", "loop", "while", "for", "in", "return", "break",
                "continue", "unsafe", "async", "await", "move", "where", "as", "dyn", "crate", "self",
            ),
            literals = setOf("true", "false", "Some", "None", "Ok", "Err"),
            lineComment = cLike, blockComment = cBlock,
        ),
        Spec(
            "sql",
            setOf(
                "select", "from", "where", "insert", "into", "values", "update", "set", "delete",
                "create", "table", "alter", "drop", "join", "left", "right", "inner", "outer", "on",
                "group", "by", "order", "having", "limit", "offset", "as", "and", "or", "not", "null",
                "primary", "key", "foreign", "references", "index", "distinct", "case", "when", "then",
                "else", "end", "union", "all", "exists", "between", "like", "in",
            ),
            literals = setOf("NULL", "TRUE", "FALSE"),
            lineComment = listOf("--"), blockComment = cBlock,
        ),
        Spec(
            "bash",
            setOf(
                "if", "then", "else", "elif", "fi", "for", "while", "until", "do", "done", "case",
                "esac", "function", "return", "local", "export", "set", "unset", "echo", "exit",
                "source", "break", "continue", "in",
            ),
            literals = setOf("true", "false"),
            lineComment = listOf("#"),
        ),
        Spec("json", emptySet(), literals = setOf("true", "false", "null")),
        Spec(
            "yaml",
            emptySet(),
            literals = setOf("true", "false", "null", "yes", "no"),
            lineComment = listOf("#"),
        ),
        Spec(
            "cpp",
            setOf(
                "auto", "bool", "char", "class", "const", "constexpr", "double", "enum", "explicit",
                "float", "for", "if", "else", "int", "long", "namespace", "new", "private", "protected",
                "public", "return", "short", "static", "struct", "switch", "template", "this", "throw",
                "try", "catch", "using", "typedef", "virtual", "void", "while", "size_t", "nullptr",
            ),
            lineComment = cLike, blockComment = cBlock,
        ),
        Spec(
            "swift",
            setOf(
                "import", "func", "var", "let", "class", "struct", "enum", "protocol", "extension",
                "if", "else", "guard", "switch", "case", "for", "while", "repeat", "return", "break",
                "continue", "init", "deinit", "self", "super", "throws", "try", "catch", "do", "async",
                "await", "public", "private", "fileprivate", "internal", "override", "mutating", "static",
            ),
            literals = setOf("true", "false", "nil"),
            lineComment = cLike, blockComment = cBlock,
        ),
    ).associateBy { it.name }

    private val aliases = mapOf(
        "kt" to "kotlin", "kts" to "kotlin", "py" to "python", "python3" to "python",
        "js" to "javascript", "jsx" to "javascript", "ts" to "javascript", "tsx" to "javascript", "sh" to "bash", "shell" to "bash", "zsh" to "bash",
        "console" to "bash", "c" to "cpp", "c++" to "cpp", "hpp" to "cpp", "golang" to "go",
        "yml" to "yaml", "jsonc" to "json", "md" to "markdown", "text" to "text",
    )

    /** Canonical language id for a fence info string, or null when unknown. */
    fun normalize(language: String?): String? {
        val raw = language?.trim()?.lowercase()?.takeWhile { it.isLetterOrDigit() || it in "+#-" }
        if (raw.isNullOrBlank()) return null
        val mapped = aliases[raw] ?: raw
        return if (mapped == "text" || mapped == "plaintext") null else mapped
    }

    fun isSupported(language: String?): Boolean = normalize(language)?.let { specs.containsKey(it) } == true

    fun highlight(code: String, language: String?): List<CodeToken> {
        if (code.isEmpty()) return emptyList()
        val spec = normalize(language)?.let { specs[it] }
        if (spec == null) return listOf(CodeToken(code, TokenKind.PLAIN))

        val out = ArrayList<CodeToken>(32)
        val plain = StringBuilder()

        fun flushPlain() {
            if (plain.isNotEmpty()) {
                out += CodeToken(plain.toString(), TokenKind.PLAIN)
                plain.setLength(0)
            }
        }

        var i = 0
        while (i < code.length) {
            val c = code[i]

            val commentMark = spec.lineComment.firstOrNull { code.startsWith(it, i) }
            if (commentMark != null) {
                val end = code.indexOf('\n', i).let { if (it < 0) code.length else it }
                flushPlain()
                out += CodeToken(code.substring(i, end), TokenKind.COMMENT)
                i = end
                continue
            }

            val block = spec.blockComment
            if (block != null && code.startsWith(block.first, i)) {
                val end = code.indexOf(block.second, i + block.first.length)
                    .let { if (it < 0) code.length else it + block.second.length }
                flushPlain()
                out += CodeToken(code.substring(i, end), TokenKind.COMMENT)
                i = end
                continue
            }

            if (spec.tripleQuotes && code.startsWith("\"\"\"", i)) {
                val end = code.indexOf("\"\"\"", i + 3).let { if (it < 0) code.length else it + 3 }
                flushPlain()
                out += CodeToken(code.substring(i, end), TokenKind.STRING)
                i = end
                continue
            }

            if (c == '"' || c == '\'' || c == '`') {
                val end = scanString(code, i, c)
                flushPlain()
                out += CodeToken(code.substring(i, end), if (c == '\'') TokenKind.CHAR else TokenKind.STRING)
                i = end
                continue
            }

            if (c.isDigit()) {
                var end = i
                while (end < code.length && (code[end].isLetterOrDigit() || code[end] == '.' || code[end] == '_')) end++
                flushPlain()
                out += CodeToken(code.substring(i, end), TokenKind.NUMBER)
                i = end
                continue
            }

            if (c == '@' && i + 1 < code.length && (code[i + 1].isLetter() || code[i + 1] == '_')) {
                var end = i + 1
                while (end < code.length && (code[end].isLetterOrDigit() || code[end] == '_')) end++
                flushPlain()
                out += CodeToken(code.substring(i, end), TokenKind.ANNOTATION)
                i = end
                continue
            }

            if (c.isLetter() || c == '_') {
                var end = i
                while (end < code.length && (code[end].isLetterOrDigit() || code[end] == '_' || code[end] == '$')) end++
                val word = code.substring(i, end)
                val kind = when {
                    spec.keywords.contains(word) -> TokenKind.KEYWORD
                    spec.literals.contains(word) -> TokenKind.BOOLEAN
                    word[0].isUpperCase() -> TokenKind.TYPE
                    end < code.length && code[end] == '(' -> TokenKind.FUNCTION
                    else -> TokenKind.PLAIN
                }
                if (kind == TokenKind.PLAIN) {
                    plain.append(word)
                } else {
                    flushPlain()
                    out += CodeToken(word, kind)
                }
                i = end
                continue
            }

            plain.append(c)
            i++
        }
        flushPlain()
        return out
    }

    private fun scanString(code: String, start: Int, quote: Char): Int {
        var i = start + 1
        while (i < code.length) {
            val c = code[i]
            when {
                c == '\\' -> i += 2
                c == quote -> return i + 1
                c == '\n' -> return i
                else -> i++
            }
        }
        return code.length
    }

    /** Convenience for tests and for the UI: the plain text of a token list. */
    fun plainText(tokens: List<CodeToken>): String = tokens.joinToString("") { it.text }
}
