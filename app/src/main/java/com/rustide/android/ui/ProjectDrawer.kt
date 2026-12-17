package com.rustide.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun ProjectDrawer(
    projects: List<String>,
    current: String?,
    files: List<String>,
    activePath: String?,
    onOpenProject: (String) -> Unit,
    onNewProject: () -> Unit,
    onDeleteProject: () -> Unit,
    onOpenFile: (String) -> Unit,
    onNewFile: () -> Unit,
    onDeleteFile: (String) -> Unit,
) {
    ModalDrawerSheet {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 16.dp),
        ) {
            Text("Rust IDE", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp))

            var menuOpen by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { menuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(current ?: "—", modifier = Modifier.weight(1f), maxLines = 1)
                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Pilih proyek")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    projects.forEach { name ->
                        DropdownMenuItem(text = { Text(name) }, onClick = { menuOpen = false; onOpenProject(name) })
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Proyek baru…") },
                        leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                        onClick = { menuOpen = false; onNewProject() },
                    )
                }
            }
            TextButton(onClick = onDeleteProject, enabled = current != null) {
                Text("Hapus proyek ini", color = MaterialTheme.colorScheme.error)
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Berkas", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            files.forEach { path ->
                NavigationDrawerItem(
                    label = { Text(path.removePrefix("src/"), maxLines = 1) },
                    selected = path == activePath,
                    onClick = { onOpenFile(path) },
                    badge = {
                        IconButton(onClick = { onDeleteFile(path) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Hapus ${path.removePrefix("src/")}", Modifier.size(18.dp))
                        }
                    },
                )
            }
            TextButton(onClick = onNewFile, enabled = current != null) {
                Icon(Icons.Default.Add, contentDescription = null, Modifier.size(18.dp))
                Text("  Berkas baru")
            }
        }
    }
}
