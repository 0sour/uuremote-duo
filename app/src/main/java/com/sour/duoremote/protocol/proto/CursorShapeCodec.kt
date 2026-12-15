package com.sour.duoremote.protocol.proto

/** Host cursor bitmap parsed from the CONTROL_DATA_CHANNEL cursor message. */
data class CursorImage(
    val hotspotX: Int,
    val hotspotY: Int,
    val width: Int,
    val height: Int,
    val png: ByteArray,
)

sealed interface CursorMessage {
    /** A cursor shape (PNG + hotspot + size). */
    data class Shape(val image: CursorImage) : CursorMessage

    /** Cursor state without a bitmap (visibility/system-cursor updates). */
    data object State : CursorMessage
}

/**
 * Parses `Main { 15: Cursor { 2: Image { 1: hotspotX, 2: hotspotY,
 * 3: width, 4: height, 5: PNG } } }`.
 *
 * The host sends cursor shapes only when they change. Position is not part of this
 * message; the client draws the bitmap at its own virtual cursor position.
 */
object CursorShapeCodec {

    fun parseMain(bytes: ByteArray): CursorMessage? {
        val cursor = findMessage(bytes, 15) ?: return null
        val image = findMessage(cursor, 2) ?: return CursorMessage.State

        var hotspotX = 0
        var hotspotY = 0
        var width = 0
        var height = 0
        var png: ByteArray? = null
        val reader = Reader(image)
        while (reader.hasNext()) {
            val field = reader.next() ?: return null
            when {
                field.number == 1 && field.wire == 0 -> hotspotX = field.value.toInt()
                field.number == 2 && field.wire == 0 -> hotspotY = field.value.toInt()
                field.number == 3 && field.wire == 0 -> width = field.value.toInt()
                field.number == 4 && field.wire == 0 -> height = field.value.toInt()
                field.number == 5 && field.wire == 2 -> png = field.bytes
            }
        }

        val data = png ?: return null
        if (width !in 1..512 || height !in 1..512) return null
        if (hotspotX !in 0..width || hotspotY !in 0..height) return null
        if (data.size < 8 || !isPng(data)) return null
        return CursorMessage.Shape(CursorImage(hotspotX, hotspotY, width, height, data))
    }

    private fun findMessage(bytes: ByteArray, number: Int): ByteArray? {
        val reader = Reader(bytes)
        while (reader.hasNext()) {
            val field = reader.next() ?: return null
            if (field.number == number && field.wire == 2) return field.bytes
        }
        return null
    }

    private fun isPng(data: ByteArray): Boolean =
        data[0] == 0x89.toByte() &&
            data[1] == 0x50.toByte() &&
            data[2] == 0x4e.toByte() &&
            data[3] == 0x47.toByte()

    private class Reader(private val data: ByteArray) {
        private var pos = 0

        fun hasNext(): Boolean = pos < data.size

        fun next(): Field? {
            val tag = readVarint() ?: return null
            if (tag == 0L) return null
            val number = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            if (number <= 0) return null
            return when (wire) {
                0 -> {
                    val value = readVarint() ?: return null
                    Field(number, wire, value, null)
                }

                2 -> {
                    val length = readVarint()?.toInt() ?: return null
                    if (length < 0 || length > data.size - pos) return null
                    val bytes = data.copyOfRange(pos, pos + length)
                    pos += length
                    Field(number, wire, 0, bytes)
                }

                5 -> {
                    if (data.size - pos < 4) return null
                    pos += 4
                    Field(number, wire, 0, null)
                }

                1 -> {
                    if (data.size - pos < 8) return null
                    pos += 8
                    Field(number, wire, 0, null)
                }

                else -> null
            }
        }

        private fun readVarint(): Long? {
            var result = 0L
            var shift = 0
            while (shift < 64) {
                if (pos >= data.size) return null
                val byte = data[pos++].toInt() and 0xff
                result = result or ((byte and 0x7f).toLong() shl shift)
                if (byte and 0x80 == 0) return result
                shift += 7
            }
            return null
        }
    }

    private data class Field(
        val number: Int,
        val wire: Int,
        val value: Long,
        val bytes: ByteArray?,
    )
}
