package com.sour.duoremote.protocol.proto

/**
 * Host screen-source list: `Main { 7: Screens { repeated 1: { 1: id }, 2: current } }`.
 *
 * The host sends this when its available capture screens change. A changing [current]
 * means the host switched the captured monitor; that reinitializes capture and shows up
 * as a multi-second video stall.
 */
data class ScreenSources(
    val ids: List<Int>,
    val current: Int,
)

object ScreenSourcesCodec {

    fun parseMain(bytes: ByteArray): ScreenSources? {
        val body = ProtoLite.findMessage(bytes, 7) ?: return null
        val ids = ArrayList<Int>()
        var current = -1
        for (field in ProtoLite.fields(body) ?: return null) {
            when {
                field.number == 1 && field.wire == 2 -> {
                    val source = field.bytes ?: continue
                    for (prop in ProtoLite.fields(source) ?: continue) {
                        if (prop.number == 1 && prop.wire == 0) ids += prop.value.toInt()
                    }
                }

                field.number == 2 && field.wire == 0 -> current = field.value.toInt()
            }
        }
        return ScreenSources(ids, current)
    }
}
