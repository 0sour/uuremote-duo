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
 * Only H.264 is advertised: the SDP offers just H.264, and advertising H.265 would let
 * the host pick a codec this client cannot decode.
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
    ): String {
        val root = JsonObject()
        root.add("remote_display_info", JsonArray().apply { add(display(width, height, fps)) })
        root.add(
            "local_display_info",
            JsonArray().apply { add(display(localWidth, localHeight, fps)) },
        )
        root.add(
            "frame_quality_capability",
            JsonArray().apply {
                add(codec(1280, 720, quality))
                add(codec(1920, 1080, quality))
            },
        )
        return root.toString()
    }

    private fun display(width: Int, height: Int, fps: Int): JsonObject = JsonObject().apply {
        addProperty("id", 0)
        addProperty("width", width)
        addProperty("height", height)
        addProperty("fps", fps)
        addProperty("hdr", -2)
        addProperty("type", 0)
        addProperty("dpi_scale", 100)
    }

    private fun codec(width: Int, height: Int, quality: Int): JsonObject = JsonObject().apply {
        addProperty("video_codec", 1) // H264
        addProperty("codec_impl", 1)
        addProperty("bit_depth", 8)
        addProperty("chroma_sampling", 1) // 420
        addProperty("max_width", width)
        addProperty("max_height", height)
        addProperty("width", width)
        addProperty("height", height)
        addProperty("max_frame_quality", quality)
        addProperty("result", 0)
    }
}
