package com.rustide.android.core

enum class LineKind { Normal, Error, Warning, Note, Location, Dim }

data class JumpTarget(val file: String, val line: Int, val column: Int)

data class ConsoleLine(
    val text: String,
    val kind: LineKind = LineKind.Normal,
    val target: JumpTarget? = null,
)

/** Mengubah keluaran rustc/cargo menjadi baris konsol berwarna, dengan lokasi yang bisa diklik. */
object ConsoleParser {
    private const val MAX_LINES = 1500

    // Path relatif proyek (src/**.rs). Path pustaka std seperti /rustc/.../src/lib.rs diabaikan
    // karena didahului garis miring.
    private val LOCATION = Regex("""(?<![\w/.\-])(src/[A-Za-z0-9_/]+\.rs):(\d+):(\d+)""")
    private val PLAYGROUND_FILES = setOf("src/main.rs", "src/lib.rs")

    fun parse(stderr: String, stdout: String, origins: List<Origin>): List<ConsoleLine> {
        val result = ArrayList<ConsoleLine>()
        if (stderr.isNotBlank()) {
            stderr.trimEnd().lines().forEach { result += classify(it, origins) }
        }
        if (stdout.isNotBlank()) {
            if (result.isNotEmpty()) result += ConsoleLine("──── stdout ────", LineKind.Dim)
            stdout.trimEnd().lines().forEach { result += ConsoleLine(it) }
        }
        if (result.size > MAX_LINES) {
            val cut = result.size - MAX_LINES
            return result.take(MAX_LINES) + ConsoleLine("… $cut baris lainnya dipotong", LineKind.Dim)
        }
        return result
    }

    fun classify(raw: String, origins: List<Origin>): ConsoleLine {
        var target: JumpTarget? = null
        val text = LOCATION.replace(raw) { m ->
            val path = m.groupValues[1]
            val line = m.groupValues[2].toInt()
            val col = m.groupValues[3].toInt()
            // Dengan Playground semua kode digabung ke satu berkas; backend lokal memakai path asli.
            val origin = if (path in PLAYGROUND_FILES) origins.getOrNull(line - 1) else null
            val file = origin?.file ?: path
            val mapped = origin?.line ?: line
            if (target == null) target = JumpTarget(file, mapped, col)
            "$file:$mapped:$col"
        }
        val t = text.trimStart()
        val kind = when {
            t.startsWith("error") || t.startsWith("thread '") -> LineKind.Error
            t.startsWith("warning") -> LineKind.Warning
            t.startsWith("-->") -> LineKind.Location
            t.startsWith("note") || t.startsWith("help") || t.startsWith("= note") || t.startsWith("= help") -> LineKind.Note
            t.startsWith("Compiling") || t.startsWith("Finished") || t.startsWith("Running") ||
                t.startsWith("Blocking") || t.startsWith("Doc-tests") -> LineKind.Dim
            else -> LineKind.Normal
        }
        return ConsoleLine(text, kind, target)
    }
}
