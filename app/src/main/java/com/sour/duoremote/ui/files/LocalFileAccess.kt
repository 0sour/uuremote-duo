package com.sour.duoremote.ui.files

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * Local storage access for the in-app browser.
 *
 * The app requests All files access (`MANAGE_EXTERNAL_STORAGE` on Android 11+, legacy storage
 * permission on older releases) so the rail can list the device's storage volumes — internal
 * storage, SD card and USB drives — and browse them with the same design as the remote drives.
 */
object LocalFileAccess {

    private const val MIME_FALLBACK = "application/octet-stream"
    private const val MAX_TREE_DEPTH = 64
    private const val MAX_TREE_FILES = 5_000

    fun hasAllFilesAccess(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager()
        }
        val read = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE,
        )
        val write = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        )
        return read == PackageManager.PERMISSION_GRANTED &&
            write == PackageManager.PERMISSION_GRANTED
    }

    /** Mounted storage volumes in a stable order: internal first, then SD/USB. */
    fun volumes(context: Context): List<LocalVolume> {
        val result = ArrayList<LocalVolume>()
        val seen = HashSet<String>()
        fun add(dir: File?, volume: StorageVolume?) {
            if (dir == null || !dir.isDirectory) return
            val path = dir.absolutePath
            if (!seen.add(path)) return
            val desc = volume?.let {
                runCatching { it.getDescription(context) }.getOrNull()
            }.orEmpty()
            val primary = volume?.isPrimary == true ||
                path == Environment.getExternalStorageDirectory().absolutePath
            val kind = when {
                primary -> LocalVolumeKind.INTERNAL
                isUsbDescription(desc) -> LocalVolumeKind.USB
                isSdDescription(desc) -> LocalVolumeKind.SD
                volume?.isRemovable == true -> LocalVolumeKind.SD
                else -> LocalVolumeKind.OTHER
            }
            val label = when (kind) {
                LocalVolumeKind.INTERNAL -> "本机存储"
                LocalVolumeKind.SD -> "SD 卡"
                LocalVolumeKind.USB -> "U盘"
                LocalVolumeKind.OTHER -> desc.ifBlank { "外置存储" }
            }
            result += LocalVolume(
                id = "vol:$path",
                label = label,
                path = path,
                kind = kind,
                detail = path,
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val manager = context.getSystemService(StorageManager::class.java)
            manager?.storageVolumes?.forEach { volume ->
                val state = volume.state
                if (state == Environment.MEDIA_MOUNTED ||
                    state == Environment.MEDIA_MOUNTED_READ_ONLY
                ) {
                    val dir = runCatching { volume.directory }.getOrNull()
                    add(dir, volume)
                }
            }
        }
        if (result.isEmpty()) {
            add(Environment.getExternalStorageDirectory(), null)
            File("/storage").listFiles()?.forEach { dir ->
                if (dir.isDirectory && dir.name != "emulated" && dir.name != "self") {
                    add(dir, null)
                }
            }
            File("/mnt/media_rw").listFiles()?.forEach { dir ->
                if (dir.isDirectory && !File("/storage", dir.name).exists()) {
                    add(dir, null)
                }
            }
        }
        return result.sortedWith(
            compareBy<LocalVolume> { it.kind.ordinal }.thenBy { it.path },
        )
    }

    private fun isSdDescription(description: String): Boolean =
        description.contains("sd", ignoreCase = true) ||
            description.contains("memory card", ignoreCase = true) ||
            description.contains("卡")

    private fun isUsbDescription(description: String): Boolean =
        description.contains("usb", ignoreCase = true) ||
            description.contains("u盘", ignoreCase = true) ||
            description.contains("otg", ignoreCase = true) ||
            description.contains("drive", ignoreCase = true)

    fun list(context: Context, location: LocalLocation): List<LocalEntry> {
        val dir = File(location.path)
        if (!dir.isDirectory) error("不是文件夹")
        val files = dir.listFiles() ?: error("无法读取文件夹")
        return files.map { file ->
            LocalEntry(
                name = file.name,
                isDirectory = file.isDirectory,
                size = if (file.isDirectory) -1L else file.length(),
                modifiedTime = file.lastModified() / 1000L,
                path = file.absolutePath,
            )
        }.sortedWith(
            compareByDescending<LocalEntry> { it.isDirectory }
                .thenBy { it.name.lowercase() },
        )
    }

    fun openInput(context: Context, entry: LocalEntry): InputStream? {
        if (entry.isDirectory) return null
        return runCatching { File(entry.path).inputStream() }.getOrNull()
    }

    fun sizeOf(context: Context, entry: LocalEntry): Long {
        if (entry.size >= 0L) return entry.size
        return runCatching { File(entry.path).length() }.getOrDefault(-1L)
    }

    /**
     * Recursively collects a local folder for upload. Relative paths use `/` so they can be
     * turned into remote paths without ambiguity. Returns null when unreadable or too large.
     */
    fun collectTree(entry: LocalEntry): LocalTreeUpload? {
        if (!entry.isDirectory) return null
        val files = ArrayList<LocalTreeFile>()
        val folders = ArrayList<String>()
        val root = File(entry.path)
        val walk = runCatching {
            root.walkTopDown().maxDepth(MAX_TREE_DEPTH).forEach { file ->
                if (file == root) return@forEach
                val relative = file.relativeTo(root).invariantSeparatorsPath
                if (relative.isBlank()) return@forEach
                if (file.isDirectory) {
                    folders += relative
                } else {
                    require(files.size < MAX_TREE_FILES) { "too many files" }
                    files += LocalTreeFile(
                        relativePath = relative,
                        name = file.name,
                        size = file.length(),
                        modifiedTime = file.lastModified() / 1000L,
                        open = { runCatching { file.inputStream() }.getOrNull() },
                    )
                }
            }
        }
        return if (walk.isSuccess) LocalTreeUpload(files, folders) else null
    }

    /**
     * Creates a new file in [location], never overwriting an existing name. The returned delete
     * action removes the empty/partial file if the transfer cannot be started.
     */
    fun createOutput(
        context: Context,
        location: LocalLocation,
        requestedName: String,
    ): LocalOutput? {
        val safeName = safeSegment(requestedName).takeIf { !it.isNullOrBlank() } ?: "download.bin"
        return runCatching {
            val dir = File(location.path)
            if (!dir.isDirectory && !dir.mkdirs()) return null
            val name = uniqueName(dir.list()?.toSet().orEmpty(), safeName)
            val target = File(dir, name)
            val stream = FileOutputStream(target)
            val openUri = runCatching {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.files",
                    target,
                ).toString()
            }.getOrNull()
            LocalOutput(
                name = name,
                stream = stream,
                delete = {
                    runCatching { stream.close() }
                    runCatching { target.delete() }
                },
                openUri = openUri,
                mime = mimeFor(name),
            )
        }.getOrNull()
    }

    internal fun uniqueName(existing: Set<String>, requestedName: String): String {
        val lower = existing.mapTo(HashSet()) { it.lowercase() }
        if (requestedName.lowercase() !in lower) return requestedName
        val dot = requestedName.lastIndexOf('.')
        val base = if (dot > 0) requestedName.substring(0, dot) else requestedName
        val extension = if (dot > 0) requestedName.substring(dot) else ""
        var counter = 1
        while ("$base ($counter)$extension".lowercase() in lower) counter++
        return "$base ($counter)$extension"
    }

    internal fun mimeFor(name: String): String {
        val extension = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: MIME_FALLBACK
    }

    /**
     * Creates the destination folder for a remote-folder download. Files are then opened lazily
     * with [LocalFolderWriter.open] as the host manifest arrives.
     */
    fun createFolderWriter(
        context: Context,
        base: LocalLocation,
        requestedName: String,
    ): LocalFolderWriter? {
        val folderName = safeSegment(
            requestedName.substringAfterLast('/').substringAfterLast('\\'),
        ) ?: return null
        return runCatching {
            val parent = File(base.path)
            if (!parent.isDirectory && !parent.mkdirs()) return null
            val name = uniqueName(parent.list()?.toSet().orEmpty(), folderName)
            val root = File(parent, name)
            if (!root.mkdirs()) return null
            LocalFolderWriter(root, name)
        }.getOrNull()
    }
}

