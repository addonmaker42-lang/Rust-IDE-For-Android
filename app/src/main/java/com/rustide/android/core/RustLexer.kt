package com.rustide.android.core

enum class TokenKind {
    Keyword, Type, Constant, Function, Macro, Str, Char, Lifetime, Number, Comment, DocComment, Attribute
}

data class Token(val start: Int, val end: Int, val kind: TokenKind)

/**
 * Tokenizer Rust ringan untuk syntax highlighting. Hanya token yang perlu diwarnai yang
 * dikembalikan (identifier biasa dan tanda baca dilewati). Murni Kotlin, tanpa dependensi Android.
 */
object RustLexer {
    private val KEYWORDS = setOf(
        "as", "async", "await", "break", "const", "continue", "crate", "dyn", "else", "enum", "extern",
        "false", "fn", "for", "if", "impl", "in", "let", "loop", "match", "mod", "move", "mut", "pub",
        "ref", "return", "self", "Self", "static", "struct", "super", "trait", "true", "type", "unsafe",
        "use", "where", "while",
    )
    private val PRIMITIVES = setOf(
        "i8", "i16", "i32", "i64", "i128", "isize", "u8", "u16", "u32", "u64", "u128", "usize",
        "f32", "f64", "bool", "char", "str",
    )

    fun tokenize(s: String): List<Token> {
        val out = ArrayList<Token>()
        val n = s.length
        var i = 0
        var prevWord = ""
        while (i < n) {
            val c = s[i]
            val next = if (i + 1 < n) s[i + 1] else '\u0000'
            when {
                c == '/' && next == '/' -> {
                    val nl = s.indexOf('\n', i)
                    val end = if (nl < 0) n else nl
                    val doc = (s.startsWith("///", i) && !s.startsWith("////", i)) || s.startsWith("//!", i)
                    out += Token(i, end, if (doc) TokenKind.DocComment else TokenKind.Comment)
                    i = end
                }
                c == '/' && next == '*' -> {
                    var depth = 1
                    var j = i + 2
                    while (j < n && depth > 0) {
                        when {
                            s.startsWith("/*", j) -> { depth++; j += 2 }
                            s.startsWith("*/", j) -> { depth--; j += 2 }
                            else -> j++
                        }
                    }
                    out += Token(i, j, TokenKind.Comment)
                    i = j
                }
                c == '"' -> {
                    val end = scanString(s, i + 1)
                    out += Token(i, end, TokenKind.Str)
                    i = end
                }
                c == '\'' -> {
                    val end = charLiteralEnd(s, i)
                    if (end > 0) {
                        out += Token(i, end, TokenKind.Char)
                        i = end
                    } else if (next.isLetter() || next == '_') {
                        var j = i + 2
                        while (j < n && (s[j].isLetterOrDigit() || s[j] == '_')) j++
                        out += Token(i, j, TokenKind.Lifetime)
                        i = j
                    } else {
                        i++
                    }
                }
                c == '#' && (next == '[' || (next == '!' && i + 2 < n && s[i + 2] == '[')) -> {
                    val end = scanAttribute(s, if (next == '[') i + 1 else i + 2)
                    out += Token(i, end, TokenKind.Attribute)
                    i = end
                }
                c.isDigit() -> {
                    val end = scanNumber(s, i)
                    out += Token(i, end, TokenKind.Number)
                    i = end
                }
                c.isLetter() || c == '_' -> {
                    var j = i + 1
                    while (j < n && (s[j].isLetterOrDigit() || s[j] == '_')) j++
                    val word = s.substring(i, j)
                    val after = if (j < n) s[j] else '\u0000'
                    when {
                        (word == "r" || word == "br") && (after == '"' || after == '#') && isRawStringStart(s, j) -> {
                            val end = scanRawString(s, j)
                            out += Token(i, end, TokenKind.Str)
                            i = end
                        }
                        (word == "b" || word == "c") && after == '"' -> {
                            val end = scanString(s, j + 1)
                            out += Token(i, end, TokenKind.Str)
                            i = end
                        }
                        word == "b" && after == '\'' && charLiteralEnd(s, j) > 0 -> {
                            val end = charLiteralEnd(s, j)
                            out += Token(i, end, TokenKind.Char)
                            i = end
                        }
                        else -> {
                            var end = j
                            val kind: TokenKind? = when {
                                after == '!' && !(j + 1 < n && s[j + 1] == '=') -> { end = j + 1; TokenKind.Macro }
                                word in KEYWORDS -> TokenKind.Keyword
                                word in PRIMITIVES -> TokenKind.Type
                                prevWord == "fn" -> TokenKind.Function
                                word[0].isUpperCase() ->
                                    if (word.length > 1 && word.all { it.isUpperCase() || it.isDigit() || it == '_' }) TokenKind.Constant
                                    else TokenKind.Type
                                after == '(' -> TokenKind.Function
                                else -> null
                            }
                            if (kind != null) out += Token(i, end, kind)
                            prevWord = word
                            i = end
                        }
                    }
                }
                else -> i++
            }
        }
        return out
    }

