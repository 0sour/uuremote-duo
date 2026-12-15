package com.sour.duoremote.protocol.proto

/**
 * Host's current capture settings: `Main { 25: CaptureSettingSync { ... } }`.
 *
 * Only the fields useful for diagnostics are decoded. The host sends this when it changes
 * fps/quality/resolution; correlating it with a video stall tells us whether the host
 * reconfigured the capture pipeline.
 */
data class CaptureSettingSync(
    val fps: Int,
    val quality: Int,
    val resolutionType: Int,
    val width: Int,
    val height: Int,
)

object CaptureSettingSyncCodec {

    fun parseMain(bytes: ByteArray): CaptureSettingSync? {
        val body = ProtoLite.findMessage(bytes, 25) ?: return null
        var fps = 0
        var quality = 0
        var resolutionType = 0
        var width = 0
        var height = 0
        for (field in ProtoLite.fields(body) ?: return null) {
            if (field.wire != 0) continue
            when (field.number) {
                1 -> fps = field.value.toInt()
                2 -> quality = field.value.toInt()
                5 -> width = field.value.toInt()
                6 -> height = field.value.toInt()
                7 -> resolutionType = field.value.toInt()
            }
        }
        return CaptureSettingSync(fps, quality, resolutionType, width, height)
    }
}
