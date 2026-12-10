package com.sour.duoremote.ui.files

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import com.sour.duoremote.protocol.file.FileEntry

enum class FilesTab(val label: String) {
    BROWSE("浏览"),
    QUEUE("队列"),
}

/**
 * Activity-scoped focus/tab state for the file page. The remote listing and transfer progress
 * live in [com.sour.duoremote.session.FileTransferState]; only presentation state lives here so
 * the bottom Presentation can be rebuilt without losing the selected row.
 */
class FilesUiState {
    var tab by mutableStateOf(FilesTab.BROWSE)
    var index by mutableStateOf(0)
    var error by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)
    var pathEditorOpen by mutableStateOf(false)
    var pathDraft by mutableStateOf(TextFieldValue(""))
    var marked by mutableStateOf<Map<String, FileEntry>>(emptyMap())
        private set

    val markedEntries: List<FileEntry>
        get() = marked.values.filterNot { it.isDirectory }.sortedBy { it.name.lowercase() }

    fun isMarked(entry: FileEntry): Boolean = entry.fullPath in marked

    fun toggleMarked(entry: FileEntry) {
        if (entry.isDirectory) return
        marked = if (entry.fullPath in marked) marked - entry.fullPath else marked + (entry.fullPath to entry)
    }

    fun clearMarked() {
        marked = emptyMap()
    }

    fun openPathEditor(current: String) {
        pathDraft = TextFieldValue(current, selection = TextRange(current.length))
        pathEditorOpen = true
    }

    fun closePathEditor() {
        pathEditorOpen = false
    }

    fun reset() {
        tab = FilesTab.BROWSE
        index = 0
        error = null
        notice = null
        pathEditorOpen = false
        pathDraft = TextFieldValue("")
        marked = emptyMap()
    }

    fun select(index: Int) {
        if (index >= 0) this.index = index
    }

    fun moveIndex(delta: Int, count: Int) {
        if (count <= 0) {
            index = 0
            return
        }
        index = (index + delta + count) % count
    }

    fun moveTab(delta: Int) {
        val values = FilesTab.entries
        tab = values[(tab.ordinal + delta + values.size) % values.size]
    }

    fun clamp(count: Int) {
        index = index.coerceIn(0, maxOf(0, count - 1))
    }
}

private val drivePrefix = Regex("""^[A-Za-z]:""")

/**
 * Turns typed input into a remote path. Absolute Windows/POSIX paths are normalized in place;
 * anything else is resolved against the current directory. Returns null for blank input.
 */
fun normalizeRemotePath(input: String, current: String): String? {
    val raw = input.trim()
    if (raw.isEmpty()) return null

    val windows = drivePrefix.containsMatchIn(raw) || raw.startsWith("\\\\")
    val posix = raw.startsWith("/")
    if (!windows && !posix) {
        val separator = if ('\\' in current) '\\' else '/'
        val base = current.trimEnd('\\', '/')
        if (base.isEmpty()) return null
        val tail = raw.replace(if (separator == '\\') '/' else '\\', separator)
        return "$base$separator$tail"
    }

    val separator = if (posix) '/' else '\\'
    val path = raw.replace(if (posix) '\\' else '/', separator)
    if (posix) {
        val body = path.split('/').filter { it.isNotEmpty() }.joinToString("/")
        return "/$body"
    }

    val unc = path.startsWith("\\\\")
    val rest = if (unc) path.drop(2) else path
    val parts = rest.split('\\').filter { it.isNotEmpty() }
    if (parts.isEmpty()) return null
    val body = parts.joinToString("\\")
    val prefix = if (unc) "\\\\" else ""
    // A bare drive ("C:") means the drive root; other paths drop the trailing separator.
    return if (parts.size == 1 && parts[0].endsWith(':')) "$prefix$body\\" else "$prefix$body"
}
