package com.rustide.android.core

/** Asal sebuah baris pada kode gabungan: berkas dan nomor baris (1-based) di proyek. */
data class Origin(val file: String, val line: Int)

class Bundle(val code: String, val origins: List<Origin>)

/**
 * Rust Playground hanya menerima satu berkas. Bundler ini menggabungkan proyek multi-berkas
 * dengan mengganti `mod nama;` menjadi `mod nama { ...isi berkas... }`, mengikuti aturan
 * pencarian modul Rust 2018 (nama.rs atau nama/mod.rs). Setiap baris hasil dicatat asalnya
 * agar pesan error bisa dipetakan kembali ke berkas yang benar.
 */
class ModuleBundler(private val read: (String) -> String?) {

    fun bundle(entry: String): Bundle? {
        val text = read(entry) ?: return null
        val sb = StringBuilder()
        val origins = ArrayList<Origin>()
        emit(entry, text, isRoot = true, stack = listOf(entry), sb = sb, origins = origins)
        return Bundle(sb.toString(), origins)
    }

    private fun emit(
        file: String,
        text: String,
        isRoot: Boolean,
        stack: List<String>,
        sb: StringBuilder,
        origins: MutableList<Origin>,
    ) {
        val lines = text.replace("\r\n", "\n").split('\n')
        for ((idx, line) in lines.withIndex()) {
            val origin = Origin(file, idx + 1)
            val match = MOD_DECL.matchEntire(line)
            val child = if (match != null && stack.size < MAX_DEPTH) resolve(file, isRoot, match.groupValues[3]) else null
            if (match != null && child != null && child.first !in stack) {
                val indent = match.groupValues[1]
                val vis = match.groupValues[2]
                val name = match.groupValues[3]
                append(sb, origins, "$indent${vis}mod $name {", origin)
                emit(child.first, child.second, false, stack + child.first, sb, origins)
                append(sb, origins, "$indent}", origin)
            } else {
                append(sb, origins, line, origin)
            }
        }
    }

    private fun append(sb: StringBuilder, origins: MutableList<Origin>, line: String, origin: Origin) {
        if (origins.isNotEmpty()) sb.append('\n')
        sb.append(line)
        origins += origin
    }

    private fun resolve(file: String, isRoot: Boolean, name: String): Pair<String, String>? {
        val dir = if (isRoot || file.endsWith("/mod.rs")) file.substringBeforeLast('/', "") else file.removeSuffix(".rs")
        val prefix = if (dir.isEmpty()) "" else "$dir/"
        for (candidate in listOf("$prefix$name.rs", "$prefix$name/mod.rs")) {
            val content = read(candidate)
            if (content != null) return candidate to content
        }
        return null
    }

    private companion object {
        const val MAX_DEPTH = 16
        val MOD_DECL = Regex("""(\s*)((?:pub(?:\([^)]*\))?\s+)?)mod\s+([A-Za-z_][A-Za-z0-9_]*)\s*;\s*(?://.*)?""")
    }
}
