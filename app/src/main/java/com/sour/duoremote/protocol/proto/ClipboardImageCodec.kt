package com.sour.duoremote.protocol.proto

/**
 * Clipboard format-list / data-block RPC family (`Main 21` field 9 and response `Main 22` field 5).
 *
 * Unlike the text quick path (`ClipboardCodec`, RPC field 10), images are pulled/pushed via
 * `ClipboardFormatListRequest` → `ClipboardFormatDataAsk` → 64 KiB `ClipboardDataBlock`s.
 * Windows image formats are DIB (CF_DIB=8 / CF_DIBV5=17); conversions here are pure Kotlin
 * so the codec can be covered by JVM unit tests.
 */
data class ClipboardFileEntry(
    val name: String,
    val attributes: Int,
    val lastWriteTime: Long,
    val size: Long,
)

sealed interface ClipboardIncoming {
    val id: Long

    data class FormatList(
        override val id: Long,
        val formatIds: List<Int>,
        val formatNames: List<String> = emptyList(),
        val hasAction: Int = 0,
        val autoSave: Boolean = false,
        val autoSaveDest: String = "",
    ) : ClipboardIncoming

    data class FormatAsk(override val id: Long, val formatId: Int, val blockKey: String) : ClipboardIncoming
    data class DataBlock(
        override val id: Long,
        val blockKey: String,
        val blockId: Int,
        val data: ByteArray,
    ) : ClipboardIncoming

    data class FormatConfirm(
        override val id: Long,
        val err: Int,
        val blockKey: String,
        val blockCount: Int,
    ) : ClipboardIncoming

    data class BlockConfirm(
        override val id: Long,
        val blockKey: String,
        val blockId: Int,
        val err: Int,
    ) : ClipboardIncoming

    data class FileDescListAsk(override val id: Long, val taskId: Int) : ClipboardIncoming
    data class FileDescListConfirm(
        override val id: Long,
        val taskId: Int,
        val segmentCount: Int,
        val err: Int,
    ) : ClipboardIncoming

    data class DescSegment(
        override val id: Long,
        val taskId: Int,
        val segmentId: Int,
        val entries: List<ClipboardFileEntry>,
    ) : ClipboardIncoming

    data class DescSegmentConfirm(
        override val id: Long,
        val taskId: Int,
        val segmentId: Int,
        val err: Int,
    ) : ClipboardIncoming

    data class FileContentsAsk(
        override val id: Long,
        val taskId: Int,
        val listIndex: Int,
        val flags: Int,
        val posOffset: Long,
        val requestedLen: Int,
    ) : ClipboardIncoming

    data class FileContentsConfirm(
        override val id: Long,
        val taskId: Int,
        val data: ByteArray,
        val err: Int,
        val posOffset: Long,
        val listIndex: Int,
    ) : ClipboardIncoming

    data class CancelAsk(override val id: Long, val taskId: Int) : ClipboardIncoming
    data class CancelConfirm(override val id: Long, val taskId: Int, val err: Int) : ClipboardIncoming
    data class AutoSaveComplete(
        override val id: Long,
        val totalCount: Int,
        val successCount: Int,
        val firstName: String,
    ) : ClipboardIncoming

    data class AutoSaveConfirm(override val id: Long, val err: Int) : ClipboardIncoming
}

object ClipboardImageCodec {

    const val FORMAT_DIB = 8
    const val FORMAT_DIBV5 = 17
    const val FORMAT_UNICODE_TEXT = 13
    const val FORMAT_FILE_GROUP_DESCRIPTOR = 0xc001
    const val FORMAT_FILE_CONTENTS = 0xc002
    const val CB_SUCCEEDED = 1
    const val CB_FAILED = 2
    const val BLOCK_BYTES = 65_536
    const val MAX_BLOCKS = 512
    const val MAX_IMAGE_BYTES = 34 * 1024 * 1024
    const val MAX_TEXT_BYTES = 2 * 1024 * 1024
    const val MAX_IMAGE_PIXELS = 8_294_400

    private const val MAIN_RPC_REQUEST = 21
    private const val MAIN_RPC_RESPONSE = 22

