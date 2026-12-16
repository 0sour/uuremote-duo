package com.sour.duoremote.protocol.signaling

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class StreamerCapabilityTest {

    @Test
    fun sendsDisplayAndH264Capabilities() {
        val root = JsonParser.parseString(
            StreamerCapability.encode(
                localWidth = 1920,
                localHeight = 1080,
                width = 1920,
                height = 1080,
                fps = 60,
                quality = 3,
            ),
        ).asJsonObject

        val remote = root.getAsJsonArray("remote_display_info")[0].asJsonObject
        assertEquals(0, remote.get("id").asInt)
        assertEquals(1920, remote.get("width").asInt)
        assertEquals(1080, remote.get("height").asInt)
        assertEquals(60, remote.get("fps").asInt)
        assertEquals(-2, remote.get("hdr").asInt)
        assertEquals(0, remote.get("type").asInt)
        assertEquals(100, remote.get("dpi_scale").asInt)

        val local = root.getAsJsonArray("local_display_info")[0].asJsonObject
        assertEquals(remote, local)

        val codecs = root.getAsJsonArray("frame_quality_capability")
        assertEquals(2, codecs.size())
        val hd = codecs[0].asJsonObject
        assertEquals(1, hd.get("video_codec").asInt)
        assertEquals(1280, hd.get("max_width").asInt)
        assertEquals(720, hd.get("max_height").asInt)
        assertEquals(3, hd.get("max_frame_quality").asInt)
        val fullHd = codecs[1].asJsonObject
        assertEquals(1920, fullHd.get("max_width").asInt)
        assertEquals(1080, fullHd.get("max_height").asInt)

        // Advertising H.265 while the SDP only offers H.264 makes the host pick a
        // codec the client cannot decode.
        assertFalse(root.toString().contains("\"video_codec\":2"))
    }

    @Test
    fun advertisesH265TrueColorAndHdrWhenRequested() {
        val root = JsonParser.parseString(
            StreamerCapability.encode(
                localWidth = 1920,
                localHeight = 1080,
                width = 1920,
                height = 1080,
                fps = 60,
                quality = 3,
                codec = "h265",
                trueColor = true,
                hdr = true,
            ),
        ).asJsonObject

        assertEquals(1, root.getAsJsonArray("remote_display_info")[0].asJsonObject.get("hdr").asInt)
        assertEquals(1, root.getAsJsonArray("local_display_info")[0].asJsonObject.get("hdr").asInt)

        val codecs = root.getAsJsonArray("frame_quality_capability")
        assertEquals(8, codecs.size())
        // 720p: H265 444/10, H265 420/8 fallback, H264 444/10, H264 420/8 fallback.
        val h265Enhanced = codecs[0].asJsonObject
        assertEquals(2, h265Enhanced.get("video_codec").asInt)
        assertEquals(3, h265Enhanced.get("chroma_sampling").asInt)
        assertEquals(10, h265Enhanced.get("bit_depth").asInt)
        assertEquals(1280, h265Enhanced.get("max_width").asInt)
        val h265Fallback = codecs[1].asJsonObject
        assertEquals(2, h265Fallback.get("video_codec").asInt)
        assertEquals(1, h265Fallback.get("chroma_sampling").asInt)
        assertEquals(8, h265Fallback.get("bit_depth").asInt)
        val h264Enhanced = codecs[2].asJsonObject
        assertEquals(1, h264Enhanced.get("video_codec").asInt)
        assertEquals(3, h264Enhanced.get("chroma_sampling").asInt)
        assertEquals(10, h264Enhanced.get("bit_depth").asInt)
        assertEquals(1920, codecs[4].asJsonObject.get("width").asInt)
    }

    @Test
    fun h265WithoutEnhancementsKeepsH264Fallback() {
        val root = JsonParser.parseString(
            StreamerCapability.encode(
                localWidth = 1920,
                localHeight = 1080,
                width = 1280,
                height = 720,
                fps = 60,
                quality = 3,
                codec = "h265",
            ),
        ).asJsonObject
        assertEquals(-2, root.getAsJsonArray("remote_display_info")[0].asJsonObject.get("hdr").asInt)
        val codecs = root.getAsJsonArray("frame_quality_capability")
        assertEquals(4, codecs.size())
        assertEquals(listOf(2, 1, 2, 1), codecs.map { it.asJsonObject.get("video_codec").asInt })
    }

    @Test
    fun keepsControllerDisplayPhysicalWhenStreamIs720p() {
        val root = JsonParser.parseString(
            StreamerCapability.encode(
                localWidth = 1920,
                localHeight = 1080,
                width = 1280,
                height = 720,
                fps = 30,
                quality = 3,
            ),
        ).asJsonObject

        val remote = root.getAsJsonArray("remote_display_info")[0].asJsonObject
        assertEquals(1280, remote.get("width").asInt)
        assertEquals(720, remote.get("height").asInt)
        val local = root.getAsJsonArray("local_display_info")[0].asJsonObject
        assertEquals(1920, local.get("width").asInt)
        assertEquals(1080, local.get("height").asInt)
    }
}
