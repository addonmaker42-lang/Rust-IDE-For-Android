package com.rustide.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConsoleParserTest {
    private val origins = listOf(
        Origin("src/main.rs", 1),
        Origin("src/main.rs", 2),
        Origin("src/util.rs", 7),
    )

    @Test
    fun mapsLocationBackToOriginalFile() {
        val line = ConsoleParser.classify(" --> src/main.rs:3:5", origins)
        assertEquals(" --> src/util.rs:7:5", line.text)
        assertEquals(JumpTarget("src/util.rs", 7, 5), line.target)
        assertEquals(LineKind.Location, line.kind)
    }

    @Test
    fun panicLocationIsClickable() {
        val line = ConsoleParser.classify("thread 'main' panicked at src/main.rs:2:5:", origins)
        assertEquals(JumpTarget("src/main.rs", 2, 5), line.target)
        assertEquals(LineKind.Error, line.kind)
    }

    @Test
    fun standardLibraryPathsAreIgnored() {
        val line = ConsoleParser.classify("at /rustc/abc123/library/std/src/lib.rs:1:1", origins)
        assertNull(line.target)
    }

    @Test
    fun localBackendKeepsRealPaths() {
        val line = ConsoleParser.classify("  --> src/util.rs:7:5", emptyList())
        assertEquals("  --> src/util.rs:7:5", line.text)
        assertEquals(JumpTarget("src/util.rs", 7, 5), line.target)
        val nested = ConsoleParser.classify("error at src/net/http.rs:2:1", emptyList())
        assertEquals(JumpTarget("src/net/http.rs", 2, 1), nested.target)
    }

    @Test
    fun classifiesKinds() {
        assertEquals(LineKind.Error, ConsoleParser.classify("error[E0382]: borrow of moved value", origins).kind)
        assertEquals(LineKind.Warning, ConsoleParser.classify("warning: unused variable", origins).kind)
        assertEquals(LineKind.Note, ConsoleParser.classify("   = note: `#[warn(unused)]` on by default", origins).kind)
        assertEquals(LineKind.Dim, ConsoleParser.classify("   Compiling playground v0.0.1 (/playground)", origins).kind)
        assertEquals(LineKind.Normal, ConsoleParser.classify("halo", origins).kind)
    }

    @Test
    fun parseJoinsStderrThenStdout() {
        val lines = ConsoleParser.parse("   Compiling x\n    Finished dev", "halo\ndunia\n", origins)
        assertEquals(listOf("   Compiling x", "    Finished dev", "──── stdout ────", "halo", "dunia"), lines.map { it.text })
    }

    @Test
    fun longOutputIsTruncated() {
        val big = (1..3000).joinToString("\n") { "baris $it" }
        val lines = ConsoleParser.parse("", big, emptyList())
        assertEquals(1501, lines.size)
        assertEquals(LineKind.Dim, lines.last().kind)
    }
}