    fun encodeFormatList(
        seq: Long,
        timestamp: Long,
        id: Long,
        formatIds: List<Int>,
        formatNames: List<String> = emptyList(),
        hasAction: Int = 0,
        autoSave: Boolean = false,
        autoSaveDest: String = "",
    ): ByteArray {
        val list = ProtoWriter().apply {
            formatIds.forEachIndexed { index, formatId ->
                val format = ProtoWriter().apply {
                    integer(1, formatId.toLong())
                    text(2, formatNames.getOrElse(index) { "" })
                }.toByteArray()
                message(1, format)
            }
            if (hasAction != 0) integer(2, hasAction.toLong())
            if (autoSave) {
                val action = ProtoWriter().apply { text(1, autoSaveDest) }.toByteArray()
                message(3, action)
            }
        }.toByteArray()
        return encodeRequest(seq, timestamp, id, 1, list)
    }

    fun encodeFormatAsk(seq: Long, timestamp: Long, id: Long, formatId: Int, blockKey: String): ByteArray {
        val ask = ProtoWriter().apply {
            integer(1, formatId.toLong())
            text(2, blockKey)
            text(3, "")
        }.toByteArray()
        return encodeRequest(seq, timestamp, id, 2, ask)
    }

    fun encodeDataBlock(
        seq: Long,
        timestamp: Long,
        id: Long,
        blockKey: String,
        blockId: Int,
        data: ByteArray,
    ): ByteArray {
        val block = ProtoWriter().apply {
            text(1, blockKey)
            integer(2, blockId.toLong())
            message(3, data)
        }.toByteArray()
        return encodeRequest(seq, timestamp, id, 3, block)
    }

    fun encodeFormatListResponse(seq: Long, timestamp: Long, id: Long): ByteArray =
        encodeResponse(seq, timestamp, id, 1, ByteArray(0))

    fun encodeFormatConfirm(
        seq: Long,
        timestamp: Long,
        id: Long,
        err: Int,
        blockKey: String,
        blockCount: Int,
    ): ByteArray {
        val confirm = ProtoWriter().apply {
            integer(1, err.toLong())
            text(2, blockKey)
            integer(3, blockCount.toLong())
        }.toByteArray()
        return encodeResponse(seq, timestamp, id, 2, confirm)
    }

    fun encodeBlockConfirm(
        seq: Long,
        timestamp: Long,
        id: Long,
        blockKey: String,
        blockId: Int,
        err: Int,
    ): ByteArray {
        val confirm = ProtoWriter().apply {
            text(1, blockKey)
            integer(2, blockId.toLong())
            integer(3, err.toLong())
        }.toByteArray()
        return encodeResponse(seq, timestamp, id, 3, confirm)
    }

    fun encodeFileDescListAsk(seq: Long, timestamp: Long, id: Long, taskId: Int): ByteArray =
        encodeRequest(
            seq,
            timestamp,
            id,
            4,
            ProtoWriter().apply { integer(1, taskId.toLong()) }.toByteArray(),
        )

    fun encodeFileDescListConfirm(
        seq: Long,
        timestamp: Long,
        id: Long,
        taskId: Int,
        segmentCount: Int,
        err: Int,
    ): ByteArray = encodeResponse(
        seq,
        timestamp,
        id,
        4,
        ProtoWriter().apply {
            integer(1, taskId.toLong())
            integer(2, segmentCount.toLong())
            integer(3, err.toLong())
        }.toByteArray(),
    )

    fun encodeDescSegment(
        seq: Long,
        timestamp: Long,
        id: Long,
        taskId: Int,
        segmentId: Int,
        entries: List<ClipboardFileEntry>,
    ): ByteArray {
        val body = ProtoWriter().apply {
            integer(1, taskId.toLong())
            integer(2, segmentId.toLong())
            entries.forEach { entry ->
                val desc = ProtoWriter().apply {
                    text(1, entry.name)
                    integer(2, entry.attributes.toLong())
                    integer(3, entry.lastWriteTime)
                    integer(4, entry.size)
                }.toByteArray()
                message(3, desc)
            }
        }.toByteArray()
        return encodeRequest(seq, timestamp, id, 7, body)
    }

    fun encodeDescSegmentConfirm(
        seq: Long,
        timestamp: Long,
        id: Long,
        taskId: Int,
        segmentId: Int,
        err: Int,
    ): ByteArray = encodeResponse(
        seq,
        timestamp,
        id,
        7,
        ProtoWriter().apply {
            integer(1, taskId.toLong())
            integer(2, segmentId.toLong())
            integer(3, err.toLong())
        }.toByteArray(),
    )

