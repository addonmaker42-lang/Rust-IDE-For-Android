package com.rustide.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TermuxScriptTest {
    private val files = mapOf(
        "src/main.rs" to "mod util;\nfn main() { util::hi(); }\n",
        "src/util.rs" to "pub fn hi() { println!(\"halo 🦀\"); }\n",
        "src/kosong.rs" to "",
    )

    private fun payloadOf(script: String): String =
        Regex("printf %s '([A-Za-z0-9+/=]+)' \\| base64 -d \\| gzip").find(script)!!.groupValues[1]

    @Test
    fun packAndUnpackRoundTrip() {
        assertEquals(files, TermuxScript.unpack(TermuxScript.pack(files)))
    }

    @Test
    fun runScriptShipsProjectAndAddsDefaultManifest() {
        val script = TermuxScript.cargo("hello-rust", files, TermuxScript.Action.Run, release = false, edition = "2021")!!
        val shipped = TermuxScript.unpack(payloadOf(script))
        assertEquals(files.keys + "Cargo.toml", shipped.keys)
        assertTrue(shipped.getValue("Cargo.toml").contains("name = \"hello_rust\""))
        assertTrue(script.contains("D=\"\$HOME/rustide/hello-rust\""))
        assertTrue(script.trimEnd().endsWith("cargo run"))
        assertTrue(script.startsWith("set -e"))
    }

    @Test
    fun existingManifestIsKept() {
        val custom = files + ("Cargo.toml" to "[package]\nname = \"x\"\n[dependencies]\nrand = \"0.8\"\n")
        val script = TermuxScript.cargo("p", custom, TermuxScript.Action.Test, release = true, edition = "2021")!!
        assertEquals(custom, TermuxScript.unpack(payloadOf(script)))
        assertTrue(script.trimEnd().endsWith("cargo test --release"))
    }

    @Test
    fun libraryOnlyProjectUsesBuild() {
        val script = TermuxScript.cargo("lib", mapOf("src/lib.rs" to "pub fn f() {}"), TermuxScript.Action.Run, false, "2021")!!
        assertTrue(script.trimEnd().endsWith("cargo build"))
    }

    @Test
    fun clippyChecksForBinaryFirst() {
        val script = TermuxScript.cargo("p", files, TermuxScript.Action.Clippy, false, "2021")!!
        assertTrue(script.contains("command -v cargo-clippy"))
        assertTrue(script.trimEnd().endsWith("cargo clippy"))
    }

    @Test
    fun oversizedProjectReturnsNull() {
        val rnd = java.util.Random(1)
        val big = mapOf("src/main.rs" to (1..400_000).map { ('a' + rnd.nextInt(26)) }.joinToString(""))
        assertNull(TermuxScript.cargo("p", big, TermuxScript.Action.Run, false, "2021"))
    }

    @Test
    fun invalidProjectNameIsRejected() {
        var failed = false
        try {
            TermuxScript.cargo("a'; rm -rf ~; '", files, TermuxScript.Action.Run, false, "2021")
        } catch (e: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun formatScriptPipesCodeToRustfmt() {
        val script = TermuxScript.format("fn main(){}", "2018; rm -rf ~")!!
        assertTrue(script.contains("rustfmt --edition 2018"))
        assertTrue(!script.contains("rm -rf"))
        val b64 = Regex("printf %s '([A-Za-z0-9+/=]+)' \\| base64 -d \\| rustfmt").find(script)!!.groupValues[1]
        assertEquals("fn main(){}", String(java.util.Base64.getDecoder().decode(b64)))
    }

    @Test
    fun crateNameIsSanitized() {
        assertEquals("hello_rust", CargoManifest.crateName("Hello-Rust"))
        assertEquals("p_123abc", CargoManifest.crateName("123abc"))
        assertEquals("rust_ide_project", CargoManifest.crateName("---"))
    }
}
