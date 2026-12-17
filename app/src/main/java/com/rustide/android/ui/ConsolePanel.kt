package com.rustide.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rustide.android.core.ConsoleLine
import com.rustide.android.core.JumpTarget
import com.rustide.android.core.LineKind

data class ConsoleState(
    val visible: Boolean = false,
    val running: Boolean = false,
    val title: String = "",
    val success: Boolean? = null,
    val lines: List<ConsoleLine> = emptyList(),
) {
    fun plainText(): String = lines.joinToString("\n") { it.text }
}

@Composable
fun ConsolePanel(
    state: ConsoleState,
    onClose: () -> Unit,
    onCopy: () -> Unit,
    onOpen: (JumpTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val status = when {
        state.running -> "sedang berjalan…"
        state.success == true -> "berhasil"
        state.success == false -> "gagal"
        else -> ""
    }
    Surface(modifier = modifier, color = scheme.surfaceContainer) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = listOf(state.title, status).filter { it.isNotEmpty() }.joinToString(" · "),
                    style = MaterialTheme.typography.labelLarge,
                    color = when (state.success) {
                        true -> Color(0xFF3DDC84)
                        false -> scheme.error
                        null -> scheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onCopy, enabled = state.lines.isNotEmpty()) { Text("Salin") }
                IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Tutup konsol")
                }
            }
            if (state.running) LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) else HorizontalDivider()
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                state.lines.forEach { line -> ConsoleRow(line, onOpen) }
            }
        }
    }
}

@Composable
private fun ConsoleRow(line: ConsoleLine, onOpen: (JumpTarget) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val color = when (line.kind) {
        LineKind.Error -> scheme.error
        LineKind.Warning -> Color(0xFFE0A030)
        LineKind.Note -> scheme.secondary
        LineKind.Location -> scheme.primary
        LineKind.Dim -> scheme.onSurfaceVariant
        LineKind.Normal -> scheme.onSurface
    }
    val target = line.target
    Text(
        text = line.text.ifEmpty { " " },
        color = color,
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        softWrap = false,
        textDecoration = if (target != null) TextDecoration.Underline else null,
        modifier = if (target != null) Modifier.clickable { onOpen(target) }.padding(vertical = 2.dp) else Modifier,
    )
}