    fun encodeFileContentsAsk(
        seq: Long,
        timestamp: Long,
        id: Long,
        taskId: Int,
        listIndex: Int,
        flags: Int,
        posOffset: Long,
        requestedLen: Int,
    ): ByteArray = encodeRequest(
        seq,
        timestamp,
        id,
        5,
        ProtoWriter().apply {
            integer(1, taskId.toLong())
            integer(2, listIndex.toLong())
            integer(3, flags.toLong())
            integer(4, posOffset)
            integer(5, requestedLen.toLong())
        }.toByteArray(),
    )

    fun encodeFileContentsConfirm(
        seq: Long,
        timestamp: Long,
        id: Long,
        taskId: Int,
        data: ByteArray,
        err: Int,
        posOffset: Long,
        listIndex: Int,
    ): ByteArray = encodeResponse(
        seq,
        timestamp,
        id,
        5,
        ProtoWriter().apply {
            integer(1, taskId.toLong())
            if (data.isNotEmpty()) message(2, data)
            integer(3, err.toLong())
            integer(4, posOffset)
            integer(5, listIndex.toLong())
        }.toByteArray(),
    )

    fun encodeCancelAsk(seq: Long, timestamp: Long, id: Long, taskId: Int): ByteArray =
        encodeRequest(
            seq,
            timestamp,
            id,
            6,
            ProtoWriter().apply { integer(1, taskId.toLong()) }.toByteArray(),
        )

    fun encodeCancelConfirm(
        seq: Long,
        timestamp: Long,
        id: Long,
        taskId: Int,
        err: Int,
    ): ByteArray = encodeResponse(
        seq,
        timestamp,
        id,
        6,
        ProtoWriter().apply {
            integer(1, taskId.toLong())
            integer(2, err.toLong())
        }.toByteArray(),
    )

    fun encodeAutoSaveComplete(
        seq: Long,
        timestamp: Long,
        id: Long,
        totalCount: Int,
        successCount: Int,
        firstName: String,
    ): ByteArray = encodeRequest(
        seq,
        timestamp,
        id,
        8,
        ProtoWriter().apply {
            integer(1, totalCount.toLong())
            integer(2, successCount.toLong())
            if (firstName.isNotEmpty()) text(3, firstName)
        }.toByteArray(),
    )

    fun encodeAutoSaveConfirm(seq: Long, timestamp: Long, id: Long, err: Int): ByteArray =
        encodeResponse(
            seq,
            timestamp,
            id,
            8,
            ProtoWriter().apply { integer(1, err.toLong()) }.toByteArray(),
        )

    private fun encodeRequest(
        seq: Long,
        timestamp: Long,
        id: Long,
        clipField: Int,
        clipBody: ByteArray,
    ): ByteArray {
        val header = ProtoWriter().apply { integer(1, id) }.toByteArray()
        val clip = ProtoWriter().apply { message(clipField, clipBody) }.toByteArray()
        val rpc = ProtoWriter().apply {
            message(1, header)
            message(9, clip)
        }.toByteArray()
        return ProtoWriter().apply {
            integer(1, seq)
            integer(2, timestamp)
            message(MAIN_RPC_REQUEST, rpc)
        }.toByteArray()
    }

    private fun encodeResponse(
        seq: Long,
        timestamp: Long,
        id: Long,
        clipField: Int,
        clipBody: ByteArray,
    ): ByteArray {
        val header = ProtoWriter().apply { integer(1, id) }.toByteArray()
        val clip = ProtoWriter().apply { message(clipField, clipBody) }.toByteArray()
        val rpc = ProtoWriter().apply {
            message(1, header)
            message(5, clip)
        }.toByteArray()
        return ProtoWriter().apply {
            integer(1, seq)
            integer(2, timestamp)
            message(MAIN_RPC_RESPONSE, rpc)
        }.toByteArray()
    }

    fun parseIncoming(bytes: ByteArray): ClipboardIncoming? {
        parseRequest(bytes)?.let { return it }
        return parseResponse(bytes)
    }

