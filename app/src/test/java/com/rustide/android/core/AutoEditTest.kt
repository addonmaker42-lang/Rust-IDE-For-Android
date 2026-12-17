package com.rustide.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoEditTest {
    /** Mensimulasikan mengetik [ch] pada posisi kursor [cur] di [text]. */
    private fun type(text: String, cur: Int, ch: Char): AutoEdit.Result? {
        val new = text.substring(0, cur) + ch + text.substring(cur)
        return AutoEdit.process(text, cur, true, new, cur + 1)
    }

    private fun backspace(text: String, cur: Int): AutoEdit.Result? {
        val new = text.removeRange(cur - 1, cur)
        return AutoEdit.process(text, cur, true, new, cur - 1)
    }

    @Test
    fun enterKeepsIndent() {
        val r = type("    let x = 1;", 14, '\n')!!
        assertEquals("    let x = 1;\n    ", r.text)
        assertEquals(19, r.cursor)
    }

    @Test
    fun enterAfterOpeningBraceIndentsOneLevel() {
        val r = type("fn main() {", 11, '\n')!!
        assertEquals("fn main() {\n    ", r.text)
        assertEquals(16, r.cursor)
    }

    @Test
    fun enterBetweenBracesSplitsBlock() {
        val r = type("fn main() {}", 11, '\n')!!
        assertEquals("fn main() {\n    \n}", r.text)
        assertEquals(16, r.cursor)
    }

    @Test
    fun openingBracketAutoCloses() {
        val r = type("foo", 3, '(')!!
        assertEquals("foo()", r.text)
        assertEquals(4, r.cursor)
        assertNull(type("foo", 0, '('))
    }

    @Test
    fun closingBracketOvertypes() {
        val r = type("foo()", 4, ')')!!
        assertEquals("foo()", r.text)
        assertEquals(5, r.cursor)
    }

    @Test
    fun backspaceRemovesEmptyPair() {
        val r = backspace("foo()", 4)!!
        assertEquals("foo", r.text)
        assertEquals(3, r.cursor)
        assertNull(backspace("foo(x)", 5))
    }

    @Test
    fun quotePairsOnlyAfterNonWordCharacter() {
        val r = type("let s = ", 8, '"')!!
        assertEquals("let s = \"\"", r.text)
        assertNull(type("r", 1, '"'))
    }

    @Test
    fun closingBraceDedents() {
        val r = type("    ", 4, '}')!!
        assertEquals("}", r.text)
        assertEquals(1, r.cursor)
    }

    @Test
    fun ignoresSelectionsAndMultiCharChanges() {
        assertNull(AutoEdit.process("abc", 1, false, "aXc", 2))
        assertNull(AutoEdit.process("abc", 1, true, "aXYbc", 3))
    }

    @Test
    fun offsetOfClampsToLine() {
        val t = "ab\ncde\nf"
        assertEquals(0, TextPositions.offsetOf(t, 1, 1))
        assertEquals(4, TextPositions.offsetOf(t, 2, 2))
        assertEquals(6, TextPositions.offsetOf(t, 2, 99))
        assertEquals(t.length, TextPositions.offsetOf(t, 50, 1))
    }
}
