package com.rustide.android.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.rustide.android.core.AutoEdit
import com.rustide.android.core.TextPositions

/** Permintaan melompat ke baris/kolom; dibandingkan lewat referensi agar bisa diulang ke posisi yang sama. */
class JumpRequest(val line: Int, val column: Int)

/** Satu berkas yang terbuka di tab: teks, undo/redo, posisi scroll, dan status simpan. */
@Stable
class EditorDocument(val path: String, initialText: String) {

    var value by mutableStateOf(TextFieldValue(initialText))
        private set

    var savedText by mutableStateOf(initialText)
        private set

    var jumpRequest by mutableStateOf<JumpRequest?>(null)
        private set

    var flashLine by mutableStateOf<Int?>(null)
        private set

    var canUndo by mutableStateOf(false)
        private set

    var canRedo by mutableStateOf(false)
        private set

    val vScroll = ScrollState(0)
    val hScroll = ScrollState(0)

    val title: String get() = path.removePrefix("src/")
    val isRust: Boolean get() = path.endsWith(".rs")
    val isDirty: Boolean get() = value.text != savedText

    private val undoStack = ArrayDeque<TextFieldValue>()
    private val redoStack = ArrayDeque<TextFieldValue>()
    private var lastEditAt = 0L

    fun onUserEdit(new: TextFieldValue, nowMs: Long) {
        val old = value
        if (new.text == old.text) {
            value = new
            return
        }
        var next = new
        if (new.composition == null && new.selection.collapsed) {
            AutoEdit.process(old.text, old.selection.start, old.selection.collapsed, new.text, new.selection.start)
                ?.let { next = TextFieldValue(it.text, TextRange(it.cursor)) }
        }
        if (undoStack.isEmpty() || nowMs - lastEditAt > GROUP_MS) pushUndo(old)
        lastEditAt = nowMs
        redoStack.clear()
        flashLine = null
        value = next
        refreshFlags()
    }

    /** Menyisipkan [text] di kursor (mengganti seleksi); kursor mundur [back] karakter dari ujung sisipan. */
    fun insert(text: String, back: Int, nowMs: Long) {
        val v = value
        val start = v.selection.min
        val end = v.selection.max
        val newText = v.text.replaceRange(start, end, text)
        onUserEdit(TextFieldValue(newText, TextRange(start + text.length - back)), nowMs)
    }

    fun replaceAll(text: String) {
        pushUndo(value)
        redoStack.clear()
        lastEditAt = 0L
        flashLine = null
        value = TextFieldValue(text, TextRange(value.selection.start.coerceAtMost(text.length)))
        refreshFlags()
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(value)
        value = previous
        lastEditAt = 0L
        flashLine = null
        refreshFlags()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(value)
        value = next
        lastEditAt = 0L
        flashLine = null
        refreshFlags()
    }

    fun markSaved(text: String) {
        savedText = text
    }

    fun requestJump(line: Int, column: Int) {
        jumpRequest = JumpRequest(line, column)
    }

    fun applyJump(request: JumpRequest) {
        val offset = TextPositions.offsetOf(value.text, request.line, request.column)
        value = TextFieldValue(value.text, TextRange(offset))
        flashLine = request.line
    }

    fun clearJump(request: JumpRequest) {
        if (jumpRequest === request) jumpRequest = null
    }

    private fun pushUndo(v: TextFieldValue) {
        undoStack.addLast(v)
        if (undoStack.size > MAX_HISTORY) undoStack.removeFirst()
    }

    private fun refreshFlags() {
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
    }

    private companion object {
        const val GROUP_MS = 700L
        const val MAX_HISTORY = 200
    }
}
