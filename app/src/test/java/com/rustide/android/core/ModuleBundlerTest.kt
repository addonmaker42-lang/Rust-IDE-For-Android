package com.rustide.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModuleBundlerTest {
    private fun bundler(files: Map<String, String>) = ModuleBundler { files[it] }

    @Test
    fun inlinesModuleAndKeepsOrigins() {
        val b = bundler(
            mapOf(
                "src/main.rs" to "mod util;\nfn main() { util::hi(); }",
                "src/util.rs" to "pub fn hi() {}\n",
            ),
        ).bundle("src/main.rs")!!
        assertEquals("mod util {\npub fn hi() {}\n\n}\nfn main() { util::hi(); }", b.code)
        assertEquals(b.code.split('\n').size, b.origins.size)
        assertEquals(Origin("src/util.rs", 1), b.origins[1])
        assertEquals(Origin("src/main.rs", 1), b.origins[3])
        assertEquals(Origin("src/main.rs", 2), b.origins[4])
    }

    @Test
    fun preservesVisibilityIndentAndAttributes() {
        val b = bundler(
            mapOf(
                "src/main.rs" to "#[cfg(test)]\npub(crate) mod tests;\n",
                "src/tests.rs" to "fn t() {}",
            ),
        ).bundle("src/main.rs")!!
        assertEquals("#[cfg(test)]\npub(crate) mod tests {\nfn t() {}\n}\n", b.code)
    }

    @Test
    fun resolvesNestedModules() {
        val b = bundler(
            mapOf(
                "src/main.rs" to "mod net;",
                "src/net.rs" to "mod http;",
                "src/net/http.rs" to "pub fn get() {}",
            ),
        ).bundle("src/main.rs")!!
        assertEquals("mod net {\nmod http {\npub fn get() {}\n}\n}", b.code)
        assertEquals(Origin("src/net/http.rs", 1), b.origins[2])
    }

    @Test
    fun supportsModRsLayout() {
        val b = bundler(
            mapOf(
                "src/main.rs" to "mod net;",
                "src/net/mod.rs" to "mod http;",
                "src/net/http.rs" to "pub fn get() {}",
            ),
        ).bundle("src/main.rs")!!
        assertEquals("mod net {\nmod http {\npub fn get() {}\n}\n}", b.code)
    }

    @Test
    fun missingModuleIsLeftForRustcToReport() {
        val b = bundler(mapOf("src/main.rs" to "mod hilang;\nfn main() {}")).bundle("src/main.rs")!!
        assertEquals("mod hilang;\nfn main() {}", b.code)
    }

    @Test
    fun missingEntryReturnsNull() {
        assertNull(bundler(emptyMap()).bundle("src/main.rs"))
    }
}
