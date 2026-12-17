package com.rustide.android.core

/**
 * Perilaku editor kode: auto-indent, auto-pair, overtype, dan hapus pasangan.
 * Murni string/int agar mudah diuji tanpa Compose.
 */
object AutoEdit {
    class Result(val text: String, val cursor: Int)

    private const val INDENT = "    "
    private val OPEN_TO_CLOSE = mapOf('(' to ')', '[' to ']', '{' to '}')
    private val CLOSERS = setOf(')', ']', '}', '"')

    /**
     * Mengembalikan teks pengganti bila perubahan [oldText] -> [newText] adalah satu karakter
     * yang diketik atau dihapus dan layak diproses; `null` bila perubahan dibiarkan apa adanya.
     */
    fun process(oldText: String, oldCursor: Int, oldCollapsed: Boolean, newText: String, newCursor: Int): Result? {
        if (!oldCollapsed || oldCursor !in 0..oldText.length) return null

        if (newText.length == oldText.length + 1 && newCursor == oldCursor + 1 && isInsertionAt(oldText, newText, oldCursor)) {
            return onTyped(oldText, oldCursor, newText[oldCursor])
        }

        if (newText.length == oldText.length - 1 && newCursor == oldCursor - 1 && oldCursor > 0 &&
            isDeletionAt(oldText, newText, oldCursor - 1)
        ) {
            val open = oldText[oldCursor - 1]
            val expected = if (open == '"') '"' else OPEN_TO_CLOSE[open]
            if (expected != null && oldText.getOrNull(oldCursor) == expected) {
                return Result(oldText.removeRange(oldCursor - 1, oldCursor + 1), oldCursor - 1)
            }
        }
        return null
    }

    private fun isInsertionAt(old: String, new: String, pos: Int): Boolean =
        new.regionMatches(0, old, 0, pos) && new.regionMatches(pos + 1, old, pos, old.length - pos)

    private fun isDeletionAt(old: String, new: String, pos: Int): Boolean =
        new.regionMatches(0, old, 0, pos) && new.regionMatches(pos, old, pos + 1, old.length - pos - 1)

    private fun onTyped(old: String, cur: Int, ch: Char): Result? {
        val before = old.getOrNull(cur - 1)
        val after = old.getOrNull(cur)
        return when {
            ch == '\n' -> newline(old, cur, before, after)
            ch in CLOSERS && after == ch -> Result(old, cur + 1)
            ch == '}' -> dedentClosingBrace(old, cur)
            ch in OPEN_TO_CLOSE && canPairBefore(after) -> pair(old, cur, ch, OPEN_TO_CLOSE.getValue(ch))
            ch == '"' && canPairBefore(after) && !(before != null && (before.isLetterOrDigit() || before == '\\' || before == '"')) ->
                pair(old, cur, '"', '"')
            else -> null
        }
    }

    private fun canPairBefore(after: Char?): Boolean =
        after == null || after.isWhitespace() || after == ')' || after == ']' || after == '}' || after == ',' || after == ';'

    private fun pair(old: String, cur: Int, open: Char, close: Char): Result =
        Result(old.substring(0, cur) + open + close + old.substring(cur), cur + 1)

    private fun lineStart(text: String, cursor: Int): Int = text.lastIndexOf('\n', cursor - 1) + 1

    private fun newline(old: String, cur: Int, before: Char?, after: Char?): Result {
        val indent = old.substring(lineStart(old, cur), cur).takeWhile { it == ' ' || it == '\t' }
        val head = old.substring(0, cur)
        val tail = old.substring(cur)
        val opener = before != null && before in OPEN_TO_CLOSE
        return when {
            opener && after == OPEN_TO_CLOSE[before] -> {
                val inner = "\n$indent$INDENT"
                Result(head + inner + "\n" + indent + tail, cur + inner.length)
            }
            opener -> {
                val ins = "\n$indent$INDENT"
                Result(head + ins + tail, cur + ins.length)
            }
            else -> {
                val ins = "\n$indent"
                Result(head + ins + tail, cur + ins.length)
            }
        }
    }

    private fun dedentClosingBrace(old: String, cur: Int): Result? {
        val ls = lineStart(old, cur)
        if (cur <= ls || old.substring(ls, cur).isNotBlank()) return null
        val remove = minOf(INDENT.length, cur - ls)
        if (!old.substring(cur - remove, cur).all { it == ' ' }) return null
        return Result(old.substring(0, cur - remove) + "}" + old.substring(cur), cur - remove + 1)
    }
}

object TextPositions {
    /** Offset karakter untuk baris/kolom 1-based; dibatasi pada ujung baris. */
    fun offsetOf(text: String, line: Int, column: Int): Int {
        var idx = 0
        var l = 1
        while (l < line) {
            val nl = text.indexOf('\n', idx)
            if (nl < 0) return text.length
            idx = nl + 1
            l++
        }
        val lineEnd = text.indexOf('\n', idx).let { if (it < 0) text.length else it }
        return (idx + (column - 1).coerceAtLeast(0)).coerceAtMost(lineEnd)
    }
}
