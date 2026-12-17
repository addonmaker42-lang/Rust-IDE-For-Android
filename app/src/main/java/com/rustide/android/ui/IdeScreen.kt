package com.rustide.android.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rustide.android.data.Backend
import com.rustide.android.data.BuildKind
import com.rustide.android.data.TermuxBridge
import kotlinx.coroutines.launch

private sealed interface IdeDialog {
    data object NewProject : IdeDialog
    data object NewFile : IdeDialog
    data object Preferences : IdeDialog
    data object DeleteProject : IdeDialog
    data class DeleteFile(val path: String) : IdeDialog
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IdeScreen(vm: IdeViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var permissionTick by remember { mutableIntStateOf(0) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionTick++
        vm.notify(
            if (granted) "Izin Termux diberikan. Ketuk Jalankan lagi."
            else "Izin Termux ditolak. Backend lokal tidak bisa dipakai tanpa izin ini.",
        )
    }
    var dialog by remember { mutableStateOf<IdeDialog?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(vm) {
        vm.permissionRequests.collect {
            if (TermuxBridge.isInstalled(context)) permissionLauncher.launch(TermuxBridge.PERMISSION)
            else vm.notify("Termux belum terpasang")
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.flush() }
    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
    BackHandler(enabled = vm.console.visible && drawerState.isClosed) { vm.hideConsole() }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ProjectDrawer(
                projects = vm.projects,
                current = vm.project,
                files = vm.files,
                activePath = vm.activeDoc?.path,
                onOpenProject = { name -> vm.openProject(name); scope.launch { drawerState.close() } },
                onNewProject = { dialog = IdeDialog.NewProject },
                onDeleteProject = { dialog = IdeDialog.DeleteProject },
                onOpenFile = { path -> vm.openFile(path); scope.launch { drawerState.close() } },
                onNewFile = { dialog = IdeDialog.NewFile },
                onDeleteFile = { path -> dialog = IdeDialog.DeleteFile(path) },
            )
        },
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(vm.project ?: "Rust IDE", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            val mode = if (settings.release) "release" else "debug"
                            Text(
                                if (settings.backend == Backend.TERMUX) "Termux (lokal) · $mode"
                                else "${settings.channel} · edisi ${settings.edition} · $mode",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Buka daftar proyek")
                        }
                    },
                    actions = {
                        if (vm.console.running) {
                            IconButton(onClick = vm::cancelBuild) {
                                Icon(Icons.Default.Close, contentDescription = "Batalkan")
                            }
                        } else {
                            IconButton(onClick = { vm.build(BuildKind.Run) }, enabled = vm.project != null) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Jalankan", tint = Color(0xFF3DDC84))
                            }
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Menu lainnya")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Format kode (rustfmt)") },
                                    onClick = { menuOpen = false; vm.formatActive() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Analisis Clippy") },
                                    onClick = { menuOpen = false; vm.build(BuildKind.Clippy) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Jalankan tes") },
                                    onClick = { menuOpen = false; vm.build(BuildKind.Test) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Tampilkan konsol") },
                                    onClick = { menuOpen = false; vm.showConsole() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Pengaturan") },
                                    onClick = { menuOpen = false; dialog = IdeDialog.Preferences },
                                )
                            }
                        }
                    },
                )
            },
        ) { inner ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(inner)
                    .consumeWindowInsets(inner)
                    .imePadding(),
            ) {
                DocTabs(vm.docs, vm.activeIndex, onSelect = vm::selectTab, onClose = vm::closeTab)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    val doc = vm.activeDoc
                    if (doc != null) {
                        CodeEditor(
                            doc = doc,
                            fontSizeSp = settings.fontSize,
                            onEdit = vm::onEdit,
                            onInsert = vm::insertSymbol,
                            onRun = { vm.build(BuildKind.Run) },
                            onUndo = vm::undo,
                            onRedo = vm::redo,
                        )
                    } else {
                        Text(
                            "Buka atau buat berkas dari menu di kiri atas.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }
                if (vm.console.visible) {
                    ConsolePanel(
                        state = vm.console,
                        onClose = vm::hideConsole,
                        onCopy = { clipboard.setText(AnnotatedString(vm.console.plainText())) },
                        onOpen = vm::jumpTo,
                        modifier = Modifier.weight(0.8f).fillMaxWidth(),
                    )
                }
                vm.activeDoc?.let { doc ->
                    SymbolBar(
                        canUndo = doc.canUndo,
                        canRedo = doc.canRedo,
                        onUndo = vm::undo,
                        onRedo = vm::redo,
                        onInsert = vm::insertSymbol,
                    )
                }
            }
        }
    }

    when (val d = dialog) {
        null -> Unit
        IdeDialog.NewProject -> NewProjectDialog(
            onDismiss = { dialog = null },
            onCreate = { name, template ->
                dialog = null
                vm.createProject(name, template)
                scope.launch { drawerState.close() }
            },
        )
        IdeDialog.NewFile -> NewFileDialog(
            onDismiss = { dialog = null },
            onCreate = { name ->
                dialog = null
                vm.createFile(name)
                scope.launch { drawerState.close() }
            },
        )
        IdeDialog.Preferences -> SettingsDialog(
            settings = settings,
            termuxInstalled = remember(permissionTick) { TermuxBridge.isInstalled(context) },
            termuxPermitted = remember(permissionTick) { TermuxBridge.hasPermission(context) },
            onChange = vm::updateSettings,
            onGrantTermuxPermission = { permissionLauncher.launch(TermuxBridge.PERMISSION) },
            onInstallRust = vm::installRustInTermux,
            onDismiss = { dialog = null },
        )
        IdeDialog.DeleteProject -> ConfirmDialog(
            title = "Hapus proyek?",
            message = "Proyek \"${vm.project.orEmpty()}\" beserta semua berkasnya akan dihapus permanen.",
            confirmLabel = "Hapus",
            onConfirm = { dialog = null; vm.project?.let(vm::deleteProject) },
            onDismiss = { dialog = null },
        )
        is IdeDialog.DeleteFile -> ConfirmDialog(
            title = "Hapus berkas?",
            message = "${d.path.removePrefix("src/")} akan dihapus permanen.",
            confirmLabel = "Hapus",
            onConfirm = { dialog = null; vm.deleteFile(d.path) },
            onDismiss = { dialog = null },
        )
    }
}

@Composable
private fun DocTabs(
    docs: List<EditorDocument>,
    active: Int,
    onSelect: (Int) -> Unit,
    onClose: (Int) -> Unit,
) {
    if (docs.isEmpty()) return
    LazyRow(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        itemsIndexed(docs, key = { _, doc -> doc.path }) { index, doc ->
            val selected = index == active
            Row(
                Modifier
                    .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent)
                    .clickable { onSelect(index) }
                    .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = doc.title + if (doc.isDirty) " •" else "",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(onClick = { onClose(index) }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Tutup ${doc.title}", modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}
