package com.sour.duoremote.protocol.proto

internal data class ProtoField(
    val number: Int,
    val wire: Int,
    val value: Long,
    val bytes: ByteArray?,
)

/**
 * Small protobuf field reader shared by the host notification codecs. It only needs
 * length-delimited and varint fields; fixed32/fixed64 are skipped. Returning null means
 * "not this message / malformed", so callers fall through to other parsers.
 */
internal object ProtoLite {

    fun findMessage(bytes: ByteArray, number: Int): ByteArray? {
        val fields = fields(bytes) ?: return null
        return fields.firstOrNull { it.number == number && it.wire == 2 }?.bytes
    }

    fun fields(bytes: ByteArray): List<ProtoField>? {
        val output = ArrayList<ProtoField>()
        var pos = 0
        while (pos < bytes.size) {
            val tag = readVarint(bytes, pos) ?: return null
            pos = tag.second
            val tagValue = tag.first
            if (tagValue == 0L) return null
            val number = (tagValue ushr 3).toInt()
            val wire = (tagValue and 7).toInt()
            if (number <= 0) return null
            when (wire) {
                0 -> {
                    val value = readVarint(bytes, pos) ?: return null
                    pos = value.second
                    output += ProtoField(number, wire, value.first, null)
                }

                2 -> {
                    val length = readVarint(bytes, pos) ?: return null
                    pos = length.second
                    val size = length.first.toInt()
                    if (size < 0 || size > bytes.size - pos) return null
                    output += ProtoField(number, wire, 0, bytes.copyOfRange(pos, pos + size))
                    pos += size
                }

                5 -> {
                    if (bytes.size - pos < 4) return null
                    pos += 4
                    output += ProtoField(number, wire, 0, null)
                }

                1 -> {
                    if (bytes.size - pos < 8) return null
                    pos += 8
                    output += ProtoField(number, wire, 0, null)
                }

                else -> return null
            }
        }
        return output
    }

    private fun readVarint(bytes: ByteArray, start: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var pos = start
        while (shift < 64) {
            if (pos >= bytes.size) return null
            val byte = bytes[pos++].toInt() and 0xff
            result = result or ((byte and 0x7f).toLong() shl shift)
            if (byte and 0x80 == 0) return result to pos
            shift += 7
        }
        return null
    }
}
