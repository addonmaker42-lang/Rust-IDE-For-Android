package com.rustide.android.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

object CargoManifest {
    /** Nama crate valid dari nama proyek: huruf kecil, angka, `_`; tidak diawali angka. */
    fun crateName(project: String): String {
        val cleaned = project.lowercase()
            .map { if (it in 'a'..'z' || it in '0'..'9') it else '_' }
            .joinToString("")
            .trim('_')
        val base = cleaned.ifEmpty { "rust_ide_project" }
        return if (base[0].isDigit()) "p_$base" else base
    }

    fun defaultToml(project: String, edition: String = "2021"): String =
        """
        [package]
        name = "${crateName(project)}"
        version = "0.1.0"
        edition = "$edition"

        [dependencies]
        # Contoh: rand = "0.8"   (dependensi eksternal hanya berlaku untuk backend Termux)
        """.trimIndent() + "\n"
}

/**
 * Membangun skrip shell yang dikirim ke Termux lewat intent RUN_COMMAND. Seluruh berkas proyek
 * dikemas (gzip + base64) di dalam skrip, ditulis ulang ke `$HOME/rustide/<proyek>` di Termux, lalu
 * dijalankan dengan cargo. Hasilnya `null` bila skrip melebihi batas satu argumen Linux (±128 KB).
 */
object TermuxScript {
    enum class Action { Run, Test, Clippy }

    const val MAX_SCRIPT_BYTES = 120_000

    fun pack(files: Map<String, String>): String {
        val sb = StringBuilder()
        for ((path, text) in files.toSortedMap()) {
            sb.append(path).append('\t').append(b64(text.toByteArray())).append('\n')
        }
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(sb.toString().toByteArray()) }
        return b64(bos.toByteArray())
    }

    fun unpack(payload: String): Map<String, String> {
        val raw = GZIPInputStream(ByteArrayInputStream(Base64.getDecoder().decode(payload))).readBytes().decodeToString()
        return raw.lineSequence().filter { it.isNotEmpty() }.associate { line ->
            val tab = line.indexOf('\t')
            line.substring(0, tab) to String(Base64.getDecoder().decode(line.substring(tab + 1)))
        }
    }

    fun cargo(
        project: String,
        files: Map<String, String>,
        action: Action,
        release: Boolean,
        edition: String,
    ): String? {
        require(PROJECT.matches(project)) { "Nama proyek tidak valid" }
        val all = if ("Cargo.toml" in files) files else files + ("Cargo.toml" to CargoManifest.defaultToml(project, edition))
        val flag = if (release) " --release" else ""
        val command = when (action) {
            Action.Run -> if ("src/main.rs" in files) "cargo run$flag" else "cargo build$flag"
            Action.Test -> "cargo test$flag"
            Action.Clippy ->
                "command -v cargo-clippy >/dev/null 2>&1 || " +
                    "{ echo 'error: cargo-clippy tidak ditemukan di Termux Anda' >&2; exit 127; }\n" +
                    "cargo clippy$flag"
        }
        val script = listOf(
            "set -e",
            "export CARGO_TERM_COLOR=never TERM=dumb",
            "command -v cargo >/dev/null 2>&1 || " +
                "{ echo 'error: cargo tidak ditemukan. Di Termux jalankan: pkg install rust' >&2; exit 127; }",
            "D=\"\$HOME/rustide/$project\"",
            "mkdir -p \"\$D\"",
            "cd \"\$D\"",
            "rm -rf src",
            "printf %s '${pack(all)}' | base64 -d | gzip -dc | " +
                "while IFS=\"\$(printf '\\t')\" read -r p d; do",
            "  mkdir -p \"\$(dirname \"\$p\")\"",
            "  printf %s \"\$d\" | base64 -d > \"\$p\"",
            "done",
            command,
        ).joinToString("\n")
        return script.takeIf { it.toByteArray().size <= MAX_SCRIPT_BYTES }
    }

    /** Memformat satu berkas lewat stdin/stdout rustfmt. */
    fun format(code: String, edition: String): String? {
        val ed = edition.filter { it.isDigit() }.ifEmpty { "2021" }
        val script = listOf(
            "export TERM=dumb",
            "command -v rustfmt >/dev/null 2>&1 || " +
                "{ echo 'error: rustfmt tidak ditemukan di Termux Anda' >&2; exit 127; }",
            "printf %s '${b64(code.toByteArray())}' | base64 -d | rustfmt --edition $ed",
        ).joinToString("\n")
        return script.takeIf { it.toByteArray().size <= MAX_SCRIPT_BYTES }
    }

    /** Dijalankan di sesi Termux yang terlihat agar pengguna bisa memantau instalasi. */
    fun installRust(): String = listOf(
        "export DEBIAN_FRONTEND=noninteractive",
        "pkg update -y && pkg install -y rust",
        "for p in rustfmt clippy; do",
        "  if pkg install -y \"\$p\" >/dev/null 2>&1; then echo \"terpasang: \$p\"; " +
            "else echo \"paket \$p tidak tersedia di repo Termux (dilewati)\"; fi",
        "done",
        "echo; echo 'Selesai. Kembali ke Rust IDE dan ketuk Jalankan.'",
    ).joinToString("\n")

    private fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    private val PROJECT = Regex("[A-Za-z0-9_-]{1,40}")
}
