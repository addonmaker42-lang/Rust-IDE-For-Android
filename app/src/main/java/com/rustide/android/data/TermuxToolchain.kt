package com.rustide.android.data

import android.content.Context
import com.rustide.android.core.TermuxScript

/**
 * Backend lokal: menjalankan `cargo` di Termux pada perangkat yang sama. Mendukung dependensi
 * eksternal lewat Cargo.toml, tanpa batas crate maupun koneksi internet (setelah crate diunduh).
 * Channel diabaikan: yang dipakai adalah toolchain yang terpasang di Termux.
 */
class TermuxToolchain(private val context: Context) : RustToolchain {

    override suspend fun execute(request: BuildRequest): ToolOutput =
        cargo(request, if (request.tests) TermuxScript.Action.Test else TermuxScript.Action.Run)

    override suspend fun clippy(request: BuildRequest): ToolOutput = cargo(request, TermuxScript.Action.Clippy)

    override suspend fun format(code: String, edition: String): FormatOutput {
        val script = TermuxScript.format(code, edition)
            ?: return FormatOutput(false, null, "Berkas terlalu besar untuk diformat lewat Termux.")
        val result = TermuxBridge.run(context, script, timeoutMs = 60_000L)
        return when {
            result.error != null -> FormatOutput(false, null, "Termux: ${result.error}")
            result.exitCode == 0 -> FormatOutput(true, result.stdout, "")
            else -> FormatOutput(false, null, result.stderr.ifBlank { "rustfmt gagal (kode ${result.exitCode})" })
        }
    }

    private suspend fun cargo(request: BuildRequest, action: TermuxScript.Action): ToolOutput {
        val script = TermuxScript.cargo(request.project, request.files, action, request.release, request.edition)
            ?: return ToolOutput(
                success = false,
                stdout = "",
                stderr = "error: proyek terlalu besar untuk dikirim ke Termux (batas sekitar 120 KB setelah dikompresi).",
            )
        val result = TermuxBridge.run(context, script)
        if (result.error != null) {
            return ToolOutput(false, result.stdout, "Termux: ${result.error}\n${result.stderr}".trimEnd())
        }
        val notes = buildList {
            if (result.stdoutTruncated) add("(stdout dipotong oleh Termux: batas sekitar 100 KB)")
            if (result.stderrTruncated) add("(stderr dipotong oleh Termux: batas sekitar 100 KB)")
        }
        val stderr = (listOf(result.stderr.trimEnd()) + notes).filter { it.isNotEmpty() }.joinToString("\n")
        return ToolOutput(result.exitCode == 0, result.stdout, stderr, "exit ${result.exitCode}")
    }
}
