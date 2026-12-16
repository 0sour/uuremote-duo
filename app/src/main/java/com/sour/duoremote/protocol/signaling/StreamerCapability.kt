package com.sour.duoremote.protocol.signaling

import com.google.gson.JsonArray
import com.google.gson.JsonObject

/**
 * Client capability JSON sent as `streamer_data` with the control request.
 *
 * The host uses this to match the remote display and decoder before starting capture.
 * Keeping it empty makes the host fall back to its legacy path; the official client
 * always sends the display/codec capability block, so mirror that shape here.
 *
 * Advertises H.264 always and H.265 when selected (with H.264 kept as fallback), plus
 * 10-bit HDR / 4:4:4 true-color rows only when the user enables them. Advertising a
 * capability the decoder cannot handle makes the host pick an undecodable stream.
 */
object StreamerCapability {

    /**
     * [localWidth]/[localHeight] describe the controller panel; [width]/[height] are the
     * requested stream size. Sending the stream size as the controller display made the host
     * initialize a 720p layout and switch resolution mid-session.
     */
    fun encode(
        localWidth: Int,
        localHeight: Int,
        width: Int,
        height: Int,
        fps: Int,
        quality: Int,
        codec: String = "h264",
        trueColor: Boolean = false,
        hdr: Boolean = false,
    ): String {
        val displayHdr = if (hdr) 1 else -2
        val codecIds = buildList {
            if (codec == "h265") add(2)
            add(1)
        }
        val primaryChroma = if (trueColor) 3 else 1
        val primaryDepth = if (hdr) 10 else 8
        val variants = buildList {
            add(primaryChroma to primaryDepth)
            if (primaryChroma != 1 || primaryDepth != 8) add(1 to 8)
        }
        val root = JsonObject()
        root.add("remote_display_info", JsonArray().apply { add(display(width, height, fps, displayHdr)) })
        root.add(
            "local_display_info",
            JsonArray().apply { add(display(localWidth, localHeight, fps, displayHdr)) },
        )
        root.add(
            "frame_quality_capability",
            JsonArray().apply {
                for ((w, h) in listOf(1280 to 720, 1920 to 1080)) {
                    for (codecId in codecIds) {
                        for ((chroma, depth) in variants) {
                            add(codec(w, h, quality, codecId, chroma, depth))
                        }
                    }
                }
            },
        )
        return root.toString()
    }

    private fun display(width: Int, height: Int, fps: Int, hdr: Int): JsonObject = JsonObject().apply {
        addProperty("id", 0)
        addProperty("width", width)
        addProperty("height", height)
        addProperty("fps", fps)
        addProperty("hdr", hdr)
        addProperty("type", 0)
        addProperty("dpi_scale", 100)
    }

    private fun codec(
        width: Int,
        height: Int,
        quality: Int,
        codecId: Int,
        chroma: Int,
        bitDepth: Int,
    ): JsonObject = JsonObject().apply {
        addProperty("video_codec", codecId) // 1 = H264, 2 = H265
        addProperty("codec_impl", 1)
        addProperty("bit_depth", bitDepth)
        addProperty("chroma_sampling", chroma) // 1 = 420, 3 = 444
        addProperty("max_width", width)
        addProperty("max_height", height)
        addProperty("width", width)
        addProperty("height", height)
        addProperty("max_frame_quality", quality)
        addProperty("result", 0)
    }
}