/** Writes one remote folder tree into a local directory. */
class LocalFolderWriter(
    private val root: File,
    val folderName: String,
) {
    fun open(relativePath: String): LocalOutput? {
        val segments = safePath(relativePath) ?: return null
        return runCatching {
            var parent = root
            for (segment in segments.dropLast(1)) {
                parent = File(parent, segment)
                if (!parent.isDirectory && !parent.mkdirs()) return null
            }
            val name = LocalFileAccess.uniqueName(
                parent.list()?.toSet().orEmpty(),
                segments.last(),
            )
            val target = File(parent, name)
            val stream = FileOutputStream(target)
            LocalOutput(
                name = name,
                stream = stream,
                delete = {
                    runCatching { stream.close() }
                    runCatching { target.delete() }
                },
            )
        }.getOrNull()
    }

    fun deleteRoot() {
        runCatching { root.deleteRecursively() }
    }
}

private fun safeSegment(value: String): String? {
    val name = value.trim()
    if (name.isEmpty() || name == "." || name == "..") return null
    if (name.contains('/') || name.contains('\\')) return null
    return name
}

private fun safePath(value: String): List<String>? {
    val parts = value.replace('\\', '/').split('/').filter { it.isNotBlank() }
    if (parts.isEmpty()) return null
    return parts.map { safeSegment(it) ?: return null }
}

data class LocalTreeFile(
    val relativePath: String,
    val name: String,
    val size: Long,
    val modifiedTime: Long,
    val open: () -> InputStream?,
)

data class LocalTreeUpload(
    val files: List<LocalTreeFile>,
    val folders: List<String>,
)

data class LocalOutput(
    val name: String,
    val stream: OutputStream,
    val delete: () -> Unit,
    /** Content URI that can be handed to ACTION_VIEW; null when no provider URI is available. */
    val openUri: String? = null,
    val mime: String = "application/octet-stream",
)