    private fun parseRequest(bytes: ByteArray): ClipboardIncoming? {
        val rpc = ProtoLite.findMessage(bytes, MAIN_RPC_REQUEST) ?: return null
        val rpcFields = ProtoLite.fields(rpc) ?: return null
        val header = rpcFields.firstOrNull { it.number == 1 && it.wire == 2 }?.bytes ?: return null
        val id = ProtoLite.fields(header)?.firstOrNull { it.number == 1 && it.wire == 0 }?.value ?: return null
        val clip = rpcFields.firstOrNull { it.number == 9 && it.wire == 2 }?.bytes ?: return null
        val fields = ProtoLite.fields(clip) ?: return null
        fields.firstOrNull { it.number == 1 && it.wire == 2 }?.bytes?.let { list ->
            val ids = ArrayList<Int>()
            val names = ArrayList<String>()
            var hasAction = 0
            var autoSave = false
            var autoSaveDest = ""
            for (field in ProtoLite.fields(list).orEmpty()) {
                when {
                    field.number == 1 && field.wire == 2 -> {
                        val formatFields = ProtoLite.fields(field.bytes ?: continue)
                        val formatId = formatFields?.firstOrNull { it.number == 1 && it.wire == 0 }?.value?.toInt()
                        val formatName = formatFields?.firstOrNull { it.number == 2 && it.wire == 2 }
                            ?.bytes?.let { String(it, Charsets.UTF_8) }.orEmpty()
                        if (formatId != null) {
                            ids += formatId
                            names += formatName
                        }
                    }

                    field.number == 2 && field.wire == 0 -> hasAction = field.value.toInt()

                    field.number == 3 && field.wire == 2 -> {
                        autoSave = true
                        autoSaveDest = ProtoLite.fields(field.bytes ?: ByteArray(0))
                            ?.firstOrNull { it.number == 1 && it.wire == 2 }
                            ?.bytes?.let { String(it, Charsets.UTF_8) }.orEmpty()
                    }
                }
            }
            return ClipboardIncoming.FormatList(id, ids, names, hasAction, autoSave, autoSaveDest)
        }
        fields.firstOrNull { it.number == 2 && it.wire == 2 }?.bytes?.let { ask ->
            var formatId = 0
            var key = ""
            for (field in ProtoLite.fields(ask).orEmpty()) {
                when {
                    field.number == 1 && field.wire == 0 -> formatId = field.value.toInt()
                    field.number == 2 && field.wire == 2 -> key = String(field.bytes ?: ByteArray(0), Charsets.UTF_8)
                }
            }
            return ClipboardIncoming.FormatAsk(id, formatId, key)
        }
        fields.firstOrNull { it.number == 3 && it.wire == 2 }?.bytes?.let { block ->
            var key = ""
            var blockId = 0
            var data = ByteArray(0)
            for (field in ProtoLite.fields(block).orEmpty()) {
                when {
                    field.number == 1 && field.wire == 2 -> key = String(field.bytes ?: ByteArray(0), Charsets.UTF_8)
                    field.number == 2 && field.wire == 0 -> blockId = field.value.toInt()
                    field.number == 3 && field.wire == 2 -> data = field.bytes ?: ByteArray(0)
                }
            }
            return ClipboardIncoming.DataBlock(id, key, blockId, data)
        }
        fields.firstOrNull { it.number == 4 && it.wire == 2 }?.bytes?.let { body ->
            val taskId = ProtoLite.fields(body)?.firstOrNull { it.number == 1 && it.wire == 0 }?.value?.toInt()
                ?: return@let
            return ClipboardIncoming.FileDescListAsk(id, taskId)
        }
        fields.firstOrNull { it.number == 5 && it.wire == 2 }?.bytes?.let { body ->
            var taskId = 0
            var listIndex = 0
            var flags = 0
            var posOffset = 0L
            var requestedLen = 0
            for (field in ProtoLite.fields(body).orEmpty()) {
                if (field.wire != 0) continue
                when (field.number) {
                    1 -> taskId = field.value.toInt()
                    2 -> listIndex = field.value.toInt()
                    3 -> flags = field.value.toInt()
                    4 -> posOffset = field.value
                    5 -> requestedLen = field.value.toInt()
                }
            }
            return ClipboardIncoming.FileContentsAsk(id, taskId, listIndex, flags, posOffset, requestedLen)
        }
        fields.firstOrNull { it.number == 6 && it.wire == 2 }?.bytes?.let { body ->
            val taskId = ProtoLite.fields(body)?.firstOrNull { it.number == 1 && it.wire == 0 }?.value?.toInt()
                ?: return@let
            return ClipboardIncoming.CancelAsk(id, taskId)
        }
        fields.firstOrNull { it.number == 7 && it.wire == 2 }?.bytes?.let { body ->
            var taskId = 0
            var segmentId = 0
            val entries = ArrayList<ClipboardFileEntry>()
            for (field in ProtoLite.fields(body).orEmpty()) {
                when {
                    field.number == 1 && field.wire == 0 -> taskId = field.value.toInt()
                    field.number == 2 && field.wire == 0 -> segmentId = field.value.toInt()
                    field.number == 3 && field.wire == 2 -> {
                        val desc = ProtoLite.fields(field.bytes ?: continue) ?: continue
                        var name = ""
                        var attributes = 0
                        var lastWrite = 0L
                        var size = 0L
                        for (entryField in desc) {
                            when {
                                entryField.number == 1 && entryField.wire == 2 ->
                                    name = String(entryField.bytes ?: ByteArray(0), Charsets.UTF_8)

                                entryField.number == 2 && entryField.wire == 0 ->
                                    attributes = entryField.value.toInt()

                                entryField.number == 3 && entryField.wire == 0 ->
                                    lastWrite = entryField.value

                                entryField.number == 4 && entryField.wire == 0 ->
                                    size = entryField.value
                            }
                        }
                        entries += ClipboardFileEntry(name, attributes, lastWrite, size)
                    }
                }
            }
            return ClipboardIncoming.DescSegment(id, taskId, segmentId, entries)
        }
        fields.firstOrNull { it.number == 8 && it.wire == 2 }?.bytes?.let { body ->
            var total = 0
            var success = 0
            var firstName = ""
            for (field in ProtoLite.fields(body).orEmpty()) {
                when {
                    field.number == 1 && field.wire == 0 -> total = field.value.toInt()
                    field.number == 2 && field.wire == 0 -> success = field.value.toInt()
                    field.number == 3 && field.wire == 2 ->
                        firstName = String(field.bytes ?: ByteArray(0), Charsets.UTF_8)
                }
            }
            return ClipboardIncoming.AutoSaveComplete(id, total, success, firstName)
        }
        return null
    }

