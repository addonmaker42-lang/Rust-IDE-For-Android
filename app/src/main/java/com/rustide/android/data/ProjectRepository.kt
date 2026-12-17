package com.rustide.android.data

import com.rustide.android.core.CargoManifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Penyimpanan proyek di memori internal aplikasi: `<root>/<proyek>/src/` (berkas .rs, termasuk subfolder).
 * Semua path dari luar divalidasi agar tidak keluar dari folder proyek.
 */
class ProjectRepository(private val root: File) {

    init {
        root.mkdirs()
    }

    suspend fun listProjects(): List<String> = withContext(Dispatchers.IO) {
        root.listFiles()?.filter { it.isDirectory }?.map { it.name }?.sortedBy { it.lowercase() }.orEmpty()
    }

    suspend fun createProject(name: String, template: ProjectTemplate): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(NAME.matches(name)) { "Nama proyek hanya boleh huruf, angka, '_' dan '-' (maks. 40 karakter)." }
            val dir = File(root, name)
            require(!dir.exists()) { "Proyek \"$name\" sudah ada." }
            val withManifest = if ("Cargo.toml" in template.files) template.files
            else template.files + ("Cargo.toml" to CargoManifest.defaultToml(name))
            withManifest.forEach { (path, text) ->
                val file = File(dir, path)
                file.parentFile?.mkdirs()
                file.writeText(text)
            }
        }
    }

    suspend fun deleteProject(name: String): Boolean = withContext(Dispatchers.IO) {
        projectDir(name).deleteRecursively()
    }

    suspend fun listFiles(project: String): List<String> = withContext(Dispatchers.IO) {
        val dir = projectDir(project)
        dir.walkTopDown()
            .map { it.relativeTo(dir).invariantSeparatorsPath to it }
            .filter { (path, file) -> file.isFile && (file.extension == "rs" || path == "Cargo.toml") }
            .map { it.first }
            .sortedWith(compareBy({ it != "src/main.rs" }, { it != "Cargo.toml" }, { it }))
            .toList()
    }

    /** Sinkron; panggil hanya dari dispatcher IO. */
    fun readTextOrNull(project: String, path: String): String? = runCatching {
        resolve(project, path).takeIf { it.isFile }?.readText()
    }.getOrNull()

    suspend fun write(project: String, path: String, text: String) = withContext(Dispatchers.IO) {
        val file = resolve(project, path)
        file.parentFile?.mkdirs()
        file.writeText(text)
    }

    /** Membuat berkas baru di `src/`; mengembalikan path relatif, mis. `src/net/http.rs`. */
    suspend fun createFile(project: String, rawName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val name = rawName.trim().removeSuffix(".rs")
            require(FILE_NAME.matches(name)) { "Nama berkas hanya boleh huruf, angka, '_' dan '/' (untuk subfolder)." }
            val path = "src/$name.rs"
            val file = resolve(project, path)
            require(!file.exists()) { "Berkas $path sudah ada." }
            file.parentFile?.mkdirs()
            file.writeText("")
            path
        }
    }

    suspend fun deleteFile(project: String, path: String): Boolean = withContext(Dispatchers.IO) {
        resolve(project, path).delete()
    }

    private fun projectDir(name: String): File {
        require(NAME.matches(name)) { "Nama proyek tidak valid" }
        return File(root, name)
    }

    private fun resolve(project: String, path: String): File {
        val dir = projectDir(project).canonicalFile
        val file = File(dir, path).canonicalFile
        require(file.path.startsWith(dir.path + File.separator)) { "Path tidak valid" }
        return file
    }

    private companion object {
        val NAME = Regex("[A-Za-z0-9_-]{1,40}")
        val FILE_NAME = Regex("[A-Za-z0-9_]+(/[A-Za-z0-9_]+)*")
    }
}
