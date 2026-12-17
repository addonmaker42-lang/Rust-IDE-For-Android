@file:OptIn(ExperimentalMaterial3Api::class)

package com.rustide.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.rustide.android.data.Backend
import com.rustide.android.data.ProjectTemplate
import com.rustide.android.data.Settings
import com.rustide.android.data.Templates
import com.rustide.android.data.ToolchainOptions
import kotlin.math.roundToInt

@Composable
fun NewProjectDialog(onDismiss: () -> Unit, onCreate: (String, ProjectTemplate) -> Unit) {
    var name by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(Templates.all.first()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Proyek baru") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { input ->
                        name = input.filter { it.code < 128 && (it.isLetterOrDigit() || it == '_' || it == '-') }.take(40)
                    },
                    label = { Text("Nama proyek") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Templates.all.forEach { template ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = template == selected, role = Role.RadioButton, onClick = { selected = template }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = template == selected, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(template.label)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onCreate(name, selected) }) { Text("Buat proyek") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
fun NewFileDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Berkas baru") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { input ->
                    name = input.filter { it.code < 128 && (it.isLetterOrDigit() || it == '_' || it == '/' || it == '.') }.take(60)
                },
                label = { Text("Nama modul") },
                supportingText = { Text("Contoh: utils atau net/http") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onCreate(name) }) { Text("Buat berkas") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
fun ConfirmDialog(title: String, message: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
fun SettingsDialog(
    settings: Settings,
    termuxInstalled: Boolean,
    termuxPermitted: Boolean,
    onChange: ((Settings) -> Settings) -> Unit,
    onGrantTermuxPermission: () -> Unit,
    onInstallRust: () -> Unit,
    onDismiss: () -> Unit,
) {
    var fontSize by remember { mutableFloatStateOf(settings.fontSize.toFloat()) }
    val termux = settings.backend == Backend.TERMUX
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pengaturan") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Backend build", style = MaterialTheme.typography.labelLarge)
                ChipRow(Backend.options.map { it.first }, settings.backend, { id -> Backend.options.first { it.first == id }.second }) { value ->
                    onChange { it.copy(backend = value) }
                }
                if (termux) {
                    Text(
                        "Cargo berjalan di Termux pada perangkat ini. Mendukung dependensi crate lewat Cargo.toml, " +
                            "toolchain mengikuti yang terpasang di Termux.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        if (termuxInstalled) "Termux: terpasang" else "Termux: belum terpasang (pasang dari F-Droid atau GitHub)",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        if (termuxPermitted) "Izin RUN_COMMAND: diberikan" else "Izin RUN_COMMAND: belum diberikan",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onGrantTermuxPermission, enabled = termuxInstalled && !termuxPermitted) {
                            Text("Beri izin")
                        }
                        TextButton(onClick = onInstallRust, enabled = termuxInstalled && termuxPermitted) {
                            Text("Pasang Rust")
                        }
                    }
                    Text(
                        "Sekali saja, di Termux jalankan:\necho 'allow-external-apps=true' >> ~/.termux/termux.properties\n" +
                            "lalu tutup paksa dan buka lagi Termux.",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                } else {
                    Text("Channel Rust", style = MaterialTheme.typography.labelLarge)
                    ChipRow(ToolchainOptions.channels, settings.channel) { value -> onChange { it.copy(channel = value) } }
                    Text("Edisi", style = MaterialTheme.typography.labelLarge)
                    ChipRow(ToolchainOptions.editions, settings.edition) { value -> onChange { it.copy(edition = value) } }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Mode release (dioptimasi)", Modifier.weight(1f))
                    Switch(checked = settings.release, onCheckedChange = { value -> onChange { it.copy(release = value) } })
                }
                Text("Ukuran font: ${fontSize.roundToInt()} sp", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = fontSize,
                    onValueChange = { fontSize = it },
                    onValueChangeFinished = { onChange { it.copy(fontSize = fontSize.roundToInt()) } },
                    valueRange = 10f..22f,
                    steps = 11,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Selesai") } },
    )
}

@Composable
private fun ChipRow(
    options: List<String>,
    selected: String,
    label: (String) -> String = { it },
    onSelect: (String) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
        }
    }
}