    private fun parseResponse(bytes: ByteArray): ClipboardIncoming? {
        val rpc = ProtoLite.findMessage(bytes, MAIN_RPC_RESPONSE) ?: return null
        val rpcFields = ProtoLite.fields(rpc) ?: return null
        val header = rpcFields.firstOrNull { it.number == 1 && it.wire == 2 }?.bytes ?: return null
        val id = ProtoLite.fields(header)?.firstOrNull { it.number == 1 && it.wire == 0 }?.value ?: return null
        val clip = rpcFields.firstOrNull { it.number == 5 && it.wire == 2 }?.bytes ?: return null
        val fields = ProtoLite.fields(clip) ?: return null
        fields.firstOrNull { it.number == 2 && it.wire == 2 }?.bytes?.let { confirm ->
            var err = 0
            var key = ""
            var count = 0
            for (field in ProtoLite.fields(confirm).orEmpty()) {
                when {
                    field.number == 1 && field.wire == 0 -> err = field.value.toInt()
                    field.number == 2 && field.wire == 2 -> key = String(field.bytes ?: ByteArray(0), Charsets.UTF_8)
                    field.number == 3 && field.wire == 0 -> count = field.value.toInt()
                }
            }
            return ClipboardIncoming.FormatConfirm(id, err, key, count)
        }
        fields.firstOrNull { it.number == 3 && it.wire == 2 }?.bytes?.let { confirm ->
            var key = ""
            var blockId = 0
            var err = 0
            for (field in ProtoLite.fields(confirm).orEmpty()) {
                when {
                    field.number == 1 && field.wire == 2 -> key = String(field.bytes ?: ByteArray(0), Charsets.UTF_8)
                    field.number == 2 && field.wire == 0 -> blockId = field.value.toInt()
                    field.number == 3 && field.wire == 0 -> err = field.value.toInt()
                }
            }
            return ClipboardIncoming.BlockConfirm(id, key, blockId, err)
        }
        fields.firstOrNull { it.number == 4 && it.wire == 2 }?.bytes?.let { body ->
            var taskId = 0
            var segmentCount = 0
            var err = 0
            for (field in ProtoLite.fields(body).orEmpty()) {
                if (field.wire != 0) continue
                when (field.number) {
                    1 -> taskId = field.value.toInt()
                    2 -> segmentCount = field.value.toInt()
                    3 -> err = field.value.toInt()
                }
            }
            return ClipboardIncoming.FileDescListConfirm(id, taskId, segmentCount, err)
        }
        fields.firstOrNull { it.number == 5 && it.wire == 2 }?.bytes?.let { body ->
            var taskId = 0
            var data = ByteArray(0)
            var err = 0
            var posOffset = 0L
            var listIndex = 0
            for (field in ProtoLite.fields(body).orEmpty()) {
                when {
                    field.number == 1 && field.wire == 0 -> taskId = field.value.toInt()
                    field.number == 2 && field.wire == 2 -> data = field.bytes ?: ByteArray(0)
                    field.number == 3 && field.wire == 0 -> err = field.value.toInt()
                    field.number == 4 && field.wire == 0 -> posOffset = field.value
                    field.number == 5 && field.wire == 0 -> listIndex = field.value.toInt()
                }
            }
            return ClipboardIncoming.FileContentsConfirm(id, taskId, data, err, posOffset, listIndex)
        }
        fields.firstOrNull { it.number == 6 && it.wire == 2 }?.bytes?.let { body ->
            var taskId = 0
            var err = 0
            for (field in ProtoLite.fields(body).orEmpty()) {
                if (field.wire != 0) continue
                when (field.number) {
                    1 -> taskId = field.value.toInt()
                    2 -> err = field.value.toInt()
                }
            }
            return ClipboardIncoming.CancelConfirm(id, taskId, err)
        }
        fields.firstOrNull { it.number == 7 && it.wire == 2 }?.bytes?.let { body ->
            var taskId = 0
            var segmentId = 0
            var err = 0
            for (field in ProtoLite.fields(body).orEmpty()) {
                if (field.wire != 0) continue
                when (field.number) {
                    1 -> taskId = field.value.toInt()
                    2 -> segmentId = field.value.toInt()
                    3 -> err = field.value.toInt()
                }
            }
            return ClipboardIncoming.DescSegmentConfirm(id, taskId, segmentId, err)
        }
        fields.firstOrNull { it.number == 8 && it.wire == 2 }?.bytes?.let { body ->
            val err = ProtoLite.fields(body)
                ?.firstOrNull { it.number == 1 && it.wire == 0 }?.value?.toInt() ?: 0
            return ClipboardIncoming.AutoSaveConfirm(id, err)
        }
        return null
    }

