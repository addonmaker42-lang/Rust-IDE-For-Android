package com.rustide.android.ui

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rustide.android.core.ConsoleLine
import com.rustide.android.core.ConsoleParser
import com.rustide.android.core.JumpTarget
import com.rustide.android.core.LineKind
import com.rustide.android.core.Bundle
import com.rustide.android.core.ModuleBundler
import com.rustide.android.core.TermuxScript
import com.rustide.android.data.Backend
import com.rustide.android.data.BuildKind
import com.rustide.android.data.BuildRequest
import com.rustide.android.data.FormatOutput
import com.rustide.android.data.PlaygroundToolchain
import com.rustide.android.data.ProjectRepository
import com.rustide.android.data.ProjectTemplate
import com.rustide.android.data.RustToolchain
import com.rustide.android.data.Settings
import com.rustide.android.data.SettingsStore
import com.rustide.android.data.Templates
import com.rustide.android.data.TermuxBridge
import com.rustide.android.data.TermuxNotInstalledException
import com.rustide.android.data.TermuxPermissionException
import com.rustide.android.data.TermuxToolchain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class IdeViewModel(private val app: Application) : AndroidViewModel(app) {

    private val repo = ProjectRepository(File(app.filesDir, "projects"))
    private val settingsStore = SettingsStore(app)
    private val playground: RustToolchain = PlaygroundToolchain()
    private val termux: RustToolchain = TermuxToolchain(app)

    val settings: StateFlow<Settings> =
        settingsStore.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    var projects by mutableStateOf<List<String>>(emptyList())
        private set

    var project by mutableStateOf<String?>(null)
        private set

    var files by mutableStateOf<List<String>>(emptyList())
        private set

    val docs = mutableStateListOf<EditorDocument>()

    var activeIndex by mutableIntStateOf(0)
        private set

    var console by mutableStateOf(ConsoleState())
        private set

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages

    private val _permissionRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Dipicu saat build lokal butuh izin RUN_COMMAND Termux; layar yang memunculkan dialog sistem. */
    val permissionRequests: SharedFlow<Unit> = _permissionRequests

    private fun toolchain(): RustToolchain = if (settings.value.backend == Backend.TERMUX) termux else playground

    val activeDoc: EditorDocument? get() = docs.getOrNull(activeIndex)

    private val saveJobs = mutableMapOf<EditorDocument, Job>()
    private var buildJob: Job? = null

    init {
        viewModelScope.launch { bootstrap() }
    }

    // ---- Proyek & berkas -------------------------------------------------------------------

    private suspend fun bootstrap() {
        var list = repo.listProjects()
        if (list.isEmpty()) {
            repo.createProject("hello_rust", Templates.hello)
            list = repo.listProjects()
        }
        projects = list
        val last = settingsStore.settings.first().lastProject
        openProjectInternal(list.firstOrNull { it == last } ?: list.first())
    }

    private suspend fun openProjectInternal(name: String) {
        saveAll()
        saveJobs.values.forEach { it.cancel() }
        saveJobs.clear()
        docs.clear()
        activeIndex = 0
        project = name
        files = repo.listFiles(name)
        console = ConsoleState()
        (files.firstOrNull { it == "src/main.rs" } ?: files.firstOrNull())?.let { openFileInternal(it) }
        settingsStore.update { it.copy(lastProject = name) }
    }

    fun openProject(name: String) {
        if (name == project) return
        viewModelScope.launch { openProjectInternal(name) }
    }

    fun createProject(name: String, template: ProjectTemplate) {
        viewModelScope.launch {
            val result = repo.createProject(name, template)
            if (result.isSuccess) {
                projects = repo.listProjects()
                openProjectInternal(name)
            } else {
                _messages.tryEmit(result.exceptionOrNull()?.message ?: "Gagal membuat proyek")
            }
        }
    }

    fun deleteProject(name: String) {
        viewModelScope.launch {
            val wasCurrent = name == project
            if (wasCurrent) {
                saveJobs.values.forEach { it.cancel() }
                saveJobs.clear()
                docs.clear()
                project = null
                files = emptyList()
            }
            repo.deleteProject(name)
            projects = repo.listProjects()
            if (wasCurrent) {
                if (projects.isEmpty()) {
                    repo.createProject("hello_rust", Templates.hello)
                    projects = repo.listProjects()
                }
                openProjectInternal(projects.first())
            }
        }
    }

    fun openFile(path: String) {
        viewModelScope.launch { openFileInternal(path) }
    }

    private suspend fun openFileInternal(path: String): EditorDocument? {
        val existing = docs.indexOfFirst { it.path == path }
        if (existing >= 0) {
            activeIndex = existing
            return docs[existing]
        }
        val p = project ?: return null
        val text = withContext(Dispatchers.IO) { repo.readTextOrNull(p, path) } ?: return null
        val doc = EditorDocument(path, text)
        docs += doc
        activeIndex = docs.lastIndex
        return doc
    }

    fun createFile(name: String) {
        viewModelScope.launch {
            val p = project ?: return@launch
            val result = repo.createFile(p, name)
            val path = result.getOrNull()
            if (path == null) {
                _messages.tryEmit(result.exceptionOrNull()?.message ?: "Gagal membuat berkas")
                return@launch
            }
            files = repo.listFiles(p)
            openFileInternal(path)
        }
    }

    fun deleteFile(path: String) {
        viewModelScope.launch {
            val p = project ?: return@launch
            val index = docs.indexOfFirst { it.path == path }
            if (index >= 0) removeDoc(index)
            repo.deleteFile(p, path)
            files = repo.listFiles(p)
        }
    }

    fun selectTab(index: Int) {
        if (index in docs.indices) activeIndex = index
    }

    fun closeTab(index: Int) {
        viewModelScope.launch {
            val doc = docs.getOrNull(index) ?: return@launch
            project?.let { persist(it, doc) }
            removeDoc(index)
        }
    }

    private fun removeDoc(index: Int) {
        val doc = docs.getOrNull(index) ?: return
        saveJobs.remove(doc)?.cancel()
        val newActive = if (index < activeIndex) activeIndex - 1 else activeIndex
        docs.removeAt(index)
        activeIndex = newActive.coerceIn(0, maxOf(docs.lastIndex, 0))
    }

    // ---- Penyuntingan & penyimpanan --------------------------------------------------------

    fun onEdit(doc: EditorDocument, value: TextFieldValue) {
        doc.onUserEdit(value, SystemClock.uptimeMillis())
        scheduleSave(doc)
    }

    fun insertSymbol(text: String, back: Int) {
        val doc = activeDoc ?: return
        doc.insert(text, back, SystemClock.uptimeMillis())
        scheduleSave(doc)
    }

    fun undo() {
        val doc = activeDoc ?: return
        doc.undo()
        scheduleSave(doc)
    }

    fun redo() {
        val doc = activeDoc ?: return
        doc.redo()
        scheduleSave(doc)
    }

    private fun scheduleSave(doc: EditorDocument) {
        val p = project ?: return
        saveJobs[doc]?.cancel()
        saveJobs[doc] = viewModelScope.launch {
            delay(800)
            persist(p, doc)
        }
    }

    private suspend fun persist(project: String, doc: EditorDocument) {
        val text = doc.value.text
        if (text == doc.savedText) return
        repo.write(project, doc.path, text)
        doc.markSaved(text)
    }

    suspend fun saveAll() {
        val p = project ?: return
        docs.toList().forEach { persist(p, it) }
    }

    /** Dipanggil saat aplikasi masuk latar belakang. */
    fun flush() {
        viewModelScope.launch { saveAll() }
    }

    // ---- Build, format, konsol -------------------------------------------------------------

    private class Prepared(val entry: String, val bundle: Bundle?, val files: Map<String, String>)

    fun build(kind: BuildKind) {
        val p = project ?: return
        if (console.running) return
        buildJob = viewModelScope.launch {
            console = ConsoleState(visible = true, running = true, title = kind.label)
            try {
                saveAll()
                val s = settings.value
                val local = s.backend == Backend.TERMUX
                val prepared = withContext(Dispatchers.IO) {
                    val entry = listOf("src/main.rs", "src/lib.rs").firstOrNull { repo.readTextOrNull(p, it) != null }
                        ?: return@withContext null
                    if (local) {
                        Prepared(entry, null, repo.listFiles(p).associateWith { repo.readTextOrNull(p, it).orEmpty() })
                    } else {
                        Prepared(entry, ModuleBundler { path -> repo.readTextOrNull(p, path) }.bundle(entry), emptyMap())
                    }
                }
                if (prepared == null || (!local && prepared.bundle == null)) {
                    console = ConsoleState(
                        visible = true,
                        title = kind.label,
                        success = false,
                        lines = listOf(ConsoleLine("Proyek tidak punya src/main.rs maupun src/lib.rs.", LineKind.Error)),
                    )
                    return@launch
                }
                val request = BuildRequest(
                    code = prepared.bundle?.code.orEmpty(),
                    channel = s.channel,
                    edition = s.edition,
                    release = s.release,
                    crateType = if (prepared.entry.endsWith("main.rs")) "bin" else "lib",
                    tests = kind == BuildKind.Test,
                    project = p,
                    files = prepared.files,
                )
                val tools = toolchain()
                val out = if (kind == BuildKind.Clippy) tools.clippy(request) else tools.execute(request)
                val lines = ConsoleParser.parse(out.stderr, out.stdout, prepared.bundle?.origins.orEmpty()).ifEmpty {
                    listOf(ConsoleLine(if (out.success) "(tidak ada keluaran)" else "(gagal tanpa pesan)", LineKind.Dim))
                }
                console = ConsoleState(visible = true, title = kind.label, success = out.success, lines = lines)
            } catch (e: CancellationException) {
                console = console.copy(
                    running = false,
                    success = null,
                    lines = console.lines + ConsoleLine("Dibatalkan.", LineKind.Dim),
                )
                throw e
            } catch (e: Exception) {
                console = failureConsole(kind.label, e)
                if (e is TermuxPermissionException) _permissionRequests.tryEmit(Unit)
            }
        }
    }

    private fun failureConsole(title: String, e: Exception): ConsoleState {
        val lines = when (e) {
            is TermuxNotInstalledException -> listOf(
                ConsoleLine("Termux belum terpasang.", LineKind.Error),
                ConsoleLine("Pasang Termux dari F-Droid atau GitHub (versi Play Store sudah usang), lalu buka Pengaturan.", LineKind.Dim),
            )
            is TermuxPermissionException -> listOf(
                ConsoleLine("Izin \"Run commands in Termux environment\" belum diberikan.", LineKind.Error),
                ConsoleLine("Beri izin pada dialog yang muncul, lalu ketuk Jalankan lagi.", LineKind.Dim),
                ConsoleLine("Di Termux, pastikan juga allow-external-apps=true di ~/.termux/termux.properties.", LineKind.Dim),
            )
            else -> listOf(
                ConsoleLine("Gagal menjalankan build: ${e.message ?: e::class.simpleName}", LineKind.Error),
                ConsoleLine(
                    if (settings.value.backend == Backend.TERMUX) "Periksa Termux dan pengaturan allow-external-apps."
                    else "Periksa koneksi internet lalu coba lagi.",
                    LineKind.Dim,
                ),
            )
        }
        return ConsoleState(visible = true, title = title, success = false, lines = lines)
    }

    fun cancelBuild() {
        buildJob?.cancel()
    }

    fun formatActive() {
        val doc = activeDoc ?: return
        viewModelScope.launch {
            val result = try {
                toolchain().format(doc.value.text, settings.value.edition)
            } catch (e: CancellationException) {
                throw e
            } catch (e: TermuxPermissionException) {
                _permissionRequests.tryEmit(Unit)
                FormatOutput(false, null, "Izin Termux belum diberikan. Beri izin lalu coba lagi.")
            } catch (e: Exception) {
                FormatOutput(false, null, "Gagal memformat: ${e.message ?: e::class.simpleName}")
            }
            val formatted = result.code
            if (result.success && formatted != null) {
                doc.replaceAll(formatted)
                scheduleSave(doc)
                _messages.tryEmit("Kode diformat dengan rustfmt")
            } else {
                console = ConsoleState(
                    visible = true,
                    title = "Format",
                    success = false,
                    lines = ConsoleParser.parse(result.message, "", emptyList()),
                )
            }
        }
    }

    fun hideConsole() {
        console = console.copy(visible = false)
    }

    fun showConsole() {
        console = console.copy(visible = true)
    }

    fun jumpTo(target: JumpTarget) {
        viewModelScope.launch {
            val doc = openFileInternal(target.file)
            if (doc == null) {
                _messages.tryEmit("Berkas ${target.file} tidak ditemukan")
                return@launch
            }
            doc.requestJump(target.line, target.column)
        }
    }

    /** Membuka sesi Termux yang terlihat untuk memasang Rust (`pkg install rust`). */
    fun installRustInTermux() {
        try {
            TermuxBridge.launchInTerminal(app, TermuxScript.installRust())
        } catch (e: TermuxNotInstalledException) {
            _messages.tryEmit("Termux belum terpasang")
        } catch (e: TermuxPermissionException) {
            _permissionRequests.tryEmit(Unit)
        } catch (e: Exception) {
            _messages.tryEmit("Gagal membuka Termux: ${e.message ?: e::class.simpleName}")
        }
    }

    fun notify(message: String) {
        _messages.tryEmit(message)
    }

    fun updateSettings(transform: (Settings) -> Settings) {
        viewModelScope.launch { settingsStore.update(transform) }
    }
}
