package com.sour.duoremote.session

import android.content.Context
import com.google.gson.Gson

enum class TransferDirection { DOWNLOAD, UPLOAD }

enum class TransferItemType { FILE, FOLDER }

enum class QueueTaskStatus { WAITING, ACTIVE, PAUSED }

enum class TransferHistoryStatus { COMPLETED, FAILED, CANCELED }

/**
 * One task in the sequential transfer queue. A folder is a single task even though it expands
 * into several FTP file transfers internally.
 */
data class TransferTask(
    val id: Long = 0L,
    val direction: TransferDirection,
    val itemType: TransferItemType,
    val name: String,
    /** Remote path for downloads, local path for uploads. */
    val sourcePath: String,
    /** Local destination folder for downloads, remote destination folder for uploads. */
    val destinationDir: String,
    val size: Long = 0L,
    val progress: Float = 0f,
    val done: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val status: QueueTaskStatus = QueueTaskStatus.WAITING,
    val message: String? = null,
) {
    val targetPath: String
        get() = transferTargetPath(direction, destinationDir, name)
}

/** A finished task kept in the recent-history list (persisted across restarts). */
data class TransferHistoryItem(
    val id: Long = 0L,
    val direction: TransferDirection,
    val itemType: TransferItemType,
    val name: String,
    val sourcePath: String,
    val destinationDir: String,
    val size: Long = 0L,
    val status: TransferHistoryStatus = TransferHistoryStatus.COMPLETED,
    val message: String? = null,
    val timestamp: Long = 0L,
    /** FileProvider content URI for a completed downloaded file, if openable. */
    val openUri: String? = null,
    val mime: String? = null,
) {
    val targetPath: String
        get() = transferTargetPath(direction, destinationDir, name)
}

fun transferTargetPath(direction: TransferDirection, destinationDir: String, name: String): String =
    when (direction) {
        TransferDirection.DOWNLOAD -> joinLocalTransferPath(destinationDir, name)
        TransferDirection.UPLOAD -> joinRemoteTransferPath(destinationDir, name)
    }

fun joinLocalTransferPath(dir: String, name: String): String {
    val base = dir.trimEnd('/')
    return if (base.isEmpty()) "/$name" else "$base/$name"
}

fun joinRemoteTransferPath(dir: String, name: String): String {
    val base = dir.trimEnd('\\', '/')
    if (base.isEmpty()) return name
    val sep = if (base.contains('/') && !base.contains('\\') && !base.contains(':')) "/" else "\\"
    val tail = if (sep == "\\") name.replace('/', '\\') else name.replace('\\', '/')
    return "$base$sep$tail"
}

/** Basename of a remote or local path, used when retrying a history item. */
fun transferSourceName(path: String, fallback: String): String {
    val trimmed = path.trimEnd('/', '\\')
    val index = trimmed.lastIndexOfAny(charArrayOf('\\', '/'))
    val name = if (index >= 0) trimmed.substring(index + 1) else trimmed
    return name.ifBlank { fallback }
}

/** Persisted recent history; keeps the latest [MAX_HISTORY] entries. */
class TransferHistoryStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    fun load(): List<TransferHistoryItem> {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching {
            val items = gson.fromJson(raw, Array<TransferHistoryItem>::class.java)?.toList()
            items.orEmpty().filter { it.name.isNotBlank() }.sortedByDescending { it.timestamp }
        }.getOrElse { emptyList() }
    }

    fun save(items: List<TransferHistoryItem>) {
        runCatching {
            prefs.edit().putString(KEY_ITEMS, gson.toJson(items.take(MAX_HISTORY))).apply()
        }
    }

    companion object {
        const val MAX_HISTORY = 30
        private const val PREFS_NAME = "duo_transfer_history"
        private const val KEY_ITEMS = "items_v1"
    }
}