    /** Decodes UTF-16LE clipboard text with an optional trailing NUL. */
    fun decodeUtf16Le(bytes: ByteArray): String? {
        if (bytes.size % 2 != 0) return null
        val count = bytes.size / 2
        val chars = CharArray(count)
        var used = 0
        for (i in 0 until count) {
            val code = (bytes[i * 2].toInt() and 0xff) or ((bytes[i * 2 + 1].toInt() and 0xff) shl 8)
            if (code == 0) break
            chars[used++] = code.toChar()
        }
        return runCatching { String(chars, 0, used) }.getOrNull()
    }

    /** RGBA/ARGB pixels represented as 0xAARRGGBB ints, row-major from top to bottom. */
    data class ImageData(val width: Int, val height: Int, val argb: IntArray)

    /** Parses a Windows CF_DIB / CF_DIBV5 buffer (24/32-bit BI_RGB or 32-bit BI_BITFIELDS). */
    fun dibToImage(bytes: ByteArray): ImageData? {
        if (bytes.size < 40) return null
        val header = leInt(bytes, 0) ?: return null
        if (header != 40 && header != 52 && header != 56 && header != 108 && header != 124) return null
        val width = leInt(bytes, 4) ?: return null
        val rawHeight = leInt(bytes, 8) ?: return null
        if (width <= 0 || rawHeight == 0 || rawHeight == Int.MIN_VALUE) return null
        val height = kotlin.math.abs(rawHeight)
        if (width.toLong() * height.toLong() > MAX_IMAGE_PIXELS) return null
        val planes = (bytes[12].toInt() and 0xff) or ((bytes[13].toInt() and 0xff) shl 8)
        val bits = (bytes[14].toInt() and 0xff) or ((bytes[15].toInt() and 0xff) shl 8)
        val compression = leInt(bytes, 16) ?: return null
        if (planes != 1) return null
        if (bits != 24 && bits != 32) return null
        if (compression != 0 && compression != 3) return null
        var offset = header
        var masks = intArrayOf(0x00ff0000, 0x0000ff00, 0x000000ff, if (bits == 32) -0x1000000 else 0)
        if (compression == 3) {
            if (bits != 32) return null
            val maskStart = if (header == 40) 40 else 40
            val r = leInt(bytes, maskStart) ?: return null
            val g = leInt(bytes, maskStart + 4) ?: return null
            val b = leInt(bytes, maskStart + 8) ?: return null
            val a = if (header >= 56) leInt(bytes, maskStart + 12) ?: 0 else 0
            masks = intArrayOf(r, g, b, a)
            if (header == 40) offset += 12
            if (header == 124) {
                val profileSize = leInt(bytes, 112) ?: 0
                val profileOffset = leInt(bytes, 116) ?: 0
                if (profileSize != 0 || profileOffset != 0) return null
            }
        }
        // Only the standard BGRA-style masks are supported (matches host output).
        if (masks[0] != 0x00ff0000 || masks[1] != 0x0000ff00 || masks[2] != 0x000000ff) return null
        val palette = leInt(bytes, 32)?.coerceAtLeast(0) ?: 0
        if (palette > 256) return null
        offset += palette * 4
        if (offset < 0 || offset > bytes.size) return null
        val stride = ((width * bits + 31) / 32) * 4
        val needed = offset.toLong() + stride.toLong() * height.toLong()
        if (needed > bytes.size) return null
        val pixels = IntArray(width * height)
        val topDown = rawHeight < 0
        for (y in 0 until height) {
            val srcY = if (topDown) y else height - 1 - y
            val rowStart = offset + srcY * stride
            for (x in 0 until width) {
                val p = rowStart + x * bits / 8
                val b = bytes[p].toInt() and 0xff
                val g = bytes[p + 1].toInt() and 0xff
                val r = bytes[p + 2].toInt() and 0xff
                val a = if (compression == 3 && masks[3] != 0) {
                    bytes[p + 3].toInt() and 0xff
                } else {
                    0xff
                }
                pixels[y * width + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return ImageData(width, height, pixels)
    }

    /** Encodes an RGBA image as a 32-bit BI_BITFIELDS BITMAPV4HEADER DIB (top-down, sRGB). */
    fun imageToDib(image: ImageData): ByteArray? {
        if (image.width <= 0 || image.height <= 0) return null
        if (image.width.toLong() * image.height.toLong() > MAX_IMAGE_PIXELS) return null
        if (image.argb.size < image.width * image.height) return null
        val header = ByteArray(124)
        putInt(header, 0, 124)
        putInt(header, 4, image.width)
        putInt(header, 8, -image.height)
        putShort(header, 12, 1)
        putShort(header, 14, 32)
        putInt(header, 16, 3)
        putInt(header, 20, image.width * image.height * 4)
        putInt(header, 40, 0x00ff0000)
        putInt(header, 44, 0x0000ff00)
        putInt(header, 48, 0x000000ff)
        putInt(header, 52, -0x1000000)
        putInt(header, 56, 0x73524742) // 'BGRs' sRGB
        putInt(header, 108, 4)
        val pixels = ByteArray(header.size + image.width * image.height * 4)
        header.copyInto(pixels)
        var p = header.size
        for (argb in image.argb) {
            pixels[p++] = (argb and 0xff).toByte()
            pixels[p++] = ((argb ushr 8) and 0xff).toByte()
            pixels[p++] = ((argb ushr 16) and 0xff).toByte()
            pixels[p++] = ((argb ushr 24) and 0xff).toByte()
        }
        return pixels
    }

    private fun putInt(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value and 0xff).toByte()
        bytes[offset + 1] = ((value ushr 8) and 0xff).toByte()
        bytes[offset + 2] = ((value ushr 16) and 0xff).toByte()
        bytes[offset + 3] = ((value ushr 24) and 0xff).toByte()
    }

    private fun putShort(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value and 0xff).toByte()
        bytes[offset + 1] = ((value ushr 8) and 0xff).toByte()
    }

    private fun leInt(bytes: ByteArray, offset: Int): Int? {
        if (offset < 0 || offset + 4 > bytes.size) return null
        return (bytes[offset].toInt() and 0xff) or
            ((bytes[offset + 1].toInt() and 0xff) shl 8) or
            ((bytes[offset + 2].toInt() and 0xff) shl 16) or
            ((bytes[offset + 3].toInt() and 0xff) shl 24)
    }
}
