// SPDX-License-Identifier: GPL-3.0-only
package com.sour.duoremote.ui.screens.keysetup

import android.content.Context
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sour.duoremote.BuildConfig
import com.sour.duoremote.data.SecureStore
import com.sour.duoremote.protocol.keys.DexKeyExtractor
import com.sour.duoremote.ui.files.LocalEntry
import com.sour.duoremote.ui.files.LocalFileAccess
import com.sour.duoremote.ui.files.LocalFilesUiState
import com.sour.duoremote.ui.files.LocalLocation
import com.sour.duoremote.ui.files.LocalPickerMode
import com.sour.duoremote.ui.files.LocalVolume
import com.sour.duoremote.ui.files.LocalVolumeKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Shared state for the dual-screen first-use flow.
 *
 * The APK browser reuses [LocalFilesUiState] from the file-transfer page: the same volume
 * list, directory stack, parent pop with cursor restore and permission prompt. A small
 * explicit focus graph ([PickerZone]) keeps the gamepad on the same four regions as the
 * file page while letting Right or confirm jump straight from a file to the import action.
 */
class KeySetupController(
    private val context: Context,
    private val secure: SecureStore,
    private val scope: CoroutineScope,
    private val onReady: () -> Unit,
    private val onRequestPermission: () -> Unit,
    private val onExit: () -> Unit,
) {
    enum class Page { PERMISSION, SETUP, PICKER, VERIFYING, READY, ERROR }
    enum class PickerZone { VOLUMES, PATH, LIST, ACTIONS }
    enum class PickerNav { UP, DOWN, LEFT, RIGHT }

    var page by mutableStateOf(
        if (LocalFileAccess.hasAllFilesAccess(context)) Page.SETUP else Page.PERMISSION,
    )
        private set

    /** Reuses the file-transfer local browser state (stack/pop/selection/volumes). */
    private val browser = LocalFilesUiState()

    var pickerZone by mutableStateOf(PickerZone.LIST)
        private set
    var pickerVolumeIndex by mutableStateOf(0)
        private set
    /** 0 = parent/up, 1 = refresh. */
    var pickerPathIndex by mutableStateOf(0)
        private set
    /** 0 = import, 1 = secondary (上一级 / 返回). */
    var pickerActionIndex by mutableStateOf(0)
        private set

    var errorMessage by mutableStateOf<String?>(null)
        private set
    var fingerprintPrefix by mutableStateOf<String?>(null)
        private set
    var permissionDeniedOnce by mutableStateOf(false)
        private set

    private var loadJob: Job? = null
    private var lastPickerConfirmAt = 0L

    val volumes: List<LocalVolume>
        get() = browser.volumes
    val entries: List<LocalEntry>
        get() = browser.entries
    val rowIndex: Int
        get() = browser.index.coerceIn(0, maxOf(0, entries.size - 1))
    val selected: LocalEntry?
        get() = browser.selected?.takeIf { !it.isDirectory }
    val loading: Boolean
        get() = browser.loading
    val loadError: String?
        get() = browser.error
    val currentPath: String
        get() = browser.current?.path.orEmpty()
    val hasParent: Boolean
        get() = browser.stack.size > 1

    val currentVolume: LocalVolume?
        get() {
            val path = currentPath.trimEnd('/')
            if (path.isEmpty()) return null
            return volumes.firstOrNull { volume ->
                val root = volume.path.trimEnd('/')
                path == root || path.startsWith("$root/")
            } ?: volumes.firstOrNull { it.kind == LocalVolumeKind.INTERNAL }
        }

    val breadcrumb: String
        get() {
            val volume = currentVolume ?: return "本机存储"
            val root = volume.path.trimEnd('/')
            val relative = currentPath.trimEnd('/').removePrefix(root).trim('/')
            return if (relative.isEmpty()) {
                volume.label
            } else {
                volume.label + " / " + relative.split('/').joinToString(" / ")
            }
        }

    fun requestPermission() {
        permissionDeniedOnce = false
        onRequestPermission()
    }

    /** Called by the Activity on resume after the system all-files access page closes. */
    fun onResumeCheck() {
        val granted = LocalFileAccess.hasAllFilesAccess(context)
        if (granted && page == Page.PERMISSION) {
            permissionDeniedOnce = false
            page = Page.SETUP
        } else if (!granted && page == Page.PERMISSION) {
            if (permissionRequestAttempted) permissionDeniedOnce = true
        } else if (!granted && page == Page.PICKER) {
            permissionDeniedOnce = true
            browser.close()
            pickerZone = PickerZone.LIST
            page = Page.PERMISSION
        }
    }

    private var permissionRequestAttempted = false

    fun markPermissionRequestAttempted() {
        permissionRequestAttempted = true
    }

    fun openPicker() {
        if (page == Page.VERIFYING) return
        if (!LocalFileAccess.hasAllFilesAccess(context)) {
            page = Page.PERMISSION
            return
        }
        val vols = runCatching { LocalFileAccess.volumes(context) }.getOrDefault(emptyList())
        browser.open(LocalPickerMode.UPLOAD)
        browser.updateVolumes(vols)
        val internal = vols.firstOrNull { it.kind == LocalVolumeKind.INTERNAL }
            ?: vols.firstOrNull()
        val rootPath = internal?.path ?: Environment.getExternalStorageDirectory().absolutePath
        val volumeId = internal?.id ?: "vol:$rootPath"
        val download = File(rootPath, Environment.DIRECTORY_DOWNLOADS)
        val start = if (download.isDirectory) {
            LocalLocation(volumeId = volumeId, label = "Download", path = download.absolutePath)
        } else {
            LocalLocation(
                volumeId = volumeId,
                label = internal?.label ?: "本机存储",
                path = rootPath,
            )
        }
        browser.beginAt(start)
        pickerZone = PickerZone.LIST
        pickerVolumeIndex = vols.indexOfFirst { it.id == volumeId }.coerceAtLeast(0)
        pickerPathIndex = 0
        pickerActionIndex = 0
        errorMessage = null
        page = Page.PICKER
        loadCurrent()
    }

    fun selectVolume(volume: LocalVolume) {
        val index = volumes.indexOfFirst { it.id == volume.id }
        if (index >= 0) pickerVolumeIndex = index
        val location = LocalLocation(volume.id, volume.label, volume.path)
        browser.beginAt(location)
        pickerZone = PickerZone.LIST
        pickerPathIndex = 0
        pickerActionIndex = 0
        errorMessage = null
        loadCurrent()
    }

    fun openEntry(entry: LocalEntry) {
        val index = entries.indexOfFirst { it.path == entry.path }
        if (index >= 0) browser.select(index)
        if (entry.isDirectory) {
            val volume = currentVolume
            val location = LocalLocation(
                volumeId = volume?.id ?: "vol:${browser.current?.path.orEmpty()}",
                label = entry.name,
                path = entry.path,
            )
            browser.push(location)
            pickerZone = PickerZone.LIST
            pickerPathIndex = 0
            pickerActionIndex = 0
            errorMessage = null
            loadCurrent()
        } else {
            // Confirm on an APK jumps straight to the sticky import action on the right.
            pickerZone = PickerZone.ACTIONS
            pickerActionIndex = 0
            browser.reportError(null)
        }
    }

    fun up() {
        if (!hasParent) return
        val parent = browser.pop() ?: return
        pickerZone = PickerZone.LIST
        pickerActionIndex = 0
        loadCurrent()
    }

    fun refresh() {
        if (!LocalFileAccess.hasAllFilesAccess(context)) {
            page = Page.PERMISSION
            return
        }
        if (browser.current == null) return
        val vols = runCatching { LocalFileAccess.volumes(context) }.getOrDefault(emptyList())
        if (vols.isNotEmpty()) browser.updateVolumes(vols)
        browser.retry()
        loadCurrent()
    }

    private fun loadCurrent() {
        val location = browser.current ?: return
        if (!LocalFileAccess.hasAllFilesAccess(context)) {
            browser.showPermissionPrompt("需要文件访问权限")
            page = Page.PERMISSION
            return
        }
        val token = browser.loadToken
        loadJob?.cancel()
        loadJob = scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    LocalFileAccess.list(context, location)
                        .filter { entry ->
                            (entry.isDirectory || entry.name.endsWith(".apk", ignoreCase = true)) &&
                                !entry.name.startsWith(".")
                        }
                        .sortedWith(
                            compareByDescending<LocalEntry> { isLikelyOfficialTv(it.name) }
                                .thenByDescending { it.isDirectory }
                                .thenByDescending { it.modifiedTime }
                                .thenBy { it.name.lowercase() },
                        )
                }
            }
            result.fold(
                onSuccess = { browser.loaded(token, location, it) },
                onFailure = {
                    if (!LocalFileAccess.hasAllFilesAccess(context)) {
                        browser.showPermissionPrompt("需要文件访问权限")
                        page = Page.PERMISSION
                    } else {
                        browser.failed(token, "无法读取文件夹")
                    }
                },
            )
        }
    }

    fun movePickerFocus(nav: PickerNav) {
        if (page != Page.PICKER) return
        browser.reportError(null)
        when (pickerZone) {
            PickerZone.VOLUMES -> when (nav) {
                PickerNav.UP -> {
                    val count = volumes.size
                    if (count > 0) pickerVolumeIndex = (pickerVolumeIndex - 1 + count) % count
                }

                PickerNav.DOWN -> {
                    val count = volumes.size
                    if (count > 0) pickerVolumeIndex = (pickerVolumeIndex + 1) % count
                }

                PickerNav.RIGHT -> {
                    pickerZone = PickerZone.LIST
                    syncVolumeIndex()
                }

                PickerNav.LEFT -> Unit
            }

            PickerZone.PATH -> when (nav) {
                PickerNav.UP -> {
                    pickerZone = PickerZone.VOLUMES
                    syncVolumeIndex()
                }

                PickerNav.DOWN -> pickerZone = PickerZone.LIST
                PickerNav.LEFT, PickerNav.RIGHT -> {
                    pickerPathIndex = if (hasParent) 1 - pickerPathIndex else 1
                }
            }

            PickerZone.LIST -> when (nav) {
                PickerNav.UP -> {
                    if (rowIndex > 0) {
                        browser.select(rowIndex - 1)
                    } else {
                        pickerZone = PickerZone.PATH
                        pickerPathIndex = if (hasParent) 0 else 1
                    }
                }

                PickerNav.DOWN -> {
                    if (rowIndex < entries.lastIndex) browser.select(rowIndex + 1)
                }

                PickerNav.LEFT -> {
                    pickerZone = PickerZone.VOLUMES
                    syncVolumeIndex()
                }

                PickerNav.RIGHT -> {
                    pickerZone = PickerZone.ACTIONS
                    pickerActionIndex = if (selected != null) 0 else 1
                }
            }

            PickerZone.ACTIONS -> when (nav) {
                PickerNav.UP -> pickerActionIndex = if (selected != null) 0 else 1
                PickerNav.DOWN -> pickerActionIndex = 1
                PickerNav.LEFT -> pickerZone = PickerZone.LIST
                PickerNav.RIGHT -> Unit
            }
        }
    }

    /** Confirms the focused picker control; debounced against ghost DPAD_CENTER events. */
    fun activatePicker() {
        if (page != Page.PICKER) return
        val now = System.currentTimeMillis()
        if (now - lastPickerConfirmAt < 150L) return
        lastPickerConfirmAt = now
        browser.reportError(null)
        when (pickerZone) {
            PickerZone.VOLUMES -> {
                volumes.getOrNull(pickerVolumeIndex)?.let(::selectVolume)
            }

            PickerZone.PATH -> {
                if (pickerPathIndex == 0) {
                    up()
                } else {
                    refresh()
                }
            }

            PickerZone.LIST -> {
                entries.getOrNull(rowIndex)?.let(::openEntry)
            }

            PickerZone.ACTIONS -> {
                if (pickerActionIndex == 0) {
                    if (selected != null) importSelected() else {
                        pickerActionIndex = 1
                    }
                } else {
                    pickerBackOrUp()
                }
            }
        }
    }

    /** Secondary right-hand action: parent folder when possible, otherwise leave picker. */
    fun pickerBackOrUp() {
        if (page != Page.PICKER) return
        if (hasParent) {
            up()
        } else {
            browser.close()
            pickerZone = PickerZone.LIST
            pickerActionIndex = 0
            page = Page.SETUP
        }
    }

    private fun syncVolumeIndex() {
        val currentId = currentVolume?.id ?: return
        val index = volumes.indexOfFirst { it.id == currentId }
        if (index >= 0) pickerVolumeIndex = index
    }

    fun importSelected() {
        val entry = selected ?: return
        if (page == Page.VERIFYING) return
        page = Page.VERIFYING
        errorMessage = null
        fingerprintPrefix = null
        val apkFile = File(entry.path)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val extracted = DexKeyExtractor.extract(apkFile, BuildConfig.UU_KEY_FINGERPRINT)
                    secure.saveSigningKey(extracted.key)
                    extracted.fingerprintHex
                }
            }
            result.fold(
                onSuccess = {
                    fingerprintPrefix = BuildConfig.UU_KEY_FINGERPRINT.take(8)
                    page = Page.READY
                },
                onFailure = { error ->
                    errorMessage = when (error) {
                        is DexKeyExtractor.Failure.MissingApk -> "找不到所选文件"
                        is DexKeyExtractor.Failure.NoDex -> "该 APK 中没有 classes*.dex"
                        is DexKeyExtractor.Failure.KeyNotFound ->
                            "无法从该 APK 提取有效签名材料；请确认是官方 TV 3.5.0"
                        is DexKeyExtractor.Failure.ReadError -> "读取 APK 失败，请重新选择"
                        else -> "导入失败，请重试"
                    }
                    page = Page.ERROR
                },
            )
        }
    }

    fun continueToLogin() {
        if (page != Page.READY) return
        onReady()
    }

    fun reimport() {
        if (page == Page.VERIFYING) return
        browser.close()
        pickerZone = PickerZone.LIST
        pickerActionIndex = 0
        errorMessage = null
        fingerprintPrefix = null
        page = Page.SETUP
    }

    fun backToPicker() {
        if (page == Page.VERIFYING) return
        errorMessage = null
        page = Page.PICKER
        pickerZone = PickerZone.LIST
        pickerActionIndex = 0
        if (entries.isEmpty()) loadCurrent() else browser.reportError(null)
    }

    fun exit() = onExit()

    private fun isLikelyOfficialTv(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".apk") &&
            (lower.contains("tvproduction") || (lower.contains("3.5.0") && lower.contains("tv")))
    }

    /**
     * Handles B/Back. Returns true when a sub-page/folder was dismissed; false means the
     * caller should exit the first-use flow.
     */
    fun handleBack(): Boolean = when (page) {
        Page.PICKER -> {
            if (hasParent) {
                up()
            } else {
                browser.close()
                pickerZone = PickerZone.LIST
                pickerActionIndex = 0
                page = Page.SETUP
            }
            true
        }

        Page.ERROR -> {
            backToPicker()
            true
        }

        Page.VERIFYING, Page.READY -> true
        Page.PERMISSION, Page.SETUP -> false
    }
}
