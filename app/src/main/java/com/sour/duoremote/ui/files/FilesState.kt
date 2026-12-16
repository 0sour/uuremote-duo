package com.sour.duoremote.ui.files

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.sour.duoremote.protocol.file.FileEntry
import com.sour.duoremote.session.FileTransferState

/** New file-transfer flow pages, matching the v2 prototype. */
enum class FilesScreenPage {
    HOME,
    QUEUE,
    DOWNLOAD_REMOTE,
    DOWNLOAD_LOCAL,
    UPLOAD_LOCAL,
    UPLOAD_REMOTE,
}

enum class FilesQueueTab { QUEUE, HISTORY }

enum class FilesHistoryFilter(val label: String) {
    ALL("全部"),
    COMPLETED("已完成"),
    FAILED("失败/取消"),
}

/** A file or folder selected for a pending transfer (remote download or local upload). */
data class TransferPick(
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    /** Full remote path for remote picks, full local path for local picks. */
    val path: String,
)

data class PendingTransfer(
    val upload: Boolean,
    val items: List<TransferPick>,
)

/**
 * Activity-scoped presentation state for the file page. The remote listing and transfer
 * progress live in [com.sour.duoremote.session.FileTransferState]; only navigation, draft and
 * selection state lives here so the bottom Presentation can be rebuilt without losing them.
 */
class FilesUiState {
    var index by mutableStateOf(0)
    var error by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)
    var pathEditorOpen by mutableStateOf(false)
    var pathDraft by mutableStateOf(TextFieldValue(""))
    private var pendingBackParent by mutableStateOf<String?>(null)
    private var pendingBackChild by mutableStateOf<String?>(null)
    var restoreFocusIndex by mutableStateOf<Int?>(null)
        private set

    var screen by mutableStateOf(FilesScreenPage.HOME)
    var queueTab by mutableStateOf(FilesQueueTab.QUEUE)
    var historyFilter by mutableStateOf(FilesHistoryFilter.ALL)
    var remoteSelected by mutableStateOf<Map<String, TransferPick>>(emptyMap())
        private set
    var localSelected by mutableStateOf<Map<String, TransferPick>>(emptyMap())
        private set
    var pendingTransfer by mutableStateOf<PendingTransfer?>(null)
        private set
    var clearHistoryConfirm by mutableStateOf(false)

    val remotePicks: List<TransferPick>
        get() = remoteSelected.values.toList()
    val localPicks: List<TransferPick>
        get() = localSelected.values.toList()

    fun clearRemoteSelection() {
        remoteSelected = emptyMap()
    }

    fun clearLocalSelection() {
        localSelected = emptyMap()
    }

    fun toggleRemotePick(entry: FileEntry, basePath: String) {
        val fullPath = entry.fullPath.ifBlank { FileTransferState.childOf(basePath, entry.name) }
        remoteSelected = if (fullPath in remoteSelected) {
            remoteSelected - fullPath
        } else {
            remoteSelected + (fullPath to TransferPick(
                name = entry.name,
                isDirectory = entry.isDirectory,
                size = if (entry.isDirectory) 0L else entry.size.coerceAtLeast(0L),
                path = fullPath,
            ))
        }
    }

    fun removeRemotePick(path: String) {
        remoteSelected = remoteSelected - path
    }

    fun toggleLocalPick(entry: LocalEntry) {
        localSelected = if (entry.path in localSelected) {
            localSelected - entry.path
        } else {
            localSelected + (entry.path to TransferPick(
                name = entry.name,
                isDirectory = entry.isDirectory,
                size = if (entry.isDirectory) 0L else entry.size.coerceAtLeast(0L),
                path = entry.path,
            ))
        }
    }

    fun removeLocalPick(path: String) {
        localSelected = localSelected - path
    }

    fun beginDownloadPending() {
        if (remoteSelected.isEmpty()) return
        pendingTransfer = PendingTransfer(upload = false, items = remotePicks)
    }

    fun beginUploadPending() {
        if (localSelected.isEmpty()) return
        pendingTransfer = PendingTransfer(upload = true, items = localPicks)
    }

    fun clearPendingTransfer() {
        pendingTransfer = null
    }

    fun consumeRestoreFocus(): Int? {
        val value = restoreFocusIndex ?: return null
        restoreFocusIndex = null
        return value
    }

    fun openPathEditor(current: String) {
        pathDraft = TextFieldValue(current, selection = TextRange(current.length))
        pathEditorOpen = true
    }

    fun closePathEditor() {
        pathEditorOpen = false
    }

    fun reset() {
        index = 0
        error = null
        notice = null
        pathEditorOpen = false
        pathDraft = TextFieldValue("")
        pendingBackParent = null
        pendingBackChild = null
        screen = FilesScreenPage.HOME
        queueTab = FilesQueueTab.QUEUE
        historyFilter = FilesHistoryFilter.ALL
        remoteSelected = emptyMap()
        localSelected = emptyMap()
        pendingTransfer = null
        clearHistoryConfirm = false
        restoreFocusIndex = null
    }

    fun rememberBackSelection(parentPath: String, childName: String) {
        pendingBackParent = parentPath
        pendingBackChild = childName
    }

    fun clearPendingBackSelection() {
        pendingBackParent = null
        pendingBackChild = null
    }

    /** Applies the folder cursor once the parent listing has finished loading. */
    fun applyPendingBackSelection(path: String, entries: List<FileEntry>, loading: Boolean) {
        val parent = pendingBackParent ?: return
        if (loading || path != parent) return
        val child = pendingBackChild
        pendingBackParent = null
        pendingBackChild = null
        if (child == null) return
        val found = entries.indexOfFirst { it.name.equals(child, ignoreCase = true) }
        if (found >= 0) {
            index = found
            restoreFocusIndex = found
        }
    }

    fun select(index: Int) {
        if (index >= 0) this.index = index
    }

    fun clamp(count: Int) {
        index = index.coerceIn(0, maxOf(0, count - 1))
    }
}

/** Last path component, used to restore the folder cursor when returning to its parent. */
fun pathLeafName(path: String): String? {
    val normalized = path.trimEnd('\\', '/')
    if (normalized.isEmpty()) return null
    val index = normalized.lastIndexOfAny(charArrayOf('\\', '/'))
    return normalized.substring(index + 1).takeIf { it.isNotBlank() }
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
        val tail = raw.replace(if (separator == '\\') '/' else '\\', separator)
            .trimStart('\\', '/')
        if (base.isEmpty()) {
            return if (current.startsWith("/")) "/$tail" else null
        }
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
