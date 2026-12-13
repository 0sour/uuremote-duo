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

/** Directional focus zones; every action is reachable with the D-pad and confirm. */
enum class FilesRegion {
    RAIL,
    TABS,
    PATH,
    LIST,
    ACTIONS,
}

/**
 * Focusable destinations in the left rail, top to bottom. Tabs live above the list.
 * Drives are fixed buttons and never mirror the current folder path; going up is B/back.
 */
sealed interface FilesRailItem {
    data class Drive(val path: String) : FilesRailItem
    data object Local : FilesRailItem
    data object Path : FilesRailItem
}

fun filesRailItems(drives: List<String>): List<FilesRailItem> = buildList {
    drives.forEach { add(FilesRailItem.Drive(it)) }
    add(FilesRailItem.Local)
    add(FilesRailItem.Path)
}

/**
 * Activity-scoped focus/tab state for the file page. The remote listing and transfer progress
 * live in [com.sour.duoremote.session.FileTransferState]; only presentation state lives here so
 * the bottom Presentation can be rebuilt without losing the selected row.
 */
class FilesUiState {
    var tab by mutableStateOf(FilesTab.BROWSE)
    var index by mutableStateOf(0)
    var region by mutableStateOf(FilesRegion.LIST)
    var railIndex by mutableStateOf(0)
    /** 0 = browse tab, 1 = queue tab, 2 = refresh; only used while [region] is TABS. */
    var tabCursor by mutableStateOf(0)
    /** Index into the right-hand action list while [region] is ACTIONS. */
    var actionIndex by mutableStateOf(0)
    var queueIndex by mutableStateOf(0)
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
        region = FilesRegion.LIST
        railIndex = 0
        tabCursor = 0
        actionIndex = 0
        queueIndex = 0
        error = null
        notice = null
        pathEditorOpen = false
        pathDraft = TextFieldValue("")
        marked = emptyMap()
    }

    fun select(index: Int) {
        if (index >= 0) this.index = index
    }

    fun moveTab(delta: Int) {
        val values = FilesTab.entries
        tab = values[(tab.ordinal + delta + values.size) % values.size]
    }

    fun clamp(count: Int) {
        index = index.coerceIn(0, maxOf(0, count - 1))
    }

    /** Keeps the rail cursor valid when the drive list changes. */
    fun clampRail(drives: List<String>) {
        railIndex = railIndex.coerceIn(0, filesRailItems(drives).lastIndex)
    }

    fun moveRail(delta: Int, drives: List<String>) {
        val count = filesRailItems(drives).size
        railIndex = (railIndex + delta + count) % count
    }

    fun clampQueue(count: Int) {
        queueIndex = queueIndex.coerceIn(0, maxOf(0, count - 1))
    }

    /** Three tab-row targets: browse, queue, refresh. */
    fun moveTabCursor(delta: Int) {
        tabCursor = (tabCursor + delta + 3) % 3
    }

    fun clampAction(count: Int) {
        actionIndex = actionIndex.coerceIn(0, maxOf(0, count - 1))
    }

    fun moveAction(delta: Int, count: Int) {
        if (count <= 0) {
            actionIndex = 0
            return
        }
        actionIndex = (actionIndex + delta + count) % count
    }
}

/** Right-hand detail actions, triggered by their shortcut keys or touch. */
enum class FilesDetailAction {
    OPEN,
    DOWNLOAD,
    MARK,
    UPLOAD,
}

fun filesDetailActions(selected: FileEntry?): List<FilesDetailAction> = when {
    selected == null -> listOf(FilesDetailAction.UPLOAD)
    selected.isDirectory -> listOf(
        FilesDetailAction.OPEN,
        FilesDetailAction.DOWNLOAD,
        FilesDetailAction.UPLOAD,
    )

    else -> listOf(
        FilesDetailAction.DOWNLOAD,
        FilesDetailAction.MARK,
        FilesDetailAction.UPLOAD,
    )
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