    private fun scanString(s: String, from: Int): Int {
        var j = from
        while (j < s.length) {
            when (s[j]) {
                '\\' -> j += 2
                '"' -> return j + 1
                else -> j++
            }
        }
        return s.length
    }

    private fun isRawStringStart(s: String, from: Int): Boolean {
        var j = from
        while (j < s.length && s[j] == '#') j++
        return j < s.length && s[j] == '"'
    }

    private fun scanRawString(s: String, from: Int): Int {
        var j = from
        var hashes = 0
        while (s[j] == '#') { hashes++; j++ }
        val close = "\"" + "#".repeat(hashes)
        val idx = s.indexOf(close, j + 1)
        return if (idx < 0) s.length else idx + close.length
    }

    /** Indeks akhir (eksklusif) literal char yang diawali tanda kutip di [q], atau -1 bila bukan char. */
    private fun charLiteralEnd(s: String, q: Int): Int {
        val n = s.length
        if (q + 1 >= n) return -1
        val c1 = s[q + 1]
        if (c1 == '\\') {
            var j = q + 3
            val limit = minOf(n, q + 14)
            while (j < limit && s[j] != '\'' && s[j] != '\n') j++
            return if (j < n && s[j] == '\'') j + 1 else -1
        }
        if (c1 == '\'' || c1 == '\n') return -1
        val width = if (Character.isHighSurrogate(c1) && q + 2 < n) 2 else 1
        return if (q + 1 + width < n && s[q + 1 + width] == '\'') q + 2 + width else -1
    }

    private fun scanAttribute(s: String, bracketIdx: Int): Int {
        var depth = 0
        var j = bracketIdx
        while (j < s.length) {
            when (s[j]) {
                '[' -> depth++
                ']' -> { depth--; if (depth == 0) return j + 1 }
                '"' -> { j = scanString(s, j + 1); continue }
            }
            j++
        }
        return s.length
    }

    private fun scanNumber(s: String, i: Int): Int {
        val n = s.length
        var j = i
        if (s[i] == '0' && i + 1 < n && s[i + 1] in "xXbBoO") {
            j = i + 2
            while (j < n && (s[j].isLetterOrDigit() || s[j] == '_')) j++
            return j
        }
        while (j < n && (s[j].isDigit() || s[j] == '_')) j++
        if (j + 1 < n && s[j] == '.' && s[j + 1].isDigit()) {
            j++
            while (j < n && (s[j].isDigit() || s[j] == '_')) j++
        } else if (j < n && s[j] == '.' && !(j + 1 < n && (s[j + 1] == '.' || s[j + 1].isLetter() || s[j + 1] == '_'))) {
            j++
        }
        if (j < n && (s[j] == 'e' || s[j] == 'E')) {
            var k = j + 1
            if (k < n && (s[k] == '+' || s[k] == '-')) k++
            if (k < n && s[k].isDigit()) {
                j = k
                while (j < n && (s[j].isDigit() || s[j] == '_')) j++
            }
        }
        while (j < n && (s[j].isLetterOrDigit() || s[j] == '_')) j++
        return j
    }
}
