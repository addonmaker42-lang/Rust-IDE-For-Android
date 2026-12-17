package com.rustide.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rustide.android.core.RustLexer
import com.rustide.android.ui.theme.LocalSyntaxPalette
import com.rustide.android.ui.theme.SyntaxPalette

object RustHighlighter {
    fun highlight(text: String, palette: SyntaxPalette): AnnotatedString = buildAnnotatedString {
        append(text)
        for (token in RustLexer.tokenize(text)) {
            addStyle(palette.style(token.kind), token.start, token.end)
        }
    }
}

/** Warna sintaks Rust; memoisasi hasil terakhir agar perubahan kursor tidak men-tokenisasi ulang. */
private class RustVisualTransformation(private val palette: SyntaxPalette) : VisualTransformation {
    private var lastText: String? = null
    private var lastResult: AnnotatedString? = null

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val cached = if (raw == lastText) lastResult else null
        val styled = cached ?: RustHighlighter.highlight(raw, palette).also {
            lastText = raw
            lastResult = it
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

@Composable
fun CodeEditor(
    doc: EditorDocument,
    fontSizeSp: Int,
    onEdit: (EditorDocument, TextFieldValue) -> Unit,
    onInsert: (String, Int) -> Unit,
    onRun: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSyntaxPalette.current
    val density = LocalDensity.current
    val textStyle = remember(fontSizeSp, palette) {
        TextStyle(
            color = palette.plain,
            fontFamily = FontFamily.Monospace,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * 1.5f).sp,
        )
    }
    val gutterStyle = remember(textStyle, palette) { textStyle.copy(color = palette.gutter, textAlign = TextAlign.End) }
    val transformation: VisualTransformation = remember(palette, doc.isRust) {
        if (doc.isRust) RustVisualTransformation(palette) else VisualTransformation.None
    }
    val lineHeightPx = with(density) { textStyle.lineHeight.toPx() }

    val value = doc.value
    val lineCount = remember(value.text) { value.text.count { it == '\n' } + 1 }
    val gutterText = remember(lineCount) { (1..lineCount).joinToString("\n") }
    val verticalPadding = 8.dp

    // Lompat ke baris error: gulir dulu, baru hapus permintaan (menghapus lebih awal membatalkan animasi).
    LaunchedEffect(doc.jumpRequest) {
        val request = doc.jumpRequest ?: return@LaunchedEffect
        doc.applyJump(request)
        doc.vScroll.animateScrollTo(((request.line - 4).coerceAtLeast(0) * lineHeightPx).toInt())
        doc.clearJump(request)
    }

    BoxWithConstraints(modifier.fillMaxSize().background(palette.background)) {
        val viewportWidth = maxWidth
        val viewportHeight = maxHeight
        Row(
            Modifier
                .fillMaxSize()
                .verticalScroll(doc.vScroll)
                .drawBehind {
                    val line = doc.flashLine
                    if (line != null) {
                        drawRect(
                            color = palette.flash,
                            topLeft = Offset(0f, verticalPadding.toPx() + (line - 1) * lineHeightPx),
                            size = Size(size.width, lineHeightPx),
                        )
                    }
                }
                .padding(vertical = verticalPadding),
        ) {
            Text(
                text = gutterText,
                style = gutterStyle,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Box(Modifier.horizontalScroll(doc.hScroll)) {
                BasicTextField(
                    value = value,
                    onValueChange = { onEdit(doc, it) },
                    textStyle = textStyle,
                    cursorBrush = SolidColor(palette.cursor),
                    visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii,
                    ),
                    modifier = Modifier
                        .widthIn(min = viewportWidth - 56.dp)
                        .heightIn(min = viewportHeight - verticalPadding * 2)
                        .padding(end = 24.dp)
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when {
                                event.key == Key.Tab && !event.isCtrlPressed -> {
                                    onInsert("    ", 0)
                                    true
                                }
                                event.isCtrlPressed && event.key == Key.Z && !event.isShiftPressed -> {
                                    onUndo()
                                    true
                                }
                                event.isCtrlPressed && (event.key == Key.Y || (event.key == Key.Z && event.isShiftPressed)) -> {
                                    onRedo()
                                    true
                                }
                                event.isCtrlPressed && event.key == Key.Enter -> {
                                    onRun()
                                    true
                                }
                                else -> false
                            }
                        },
                )
            }
        }
    }
}
