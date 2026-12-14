package com.sour.duoremote.protocol.proto

/**
 * Host capture-source notification: `Main { 8: CaptureChange { 1: type, 2: type_value, 3: desc } }`.
 *
 * The official protocol uses these values. `type_value` carries the HWND for window capture and
 * the emulator index for MuMu. The host sends this whenever it changes what it captures, which
 * lets the client switch back to desktop capture instead of silently receiving a stalled window.
 */
data class CaptureChange(
    val type: Int,
    val typeValue: Int,
    val description: String,
) {
    companion object {
        const val TYPE_DESKTOP = 0
        const val TYPE_WINDOW = 1
        const val TYPE_MUMU = 2
        const val TYPE_HOOK = 3
        const val TYPE_NONE = 99
    }
}

object CaptureChangeCodec {

    fun parseMain(bytes: ByteArray): CaptureChange? {
        val body = ProtoLite.findMessage(bytes, 8) ?: return null
        var type = -1
        var typeValue = 0
        var description = ""
        for (field in ProtoLite.fields(body) ?: return null) {
            when {
                field.number == 1 && field.wire == 0 -> type = field.value.toInt()
                field.number == 2 && field.wire == 0 -> typeValue = field.value.toInt()
                field.number == 3 && field.wire == 2 ->
                    description = String(field.bytes ?: ByteArray(0), Charsets.UTF_8)
            }
        }
        if (type < 0) return null
        return CaptureChange(type, typeValue, description)
    }
}
