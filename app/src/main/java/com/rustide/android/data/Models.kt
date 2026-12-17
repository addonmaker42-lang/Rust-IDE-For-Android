package com.rustide.android.data

object Backend {
    const val PLAYGROUND = "playground"
    const val TERMUX = "termux"
    val options = listOf(PLAYGROUND to "Playground (online)", TERMUX to "Termux (lokal)")
}

data class Settings(
    val channel: String = "stable",
    val edition: String = "2021",
    val release: Boolean = false,
    val fontSize: Int = 14,
    val lastProject: String? = null,
    val backend: String = Backend.PLAYGROUND,
)

object ToolchainOptions {
    val channels = listOf("stable", "beta", "nightly")
    val editions = listOf("2015", "2018", "2021", "2024")
}

enum class BuildKind(val label: String) {
    Run("Jalankan"),
    Test("Tes"),
    Clippy("Clippy"),
}

data class BuildRequest(
    /** Kode gabungan satu berkas; dipakai backend Playground. */
    val code: String,
    val channel: String,
    val edition: String,
    val release: Boolean,
    val crateType: String,
    val tests: Boolean,
    /** Nama proyek dan seluruh berkasnya; dipakai backend lokal (Termux). */
    val project: String = "",
    val files: Map<String, String> = emptyMap(),
)

data class ToolOutput(
    val success: Boolean,
    val stdout: String,
    val stderr: String,
    val exitDetail: String = "",
)

data class FormatOutput(
    val success: Boolean,
    val code: String?,
    val message: String,
)
