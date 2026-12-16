package com.sour.duoremote.ui.files

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class LocalPickerMode { UPLOAD, DOWNLOAD }

enum class LocalVolumeKind { INTERNAL, SD, USB, OTHER }

/** A mounted storage volume shown on the left rail like a drive letter. */
data class LocalVolume(
    val id: String,
    val label: String,
    val path: String,
    val kind: LocalVolumeKind,
    val detail: String = "",
)

/** One entry in the in-app local browser. */
data class LocalEntry(
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val modifiedTime: Long,
    val path: String,
)

/**
 * A folder in the local browser. The stack in [LocalFilesUiState] is the navigation history, so
 * every volume shares one breadcrumb/up model.
 */
data class LocalLocation(
    val volumeId: String,
    val label: String,
    val path: String,
)

/**
 * Activity-scoped state for the app-built local file browser. It deliberately contains no
 * Android IO: [com.sour.duoremote.MainActivity] and the key-setup controller load listings, so
 * this state can be unit-tested and shared by the Activity and bottom Presentation.
 */
class LocalFilesUiState {
    var visible by mutableStateOf(false)
        private set
    var mode by mutableStateOf(LocalPickerMode.UPLOAD)
        private set
    var volumes by mutableStateOf<List<LocalVolume>>(emptyList())
        private set
    var stack by mutableStateOf<List<LocalLocation>>(emptyList())
        private set
    var entries by mutableStateOf<List<LocalEntry>>(emptyList())
        private set
    var index by mutableStateOf(0)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var permissionPrompt by mutableStateOf(false)
        private set
    private var pendingBackParent by mutableStateOf<String?>(null)
    private var pendingBackChild by mutableStateOf<String?>(null)
    var restoreFocusIndex by mutableStateOf<Int?>(null)
        private set

    /** Incremented on every navigation/load so a slow listing cannot replace a newer one. */
    var loadToken = 0
        private set

    val current: LocalLocation?
        get() = stack.lastOrNull()

    val currentVolumeId: String?
        get() = current?.volumeId

    val selected: LocalEntry?
        get() = entries.getOrNull(index.coerceIn(0, maxOf(0, entries.size - 1)))

    fun open(mode: LocalPickerMode) {
        this.mode = mode
        visible = true
        stack = emptyList()
        entries = emptyList()
        index = 0
        loading = false
        error = null
        permissionPrompt = false
        pendingBackParent = null
        pendingBackChild = null
        restoreFocusIndex = null
        loadToken++
    }

    fun updateVolumes(volumes: List<LocalVolume>) {
        this.volumes = volumes
    }

    fun beginAt(location: LocalLocation) {
        stack = listOf(location)
        entries = emptyList()
        index = 0
        loading = true
        error = null
        permissionPrompt = false
        pendingBackParent = null
        pendingBackChild = null
        restoreFocusIndex = null
        loadToken++
    }

    fun push(location: LocalLocation) {
        stack = stack + location
        entries = emptyList()
        index = 0
        loading = true
        error = null
        permissionPrompt = false
        pendingBackParent = null
        pendingBackChild = null
        restoreFocusIndex = null
        loadToken++
    }

    /** Removes the current folder and remembers it so the parent can restore its cursor. */
    fun pop(): LocalLocation? {
        if (stack.size <= 1) return null
        val child = current?.label
        stack = stack.dropLast(1)
        entries = emptyList()
        index = 0
        loading = true
        error = null
        permissionPrompt = false
        val parent = stack.lastOrNull()
        pendingBackParent = parent?.path
        pendingBackChild = child
        restoreFocusIndex = null
        loadToken++
        return parent
    }

    fun retry() {
        if (current == null) return
        entries = emptyList()
        index = 0
        loading = true
        error = null
        pendingBackParent = null
        pendingBackChild = null
        restoreFocusIndex = null
        loadToken++
    }

    /** Applies the folder cursor once the parent listing has finished loading. */
    fun applyPendingBackSelection(path: String?, entries: List<LocalEntry>, loading: Boolean) {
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

    fun consumeRestoreFocus(): Int? {
        val value = restoreFocusIndex ?: return null
        restoreFocusIndex = null
        return value
    }

    fun showPermissionPrompt(message: String? = null) {
        stack = emptyList()
        entries = emptyList()
        index = 0
        loading = false
        error = message
        permissionPrompt = true
        loadToken++
    }

    fun loaded(token: Int, location: LocalLocation, list: List<LocalEntry>) {
        if (token != loadToken || current != location) return
        entries = list
        index = 0
        loading = false
        error = null
        applyPendingBackSelection(location.path, list, loading = false)
    }

    fun failed(token: Int, message: String) {
        if (token != loadToken) return
        entries = emptyList()
        index = 0
        loading = false
        error = message
    }

    fun select(index: Int) {
        if (index >= 0) this.index = index
    }

    fun reportError(message: String?) {
        error = message
    }

    fun close() {
        visible = false
        volumes = emptyList()
        stack = emptyList()
        entries = emptyList()
        index = 0
        loading = false
        error = null
        permissionPrompt = false
        pendingBackParent = null
        pendingBackChild = null
        restoreFocusIndex = null
        loadToken++
    }
}
