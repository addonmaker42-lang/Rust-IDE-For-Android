package com.rustide.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class Symbol(val label: String, val text: String, val back: Int = 0)

private val SYMBOLS = listOf(
    Symbol("Tab", "    "),
    Symbol("{ }", "{}", 1),
    Symbol("( )", "()", 1),
    Symbol("[ ]", "[]", 1),
    Symbol("< >", "<>", 1),
    Symbol(";", ";"),
    Symbol(":", ":"),
    Symbol("::", "::"),
    Symbol("->", "->"),
    Symbol("=>", "=>"),
    Symbol("&", "&"),
    Symbol("*", "*"),
    Symbol("'", "'"),
    Symbol("\" \"", "\"\"", 1),
    Symbol("!", "!"),
    Symbol("_", "_"),
    Symbol("|", "|"),
    Symbol("?", "?"),
    Symbol("#[ ]", "#[]", 1),
    Symbol("//", "// "),
)

/** Baris pintasan di atas keyboard: undo/redo dan simbol yang sulit diketik di ponsel. */
@Composable
fun SymbolBar(
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onInsert: (String, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxWidth(), tonalElevation = 3.dp) {
        Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            BarKey("↶", enabled = canUndo, onClick = onUndo)
            BarKey("↷", enabled = canRedo, onClick = onRedo)
            LazyRow(verticalAlignment = Alignment.CenterVertically) {
                items(SYMBOLS) { symbol ->
                    BarKey(symbol.label, enabled = true, onClick = { onInsert(symbol.text, symbol.back) })
                }
            }
        }
    }
}

@Composable
private fun BarKey(label: String, enabled: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        fontFamily = FontFamily.Monospace,
        fontSize = 16.sp,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.35f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}
